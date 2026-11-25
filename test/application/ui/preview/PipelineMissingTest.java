package application.ui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import java.io.File;
import java.io.IOException;
import java.util.Optional;

import org.daisy.streamline.api.identity.IdentityProvider;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import application.pipeline.PipelineEngine;
import application.pipeline.PipelineEngine.Route;

/**
 * Without the DAISY Pipeline, ODT and XHTML files must not fall back to Dotify: they keep the
 * Pipeline route, and the conversion fails with a message saying the Pipeline is missing.
 */
public class PipelineMissingTest {
	private String oldPath;

	@Before
	public void hideThePipeline() {
		oldPath = System.getProperty(PipelineEngine.PATH_PROPERTY);
		System.setProperty(PipelineEngine.PATH_PROPERTY, new File("does-not-exist.jar").getAbsolutePath());
	}

	@After
	public void restore() {
		if (oldPath == null) {
			System.clearProperty(PipelineEngine.PATH_PROPERTY);
		} else {
			System.setProperty(PipelineEngine.PATH_PROPERTY, oldPath);
		}
	}

	@Test
	public void thePipelineIsReportedMissing() {
		assertFalse(PipelineEngine.isAvailable());
		assertEquals(Optional.empty(), PipelineEngine.installedVersions());
	}

	@Test
	public void odtAndXhtmlFilesDontFallBackToDotify() throws IOException {
		assertEquals(Optional.of(Route.HTML), routeOf(".xhtml"));
		assertEquals(Optional.of(Route.ODT), routeOf(".odt"));
	}

	private static Optional<Route> routeOf(String extension) throws IOException {
		File f = File.createTempFile("book", extension);
		try {
			return PipelineOptions.route(IdentityProvider.newInstance().identify(f));
		} finally {
			f.delete();
		}
	}
}
