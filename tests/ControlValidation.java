/* SPDX-License-Identifier: AGPL-3.0-or-later */
package org.zerodot1.zoomcraft;

public final class ControlValidation {
    public static void main(String[] args) {
        try (var server = new LocalControlServer((key, value) -> {}, text -> {}, () -> "{}",
                "", new String[]{"0"})) {
            for (String value : new String[]{"1", "1.01", "10.5", "16", "16.00"}) {
                if (!server.isValidCommand("zoom", value)) throw new AssertionError("Rejected " + value);
            }
            for (String value : new String[]{"0", "16.01", "16.99", "17", "NaN", "Infinity", "1e2", ""}) {
                if (server.isValidCommand("zoom", value)) throw new AssertionError("Accepted " + value);
            }
        }
        System.out.println("Control validation checks passed");
    }
}
