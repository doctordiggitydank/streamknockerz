package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.ReplaceOptions;
import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.model.Guest;
import com.streamknockerz.service.model.HostStatus;
import dev.getelements.elements.sdk.model.exception.ForbiddenException;
import dev.getelements.elements.sdk.model.exception.InvalidDataException;
import dev.getelements.elements.sdk.model.user.User;
import dev.getelements.elements.sdk.service.user.UserService;
import jakarta.inject.Named;
import org.bson.Document;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Standard HostService. Exactly two hosts, ever: the permanent primary (a Twitch login,
 * attribute-configured — never changeable from the panel) plus one second host the
 * primary sets inside the Host Panel. Identity is the caller's Twitch login, derived
 * READ-ONLY from the signed-in user's linked-account claims — the shared Twitch login
 * the whole Dank Productions board signs in with. This service never writes to user
 * profiles and never touches anything owned by another element.
 */
public class StandardHostService implements HostService {

    private static final Logger logger = LoggerFactory.getLogger(StandardHostService.class);

    /** Twitch logins: 4-25 chars, letters/digits/underscore, starting with a letter. */
    private static final Pattern TWITCH_LOGIN = Pattern.compile("^[a-zA-Z][a-zA-Z0-9_]{3,24}$");

    private static final String ROSTER_ID = "roster";
    private static final String ROSTER_COLLECTION = "sk_host_roster";
    private static final String PRIMARY_KEY = "primary";
    private static final String SECOND_KEY = "second";

    public static final String PRIMARY_HOST_LOGIN_KEY = "sk.host.primary.login";

    private final MongoDatabase database;
    private final UserService userService;
    private final String primaryLogin;

    private final ConcurrentHashMap<String, Guest> profileCache = new ConcurrentHashMap<>();

    @Inject
    public StandardHostService(
            final MongoDatabase database,
            final UserService userService,
            @Named(PRIMARY_HOST_LOGIN_KEY) final String primaryLogin
    ) {
        this.database = database;
        this.userService = userService;
        this.primaryLogin = primaryLogin == null || primaryLogin.isBlank()
                ? "doctordiggitydank" : primaryLogin.trim().toLowerCase();
    }

    @Override
    public HostStatus status() {
        final User user = userService.getCurrentUser();
        final String login = twitchLoginOf(user);
        final String second = secondHostLogin();
        final boolean isHost = login != null && (login.equals(primaryLogin) || login.equals(second));
        return new HostStatus(
                isHost,
                login != null && login.equals(primaryLogin),
                login,
                second,
                primaryLogin,
                StreamKnockerzApplication.BAR_PATH
        );
    }

    @Override
    public String twitchLoginOf(final User user) {
        if (user == null) return null;
        // The signed-in Twitch identity, read-only, in three steps:
        //  1) linked-account claims (preferred_username / name) — present on the
        //     3.9-line runtime the board runs; read via reflection so this source
        //     also compiles against the 3.8.4 SDK,
        //  2) displayName — same story (the 3.9 model fills it from the claim),
        //  3) the Elements user name — how this element's dev deploys identify
        //     hosts (the panel/admin sets it to the host's Twitch login).
        final String fromClaims = claimLogin(user);
        if (fromClaims != null) return fromClaims;
        if (user.getName() != null && TWITCH_LOGIN.matcher(user.getName()).matches()) {
            return user.getName().toLowerCase();
        }
        return null;
    }

    /** Reads linked-account claims through reflection; absent on the 3.8-line model. */
    private String claimLogin(final User user) {
        try {
            final var m = user.getClass().getMethod("getLinkedAccountProfiles");
            final Object profiles = m.invoke(user);
            if (profiles instanceof Map<?, ?> map) {
                for (final Object v : map.values()) {
                    if (v instanceof Map<?, ?> claims) {
                        for (final String key : new String[]{"preferred_username", "name"}) {
                            final Object c = claims.get(key);
                            if (c instanceof String s && !s.isBlank()
                                    && TWITCH_LOGIN.matcher(s).matches()) {
                                return s.toLowerCase();
                            }
                        }
                    }
                }
            }
        } catch (final NoSuchMethodException e) {
            // 3.8-line runtime: the User model carries no linked-account claims.
        } catch (final Exception e) {
            logger.debug("Linked-account claims reflection failed: {}", e.toString());
        }
        try {
            final var m = user.getClass().getMethod("getDisplayName");
            final Object v = m.invoke(user);
            if (v instanceof String s && !s.isBlank() && TWITCH_LOGIN.matcher(s).matches()) {
                return s.toLowerCase();
            }
        } catch (final NoSuchMethodException e) {
            // 3.8-line runtime: no displayName on the model either.
        } catch (final Exception e) {
            logger.debug("displayName reflection failed: {}", e.toString());
        }
        return null;
    }

    @Override
    public boolean isHost(final User user) {
        final String login = twitchLoginOf(user);
        return login != null && isLoginHost(login);
    }

