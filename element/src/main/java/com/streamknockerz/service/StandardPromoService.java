package com.streamknockerz.service;

import com.google.inject.Inject;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.client.model.Updates;
import com.streamknockerz.service.model.Promo;
import dev.getelements.elements.sdk.model.exception.InvalidDataException;
import dev.getelements.elements.sdk.model.exception.NotFoundException;
import dev.getelements.elements.sdk.model.user.User;
import dev.getelements.elements.sdk.service.user.UserService;
import org.bson.Document;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Standard PromoService — CRUD over sk_promos, the NonGame rotation roster.
 * Every write is host-gated (the panel is host-only anyway; the gate is defense
 * in depth). The collection seeds itself with the launch placeholder slate on
 * first read, so the panel starts manageable rather than empty.
 */
public class StandardPromoService implements PromoService {

    public static final String COLLECTION = "sk_promos";

    private final MongoDatabase database;
    private final UserService userService;
    private final StandardHostService hostService;

    @Inject
    public StandardPromoService(
            final MongoDatabase database,
            final UserService userService,
            final StandardHostService hostService) {
        this.database = database;
        this.userService = userService;
        this.hostService = hostService;
    }

    @Override
    public List<Promo> active() {
        seedIfEmpty();
        final List<Promo> result = new ArrayList<>();
        for (final var doc : database.getCollection(COLLECTION)
                .find(Filters.eq("active", true)).sort(Sorts.ascending("order"))) {
            result.add(fromDoc(doc));
        }
        return result;
    }

    @Override
    public List<Promo> all() {
        seedIfEmpty();
        hostService.requireHost(userService.getCurrentUser());
        final List<Promo> result = new ArrayList<>();
        for (final var doc : database.getCollection(COLLECTION).find().sort(Sorts.ascending("order"))) {
            result.add(fromDoc(doc));
        }
        return result;
    }

    @Override
    public Promo create(final String title, final String tag, final String imageUrl, final boolean active, final boolean spotlight, final String channel) {
        hostService.requireHost(userService.getCurrentUser());
        final String cleanTitle = requireTitle(title);
        int nextOrder = 0;
        for (final var doc : database.getCollection(COLLECTION).find()) {
            nextOrder = Math.max(nextOrder, doc.getInteger("order", 0) + 1);
        }
        final Document doc = new Document()
                .append("id", UUID.randomUUID().toString())
                .append("order", nextOrder)
                .append("title", cleanTitle)
                .append("tag", blankToNull(tag))
                .append("imageUrl", blankToNull(imageUrl))
                .append("active", active)
                .append("spotlight", spotlight)
                .append("channel", blankToNull(channel));
        database.getCollection(COLLECTION).insertOne(doc);
        return fromDoc(doc);
    }

    @Override
    public Promo update(final String id, final String title, final String tag, final String imageUrl, final Boolean active, final Boolean spotlight, final String channel) {
        hostService.requireHost(userService.getCurrentUser());
        final var updates = new ArrayList<org.bson.conversions.Bson>();
        if (title != null) updates.add(Updates.set("title", requireTitle(title)));
        if (tag != null) updates.add(Updates.set("tag", blankToNull(tag)));
        if (imageUrl != null) updates.add(Updates.set("imageUrl", blankToNull(imageUrl)));
        if (active != null) updates.add(Updates.set("active", active));
        if (spotlight != null) updates.add(Updates.set("spotlight", spotlight));
        if (channel != null) updates.add(Updates.set("channel", blankToNull(channel)));
        if (updates.isEmpty()) throw new InvalidDataException("Nothing to update.");
        var updated = database.getCollection(COLLECTION)
                .findOneAndUpdate(Filters.eq("id", id), Updates.combine(updates));
        if (updated == null) throw new NotFoundException("No such promo.");
        return fromDoc(updated);
    }

    @Override
    public void delete(final String id) {
        hostService.requireHost(userService.getCurrentUser());
        final var result = database.getCollection(COLLECTION).deleteOne(Filters.eq("id", id));
        if (result.getDeletedCount() == 0) throw new NotFoundException("No such promo.");
    }

    @Override
    public void reorder(final List<String> ids) {
        hostService.requireHost(userService.getCurrentUser());
        if (ids == null || ids.isEmpty()) throw new InvalidDataException("Nothing to reorder.");
        final var remaining = new ArrayList<String>();
        for (final var doc : database.getCollection(COLLECTION).find().sort(Sorts.ascending("order"))) {
            final var id = doc.getString("id");
            if (!ids.contains(id)) remaining.add(id);
        }
        final var ordered = new ArrayList<String>(ids);
        ordered.addAll(remaining);
        int order = 0;
        for (final String id : ordered) {
            database.getCollection(COLLECTION).updateOne(Filters.eq("id", id), Updates.set("order", order++));
        }
    }

    /** Seeds the launch placeholder slate exactly once, so the panel starts manageable. */
    private void seedIfEmpty() {
        if (database.getCollection(COLLECTION).find().first() != null) return;
        final List<Document> seed = List.of(
                promoDoc(0, "Doodle or Die", "A Weekly Art Game Show Hosted By A Murderous Robot", null),
                promoDoc(1, "Fake The Music", "A Monthly Community Event featuring comedy music written by YOU!", null),
                promoDoc(2, "Fake The Music: The Official Party Game", "Coming Soon", null),
                promoDoc(3, "DJ STIMMZ", "Music to stimulate your #$%&@!", null),
                promoDoc(4, "Dank.Productions", "Home of the shows you stalk at 2 AM", null),
                promoDoc(5, "DoctorDiggityDank", "The coolest #$%&@! on Twitch", null),
                promoDoc(6, "Knock Responsibly", "New guests every week", null)
        );
        database.getCollection(COLLECTION).insertMany(seed);
    }

    private Document promoDoc(final int order, final String title, final String tag, final String imageUrl) {
        return new Document()
                .append("id", UUID.randomUUID().toString())
                .append("order", order)
                .append("title", title)
                .append("tag", tag)
                .append("imageUrl", imageUrl)
                .append("active", true);
    }

    private Promo fromDoc(final Document doc) {
        return new Promo(
                doc.getString("id"),
                doc.getInteger("order", 0),
                doc.getString("title"),
                doc.getString("tag"),
                doc.getString("imageUrl"),
                doc.getBoolean("active", true),
                doc.getBoolean("spotlight", false),
                doc.getString("channel")
        );
    }

    private String requireTitle(final String title) {
        if (title == null || title.isBlank()) throw new InvalidDataException("A promo needs a title.");
        return title.trim();
    }

    private String blankToNull(final String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public UserService getUserService() {
        return userService;
    }

}
