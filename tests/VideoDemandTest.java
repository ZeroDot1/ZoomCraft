/* SPDX-License-Identifier: AGPL-3.0-or-later */
package org.zerodot1.zoomcraft;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

public class VideoDemandTest {
    public static void main(String[] args) throws Exception {
        LocalControlServer server = new LocalControlServer((a, b) -> {}, s -> {}, () -> "{}", "", new String[0]);
        List<Boolean> changes = new ArrayList<>();
        server.setVideoDemandListener(changes::add);
        Class<?> type = server.getClass();
        for (String name : new String[]{"running", "videoEnabled"}) {
            Field field = type.getDeclaredField(name);
            field.setAccessible(true);
            field.setBoolean(server, true);
        }
        Method acquire = type.getDeclaredMethod("acquireVideo");
        Method release = type.getDeclaredMethod("releaseVideo");
        acquire.setAccessible(true);
        release.setAccessible(true);
        Field latest = type.getDeclaredField("latest");
        latest.setAccessible(true);
        AtomicReference<?> frame = (AtomicReference<?>) latest.get(server);
        try {
            server.frame(new byte[]{1});
            if (frame.get() != null || !changes.isEmpty()) throw new AssertionError("Idle frame accepted");
            acquire.invoke(server);
            acquire.invoke(server);
            server.frame(new byte[]{2});
            if (frame.get() == null || !changes.equals(List.of(true))) throw new AssertionError("First demand");
            release.invoke(server);
            if (frame.get() == null || !changes.equals(List.of(true))) throw new AssertionError("Shared demand");
            release.invoke(server);
            server.frame(new byte[]{3});
            if (frame.get() != null || !changes.equals(List.of(true, false))) throw new AssertionError("Idle cleanup");
            acquire.invoke(server);
            release.invoke(server);
            if (!changes.equals(List.of(true, false, true, false))) throw new AssertionError("Reconnect");
        } finally {
            server.close();
        }
        System.out.println("Video demand lifecycle checks passed");
    }
}
