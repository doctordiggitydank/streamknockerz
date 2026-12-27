package com.streamknockerz.rest;

import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.HostService;
import com.streamknockerz.service.PromoService;
import com.streamknockerz.service.SignupService;
import com.streamknockerz.service.StatsService;
import com.streamknockerz.service.TwitchDirectoryService;
import com.streamknockerz.service.model.Candidate;
import com.streamknockerz.service.model.EpisodeSummary;
import com.streamknockerz.service.model.LeaderboardEntry;
import com.streamknockerz.service.model.Promo;
import dev.getelements.elements.sdk.ElementSupplier;
import static dev.getelements.elements.sdk.jakarta.rs.AuthSchemes.SESSION_SECRET;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.MediaType;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The public, read-only surfaces (leaderboard, episode log, all-time stats) and the
 * sign-up endpoint. The leaderboard scrolls the entire list — the season's board
 * will grow past 100-200 names.
 */
@Tag(name = StreamKnockerzApplication.OPENAPI_TAG)
@Path("/public")
public class PublicResource {

    @GET
    @Path("/leaderboard")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "The per-season leaderboard",
            description = "One row per episode of the season, ranked by score. Defaults to the current season."
    )
    public List<LeaderboardEntry> leaderboard(@QueryParam("season") final Integer season) {
        return statsService().leaderboard(season);
    }

    @GET
    @Path("/episodes")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "The episode log", description = "Newest first; each guest links to a popup with their stats.")
    public List<EpisodeSummary> episodes() {
        return statsService().episodes();
    }

    @GET
    @Path("/showstats")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "This season's show stats", description = "What the bar's NonGame tiles display: episodes and guests this season.")
    public Map<String, Object> showStats() {
        return statsService().showStats();
    }

    @GET
    @Path("/promos")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "The active promo rotation", description = "The bar cycles these in NonGame mode, 20 seconds each, in the arranged order.")
    public List<Promo> promos() {
        return promoService().active();
    }

    @GET
    @Path("/friend")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "A random friend from the season board",
            description = "One leaderboard episode at random for the 'StreamKnockerz Friends' spotlight: streamer, banner, score, and episode. Different streamer on consecutive calls.")
    public Map<String, Object> friend() {
        return statsService().randomFriend();
    }

    @GET
    @Path("/channel")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "A Twitch channel's public look",
            description = "Display name, avatar, and banner for one login — the CHANNEL promos render from this. Best-effort: nulls mean the tile falls back to its text styling.")
    public Map<String, Object> channel(@QueryParam("login") final String login) {
        final Map<String, Object> out = new LinkedHashMap<>();
        final var profile = twitchDirectory().profile(login);
        if (profile != null) {
            out.put("displayName", profile.displayName());
            out.put("avatarUrl", profile.imageUrl());
        }
        out.put("twitchLogin", login == null ? null : login.trim().toLowerCase());
        out.put("twitchUrl", login == null ? null : "https://www.twitch.tv/" + login.trim().toLowerCase());
        out.put("bannerUrl", twitchDirectory().bannerOf(login));
        return out;
    }

    @GET
    @Path("/chatconfig")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "The Chat Display's channel",
            description = "The permanent primary host's Twitch login — the standalone Chat Display browser source renders this channel's chat. Public: OBS loads it unsigned.")
    public Map<String, Object> chatConfig() {
        return Map.of("channel", hostService().primaryLogin());
    }

    private HostService hostService() {
        return ElementSupplier.getElementLocal(PublicResource.class).get()
                .getServiceLocator().getInstance(HostService.class);
    }

    private TwitchDirectoryService twitchDirectory() {
        return ElementSupplier.getElementLocal(PublicResource.class).get()
                .getServiceLocator().getInstance(TwitchDirectoryService.class);
    }

    @POST
    @Path("/signup")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Request to be on the show",
            description = "A Twitch streamer, signed in, requests to be a knock candidate for the current " +
                    "season. One signup per season; a repeat just confirms.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public Candidate signup() {
        return signupService().signup();
    }

    private StatsService statsService() {
        return ElementSupplier.getElementLocal(PublicResource.class).get()
                .getServiceLocator().getInstance(StatsService.class);
    }

    private PromoService promoService() {
        return ElementSupplier.getElementLocal(PublicResource.class).get()
                .getServiceLocator().getInstance(PromoService.class);
    }

    private SignupService signupService() {
        return ElementSupplier.getElementLocal(PublicResource.class).get()
                .getServiceLocator().getInstance(SignupService.class);
    }

}
