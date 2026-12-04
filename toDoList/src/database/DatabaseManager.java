package database;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Gives the rest of the application access to the SQLite database and makes
 * sure its tables exist.
 * <p>
 * The database holds three tables:
 * <ul>
 * <li>{@code teams} - one row per team, identified by a unique invite code,</li>
 * <li>{@code users} - one row per account (unique username, salted password
 * hash, and the team the user belongs to),</li>
 * <li>{@code tasks} - the team's tasks, with creator, optional assignee,
 * status, due date and priority.</li>
 * </ul>
 * By default the data is stored in a file called {@code tasks.db} in the
 * working directory. Call {@link #initialize()} once at startup, then use
 * {@link #getConnection()} wherever a connection is needed.
 *
 * @see UserDAO
 * @see TaskDAO
 */
public class DatabaseManager {

    /** JDBC URL of the database that {@link #getConnection()} opens. */
    private static String url = "jdbc:sqlite:tasks.db";

    /**
     * Changes which database the application uses.
     * <p>
     * This exists so that tests can point the application at a temporary file
     * instead of the real {@code tasks.db}. The new URL applies to every
     * connection opened afterwards; connections that are already open are not
     * affected. There is no getter, so a test that changes the URL should put
     * the default {@code "jdbc:sqlite:tasks.db"} back when it is done.
     * <p>
     * Note that an in-memory URL ({@code jdbc:sqlite::memory:}) does not work
     * here, because every call to {@link #getConnection()} opens a new
     * connection and each one would get its own empty database.
     *
     * @param newUrl the JDBC URL of the database to use, for example
     *               {@code "jdbc:sqlite:/tmp/test.db"}
     */
    public static void setUrl(String newUrl) { url = newUrl; }   // lets tests use a temp DB

    /**
     * Opens a new connection to the database and turns on foreign key
     * enforcement for it (SQLite leaves it off by default).
     * <p>
     * Every call returns a new connection. The caller owns it and should close
     * it, ideally with try-with-resources.
     *
     * @return a new, open connection with {@code PRAGMA foreign_keys = ON}
     * @throws SQLException if the database cannot be opened, or no JDBC driver
     *                      accepts the current URL
     */
    public static Connection getConnection() throws SQLException {
        Connection c = DriverManager.getConnection(url);
        try (Statement st = c.createStatement()) { st.execute("PRAGMA foreign_keys = ON"); }
        return c;
    }

    /**
     * Creates the tables on first run, and upgrades databases made by older
     * versions of the app.
     * <p>
     * It is safe to call more than once: existing tables and data are left
     * alone. For a database created by an older version it also:
     * <ul>
     * <li>adds the {@code status}, {@code due_date} and {@code priority}
     * columns to {@code tasks} if they are missing, and</li>
     * <li>converts the old {@code is_complete} flag to the {@code DONE}
     * status. This happens only once, in the run that adds the {@code status}
     * column, so tasks that are reopened later are not marked done again.</li>
     * </ul>
     *
     * @throws RuntimeException if anything goes wrong; the cause is the
     *                          underlying {@link SQLException}
     */
    public static void initialize() {
        try (Connection c = getConnection(); Statement st = c.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS teams (
                    id          INTEGER PRIMARY KEY AUTOINCREMENT,
                    invite_code TEXT NOT NULL UNIQUE)""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS users (
                    id            INTEGER PRIMARY KEY AUTOINCREMENT,
                    username      TEXT NOT NULL UNIQUE,
                    password_hash TEXT NOT NULL,
                    salt          TEXT NOT NULL,
                    team_id       INTEGER NOT NULL REFERENCES teams(id))""");
            st.execute("""
                CREATE TABLE IF NOT EXISTS tasks (
                    id          INTEGER PRIMARY KEY AUTOINCREMENT,
                    title       TEXT NOT NULL,
                    description TEXT,
                    created_by  INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                    assigned_to INTEGER REFERENCES users(id) ON DELETE SET NULL,
                    team_id     INTEGER NOT NULL REFERENCES teams(id),
                    status      TEXT NOT NULL DEFAULT 'TODO',
                    due_date    TEXT,
                    priority    INTEGER NOT NULL DEFAULT 2)""");

            // Older databases: add the columns that did not exist yet.
            boolean statusAdded = addColumnIfMissing(c, "tasks", "status", "TEXT NOT NULL DEFAULT 'TODO'");
            addColumnIfMissing(c, "tasks", "due_date", "TEXT");
            addColumnIfMissing(c, "tasks", "priority", "INTEGER NOT NULL DEFAULT 2");
            // The old is_complete flag becomes the DONE status (only once, when status is first added).
            if (statusAdded && hasColumn(c, "tasks", "is_complete")) {
                st.execute("UPDATE tasks SET status = 'DONE' WHERE is_complete = 1");
            }
        } catch (SQLException e) {
            throw new RuntimeException("Database initialization failed", e);
        }
    }

    /**
     * Checks whether a table has a column with the given name.
     *
     * @param c      an open connection
     * @param table  the table to inspect (inserted into SQL as is, so it must
     *               be a trusted name, not user input)
     * @param column the column name to look for; the comparison ignores case
     * @return {@code true} if the table has that column
     * @throws SQLException if the table information cannot be read
     */
    private static boolean hasColumn(Connection c, String table, String column) throws SQLException {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("name"))) return true;
            }
        }
        return false;
    }

    /**
     * Adds a column to a table unless it already exists.
     *
     * @param c          an open connection
     * @param table      the table to change (a trusted name, not user input)
     * @param column     the name of the column to add (a trusted name)
     * @param definition the column's type and constraints, for example
     *                   {@code "INTEGER NOT NULL DEFAULT 2"}
     * @return {@code true} if the column had to be added, {@code false} if it
     *         was already there
     * @throws SQLException if the table cannot be inspected or changed
     */
    private static boolean addColumnIfMissing(Connection c, String table, String column, String definition)
            throws SQLException {
        if (hasColumn(c, table, column)) return false;
        try (Statement st = c.createStatement()) {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        }
        return true;
    }
}