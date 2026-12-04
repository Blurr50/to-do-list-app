package app;

import java.awt.CardLayout;
import java.awt.EventQueue;

import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.UIManager;

import pages.ToDodoLogin;
import pages.JoinList;
import pages.InviteReady;
import pages.TeamTodoList;
import pages.AddTask;

/**
 * The main window of the To-Dodo List application.
 * <p>
 * The frame holds every screen ("page") in a {@link CardLayout} and shows one
 * at a time. Pages are identified by the name constants {@link #LOGIN},
 * {@link #CREATE_ACCOUNT}, {@link #INVITE_READY}, {@link #MAIN} and
 * {@link #ADD_TASK}, and are switched with {@link #showPage(String)}.
 * <p>
 * The frame also acts as the hub between the pages: pages call methods such as
 * {@link #logIn(model.User)} or {@link #openEditTask(model.Task)} instead of
 * talking to each other directly. The logged-in user is stored in the
 * {@link TeamTodoList} page and read back through {@link #getCurrentUser()}.
 *
 * @see Main
 * @see pages.ToDodoLogin
 * @see pages.JoinList
 * @see pages.InviteReady
 * @see pages.TeamTodoList
 * @see pages.AddTask
 */
public class AppFrame extends JFrame {

	private static final long serialVersionUID = 1L;

	/** Page name of the login screen. */
	public static final String LOGIN = "login";

	/** Page name of the "join a to-do list" screen (account creation). */
	public static final String CREATE_ACCOUNT = "createAccount";

	/** Page name of the "your team list is ready" screen that shows a new invite code. */
	public static final String INVITE_READY = "inviteReady";

	/** Page name of the main team to-do list screen. */
	public static final String MAIN = "main";

	/** Page name of the screen used to add or edit a task. */
	public static final String ADD_TASK = "addTask";

	private final CardLayout cards = new CardLayout();
	private final JPanel root = new JPanel(cards);

	// Keep direct references instead of root.getComponent(index)
	private final TeamTodoList teamTodoList;
	private final InviteReady inviteReady;
	private final AddTask addTask;

	/**
	 * Creates the window, builds all five pages, registers them under their
	 * names and shows the login page.
	 * <p>
	 * The window is 1303 x 760 pixels, centred on the screen, and closing it
	 * exits the application. Like any Swing frame it must be created on the
	 * event dispatch thread and needs a display.
	 */
	public AppFrame() {
		setDefaultCloseOperation(EXIT_ON_CLOSE);
		setSize(1303, 760);
		setLocationRelativeTo(null);

		// Register every page with a name
		teamTodoList = new TeamTodoList(this);
		inviteReady = new InviteReady(this);
		addTask = new AddTask(this);

		root.add(new ToDodoLogin(this), LOGIN);
		root.add(new JoinList(this), CREATE_ACCOUNT);
		root.add(inviteReady, INVITE_READY);
		root.add(teamTodoList, MAIN);
		root.add(addTask, ADD_TASK);

		setContentPane(root);

		// Start at the login page
		showPage(LOGIN);
	}

	/**
	 * Switches to another page and updates the window title to match it.
	 * <p>
	 * Example: {@code frame.showPage(AppFrame.MAIN);}
	 * <p>
	 * A name that is not one of the page constants leaves the title unchanged
	 * (and {@link CardLayout} ignores it).
	 *
	 * @param name one of {@link #LOGIN}, {@link #CREATE_ACCOUNT},
	 *             {@link #INVITE_READY}, {@link #MAIN} or {@link #ADD_TASK}
	 */
	public void showPage(String name) {
		cards.show(root, name);
		switch (name) {
		case LOGIN:
			setTitle("To-Dodo List - Login");
			break;
		case CREATE_ACCOUNT:
			setTitle("To-Dodo List - Join");
			break;
		case INVITE_READY:
			setTitle("To-Dodo List - Invite ready");
			break;
		case MAIN:
			setTitle("To-Dodo List - Team to-do list");
			break;
		case ADD_TASK:
			setTitle("To-Dodo List - Task");
			break;
		default:
			break;
		}
	}

	// =====================================================================
	// Log in / log out
	// =====================================================================

	/**
	 * Call after a successful login or sign-up: remembers the user, fills in
	 * the welcome text and invite code, loads the team's tasks and opens the
	 * team list.
	 *
	 * @param user the user who just signed in; must not be {@code null}
	 * @throws NullPointerException if {@code user} is {@code null}
	 */
	public void logIn(model.User user) {
		setCurrentUser(user);
		setWelcomeLabelText("Welcome back, " + user.username() + "!");
		setInviteCodeText(user.inviteCode());
		teamTodoList.refreshTasks("ALL");
		showPage(MAIN);
	}

