/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.DialogPane;
import javafx.scene.layout.Region;
import javafx.stage.Window;

/**
 * Gives every window and dialog Brailleify's look ({@code resource-files/style.css}): a blue
 * header, flat controls and the app's colours, which are named colours (such as
 * {@code -bf-accent}) that the other style sheets use. It follows the computer's dark mode: when
 * it's on at startup, {@code resource-files/dark.css} is added, which changes those colours, and
 * the root gets the style class {@code dark}.
 *
 * <p>JavaFX 21 can't tell whether dark mode is on, so the operating system is asked: macOS
 * ({@code defaults read -g AppleInterfaceStyle}) and Windows (the {@code AppsUseLightTheme}
 * registry value). Elsewhere, and if asking fails, the light look is used. The system property
 * {@code brailleify.theme} ({@code dark} or {@code light}) overrides it, for example for testing.</p>
 */
final class Theme {
	private static final Logger logger = Logger.getLogger(Theme.class.getCanonicalName());
	static final String DARK_CLASS = "dark";
	private static final String STYLE_CSS = Theme.class.getResource("resource-files/style.css").toExternalForm();
	private static final String DARK_CSS = Theme.class.getResource("resource-files/dark.css").toExternalForm();
	private static boolean dark;

	private Theme() {
		throw new AssertionError("No instances.");
	}

	/**
	 * Applies the look to all windows, now and later (dark if dark mode is on). Call it on the
	 * JavaFX application thread before the first window is shown.
	 */
	static void install() {
		dark = isDark();
		if (dark) {
			logger.info("Dark mode is on; using the dark look.");
		}
		Window.getWindows().forEach(Theme::apply);
		Window.getWindows().addListener((ListChangeListener<Window>) change -> {
			while (change.next()) {
				change.getAddedSubList().forEach(Theme::apply);
			}
		});
	}

	/**
	 * Returns true if the dark look is used (dark mode was on when the look was applied).
	 * @return true for the dark look
	 */
	static boolean usesDarkLook() {
		return dark;
	}

	private static void apply(Window window) {
		if (window.getScene() != null) {
			apply(window.getScene());
			// A dialog's message can be cut short (a known JavaFX problem), also because the
			// dialog can be sized before its style is applied. Let it be as tall as its message
			// needs, and size it again with the style.
			if (window.getScene().getRoot() instanceof DialogPane) {
				((DialogPane) window.getScene().getRoot()).setMinHeight(Region.USE_PREF_SIZE);
				Platform.runLater(window::sizeToScene);
			}
		}
		window.sceneProperty().addListener((o, ov, nv) -> {
			if (nv != null) {
				apply(nv);
			}
		});
	}

	private static void apply(Scene scene) {
		if (!scene.getStylesheets().contains(STYLE_CSS)) {
			scene.getStylesheets().add(STYLE_CSS);
		}
		if (!dark) {
			return;
		}
		if (!scene.getStylesheets().contains(DARK_CSS)) {
			scene.getStylesheets().add(DARK_CSS);
		}
		markDark(scene.getRoot());
		scene.rootProperty().addListener((o, ov, nv) -> markDark(nv));
	}

	private static void markDark(Parent root) {
		if (root != null && !root.getStyleClass().contains(DARK_CLASS)) {
			root.getStyleClass().add(DARK_CLASS);
		}
	}

	/**
	 * Returns true if the computer's dark mode is on.
	 * @return true for the dark look
	 */
	static boolean isDark() {
		String override = System.getProperty("brailleify.theme");
		if (override != null) {
			return "dark".equalsIgnoreCase(override.trim());
		}
		String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		try {
			if (os.contains("mac")) {
				// Prints "Dark" when dark mode is on; fails when it's off.
				return run("defaults", "read", "-g", "AppleInterfaceStyle").trim().equalsIgnoreCase("dark");
			}
			if (os.contains("win")) {
				// AppsUseLightTheme is 0x0 when apps should be dark.
				String out = run("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
						"/v", "AppsUseLightTheme");
				return out.matches("(?s).*AppsUseLightTheme\\s+REG_DWORD\\s+0x0\\b.*");
			}
		} catch (IOException | RuntimeException e) {
			logger.log(Level.FINE, "Could not tell whether dark mode is on.", e);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
		return false;
	}

	private static String run(String... command) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
		try (InputStream in = process.getInputStream()) {
			if (!process.waitFor(3, TimeUnit.SECONDS)) {
				process.destroy();
				return "";
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
