package application.ui.preview;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.daisy.streamline.api.identity.IdentityProvider;
import org.junit.BeforeClass;
import org.junit.Test;

import application.l10n.Messages;
import application.pipeline.PipelineEngine;
import application.pipeline.PipelineEngine.Route;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

/**
 * The converter panel for an XHTML book: the order of the settings, numbers checked as they're
 * typed, the result summary, the PDF and log buttons, cancelling, and unsaved braille.
 */
public class ConverterPanelTest {

	@BeforeClass
	public static void startJavaFx() throws InterruptedException {
		ConvertedFileBarTest.startJavaFx();
	}

	@Test
	public void showsTheSettingsInOrderAndChecksNumbers() throws Exception {
		EditorWrapperController editor = open(copyOfSampleBook());
		DotifyController converter = (DotifyController)editor.getConverter().get();
		try {
			List<String> keys = ConvertedFileBarTest.onFx(() -> items(converter).stream()
					.map(OptionItem::getKey).collect(Collectors.toList()));
			assertEquals(Arrays.asList("page-width", "page-height", "line-spacing", "maximum-number-of-sheets", "include-pdf"), keys);

			// Watching the source isn't offered for books
			assertFalse(converter.canWatchSource());
			assertFalse(ConvertedFileBarTest.onFx(() -> ((CheckBox)converter.lookup("#monitorCheckbox")).isVisible()));

			// A wrong number is shown at once, and the conversion can't start
			OptionItem width = ConvertedFileBarTest.onFx(() -> item(converter, "page-width"));
			ConvertedFileBarTest.onFx(() -> {
				((TextField)width.lookup(".text-field")).setText("3x");
				return null;
			});
			assertFalse(ConvertedFileBarTest.onFx(() -> width.validProperty().get()));
			assertTrue(ConvertedFileBarTest.onFx(() -> width.getStyleClass().contains("option-invalid")));
			assertTrue(ConvertedFileBarTest.onFx(() -> applyButton(converter).isDisabled()));
			ConvertedFileBarTest.onFx(() -> {
				((TextField)width.lookup(".text-field")).setText("38");
				return null;
			});
			assertTrue(ConvertedFileBarTest.onFx(() -> width.validProperty().get()));
			assertFalse(ConvertedFileBarTest.onFx(() -> applyButton(converter).isDisabled()));
		} finally {
			close(editor);
		}
	}

	/** Templates are Dotify's: Statped's documents (DAISY Pipeline) don't offer them. */
	@Test
	public void offersNoTemplatesForPipelineDocuments() throws Exception {
		EditorWrapperController editor = open(copyOfSampleBook());
		try {
			assertFalse(editor.getConverter().get().canUseTemplates());
			assertFalse(editor.getConverter().get().canWatchSource());
		} finally {
			ConvertedFileBarTest.onFx(() -> { editor.closing(); return null; });
		}
	}

	@Test
	public void showsTheResultAndOpensThePdfAndLog() throws Exception {
		assumeTrue("The DAISY Pipeline jars aren't available", PipelineEngine.isAvailable());
		EditorWrapperController editor = open(copyOfSampleBook());
		DotifyController converter = (DotifyController)editor.getConverter().get();
		try {
			// Every status the panel shows during the conversion
			List<String> statuses = Collections.synchronizedList(new java.util.ArrayList<>());
			ConvertedFileBarTest.onFx(() -> {
				((Label)converter.lookup(".converter-status")).textProperty().addListener((o, ov, nv) -> statuses.add(nv));
				converter.setParams(Collections.singletonMap("include-pdf", "true"));
				converter.apply();
				return null;
			});
			waitFor(() -> conversions(converter) == 1, 2);
			waitFor(() -> idle(converter), 1);
			int preparing = statuses.indexOf(Messages.CONVERTER_STATUS_PREPARING.localize());
			int converting = statuses.indexOf(Messages.CONVERTER_STATUS_CONVERTING.localize());
			assertTrue("expected Preparing, then Converting: " + statuses, preparing >= 0 && converting > preparing);
			int starting = statuses.indexOf(Messages.CONVERTER_STATUS_STARTING_PIPELINE.localize());
			assertTrue("Starting the DAISY Pipeline comes first, if at all: " + statuses, starting < preparing);
			String status = ConvertedFileBarTest.onFx(() -> ((Label)converter.lookup(".converter-status")).getText());
			assertTrue(status, status.matches("(?s).*\\d+.*\\d+.*"));
			assertTrue("expected the button to say Convert again",
					ConvertedFileBarTest.onFx(() -> applyButton(converter).getText()).equals(Messages.BUTTON_APPLY.localize()));
			assertTrue("expected Open PDF", ConvertedFileBarTest.onFx(() -> converter.lookup("#openPdfButton").isVisible()));
			assertFalse("expected Open conversion log to be enabled",
					ConvertedFileBarTest.onFx(() -> converter.lookup("#openLogButton").isDisabled()));
			// The braille hasn't been saved, so closing would ask
			assertTrue(editor.hasUnsavedBraille());
		} finally {
			close(editor);
		}
	}

	@Test
	public void cancelsBeforeTheConversionStartsAndConvertsAgainAfterwards() throws Exception {
		assumeTrue("The DAISY Pipeline jars aren't available", PipelineEngine.isAvailable());
		EditorWrapperController editor = open(copyOfSampleBook());
		DotifyController converter = (DotifyController)editor.getConverter().get();
		try {
			ConvertedFileBarTest.onFx(() -> {
				converter.apply();
				converter.cancelConversion();
				return null;
			});
			waitFor(() -> idle(converter), 1);
			Thread.sleep(2000);
			assertEquals(0, conversions(converter));
			assertEquals(Messages.CONVERTER_STATUS_CANCELLED.localize(),
					ConvertedFileBarTest.onFx(() -> ((Label)converter.lookup(".converter-status")).getText()));
			assertFalse(editor.hasUnsavedBraille());
			// A new conversion still works
			ConvertedFileBarTest.onFx(() -> {
				converter.apply();
				return null;
			});
			waitFor(() -> conversions(converter) == 1, 2);
		} finally {
			close(editor);
		}
	}

