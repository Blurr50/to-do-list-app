package database;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import model.User;

/**
 * Data access object for accounts and teams: registers users, checks logins,
 * lists team members and manages invite codes.
 * <p>
 * Every user belongs to exactly one team, and a team is identified by its
 * invite code. The first user registered on a team (the one with the lowest
 * id) is treated as the team's creator.
 * <p>
 * Passwords are never stored. Each account keeps a random salt and a
 * Base64-encoded SHA-256 hash of the salt followed by the password. Usernames
 * are compared without regard to upper/lower case and are stored with
 * surrounding spaces removed. Invite codes are trimmed and converted to upper
 * case before they are compared or stored.
 * <p>
 * Expected outcomes, such as a taken username, are reported through
 * {@link RegisterResult} or a {@code null}/{@code false} return value.
 * Database failures are wrapped in an unchecked {@link RuntimeException}.
 * Each method opens and closes its own connection through
 * {@link DatabaseManager#getConnection()}.
 *
 * @see DatabaseManager
 * @see model.User
 */
public class UserDAO {

    /**
     * The possible outcomes of creating an account.
     */
    public enum RegisterResult {
        /** The account was created. */
        OK,
        /** The username is already used by another account (ignoring case). */
        USERNAME_TAKEN,
        /** No team uses the invite code that was given. */
        NO_SUCH_TEAM,
        /** A new team was requested, but its invite code is already in use. */
        CODE_TAKEN
    }

