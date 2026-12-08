/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

/**
 * Converts documents to PEF with the DAISY Pipeline. This is the entry point Brailleify calls;
 * the conversions themselves are in their own classes:
 *
 * <ul>
 * <li>{@link #ODT}: {@link OdtToPef}, the way luisterpunt-bulktool does it (odt2daisy, then
 * dtbook-to-pef).</li>
 * <li>{@link #DOCX}: {@link WordToPef} (word-to-dtbook, then dtbook-to-pef).</li>
 * <li>{@link #HTML}: {@link HtmlToPef}, the way Statped's bok_to_pef does it (Statped's
 * stylesheets, then html-to-pef).</li>
 * </ul>
 *
 * <p>ODT and Word documents become DAISY XML first; the options {@code brailleify-daisy-xml} and
 * {@code brailleify-daisy-xml-folder} let Brailleify keep that XML and convert an edited version
 * of it (see {@link ViaDaisyXml}).</p>
 *
 * <p>Both run their Pipeline script with {@link ScriptRunner} and write a {@link ConversionLog}.</p>
 *
 * <p>Brailleify loads this class, the Pipeline and odt2daisy in a class loader of their own,
 * because the Pipeline bundles its own versions of Dotify and braille-utils. The public methods
 * therefore only use JDK types, and Brailleify calls them by reflection (see
 * application.pipeline.PipelineEngine), so keep their signatures. Create one instance and reuse
 * it: the Pipeline stays loaded, so later conversions are faster.</p>
 */
public final class PipelineConverter {

	/** Converts ODT through DAISY XML (dtbook-to-pef). */
	public static final String ODT = "odt";
	/** Converts Word (.docx) through DAISY XML (word-to-dtbook, then dtbook-to-pef). */
	public static final String DOCX = "docx";
	/** Converts HTML with Statped's preparation (html-to-pef). */
	public static final String HTML = "html";

	private final String pipelineVersion;
	private final Map<String, Conversion> conversions = new LinkedHashMap<>();

	/**
	 * Starts the DAISY Pipeline.
	 */
	public PipelineConverter() {
		this.pipelineVersion = readPipelineVersion();
		ScriptRunner runner = new ScriptRunner(pipelineVersion);
		conversions.put(ODT, new OdtToPef(runner));
		conversions.put(HTML, new HtmlToPef(runner));
		for (Conversion conversion : conversions.values()) {
			if (!runner.hasScript(conversion.scriptId())) {
				throw new IllegalStateException("The DAISY Pipeline has no " + conversion.scriptId() + " script");
			}
		}
		// Word documents need one more script; without it, only Word conversion is unavailable.
		if (runner.hasScript(WordToPef.WORD_TO_DTBOOK)) {
			conversions.put(DOCX, new WordToPef(runner));
		}
	}

	private static String readPipelineVersion() {
		try (InputStream in = PipelineConverter.class.getResourceAsStream("version.properties")) {
			Properties p = new Properties();
			if (in != null) {
				p.load(in);
			}
			return p.getProperty("pipeline.version", "unknown");
		} catch (IOException e) {
			return "unknown";
		}
	}

