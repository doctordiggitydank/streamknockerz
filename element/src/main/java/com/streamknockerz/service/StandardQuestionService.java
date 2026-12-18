package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.streamknockerz.service.model.ContentRating;
import com.streamknockerz.service.model.GameState;
import com.streamknockerz.service.model.Question;
import com.streamknockerz.service.model.QuestionType;
import com.streamknockerz.service.model.Segment;
import jakarta.inject.Named;
import org.bson.Document;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Standard QuestionService. The season's question pool lives in Mongo
 * (collection: sk_questions). Until the hosts deliver the real spreadsheet, a
 * placeholder pool ships with the element so the show can be rehearsed end to end;
 * a season import (primary host, once per season) replaces it wholesale.
 */
public class StandardQuestionService implements QuestionService {

    private static final Logger logger = LoggerFactory.getLogger(StandardQuestionService.class);

    static final String COLLECTION = "sk_questions";
    static final String CONFIG_COLLECTION = "sk_config";
    static final String SEASON_DOC_ID = "season";

    public static final String SEASON_NUMBER_KEY = "sk.season.number";

    private final MongoDatabase database;
    private final int seasonNumber;

    @Inject
    public StandardQuestionService(
            final MongoDatabase database,
            @Named(SEASON_NUMBER_KEY) final String seasonNumber
    ) {
        this.database = database;
        int parsed = 1;
        if (seasonNumber != null && !seasonNumber.isBlank()) {
            try {
                parsed = Integer.parseInt(seasonNumber.trim());
            } catch (final NumberFormatException e) {
                logger.warn("Unparseable season number '{}'; defaulting to 1.", seasonNumber);
            }
        }
        this.seasonNumber = parsed;
        ensureLoaded();
    }

    @Override
    public int currentSeason() {
        final var doc = database.getCollection(CONFIG_COLLECTION)
                .find(Filters.eq("_id", SEASON_DOC_ID)).first();
        return doc == null ? seasonNumber : doc.getInteger("number", seasonNumber);
    }

    @Override
    public int importQuestions(final List<Question> questions) {
        final var collection = database.getCollection(COLLECTION);
        collection.deleteMany(new Document());
        int order = 0;
        for (final Question q : questions) {
            collection.insertOne(toDocument(q, seasonNumber, order++));
        }
        collection.createIndex(new Document("segment", 1).append("season", 1));
        logger.info("Imported {} questions for season {}.", questions.size(), seasonNumber);
        return questions.size();
    }

    @Override
    public List<Question> pickOrder(final Segment segment, final ContentRating rating) {
        ensureLoaded();
        final var collection = database.getCollection(COLLECTION);
        final var filters = new ArrayList<>(List.of(
                Filters.eq("segment", segment.name()),
                Filters.eq("season", currentSeason())
        ));
        // The rating filter only applies to the four rated segments. Animal Karaoke
        // and The Interview have no Mild/Spicy split: every version gets the same list.
        if (segment != Segment.ANIMAL_KARAOKE && segment != Segment.THE_INTERVIEW && segment != Segment.THE_GAME_BEGINS) {
            switch (rating == null ? ContentRating.SPICY : rating) {
                case MILD -> filters.add(Filters.eq("rating", ContentRating.MILD.name()));
                case EXTRA_SPICY -> filters.add(Filters.eq("rating", ContentRating.SPICY.name()));
                case SPICY -> { /* the full pool: all questions, Mild and Spicy together */ }
            }
        }
        final List<Question> pool = new ArrayList<>();
        for (final var doc : collection.find(Filters.and(filters)).sort(new Document("order", 1))) {
            pool.add(fromDocument(doc));
        }
        // The Interview keeps its established order, every show. Everything else is
        // a fresh random order for each game.
        if (segment != Segment.THE_INTERVIEW) {
            Collections.shuffle(pool);
        }
        return pool;
    }

    @Override
    public GameState.QuestionView sanitize(final Question question) {
        if (question == null) return null;
        return new GameState.QuestionView(
                question.id(),
                question.text(),
                question.type(),
                question.choices(),
                question.multiCap(),
                null
        );
    }

    @Override
    public int poolSize(final Segment segment) {
        ensureLoaded();
        return (int) database.getCollection(COLLECTION)
                .countDocuments(Filters.eq("segment", segment.name()));
    }

    /** Seeds the placeholder pool exactly once (empty collection only). */
    private void ensureLoaded() {
        final var collection = database.getCollection(COLLECTION);
        if (collection.countDocuments() > 0) return;
        try (final InputStream in = getClass().getResourceAsStream("/sk-seed-questions.json")) {
            if (in == null) {
                logger.warn("No seed questions found on the classpath; the pool is empty.");
                return;
            }
            final String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            final var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
            final var tree = mapper.readTree(json);
            int order = 0;
            for (final var node : tree) {
                final List<String> choices = new ArrayList<>();
                if (node.hasNonNull("choices")) {
                    node.get("choices").forEach(c -> choices.add(c.asText()));
                }
                final Question q = new Question(
                        UUID.randomUUID().toString(),
                        Segment.valueOf(node.get("segment").asText()),
                        node.hasNonNull("rating") ? ContentRating.valueOf(node.get("rating").asText()) : null,
                        node.get("text").asText(),
                        QuestionType.valueOf(node.get("type").asText()),
                        choices.isEmpty() ? null : choices,
                        node.hasNonNull("correctIndex") ? node.get("correctIndex").asInt() : null,
                        node.hasNonNull("multiCap") ? node.get("multiCap").asInt() : null
                );
                collection.insertOne(toDocument(q, seasonNumber, order++));
            }
            collection.createIndex(new Document("segment", 1).append("season", 1));
            logger.info("Seeded {} placeholder questions for season {} (real spreadsheet pending).",
                    order, seasonNumber);
        } catch (final Exception e) {
            logger.error("Failed to seed the question pool.", e);
        }
    }

    static Document toDocument(final Question q, final int season, final int order) {
        final Document d = new Document()
                .append("_id", UUID.randomUUID().toString())
                .append("id", q.id())
                .append("season", season)
                .append("segment", q.segment().name())
                .append("rating", q.rating() == null ? null : q.rating().name())
                .append("type", q.type().name())
                .append("text", q.text())
                .append("multiCap", q.multiCap())
                .append("order", order);
        if (q.choices() != null) d.append("choices", q.choices());
        if (q.correctIndex() != null) d.append("correctIndex", q.correctIndex());
        return d;
    }

    static Question fromDocument(final Document doc) {
        final List<String> raw = doc.getList("choices", String.class);
        return new Question(
                doc.getString("id"),
                Segment.valueOf(doc.getString("segment")),
                doc.getString("rating") == null ? null : ContentRating.valueOf(doc.getString("rating")),
                doc.getString("text"),
                QuestionType.valueOf(doc.getString("type")),
                raw,
                doc.getInteger("correctIndex"),
                doc.getInteger("multiCap")
        );
    }

}