	/**
	 * Signs the current user out: forgets the user, clears everything shown on
	 * the team list page and returns to the login page.
	 */
	public void logOut() {
		setCurrentUser(null);
		teamTodoList.clear();
		showPage(LOGIN);
	}

	/**
	 * Returns the user who is currently signed in.
	 *
	 * @return the current user, or {@code null} if nobody is signed in
	 */
	public model.User getCurrentUser() {
		return teamTodoList.getCurrentUser();
	}

	/**
	 * Sets the signed-in user. The user is stored in the team list page, which
	 * is where the other pages read it from.
	 *
	 * @param user the user to remember, or {@code null} for nobody
	 */
	public void setCurrentUser(model.User user) {
		teamTodoList.setCurrentUser(user);
	}

	// =====================================================================
	// Opening pages that need data
	// =====================================================================

	/**
	 * Opens the task form empty, ready for a new task, for the current user.
	 */
	public void openAddTask() {
		addTask.showForm(getCurrentUser(), null);
		showPage(ADD_TASK);
	}

	/**
	 * Opens the task form filled in with an existing task so that it can be
	 * changed.
	 *
	 * @param task the task to edit
	 */
	public void openEditTask(model.Task task) {
		addTask.showForm(getCurrentUser(), task);
		showPage(ADD_TASK);
	}

	/**
	 * Opens the "your team list is ready" page with a fresh invite code that no
	 * team uses yet.
	 *
	 * @see database.UserDAO#generateInviteCode()
	 */
	public void openInviteReady() {
		inviteReady.setInviteCode(new database.UserDAO().generateInviteCode());
		showPage(INVITE_READY);
	}

	/**
	 * Reloads the task list and shows the team list page.
	 *
	 * @param page which list to show: {@code "ALL"} (team to-do list),
	 *             {@code "USER"} (my tasks) or {@code "COMPLETED"}
	 */
	public void showTaskList(String page) {
		teamTodoList.refreshTasks(page);
		showPage(MAIN);
	}

	/**
	 * Shows a pop-up listing the members of the current user's team. Does
	 * nothing if nobody is signed in.
	 */
	public void showTeamMembers() {
		teamTodoList.showMembersDialog();
	}

	/**
	 * Sets the welcome text of the team list page.
	 *
	 * @param text the text to show
	 */
	public void setWelcomeLabelText(String text) {
		teamTodoList.setWelcomeLabelText(text);
	}

	/**
	 * Sets the invite code shown in the top bar of the team list page.
	 *
	 * @param text the invite code to show
	 */
	public void setInviteCodeText(String text) {
		teamTodoList.setInviteCodeText(text);
	}

	/**
	 * Reloads the task list from the database and redraws it, without
	 * changing which page is visible.
	 *
	 * @param page {@code "ALL"}, {@code "USER"} or {@code "COMPLETED"}, or
	 *             {@code null} to keep the list that is currently showing
	 */
	public void refreshTasks(String page) {
		teamTodoList.refreshTasks(page);
	}

	/**
	 * Checks a new username and password against the account rules.
	 * <p>
	 * The rules are checked in this order, and the first problem found is
	 * reported:
	 * <ol>
	 * <li>the username must be at least 3 characters long,</li>
	 * <li>the username must not contain spaces,</li>
	 * <li>the password must be at least 6 characters long.</li>
	 * </ol>
	 * The values are checked as given; trim the username first if surrounding
	 * spaces should be ignored.
	 *
	 * @param username the proposed username; must not be {@code null}
	 * @param password the proposed password; must not be {@code null}
	 * @return a message describing the first problem found, or {@code null} if
	 *         both values are acceptable
	 * @throws NullPointerException if either argument is {@code null}
	 */
	public static String checkNewAccount(String username, String password) {
		if (username.length() < 3) {
			return "Username must be at least 3 characters long.";
		}
		if (username.contains(" ")) {
			return "Username can't contain spaces.";
		}
		if (password.length() < 6) {
			return "Password must be at least 6 characters long.";
		}
		return null;
	}

	/**
	 * Alternative entry point that starts the application straight from this
	 * class.
	 * <p>
	 * It sets the cross-platform look and feel before any Swing component is
	 * created, initializes the database and shows the frame on the event
	 * dispatch thread. Unlike {@link Main#main(String[])}, it does not catch a
	 * database failure, so an exception from
	 * {@link database.DatabaseManager#initialize()} ends the program without a
	 * dialog.
	 *
	 * @param args command-line arguments (not used)
	 */
	public static void main(String[] args) {
		// Set Look and Feel BEFORE creating any Swing components
		try {
			UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
		} catch (Exception e) {
			e.printStackTrace();
		}

		database.DatabaseManager.initialize();
		EventQueue.invokeLater(() -> {
			new AppFrame().setVisible(true);
		});
	}
}