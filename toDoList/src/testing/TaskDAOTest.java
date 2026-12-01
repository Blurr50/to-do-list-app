package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import model.Task;

class TaskDAOTest {

	private static final String DEFAULT_URL = "jdbc:sqlite:tasks.db";

	@TempDir
	Path tempDir;

	private database.TaskDAO dao;

	// Fixture: team 1 has alice and bob, team 2 has carol
	private int team1;
	private int team2;
	private int alice;
	private int bob;
	private int carol;

	@BeforeEach
	void setUp() throws SQLException {
		database.DatabaseManager.setUrl("jdbc:sqlite:" + tempDir.resolve("test.db"));
		database.DatabaseManager.initialize();

		team1 = insertTeam("TEAM1");
		team2 = insertTeam("TEAM2");
		alice = insertUser("alice", team1);
		bob = insertUser("bob", team1);
		carol = insertUser("carol", team2);

		dao = new database.TaskDAO();
	}

	@AfterEach
	void restoreDefaultUrl() {
		database.DatabaseManager.setUrl(DEFAULT_URL);
	}

	// =====================================================================
	// helpers
	// =====================================================================

	private static int insertAndGetId(String sql) throws SQLException {
		try (Connection c = database.DatabaseManager.getConnection(); Statement st = c.createStatement()) {
			st.execute(sql);
			try (ResultSet rs = st.executeQuery("SELECT last_insert_rowid()")) {
				rs.next();
				return rs.getInt(1);
			}
		}
	}

	private static int insertTeam(String code) throws SQLException {
		return insertAndGetId("INSERT INTO teams (invite_code) VALUES ('" + code + "')");
	}

	private static int insertUser(String name, int teamId) throws SQLException {
		return insertAndGetId("INSERT INTO users (username, password_hash, salt, team_id) VALUES ('" + name
				+ "', 'h', 's', " + teamId + ")");
	}

	/** Creates a plain task through the DAO and asserts it worked. */
	private int newTask(String title, int createdBy, Integer assignedTo, int teamId) {
		int id = dao.addTask(title, "desc", createdBy, assignedTo, teamId, null, 2, "TODO");
		assertTrue(id > 0, "fixture task should have been created");
		return id;
	}

	private Task find(int taskId, int teamId) {
		return dao.getTasksForTeam(teamId).stream().filter(t -> t.id() == taskId).findFirst().orElse(null);
	}

	private static List<String> titles(List<Task> tasks) {
		return tasks.stream().map(Task::title).toList();
	}

	// =====================================================================
	// addTask
	// =====================================================================

	@Nested
	class AddTask {

		@Test
		void returnsNewPositiveId() {
			int id = dao.addTask("Write report", "Q3", alice, null, team1, "2026-12-31", 1, "TODO");

			assertTrue(id > 0);
		}

		@Test
		void idsIncrease() {
			int first = newTask("one", alice, null, team1);
			int second = newTask("two", alice, null, team1);

			assertTrue(second > first);
		}

		@Test
		void storesAllFields() {
			int id = dao.addTask("Write report", "Q3 numbers", alice, bob, team1, "2026-12-31", 1, "IN_PROGRESS");

			Task t = find(id, team1);
			assertNotNull(t);
			assertEquals("Write report", t.title());
			assertEquals("Q3 numbers", t.description());
			assertEquals(alice, t.createdBy());
			assertEquals("alice", t.creatorName());
			assertEquals(bob, t.assignedTo());
			assertEquals("bob", t.assigneeName());
			assertEquals("IN_PROGRESS", t.status());
			assertEquals("2026-12-31", t.dueDate());
			assertEquals(1, t.priority());
		}

		@Test
		void allowsUnassignedTaskWithNullOptionalFields() {
			int id = dao.addTask("Solo", null, alice, null, team1, null, 3, "TODO");

			Task t = find(id, team1);
			assertNotNull(t);
			assertNull(t.assignedTo());
			assertNull(t.assigneeName());
			assertNull(t.description());
			assertNull(t.dueDate());
		}

		@Test
		void returnsMinusOneWhenAssigneeIsOnAnotherTeam() {
			int id = dao.addTask("Cross-team", "d", alice, carol, team1, null, 2, "TODO");

			assertEquals(-1, id);
			assertTrue(dao.getTasksForTeam(team1).isEmpty(), "nothing should have been inserted");
		}

		@Test
		void returnsMinusOneWhenAssigneeDoesNotExist() {
			assertEquals(-1, dao.addTask("Ghost", "d", alice, 9999, team1, null, 2, "TODO"));
		}

		@Test
		void throwsWhenCreatorDoesNotExist() {
			assertThrows(RuntimeException.class, () -> dao.addTask("t", "d", 9999, null, team1, null, 2, "TODO"));
		}

