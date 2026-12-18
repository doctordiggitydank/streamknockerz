package com.streamknockerz.service;

import dev.getelements.elements.sdk.annotation.ElementServiceExport;

import com.streamknockerz.service.model.ContentRating;
import com.streamknockerz.service.model.GameState;
import com.streamknockerz.service.model.Guest;

/**
 * The game brain. Owns the whole state machine: NonGame mode, the lobby, the six
 * timed segments, the between-round transition and countdown, the celebration, the
 * pause, scoring, forfeits, skips, and the mid-game departure rule.
 *
 * The state advances lazily on read: any {@link #getState()} call first steps the
 * machine forward past any elapsed deadline (timer end -> transition -> countdown ->
 * next segment; answer reveal -> next question). No background threads; the bar's
 * polling drives everything.
 */
@ElementServiceExport
public interface GameStateService {

    /** The current state, after advancing past any elapsed deadlines. */
    GameState getState();

    /**
     * Host starts a game for a guest. Resolves the guest's Twitch profile (typed-in
     * login; auto-detection of StreamTogether participants is a research item), picks
     * the rating, and moves the bar into Game mode on The Game Begins lobby. Also
     * pre-selects this game's question order per segment from the season's pool,
     * filtered by the rating.
     */
    GameState startGame(Guest guest, ContentRating rating);

    /**
     * Host kicks off the first round from the lobby. After this, the chain is fully
     * automatic: each round ends on its timer, runs the transition + countdown, and
     * starts the next round until The Interview is done.
     */
    GameState beginRounds();

    /**
     * Host control: flips NonGame / Game mode. The color palette rides the same
     * switch. During a celebration, leaving Game mode finalizes and logs the episode.
     */
    GameState setMode(GameState.Mode mode);

    /**
     * Host control: pause the timer / put a full pause on the show (a last resort).
     * While paused, every deadline freezes; resuming shifts the remaining time.
     */
    GameState setPaused(boolean paused);

    /** Host control: skip the current question. Zero points for the player; advances. */
    GameState skipQuestion();

    /** Host control: forfeit the current segment. Zero points for the round; the timer is forfeit too. */
    GameState forfeitSegment();

    /**
     * Host clicks the answer the guest chose (MULTIPLE_CHOICE). Scores 1 for a correct
     * pick, 0 otherwise, shows the reveal on the bar (a wrong pick darkens, the correct
     * answer highlights) for about a second, then the next question appears.
     */
    GameState answer(int choiceIndex);

    /**
     * Host judging for FREEFORM and MULTI questions. {@code point=true} scores 1 and
     * advances (FREEFORM) or adds +1 up to the question's cap without advancing
     * (MULTI). {@code point=false} scores nothing and advances.
     */
    GameState judge(boolean point);

    /** Host control: advance to the next question immediately (MULTI lets partial points stand). */
    GameState nextQuestion();

    /** Host control: nudge the guest's total score by -1 / +1 (fixing mis-clicks). */
    GameState adjust(int delta);

    /**
     * Host ends the game mid-flight because the guest left on purpose: the score is
     * wiped and the statistics removed as if the call never happened. Nothing is
     * logged; the guest is eligible to be knocked again this season. The bar returns
     * to NonGame mode.
     */
    GameState endAndWipe();

    /**
     * Host marks the guest as having left the call after the celebration screen: the
     * episode is finalized, logged with its stats, and the bar returns to NonGame mode.
     */
    GameState guestLeft();

    /**
     * Host Panel feed: the question on the bar right now WITH its correct answer
     * (multiple choice shows all answers with the correct one highlighted), plus the
     * next two in line with theirs.
     */
    com.streamknockerz.service.model.HostQuestionFeed hostFeed();

}
