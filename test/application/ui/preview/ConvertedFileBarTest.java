package application.ui.preview;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import javax.imageio.ImageIO;

import org.daisy.streamline.api.identity.IdentityProvider;
import org.junit.BeforeClass;
import org.junit.Test;

import application.pipeline.PipelineEngine.Route;
import javafx.application.Platform;
import javafx.scene.Scene;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Stage;

/**
 * The bar with the braille file's name and the Save button is shown above the preview of a
 * converted document, built the way the main window builds it.
 */
public class ConvertedFileBarTest {
	interface FxCall<T> { T call() throws Exception; }

	@BeforeClass
	public static void startJavaFx() throws InterruptedException {
		CountDownLatch started = new CountDownLatch(1);
		try {
			Platform.startup(started::countDown);
		} catch (IllegalStateException e) {
			started.countDown(); // already started
		}
		started.await();
		// Keep JavaFX running when a test closes the last window (for example a dialog). Otherwise
		// JavaFX shuts down, and every later JavaFX test waits for it forever.
		Platform.setImplicitExit(false);
	}

	static <T> T onFx(FxCall<T> c) throws Exception {
		AtomicReference<T> result = new AtomicReference<>();
		AtomicReference<Exception> error = new AtomicReference<>();
		CountDownLatch done = new CountDownLatch(1);
		Platform.runLater(() -> {
			try {
				result.set(c.call());
			} catch (Exception e) {
				error.set(e);
			} finally {
				done.countDown();
			}
		});
		done.await();
		if (error.get() != null) {
			throw error.get();
		}
		return result.get();
	}

	@Test
	public void aConvertedDocumentHasTheBar() throws Exception {
		File folder = Files.createTempDirectory("books").toFile();
		File src = new File(folder, "book.xhtml");
		Files.copy(new File("test/application/pipeline/resource-files/sample-book.xhtml").toPath(), src.toPath(),
				StandardCopyOption.REPLACE_EXISTING);
		EditorWrapperController editor = onFx(() -> EditorWrapperController.newInstance(
				IdentityProvider.newInstance().identify(src), StatpedTemplates.settingsFor(Route.HTML)));
		assertTrue("Expected the bar above the preview", editor.getConvertedFileBar() != null);

		// Optionally save a picture of the real view after the conversion (for checking by eye).
		String out = System.getenv("SNAP_OUT");
		if (out != null) {
			Scene scene = onFx(() -> {
				Scene s = new Scene(editor, 1100, 650);
				Stage st = new Stage();
				st.setScene(s);
				st.show();
				return s;
			});
			DotifyController converter = (DotifyController)editor.getConverter().get();
			onFx(() -> {
				converter.apply();
				return null;
			});
			long end = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(2);
			while (converter.successfulConversionsProperty().get() == 0 && System.currentTimeMillis() < end) {
				Thread.sleep(500);
			}
			Thread.sleep(3000);
			onFx(() -> {
				WritableImage img = scene.snapshot(null);
				PixelReader r = img.getPixelReader();
				BufferedImage b = new BufferedImage((int)img.getWidth(), (int)img.getHeight(), BufferedImage.TYPE_INT_ARGB);
				for (int y = 0; y < b.getHeight(); y++) for (int x = 0; x < b.getWidth(); x++) b.setRGB(x, y, r.getArgb(x, y));
				ImageIO.write(b, "png", new File(out));
				return null;
			});
		}
		onFx(() -> {
			editor.closing();
			return null;
		});
	}

	@Test
	public void aBrailleFileOpenedDirectlyHasNoBar() throws Exception {
		File pef = File.createTempFile("book", ".pef");
		Files.copy(new File("installer/examples/butterfly.pef").toPath(), pef.toPath(), StandardCopyOption.REPLACE_EXISTING);
		EditorWrapperController editor = onFx(() -> EditorWrapperController.newInstance(
				IdentityProvider.newInstance().identify(pef), null));
		assertNull(editor.getConvertedFileBar());
		onFx(() -> {
			editor.closing();
			return null;
		});
	}
}
