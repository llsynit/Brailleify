package application.ui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.TimeUnit;

import org.daisy.streamline.api.identity.IdentityProvider;
import org.junit.BeforeClass;
import org.junit.Test;

import application.pipeline.PipelineEngine;
import application.pipeline.PipelineEngine.Route;
import javafx.scene.control.Label;

/**
 * XHTML books are converted again only when the user clicks Apply: saving the source shows a
 * notice instead of starting a conversion.
 */
public class ManualReconvertTest {

	@BeforeClass
	public static void startJavaFx() throws InterruptedException {
		ConvertedFileBarTest.startJavaFx();
	}

	@Test
	public void savingTheSourceDoesntConvertUntilApply() throws Exception {
		assumeTrue("The DAISY Pipeline jars aren't available", PipelineEngine.isAvailable());
		File folder = Files.createTempDirectory("books").toFile();
		File src = new File(folder, "book.xhtml");
		Files.copy(new File("test/application/pipeline/resource-files/sample-book.xhtml").toPath(), src.toPath(),
				StandardCopyOption.REPLACE_EXISTING);
		EditorWrapperController editor = ConvertedFileBarTest.onFx(() -> EditorWrapperController.newInstance(
				IdentityProvider.newInstance().identify(src), StatpedTemplates.settingsFor(Route.HTML)));
		DotifyController converter = (DotifyController)editor.getConverter().get();
		try {
			assertFalse("Watch source should be off for XHTML", converter.getWatchSource());
			// Nothing converts until the user has chosen the settings and clicked Convert to braille
			Thread.sleep(2500);
			assertEquals("The first conversion should wait for the user", 0, conversions(converter));
			String button = ConvertedFileBarTest.onFx(() -> ((javafx.scene.control.Button)converter.lookup("#applyButton")).getText());
			assertEquals(application.l10n.Messages.BUTTON_CONVERT_TO_BRAILLE.localize(), button);
			// The settings are shown before the first conversion, and are used by it
			ConvertedFileBarTest.onFx(() -> {
				converter.setParams(java.util.Collections.singletonMap("line-spacing", "double"));
				converter.apply();
				return null;
			});
			waitForConversions(converter, 1);
			assertEquals("double", ConvertedFileBarTest.onFx(() -> converter.getParams().get("line-spacing")));
			button = ConvertedFileBarTest.onFx(() -> ((javafx.scene.control.Button)converter.lookup("#applyButton")).getText());
			assertEquals(application.l10n.Messages.BUTTON_APPLY.localize(), button);

			// Save an edit to the source, as the Source tab would
			String html = new String(Files.readAllBytes(src.toPath()), StandardCharsets.UTF_8);
			Files.write(src.toPath(), html.replace("Eksempelbok", "Eksempelbok endret").getBytes(StandardCharsets.UTF_8));
			src.setLastModified(System.currentTimeMillis() + 2000);
			Thread.sleep(3000);
			assertEquals("No conversion should start by itself", 1, conversions(converter));
			String status = ConvertedFileBarTest.onFx(() -> ((Label)converter.lookup(".converter-status")).getText());
			assertTrue(status, status.contains("book.xhtml"));

			// Apply converts again (no unsaved edits, so nothing is asked)
			ConvertedFileBarTest.onFx(() -> {
				converter.apply();
				return null;
			});
			waitForConversions(converter, 2);
		} finally {
			ConvertedFileBarTest.onFx(() -> {
				editor.closing();
				return null;
			});
		}
	}

	private static int conversions(DotifyController converter) throws Exception {
		return ConvertedFileBarTest.onFx(() -> converter.successfulConversionsProperty().get());
	}

	private static void waitForConversions(DotifyController converter, int expected) throws Exception {
		long end = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(2);
		while (conversions(converter) < expected && System.currentTimeMillis() < end) {
			Thread.sleep(300);
		}
		assertEquals(expected, conversions(converter));
	}
}
