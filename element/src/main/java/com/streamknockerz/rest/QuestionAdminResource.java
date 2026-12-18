package com.streamknockerz.rest;

import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.QuestionService;
import com.streamknockerz.service.model.Question;
import com.streamknockerz.service.model.Segment;
import dev.getelements.elements.sdk.ElementSupplier;
import static dev.getelements.elements.sdk.jakarta.rs.AuthSchemes.SESSION_SECRET;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;

/**
 * The once-per-season question import. The hosts author questions in a Google
 * Spreadsheet; at season start the sheet is converted to this JSON and integrated
 * once — the game runs from its own copy, nothing polls the spreadsheet constantly.
 * Primary host only.
 */
@Tag(name = StreamKnockerzApplication.OPENAPI_TAG)
@Path("/questions")
public class QuestionAdminResource {

    @POST
    @Path("/import")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Import the season's question pool",
            description = "Primary host only. Replaces the current season's pool wholesale. The payload is " +
                    "the converted spreadsheet: [{segment, rating, type, text, choices, correctIndex, multiCap}].",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public Map<String, Object> importQuestions(final List<Question> questions) {
        final int imported = questionService().importQuestions(questions);
        return Map.of(
                "imported", imported,
                "season", questionService().currentSeason()
        );
    }

    private QuestionService questionService() {
        return ElementSupplier.getElementLocal(QuestionAdminResource.class).get()
                .getServiceLocator().getInstance(QuestionService.class);
    }

}
