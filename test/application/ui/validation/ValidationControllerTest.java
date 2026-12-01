package application.ui.validation;

import static org.junit.Assert.assertEquals;

import java.net.URL;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.daisy.streamline.api.validity.ValidationReport;
import org.daisy.streamline.api.validity.ValidatorMessage;
import org.junit.BeforeClass;
import org.junit.Test;

import application.ui.preview.ConvertedFileBarTest;
import javafx.application.Platform;
import javafx.scene.control.ListView;

/** The problems can be copied, one or more at a time or all of them. */
public class ValidationControllerTest {

	@BeforeClass
	public static void startJavaFx() throws InterruptedException {
		ConvertedFileBarTest.startJavaFx();
	}

	private static <T> T onFx(Supplier<T> s) throws Exception {
		CompletableFuture<T> f = new CompletableFuture<>();
		Platform.runLater(() -> {
			try {
				f.complete(s.get());
			} catch (RuntimeException e) {
				f.completeExceptionally(e);
			}
		});
		try {
			return f.get(60, TimeUnit.SECONDS);
		} catch (java.util.concurrent.TimeoutException e) {
			// Record what every thread was doing, so the cause of a timeout can be found
			// (build/fx-hang.txt). (It once was JavaFX shutting down after another test closed the
			// last window; ConvertedFileBarTest.startJavaFx now prevents that.)
			StringBuilder sb = new StringBuilder();
			for (java.util.Map.Entry<Thread, StackTraceElement[]> en : Thread.getAllStackTraces().entrySet()) {
				sb.append("== ").append(en.getKey().getName()).append(" ").append(en.getKey().getState()).append("\n");
				for (StackTraceElement el : en.getValue()) sb.append("   at ").append(el).append("\n");
			}
			java.nio.file.Files.writeString(java.nio.file.Path.of("build/fx-hang.txt"), sb.toString());
			throw e;
		}
	}

	private static ValidatorMessage message(String text, int line) {
		return new ValidatorMessage.Builder(ValidatorMessage.Type.ERROR).message(text).lineNumber(line).build();
	}

	@Test
	public void copiesTheSelectedProblemsOrAllOfThem() throws Exception {
		ValidatorMessage first = message("First problem", 1);
		ValidatorMessage second = message("Second problem", 2);
		ValidatorMessage third = message("Third problem", 3);
		ValidationReport report = new ValidationReport.Builder(new URL("file:/book.pef")).valid(false)
				.addMessage(first).addMessage(second).addMessage(third).build();
		String nl = System.lineSeparator();
		String[] copied = onFx(() -> {
			ValidationController c = new ValidationController();
			c.setModel(report, m -> {});
			@SuppressWarnings("unchecked")
			ListView<Object> list = (ListView<Object>) c.lookup(".list-view");
			list.getSelectionModel().selectIndices(0, 2);
			// The text that is put on the clipboard. (The clipboard isn't read back: on macOS that
			// can wait for another program, and CopySupportTest checks the clipboard.)
			return new String[] {c.copySelected(), c.copyAll()};
		});
		assertEquals(first + nl + third, copied[0]);
		assertEquals(first + nl + second + nl + third, copied[1]);
	}
}
