package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TaskTest {

	private static model.Task taskWithStatus(String status) {
		return new model.Task(1, "title", "desc", 10, "alice", null, null, status, null, model.Task.MEDIUM);
	}

	// =====================================================================
	// constants
	// =====================================================================

	@Nested
	class Constants {

		@Test
		void statusConstantsHaveStoredValues() {
			assertEquals("TODO", model.Task.TODO);
			assertEquals("IN_PROGRESS", model.Task.IN_PROGRESS);
			assertEquals("DONE", model.Task.DONE);
		}

		@Test
		void priorityConstantsMatchDocumentedNumbers() {
			assertEquals(1, model.Task.HIGH);
			assertEquals(2, model.Task.MEDIUM);
			assertEquals(3, model.Task.LOW);
		}
	}

	// =====================================================================
	// record behaviour
	// =====================================================================

	@Nested
	class RecordBehaviour {

		@Test
		void accessorsReturnConstructorValues() {
			model.Task t = new model.Task(7, "Write report", "Q3 numbers", 10, "alice", 20, "bob",
					model.Task.IN_PROGRESS, "2026-12-31", model.Task.HIGH);

			assertEquals(7, t.id());
			assertEquals("Write report", t.title());
			assertEquals("Q3 numbers", t.description());
			assertEquals(10, t.createdBy());
			assertEquals("alice", t.creatorName());
			assertEquals(20, t.assignedTo());
			assertEquals("bob", t.assigneeName());
			assertEquals("IN_PROGRESS", t.status());
			assertEquals("2026-12-31", t.dueDate());
			assertEquals(1, t.priority());
		}

		@Test
		void unassignedTaskHasNullAssigneeFields() {
			model.Task t = new model.Task(1, "t", null, 10, "alice", null, null, model.Task.TODO, null, model.Task.LOW);

			assertNull(t.assignedTo());
			assertNull(t.assigneeName());
			assertNull(t.description());
			assertNull(t.dueDate());
		}

		@Test
		void tasksWithSameValuesAreEqualWithSameHashCode() {
			model.Task a = new model.Task(1, "t", "d", 10, "alice", 20, "bob", model.Task.TODO, "2026-01-01",
					model.Task.MEDIUM);
			model.Task b = new model.Task(1, "t", "d", 10, "alice", 20, "bob", model.Task.TODO, "2026-01-01",
					model.Task.MEDIUM);

			assertEquals(a, b);
			assertEquals(a.hashCode(), b.hashCode());
		}

		@Test
		void tasksWithDifferentValuesAreNotEqual() {
			model.Task a = new model.Task(1, "t", "d", 10, "alice", 20, "bob", model.Task.TODO, "2026-01-01",
					model.Task.MEDIUM);
			model.Task differentId = new model.Task(2, "t", "d", 10, "alice", 20, "bob", model.Task.TODO, "2026-01-01",
					model.Task.MEDIUM);
			model.Task differentStatus = new model.Task(1, "t", "d", 10, "alice", 20, "bob", model.Task.DONE,
					"2026-01-01", model.Task.MEDIUM);

			assertNotEquals(a, differentId);
			assertNotEquals(a, differentStatus);
		}

		@Test
		void toStringMentionsTitle() {
			assertTrue(taskWithStatus(model.Task.TODO).toString().contains("title"));
		}
	}

	// =====================================================================
	// complete()
	// =====================================================================

	@Nested
	class Complete {

		@Test
		void trueOnlyForDone() {
			assertTrue(taskWithStatus(model.Task.DONE).complete());
		}

		@ParameterizedTest
		@ValueSource(strings = { "TODO", "IN_PROGRESS", "done", "Completed", "", "something else" })
		void falseForEveryOtherStatus(String status) {
			assertFalse(taskWithStatus(status).complete());
		}

		@Test
		void falseWhenStatusIsNull() {
			assertFalse(taskWithStatus(null).complete());
		}
	}

	// =====================================================================
	// statusLabel / statusFromLabel
	// =====================================================================

	@Nested
	class StatusLabels {

		@ParameterizedTest
		@CsvSource({ "TODO,        To do", "IN_PROGRESS, In progress", "DONE,        Completed" })
		void statusLabel_mapsKnownStatuses(String status, String expected) {
			assertEquals(expected, model.Task.statusLabel(status));
		}

		@ParameterizedTest
		@ValueSource(strings = { "", "unknown", "done", "in_progress" })
		void statusLabel_unknownValuesFallBackToToDo(String status) {
			assertEquals("To do", model.Task.statusLabel(status));
		}

		@Test
		void statusLabel_nullFallsBackToToDo() {
			assertEquals("To do", model.Task.statusLabel(null));
		}

		@ParameterizedTest
		@CsvSource({ "To do,       TODO", "In progress, IN_PROGRESS", "Completed,   DONE" })
		void statusFromLabel_mapsKnownLabels(String label, String expected) {
			assertEquals(expected, model.Task.statusFromLabel(label));
		}

		@ParameterizedTest
		@ValueSource(strings = { "", "unknown", "completed", "IN PROGRESS", "in progress", " Completed" })
		void statusFromLabel_isCaseAndSpaceSensitiveAndFallsBackToTodo(String label) {
			assertEquals(model.Task.TODO, model.Task.statusFromLabel(label));
		}

		@Test
		void statusFromLabel_nullFallsBackToTodo() {
			assertEquals(model.Task.TODO, model.Task.statusFromLabel(null));
		}

		@ParameterizedTest
		@ValueSource(strings = { model.Task.TODO, model.Task.IN_PROGRESS, model.Task.DONE })
		void statusRoundTrips(String status) {
			assertEquals(status, model.Task.statusFromLabel(model.Task.statusLabel(status)));
		}

		@ParameterizedTest
		@ValueSource(strings = { "To do", "In progress", "Completed" })
		void statusLabelRoundTrips(String label) {
			assertEquals(label, model.Task.statusLabel(model.Task.statusFromLabel(label)));
		}
	}

	// =====================================================================
	// priorityLabel / priorityFromLabel
	// =====================================================================

	@Nested
	class PriorityLabels {

		@ParameterizedTest
		@CsvSource({ "1, High", "2, Medium", "3, Low" })
		void priorityLabel_mapsKnownPriorities(int priority, String expected) {
			assertEquals(expected, model.Task.priorityLabel(priority));
		}

		@ParameterizedTest
		@ValueSource(ints = { 0, -1, 4, 99, Integer.MAX_VALUE, Integer.MIN_VALUE })
		void priorityLabel_outOfRangeFallsBackToMedium(int priority) {
			assertEquals("Medium", model.Task.priorityLabel(priority));
		}

		@ParameterizedTest
		@CsvSource({ "High,   1", "Medium, 2", "Low,    3" })
		void priorityFromLabel_mapsKnownLabels(String label, int expected) {
			assertEquals(expected, model.Task.priorityFromLabel(label));
		}

		@ParameterizedTest
		@ValueSource(strings = { "", "unknown", "high", "LOW", " High", "Urgent" })
		void priorityFromLabel_isCaseAndSpaceSensitiveAndFallsBackToMedium(String label) {
			assertEquals(model.Task.MEDIUM, model.Task.priorityFromLabel(label));
		}

		@Test
		void priorityFromLabel_nullFallsBackToMedium() {
			assertEquals(model.Task.MEDIUM, model.Task.priorityFromLabel(null));
		}

		@ParameterizedTest
		@ValueSource(ints = { model.Task.HIGH, model.Task.MEDIUM, model.Task.LOW })
		void priorityRoundTrips(int priority) {
			assertEquals(priority, model.Task.priorityFromLabel(model.Task.priorityLabel(priority)));
		}

		@ParameterizedTest
		@ValueSource(strings = { "High", "Medium", "Low" })
		void priorityLabelRoundTrips(String label) {
			assertEquals(label, model.Task.priorityLabel(model.Task.priorityFromLabel(label)));
		}
	}
}