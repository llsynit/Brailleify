package application.ui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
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
		assertEquals(PipelineOptions.NORWEGIAN_6_DOT, options.get("braille-code"));
		assertEquals("30", options.get("page-width"));
		assertEquals("28", options.get("page-height"));
		assertEquals("true", options.get("duplex"));
		assertEquals("single", options.get("line-spacing"));
		assertEquals("36", options.get("maximum-number-of-sheets"));
		assertEquals("false", options.get("include-pdf"));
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
		assertEquals("false", options.get("include-pdf"));
		assertEquals(13, options.size());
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
		assertEquals(7, options.size());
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

	@Test
	public void passesIncludePdf() {
		Map<String, Object> params = new HashMap<>();
		params.put("include-pdf", "true");
		assertEquals("true", PipelineOptions.toPipelineOptions(Route.HTML, params).get("include-pdf"));
		assertEquals("true", PipelineOptions.toPipelineOptions(Route.ODT, params).get("include-pdf"));
	}

	@Test
	public void showsIncludePdfInThePanel() {
		for (Route route : Route.values()) {
			assertEquals(1, PipelineOptions.userOptions(route).stream()
					.filter(o -> "include-pdf".equals(o.getKey())).count());
		}
	}

	@Test(expected = IllegalArgumentException.class)
	public void rejectsAnIncludePdfValueThatIsNotYesOrNo() {
		Map<String, Object> params = new HashMap<>();
		params.put("include-pdf", "maybe");
		PipelineOptions.toPipelineOptions(Route.HTML, params);
	}

	@Test
	public void checksNumbersAsTheyAreTyped() {
		assertTrue(PipelineOptions.isNumber("page-width"));
		assertTrue(PipelineOptions.isNumber("page-height"));
		assertTrue(PipelineOptions.isNumber("maximum-number-of-sheets"));
		assertFalse(PipelineOptions.isNumber("line-spacing"));
		// Empty means the default, so it's fine
		assertNull(PipelineOptions.checkNumber("page-width", ""));
		assertNull(PipelineOptions.checkNumber("page-width", " 38 "));
		String error = PipelineOptions.checkNumber("page-width", "3x");
		assertNotNull(error);
		assertTrue(error, error.contains("3x"));
		assertNotNull(PipelineOptions.checkNumber("maximum-number-of-sheets", "0"));
		assertNotNull(PipelineOptions.checkNumber("page-height", "-2"));
	}

	@Test
	public void keepsTheOrderOfTheOptions() {
		List<String> keys = PipelineOptions.userOptions(Route.HTML).stream().map(o -> o.getKey()).collect(Collectors.toList());
		assertEquals(Arrays.asList("page-width", "page-height", "line-spacing", "maximum-number-of-sheets", "include-pdf"), keys);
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

	/** Word and ODT documents are converted to Norwegian 6-dot braille unless another code is chosen. */
	@Test
	public void convertsWordDocumentsToNorwegianBrailleByDefault() throws Exception {
		java.io.File docx = new java.io.File(getClass().getResource("/application/pipeline/resource-files/golden-afternoon.docx").toURI());
		java.io.File pef = java.io.File.createTempFile("brailleify-test-", ".pef");
		pef.deleteOnExit();
		application.pipeline.PipelineEngine.getInstance().convert(Route.DOCX, docx, pef,
				PipelineOptions.toPipelineOptions(Route.DOCX, new HashMap<>()), m -> {}, null);
		String xml = java.nio.file.Files.readString(pef.toPath());
		// "ALL in the golden afternoon": Norwegian marks a word in capitals with dot 6 twice
		// (Dutch: dots 4-5), and a capital letter with dot 6 (Dutch: dots 4-6).
		assertTrue(xml, xml.contains("\u2820\u2820\u2801\u2807\u2807"));
		assertTrue("expected no Dutch capital signs", !xml.contains("\u2818\u2801\u2807\u2807") && !xml.contains("\u2828"));
	}
}
