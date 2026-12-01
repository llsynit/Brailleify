/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui.preview;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.daisy.streamline.api.media.AnnotatedFile;
import org.daisy.streamline.api.option.UserOption;
import org.daisy.streamline.api.option.UserOptionValue;

import application.common.FeatureSwitch;
import application.l10n.Messages;
import application.pipeline.PipelineEngine;
import application.pipeline.PipelineEngine.Route;

/**
 * The options for converting with the DAISY Pipeline, as shown in the converter panel, and how
 * they map to the options of the Pipeline's scripts.
 *
 * <ul>
 * <li>ODT files ({@link Route#ODT}, dtbook-to-pef): the defaults luisterpunt-bulktool uses.</li>
 * <li>HTML files ({@link Route#HTML}, html-to-pef): the options Statped's bok_to_pef uses.</li>
 * </ul>
 */
final class PipelineOptions {
	static final String BRAILLE_CODE = "braille-code";
	static final String PAGE_WIDTH = "page-width";
	static final String PAGE_HEIGHT = "page-height";
	static final String DUPLEX = "duplex";
	static final String MAXIMUM_SHEETS = "maximum-number-of-sheets";
	static final String LINE_SPACING = "line-spacing";
	/** The media type of Word documents (.docx). */
	static final String DOCX_MEDIA_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
	/** Also writes a PDF of the braille as ASCII braille, next to the source file. */
	static final String INCLUDE_PDF = "include-pdf";

	/** Norwegian 6-dot braille, the table Statped's XHTML conversion uses (grade 0). The default for Word and ODT. */
	static final String NORWEGIAN_6_DOT = "(liblouis-table:\"no-no-g0.utb\")";
	static final String DUTCH_6_DOT = "(liblouis-table:\"nl-NL-g0.utb\")";
	static final String DUTCH_8_DOT = "(liblouis-table:\"nl-comp8.utb\")";
	static final String ENGLISH_UEB_1 = "(liblouis-table:\"en-ueb-g1.ctb\")";
	static final String ENGLISH_UEB_2 = "(liblouis-table:\"en-ueb-g2.ctb\")";

	/** Statped's braille: Dotify and liblouis, 6-dot, uncontracted (bok_to_pef). */
	static final String STATPED_TRANSFORM = "(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)";
	/**
	 * The other options bok_to_pef passes to html-to-pef, as bok_to_pef passes them. The converter
	 * passes each one as a script option or a style sheet parameter, whichever the Pipeline
	 * supports, and lists the ones it supports neither way in the conversion log.
	 */
	private static final Map<String, String> STATPED_FIXED = new LinkedHashMap<>();

	private static final Map<String, String> ODT_DEFAULTS = new LinkedHashMap<>();
	private static final Map<String, String> HTML_DEFAULTS = new LinkedHashMap<>();
	static {
		ODT_DEFAULTS.put(BRAILLE_CODE, NORWEGIAN_6_DOT);
		ODT_DEFAULTS.put(PAGE_WIDTH, "30");
		ODT_DEFAULTS.put(PAGE_HEIGHT, "28");
		ODT_DEFAULTS.put(DUPLEX, "true");
		ODT_DEFAULTS.put(MAXIMUM_SHEETS, "36");

		ODT_DEFAULTS.put(LINE_SPACING, "single");
		ODT_DEFAULTS.put(INCLUDE_PDF, "false");

		HTML_DEFAULTS.put(PAGE_WIDTH, "38");
		HTML_DEFAULTS.put(PAGE_HEIGHT, "29");
		HTML_DEFAULTS.put(MAXIMUM_SHEETS, "50");
		HTML_DEFAULTS.put(LINE_SPACING, "single");
		HTML_DEFAULTS.put(INCLUDE_PDF, "false");

		STATPED_FIXED.put("transform", STATPED_TRANSFORM);
		STATPED_FIXED.put("toc-depth", "2");
		STATPED_FIXED.put("include-production-notes", "true");
		STATPED_FIXED.put("hyphenation", "none");
		STATPED_FIXED.put("hyphenation-at-page-breaks", "except-at-volume-breaks");
		STATPED_FIXED.put("allow-volume-break-inside-leaf-section-factor", "10");
		STATPED_FIXED.put("prefer-volume-break-before-higher-level-factor", "1");
		STATPED_FIXED.put("stylesheet-parameters", "(skip-margin-top-of-page:true)");
	}

	private PipelineOptions() {
		throw new AssertionError("No instances.");
	}

