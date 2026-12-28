/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import java.io.IOException;
import java.io.OutputStream;

/** Only invoked by the local Save button. Publish the picture after the PNG is complete. */
final class StillImage {
    private StillImage() {}

    static boolean write(ContentResolver resolver, Bitmap image) {
        Uri pending = null;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, "ZoomCraft-" + System.currentTimeMillis() + ".png");
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/ZoomCraft");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            pending = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (pending == null) return false;
            try (OutputStream out = resolver.openOutputStream(pending, "w")) {
                if (out == null || !image.compress(Bitmap.CompressFormat.PNG, 100, out)) return false;
            }
            values.clear();
            values.put(MediaStore.Images.Media.IS_PENDING, 0);
            if (resolver.update(pending, values, null, null) != 1) return false;
            pending = null;
            return true;
        } catch (IOException | RuntimeException error) {
            return false;
        } finally {
            image.recycle();
            if (pending != null) {
                try { resolver.delete(pending, null, null); }
                catch (RuntimeException ignored) { }
            }
        }
    }
}
