/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * The job-running code is based on luisterpunt-bulktool's main.java,
 * Copyright © 2024, 2025 Luisterpuntbibliotheek, GPL-3.0 or later.
 * The HTML route follows llsynit/bok_to_pef (prepare_for_pef.py and bok_to_pef.py).
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

import javax.xml.transform.Source;
import javax.xml.transform.Templates;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.URIResolver;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

import org.daisy.common.messaging.Message;
import org.daisy.common.messaging.MessageAccessor;
import org.daisy.pipeline.css.CssAnalyzer;
import org.daisy.pipeline.css.Medium;
import org.daisy.pipeline.datatypes.DatatypeRegistry;
import org.daisy.pipeline.job.Job;
import org.daisy.pipeline.job.JobFactory;
import org.daisy.pipeline.job.JobResult;
import org.daisy.pipeline.script.BoundScript;
import org.daisy.pipeline.script.Script;
import org.daisy.pipeline.script.ScriptRegistry;

import com.versusoft.packages.ooo.odt2daisy.Odt2Daisy;

/**
 * Converts documents to PEF with the DAISY Pipeline.
 *
 * <ul>
 * <li>ODT, the way luisterpunt-bulktool does: odt2daisy turns the ODT into DAISY XML (DTBook), and
 * the Pipeline's dtbook-to-pef script turns that into PEF.</li>
 * <li>HTML (XHTML), the way Statped's bok_to_pef does: four "prepare for braille" stylesheets, each
 * followed by a clean-up, then the Pipeline's html-to-pef script with Statped's braille style
 * sheet.</li>
 * </ul>
 *
 * <p>Brailleify loads this class, the Pipeline and odt2daisy in a class loader of their own,
 * because the Pipeline bundles its own versions of Dotify and braille-utils. The public methods
 * therefore only use JDK types. Create one instance and reuse it: the Pipeline stays loaded, so
 * later conversions are faster.</p>
 */
public final class PipelineConverter {

	/** Converts ODT through DAISY XML (dtbook-to-pef). */
	public static final String ODT = "odt";
	/** Converts HTML with Statped's preparation (html-to-pef). */
	public static final String HTML = "html";

	private static final long POLL_INTERVAL_MS = 250;
	private static final String STATPED = "statped/";
	private static final String STATPED_STYLE_SHEET = "braille.scss";
	private static final List<String> STATPED_STEPS = Arrays.asList(
			"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl");
	private static final String STATPED_CLEAN_UP = "post-processing.xsl";
	// The rule Brailleify adds to the working copy of braille.scss for double line spacing (see the file).
	private static final String DOUBLE_LINE_SPACING_STYLE_SHEET = "double-line-spacing.scss";
	private static final List<String> STATPED_FILES = Arrays.asList(
			"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl",
			STATPED_CLEAN_UP, STATPED_STYLE_SHEET, DOUBLE_LINE_SPACING_STYLE_SHEET);
	private static final String LINE_SPACING = "line-spacing";
	// Options that insert-boilerplate.xsl also takes, so the title page matches the page size.
	private static final List<String> BOILERPLATE_PARAMETERS = Arrays.asList("page-width", "page-height");

	private static final String STYLESHEET_PARAMETERS = "stylesheet-parameters";
	// One (name:value) entry of a style sheet parameters query; values may be quoted.
	private static final Pattern QUERY_ENTRY = Pattern.compile("\\(\\s*([^:()\\s]+)\\s*:\\s*((?:\"[^\"]*\"|'[^']*'|[^()])*?)\\s*\\)");

	private final ScriptRegistry scriptRegistry;
	private final JobFactory jobFactory;
	private final TransformerFactory transformerFactory;
	private final URIResolver uriResolver;
	private final DatatypeRegistry datatypeRegistry;
	private final String pipelineVersion;

