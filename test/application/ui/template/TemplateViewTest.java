package application.ui.template;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.BeforeClass;
import org.junit.Test;

import application.l10n.Messages;
import application.ui.preview.ConvertedFileBarTest;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Labeled;
import javafx.scene.text.Text;

/** Dotify (classic) offers only Dotify's templates; Statped's are for the DAISY Pipeline. */
public class TemplateViewTest {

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
		return f.get(20, TimeUnit.SECONDS);
	}

	private static boolean showsStatped(TemplateView view) {
		// The templates are in a scroll pane, which adds its content once it's shown.
		view.show();
		view.getScene().getRoot().applyCss();
		view.getScene().getRoot().layout();
		boolean found = find(view);
		view.close();
		return found;
	}

	private static boolean find(TemplateView view) {
		String name = Messages.TEMPLATE_STATPED_XHTML_NAME.localize();
		for (Node n : allNodes(view.getScene().getRoot())) {
			String text = n instanceof Labeled ? ((Labeled) n).getText() : n instanceof Text ? ((Text) n).getText() : null;
			if (name.equals(text)) {
				return true;
			}
		}
		return false;
	}

	private static java.util.List<Node> allNodes(Node root) {
		java.util.List<Node> nodes = new java.util.ArrayList<>();
		nodes.add(root);
		if (root instanceof javafx.scene.control.ScrollPane && ((javafx.scene.control.ScrollPane) root).getContent() != null) {
			nodes.addAll(allNodes(((javafx.scene.control.ScrollPane) root).getContent()));
		}
		if (root instanceof javafx.scene.Parent) {
			for (Node c : ((javafx.scene.Parent) root).getChildrenUnmodifiable()) {
				nodes.addAll(allNodes(c));
			}
		}
		return nodes;
	}

	@Test
	public void showsStatpedsTemplatesExceptForDotify() throws Exception {
		File file = new File("notes.txt");
		assertTrue("expected Statped's templates in the normal template dialog",
				onFx(() -> showsStatped(new TemplateView(file))));
		assertFalse("expected no Statped templates for Dotify (classic)",
				onFx(() -> showsStatped(new TemplateView(file, true))));
	}
}
