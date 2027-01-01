/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;

/** Small bounded, opt-in HTTP/WebSocket server. One request per connection; no filesystem access. */
final class LocalControlServer implements AutoCloseable {
    interface Controls {
        void command(String command, String value);
    }

    interface Status {
        void changed(AppStatus status);
    }

    interface StateProvider {
        String jsonState();
    }

    private static final int PORT = 8765;
    private static final int MAX_HEADER = 8192;
    private static final int MAX_BODY = 512;
    private static final Pattern ZOOM_VALUE = Pattern.compile("(?:[1-9](?:\\.[0-9]{1,2})?|1[0-6](?:\\.[0-9]{1,2})?)");

    private volatile boolean micAllowed;
    private String html, icon, script;

    void configure(String page, String svg, String javascript, boolean video, boolean audio) {
        html = page;
        icon = svg;
        script = javascript;
        videoEnabled = video;
        micAllowed = audio;
        audioEnabled = audio;
    }

    boolean allowsMic() { return micAllowed; }

    void switchMic(boolean enabled) {
        audioEnabled = enabled && micAllowed && running;
        if (!audioEnabled) {
            audioReady = false;
            closeAudioClients();
        }
    }

    boolean hasAudio() { return audioEnabled; }

    private final Controls controls;
    private final Status status;
    private final StateProvider stateProvider;
    private final String licenseText;
    private final CopyOnWriteArrayList<String> cameraIds = new CopyOnWriteArrayList<>();
    private final List<ServerSocket> sockets = Collections.synchronizedList(new ArrayList<>());
    private final ExecutorService workers = Executors.newFixedThreadPool(16, r -> {
        Thread t = new Thread(r, "ZoomCraft-HTTP");
        t.setDaemon(true);
        return t;
    });
    private final Semaphore clients = new Semaphore(12);
    private final StreamGuard streams = new StreamGuard();
    private final Object frameLock = new Object();
    private final Object videoDemandLock = new Object();
    private int videoConsumers;
    private java.util.function.Consumer<Boolean> videoDemandListener = ignored -> { };
    private final AtomicReference<byte[]> latest = new AtomicReference<>();
    private final CopyOnWriteArrayList<Socket> audioClients = new CopyOnWriteArrayList<>();
    private final CopyOnWriteArrayList<Socket> activeClients = new CopyOnWriteArrayList<>();
    private final Set<String> allowedHosts = ConcurrentHashMap.newKeySet();

    private volatile boolean running;
    private volatile boolean closed;
    private volatile boolean videoEnabled;
    private volatile boolean audioEnabled;
    private volatile int audioRate = 16000;
    private volatile boolean audioReady;

    void setAudioRate(int rate) {
        if (rate == 16000 || rate == 44100 || rate == 48000) audioRate = rate;
    }

    int getAudioRate() { return audioRate; }

    // Install before start. Notifications are ordered under videoDemandLock and
    // must not block or call back into the server.
    void setVideoDemandListener(java.util.function.Consumer<Boolean> listener) {
        videoDemandListener = java.util.Objects.requireNonNull(listener);
    }

    private void acquireVideo() {
        synchronized (videoDemandLock) {
            if (++videoConsumers == 1) videoDemandListener.accept(true);
        }
    }

    private void releaseVideo() {
        synchronized (videoDemandLock) {
            if (--videoConsumers == 0) {
                clearFrame();
                videoDemandListener.accept(false);
            }
        }
    }

    LocalControlServer(Controls controls, Status status, StateProvider stateProvider, String licenseText, String[] cameraIds) {
        this.controls = controls;
        this.status = status;
        this.stateProvider = stateProvider;
        this.licenseText = licenseText;
        this.cameraIds.addAll(Arrays.asList(cameraIds.clone()));
    }

    void setCameraIds(String[] ids) {
        cameraIds.clear();
        cameraIds.addAll(Arrays.asList(ids.clone()));
    }

