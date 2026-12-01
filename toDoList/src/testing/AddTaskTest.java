package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.awt.Color;
import java.awt.Component;
import java.awt.Container;
import java.awt.event.MouseEvent;
import java.awt.event.MouseListener;
import java.awt.image.BufferedImage;
import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import app.AppFrame;
import database.TaskDAO;
import database.UserDAO;
import model.Task;
import model.User;

class AddTaskTest {

	private static final int TEAM_ID = 10;

	private final User alice = new User(1, "alice", TEAM_ID, "TEAM01");
	private final User bob = new User(2, "bob", TEAM_ID, "TEAM01");

	// What the mocked DAOs return / record
	private final List<User> members = new ArrayList<>(List.of(alice, bob));
	private final List<Task> teamTasks = new ArrayList<>();
	private final List<Task> myTasks = new ArrayList<>();
	private int addResult = 1;
	private boolean editResult = true;
	private Object[] addArgs;
	private Object[] editArgs;

	private MockedConstruction<UserDAO> userDaoCtor;
	private MockedConstruction<TaskDAO> taskDaoCtor;
	private MockedStatic<JOptionPane> pane;

	private AppFrame frame;
	private pages.AddTask page;

	@BeforeEach
	void setUp() {
		userDaoCtor = mockConstruction(UserDAO.class,
				(dao, ctx) -> when(dao.getTeamMembers(TEAM_ID)).thenReturn(members));

		taskDaoCtor = mockConstruction(TaskDAO.class,
				withSettings().defaultAnswer(inv -> switch (inv.getMethod().getName()) {
				case "addTask" -> {
					addArgs = inv.getArguments();
					yield addResult;
				}
				case "editTask" -> {
					editArgs = inv.getArguments();
					yield editResult;
				}
				case "getTasksForTeam" -> teamTasks;
				case "getTasksForUser" -> myTasks;
				default -> null;
				}), (dao, ctx) -> {
				});

		pane = mockStatic(JOptionPane.class);

		frame = mock(AppFrame.class); // constructors don't run, so no display is needed
		page = new pages.AddTask(frame);
	}

	@AfterEach
	void tearDown() {
		pane.close();
		taskDaoCtor.close();
		userDaoCtor.close();
	}

	// =====================================================================
	// helpers
	// =====================================================================

	private <T> T field(String name) {
		try {
			Field f = pages.AddTask.class.getDeclaredField(name);
			f.setAccessible(true);
			@SuppressWarnings("unchecked")
			T value = (T) f.get(page);
			return value;
		} catch (ReflectiveOperationException e) {
			throw new AssertionError("Could not read field " + name, e);
		}
	}