	/**
	 * Starts the DAISY Pipeline.
	 */
	public PipelineConverter() {
		ClassLoader own = PipelineConverter.class.getClassLoader();
		this.scriptRegistry = first(ServiceLoader.load(ScriptRegistry.class, own), "ScriptRegistry");
		this.jobFactory = first(ServiceLoader.load(JobFactory.class, own), "JobFactory");
		for (String script : new String[] {"dtbook-to-pef", "html-to-pef"}) {
			if (scriptRegistry.getScript(script) == null) {
				throw new IllegalStateException("The DAISY Pipeline has no " + script + " script");
			}
		}
		// The prepare-for-braille stylesheets are XSLT 2.0, so use the Pipeline's Saxon.
		this.transformerFactory = TransformerFactory.newInstance("net.sf.saxon.TransformerFactoryImpl", own);
		// Used to find out which variables the braille style sheets declare.
		this.uriResolver = first(ServiceLoader.load(URIResolver.class, own), "URIResolver");
		this.datatypeRegistry = first(ServiceLoader.load(DatatypeRegistry.class, own), "DatatypeRegistry");
		this.pipelineVersion = readPipelineVersion();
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
	 * @param route {@link #ODT} or {@link #HTML}
	 * @param source the document
	 * @param pef the PEF file to write; it is replaced if it exists
	 * @param options options for the Pipeline script (dtbook-to-pef for ODT, html-to-pef for HTML),
	 *        for example {@code page-width}, {@code page-height} and {@code stylesheet-parameters}
	 * @param messages receives the conversion's progress messages, may be null
	 * @param progress receives the progress from 0 to 1, may be null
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
			if (ODT.equals(route)) {
				out.accept("Converting " + source.getName() + " to DAISY XML (odt2daisy)");
				File dtbook = toDtbook(source.getAbsoluteFile(), work);
				prog.accept(0.2);
				out.accept("Converting DAISY XML to braille");
				runScript("dtbook-to-pef", log, dtbook, null, null, pef, options, out, messages, p -> prog.accept(0.2 + 0.8 * p));
			} else if (HTML.equals(route)) {
				File styles = copyStatpedFiles(work);
				File prepared = prepareForBraille(source.getAbsoluteFile(), work, styles, options, out);
				prog.accept(0.2);
				out.accept("Converting HTML to braille");
				runScript("html-to-pef", log, prepared, new File(styles, STATPED_STYLE_SHEET),
						new File(styles, DOUBLE_LINE_SPACING_STYLE_SHEET), pef, options, out, messages,
						p -> prog.accept(0.2 + 0.8 * p));
			} else {
				throw new IllegalArgumentException("Unknown conversion: " + route);
			}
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
			if (work != null) {
				deleteRecursively(work);
			}
		}
	}

	private static void report(Consumer<String> messages, String line) {
		if (messages != null) {
			messages.accept(line);
		}
	}

	/** ODT to DTBook, as in luisterpunt-bulktool's odt2daisy.java. */
	private static File toDtbook(File odt, File work) throws IOException {
		File dtbook = new File(work, odt.getName().replaceAll("\\.[^.]*$", "") + ".xml");
		File images = new File(work, "images");
		images.mkdirs();
		// odt2daisy changes the JVM's default locale while it runs, and doesn't restore it if it
		// fails. That would also change Brailleify's language, so restore it here in every case.
		Locale locale = Locale.getDefault();
		try {
			Odt2Daisy odt2daisy = new Odt2Daisy(odt.getPath());
			odt2daisy.init();
			odt2daisy.setUidParam("no-uid");
			odt2daisy.setWriteCSSParam(false);
			odt2daisy.paginationProcessing();
			odt2daisy.correctionProcessing();
			odt2daisy.convertAsDTBook(dtbook.getPath(), images.getName());
			if (!new Odt2Daisy(null).validateDTD(dtbook.getPath())) {
				throw new IOException("The ODT file was converted to invalid DAISY XML");
			}
		} catch (IOException e) {
			throw e;
		} catch (Exception e) {
			throw new IOException("Could not convert " + odt.getName() + " to DAISY XML: " + e.getMessage(), e);
		} finally {
			Locale.setDefault(locale);
		}
		return dtbook;
	}

	/**
	 * Copies Statped's stylesheets and braille style sheet to a folder. The Pipeline can't read
	 * the style sheet from inside a jar.
	 */
	private static File copyStatpedFiles(File work) throws IOException {
		File dir = new File(work, "statped");
		dir.mkdirs();
		for (String name : STATPED_FILES) {
			try (InputStream in = PipelineConverter.class.getResourceAsStream(STATPED + name)) {
				if (in == null) {
					throw new IOException("Missing resource: " + STATPED + name);
				}
				Files.copy(in, new File(dir, name).toPath());
			}
		}
		return dir;
	}

