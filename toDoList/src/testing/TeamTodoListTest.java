package testing;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.Clipboard;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionListener;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import javax.swing.AbstractButton;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPopupMenu;
import javax.swing.JTextField;
import javax.swing.border.Border;
import javax.swing.border.CompoundBorder;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import app.AppFrame;
import database.TaskDAO;
import database.UserDAO;
import model.Task;
import model.User;
import pages.TeamTodoList;

/**
 * Lives in the "testing" package. TeamTodoList's nested helper classes are
 * package-private, so they are reached through reflection (looked up by simple
 * name) instead of being named directly.
 */
class TeamTodoListTest {

	private static final int TEAM_ID = 10;

	private final User alice = new User(1, "alice", TEAM_ID, "TEAM01");
	private final User bob = new User(2, "bob", TEAM_ID, "TEAM01");
	private final User carol = new User(3, "carol", TEAM_ID, "TEAM01");

	// What the mocked DAOs return / record
	private final List<Task> tasksFromDb = new ArrayList<>();
	private final List<User> membersFromDb = new ArrayList<>(List.of(alice, bob, carol));
	private final List<Integer> teamIdsRequested = new ArrayList<>(); // one entry per task load
	private final List<Object[]> setStatusCalls = new ArrayList<>();
	private final List<Object[]> deleteCalls = new ArrayList<>();
	private boolean setStatusResult = true;

	// Sample data (see seedSample)
	private Task t1, t2, t3, t4;

	private MockedConstruction<TaskDAO> taskDaoCtor;
	private MockedConstruction<UserDAO> userDaoCtor;
	private MockedStatic<JOptionPane> pane;

	private AppFrame frame;
	private TeamTodoList page;

	@BeforeEach
	void setUp() {
		taskDaoCtor = mockConstruction(TaskDAO.class, (dao, ctx) -> {
			when(dao.getTasksForTeam(anyInt())).thenAnswer(inv -> {
				teamIdsRequested.add(inv.getArgument(0));
				return new ArrayList<>(tasksFromDb);
			});
			when(dao.setStatus(anyInt(), anyInt(), any())).thenAnswer(inv -> {
				setStatusCalls.add(inv.getArguments());
				return setStatusResult;
			});
			when(dao.deleteTask(anyInt(), anyInt())).thenAnswer(inv -> {
				deleteCalls.add(inv.getArguments());
				return true;
			});
		});
		userDaoCtor = mockConstruction(UserDAO.class,
				(dao, ctx) -> when(dao.getTeamMembers(anyInt())).thenAnswer(inv -> new ArrayList<>(membersFromDb)));
		pane = mockStatic(JOptionPane.class);

		frame = mock(AppFrame.class); // constructors don't run, so no display is needed
		page = new TeamTodoList(frame);
	}

	@AfterEach
	void tearDown() {
		pane.close();
		userDaoCtor.close();
		taskDaoCtor.close();
	}

	// =====================================================================
	// helpers
	// =====================================================================

	@SuppressWarnings("unchecked")
	private <T> T field(String name) {
		try {
			Field f = TeamTodoList.class.getDeclaredField(name);
			f.setAccessible(true);
			return (T) f.get(page);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not read field " + name, e);
		}
	}

	private JLabel label(String name) {
		return field(name);
	}

	private JLabel[] tabs() {
		return field("tabs");
	}

	private JTextField search() {
		return field("txtSearch");
	}

	private JComboBox<String> sort() {
		return field("cmbSort");
	}

	private JPanel rowsPanel() {
		return field("rowsPanel");
	}

	private String navCount(String navField) {
		try {
			Object nav = field(navField);
			Field f = nav.getClass().getDeclaredField("lblCount");
			f.setAccessible(true);
			return ((JLabel) f.get(nav)).getText();
		} catch (ReflectiveOperationException e) {
			throw new AssertionError(e);
		}
	}

	private static <T extends Component> List<T> all(Container root, Class<T> type) {
		List<T> found = new ArrayList<>();
		for (Component c : root.getComponents()) {
			if (type.isInstance(c)) {
				found.add(type.cast(c));
			}
			if (c instanceof Container child) {
				found.addAll(all(child, type));
			}
		}
		return found;
	}

	private static void fire(AbstractButton b) {
		for (ActionListener l : b.getActionListeners()) {
			l.actionPerformed(null);
		}
	}

	private static void click(Component c) {
		MouseEvent e = new MouseEvent(c, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false);
		for (MouseListener l : c.getMouseListeners()) {
			l.mouseClicked(e);
		}
	}

	private static JButton buttonIn(Container c, String text) {
		return all(c, JButton.class).stream().filter(b -> b.getText() != null && b.getText().contains(text)).findFirst()
				.orElseThrow(() -> new AssertionError("No button containing: " + text));
	}

	private static Task task(int id, String title, String description, int createdBy, String creator,
			Integer assignedTo, String assignee, String status, String due, int priority) {
		return new Task(id, title, description, createdBy, creator, assignedTo, assignee, status, due, priority);
	}

	/**
	 * Four tasks: alice's own, one bob gave alice (in progress), one done, one of
	 * carol's.
	 */
	private void seedSample() {
		t1 = task(1, "Write report", "Quarterly numbers", 1, "alice", null, null, Task.TODO, null, Task.MEDIUM);
		t2 = task(2, "Review PR", null, 2, "bob", 1, "alice", Task.IN_PROGRESS, null, Task.MEDIUM);
		t3 = task(3, "Deploy", null, 2, "bob", 2, "bob", Task.DONE, null, Task.MEDIUM);
		t4 = task(4, "Plan sprint", "", 3, "carol", null, null, Task.TODO, null, Task.MEDIUM);
		tasksFromDb.addAll(List.of(t1, t2, t3, t4));
	}

	private void load(User user, String pageName) {
		page.setCurrentUser(user);
		page.refreshTasks(pageName);
	}