    boolean isVideoEnabled() {
        return running && videoEnabled;
    }

    void frame(byte[] jpeg) {
        synchronized (videoDemandLock) {
            if (videoConsumers > 0 && running && videoEnabled && jpeg != null && jpeg.length <= 16_000_000) {
                latest.set(jpeg);
                synchronized (frameLock) {
                    frameLock.notifyAll();
                }
            }
        }
    }

    void clearFrame() {
        latest.set(null);
        synchronized (frameLock) { frameLock.notifyAll(); }
    }

    synchronized String start() throws IOException {
        if (closed) throw new IOException("Server instance is already closed");
        if (running) return "Server läuft bereits";
        List<String> urls = new ArrayList<>();
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback()) continue;
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || !address.isSiteLocalAddress()) continue;
                    ServerSocket server = new ServerSocket();
                    server.setReuseAddress(false);
                    try {
                        server.bind(new InetSocketAddress(address, PORT), 8);
                    } catch (IOException bindError) {
                        try {
                            server.close();
                        } catch (IOException ignored) {
                        }
                        continue;
                    }
                    sockets.add(server);
                    String host = address.getHostAddress() + ":" + PORT;
                    allowedHosts.add(host);
                    urls.add("http://" + host + "/");
                }
            }
            if (urls.isEmpty()) throw new IOException("Keine private IPv4-Netzwerkadresse gefunden");
            running = true;
            for (ServerSocket server : new ArrayList<>(sockets)) {
                Thread t = new Thread(() -> accept(server), "ZoomCraft-Accept");
                t.setDaemon(true);
                t.start();
            }
            status.changed(AppStatus.of(AppStatus.Code.SERVER_ACTIVE, urls.size()));
            return String.join("\n", urls);
        } catch (Exception e) {
            closeSockets();
            allowedHosts.clear();
            running = false;
            if (e instanceof IOException io) throw io;
            throw new IOException("Serverstart fehlgeschlagen", e);
        }
    }

    private void accept(ServerSocket server) {
        while (running && !server.isClosed()) {
            try {
                Socket socket = server.accept();
                if (!socket.getInetAddress().isSiteLocalAddress() && !socket.getInetAddress().isLoopbackAddress()) {
                    socket.close();
                    continue;
                }
                socket.setSoTimeout(5000);
                socket.setTcpNoDelay(true);
                if (!clients.tryAcquire()) {
                    socket.close();
                    continue;
                }
                activeClients.add(socket);
                try {
                    workers.execute(() -> {
                        try (socket) {
                            handle(socket);
                        } catch (IOException ignored) {
                        } finally {
                            activeClients.remove(socket);
                            clients.release();
                        }
                    });
                } catch (RejectedExecutionException e) {
                    activeClients.remove(socket);
                    clients.release();
                    socket.close();
                }
            } catch (IOException e) {
                if (running) status.changed(AppStatus.of(AppStatus.Code.SERVER_INTERRUPTED));
            }
        }
    }

    private void handle(Socket socket) throws IOException {
        RequestInput in = new RequestInput(socket.getInputStream());
        long deadline = System.nanoTime() + 5_000_000_000L;
        ByteArrayOutputStream head = new ByteArrayOutputStream();
        int state = 0;
        int b;
        while (head.size() < MAX_HEADER && (b = readBefore(in, socket, deadline)) != -1) {
            head.write(b);
            state = (state == 0 && b == '\r') ? 1
                    : (state == 1 && b == '\n') ? 2
                    : (state == 2 && b == '\r') ? 3
                    : (state == 3 && b == '\n') ? 4
                    : (b == '\r' ? 1 : 0);
            if (state == 4) break;
        }
        if (state != 4) {
            response(socket, "400 Bad Request", "text/plain", "Bad request");
            return;
        }
        String header = head.toString(StandardCharsets.US_ASCII);
        String[] lines = header.split("\\r\\n");
        String[] first = lines[0].split(" ", 3);
        if (first.length != 3 || !first[2].startsWith("HTTP/1.")) {
            response(socket, "400 Bad Request", "text/plain", "Bad request");
            return;
        }
        String method = first[0];
        String target = first[1];
        String host = "";
        String origin = "";
        int content = 0;
        boolean hasLength = false;
        boolean hasHost = false, hasOrigin = false;
        boolean transferEncoding = false;
        for (int i = 1; i < lines.length; i++) {
            int colon = lines[i].indexOf(':');
            if (colon < 1 || !validHeaderName(lines[i].substring(0, colon))) {
                response(socket, "400 Bad Request", "text/plain", "Invalid header");
                return;
            }
            String name = lines[i].substring(0, colon).toLowerCase(Locale.ROOT);
            String rawValue = lines[i].substring(colon + 1);
            if (rawValue.chars().anyMatch(c -> (c < 32 && c != '\t') || c == 127)) {
                response(socket, "400 Bad Request", "text/plain", "Invalid header value");
                return;
            }
            String value = rawValue.trim();
            if (name.equals("host")) {
                if (hasHost) {
                    response(socket, "400 Bad Request", "text/plain", "Duplicate host");
                    return;
                }
                hasHost = true;
                host = value;
            }
            if (name.equals("origin")) {
                if (hasOrigin) {
                    response(socket, "400 Bad Request", "text/plain", "Duplicate origin");
                    return;
                }
                hasOrigin = true;
                origin = value;
            }
            if (name.equals("transfer-encoding")) transferEncoding = true;
            if (name.equals("content-length")) {
                if (hasLength) {
                    response(socket, "400 Bad Request", "text/plain", "Duplicate content length");
                    return;
                }
                hasLength = true;
                try {
                    content = Integer.parseInt(value);
                } catch (NumberFormatException ignored) {
                    content = -1;
                }
            }
        }
        // This server accepts only fixed-length request bodies. Reject ambiguous framing.
        if (transferEncoding || (hasLength && content < 0)) {
            response(socket, "400 Bad Request", "text/plain", "Invalid request framing");
            return;
        }
        if (!allowedHosts.contains(host) || (!origin.isEmpty() && !origin.equals("http://" + host))) {
            response(socket, "403 Forbidden", "text/plain", "Forbidden");
            return;
        }
        if (target.equals("/") && method.equals("GET")) {
            response(socket, "200 OK", "text/html; charset=utf-8", html);
            return;
        }
        if (target.equals("/icon.svg") && method.equals("GET")) {
            response(socket, "200 OK", "image/svg+xml", icon);
            return;
        }
        if (target.equals("/web.js") && method.equals("GET")) {
            response(socket, "200 OK", "text/javascript; charset=utf-8", script);
            return;
        }
        if (target.equals("/license") && method.equals("GET")) {
            response(socket, "200 OK", "text/plain; charset=utf-8",
                    licenseText + "\n\nZoomCraft Copyright (C) 2026 ZeroDot1. No warranty.\n");
            return;
        }
        if (target.equals("/cameras") && method.equals("GET") && videoEnabled) {
            StringBuilder json = new StringBuilder("[");
            String[] ids = cameraIds.toArray(new String[0]);
            for (int i = 0; i < ids.length; i++) {
                if (i > 0) json.append(',');
                json.append(jsonString(ids[i]));
            }
            json.append(']');
            response(socket, "200 OK", "application/json; charset=utf-8", json.toString());
            return;
        }
        if (target.equals("/state") && method.equals("GET")) {
            String json = stateProvider != null ? stateProvider.jsonState() : "{}";
            response(socket, "200 OK", "application/json; charset=utf-8", json);
            return;
        }
        if (target.equals("/audio.wav") && method.equals("GET") && audioEnabled && audioReady) {
            serveStream(socket, () -> sendAudio(socket, null, false));
            return;
        }
        if (target.equals("/live.mkv") && method.equals("GET") && videoEnabled && audioEnabled && audioReady) {
            serveStream(socket, true, () -> sendAudio(socket, null, true));
            return;
        }
        if (target.equals("/stream") && method.equals("GET") && videoEnabled) {
            serveStream(socket, true, () -> stream(socket));
            return;
        }
        if (target.equals("/audio") && method.equals("GET")
                && header.toLowerCase(Locale.ROOT).contains("upgrade: websocket")) {
            serveStream(socket, () -> websocket(socket, header, in));
            return;
        }
        if (target.equals("/control") && method.equals("POST")) {
            if (!allowedHosts.contains(host) || !origin.equals("http://" + host)) {
                response(socket, "403 Forbidden", "text/plain", "Cross-origin request rejected");
                return;
            }
            if (transferEncoding || !hasLength || content < 1 || content > MAX_BODY) {
                response(socket, "413 Content Too Large", "text/plain", "Invalid body size");
                return;
            }
            byte[] body = new byte[content];
            int received = 0;
            while (received < content) {
                int next = readBefore(in, socket, deadline);
                if (next < 0) break;
                body[received++] = (byte) next;
            }
            if (received != content) {
                response(socket, "400 Bad Request", "text/plain", "Incomplete body");
                return;
            }
            String form = new String(body, StandardCharsets.US_ASCII);
            int eq = form.indexOf('=');
            if (eq < 1 || form.indexOf('&') >= 0) {
                response(socket, "400 Bad Request", "text/plain", "Invalid command");
                return;
            }
            String command = form.substring(0, eq);
            String value;
            try {
                value = URLDecoder.decode(form.substring(eq + 1), StandardCharsets.UTF_8);
            } catch (IllegalArgumentException invalid) {
                response(socket, "400 Bad Request", "text/plain", "Invalid encoding");
                return;
            }
            if (command.equals("mic") ? !micAllowed || !(value.equals("true") || value.equals("false"))
                    : !videoEnabled || !isValidCommand(command, value)) {
                response(socket, "400 Bad Request", "text/plain", "Invalid command");
                return;
            }
            if (!reserveControl()) {
                response(socket, "429 Too Many Requests", "text/plain", "Slow down");
                return;
            }
            controls.command(command, value);
            response(socket, "204 No Content", "text/plain", "");
            return;
        }
        response(socket, "404 Not Found", "text/plain", "Not found");
    }

    private static boolean validHeaderName(String name) {
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean alphaNumeric = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9');
            if (!alphaNumeric && "!#$%&'*+-.^_|~".indexOf(c) < 0 && c != 96) return false;
        }
        return !name.isEmpty();
    }

    private interface StreamAction { void run() throws IOException; }

    private void serveStream(Socket socket, StreamAction action) throws IOException {
        serveStream(socket, false, action);
    }

    private void serveStream(Socket socket, boolean video, StreamAction action) throws IOException {
        if (!streams.enter(socket)) {
            response(socket, "503 Service Unavailable", "text/plain", "Stream limit reached");
            return;
        }
        if (video) acquireVideo();
        try { action.run(); }
        finally {
            if (video) releaseVideo();
            streams.leave(socket);
        }
    }

    private static final class RequestInput extends BufferedInputStream {
        RequestInput(java.io.InputStream input) { super(input); }
        boolean needsFill() { return pos >= count; }
    }

    private static int readBefore(RequestInput in, Socket socket, long deadline) throws IOException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new SocketTimeoutException("Request deadline exceeded");
        // Update the socket only before a possible blocking refill, not for each buffered byte.
        if (in.needsFill())
            socket.setSoTimeout((int) Math.max(1, Math.min(5000, (remaining + 999_999) / 1_000_000)));
        return in.read();
    }

    private long intervalStart;
    private int commandCount;

    private synchronized boolean reserveControl() {
        long now = System.nanoTime();
        if (intervalStart == 0 || now - intervalStart >= 1_000_000_000L) {
            intervalStart = now;
            commandCount = 0;
        }
        return ++commandCount <= 40;
    }

    boolean isValidCommand(String command, String value) {
        if (command.equals("zoom")) {
            return ZOOM_VALUE.matcher(value).matches() && Double.parseDouble(value) <= 16.0;
        }
        if (command.equals("filter")) return allowedFilter(value);
        if (command.equals("profile")) return value.equals("book") || value.equals("invoice") || value.equals("label");
        if (command.equals("automaticSharpness")) return value.equals("true") || value.equals("false");
        if (command.equals("noisePreference")) return value.matches("[012]");
        if (command.equals("contrast")) return value.equals("true") || value.equals("false");
        if (command.equals("sharpness")) return value.matches("(?:[0-2](?:\\.[0-9])?|3(?:\\.0)?)");
        if (command.equals("cameraId")) return cameraIds.contains(value);
        if (command.equals("layout")) return value.matches("[012]");
        if (command.equals("rotate")) return value.equals("90");
        if (command.equals("mirror")) return value.equals("toggle");
        if (command.equals("focus")) return value.matches("center|0\\.[0-9]{1,3},0\\.[0-9]{1,3}");

        if (command.equals("torch") || command.equals("freeze")) {
            return value.equals("true") || value.equals("false");
        }
        return false;
    }

    private static boolean allowedFilter(String v) {
        try {
            MagnifierEngine.Filter.valueOf(v);
            return true;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    static String jsonString(String v) {
        StringBuilder b = new StringBuilder("\"");
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < 32) b.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    private void websocket(Socket socket, String header, BufferedInputStream input) throws IOException {
        if (!audioEnabled || !audioReady) {
            response(socket, "404 Not Found", "text/plain", "Microphone stream is off");
            return;
        }
        String key = "";
        String host = "";
        String origin = "";
        for (String line : header.split("\\r\\n")) {
            String lower = line.toLowerCase(Locale.ROOT);
            if (lower.startsWith("sec-websocket-key:")) key = line.substring(line.indexOf(':') + 1).trim();
            if (lower.startsWith("host:")) host = line.substring(line.indexOf(':') + 1).trim();
            if (lower.startsWith("origin:")) origin = line.substring(line.indexOf(':') + 1).trim();
        }
        if (!allowedHosts.contains(host) || !origin.equals("http://" + host)) {
            response(socket, "403 Forbidden", "text/plain", "Cross-origin request rejected");
            return;
        }
        boolean validKey;
        try { validKey = Base64.getDecoder().decode(key).length == 16; }
        catch (IllegalArgumentException invalid) { validKey = false; }
        if (!validKey || !header.toLowerCase(Locale.ROOT).contains("sec-websocket-version: 13")) {
            response(socket, "400 Bad Request", "text/plain", "Bad websocket handshake");
            return;
        }
        try {
            byte[] accept = MessageDigest.getInstance("SHA-1")
                    .digest((key + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes(StandardCharsets.US_ASCII));
            String encoded = Base64.getEncoder().encodeToString(accept);
            BufferedOutputStream out = new BufferedOutputStream(socket.getOutputStream());
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: "
                    + encoded + "\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            // The HTTP reader may have already buffered the first WebSocket bytes.
            socket.setSoTimeout(5000);
            sendAudio(socket, input, false);
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        } finally {
            audioClients.remove(socket);
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    // One small queue per listener. Never block AudioRecord on a slow network.
    private final Set<java.util.concurrent.ArrayBlockingQueue<byte[]>> listeners =
            ConcurrentHashMap.newKeySet();

    void audio(byte[] pcm) {
        if (!running || !audioEnabled || pcm == null) return;
        audioReady = true;
        for (var queue : listeners) {
            if (!queue.offer(pcm)) {
                queue.poll();
                queue.offer(pcm);
            }
        }
    }

    private void sendAudio(Socket socket, BufferedInputStream websocketInput, boolean mixed) throws IOException {
        boolean websocket = websocketInput != null;
        int streamRate = audioRate;
        var queue = new java.util.concurrent.ArrayBlockingQueue<byte[]>(6);
        OutputStream out = new BufferedOutputStream(streams.output(socket));
        LiveMatroska mux = null;
        int[] muxSize = null;
        if (mixed) {
            byte[] first = awaitVideoFrame();
            if (first == null) {
                response(socket, "503 Service Unavailable", "text/plain", "Camera starting");
                return;
            }
            out.write(("HTTP/1.1 200 OK\r\nContent-Type: video/x-matroska\r\nCache-Control: no-store\r\n"
                    + "Cross-Origin-Resource-Policy: same-origin\r\nX-Content-Type-Options: nosniff\r\n"
                    + "Referrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            muxSize = jpegSize(first);
            mux = new LiveMatroska(out, muxSize[0], muxSize[1], streamRate);
        } else if (!websocket) {
            out.write(("HTTP/1.1 200 OK\r\nContent-Type: audio/wav\r\nCache-Control: no-store\r\n"
                    + "Accept-Ranges: none\r\nCross-Origin-Resource-Policy: same-origin\r\n"
                    + "X-Content-Type-Options: nosniff\r\nReferrer-Policy: no-referrer\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            // Unknown RIFF and data lengths for a non-seekable live stream.
            out.write(java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    .putInt(0x46464952).putInt(-1).putInt(0x45564157).putInt(0x20746d66)
                    .putInt(16).putShort((short)1).putShort((short)1).putInt(streamRate)
                    .putInt(streamRate * 2).putShort((short)2).putShort((short)16)
                    .putInt(0x61746164).putInt(-1).array());
            out.flush();
        }
        audioClients.add(socket);
        listeners.add(queue);
        byte[] prior = null;
        long start = System.nanoTime();
        try {
            // The stream header declares a fixed sample rate. End the response
            // when the input format changes so a new client gets a correct header.
            while (running && audioEnabled && audioRate == streamRate && !socket.isClosed()) {
                if (websocket && websocketInput.available() > 0
                        && !handleWebSocketControl(websocketInput, out)) break;
                byte[] block = queue.poll(3, java.util.concurrent.TimeUnit.SECONDS);
                if (block == null) break;
                if (websocket) {
                    out.write(0x82);
                    if (block.length < 126) out.write(block.length);
                    else {
                        out.write(126);
                        out.write(block.length >> 8);
                        out.write(block.length);
                    }
                }
                if (mux != null) {
                    byte[] current = latest.get();
                    // Matroska track dimensions are fixed for the lifetime of
                    // this response. End it if the camera changes format.
                    if (current == null) break;
                    if (current != prior && !Arrays.equals(muxSize, jpegSize(current))) break;
                    mux.write((System.nanoTime() - start) / 1000000L, current == prior ? null : current, block);
                    prior = current;
                } else out.write(block);
                out.flush();
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            listeners.remove(queue);
            audioClients.remove(socket);
        }
    }

    private byte[] awaitVideoFrame() {
        long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(5);
        synchronized (frameLock) {
            while (running && videoEnabled && latest.get() == null) {
                long remaining = deadline - System.nanoTime();
                if (remaining <= 0) break;
                try {
                    java.util.concurrent.TimeUnit.NANOSECONDS.timedWait(frameLock, remaining);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
            return latest.get();
        }
    }

    /** The browser sends masked control frames. Audio is server-to-client only. */
    private static boolean handleWebSocketControl(BufferedInputStream input, OutputStream out) throws IOException {
        var in = new java.io.DataInputStream(input);
        int first = in.readUnsignedByte(), second = in.readUnsignedByte();
        int opcode = first & 15, length = second & 127;
        if ((first & 0xf0) != 0x80 || (second & 0x80) == 0 || length > 125
                || (opcode != 8 && opcode != 9 && opcode != 10)) {
            throw new IOException("Invalid WebSocket control frame");
        }
        byte[] mask = new byte[4], payload = new byte[length];
        in.readFully(mask);
        in.readFully(payload);
        for (int i = 0; i < length; i++) payload[i] ^= mask[i & 3];
        if (opcode == 8 || opcode == 9) {
            out.write(opcode == 8 ? 0x88 : 0x8a);
            out.write(length);
            out.write(payload);
            out.flush();
        }
        return opcode != 8;
    }

    private static int[] jpegSize(byte[] frame) throws IOException {
        for (int i = 2; i + 9 < frame.length && frame[i] == -1; ) {
            int marker = frame[i + 1] & 255;
            if (marker == 192 || marker == 194)
                return new int[]{(frame[i+7] & 255) * 256 + (frame[i+8] & 255),
                        (frame[i+5] & 255) * 256 + (frame[i+6] & 255)};
            i += 2 + (frame[i+2] & 255) * 256 + (frame[i+3] & 255);
        }
        throw new IOException("Missing JPEG size");
    }

    private void closeAudioClients() {
        for (Socket s : audioClients) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
        audioClients.clear();
    }

    private void stream(Socket socket) throws IOException {
        BufferedOutputStream out = new BufferedOutputStream(streams.output(socket));
        out.write(("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=zcframe\r\nCache-Control: no-store, private\r\nReferrer-Policy: no-referrer\r\nCross-Origin-Resource-Policy: same-origin\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        out.flush();
        byte[] prior = null;
        long lastSent = System.nanoTime();
        while (running && videoEnabled && !socket.isClosed()) {
            byte[] frame = latest.get();
            long elapsed = System.nanoTime() - lastSent;
            // A frozen image still needs occasional writes to detect disconnected
            // clients and release their stream slots. Do not retain an empty stream forever.
            if (frame == null && elapsed > 10_000_000_000L) return;
            if (frame == null || (frame == prior && elapsed < 2_000_000_000L)) {
                synchronized (frameLock) {
                    try {
                        frameLock.wait(250);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
                continue;
            }
            out.write("--zcframe\r\nContent-Type: image/jpeg\r\nContent-Length: ".getBytes(StandardCharsets.US_ASCII));
            out.write(Integer.toString(frame.length).getBytes(StandardCharsets.US_ASCII));
            out.write("\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
            out.write(frame);
            out.write("\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            prior = frame;
            lastSent = System.nanoTime();
        }
    }

    private static void response(Socket s, String status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        BufferedOutputStream o = new BufferedOutputStream(s.getOutputStream());
        o.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "\r\nContent-Length: " + bytes.length
                + "\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\nCross-Origin-Resource-Policy: same-origin\r\nX-Content-Type-Options: nosniff\r\nContent-Security-Policy: default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:; connect-src 'self' ws://" + s.getLocalAddress().getHostAddress() + ":" + s.getLocalPort() + "; base-uri 'none'; object-src 'none'; form-action 'none'; frame-ancestors 'none'\r\nConnection: close\r\n\r\n")
                .getBytes(StandardCharsets.US_ASCII));
        o.write(bytes);
        o.flush();
    }

    private void closeSockets() {
        synchronized (sockets) {
            for (ServerSocket s : sockets) {
                try {
                    s.close();
                } catch (IOException ignored) {
                }
            }
            sockets.clear();
        }
        for (Socket s : activeClients) {
            try {
                s.close();
            } catch (IOException ignored) {
            }
        }
        activeClients.clear();
    }

    @Override
    public synchronized void close() {
        closed = true;
        running = false;
        videoEnabled = false;
        audioEnabled = false;
        latest.set(null);
        synchronized (frameLock) {
            frameLock.notifyAll();
        }
        closeAudioClients();
        closeSockets();
        streams.close();
        allowedHosts.clear();
        workers.shutdownNow();
        status.changed(AppStatus.of(AppStatus.Code.SERVER_STOPPED));
    }
}
