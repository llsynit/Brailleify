package application.ui.preview;

import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

public class PipelineOptionsTest {

	@Test
	public void usesTheBulktoolDefaults() {
		Map<String, String> options = PipelineOptions.toPipelineOptions(new HashMap<>());
		assertEquals(PipelineOptions.DUTCH_6_DOT, options.get("braille-code"));
		assertEquals("30", options.get("page-width"));
		assertEquals("28", options.get("page-height"));
		assertEquals("true", options.get("duplex"));
		assertEquals("(maximum-number-of-sheets:36)", options.get("stylesheet-parameters"));
	}

	@Test
	public void usesTheValuesFromThePanel() {
		Map<String, Object> params = new HashMap<>();
		params.put("braille-code", PipelineOptions.ENGLISH_UEB_2);
		params.put("page-width", " 40 ");
		params.put("duplex", "false");
		params.put("maximum-number-of-sheets", "50");
		params.put("some-dotify-option", "ignored");
		Map<String, String> options = PipelineOptions.toPipelineOptions(params);
		assertEquals(PipelineOptions.ENGLISH_UEB_2, options.get("braille-code"));
		assertEquals("40", options.get("page-width"));
		assertEquals("28", options.get("page-height"));
		assertEquals("false", options.get("duplex"));
		assertEquals("(maximum-number-of-sheets:50)", options.get("stylesheet-parameters"));
		assertEquals(5, options.size());
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsAPageWidthThatIsNotANumber() {
		Map<String, Object> params = new HashMap<>();
		params.put("page-width", "wide");
		PipelineOptions.toPipelineOptions(params);
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsZeroSheets() {
		Map<String, Object> params = new HashMap<>();
		params.put("maximum-number-of-sheets", "0");
		PipelineOptions.toPipelineOptions(params);
	}
}
