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
import com.sun.jna.NativeLibrary;
import com.sun.jna.Pointer;

import javafx.scene.Parent;
import javafx.stage.Stage;

/**
 * On macOS, makes the title bar the header's blue, the way Docker Desktop's window looks: the
 * title bar becomes transparent, its title isn't drawn, and the window's background behind it is
 * the header's blue, so the title bar and the header look like one bar. The window buttons (close,
 * minimize, full screen) are macOS' own. The title is still set, so VoiceOver, Mission Control and
 * the Window menu still name the window. The title bar keeps working: drag it to move the window,
 * double-click it to zoom.
 *
 * <p>JavaFX 21 can't do this, so the macOS window is changed directly (with JNA):
 * {@code titlebarAppearsTransparent}, {@code titleVisibility = NSWindowTitleHidden} and
 * {@code backgroundColor}. The window's content stays below the title bar, where JavaFX expects
 * it. (Extending the content under the title bar, as Docker does, confuses JavaFX about where the
 * window is: its menus then close as soon as they open.) If it fails, or elsewhere than on macOS,
 * the window keeps its normal title bar. The system property {@code brailleify.titlebar=standard}
 * keeps the normal title bar.</p>
 *
 * <p>When it works, the root gets the style class {@value WindowsTitleBar#STYLE_CLASS}, which
 * makes the header the same flat blue (see style.css and dark.css).</p>
 */
final class MacTitleBar {
	private static final Logger logger = Logger.getLogger(MacTitleBar.class.getCanonicalName());
	private static final long TITLE_HIDDEN = 1;

	private MacTitleBar() {
	}

	static boolean isSupported() {
		return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).startsWith("mac")
				&& !"standard".equals(System.getProperty("brailleify.titlebar"));
	}

	/**
	 * Makes the title bar of a window that is showing the header's blue. Call it on the JavaFX
	 * application thread (on macOS, that's the thread the windows belong to).
	 * @param stage the window, showing, with a title no other window has
	 * @return true if it worked
	 */
	static boolean apply(Stage stage) {
		if (!isSupported()) {
			return false;
		}
		try {
			Pointer window = ObjC.findWindow(stage.getTitle());
			if (window == null) {
				logger.info("Could not find the window \"" + stage.getTitle() + "\"; keeping the normal title bar.");
				return false;
			}
			int rgb = Theme.usesDarkLook() ? WindowsTitleBar.DARK_BLUE : WindowsTitleBar.LIGHT_BLUE;
			Pointer color = ObjC.sendDoubles(ObjC.cls("NSColor"), "colorWithSRGBRed:green:blue:alpha:",
					((rgb >> 16) & 0xFF) / 255.0, ((rgb >> 8) & 0xFF) / 255.0, (rgb & 0xFF) / 255.0, 1.0);
			ObjC.send(window, "setTitlebarAppearsTransparent:", 1L);
			ObjC.send(window, "setTitleVisibility:", TITLE_HIDDEN);
			ObjC.send(window, "setBackgroundColor:", color);
			Parent root = stage.getScene().getRoot();
			if (!root.getStyleClass().contains(WindowsTitleBar.STYLE_CLASS)) {
				root.getStyleClass().add(WindowsTitleBar.STYLE_CLASS);
			}
			return true;
		} catch (RuntimeException | UnsatisfiedLinkError e) {
			logger.log(Level.INFO, "Keeping the normal title bar", e);
			return false;
		}
	}

	/**
	 * The macOS window number of a window, for tests.
	 */
	static long windowNumber(String title) {
		Pointer window = ObjC.findWindow(title);
		return window == null ? -1 : ObjC.sendLong(window, "windowNumber");
	}

	/** Messages to Objective-C objects, through objc_msgSend. */
	static final class ObjC {
		private static final NativeLibrary OBJC = NativeLibrary.getInstance("objc");
		private static final Function MSG_SEND = OBJC.getFunction("objc_msgSend");
		private static final Function GET_CLASS = OBJC.getFunction("objc_getClass");
		private static final Function SEL = OBJC.getFunction("sel_registerName");

		private ObjC() {
		}

		static Pointer cls(String name) {
			return (Pointer) GET_CLASS.invoke(Pointer.class, new Object[] {name});
		}

		static Pointer sel(String name) {
			return (Pointer) SEL.invoke(Pointer.class, new Object[] {name});
		}

		static Pointer send(Pointer receiver, String selector, Object... args) {
			Object[] all = new Object[args.length + 2];
			all[0] = receiver;
			all[1] = sel(selector);
			System.arraycopy(args, 0, all, 2, args.length);
			return (Pointer) MSG_SEND.invoke(Pointer.class, all);
		}

		static Pointer sendDoubles(Pointer receiver, String selector, double... args) {
			Object[] all = new Object[args.length + 2];
			all[0] = receiver;
			all[1] = sel(selector);
			for (int i = 0; i < args.length; i++) {
				all[i + 2] = args[i];
			}
			return (Pointer) MSG_SEND.invoke(Pointer.class, all);
		}

		static long sendLong(Pointer receiver, String selector, Object... args) {
			Object[] all = new Object[args.length + 2];
			all[0] = receiver;
			all[1] = sel(selector);
			System.arraycopy(args, 0, all, 2, args.length);
			return (Long) MSG_SEND.invoke(Long.class, all);
		}

		static String string(Pointer nsString) {
			if (nsString == null) {
				return null;
			}
			Pointer utf8 = send(nsString, "UTF8String");
			return utf8 == null ? null : utf8.getString(0, "UTF-8");
		}

		/** The app's window with this title, or null. */
		static Pointer findWindow(String title) {
			Pointer app = send(cls("NSApplication"), "sharedApplication");
			Pointer windows = send(app, "windows");
			long count = sendLong(windows, "count");
			for (long i = 0; i < count; i++) {
				Pointer w = send(windows, "objectAtIndex:", i);
				if (title != null && title.equals(string(send(w, "title")))) {
					return w;
				}
			}
			return null;
		}
	}
}
