package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.streamknockerz.service.model.ContentRating;
import com.streamknockerz.service.model.EpisodeSummary;
import com.streamknockerz.service.model.GameState;
import com.streamknockerz.service.model.Guest;
import com.streamknockerz.service.model.HostQuestionFeed;
import com.streamknockerz.service.model.Question;
import com.streamknockerz.service.model.Segment;
import dev.getelements.elements.sdk.model.exception.InvalidDataException;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Standard GameStateService — the game brain.
 *
 * The state machine advances LAZILY ON READ: every getState() (and every host action)
 * first steps the machine past any elapsed deadline, so no background threads are
 * needed and the bar's one-second poll drives everything:
 *
 *   SEGMENT timer ends  ->  TRANSITION (20s: 5s slide down, 10s hidden, 5s slide up)
 *                       ->  COUNTDOWN (5s, shown on the bar)
 *                       ->  next SEGMENT (timer fires automatically)
 *   ...until The Interview ends -> CELEBRATION (until the guest leaves the call).
 *
 * All state lives in one Mongo document (collection sk_game_state). All collections
 * are sk_-prefixed: nothing here touches another element's data.
 */
public class StandardGameStateService implements GameStateService {

    private static final Logger logger = LoggerFactory.getLogger(StandardGameStateService.class);

    static final String STATE_COLLECTION = "sk_game_state";
    static final String EPISODES_COLLECTION = "sk_episodes";
    private static final String STATE_ID = "state";

    /** 5s slide down + 10s hidden + 5s slide up. */
    private static final long TRANSITION_MS = 20_000L;
    /** The 5-second countdown before the timer fires (shown on the bar). */
    private static final long COUNTDOWN_MS = 5_000L;
    /** The on-bar answer reveal before the next question shows ("within a second"). */
    private static final long ADVANCE_MS = 1_200L;

    private static final String QUESTION_COLLECTION = "sk_questions";

    private final MongoDatabase database;
    private final QuestionService questionService;
    private final StandardHostService hostService;
    private final SignupService signupService;
    private final jakarta.inject.Provider<dev.getelements.elements.sdk.service.user.UserService> userService;

    @Inject
    public StandardGameStateService(
            final MongoDatabase database,
            final QuestionService questionService,
            final StandardHostService hostService,
            final SignupService signupService,
            final jakarta.inject.Provider<dev.getelements.elements.sdk.service.user.UserService> userService
    ) {
        this.database = database;
        this.questionService = questionService;
        this.hostService = hostService;
        this.signupService = signupService;
        this.userService = userService;
    }

    /** Host-only gate: resolves the caller and requires one of the two hosts. */
    private void requireHost() {
        hostService.requireHost(userService.get().getCurrentUser());
    }

    // ------------------------------------------------------------------ public API

    @Override
    public GameState getState() {
        final Document doc = loadState();
        if (gameMode(doc)) {
            lazyAdvance(doc);
        }
        return toView(doc);
    }

    @Override
    public GameState startGame(final Guest guest, final ContentRating rating) {
        requireHost();
        if (guest == null) throw new InvalidDataException("The guest is required.");
        final Document doc = loadState();
        final int season = questionService.currentSeason();
        final Map<String, List<String>> order = new LinkedHashMap<>();
        for (final Segment segment : Segment.timedOrder()) {
            final List<String> ids = new ArrayList<>();
            for (final Question q : questionService.pickOrder(segment, rating)) {
                ids.add(q.id());
            }
            order.put(segment.name(), ids);
        }
        doc.put("mode", GameState.Mode.GAME.name());
        doc.put("phase", GameState.Phase.LOBBY.name());
        doc.put("paused", false);
        doc.put("pausedAt", null);
        doc.put("season", season);
        doc.put("segmentIndex", 0);
        doc.put("segmentStartedAt", null);
        doc.put("segmentEndsAt", null);
        doc.put("transitionEndsAt", null);
        doc.put("countdownEndsAt", null);
        doc.put("advanceAt", null);
        doc.put("advanceReason", null);
        doc.put("reveal", null);
        doc.put("multiAwarded", 0);
        doc.put("guest", guestDocument(guest));
        doc.put("contentRating", rating.name());
        doc.put("roundScores", new HashMap<String, Integer>());
        doc.put("roundAsked", new HashMap<String, Integer>());
        doc.put("totalScore", 0);
        doc.put("askedCount", 0);
        doc.put("questionOrder", order);
        doc.put("questionIndex", -1);
        doc.put("celebrationSince", null);
        doc.put("lastEvent", null);
        saveState(doc);
        logger.info("Game started for {} ({}) — season {}.", guest.twitchLogin(), rating, season);
        return toView(doc);
    }

