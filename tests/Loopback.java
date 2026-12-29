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
        var frozen = new java.util.concurrent.atomic.AtomicBoolean();
        var server = new LocalControlServer(new LocalControlServer.Controls() {
            public void command(String key, String value) {
                if (key.equals("freeze")) frozen.set(Boolean.parseBoolean(value));
                if (key.equals("mic")) instance.switchMic(Boolean.parseBoolean(value));
            }
        }, ignored -> {}, () -> "{\"video\":true,\"cameraReady\":true,\"audioRate\":16000,\"allowed\":true,\"mic\":" + instance.hasAudio()
                + ",\"micRequested\":" + instance.hasAudio()
                + ",\"frozen\":" + frozen.get()
                + ",\"filter\":\"NONE\",\"cameraId\":\"0\",\"zoom\":1}", "", new String[]{"0"});
        instance = server;
        server.configure(Files.readString(assets.resolve("web.html")), Files.readString(assets.resolve("icon.svg")), Files.readString(assets.resolve("web.js")), true, true);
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
        BufferedImage image = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
        server.audio(new byte[640]);
        System.out.println("http://" + host);
        for (int count = 0; count < 4500; count++) {
            if (!frozen.get() && count % 2 == 0) {
                var out = new ByteArrayOutputStream();
                image.setRGB(count % 320, 80, 0xffffff);
                ImageIO.write(image, "jpg", out);
                server.frame(out.toByteArray());
            }
            server.audio(new byte[640]);
            Thread.sleep(20);
        }
        server.close();
        listener.close();
    }
    private static LocalControlServer instance;
}
