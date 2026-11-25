package application.ui;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Test;

/**
 * The dark look follows the computer's dark mode; the system property brailleify.theme overrides it.
 */
public class ThemeTest {

	@After
	public void clearOverride() {
		System.clearProperty("brailleify.theme");
	}

	@Test
	public void theOverrideWins() {
		System.setProperty("brailleify.theme", "dark");
		assertTrue(Theme.isDark());
		System.setProperty("brailleify.theme", "light");
		assertFalse(Theme.isDark());
	}

	@Test
	public void asksTheComputerWithoutAnOverride() {
		// Whatever the answer, asking must not fail or hang.
		long start = System.currentTimeMillis();
		Theme.isDark();
		assertTrue(System.currentTimeMillis() - start < 5000);
	}
}