	/**
	 * Runs Statped's prepare-for-braille stylesheets, each followed by the clean-up, as
	 * bok_to_pef's prepare_for_pef.py does.
	 */
	private File prepareForBraille(File html, File work, File styles, Map<String, String> options,
			Consumer<String> out) throws IOException {
		Templates cleanUp = compile(new File(styles, STATPED_CLEAN_UP));
		File current = html;
		int step = 0;
		for (String name : STATPED_STEPS) {
			step++;
			out.accept("Preparing for braille (" + step + "/" + STATPED_STEPS.size() + "): " + name);
			File transformed = new File(work, "step-" + step + ".xhtml");
			Transformer transformer = newTransformer(compile(new File(styles, name)));
			if ("insert-boilerplate.xsl".equals(name) && options != null) {
				for (String parameter : BOILERPLATE_PARAMETERS) {
					if (options.containsKey(parameter)) {
						transformer.setParameter(parameter, options.get(parameter));
					}
				}
			}
			transform(transformer, current, transformed, name);
			File cleaned = new File(work, "step-" + step + "-cleaned.xhtml");
			transform(newTransformer(cleanUp), transformed, cleaned, STATPED_CLEAN_UP);
			current = cleaned;
		}
		// Keep the original name: the Pipeline uses it for the PEF's file name.
		File prepared = new File(work, html.getName().replaceAll("\\.[^.]*$", "") + ".xhtml");
		Files.copy(current.toPath(), prepared.toPath(), StandardCopyOption.REPLACE_EXISTING);
		return prepared;
	}

	private Templates compile(File stylesheet) throws IOException {
		try {
			return transformerFactory.newTemplates(new StreamSource(stylesheet));
		} catch (TransformerException e) {
			throw new IOException("Could not load " + stylesheet.getName() + ": " + e.getMessageAndLocation(), e);
		}
	}

	private static Transformer newTransformer(Templates templates) throws IOException {
		try {
			return templates.newTransformer();
		} catch (TransformerException e) {
			throw new IOException("Could not start an XSLT transformation: " + e.getMessage(), e);
		}
	}

	private static void transform(Transformer transformer, File input, File output, String name) throws IOException {
		try {
			transformer.transform(new StreamSource(input), new StreamResult(output));
		} catch (TransformerException e) {
			// The first step reads the source file itself.
			String hint = input.getName().startsWith("step-") ? "" : " The HTML file must be well-formed XHTML.";
			throw new IOException("Preparing for braille failed in " + name + ": " + e.getMessageAndLocation() + hint, e);
		}
	}

