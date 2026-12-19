package com.streamknockerz;

import com.streamknockerz.rest.GameResource;
import com.streamknockerz.rest.GameStateResource;
import com.streamknockerz.rest.HostResource;
import com.streamknockerz.rest.PromoResource;
import com.streamknockerz.rest.PublicResource;
import com.streamknockerz.rest.QuestionAdminResource;
import com.streamknockerz.rest.SkJsonProvider;
import dev.getelements.elements.sdk.annotation.ElementDefaultAttribute;
import dev.getelements.elements.sdk.annotation.ElementServiceExport;
import dev.getelements.elements.sdk.annotation.ElementServiceImplementation;
import dev.getelements.elements.sdk.jakarta.rs.DefaultExceptionMapper;
import jakarta.ws.rs.core.Application;

import java.util.Set;

/**
 * Registers the element's REST resources and its configuration attributes.
 *
 * The REST root and serve prefix are ALSO declared in the shipped attributes file
 * (src/main/elm/...) so they can be tuned at deploy time without recompiling; the
 * defaults here keep a bare .elm working.
 */
@ElementServiceImplementation
@ElementServiceExport(value = Application.class, expose = false)
public class StreamKnockerzApplication extends Application {

    public static final String OPENAPI_TAG = "StreamKnockerz";
    public static final String BAR_PATH = "/app/static/streamknockerz/bar.html";
    @ElementDefaultAttribute("true")
    public static final String AUTH_ENABLED = "dev.getelements.elements.auth.enabled";
    @ElementDefaultAttribute("/element/streamknockerz/rest/api")
    public static final String RS_ROOT = "dev.getelements.elements.element.rs.root";
    @ElementDefaultAttribute("streamknockerz")
    public static final String SERVE_PREFIX = "dev.getelements.elements.app.serve.prefix";
    @ElementDefaultAttribute("doctordiggitydank")
    public static final String PRIMARY_HOST_LOGIN = "sk.host.primary.login";

    @Override
    public Set<Class<?>> getClasses() {
        return Set.of(
                OpenAPISecurityConfig.class,
                GameStateResource.class,
                GameResource.class,
                HostResource.class,
                PromoResource.class,
                PublicResource.class,
                QuestionAdminResource.class,
                SkJsonProvider.class,
                DefaultExceptionMapper.class
        );
    }

}
