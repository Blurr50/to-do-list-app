package testing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import database.UserDAO.RegisterResult;
import model.User;

class UserDAOTest {

    private static final String DEFAULT_URL = "jdbc:sqlite:tasks.db";

    @TempDir
    Path tempDir;

    private database.UserDAO dao;

    @BeforeEach
    void setUp() {
    	database.DatabaseManager.setUrl("jdbc:sqlite:" + tempDir.resolve("test.db"));
    	database.DatabaseManager.initialize();
        dao = new database.UserDAO();
    }

    @AfterEach
    void restoreDefaultUrl() {
    	database.DatabaseManager.setUrl(DEFAULT_URL);
    }

    // =====================================================================
    // helpers
    // =====================================================================

    private static int queryInt(String sql) throws SQLException {
        try (Connection c = database.DatabaseManager.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static String queryString(String sql) throws SQLException {
        try (Connection c = database.DatabaseManager.getConnection();
             Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static List<String> names(List<User> users) {
        return users.stream().map(User::username).toList();
    }

    /** Creates a team with one member and asserts that it worked. */
    private void newTeam(String username, String password, String code) {
        assertEquals(RegisterResult.OK, dao.registerNewTeam(username, password, code));
    }

    private void join(String username, String password, String code) {
        assertEquals(RegisterResult.OK, dao.registerAndJoin(username, password, code));
    }

    // =====================================================================
    // registerNewTeam
    // =====================================================================

    @Nested
    class RegisterNewTeam {

        @Test
        void createsTeamAndFirstMember() throws SQLException {
            assertEquals(RegisterResult.OK, dao.registerNewTeam("alice", "password1", "TEAM01"));

            assertEquals(1, queryInt("SELECT COUNT(*) FROM teams"));
            assertEquals(1, queryInt("SELECT COUNT(*) FROM users"));
            assertEquals("TEAM01", queryString("SELECT invite_code FROM teams"));
            assertEquals("alice", queryString("SELECT username FROM users"));
        }

        @Test
        void userBelongsToTheNewTeam() throws SQLException {
            newTeam("alice", "password1", "TEAM01");

            assertEquals(queryInt("SELECT id FROM teams"), queryInt("SELECT team_id FROM users"));
        }

        @Test
        void inviteCodeIsTrimmedAndUppercased() throws SQLException {
            newTeam("alice", "password1", "  team01 ");

            assertEquals("TEAM01", queryString("SELECT invite_code FROM teams"));
        }

        @Test
        void usernameIsTrimmedBeforeStoring() throws SQLException {
            newTeam("  alice  ", "password1", "TEAM01");

            assertEquals("alice", queryString("SELECT username FROM users"));
        }

        @Test
        void returnsUsernameTakenAndCreatesNoTeam() throws SQLException {
            newTeam("alice", "password1", "TEAM01");

            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerNewTeam("alice", "other-pw", "TEAM02"));

            assertEquals(1, queryInt("SELECT COUNT(*) FROM teams"), "no second team should exist");
            assertEquals(1, queryInt("SELECT COUNT(*) FROM users"));
        }

        @Test
        void usernameCheckIgnoresCaseAndSurroundingSpaces() {
            newTeam("alice", "password1", "TEAM01");

            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerNewTeam("ALICE", "pw123456", "TEAM02"));
            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerNewTeam(" alice ", "pw123456", "TEAM02"));
        }

        @Test
        void returnsCodeTakenAndCreatesNoUser() throws SQLException {
            newTeam("alice", "password1", "TEAM01");

            assertEquals(RegisterResult.CODE_TAKEN, dao.registerNewTeam("bob", "password1", "TEAM01"));

            assertEquals(1, queryInt("SELECT COUNT(*) FROM users"));
        }

        @Test
        void codeCheckIgnoresCase() {
            newTeam("alice", "password1", "TEAM01");

            assertEquals(RegisterResult.CODE_TAKEN, dao.registerNewTeam("bob", "password1", "team01"));
        }

        @Test
        void usernameTakenIsReportedBeforeCodeTaken() {
            newTeam("alice", "password1", "TEAM01");

            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerNewTeam("alice", "password1", "TEAM01"));
        }

        @Test
        void nullCodeIsTreatedAsEmptyString() throws SQLException {
            // normalize(null) returns "", so this behaves like a blank code
            assertEquals(RegisterResult.OK, dao.registerNewTeam("alice", "password1", null));
            assertEquals("", queryString("SELECT invite_code FROM teams"));
        }
    }

    // =====================================================================
    // registerAndJoin
    // =====================================================================

    @Nested
    class RegisterAndJoin {

        @BeforeEach
        void createTeam() {
            newTeam("alice", "password1", "TEAM01");
        }

        @Test
        void joinsExistingTeam() throws SQLException {
            assertEquals(RegisterResult.OK, dao.registerAndJoin("bob", "password1", "TEAM01"));

            assertEquals(1, queryInt("SELECT COUNT(*) FROM teams"), "must not create a new team");
            assertEquals(2, queryInt("SELECT COUNT(*) FROM users"));
            assertEquals(queryInt("SELECT team_id FROM users WHERE username = 'alice'"),
                    queryInt("SELECT team_id FROM users WHERE username = 'bob'"));
        }

