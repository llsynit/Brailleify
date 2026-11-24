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

	static final String DUTCH_6_DOT = "(liblouis-table:\"nl-NL-g0.utb\")";
	static final String DUTCH_8_DOT = "(liblouis-table:\"nl-comp8.utb\")";
	static final String ENGLISH_UEB_1 = "(liblouis-table:\"en-ueb-g1.ctb\")";
	static final String ENGLISH_UEB_2 = "(liblouis-table:\"en-ueb-g2.ctb\")";

	/** Statped's braille: Dotify and liblouis, 6-dot, uncontracted (bok_to_pef). */
	static final String STATPED_TRANSFORM = "(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)";
	/**
	 * Statped's style sheet parameters (bok_to_pef), apart from the maximum number of sheets, which
	 * can be changed. In bok_to_pef some of these are given as options; in Pipeline 1.15.5 they are
	 * variables of the style sheet.
	 */
	static final String STATPED_STYLESHEET_PARAMETERS =
			"(skip-margin-top-of-page:true)"
			+ "(toc-depth:2)"
			+ "(include-production-notes:true)"
			+ "(hyphenation:none)"
			+ "(allow-volume-break-inside-leaf-section-factor:10)"
			+ "(prefer-volume-break-before-higher-level-factor:1)";

	private static final Map<String, String> ODT_DEFAULTS = new LinkedHashMap<>();
	private static final Map<String, String> HTML_DEFAULTS = new LinkedHashMap<>();
	static {
		ODT_DEFAULTS.put(BRAILLE_CODE, DUTCH_6_DOT);
		ODT_DEFAULTS.put(PAGE_WIDTH, "30");
		ODT_DEFAULTS.put(PAGE_HEIGHT, "28");
		ODT_DEFAULTS.put(DUPLEX, "true");
		ODT_DEFAULTS.put(MAXIMUM_SHEETS, "36");

		HTML_DEFAULTS.put(PAGE_WIDTH, "38");
		HTML_DEFAULTS.put(PAGE_HEIGHT, "29");
		HTML_DEFAULTS.put(MAXIMUM_SHEETS, "50");
	}

	private PipelineOptions() {
		throw new AssertionError("No instances.");
	}

	/**
	 * Returns how the DAISY Pipeline should convert the file, or nothing if Dotify should: ODT and
	 * HTML files are converted with the Pipeline when it's installed and the conversion writes a
	 * single file.
	 *
	 * @param file the file
	 * @return the kind of Pipeline conversion, if any
	 */
	static Optional<Route> route(AnnotatedFile file) {
		Optional<Route> route = routeFor(file.getPath().getFileName().toString(), file.getMediaType());
		if (route.isPresent() && !FeatureSwitch.PROCESS_FILE_SET.isOn() && PipelineEngine.isAvailable()) {
			return route;
		}
		return Optional.empty();
	}

	static Optional<Route> routeFor(String fileName, String mediaType) {
		String name = fileName.toLowerCase();
		if (name.endsWith(".odt") || "application/vnd.oasis.opendocument.text".equals(mediaType)) {
			return Optional.of(Route.ODT);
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
		return route == Route.HTML
				? Messages.LABEL_PIPELINE_CONVERSION_STATPED.localize()
				: Messages.LABEL_PIPELINE_CONVERSION.localize();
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
				number(MAXIMUM_SHEETS, Messages.OPTION_MAXIMUM_SHEETS, HTML_DEFAULTS)
			);
		}
		return Arrays.asList(
			new UserOption.Builder(BRAILLE_CODE)
				.displayName(Messages.OPTION_BRAILLE_CODE.localize())
				.defaultValue(ODT_DEFAULTS.get(BRAILLE_CODE))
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
			number(MAXIMUM_SHEETS, Messages.OPTION_MAXIMUM_SHEETS, ODT_DEFAULTS)
		);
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
	 * Converts the values from the converter panel to options for the Pipeline script. Options
	 * that aren't set get the default.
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
		Map<String, String> options = new LinkedHashMap<>();
		if (route == Route.HTML) {
			// As in bok_to_pef: Statped's transform, page size and style sheet parameters.
			options.put("transform", STATPED_TRANSFORM);
			options.put(PAGE_WIDTH, values.get(PAGE_WIDTH));
			options.put(PAGE_HEIGHT, values.get(PAGE_HEIGHT));
			options.put("hyphenation-at-page-breaks", "except-at-volume-breaks");
			options.put("stylesheet-parameters", STATPED_STYLESHEET_PARAMETERS
					+ "(" + MAXIMUM_SHEETS + ":" + values.get(MAXIMUM_SHEETS) + ")");
		} else {
			options.put(BRAILLE_CODE, values.get(BRAILLE_CODE));
			options.put(PAGE_WIDTH, values.get(PAGE_WIDTH));
			options.put(PAGE_HEIGHT, values.get(PAGE_HEIGHT));
			options.put(DUPLEX, values.get(DUPLEX));
			// Not a script option: a variable of the Pipeline's default braille style sheet.
			options.put("stylesheet-parameters", "(" + MAXIMUM_SHEETS + ":" + values.get(MAXIMUM_SHEETS) + ")");
		}
		return options;
	}

	private static void requirePositiveNumber(String value, Messages name) {
		boolean valid;
		try {
			valid = Integer.parseInt(value) > 0;
		} catch (NumberFormatException e) {
			valid = false;
		}
		if (!valid) {
			throw new IllegalArgumentException(Messages.MESSAGE_WHOLE_NUMBER_REQUIRED.localize(name.localize(), value));
		}
	}
}
