/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

final class StreamRotation {
    private StreamRotation() {}

    static int degrees(int sensor, int display, int offset) {
        // Match the visible preview when the display has followed the phone.
        // On a locked display the physical sensor can be on a different axis.
        boolean sameAxis = sensor >= 0 && sensor % 180 == display % 180;
        int clockwise = sensor < 0 || sameAxis ? display : sensor;
        return (clockwise + offset) % 360;
    }
}