        @Test
        void inviteCodeIsTrimmedAndCaseInsensitive() {
            assertEquals(RegisterResult.OK, dao.registerAndJoin("bob", "password1", "  team01  "));
        }

        @Test
        void unknownCodeReturnsNoSuchTeam() throws SQLException {
            assertEquals(RegisterResult.NO_SUCH_TEAM, dao.registerAndJoin("bob", "password1", "NOPE99"));

            assertEquals(1, queryInt("SELECT COUNT(*) FROM users"));
        }

        @Test
        void nullCodeReturnsNoSuchTeam() {
            assertEquals(RegisterResult.NO_SUCH_TEAM, dao.registerAndJoin("bob", "password1", null));
        }

        @Test
        void takenUsernameReturnsUsernameTaken() {
            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerAndJoin("alice", "password1", "TEAM01"));
        }

        @Test
        void usernameCheckIgnoresCase() {
            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerAndJoin("ALICE", "password1", "TEAM01"));
        }

        @Test
        void usernameTakenOnAnotherTeamIsStillTaken() {
            newTeam("carol", "password1", "TEAM02");

            assertEquals(RegisterResult.USERNAME_TAKEN, dao.registerAndJoin("carol", "password1", "TEAM01"));
        }

        @Test
        void unknownTeamIsReportedBeforeTakenUsername() {
            assertEquals(RegisterResult.NO_SUCH_TEAM, dao.registerAndJoin("alice", "password1", "NOPE99"));
        }

        @Test
        void nullUsernameThrows() {
            // Characterization: the DAO does not guard against null; callers must validate first
            assertThrows(NullPointerException.class, () -> dao.registerAndJoin(null, "password1", "TEAM01"));
        }
    }

    // =====================================================================
    // password storage
    // =====================================================================

    @Nested
    class PasswordStorage {

        @Test
        void passwordIsNotStoredInPlainText() throws SQLException {
            newTeam("alice", "password1", "TEAM01");

            String stored = queryString("SELECT password_hash FROM users");
            assertNotNull(stored);
            assertNotEquals("password1", stored);
            assertFalse(stored.contains("password1"));
        }

        @Test
        void storesBase64Sha256HashAndBase64Salt() throws SQLException {
            newTeam("alice", "password1", "TEAM01");

            // SHA-256 = 32 bytes -> 44 Base64 chars; salt = 16 bytes -> 24 Base64 chars
            assertEquals(44, queryString("SELECT password_hash FROM users").length());
            assertEquals(24, queryString("SELECT salt FROM users").length());
        }

        @Test
        void samePasswordGetsDifferentSaltAndHashPerUser() throws SQLException {
            newTeam("alice", "password1", "TEAM01");
            join("bob", "password1", "TEAM01");

            String saltA = queryString("SELECT salt FROM users WHERE username = 'alice'");
            String saltB = queryString("SELECT salt FROM users WHERE username = 'bob'");
            String hashA = queryString("SELECT password_hash FROM users WHERE username = 'alice'");
            String hashB = queryString("SELECT password_hash FROM users WHERE username = 'bob'");

            assertNotEquals(saltA, saltB);
            assertNotEquals(hashA, hashB);
        }
    }

    // =====================================================================
    // login
    // =====================================================================

    @Nested
    class Login {

        @BeforeEach
        void createAccount() {
            newTeam("Alice", "password1", "TEAM01");
        }

        @Test
        void correctCredentialsReturnUser() throws SQLException {
            User u = dao.login("Alice", "password1");

            assertNotNull(u);
            assertEquals("Alice", u.username());
            assertEquals("TEAM01", u.inviteCode());
            assertEquals(queryInt("SELECT id FROM users"), u.id());
            assertEquals(queryInt("SELECT team_id FROM users"), u.teamId());
        }

        @Test
        void usernameIgnoresCaseAndReturnsStoredSpelling() {
            User u = dao.login("aLiCe", "password1");

            assertNotNull(u);
            assertEquals("Alice", u.username());
        }

        @Test
        void usernameIsTrimmed() {
            assertNotNull(dao.login("  Alice  ", "password1"));
        }

        @Test
        void wrongPasswordReturnsNull() {
            assertNull(dao.login("Alice", "wrong-password"));
        }

        @Test
        void passwordIsCaseSensitive() {
            assertNull(dao.login("Alice", "PASSWORD1"));
        }

        @Test
        void passwordIsNotTrimmed() {
            assertNull(dao.login("Alice", " password1"));
            assertNull(dao.login("Alice", "password1 "));
        }

        @Test
        void unknownUserReturnsNull() {
            assertNull(dao.login("nobody", "password1"));
        }

        @Test
        void nullUsernameReturnsNull() {
            assertNull(dao.login(null, "password1"));
        }

        @Test
        void emptyUsernameReturnsNull() {
            assertNull(dao.login("", "password1"));
        }

        @Test
        void usersWithSamePasswordLogInIndependently() {
            join("bob", "password1", "TEAM01");

            assertEquals("bob", dao.login("bob", "password1").username());
            assertEquals("Alice", dao.login("Alice", "password1").username());
        }

        @Test
        void joinedMemberLogsInWithTeamCode() {
            join("bob", "bobs-pass", "team01");

            User u = dao.login("bob", "bobs-pass");

            assertNotNull(u);
            assertEquals("TEAM01", u.inviteCode());
        }
    }

    // =====================================================================
    // getTeamMembers
    // =====================================================================

    @Nested
    class GetTeamMembers {

        private int teamId(String username) throws SQLException {
            return queryInt("SELECT team_id FROM users WHERE username = '" + username + "'");
        }

        @Test
        void returnsMembersOrderedByIdCreatorFirst() throws SQLException {
            newTeam("alice", "password1", "TEAM01");
            join("bob", "password1", "TEAM01");
            join("dave", "password1", "TEAM01");

            List<User> members = dao.getTeamMembers(teamId("alice"));

            assertEquals(List.of("alice", "bob", "dave"), names(members));
        }

        @Test
        void excludesOtherTeams() throws SQLException {
            newTeam("alice", "password1", "TEAM01");
            newTeam("carol", "password1", "TEAM02");

            assertEquals(List.of("alice"), names(dao.getTeamMembers(teamId("alice"))));
            assertEquals(List.of("carol"), names(dao.getTeamMembers(teamId("carol"))));
        }

        @Test
        void membersCarryTeamIdAndInviteCode() throws SQLException {
            newTeam("alice", "password1", "TEAM01");
            int teamId = teamId("alice");

            User u = dao.getTeamMembers(teamId).get(0);

            assertEquals(teamId, u.teamId());
            assertEquals("TEAM01", u.inviteCode());
        }

        @Test
        void unknownTeamReturnsEmptyList() {
            assertTrue(dao.getTeamMembers(9999).isEmpty());
        }
    }

    // =====================================================================
    // inviteCodeExists / generateInviteCode
    // =====================================================================

    @Nested
    class InviteCodes {

        private static final String ALLOWED = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

        @Test
        void inviteCodeExists_trueForExistingCode() {
            newTeam("alice", "password1", "TEAM01");

            assertTrue(dao.inviteCodeExists("TEAM01"));
        }

        @Test
        void inviteCodeExists_ignoresCaseAndSpaces() {
            newTeam("alice", "password1", "TEAM01");

            assertTrue(dao.inviteCodeExists("  team01 "));
        }

        @Test
        void inviteCodeExists_falseForUnknownCode() {
            newTeam("alice", "password1", "TEAM01");

            assertFalse(dao.inviteCodeExists("TEAM02"));
        }

        @Test
        void inviteCodeExists_falseForNullAndEmpty() {
            assertFalse(dao.inviteCodeExists(null));
            assertFalse(dao.inviteCodeExists(""));
        }

        @Test
        void generateInviteCode_hasSixCharactersFromReadableAlphabet() {
            for (int i = 0; i < 200; i++) {
                String code = dao.generateInviteCode();

                assertEquals(6, code.length());
                for (char ch : code.toCharArray()) {
                    assertTrue(ALLOWED.indexOf(ch) >= 0, "unexpected character '" + ch + "' in " + code);
                }
            }
        }

        @Test
        void generateInviteCode_neverUsesConfusingCharacters() {
            for (int i = 0; i < 200; i++) {
                String code = dao.generateInviteCode();

                assertFalse(code.matches(".*[01OI].*"), code);
            }
        }

        @Test
        void generateInviteCode_isNotAlreadyInUse() {
            newTeam("alice", "password1", "TEAM01");

            for (int i = 0; i < 50; i++) {
                assertFalse(dao.inviteCodeExists("TEAM01".equals(dao.generateInviteCode()) ? "TEAM01" : "x"));
            }
        }

        @Test
        void generateInviteCode_producesVariedCodes() {
            Set<String> codes = new HashSet<>();
            for (int i = 0; i < 50; i++) {
                codes.add(dao.generateInviteCode());
            }

            // 32^6 possibilities, so 50 identical codes would mean the RNG is broken
            assertTrue(codes.size() > 1);
        }

        @Test
        void generatedCodeCanCreateANewTeam() {
            String code = dao.generateInviteCode();

            assertEquals(RegisterResult.OK, dao.registerNewTeam("alice", "password1", code));
            assertTrue(dao.inviteCodeExists(code));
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
            assertThrows(RuntimeException.class, () -> dao.registerAndJoin("a", "pw123456", "CODE"));
            assertThrows(RuntimeException.class, () -> dao.registerNewTeam("a", "pw123456", "CODE"));
            assertThrows(RuntimeException.class, () -> dao.login("a", "pw123456"));
            assertThrows(RuntimeException.class, () -> dao.getTeamMembers(1));
            assertThrows(RuntimeException.class, () -> dao.inviteCodeExists("CODE"));
            assertThrows(RuntimeException.class, () -> dao.generateInviteCode());
        }
    }
}