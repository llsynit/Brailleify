package application.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.daisy.streamline.api.validity.ValidationReport;
import org.daisy.streamline.api.validity.Validator;
import org.daisy.streamline.api.validity.ValidatorFactoryMaker;
import org.junit.Assume;
import org.junit.BeforeClass;
import org.junit.Test;

import application.pipeline.PipelineEngine.Route;

/**
 * Converts the sample ODT files with the DAISY Pipeline, in the same JVM as Brailleify's own
 * Dotify, and checks the result with Brailleify's PEF validator.
 */
public class PipelineEngineTest {

	@BeforeClass
	public static void requirePipeline() {
		Assume.assumeTrue("The DAISY Pipeline jars aren't available", PipelineEngine.isAvailable());
	}

	@Test
	public void convertsOdtToValidPef() throws Exception {
		File pef = convert("000100_headings.odt", new LinkedHashMap<>());
		assertValidPef(pef);
		String xml = Files.readString(pef.toPath());
		assertTrue("expected braille in the PEF", xml.contains("<row>"));
	}

	@Test
	public void appliesPageSizeDuplexAndBrailleCode() throws Exception {
		Map<String, String> options = new LinkedHashMap<>();
		options.put("page-width", "30");
		options.put("page-height", "28");
		options.put("duplex", "true");
		options.put("braille-code", "(liblouis-table:\"nl-NL-g0.utb\")");
		File pef = convert("000600_simple_image.odt", options);
		assertValidPef(pef);
		String xml = Files.readString(pef.toPath());
		assertTrue(xml, xml.contains("cols=\"30\" rows=\"28\""));
		assertTrue(xml, xml.contains("duplex=\"true\""));
	}

	/** The options Brailleify uses for HTML (PipelineOptions), as bok_to_pef passes them. */
	private static Map<String, String> statpedOptions(String lineSpacing) {
		Map<String, String> options = new LinkedHashMap<>();
		options.put("transform", "(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)");
		options.put("toc-depth", "2");
		options.put("include-production-notes", "true");
		options.put("hyphenation", "none");
		options.put("hyphenation-at-page-breaks", "except-at-volume-breaks");
		options.put("allow-volume-break-inside-leaf-section-factor", "10");
		options.put("prefer-volume-break-before-higher-level-factor", "1");
		options.put("stylesheet-parameters", "(skip-margin-top-of-page:true)");
		options.put("page-width", "38");
		options.put("page-height", "29");
		options.put("line-spacing", lineSpacing);
		options.put("maximum-number-of-sheets", "50");
		return options;
	}

	@Test
	public void convertsHtmlWithStatpedsPreparation() throws Exception {
		List<String> messages = new ArrayList<>();
		File pef = convert(Route.HTML, resource("sample-book.xhtml"), statpedOptions("single"), messages);
		assertValidPef(pef);
		String xml = Files.readString(pef.toPath());
		assertTrue(xml, xml.contains("cols=\"38\" rows=\"29\""));
		// All four prepare-for-braille stylesheets ran.
		for (String step : new String[] {"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl"}) {
			assertTrue("expected " + step + " in " + messages, messages.stream().anyMatch(m -> m.contains(step)));
		}
	}