	/**
	 * Returns how the DAISY Pipeline should convert the file, or nothing if Dotify should: ODT and
	 * HTML files are always converted with the Pipeline (when the conversion writes a single file).
	 * They don't fall back to Dotify if the Pipeline is missing, because Dotify doesn't follow
	 * Statped's rules; the conversion fails with a message saying the Pipeline is missing.
	 *
	 * @param file the file
	 * @return the kind of Pipeline conversion, if any
	 */
	static Optional<Route> route(AnnotatedFile file) {
		Optional<Route> route = routeFor(file.getPath().getFileName().toString(), file.getMediaType());
		if (route.isPresent() && !FeatureSwitch.PROCESS_FILE_SET.isOn()) {
			return route;
		}
		return Optional.empty();
	}

	static Optional<Route> routeFor(String fileName, String mediaType) {
		String name = fileName.toLowerCase();
		if (name.endsWith(".odt") || "application/vnd.oasis.opendocument.text".equals(mediaType)) {
			return Optional.of(Route.ODT);
		}
		if (name.endsWith(".docx") || DOCX_MEDIA_TYPE.equals(mediaType)) {
			return Optional.of(Route.DOCX);
		}
		if (name.endsWith(".xhtml") || name.endsWith(".html") || name.endsWith(".htm")
				|| "application/xhtml+xml".equals(mediaType) || "text/html".equals(mediaType)) {
			return Optional.of(Route.HTML);
		}
		return Optional.empty();
	}

	/**
	 * The title of the options in the converter panel.
	 *
	 * @param route the kind of conversion
	 * @return the title
	 */
	static String title(Route route) {
		switch (route) {
			case HTML: return Messages.LABEL_PIPELINE_CONVERSION_STATPED.localize();
			case DOCX: return Messages.LABEL_PIPELINE_CONVERSION_WORD.localize();
			default: return Messages.LABEL_PIPELINE_CONVERSION.localize();
		}
	}

	/**
	 * The options shown in the converter panel.
	 *
	 * @param route the kind of conversion
	 * @return the options
	 */
	static List<UserOption> userOptions(Route route) {
		if (route == Route.HTML) {
			return Arrays.asList(
				number(PAGE_WIDTH, Messages.OPTION_PAGE_WIDTH, HTML_DEFAULTS),
				number(PAGE_HEIGHT, Messages.OPTION_PAGE_HEIGHT, HTML_DEFAULTS),
				lineSpacing(HTML_DEFAULTS),
				number(MAXIMUM_SHEETS, Messages.OPTION_MAXIMUM_SHEETS, HTML_DEFAULTS),
				includePdf(HTML_DEFAULTS)
			);
		}
		return Arrays.asList(
			new UserOption.Builder(BRAILLE_CODE)
				.displayName(Messages.OPTION_BRAILLE_CODE.localize())
				.defaultValue(ODT_DEFAULTS.get(BRAILLE_CODE))
				.addValue(value(NORWEGIAN_6_DOT, Messages.OPTION_BRAILLE_CODE_NORWEGIAN_6_DOT))
				.addValue(value(DUTCH_6_DOT, Messages.OPTION_BRAILLE_CODE_DUTCH_6_DOT))
				.addValue(value(DUTCH_8_DOT, Messages.OPTION_BRAILLE_CODE_DUTCH_8_DOT))
				.addValue(value(ENGLISH_UEB_1, Messages.OPTION_BRAILLE_CODE_ENGLISH_UEB_1))
				.addValue(value(ENGLISH_UEB_2, Messages.OPTION_BRAILLE_CODE_ENGLISH_UEB_2))
				.build(),
			number(PAGE_WIDTH, Messages.OPTION_PAGE_WIDTH, ODT_DEFAULTS),
			number(PAGE_HEIGHT, Messages.OPTION_PAGE_HEIGHT, ODT_DEFAULTS),
			new UserOption.Builder(DUPLEX)
				.displayName(Messages.OPTION_DUPLEX.localize())
				.defaultValue(ODT_DEFAULTS.get(DUPLEX))
				.addValue(value("true", Messages.OPTION_YES))
				.addValue(value("false", Messages.OPTION_NO))
				.build(),
			lineSpacing(ODT_DEFAULTS),
			number(MAXIMUM_SHEETS, Messages.OPTION_MAXIMUM_SHEETS, ODT_DEFAULTS),
			includePdf(ODT_DEFAULTS)
		);
	}

	private static UserOption lineSpacing(Map<String, String> defaults) {
		return new UserOption.Builder(LINE_SPACING)
				.displayName(Messages.OPTION_LINE_SPACING.localize())
				.defaultValue(defaults.get(LINE_SPACING))
				.addValue(value("single", Messages.OPTION_LINE_SPACING_SINGLE))
				.addValue(value("double", Messages.OPTION_LINE_SPACING_DOUBLE))
				.build();
	}

	private static UserOption includePdf(Map<String, String> defaults) {
		return new UserOption.Builder(INCLUDE_PDF)
				.displayName(Messages.OPTION_INCLUDE_PDF.localize())
				.defaultValue(defaults.get(INCLUDE_PDF))
				.addValue(value("true", Messages.OPTION_YES))
				.addValue(value("false", Messages.OPTION_NO))
				.build();
	}