	private String navCount(String navField) throws Exception {
		Object nav = field(navField);
		Field f = nav.getClass().getDeclaredField("lblCount"); // no AddTask.NavItem reference
		f.setAccessible(true);
		return ((JLabel) f.get(nav)).getText();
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

	private JButton button(String text) {
		return all(page, JButton.class).stream().filter(b -> text.equals(b.getText())).findFirst()
				.orElseThrow(() -> new AssertionError("No button: " + text));
	}

	private JLabel labelContaining(String text) {
		return all(page, JLabel.class).stream().filter(l -> l.getText() != null && l.getText().contains(text))
				.findFirst().orElseThrow(() -> new AssertionError("No label containing: " + text));
	}

	private JTextField title() {
		return field("txtTitle");
	}

	private JTextArea description() {
		return field("txtDescription");
	}

	private JComboBox<String> due() {
		return field("cmbDue");
	}

	private JComboBox<String> priority() {
		return field("cmbPriority");
	}

	private JComboBox<String> status() {
		return field("cmbStatus");
	}

	private JComboBox<String> assignee() {
		return field("cmbAssignee");
	}

	private JLabel label(String name) {
		return field(name);
	}

	private void clickSave() {
		((JButton) field("btnpages.AddTask")).doClick(0);
	}

	private static List<String> items(JComboBox<String> combo) {
		List<String> list = new ArrayList<>();
		for (int i = 0; i < combo.getItemCount(); i++) {
			list.add(combo.getItemAt(i));
		}
		return list;
	}

	private static void click(Component c) {
		MouseEvent e = new MouseEvent(c, MouseEvent.MOUSE_CLICKED, System.currentTimeMillis(), 0, 5, 5, 1, false);
		for (MouseListener l : c.getMouseListeners()) {
			l.mouseClicked(e);
		}
	}

	private static String today(int plusDays) {
		return LocalDate.now().plusDays(plusDays).toString();
	}

	private Task existingTask(Integer assignedTo, String dueDate) {
		return new Task(5, "Write report", "Q3 numbers", 1, "alice", assignedTo, assignedTo == null ? null : "bob",
				Task.IN_PROGRESS, dueDate, Task.HIGH);
	}

	// =====================================================================
	// constructor
	// =====================================================================

	@Nested
	class Construction {

		@Test
		void setsFrameTitle() {
			verify(frame).setTitle("To-Dodo List - Add task");
		}

		@Test
		void dueDropdownHasFiveChoices() {
			assertEquals(List.of("No due date", "Today", "Tomorrow", "Next week", "Pick a date\u2026"), items(due()));
		}

		@Test
		void priorityDefaultsToMedium() {
			assertEquals(List.of("Low", "Medium", "High"), items(priority()));
			assertEquals("Medium", priority().getSelectedItem());
		}

		@Test
		void statusDefaultsToToDo() {
			assertEquals(List.of("To do", "In progress", "Completed"), items(status()));
			assertEquals("To do", status().getSelectedItem());
		}

		@Test
		void formStartsEmpty() {
			assertEquals("", title().getText());
			assertEquals("", description().getText());
			assertEquals(0, assignee().getItemCount());
		}

		@Test
		void doesNotTouchTheDatabaseUntilShown() {
			assertTrue(userDaoCtor.constructed().isEmpty());
			assertTrue(taskDaoCtor.constructed().isEmpty());
		}
	}

	// =====================================================================
	// showForm: new task
	// =====================================================================

	@Nested
	class ShowFormForNewTask {

		@Test
		void nullUserDoesNothing() {
			page.showForm(null, null);

			assertTrue(userDaoCtor.constructed().isEmpty());
			assertEquals(0, assignee().getItemCount());
		}

		@Test
		void listsTeamMembersMarksCurrentUserAndAddsUnassigned() {
			page.showForm(alice, null);

			assertEquals(List.of("alice (you)", "bob", "Unassigned"), items(assignee()));
		}

		@Test
		void newTaskDefaultsAssigneeToCurrentUser() {
			page.showForm(bob, null);

			assertEquals(List.of("alice", "bob (you)", "Unassigned"), items(assignee()));
			assertEquals(1, assignee().getSelectedIndex());
		}

		@Test
		void usesAddModeTexts() {
			page.showForm(alice, null);

			assertEquals("Add task", label("lblTitle").getText());
			assertEquals("Turn your next step into a little win.", label("lblSubtitle").getText());
			assertEquals("+   Add task", ((JButton) field("btnpages.AddTask")).getText());
		}

		@Test
		void fillsSidebarForTeamCreator() {
			page.showForm(alice, null);

			assertEquals("TEAM01", label("lblInviteCode").getText());
			assertEquals("alice", label("lblMeName").getText());
			assertEquals("Team creator", label("lblMeRole").getText());
			assertEquals("2 members", label("lblMembers").getText());
			assertEquals("Teammates can be given this task too.", label("lblOnlyMember").getText());
		}

		@Test
		void nonCreatorIsShownAsMember() {
			page.showForm(bob, null);

			assertEquals("Member", label("lblMeRole").getText());
		}

		@Test
		void soloTeamShowsJustYou() {
			members.clear();
			members.add(alice);

			page.showForm(alice, null);

			assertEquals("1 member \u00B7 Just you for now", label("lblMembers").getText());
			assertEquals("You\u2019re the only member of My team for now.", label("lblOnlyMember").getText());
			assertEquals(List.of("alice (you)", "Unassigned"), items(assignee()));
		}

		@Test
		void sidebarCountsComeFromTheDaos() throws Exception {
			teamTasks.add(new Task(1, "a", null, 1, "alice", null, null, Task.TODO, null, 2));
			teamTasks.add(new Task(2, "b", null, 1, "alice", null, null, Task.DONE, null, 2));
			teamTasks.add(new Task(3, "c", null, 2, "bob", null, null, Task.DONE, null, 2));
			myTasks.add(teamTasks.get(0));

			page.showForm(alice, null);

			assertEquals("3", navCount("navTeam"));
			assertEquals("1", navCount("navMine"));
			assertEquals("2", navCount("navPeople"));
			assertEquals("2", navCount("navDone"));
		}

		@Test
		void clearsPreviousFormContents() {
			title().setText("left over");
			description().setText("left over");
			priority().setSelectedItem("High");
			status().setSelectedItem("Completed");

			page.showForm(alice, null);

			assertEquals("", title().getText());
			assertEquals("", description().getText());
			assertEquals("Medium", priority().getSelectedItem());
			assertEquals(0, status().getSelectedIndex());
		}
	}

	// =====================================================================
	// showForm: editing
	// =====================================================================

	@Nested
	class ShowFormForEditing {

		@Test
		void fillsFormFromTask() {
			page.showForm(alice, existingTask(2, "2099-01-15"));

			assertEquals("Edit task", label("lblTitle").getText());
			assertEquals("Change the details, then save.", label("lblSubtitle").getText());
			assertEquals("Save changes", ((JButton) field("btnpages.AddTask")).getText());
			assertEquals("Write report", title().getText());
			assertEquals("Q3 numbers", description().getText());
			assertEquals("High", priority().getSelectedItem());
			assertEquals("In progress", status().getSelectedItem());
			assertEquals(1, assignee().getSelectedIndex());
		}

		@Test
		void nullDescriptionBecomesEmptyText() {
			Task t = new Task(5, "t", null, 1, "alice", null, null, Task.TODO, null, 2);

			page.showForm(alice, t);

			assertEquals("", description().getText());
		}

		@Test
		void taskWithoutAssigneeSelectsUnassigned() {
			page.showForm(alice, existingTask(null, null));

			assertEquals(members.size(), assignee().getSelectedIndex());
			assertEquals("Unassigned", assignee().getSelectedItem());
		}

		@Test
		void assigneeWhoIsNoLongerOnTheTeamSelectsUnassigned() {
			page.showForm(alice, existingTask(99, null));

			assertEquals("Unassigned", assignee().getSelectedItem());
		}

		@ParameterizedTest
		@CsvSource({ "0, 1", "1, 2", "7, 3" })
		void dueDateMatchingAPresetSelectsThatPreset(int plusDays, int expectedIndex) {
			page.showForm(alice, existingTask(null, today(plusDays)));

			assertEquals(expectedIndex, due().getSelectedIndex());
			assertEquals(5, due().getItemCount(), "no custom entry should be added");
		}

		@Test
		void otherDueDateIsAddedAsCustomEntry() {
			page.showForm(alice, existingTask(null, "2099-01-15"));

			assertEquals(6, due().getItemCount());
			assertEquals(5, due().getSelectedIndex());
			assertEquals("2099-01-15", due().getSelectedItem());
		}

		@Test
		void nullOrInvalidDueDateSelectsNoDueDate() {
			page.showForm(alice, existingTask(null, null));
			assertEquals(0, due().getSelectedIndex());

			page.showForm(alice, existingTask(null, "not-a-date"));
			assertEquals(0, due().getSelectedIndex());
			assertEquals(5, due().getItemCount());
		}

		@Test
		void switchingBackToNewTaskResetsEverything() {
			page.showForm(alice, existingTask(2, "2099-01-15"));

			page.showForm(alice, null);

			assertEquals("Add task", label("lblTitle").getText());
			assertEquals("+   Add task", ((JButton) field("btnpages.AddTask")).getText());
			assertEquals("", title().getText());
			assertEquals(0, due().getSelectedIndex());
			assertEquals(5, due().getItemCount());
			assertEquals(0, assignee().getSelectedIndex());
		}
	}

	// =====================================================================
	// Saving a new task
	// =====================================================================

	@Nested
	class SavingNewTask {

		@BeforeEach
		void show() {
			page.showForm(alice, null);
		}

		@Test
		void blankTitleShowsMessageAndSavesNothing() {
			title().setText("   ");

			clickSave();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Please give your task a title."));
			assertNull(addArgs);
			verify(frame, never()).refreshTasks(any());
			verify(frame, never()).showPage(any());
		}

		@Test
		void withoutShowFormNothingHappens() {
			pages.AddTask fresh = new pages.AddTask(frame);
			JTextField t = null;
			try {
				Field f = pages.AddTask.class.getDeclaredField("txtTitle");
				f.setAccessible(true);
				t = (JTextField) f.get(fresh);
				t.setText("Orphan");
				Field b = pages.AddTask.class.getDeclaredField("btnpages.AddTask");
				b.setAccessible(true);
				((JButton) b.get(fresh)).doClick(0);
			} catch (ReflectiveOperationException e) {
				throw new AssertionError(e);
			}

			assertNull(addArgs);
			verify(frame, never()).refreshTasks(any());
		}

		@Test
		void savesAllFieldsTrimmed() {
			title().setText("  Plan sprint  ");
			description().setText("  with the team \n");
			priority().setSelectedItem("High");
			status().setSelectedItem("In progress");
			assignee().setSelectedIndex(1); // bob
			due().setSelectedItem("Tomorrow");

			clickSave();

			assertNotNull(addArgs);
			assertEquals("Plan sprint", addArgs[0]);
			assertEquals("with the team", addArgs[1]);
			assertEquals(1, addArgs[2]); // created by alice
			assertEquals(2, addArgs[3]); // assigned to bob
			assertEquals(TEAM_ID, addArgs[4]);
			assertEquals(today(1), addArgs[5]);
			assertEquals(Task.HIGH, addArgs[6]);
			assertEquals(Task.IN_PROGRESS, addArgs[7]);
		}

		@Test
		void defaultsToSelfAssignedMediumTodoNoDueDate() {
			title().setText("Simple");

			clickSave();

			assertEquals(1, addArgs[3]);
			assertNull(addArgs[5]);
			assertEquals(Task.MEDIUM, addArgs[6]);
			assertEquals(Task.TODO, addArgs[7]);
			assertEquals("", addArgs[1], "blank description is saved as empty text");
		}

		@Test
		void unassignedSavesNullAssignee() {
			title().setText("Nobody's");
			assignee().setSelectedItem("Unassigned");

			clickSave();

			assertNull(addArgs[3]);
		}

		@ParameterizedTest
		@CsvSource({ "Today, 0", "Tomorrow, 1", "Next week, 7" })
		void presetDueDatesAreConvertedToIsoDates(String choice, int plusDays) {
			title().setText("t");
			due().setSelectedItem(choice);

			clickSave();

			assertEquals(today(plusDays), addArgs[5]);
		}

		@Test
		void afterSuccessClearsFormRefreshesListAndReturnsToMain() {
			title().setText("t");
			description().setText("d");

			clickSave();

			assertEquals("", title().getText());
			assertEquals("", description().getText());
			InOrder order = inOrder(frame);
			order.verify(frame).refreshTasks(null);
			order.verify(frame).showPage(AppFrame.MAIN);
			pane.verifyNoInteractions();
		}

		@Test
		void failedSaveShowsMessageAndKeepsFormContents() {
			addResult = -1;
			title().setText("Keep me");

			clickSave();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "The task could not be saved."));
			assertEquals("Keep me", title().getText());
			verify(frame, never()).refreshTasks(any());
			verify(frame, never()).showPage(any());
		}