    @Override
    public GameState beginRounds() {
        requireHost();
        final Document doc = loadState();
        requirePhase(doc, GameState.Phase.LOBBY);
        startSegment(doc, 1);
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState setMode(final GameState.Mode mode) {
        requireHost();
        final Document doc = loadState();
        if (mode == GameState.Mode.NONGAME) {
            // Leaving Game mode: during a celebration this finalizes and logs the
            // episode; any other mid-game exit discards without logging (the host's
            // explicit wipe action is the designed path for that).
            if (GameState.Phase.CELEBRATION.name().equals(doc.getString("phase"))) {
                finalizeEpisode(doc);
            } else {
                logger.info("Game mode exited mid-game; discarded without logging.");
            }
            resetToNonGame(doc);
        } else if (!gameMode(doc)) {
            // Entering Game mode with no game running: an empty lobby the panel can
            // start from. (The designed path is /game/start with a guest + rating.)
            doc.put("mode", GameState.Mode.GAME.name());
            doc.put("phase", GameState.Phase.LOBBY.name());
        }
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState setPaused(final boolean paused) {
        requireHost();
        final Document doc = loadState();
        if (!gameMode(doc)) throw new InvalidDataException("No game is running.");
        final long now = now();
        if (paused && !doc.getBoolean("paused", false)) {
            doc.put("paused", true);
            doc.put("pausedAt", now);
        } else if (!paused && doc.getBoolean("paused", false)) {
            final Long pausedAt = doc.getLong("pausedAt");
            final long shift = pausedAt == null ? 0L : Math.max(0, now - pausedAt);
            shiftDeadline(doc, "segmentStartedAt", shift);
            shiftDeadline(doc, "segmentEndsAt", shift);
            shiftDeadline(doc, "transitionEndsAt", shift);
            shiftDeadline(doc, "countdownEndsAt", shift);
            shiftDeadline(doc, "advanceAt", shift);
            doc.put("paused", false);
            doc.put("pausedAt", null);
        }
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState skipQuestion() {
        requireHost();
        final Document doc = loadState();
        requireLiveQuestion(doc);
        final Question current = currentQuestion(doc);
        // Skipping scores nothing and advances; the skipped sound is keyed off the event.
        doc.put("lastEvent", new Document("type", "SKIP").append("at", now()));
        advanceQuestion(doc);
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState forfeitSegment() {
        requireHost();
        final Document doc = loadState();
        requirePhase(doc, GameState.Phase.SEGMENT);
        final Segment segment = currentSegment(doc);
        final Map<String, Integer> roundScores = roundMap(doc, "roundScores");
        final Map<String, Integer> roundAsked = roundMap(doc, "roundAsked");
        // Forfeiting collects ZERO points for the round — the total gives back whatever
        // the round had earned — and the round's stats zero out as well.
        final int earned = roundScores.getOrDefault(segment.name(), 0);
        doc.put("totalScore", doc.getInteger("totalScore", 0) - earned);
        roundScores.put(segment.name(), 0);
        roundAsked.put(segment.name(), 0);
        doc.put("roundScores", roundScores);
        doc.put("roundAsked", roundAsked);
        endSegment(doc, "FORFEIT");
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState answer(final int choiceIndex) {
        requireHost();
        final Document doc = loadState();
        requireLiveQuestion(doc);
        final Question current = currentQuestion(doc);
        if (current.type() != com.streamknockerz.service.model.QuestionType.MULTIPLE_CHOICE) {
            throw new InvalidDataException("This question isn't multiple choice.");
        }
        if (choiceIndex < 0 || current.choices() == null || choiceIndex >= current.choices().size()) {
            throw new InvalidDataException("No such answer choice.");
        }
        final boolean correct = current.correctIndex() != null && current.correctIndex() == choiceIndex;
        if (correct) {
            awardPoint(doc);
        }
        doc.put("reveal", new Document("chosenIndex", choiceIndex)
                .append("correctIndex", current.correctIndex() == null ? -1 : current.correctIndex()));
        doc.put("advanceAt", now() + ADVANCE_MS);
        doc.put("advanceReason", "ANSWER");
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState judge(final boolean point) {
        requireHost();
        final Document doc = loadState();
        requireLiveQuestion(doc);
        final Question current = currentQuestion(doc);
        if (current.type() == com.streamknockerz.service.model.QuestionType.MULTIPLE_CHOICE) {
            throw new InvalidDataException("Multiple choice is scored by clicking the guest's answer.");
        }
        if (point) {
            if (current.type() == com.streamknockerz.service.model.QuestionType.FREEFORM) {
                // The Interview / Animal Karaoke: a point per answer, then the next question.
                awardPoint(doc);
                advanceQuestion(doc);
            } else {
                // Burning Bridges MULTI: +1 per named streamer, up to the cap; stay on
                // the question so the guest can keep naming. "Next question" advances.
                final int cap = current.multiCap() == null ? 1 : current.multiCap();
                final int awarded = doc.getInteger("multiAwarded", 0);
                if (awarded >= cap) {
                    throw new InvalidDataException("This question caps at " + cap + " — advance when you're done.");
                }
                awardPoint(doc);
                doc.put("multiAwarded", awarded + 1);
            }
        } else {
            // No Point: zero for the question and move on.
            doc.put("multiAwarded", 0);
            advanceQuestion(doc);
        }
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState nextQuestion() {
        requireHost();
        final Document doc = loadState();
        requireLiveQuestion(doc);
        advanceQuestion(doc);
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState adjust(final int delta) {
        requireHost();
        final Document doc = loadState();
        if (!gameMode(doc)) throw new InvalidDataException("No game is running.");
        doc.put("totalScore", Math.max(0, doc.getInteger("totalScore", 0) + delta));
        if (GameState.Phase.SEGMENT.name().equals(doc.getString("phase"))) {
            final Map<String, Integer> roundScores = roundMap(doc, "roundScores");
            final String name = currentSegment(doc).name();
            roundScores.put(name, Math.max(0, roundScores.getOrDefault(name, 0) + delta));
            doc.put("roundScores", roundScores);
        }
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState endAndWipe() {
        requireHost();
        final Document doc = loadState();
        if (!gameMode(doc)) throw new InvalidDataException("No game is running.");
        // The wipe rule: the guest left on purpose — score wiped, statistics removed,
        // as if the call never happened. Nothing logged; the guest can be knocked again.
        logger.info("Game ended with wipe for {} — nothing logged.",
                doc.get("guest", Document.class) == null ? "?" : doc.get("guest", Document.class).getString("twitchLogin"));
        resetToNonGame(doc);
        saveState(doc);
        return toView(doc);
    }

    @Override
    public GameState guestLeft() {
        requireHost();
        final Document doc = loadState();
        if (!gameMode(doc)) throw new InvalidDataException("No game is running.");
        if (GameState.Phase.CELEBRATION.name().equals(doc.getString("phase"))) {
            finalizeEpisode(doc);
        } else {
            // Guest left outside the celebration: treat as a wipe (safety fallback).
            logger.info("Guest left mid-game outside celebration; discarding without logging.");
        }
        resetToNonGame(doc);
        saveState(doc);
        return toView(doc);
    }

    @Override
    public HostQuestionFeed hostFeed() {
        requireHost();
        final Document doc = loadState();
        if (!gameMode(doc) || !GameState.Phase.SEGMENT.name().equals(doc.getString("phase"))) {
            return new HostQuestionFeed(null, List.of());
        }
        final Question current = currentQuestion(doc);
        final List<String> order = currentOrder(doc);
        final List<Question> next = new ArrayList<>();
        final int index = doc.getInteger("questionIndex", -1);
        for (int i = index + 1; i < order.size() && next.size() < 2; i++) {
            final Question q = loadQuestion(order.get(i));
            if (q != null) next.add(q);
        }
        return new HostQuestionFeed(current, next);
    }

    // ------------------------------------------------------------- state machine

    /** Steps the machine past any elapsed deadline; safe to call on every read. Saves when it moves. */
    private void lazyAdvance(final Document doc) {
        if (doc.getBoolean("paused", false)) return; // frozen while paused
        boolean dirty = false;
        for (int guard = 0; guard < 12; guard++) {
            final long now = now();
            final String phase = doc.getString("phase");
            final Long advanceAt = doc.getLong("advanceAt");
            final Long endsAt = doc.getLong("segmentEndsAt");
            final Long transitionEndsAt = doc.getLong("transitionEndsAt");
            final Long countdownEndsAt = doc.getLong("countdownEndsAt");

            if (GameState.Phase.SEGMENT.name().equals(phase)) {
                if (advanceAt != null && now >= advanceAt) {
                    advanceQuestion(doc); // the reveal is over; the next question shows
                    dirty = true;
                    continue;
                }
                if (endsAt != null && now >= endsAt) {
                    endSegment(doc, "TIMER");
                    dirty = true;
                    continue;
                }
                break;
            }
            if (GameState.Phase.TRANSITION.name().equals(phase)) {
                if (transitionEndsAt != null && now >= transitionEndsAt) {
                    // The bar is back in the new palette; the 5-second countdown plays.
                    doc.put("phase", GameState.Phase.COUNTDOWN.name());
                    doc.put("countdownEndsAt", now + COUNTDOWN_MS);
                    dirty = true;
                    continue;
                }
                break;
            }
            if (GameState.Phase.COUNTDOWN.name().equals(phase)) {
                if (countdownEndsAt != null && now >= countdownEndsAt) {
                    // The timer fires automatically — the round's music (played by the
                    // hosts, in OBS or the bar) is the on-air signifier it began.
                    startSegment(doc, doc.getInteger("segmentIndex", 0) + 1);
                    dirty = true;
                    continue;
                }
                break;
            }
            break; // LOBBY (waits for beginRounds), CELEBRATION (waits for guestLeft)
        }
        if (dirty) saveState(doc);
    }

    private void startSegment(final Document doc, final int segmentIndex) {
        if (segmentIndex > 6) {
            // Past The Interview: the show wraps into the celebration screen.
            doc.put("phase", GameState.Phase.CELEBRATION.name());
            doc.put("celebrationSince", now());
            doc.put("segmentIndex", 6);
            doc.put("segmentEndsAt", null);
            doc.put("advanceAt", null);
            return;
        }
        final Segment segment = Segment.timedOrder()[segmentIndex - 1];
        final long now = now();
        doc.put("phase", GameState.Phase.SEGMENT.name());
        doc.put("segmentIndex", segmentIndex);
        doc.put("segmentStartedAt", now);
        doc.put("segmentEndsAt", now + segment.getDurationSeconds() * 1000L);
        doc.put("transitionEndsAt", null);
        doc.put("countdownEndsAt", null);
        doc.put("advanceAt", null);
        doc.put("advanceReason", null);
        doc.put("reveal", null);
        doc.put("multiAwarded", 0);
        doc.put("questionIndex", -1);
        final Map<String, Integer> roundScores = roundMap(doc, "roundScores");
        final Map<String, Integer> roundAsked = roundMap(doc, "roundAsked");
        roundScores.putIfAbsent(segment.name(), 0);
        roundAsked.putIfAbsent(segment.name(), 0);
        doc.put("roundScores", roundScores);
        doc.put("roundAsked", roundAsked);
        advanceQuestion(doc); // the first question of the round goes up immediately
    }

    /** Moves to the next question (or ends the round when the order is exhausted). */
    private void advanceQuestion(final Document doc) {
        final List<String> order = currentOrder(doc);
        final int nextIndex = doc.getInteger("questionIndex", -1) + 1;
        if (order == null || nextIndex >= order.size()) {
            // The hosts exhausted the round's pool before the timer: the round ends
            // the same way a timer-out does.
            endSegment(doc, "EXHAUSTED");
            return;
        }
        doc.put("questionIndex", nextIndex);
        doc.put("reveal", null);
        doc.put("advanceAt", null);
        doc.put("advanceReason", null);
        doc.put("multiAwarded", 0);
        // A question counts as asked the moment it goes up on the bar.
        doc.put("askedCount", doc.getInteger("askedCount", 0) + 1);
        final Map<String, Integer> roundAsked = roundMap(doc, "roundAsked");
        final String name = currentSegment(doc).name();
        roundAsked.put(name, roundAsked.getOrDefault(name, 0) + 1);
        doc.put("roundAsked", roundAsked);
    }

    private void endSegment(final Document doc, final String reason) {
        final Segment segment = currentSegment(doc);
        if ("TIMER".equals(reason)) {
            doc.put("lastEvent", new Document("type", "TIMER_END").append("at", now()));
        }
        doc.put("advanceAt", null);
        doc.put("advanceReason", null);
        doc.put("reveal", null);
        if (segment == Segment.THE_INTERVIEW) {
            // The last round is done: the celebration screen holds until the guest
            // leaves the call, then the episode finalizes into the log.
            doc.put("phase", GameState.Phase.CELEBRATION.name());
            doc.put("celebrationSince", now());
            doc.put("segmentEndsAt", null);
        } else {
            doc.put("phase", GameState.Phase.TRANSITION.name());
            doc.put("transitionEndsAt", now() + TRANSITION_MS);
            doc.put("segmentEndsAt", null);
        }
    }

    private void awardPoint(final Document doc) {
        doc.put("totalScore", doc.getInteger("totalScore", 0) + 1);
        final Map<String, Integer> roundScores = roundMap(doc, "roundScores");
        final String name = currentSegment(doc).name();
        roundScores.put(name, roundScores.getOrDefault(name, 0) + 1);
        doc.put("roundScores", roundScores);
    }

    private void finalizeEpisode(final Document doc) {
        final var guestDoc = doc.get("guest", Document.class);
        if (guestDoc == null) return;
        final int season = doc.getInteger("season", questionService.currentSeason());
        final var collection = database.getCollection(EPISODES_COLLECTION);
        final int episodeNumber = (int) collection.countDocuments(Filters.eq("season", season)) + 1;
        final Map<String, Integer> roundScores = roundMap(doc, "roundScores");
        final Map<String, Integer> roundAsked = roundMap(doc, "roundAsked");
        final Map<String, Document> perRound = new LinkedHashMap<>();
        for (final Segment segment : Segment.timedOrder()) {
            perRound.put(segment.name(), new Document()
                    .append("asked", roundAsked.getOrDefault(segment.name(), 0))
                    .append("points", roundScores.getOrDefault(segment.name(), 0)));
        }
        final Guest guest = guestFrom(guestDoc);
        final Document episode = new Document()
                .append("season", season)
                .append("episodeNumber", episodeNumber)
                .append("date", new Date())
                .append("guest", guestDocument(guest))
                .append("perRound", perRound)
                .append("totalScore", doc.getInteger("totalScore", 0));
        collection.insertOne(episode);
        signupService.markPlayed(guest.twitchLogin(), season);
        logger.info("Episode {} logged for {} — {} points, season {}.",
                episodeNumber, guest.twitchLogin(), doc.getInteger("totalScore", 0), season);
    }

    private void resetToNonGame(final Document doc) {
        doc.put("mode", GameState.Mode.NONGAME.name());
        doc.put("phase", null);
        doc.put("paused", false);
        doc.put("pausedAt", null);
        doc.put("segmentIndex", 0);
        doc.put("segmentStartedAt", null);
        doc.put("segmentEndsAt", null);
        doc.put("transitionEndsAt", null);
        doc.put("countdownEndsAt", null);
        doc.put("advanceAt", null);
        doc.put("advanceReason", null);
        doc.put("reveal", null);
        doc.put("multiAwarded", 0);
        doc.put("guest", null);
        doc.put("contentRating", null);
        doc.put("roundScores", new HashMap<String, Integer>());
        doc.put("roundAsked", new HashMap<String, Integer>());
        doc.put("totalScore", 0);
        doc.put("askedCount", 0);
        doc.put("questionOrder", new HashMap<String, List<String>>());
        doc.put("questionIndex", -1);
        doc.put("celebrationSince", null);
        doc.put("lastEvent", null);
    }

    // -------------------------------------------------------------------- helpers

    private Document loadState() {
        final var doc = database.getCollection(STATE_COLLECTION)
                .find(new Document("_id", STATE_ID)).first();
        if (doc != null) return doc;
        final var fresh = new Document("_id", STATE_ID);
        resetToNonGame(fresh);
        fresh.put("mode", GameState.Mode.NONGAME.name());
        fresh.put("season", questionService.currentSeason());
        database.getCollection(STATE_COLLECTION).insertOne(fresh);
        return fresh;
    }

    private void saveState(final Document doc) {
        database.getCollection(STATE_COLLECTION).replaceOne(new Document("_id", STATE_ID), doc);
    }

    private GameState toView(final Document doc) {
        final boolean game = gameMode(doc);
        final String phaseName = doc.getString("phase");
        final int segmentIndex = doc.getInteger("segmentIndex", 0);
        final Segment segment = (segmentIndex >= 1 && segmentIndex <= 6)
                ? Segment.timedOrder()[segmentIndex - 1] : Segment.THE_GAME_BEGINS;

        GameState.QuestionView current = null;
        List<GameState.QuestionView> queue = List.of();
        if (game && GameState.Phase.SEGMENT.name().equals(phaseName)
                && doc.getInteger("questionIndex", -1) >= 0) {
            final List<String> order = currentOrder(doc);
            final int index = doc.getInteger("questionIndex", -1);
            final Question q = loadQuestion(order.get(index));
            if (q != null) {
                GameState.QuestionView view = questionService.sanitize(q);
                final var reveal = doc.get("reveal", Document.class);
                if (reveal != null) {
                    view = new GameState.QuestionView(
                            view.id(), view.text(), view.type(), view.choices(), view.multiCap(),
                            new GameState.Reveal(reveal.getInteger("chosenIndex"), reveal.getInteger("correctIndex"))
                    );
                }
                current = view;
                final List<GameState.QuestionView> next = new ArrayList<>();
                for (int i = index + 1; i < order.size() && next.size() < 2; i++) {
                    final Question nq = loadQuestion(order.get(i));
                    if (nq != null) next.add(questionService.sanitize(nq));
                }
                queue = next;
            }
        }

        final var guestDoc = doc.get("guest", Document.class);

        return new GameState(
                questionService.currentSeason(),
                game ? GameState.Mode.GAME : GameState.Mode.NONGAME,
                game && phaseName != null ? GameState.Phase.valueOf(phaseName) : null,
                doc.getBoolean("paused", false),
                segmentIndex,
                segment,
                doc.getLong("segmentStartedAt"),
                doc.getLong("segmentEndsAt"),
                doc.getLong("transitionEndsAt"),
                doc.getLong("countdownEndsAt"),
                doc.getLong("advanceAt"),
                guestDoc == null ? null : guestFrom(guestDoc),
                doc.getString("contentRating") == null ? null
                        : ContentRating.valueOf(doc.getString("contentRating")),
                Map.copyOf(roundMap(doc, "roundScores")),
                doc.getInteger("totalScore", 0),
                doc.getInteger("askedCount", 0),
                current,
                queue,
                doc.getLong("celebrationSince"),
                lastEventFrom(doc),
                now()
        );
    }

    private static GameState.LastEvent lastEventFrom(final Document doc) {
        final var ev = doc.get("lastEvent", Document.class);
        if (ev == null) return null;
        return new GameState.LastEvent(ev.getString("type"), ev.getLong("at") == null ? 0L : ev.getLong("at"));
    }

    private boolean gameMode(final Document doc) {
        return GameState.Mode.GAME.name().equals(doc.getString("mode"));
    }

    private void requirePhase(final Document doc, final GameState.Phase expected) {
        if (!gameMode(doc)) throw new InvalidDataException("No game is running.");
        if (!expected.name().equals(doc.getString("phase"))) {
            throw new InvalidDataException("The show isn't in that phase right now.");
        }
    }

    private void requireLiveQuestion(final Document doc) {
        requirePhase(doc, GameState.Phase.SEGMENT);
        if (doc.getInteger("questionIndex", -1) < 0) {
            throw new InvalidDataException("No question is up right now.");
        }
        final Long endsAt = doc.getLong("segmentEndsAt");
        if (!doc.getBoolean("paused", false) && endsAt != null && now() >= endsAt) {
            // The timer beat the host to it — the lazy advance will move the show on.
            throw new InvalidDataException("The round's timer just ran out.");
        }
    }

    private Segment currentSegment(final Document doc) {
        final int index = doc.getInteger("segmentIndex", 0);
        return index >= 1 && index <= 6 ? Segment.timedOrder()[index - 1] : Segment.THE_GAME_BEGINS;
    }

    @SuppressWarnings("unchecked")
    private List<String> currentOrder(final Document doc) {
        final var order = doc.get("questionOrder", Document.class);
        if (order == null) return List.of();
        final List<String> ids = order.get(currentSegment(doc).name(), List.class);
        return ids == null ? List.of() : ids;
    }

    private Map<String, Integer> roundMap(final Document doc, final String key) {
        final Map<String, Integer> result = new HashMap<>();
        final Object raw = doc.get(key);
        if (raw instanceof Map<?, ?> map) {
            for (final Map.Entry<?, ?> entry : map.entrySet()) {
                if (entry.getValue() instanceof Number n) {
                    result.put(String.valueOf(entry.getKey()), n.intValue());
                }
            }
        }
        return result;
    }

    private Question currentQuestion(final Document doc) {
        final List<String> order = currentOrder(doc);
        return loadQuestion(order.get(doc.getInteger("questionIndex", -1)));
    }

    private Question loadQuestion(final String id) {
        if (id == null) return null;
        final var doc = database.getCollection(QUESTION_COLLECTION)
                .find(new Document("id", id)).first();
        return doc == null ? null : StandardQuestionService.fromDocument(doc);
    }

    private static void shiftDeadline(final Document doc, final String key, final long shift) {
        final Long value = doc.getLong(key);
        if (value != null) doc.put(key, value + shift);
    }

    private static Document guestDocument(final Guest guest) {
        return new Document()
                .append("twitchLogin", guest.twitchLogin())
                .append("displayName", guest.displayName())
                .append("twitchUrl", guest.twitchUrl())
                .append("imageUrl", guest.imageUrl());
    }

    private static Guest guestFrom(final Document d) {
        return new Guest(
                d.getString("twitchLogin"),
                d.getString("displayName"),
                d.getString("twitchUrl"),
                d.getString("imageUrl")
        );
    }

    private static long now() {
        return System.currentTimeMillis();
    }

}
