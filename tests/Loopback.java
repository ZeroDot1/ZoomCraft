/* SPDX-License-Identifier: AGPL-3.0-or-later */
package org.zerodot1.zoomcraft;

import java.io.ByteArrayOutputStream;
import java.net.*;
import java.util.Set;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;

// Host-only fixture. All media is synthetic and stays in memory.
public class Loopback {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) throws Exception {
        var address = InetAddress.getByName("127.0.0.1");
        var listener = new ServerSocket(0, 8, address);
        var host = "127.0.0.1:" + listener.getLocalPort();
        var assets = Path.of("app/src/main/assets");
        boolean video = args.length < 1 || Boolean.parseBoolean(args[0]);
        boolean audio = args.length < 2 || Boolean.parseBoolean(args[1]);
        var frozen = new java.util.concurrent.atomic.AtomicBoolean();
        var alive = new java.util.concurrent.atomic.AtomicBoolean(true);
        var dimensions = new java.util.concurrent.atomic.AtomicReference<>(new int[]{320, 180});
        var rate = new java.util.concurrent.atomic.AtomicInteger(16000);
        var noisy = new java.util.concurrent.atomic.AtomicBoolean();
        var videoDemand = new java.util.concurrent.atomic.AtomicBoolean();
        var frozenFrameNeeded = new java.util.concurrent.atomic.AtomicBoolean();
        var server = new LocalControlServer(new LocalControlServer.Controls() {
            public void command(String key, String value) {
                if (key.equals("freeze")) frozen.set(Boolean.parseBoolean(value));
                if (key.equals("mic")) instance.switchMic(Boolean.parseBoolean(value));
            }
        }, ignored -> {}, () -> "{\"video\":" + video + ",\"cameraReady\":" + video + ",\"audioRate\":" + rate.get() + ",\"allowed\":" + audio + ",\"mic\":" + instance.hasAudio()
                + ",\"micRequested\":" + instance.hasAudio()
                + ",\"frozen\":" + frozen.get()
                + ",\"filter\":\"NONE\",\"cameraId\":\"0\",\"zoom\":1}", "", new String[]{"0"});
        instance = server;
        server.setVideoDemandListener(needed -> {
            videoDemand.set(needed);
            if (needed) frozenFrameNeeded.set(true);
        });
        server.configure(Files.readString(assets.resolve("web.html")), Files.readString(assets.resolve("icon.svg")), Files.readString(assets.resolve("web.js")), video, audio);
        var type = server.getClass();
        var hosts = type.getDeclaredField("allowedHosts");
        hosts.setAccessible(true);
        ((Set<String>)hosts.get(server)).add(host);
        var running = type.getDeclaredField("running");
        running.setAccessible(true);
        running.set(server, true);
        var accept = type.getDeclaredMethod("accept", ServerSocket.class);
        accept.setAccessible(true);
        new Thread(() -> {
            try { accept.invoke(server, listener); }
            catch (Exception e) { throw new RuntimeException(e); }
        }).start();
        // Test-only stdin commands never expose additional HTTP endpoints.
        Thread commands = new Thread(() -> {
            try (var input = new java.io.BufferedReader(new java.io.InputStreamReader(System.in))) {
                String line;
                while ((line = input.readLine()) != null) {
                    switch (line) {
                        case "size=640x360" -> dimensions.set(new int[]{640, 360});
                        case "size=320x180" -> dimensions.set(new int[]{320, 180});
                        case "noise=on" -> noisy.set(true);
                        case "rate=44100" -> { rate.set(44100); server.setAudioRate(44100); }
                        case "close" -> { alive.set(false); return; }
                        default -> throw new IllegalArgumentException("Unknown fixture command");
                    }
                }
            } catch (java.io.IOException ignored) { }
        }, "Fixture-Commands");
        commands.setDaemon(true);
        commands.start();
        int[] previous = null;
        BufferedImage image = null;
        byte[] noisyFrame = null;
        server.audio(new byte[640]);
        System.out.println("http://" + host);
        try {
            for (int count = 0; count < 4500 && alive.get(); count++) {
                int[] size = dimensions.get();
                if (size != previous) {
                    image = new BufferedImage(size[0], size[1], BufferedImage.TYPE_INT_RGB);
                    previous = size;
                }
                if (video && videoDemand.get() && count % 2 == 0
                        && (!frozen.get() || frozenFrameNeeded.getAndSet(false))) {
                    if (noisy.get()) {
                        if (noisyFrame == null) {
                            var random = new java.util.Random(1);
                            for (int y = 0; y < size[1]; y++)
                                for (int x = 0; x < size[0]; x++) image.setRGB(x, y, random.nextInt(0x1000000));
                            var out = new ByteArrayOutputStream();
                            ImageIO.write(image, "jpg", out);
                            noisyFrame = out.toByteArray();
                        }
                        server.frame(noisyFrame.clone());
                    } else {
                        var out = new ByteArrayOutputStream();
                        image.setRGB(count % size[0], size[1] / 2, 0xffffff);
                        ImageIO.write(image, "jpg", out);
                        server.frame(out.toByteArray());
                    }
                }
                if (audio) server.audio(new byte[rate.get() / 50 * 2]);
                Thread.sleep(20);
            }
        } finally {
            server.close();
        }
        listener.close();
    }
    private static LocalControlServer instance;
}