	private static String today(int plusDays) {
		return LocalDate.now().plusDays(plusDays).toString();
	}

	// ---------- reflection helpers for the package-private nested classes
	// ----------

	/** Finds a package-private nested class of TeamTodoList by its simple name. */
	private static Class<?> nestedClass(String simpleName) {
		for (Class<?> c : TeamTodoList.class.getDeclaredClasses()) {
			if (c.getSimpleName().equals(simpleName)) {
				return c;
			}
		}
		throw new AssertionError("No nested class " + simpleName);
	}

	private static boolean isA(Object o, String simpleName) {
		return o.getClass().getSimpleName().equals(simpleName);
	}

	private static Object create(String simpleName, Class<?>[] types, Object... args) {
		try {
			Constructor<?> ctor = nestedClass(simpleName).getDeclaredConstructor(types);
			ctor.setAccessible(true);
			return ctor.newInstance(args);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not create " + simpleName, e);
		}
	}

	private static Object invoke(Object target, String method, Class<?>[] types, Object... args) {
		try {
			Method m = target.getClass().getDeclaredMethod(method, types);
			m.setAccessible(true);
			return m.invoke(target, args);
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not call " + method, e);
		}
	}

	/**
	 * Stands in for the package-private TaskActions interface and records what was
	 * called.
	 */
	private static class ActionRecorder implements InvocationHandler {
		final List<String> names = new ArrayList<>();
		final List<Object[]> args = new ArrayList<>();

		@Override
		public Object invoke(Object proxy, Method method, Object[] a) {
			names.add(method.getName());
			args.add(a);
			return null;
		}

		boolean wasCalled(String name, Object... expected) {
			for (int i = 0; i < names.size(); i++) {
				if (names.get(i).equals(name) && Arrays.equals(args.get(i), expected)) {
					return true;
				}
			}
			return false;
		}
	}

	// ---------- task rows (TaskRow is package-private, so rows are handled as
	// JPanels) ----------

	private List<JPanel> rows() {
		List<JPanel> list = new ArrayList<>();
		for (Component c : rowsPanel().getComponents()) {
			if (isA(c, "TaskRow")) {
				list.add((JPanel) c);
			}
		}
		return list;
	}

	/** The title label is the first JLabel added to each row. */
	private static String rowTitle(JPanel row) {
		return all(row, JLabel.class).get(0).getText();
	}

	private List<String> rowTitles() {
		return rows().stream().map(TeamTodoListTest::rowTitle).toList();
	}

	private JPanel rowFor(String title) {
		return rows().stream().filter(r -> rowTitle(r).equals(title)).findFirst()
				.orElseThrow(() -> new AssertionError("No row titled " + title));
	}

	private JLabel emptyMessage() {
		for (Component c : rowsPanel().getComponents()) {
			if (c instanceof JLabel l) {
				return l;
			}
		}
		throw new AssertionError("No empty-state message is showing");
	}

	// =====================================================================
	// construction
	// =====================================================================

	@Nested
	class Construction {

		@Test
		void setsFrameTitle() {
			verify(frame).setTitle("To-Dodo List - Team to-do list");
		}

		@Test
		void startsWithNoUserAndDefaultTexts() {
			assertNull(page.getCurrentUser());
			assertEquals("Team to-do list", label("lblTitle").getText());
			assertEquals("67DODO", label("lblInviteCode").getText());
		}

		@Test
		void sortOptionsAreListed() {
			JComboBox<String> sort = sort();
			List<String> items = new ArrayList<>();
			for (int i = 0; i < sort.getItemCount(); i++) {
				items.add(sort.getItemAt(i));
			}
			assertEquals(List.of("Due date", "Priority", "Title", "Newest"), items);
			assertEquals(0, sort.getSelectedIndex());
		}

		@Test
		void tabsStartAtZero() {
			assertEquals("All tasks  0", tabs()[0].getText());
			assertEquals("To do  0", tabs()[1].getText());
			assertEquals("In progress  0", tabs()[2].getText());
			assertEquals("Completed  0", tabs()[3].getText());
		}

		@Test
		void showsNoRowsAndDoesNotTouchTheDatabaseYet() {
			assertTrue(rows().isEmpty());
			assertTrue(taskDaoCtor.constructed().isEmpty());
			assertTrue(userDaoCtor.constructed().isEmpty());
		}
	}

	// =====================================================================
	// refreshTasks: loading and choosing the page
	// =====================================================================

	@Nested
	class Loading {

		@BeforeEach
		void seed() {
			seedSample();
		}

		@Test
		void loadsTasksAndMembersForTheUsersTeam() {
			load(alice, "ALL");

			assertEquals(List.of(TEAM_ID), teamIdsRequested);
			verify(userDaoCtor.constructed().get(0)).getTeamMembers(TEAM_ID);
		}

		@Test
		void withoutUserShowsEmptyListAndSkipsDatabase() {
			page.refreshTasks("ALL");

			assertTrue(taskDaoCtor.constructed().isEmpty());
			assertTrue(userDaoCtor.constructed().isEmpty());
			assertTrue(rows().isEmpty());
			assertEquals("Showing all 0 tasks", label("lblShowing").getText());
		}

		@Test
		void teamPageShowsEveryTaskWithFinishedOnesLast() {
			load(alice, "ALL");

			assertEquals(List.of("Write report", "Review PR", "Plan sprint", "Deploy"), rowTitles());
			assertEquals("Team to-do list", label("lblTitle").getText());
			assertEquals("One shared space for your next steps and little wins.", label("lblSubtitle").getText());
		}

		@Test
		void myTasksPageShowsTasksCreatedByOrAssignedToTheUser() {
			load(alice, "USER");

			assertEquals(List.of("Write report", "Review PR"), rowTitles());
			assertEquals("My tasks", label("lblTitle").getText());
			assertEquals("Tasks you created or that were given to you.", label("lblSubtitle").getText());
		}

