package com.streamknockerz.rest;

import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.GameStateService;
import com.streamknockerz.service.model.ContentRating;
import com.streamknockerz.service.model.GameState;
import com.streamknockerz.service.model.Guest;
import dev.getelements.elements.sdk.ElementSupplier;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import static dev.getelements.elements.sdk.jakarta.rs.AuthSchemes.SESSION_SECRET;

/**
 * Host game controls. Every action here is host-only (exactly two hosts, ever — the
 * checks live in the services). The Host Panel drives all of these.
 */
@Tag(name = StreamKnockerzApplication.OPENAPI_TAG)
@Path("/game")
public class GameResource {

    @POST
    @Path("/start")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Start a game for a guest",
            description = "Host-only. The guest's Twitch login is typed in by the hosts " +
                    "(auto-detection of StreamTogether participants is a research item). Sets the " +
                    "content rating — the last question the hosts ask — and moves the bar into " +
                    "Game mode on The Game Begins lobby.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public GameState start(final StartGameRequest request) {
        return gameStateService().startGame(
                hostService().resolveGuest(request.guestLogin()),
                request.contentRating()
        );
    }

    @POST
    @Path("/begin")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Kick off the first round from the lobby",
            description = "Host-only. After this the chain is fully automatic.")
    public GameState begin() {
        return gameStateService().beginRounds();
    }

    @POST
    @Path("/mode")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Flip NonGame / Game mode",
            description = "Host-only. The color palette rides the same switch.")
    public GameState mode(final ModeRequest request) {
        return gameStateService().setMode(request.mode());
    }

    @POST
    @Path("/pause")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Pause or resume the show",
            description = "Host-only. A last resort: freezes every timer; resuming shifts the remaining time.")
    public GameState pause(final PauseRequest request) {
        return gameStateService().setPaused(request.paused());
    }

    @POST
    @Path("/skip")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Skip the current question",
            description = "Host-only. Zero points for the player; the 'question skipped' sound plays.")
    public GameState skip() {
        return gameStateService().skipQuestion();
    }

    @POST
    @Path("/forfeit")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Forfeit the current segment",
            description = "Host-only. Zero points for the round; the timer is forfeit too.")
    public GameState forfeit() {
        return gameStateService().forfeitSegment();
    }

    @POST
    @Path("/answer")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Score the guest's multiple-choice answer",
            description = "Host-only. Click the answer the guest chose; the bar reveals for a second, then moves on.")
    public GameState answer(final AnswerRequest request) {
        return gameStateService().answer(request.choiceIndex());
    }

    @POST
    @Path("/judge")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Judge a freeform / multi-answer question",
            description = "Host-only. Point=true scores 1 (and advances freeform; adds +1 up to the cap on multi). " +
                    "Point=false is No Point: zero and advance.")
    public GameState judge(final JudgeRequest request) {
        return gameStateService().judge(request.point());
    }

    @POST
    @Path("/next")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Advance to the next question",
            description = "Host-only. On multi-answer questions this lets partial points stand.")
    public GameState next() {
        return gameStateService().nextQuestion();
    }

    @POST
    @Path("/adjust")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "Nudge the guest's score",
            description = "Host-only. Each host has -1 / +1 buttons for fixing mis-clicks.")
    public GameState adjust(final AdjustRequest request) {
        return gameStateService().adjust(request.delta());
    }

    @POST
    @Path("/end")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "End the game and wipe",
            description = "Host-only. The guest left on purpose: score wiped, statistics removed, as if the " +
                    "call never happened. Nothing logged; the guest can be knocked again this season.")
    public GameState end() {
        return gameStateService().endAndWipe();
    }

    @POST
    @Path("/guest-left")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(summary = "The guest has left the call",
            description = "Host-only. Finalizes the celebration screen: the episode is logged and the bar " +
                    "returns to NonGame mode.")
    public GameState guestLeft() {
        return gameStateService().guestLeft();
    }

    private GameStateService gameStateService() {
        return ElementSupplier.getElementLocal(GameResource.class).get()
                .getServiceLocator().getInstance(GameStateService.class);
    }

    private com.streamknockerz.service.HostService hostService() {
        return ElementSupplier.getElementLocal(GameResource.class).get()
                .getServiceLocator().getInstance(com.streamknockerz.service.HostService.class);
    }

    // ---- request bodies

    public record StartGameRequest(String guestLogin, ContentRating contentRating) {}
    public record ModeRequest(GameState.Mode mode) {}
    public record PauseRequest(boolean paused) {}
    public record AnswerRequest(int choiceIndex) {}
    public record JudgeRequest(boolean point) {}
    public record AdjustRequest(int delta) {}

}
