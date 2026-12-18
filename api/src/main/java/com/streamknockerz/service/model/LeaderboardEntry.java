package com.streamknockerz.service.model;

/**
 * One ranked row of the per-season leaderboard. Every episode of the season appears
 * (one row per guest appearance); the display scrolls the entire list, which grows
 * past 100-200 names over a season.
 */
public record LeaderboardEntry(
        int episodeNumber,
        int season,
        String twitchLogin,
        String displayName,
        String imageUrl,
        int totalScore,
        /** Epoch ms of the episode. */
        long date
) {}
