package com.streamknockerz.service.model;

/**
 * The current guest, as shown on the bar (Twitch name, channel URL, profile picture)
 * and on the leaderboard. Resolved from the typed-in Twitch login (auto-detection of
 * StreamTogether participants is a research item; the typed name is the designed
 * fallback).
 */
public record Guest(
        String twitchLogin,
        String displayName,
        String twitchUrl,
        String imageUrl
) {

    /** A guest we could not enrich (Twitch unreachable, brand-new account): login only. */
    public static Guest bare(final String twitchLogin) {
        return new Guest(
                twitchLogin,
                twitchLogin,
                "https://www.twitch.tv/" + twitchLogin,
                null
        );
    }

}
