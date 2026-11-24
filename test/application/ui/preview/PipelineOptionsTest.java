package application.ui.preview;

import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.Test;

import application.pipeline.PipelineEngine.Route;

public class PipelineOptionsTest {

	@Test
	public void choosesTheRouteFromTheFileName() {
		assertEquals(Optional.of(Route.ODT), PipelineOptions.routeFor("Book.ODT", null));
		assertEquals(Optional.of(Route.HTML), PipelineOptions.routeFor("book.xhtml", null));
		assertEquals(Optional.of(Route.HTML), PipelineOptions.routeFor("book.html", null));
		assertEquals(Optional.empty(), PipelineOptions.routeFor("book.txt", null));
	}

	@Test
	public void usesTheBulktoolDefaultsForOdt() {
		Map<String, String> options = PipelineOptions.toPipelineOptions(Route.ODT, new HashMap<>());
		assertEquals(PipelineOptions.DUTCH_6_DOT, options.get("braille-code"));
		assertEquals("30", options.get("page-width"));
		assertEquals("28", options.get("page-height"));
		assertEquals("true", options.get("duplex"));
		assertEquals("single", options.get("line-spacing"));
		assertEquals("36", options.get("maximum-number-of-sheets"));
	}

	@Test
	public void usesStatpedsOptionsForHtml() {
		Map<String, String> options = PipelineOptions.toPipelineOptions(Route.HTML, new HashMap<>());
		assertEquals("(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)", options.get("transform"));
		assertEquals("38", options.get("page-width"));
		assertEquals("29", options.get("page-height"));
		assertEquals("except-at-volume-breaks", options.get("hyphenation-at-page-breaks"));
		// As bok_to_pef passes them; the converter sorts them into script options and style sheet parameters.
		assertEquals("2", options.get("toc-depth"));
		assertEquals("true", options.get("include-production-notes"));
		assertEquals("none", options.get("hyphenation"));
		assertEquals("10", options.get("allow-volume-break-inside-leaf-section-factor"));
		assertEquals("1", options.get("prefer-volume-break-before-higher-level-factor"));
		assertEquals("(skip-margin-top-of-page:true)", options.get("stylesheet-parameters"));
		assertEquals("single", options.get("line-spacing"));
		assertEquals("50", options.get("maximum-number-of-sheets"));
		assertEquals(12, options.size());
	}

	@Test
	public void usesTheValuesFromThePanel() {
		Map<String, Object> params = new HashMap<>();
		params.put("braille-code", PipelineOptions.ENGLISH_UEB_2);
		params.put("page-width", " 40 ");
		params.put("duplex", "false");
		params.put("maximum-number-of-sheets", "50");
		params.put("some-dotify-option", "ignored");
		Map<String, String> options = PipelineOptions.toPipelineOptions(Route.ODT, params);
		assertEquals(PipelineOptions.ENGLISH_UEB_2, options.get("braille-code"));
		assertEquals("40", options.get("page-width"));
		assertEquals("28", options.get("page-height"));
		assertEquals("false", options.get("duplex"));
		assertEquals("50", options.get("maximum-number-of-sheets"));
		assertEquals(6, options.size());
	}

	@Test
	public void usesThePanelsPageSizeAndSheetsForHtml() {
		Map<String, Object> params = new HashMap<>();
		params.put("page-width", "32");
		params.put("maximum-number-of-sheets", "40");
		Map<String, String> options = PipelineOptions.toPipelineOptions(Route.HTML, params);
		assertEquals("32", options.get("page-width"));
		assertEquals("29", options.get("page-height"));
		assertEquals("40", options.get("maximum-number-of-sheets"));
	}

	@Test
	public void passesDoubleLineSpacing() {
		Map<String, Object> params = new HashMap<>();
		params.put("line-spacing", "double");
		assertEquals("double", PipelineOptions.toPipelineOptions(Route.HTML, params).get("line-spacing"));
		assertEquals("double", PipelineOptions.toPipelineOptions(Route.ODT, params).get("line-spacing"));
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsAPageWidthThatIsNotANumber() {
		Map<String, Object> params = new HashMap<>();
		params.put("page-width", "wide");
		PipelineOptions.toPipelineOptions(Route.ODT, params);
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsZeroSheets() {
		Map<String, Object> params = new HashMap<>();
		params.put("maximum-number-of-sheets", "0");
		PipelineOptions.toPipelineOptions(Route.HTML, params);
	}
}
