package application.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.BeforeClass;
import org.junit.Test;

import application.ui.preview.ConvertedFileBarTest;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextField;
import javafx.scene.input.Clipboard;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javafx.scene.text.TextFlow;

/** Text that isn't in a text field or a web page can be copied too. */
public class CopySupportTest {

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
		return f.get(10, TimeUnit.SECONDS);
	}

	@Test
	public void rightClickingTextCopiesIt() throws Exception {
		String[] r = onFx(() -> {
			Label label = new Label("Converting HTML to braille");
			Text setting = new Text("Page width");
			TextFlow flow = new TextFlow(setting);
			Label empty = new Label(" ");
			TextField field = new TextField("typed");
			Label withMenu = new Label("has its own menu");
			withMenu.setContextMenu(new ContextMenu(new MenuItem("x")));
			VBox box = new VBox(label, flow, empty, field, withMenu);
			new Scene(box);
			box.applyCss();
			box.layout();
			// The text node inside the label's skin is what the mouse hits.
			Node inside = label.lookup(".text");
			return new String[] {CopySupport.textToCopy(inside != null ? inside : label), CopySupport.textToCopy(setting),
					CopySupport.textToCopy(empty), CopySupport.textToCopy(field), CopySupport.textToCopy(withMenu)};
		});
		assertEquals("Converting HTML to braille", r[0]);
		assertEquals("Page width", r[1]);
		assertNull("nothing to copy", r[2]);
		assertNull("text fields keep their own menu", r[3]);
		assertNull("controls with a menu keep it", r[4]);
	}

	@Test
	public void copiesTheTextOfAMessage() throws Exception {
		String[] r = onFx(() -> {
			DialogPane pane = new DialogPane();
			pane.setHeaderText("The conversion failed");
			pane.setContentText("File not found: book.xhtml");
			Button ok = new Button("OK");
			pane.setContent(new VBox(new Label("File not found: book.xhtml"), ok));
			pane.setContentText("File not found: book.xhtml");
			Scene scene = new Scene(pane);
			String copied = CopySupport.copyFocused(scene);
			return new String[] {copied, Clipboard.getSystemClipboard().getString()};
		});
		String nl = System.lineSeparator();
		assertEquals("The conversion failed" + nl + "File not found: book.xhtml", r[0]);
		assertEquals(r[0], r[1]);
	}

	@Test
	public void copiesWhatHasFocus() throws Exception {
		String[] r = onFx(() -> {
			TextField field = new TextField("Brailleify");
			ListView<String> list = new ListView<>();
			list.getItems().addAll("one", "two");
			ListView<String> custom = new ListView<>();
			CopySupport.setCopyAction(custom, () -> "from the action");
			Scene scene = new Scene(new VBox(field, list, custom));
			field.requestFocus();
			field.selectRange(0, 5);
			String fromField = CopySupport.copyFocused(scene);
			list.requestFocus();
			list.getSelectionModel().select(1);
			String fromList = CopySupport.copyFocused(scene);
			custom.requestFocus();
			String fromAction = CopySupport.copyFocused(scene);
			return new String[] {fromField, fromList, fromAction};
		});
		assertEquals("Brail", r[0]);
		assertEquals("two", r[1]);
		assertEquals("from the action", r[2]);
	}
}
