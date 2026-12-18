package com.streamknockerz.service.model;

import java.util.List;
import java.util.Map;

/**
 * The complete, bar-safe view of the game — what the Stream Bar and the Host Panel
 * poll. Everything here is safe for the public bar: correct answers are NOT included
 * (the panel gets those from /host/questions). The server advances the state machine
 * lazily on read, so this snapshot is always current.
 */
public record GameState(
        /** The current season number. */
        int season,
        /** NONGAME or GAME — the host flips this; the palette rides the same switch. */
        Mode mode,
        /** What the game is doing right now (only meaningful when mode is GAME). */
        Phase phase,
        /** True while the hosts have frozen the show (a last resort). */
        boolean paused,
        /** Index of the current segment in the running order (0-6; 0 = the lobby). */
        int segmentIndex,
        Segment segment,
        /** Epoch ms when the current segment's timer started; null while untimed/paused. */
        Long segmentStartedAt,
        /** Epoch ms when the current segment's timer ends; null while untimed/paused. */
        Long segmentEndsAt,
        /** Epoch ms when the current transition (5s down + 10s hidden + 5s up) finishes. */
        Long transitionEndsAt,
        /** Epoch ms when the 5-second countdown finishes and the timer fires. */
        Long countdownEndsAt,
        /** Epoch ms when the on-bar answer reveal ends and the next question shows. */
        Long advanceAt,
        Guest guest,
        ContentRating contentRating,
        /** Points scored per segment this game (segment enum name -> points). */
        Map<String, Integer> roundScores,
        /** The guest's total score this game. */
        int totalScore,
        /** Questions asked to the guest so far this game (for the stats). */
        int questionsAsked,
        /** The question on the bar right now, sanitized (no correct answers), with any reveal. */
        QuestionView currentQuestion,
        /** The next two questions in line, sanitized (no correct answers). */
        List<QuestionView> questionQueue,
        /** Epoch ms when the celebration screen appeared (game over). */
        Long celebrationSince,
        /** The last notable event, for the bar's sound cues (SKIP, TIMER_END). */
        LastEvent lastEvent,
        /** Server clock at render time — lets clients compute timers without trusting their own clock. */
        long serverTime
) {

    public enum Mode { NONGAME, GAME }

    public record LastEvent(String type, long at) {}

    public enum Phase {
        /** The pre-game lobby: rules explainer, rotating 3D logo. Untimed. */
        LOBBY,
        /** A round is live: timer running, questions on the bar. */
        SEGMENT,
        /** The 20 seconds between rounds: 5s slide down, 10s hidden, 5s slide up. */
        TRANSITION,
        /** The 5-second countdown before the next timer fires (shown on the bar). */
        COUNTDOWN,
        /** The celebration screen: final score, thanks, fireworks — until the guest leaves. */
        CELEBRATION
    }

    /**
     * A question as the public bar may see it. No correct answers — those go to the
     * Host Panel from /host/questions. {@code reveal} is only present for the moment
     * after the guest answers (a wrong pick darkens, the correct answer highlights).
     */
    public record QuestionView(
            String id,
            String text,
            QuestionType type,
            List<String> choices,
            Integer multiCap,
            Reveal reveal
    ) {}

    public record Reveal(
            /** The index the guest picked (null for freeform/multi). */
            Integer chosenIndex,
            /** The index that was correct (MULTIPLE_CHOICE only). */
            Integer correctIndex
    ) {}

}
