/* SPDX-License-Identifier: AGPL-3.0-or-later */
package org.zerodot1.zoomcraft;

public class Rotation {
    public static void main(String[] args) {
        for (int display : new int[]{0, 90, 180, 270}) {
            for (int offset : new int[]{0, 90, 180, 270}) {
                int preview = (display + offset) % 360;
                check(-1, display, offset, preview);
                check(display, display, offset, preview);
                check((360 - display) % 360, display, offset, preview);
            }
        }
        check(90, 0, 0, 90);
        check(270, 0, 0, 270);
        System.out.println("Stream rotation checks passed");
    }

    private static void check(int sensor, int display, int offset, int expected) {
        if (StreamRotation.degrees(sensor, display, offset) != expected)
            throw new AssertionError("sensor=" + sensor + ", display=" + display + ", offset=" + offset);
    }
}