		@Test
		void throwsWhenTeamDoesNotExist() {
			assertThrows(RuntimeException.class, () -> dao.addTask("t", "d", alice, null, 9999, null, 2, "TODO"));
		}

		@Test
		void throwsWhenTitleIsNull() {
			assertThrows(RuntimeException.class, () -> dao.addTask(null, "d", alice, null, team1, null, 2, "TODO"));
		}
	}

	// =====================================================================
	// getTasksForUser / getTasksForTeam
	// =====================================================================

	@Nested
	class Queries {

		@Test
		void getTasksForTeam_returnsEmptyListWhenNoTasks() {
			assertTrue(dao.getTasksForTeam(team1).isEmpty());
		}

		@Test
		void getTasksForTeam_returnsOnlyThatTeamsTasksOrderedById() {
			newTask("first", alice, null, team1);
			newTask("other team", carol, null, team2);
			newTask("second", bob, null, team1);

			assertEquals(List.of("first", "second"), titles(dao.getTasksForTeam(team1)));
			assertEquals(List.of("other team"), titles(dao.getTasksForTeam(team2)));
		}

		@Test
		void getTasksForTeam_unknownTeamIsEmpty() {
			assertTrue(dao.getTasksForTeam(9999).isEmpty());
		}

		@Test
		void getTasksForUser_includesTasksCreatedByOrAssignedToUser() {
			newTask("created by alice", alice, null, team1);
			newTask("assigned to alice", bob, alice, team1);
			newTask("unrelated", bob, null, team1);

			assertEquals(List.of("created by alice", "assigned to alice"), titles(dao.getTasksForUser(alice)));
		}

		@Test
		void getTasksForUser_doesNotDuplicateTaskCreatedByAndAssignedToSameUser() {
			newTask("self-assigned", alice, alice, team1);

			assertEquals(1, dao.getTasksForUser(alice).size());
		}

		@Test
		void getTasksForUser_excludesOtherTeamsTasks() {
			newTask("carol's", carol, null, team2);

			assertTrue(dao.getTasksForUser(alice).isEmpty());
		}

		@Test
		void getTasksForUser_isOrderedById() {
			newTask("a", alice, null, team1);
			newTask("b", bob, alice, team1);
			newTask("c", alice, null, team1);

			assertEquals(List.of("a", "b", "c"), titles(dao.getTasksForUser(alice)));
		}

		@Test
		void queries_mapCreatorAndAssigneeNamesFromJoin() {
			newTask("t", alice, bob, team1);

			Task t = dao.getTasksForTeam(team1).get(0);
			assertEquals("alice", t.creatorName());
			assertEquals("bob", t.assigneeName());
		}

		@Test
		void queries_mapUnassignedTaskToNulls() {
			newTask("t", alice, null, team1);

			Task t = dao.getTasksForTeam(team1).get(0);
			assertNull(t.assignedTo());
			assertNull(t.assigneeName());
		}
	}

	// =====================================================================
	// setStatus
	// =====================================================================

	@Nested
	class SetStatus {

		@Test
		void creatorCanChangeStatus() {
			int id = newTask("t", alice, null, team1);

			assertTrue(dao.setStatus(id, alice, "DONE"));
			assertEquals("DONE", find(id, team1).status());
		}

		@Test
		void assigneeCanChangeStatus() {
			int id = newTask("t", alice, bob, team1);

			assertTrue(dao.setStatus(id, bob, "IN_PROGRESS"));
			assertEquals("IN_PROGRESS", find(id, team1).status());
		}

		@Test
		void otherUserCannotChangeStatus() {
			int id = newTask("t", alice, null, team1);

			assertFalse(dao.setStatus(id, bob, "DONE"));
			assertEquals("TODO", find(id, team1).status());
		}

		@Test
		void returnsFalseForMissingTask() {
			assertFalse(dao.setStatus(9999, alice, "DONE"));
		}
	}

	// =====================================================================
	// editTask
	// =====================================================================

	@Nested
	class EditTask {

		@Test
		void creatorCanEditAllFields() {
			int id = newTask("old", alice, null, team1);

			assertTrue(dao.editTask(id, alice, "new title", "new desc", bob, "2027-01-15", 1, "DONE"));

			Task t = find(id, team1);
			assertEquals("new title", t.title());
			assertEquals("new desc", t.description());
			assertEquals(bob, t.assignedTo());
			assertEquals("bob", t.assigneeName());
			assertEquals("2027-01-15", t.dueDate());
			assertEquals(1, t.priority());
			assertEquals("DONE", t.status());
		}

		@Test
		void nullAssigneeClearsAssignment() {
			int id = newTask("t", alice, bob, team1);

			assertTrue(dao.editTask(id, alice, "t", "desc", null, null, 2, "TODO"));
			assertNull(find(id, team1).assignedTo());
		}

