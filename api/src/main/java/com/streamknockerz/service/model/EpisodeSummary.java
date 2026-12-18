package com.streamknockerz.service.model;

import java.util.Map;

/**
 * One episode of the show: who appeared, how they scored per round, and their total.
 * The episode log on the website lists these; each guest links to a popup with their
 * stats. Wiped games (a purposeful mid-game exit) never become episodes.
 */
public record EpisodeSummary(
        int episodeNumber,
        int season,
        /** Epoch ms the episode finished. */
        long date,
        Guest guest,
        /** Per round: questions asked and points scored (segment enum name -> round). */
        Map<String, RoundStats> perRound,
        int totalScore
) {

    public record RoundStats(int asked, int points) {}

}
