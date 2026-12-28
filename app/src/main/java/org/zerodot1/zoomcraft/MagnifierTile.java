/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.app.PendingIntent;
import android.content.Intent;
import android.service.quicksettings.TileService;

public final class MagnifierTile extends TileService {
    @Override public void onClick() {
        Intent open = new Intent(this, MainActivity.class)
                .setAction(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_ACCESSIBILITY_SHORTCUT_TARGET)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        startActivityAndCollapse(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE));
    }
}
