package com.streamknockerz.service.model;

/**
 * The content rating the guest picks as the last pre-game question. Drives which
 * questions enter the shuffle for the four rated segments (Brain Twisterz, Okay Or
 * No Way, Never Have I Ever, Burning Bridges); Animal Karaoke and The Interview are
 * unaffected.
 */
public enum ContentRating {

    /** Only Mild questions. */
    MILD,

    /** The full pool: all questions, Mild and Spicy together, in the shuffle. */
    SPICY,

    /** Only Spicy questions. */
    EXTRA_SPICY

}
