package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import dev.getelements.elements.sdk.model.user.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Reads Twitch's public profile pages: display name, avatar URL, and the live-now
 * flag. The pattern Fake the Music proved out on this board — Twitch's Helix API
 * would want an application client-id/secret, which an element has no business
 * holding; the public profile page carries everything needed and nothing secret.
 *
 * The cost is fragility: the page's markup is not a contract, so every extraction is
 * forgiving and every failure degrades (null display name, unknown live flag) rather
 * than throwing. A Twitch outage must never stop a show from starting.
 *
 * Lookups run only on host actions (game start, candidate refresh) — never while
 * rendering the public bar — so a visitor's page load never waits on Twitch.
 * Successful profiles are cached for the life of the process.
 *
 * NOTE: this service is entirely StreamKnockerz's own — it shares the approach with
 * fake-the-music's scraper but no code, no state, and no keys.
 */
public class TwitchDirectoryService {

    private static final Logger logger = LoggerFactory.getLogger(TwitchDirectoryService.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);

    /** A generous cap on an avatar download; Twitch serves these in a few kilobytes. */
    private static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;

    /** One retry, not a backoff schedule: a save is a handful of lookups and must stay quick. */
    private static final int ATTEMPTS = 2;
    private static final long RETRY_DELAY_MILLIS = 600L;

    public record TwitchProfile(String displayName, String twitchUrl, String imageUrl) {}

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(CONNECT_TIMEOUT)
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final MongoDatabase database;

    @Inject
    public TwitchDirectoryService(final MongoDatabase database) {
        this.database = database;
    }

    /**
     * Resolves the profile (display name + avatar). Cached in-process so repeated
     * starts of the same guest don't refetch. Returns null when Twitch can't be
     * reached or the channel doesn't exist — callers fall back to login-only guests.
     */
    public TwitchProfile profile(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        final String cacheKey = "profile:" + login;
        final var cached = database.getCollection("sk_twitch_cache")
                .find(new org.bson.Document("_id", cacheKey)).first();
        if (cached != null) {
            return new TwitchProfile(
                    cached.getString("displayName"),
                    "https://www.twitch.tv/" + login,
                    cached.getString("imageUrl")
            );
        }
        final String html = fetchProfilePage(login);
        if (html == null) return null;
        final String displayName = firstMatch(html, "\"displayName\":\"([^\"]+)\"");
        final String imageUrl = firstMatch(html, "\"profileImageURL\\(width=300\\)\":\"([^\"]+)\"");
        if (displayName == null && imageUrl == null) return null;
        final var profile = new TwitchProfile(
                displayName != null ? displayName : login,
                "https://www.twitch.tv/" + login,
                imageUrl != null ? imageUrl.replace("\\u002F", "/") : null
        );
        try {
            database.getCollection("sk_twitch_cache").insertOne(new org.bson.Document()
                    .append("_id", cacheKey)
                    .append("displayName", profile.displayName())
                    .append("imageUrl", profile.imageUrl()));
        } catch (final Exception e) {
            logger.debug("Twitch profile cache write failed for {}: {}", login, e.toString());
        }
        return profile;
    }

    /**
     * The channel's banner image URL, best-effort: scraped from the profile page's
     * embedded channel data ("bannerImageURL"), cached in-process storage like the
     * profile (banners change rarely). Returns null when unknown — the Friends
     * tile then falls back to its gradient background.
     */
    public String bannerOf(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        final String cacheKey = "banner:" + login;
        final var cached = database.getCollection("sk_twitch_cache")
                .find(new org.bson.Document("_id", cacheKey)).first();
        if (cached != null) return cached.getString("bannerUrl");
        final String html = fetchProfilePage(login);
        if (html == null) return null;
        final String banner = firstMatch(html, "\"bannerImageURL\":\"([^\"]+)\"");
        if (banner == null) return null;
        final String url = banner.replace("\\u002F", "/");
        try {
            database.getCollection("sk_twitch_cache").insertOne(new org.bson.Document()
                    .append("_id", cacheKey)
                    .append("bannerUrl", url));
        } catch (final Exception e) {
            logger.debug("Twitch banner cache write failed for {}: {}", login, e.toString());
        }
        return url;
    }

    /**
     * True when the channel is live right now, false when it isn't, null when
     * unknown (scrape failed or the page's shape changed). Always best-effort.
     */
    public Boolean isLive(final String twitchLogin) {
        if (twitchLogin == null) return null;
        final String login = twitchLogin.trim().toLowerCase();
        final String html = fetchProfilePage(login);
        if (html == null) return null;
        if (html.contains("\"isLive\":true")) return Boolean.TRUE;
        if (html.contains("\"isLive\":false")) return Boolean.FALSE;
        return null;
    }

    /** Downloads an avatar image (bounded), or null. Used to hotlink-free the bar. */
    public byte[] downloadImage(final String url) {
        if (url == null) return null;
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            try {
                final var request = HttpRequest.newBuilder()
                        .uri(URI.create(url))
                        .timeout(REQUEST_TIMEOUT)
                        .header("User-Agent", USER_AGENT)
                        .GET()
                        .build();
                final var response = http.send(request, HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() == 200 && response.body().length <= MAX_IMAGE_BYTES) {
                    return response.body();
                }
            } catch (final Exception e) {
                logger.debug("Avatar download failed ({}): {}", url, e.toString());
            }
            sleep();
        }
        return null;
    }

    private String fetchProfilePage(final String login) {
        for (int attempt = 0; attempt < ATTEMPTS; attempt++) {
            try {
                final var request = HttpRequest.newBuilder()
                        .uri(URI.create("https://www.twitch.tv/" + login))
                        .timeout(REQUEST_TIMEOUT)
                        .header("User-Agent", USER_AGENT)
                        .GET()
                        .build();
                final var response = http.send(request, HttpResponse.BodyHandlers.ofString());
                if (response.statusCode() == 200) return response.body();
                if (response.statusCode() == 404) return null; // no such channel
            } catch (final Exception e) {
                logger.debug("Twitch profile fetch failed for {}: {}", login, e.toString());
            }
            sleep();
        }
        return null;
    }

    private void sleep() {
        try {
            Thread.sleep(RETRY_DELAY_MILLIS);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String firstMatch(final String haystack, final String regex) {
        final var matcher = Pattern.compile(regex).matcher(haystack);
        return matcher.find() ? matcher.group(1) : null;
    }

    private static final String USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
                    "Chrome/126.0 Safari/537.36";

}
