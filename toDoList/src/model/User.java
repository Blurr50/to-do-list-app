package model;

/**
 * An account in the To-Dodo List app, as held in memory after it has been
 * loaded from the database.
 * <p>
 * Only the data the screens need is included. The password hash and salt stay
 * in the database and are never part of a {@code User}.
 * <p>
 * Because this is a record, it has the usual generated accessors
 * ({@code id()}, {@code username()}, {@code teamId()}, {@code inviteCode()}),
 * and two users are equal when all four values match.
 *
 * @param id         the account's unique id in the {@code users} table
 * @param username   the username as stored at registration (it keeps the
 *                   capitalisation that was typed, although logins ignore case)
 * @param teamId     the id of the team the user belongs to
 * @param inviteCode the invite code of that team, which other people can use to
 *                   join it
 *
 * @see database.UserDAO
 */
public record User(int id, String username, int teamId, String inviteCode) {}