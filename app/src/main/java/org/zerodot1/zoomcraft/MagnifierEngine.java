/*
 * Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later.
 */
package org.zerodot1.zoomcraft;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Rect;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.MeteringRectangle;
import android.hardware.camera2.params.OutputConfiguration;
import android.hardware.camera2.params.SessionConfiguration;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.hardware.display.DisplayManager;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Range;
import android.util.Size;
import android.view.Display;
import android.view.Surface;
import java.util.ArrayList;
import java.util.Collections;
import java.util.function.Consumer;

/** Camera2 magnifier backed by OpenGL ES 2.0 GPU rendering. */
final class MagnifierEngine implements AutoCloseable {
    enum Filter {
        NONE, INVERT, YELLOW_ON_BLACK, BLACK_ON_YELLOW, BLUE_ON_YELLOW,
        YELLOW_ON_BLUE, GREEN_ON_BLACK, RED_ON_BLACK, HIGH_CONTRAST_MONO,
        WARM_AMBER, EDGE_ENHANCE, GREYSCALE, EDGE_COLOR, WHITE_ON_BLACK,
        CYAN_INK, GOLD_ON_NAVY, SHARPEN, SOFT_NEGATIVE,
        LIME_ON_BLACK, RED_GREEN_PROTAN, RED_GREEN_DEUTAN, BLUE_YELLOW_TRITAN
    }

    interface Listener {
        void onJpeg(byte[] jpeg);
        void onStatus(AppStatus text);
        void onCameraIds(String[] ids);
        void onCameraReady(boolean ready);
        void onMicrophoneReady(boolean ready);
        void onMicrophoneRate(int rate);
        void onLighting(int condition);
        void onFocusResult(boolean focused);
    }

    private final int capturePixelBudget;

    private final CameraManager cameras;
    private final Context appContext;
    private final Listener listener;
    private final MicrophoneCapture microphone;
    private final GpuRenderer gpu;
    private final HandlerThread cameraThread = new HandlerThread("ZoomCraft-Camera");
    private final Handler cameraHandler;

    private CameraDevice device;
    private CameraCaptureSession session;
    private CaptureRequest.Builder request;
    private String currentId;
    private String currentPhysicalId;
    private String pendingCameraId;
    private String openingCameraId;
    private int openingGeneration;
    private String queuedCameraId;
    private int cameraGeneration;
    private int recoveryAttempts;
    private float zoom = 1f;
    private boolean torch;
    private int noisePreference = ImageTuning.AUTO;
    private boolean noiseModeRejected;
    private final Runnable requestUpdate;
    private volatile boolean closed;
    private volatile Consumer<byte[]> audioSink;
    private String[] listedCameras = new String[0];
    private final CameraManager.AvailabilityCallback availability = new CameraManager.AvailabilityCallback() {
        @Override public void onCameraAvailable(String cameraId) { refreshCameraList(); }
        @Override public void onCameraUnavailable(String cameraId) { refreshCameraList(); }
    };

