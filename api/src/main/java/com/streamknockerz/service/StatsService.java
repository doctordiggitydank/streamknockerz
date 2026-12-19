package com.streamknockerz.service;

import com.streamknockerz.service.model.EpisodeSummary;
import com.streamknockerz.service.model.LeaderboardEntry;

import java.util.List;
import java.util.Map;

/**
 * Read-only stats for the public surfaces: the per-season leaderboard (which scrolls
 * the entire list on the bar and website), the episode log, and the all-time show
 * stats that rotate through NonGame mode.
 */
@dev.getelements.elements.sdk.annotation.ElementServiceExport
public interface StatsService {

    /** One row per episode of the season, ranked by score. Defaults to the current season. */
    List<LeaderboardEntry> leaderboard(Integer season);

    /** The episode log, newest first. */
    List<EpisodeSummary> episodes();

    /** All-time show stats for the NonGame bar: episodes, guests, points, top score. */
    Map<String, Object> showStats();

    /**
     * A random streamer from the current season's leaderboard for the
     * "StreamKnockerz Friends" promo — one episode's row, with their Twitch banner
     * resolved best-effort. Consecutive calls avoid repeating the same streamer.
     * Empty map when the season has no episodes yet.
     */
    Map<String, Object> randomFriend();

}