		@Test
		void zeroIdCountsAsNotSaved() {
			addResult = 0;
			title().setText("t");

			clickSave();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "The task could not be saved."));
		}

		@Test
		void doesNotCallEditWhenAdding() {
			title().setText("t");

			clickSave();

			assertNull(editArgs);
		}
	}

	// =====================================================================
	// Saving an edited task
	// =====================================================================

	@Nested
	class SavingEditedTask {

		@BeforeEach
		void show() {
			page.showForm(alice, existingTask(2, "2099-01-15"));
		}

		@Test
		void callsEditTaskWithTaskIdAndUserId() {
			title().setText("Renamed");

			clickSave();

			assertNull(addArgs, "must not create a new task");
			assertNotNull(editArgs);
			assertEquals(5, editArgs[0]); // task id
			assertEquals(1, editArgs[1]); // user id
			assertEquals("Renamed", editArgs[2]);
			assertEquals("Q3 numbers", editArgs[3]);
			assertEquals(2, editArgs[4]); // still bob
			assertEquals("2099-01-15", editArgs[5]);
			assertEquals(Task.HIGH, editArgs[6]);
			assertEquals(Task.IN_PROGRESS, editArgs[7]);
		}

		@Test
		void successRefreshesAndReturnsToMain() {
			clickSave();

			InOrder order = inOrder(frame);
			order.verify(frame).refreshTasks(null);
			order.verify(frame).showPage(AppFrame.MAIN);
		}

		@Test
		void failureShowsMessageAndStaysOnForm() {
			editResult = false;

			clickSave();

			pane.verify(() -> JOptionPane.showMessageDialog(page, "The task could not be saved."));
			verify(frame, never()).showPage(any());
		}

		@Test
		void canUnassignAndClearDueDate() {
			assignee().setSelectedItem("Unassigned");
			due().setSelectedIndex(0);

			clickSave();

			assertNull(editArgs[4]);
			assertNull(editArgs[5]);
		}
	}

	// =====================================================================
	// "Pick a date..." option
	// =====================================================================

	@Nested
	class PickADate {

		@BeforeEach
		void show() {
			page.showForm(alice, null);
		}

		private void pickerReturns(String text) {
			pane.when(() -> JOptionPane.showInputDialog(any(Component.class), any(), any())).thenReturn(text);
		}

		@Test
		void validDateIsAddedAndUsedWhenSaving() {
			pickerReturns("2030-05-17");

			due().setSelectedItem("Pick a date\u2026");

			assertEquals(6, due().getItemCount());
			assertEquals(5, due().getSelectedIndex());
			assertEquals("2030-05-17", due().getSelectedItem());

			title().setText("t");
			clickSave();
			assertEquals("2030-05-17", addArgs[5]);
		}

		@Test
		void inputIsTrimmed() {
			pickerReturns("  2030-05-17 ");

			due().setSelectedItem("Pick a date\u2026");

			assertEquals("2030-05-17", due().getSelectedItem());
		}

		@Test
		void dialogSuggestsThreeDaysFromNow() {
			pickerReturns(null);

			due().setSelectedItem("Pick a date\u2026");

			pane.verify(() -> JOptionPane.showInputDialog(page, "Due date (yyyy-mm-dd):", today(3)));
		}

		@Test
		void cancellingGoesBackToNoDueDateWithoutError() {
			pickerReturns(null);

			due().setSelectedItem("Pick a date\u2026");

			assertEquals(0, due().getSelectedIndex());
			assertEquals(5, due().getItemCount());
			pane.verify(() -> JOptionPane.showMessageDialog(any(), any()), never());
		}

		@Test
		void invalidTextShowsErrorAndGoesBackToNoDueDate() {
			pickerReturns("next friday");

			due().setSelectedItem("Pick a date\u2026");

			pane.verify(() -> JOptionPane.showMessageDialog(page, "Due date must look like 2026-12-31"));
			assertEquals(0, due().getSelectedIndex());
			assertEquals(5, due().getItemCount());
		}

		@Test
		void pickingAnotherDateReplacesThePreviousCustomEntry() {
			pickerReturns("2030-05-17");
			due().setSelectedItem("Pick a date\u2026");
			pickerReturns("2031-01-02");

			due().setSelectedIndex(4); // choose "Pick a date..." again

			assertEquals(6, due().getItemCount(), "only one custom entry should exist");
			assertEquals("2031-01-02", due().getSelectedItem());
		}

		@Test
		void choosingAPresetDoesNotOpenTheDialog() {
			due().setSelectedItem("Today");

			pane.verifyNoInteractions();
		}

		@Test
		void changesMadeByCodeDoNotOpenTheDialog() {
			// showForm sets the dropdown programmatically; it must not prompt the user
			page.showForm(alice, existingTask(null, "2099-01-15"));

			pane.verifyNoInteractions();
		}
	}

	// =====================================================================
	// Navigation buttons and links
	// =====================================================================

	@Nested
	class Navigation {

		@BeforeEach
		void show() {
			page.showForm(alice, null);
		}

		@Test
		void sidebarItemsOpenTheMatchingList() {
			click(field("navTeam"));
			verify(frame).showTaskList("ALL");

			click(field("navMine"));
			verify(frame).showTaskList("USER");

			click(field("navDone"));
			verify(frame).showTaskList("COMPLETED");
		}

		@Test
		void teamInfoOpensMembersDialog() {
			click(field("navPeople"));

			verify(frame).showTeamMembers();
		}

		@Test
		void backLinkReturnsToMainWithoutSaving() {
			click(labelContaining("Back to team to-do list"));

			verify(frame).showPage(AppFrame.MAIN);
			assertNull(addArgs);
		}

		@Test
		void cancelClearsFormAndReturnsToMain() {
			title().setText("abandoned");
			description().setText("abandoned");
			priority().setSelectedItem("High");

			button("Cancel").doClick(0);

			assertEquals("", title().getText());
			assertEquals("", description().getText());
			assertEquals("Medium", priority().getSelectedItem());
			verify(frame).showPage(AppFrame.MAIN);
			assertNull(addArgs);
			assertNull(editArgs);
		}
	}

	// =====================================================================
	// Helper components
	// =====================================================================

}