package com.streamknockerz.service.model;

/**
 * One promo slot in the NonGame rotation. The hosts manage these from the Host
 * Panel (design: images, 3D text, and possibly 3D models; 20 seconds each,
 * cycling in the order arranged). imageUrl is optional — a promo can be a pure
 * text card or carry an image behind its text. A SPOTLIGHT promo ignores its own
 * art and renders the "StreamKnockerz Friends" tile: a random streamer from the
 * season leaderboard each time the slot comes around.
 */
/**
 * One promo slot in the NonGame rotation. The hosts manage these from the Host
 * Panel (design: images, 3D text, and possibly 3D models; 20 seconds each,
 * cycling in the order arranged). imageUrl is optional — a promo can be a pure
 * text card or carry an image behind its text.
 *
 * Two special renderings ride dedicated fields:
 *  - SPOTLIGHT promos render the "StreamKnockerz Friends" tile: a random
 *    streamer from the season leaderboard each time the slot comes around.
 *  - CHANNEL promos carry a `channel` (a Twitch login) and render that
 *    channel's banner + avatar + Twitch URL — the Friends format for a fixed
 *    streamer (operator direction, 2026-12-27).
 */
public record Promo(
        String id,
        int order,
        String title,
        String tag,
        String imageUrl,
        boolean active,
        boolean spotlight,
        String channel
) {}
