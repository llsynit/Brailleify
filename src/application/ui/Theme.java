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

import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Window;

/**
 * Follows the computer's dark mode: when it's on at startup, every window and dialog gets the
 * dark style sheet ({@code resource-files/dark.css}), and the style class {@code dark} on its root,
 * which the app's own style sheets use for their dark colours.
 *
 * <p>JavaFX 21 can't tell whether dark mode is on, so the operating system is asked: macOS
 * ({@code defaults read -g AppleInterfaceStyle}) and Windows (the {@code AppsUseLightTheme}
 * registry value). Elsewhere, and if asking fails, the light look is used. The system property
 * {@code brailleify.theme} ({@code dark} or {@code light}) overrides it, for example for testing.</p>
 */
final class Theme {
	private static final Logger logger = Logger.getLogger(Theme.class.getCanonicalName());
	static final String DARK_CLASS = "dark";
	private static final String DARK_CSS = Theme.class.getResource("resource-files/dark.css").toExternalForm();

	private Theme() {
		throw new AssertionError("No instances.");
	}

	/**
	 * Applies the dark look to all windows, now and later, if dark mode is on. Call it on the
	 * JavaFX application thread before the first window is shown.
	 */
	static void install() {
		if (!isDark()) {
			return;
		}
		logger.info("Dark mode is on; using the dark look.");
		Window.getWindows().forEach(Theme::apply);
		Window.getWindows().addListener((ListChangeListener<Window>) change -> {
			while (change.next()) {
				change.getAddedSubList().forEach(Theme::apply);
			}
		});
	}

	private static void apply(Window window) {
		if (window.getScene() != null) {
			apply(window.getScene());
		}
		window.sceneProperty().addListener((o, ov, nv) -> {
			if (nv != null) {
				apply(nv);
			}
		});
	}

	private static void apply(Scene scene) {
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
