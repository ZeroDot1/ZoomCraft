/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.os.SystemClock;

/** Non-media measurements. Updated only on the graphics thread. */
final class RenderMetrics {
    record Snapshot(int cameraWidth, int cameraHeight, int streamWidth, int streamHeight, float fps) {}
    private volatile Snapshot snapshot = new Snapshot(0, 0, 0, 0, 0);
    private volatile long lastFrameMs;
    private long windowStart;
    private int frames;
    private int cameraWidth, cameraHeight, streamWidth, streamHeight;
    private float fps;

    void cameraSize(int width, int height) {
        cameraWidth = width;
        cameraHeight = height;
        streamWidth = streamHeight = 0;
        publish();
    }

    void streamSize(int width, int height) {
        if (streamWidth == width && streamHeight == height) return;
        streamWidth = width;
        streamHeight = height;
        publish();
    }

    void frame() {
        long now = SystemClock.elapsedRealtime();
        lastFrameMs = now;
        if (windowStart == 0) windowStart = now;
        frames++;
        long elapsed = now - windowStart;
        if (elapsed >= 1000) {
            fps = frames * 1000f / elapsed;
            frames = 0;
            windowStart = now;
            publish();
        }
    }

    private void publish() {
        snapshot = new Snapshot(cameraWidth, cameraHeight, streamWidth, streamHeight, fps);
    }

    Snapshot snapshot() {
        Snapshot current = snapshot;
        if (SystemClock.elapsedRealtime() - lastFrameMs > 2500)
            return new Snapshot(current.cameraWidth(), current.cameraHeight(),
                    current.streamWidth(), current.streamHeight(), 0);
        return current;
    }
}
