/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * Follows llsynit/bok_to_pef (prepare_for_pef.py and bok_to_pef.py).
 */
package brailleify.pipeline;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;

import javax.xml.transform.Templates;
import javax.xml.transform.Transformer;
import javax.xml.transform.TransformerException;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.stream.StreamResult;
import javax.xml.transform.stream.StreamSource;

/**
 * HTML (XHTML) to PEF, the way Statped's bok_to_pef does it: four "prepare for braille"
 * stylesheets, each followed by a clean-up, then the Pipeline's html-to-pef script with Statped's
 * braille style sheet. Statped's files are in the {@code statped/html-to-pef/} resource folder.
 */
final class HtmlToPef implements Conversion {

	static final String SCRIPT = "html-to-pef";

	private static final String STATPED = "statped/html-to-pef/";
	private static final String STYLE_SHEET = "braille.scss";
	private static final List<String> STEPS = Arrays.asList(
			"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl");
	private static final String CLEAN_UP = "post-processing.xsl";
	// The rule Brailleify adds to the working copy of braille.scss for double line spacing (see the file).
	private static final String DOUBLE_LINE_SPACING_STYLE_SHEET = "double-line-spacing.scss";
	private static final List<String> FILES = Arrays.asList(
			"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl",
			CLEAN_UP, STYLE_SHEET, DOUBLE_LINE_SPACING_STYLE_SHEET);
	// Options that insert-boilerplate.xsl also takes, so the title page matches the page size.
	private static final List<String> BOILERPLATE_PARAMETERS = Arrays.asList("page-width", "page-height");

	private final ScriptRunner runner;
	private final TransformerFactory transformerFactory;

	HtmlToPef(ScriptRunner runner) {
		this.runner = runner;
		// The prepare-for-braille stylesheets are XSLT 2.0, so use the Pipeline's Saxon.
		this.transformerFactory = TransformerFactory.newInstance("net.sf.saxon.TransformerFactoryImpl",
				HtmlToPef.class.getClassLoader());
	}

	@Override
	public String scriptId() {
		return SCRIPT;
	}

	@Override
	public void convert(File source, File work, File pef, Map<String, String> options, ConversionLog log,
			Consumer<String> out, Consumer<String> jobMessages, DoubleConsumer progress) throws IOException {
		File styles = copyStatpedFiles(work);
		File prepared = prepareForBraille(source, work, styles, options, out);
		progress.accept(PREPARED);
		out.accept("Converting HTML to braille");
		File stylesheet = new File(styles, STYLE_SHEET);
		ScriptRunner.Prepared script = runner.prepare(SCRIPT, stylesheet, options);
		if (script.doubleLineSpacing()) {
			addDoubleLineSpacingRule(script, stylesheet, new File(styles, DOUBLE_LINE_SPACING_STYLE_SHEET));
		}
		runner.run(script, prepared, pef, log, out, jobMessages, p -> progress.accept(PREPARED + (1 - PREPARED) * p));
	}

	/**
	 * Adds the rule that makes double line spacing start with the first table of contents to the
	 * working copy of braille.scss (a temporary file), for this conversion only.
	 */
	private static void addDoubleLineSpacingRule(ScriptRunner.Prepared script, File stylesheet, File rule)
			throws IOException {
		String text = new String(Files.readAllBytes(rule.toPath()), StandardCharsets.UTF_8)
				.replaceFirst("^@charset \"UTF-8\";\\s*", "");
		Files.write(stylesheet.toPath(), (System.lineSeparator() + text).getBytes(StandardCharsets.UTF_8),
				StandardOpenOption.APPEND);
		script.lineSpacingNote = "Double line spacing: starts with the first table of contents, title page and level 1 headings unchanged "
				+ "(for this conversion, the rule in " + rule.getName() + " was added to a working copy of "
				+ stylesheet.getName() + "; the original is unchanged)";
	}

	/**
	 * Copies Statped's stylesheets and braille style sheet to a folder. The Pipeline can't read
	 * the style sheet from inside a jar.
	 */
	private static File copyStatpedFiles(File work) throws IOException {
		File dir = new File(work, "statped");
		dir.mkdirs();
		for (String name : FILES) {
			try (InputStream in = HtmlToPef.class.getResourceAsStream(STATPED + name)) {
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
		Templates cleanUp = compile(new File(styles, CLEAN_UP));
		File current = html;
		int step = 0;
		for (String name : STEPS) {
			step++;
			out.accept("Preparing for braille (" + step + "/" + STEPS.size() + "): " + name);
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
			transform(newTransformer(cleanUp), transformed, cleaned, CLEAN_UP);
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
}