	/**
	 * Converts a document to PEF.
	 *
	 * @param route {@link #ODT}, {@link #DOCX} or {@link #HTML}
	 * @param source the document
	 * @param pef the PEF file to write; it is replaced if it exists
	 * @param options options for the Pipeline script (dtbook-to-pef for ODT, html-to-pef for HTML),
	 *        for example {@code page-width}, {@code page-height} and {@code stylesheet-parameters}
	 * @param messages receives the conversion's progress messages, may be null
	 * @param progress receives the progress from 0 to 1, may be null: up to 0.2 while the document
	 *        is prepared, then up to 1 while the Pipeline script runs ({@link Conversion#PREPARED})
	 * @param logs receives the conversion log file when it's written, also when the conversion
	 *        fails, may be null
	 * @return the conversion log
	 * @throws IOException if the conversion fails. The message includes the errors reported by the
	 *         Pipeline and the location of the log.
	 */
	public synchronized File convert(String route, File source, File pef, Map<String, String> options,
			Consumer<String> messages, DoubleConsumer progress, Consumer<File> logs) throws IOException {
		ConversionLog log = new ConversionLog(source.getAbsoluteFile(), pipelineVersion);
		Consumer<String> out = log.tee(messages != null ? messages : m -> {});
		DoubleConsumer prog = progress != null ? progress : p -> {};
		Thread thread = Thread.currentThread();
		ClassLoader oldContext = thread.getContextClassLoader();
		thread.setContextClassLoader(PipelineConverter.class.getClassLoader());
		File work = null;
		try {
			for (String line : log.header()) {
				out.accept(line);
			}
			if (!source.isFile()) {
				throw new IOException("File not found: " + source);
			}
			work = Files.createTempDirectory("brailleify-convert").toFile();
			prog.accept(0);
			Conversion conversion = conversions.get(route);
			if (conversion == null) {
				throw new IllegalArgumentException("Unknown conversion: " + route);
			}
			conversion.convert(source.getAbsoluteFile(), work, pef, options, log, out, messages, prog);
			log.succeeded(pef);
			File file = log.write();
			report(messages, "Conversion log: " + file);
			if (logs != null) {
				logs.accept(file);
			}
			return file;
		} catch (IOException | RuntimeException e) {
			log.failed(e);
			File file = log.writeQuietly();
			report(messages, "Conversion log: " + file);
			if (logs != null && file != null) {
				logs.accept(file);
			}
			String message = e instanceof IOException ? e.getMessage() : "The conversion failed: " + e;
			throw new IOException(message + (file != null ? "\nLog: " + file : ""), e);
		} finally {
			thread.setContextClassLoader(oldContext);
			releaseCachedZip(source);
			if (work != null) {
				deleteRecursively(work);
			}
		}
	}

	/**
	 * Closes Java's cached copy of the document, if it's a zip (Word .docx, ODT). The Pipeline's
	 * word-to-dtbook reads a Word document's parts through jar: URLs, and Java keeps such a zip
	 * open for later use. On Windows an open file can't be replaced, so Word could no longer save
	 * the document after it had been converted ("Word kan ikke fullføre lagringen").
	 */
	static void releaseCachedZip(File file) {
		if (file == null || !file.isFile() || !isZip(file)) {
			return;
		}
		// The cache is keyed by how the file's address is spelled: file:/x, file:///x, and the path
		// with links resolved (on macOS /var is /private/var) are different entries.
		java.util.Set<String> spellings = new java.util.LinkedHashSet<>();
		for (File f : new File[] {file.getAbsoluteFile(), canonical(file)}) {
			String uri = f.toURI().toString(); // file:/path
			spellings.add(uri);
			spellings.add(uri.replaceFirst("^file:/+", "file:///"));
		}
		for (String spelling : spellings) {
			try {
				java.net.JarURLConnection connection = (java.net.JarURLConnection)
						new java.net.URL("jar:" + spelling + "!/").openConnection();
				connection.setUseCaches(true);
				// The cached zip, if any (otherwise one just opened); closing it also removes it
				// from the cache.
				connection.getJarFile().close();
			} catch (IOException | RuntimeException e) {
				// Not a readable zip: nothing to release.
			}
		}
	}

	private static File canonical(File file) {
		try {
			return file.getCanonicalFile();
		} catch (IOException e) {
			return file.getAbsoluteFile();
		}
	}

	private static boolean isZip(File file) {
		try (InputStream in = new java.io.FileInputStream(file)) {
			return in.read() == 'P' && in.read() == 'K';
		} catch (IOException e) {
			return false;
		}
	}

	private static void report(Consumer<String> messages, String line) {
		if (messages != null) {
			messages.accept(line);
		}
	}

	private static void deleteRecursively(File dir) {
		try (Stream<Path> paths = Files.walk(dir.toPath())) {
			paths.sorted(Comparator.reverseOrder()).map(Path::toFile).forEach(File::delete);
		} catch (IOException e) {
			// Temporary files only.
		}
	}
}
