/*
 * Brailleify
 *
 * This program is free software: you can redistribute it and/or modify it under the terms of the
 * GNU General Public License as published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 */
package application.ui;

import java.util.Locale;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;
import com.sun.jna.WString;

import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Parent;
import javafx.stage.Stage;
import javafx.stage.Window;

/**
 * On Windows, colours the title bars to match the app, with the Windows function made for it
 * ({@code DwmSetWindowAttribute}). JavaFX 21 can't do this itself, so it's done with JNA.
 *
 * <ul>
 * <li>In dark mode, every window gets a dark title bar (Windows 10 version 20H1 and later),
 * instead of a white one.</li>
 * <li>On Windows 11, the main window's title bar gets the header's blue, with white text, so the
 * title bar and the header look like one bar. The root then gets the style class
 * {@value #STYLE_CLASS}, which makes the header the same flat blue (see style.css and
 * dark.css).</li>
 * </ul>
 *
 * <p>The window buttons and the title stay Windows' own. If something isn't supported, the title
 * bar stays as it was. Elsewhere than on Windows, nothing is done. The system property
 * {@code brailleify.titlebar=standard} turns it off.</p>
 */
final class WindowsTitleBar {
	private static final Logger logger = Logger.getLogger(WindowsTitleBar.class.getCanonicalName());
	static final String STYLE_CLASS = "coloured-title-bar";
	// DWMWINDOWATTRIBUTE values
	private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
	private static final int DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19;
	private static final int DWMWA_CAPTION_COLOR = 35;
	private static final int DWMWA_TEXT_COLOR = 36;
	// The header's flat blue when the title bar is coloured; the same as -bf-header in
	// style.css (light) and dark.css (dark) for .coloured-title-bar.
	static final int LIGHT_BLUE = 0x1F45C7;
	static final int DARK_BLUE = 0x18329F;
	private static final int WHITE = 0xFFFFFF;

	private WindowsTitleBar() {
	}

	static boolean isSupported() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("windows")
				&& !"standard".equals(System.getProperty("brailleify.titlebar"));
	}

	/**
	 * Colours the title bars of all windows, now and later. Call it on the JavaFX application
	 * thread before the main window is shown.
	 * @param main the main window, which gets the blue title bar
	 */
	static void install(Stage main) {
		if (!isSupported()) {
			return;
		}
		Window.getWindows().forEach(w -> whenShown(w, main));
		Window.getWindows().addListener((ListChangeListener<Window>) change -> {
			while (change.next()) {
				change.getAddedSubList().forEach(w -> whenShown(w, main));
			}
		});
	}

	private static void whenShown(Window window, Stage main) {
		Runnable apply = () -> Platform.runLater(() -> apply(window, window == main));
		if (window.isShowing()) {
			apply.run();
		} else {
			window.addEventHandler(javafx.stage.WindowEvent.WINDOW_SHOWN, e -> apply.run());
		}
	}

	private static void apply(Window window, boolean main) {
		try {
			Pointer hwnd = Win32.findWindow(window instanceof Stage ? ((Stage) window).getTitle() : null);
			if (hwnd == null) {
				return;
			}
			boolean dark = Theme.usesDarkLook();
			if (dark && !Win32.setAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, 1)) {
				Win32.setAttribute(hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, 1);
			}
			if (main && window.getScene() != null) {
				int blue = dark ? DARK_BLUE : LIGHT_BLUE;
				// Windows 11 only; Windows 10 says no, and the header keeps its gradient.
				if (Win32.setAttribute(hwnd, DWMWA_CAPTION_COLOR, colorRef(blue))) {
					Win32.setAttribute(hwnd, DWMWA_TEXT_COLOR, colorRef(WHITE));
					Parent root = window.getScene().getRoot();
					if (!root.getStyleClass().contains(STYLE_CLASS)) {
						root.getStyleClass().add(STYLE_CLASS);
					}
				}
			}
		} catch (RuntimeException | UnsatisfiedLinkError e) {
			logger.log(Level.INFO, "Keeping the normal title bar", e);
		}
	}

	/**
	 * Converts an RGB colour (0xRRGGBB) to a Windows COLORREF (0x00BBGGRR).
	 */
	static int colorRef(int rgb) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		return (b << 16) | (g << 8) | r;
	}

	/** The few Windows functions used. */
	private static final class Win32 {
		private static final NativeLibrary USER32 = NativeLibrary.getInstance("user32");
		private static final NativeLibrary DWMAPI = NativeLibrary.getInstance("dwmapi");
		private static final int S_OK = 0;

		/**
		 * The app's window that is in front, if it has this title. A window that was just shown
		 * is in front.
		 */
		static Pointer findWindow(String title) {
			Pointer hwnd = find(title);
			return hwnd != null && isOurs(hwnd) ? hwnd : null;
		}

		/** True if the window belongs to this program, so another program's window is never changed. */
		private static boolean isOurs(Pointer hwnd) {
			Memory pid = new Memory(4);
			pid.setInt(0, 0);
			USER32.getFunction("GetWindowThreadProcessId").invoke(Integer.class, new Object[] {hwnd, pid});
			return (pid.getInt(0) & 0xFFFFFFFFL) == ProcessHandle.current().pid();
		}

		private static Pointer find(String title) {
			Pointer hwnd = (Pointer) USER32.getFunction("GetForegroundWindow").invoke(Pointer.class, new Object[0]);
			if (hwnd == null) {
				return null;
			}
			if (title != null && !title.isEmpty()) {
				char[] buf = new char[512];
				int n = (Integer) USER32.getFunction("GetWindowTextW").invoke(Integer.class, new Object[] {hwnd, buf, buf.length});
				if (!title.equals(new String(buf, 0, Math.max(0, n)))) {
					// Not this window; look it up by its title instead.
					Pointer byTitle = (Pointer) USER32.getFunction("FindWindowW").invoke(Pointer.class,
							new Object[] {null, new WString(title)});
					return byTitle;
				}
			}
			return hwnd;
		}

		static boolean setAttribute(Pointer hwnd, int attribute, int value) {
			Memory m = new Memory(4);
			m.setInt(0, value);
			Function f = DWMAPI.getFunction("DwmSetWindowAttribute");
			int hr = (Integer) f.invoke(Integer.class, new Object[] {hwnd, attribute, m, 4});
			return hr == S_OK;
		}
	}
}
