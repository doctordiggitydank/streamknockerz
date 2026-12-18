package com.streamknockerz.rest;

import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.GameStateService;
import com.streamknockerz.service.model.GameState;
import dev.getelements.elements.sdk.ElementSupplier;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

/**
 * The public game-state feed. The Stream Bar polls this every second; the Host Panel
 * polls it too. Everything here is bar-safe: correct answers are NOT included — the
 * Host Panel gets the full picture from /host/questions.
 */
@Tag(name = StreamKnockerzApplication.OPENAPI_TAG)
@Path("/state")
public class GameStateResource {

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "The current game state",
            description = "Public — this is the Stream Bar's whole world. The server advances " +
                    "the state machine lazily on read, so each poll is also a tick of the clock."
    )
    public GameState getState() {
        return gameStateService().getState();
    }

    private GameStateService gameStateService() {
        return ElementSupplier.getElementLocal(GameStateResource.class).get()
                .getServiceLocator().getInstance(GameStateService.class);
    }

}