    MagnifierEngine(Context context, Listener listener) {
        this.appContext = context.getApplicationContext();
        android.app.ActivityManager memory = appContext.getSystemService(android.app.ActivityManager.class);
        int memoryClass = memory == null ? 128 : memory.getMemoryClass();
        capturePixelBudget = memoryClass >= 256 ? 3840 * 2160
                : memoryClass >= 128 ? 2560 * 1440 : 1920 * 1080;
        this.cameras = (CameraManager) appContext.getSystemService(Context.CAMERA_SERVICE);
        this.listener = listener;
        this.requestUpdate = () -> {
            try {
                updateRequest();
            } catch (Exception e) {
                this.listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_CONTROL_FAILED));
            }
        };
        cameraThread.start();
        cameraHandler = new Handler(cameraThread.getLooper());
        this.gpu = new GpuRenderer(listener::onJpeg, listener::onStatus, this::onGpuReady, listener::onLighting);
        this.microphone = new MicrophoneCapture(appContext, new MicrophoneCapture.Listener() {
            @Override
            public void pcm(byte[] data) {
                Consumer<byte[]> sink = audioSink;
                if (sink != null) sink.accept(data);
            }

            @Override
            public void status(AppStatus message) {
                listener.onStatus(message);
            }

            @Override
            public void active(boolean active) { listener.onMicrophoneReady(active); }
            @Override
            public void sampleRate(int rate) { listener.onMicrophoneRate(rate); }
        });
        cameraHandler.post(() -> {
            try { cameras.registerAvailabilityCallback(availability, cameraHandler); }
            catch (RuntimeException e) { listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_MONITOR_FAILED)); }
            refreshCameraList();
        });
        // The GL callback can finish before this constructor assigns gpu; queue a second check.
        cameraHandler.post(this::onGpuReady);
    }

    private void refreshCameraList() {
        if (closed) return;
        try {
            ArrayList<String> ids = new ArrayList<>();
            for (String id : cameras.getCameraIdList()) {
                ids.add(id);
                try {
                    for (String physical : cameras.getCameraCharacteristics(id).getPhysicalCameraIds())
                        ids.add(id + "#" + physical);
                } catch (CameraAccessException | RuntimeException ignored) { }
            }
            String[] updated = ids.toArray(new String[0]);
            if (!java.util.Arrays.equals(listedCameras, updated)) {
                listedCameras = updated;
                listener.onCameraIds(updated);
            }
        } catch (CameraAccessException | RuntimeException e) {
            listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_LIST_FAILED));
        }
    }

    private void onGpuReady() {
        if (closed) return;
        cameraHandler.post(() -> {
            if (closed || gpu == null || !gpu.isReady()) return;
            String pending = pendingCameraId;
            if (pending != null) startOnCameraThread(pending);
        });
    }

    void attachPreview(SurfaceTexture st, int width, int height) {
        gpu.attachPreview(st, width, height);
    }

    void detachPreview() {
        gpu.detachPreview();
    }

    void setAudioSink(Consumer<byte[]> sink) {
        audioSink = sink;
    }

    void setMicrophoneDevice(int id) {
        microphone.select(id);
    }

    void setMicrophoneEnabled(boolean enabled) {
        if (enabled) microphone.start();
        else microphone.stop();
    }

    void setJpegEnabled(boolean enabled) {
        gpu.setJpegEnabled(enabled);
    }

    RenderMetrics.Snapshot metrics() { return gpu.metrics(); }
    void setLayoutMode(int mode) { gpu.setLayoutMode(mode); }
    void setDeviceAngle(int angle) { gpu.setDeviceAngle(angle); }

    void setRotationOffset(int degrees) {
        gpu.setRotationOffset(degrees);
    }

    void setMirrorX(boolean mirror) {
        gpu.setMirrorX(mirror);
    }

    void refreshRotation() {
        if (closed) return;
        cameraHandler.post(() -> {
            if (currentId == null) return;
            try {
                String orientationCameraId = currentPhysicalId != null ? currentPhysicalId : currentId;
                gpu.setRotation(openGlRotation(cameras.getCameraCharacteristics(orientationCameraId)));
            } catch (CameraAccessException | RuntimeException ignored) {
            }
        });
    }

    @SuppressLint("MissingPermission")
    void start(String id) {
        if (closed || id == null) return;
        cameraHandler.post(() -> {
            recoveryAttempts = 0;
            startOnCameraThread(id);
        });
    }

    @SuppressLint("MissingPermission")
    private void startOnCameraThread(String id) {
        if (closed || id == null) return;
        if (gpu == null || !gpu.isReady()) {
            pendingCameraId = id;
            String error = gpu == null ? null : gpu.getInitError();
            if (error != null) listener.onStatus(AppStatus.of(AppStatus.Code.GPU_UNAVAILABLE));
            return;
        }
        pendingCameraId = null;
        // Camera2 opens asynchronously. Repeated lifecycle callbacks must not
        // open the same camera twice or race a switch against an open.
        if (openingCameraId != null) {
            queuedCameraId = id.equals(openingCameraId) && openingGeneration == cameraGeneration ? null : id;
            return;
        }
        if (device != null && id.equals(currentPhysicalId == null ? currentId : currentId + "#" + currentPhysicalId)) return;
        int generation = ++cameraGeneration;
        listener.onCameraReady(false);
        releaseCamera();
        noiseModeRejected = false;
        try {
            int physicalSep = id.indexOf('#');
            String requestedCameraId = physicalSep < 0 ? id : id.substring(0, physicalSep);
            String requestedPhysicalId = physicalSep < 0 ? null : id.substring(physicalSep + 1);
            currentId = requestedCameraId;
            currentPhysicalId = requestedPhysicalId;

            CameraCharacteristics characteristics = cameras.getCameraCharacteristics(requestedCameraId);
            CameraCharacteristics streamCharacteristics = requestedPhysicalId == null
                    ? characteristics : cameras.getCameraCharacteristics(requestedPhysicalId);
            gpu.setRotation(openGlRotation(streamCharacteristics));
            StreamConfigurationMap map = streamCharacteristics.get(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size chosen = chooseSize(map == null ? null : map.getOutputSizes(SurfaceTexture.class),
                    capturePixelBudget, gpu.maxCaptureEdge());
            if (chosen != null) gpu.setCameraSize(chosen.getWidth(), chosen.getHeight());

            Surface targetSurface = gpu.getCameraSurface();
            if (targetSurface == null) {
                pendingCameraId = id;
                listener.onStatus(AppStatus.of(AppStatus.Code.GPU_PREPARING));
                return;
            }
            openingCameraId = id;
            openingGeneration = generation;
            cameras.openCamera(requestedCameraId, new CameraDevice.StateCallback() {
                @Override
                public void onOpened(CameraDevice camera) {
                    if (finishOpening(id, generation, camera)) return;
                    if (closed || generation != cameraGeneration) {
                        camera.close();
                        return;
                    }
                    device = camera;
                    try {
                        request = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
                        request.addTarget(targetSurface);
                        request.set(CaptureRequest.CONTROL_AF_MODE, preferredFocus(characteristics, false));
                        int[] oisModes = characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
                        if (oisModes != null) {
                            for (int m : oisModes) {
                                if (m == CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON) {
                                    request.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,
                                            CameraCharacteristics.LENS_OPTICAL_STABILIZATION_MODE_ON);
                                    break;
                                }
                            }
                        }
                        Range<Integer> bestFps = chooseFpsRange(characteristics);
                        if (bestFps != null) request.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE, bestFps);

                        OutputConfiguration output = new OutputConfiguration(targetSurface);
                        output.setMirrorMode(OutputConfiguration.MIRROR_MODE_NONE);
                        if (requestedPhysicalId != null) output.setPhysicalCameraId(requestedPhysicalId);
                        SessionConfiguration config = new SessionConfiguration(
                                SessionConfiguration.SESSION_REGULAR,
                                Collections.singletonList(output),
                                cameraHandler::post,
                                new CameraCaptureSession.StateCallback() {
                                    @Override
                                    public void onConfigured(CameraCaptureSession configured) {
                                        if (closed || generation != cameraGeneration) {
                                            configured.close();
                                            return;
                                        }
                                        session = configured;
                                        try {
                                            updateRequest();
                                            recoveryAttempts = 0;
                                            listener.onCameraReady(true);
                                        } catch (CameraAccessException | RuntimeException e) {
                                            listener.onCameraReady(false);
                                            listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_START_FAILED));
                                            scheduleRecovery(id, generation);
                                        }
                                    }

                                    @Override
                                    public void onConfigureFailed(CameraCaptureSession failedSession) {
                                        failedSession.close();
                                        if (generation == cameraGeneration) {
                                            listener.onCameraReady(false);
                                            listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_CONFIG_FAILED));
                                            scheduleRecovery(id, generation);
                                        }
                                    }
                                });
                        camera.createCaptureSession(config);
                    } catch (CameraAccessException | RuntimeException e) {
                        listener.onCameraReady(false);
                        listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_START_FAILED));
                        scheduleRecovery(id, generation);
                    }
                }

                @Override
                public void onDisconnected(CameraDevice camera) {
                    camera.close();
                    finishFailedOpening(id, generation);
                    if (device == camera) device = null;
                    if (generation == cameraGeneration) {
                        listener.onCameraReady(false);
                        listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_DISCONNECTED));
                        scheduleRecovery(id, generation);
                    }
                }

                @Override
                public void onError(CameraDevice camera, int error) {
                    camera.close();
                    finishFailedOpening(id, generation);
                    if (device == camera) device = null;
                    if (generation == cameraGeneration) {
                        listener.onCameraReady(false);
                        listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_ERROR, error));
                        scheduleRecovery(id, generation);
                    }
                }
            }, cameraHandler);
        } catch (CameraAccessException | RuntimeException e) {
            openingCameraId = null;
            listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_UNAVAILABLE));
        }
    }

    private boolean finishOpening(String id, int generation, CameraDevice camera) {
        if (!id.equals(openingCameraId) || openingGeneration != generation) return false;
        openingCameraId = null;
        String next = queuedCameraId;
        queuedCameraId = null;
        if (closed || generation != cameraGeneration || (next != null && !next.equals(id))) {
            camera.close();
            if (!closed && next != null) startOnCameraThread(next);
            return true;
        }
        return false;
    }

    private void finishFailedOpening(String id, int generation) {
        if (!id.equals(openingCameraId) || openingGeneration != generation) return;
        openingCameraId = null;
        String next = queuedCameraId;
        queuedCameraId = null;
        if (!closed && next != null) startOnCameraThread(next);
    }

    private void scheduleRecovery(String id, int generation) {
        if (closed || recoveryAttempts >= 3) return;
        int attempt = ++recoveryAttempts;
        cameraHandler.postDelayed(() -> {
            if (closed || generation != cameraGeneration || openingCameraId != null) return;
            releaseCamera();
            startOnCameraThread(id);
        }, 500L << (attempt - 1));
    }

    void stop() {
        if (closed) return;
        cameraHandler.post(() -> {
            cameraGeneration++;
            listener.onCameraReady(false);
            pendingCameraId = null;
            queuedCameraId = null;
            releaseCamera();
        });
    }

    private static Range<Integer> chooseFpsRange(CameraCharacteristics c) {
        Range<Integer>[] ranges = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
        if (ranges == null || ranges.length == 0) return null;
        Range<Integer> best = null;
        for (Range<Integer> r : ranges) {
            if (r.getUpper() == 30) {
                if (best == null || r.getLower() > best.getLower()
                        || (r.getLower().equals(best.getLower()) && r.getUpper() > best.getUpper())) {
                    best = r;
                }
            }
        }
        return best;
    }

    static Size chooseSize(Size[] sizes, int pixelBudget, int maxEdge) {
        if (sizes == null || sizes.length == 0) return null;
        Size best = null;
        Size smallest = sizes[0];
        long bestArea = 0;
        for (Size size : sizes) {
            long area = (long) size.getWidth() * size.getHeight();
            if (area < (long) smallest.getWidth() * smallest.getHeight()) smallest = size;
            if (Math.max(size.getWidth(), size.getHeight()) > maxEdge || area > pixelBudget) continue;
            if (area > bestArea) {
                bestArea = area;
                best = size;
            }
        }
        return best != null ? best : smallest;
    }

    private void updateRequest() throws CameraAccessException {
        if (device == null || session == null || request == null) return;
        CameraCharacteristics c = cameras.getCameraCharacteristics(currentId);
        int noiseMode = ImageTuning.noiseMode(noisePreference, c.get(
                CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES));
        if (noiseMode >= 0 && !noiseModeRejected) {
            request.set(CaptureRequest.NOISE_REDUCTION_MODE, noiseMode);
        } else {
            request.set(CaptureRequest.NOISE_REDUCTION_MODE, null);
        }
        Range<Float> zoomRange = c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
        if (zoomRange != null) {
            float z = Math.max(zoomRange.getLower(), Math.min(zoom, zoomRange.getUpper()));
            gpu.setExtraZoom(zoom / z);
            request.set(CaptureRequest.CONTROL_ZOOM_RATIO, z);
        } else {
            Rect active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
            Float max = c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);
            float limit = max == null ? 1f : Math.max(1f, max);
            float z = Math.max(1f, Math.min(zoom, limit));
            gpu.setExtraZoom(active == null ? zoom : zoom / z);
            if (active != null) {
                int width = Math.max(1, Math.round(active.width() / z));
                int height = Math.max(1, Math.round(active.height() / z));
                int left = active.left + (active.width() - width) / 2;
                int top = active.top + (active.height() - height) / 2;
                request.set(CaptureRequest.SCALER_CROP_REGION, new Rect(left, top, left + width, top + height));
            }
        }
        Boolean flash = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        request.set(CaptureRequest.FLASH_MODE,
                torch && Boolean.TRUE.equals(flash) ? CaptureRequest.FLASH_MODE_TORCH : CaptureRequest.FLASH_MODE_OFF);
        try {
            session.setRepeatingRequest(request.build(), null, cameraHandler);
        } catch (IllegalArgumentException e) {
            if (noiseMode < 0 || noiseModeRejected) throw e;
            // Some devices reject advertised modes in a particular stream configuration.
            noiseModeRejected = true;
            request.set(CaptureRequest.NOISE_REDUCTION_MODE, null);
            session.setRepeatingRequest(request.build(), null, cameraHandler);
        }
    }

    void setZoom(float z) {
        zoom = Math.max(1f, Math.min(32f, z));
        if (closed) return;
        cameraHandler.removeCallbacks(requestUpdate);
        cameraHandler.post(requestUpdate);
    }

    void setTorch(boolean enabled) {
        torch = enabled;
        if (closed) return;
        cameraHandler.removeCallbacks(requestUpdate);
        cameraHandler.post(requestUpdate);
    }

    private static int preferredFocus(CameraCharacteristics c, boolean single) {
        int[] modes = c.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
        int auto = CaptureRequest.CONTROL_AF_MODE_AUTO;
        int picture = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE;
        int video = CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO;
        if (modes != null) {
            for (int candidate : single ? new int[]{auto, picture, video, CaptureRequest.CONTROL_AF_MODE_MACRO}
                    : new int[]{picture, video, auto, CaptureRequest.CONTROL_AF_MODE_MACRO})
                for (int supported : modes) if (supported == candidate) return candidate;
        }
        return CaptureRequest.CONTROL_AF_MODE_OFF;
    }

    private int focusSequence;

    void triggerFocus(float normX, float normY) {
        triggerFocus(normX, normY, false);
    }

    void triggerStreamFocus(float normX, float normY) {
        triggerFocus(normX, normY, true);
    }

    private void triggerFocus(float normX, float normY, boolean stream) {
        if (closed) return;
        cameraHandler.post(() -> {
            if (device == null || session == null || request == null || currentId == null) return;
            try {
                CameraCharacteristics c = cameras.getCameraCharacteristics(currentId);
                Rect active = c.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                Rect crop = request.get(CaptureRequest.SCALER_CROP_REGION);
                if (crop != null && !crop.isEmpty()) active = crop;
                float[] point = stream ? gpu.streamFocusPoint(normX, normY) : gpu.focusPoint(normX, normY);
                Integer maxRegions = c.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF);
                if (active != null && maxRegions != null && maxRegions > 0) {
                    float nx = Math.max(0.05f, Math.min(0.95f, point[0]));
                    float ny = Math.max(0.05f, Math.min(0.95f, point[1]));
                    int boxW = Math.max(32, Math.round(active.width() * 0.15f));
                    int boxH = Math.max(32, Math.round(active.height() * 0.15f));
                    int cx = active.left + Math.round(nx * active.width());
                    int cy = active.top + Math.round(ny * active.height());
                    int left = Math.max(active.left, Math.min(active.right - boxW, cx - boxW / 2));
                    int top = Math.max(active.top, Math.min(active.bottom - boxH, cy - boxH / 2));
                    MeteringRectangle rect = new MeteringRectangle(left, top, boxW, boxH, MeteringRectangle.METERING_WEIGHT_MAX);
                    request.set(CaptureRequest.CONTROL_AF_REGIONS, new MeteringRectangle[]{rect});
                }
                int mode = preferredFocus(c, true);
                if (mode == CaptureRequest.CONTROL_AF_MODE_OFF) {
                    listener.onStatus(AppStatus.of(AppStatus.Code.FIXED_FOCUS));
                    return;
                }
                request.set(CaptureRequest.CONTROL_AF_MODE, mode);
                request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
                session.capture(request.build(), null, cameraHandler);
                request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START);
                session.capture(request.build(), null, cameraHandler);
                request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
                int sequence = ++focusSequence;
                CameraCaptureSession focused = session;
                session.setRepeatingRequest(request.build(), new CameraCaptureSession.CaptureCallback() {
                    private boolean reported;
                    @Override public void onCaptureCompleted(CameraCaptureSession captureSession,
                            CaptureRequest captureRequest, android.hardware.camera2.TotalCaptureResult result) {
                        Integer state = result.get(android.hardware.camera2.CaptureResult.CONTROL_AF_STATE);
                        if (reported || sequence != focusSequence || state == null) return;
                        if (state == android.hardware.camera2.CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED
                                || state == android.hardware.camera2.CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED) {
                            reported = true;
                            listener.onFocusResult(state == android.hardware.camera2.CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED);
                        }
                    }
                }, cameraHandler);
                cameraHandler.postDelayed(() -> {
                    if (focused != session || sequence != focusSequence || closed) return;
                    try {
                        int continuous = preferredFocus(c, false);
                        if (continuous == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE
                                || continuous == CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO) {
                            request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
                            session.capture(request.build(), null, cameraHandler);
                            request.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
                            request.set(CaptureRequest.CONTROL_AF_MODE, continuous);
                            updateRequest();
                        }
                    } catch (CameraAccessException | RuntimeException ignored) {
                        listener.onStatus(AppStatus.of(AppStatus.Code.FOCUS_FAILED));
                    }
                }, 3000);
            } catch (Exception ignored) {
                listener.onStatus(AppStatus.of(AppStatus.Code.FOCUS_FAILED));
            }
        });
    }

    void setFilter(Filter value) {
        gpu.setFilter(value.ordinal());
    }

    void setNoisePreference(int value) {
        if (closed) return;
        cameraHandler.post(() -> {
            noisePreference = Math.max(ImageTuning.AUTO, Math.min(ImageTuning.QUALITY, value));
            noiseModeRejected = false;
            try { updateRequest(); }
            catch (CameraAccessException | RuntimeException e) {
                listener.onStatus(AppStatus.of(AppStatus.Code.CAMERA_CONTROL_FAILED));
            }
        });
    }

    void setAutomaticSharpness(boolean enabled) { gpu.setAutomaticSharpness(enabled); }
    void setAutoContrast(boolean enabled) { gpu.setAutoContrast(enabled); }
    void setSharpness(float value) { gpu.setSharpness(value); }
    void setLightingWarnings(boolean enabled) { gpu.setLightingWarnings(enabled); }

    void freeze(boolean value) {
        gpu.setFrozen(value);
    }

    void readStill(Consumer<android.graphics.Bitmap> result) {
        gpu.readStill(result);
    }

    void setFrozenTransform(float zoom, float panX, float panY) {
        gpu.setFrozenTransform(zoom, panX, panY);
    }

    /** Return only the display rotation (0 in portrait) so SurfaceTexture.getTransformMatrix is not double-rotated. */
    private int openGlRotation(CameraCharacteristics characteristics) {
        try {
            DisplayManager dm = (DisplayManager) appContext.getSystemService(Context.DISPLAY_SERVICE);
            Display display = dm == null ? null : dm.getDisplay(Display.DEFAULT_DISPLAY);
            int deviceRot = display == null ? Surface.ROTATION_0 : display.getRotation();
            return deviceRot == Surface.ROTATION_90 ? 90
                    : deviceRot == Surface.ROTATION_180 ? 180
                    : deviceRot == Surface.ROTATION_270 ? 270 : 0;
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private void releaseCamera() {
        CameraCaptureSession oldSession = session;
        CameraDevice oldDevice = device;
        session = null;
        device = null;
        request = null;
        if (oldSession != null) {
            try { oldSession.stopRepeating(); }
            catch (RuntimeException | CameraAccessException ignored) { }
            finally { oldSession.close(); }
        }
        if (oldDevice != null) oldDevice.close();
    }

    @Override
    public void close() {
        closed = true;
        microphone.close();
        cameraHandler.post(() -> {
            cameras.unregisterAvailabilityCallback(availability);
            releaseCamera();
            gpu.close();
            cameraThread.quitSafely();
        });
    }
}
