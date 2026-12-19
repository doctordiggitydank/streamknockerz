package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.streamknockerz.service.model.EpisodeSummary;
import com.streamknockerz.service.model.Guest;
import com.streamknockerz.service.model.LeaderboardEntry;
import org.bson.Document;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standard StatsService — read-only queries over sk_episodes. Wiped games never
 * appear here, because as if the call never happened.
 */
public class StandardStatsService implements StatsService {

    private final MongoDatabase database;
    private final QuestionService questionService;
    private final TwitchDirectoryService twitchDirectory;

    /**
     * The previous Friends pick — consecutive spotlight slots never repeat a
     * streamer. CLASS-level on purpose: the services are instantiated per request
     * (unscoped bindings), so an instance field would reset every call.
     */
    private static volatile String lastFriendLogin;

    @Inject
    public StandardStatsService(
            final MongoDatabase database,
            final QuestionService questionService,
            final TwitchDirectoryService twitchDirectory) {
        this.database = database;
        this.questionService = questionService;
        this.twitchDirectory = twitchDirectory;
    }

    @Override
    public List<LeaderboardEntry> leaderboard(final Integer season) {
        final int seasonNumber = season == null ? questionService.currentSeason() : season;
        final List<LeaderboardEntry> rows = new ArrayList<>();
        for (final var doc : database.getCollection(StandardGameStateService.EPISODES_COLLECTION)
                .find(Filters.eq("season", seasonNumber))) {
            final var guest = doc.get("guest", Document.class);
            rows.add(new LeaderboardEntry(
                    doc.getInteger("episodeNumber", 0),
                    doc.getInteger("season", seasonNumber),
                    guest == null ? "?" : guest.getString("twitchLogin"),
                    guest == null ? "?" : guest.getString("displayName"),
                    guest == null ? null : guest.getString("imageUrl"),
                    doc.getInteger("totalScore", 0),
                    doc.getDate("date") == null ? 0L : doc.getDate("date").getTime()
            ));
        }
        rows.sort((a, b) -> Integer.compare(b.totalScore(), a.totalScore()));
        return rows;
    }

    @Override
    public List<EpisodeSummary> episodes() {
        final List<EpisodeSummary> result = new ArrayList<>();
        for (final var doc : database.getCollection(StandardGameStateService.EPISODES_COLLECTION)
                .find().sort(new Document("date", -1))) {
            final var guestDoc = doc.get("guest", Document.class);
            final var perRoundDoc = doc.get("perRound", Document.class);
            final Map<String, EpisodeSummary.RoundStats> perRound = new LinkedHashMap<>();
            if (perRoundDoc != null) {
                for (final var entry : perRoundDoc.entrySet()) {
                    final var r = (Document) entry.getValue();
                    perRound.put(entry.getKey(), new EpisodeSummary.RoundStats(
                            r.getInteger("asked", 0), r.getInteger("points", 0)));
                }
            }
            result.add(new EpisodeSummary(
                    doc.getInteger("episodeNumber", 0),
                    doc.getInteger("season", 0),
                    doc.getDate("date") == null ? 0L : doc.getDate("date").getTime(),
                    new Guest(
                            guestDoc == null ? "?" : guestDoc.getString("twitchLogin"),
                            guestDoc == null ? "?" : guestDoc.getString("displayName"),
                            guestDoc == null ? null : guestDoc.getString("twitchUrl"),
                            guestDoc == null ? null : guestDoc.getString("imageUrl")
                    ),
                    perRound,
                    doc.getInteger("totalScore", 0)
            ));
        }
        return result;
    }

    @Override
    public Map<String, Object> showStats() {
        // The bar's NonGame tiles report THIS SEASON (operator labels: "Episodes
        // this season" / "Guests this season") — scoped to the current season,
        // matching the per-season leaderboard and guest eligibility.
        final int season = questionService.currentSeason();
        final var seasonFilter = Filters.eq("season", season);
        final var collection = database.getCollection(StandardGameStateService.EPISODES_COLLECTION);
        final long episodes = collection.countDocuments(seasonFilter);
        final long guests = collection.distinct("guest.twitchLogin", seasonFilter, String.class).into(new ArrayList<>()).size();
        long points = 0;
        long top = 0;
        String topGuest = null;
        for (final var doc : collection.find(seasonFilter)) {
            final int score = doc.getInteger("totalScore", 0);
            points += score;
            if (score > top) {
                top = score;
                final var guest = doc.get("guest", Document.class);
                topGuest = guest == null ? null : guest.getString("displayName");
            }
        }
        final Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("season", season);
        stats.put("episodes", episodes);
        stats.put("guests", guests);
        stats.put("pointsAwarded", points);
        stats.put("topScore", top);
        stats.put("topGuest", topGuest);
        return stats;
    }

    /**
     * The operator's fallback pool for the Friends spotlight: featured until the
     * season board has names on it. Real Twitch channels — the tile resolves
     * their display name, avatar, and banner live (and caches them).
     */
    private static final List<String> FALLBACK_FRIENDS = List.of(
            "anxietytonight", "aisoothsayer", "smoka_tidepod", "blembily",
            "heatherbizzo", "savorysailor");

    @Override
    public Map<String, Object> randomFriend() {
        final var rows = leaderboard(questionService.currentSeason());
        final Map<String, Object> friend = new LinkedHashMap<>();
        final var random = java.util.concurrent.ThreadLocalRandom.current();
        String login;
        String displayName = null;
        String avatarUrl = null;

        if (rows.isEmpty()) {
            // No names on the board yet: rotate the fallback pool instead —
            // no-repeat across consecutive calls, same as the leaderboard path.
            login = FALLBACK_FRIENDS.get(random.nextInt(FALLBACK_FRIENDS.size()));
            if (FALLBACK_FRIENDS.size() > 1) {
                for (int tries = 0; tries < 8 && login.equals(lastFriendLogin); tries++) {
                    login = FALLBACK_FRIENDS.get(random.nextInt(FALLBACK_FRIENDS.size()));
                }
            }
            final var profile = twitchDirectory.profile(login);
            if (profile != null) {
                displayName = profile.displayName();
                avatarUrl = profile.imageUrl();
            }
        } else {
            // Random, but never the same streamer twice in a row when the board
            // can offer a different one — the spotlight slot comes around every cycle.
            LeaderboardEntry pick = rows.get(random.nextInt(rows.size()));
            if (rows.size() > 1) {
                for (int tries = 0; tries < 8 && pick.twitchLogin() != null
                        && pick.twitchLogin().equals(lastFriendLogin); tries++) {
                    pick = rows.get(random.nextInt(rows.size()));
                }
            }
            lastFriendLogin = pick.twitchLogin();
            login = pick.twitchLogin();
            displayName = pick.displayName();
            avatarUrl = pick.imageUrl();
            friend.put("totalScore", pick.totalScore());
            friend.put("season", pick.season());
            friend.put("episodeNumber", pick.episodeNumber());
        }

        lastFriendLogin = login;
        friend.put("displayName", displayName != null ? displayName : login);
        friend.put("twitchLogin", login);
        friend.put("twitchUrl", "https://www.twitch.tv/" + login);
        friend.put("avatarUrl", avatarUrl);
        friend.put("bannerUrl", twitchDirectory.bannerOf(login));
        return friend;
    }

}
