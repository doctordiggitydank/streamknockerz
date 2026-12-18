package com.streamknockerz.service.model;

/**
 * The six timed game segments, in the confirmed running order, plus the untimed
 * pre-game lobby. The lobby is not scored and has no duration; it exists so the
 * hosts can explain the rules while the bar shows the rotating 3D logo.
 */
public enum Segment {

    THE_GAME_BEGINS(0, null),
    BRAIN_TWISTERZ(1, 180),
    OKAY_OR_NO_WAY(2, 120),
    ANIMAL_KARAOKE(3, 120),
    NEVER_HAVE_I_EVER(4, 120),
    BURNING_BRIDGES(5, 60),
    THE_INTERVIEW(6, 180);

    /** Position in the running order (0 = the pre-game lobby). */
    private final int order;

    /** Segment duration in seconds; null for the untimed lobby. */
    private final Integer durationSeconds;

    Segment(final int order, final Integer durationSeconds) {
        this.order = order;
        this.durationSeconds = durationSeconds;
    }

    public int getOrder() {
        return order;
    }

    public Integer getDurationSeconds() {
        return durationSeconds;
    }

    /** The six timed segments (everything after the lobby), in running order. */
    public static Segment[] timedOrder() {
        return new Segment[] { BRAIN_TWISTERZ, OKAY_OR_NO_WAY, ANIMAL_KARAOKE, NEVER_HAVE_I_EVER, BURNING_BRIDGES, THE_INTERVIEW };
    }

}
