/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * The job-running code is based on luisterpunt-bulktool's main.java,
 * Copyright © 2024, 2025 Luisterpuntbibliotheek, GPL-3.0 or later.
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.transform.Source;
import javax.xml.transform.URIResolver;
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

/**
 * Runs DAISY Pipeline scripts (dtbook-to-pef, html-to-pef). Shared by the conversions.
 *
 * <p>Running a script has two steps, so a conversion can adjust things in between:
 * {@link #prepare} loads the script and sorts the options, and {@link #run} runs the job and
 * writes the PEF file.</p>
 *
 * <p>Options that the script doesn't have are passed as style sheet parameters if a style sheet
 * declares them, and otherwise left out. The conversion log starts with a report of this.</p>
 */
final class ScriptRunner {

	private static final long POLL_INTERVAL_MS = 250;
	private static final String STYLESHEET_PARAMETERS = "stylesheet-parameters";
	private static final String LINE_SPACING = "line-spacing";
	// Also writes a PDF of the braille, shown as ASCII braille (an option of dtbook-to-pef and html-to-pef).
	private static final String INCLUDE_PDF = "include-pdf";
	// One (name:value) entry of a style sheet parameters query; values may be quoted.
	private static final Pattern QUERY_ENTRY = Pattern.compile("\\(\\s*([^:()\\s]+)\\s*:\\s*((?:\"[^\"]*\"|'[^']*'|[^()])*?)\\s*\\)");

	private final ScriptRegistry scriptRegistry;
	private final JobFactory jobFactory;
	private final URIResolver uriResolver;
	private final DatatypeRegistry datatypeRegistry;
	private final String pipelineVersion;

	ScriptRunner(String pipelineVersion) {
		ClassLoader own = ScriptRunner.class.getClassLoader();
		this.scriptRegistry = first(ServiceLoader.load(ScriptRegistry.class, own), "ScriptRegistry");
		this.jobFactory = first(ServiceLoader.load(JobFactory.class, own), "JobFactory");
		// Used to find out which variables the braille style sheets declare.
		this.uriResolver = first(ServiceLoader.load(URIResolver.class, own), "URIResolver");
		this.datatypeRegistry = first(ServiceLoader.load(DatatypeRegistry.class, own), "DatatypeRegistry");
		this.pipelineVersion = pipelineVersion;
	}

	/** @return true if the Pipeline has the script */
	boolean hasScript(String scriptId) {
		return scriptRegistry.getScript(scriptId) != null;
	}

	/** A script with its options sorted by how they are passed to the Pipeline, ready to run. */
	static final class Prepared {
		final String scriptId;
		final Script script;
		final File stylesheet;
		final Map<String, String> scriptOptions = new LinkedHashMap<>();
		final Map<String, String> stylesheetParameters = new LinkedHashMap<>();
		final Map<String, String> unsupported = new LinkedHashMap<>();
		String checkFailed;
		/** What happened to double line spacing, for the log; a conversion may replace it. Null if not asked for. */
		String lineSpacingNote;

		private Prepared(String scriptId, Script script, File stylesheet) {
			this.scriptId = scriptId;
			this.script = script;
			this.stylesheet = stylesheet;
		}

		/** @return true if double line spacing was asked for and the style sheets support it */
		boolean doubleLineSpacing() {
			return "double".equals(stylesheetParameters.get(LINE_SPACING));
		}
	}

	/**
	 * Loads a script and sorts the options.
	 *
	 * @param scriptId the script
	 * @param stylesheet the braille style sheet to use instead of the script's default, may be null
	 * @param options the caller's options, may be null
	 */
	Prepared prepare(String scriptId, File stylesheet, Map<String, String> options) {
		Prepared prepared = new Prepared(scriptId, scriptRegistry.getScript(scriptId).load(), stylesheet);
		Set<String> variables;
		try {
			variables = styleSheetVariables(scriptId, stylesheet);
		} catch (Exception e) {
			// Can't check: pass everything the script doesn't know as style sheet parameters.
			variables = null;
			prepared.checkFailed = e.toString();
		}
		if (options != null) {
			for (Map.Entry<String, String> option : options.entrySet()) {
				String name = option.getKey();
				if (STYLESHEET_PARAMETERS.equals(name)) {
					for (Map.Entry<String, String> entry : parseQuery(option.getValue()).entrySet()) {
						addStyleSheetParameter(prepared, variables, entry.getKey(), entry.getValue());
					}
				} else if (prepared.script.getOption(name) != null) {
					prepared.scriptOptions.put(name, option.getValue());
				} else {
					addStyleSheetParameter(prepared, variables, name, option.getValue());
				}
			}
		}
		if (prepared.doubleLineSpacing()) {
			prepared.lineSpacingNote = "Double line spacing: passed to the Pipeline as a style sheet parameter";
		} else if ("double".equals(prepared.unsupported.get(LINE_SPACING))) {
			prepared.lineSpacingNote = "Double line spacing was asked for, but DAISY Pipeline " + pipelineVersion
					+ " doesn't support line-spacing for " + scriptId + ", so it wasn't applied";
		}
		return prepared;
	}