		@Test
		void completedPageShowsOnlyFinishedTasks() {
			load(alice, "COMPLETED");

			assertEquals(List.of("Deploy"), rowTitles());
			assertEquals("Completed", label("lblTitle").getText());
			assertEquals("Every little win your team has finished.", label("lblSubtitle").getText());
		}

		@Test
		void unknownPageNameFallsBackToTeamList() {
			load(alice, "USER");

			page.refreshTasks("SOMETHING_ELSE");

			assertEquals("Team to-do list", label("lblTitle").getText());
			assertEquals(4, rows().size());
		}

		@Test
		void nullKeepsTheCurrentPage() {
			load(alice, "USER");

			page.refreshTasks(null);

			assertEquals("My tasks", label("lblTitle").getText());
			assertEquals(2, rows().size());
		}

		@Test
		void refreshPicksUpNewData() {
			load(alice, "ALL");
			tasksFromDb.add(task(5, "New one", null, 1, "alice", null, null, Task.TODO, null, Task.MEDIUM));

			page.refreshTasks(null);

			assertEquals(5, rows().size());
			assertEquals(2, teamIdsRequested.size());
		}

		@Test
		void switchingToAnotherListGoesBackToAllTasksTab() {
			load(alice, "ALL");
			click(tabs()[2]);
			assertTrue(tabs()[2].isOpaque());

			page.refreshTasks("USER");

			assertTrue(tabs()[0].isOpaque());
			assertFalse(tabs()[2].isOpaque());
		}

		@Test
		void refreshingTheSameListKeepsTheSelectedTab() {
			load(alice, "ALL");
			click(tabs()[1]);

			page.refreshTasks("ALL");

			assertTrue(tabs()[1].isOpaque());
			assertEquals(List.of("Write report", "Plan sprint"), rowTitles());
		}
	}

	// =====================================================================
	// stats, sidebar counts and footer labels
	// =====================================================================

	@Nested
	class StatsAndCounts {

		@BeforeEach
		void seed() {
			seedSample();
		}

		@Test
		void statsPanelCountsTheWholeTeam() {
			load(alice, "ALL");

			assertEquals("4", label("lblTotalNum").getText());
			assertEquals("2", label("lblTodoNum").getText());
			assertEquals("1", label("lblProgNum").getText());
			assertEquals("1", label("lblDoneNum").getText());
			assertEquals("25%", label("lblPercent").getText());
			assertEquals(38, ((JPanel) field("barFill")).getWidth()); // round(153 * 25%)
		}

		@Test
		void percentIsRounded() {
			tasksFromDb.clear();
			tasksFromDb.add(task(1, "a", null, 1, "alice", null, null, Task.DONE, null, 2));
			tasksFromDb.add(task(2, "b", null, 1, "alice", null, null, Task.TODO, null, 2));
			tasksFromDb.add(task(3, "c", null, 1, "alice", null, null, Task.TODO, null, 2));

			load(alice, "ALL");

			assertEquals("33%", label("lblPercent").getText());
			assertEquals(50, ((JPanel) field("barFill")).getWidth());
		}

		@Test
		void allDoneIsOneHundredPercentWithFullBar() {
			tasksFromDb.clear();
			tasksFromDb.add(task(1, "a", null, 1, "alice", null, null, Task.DONE, null, 2));

			load(alice, "ALL");

			assertEquals("100%", label("lblPercent").getText());
			assertEquals(153, ((JPanel) field("barFill")).getWidth());
		}

		@Test
		void noTasksIsZeroPercentWithoutDividingByZero() {
			tasksFromDb.clear();

			load(alice, "ALL");

			assertEquals("0%", label("lblPercent").getText());
			assertEquals(0, ((JPanel) field("barFill")).getWidth());
		}

		@Test
		void sidebarCountsComeFromTheLoadedData() {
			load(alice, "ALL");

			assertEquals("4", navCount("navTeam"));
			assertEquals("2", navCount("navMine"));
			assertEquals("3", navCount("navPeople"));
			assertEquals("1", navCount("navDone"));
		}

		@Test
		void statsStayTeamWideOnMyTasksPage() {
			load(alice, "USER");

			assertEquals("4", label("lblTotalNum").getText());
		}

		@Test
		void tabCountsDescribeTheCurrentPage() {
			load(alice, "ALL");
			assertEquals("All tasks  4", tabs()[0].getText());
			assertEquals("To do  2", tabs()[1].getText());
			assertEquals("In progress  1", tabs()[2].getText());
			assertEquals("Completed  1", tabs()[3].getText());

			page.refreshTasks("USER");
			assertEquals("All tasks  2", tabs()[0].getText());
			assertEquals("To do  1", tabs()[1].getText());
			assertEquals("In progress  1", tabs()[2].getText());
			assertEquals("Completed  0", tabs()[3].getText());
		}

		@Test
		void navItemForTheCurrentPageIsHighlighted() {
			load(alice, "USER");

			JPanel team = field("navTeam");
			JPanel mine = field("navMine");
			JPanel done = field("navDone");
			assertFalse(team.isOpaque());
			assertTrue(mine.isOpaque());
			assertFalse(done.isOpaque());
		}

		@Test
		void showingLabelSaysAllWhenNothingIsFilteredOut() {
			load(alice, "ALL");

			assertEquals("Showing all 4 tasks", label("lblShowing").getText());
		}

		@Test
		void showingLabelUsesSingularForOneTask() {
			tasksFromDb.clear();
			tasksFromDb.add(t1);

			load(alice, "ALL");

			assertEquals("Showing 1 task", label("lblShowing").getText());
		}

		@Test
		void showingLabelSaysHowManyAreHiddenByFilters() {
			load(alice, "ALL");

			click(tabs()[3]); // Completed tab

			assertEquals("Showing 1 of 4 tasks", label("lblShowing").getText());
		}

