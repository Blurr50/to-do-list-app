package model;

/**
 * A task as shown in the app.
 * <p>
 * Besides the task's own data, it carries the usernames of its creator and
 * assignee, so the screens can show names without extra database lookups.
 * <p>
 * The status is stored as one of the constants {@link #TODO},
 * {@link #IN_PROGRESS} or {@link #DONE}, and the priority as {@link #HIGH},
 * {@link #MEDIUM} or {@link #LOW}. The static helper methods convert between
 * these stored values and the labels shown in the user interface.
 * <p>
 * Because this is a record, it has the usual generated accessors, and two
 * tasks are equal when all their values match.
 *
 * @param id           the task's unique id in the {@code tasks} table
 * @param title        the task's title
 * @param description  longer optional text, or {@code null}
 * @param createdBy    id of the user who created the task
 * @param creatorName  username of the creator
 * @param assignedTo   id of the user the task is assigned to, or {@code null}
 *                     when it is unassigned
 * @param assigneeName username of the assignee, or {@code null} when the task
 *                     is unassigned
 * @param status       {@link #TODO}, {@link #IN_PROGRESS} or {@link #DONE}
 * @param dueDate      an ISO date such as {@code "2026-12-31"}, or {@code null}
 *                     for no due date
 * @param priority     {@link #HIGH} (1), {@link #MEDIUM} (2) or {@link #LOW} (3)
 *
 * @see database.TaskDAO
 */
public record Task(int id, String title, String description, int createdBy, String creatorName,
		Integer assignedTo, String assigneeName, String status, String dueDate, int priority) {

	/** Status of a task that has not been started. */
	public static final String TODO = "TODO";

	/** Status of a task that is being worked on. */
	public static final String IN_PROGRESS = "IN_PROGRESS";

	/** Status of a finished task. */
	public static final String DONE = "DONE";

	/** Priority value for the most important tasks. */
	public static final int HIGH = 1;

	/** Priority value for normal tasks; also the default. */
	public static final int MEDIUM = 2;

	/** Priority value for the least important tasks. */
	public static final int LOW = 3;

	/**
	 * Tells whether the task is finished.
	 *
	 * @return {@code true} if the status is exactly {@link #DONE}; {@code false}
	 *         for every other status, including {@code null}
	 */
	public boolean complete() {
		return DONE.equals(status);
	}

	/**
	 * Turns a stored status into the label shown to the user.
	 *
	 * @param status a stored status, or any other text, or {@code null}
	 * @return {@code "In progress"} for {@link #IN_PROGRESS}, {@code "Completed"}
	 *         for {@link #DONE}, and {@code "To do"} for everything else
	 *         (including {@link #TODO}, unknown values and {@code null})
	 * @see #statusFromLabel(String)
	 */
	public static String statusLabel(String status) {
		if (IN_PROGRESS.equals(status)) {
			return "In progress";
		}
		return DONE.equals(status) ? "Completed" : "To do";
	}

	/**
	 * Turns "To do" / "In progress" / "Completed" back into the stored status.
	 * <p>
	 * The comparison is case- and space-sensitive.
	 *
	 * @param label a label as produced by {@link #statusLabel(String)}, or any
	 *              other text, or {@code null}
	 * @return {@link #IN_PROGRESS} for {@code "In progress"}, {@link #DONE} for
	 *         {@code "Completed"}, and {@link #TODO} for everything else
	 *         (including unknown labels and {@code null})
	 */
	public static String statusFromLabel(String label) {
		if ("In progress".equals(label)) {
			return IN_PROGRESS;
		}
		return "Completed".equals(label) ? DONE : TODO;
	}

	/**
	 * Turns a priority number into the label shown to the user.
	 *
	 * @param priority a priority value, normally {@link #HIGH}, {@link #MEDIUM}
	 *                 or {@link #LOW}
	 * @return {@code "High"} for {@link #HIGH}, {@code "Low"} for {@link #LOW},
	 *         and {@code "Medium"} for everything else (including out-of-range
	 *         numbers)
	 * @see #priorityFromLabel(String)
	 */
	public static String priorityLabel(int priority) {
		switch (priority) {
		case HIGH:
			return "High";
		case LOW:
			return "Low";
		default:
			return "Medium";
		}
	}

	/**
	 * Turns a priority label back into its number.
	 * <p>
	 * The comparison is case- and space-sensitive.
	 *
	 * @param label a label as produced by {@link #priorityLabel(int)}, or any
	 *              other text, or {@code null}
	 * @return {@link #HIGH} for {@code "High"}, {@link #LOW} for {@code "Low"},
	 *         and {@link #MEDIUM} for everything else (including unknown labels
	 *         and {@code null})
	 */
	public static int priorityFromLabel(String label) {
		if ("High".equals(label)) {
			return HIGH;
		}
		return "Low".equals(label) ? LOW : MEDIUM;
	}
}