    /** Letters and digits that are easy to read out loud (no 0/O or 1/I). */
    // letters and digits that are easy to read out loud (no 0/O or 1/I)
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    /** Source of randomness for salts and invite codes. */
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Creates an account on an EXISTING team (the invite code must belong to a
     * team).
     * <p>
     * The invite code is trimmed and converted to upper case before it is
     * looked up. The team is checked first, so an unknown code is reported
     * even if the username is also taken.
     *
     * @param username   the new username (trimmed before it is stored); must
     *                   not be {@code null}
     * @param password   the new password; must not be {@code null}
     * @param inviteCode the invite code of the team to join; {@code null} is
     *                   treated as an empty code
     * @return {@link RegisterResult#OK} if the account was created,
     *         {@link RegisterResult#NO_SUCH_TEAM} if no team uses the code, or
     *         {@link RegisterResult#USERNAME_TAKEN} if the username is already
     *         used
     * @throws NullPointerException if {@code username} or {@code password} is
     *                              {@code null}
     * @throws RuntimeException     if the database operation fails
     */
    public RegisterResult registerAndJoin(String username, String password, String inviteCode) {
        String code = normalize(inviteCode);
        try (Connection c = DatabaseManager.getConnection()) {
            Integer teamId = findTeam(c, code);
            if (teamId == null) return RegisterResult.NO_SUCH_TEAM;
            return insertUser(c, username, password, teamId) ? RegisterResult.OK : RegisterResult.USERNAME_TAKEN;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Creates a brand-new team with this invite code, plus the account of its
     * first member.
     * <p>
     * The team and the account are created in one transaction, so either both
     * exist afterwards or neither does. The username is checked before the
     * invite code, so a taken username is reported even if the code is also
     * taken.
     * <p>
     * No check is made that the code is non-empty, so a {@code null} or blank
     * code creates a team whose code is the empty string.
     *
     * @param username   the new username (trimmed before it is stored); must
     *                   not be {@code null}
     * @param password   the new password; must not be {@code null}
     * @param inviteCode the invite code for the new team (trimmed and converted
     *                   to upper case); {@code null} is treated as an empty code
     * @return {@link RegisterResult#OK} if the team and account were created,
     *         {@link RegisterResult#USERNAME_TAKEN} if the username is already
     *         used, or {@link RegisterResult#CODE_TAKEN} if another team
     *         already uses the code
     * @throws NullPointerException if {@code username} or {@code password} is
     *                              {@code null}
     * @throws RuntimeException     if the database operation fails; the
     *                              transaction is rolled back first
     * @see #generateInviteCode()
     */
    public RegisterResult registerNewTeam(String username, String password, String inviteCode) {
        String code = normalize(inviteCode);
        try (Connection c = DatabaseManager.getConnection()) {
            c.setAutoCommit(false);
            try {
                if (usernameTaken(c, username)) return RegisterResult.USERNAME_TAKEN;
                if (findTeam(c, code) != null) return RegisterResult.CODE_TAKEN;
                int teamId;
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO teams(invite_code) VALUES(?)", Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, code);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) { keys.next(); teamId = keys.getInt(1); }
                }
                if (!insertUser(c, username, password, teamId)) {
                    c.rollback();
                    return RegisterResult.USERNAME_TAKEN;
                }
                c.commit();
                return RegisterResult.OK;
            } catch (SQLException e) {
                c.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Returns the logged-in User, or null if the credentials are wrong.
     * Usernames ignore upper/lower case.
     * <p>
     * The username is trimmed before the lookup; the password is used exactly
     * as given and is case-sensitive. The returned user carries the username as
     * it was stored at registration, which may differ in case from what was
     * typed.
     *
     * @param username the username to look up; {@code null} is treated as empty
     * @param password the password to check; must not be {@code null}
     * @return the matching user including their team's invite code, or
     *         {@code null} if the username is unknown or the password is wrong
     * @throws RuntimeException if the database operation fails
     */
    public User login(String username, String password) {
        String sql = """
            SELECT u.id, u.username, u.password_hash, u.salt, u.team_id, t.invite_code
            FROM users u JOIN teams t ON t.id = u.team_id WHERE u.username = ? COLLATE NOCASE""";
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, username == null ? "" : username.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getString("password_hash").equals(hash(password, rs.getString("salt")))) {
                    return new User(rs.getInt("id"), rs.getString("username"), rs.getInt("team_id"),
                            rs.getString("invite_code"));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return null;
    }

    /**
     * Everyone on the team (including the caller). The first member (lowest
     * id) is the team creator.
     *
     * @param teamId id of the team
     * @return the team's members ordered by id, so the creator comes first;
     *         empty if the team has no members or does not exist
     * @throws RuntimeException if the query fails
     */
    public List<User> getTeamMembers(int teamId) {
        String sql = """
            SELECT u.id, u.username, u.team_id, t.invite_code
            FROM users u JOIN teams t ON t.id = u.team_id
            WHERE u.team_id = ? ORDER BY u.id""";
        List<User> members = new ArrayList<>();
        try (Connection c = DatabaseManager.getConnection();
             PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, teamId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    members.add(new User(rs.getInt("id"), rs.getString("username"),
                            rs.getInt("team_id"), rs.getString("invite_code")));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
        return members;
    }

    /**
     * Tells whether a team already uses an invite code. The code is trimmed
     * and converted to upper case before the check.
     *
     * @param code the invite code to look for; {@code null} is treated as an
     *             empty code
     * @return {@code true} if a team uses the code
     * @throws RuntimeException if the query fails
     */
    public boolean inviteCodeExists(String code) {
        try (Connection c = DatabaseManager.getConnection()) {
            return findTeam(c, normalize(code)) != null;
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * A new random 6-character invite code that no team uses yet.
     * <p>
     * The characters come from an alphabet of upper-case letters and digits
     * without the easily confused {@code 0}, {@code O}, {@code 1} and
     * {@code I}. Codes are drawn until one is found that is not in use. The
     * code is not reserved, so another registration could still take it before
     * it is used; {@link #registerNewTeam} reports that as
     * {@link RegisterResult#CODE_TAKEN}.
     *
     * @return an unused invite code, for example {@code "K7M4QX"}
     * @throws RuntimeException if the database check fails
     */
    public String generateInviteCode() {
        while (true) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            if (!inviteCodeExists(sb.toString())) return sb.toString();
        }
    }

    /**
     * Puts an invite code into its stored form: trimmed and in upper case.
     *
     * @param code the code as typed, or {@code null}
     * @return the normalized code, or an empty string if {@code code} is
     *         {@code null}
     */
    private static String normalize(String code) {
        return code == null ? "" : code.trim().toUpperCase();
    }

    /**
     * Looks up the team that uses an invite code.
     *
     * @param c    an open connection
     * @param code the invite code, already normalized
     * @return the team's id, or {@code null} if no team uses the code
     * @throws SQLException if the query fails
     */
    private Integer findTeam(Connection c, String code) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM teams WHERE invite_code = ?")) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : null; }
        }
    }

    /**
     * Checks whether a username is already used, ignoring upper/lower case and
     * surrounding spaces.
     *
     * @param c        an open connection
     * @param username the username to check; must not be {@code null}
     * @return {@code true} if an account already has that username
     * @throws SQLException if the query fails
     */
    private boolean usernameTaken(Connection c, String username) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM users WHERE username = ? COLLATE NOCASE")) {
            ps.setString(1, username.trim());
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    /**
     * Adds an account to a team with a fresh salt and a hashed password.
     * <p>
     * A username that is already taken is reported by the return value; this
     * covers both the up-front check and a uniqueness violation raised by the
     * database if another registration wins a race.
     *
     * @param c        an open connection
     * @param username the username (trimmed before it is stored)
     * @param password the plain-text password; only its hash is stored
     * @param teamId   id of the team the account joins
     * @return {@code true} if the account was added, {@code false} if the
     *         username is already taken
     * @throws SQLException if the insert fails for any other reason
     */
    private boolean insertUser(Connection c, String username, String password, int teamId) throws SQLException {
        if (usernameTaken(c, username)) return false;
        String salt = newSalt();
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO users(username, password_hash, salt, team_id) VALUES(?,?,?,?)")) {
            ps.setString(1, username.trim());
            ps.setString(2, hash(password, salt));
            ps.setString(3, salt);
            ps.setInt(4, teamId);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) return false;
            throw e;
        }
    }

    /**
     * Creates a random salt for a new account.
     *
     * @return 16 random bytes encoded as Base64 text (24 characters)
     */
    private static String newSalt() {
        byte[] b = new byte[16];
        RANDOM.nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    /**
     * Hashes a password together with its salt.
     * <p>
     * The result is the SHA-256 digest of the salt followed by the password,
     * encoded as Base64 text (44 characters).
     *
     * @param password the plain-text password
     * @param salt     the account's salt, as produced by {@link #newSalt()}
     * @return the Base64-encoded hash
     * @throws RuntimeException if SHA-256 is unavailable (not expected on a
     *                          standard Java runtime)
     */
    private static String hash(String password, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            md.update(salt.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(md.digest(password.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}