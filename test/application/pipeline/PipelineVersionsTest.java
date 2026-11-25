package application.pipeline;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.net.URI;
import java.net.URL;
import java.util.Arrays;
import java.util.List;

import org.junit.Test;

public class PipelineVersionsTest {

	@Test
	public void readsTheScriptVersionFromTheJarName() throws Exception {
		List<URL> jars = Arrays.asList(
				URI.create("file:/lib/pipeline/epub3-to-pef-10.0.1.jar").toURL(),
				URI.create("file:/lib/pipeline/dtbook-to-pef-13.0.1.jar").toURL(),
				URI.create("file:/lib/pipeline/html-to-pef-10.0.1.jar").toURL());
		assertEquals("10.0.1", PipelineEngine.jarVersion(jars, "html-to-pef"));
		assertEquals("13.0.1", PipelineEngine.jarVersion(jars, "dtbook-to-pef"));
		assertEquals("?", PipelineEngine.jarVersion(jars, "zedai-to-pef"));
	}

	@Test
	public void readsTheInstalledVersions() {
		assumeTrue("The Pipeline isn't installed", PipelineEngine.isAvailable());
		PipelineEngine.Versions v = PipelineEngine.installedVersions().get();
		assertTrue(v.getPipeline(), v.getPipeline().matches("\\d+\\.\\d+\\.\\d+"));
		assertTrue(v.getHtmlToPef(), v.getHtmlToPef().matches("\\d+\\.\\d+\\.\\d+.*"));
		assertTrue(v.getDtbookToPef(), v.getDtbookToPef().matches("\\d+\\.\\d+\\.\\d+.*"));
		System.out.println("Installed: DAISY Pipeline " + v.getPipeline() + ", html-to-pef " + v.getHtmlToPef()
				+ ", dtbook-to-pef " + v.getDtbookToPef());
	}
}
