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
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.function.Consumer;

import org.daisy.pipeline.job.Job;

/**
 * The conversion log: what Brailleify did (including the report of the options), the result,
 * any error, and then the Pipeline's own log for the job.
 *
 * <p>It's saved next to the source file as {@code <name>.conversion.log}, replacing the log of
 * the previous conversion of the same file. If that folder isn't writable, it's saved in the
 * Pipeline's log folder (org.daisy.pipeline.logdir) with the time in its name. Other files
 * written with the conversion, such as the PDF, are saved the same way
 * ({@link #saveNextToSource}).</p>
 */
final class ConversionLog {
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

	/** Adds a job's log. A conversion can run several jobs (Word: word-to-dtbook, then dtbook-to-pef). */
	void pipelineLog(Job job) {
		String text;
		try {
			text = new String(Files.readAllBytes(new File(job.getLogFile()).toPath()), StandardCharsets.UTF_8);
		} catch (Exception e) {
			text = "(The Pipeline's log could not be read: " + e.getMessage() + ")";
		}
		String heading = "--- Job: " + job.getScript().getId() + " ---" + System.lineSeparator();
		pipelineLog = (pipelineLog == null ? "" : pipelineLog + System.lineSeparator()) + heading + text;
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
			StringWriter trace = new StringWriter();
			error.printStackTrace(new PrintWriter(trace));
			text.append(nl).append("===== Error =====").append(nl).append(trace);
		}
		text.append(nl).append("===== DAISY Pipeline log =====").append(nl)
			.append(pipelineLog != null ? pipelineLog : "(The Pipeline didn't run.)").append(nl);
		return saveNextToSource(".conversion.log", text.toString().getBytes(StandardCharsets.UTF_8));
	}

	/**
	 * Saves a file next to the source file as {@code <name><suffix>}, replacing the one from the
	 * previous conversion. If that folder isn't writable, it's saved in the Pipeline's log folder
	 * with the time in its name.
	 *
	 * @param suffix for example {@code ".pdf"}
	 * @param bytes the contents
	 * @return the file
	 */
	File saveNextToSource(String suffix, byte[] bytes) throws IOException {
		String base = source.getName().replaceAll("\\.[^.]*$", "");
		File nextToSource = new File(source.getParentFile(), base + suffix);
		try {
			Files.write(nextToSource.toPath(), bytes);
			return nextToSource;
		} catch (IOException | SecurityException e) {
			String dir = System.getProperty("org.daisy.pipeline.logdir", System.getProperty("java.io.tmpdir"));
			File folder = new File(dir);
			folder.mkdirs();
			String stamp = new SimpleDateFormat("yyyyMMdd-HHmmss").format(new Date());
			File fallback = new File(folder, base + "-" + stamp + suffix);
			Files.write(fallback.toPath(), bytes);
			return fallback;
		}
	}
}
