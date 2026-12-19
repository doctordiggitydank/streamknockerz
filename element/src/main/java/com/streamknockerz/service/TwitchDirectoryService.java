package com.streamknockerz.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads Twitch's public channel data: display name, avatar, banner, and the
 * live-now flag — via Twitch's PUBLIC GraphQL endpoint (gql.twitch.tv/gql) using
 * the web client's own public client-id. That id is not a credential: Twitch
 * ships it in every page load, and the call is the same unauthenticated one the
 * site itself makes. No Helix application token, no OAuth secret, nothing an
 * element has no business holding.
 *
 * (The previous generation of this service scraped the logged-out profile page's
 * embedded JSON — Twitch stopped embedding that data in the shell, so the scrape
 * went dark; GQL is the replacement, verified live 2026-12-19.)
 *
 * Every extraction is forgiving and every failure degrades (null display name,
 * unknown live flag, no banner) rather than throwing. A Twitch outage must never
 * stop a show from starting. Lookups run only on host actions and the Friends
 * spotlight (which resolves at most one new channel per cycle, then caches) —
 * never on a visitor's hot path. Successful results are cached in
 * sk_twitch_cache for the life of the process; the live flag is never cached.
 */
public class TwitchDirectoryService {

    private static final Logger logger = LoggerFactory.getLogger(TwitchDirectoryService.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    /**
     * Twitch's web client identifier — public, shipped in every twitch.tv page
     * load. Not an OAuth credential; grants no access a browser doesn't have.
     */
    private static final String GQL_CLIENT_ID = "kimne78kx3ncx6brgo4mv6wki5h1ko";
    private static final String GQL_ENDPOINT = "https://gql.twitch.tv/gql";
    private static final String GQL_USER_QUERY =
            "{user(login:\"%s\"){displayName login profileImageURL(width:300) bannerImageURL stream{id}}}";

    private static final String USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/126.0 Safari/537.36";

    /** One retry, not a backoff schedule: a save is a handful of lookups and must stay quick. */
    private static final int ATTEMPTS = 2;
    private static final long RETRY_DELAY_MILLIS = 600L;

    public record TwitchProfile(String displayName, String twitchUrl, String imageUrl) {}

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final ObjectMapper mapper = new ObjectMapper();

    private final MongoDatabase database;

    @Inject
    public TwitchDirectoryService(final MongoDatabase database) {
        this.database = database;
    }

    /**
     * Resolves the profile (display name + avatar). Cached in-process storage so
     * repeated starts of the same guest don't refetch. Returns null when Twitch
     * can't be reached or the channel doesn't exist — callers fall back to
     * login-only guests.
     */
    public TwitchProfile profile(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        final String cacheKey = "profile:" + login;
        final var cached = cacheGet(cacheKey);
        if (cached != null) {
            return new TwitchProfile(
                    cached.getString("displayName"),
                    "https://www.twitch.tv/" + login,
                    cached.getString("imageUrl")
            );
        }
        final JsonNode user = gqlUser(login);
        if (user == null) return null;
        final String displayName = textOrNull(user, "displayName");
        final String imageUrl = textOrNull(user, "profileImageURL");
        if (displayName == null && imageUrl == null) return null;
        final var profile = new TwitchProfile(
                displayName != null ? displayName : login,
                "https://www.twitch.tv/" + login,
                imageUrl
        );
        cachePut(cacheKey, doc -> doc
                .append("displayName", profile.displayName())
                .append("imageUrl", profile.imageUrl()));
        return profile;
    }

    /**
     * The channel's banner image URL, best-effort (the Friends spotlight's tile
     * background). Cached like profiles — banners change rarely. Returns null
     * when unknown; the tile falls back to its gradient background.
     */
    public String bannerOf(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        final String cacheKey = "banner:" + login;
        final var cached = cacheGet(cacheKey);
        if (cached != null) return cached.getString("bannerUrl");
        final JsonNode user = gqlUser(login);
        if (user == null) return null;
        final String banner = textOrNull(user, "bannerImageURL");
        if (banner == null) return null;
        cachePut(cacheKey, doc -> doc.append("bannerUrl", banner));
        return banner;
    }

    /**
     * True when the channel is live right now, false when it isn't, null when
     * unknown (Twitch unreachable or the shape changed). Never cached — it is a
     * now-answer.
     */
    public Boolean isLive(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        final JsonNode user = gqlUser(login);
        if (user == null) return null;
        // stream is null when offline, an object when live.
        return user.has("stream") && !user.get("stream").isNull()
                ? Boolean.TRUE : Boolean.FALSE;
    }

    /** One GQL call resolving the channel fields the element needs. Never throws. */
    private JsonNode gqlUser(final String login) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            try {
                // The body is a JSON document: {"query": "{user(login:...){...}}"}
                final var body = mapper.createObjectNode()
                        .put("query", String.format(GQL_USER_QUERY, login));
                final var request = HttpRequest.newBuilder()
                        .uri(URI.create(GQL_ENDPOINT))
                        .timeout(REQUEST_TIMEOUT)
                        .header("Client-ID", GQL_CLIENT_ID)
                        .header("User-Agent", USER_AGENT)
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                        .build();
                final var response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() != 200) continue;
                final JsonNode root = mapper.readTree(response.body());
                final JsonNode user = root.path("data").path("user");
                if (!user.isMissingNode() && !user.isNull()) return user;
                return null; // no such channel (GQL answers data.user = null)
            } catch (final Exception e) {
                logger.debug("Twitch GQL lookup failed for {}: {}", login, e.toString());
            }
            sleep();
        }
        return null;
    }

    private org.bson.Document cacheGet(final String cacheKey) {
        try {
            return database.getCollection("sk_twitch_cache")
                    .find(new org.bson.Document("_id", cacheKey)).first();
        } catch (final Exception e) {
            logger.debug("Twitch cache read failed ({}): {}", cacheKey, e.toString());
            return null;
        }
    }

    private void cachePut(final String cacheKey, final java.util.function.Consumer<org.bson.Document> fill) {
        try {
            final var doc = new org.bson.Document("_id", cacheKey);
            fill.accept(doc);
            database.getCollection("sk_twitch_cache").insertOne(doc);
        } catch (final Exception e) {
            logger.debug("Twitch cache write failed ({}): {}", cacheKey, e.toString());
        }
    }

    private String textOrNull(final JsonNode node, final String field) {
        final var value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private void sleep() {
        try {
            Thread.sleep(RETRY_DELAY_MILLIS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

}
