/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.pipeline;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.MalformedURLException;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Converts documents to PEF with the DAISY Pipeline: ODT files the way luisterpunt-bulktool does,
 * and HTML files the way Statped's bok_to_pef does.
 *
 * <p>The Pipeline bundles its own versions of Dotify and braille-utils, which clash with
 * Brailleify's. So the converter (the pipeline-bridge module) and the Pipeline are kept off
 * Brailleify's classpath and loaded in a class loader of their own, whose parent only sees the
 * JDK. Brailleify talks to the converter through JDK types only.</p>
 *
 * <p>The jars are found in the folder given by the system property {@value #PATH_PROPERTY} (a
 * path list, set by the build for {@code ./gradlew run} and tests), or else in a folder called
 * {@code pipeline} next to Brailleify's own jar (as installed).</p>
 *
 * <p>The Pipeline is started on first use and then stays loaded, so later conversions are
 * faster.</p>
 */
public final class PipelineEngine {
	/** System property with the converter's jars, as a path list. */
	public static final String PATH_PROPERTY = "brailleify.pipeline.path";
	private static final String LOG_DIR_PROPERTY = "org.daisy.pipeline.logdir";
	private static final String CONVERTER_CLASS = "brailleify.pipeline.PipelineConverter";

	/**
	 * The kinds of conversion. The names must match the constants in the converter
	 * (brailleify.pipeline.PipelineConverter).
	 */
	public enum Route {
		/** ODT through DAISY XML, with the Pipeline's dtbook-to-pef script (luisterpunt-bulktool). */
		ODT("odt"),
		/** Word (.docx) through DAISY XML, with the Pipeline's word-to-dtbook and dtbook-to-pef scripts. */
		DOCX("docx"),
		/** HTML with Statped's preparation and the Pipeline's html-to-pef script (bok_to_pef). */
		HTML("html");

		private final String id;

		Route(String id) {
			this.id = id;
		}
	}
	private static final Logger logger = Logger.getLogger(PipelineEngine.class.getCanonicalName());

	private static volatile PipelineEngine instance;

	/**
	 * The progress the converter reports when the document has been prepared and the DAISY
	 * Pipeline script starts (brailleify.pipeline.Conversion.PREPARED): below it the document is
	 * being prepared, from it on it's being converted to braille.
	 */
	public static final double PREPARED = 0.2;

	private final Object converter;
	private final Method convert;

	private PipelineEngine(List<URL> jars) throws IOException {
		// Without this, the Pipeline writes its logs to a folder called
		// "org.daisy.pipeline.logdir_IS_UNDEFINED" in the current directory.
		if (System.getProperty(LOG_DIR_PROPERTY) == null) {
			File logDir = new File(System.getProperty("java.io.tmpdir"), "brailleify-pipeline-logs");
			logDir.mkdirs();
			System.setProperty(LOG_DIR_PROPERTY, logDir.getAbsolutePath());
		}
		ClassLoader loader = new URLClassLoader("brailleify-pipeline", jars.toArray(new URL[0]),
				ClassLoader.getPlatformClassLoader());
		Thread thread = Thread.currentThread();
		ClassLoader oldContext = thread.getContextClassLoader();
		// Threads the Pipeline starts inherit this, so its services are found in its own jars.
		thread.setContextClassLoader(loader);
		try {
			Class<?> type = loader.loadClass(CONVERTER_CLASS);
			this.converter = type.getConstructor().newInstance();
			this.convert = type.getMethod("convert", String.class, File.class, File.class, Map.class,
					Consumer.class, DoubleConsumer.class, Consumer.class);
		} catch (InvocationTargetException e) {
			throw new IOException("Could not start the DAISY Pipeline: " + e.getCause(), e.getCause());
		} catch (ReflectiveOperationException e) {
			throw new IOException("Could not load the DAISY Pipeline converter", e);
		} finally {
			thread.setContextClassLoader(oldContext);
		}
	}

	/**
	 * Returns true if the DAISY Pipeline has been started (by the first conversion). It doesn't
	 * wait while it's starting.
	 *
	 * @return true if the Pipeline is running
	 */
	public static boolean isStarted() {
		return instance != null;
	}

	/**
	 * Returns true if the converter's jars are installed.
	 *
	 * @return true if ODT and HTML files can be converted with the Pipeline
	 */
	public static boolean isAvailable() {
		return !findJars().isEmpty();
	}

	/**
	 * Returns the engine, starting the DAISY Pipeline on first use. This can take several seconds,
	 * so don't call it on the JavaFX application thread.
	 *
	 * @return the engine
	 * @throws IOException if the converter isn't installed or the Pipeline can't start
	 */
	public static synchronized PipelineEngine getInstance() throws IOException {
		if (instance == null) {
			List<URL> jars = findJars();
			if (jars.isEmpty()) {
				throw new IOException("The DAISY Pipeline converter isn't installed (no Pipeline jars found)");
			}
			long start = System.currentTimeMillis();
			instance = new PipelineEngine(jars);
			logger.info("Started the DAISY Pipeline in " + (System.currentTimeMillis() - start) + " ms");
		}
		return instance;
	}