	/**
	 * Runs a prepared script, based on the job-running code in luisterpunt-bulktool's main.java.
	 *
	 * @param prepared the script
	 * @param source the script's input
	 * @param pef the PEF file to write; it is replaced if it exists
	 * @param log the conversion log
	 * @param out messages that also go to the conversion log
	 * @param jobMessages the job's own messages, which only go to the caller; may be null
	 * @param progress the progress from 0 to 1
	 */
	void run(Prepared prepared, File source, File pef, ConversionLog log, Consumer<String> out,
			Consumer<String> jobMessages, DoubleConsumer progress) throws IOException {
		for (String line : report(prepared)) {
			out.accept(line);
		}
		if (prepared.lineSpacingNote != null) {
			out.accept(prepared.lineSpacingNote);
		}
		// The job's own messages are in the Pipeline's log, so they only go to the caller.
		Consumer<String> jobOut = jobMessages != null ? jobMessages : m -> {};
		BoundScript.Builder script = new BoundScript.Builder(prepared.script)
				.withInput("source", source)
				.withOption("include-pef", "true");
		if (prepared.stylesheet != null) {
			script.withOption("stylesheet", prepared.stylesheet.toURI().toString());
		}
		for (Map.Entry<String, String> option : prepared.scriptOptions.entrySet()) {
			script.withOption(option.getKey(), option.getValue());
		}
		if (!prepared.stylesheetParameters.isEmpty()) {
			script.withOption(STYLESHEET_PARAMETERS, toQuery(prepared.stylesheetParameters));
		}
		Job job = runJob(script, log, jobOut, progress);
		try {
			Collection<JobResult> results = job.getResults().getResults("pef");
			if (results.isEmpty()) {
				throw new IOException("The conversion to braille produced no PEF file");
			}
			try (InputStream in = results.iterator().next().read()) {
				Files.copy(in, pef.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			if ("true".equals(prepared.scriptOptions.get(INCLUDE_PDF))) {
				savePdf(job, log, out);
			}
			if (prepared.doubleLineSpacing()) {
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

	/**
	 * Runs a job until it ends and adds the Pipeline's log to the conversion log. Throws if the job
	 * didn't succeed, or if the thread is interrupted (the user cancelled). The caller reads the
	 * results and closes the job.
	 */
	private Job runJob(BoundScript.Builder script, ConversionLog log, Consumer<String> jobOut, DoubleConsumer progress)
			throws IOException {
		com.google.common.base.Optional<Job> created = jobFactory.newJob(script.build()).build();
		if (!created.isPresent()) {
			throw new IOException("The DAISY Pipeline could not create a conversion job");
		}
		Job job = created.get();
		boolean ok = false;
		try {
			Thread runner = new Thread(job, "brailleify-pipeline-job");
			runner.setDaemon(true);
			runner.start();
			MessageAccessor accessor = job.getMonitor().getMessageAccessor();
			int last = -1;
			while (runner.isAlive()) {
				last = report(accessor, last, jobOut);
				try {
					progress.accept(accessor.getProgress().doubleValue());
				} catch (java.util.ConcurrentModificationException e) {
					// As in report(): try again at the next poll.
				}
				try {
					runner.join(POLL_INTERVAL_MS);
				} catch (InterruptedException e) {
					// Cancelled by the user. Ask the job to stop too; it stops at its next check, if
					// it has one, and its results are discarded either way.
					runner.interrupt();
					Thread.currentThread().interrupt();
					throw new IOException("The conversion was cancelled", e);
				}
			}
			report(accessor, last, jobOut);
			log.pipelineLog(job);
			if (job.getStatus() != Job.Status.SUCCESS) {
				StringBuilder errors = new StringBuilder();
				for (Message m : accessor.getErrors()) {
					errors.append("\n").append(m.getText());
				}
				throw new IOException("The conversion failed (" + job.getStatus() + ")." + errors);
			}
			ok = true;
			return job;
		} finally {
			if (!ok) {
				job.close();
			}
		}
	}

	/**
	 * Runs a script that takes a file and writes files (for example word-to-dtbook, which writes
	 * DAISY XML and its images), with the script's default options, and copies the results on one
	 * of its outputs into a folder, keeping their paths.
	 *
	 * @param scriptId the script
	 * @param source the file, passed as the script's {@code source}
	 * @param output the script's output with the results, for example {@code result}
	 * @param folder where to copy the results
	 * @return the copied files
	 */
	List<File> runToFolder(String scriptId, File source, String output, File folder, ConversionLog log,
			Consumer<String> jobMessages, DoubleConsumer progress) throws IOException {
		BoundScript.Builder script = new BoundScript.Builder(scriptRegistry.getScript(scriptId).load())
				.withInput("source", source);
		Job job = runJob(script, log, jobMessages != null ? jobMessages : m -> {}, progress);
		try {
			List<File> files = new ArrayList<>();
			for (JobResult r : job.getResults().getResults(output)) {
				File f = new File(folder, r.strip().getPath().getPath());
				f.getParentFile().mkdirs();
				try (InputStream in = r.read()) {
					Files.copy(in, f.toPath(), StandardCopyOption.REPLACE_EXISTING);
				}
				files.add(f);
			}
			progress.accept(1);
			return files;
		} finally {
			job.close();
		}
	}

	/**
	 * Saves the PDF the job wrote next to the source file, as {@code <name>.pdf}. If the job wrote
	 * several, they're saved as {@code <name>-1.pdf}, {@code <name>-2.pdf} and so on.
	 */
	private static void savePdf(Job job, ConversionLog log, Consumer<String> out) throws IOException {
		Collection<JobResult> pdfs = job.getResults().getResults("pdf");
		if (pdfs.isEmpty()) {
			out.accept("Warning: a PDF was asked for, but the conversion produced none.");
			return;
		}
		int n = 0;
		for (JobResult pdf : pdfs) {
			n++;
			byte[] bytes;
			try (InputStream in = pdf.read()) {
				bytes = in.readAllBytes();
			}
			File saved = log.saveNextToSource(pdfs.size() == 1 ? ".pdf" : "-" + n + ".pdf", bytes);
			out.accept("PDF (ASCII braille): " + saved);
		}
	}

	/** Passes on the job's new messages, except debug and trace messages. Returns the last sequence number seen. */
	private static int report(MessageAccessor accessor, int last, Consumer<String> out) {
		List<Message> messages;
		try {
			// Copied first: the job adds messages from its own thread, and the Pipeline's list
			// isn't safe to read while that happens.
			messages = new ArrayList<>(accessor.createFilter().greaterThan(last).getMessages());
		} catch (java.util.ConcurrentModificationException e) {
			// Read at the same moment as the job added one. Try again at the next poll; after the
			// job has ended, all messages are read once more.
			return last;
		}
		for (Message m : messages) {
			if (m.getLevel() != Message.Level.DEBUG && m.getLevel() != Message.Level.TRACE && m.getText() != null) {
				out.accept(m.getText());
			}
			last = Math.max(last, m.getSequence());
		}
		return last;
	}

	private static void addStyleSheetParameter(Prepared prepared, Set<String> variables, String name, String value) {
		if (variables == null || variables.contains(name)) {
			prepared.stylesheetParameters.put(name, value);
		} else {
			prepared.unsupported.put(name, value);
		}
	}

	/**
	 * The variables declared in the script's default braille style sheet and in the given style
	 * sheet, if any.
	 */
	private Set<String> styleSheetVariables(String scriptId, File stylesheet) throws IOException {
		List<Source> sources = new ArrayList<>();
		// The default style sheet of the script's module (css/default.scss in its jar).
		for (URL url : Collections.list(ScriptRunner.class.getClassLoader().getResources("css/default.scss"))) {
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
	private List<String> report(Prepared prepared) {
		List<String> lines = new ArrayList<>();
		lines.add("Produced by DAISY Pipeline " + pipelineVersion + ", script " + prepared.scriptId + " "
				+ prepared.script.getVersion());
		if (prepared.stylesheet != null) {
			// Statped's braille.scss for XHTML books (HtmlToPef), or the simple version of it for
			// Word and ODT documents (ViaDaisyXml).
			String origin = ViaDaisyXml.STYLE_SHEET.equals(prepared.stylesheet.getName())
					? "a simple version of Statped's, for Word and ODT documents" : "Statped";
			lines.add("Style sheet: " + prepared.stylesheet.getName() + " (" + origin + ")");
		}
		lines.add("Script options: " + describe(prepared.scriptOptions));
		lines.add("Style sheet parameters: " + describe(prepared.stylesheetParameters));
		if (prepared.checkFailed != null) {
			lines.add("Warning: could not check which options the style sheets support (" + prepared.checkFailed
					+ "); all of them were passed on.");
		}
		if (prepared.unsupported.isEmpty()) {
			lines.add("Not supported: none");
		} else {
			lines.add("Not supported (left out): " + describe(prepared.unsupported) + ". These are neither options of "
					+ prepared.scriptId + " nor variables of its style sheets in DAISY Pipeline " + pipelineVersion + ".");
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
}
