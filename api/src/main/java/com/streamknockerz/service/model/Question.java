package com.streamknockerz.service.model;

/**
 * One question in a season's pool. Questions live in a Google Spreadsheet the hosts
 * author; the import converts them to this shape. {@code rating} is null for segments
 * without a Mild/Spicy split (Animal Karaoke, The Interview).
 */
public record Question(
        String id,
        Segment segment,
        ContentRating rating,
        String text,
        QuestionType type,
        /** MULTIPLE_CHOICE only: the answer options, in display order. */
        java.util.List<String> choices,
        /** MULTIPLE_CHOICE only: the index of the correct answer. */
        Integer correctIndex,
        /** MULTI only: the maximum names the guest can list (1..5). */
        Integer multiCap
) {

    public Question {
        if (multiCap == null || multiCap < 1) multiCap = 1;
        if (multiCap > 5) multiCap = 5;
    }

}
