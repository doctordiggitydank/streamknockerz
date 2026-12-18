package com.streamknockerz.service.model;

import java.util.List;

/**
 * The Host Panel's full view of the question queue: the question on the bar right now
 * WITH the correct answer (multiple choice shows all answers with the correct one
 * highlighted), plus the next two in line with theirs.
 */
public record HostQuestionFeed(
        Question current,
        List<Question> next
) {}
