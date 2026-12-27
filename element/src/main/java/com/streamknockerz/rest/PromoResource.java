package com.streamknockerz.rest;

import com.streamknockerz.StreamKnockerzApplication;
import com.streamknockerz.service.PromoService;
import com.streamknockerz.service.model.Promo;
import dev.getelements.elements.sdk.ElementSupplier;
import static dev.getelements.elements.sdk.jakarta.rs.AuthSchemes.SESSION_SECRET;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.DELETE;
import jakarta.ws.rs.GET;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.PUT;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;

import java.util.List;
import java.util.Map;

/**
 * The hosts' management surface for the NonGame promo rotation (design: "a page
 * where I can manage them myself"). The public read lives on PublicResource as
 * /public/promos; everything here is host-only.
 */
@Tag(name = StreamKnockerzApplication.OPENAPI_TAG)
@Path("/promos")
public class PromoResource {

    @GET
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Every promo, in the arranged order",
            description = "Host only — the manage view (active and inactive).",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public List<Promo> all() {
        return promoService().all();
    }

    @POST
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Create a promo",
            description = "Host only. Appended to the end of the rotation order.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public Promo create(final Map<String, Object> body) {
        return promoService().create(
                (String) body.get("title"),
                (String) body.get("tag"),
                (String) body.get("imageUrl"),
                body.get("active") == null || (Boolean) body.get("active"),
                Boolean.TRUE.equals(body.get("spotlight")),
                (String) body.get("channel")
        );
    }

    @PUT
    @Path("/{id}")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Update a promo",
            description = "Host only. Null fields stay unchanged.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public Promo update(@PathParam("id") final String id, final Map<String, Object> body) {
        return promoService().update(
                id,
                (String) body.get("title"),
                (String) body.get("tag"),
                (String) body.get("imageUrl"),
                (Boolean) body.get("active"),
                (Boolean) body.get("spotlight"),
                (String) body.get("channel")
        );
    }

    @DELETE
    @Path("/{id}")
    @Operation(
            summary = "Delete a promo",
            description = "Host only.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public void delete(@PathParam("id") final String id) {
        promoService().delete(id);
    }

    @PUT
    @Path("/reorder")
    @Consumes(MediaType.APPLICATION_JSON)
    @Produces(MediaType.APPLICATION_JSON)
    @Operation(
            summary = "Reorder the rotation",
            description = "Host only. Body: {\"ids\": [...]} — the new arrangement; ids omitted keep relative order, appended.",
            security = @SecurityRequirement(name = SESSION_SECRET)
    )
    public Map<String, Object> reorder(final Map<String, List<String>> body) {
        promoService().reorder(body.get("ids"));
        return Map.of("reordered", promoService().all().size());
    }

    private PromoService promoService() {
        return ElementSupplier.getElementLocal(PromoResource.class).get()
                .getServiceLocator().getInstance(PromoService.class);
    }

}
