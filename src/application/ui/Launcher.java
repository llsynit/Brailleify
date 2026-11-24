package application.ui;

/**
 * Entry point for the application.
 * <p>Java refuses to start a main class that extends {@code javafx.application.Application}
 * when JavaFX is on the classpath instead of the module path. Starting from this class,
 * which does not extend it, avoids that check.</p>
 */
public class Launcher {

	private Launcher() {}

	/**
	 * Starts the application.
	 * @param args the arguments
	 */
	public static void main(String[] args) {
		MainFx.main(args);
	}
}
