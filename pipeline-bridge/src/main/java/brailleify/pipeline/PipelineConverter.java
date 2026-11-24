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
	private static final List<String> STATPED_FILES = Arrays.asList(
			"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl",
			STATPED_CLEAN_UP, STATPED_STYLE_SHEET);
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
	 * @return the conversion log, a temporary file
	 * @throws IOException if the conversion fails. The message includes the errors reported by the
	 *         Pipeline and the location of the log.
	 */
	public synchronized File convert(String route, File source, File pef, Map<String, String> options,
			Consumer<String> messages, DoubleConsumer progress) throws IOException {
		Consumer<String> out = messages != null ? messages : m -> {};
		DoubleConsumer prog = progress != null ? progress : p -> {};
		if (!source.isFile()) {
			throw new IOException("File not found: " + source);
		}
		File work = Files.createTempDirectory("brailleify-convert").toFile();
		Thread thread = Thread.currentThread();
		ClassLoader oldContext = thread.getContextClassLoader();
		thread.setContextClassLoader(PipelineConverter.class.getClassLoader());
		try {
			prog.accept(0);
			if (ODT.equals(route)) {
				out.accept("Converting " + source.getName() + " to DAISY XML");
				File dtbook = toDtbook(source.getAbsoluteFile(), work);
				prog.accept(0.2);
				out.accept("Converting DAISY XML to braille");
				return runScript("dtbook-to-pef", source, dtbook, null, pef, options, out, p -> prog.accept(0.2 + 0.8 * p));
			} else if (HTML.equals(route)) {
				File styles = copyStatpedFiles(work);
				File prepared = prepareForBraille(source.getAbsoluteFile(), work, styles, options, out);
				prog.accept(0.2);
				out.accept("Converting HTML to braille");
				return runScript("html-to-pef", source, prepared, new File(styles, STATPED_STYLE_SHEET), pef, options, out,
						p -> prog.accept(0.2 + 0.8 * p));
			} else {
				throw new IllegalArgumentException("Unknown conversion: " + route);
			}
		} finally {
			thread.setContextClassLoader(oldContext);
			deleteRecursively(work);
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
			String hint = input.getName().endsWith(".html") || input.getName().endsWith(".htm")
					? " The HTML file must be well-formed XHTML." : "";
			throw new IOException("Preparing for braille failed in " + name + ": " + e.getMessageAndLocation() + hint, e);
		}
	}

	/**
	 * Runs a Pipeline script, based on the job-running code in luisterpunt-bulktool's main.java.
	 * Options that the script doesn't have are passed as style sheet parameters if a style sheet
	 * declares them, and otherwise left out. The conversion log starts with a report of this.
	 */
	private File runScript(String scriptId, File original, File source, File stylesheet, File pef,
			Map<String, String> options, Consumer<String> out, DoubleConsumer progress) throws IOException {
		Script loaded = scriptRegistry.getScript(scriptId).load();
		Resolved resolved = resolveOptions(scriptId, loaded, stylesheet, options);
		List<String> report = report(original, scriptId, loaded, stylesheet, resolved);
		for (String line : report) {
			out.accept(line);
		}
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
				last = report(accessor, last, out);
				progress.accept(accessor.getProgress().doubleValue());
				try {
					runner.join(POLL_INTERVAL_MS);
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IOException("The conversion was interrupted", e);
				}
			}
			report(accessor, last, out);
			File log = writeLog(original, report, job);
			out.accept("Conversion log: " + log);
			if (job.getStatus() != Job.Status.SUCCESS) {
				StringBuilder errors = new StringBuilder();
				for (Message m : accessor.getErrors()) {
					errors.append("\n").append(m.getText());
				}
				throw new IOException("The conversion to braille failed (" + job.getStatus() + ")." + errors
						+ (log != null ? "\nLog: " + log : ""));
			}
			Collection<JobResult> results = job.getResults().getResults("pef");
			if (results.isEmpty()) {
				throw new IOException("The conversion to braille produced no PEF file");
			}
			try (InputStream in = results.iterator().next().read()) {
				Files.copy(in, pef.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			progress.accept(1);
			return log;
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
	 * Writes the conversion log: Brailleify's report, then the Pipeline's log for the job. It's
	 * saved in the Pipeline's log folder (org.daisy.pipeline.logdir), named after the source file.
	 */
	private static File writeLog(File original, List<String> report, Job job) throws IOException {
		String dir = System.getProperty("org.daisy.pipeline.logdir", System.getProperty("java.io.tmpdir"));
		File folder = new File(dir);
		folder.mkdirs();
		String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
		File log = new File(folder, original.getName().replaceAll("\\.[^.]*$", "") + "-" + stamp + ".log");
		StringBuilder text = new StringBuilder();
		for (String line : report) {
			text.append(line).append(System.lineSeparator());
		}
		text.append(System.lineSeparator()).append("===== DAISY Pipeline log =====").append(System.lineSeparator());
		try {
			text.append(new String(Files.readAllBytes(new File(job.getLogFile()).toPath()), StandardCharsets.UTF_8));
		} catch (Exception e) {
			text.append("(The Pipeline's log could not be read: ").append(e.getMessage()).append(")");
		}
		Files.write(log.toPath(), text.toString().getBytes(StandardCharsets.UTF_8));
		return log;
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
	private List<String> report(File original, String scriptId, Script script, File stylesheet, Resolved resolved) {
		List<String> lines = new ArrayList<>();
		lines.add("Brailleify conversion of " + original.getName());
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
