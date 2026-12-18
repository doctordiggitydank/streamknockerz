package com.streamknockerz.service.model;

/**
 * What a caller learns about themselves as a host, and the roster. Returned by
 * GET /host/status — the Host Panel and the website's host-only menu link both
 * drive off this.
 */
public record HostStatus(
        boolean isHost,
        boolean isPrimary,
        /** The caller's own Twitch login (null when the caller isn't signed in). */
        String twitchLogin,
        /** The second host's Twitch login (null when unset). */
        String secondHostLogin,
        /** The permanent primary host's Twitch login. */
        String primaryHostLogin,
        /** The Game Bar's OBS browser-source path (origin-relative). */
        String barPath
) {}