	@Test
	public void doubleLineSpacingLeavesEmptyRowsBetweenLines() throws Exception {
		String single = Files.readString(convert(Route.HTML, resource("sample-book.xhtml"), statpedOptions("single"), new ArrayList<>()).toPath());
		String doubled = Files.readString(convert(Route.HTML, resource("sample-book.xhtml"), statpedOptions("double"), new ArrayList<>()).toPath());
		assertTrue("expected more pages with double line spacing", countPages(doubled) > countPages(single));
		// Double spacing is encoded as rowgap="4" (one empty line after the row) on the body text rows.
		// (Every PEF has rowgap="0" on its volume element, so only rows are checked.)
		assertTrue("expected rows with rowgap=\"4\" with double line spacing", doubled.contains("<row rowgap=\"4\">"));
		assertTrue("expected no rows with a rowgap with single line spacing", !single.contains("<row rowgap="));
		// The title page (page 1) is exactly the same as with single line spacing.
		String[] pages = doubled.split("<page>");
		assertEquals("expected the title page to be the same as with single spacing",
				single.split("<page>")[1].split("</page>")[0], pages[1].split("</page>")[0]);
		// Double spacing starts with the first table of contents (for the whole book).
		String contents = "\u280a\u281d\u281d\u2813\u2815\u2807\u2819\u2800\u280b\u2815\u2817\u2800\u2813\u2811\u2807\u2811"; // "innhold for hele"
		String tocPage = java.util.Arrays.stream(pages).filter(p -> p.contains(contents)).findFirst().orElse("");
		assertTrue("expected the table of contents to be double-spaced", tocPage.contains("<row rowgap=\"4\">"));
		// Level 1 headings and their \u2809 underline stay single-spaced.
		java.util.regex.Matcher underline = java.util.regex.Pattern
				.compile("(<row[^>]*>[^<]*</row>\\s*){2}<row[^>]*>\u2800*\u2809{4,}\u2800*</row>").matcher(doubled);
		int headings = 0;
		while (underline.find()) {
			headings++;
			assertTrue("expected a single-spaced level 1 heading: " + underline.group(), !underline.group().contains("rowgap"));
		}
		assertTrue("expected level 1 headings with an underline", headings > 0);
	}

	/**
	 * Converts the real book in test-files/863800.xhtml (not in the repository; the test is
	 * skipped without it) with double line spacing, and checks the conversion log.
	 */
	@Test
	public void convertsTheTestBookAndLogsWhatWasNotSupported() throws Exception {
		File book = new File("test-files/863800.xhtml");
		Assume.assumeTrue("test-files/863800.xhtml isn't available", book.isFile());
		List<String> messages = new ArrayList<>();
		File pef = File.createTempFile("brailleify-test-", ".pef");
		pef.deleteOnExit();
		List<File> logs = new ArrayList<>();
		File log = PipelineEngine.getInstance().convert(Route.HTML, book, pef, statpedOptions("double"), messages::add, null, logs::add);
		assertValidPef(pef);
		// The log is saved next to the source file.
		assertEquals(new File("test-files/863800.conversion.log").getAbsoluteFile(), log.getAbsoluteFile());
		assertEquals(Collections.singletonList(log), logs);
		String text = Files.readString(log.toPath());
		assertTrue(text, text.contains("Result: SUCCESS"));
		assertTrue(text, text.contains("Produced by DAISY Pipeline 1.15.5, script html-to-pef 10.0.1"));
		assertTrue(text, text.contains("Not supported (left out): include-production-notes=true, skip-margin-top-of-page=true."));
		assertTrue(text, text.contains("line-spacing=double"));
		assertTrue(text, text.contains("Style sheet: braille.scss (Statped)"));
		assertTrue(text, text.contains("Double line spacing: starts with the first table of contents, title page and level 1 headings unchanged"));
		assertTrue(text, text.contains("was added to a working copy of braille.scss; the original is unchanged"));
		assertTrue(text, !text.contains("Warning: double line spacing"));
		assertTrue(text, text.contains("===== DAISY Pipeline log ====="));
		assertTrue("expected the report in the messages: " + messages,
				messages.stream().anyMatch(m -> m.startsWith("Produced by DAISY Pipeline")));
	}

	@Test
	public void writesALogWhenTheConversionFails() throws Exception {
		File dir = Files.createTempDirectory("brailleify-test").toFile();
		File broken = new File(dir, "broken.xhtml");
		Files.writeString(broken.toPath(), "<html xmlns=\"http://www.w3.org/1999/xhtml\"><body><p>Not closed</body></html>");
		File pef = new File(dir, "broken.pef");
		List<File> logs = new ArrayList<>();
		try {
			PipelineEngine.getInstance().convert(Route.HTML, broken, pef, statpedOptions("single"), null, null, logs::add);
			fail("expected the conversion to fail");
		} catch (IOException e) {
			File log = new File(dir, "broken.conversion.log");
			assertTrue("expected the log's location in: " + e.getMessage(), e.getMessage().endsWith("Log: " + log));
			assertEquals(Collections.singletonList(log), logs);
			String text = Files.readString(log.toPath());
			assertTrue(text, text.contains("Brailleify conversion of broken.xhtml"));
			assertTrue(text, text.contains("DAISY Pipeline: 1.15.5"));
			assertTrue(text, text.contains("Result: FAILED: Preparing for braille failed in prepare-for-braille.xsl"));
			assertTrue(text, text.contains("===== Error ====="));
			assertTrue(text, text.contains("(The Pipeline didn't run.)"));
		}
	}