		@Test
		void nonCreatorCannotEvenIfAssigned() {
			int id = newTask("original", alice, bob, team1);

			assertFalse(dao.editTask(id, bob, "hacked", "x", bob, null, 3, "DONE"));

			Task t = find(id, team1);
			assertEquals("original", t.title());
			assertEquals("TODO", t.status());
		}

		@Test
		void rejectsAssigneeFromAnotherTeamAndChangesNothing() {
			int id = newTask("original", alice, null, team1);

			assertFalse(dao.editTask(id, alice, "changed", "x", carol, null, 3, "DONE"));

			Task t = find(id, team1);
			assertEquals("original", t.title());
			assertNull(t.assignedTo());
		}

		@Test
		void returnsFalseForMissingTask() {
			assertFalse(dao.editTask(9999, alice, "t", "d", null, null, 2, "TODO"));
		}

		@Test
		void throwsWhenTitleIsNull() {
			int id = newTask("t", alice, null, team1);

			assertThrows(RuntimeException.class, () -> dao.editTask(id, alice, null, "d", null, null, 2, "TODO"));
		}
	}

	// =====================================================================
	// assign
	// =====================================================================

	@Nested
	class Assign {

		@Test
		void creatorCanAssignTeammate() {
			int id = newTask("t", alice, null, team1);

			assertTrue(dao.assign(id, alice, bob));

			Task t = find(id, team1);
			assertEquals(bob, t.assignedTo());
			assertEquals("bob", t.assigneeName());
		}

		@Test
		void nullUnassigns() {
			int id = newTask("t", alice, bob, team1);

			assertTrue(dao.assign(id, alice, null));
			assertNull(find(id, team1).assignedTo());
		}

		@Test
		void nonCreatorCannotAssign() {
			int id = newTask("t", alice, null, team1);

			assertFalse(dao.assign(id, bob, bob));
			assertNull(find(id, team1).assignedTo());
		}

		@Test
		void rejectsAssigneeFromAnotherTeam() {
			int id = newTask("t", alice, bob, team1);

			assertFalse(dao.assign(id, alice, carol));
			assertEquals(bob, find(id, team1).assignedTo(), "assignment should be unchanged");
		}

		@Test
		void rejectsNonexistentAssignee() {
			int id = newTask("t", alice, null, team1);

			assertFalse(dao.assign(id, alice, 9999));
		}

		@Test
		void returnsFalseForMissingTask() {
			assertFalse(dao.assign(9999, alice, bob));
		}
	}

	// =====================================================================
	// deleteTask
	// =====================================================================

	@Nested
	class DeleteTask {

		@Test
		void creatorCanDelete() {
			int id = newTask("t", alice, null, team1);

			assertTrue(dao.deleteTask(id, alice));
			assertTrue(dao.getTasksForTeam(team1).isEmpty());
		}

		@Test
		void assigneeCannotDelete() {
			int id = newTask("t", alice, bob, team1);

			assertFalse(dao.deleteTask(id, bob));
			assertEquals(1, dao.getTasksForTeam(team1).size());
		}

		@Test
		void returnsFalseForMissingTask() {
			assertFalse(dao.deleteTask(9999, alice));
		}

		@Test
		void deletingTwiceReturnsFalseTheSecondTime() {
			int id = newTask("t", alice, null, team1);

			assertTrue(dao.deleteTask(id, alice));
			assertFalse(dao.deleteTask(id, alice));
		}

		@Test
		void onlyDeletesTheRequestedTask() {
			int keep = newTask("keep", alice, null, team1);
			int remove = newTask("remove", alice, null, team1);

			dao.deleteTask(remove, alice);

			assertEquals(List.of("keep"), titles(dao.getTasksForTeam(team1)));
			assertNotNull(find(keep, team1));
		}
	}

	// =====================================================================
	// Database failures are wrapped in RuntimeException
	// =====================================================================

	@Nested
	class DatabaseFailure {

		@BeforeEach
		void breakConnection() {
			database.DatabaseManager.setUrl("jdbc:notadriver:whatever");
		}

		@Test
		void everyMethodWrapsSqlException() {
			assertThrows(RuntimeException.class, () -> dao.addTask("t", "d", 1, null, 1, null, 2, "TODO"));
			assertThrows(RuntimeException.class, () -> dao.getTasksForUser(1));
			assertThrows(RuntimeException.class, () -> dao.getTasksForTeam(1));
			assertThrows(RuntimeException.class, () -> dao.setStatus(1, 1, "DONE"));
			assertThrows(RuntimeException.class, () -> dao.editTask(1, 1, "t", "d", null, null, 2, "TODO"));
			assertThrows(RuntimeException.class, () -> dao.assign(1, 1, null));
			assertThrows(RuntimeException.class, () -> dao.deleteTask(1, 1));
		}
	}
}