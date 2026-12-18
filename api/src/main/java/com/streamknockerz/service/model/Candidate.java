package com.streamknockerz.service.model;

/**
 * A streamer who requested to be on the show via the website's sign-up form.
 * Signups who haven't played yet this season AND are live while the show is playing
 * are highlighted on the Host Page as knock candidates.
 */
public record Candidate(
        String twitchLogin,
        String displayName,
        String imageUrl,
        String twitchUrl,
        int season,
        /** Epoch ms of the signup. */
        long signedUpAt,
        /** Best-effort "is this channel live right now" (profile-page scrape). */
        Boolean live,
        /** True when the profile scrape failed and live status is unknown. */
        boolean liveUnknown
) {}
