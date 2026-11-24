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

import org.daisy.streamline.api.media.AnnotatedFile;
import org.daisy.streamline.api.option.UserOption;
import org.daisy.streamline.api.option.UserOptionValue;

import application.common.FeatureSwitch;
import application.l10n.Messages;
import application.pipeline.PipelineEngine;

/**
 * The options for converting ODT files with the DAISY Pipeline, as shown in the converter panel,
 * and how they map to the options of the Pipeline's dtbook-to-pef script. The defaults are the
 * ones luisterpunt-bulktool uses.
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

	private static final Map<String, String> DEFAULTS = new LinkedHashMap<>();
	static {
		DEFAULTS.put(BRAILLE_CODE, DUTCH_6_DOT);
		DEFAULTS.put(PAGE_WIDTH, "30");
		DEFAULTS.put(PAGE_HEIGHT, "28");
		DEFAULTS.put(DUPLEX, "true");
		DEFAULTS.put(MAXIMUM_SHEETS, "36");
	}

	private PipelineOptions() {
		throw new AssertionError("No instances.");
	}

	/**
	 * Returns true if the file should be converted with the DAISY Pipeline: it's an ODT file, the
	 * Pipeline is installed, and the conversion writes a single file.
	 *
	 * @param file the file
	 * @return true if the Pipeline should convert it
	 */
	static boolean handles(AnnotatedFile file) {
		return isOdt(file) && !FeatureSwitch.PROCESS_FILE_SET.isOn() && PipelineEngine.isAvailable();
	}

	private static boolean isOdt(AnnotatedFile file) {
		String name = file.getPath().getFileName().toString().toLowerCase();
		return name.endsWith(".odt") || "application/vnd.oasis.opendocument.text".equals(file.getMediaType());
	}

	/**
	 * The options shown in the converter panel.
	 *
	 * @return the options
	 */
	static List<UserOption> userOptions() {
		return Arrays.asList(
			new UserOption.Builder(BRAILLE_CODE)
				.displayName(Messages.OPTION_BRAILLE_CODE.localize())
				.defaultValue(DEFAULTS.get(BRAILLE_CODE))
				.addValue(value(DUTCH_6_DOT, Messages.OPTION_BRAILLE_CODE_DUTCH_6_DOT))
				.addValue(value(DUTCH_8_DOT, Messages.OPTION_BRAILLE_CODE_DUTCH_8_DOT))
				.addValue(value(ENGLISH_UEB_1, Messages.OPTION_BRAILLE_CODE_ENGLISH_UEB_1))
				.addValue(value(ENGLISH_UEB_2, Messages.OPTION_BRAILLE_CODE_ENGLISH_UEB_2))
				.build(),
			new UserOption.Builder(PAGE_WIDTH)
				.displayName(Messages.OPTION_PAGE_WIDTH.localize())
				.defaultValue(DEFAULTS.get(PAGE_WIDTH))
				.build(),
			new UserOption.Builder(PAGE_HEIGHT)
				.displayName(Messages.OPTION_PAGE_HEIGHT.localize())
				.defaultValue(DEFAULTS.get(PAGE_HEIGHT))
				.build(),
			new UserOption.Builder(DUPLEX)
				.displayName(Messages.OPTION_DUPLEX.localize())
				.defaultValue(DEFAULTS.get(DUPLEX))
				.addValue(value("true", Messages.OPTION_YES))
				.addValue(value("false", Messages.OPTION_NO))
				.build(),
			new UserOption.Builder(MAXIMUM_SHEETS)
				.displayName(Messages.OPTION_MAXIMUM_SHEETS.localize())
				.defaultValue(DEFAULTS.get(MAXIMUM_SHEETS))
				.build()
		);
	}

	private static UserOptionValue value(String name, Messages displayName) {
		return new UserOptionValue.Builder(name).displayName(displayName.localize()).build();
	}

	/**
	 * Converts the values from the converter panel to options for the Pipeline's dtbook-to-pef
	 * script. Options that aren't set get the default.
	 *
	 * @param params the values from the converter panel; other keys are ignored
	 * @return the Pipeline options
	 */
	static Map<String, String> toPipelineOptions(Map<String, Object> params) {
		Map<String, String> values = new LinkedHashMap<>(DEFAULTS);
		for (String key : DEFAULTS.keySet()) {
			Object value = params.get(key);
			if (value != null && !value.toString().trim().isEmpty()) {
				values.put(key, value.toString().trim());
			}
		}
		requirePositiveNumber(values.get(PAGE_WIDTH), Messages.OPTION_PAGE_WIDTH);
		requirePositiveNumber(values.get(PAGE_HEIGHT), Messages.OPTION_PAGE_HEIGHT);
		requirePositiveNumber(values.get(MAXIMUM_SHEETS), Messages.OPTION_MAXIMUM_SHEETS);
		Map<String, String> options = new LinkedHashMap<>();
		options.put(BRAILLE_CODE, values.get(BRAILLE_CODE));
		options.put(PAGE_WIDTH, values.get(PAGE_WIDTH));
		options.put(PAGE_HEIGHT, values.get(PAGE_HEIGHT));
		options.put(DUPLEX, values.get(DUPLEX));
		// Not a script option: a variable of the Pipeline's default braille style sheet.
		options.put("stylesheet-parameters", "(" + MAXIMUM_SHEETS + ":" + values.get(MAXIMUM_SHEETS) + ")");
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
