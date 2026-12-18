package com.streamknockerz.service;

import com.streamknockerz.service.model.ContentRating;
import com.streamknockerz.service.model.GameState;
import com.streamknockerz.service.model.Question;
import com.streamknockerz.service.model.Segment;

import java.util.List;

/**
 * The season's question pool. Questions live in a Google Spreadsheet the hosts
 * author; at the start of a season the sheet is integrated once (converted to this
 * pool) and stays fixed until the next season — never updated mid-season.
 *
 * Until the hosts deliver the real sheet, a placeholder pool ships with the element
 * so the show can be rehearsed end to end.
 */
@dev.getelements.elements.sdk.annotation.ElementServiceExport
public interface QuestionService {

    /** The current season number. */
    int currentSeason();

    /**
     * Replaces the current season's question pool. Primary host only. (Mid-season
     * imports are discouraged by the design; this endpoint exists for the
     * once-per-season integration.)
     */
    int importQuestions(List<Question> questions);

    /**
     * The pool for one segment, filtered by the guest's content rating and ordered for
     * a single game: a fresh random order everywhere except The Interview, which keeps
     * its stored (established) order every show.
     */
    List<Question> pickOrder(Segment segment, ContentRating rating);

    /**
     * The question view handed to the public bar: correct answers stripped. The reveal
     * (chosen/correct) rides separately in the game state for the moment after an answer.
     */
    GameState.QuestionView sanitize(Question question);

    /** Pool size for one segment, for the panel's info display. */
    int poolSize(Segment segment);

}
