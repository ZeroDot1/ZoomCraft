/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.graphics.SurfaceTexture;
import android.hardware.display.DisplayManager;
import android.os.Binder;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import java.util.Arrays;
import java.util.Locale;

/**
 * Foreground service that owns the MagnifierEngine, LocalControlServer, and persisted settings
 * so the LAN browser server and camera/microphone stream stay alive in the background.
 */
public final class ZoomCraftService extends Service {
    static final String ACTION_STOP_SERVER = "org.zerodot1.zoomcraft.STOP_SERVER";
    private static final String CHANNEL_ID = "zoomcraft_server";
    private static final int NOTIF_ID = 1001;
    private static final String PREFS_NAME = "zoomcraft_prefs";
    private static final String KEY_CAMERA = "camera_id";
    private static final String KEY_ZOOM = "zoom";
    private static final String KEY_FILTER = "filter";
    private static final String KEY_ROTATION_OFFSET = "rotation_offset_v2";
    private static final String KEY_MIRROR_X = "mirror_x_v2";
    private static final String KEY_ORIENTATION_TRANSFORM_V3 = "orientation_transform_v3";

    interface UiCallback {
        void onStatus(AppStatus status);
        void onCameraIds(String[] ids);
        void onServerStateChanged(boolean running, String urls);
        void onRemoteControl(String command, String value);
        void onLightingWarning(int condition);
        void onFocusResult(boolean focused);
    }

    final class LocalBinder extends Binder {
        ZoomCraftService getService() {
            return ZoomCraftService.this;
        }
    }

    private final IBinder binder = new LocalBinder();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private SharedPreferences prefs;
    private MagnifierEngine engine;
    private volatile LocalControlServer server;
    private android.view.OrientationEventListener orientation;
    private DisplayManager displayManager;
    private final DisplayManager.DisplayListener displayListener = new DisplayManager.DisplayListener() {
        @Override public void onDisplayAdded(int displayId) { }
        @Override public void onDisplayRemoved(int displayId) { }
        @Override public void onDisplayChanged(int displayId) {
            if (displayId == android.view.Display.DEFAULT_DISPLAY) {
                refreshRotation();
            }
        }
    };
    private int quadrant = -1;
    private volatile Object activeSession;
    private volatile int layoutMode;

    int layoutMode() { return layoutMode; }

    void setLayoutMode(int mode) {
        layoutMode = mode;
        prefs.edit().putInt("layout", mode).apply();
        engine.setLayoutMode(mode);
    }