	/**
	 * Converts a document to PEF.
	 *
	 * @param route the kind of conversion
	 * @param source the document (an ODT file for {@link Route#ODT}, an XHTML file for {@link Route#HTML})
	 * @param pef the PEF file to write; it is replaced if it exists
	 * @param options options for the Pipeline (dtbook-to-pef or html-to-pef). Options the script
	 *        doesn't have are passed as style sheet parameters if the style sheets declare them,
	 *        and otherwise left out; the conversion log lists them.
	 * @param messages receives progress messages and the conversion report, may be null
	 * @param progress receives the progress from 0 to 1, may be null
	 * @return the conversion log
	 * @throws IOException if the conversion fails
	 */
	public File convert(Route route, File source, File pef, Map<String, String> options, Consumer<String> messages,
			DoubleConsumer progress) throws IOException {
		return convert(route, source, pef, options, messages, progress, null);
	}

	/**
	 * Converts a document to PEF.
	 *
	 * @param route the kind of conversion
	 * @param source the document
	 * @param pef the PEF file to write; it is replaced if it exists
	 * @param options options for the Pipeline
	 * @param messages receives progress messages and the conversion report, may be null
	 * @param progress receives the progress from 0 to 1, may be null
	 * @param logs receives the conversion log file as soon as it's written, also when the
	 *        conversion fails. The log is saved next to the source file
	 *        ({@code <name>.conversion.log}), or in the Pipeline's log folder if that isn't
	 *        possible. May be null.
	 * @return the conversion log
	 * @throws IOException if the conversion fails. The message ends with the location of the log.
	 */
	public File convert(Route route, File source, File pef, Map<String, String> options, Consumer<String> messages,
			DoubleConsumer progress, Consumer<File> logs) throws IOException {
		try {
			return (File)convert.invoke(converter, route.id, source, pef,
					options == null ? Collections.emptyMap() : options, messages, progress, logs);
		} catch (InvocationTargetException e) {
			Throwable cause = e.getCause();
			if (cause instanceof IOException) {
				throw (IOException)cause;
			}
			throw new IOException("The conversion failed: " + cause, cause);
		} catch (IllegalAccessException e) {
			throw new IOException("Could not call the DAISY Pipeline converter", e);
		}
	}

	/** The versions of the DAISY Pipeline and its scripts that are installed with Brailleify. */
	public static final class Versions {
		private final String pipeline;
		private final String htmlToPef;
		private final String dtbookToPef;

		Versions(String pipeline, String htmlToPef, String dtbookToPef) {
			this.pipeline = pipeline;
			this.htmlToPef = htmlToPef;
			this.dtbookToPef = dtbookToPef;
		}

		/** @return the DAISY Pipeline release, such as 1.15.5 */
		public String getPipeline() {
			return pipeline;
		}

		/** @return the version of the html-to-pef script (XHTML books) */
		public String getHtmlToPef() {
			return htmlToPef;
		}

		/** @return the version of the dtbook-to-pef script (ODT documents, through DAISY XML) */
		public String getDtbookToPef() {
			return dtbookToPef;
		}
	}

	private static final String UNKNOWN = "?";

	/**
	 * Returns the versions of the installed DAISY Pipeline and of the scripts Brailleify uses,
	 * without starting the Pipeline. The Pipeline release is read from the converter's
	 * version.properties, the script versions from the names of their jars
	 * (html-to-pef-10.0.1.jar).
	 *
	 * @return the versions, or nothing if the Pipeline isn't installed
	 */
	public static Optional<Versions> installedVersions() {
		List<URL> jars = findJars();
		if (jars.isEmpty()) {
			return Optional.empty();
		}
		String pipeline = UNKNOWN;
		try (URLClassLoader loader = new URLClassLoader(jars.toArray(new URL[0]), null)) {
			URL url = loader.findResource("brailleify/pipeline/version.properties");
			if (url != null) {
				try (InputStream in = url.openStream()) {
					Properties p = new Properties();
					p.load(in);
					pipeline = p.getProperty("pipeline.version", UNKNOWN);
				}
			}
		} catch (IOException e) {
			logger.log(Level.FINE, "Could not read the DAISY Pipeline version", e);
		}
		return Optional.of(new Versions(pipeline, jarVersion(jars, "html-to-pef"), jarVersion(jars, "dtbook-to-pef")));
	}

	static String jarVersion(List<URL> jars, String artifact) {
		Pattern pattern = Pattern.compile(Pattern.quote(artifact) + "-(\\d[^/]*?)\\.jar");
		for (URL jar : jars) {
			String path = jar.getPath();
			Matcher m = pattern.matcher(path.substring(path.lastIndexOf('/') + 1));
			if (m.matches()) {
				return m.group(1);
			}
		}
		return UNKNOWN;
	}

	static List<URL> findJars() {
		String path = System.getProperty(PATH_PROPERTY);
		List<File> files = new ArrayList<>();
		if (path != null && !path.isEmpty()) {
			for (String p : path.split(File.pathSeparator)) {
				files.add(new File(p));
			}
		} else {
			File dir = installedDir();
			if (dir != null && dir.isDirectory()) {
				File[] jars = dir.listFiles((d, name) -> name.endsWith(".jar"));
				if (jars != null) {
					Arrays.sort(jars);
					files.addAll(Arrays.asList(jars));
				}
			}
		}
		List<URL> urls = new ArrayList<>();
		for (File f : files) {
			if (f.exists()) {
				try {
					urls.add(f.toURI().toURL());
				} catch (MalformedURLException e) {
					logger.log(Level.WARNING, "Skipping " + f, e);
				}
			}
		}
		return urls;
	}

	/** The pipeline folder next to Brailleify's jar, as installed (lib/pipeline). */
	private static File installedDir() {
		try {
			File location = new File(PipelineEngine.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			return new File(location.isFile() ? location.getParentFile() : location, "pipeline");
		} catch (URISyntaxException | SecurityException | NullPointerException e) {
			return null;
		}
	}
}
