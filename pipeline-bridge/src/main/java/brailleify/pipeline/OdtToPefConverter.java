/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Based on the job-running code in luisterpunt-bulktool's main.java,
 * Copyright © 2024, 2025 Luisterpuntbibliotheek, GPL-3.0 or later.
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Collection;
import java.util.Comparator;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.stream.Stream;

import org.daisy.common.messaging.Message;
import org.daisy.common.messaging.MessageAccessor;
import org.daisy.pipeline.job.Job;
import org.daisy.pipeline.job.JobFactory;
import org.daisy.pipeline.job.JobResult;
import org.daisy.pipeline.script.BoundScript;
import org.daisy.pipeline.script.ScriptRegistry;

import com.versusoft.packages.ooo.odt2daisy.Odt2Daisy;

/**
 * Converts OpenDocument Text (.odt) to PEF, the way luisterpunt-bulktool does: odt2daisy turns the
 * ODT into DAISY XML (DTBook), and the DAISY Pipeline's dtbook-to-pef script turns that into PEF.
 *
 * <p>Brailleify loads this class, the Pipeline and odt2daisy in a class loader of their own,
 * because the Pipeline bundles its own versions of Dotify and braille-utils. The public methods
 * therefore only use JDK types. Create one instance and reuse it: the Pipeline stays loaded, so
 * later conversions are faster.</p>
 */
public final class OdtToPefConverter {

	private static final String SCRIPT = "dtbook-to-pef";
	private static final long POLL_INTERVAL_MS = 250;

	private final ScriptRegistry scriptRegistry;
	private final JobFactory jobFactory;

	/**
	 * Starts the DAISY Pipeline.
	 */
	public OdtToPefConverter() {
		ClassLoader own = OdtToPefConverter.class.getClassLoader();
		this.scriptRegistry = first(ServiceLoader.load(ScriptRegistry.class, own), "ScriptRegistry");
		this.jobFactory = first(ServiceLoader.load(JobFactory.class, own), "JobFactory");
		if (scriptRegistry.getScript(SCRIPT) == null) {
			throw new IllegalStateException("The DAISY Pipeline has no " + SCRIPT + " script");
		}
	}

	/**
	 * Converts an ODT file to PEF.
	 *
	 * @param odt the ODT file
	 * @param pef the PEF file to write; it is replaced if it exists
	 * @param options options for the Pipeline's dtbook-to-pef script, for example
	 *        {@code page-width}, {@code page-height}, {@code duplex} and {@code braille-code}
	 * @param messages receives the conversion's progress messages, may be null
	 * @param progress receives the progress from 0 to 1, may be null
	 * @return the conversion log, a temporary file
	 * @throws IOException if the conversion fails. The message includes the errors reported by the
	 *         Pipeline and the location of the log.
	 */
	public synchronized File convert(File odt, File pef, Map<String, String> options,
			Consumer<String> messages, DoubleConsumer progress) throws IOException {
		Consumer<String> out = messages != null ? messages : m -> {};
		DoubleConsumer prog = progress != null ? progress : p -> {};
		File work = Files.createTempDirectory("brailleify-odt").toFile();
		Thread thread = Thread.currentThread();
		ClassLoader oldContext = thread.getContextClassLoader();
		thread.setContextClassLoader(OdtToPefConverter.class.getClassLoader());
		try {
			prog.accept(0);
			out.accept("Converting " + odt.getName() + " to DAISY XML");
			File dtbook = toDtbook(odt.getAbsoluteFile(), work);
			prog.accept(0.2);
			out.accept("Converting DAISY XML to braille");
			return toPef(dtbook, pef, options, out, p -> prog.accept(0.2 + 0.8 * p));
		} finally {
			thread.setContextClassLoader(oldContext);
			deleteRecursively(work);
		}
	}

	/** ODT to DTBook, as in luisterpunt-bulktool's odt2daisy.java. */
	private static File toDtbook(File odt, File work) throws IOException {
		if (!odt.isFile()) {
			throw new IOException("File not found: " + odt);
		}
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

	/** DTBook to PEF with the Pipeline, based on the job-running code in luisterpunt-bulktool's main.java. */
	private File toPef(File dtbook, File pef, Map<String, String> options, Consumer<String> out,
			DoubleConsumer progress) throws IOException {
		BoundScript.Builder script = new BoundScript.Builder(scriptRegistry.getScript(SCRIPT).load())
				.withInput("source", dtbook)
				.withOption("include-pef", "true");
		if (options != null) {
			for (Map.Entry<String, String> option : options.entrySet()) {
				script.withOption(option.getKey(), option.getValue());
			}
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
			File log = copyLog(job);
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

	private static File copyLog(Job job) {
		try {
			File log = File.createTempFile("brailleify-conversion-", ".log");
			Files.copy(new File(job.getLogFile()).toPath(), log.toPath(), StandardCopyOption.REPLACE_EXISTING);
			return log;
		} catch (Exception e) {
			return null;
		}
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