    private String asset(String name) throws java.io.IOException {
        try (var in = getAssets().open(name)) {
            return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
    }
    private volatile UiCallback uiCallback;

    private volatile String[] cameraIds = new String[0];
    private volatile String selectedCamera;
    private volatile float zoom = 1f;
    private volatile MagnifierEngine.Filter filter = MagnifierEngine.Filter.NONE;
    private int micDeviceId = MicrophoneCapture.SYSTEM_DEFAULT;
    private int rotationOffset;
    private volatile boolean mirrorX;
    private volatile boolean frozen;
    private volatile boolean torch;
    private volatile boolean cameraReady;
    private volatile boolean microphoneReady;
    private volatile boolean autoContrast;
    private volatile float sharpness = 1.5f;
    private String serverUrls = "";
    private volatile AppStatus lastStatus = AppStatus.of(AppStatus.Code.NONE);

    @Override
    public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        selectedCamera = prefs.getString(KEY_CAMERA, null);
        zoom = Math.max(1f, Math.min(16f, prefs.getFloat(KEY_ZOOM, 1f)));
        try {
            filter = MagnifierEngine.Filter.valueOf(prefs.getString(KEY_FILTER, MagnifierEngine.Filter.NONE.name()));
        } catch (IllegalArgumentException ignored) {
            filter = MagnifierEngine.Filter.NONE;
        }
        if (prefs.contains("mic_id")) prefs.edit().remove("mic_id").apply();
        if (!prefs.getBoolean(KEY_ORIENTATION_TRANSFORM_V3, false)) {
            // Previous releases applied Camera2's clockwise values directly as OpenGL
            // counterclockwise angles and allowed automatic front-camera mirroring. Reset
            // saved compensation once so the corrected, unmirrored source starts at auto mode.
            rotationOffset = 0;
            mirrorX = false;
            prefs.edit()
                    .putInt(KEY_ROTATION_OFFSET, 0)
                    .putBoolean(KEY_MIRROR_X, false)
                    .putBoolean(KEY_ORIENTATION_TRANSFORM_V3, true)
                    .apply();
        } else {
            rotationOffset = prefs.getInt(KEY_ROTATION_OFFSET, 0);
            mirrorX = prefs.getBoolean(KEY_MIRROR_X, false);
        }

        engine = new MagnifierEngine(getApplicationContext(), new MagnifierEngine.Listener() {
            @Override
            public void onMicrophoneReady(boolean ready) { microphoneReady = ready; }
            @Override
            public void onLighting(int condition) {
                UiCallback cb = uiCallback;
                if (cb != null && condition != 0) ui.post(() -> cb.onLightingWarning(condition));
            }
            @Override
            public void onFocusResult(boolean focused) {
                UiCallback cb = uiCallback;
                if (cb != null) ui.post(() -> cb.onFocusResult(focused));
            }
            @Override
            public void onMicrophoneRate(int rate) {
                LocalControlServer current = server;
                if (current != null) current.setAudioRate(rate);
            }

            @Override
            public void onCameraReady(boolean ready) {
                cameraReady = ready;
                LocalControlServer current = server;
                if (!ready && current != null) current.clearFrame();
                if (ready) {
                    lastStatus = AppStatus.of(AppStatus.Code.NONE);
                    UiCallback cb = uiCallback;
                    if (cb != null) ui.post(() -> cb.onStatus(AppStatus.of(AppStatus.Code.NONE)));
                }
            }

            @Override
            public void onJpeg(byte[] jpeg) {
                LocalControlServer s = server;
                if (s != null) s.frame(jpeg);
            }

            @Override
            public void onStatus(AppStatus text) {
                if (text.code() == AppStatus.Code.MIC_UNAVAILABLE) {
                    LocalControlServer current = server;
                    if (current != null) current.switchMic(false);
                }
                lastStatus = text;
                UiCallback cb = uiCallback;
                if (cb != null) ui.post(() -> cb.onStatus(text));
            }

            @Override
            public void onCameraIds(String[] ids) {
                cameraIds = ids;
                if (ids.length > 0 && (selectedCamera == null || !Arrays.asList(ids).contains(selectedCamera))) {
                    selectedCamera = ids[0];
                    prefs.edit().putString(KEY_CAMERA, selectedCamera).apply();
                }
                LocalControlServer s = server;
                if (s != null) s.setCameraIds(ids);
                UiCallback cb = uiCallback;
                if (cb != null) ui.post(() -> cb.onCameraIds(ids));
                if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        && selectedCamera != null) {
                    ui.post(() -> { if (uiCallback != null || sharesVideo()) startCameraIfPermitted(); });
                }
            }
        });
        setLayoutMode(prefs.getInt("layout", 0));
        displayManager = (DisplayManager) getSystemService(DISPLAY_SERVICE);
        if (displayManager != null) displayManager.registerDisplayListener(displayListener, ui);
        orientation = new android.view.OrientationEventListener(this) {
            @Override public void onOrientationChanged(int degrees) {
                if (engine == null) return;
                // Flat on a reading stand, the sensor cannot tell which edge is up.
                if (degrees < 0) {
                    if (quadrant >= 0) {
                        quadrant = -1;
                        engine.setDeviceAngle(-1);
                    }
                    return;
                }
                int next = ((degrees + 45) / 90) % 4;
                if (next != quadrant && Math.abs(degrees - Math.round(degrees / 90f) * 90) < 35) {
                    quadrant = next;
                    engine.setDeviceAngle(next * 90);
                    engine.refreshRotation();
                }
            }
        };
        engine.setZoom(zoom);
        engine.setFilter(filter);
        autoContrast = prefs.getBoolean("auto_contrast", false);
        sharpness = prefs.getFloat("sharpness", 1.5f);
        engine.setAutoContrast(autoContrast);
        engine.setSharpness(sharpness);
        engine.setAutomaticSharpness(prefs.getBoolean("automatic_sharpness", true));
        engine.setNoisePreference(prefs.getInt("noise_preference", ImageTuning.AUTO));
        engine.setLightingWarnings(prefs.getBoolean("lighting_warnings", true));
        engine.setRotationOffset(rotationOffset);
        engine.setMirrorX(mirrorX);
        engine.setAudioSink(data -> {
            LocalControlServer s = server;
            if (s != null) s.audio(data);
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP_SERVER.equals(intent.getAction())) {
            stopServer();
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    @Override
    public IBinder onBind(Intent intent) {
        return binder;
    }

    void setUiCallback(UiCallback callback) {
        this.uiCallback = callback;
        if (callback != null) {
            if (cameraIds.length > 0) callback.onCameraIds(cameraIds);
            if (lastStatus.code() != AppStatus.Code.NONE) callback.onStatus(lastStatus);
            callback.onServerStateChanged(isServerRunning(), serverUrls);
        }
    }

    RenderMetrics.Snapshot metrics() { return engine == null ? null : engine.metrics(); }
    String getSelectedCamera() { return selectedCamera; }
    String[] getCameraIds() { return cameraIds; }
    float getZoom() { return zoom; }
    MagnifierEngine.Filter getFilter() { return filter; }
    int getMicDeviceId() { return micDeviceId; }
    boolean isMirrored() { return mirrorX; }
    boolean isFrozen() { return frozen; }
    boolean isTorch() { return torch; }
    boolean sharesVideo() { return server != null && server.isVideoEnabled(); }
    boolean allowsMic() { return server != null && server.allowsMic(); }
    boolean micActive() { return server != null && server.hasAudio(); }
    boolean isServerRunning() { return server != null; }
    String getServerUrls() { return serverUrls; }

    void startCameraIfPermitted() {
        if (engine != null && selectedCamera != null
                && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            engine.start(selectedCamera);
        }
    }

    void stopCameraIfServerOff() {
        if ((server == null || !server.isVideoEnabled()) && engine != null) {
            engine.stop();
        }
    }

    void attachPreview(SurfaceTexture st, int width, int height) {
        if (engine != null) engine.attachPreview(st, width, height);
    }

    void detachPreview() {
        if (engine != null) engine.detachPreview();
    }

    void refreshRotation() {
        if (engine != null) engine.refreshRotation();
    }

    void cycleRotationOffset() {
        // The GL model matrix uses counter-clockwise positive angles; the visible ↻
        // control promises a clockwise step, so store the opposite signed offset.
        rotationOffset = (rotationOffset + 270) % 360;
        prefs.edit().putInt(KEY_ROTATION_OFFSET, rotationOffset).apply();
        if (engine != null) engine.setRotationOffset(rotationOffset);
    }

    void toggleMirrorX() {
        mirrorX = !mirrorX;
        prefs.edit().putBoolean(KEY_MIRROR_X, mirrorX).apply();
        if (engine != null) engine.setMirrorX(mirrorX);
    }

    void selectCamera(String id) {
        if (id == null || id.equals(selectedCamera)) return;
        selectedCamera = id;
        prefs.edit().putString(KEY_CAMERA, id).apply();
        startCameraIfPermitted();
    }

    void setZoom(float z) {
        zoom = Math.max(1f, Math.min(16f, z));
        prefs.edit().putFloat(KEY_ZOOM, zoom).apply();
        if (engine != null) engine.setZoom(zoom);
    }

    void setFilter(MagnifierEngine.Filter f) {
        filter = f;
        prefs.edit().putString(KEY_FILTER, f.name()).apply();
        if (engine != null) engine.setFilter(f);
    }

    boolean autoContrast() { return autoContrast; }
    float sharpness() { return sharpness; }
    void setAutoContrast(boolean enabled) {
        autoContrast = enabled;
        prefs.edit().putBoolean("auto_contrast", enabled).apply();
        if (engine != null) engine.setAutoContrast(enabled);
    }
    void setSharpness(float value) {
        sharpness = Math.max(0, Math.min(3, value));
        prefs.edit().putFloat("sharpness", sharpness).apply();
        if (engine != null) engine.setSharpness(sharpness);
    }
    boolean automaticSharpness() { return prefs.getBoolean("automatic_sharpness", true); }
    void setAutomaticSharpness(boolean enabled) {
        prefs.edit().putBoolean("automatic_sharpness", enabled).apply();
        if (engine != null) engine.setAutomaticSharpness(enabled);
    }
    int noisePreference() { return prefs.getInt("noise_preference", ImageTuning.AUTO); }
    void setNoisePreference(int value) {
        int bounded = Math.max(ImageTuning.AUTO, Math.min(ImageTuning.QUALITY, value));
        prefs.edit().putInt("noise_preference", bounded).apply();
        if (engine != null) engine.setNoisePreference(bounded);
    }
    boolean lightingWarnings() { return prefs.getBoolean("lighting_warnings", true); }
    void setLightingWarnings(boolean enabled) {
        prefs.edit().putBoolean("lighting_warnings", enabled).apply();
        if (engine != null) engine.setLightingWarnings(enabled);
    }

    void loadProfile(String id) {
        ReadingProfiles.Profile profile = new ReadingProfiles(this).load(id);
        setZoom(profile.zoom());
        setFilter(profile.filter());
    }

    void saveProfile(String id) {
        new ReadingProfiles(this).save(id, zoom, filter);
    }

    void setFrozen(boolean value) {
        frozen = value;
        if (engine != null) engine.freeze(value);
    }

    private boolean saving;

    void saveStill(java.util.function.Consumer<Boolean> done) {
        if (saving || !frozen || engine == null) {
            done.accept(false);
            return;
        }
        saving = true;
        engine.readStill(image -> new Thread(() -> {
            boolean success = image != null && StillImage.write(getContentResolver(), image);
            ui.post(() -> {
                saving = false;
                done.accept(success);
            });
        }, "ZoomCraft-PNG").start());
    }

    void setFrozenTransform(float zoom, float panX, float panY) {
        if (engine != null) engine.setFrozenTransform(zoom, panX, panY);
    }

    void setTorch(boolean value) {
        torch = value;
        if (engine != null) engine.setTorch(value);
    }

    void triggerFocus(float normX, float normY) {
        if (engine != null) engine.triggerFocus(normX, normY);
    }

    void setMicrophoneDevice(int id) {
        micDeviceId = id;
        if (engine != null) engine.setMicrophoneDevice(id);
    }

    void setMicrophoneEnabled(boolean enabled) {
        if (engine != null) engine.setMicrophoneEnabled(enabled);
    }

    void startServer(String licenseText, boolean video, boolean audio) {
        if (server != null) return;
        ensureNotificationChannel();
        int fgType = ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE;
        if (video && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            fgType |= ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA;
        }
        if (audio && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            fgType |= ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE;
        }
        try {
            startForeground(NOTIF_ID, buildNotification(), fgType);
            startService(new Intent(this, ZoomCraftService.class));
        } catch (RuntimeException failure) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            if (uiCallback != null) {
                uiCallback.onServerStateChanged(false, "");
                uiCallback.onStatus(AppStatus.of(AppStatus.Code.SERVER_START_FAILED));
            }
            return;
        }

        Object session = new Object();
        activeSession = session;
        LocalControlServer fresh = new LocalControlServer(
                (command, value) -> ui.post(() -> { if (server != null && activeSession == session) handleRemoteCommand(command, value); }),
                message -> {
                    if (session != activeSession) return;
                    lastStatus = message;
                    UiCallback cb = uiCallback;
                    if (cb != null) ui.post(() -> cb.onStatus(message));
                },
                this::buildJsonState,
                licenseText,
                cameraIds);
        fresh.setVideoDemandListener(needed -> ui.post(() -> {
            if (server == fresh && activeSession == session && engine != null) {
                engine.setJpegEnabled(needed);
            }
        }));
        server = fresh;

        new Thread(() -> {
            try {
                fresh.configure(asset("web.html"), asset("icon.svg"), asset("web.js"), video, audio);
                String urls = fresh.start();
                ui.post(() -> {
                    if (server == fresh) {
                        serverUrls = urls;
                        if (video) {
                            quadrant = -1;
                            engine.setDeviceAngle(-1);
                            orientation.enable();
                            startCameraIfPermitted();
                        }
                        if (fresh.hasAudio()) setMicrophoneEnabled(true);
                        UiCallback cb = uiCallback;
                        if (cb != null) cb.onServerStateChanged(true, urls);
                    } else {
                        new Thread(fresh::close, "ZoomCraft-Cancel").start();
                    }
                });
            } catch (Exception e) {
                fresh.close();
                ui.post(() -> {
                    if (server == fresh) {
                        server = null;
                        stopSelf();
                        serverUrls = "";
                        stopForeground(STOP_FOREGROUND_REMOVE);
                        UiCallback cb = uiCallback;
                        if (cb != null) {
                            cb.onServerStateChanged(false, "");
                            cb.onStatus(AppStatus.of(AppStatus.Code.SERVER_START_FAILED));
                        }
                    }
                });
            }
        }, "ZoomCraft-ServerStart").start();
    }

    void stopServer() {
        LocalControlServer old = server;
        if (old != null) {
            server = null;
            serverUrls = "";
            orientation.disable();
            activeSession = null;
            new Thread(old::close, "ZoomCraft-Stop").start();
            if (engine != null) {
                engine.setJpegEnabled(false);
                engine.setMicrophoneEnabled(false);
            }
            stopForeground(STOP_FOREGROUND_REMOVE);
            UiCallback cb = uiCallback;
            if (cb != null) cb.onServerStateChanged(false, "");
            stopSelf();
        }
    }

    private String buildJsonState() {
        LocalControlServer current = server;
        if (current == null || !current.isVideoEnabled()) {
            return String.format(Locale.ROOT, "{\"video\":false,\"mic\":%b,\"micRequested\":%b,\"audioRate\":%d,\"allowed\":%b}",
                    microphoneReady, current != null && current.hasAudio(), current == null ? 16000 : current.getAudioRate(), current != null && current.allowsMic());
        }
        return String.format(Locale.ROOT,
                "{\"cameraId\":%s,\"zoom\":%.1f,\"filter\":%s,\"frozen\":%b,\"torch\":%b,\"video\":%b,\"cameraReady\":%b,\"mic\":%b,\"micRequested\":%b,\"audioRate\":%d,\"allowed\":%b,\"layout\":%d,\"mirror\":%b,\"autoContrast\":%b,\"sharpness\":%.1f,\"automaticSharpness\":%b,\"noisePreference\":%d}",
                LocalControlServer.jsonString(selectedCamera == null ? "" : selectedCamera),
                zoom,
                LocalControlServer.jsonString(filter.name()),
                frozen,
                torch, current != null && current.isVideoEnabled(), cameraReady,
                microphoneReady, current != null && current.hasAudio(), current == null ? 16000 : current.getAudioRate(), current != null && current.allowsMic(), layoutMode, mirrorX, autoContrast, sharpness, automaticSharpness(), noisePreference());
    }

    private void handleRemoteCommand(String command, String value) {
        switch (command) {
            case "profile":
                if (!frozen) loadProfile(value);
                break;
            case "contrast":
                setAutoContrast(Boolean.parseBoolean(value));
                break;
            case "automaticSharpness":
                setAutomaticSharpness(Boolean.parseBoolean(value));
                break;
            case "noisePreference":
                setNoisePreference(Integer.parseInt(value));
                break;
            case "sharpness":
                setSharpness(Float.parseFloat(value));
                break;
            case "zoom":
                if (frozen) return;
                try {
                    setZoom(Float.parseFloat(value));
                } catch (NumberFormatException ignored) {
                }
                break;
            case "filter":
                try {
                    setFilter(MagnifierEngine.Filter.valueOf(value));
                } catch (IllegalArgumentException ignored) {
                }
                break;
            case "freeze":
                setFrozen(Boolean.parseBoolean(value));
                break;
            case "torch":
                setTorch(Boolean.parseBoolean(value));
                break;
            case "cameraId":
                if (frozen) return;
                selectCamera(value);
                break;
            case "layout":
                setLayoutMode(Integer.parseInt(value));
                break;
            case "rotate":
                cycleRotationOffset();
                break;
            case "mirror":
                toggleMirrorX();
                break;
            case "focus":
                if ("center".equals(value)) {
                    engine.triggerStreamFocus(0.5f, 0.5f);
                } else {
                    String[] parts = value.split(",", 2);
                    if (parts.length == 2) {
                        try {
                            engine.triggerStreamFocus(Float.parseFloat(parts[0]), Float.parseFloat(parts[1]));
                        } catch (NumberFormatException ignored) {
                        }
                    }
                }
                break;
            case "mic":
                if (server != null && server.allowsMic()) {
                    server.switchMic(Boolean.parseBoolean(value));
                    setMicrophoneEnabled(server.hasAudio());
                }
                break;
        }
        UiCallback cb = uiCallback;
        if (cb != null) cb.onRemoteControl(command, value);
    }

    private void ensureNotificationChannel() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
            NotificationChannel ch = new NotificationChannel(
                    CHANNEL_ID, getString(R.string.notif_channel_name), NotificationManager.IMPORTANCE_LOW);
            nm.createNotificationChannel(ch);
        }
    }

    private Notification buildNotification() {
        Intent openIntent = new Intent(this, MainActivity.class)
                .setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent openPending = PendingIntent.getActivity(
                this, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stopIntent = new Intent(this, ZoomCraftService.class).setAction(ACTION_STOP_SERVER);
        PendingIntent stopPending = PendingIntent.getService(
                this, 1, stopIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.notif_title))
                .setContentText(getString(R.string.notif_text))
                .setSmallIcon(R.drawable.ic_tile)
                .setContentIntent(openPending)
                .setOngoing(true)
                .addAction(new Notification.Action.Builder(
                        null, getString(R.string.notif_stop), stopPending).build())
                .build();
    }

    @Override
    public void onDestroy() {
        if (displayManager != null) {
            displayManager.unregisterDisplayListener(displayListener);
            displayManager = null;
        }
        stopServer();
        if (engine != null) {
            engine.close();
            engine = null;
        }
        super.onDestroy();
    }
}