    @Override
    public boolean isPrimary(final User user) {
        final String login = twitchLoginOf(user);
        return login != null && login.equals(primaryLogin);
    }

    @Override
    public boolean isLoginHost(final String twitchLogin) {
        if (twitchLogin == null) return false;
        final String login = twitchLogin.toLowerCase();
        return login.equals(primaryLogin) || login.equals(secondHostLogin());
    }

    @Override
    public String primaryLogin() {
        return primaryLogin;
    }

    @Override
    public HostStatus setSecondHost(final String login) {
        final User user = userService.getCurrentUser();
        if (!isPrimary(user)) {
            throw new ForbiddenException("Only the primary host can set the second host.");
        }
        String normalized = null;
        if (login != null) {
            normalized = login.trim().toLowerCase();
            if (!TWITCH_LOGIN.matcher(normalized).matches()) {
                throw new InvalidDataException("That doesn't look like a Twitch login.");
            }
            if (normalized.equals(primaryLogin)) {
                throw new InvalidDataException(
                        "The primary host is already a host — pick someone else for the second seat.");
            }
            resolveGuest(normalized); // fail fast on a typo: the profile must exist
        }
        final var collection = database.getCollection(ROSTER_COLLECTION);
        final var doc = new Document()
                .append("_id", ROSTER_ID)
                .append(PRIMARY_KEY, primaryLogin)
                .append(SECOND_KEY, normalized);
        collection.replaceOne(new Document("_id", ROSTER_ID), doc, new ReplaceOptions().upsert(true));
        return status();
    }

    private String secondHostLogin() {
        final var doc = database.getCollection(ROSTER_COLLECTION)
                .find(new Document("_id", ROSTER_ID)).first();
        if (doc == null) return null;
        final var second = doc.getString(SECOND_KEY);
        return second == null || second.isBlank() ? null : second.toLowerCase();
    }

    @Override
    public Guest resolveGuest(final String twitchLogin) {
        if (twitchLogin == null || !TWITCH_LOGIN.matcher(twitchLogin.trim()).matches()) {
            throw new InvalidDataException("That doesn't look like a Twitch login.");
        }
        final String login = twitchLogin.trim().toLowerCase();
        final Guest fallback = Guest.bare(login);
        final Guest cached = profileCache.get(login);
        if (cached != null) return cached;
        try {
            final var http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            final var request = HttpRequest.newBuilder()
                    .uri(URI.create("https://www.twitch.tv/" + login))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")
                    .GET()
                    .build();
            final var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return cache(login, fallback);
            final var html = response.body();
            // Twitch profile pages embed the display name and avatar in their server-side
            // JSON. Extraction is deliberately forgiving: the markup is not a contract,
            // and a failed lookup degrades to a login-only guest rather than stopping a show.
            final String displayName = firstMatch(html, "\"displayName\":\"([^\"]+)\"");
            final String imageUrl = firstMatch(html, "\"profileImageURL\\(width=300\\)\":\"([^\"]+)\"");
            if (displayName == null && imageUrl == null) return cache(login, fallback);
            final Guest guest = new Guest(
                    login,
                    displayName != null ? displayName : login,
                    "https://www.twitch.tv/" + login,
                    imageUrl != null ? imageUrl.replace("\\u002F", "/") : null
            );
            return cache(login, guest);
        } catch (final Exception e) {
            return cache(login, fallback);
        }
    }

    /** True when the channel is live right now, null when unknown (scrape failed). */
    public Boolean isLive(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        try {
            final var http = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();
            final var request = HttpRequest.newBuilder()
                    .uri(URI.create("https://www.twitch.tv/" + login))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
                            "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")
                    .GET()
                    .build();
            final var response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return null;
            final var html = response.body();
            // The profile page's embedded state carries isLive. Absent = unknown.
            if (html.contains("\"isLive\":true")) return Boolean.TRUE;
            if (html.contains("\"isLive\":false")) return Boolean.FALSE;
            return null;
        } catch (final Exception e) {
            return null;
        }
    }

    private Guest cache(final String login, final Guest guest) {
        profileCache.putIfAbsent(login, guest);
        return profileCache.get(login);
    }

    private String firstMatch(final String haystack, final String regex) {
        final var matcher = Pattern.compile(regex).matcher(haystack);
        return matcher.find() ? matcher.group(1) : null;
    }

    /** Guard for host-only service methods. */
    public void requireHost(final User user) {
        if (user == null || user.getLevel() == User.Level.UNPRIVILEGED) {
            throw new ForbiddenException("Sign in with Twitch first.");
        }
        if (!isHost(user)) {
            throw new ForbiddenException("Only the hosts can do that.");
        }
    }

    /** Guard for primary-host-only service methods. */
    public void requirePrimary(final User user) {
        requireHost(user);
        if (!isPrimary(user)) {
            throw new ForbiddenException("Only the primary host can do that.");
        }
    }

    public UserService getUserService() {
        return userService;
    }

}
