/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui.preview;

import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.daisy.streamline.api.config.ConfigurationDetails;
import org.daisy.streamline.api.config.ConfigurationsProvider;
import org.daisy.streamline.api.config.ConfigurationsProviderException;

import application.l10n.Messages;
import application.pipeline.PipelineEngine.Route;

/**
 * Statped's built-in templates, shown in the template dialog when a document is converted: one
 * for ODT documents and one for XHTML books. Applying one sets the converter panel to the
 * defaults for that kind of file. The XHTML template's description lists every parameter that is
 * sent to the DAISY Pipeline, taken from {@link PipelineOptions} so it always matches the
 * conversion.
 */
public final class StatpedTemplates implements ConfigurationsProvider {
	/** The identifiers of these templates start with this, so the dialog can list them first. */
	public static final String KEY_PREFIX = "statped-";
	static final String ODT_KEY = KEY_PREFIX + "odt";
	static final String XHTML_KEY = KEY_PREFIX + "xhtml";

	/**
	 * Gets the settings of Statped's template for a kind of conversion, as the converter panel
	 * keys them.
	 *
	 * @param route the kind of conversion
	 * @return the settings
	 */
	public static Map<String, Object> settingsFor(Route route) {
		return new LinkedHashMap<>(PipelineOptions.defaults(route));
	}

	/**
	 * Returns true if a file of this name is converted with the DAISY Pipeline (Statped's
	 * settings: Word, ODT and XHTML), false if it's converted with Dotify.
	 *
	 * @param fileName the file name
	 * @return true for the DAISY Pipeline
	 */
	public static boolean isConvertedWithPipeline(String fileName) {
		return PipelineOptions.routeFor(fileName, null).isPresent();
	}

	/**
	 * Gets Statped's settings for a file that is converted with the DAISY Pipeline.
	 *
	 * @param fileName the file name
	 * @return the settings, or nothing if the file is converted with Dotify
	 */
	public static Optional<Map<String, Object>> settingsForFile(String fileName) {
		return PipelineOptions.routeFor(fileName, null).map(StatpedTemplates::settingsFor);
	}

	/**
	 * @param key a template's key
	 * @return true if it's one of these templates
	 */
	public static boolean isStatpedTemplate(String key) {
		return key != null && key.startsWith(KEY_PREFIX);
	}

	private final Set<ConfigurationDetails> details;

	/**
	 * Creates the templates. Called by the service loader.
	 */
	public StatpedTemplates() {
		Set<ConfigurationDetails> d = new HashSet<>();
		d.add(new ConfigurationDetails.Builder(ODT_KEY)
				.niceName(Messages.TEMPLATE_STATPED_ODT_NAME.localize())
				.description(Messages.TEMPLATE_STATPED_ODT_DESCRIPTION.localize())
				.build());
		d.add(new ConfigurationDetails.Builder(XHTML_KEY)
				.niceName(Messages.TEMPLATE_STATPED_XHTML_NAME.localize())
				.description(Messages.TEMPLATE_STATPED_XHTML_DESCRIPTION.localize() + "\n"
						+ describe(PipelineOptions.toPipelineOptions(Route.HTML, Collections.emptyMap())))
				.build());
		this.details = Collections.unmodifiableSet(d);
	}

	/**
	 * Lists the options one per line, as "name: value".
	 *
	 * @param options the options
	 * @return the list
	 */
	static String describe(Map<String, String> options) {
		return options.entrySet().stream()
				.map(e -> e.getKey() + ": " + e.getValue())
				.collect(Collectors.joining("\n"));
	}

	@Override
	public Set<ConfigurationDetails> getConfigurationDetails() {
		return details;
	}

	@Override
	public Map<String, Object> getConfiguration(String key) throws ConfigurationsProviderException {
		Route route;
		if (ODT_KEY.equals(key)) {
			route = Route.ODT;
		} else if (XHTML_KEY.equals(key)) {
			route = Route.HTML;
		} else {
			throw new ConfigurationsProviderException("No Statped template with key: " + key);
		}
		return settingsFor(route);
	}
}
