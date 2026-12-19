package com.streamknockerz.service.model;

/**
 * One promo slot in the NonGame rotation. The hosts manage these from the Host
 * Panel (design: images, 3D text, and possibly 3D models; 20 seconds each,
 * cycling in the order arranged). imageUrl is optional — a promo can be a pure
 * text card or carry an image behind its text.
 */
public record Promo(
        String id,
        int order,
        String title,
        String tag,
        String imageUrl,
        boolean active
) {}
