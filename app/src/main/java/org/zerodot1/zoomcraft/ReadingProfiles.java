/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.content.Context;
import android.content.SharedPreferences;

/** Three locally editable presets. Only settings are stored. */
final class ReadingProfiles {
    static final String[] IDS = {"book", "invoice", "label"};
    record Profile(float zoom, MagnifierEngine.Filter filter) {}
    private final SharedPreferences preferences;

    ReadingProfiles(Context context) {
        preferences = context.getSharedPreferences("reading_profiles", Context.MODE_PRIVATE);
    }

    boolean valid(String id) {
        for (String candidate : IDS) if (candidate.equals(id)) return true;
        return false;
    }

    Profile load(String id) {
        if (!valid(id)) throw new IllegalArgumentException("Unknown profile");
        float zoom = id.equals("book") ? 1.5f : id.equals("invoice") ? 2f : 3f;
        String filter = id.equals("book") ? "WHITE_ON_BLACK" : id.equals("invoice") ? "HIGH_CONTRAST_MONO" : "NONE";
        try {
            return new Profile(Math.max(1, Math.min(16, preferences.getFloat(id + "_zoom", zoom))),
                    MagnifierEngine.Filter.valueOf(preferences.getString(id + "_filter", filter)));
        } catch (IllegalArgumentException invalid) {
            return new Profile(zoom, MagnifierEngine.Filter.NONE);
        }
    }

    void save(String id, float zoom, MagnifierEngine.Filter filter) {
        if (!valid(id)) throw new IllegalArgumentException("Unknown profile");
        preferences.edit().putFloat(id + "_zoom", zoom).putString(id + "_filter", filter.name()).apply();
    }
}