		@Test
		void assignedToYouCountsOnlyOpenTasks() {
			load(alice, "ALL");
			assertEquals("1 open task assigned to you", label("lblAssignedToYou").getText());

			// bob's only assigned task is already done
			page.setCurrentUser(bob);
			page.refreshTasks(null);
			assertEquals("0 open tasks assigned to you", label("lblAssignedToYou").getText());
		}

		@Test
		void assignedToYouUsesPlural() {
			tasksFromDb.add(task(5, "Another", null, 2, "bob", 1, "alice", Task.TODO, null, 2));

			load(alice, "ALL");

			assertEquals("2 open tasks assigned to you", label("lblAssignedToYou").getText());
		}
	}

	// =====================================================================
	// tabs, search and sorting
	// =====================================================================

	@Nested
	class FilteringAndSorting {

		@Test
		void tabsFilterByStatus() {
			seedSample();
			load(alice, "ALL");

			click(tabs()[1]);
			assertEquals(List.of("Write report", "Plan sprint"), rowTitles());

			click(tabs()[2]);
			assertEquals(List.of("Review PR"), rowTitles());

			click(tabs()[3]);
			assertEquals(List.of("Deploy"), rowTitles());

			click(tabs()[0]);
			assertEquals(4, rows().size());
		}

		@Test
		void searchMatchesTitleIgnoringCaseAndSpaces() {
			seedSample();
			load(alice, "ALL");

			search().setText("  REVIEW ");

			assertEquals(List.of("Review PR"), rowTitles());
		}

		@Test
		void searchAlsoMatchesDescription() {
			seedSample();
			load(alice, "ALL");

			search().setText("quarterly");

			assertEquals(List.of("Write report"), rowTitles());
		}

		@Test
		void searchWorksWithTasksThatHaveNoDescription() {
			seedSample();
			load(alice, "ALL");

			search().setText("nothing matches this");

			assertTrue(rows().isEmpty());
			assertEquals("No tasks match here.", emptyMessage().getText());
			assertEquals("Showing 0 of 4 tasks", label("lblShowing").getText());
		}

		@Test
		void clearingTheSearchShowsEverythingAgain() {
			seedSample();
			load(alice, "ALL");
			search().setText("review");

			search().setText("");

			assertEquals(4, rows().size());
		}

		@Test
		void searchAndTabCombine() {
			seedSample();
			load(alice, "ALL");

			click(tabs()[1]); // To do
			search().setText("plan");

			assertEquals(List.of("Plan sprint"), rowTitles());
		}

		@Test
		void tabCountsIgnoreTheSearchText() {
			seedSample();
			load(alice, "ALL");

			search().setText("review");

			assertEquals("All tasks  4", tabs()[0].getText());
		}

		@Test
		void emptyTeamShowsInvitationToAddFirstTask() {
			load(alice, "ALL");

			assertEquals("No tasks yet \u2014 click \u201C+ Add task\u201D to create the first one.",
					emptyMessage().getText());
		}

		// ---------- sorting ----------

		private void seedForSorting() {
			tasksFromDb.add(task(1, "Banana", null, 1, "alice", null, null, Task.TODO, "2030-01-02", Task.HIGH));
			tasksFromDb.add(task(2, "apple", null, 1, "alice", null, null, Task.TODO, "2030-03-01", Task.LOW));
			tasksFromDb.add(task(3, "Cherry", null, 1, "alice", null, null, Task.TODO, null, Task.MEDIUM));
			tasksFromDb.add(task(4, "Aardvark", null, 1, "alice", null, null, Task.DONE, "2029-01-01", Task.HIGH));
			load(alice, "ALL");
		}

		@Test
		void sortByDueDatePutsUndatedTasksAfterDatedOnesAndFinishedLast() {
			seedForSorting();

			sort().setSelectedIndex(0);

			assertEquals(List.of("Banana", "apple", "Cherry", "Aardvark"), rowTitles());
		}

		@Test
		void sortByPriorityPutsHighFirst() {
			seedForSorting();

			sort().setSelectedIndex(1);

			assertEquals(List.of("Banana", "Cherry", "apple", "Aardvark"), rowTitles());
		}

		@Test
		void priorityTiesAreBrokenByDueDate() {
			tasksFromDb.add(task(1, "later", null, 1, "alice", null, null, Task.TODO, "2030-02-01", Task.MEDIUM));
			tasksFromDb.add(task(2, "sooner", null, 1, "alice", null, null, Task.TODO, "2030-01-01", Task.MEDIUM));
			load(alice, "ALL");

			sort().setSelectedIndex(1);

			assertEquals(List.of("sooner", "later"), rowTitles());
		}

		@Test
		void sortByTitleIgnoresCase() {
			seedForSorting();

			sort().setSelectedIndex(2);

			assertEquals(List.of("apple", "Banana", "Cherry", "Aardvark"), rowTitles());
		}

		@Test
		void sortByNewestShowsHighestIdFirst() {
			seedForSorting();

			sort().setSelectedIndex(3);

			assertEquals(List.of("Cherry", "apple", "Banana", "Aardvark"), rowTitles());
		}
	}

	// =====================================================================
	// "Your team" card and sidebar user
	// =====================================================================

	@Nested
	class TeamCard {

		@Test
		void creatorSeesTeammatesListed() {
			load(alice, "ALL");

			assertEquals("alice", label("lblMeName").getText());
			assertEquals("Team creator", label("lblMeRole").getText());
			assertEquals("alice (you)", label("lblTeamMe").getText());
			assertEquals("Team creator", label("lblTeamRole").getText());
			assertEquals("3 members", label("lblMembers").getText());
			assertEquals("3 members", label("lblOneMember").getText());
			assertEquals("Your teammates", label("lblGrow").getText());
			assertEquals("<html>bob<br>carol<br></html>", label("lblGrowText").getText());
		}

