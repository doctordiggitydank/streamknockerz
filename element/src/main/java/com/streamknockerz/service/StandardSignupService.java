package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.IndexOptions;
import com.streamknockerz.service.model.Candidate;
import dev.getelements.elements.sdk.model.exception.InvalidDataException;
import dev.getelements.elements.sdk.model.user.User;
import dev.getelements.elements.sdk.service.user.UserService;
import org.bson.Document;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Standard SignupService. One signup per Twitch login per season (unique index), and
 * once a guest actually plays an episode, their signup is marked played — which is
 * what takes them off the knock-candidate list. A wiped game never marks anything,
 * because as if the call never happened.
 */
public class StandardSignupService implements SignupService {

    private static final org.slf4j.Logger logger = LoggerFactory.getLogger(StandardSignupService.class);

    static final String COLLECTION = "sk_signups";
    private static final String LOGIN_KEY = "twitchLogin";
    private static final String SEASON_KEY = "season";
    private static final String PLAYED_KEY = "played";

    private final MongoDatabase database;
    private final QuestionService questionService;
    private final TwitchDirectoryService twitchDirectory;
    private final jakarta.inject.Provider<UserService> userService;
    private final StandardHostService hostService;

    @Inject
    public StandardSignupService(
            final MongoDatabase database,
            final QuestionService questionService,
            final TwitchDirectoryService twitchDirectory,
            final jakarta.inject.Provider<UserService> userService,
            final StandardHostService hostService
    ) {
        this.database = database;
        this.questionService = questionService;
        this.twitchDirectory = twitchDirectory;
        this.userService = userService;
        this.hostService = hostService;
        database.getCollection(COLLECTION).createIndex(
                new Document(LOGIN_KEY, 1).append(SEASON_KEY, 1),
                new IndexOptions().unique(true).name("sk_signup_login_season")
        );
    }

    @Override
    public Candidate signup() {
        final User user = userService.get().getCurrentUser();
        if (user == null || user.getLevel() == User.Level.UNPRIVILEGED) {
            throw new InvalidDataException("Sign in with Twitch first.");
        }
        final String login = hostServiceLogin(user);
        if (login == null) {
            throw new InvalidDataException("Your Twitch identity is required to sign up.");
        }
        final int season = questionService.currentSeason();
        final var collection = database.getCollection(COLLECTION);
        final var existing = collection.find(
                Filters.and(Filters.eq(LOGIN_KEY, login), Filters.eq(SEASON_KEY, season))).first();
        if (existing == null) {
            collection.insertOne(new Document()
                    .append(LOGIN_KEY, login)
                    .append(SEASON_KEY, season)
                    .append("signedUpAt", new java.util.Date())
                    .append(PLAYED_KEY, false));
            logger.info("Signup recorded: {} (season {}).", login, season);
        }
        return toCandidate(login, season, true);
    }

    @Override
    public List<Candidate> candidates() {
        hostService.requireHost(userService.get().getCurrentUser());
        final int season = questionService.currentSeason();
        final List<Candidate> result = new ArrayList<>();
        final var cursor = database.getCollection(COLLECTION).find(
                Filters.and(Filters.eq(SEASON_KEY, season), Filters.eq(PLAYED_KEY, false)))
                .sort(new Document("signedUpAt", 1));
        for (final var doc : cursor) {
            result.add(toCandidate(doc.getString(LOGIN_KEY), season, false));
        }
        return result;
    }

    @Override
    public void markPlayed(final String twitchLogin, final int season) {
        if (twitchLogin == null) return;
        database.getCollection(COLLECTION).updateMany(
                Filters.and(Filters.eq(LOGIN_KEY, twitchLogin.toLowerCase()), Filters.eq(SEASON_KEY, season)),
                new Document("$set", new Document(PLAYED_KEY, true))
        );
    }

    private Candidate toCandidate(final String login, final int season, final boolean shallow) {
        final var profile = twitchDirectory.profile(login);
        // Live-now is best effort: unknown when Twitch can't be reached or the page's
        // shape changed. A Twitch outage must never break the panel.
        final Boolean live = shallow ? null : twitchDirectory.isLive(login);
        return new Candidate(
                login,
                profile == null ? login : profile.displayName(),
                profile == null ? null : profile.imageUrl(),
                "https://www.twitch.tv/" + login,
                season,
                signupTime(login, season),
                live,
                live == null
        );
    }

    private long signupTime(final String login, final int season) {
        final var doc = database.getCollection(COLLECTION).find(
                Filters.and(Filters.eq(LOGIN_KEY, login), Filters.eq(SEASON_KEY, season))).first();
        final var date = doc == null ? null : doc.getDate("signedUpAt");
        return date == null ? 0L : date.getTime();
    }

    private String hostServiceLogin(final User user) {
        // Same read-only derivation the host roster uses (claims via reflection,
        // falling back to the Elements user name).
        return hostService.twitchLoginOf(user);
    }

}
