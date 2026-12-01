package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DatabaseManagerTest {

    private static final String DEFAULT_URL = "jdbc:sqlite:tasks.db";

    @TempDir
    Path tempDir;

    @BeforeEach
    void useTempDatabase() {
        database.DatabaseManager.setUrl("jdbc:sqlite:" + tempDir.resolve("test.db"));
    }

    @AfterEach
    void restoreDefaultUrl() {
        // DatabaseManager has no getter, so put back the production default
    	database.DatabaseManager.setUrl(DEFAULT_URL);
    }

    // ---------- helpers ----------

    private static Set<String> columnsOf(Connection c, String table) throws SQLException {
        Set<String> names = new HashSet<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA table_info(" + table + ")")) {
            while (rs.next()) {
                names.add(rs.getString("name").toLowerCase());
            }
        }
        return names;
    }

    private static Set<String> tableNames(Connection c) throws SQLException {
        Set<String> names = new HashSet<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")) {
            while (rs.next()) {
                names.add(rs.getString("name"));
            }
        }
        return names;
    }

    private static void exec(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    private static String queryString(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static int queryInt(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** Inserts one team and one user, returning nothing; ids are 1 and 1. */
    private static void seedTeamAndUser(Connection c) throws SQLException {
        exec(c, "INSERT INTO teams (invite_code) VALUES ('CODE1')");
        exec(c, "INSERT INTO users (username, password_hash, salt, team_id) VALUES ('alice', 'h', 's', 1)");
    }

    // =====================================================================
    // getConnection
    // =====================================================================

    @Nested
    class GetConnection {

        @Test
        void returnsOpenConnection() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                assertNotNull(c);
                assertFalse(c.isClosed());
            }
        }

        @Test
        void enablesForeignKeys() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals(1, queryInt(c, "PRAGMA foreign_keys"));
            }
        }

        @Test
        void eachCallReturnsANewConnection() throws SQLException {
            try (Connection a = database.DatabaseManager.getConnection();
                 Connection b = database.DatabaseManager.getConnection()) {
                assertTrue(a != b);
            }
        }

        @Test
        void throwsSqlExceptionForUnusableUrl() {
        	database.DatabaseManager.setUrl("jdbc:notadriver:whatever");

            assertThrows(SQLException.class, database.DatabaseManager::getConnection);
        }

        @Test
        void setUrlChangesWhichDatabaseIsUsed() throws SQLException {
        	database.DatabaseManager.initialize();

        	database.DatabaseManager.setUrl("jdbc:sqlite:" + tempDir.resolve("other.db"));
            try (Connection c = database.DatabaseManager.getConnection()) {
                assertTrue(tableNames(c).isEmpty(), "a brand new file should have no tables");
            }
        }
    }

    // =====================================================================
    // initialize: fresh database
    // =====================================================================

    @Nested
    class InitializeFreshDatabase {

        @Test
        void createsAllThreeTables() throws SQLException {
        	database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals(Set.of("teams", "users", "tasks"), tableNames(c));
            }
        }

        @Test
        void tasksTableHasAllColumns() throws SQLException {
        	database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals(
                        Set.of("id", "title", "description", "created_by", "assigned_to",
                                "team_id", "status", "due_date", "priority"),
                        columnsOf(c, "tasks"));
            }
        }

        @Test
        void usersTableHasExpectedColumns() throws SQLException {
        	database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals(Set.of("id", "username", "password_hash", "salt", "team_id"),
                        columnsOf(c, "users"));
            }
        }

        @Test
        void isIdempotent() throws SQLException {
        	database.DatabaseManager.initialize();
            try (Connection c = database.DatabaseManager.getConnection()) {
                seedTeamAndUser(c);
            }

            database.DatabaseManager.initialize();
            database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals(Set.of("teams", "users", "tasks"), tableNames(c));
                assertEquals(1, queryInt(c, "SELECT COUNT(*) FROM users"));
            }
        }
    }

    // =====================================================================
    // Schema rules (constraints and defaults created by initialize)
    // =====================================================================

    @Nested
    class SchemaRules {

        @BeforeEach
        void init() {
        	database.DatabaseManager.initialize();
        }

        @Test
        void inviteCodeMustBeUnique() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "INSERT INTO teams (invite_code) VALUES ('DUP')");

                assertThrows(SQLException.class,
                        () -> exec(c, "INSERT INTO teams (invite_code) VALUES ('DUP')"));
            }
        }

        @Test
        void usernameMustBeUnique() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                seedTeamAndUser(c);

                assertThrows(SQLException.class, () -> exec(c,
                        "INSERT INTO users (username, password_hash, salt, team_id) VALUES ('alice', 'h', 's', 1)"));
            }
        }

        @Test
        void userMustReferenceExistingTeam() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                assertThrows(SQLException.class, () -> exec(c,
                        "INSERT INTO users (username, password_hash, salt, team_id) VALUES ('bob', 'h', 's', 999)"));
            }
        }

        @Test
        void taskTitleIsRequired() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                seedTeamAndUser(c);

                assertThrows(SQLException.class, () -> exec(c,
                        "INSERT INTO tasks (created_by, team_id) VALUES (1, 1)"));
            }
        }

        @Test
        void taskDefaultsToTodoStatusAndPriorityTwo() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                seedTeamAndUser(c);
                exec(c, "INSERT INTO tasks (title, created_by, team_id) VALUES ('t', 1, 1)");

                assertEquals("TODO", queryString(c, "SELECT status FROM tasks"));
                assertEquals(2, queryInt(c, "SELECT priority FROM tasks"));
                assertNull(queryString(c, "SELECT due_date FROM tasks"));
                assertNull(queryString(c, "SELECT assigned_to FROM tasks"));
            }
        }

        @Test
        void deletingCreatorDeletesTheirTasks() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                seedTeamAndUser(c);
                exec(c, "INSERT INTO tasks (title, created_by, team_id) VALUES ('t', 1, 1)");

                exec(c, "DELETE FROM users WHERE id = 1");

                assertEquals(0, queryInt(c, "SELECT COUNT(*) FROM tasks"));
            }
        }

        @Test
        void deletingAssigneeClearsAssignedToButKeepsTask() throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                seedTeamAndUser(c);
                exec(c, "INSERT INTO users (username, password_hash, salt, team_id) VALUES ('bob', 'h', 's', 1)");
                exec(c, "INSERT INTO tasks (title, created_by, assigned_to, team_id) VALUES ('t', 1, 2, 1)");

                exec(c, "DELETE FROM users WHERE id = 2");

                assertEquals(1, queryInt(c, "SELECT COUNT(*) FROM tasks"));
                assertNull(queryString(c, "SELECT assigned_to FROM tasks"));
            }
        }
    }

    // =====================================================================
    // initialize: upgrading databases made by older versions
    // =====================================================================

    @Nested
    class InitializeLegacyDatabase {

        /** Builds a database like the oldest version of the app: no status, due_date or priority. */
        private void createLegacySchema(boolean withIsComplete) throws SQLException {
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "CREATE TABLE teams (id INTEGER PRIMARY KEY AUTOINCREMENT, invite_code TEXT NOT NULL UNIQUE)");
                exec(c, """
                        CREATE TABLE users (
                            id INTEGER PRIMARY KEY AUTOINCREMENT,
                            username TEXT NOT NULL UNIQUE,
                            password_hash TEXT NOT NULL,
                            salt TEXT NOT NULL,
                            team_id INTEGER NOT NULL REFERENCES teams(id))""");
                exec(c, "CREATE TABLE tasks ("
                        + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                        + "title TEXT NOT NULL, "
                        + "description TEXT, "
                        + "created_by INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE, "
                        + "assigned_to INTEGER REFERENCES users(id) ON DELETE SET NULL, "
                        + "team_id INTEGER NOT NULL REFERENCES teams(id)"
                        + (withIsComplete ? ", is_complete INTEGER NOT NULL DEFAULT 0" : "")
                        + ")");
                seedTeamAndUser(c);
            }
        }

        @Test
        void addsMissingColumns() throws SQLException {
            createLegacySchema(false);

            database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                Set<String> cols = columnsOf(c, "tasks");
                assertTrue(cols.containsAll(Set.of("status", "due_date", "priority")));
            }
        }

        @Test
        void existingRowsGetDefaultValuesForNewColumns() throws SQLException {
            createLegacySchema(false);
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "INSERT INTO tasks (title, created_by, team_id) VALUES ('old task', 1, 1)");
            }

            database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals("TODO", queryString(c, "SELECT status FROM tasks"));
                assertEquals(2, queryInt(c, "SELECT priority FROM tasks"));
                assertNull(queryString(c, "SELECT due_date FROM tasks"));
            }
        }

        @Test
        void convertsIsCompleteFlagToDoneStatus() throws SQLException {
            createLegacySchema(true);
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "INSERT INTO tasks (title, created_by, team_id, is_complete) VALUES ('done one', 1, 1, 1)");
                exec(c, "INSERT INTO tasks (title, created_by, team_id, is_complete) VALUES ('open one', 1, 1, 0)");
            }

            database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals("DONE", queryString(c, "SELECT status FROM tasks WHERE title = 'done one'"));
                assertEquals("TODO", queryString(c, "SELECT status FROM tasks WHERE title = 'open one'"));
            }
        }

        @Test
        void isCompleteConversionOnlyHappensOnce() throws SQLException {
            createLegacySchema(true);
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "INSERT INTO tasks (title, created_by, team_id, is_complete) VALUES ('t', 1, 1, 1)");
            }
            database.DatabaseManager.initialize();

            // The user reopens the task in the app; is_complete is still 1 in the old column
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "UPDATE tasks SET status = 'TODO' WHERE title = 't'");
            }
            database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals("TODO", queryString(c, "SELECT status FROM tasks WHERE title = 't'"),
                        "second initialize must not overwrite status from the stale is_complete flag");
            }
        }

        @Test
        void keepsExistingData() throws SQLException {
            createLegacySchema(false);
            try (Connection c = database.DatabaseManager.getConnection()) {
                exec(c, "INSERT INTO tasks (title, description, created_by, team_id) VALUES ('keep me', 'desc', 1, 1)");
            }

            database.DatabaseManager.initialize();

            try (Connection c = database.DatabaseManager.getConnection()) {
                assertEquals("desc", queryString(c, "SELECT description FROM tasks WHERE title = 'keep me'"));
                assertEquals("alice", queryString(c, "SELECT username FROM users"));
            }
        }
    }

    // =====================================================================
    // initialize: failure handling
    // =====================================================================

    @Nested
    class InitializeFailure {

        @Test
        void wrapsSqlExceptionInRuntimeException() {
        	database.DatabaseManager.setUrl("jdbc:notadriver:whatever");

            RuntimeException ex = assertThrows(RuntimeException.class, database.DatabaseManager::initialize);

            assertEquals("Database initialization failed", ex.getMessage());
            assertInstanceOf(SQLException.class, ex.getCause());
        }

        @Test
        void failsWhenDatabaseFileCannotBeCreated() {
            // Parent directory does not exist, so SQLite can't create the file
        	database.DatabaseManager.setUrl("jdbc:sqlite:" + tempDir.resolve("missing-dir").resolve("x.db"));

            RuntimeException ex = assertThrows(RuntimeException.class, database.DatabaseManager::initialize);

            assertInstanceOf(SQLException.class, ex.getCause());
        }
    }
}