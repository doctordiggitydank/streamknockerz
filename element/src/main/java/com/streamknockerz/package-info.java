/**
 * StreamKnockerz — the weekly live Twitch game show.
 *
 * Element root. Dependencies are declared explicitly: the DAO layer for persistence,
 * the platform's service layer (users/sessions), and the runtime's Mongo support.
 * The element is otherwise fully self-contained — it shares nothing mutable with any
 * other element on the board (fake-the-music's data, collections, and deployment are
 * strictly out of bounds).
 */
@ElementDefinition(recursive = true)
@GuiceElementModule(GameModule.class)
@ElementService(GameStateService.class)
@ElementService(HostService.class)
@ElementService(QuestionService.class)
@ElementService(SignupService.class)
@ElementService(StatsService.class)
@ElementDependency("dev.getelements.elements.sdk.dao")
@ElementDependency("dev.getelements.elements.sdk.service")
@ElementDependency("dev.getelements.elements.sdk.mongo")
package com.streamknockerz;

import com.streamknockerz.guice.GameModule;
import com.streamknockerz.service.GameStateService;
import com.streamknockerz.service.HostService;
import com.streamknockerz.service.QuestionService;
import com.streamknockerz.service.SignupService;
import com.streamknockerz.service.StatsService;
import dev.getelements.elements.sdk.annotation.ElementDefinition;
import dev.getelements.elements.sdk.annotation.ElementDependency;
import dev.getelements.elements.sdk.annotation.ElementService;
import dev.getelements.elements.sdk.spi.guice.annotations.GuiceElementModule;