	/**
	 * Runs a Pipeline script, based on the job-running code in luisterpunt-bulktool's main.java.
	 * Options that the script doesn't have are passed as style sheet parameters if a style sheet
	 * declares them, and otherwise left out. The conversion log starts with a report of this.
	 */
	private void runScript(String scriptId, ConversionLog log, File source, File stylesheet,
			File doubleLineSpacingStylesheet, File pef, Map<String, String> options, Consumer<String> out,
			Consumer<String> jobMessages, DoubleConsumer progress) throws IOException {
		Script loaded = scriptRegistry.getScript(scriptId).load();
		Resolved resolved = resolveOptions(scriptId, loaded, stylesheet, options);
		// Double line spacing: only when it's passed as a parameter and the Pipeline supports it.
		// Then the rule that makes it start with the first table of contents is added to the
		// working copy of braille.scss (a temporary file) for this conversion only.
		boolean doubleLineSpacing = "double".equals(resolved.stylesheetParameters.get(LINE_SPACING));
		List<String> lineSpacingNotes = new ArrayList<>();
		if (doubleLineSpacing && doubleLineSpacingStylesheet != null && stylesheet != null) {
			byte[] rule = Files.readAllBytes(doubleLineSpacingStylesheet.toPath());
			String text = new String(rule, StandardCharsets.UTF_8).replaceFirst("^@charset \"UTF-8\";\\s*", "");
			Files.write(stylesheet.toPath(), (System.lineSeparator() + text).getBytes(StandardCharsets.UTF_8),
					java.nio.file.StandardOpenOption.APPEND);
			lineSpacingNotes.add("Double line spacing: starts with the first table of contents, title page unchanged (for this conversion, "
					+ "the rule in " + doubleLineSpacingStylesheet.getName() + " was added to a working copy of "
					+ stylesheet.getName() + "; the original is unchanged)");
		} else if (doubleLineSpacing) {
			lineSpacingNotes.add("Double line spacing: passed to the Pipeline as a style sheet parameter");
		} else if ("double".equals(resolved.unsupported.get(LINE_SPACING))) {
			lineSpacingNotes.add("Double line spacing was asked for, but DAISY Pipeline " + pipelineVersion
					+ " doesn't support line-spacing for " + scriptId + ", so it wasn't applied");
		}
		for (String line : report(scriptId, loaded, stylesheet, resolved)) {
			out.accept(line);
		}
		for (String line : lineSpacingNotes) {
			out.accept(line);
		}
		// The job's own messages are in the Pipeline's log, so they only go to the caller.
		Consumer<String> jobOut = jobMessages != null ? jobMessages : m -> {};
		BoundScript.Builder script = new BoundScript.Builder(loaded)
				.withInput("source", source)
				.withOption("include-pef", "true");
		if (stylesheet != null) {
			script.withOption("stylesheet", stylesheet.toURI().toString());
		}
		for (Map.Entry<String, String> option : resolved.scriptOptions.entrySet()) {
			script.withOption(option.getKey(), option.getValue());
		}
		if (!resolved.stylesheetParameters.isEmpty()) {
			script.withOption(STYLESHEET_PARAMETERS, toQuery(resolved.stylesheetParameters));
		}
		com.google.common.base.Optional<Job> created = jobFactory.newJob(script.build()).build();
		if (!created.isPresent()) {
			throw new IOException("The DAISY Pipeline could not create a conversion job");
		}
		Job job = created.get();
		try {
			Thread runner = new Thread(job, "brailleify-pipeline-job");
			runner.setDaemon(true);
			runner.start();
			MessageAccessor accessor = job.getMonitor().getMessageAccessor();
			int last = -1;
			while (runner.isAlive()) {
				last = report(accessor, last, jobOut);
				progress.accept(accessor.getProgress().doubleValue());
				try {
					runner.join(POLL_INTERVAL_MS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IOException("The conversion was interrupted", e);
				}
			}
			report(accessor, last, jobOut);
			log.pipelineLog(job);
			if (job.getStatus() != Job.Status.SUCCESS) {
				StringBuilder errors = new StringBuilder();
				for (Message m : accessor.getErrors()) {
					errors.append("\n").append(m.getText());
				}
				throw new IOException("The conversion to braille failed (" + job.getStatus() + ")." + errors);
			}
			Collection<JobResult> results = job.getResults().getResults("pef");
			if (results.isEmpty()) {
				throw new IOException("The conversion to braille produced no PEF file");
			}
			try (InputStream in = results.iterator().next().read()) {
				Files.copy(in, pef.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			if (doubleLineSpacing) {
				// In PEF, double spacing is rowgap="4" on the rows (one empty row after each).
				String written = new String(Files.readAllBytes(pef.toPath()), StandardCharsets.UTF_8);
				if (!written.contains("<row rowgap=\"4\"")) {
					out.accept("Warning: double line spacing was asked for, but the PEF file has no double-spaced rows."
							+ " DAISY Pipeline " + pipelineVersion + " may not support it for this document.");
				}
			}
			progress.accept(1);
		} finally {
			job.close();
		}
	}

	/** Passes on the job's new messages, except debug and trace messages. Returns the last sequence number seen. */
	private static int report(MessageAccessor accessor, int last, Consumer<String> out) {
		for (Message m : accessor.createFilter().greaterThan(last).getMessages()) {
			if (m.getLevel() != Message.Level.DEBUG && m.getLevel() != Message.Level.TRACE && m.getText() != null) {
				out.accept(m.getText());
			}
			last = Math.max(last, m.getSequence());
		}
		return last;
	}

	/**
	 * The conversion log: what Brailleify did (including the report of the options), the result,
	 * any error, and then the Pipeline's own log for the job.
	 *
	 * <p>It's saved next to the source file as {@code <name>.conversion.log}, replacing the log of
	 * the previous conversion of the same file. If that folder isn't writable, it's saved in the
	 * Pipeline's log folder (org.daisy.pipeline.logdir) with the time in its name.</p>
	 */
	private static final class ConversionLog {
		private final File source;
		private final String pipelineVersion;
		private final List<String> lines = new ArrayList<>();
		private final String started = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date());
		private String result;
		private Throwable error;
		private String pipelineLog;

		ConversionLog(File source, String pipelineVersion) {
			this.source = source;
			this.pipelineVersion = pipelineVersion;
		}

		List<String> header() {
			return Arrays.asList(
					"Brailleify conversion of " + source.getName(),
					"Source: " + source,
					"Started: " + started,
					"DAISY Pipeline: " + pipelineVersion);
		}

		/** Passes lines on, and keeps them for the log. */
		Consumer<String> tee(Consumer<String> next) {
			return line -> {
				lines.add(line);
				next.accept(line);
			};
		}

		void pipelineLog(Job job) {
			try {
				pipelineLog = new String(Files.readAllBytes(new File(job.getLogFile()).toPath()), StandardCharsets.UTF_8);
			} catch (Exception e) {
				pipelineLog = "(The Pipeline's log could not be read: " + e.getMessage() + ")";
			}
		}

		void succeeded(File pef) {
			result = "Result: SUCCESS, PEF file written (" + pef.length() + " bytes)";
		}

		void failed(Throwable e) {
			error = e;
			result = "Result: FAILED: " + e.getMessage();
		}

		File writeQuietly() {
			try {
				return write();
			} catch (IOException e) {
				return null;
			}
		}

		File write() throws IOException {
			StringBuilder text = new StringBuilder();
			String nl = System.lineSeparator();
			for (String line : lines) {
				text.append(line).append(nl);
			}
			if (result != null) {
				text.append(nl).append(result).append(nl);
			}
			if (error != null) {
				java.io.StringWriter trace = new java.io.StringWriter();
				error.printStackTrace(new java.io.PrintWriter(trace));
				text.append(nl).append("===== Error =====").append(nl).append(trace);
			}
			text.append(nl).append("===== DAISY Pipeline log =====").append(nl)
				.append(pipelineLog != null ? pipelineLog : "(The Pipeline didn't run.)").append(nl);
			byte[] bytes = text.toString().getBytes(StandardCharsets.UTF_8);
			String base = source.getName().replaceAll("\\.[^.]*$", "");
			File nextToSource = new File(source.getParentFile(), base + ".conversion.log");
			try {
				Files.write(nextToSource.toPath(), bytes);
				return nextToSource;
			} catch (IOException | SecurityException e) {
				String dir = System.getProperty("org.daisy.pipeline.logdir", System.getProperty("java.io.tmpdir"));
				File folder = new File(dir);
				folder.mkdirs();
				String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
				File fallback = new File(folder, base + "-" + stamp + ".conversion.log");
				Files.write(fallback.toPath(), bytes);
				return fallback;
			}
		}
	}

	/** The options sorted by how they are passed to the Pipeline. */
	private static final class Resolved {
		final Map<String, String> scriptOptions = new LinkedHashMap<>();
		final Map<String, String> stylesheetParameters = new LinkedHashMap<>();
		final Map<String, String> unsupported = new LinkedHashMap<>();
		String checkFailed;
	}

	private Resolved resolveOptions(String scriptId, Script script, File stylesheet, Map<String, String> options) {
		Resolved resolved = new Resolved();
		Set<String> variables;
		try {
			variables = styleSheetVariables(scriptId, stylesheet);
		} catch (Exception e) {
			// Can't check: pass everything the script doesn't know as style sheet parameters.
			variables = null;
			resolved.checkFailed = e.toString();
		}
		if (options == null) {
			return resolved;
		}
		for (Map.Entry<String, String> option : options.entrySet()) {
			String name = option.getKey();
			if (STYLESHEET_PARAMETERS.equals(name)) {
				for (Map.Entry<String, String> entry : parseQuery(option.getValue()).entrySet()) {
					addStyleSheetParameter(resolved, variables, entry.getKey(), entry.getValue());
				}
			} else if (script.getOption(name) != null) {
				resolved.scriptOptions.put(name, option.getValue());
			} else {
				addStyleSheetParameter(resolved, variables, name, option.getValue());
			}
		}
		return resolved;
	}

	private static void addStyleSheetParameter(Resolved resolved, Set<String> variables, String name, String value) {
		if (variables == null || variables.contains(name)) {
			resolved.stylesheetParameters.put(name, value);
		} else {
			resolved.unsupported.put(name, value);
		}
	}

	/**
	 * The variables declared in the script's default braille style sheet and in the given style
	 * sheet, if any.
	 */
	private Set<String> styleSheetVariables(String scriptId, File stylesheet) throws IOException {
		List<Source> sources = new ArrayList<>();
		// The default style sheet of the script's module (css/default.scss in its jar).
		for (URL url : Collections.list(PipelineConverter.class.getClassLoader().getResources("css/default.scss"))) {
			if (url.toString().contains("/" + scriptId + "-")) {
				sources.add(new StreamSource(url.openStream(), url.toString()));
			}
		}
		if (stylesheet != null) {
			sources.add(new StreamSource(Files.newInputStream(stylesheet.toPath()), stylesheet.toURI().toString()));
		}
		Set<String> names = new LinkedHashSet<>();
		for (Source source : sources) {
			for (CssAnalyzer.SassVariable v : new CssAnalyzer(Medium.EMBOSSED, uriResolver, datatypeRegistry)
					.analyze(Collections.singletonList(source), null).getVariables()) {
				names.add(v.getName());
			}
		}
		return names;
	}

	private static Map<String, String> parseQuery(String query) {
		Map<String, String> entries = new LinkedHashMap<>();
		if (query != null) {
			Matcher m = QUERY_ENTRY.matcher(query);
			while (m.find()) {
				entries.put(m.group(1), m.group(2));
			}
		}
		return entries;
	}

	private static String toQuery(Map<String, String> entries) {
		StringBuilder query = new StringBuilder();
		for (Map.Entry<String, String> e : entries.entrySet()) {
			query.append('(').append(e.getKey()).append(':').append(e.getValue()).append(')');
		}
		return query.toString();
	}

	/** The report at the start of the conversion log. */
	private List<String> report(String scriptId, Script script, File stylesheet, Resolved resolved) {
		List<String> lines = new ArrayList<>();
		lines.add("Produced by DAISY Pipeline " + pipelineVersion + ", script " + scriptId + " " + script.getVersion());
		if (stylesheet != null) {
			lines.add("Style sheet: " + stylesheet.getName() + " (Statped)");
		}
		lines.add("Script options: " + describe(resolved.scriptOptions));
		lines.add("Style sheet parameters: " + describe(resolved.stylesheetParameters));
		if (resolved.checkFailed != null) {
			lines.add("Warning: could not check which options the style sheets support (" + resolved.checkFailed
					+ "); all of them were passed on.");
		}
		if (resolved.unsupported.isEmpty()) {
			lines.add("Not supported: none");
		} else {
			lines.add("Not supported (left out): " + describe(resolved.unsupported) + ". These are neither options of "
					+ scriptId + " nor variables of its style sheets in DAISY Pipeline " + pipelineVersion + ".");
		}
		return lines;
	}

	private static String describe(Map<String, String> values) {
		if (values.isEmpty()) {
			return "none";
		}
		StringBuilder text = new StringBuilder();
		for (Map.Entry<String, String> e : values.entrySet()) {
			if (text.length() > 0) {
				text.append(", ");
			}
			text.append(e.getKey()).append('=').append(e.getValue());
		}
		return text.toString();
	}

	private static <T> T first(Iterable<T> services, String name) {
		Iterator<T> i = services.iterator();
		if (!i.hasNext()) {
			throw new IllegalStateException("The DAISY Pipeline's " + name + " was not found");
		}
		return i.next();
	}

	private static void deleteRecursively(File dir) {
		try (Stream<java.nio.file.Path> paths = Files.walk(dir.toPath())) {
			paths.sorted(Comparator.reverseOrder()).map(java.nio.file.Path::toFile).forEach(File::delete);
		} catch (IOException e) {
			// Temporary files only.
		}
	}
}
