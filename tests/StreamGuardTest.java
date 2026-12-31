// SPDX-License-Identifier: AGPL-3.0-or-later
package org.zerodot1.zoomcraft;

import java.io.OutputStream;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class StreamGuardTest {
    public static void main(String[] args) throws Exception {
        CountDownLatch writing = new CountDownLatch(1), closed = new CountDownLatch(1);
        Socket socket = new Socket() {
            @Override public OutputStream getOutputStream() {
                return new OutputStream() {
                    @Override public void write(int value) {
                        writing.countDown();
                        try { closed.await(3, TimeUnit.SECONDS); }
                        catch (InterruptedException e) { Thread.currentThread().interrupt(); }
                    }
                };
            }
            @Override public void close() { closed.countDown(); }
        };
        try (StreamGuard guard = new StreamGuard()) {
            if (!guard.enter(socket)) throw new AssertionError("No slot");
            guard.check(System.nanoTime() + TimeUnit.SECONDS.toNanos(20));
            if (closed.getCount() == 0) throw new AssertionError("Idle stream closed");
            OutputStream out = guard.output(socket);
            Thread writer = new Thread(() -> {
                try { out.write(1); } catch (Exception e) { throw new RuntimeException(e); }
            });
            writer.start();
            if (!writing.await(2, TimeUnit.SECONDS)) throw new AssertionError("No write");
            guard.check(System.nanoTime() + TimeUnit.SECONDS.toNanos(20));
            if (closed.getCount() != 0) throw new AssertionError("Stalled write not closed");
            writer.join();
            guard.leave(socket);
        }
        System.out.println("Stream watchdog checks passed");
    }
}
