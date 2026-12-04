package database;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import model.Task;

/**
 * Data access object for tasks: creates, reads, changes and deletes rows of
 * the {@code tasks} table.
 * <p>
 * The class also enforces the app's permission rules:
 * <ul>
 * <li>the creator or the assignee may change a task's status,</li>
 * <li>only the creator may edit, assign or delete a task,</li>
 * <li>an assignee must belong to the same team as the task.</li>
 * </ul>
 * Methods that can be refused for those reasons report it through their
 * return value ({@code false}, or {@code -1} for {@link #addTask}) and change
 * nothing. Database failures are not reported that way: every method wraps a
 * {@link SQLException} in an unchecked {@link RuntimeException}.
 * <p>
 * Each method opens its own connection through
 * {@link DatabaseManager#getConnection()} and closes it before returning, so
 * a {@code TaskDAO} holds no state and can be created freely.
 *
 * @see DatabaseManager
 * @see model.Task
 */
public class TaskDAO {

    /** Shared start of every task query: joins in the creator's and the assignee's usernames. */
    private static final String SELECT = """
        SELECT t.id, t.title, t.description, t.created_by, cu.username AS creator,
               t.assigned_to, au.username AS assignee, t.status, t.due_date, t.priority
        FROM tasks t
        JOIN users cu ON cu.id = t.created_by
        LEFT JOIN users au ON au.id = t.assigned_to
        """;

    /**
     * Creates a task.
     * <p>
     * If an assignee is given, they must be on the given team; otherwise
     * nothing is inserted. The creator is not checked against the team.
     *
     * @param title       the task title; must not be {@code null}
     * @param description optional longer text, or {@code null}
     * @param createdBy   id of the user creating the task
     * @param assignedTo  id of the user the task is assigned to, or {@code null}
     *                    for an unassigned task
     * @param teamId      id of the team the task belongs to
     * @param dueDate     due date as an ISO date such as {@code "2026-12-31"},
     *                    or {@code null} for none
     * @param priority    {@link Task#HIGH}, {@link Task#MEDIUM} or {@link Task#LOW}
     * @param status      {@link Task#TODO}, {@link Task#IN_PROGRESS} or {@link Task#DONE}
     * @return the id of the new task, or {@code -1} if the assignee is not on
     *         the given team
     * @throws RuntimeException if the insert fails, for example when the
     *                          creator or team does not exist or the title is
     *                          {@code null}
     */
    public int addTask(String title, String description, int createdBy, Integer assignedTo, int teamId,
                       String dueDate, int priority, String status) {
        String sql = """
            INSERT INTO tasks(title, description, created_by, assigned_to, team_id, due_date, priority, status)
            VALUES(?,?,?,?,?,?,?,?)""";
        try (Connection c = DatabaseManager.getConnection()) {
            if (assignedTo != null && !isOnTeam(c, assignedTo, teamId)) return -1;
            try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, title);
                ps.setString(2, description);
                ps.setInt(3, createdBy);
                setNullableInt(ps, 4, assignedTo);
                ps.setInt(5, teamId);
                ps.setString(6, dueDate);
                ps.setInt(7, priority);
                ps.setString(8, status);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) { return keys.next() ? keys.getInt(1) : -1; }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Returns the tasks created by OR assigned to this user ("My tasks"),
     * ordered by task id. A task that the user both created and is assigned to
     * appears once.
     *
     * @param userId id of the user
     * @return the matching tasks; empty if there are none
     * @throws RuntimeException if the query fails
     */
    public List<Task> getTasksForUser(int userId) {
        return query(SELECT + "WHERE t.created_by = ? OR t.assigned_to = ? ORDER BY t.id", userId, userId);
    }

    /**
     * Returns every task of a team ("Team to-do list"), ordered by task id.
     *
     * @param teamId id of the team
     * @return the team's tasks; empty if there are none or the team does not exist
     * @throws RuntimeException if the query fails
     */
    public List<Task> getTasksForTeam(int teamId) {
        return query(SELECT + "WHERE t.team_id = ? ORDER BY t.id", teamId);
    }

