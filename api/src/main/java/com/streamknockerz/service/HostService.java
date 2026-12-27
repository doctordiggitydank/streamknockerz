package com.streamknockerz.service;

import com.streamknockerz.service.model.Guest;
import com.streamknockerz.service.model.HostStatus;
import dev.getelements.elements.sdk.annotation.ElementServiceExport;
import dev.getelements.elements.sdk.model.user.User;

/**
 * The host roster and identity. Exactly TWO hosts, ever: DoctorDiggityDank (the
 * permanent primary, always a host) plus ONE second host, set by the primary inside
 * the Host Panel — and that takes effect immediately.
 *
 * Identity is the caller's Twitch login, derived read-only from the signed-in user's
 * linked-account claims (the shared Twitch login the whole Dank Productions board
 * signs in with). Nothing here ever writes to profiles or to anything owned by
 * another element.
 */
@ElementServiceExport
public interface HostService {

    /**
     * The caller's view of the roster. isHost=true only for the two hosts; the
     * website's host-only menu link and the Host Panel both drive off this.
     * Resolves the signed-in caller internally.
     */
    HostStatus status();

    /** The Twitch login of the given user (read-only from claims/displayName), or null. */
    String twitchLoginOf(User user);

    /** True when the signed-in user is one of the two hosts. */
    boolean isHost(User user);

    /** True when the signed-in user is the permanent primary host. */
    boolean isPrimary(User user);

    /**
     * Primary-only: set who the second host is (by Twitch login). Takes effect
     * immediately. Passing the current login keeps it; null clears the seat.
     * Resolves the signed-in caller internally.
     */
    HostStatus setSecondHost(String login);

    /** True when the login is one of the two hosts. */
    boolean isLoginHost(String twitchLogin);

    /**
     * The permanent primary host's Twitch login — public configuration, safe to
     * serve anonymously (the Chat Display browser source needs it unsigned).
     */
    String primaryLogin();

    /**
     * Resolves a typed-in Twitch login to a full guest profile (display name, channel
     * URL, profile picture) by reading Twitch's public profile page. Best effort:
     * failures degrade to a login-only guest, because a Twitch hiccup must never stop
     * a show from starting.
     */
    Guest resolveGuest(String twitchLogin);

}