	private static UserOption number(String key, Messages displayName, Map<String, String> defaults) {
		return new UserOption.Builder(key)
				.displayName(displayName.localize())
				.defaultValue(defaults.get(key))
				.build();
	}

	private static UserOptionValue value(String name, Messages displayName) {
		return new UserOptionValue.Builder(name).displayName(displayName.localize()).build();
	}

	/**
	 * The default values of the options in the converter panel.
	 *
	 * @param route the kind of conversion
	 * @return the defaults, keyed as in the converter panel
	 */
	static Map<String, String> defaults(Route route) {
		return new LinkedHashMap<>(route == Route.HTML ? HTML_DEFAULTS : ODT_DEFAULTS);
	}

	/**
	 * Converts the values from the converter panel to options for the Pipeline. Options that aren't
	 * set get the default. The converter decides for each one whether it's a script option or a
	 * style sheet parameter.
	 *
	 * @param route the kind of conversion
	 * @param params the values from the converter panel; other keys are ignored
	 * @return the Pipeline options
	 * @throws IllegalArgumentException if a number option isn't a whole number greater than 0
	 */
	static Map<String, String> toPipelineOptions(Route route, Map<String, Object> params) {
		Map<String, String> defaults = route == Route.HTML ? HTML_DEFAULTS : ODT_DEFAULTS;
		Map<String, String> values = new LinkedHashMap<>(defaults);
		for (String key : defaults.keySet()) {
			Object value = params.get(key);
			if (value != null && !value.toString().trim().isEmpty()) {
				values.put(key, value.toString().trim());
			}
		}
		requirePositiveNumber(values.get(PAGE_WIDTH), Messages.OPTION_PAGE_WIDTH);
		requirePositiveNumber(values.get(PAGE_HEIGHT), Messages.OPTION_PAGE_HEIGHT);
		requirePositiveNumber(values.get(MAXIMUM_SHEETS), Messages.OPTION_MAXIMUM_SHEETS);
		requireOneOf(values.get(LINE_SPACING), Messages.OPTION_LINE_SPACING, "single", "double");
		requireOneOf(values.get(INCLUDE_PDF), Messages.OPTION_INCLUDE_PDF, "true", "false");
		Map<String, String> options = new LinkedHashMap<>();
		if (route == Route.HTML) {
			// As bok_to_pef passes them, plus line spacing and the PDF.
			options.putAll(STATPED_FIXED);
		} else {
			options.put(BRAILLE_CODE, values.get(BRAILLE_CODE));
			options.put(DUPLEX, values.get(DUPLEX));
		}
		options.put(PAGE_WIDTH, values.get(PAGE_WIDTH));
		options.put(PAGE_HEIGHT, values.get(PAGE_HEIGHT));
		options.put(LINE_SPACING, values.get(LINE_SPACING));
		options.put(MAXIMUM_SHEETS, values.get(MAXIMUM_SHEETS));
		options.put(INCLUDE_PDF, values.get(INCLUDE_PDF));
		return options;
	}

	private static void requireOneOf(String value, Messages name, String... allowed) {
		if (!Arrays.asList(allowed).contains(value)) {
			throw new IllegalArgumentException(name.localize() + ": " + value);
		}
	}

	private static void requirePositiveNumber(String value, Messages name) {
		if (!isPositiveNumber(value)) {
			throw new IllegalArgumentException(Messages.MESSAGE_WHOLE_NUMBER_REQUIRED.localize(name.localize(), value));
		}
	}

	private static boolean isPositiveNumber(String value) {
		try {
			return Integer.parseInt(value.trim()) > 0;
		} catch (NumberFormatException | NullPointerException e) {
			return false;
		}
	}

	/**
	 * Returns true if the option is a number typed into the converter panel.
	 *
	 * @param key the option
	 * @return true for page width, page height and maximum sheets per volume
	 */
	static boolean isNumber(String key) {
		return PAGE_WIDTH.equals(key) || PAGE_HEIGHT.equals(key) || MAXIMUM_SHEETS.equals(key);
	}

	/**
	 * Checks a number typed into the converter panel, so a mistake can be shown while typing.
	 *
	 * @param key the option
	 * @param value what was typed; empty means the default
	 * @return what's wrong, or null if the value is fine
	 */
	static String checkNumber(String key, String value) {
		if (value == null || value.trim().isEmpty() || isPositiveNumber(value)) {
			return null;
		}
		Messages name = PAGE_WIDTH.equals(key) ? Messages.OPTION_PAGE_WIDTH
				: PAGE_HEIGHT.equals(key) ? Messages.OPTION_PAGE_HEIGHT
				: Messages.OPTION_MAXIMUM_SHEETS;
		return Messages.MESSAGE_WHOLE_NUMBER_REQUIRED.localize(name.localize(), value);
	}
}
