package com.streamknockerz.service;

import com.streamknockerz.service.model.Candidate;
import dev.getelements.elements.sdk.annotation.ElementServiceExport;

import java.util.List;

/**
 * The sign-up pipeline. A Twitch streamer, signed in on the website, can request to
 * be on the show. Signups who haven't played yet this season AND are online while the
 * show is playing are highlighted on the Host Page as knock candidates.
 */
@ElementServiceExport
public interface SignupService {

    /**
     * Records the signed-in streamer's request for the current season. One signup per
     * streamer per season (enforced by a unique index); a repeat signup just confirms.
     * Requires a signed-in caller.
     */
    Candidate signup();

    /**
     * Host-only: the current season's signups who haven't played yet, enriched with a
     * best-effort live-now flag (profile-page scrape) so the panel can highlight
     * candidates who are online while the show is playing.
     */
    List<Candidate> candidates();

    /** Marks a guest's signup as played (called when an episode is finalized). */
    void markPlayed(String twitchLogin, int season);

}
