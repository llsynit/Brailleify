package application.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.junit.Test;

public class WindowsTitleBarTest {

	@Test
	public void convertsColoursForWindows() {
		// Windows wants 0x00BBGGRR
		assertEquals(0x00C7451F, WindowsTitleBar.colorRef(0x1F45C7));
		assertEquals(0x00FFFFFF, WindowsTitleBar.colorRef(0xFFFFFF));
	}

	@Test
	public void theTitleBarAndTheHeaderUseTheSameBlue() throws Exception {
		assertTrue(read("resource-files/style.css").contains(String.format("-bf-header: #%06x;", WindowsTitleBar.LIGHT_BLUE)));
		assertTrue(read("resource-files/dark.css").contains(String.format("-bf-header: #%06x;", WindowsTitleBar.DARK_BLUE)));
	}

	@Test
	public void onlyOnWindows() {
		boolean windows = System.getProperty("os.name").toLowerCase().startsWith("windows");
		assertEquals(windows, WindowsTitleBar.isSupported());
	}

	private static String read(String name) throws Exception {
		try (InputStream in = WindowsTitleBar.class.getResourceAsStream(name)) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
	}
}
