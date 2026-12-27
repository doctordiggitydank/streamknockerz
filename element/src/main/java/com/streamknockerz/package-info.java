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
@ElementService(PromoService.class)
@ElementService(TwitchDirectoryService.class)
@ElementDependency("dev.getelements.elements.sdk.dao")
@ElementDependency("dev.getelements.elements.sdk.service")
@ElementDependency("dev.getelements.elements.sdk.mongo")
// The element classloader default-denies runtime classes, so every borrowed SDK
// package is requested explicitly (the Guice loader builds the service locator
// from these; java.net.http backs the Twitch directory; Jackson parses the
// season's question import).
@ElementPackageRequest("dev.getelements.elements.sdk.guice")
@ElementPackageRequest("dev.getelements.elements.sdk.spi.guice")
@ElementPackageRequest("java.net.http")
@ElementPackageRequest("com.fasterxml.jackson")
@ElementPackageRequest("com.fasterxml.jackson.core")
@ElementPackageRequest("com.fasterxml.jackson.databind")
@ElementPackageRequest("com.fasterxml.jackson.databind.node")
@ElementPackageRequest("com.fasterxml.jackson.annotation")
package com.streamknockerz;

import com.streamknockerz.guice.GameModule;
import com.streamknockerz.service.GameStateService;
import com.streamknockerz.service.HostService;
import com.streamknockerz.service.PromoService;
import com.streamknockerz.service.QuestionService;
import com.streamknockerz.service.SignupService;
import com.streamknockerz.service.StatsService;
import com.streamknockerz.service.TwitchDirectoryService;
import dev.getelements.elements.sdk.annotation.ElementDefinition;
import dev.getelements.elements.sdk.annotation.ElementDependency;
import dev.getelements.elements.sdk.annotation.ElementPackageRequest;
import dev.getelements.elements.sdk.annotation.ElementService;
import dev.getelements.elements.sdk.spi.guice.annotations.GuiceElementModule;
