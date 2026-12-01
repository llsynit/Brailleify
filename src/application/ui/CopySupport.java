/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui;

import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.fxmisc.richtext.GenericStyledArea;

import application.l10n.Messages;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Control;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Labeled;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.input.ContextMenuEvent;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.input.KeyEvent;
import javafx.scene.text.Text;
import javafx.scene.web.WebView;
import javafx.stage.Window;

/**
 * Lets the text in every window be copied, not only the text in text fields and web pages:
 *
 * <ul>
 * <li>Right-click any text (a label, a setting, a status, a list item, the text of a message)
 * and choose Copy.</li>
 * <li>Ctrl+C (Cmd+C on a Mac) copies what has focus: the selected text in a text field, the
 * editor or a web page, the selected items of a list that supports it (see
 * {@link #setCopyAction(Node, Supplier)}), or the whole text of a message.</li>
 * </ul>
 *
 * <p>Controls that already have a menu of their own (text fields, the editor, web pages, and
 * controls with their own context menu) keep it.</p>
 */
public final class CopySupport {

	static final KeyCombination COPY = new KeyCodeCombination(KeyCode.C, KeyCombination.SHORTCUT_DOWN);
	private static final String COPY_ACTION = CopySupport.class.getName() + ".copyAction";
	private static final String INSTALLED = CopySupport.class.getName() + ".installed";

	private CopySupport() {
	}

	/**
	 * Adds copying to all windows, now and later. Call it on the JavaFX application thread before
	 * the first window is shown.
	 */
	static void install() {
		Window.getWindows().forEach(CopySupport::install);
		Window.getWindows().addListener((ListChangeListener<Window>) change -> {
			while (change.next()) {
				change.getAddedSubList().forEach(CopySupport::install);
			}
		});
	}

	private static void install(Window window) {
		if (window.getScene() != null) {
			install(window.getScene());
		}
		window.sceneProperty().addListener((o, ov, nv) -> {
			if (nv != null) {
				install(nv);
			}
		});
	}

	static void install(Scene scene) {
		if (scene.getProperties().containsKey(INSTALLED)) {
			return;
		}
		scene.getProperties().put(INSTALLED, Boolean.TRUE);
		scene.addEventFilter(ContextMenuEvent.CONTEXT_MENU_REQUESTED, ev -> {
			if (ev.getPickResult() == null || !(ev.getPickResult().getIntersectedNode() instanceof Node)) {
				return;
			}
			String text = textToCopy(ev.getPickResult().getIntersectedNode());
			if (text != null) {
				ContextMenu menu = copyMenu(text);
				menu.show(ev.getPickResult().getIntersectedNode(), ev.getScreenX(), ev.getScreenY());
				ev.consume();
			}
		});
		scene.addEventFilter(KeyEvent.KEY_PRESSED, ev -> {
			if (COPY.match(ev) && !handlesCopyItself(scene.getFocusOwner())) {
				if (copyFocused(scene) != null) {
					ev.consume();
				}
			}
		});
	}

	private static ContextMenu copyMenu(String text) {
		MenuItem copy = new MenuItem(Messages.MENU_ITEM_COPY.localize());
		copy.setOnAction(e -> putOnClipboard(text));
		ContextMenu menu = new ContextMenu(copy);
		menu.setAutoHide(true);
		return menu;
	}

	/**
	 * Gets the text to copy when the node is right-clicked, or null if the node, or a control it's
	 * in, has a menu of its own, or there's no text.
	 */
	static String textToCopy(Node node) {
		String text = null;
		for (Node n = node; n != null; n = n.getParent()) {
			if (hasMenuOfItsOwn(n)) {
				return null;
			}
			if (text == null) {
				// The text inside a label can be shortened ("..."), so take the label's own text.
				if (n instanceof Text && !(n.getParent() instanceof Labeled)) {
					text = ((Text) n).getText();
				} else if (n instanceof Labeled) {
					text = ((Labeled) n).getText();
				}
				if (text != null && text.trim().isEmpty()) {
					text = null;
				}
			}
		}
		return text;
	}

	private static boolean hasMenuOfItsOwn(Node n) {
		return handlesCopyItself(n) || (n instanceof Control && ((Control) n).getContextMenu() != null);
	}

	/** Text fields, the editor and web pages copy their selected text themselves. */
	private static boolean handlesCopyItself(Node n) {
		return n instanceof TextInputControl || n instanceof GenericStyledArea || n instanceof WebView;
	}

	/**
	 * Sets what Ctrl+C (Cmd+C) and Edit &gt; Copy copy when the node has focus.
	 * @param node the node
	 * @param action gives the text to copy, or an empty string if there's nothing to copy
	 */
	public static void setCopyAction(Node node, Supplier<String> action) {
		node.getProperties().put(COPY_ACTION, action);
	}

	/**
	 * Copies what has focus in the scene to the clipboard.
	 * @param scene the scene
	 * @return the copied text, or null if there was nothing to copy
	 */
	static String copyFocused(Scene scene) {
		Node focus = scene.getFocusOwner();
		String text = textOf(focus);
		if ((text == null || text.isEmpty()) && scene.getRoot() instanceof DialogPane) {
			text = dialogText((DialogPane) scene.getRoot());
		}
		if (text == null || text.isEmpty()) {
			return null;
		}
		putOnClipboard(text);
		return text;
	}

	private static String textOf(Node focus) {
		if (focus == null) {
			return null;
		}
		if (focus instanceof TextInputControl) {
			return ((TextInputControl) focus).getSelectedText();
		}
		if (focus instanceof GenericStyledArea) {
			return ((GenericStyledArea<?, ?, ?>) focus).getSelectedText();
		}
		if (focus instanceof WebView) {
			Object selection = ((WebView) focus).getEngine().executeScript("window.getSelection().toString()");
			return selection != null ? selection.toString() : null;
		}
		for (Node n = focus; n != null; n = n.getParent()) {
			Object action = n.getProperties().get(COPY_ACTION);
			if (action instanceof Supplier) {
				Object text = ((Supplier<?>) action).get();
				return text != null ? text.toString() : null;
			}
		}
		if (focus instanceof ListView) {
			List<?> selected = ((ListView<?>) focus).getSelectionModel().getSelectedItems();
			if (!selected.isEmpty() && selected.stream().allMatch(v -> v instanceof String)) {
				return selected.stream().map(Object::toString).collect(Collectors.joining(System.lineSeparator()));
			}
		}
		return null;
	}

	/** The header and the message of a dialog. */
	static String dialogText(DialogPane pane) {
		StringBuilder sb = new StringBuilder();
		for (String s : new String[] {pane.getHeaderText(), pane.getContentText()}) {
			if (s != null && !s.trim().isEmpty()) {
				if (sb.length() > 0) {
					sb.append(System.lineSeparator());
				}
				sb.append(s.trim());
			}
		}
		if (sb.length() == 0 && pane.getContent() instanceof Parent) {
			pane.getContent().lookupAll(".label").forEach(n -> {
				String s = n instanceof Labeled ? ((Labeled) n).getText() : null;
				if (s != null && !s.trim().isEmpty()) {
					if (sb.length() > 0) {
						sb.append(System.lineSeparator());
					}
					sb.append(s.trim());
				}
			});
		}
		return sb.toString();
	}

	static void putOnClipboard(String text) {
		ClipboardContent content = new ClipboardContent();
		content.putString(text);
		Clipboard.getSystemClipboard().setContent(content);
	}
}