	private static int countPages(String pef) {
		return pef.split("<page>", -1).length - 1;
	}

	@Test
	public void savesAPdfNextToTheSourceWhenAskedFor() throws Exception {
		Map<String, String> odtOptions = new LinkedHashMap<>();
		odtOptions.put("include-pdf", "true");
		assertPdfNextToSource(Route.ODT, resource("000100_headings.odt"), odtOptions);
		Map<String, String> htmlOptions = statpedOptions("single");
		htmlOptions.put("include-pdf", "true");
		assertPdfNextToSource(Route.HTML, resource("sample-book.xhtml"), htmlOptions);
	}

	private static void assertPdfNextToSource(Route route, File source, Map<String, String> options) throws Exception {
		File pdf = new File(source.getParentFile(), source.getName().replaceAll("\\.[^.]*$", "") + ".pdf");
		Files.deleteIfExists(pdf.toPath());
		try {
			List<String> messages = new ArrayList<>();
			assertValidPef(convert(route, source, options, messages));
			assertTrue("expected " + pdf, pdf.isFile());
			byte[] start = Arrays.copyOf(Files.readAllBytes(pdf.toPath()), 5);
			assertEquals("%PDF-", new String(start, StandardCharsets.US_ASCII));
			assertTrue("expected the PDF in the messages: " + messages,
					messages.contains("PDF (ASCII braille): " + pdf));
		} finally {
			Files.deleteIfExists(pdf.toPath());
		}
	}

	/**
	 * Microsoft Word saves ODT files without text:sequence-decls and odt2daisy needs it; it's
	 * added to a copy (OdtCompatibility).
	 */
	@Test
	public void convertsAnOdtSavedByWord() throws Exception {
		List<String> messages = new ArrayList<>();
		File pef = convert(Route.ODT, resource("golden-afternoon-saved-by-word.odt"), new LinkedHashMap<>(), messages);
		assertValidPef(pef);
		assertTrue(Files.readString(pef.toPath()).contains("<row>"));
		assertTrue(messages.toString(), messages.stream().anyMatch(m -> m.contains("as ODT files from Microsoft Word do")));
	}

	/**
	 * The same document with headings (three levels), a bulleted list with a nested list, and a
	 * numbered list, as ODT and as Word: both keep the structure and give the same braille.
	 */
	@Test
	public void keepsHeadingsAndListsFromOdtAndWord() throws Exception {
		String braille = null;
		for (String name : new String[] {"headings-and-lists.odt", "headings-and-lists.docx"}) {
			File folder = Files.createTempDirectory("brailleify-daisy-xml-test").toFile();
			Map<String, String> options = new LinkedHashMap<>();
			options.put("brailleify-daisy-xml-folder", folder.getPath());
			// Norwegian 6-dot, Brailleify's default for Word and ODT
			options.put("braille-code", "(liblouis-table:\"no-no-g0.utb\")");
			Route route = name.endsWith(".docx") ? Route.DOCX : Route.ODT;
			List<String> messages = new ArrayList<>();
			File pef = convert(route, resource(name), options, messages);
			assertValidPef(pef);
			assertTrue(messages.toString(), messages.contains(
					"Style sheet: statped-odt-docx-style.scss (a simple version of Statped's, for Word and ODT documents)"));
			String xml = Files.readString(new File(folder, "headings-and-lists.xml").toPath());
			String body = xml.substring(xml.indexOf("<bodymatter"));
			assertEquals(name, 1, count(body, "<h1"));
			assertEquals(name, 3, count(body, "<h2"));
			assertEquals(name, 1, count(body, "<h3"));
			assertEquals(name, 3, count(body, "<list"));
			assertEquals(name, 9, count(body, "<li"));
			assertTrue(name, body.contains("type=\"ol\""));
			// The style sheet for Word and ODT (statped-odt-docx-style.scss): bullets ⠤⠤, and
			// the number on the same line as the item ("1. Vask bærene.").
			String written = Files.readString(pef.toPath());
			assertTrue(name, written.contains("\u2824\u2824\u2800\u2820\u2811\u280f\u2807\u2811\u2817")); // ⠤⠤ Epler
			assertTrue(name, written.contains("\u283c\u2801\u2804\u2800\u2820\u2827\u2801\u280e\u2805")); // 1. Vask
			String rows = String.join("\n", written.split("<row"));
			if (braille == null) {
				braille = rows.substring(rows.indexOf("<page"));
			} else {
				assertEquals("expected the same braille from ODT and Word", braille, rows.substring(rows.indexOf("<page")));
			}
		}
	}