		@Test
		void regularMemberSeesCreatorLabelledInTheList() {
			load(bob, "ALL");

			assertEquals("Member", label("lblMeRole").getText());
			assertEquals("Member", label("lblTeamRole").getText());
			assertEquals("<html>alice \u00B7 Team creator<br>carol<br></html>", label("lblGrowText").getText());
		}

		@Test
		void soloTeamShowsInviteHint() {
			membersFromDb.clear();
			membersFromDb.add(alice);

			load(alice, "ALL");

			assertEquals("1 member \u00B7 Just you for now", label("lblMembers").getText());
			assertEquals("1 member", label("lblOneMember").getText());
			assertEquals("Good things grow together.", label("lblGrow").getText());
			assertEquals("<html>No teammates have joined yet. Share the invite code at the top right when you"
					+ "\u2019re ready.</html>", label("lblGrowText").getText());
		}

		@Test
		void longTeamsAreCutOffAfterFourNames() {
			membersFromDb.clear();
			membersFromDb.add(alice);
			for (int i = 2; i <= 7; i++) {
				membersFromDb.add(new User(i, "u" + i, TEAM_ID, "TEAM01"));
			}

			load(alice, "ALL");

			assertEquals("7 members", label("lblMembers").getText());
			assertEquals("<html>u2<br>u3<br>u4<br>u5<br>and more\u2026</html>", label("lblGrowText").getText());
		}

		@Test
		void exactlyFourTeammatesAreAllShown() {
			membersFromDb.clear();
			membersFromDb.add(alice);
			for (int i = 2; i <= 5; i++) {
				membersFromDb.add(new User(i, "u" + i, TEAM_ID, "TEAM01"));
			}

			load(alice, "ALL");

			assertEquals("<html>u2<br>u3<br>u4<br>u5<br></html>", label("lblGrowText").getText());
		}
	}

	// =====================================================================
	// what the row buttons do (through the real page)
	// =====================================================================

	@Nested
	class RowActions {

		@BeforeEach
		void seed() {
			seedSample();
		}

		// ---------- tick / untick ----------

		@Test
		void tickingATaskMarksItDoneAndReloadsTheList() {
			load(alice, "ALL");
			int loadsBefore = teamIdsRequested.size();
			JCheckBox chk = all(rowFor("Write report"), JCheckBox.class).get(0);

			chk.setSelected(true);
			fire(chk);

			assertEquals(1, setStatusCalls.size());
			assertArrayEquals(new Object[] { 1, 1, "DONE" }, setStatusCalls.get(0));
			assertEquals(loadsBefore + 1, teamIdsRequested.size());
			pane.verifyNoInteractions();
		}

		@Test
		void unTickingATaskSetsItBackToTodo() {
			load(bob, "ALL");
			JCheckBox chk = all(rowFor("Deploy"), JCheckBox.class).get(0);

			chk.setSelected(false);
			fire(chk);

			assertArrayEquals(new Object[] { 3, 2, "TODO" }, setStatusCalls.get(0));
		}

		@Test
		void refusedTickShowsMessageButStillReloads() {
			setStatusResult = false;
			load(alice, "ALL");
			int loadsBefore = teamIdsRequested.size();
			JCheckBox chk = all(rowFor("Plan sprint"), JCheckBox.class).get(0);

			chk.setSelected(true);
			fire(chk);

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Only the person who created this task or the person it\u2019s assigned to can tick it off."));
			assertEquals(loadsBefore + 1, teamIdsRequested.size());
		}

		// ---------- view ----------

