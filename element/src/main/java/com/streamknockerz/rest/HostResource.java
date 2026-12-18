package com.streamknockerz.rest;

import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.GameStateService;
import com.streamknockerz.service.HostService;
import com.streamknockerz.service.SignupService;
import com.streamknockerz.service.model.Candidate;
import com.streamknockerz.service.model.GameState;
import com.streamknockerz.service.model.HostQuestionFeed;
import com.streamknockerz.service.model.HostStatus;
import dev.getelements.elements.sdk.ElementSupplier;
import static dev.getelements.elements.sdk.jakarta.rs.AuthSchemes.SESSION_SECRET;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;

/**
 * Host roster, the panel's privileged feed, and the knock candidates.
 *
 * /host/status is deliberately reachable by ANY signed-in caller: the website's
 * host-only menu link needs a safe way to ask "am I a host?" without leaking
 * anything (a non-host just gets isHost=false). All identity resolution happens
 * inside the services (the auth filter binds the caller to the request scope).
 */
@Tag(name = StreamKnockerzApplication.OPENAPI_TAG)
@Path("/host")
public class HostResource {

    @GET
    @Path("/status")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "The caller's view of the host roster",
            description = "Signed-in callers learn whether they are one of the two hosts; " +
                    "non-hosts simply get isHost=false. Includes the Game Bar's OBS " +
                    "web-source path for the panel.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public HostStatus status() {
        return hostService().status();
    }

    @POST
    @Path("/second")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Set the second host",
            description = "Primary host only. Exactly two hosts, ever: the permanent primary plus " +
                    "one settable second — and this takes effect immediately.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public HostStatus setSecondHost(final SecondHostRequest request) {
        return hostService().setSecondHost(request.secondLogin());
    }

    @GET
    @Path("/questions")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "The panel's full view of the question queue",
            description = "Host-only. The question on the bar right now WITH its correct answer, plus " +
                    "the next two in line with theirs.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public HostQuestionFeed questions() {
        return gameStateService().hostFeed();
    }

    @GET
    @Path("/candidates")
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Knock candidates",
            description = "Host-only. This season's signups who haven't played yet, with a best-effort " +
                    "live-now flag. Signups who are live while the show is playing get highlighted.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public List<Candidate> candidates() {
        return signupService().candidates();
    }

    private HostService hostService() {
        return ElementSupplier.getElementLocal(HostResource.class).get()
                .getServiceLocator().getInstance(HostService.class);
    }

    private GameStateService gameStateService() {
        return ElementSupplier.getElementLocal(HostResource.class).get()
                .getServiceLocator().getInstance(GameStateService.class);
    }

    private SignupService signupService() {
        return ElementSupplier.getElementLocal(HostResource.class).get()
                .getServiceLocator().getInstance(SignupService.class);
    }

    public record SecondHostRequest(String secondLogin) {}

}
