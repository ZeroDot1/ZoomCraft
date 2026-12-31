/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Reserves room for control requests and disconnects stalled stream writers. */
final class StreamGuard implements AutoCloseable {
    private static final long STALL_NANOS = TimeUnit.SECONDS.toNanos(10);
    private final Semaphore slots = new Semaphore(8);
    private final ConcurrentHashMap<Socket, AtomicLong> progress = new ConcurrentHashMap<>();
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "ZoomCraft-StreamWatchdog");
        thread.setDaemon(true);
        return thread;
    });

    StreamGuard() {
        watchdog.scheduleWithFixedDelay(this::check, 2, 2, TimeUnit.SECONDS);
    }

    boolean enter(Socket socket) {
        if (!slots.tryAcquire()) return false;
        progress.put(socket, new AtomicLong());
        return true;
    }

    OutputStream output(Socket socket) throws IOException {
        AtomicLong timestamp = progress.get(socket);
        OutputStream out = socket.getOutputStream();
        return new FilterOutputStream(out) {
            @Override public void write(int value) throws IOException {
                if (timestamp != null) timestamp.set(System.nanoTime());
                try { out.write(value); }
                finally { if (timestamp != null) timestamp.set(0); }
            }
            @Override public void write(byte[] bytes, int offset, int length) throws IOException {
                if (timestamp != null) timestamp.set(System.nanoTime());
                try { out.write(bytes, offset, length); }
                finally { if (timestamp != null) timestamp.set(0); }
            }
        };
    }

    void leave(Socket socket) {
        if (progress.remove(socket) != null) slots.release();
    }

    private void check() { check(System.nanoTime()); }

    void check(long now) {
        progress.forEach((socket, timestamp) -> {
            long started = timestamp.get();
            if (started != 0 && now - started > STALL_NANOS) {
                try { socket.close(); } catch (IOException ignored) { }
            }
        });
    }

    @Override public void close() {
        watchdog.shutdownNow();
        progress.keySet().forEach(socket -> {
            try { socket.close(); } catch (IOException ignored) { }
        });
    }
}
