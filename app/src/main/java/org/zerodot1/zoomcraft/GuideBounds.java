// SPDX-License-Identifier: AGPL-3.0-or-later
package org.zerodot1.zoomcraft;

/** Normalized reading-window bounds. Position spans the available travel. */
record GuideBounds(float top, float bottom) {
    static GuideBounds of(float position, float height) {
        float p = Float.isFinite(position) ? Math.max(0, Math.min(1, position)) : .5f;
        float h = Float.isFinite(height) ? Math.max(.04f, Math.min(1, height)) : .16f;
        float top = p * (1 - h);
        return new GuideBounds(top, Math.min(1, top + h));
    }
}