    /**
     * Changes a task's status (for example to tick it off). Allowed for the
     * task's creator and for its assignee.
     *
     * @param taskId id of the task
     * @param userId id of the user making the change
     * @param status the new status: {@link Task#TODO}, {@link Task#IN_PROGRESS}
     *               or {@link Task#DONE}
     * @return {@code true} if the status was changed; {@code false} if the task
     *         does not exist or the user is neither its creator nor its assignee
     * @throws RuntimeException if the update fails
     */
    public boolean setStatus(int taskId, int userId, String status) {
        String sql = "UPDATE tasks SET status = ? WHERE id = ? AND (created_by = ? OR assigned_to = ?)";
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, taskId);
            ps.setInt(3, userId);
            ps.setInt(4, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Replaces the editable details of a task. Only the creator may edit, and
     * the new assignee (if any) must be on the task's team. If either rule is
     * broken, nothing is changed.
     *
     * @param taskId      id of the task to edit
     * @param userId      id of the user making the change; must be the creator
     * @param title       the new title; must not be {@code null}
     * @param description the new description, or {@code null}
     * @param assignedTo  id of the new assignee, or {@code null} to unassign
     * @param dueDate     the new due date as an ISO date, or {@code null} for none
     * @param priority    {@link Task#HIGH}, {@link Task#MEDIUM} or {@link Task#LOW}
     * @param status      {@link Task#TODO}, {@link Task#IN_PROGRESS} or {@link Task#DONE}
     * @return {@code true} if the task was updated; {@code false} if it does
     *         not exist, the user is not its creator, or the assignee is not on
     *         the task's team
     * @throws RuntimeException if the update fails, for example when the title
     *                          is {@code null}
     */
    public boolean editTask(int taskId, int userId, String title, String description, Integer assignedTo,
                            String dueDate, int priority, String status) {
        String sql = """
            UPDATE tasks SET title = ?, description = ?, assigned_to = ?, due_date = ?, priority = ?, status = ?
            WHERE id = ?""";
        try (Connection c = DatabaseManager.getConnection()) {
            if (!isCreator(c, taskId, userId)) return false;
            if (assignedTo != null && !assigneeFitsTask(c, taskId, assignedTo)) return false;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setString(1, title);
                ps.setString(2, description);
                setNullableInt(ps, 3, assignedTo);
                ps.setString(4, dueDate);
                ps.setInt(5, priority);
                ps.setString(6, status);
                ps.setInt(7, taskId);
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Assigns a task to a user, or unassigns it. Only the creator may assign,
     * and the assignee must be on the task's team.
     *
     * @param taskId     id of the task
     * @param userId     id of the user making the change; must be the creator
     * @param assigneeId id of the new assignee, or {@code null} for unassigned
     * @return {@code true} if the assignment was changed; {@code false} if the
     *         task does not exist, the user is not its creator, or the assignee
     *         does not exist or is not on the task's team
     * @throws RuntimeException if the update fails
     */
    public boolean assign(int taskId, int userId, Integer assigneeId) {
        try (Connection c = DatabaseManager.getConnection()) {
            if (!isCreator(c, taskId, userId)) return false;
            if (assigneeId != null && !assigneeFitsTask(c, taskId, assigneeId)) return false;
            try (PreparedStatement ps = c.prepareStatement("UPDATE tasks SET assigned_to = ? WHERE id = ?")) {
                setNullableInt(ps, 1, assigneeId);
                ps.setInt(2, taskId);
                return ps.executeUpdate() > 0;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Deletes a task. Only the creator may delete it.
     *
     * @param taskId id of the task
     * @param userId id of the user making the request; must be the creator
     * @return {@code true} if the task was deleted; {@code false} if it does
     *         not exist or the user is not its creator
     * @throws RuntimeException if the delete fails
     */
    public boolean deleteTask(int taskId, int userId) {
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement ps = c.prepareStatement("DELETE FROM tasks WHERE id = ? AND created_by = ?")) {
            ps.setInt(1, taskId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Runs a task query and converts each row to a {@link Task}.
     *
     * @param sql    a full query that starts with {@link #SELECT} and uses
     *               {@code ?} placeholders for integer parameters
     * @param params the values for the {@code ?} placeholders, in order
     * @return the resulting tasks in the order the query returned them
     * @throws RuntimeException if the query fails
     */
    private List<Task> query(String sql, int... params) {
        List<Task> tasks = new ArrayList<>();
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setInt(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int assigned = rs.getInt("assigned_to");
                    Integer assignedTo = rs.wasNull() ? null : assigned;   // check right after the read
                    tasks.add(new Task(rs.getInt("id"), rs.getString("title"), rs.getString("description"),
                            rs.getInt("created_by"), rs.getString("creator"),
                            assignedTo, rs.getString("assignee"),
                            rs.getString("status"), rs.getString("due_date"), rs.getInt("priority")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return tasks;
    }

    /**
     * Checks whether a user created a task.
     *
     * @param c      an open connection
     * @param taskId id of the task
     * @param userId id of the user
     * @return {@code true} if the task exists and was created by that user
     * @throws SQLException if the query fails
     */
    private boolean isCreator(Connection c, int taskId, int userId) throws SQLException {
        return exists(c, "SELECT 1 FROM tasks WHERE id = ? AND created_by = ?", taskId, userId);
    }

    /**
     * Checks whether a user is on the same team as a task, so that they may be
     * assigned to it.
     *
     * @param c      an open connection
     * @param taskId id of the task
     * @param userId id of the prospective assignee
     * @return {@code true} if both exist and the user's team is the task's team
     * @throws SQLException if the query fails
     */
    private boolean assigneeFitsTask(Connection c, int taskId, int userId) throws SQLException {
        return exists(c, "SELECT 1 FROM tasks t JOIN users u ON u.team_id = t.team_id WHERE t.id = ? AND u.id = ?",
                taskId, userId);
    }

    /**
     * Checks whether a user belongs to a team.
     *
     * @param c      an open connection
     * @param userId id of the user
     * @param teamId id of the team
     * @return {@code true} if the user exists and is on that team
     * @throws SQLException if the query fails
     */
    private boolean isOnTeam(Connection c, int userId, int teamId) throws SQLException {
        return exists(c, "SELECT 1 FROM users WHERE id = ? AND team_id = ?", userId, teamId);
    }

    /**
     * Runs a query with two integer parameters and tells whether it returns
     * at least one row.
     *
     * @param c   an open connection
     * @param sql a query with exactly two {@code ?} placeholders
     * @param a   value for the first placeholder
     * @param b   value for the second placeholder
     * @return {@code true} if the query returned a row
     * @throws SQLException if the query fails
     */
    private boolean exists(Connection c, String sql, int a, int b) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, a);
            ps.setInt(2, b);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    /**
     * Sets an optional integer parameter, writing SQL {@code NULL} when the
     * value is {@code null}.
     *
     * @param ps    the statement to fill in
     * @param index the 1-based parameter position
     * @param value the value, or {@code null} for SQL {@code NULL}
     * @throws SQLException if the parameter cannot be set
     */
    private static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) ps.setNull(index, Types.INTEGER); else ps.setInt(index, value);
    }
}