	private static long rowsWithText(String pef) {
		return java.util.regex.Pattern.compile("<row[^>]*>([^<]*)</row>").matcher(pef).results()
				.filter(m -> !m.group(1).replace("\u2800", "").isEmpty()).count();
	}

	private static int count(String text, String start) {
		return text.split(java.util.regex.Pattern.quote(start) + "[ >]", -1).length - 1;
	}

	/**
	 * An ODT with headings and lists, edited and saved in Microsoft Word. Word puts
	 * text:continue-numbering on every list, which made odt2daisy loop until Java ran out of
	 * memory (fixed in odt2daisy.xsl, find-offset-numbering-list).
	 */
	@Test(timeout = 120000)
	public void convertsListsFromAnOdtSavedByWord() throws Exception {
		File folder = Files.createTempDirectory("brailleify-daisy-xml-test").toFile();
		Map<String, String> options = new LinkedHashMap<>();
		options.put("brailleify-daisy-xml-folder", folder.getPath());
		File pef = convert(Route.ODT, resource("headings-and-lists-saved-by-word.odt"), options, new ArrayList<>());
		assertValidPef(pef);
		String xml = Files.readString(new File(folder, "headings-and-lists-saved-by-word.xml").toPath());
		String body = xml.substring(xml.indexOf("<bodymatter"));
		assertEquals(3, count(body, "<list"));
		assertEquals(9, count(body, "<li"));
		assertEquals(5, count(body, "<h1") + count(body, "<h2") + count(body, "<h3"));
		// The numbered list starts at 1, although Word says it continues the bulleted list.
		assertTrue(body, body.contains("type=\"ol\"") && !body.matches("(?s).*type=\"ol\"[^>]*start=\"[2-9].*"));
	}

