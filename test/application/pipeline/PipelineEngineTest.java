package application.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.util.ArrayList;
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

	@Test
	public void convertsHtmlWithStatpedsPreparation() throws Exception {
		Map<String, String> options = new LinkedHashMap<>();
		options.put("transform", "(formatter:dotify)(translator:liblouis)(dots:6)(grade:0)");
		options.put("page-width", "38");
		options.put("page-height", "29");
		options.put("hyphenation-at-page-breaks", "except-at-volume-breaks");
		options.put("stylesheet-parameters", "(skip-margin-top-of-page:true)(toc-depth:2)(include-production-notes:true)"
				+ "(hyphenation:none)(allow-volume-break-inside-leaf-section-factor:10)"
				+ "(prefer-volume-break-before-higher-level-factor:1)(maximum-number-of-sheets:50)");
		List<String> messages = new ArrayList<>();
		File pef = convert(Route.HTML, "sample-book.xhtml", options, messages);
		assertValidPef(pef);
		String xml = Files.readString(pef.toPath());
		assertTrue(xml, xml.contains("cols=\"38\" rows=\"29\""));
		// All four prepare-for-braille stylesheets ran.
		for (String step : new String[] {"prepare-for-braille.xsl", "pre-processing.xsl", "add-table-classes.xsl", "insert-boilerplate.xsl"}) {
			assertTrue("expected " + step + " in " + messages, messages.stream().anyMatch(m -> m.contains(step)));
		}
	}

	@Test
	public void keepsTheDefaultLocale() throws Exception {
		Locale before = Locale.getDefault();
		convert("000100_headings.odt", new LinkedHashMap<>());
		assertEquals(before, Locale.getDefault());
	}

	private static File convert(String sample, Map<String, String> options) throws Exception {
		return convert(Route.ODT, sample, options, new ArrayList<>());
	}

	private static File convert(Route route, String sample, Map<String, String> options, List<String> messages) throws Exception {
		File source = resource(sample);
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
