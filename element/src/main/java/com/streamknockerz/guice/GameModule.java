package com.streamknockerz.guice;

import com.streamknockerz.service.GameStateService;
import com.streamknockerz.service.HostService;
import com.streamknockerz.service.PromoService;
import com.streamknockerz.service.QuestionService;
import com.streamknockerz.service.SignupService;
import com.streamknockerz.service.StatsService;
import com.streamknockerz.service.StandardGameStateService;
import com.streamknockerz.service.StandardHostService;
import com.streamknockerz.service.StandardPromoService;
import com.streamknockerz.service.StandardQuestionService;
import com.streamknockerz.service.StandardSignupService;
import com.streamknockerz.service.StandardStatsService;
import com.streamknockerz.service.TwitchDirectoryService;
import com.google.inject.PrivateModule;

/**
 * Element-private bindings. Every implementation is bound to its api-module interface
 * and exposed through this element's service locator; nothing here reaches outside the
 * element, and nothing owned by another element (notably fake-the-music's) is touched.
 */
public class GameModule extends PrivateModule {

    @Override
    protected void configure() {

        bind(GameStateService.class).to(StandardGameStateService.class);
        expose(GameStateService.class);

        bind(HostService.class).to(StandardHostService.class);
        expose(HostService.class);
        // The concrete type is injected where host GATES are needed (requireHost/requirePrimary).
        bind(StandardHostService.class);

        bind(QuestionService.class).to(StandardQuestionService.class);
        expose(QuestionService.class);

        bind(SignupService.class).to(StandardSignupService.class);
        expose(SignupService.class);

        bind(StatsService.class).to(StandardStatsService.class);
        expose(StatsService.class);

        bind(PromoService.class).to(StandardPromoService.class);
        expose(PromoService.class);
        // The concrete type is injected for the host-gate (requireHost).
        bind(StandardPromoService.class);

        bind(TwitchDirectoryService.class);
        // Exported: PublicResource resolves it through the service locator for
        // the CHANNEL promos' /public/channel lookups.
        expose(TwitchDirectoryService.class);

        // A concrete helper, not an exported service: reads Twitch's public profile
        // pages (display name, avatar, live-now flag) for the guest identity and the
        // knock candidates. No Helix credentials — those live in the platform's OIDC
        // provider configuration and are deliberately never readable by element code.
        bind(TwitchDirectoryService.class);

    }

}
