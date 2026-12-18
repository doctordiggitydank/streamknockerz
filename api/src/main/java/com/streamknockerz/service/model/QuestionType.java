package com.streamknockerz.service.model;

/**
 * How a question is scored.
 */
public enum QuestionType {

    /** Four choices; the host clicks the answer the guest chose. */
    MULTIPLE_CHOICE,

    /** No preset answers; the host judges with the Point / No Point buttons. */
    FREEFORM,

    /**
     * The guest answers with several names (Burning Bridges style). The host taps
     * Point once per name, up to {@code multiCap}, then advances. No Point awards
     * zero and advances.
     */
    MULTI

}
