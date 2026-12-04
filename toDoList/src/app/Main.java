package app;

import javax.swing.SwingUtilities;
import javax.swing.JOptionPane;

/**
 * Entry point of the To-Dodo List application.
 * <p>
 * Starts the program by preparing the database and then opening the main
 * {@link AppFrame} on the Swing event dispatch thread. If the database cannot
 * be prepared, an error dialog is shown and the application exits.
 *
 * @see AppFrame
 * @see database.DatabaseManager#initialize()
 */
public class Main {

	/**
	 * Action run when the application cannot start (the database failed to
	 * initialize). By default it terminates the JVM with exit status 1.
	 * <p>
	 * It is a public, non-final field so that tests can replace it with a
	 * harmless stand-in instead of really calling {@link System#exit(int)}.
	 */
	public static Runnable exitHandler = () -> System.exit(1);

	/**
	 * Launches the application.
	 * <ol>
	 * <li>Creates or upgrades the database with
	 * {@link database.DatabaseManager#initialize()}.</li>
	 * <li>If that fails, shows a "Startup error" dialog containing the failure
	 * message, runs {@link #exitHandler} and returns without opening a window.</li>
	 * <li>Otherwise creates and shows the {@link AppFrame} on the Swing event
	 * dispatch thread.</li>
	 * </ol>
	 *
	 * @param args command-line arguments (not used)
	 */
	public static void main(String[] args) {
	    try {
	        database.DatabaseManager.initialize();
	    } catch (Exception e) {
	        JOptionPane.showMessageDialog(null, "Could not start: " + e.getMessage(),
	                "Startup error", JOptionPane.ERROR_MESSAGE);
	        exitHandler.run();
	        return;
	    }

	    SwingUtilities.invokeLater(() -> new AppFrame().setVisible(true));
	}

}