	@Test
	public void cancelsARunningConversion() throws Exception {
		assumeTrue("The DAISY Pipeline jars aren't available", PipelineEngine.isAvailable());
		File book = new File("test-files/863800.xhtml");
		assumeTrue("test-files/863800.xhtml isn't available", book.isFile());
		File folder = Files.createTempDirectory("books").toFile();
		File copy = new File(folder, "863800.xhtml");
		Files.copy(book.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING);
		EditorWrapperController editor = open(copy);
		DotifyController converter = (DotifyController)editor.getConverter().get();
		try {
			ConvertedFileBarTest.onFx(() -> {
				converter.apply();
				return null;
			});
			waitFor(() -> ConvertedFileBarTest.onFx(() -> converter.lookup("#cancelButton").isVisible()), 1);
			// Let the DAISY Pipeline job start (this book takes about a minute)
			Thread.sleep(15000);
			long cancelled = System.currentTimeMillis();
			ConvertedFileBarTest.onFx(() -> {
				((Button)converter.lookup("#cancelButton")).fire();
				return null;
			});
			waitFor(() -> idle(converter), 1);
			assertTrue("expected the panel to be ready again within 5 seconds",
					System.currentTimeMillis() - cancelled < 5000);
			assertEquals(0, conversions(converter));
			assertFalse(ConvertedFileBarTest.onFx(() -> converter.lookup("#cancelButton").isVisible()));
			// The conversion log says so
			File log = new File(folder, "863800.conversion.log");
			waitFor(log::isFile, 1);
			String text = new String(Files.readAllBytes(log.toPath()), StandardCharsets.UTF_8);
			assertTrue(text, text.contains("Result: FAILED: The conversion was cancelled"));
		} finally {
			close(editor);
		}
	}

	@Test
	public void saysWhatTheConverterIsDoing() {
		// DAISY Pipeline: starting (first conversion only), preparing, converting
		assertEquals(Messages.CONVERTER_STATUS_STARTING_PIPELINE, DotifyController.runningStatus(true, false, 0));
		assertEquals(Messages.CONVERTER_STATUS_PREPARING, DotifyController.runningStatus(true, true, 0));
		assertEquals(Messages.CONVERTER_STATUS_PREPARING, DotifyController.runningStatus(true, true, 0.1));
		assertEquals(Messages.CONVERTER_STATUS_CONVERTING, DotifyController.runningStatus(true, true, PipelineEngine.PREPARED));
		assertEquals(Messages.CONVERTER_STATUS_CONVERTING, DotifyController.runningStatus(true, true, 0.7));
		// Dotify
		assertEquals(Messages.CONVERTER_STATUS_PREPARING, DotifyController.runningStatus(false, false, 0));
		assertEquals(Messages.CONVERTER_STATUS_CONVERTING, DotifyController.runningStatus(false, false, 0.5));
	}

	@Test
	public void summarizesAPefFile() throws Exception {
		File pef = File.createTempFile("summary", ".pef");
		pef.deleteOnExit();
		Files.copy(new File("installer/examples/butterfly.pef").toPath(), pef.toPath(), StandardCopyOption.REPLACE_EXISTING);
		String xml = new String(Files.readAllBytes(pef.toPath()), StandardCharsets.UTF_8);
		long pages = xml.split("<page[\\s>/]", -1).length - 1;
		String summary = DotifyController.summarize(pef).get();
		assertTrue(summary, summary.contains(String.valueOf(pages)));
		File empty = File.createTempFile("empty", ".pef");
		empty.deleteOnExit();
		assertFalse(DotifyController.summarize(empty).isPresent());
	}

	private static File copyOfSampleBook() throws Exception {
		File folder = Files.createTempDirectory("books").toFile();
		File src = new File(folder, "book.xhtml");
		Files.copy(new File("test/application/pipeline/resource-files/sample-book.xhtml").toPath(), src.toPath(),
				StandardCopyOption.REPLACE_EXISTING);
		return src;
	}

	private static EditorWrapperController open(File book) throws Exception {
		Map<String, Object> settings = StatpedTemplates.settingsFor(Route.HTML);
		return ConvertedFileBarTest.onFx(() -> EditorWrapperController.newInstance(
				IdentityProvider.newInstance().identify(book), settings));
	}

	private static void close(EditorWrapperController editor) throws Exception {
		ConvertedFileBarTest.onFx(() -> {
			editor.closing();
			return null;
		});
	}

	private static List<OptionItem> items(DotifyController converter) {
		return converter.optionItems();
	}

	private static OptionItem item(DotifyController converter, String key) {
		return items(converter).stream().filter(i -> key.equals(i.getKey())).findFirst().get();
	}

	private static Button applyButton(Node converter) {
		return (Button)converter.lookup("#applyButton");
	}

	private static int conversions(DotifyController converter) throws Exception {
		return ConvertedFileBarTest.onFx(() -> converter.successfulConversionsProperty().get());
	}

	private static boolean idle(DotifyController converter) throws Exception {
		return ConvertedFileBarTest.onFx(() -> converter.getIsIdle());
	}

	interface Check { boolean ok() throws Exception; }

	private static void waitFor(Check check, int minutes) throws Exception {
		long end = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(minutes);
		while (!check.ok()) {
			if (System.currentTimeMillis() > end) {
				throw new AssertionError("Timed out");
			}
			Thread.sleep(250);
		}
	}
}
