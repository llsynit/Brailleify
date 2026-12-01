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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

/**
 * A document to PEF by way of DAISY XML (DTBook): the document is turned into DAISY XML (by the
 * subclass), and the Pipeline's dtbook-to-pef script turns that into PEF. ODT ({@link OdtToPef})
 * and Word ({@link WordToPef}) documents are converted like this.
 *
 * <p>Two options, which are not passed to the Pipeline, let Brailleify show the DAISY XML for
 * editing and convert the edited version:</p>
 * <ul>
 * <li>{@value #DAISY_XML_FOLDER}: a folder to keep the DAISY XML made from the document in, with
 * its images. Its earlier contents are replaced.</li>
 * <li>{@value #DAISY_XML}: a DAISY XML file to convert instead of the document, for example one
 * that was edited. The document itself is then not read.</li>
 * </ul>
 */
abstract class ViaDaisyXml implements Conversion {

	static final String SCRIPT = "dtbook-to-pef";
	/** Option: convert this DAISY XML file instead of the document. */
	static final String DAISY_XML = "brailleify-daisy-xml";
	/** Option: keep the DAISY XML made from the document in this folder. */
	static final String DAISY_XML_FOLDER = "brailleify-daisy-xml-folder";
	/** The braille style sheet for Word and ODT documents, a simple version of Statped's. */
	static final String STYLE_SHEET = "statped-odt-docx-style.scss";
	private static final String STYLE_SHEET_FOLDER = "statped/odt-docx/";

	protected final ScriptRunner runner;

	ViaDaisyXml(ScriptRunner runner) {
		this.runner = runner;
	}

	@Override
	public String scriptId() {
		return SCRIPT;
	}

	/**
	 * Turns the document into DAISY XML.
	 *
	 * @param source the document
	 * @param folder an empty folder for the DAISY XML file and its images
	 * @param progress the progress of this step, from 0 to 1
	 * @return the DAISY XML file
	 */
	abstract File toDaisyXml(File source, File folder, ConversionLog log, Consumer<String> out,
			Consumer<String> jobMessages, DoubleConsumer progress) throws IOException;

	@Override
	public void convert(File source, File work, File pef, Map<String, String> options, ConversionLog log,
			Consumer<String> out, Consumer<String> jobMessages, DoubleConsumer progress) throws IOException {
		Map<String, String> scriptOptions = options != null ? new LinkedHashMap<>(options) : new LinkedHashMap<>();
		String given = scriptOptions.remove(DAISY_XML);
		String keepIn = scriptOptions.remove(DAISY_XML_FOLDER);
		File dtbook;
		if (given != null) {
			dtbook = new File(given);
			if (!dtbook.isFile()) {
				throw new IOException("DAISY XML file not found: " + dtbook);
			}
			out.accept("Converting the DAISY XML " + dtbook + " (edited; the document itself wasn't read)");
		} else {
			File folder = new File(work, "daisy-xml");
			folder.mkdirs();
			dtbook = toDaisyXml(source, folder, log, out, jobMessages, p -> progress.accept(PREPARED * p));
			if (keepIn != null) {
				File kept = new File(keepIn);
				replaceContents(kept, folder);
				out.accept("DAISY XML: " + new File(kept, dtbook.getName()));
			}
		}
		progress.accept(PREPARED);
		out.accept("Converting DAISY XML to braille");
		ScriptRunner.Prepared script = runner.prepare(SCRIPT, copyStyleSheet(work), scriptOptions);
		runner.run(script, dtbook, pef, log, out, jobMessages, p -> progress.accept(PREPARED + (1 - PREPARED) * p));
	}

	/**
	 * Copies the braille style sheet for Word and ODT documents (statped/odt-docx/statped-odt-docx-style.scss)
	 * to the work folder: the Pipeline can't read a style sheet from inside a jar.
	 */
	private static File copyStyleSheet(File work) throws IOException {
		File dir = new File(work, "brailleify");
		dir.mkdirs();
		File stylesheet = new File(dir, STYLE_SHEET);
		try (java.io.InputStream in = ViaDaisyXml.class.getResourceAsStream(STYLE_SHEET_FOLDER + STYLE_SHEET)) {
			if (in == null) {
				throw new IOException("Missing resource: " + STYLE_SHEET_FOLDER + STYLE_SHEET);
			}
			Files.copy(in, stylesheet.toPath(), StandardCopyOption.REPLACE_EXISTING);
		}
		return stylesheet;
	}

	/** Makes {@code target} a copy of {@code from}: deletes what's in it, then copies. */
	private static void replaceContents(File target, File from) throws IOException {
		if (target.exists()) {
			try (Stream<Path> paths = Files.walk(target.toPath())) {
				for (Path p : (Iterable<Path>) paths.sorted(Comparator.reverseOrder())::iterator) {
					if (!p.equals(target.toPath())) {
						Files.delete(p);
					}
				}
			}
		}
		target.mkdirs();
		Path base = from.toPath();
		try (Stream<Path> paths = Files.walk(base)) {
			for (Path p : (Iterable<Path>) paths::iterator) {
				Path dest = target.toPath().resolve(base.relativize(p).toString());
				if (Files.isDirectory(p)) {
					Files.createDirectories(dest);
				} else {
					Files.copy(p, dest, StandardCopyOption.REPLACE_EXISTING);
				}
			}
		}
	}
}
