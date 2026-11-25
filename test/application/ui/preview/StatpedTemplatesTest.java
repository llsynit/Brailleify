package application.ui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.daisy.streamline.api.config.ConfigurationDetails;
import org.daisy.streamline.api.config.ConfigurationsCatalog;
import org.daisy.streamline.api.config.ConfigurationsProviderException;
import org.junit.Test;

import application.pipeline.PipelineEngine.Route;

public class StatpedTemplatesTest {

	@Test
	public void hasOneTemplateForOdtAndOneForXhtml() {
		Set<String> keys = new StatpedTemplates().getConfigurationDetails().stream()
				.map(ConfigurationDetails::getKey).collect(Collectors.toSet());
		assertEquals(2, keys.size());
		assertTrue(keys.contains(StatpedTemplates.ODT_KEY));
		assertTrue(keys.contains(StatpedTemplates.XHTML_KEY));
	}

	@Test
	public void theTemplatesSetThePanelDefaults() throws ConfigurationsProviderException {
		StatpedTemplates templates = new StatpedTemplates();
		Map<String, Object> odt = templates.getConfiguration(StatpedTemplates.ODT_KEY);
		assertEquals(PipelineOptions.defaults(Route.ODT), odt);
		Map<String, Object> xhtml = templates.getConfiguration(StatpedTemplates.XHTML_KEY);
		assertEquals(PipelineOptions.defaults(Route.HTML), xhtml);
		assertEquals("38", xhtml.get("page-width"));
	}

	@Test
	public void theXhtmlDescriptionListsEveryParameterSentToThePipeline() {
		String description = new StatpedTemplates().getConfigurationDetails().stream()
				.filter(d -> d.getKey().equals(StatpedTemplates.XHTML_KEY))
				.findFirst().get().getDescription();
		Map<String, String> options = PipelineOptions.toPipelineOptions(Route.HTML, Collections.emptyMap());
		for (Map.Entry<String, String> e : options.entrySet()) {
			assertTrue(e.getKey(), description.contains(e.getKey() + ": " + e.getValue()));
		}
		assertTrue(description.contains("transform: " + PipelineOptions.STATPED_TRANSFORM));
	}

	@Test
	public void isFoundByTheCatalog() {
		Set<String> keys = ConfigurationsCatalog.newInstance().getConfigurationDetails().stream()
				.map(ConfigurationDetails::getKey).collect(Collectors.toSet());
		assertTrue(keys.contains(StatpedTemplates.ODT_KEY));
		assertTrue(keys.contains(StatpedTemplates.XHTML_KEY));
	}
}