	/**
	 * A Word document isn't left open after it has been converted: on Windows that kept Word from
	 * saving it. Checked with lsof, so only where lsof is available (macOS, Linux).
	 */
	@Test
	public void leavesTheWordDocumentClosed() throws Exception {
		Assume.assumeTrue("lsof isn't available", new File("/usr/sbin/lsof").canExecute() || new File("/usr/bin/lsof").canExecute());
		File docx = File.createTempFile("brailleify-closed-", ".docx");
		docx.deleteOnExit();
		Files.copy(resource("headings-and-lists.docx").toPath(), docx.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
		convert(Route.DOCX, docx, new LinkedHashMap<>(), new ArrayList<>());
		Process lsof = new ProcessBuilder("lsof", "-p", String.valueOf(ProcessHandle.current().pid()))
				.redirectErrorStream(true).start();
		String open = new String(lsof.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
		lsof.waitFor();
		String lines = java.util.Arrays.stream(open.split("\n")).filter(l -> l.contains(docx.getName())).collect(java.util.stream.Collectors.joining("\n"));
		assertTrue("the Word document is still open after converting: " + lines, lines.isEmpty());
	}

	@Test
	public void convertsWordToValidPef() throws Exception {
		List<String> messages = new ArrayList<>();
		File pef = convert(Route.DOCX, resource("golden-afternoon.docx"), new LinkedHashMap<>(), messages);
		assertValidPef(pef);
		assertTrue(messages.toString(), messages.stream().anyMatch(m -> m.contains("word-to-dtbook")));
		assertTrue(Files.readString(pef.toPath()).contains("<row>"));
	}

	/**
	 * Word and ODT documents become DAISY XML first. The XML can be kept, edited, and converted
	 * instead of the document (the DAISY XML tab).
	 */
	@Test
	public void convertsTheEditedDaisyXmlInsteadOfTheDocument() throws Exception {
		File folder = Files.createTempDirectory("brailleify-daisy-xml-test").toFile();
		Map<String, String> keep = new LinkedHashMap<>();
		keep.put("brailleify-daisy-xml-folder", folder.getPath());
		List<String> first = new ArrayList<>();
		String original = Files.readString(convert(Route.DOCX, resource("golden-afternoon.docx"), keep, first).toPath());
		File xml = new File(folder, "golden-afternoon.xml");
		assertTrue("expected the DAISY XML to be kept: " + java.util.Arrays.toString(folder.list()), xml.isFile());
		String text = Files.readString(xml.toPath());
		// word-to-dtbook writes the book on one line; Brailleify indents it so it's readable.
		assertTrue("expected the DAISY XML to be indented", text.contains("<level1>\n") || text.contains("<level1>\r\n"));
		assertTrue("expected the paragraphs on lines of their own", text.split("\n").length > 40);
		// Edit: add a paragraph at the start of the book's text.
		String edited = text.replaceFirst("(<level1[^>]*>)", "$1<p>Edited in Brailleify.</p>");
		assertTrue("expected a level1 in " + xml, !edited.equals(text));
		Files.writeString(xml.toPath(), edited);
		Map<String, String> useXml = new LinkedHashMap<>();
		useXml.put("brailleify-daisy-xml", xml.getPath());
		List<String> second = new ArrayList<>();
		File pef = convert(Route.DOCX, resource("golden-afternoon.docx"), useXml, second);
		assertValidPef(pef);
		assertTrue(second.toString(), second.stream().anyMatch(m -> m.contains("edited; the document itself wasn't read")));
		assertTrue(second.toString(), second.stream().noneMatch(m -> m.contains("word-to-dtbook")));
		String converted = Files.readString(pef.toPath());
		// Pages are filled with empty rows down to the page number, so count the rows with text.
		assertTrue("expected more rows with text with the added paragraph",
				rowsWithText(converted) > rowsWithText(original));
	}

	@Test
	public void writesNoPdfByDefault() throws Exception {
		File source = resource("000100_headings.odt");
		File pdf = new File(source.getParentFile(), "000100_headings.pdf");
		Files.deleteIfExists(pdf.toPath());
		convert("000100_headings.odt", new LinkedHashMap<>());
		assertTrue("expected no PDF", !pdf.exists());
	}

	@Test
	public void keepsTheDefaultLocale() throws Exception {
		Locale before = Locale.getDefault();
		convert("000100_headings.odt", new LinkedHashMap<>());
		assertEquals(before, Locale.getDefault());
	}

	private static File convert(String sample, Map<String, String> options) throws Exception {
		return convert(Route.ODT, resource(sample), options, new ArrayList<>());
	}

	private static File convert(Route route, File source, Map<String, String> options, List<String> messages) throws Exception {
		File pef = File.createTempFile("brailleify-test-", ".pef");
		pef.deleteOnExit();
		List<Double> progress = new ArrayList<>();
		PipelineEngine.getInstance().convert(route, source, pef, options, messages::add, progress::add);
		assertTrue("expected progress up to 1", progress.contains(1.0));
		return pef;
	}

	/** Uses Brailleify's own validator, so this also checks that both can run in one JVM. */
	private static void assertValidPef(File pef) throws Exception {
		Validator validator = ValidatorFactoryMaker.newInstance().newValidator("application/x-pef+xml");
		ValidationReport report = validator.validate(pef.toURI().toURL());
		assertTrue("invalid PEF: " + report.getMessages(), report.isValid());
	}

	private static File resource(String name) throws URISyntaxException {
		return new File(PipelineEngineTest.class.getResource("resource-files/" + name).toURI());
	}
}
