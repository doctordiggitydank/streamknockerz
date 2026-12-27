package com.streamknockerz.service;

import com.streamknockerz.service.model.Promo;

import java.util.List;

/**
 * The NonGame promo rotation — what the bar cycles during NonGame mode, managed
 * by the hosts from the Host Panel. The 20-second-per-slot rotation and the
 * arranged order live client-side on the bar; this service owns the roster.
 */
@dev.getelements.elements.sdk.annotation.ElementServiceExport
public interface PromoService {

    /** Active promos in their arranged order (public — the bar's rotation). */
    List<Promo> active();

    /** Every promo in the arranged order, active or not (the host panel's view). */
    List<Promo> all();

    /** Creates a promo, appended to the end of the order. */
    Promo create(String title, String tag, String imageUrl, boolean active, boolean spotlight, String channel);

    /** Updates a promo's fields (null leaves a field unchanged). */
    Promo update(String id, String title, String tag, String imageUrl, Boolean active, Boolean spotlight, String channel);

    /** Deletes a promo by id. */
    void delete(String id);

    /** Reorders: the ids in their new arrangement (ids omitted keep relative order, appended). */
    void reorder(List<String> ids);
}