		@Test
		void viewShowsAllTaskDetails() {
			load(alice, "ALL");

			fire(buttonIn(rowFor("Review PR"), "View task"));

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Review PR\n\n(no description)\n\nStatus: In progress\nPriority: Medium"
							+ "\nDue: no due date\nCreated by: bob\nAssigned to: alice",
					"Task details", JOptionPane.PLAIN_MESSAGE));
		}

		@Test
		void viewShowsDescriptionDueDateAndUnassigned() {
			tasksFromDb.clear();
			tasksFromDb.add(task(9, "Plan", "Think hard", 1, "alice", null, null, Task.TODO, "2099-01-15", Task.HIGH));
			load(alice, "ALL");

			fire(buttonIn(rowFor("Plan"), "View task"));

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Plan\n\nThink hard\n\nStatus: To do\nPriority: High"
							+ "\nDue: 2099-01-15\nCreated by: alice\nAssigned to: nobody yet",
					"Task details", JOptionPane.PLAIN_MESSAGE));
		}

		@Test
		void viewTreatsBlankDescriptionAsMissing() {
			tasksFromDb.clear();
			tasksFromDb.add(task(9, "Plan", "   ", 1, "alice", null, null, Task.TODO, null, Task.MEDIUM));
			load(alice, "ALL");

			fire(buttonIn(rowFor("Plan"), "View task"));

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Plan\n\n(no description)\n\nStatus: To do\nPriority: Medium"
							+ "\nDue: no due date\nCreated by: alice\nAssigned to: nobody yet",
					"Task details", JOptionPane.PLAIN_MESSAGE));
		}

		// ---------- edit ----------

		@Test
		void creatorCanOpenTheEditForm() {
			load(alice, "ALL");

			fire(buttonIn(rowFor("Write report"), "Edit"));

			verify(frame).openEditTask(t1);
			pane.verifyNoInteractions();
		}

		@Test
		void nonCreatorCannotEdit() {
			load(alice, "ALL");

			fire(buttonIn(rowFor("Review PR"), "Edit")); // created by bob

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Only bob (who created this task) can edit it."));
			verify(frame, never()).openEditTask(any());
		}

		@Test
		void assigneeWhoDidNotCreateTheTaskCannotEditEither() {
			load(alice, "ALL"); // alice is the assignee of "Review PR"

			fire(buttonIn(rowFor("Review PR"), "Edit"));

			verify(frame, never()).openEditTask(any());
		}

		// ---------- delete ----------

		@Test
		void nonCreatorCannotDelete() {
			load(alice, "ALL");

			fire(buttonIn(rowFor("Review PR"), "\u2715"));

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Only bob (who created this task) can delete it."));
			assertTrue(deleteCalls.isEmpty());
		}

		@Test
		void confirmedDeleteRemovesTaskAndReloads() {
			load(alice, "ALL");
			int loadsBefore = teamIdsRequested.size();
			pane.when(() -> JOptionPane.showConfirmDialog(page, "Delete \"Write report\"?", "Delete task",
					JOptionPane.YES_NO_OPTION)).thenReturn(JOptionPane.YES_OPTION);

			fire(buttonIn(rowFor("Write report"), "\u2715"));

			assertEquals(1, deleteCalls.size());
			assertArrayEquals(new Object[] { 1, 1 }, deleteCalls.get(0));
			assertEquals(loadsBefore + 1, teamIdsRequested.size());
		}

		@Test
		void decliningTheConfirmationKeepsTheTask() {
			load(alice, "ALL");
			int loadsBefore = teamIdsRequested.size();
			pane.when(() -> JOptionPane.showConfirmDialog(page, "Delete \"Write report\"?", "Delete task",
					JOptionPane.YES_NO_OPTION)).thenReturn(JOptionPane.NO_OPTION);

			fire(buttonIn(rowFor("Write report"), "\u2715"));

			assertTrue(deleteCalls.isEmpty());
			assertEquals(loadsBefore, teamIdsRequested.size());
		}
	}

	// =====================================================================
	// team members pop-up
	// =====================================================================

	@Nested
	class MembersDialog {

		@Test
		void doesNothingWithoutAUser() {
			page.showMembersDialog();

			pane.verifyNoInteractions();
		}

		@Test
		void listsMembersCreatorAndCurrentUser() {
			load(alice, "ALL");

			page.showMembersDialog();

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Invite code: TEAM01\n\nalice  \u2014  Team creator  (you)\nbob\ncarol", "Your team",
					JOptionPane.PLAIN_MESSAGE));
		}

		@Test
		void marksTheCurrentUserWhenNotTheCreator() {
			load(bob, "ALL");

			page.showMembersDialog();

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Invite code: TEAM01\n\nalice  \u2014  Team creator\nbob  (you)\ncarol", "Your team",
					JOptionPane.PLAIN_MESSAGE));
		}
	}

	// =====================================================================
	// public accessors, clear()
	// =====================================================================

	@Nested
	class Accessors {

		@Test
		void setCurrentUserStoresUserAndUpdatesSidebarAndInviteCode() {
			page.setCurrentUser(alice);

			assertEquals(alice, page.getCurrentUser());
			assertEquals("alice", label("lblMeName").getText());
			assertEquals("TEAM01", label("lblInviteCode").getText());
		}

		@Test
		void setCurrentUserNullClearsUserWithoutErrors() {
			page.setCurrentUser(alice);

			page.setCurrentUser(null);

			assertNull(page.getCurrentUser());
		}

		@Test
		void setInviteCodeTextUpdatesLabel() {
			page.setInviteCodeText("ZZ9");

			assertEquals("ZZ9", label("lblInviteCode").getText());
		}

		@Test
		void setWelcomeLabelTextIsANoOp() {
			String before = label("lblTitle").getText();

			page.setWelcomeLabelText("Welcome back, alice!");

			assertEquals(before, label("lblTitle").getText());
		}

		@Test
		void clearForgetsUserTasksFiltersAndPage() {
			seedSample();
			load(alice, "USER");
			click(tabs()[2]);
			sort().setSelectedIndex(3);
			search().setText("review");

			page.clear();

			assertNull(page.getCurrentUser());
			assertEquals("Team to-do list", label("lblTitle").getText());
			assertEquals("", search().getText());
			assertEquals(0, sort().getSelectedIndex());
			assertTrue(tabs()[0].isOpaque());
			assertTrue(rows().isEmpty());
			assertEquals("0", label("lblTotalNum").getText());
			assertEquals("No tasks yet \u2014 click \u201C+ Add task\u201D to create the first one.",
					emptyMessage().getText());
		}
	}

	// =====================================================================
	// sidebar links, copy icon, profile menu
	// =====================================================================

	@Nested
	class Navigation {

		@BeforeEach
		void seed() {
			seedSample();
			page.setCurrentUser(alice);
		}

		@Test
		void sidebarItemsSwitchLists() {
			click((Component) field("navMine"));
			assertEquals("My tasks", label("lblTitle").getText());

			click((Component) field("navDone"));
			assertEquals("Completed", label("lblTitle").getText());

			click((Component) field("navTeam"));
			assertEquals("Team to-do list", label("lblTitle").getText());
		}

		@Test
		void sidebarItemsLoadFreshData() {
			click((Component) field("navTeam"));

			assertEquals(1, teamIdsRequested.size());
			assertEquals(4, rows().size());
		}

		@Test
		void teamInfoOpensMembersDialog() {
			load(alice, "ALL");

			click((Component) field("navPeople"));

			pane.verify(() -> JOptionPane.showMessageDialog(page,
					"Invite code: TEAM01\n\nalice  \u2014  Team creator  (you)\nbob\ncarol", "Your team",
					JOptionPane.PLAIN_MESSAGE));
		}

		@Test
		void addTaskButtonOpensTheAddForm() {
			fire(buttonIn(page, "Add task"));

			verify(frame).openAddTask();
		}

		// ---------- copy icon ----------

		@Test
		void copyIconPutsTheInviteCodeOnTheClipboard() throws Exception {
			Clipboard clipboard = mock(Clipboard.class);
			Toolkit toolkit = mock(Toolkit.class);
			when(toolkit.getSystemClipboard()).thenReturn(clipboard);
			page.setInviteCodeText("ZZ9");
			JLabel copyIcon = all(page, JLabel.class).stream().filter(l -> "\u29C9".equals(l.getText())).findFirst()
					.orElseThrow();

			try (MockedStatic<Toolkit> toolkitStatic = mockStatic(Toolkit.class)) {
				toolkitStatic.when(Toolkit::getDefaultToolkit).thenReturn(toolkit);

				click(copyIcon);
			}

			ArgumentCaptor<StringSelection> captor = ArgumentCaptor.forClass(StringSelection.class);
			verify(clipboard).setContents(captor.capture(), any());
			assertEquals("ZZ9", captor.getValue().getTransferData(DataFlavor.stringFlavor));
		}

		// ---------- profile menu (JPopupMenu construction is intercepted: no display
		// needed) ----------

		private List<JLabel> clickableAvatars() {
			return all(page, JLabel.class).stream().filter(c -> isA(c, "CircleLabel"))
					.filter(c -> c.getMouseListeners().length > 0).toList();
		}

		@Test
		void profileIconShowsMenuWithSignedInUserAndLogOut() {
			try (MockedConstruction<JPopupMenu> menus = mockConstruction(JPopupMenu.class)) {
				JLabel profile = clickableAvatars().get(0);

				click(profile);

				JPopupMenu menu = menus.constructed().get(0);
				ArgumentCaptor<JMenuItem> items = ArgumentCaptor.forClass(JMenuItem.class);
				verify(menu, times(2)).add(items.capture());
				JMenuItem who = items.getAllValues().get(0);
				JMenuItem logOut = items.getAllValues().get(1);
				assertEquals("Signed in as alice", who.getText());
				assertFalse(who.isEnabled());
				assertEquals("Log out", logOut.getText());
				verify(menu).show(profile, 0, profile.getHeight());

				fire(logOut);
				verify(frame).logOut();
			}
		}

		@Test
		void profileMenuSaysNotSignedInWithoutAUser() {
			page.setCurrentUser(null);
			try (MockedConstruction<JPopupMenu> menus = mockConstruction(JPopupMenu.class)) {
				click(clickableAvatars().get(0));

				ArgumentCaptor<JMenuItem> items = ArgumentCaptor.forClass(JMenuItem.class);
				verify(menus.constructed().get(0), times(2)).add(items.capture());
				assertEquals("Not signed in", items.getAllValues().get(0).getText());
			}
		}

		@Test
		void sidebarAvatarOpensTheSameMenu() {
			try (MockedConstruction<JPopupMenu> menus = mockConstruction(JPopupMenu.class)) {
				assertEquals(2, clickableAvatars().size());

				click(clickableAvatars().get(1));

				assertEquals(1, menus.constructed().size());
			}
		}
	}

	// =====================================================================
	// TaskRow on its own (created through reflection)
	// =====================================================================

	@Nested
	class Rows {

		private final ActionRecorder recorder = new ActionRecorder();

		private JPanel row(Task t, String me) {
			Class<?> actionsType = nestedClass("TaskActions");
			Object actions = Proxy.newProxyInstance(actionsType.getClassLoader(), new Class<?>[] { actionsType },
					recorder);
			return (JPanel) create("TaskRow", new Class<?>[] { Task.class, String.class, actionsType }, t, me, actions);
		}

		/** Labels in creation order: title, sub line, meta line, status, due. */
		private List<JLabel> labels(Task t, String me) {
			return all(row(t, me), JLabel.class);
		}

		private Task simple(String creator, String description, Integer assignedTo, String assignee, String status,
				String due, int priority) {
			return task(1, "Title", description, 1, creator, assignedTo, assignee, status, due, priority);
		}

		// ---------- text ----------

		@Test
		void ownTasksShowYouAndTheDescription() {
			List<JLabel> l = labels(simple("alice", "Q3", null, null, Task.TODO, null, 2), "alice");

			assertEquals("Title", l.get(0).getText());
			assertEquals("You \u00B7 Q3", l.get(1).getText());
		}

		@Test
		void otherPeoplesTasksShowTheirName() {
			List<JLabel> l = labels(simple("bob", "Q3", null, null, Task.TODO, null, 2), "alice");

			assertEquals("bob \u00B7 Q3", l.get(1).getText());
		}

		@ParameterizedTest
		@NullAndEmptySource
		@ValueSource(strings = "   ")
		void missingDescriptionShowsPlaceholder(String description) {
			List<JLabel> l = labels(simple("bob", description, null, null, Task.TODO, null, 2), "alice");

			assertEquals("bob \u00B7 No description", l.get(1).getText());
		}

		@Test
		void newlinesInDescriptionBecomeSpaces() {
			List<JLabel> l = labels(simple("bob", "line one\nline two", null, null, Task.TODO, null, 2), "alice");

			assertEquals("bob \u00B7 line one line two", l.get(1).getText());
		}

		@ParameterizedTest
		@CsvSource({ "1, High", "2, Medium", "3, Low" })
		void metaLineShowsPriority(int priority, String name) {
			List<JLabel> l = labels(simple("bob", "d", null, null, Task.TODO, null, priority), "alice");

			assertEquals(name + " priority \u00B7 Unassigned", l.get(2).getText());
		}

		@Test
		void metaLineNamesTheAssigneeOrYou() {
			assertEquals("Medium priority \u00B7 Assigned to carol",
					labels(simple("bob", "d", 3, "carol", Task.TODO, null, 2), "alice").get(2).getText());
			assertEquals("Medium priority \u00B7 Assigned to you",
					labels(simple("bob", "d", 1, "alice", Task.TODO, null, 2), "alice").get(2).getText());
		}

		@ParameterizedTest
		@CsvSource({ "TODO, To do", "IN_PROGRESS, In progress", "DONE, Completed" })
		void statusBadgeShowsLabel(String status, String expected) {
			List<JLabel> l = labels(simple("bob", "d", null, null, status, null, 2), "alice");

			assertEquals(expected, l.get(3).getText());
		}

		// ---------- due text ----------

		private String dueText(String due, String status) {
			return labels(simple("bob", "d", null, null, status, due, 2), "alice").get(4).getText();
		}

		@Test
		void dueTextCoversTheCommonCases() {
			assertEquals("No date", dueText(null, Task.TODO));
			assertEquals("Today", dueText(today(0), Task.TODO));
			assertEquals("Tomorrow", dueText(today(1), Task.TODO));
			assertEquals("Jan 15", dueText("2099-01-15", Task.TODO));
		}

		@Test
		void overdueOpenTaskIsFlagged() {
			assertEquals("<html>Overdue<br>Jan 5</html>", dueText("2000-01-05", Task.TODO));
		}

		@Test
		void overdueFinishedTaskIsNotFlagged() {
			assertEquals("Jan 5", dueText("2000-01-05", Task.DONE));
		}

		@Test
		void unreadableDueDateIsShownAsIs() {
			assertEquals("not-a-date", dueText("not-a-date", Task.TODO));
		}

		// ---------- checkbox and buttons ----------

		@Test
		void checkboxReflectsCompletion() {
			assertTrue(all(row(simple("bob", "d", null, null, Task.DONE, null, 2), "alice"), JCheckBox.class).get(0)
					.isSelected());
			assertFalse(all(row(simple("bob", "d", null, null, Task.TODO, null, 2), "alice"), JCheckBox.class).get(0)
					.isSelected());
		}

		@Test
		void checkboxReportsTheNewState() {
			Task t = simple("bob", "d", null, null, Task.TODO, null, 2);
			JCheckBox chk = all(row(t, "alice"), JCheckBox.class).get(0);

			chk.setSelected(true);
			fire(chk);

			assertTrue(recorder.wasCalled("setDone", t, true));
		}

		@Test
		void buttonsCallTheMatchingAction() {
			Task t = simple("bob", "d", null, null, Task.TODO, null, 2);
			JPanel r = row(t, "alice");

			fire(buttonIn(r, "View task"));
			fire(buttonIn(r, "Edit"));
			fire(buttonIn(r, "\u2715"));

			assertTrue(recorder.wasCalled("view", t));
			assertTrue(recorder.wasCalled("edit", t));
			assertTrue(recorder.wasCalled("delete", t));
		}

		@Test
		void rowHasFixedSize() {
			JPanel r = row(simple("bob", "d", null, null, Task.TODO, null, 2), "alice");

			assertEquals(741, r.getPreferredSize().width);
			assertEquals(83, r.getPreferredSize().height);
			assertEquals(r.getPreferredSize(), r.getMaximumSize());
		}
	}

	// =====================================================================
	// helper components (created through reflection)
	// =====================================================================

	@Nested
	class HelperComponents {

		private JLabel privateLabel(Object nav, String fieldName) throws Exception {
			Field f = nav.getClass().getDeclaredField(fieldName);
			f.setAccessible(true);
			return (JLabel) f.get(nav);
		}

		private JPanel newNav(boolean selected) {
			return (JPanel) create("NavItem",
					new Class<?>[] { String.class, String.class, String.class, boolean.class }, "x", "Team", "0",
					selected);
		}

		@Test
		void navItemSetCountUpdatesText() throws Exception {
			JPanel nav = newNav(false);

			invoke(nav, "setCount", new Class<?>[] { int.class }, 42);

			assertEquals("42", privateLabel(nav, "lblCount").getText());
		}

		@Test
		void navItemSetSelectedTogglesHighlightAndBoldText() throws Exception {
			JPanel nav = newNav(false);
			JLabel text = privateLabel(nav, "lblText");
			assertFalse(nav.isOpaque());
			assertFalse(text.getFont().isBold());

			invoke(nav, "setSelected", new Class<?>[] { boolean.class }, true);
			assertTrue(nav.isOpaque());
			assertTrue(text.getFont().isBold());
			assertNotNull(nav.getBorder());

			invoke(nav, "setSelected", new Class<?>[] { boolean.class }, false);
			assertFalse(nav.isOpaque());
			assertFalse(text.getFont().isBold());
			assertNull(nav.getBorder());
		}

		@Test
		void circleLabelFillsACircleAndLeavesCornersTransparent() {
			JLabel circle = (JLabel) create("CircleLabel", new Class<?>[] { String.class }, "");
			circle.setBackground(Color.RED);
			circle.setSize(30, 30);
			BufferedImage img = new BufferedImage(30, 30, BufferedImage.TYPE_INT_ARGB);

			circle.paint(img.getGraphics());

			assertEquals(Color.RED.getRGB(), img.getRGB(15, 15));
			assertEquals(0, img.getRGB(0, 0) >>> 24, "corner should stay transparent");
		}

		@Test
		void placeholderFieldPaintsWithAndWithoutTextWithoutErrors() {
			JTextField field = (JTextField) create("PlaceholderTextField", new Class<?>[] { String.class }, "hint");
			field.setSize(200, 30);
			BufferedImage img = new BufferedImage(200, 30, BufferedImage.TYPE_INT_ARGB);

			field.paint(img.getGraphics());
			field.setText("typed");
			field.paint(img.getGraphics());
		}

		@Test
		void compoundBorderHelperAddsLeftPaddingForTheIcon() {
			Object helper = create("CompoundBorderHelper", new Class<?>[0]);

			Border border = (Border) invoke(helper, "create", new Class<?>[] { Color.class, int.class }, Color.GRAY,
					26);

			assertInstanceOf(CompoundBorder.class, border);
			Insets insets = border.getBorderInsets(new JLabel());
			assertEquals(27, insets.left); // 1px line + 26px padding
			assertEquals(9, insets.right); // 1px line + 8px padding
		}
	}
}