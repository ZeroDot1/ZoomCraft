/*
 * Copyright (C) 2027 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later.
 */
package org.zerodot1.zoomcraft;

/** Conservative policies shared by camera and renderer. Camera2 mode values are stable API constants. */
final class ImageTuning {
    static final int AUTO = 0, OFF = 1, QUALITY = 2;
    private static final int NR_OFF = 0, NR_FAST = 1, NR_HIGH_QUALITY = 2, NR_MINIMAL = 3;

    private ImageTuning() { }

    /** Return -1 to leave the device template unchanged when no known mode is advertised. */
    static int noiseMode(int preference, int[] supported) {
        if (supported == null) return -1;
        if (preference == OFF && contains(supported, NR_OFF)) return NR_OFF;
        if (preference == QUALITY && contains(supported, NR_HIGH_QUALITY)) return NR_HIGH_QUALITY;
        for (int mode : new int[]{NR_FAST, NR_MINIMAL, NR_OFF}) {
            if (contains(supported, mode)) return mode;
        }
        return -1;
    }

    private static boolean contains(int[] modes, int target) {
        for (int mode : modes) if (mode == target) return true;
        return false;
    }

    /** Smoothly reduce sharpening and noise amplification in dark scenes. */
    static float dimFactor(float luminance) {
        if (!Float.isFinite(luminance)) return 0f;
        float t = Math.max(0f, Math.min(1f, (luminance - .10f) / .25f));
        return 1f - t * t * (3f - 2f * t);
    }

    static float sharpness(float base, float luminance, boolean automatic) {
        return automatic ? base * (1f - .55f * dimFactor(luminance)) : base;
    }

    static float noiseFloor(float luminance, boolean automatic) {
        return automatic ? .012f * dimFactor(luminance) : 0f;
    }
}
