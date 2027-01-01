/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.graphics.Bitmap;
import android.graphics.SurfaceTexture;
import android.opengl.EGL14;
import android.opengl.EGLConfig;
import android.opengl.EGLContext;
import android.opengl.EGLDisplay;
import android.opengl.EGLSurface;
import android.opengl.GLES11Ext;
import android.opengl.GLES20;
import android.opengl.Matrix;
import android.os.Handler;
import android.os.HandlerThread;
import android.view.Surface;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/**
 * OpenGL ES 2.0 GPU pipeline for zero-copy Camera2 SurfaceTexture rendering,
 * all SmartSee magnifier filters plus White-on-Black in GLSL, direct TextureView output, and
 * offscreen PBuffer JPEG readback.
 */
final class GpuRenderer implements AutoCloseable {
    private static final int PBUFFER_W = 1920;
    private static final int PBUFFER_H = 1080;
    private static final int MAX_CAPTURE_PIXELS = 3840 * 2160;

    private static final String VERTEX_SHADER = """
        attribute vec4 aPos;
        attribute vec2 aTex;
        uniform mat4 uModelMatrix;
        uniform mat4 uTexMatrix;
        varying vec2 vTex;
        void main() {
            gl_Position = uModelMatrix * aPos;
            vTex = (uTexMatrix * vec4(aTex, 0.0, 1.0)).xy;
        }
        """;

    private static final String FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        #ifdef GL_FRAGMENT_PRECISION_HIGH
        precision highp float;
        #else
        precision mediump float;
        #endif
        uniform samplerExternalOES uTex;
        uniform int uFilter;
        uniform vec2 uTexel;
        uniform vec2 uContrast;
        uniform float uSharpness;
        uniform float uNoiseFloor;
        varying vec2 vTex;

        float lum(vec3 c) {
            return dot(c, vec3(0.299, 0.587, 0.114));
        }

        vec3 sampleAt(vec2 offset) {
            return texture2D(uTex, clamp(vTex + offset * uTexel, 0.0, 1.0)).rgb;
        }

        void main() {
            vec3 c = texture2D(uTex, vTex).rgb;
            if (uContrast.y > uContrast.x) {
                float luma = lum(c);
                float adjusted = clamp((luma - uContrast.x) / (uContrast.y - uContrast.x), 0.0, 1.0);
                c = clamp(c + vec3(adjusted - luma), 0.0, 1.0);
            }
            vec3 outC = c;
            float l = lum(c);

            if (uFilter == 18) {
                float v = 1.0 - smoothstep(0.35, 0.65, l);
                outC = vec3(0.729, 1.0, 0.0) * v;
            } else if (uFilter == 19 || uFilter == 20) {
                // Encode red/green differences with distinct blue and yellow hues.
                float chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
                float opponent = (c.r - c.g) - (uFilter == 20 ? 0.2 * chroma : 0.0);
                float hue = smoothstep(-0.3, 0.3, opponent);
                vec3 cool = vec3(0.0, 0.65, 1.0);
                vec3 warm = vec3(1.0, 0.72, 0.0);
                outC = mix(vec3(l), mix(cool, warm, hue) * (0.25 + 0.75 * l),
                    smoothstep(0.02, 0.2, chroma));
            } else if (uFilter == 21) {
                float hue = smoothstep(-0.35, 0.35, c.b - 0.5 * (c.r + c.g));
                float chroma = max(c.r, max(c.g, c.b)) - min(c.r, min(c.g, c.b));
                vec3 mapped = mix(vec3(1.0, 0.3, 0.25), vec3(0.15, 1.0, 0.55), hue)
                    * (0.25 + 0.75 * l);
                outC = mix(vec3(l), mapped, smoothstep(0.02, 0.2, chroma));
            } else if (uFilter == 1) {
                outC = 1.0 - c;
            } else if (uFilter == 2) {
                float v = smoothstep(115.0 / 255.0 - 0.018, 115.0 / 255.0 + 0.018, l);
                outC = vec3(v, v, 0.0);
            } else if (uFilter == 3) {
                float v = smoothstep(115.0 / 255.0 - 0.018, 115.0 / 255.0 + 0.018, l);
                outC = vec3(1.0 - v, 1.0 - v, 0.0);
            } else if (uFilter == 4) {
                float v = smoothstep(115.0 / 255.0 - 0.018, 115.0 / 255.0 + 0.018, l);
                outC = vec3(v, v, 1.0 - v);
            } else if (uFilter == 5) {
                float v = smoothstep(115.0 / 255.0 - 0.018, 115.0 / 255.0 + 0.018, l);
                outC = vec3(v, (26.0 / 255.0) * (1.0 - v) + v, (153.0 / 255.0) * (1.0 - v));
            } else if (uFilter == 6) {
                float v = smoothstep(100.0 / 255.0 - 0.018, 100.0 / 255.0 + 0.018, l);
                outC = vec3(0.0, v, 0.0);
            } else if (uFilter == 7) {
                float v = smoothstep(100.0 / 255.0 - 0.018, 100.0 / 255.0 + 0.018, l);
                outC = vec3(v, v * 32.0 / 255.0, v * 32.0 / 255.0);
            } else if (uFilter == 8) {
                float v = smoothstep(120.0 / 255.0 - 0.018, 120.0 / 255.0 + 0.018, l);
                outC = vec3(v);
            } else if (uFilter == 9) {
                outC = clamp(vec3(c.r * 1.15 + 10.0 / 255.0, c.g * 0.85, c.b * 0.2), 0.0, 1.0);
            } else if (uFilter == 11) {
                outC = vec3(l);
            } else if (uFilter == 13) {
                float v = smoothstep(120.0 / 255.0 - 0.018, 120.0 / 255.0 + 0.018, l);
                outC = vec3(1.0 - v);
            } else if (uFilter == 14) {
                outC = vec3(0.0, 1.0, 1.0) * (1.0 - smoothstep(0.36, 0.62, l));
            } else if (uFilter == 15) {
                outC = mix(vec3(1.0, 0.78, 0.24), vec3(0.01, 0.03, 0.15), smoothstep(0.38, 0.6, l));
            } else if (uFilter == 16) {
                vec3 avg = (sampleAt(vec2(1.,0.)) + sampleAt(vec2(-1.,0.))
                        + sampleAt(vec2(0.,1.)) + sampleAt(vec2(0.,-1.))) * 0.25;
                vec3 delta = c - avg;
                delta = sign(delta) * max(abs(delta) - vec3(uNoiseFloor), vec3(0.0));
                outC = clamp(c + clamp(delta * uSharpness, -0.15, 0.15), 0.0, 1.0);
            } else if (uFilter == 17) {
                outC = vec3(1.0 - smoothstep(0.15, 0.85, l));
            } else if (uFilter == 10 || uFilter == 12) {
                vec3 tl = sampleAt(vec2(-1.0, -1.0));
                vec3 tc = sampleAt(vec2( 0.0, -1.0));
                vec3 tr = sampleAt(vec2( 1.0, -1.0));
                vec3 ml = sampleAt(vec2(-1.0,  0.0));
                vec3 mr = sampleAt(vec2( 1.0,  0.0));
                vec3 bl = sampleAt(vec2(-1.0,  1.0));
                vec3 bc = sampleAt(vec2( 0.0,  1.0));
                vec3 br = sampleAt(vec2( 1.0,  1.0));
                vec3 gx = (tr + 2.0 * mr + br - tl - 2.0 * ml - bl) * 0.25;
                vec3 gy = (bl + 2.0 * bc + br - tl - 2.0 * tc - tr) * 0.25;
                float mag = dot(gx, gx) + dot(gy, gy);
                float t = clamp((sqrt(mag / 3.0) - 0.06) / 0.16, 0.0, 1.0);
                float e = t * t * (3.0 - 2.0 * t);
                if (uFilter == 10) {
                    outC = vec3(e);
                } else {
                    outC = vec3(c.r * 0.32 * (1.0 - e), c.g * 0.32 * (1.0 - e) + e, c.b * 0.32 * (1.0 - e) + 0.35 * e);
                }
            }
            gl_FragColor = vec4(outC, 1.0);
        }
        """;

    private static final float[] QUAD_COORDS = {
            -1f, -1f,  0f, 0f,
             1f, -1f,  1f, 0f,
            -1f,  1f,  0f, 1f,
             1f,  1f,  1f, 1f
    };

    private final HandlerThread glThread = new HandlerThread("ZoomCraft-GL");
    private final Handler glHandler;
    private final ExecutorService jpegExecutor = Executors.newSingleThreadExecutor(r -> new Thread(r, "ZoomCraft-JPEG"));
    private final AtomicBoolean encodingJpeg = new AtomicBoolean(false);
    private final Consumer<byte[]> jpegSink;
    private final Consumer<AppStatus> statusSink;
    private final Runnable readyCallback;
    private final float[] texMatrix = new float[16];
    private final float[] modelMatrix = new float[16];
    private final FloatBuffer quadBuffer;

    private EGLDisplay eglDisplay = EGL14.EGL_NO_DISPLAY;
    private EGLContext eglContext = EGL14.EGL_NO_CONTEXT;
    private EGLConfig eglConfig;
    private EGLSurface pbufferSurface = EGL14.EGL_NO_SURFACE;
    private EGLSurface windowSurface = EGL14.EGL_NO_SURFACE;

    private int program;
    private int aPosLoc;
    private int aTexLoc;
    private int uModelMatrixLoc;
    private int uTexMatrixLoc;
    private int uTexLoc;
    private int uFilterLoc;
    private int uTexelLoc;
    private int uContrastLoc, uSharpnessLoc, uNoiseFloorLoc;
    private volatile boolean autoContrast;
    private volatile float sharpness = 1.5f;
    private volatile boolean automaticSharpness = true;
    // Accessed only on the GL thread.
    private float sceneLuminance = Float.NaN;
    private volatile float contrastLow, contrastHigh = 1;
    private int analysisFramebuffer, analysisTexture;
    private final ByteBuffer analysisPixels = ByteBuffer.allocateDirect(32 * 18 * 4);
    private long lastAnalysis;
    private boolean analysing;
    private volatile boolean lightingWarnings = true;
    private int lastLighting;
    private final Consumer<Integer> lightingSink;
    private int oesTexId;

    private volatile SurfaceTexture cameraTexture;
    private volatile Surface cameraSurface;
    private int previewW = PBUFFER_W;
    private int previewH = PBUFFER_H;
    private volatile int cameraW = PBUFFER_W;
    private volatile int cameraH = PBUFFER_H;

    private final RenderMetrics metrics = new RenderMetrics();
    RenderMetrics.Snapshot metrics() { return metrics.snapshot(); }
    private ByteBuffer pixelBuf;
    private Bitmap readbackBitmap;
    private int framebuffer, colorTexture, framebufferW, framebufferH;
    private volatile int maxTextureSize = PBUFFER_W;
    private volatile int maxViewportSize = PBUFFER_W;
    private boolean reducedStreamSize;

    int maxCaptureEdge() { return Math.min(3840, Math.min(maxTextureSize, maxViewportSize)); }
    private long lastJpegMs;
    private long streamRetryAfter;

    private volatile int filterOrdinal;
    private volatile int rotationDegrees;
    private volatile int rotationOffset;
    private volatile boolean mirrorX;
    private volatile boolean frozen;
    private volatile float frozenZoom = 1f;
    private volatile float frozenPanX;
    private volatile float frozenPanY;
    private volatile boolean jpegEnabled;
    private volatile int layoutMode;
    private volatile int deviceAngle = -1;
    private volatile float extraZoom = 1f;
    private final float[] inversePreview = new float[16];
    private final float[] previewTexture = new float[16];
    private volatile boolean hasPreviewTransform;

    // Convert view coordinates through letterboxing, rotation, mirroring and the OES transform.
    float[] focusPoint(float x, float y) {
        if (!hasPreviewTransform) return new float[]{x, y};
        float[] position = {2 * x - 1, 1 - 2 * y, 0, 1};
        float[] quad = new float[4];
        synchronized (inversePreview) {
            Matrix.multiplyMV(quad, 0, inversePreview, 0, position, 0);
            quad[0] = (quad[0] + 1) / 2;
            quad[1] = (quad[1] + 1) / 2;
            Matrix.multiplyMV(position, 0, previewTexture, 0, quad, 0);
        }
        return position;
    }

    private final float[] inverseStream = new float[16];
    private final float[] streamTexture = new float[16];
    private boolean hasStreamTransform;

    float[] streamFocusPoint(float x, float y) {
        synchronized (inverseStream) {
            if (!hasStreamTransform) return new float[]{x, y};
            // Readback rows are flipped relative to the preview window.
            float[] position = {2 * x - 1, 2 * y - 1, 0, 1};
            float[] quad = new float[4], result = new float[4];
            Matrix.multiplyMV(quad, 0, inverseStream, 0, position, 0);
            quad[0] = (quad[0] + 1) / 2;
            quad[1] = (quad[1] + 1) / 2;
            Matrix.multiplyMV(result, 0, streamTexture, 0, quad, 0);
            return result;
        }
    }
    private final Runnable redrawFrozen = () -> { if (frozen && jpegEnabled) renderFrame(); };
    private final java.util.concurrent.atomic.AtomicBoolean renderQueued = new java.util.concurrent.atomic.AtomicBoolean();
    private final Runnable queuedRender = () -> {
        renderQueued.set(false);
        renderFrame();
    };

    /** Coalesce rapid control changes into the most recent graphics state. */
    private void requestRender() {
        if (!closed && renderQueued.compareAndSet(false, true) && !glHandler.post(queuedRender))
            renderQueued.set(false);
    }


    void setExtraZoom(float ratio) { extraZoom = Math.max(1f, ratio); }
    private volatile boolean closed;
    private volatile boolean ready;
    private volatile String initError;

    GpuRenderer(Consumer<byte[]> jpegSink, Consumer<AppStatus> statusSink, Runnable readyCallback,
                Consumer<Integer> lightingSink) {
        this.jpegSink = jpegSink;
        this.statusSink = statusSink;
        this.readyCallback = readyCallback;
        this.lightingSink = lightingSink;
        this.quadBuffer = ByteBuffer.allocateDirect(QUAD_COORDS.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        this.quadBuffer.put(QUAD_COORDS).position(0);

        glThread.start();
        glHandler = new Handler(glThread.getLooper());
        glHandler.post(() -> {
            try {
                if (!closed) {
                    initGl();
                    ready = true;
                }
            } catch (RuntimeException e) {
                initError = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                statusSink.accept(AppStatus.of(AppStatus.Code.GPU_INIT_FAILED));
            } finally {
                readyCallback.run();
            }
        });
    }

    boolean isReady() { return ready && !closed; }
    String getInitError() { return initError; }

    Surface getCameraSurface() {
        return cameraSurface;
    }

    void setCameraSize(int w, int h) {
        if (w > 0 && h > 0) {
            cameraW = w;
            cameraH = h;
            glHandler.post(() -> {
                metrics.cameraSize(w, h);
                sceneLuminance = Float.NaN;
                lastAnalysis = 0;
            });
            reducedStreamSize = false;
            SurfaceTexture texture = cameraTexture;
            if (texture != null) texture.setDefaultBufferSize(w, h);
        }
    }

    void setFilter(int ordinal) {
        filterOrdinal = ordinal;
        if (!closed && frozen) {
            requestRender();
        }
    }

    void setAutoContrast(boolean enabled) {
        autoContrast = enabled;
        if (!enabled) { contrastLow = 0; contrastHigh = 1; }
        if (!closed && frozen) requestRender();
    }

    void setLightingWarnings(boolean enabled) { lightingWarnings = enabled; }

    void setAutomaticSharpness(boolean enabled) {
        automaticSharpness = enabled;
        if (!closed && frozen) requestRender();
    }

    void setSharpness(float value) {
        sharpness = Math.max(0, Math.min(3, value));
        if (!closed && frozen) requestRender();
    }

    void setFrozen(boolean value) {
        frozen = value;
        if (value && !closed) requestRender();
        if (!value) {
            frozenZoom = 1f;
            frozenPanX = 0f;
            frozenPanY = 0f;
            if (!closed) {
                requestRender();
            }
        }
    }

    void setFrozenTransform(float zoom, float panX, float panY) {
        float z = Math.max(1f, Math.min(10f, zoom));
        float limit = z - 1f;
        frozenZoom = z;
        frozenPanX = Math.max(-limit, Math.min(limit, panX));
        frozenPanY = Math.max(-limit, Math.min(limit, panY));
        if (!closed && frozen) {
            requestRender();
        }
    }

    void setRotation(int degrees) {
        rotationDegrees = ((degrees % 360) + 360) % 360;
        if (!closed && frozen) requestRender();
    }

    void setRotationOffset(int degrees) {
        rotationOffset = ((degrees % 360) + 360) % 360;
        if (!closed && frozen) {
            requestRender();
        }
    }

    void setMirrorX(boolean mirror) {
        mirrorX = mirror;
        if (!closed && frozen) {
            requestRender();
        }
    }

    void setJpegEnabled(boolean enabled) {
        jpegEnabled = enabled;
        if (!enabled && !closed) glHandler.post(() -> {
            metrics.streamSize(0, 0);
            releaseIdleReadback();
        });
        if (enabled && !closed) {
            lastJpegMs = 0;
            streamRetryAfter = 0;
            requestRender();
        }
    }

    // Called on the GL thread. The encoder may still be reading the bitmap.
    private void releaseIdleReadback() {
        if (!jpegEnabled && !encodingJpeg.get() && readbackBitmap != null) {
            readbackBitmap.recycle();
            readbackBitmap = null;
        }
    }

    void setLayoutMode(int mode) {
        layoutMode = mode;
        if (frozen && !closed) requestRender();
    }

    void setDeviceAngle(int angle) {
        deviceAngle = angle;
        if (frozen && !closed) requestRender();
    }

    void attachPreview(SurfaceTexture surfaceTexture, int width, int height) {
        if (closed || surfaceTexture == null) return;
        glHandler.post(() -> {
            if (closed) return;
            if (windowSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglDestroySurface(eglDisplay, windowSurface);
                windowSurface = EGL14.EGL_NO_SURFACE;
            }
            previewW = Math.max(1, width);
            previewH = Math.max(1, height);
            int[] attrs = {EGL14.EGL_NONE};
            windowSurface = EGL14.eglCreateWindowSurface(eglDisplay, eglConfig, surfaceTexture, attrs, 0);
            renderFrame();
        });
    }

    void detachPreview() {
        if (closed) return;
        glHandler.post(() -> {
            if (windowSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext);
                EGL14.eglDestroySurface(eglDisplay, windowSurface);
                windowSurface = EGL14.EGL_NO_SURFACE;
            }
        });
    }

    private void initGl() {
        eglDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY);
        if (eglDisplay == EGL14.EGL_NO_DISPLAY) throw new IllegalStateException("eglGetDisplay returned EGL_NO_DISPLAY");
        int[] version = new int[2];
        if (!EGL14.eglInitialize(eglDisplay, version, 0, version, 1)) {
            throw new IllegalStateException("eglInitialize failed: 0x" + Integer.toHexString(EGL14.eglGetError()));
        }

        int[] configAttribs = {
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT | EGL14.EGL_PBUFFER_BIT,
                EGL14.EGL_NONE
        };
        EGLConfig[] configs = new EGLConfig[1];
        int[] numConfigs = new int[1];
        if (!EGL14.eglChooseConfig(eglDisplay, configAttribs, 0, configs, 0, 1, numConfigs, 0)
                || numConfigs[0] == 0) throw new IllegalStateException("No compatible EGL configuration");
        eglConfig = configs[0];

        int[] ctxAttribs = {EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE};
        eglContext = EGL14.eglCreateContext(eglDisplay, eglConfig, EGL14.EGL_NO_CONTEXT, ctxAttribs, 0);
        if (eglContext == EGL14.EGL_NO_CONTEXT) throw new IllegalStateException("eglCreateContext failed");

        int[] pbufAttribs = {EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE};
        pbufferSurface = EGL14.eglCreatePbufferSurface(eglDisplay, eglConfig, pbufAttribs, 0);
        if (pbufferSurface == EGL14.EGL_NO_SURFACE) throw new IllegalStateException("eglCreatePbufferSurface failed");
        EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext);
        int[] limits = new int[2];
        GLES20.glGetIntegerv(GLES20.GL_MAX_TEXTURE_SIZE, limits, 0);
        maxTextureSize = limits[0];
        GLES20.glGetIntegerv(GLES20.GL_MAX_VIEWPORT_DIMS, limits, 0);
        maxViewportSize = Math.min(limits[0], limits[1]);

        program = buildProgram(VERTEX_SHADER, FRAGMENT_SHADER);
        if (program == 0) throw new IllegalStateException("Unable to link the magnifier shader program");
        aPosLoc = GLES20.glGetAttribLocation(program, "aPos");
        aTexLoc = GLES20.glGetAttribLocation(program, "aTex");
        uModelMatrixLoc = GLES20.glGetUniformLocation(program, "uModelMatrix");
        uTexMatrixLoc = GLES20.glGetUniformLocation(program, "uTexMatrix");
        uTexLoc = GLES20.glGetUniformLocation(program, "uTex");
        uFilterLoc = GLES20.glGetUniformLocation(program, "uFilter");
        uTexelLoc = GLES20.glGetUniformLocation(program, "uTexel");
        uContrastLoc = GLES20.glGetUniformLocation(program, "uContrast");
        uSharpnessLoc = GLES20.glGetUniformLocation(program, "uSharpness");
        uNoiseFloorLoc = GLES20.glGetUniformLocation(program, "uNoiseFloor");

        int[] tex = new int[1];
        GLES20.glGenTextures(1, tex, 0);
        oesTexId = tex[0];
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);

        cameraTexture = new SurfaceTexture(oesTexId);
        cameraTexture.setDefaultBufferSize(PBUFFER_W, PBUFFER_H);
        cameraTexture.setOnFrameAvailableListener(st -> {
            if (!closed && !frozen) {
                renderFrame();
            }
        }, glHandler);
        cameraSurface = new Surface(cameraTexture);

    }

    /** Allocate readback resources only for a stream or an explicit still export. */
    private boolean bindOffscreen(int width, int height) {
        if (width <= 0 || height <= 0 || Math.max(width, height) > maxCaptureEdge()
                || (long) width * height > MAX_CAPTURE_PIXELS) return false;
        if (!EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)) return false;
        if (framebuffer == 0) {
            int[] names = new int[1];
            GLES20.glGenFramebuffers(1, names, 0);
            framebuffer = names[0];
            GLES20.glGenTextures(1, names, 0);
            colorTexture = names[0];
        }
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, framebuffer);
        if (framebufferW != width || framebufferH != height) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTexture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, width, height, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, colorTexture, 0);
            if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) {
                framebufferW = framebufferH = 0;
                return false;
            }
            framebufferW = width;
            framebufferH = height;
        }
        int bytes = width * height * 4;
        if (pixelBuf == null || pixelBuf.capacity() < bytes) {
            try {
                pixelBuf = ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder());
            } catch (OutOfMemoryError unavailable) {
                return false;
            }
        }
        return true;
    }

    private boolean renderFailureReported;

    private void renderFrame() {
        try {
            renderFrameInternal();
            renderFailureReported = false;
        } catch (RuntimeException | OutOfMemoryError failure) {
            encodingJpeg.set(false);
            if (!renderFailureReported) {
                renderFailureReported = true;
                statusSink.accept(AppStatus.of(AppStatus.Code.GPU_RENDER_FAILED));
            }
        }
    }

    private void renderFrameInternal() {
        if (closed || cameraTexture == null) return;
        if (!frozen) {
            cameraTexture.updateTexImage();
            metrics.frame();
        }
        cameraTexture.getTransformMatrix(texMatrix);
        long analysisTime = android.os.SystemClock.elapsedRealtime();
        if ((autoContrast || lightingWarnings || (automaticSharpness && filterOrdinal == 16))
                && !frozen && analysisTime - lastAnalysis >= 1500) {
            lastAnalysis = analysisTime;
            analyseContrast();
        }

        if (windowSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(eglDisplay, windowSurface, windowSurface, eglContext);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0);
            drawQuad(previewW, previewH, false, (rotationDegrees + rotationOffset) % 360);
            EGL14.eglSwapBuffers(eglDisplay, windowSurface);
        }

        long now = android.os.SystemClock.elapsedRealtime();
        long interval = (long) cameraW * cameraH > 4_000_000 ? 100
                : (long) cameraW * cameraH > 2_100_000 ? 66 : 33;
        if (now < streamRetryAfter) return;
        if (jpegEnabled && frozen && (now - lastJpegMs < interval || encodingJpeg.get())) {
            glHandler.removeCallbacks(redrawFrozen);
            glHandler.postDelayed(redrawFrozen, Math.max(40, interval));
        } else if (jpegEnabled && now - lastJpegMs >= interval && encodingJpeg.compareAndSet(false, true)) {
            lastJpegMs = now;
            int rot = StreamRotation.degrees(deviceAngle, rotationDegrees, rotationOffset);
            boolean swapped = (Math.abs(texMatrix[0]) < Math.abs(texMatrix[1])) ^ (rot % 180 != 0);
            boolean portrait = swapped ? cameraW > cameraH : cameraH > cameraW;
            int mode = layoutMode;
            if (mode != 0 && portrait != (mode == 1)) {
                rot = (rot + 90) % 360;
                portrait = !portrait;
            }
            int width = portrait ? Math.min(cameraW, cameraH) : Math.max(cameraW, cameraH);
            int height = portrait ? Math.max(cameraW, cameraH) : Math.min(cameraW, cameraH);
            if (reducedStreamSize || !bindOffscreen(width, height)) {
                if (!reducedStreamSize) {
                    reducedStreamSize = true;
                    statusSink.accept(AppStatus.of(AppStatus.Code.GPU_STREAM_REDUCED));
                }
                float scale = Math.min(1f, Math.min(1920f / Math.max(width, height),
                        (float) Math.sqrt((1920.0 * 1080) / ((double) width * height))));
                width = Math.max(1, Math.round(width * scale));
                height = Math.max(1, Math.round(height * scale));
                if (!bindOffscreen(width, height)) {
                    streamRetryAfter = now + 5000;
                    encodingJpeg.set(false);
                    return;
                }
            }
            if (readbackBitmap == null || readbackBitmap.getWidth() != width || readbackBitmap.getHeight() != height) {
                if (readbackBitmap != null) {
                    readbackBitmap.recycle();
                    readbackBitmap = null;
                }
                try {
                    readbackBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                } catch (OutOfMemoryError unavailable) {
                    reducedStreamSize = true;
                    streamRetryAfter = now + 5000;
                    encodingJpeg.set(false);
                    statusSink.accept(AppStatus.of(AppStatus.Code.STREAM_MEMORY));
                    return;
                }
            }
            metrics.streamSize(width, height);
            drawQuad(width, height, true, rot);
            pixelBuf.position(0);
            GLES20.glReadPixels(0, 0, width, height, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf);
            pixelBuf.position(0);
            readbackBitmap.copyPixelsFromBuffer(pixelBuf);
            try {
                jpegExecutor.execute(() -> {
                    try {
                        if (closed) return;
                        ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024);
                        readbackBitmap.compress(Bitmap.CompressFormat.JPEG, 95, out);
                        jpegSink.accept(out.toByteArray());
                    } finally {
                        encodingJpeg.set(false);
                        if (!jpegEnabled && !closed) glHandler.post(this::releaseIdleReadback);
                    }
                });
            } catch (RejectedExecutionException e) {
                encodingJpeg.set(false);
            }
        }
    }

    /** Sample a small GPU-rendered image once per second; smooth percentile bounds. */
    private void analyseContrast() {
        if (!EGL14.eglMakeCurrent(eglDisplay, pbufferSurface, pbufferSurface, eglContext)) return;
        if (analysisFramebuffer == 0) {
            int[] names = new int[1];
            GLES20.glGenFramebuffers(1, names, 0);
            analysisFramebuffer = names[0];
            GLES20.glGenTextures(1, names, 0);
            analysisTexture = names[0];
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, analysisTexture);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE);
            GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, 32, 18, 0,
                    GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null);
            GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, analysisFramebuffer);
            GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
                    GLES20.GL_TEXTURE_2D, analysisTexture, 0);
        } else GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, analysisFramebuffer);
        if (GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) != GLES20.GL_FRAMEBUFFER_COMPLETE) return;
        analysing = true;
        try { drawQuad(32, 18, true, 0, false); }
        finally { analysing = false; }
        analysisPixels.rewind();
        GLES20.glReadPixels(0, 0, 32, 18, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, analysisPixels);
        int[] histogram = new int[256];
        boolean swapped = Math.abs(texMatrix[0]) < Math.abs(texMatrix[1]);
        float aspect = swapped ? cameraH / (float) cameraW : cameraW / (float) cameraH;
        float fitX = Math.min(1f, aspect / (32f / 18f));
        float fitY = Math.min(1f, (32f / 18f) / aspect);
        int samples = 0;
        for (int i = 0; i < 32 * 18; i++) {
            if (Math.abs((i % 32 + .5f) / 32f - .5f) > fitX / 2
                    || Math.abs((i / 32 + .5f) / 18f - .5f) > fitY / 2) continue;
            int r = analysisPixels.get(i * 4) & 255, g = analysisPixels.get(i * 4 + 1) & 255;
            int b = analysisPixels.get(i * 4 + 2) & 255;
            histogram[(r * 77 + g * 150 + b * 29) >> 8]++;
            samples++;
        }
        if (samples == 0) return;
        int weighted = 0;
        for (int i = 0; i < histogram.length; i++) weighted += i * histogram[i];
        float mean = weighted / (255f * samples);
        sceneLuminance = Float.isNaN(sceneLuminance) ? mean : sceneLuminance + .35f * (mean - sceneLuminance);
        int dark = 0, bright = 0;
        for (int i = 0; i < 24; i++) dark += histogram[i];
        for (int i = 246; i < 256; i++) bright += histogram[i];
        int lighting = dark > samples * .8 ? 1 : bright > samples * .8 ? 2 : 0;
        if (lightingWarnings && lighting != lastLighting) lightingSink.accept(lighting);
        lastLighting = lighting;
        int percentile = Math.max(1, samples / 32);
        int low = 0, high = 255, count = 0;
        while (low < 255 && (count += histogram[low]) < percentile) low++;
        count = 0;
        while (high > 0 && (count += histogram[high]) < percentile) high--;
        if (high - low < 48) { low = 0; high = 255; }
        contrastLow += (low / 255f - contrastLow) * .2f;
        contrastHigh += (high / 255f - contrastHigh) * .2f;
    }

    void readStill(Consumer<Bitmap> result) {
        if (closed || !glHandler.post(() -> {
            Bitmap image = null;
            try {
                if (!closed && ready && frozen && cameraTexture.getTimestamp() != 0) {
                    int rot = (rotationDegrees + rotationOffset) % 360;
                    boolean swapped = (Math.abs(texMatrix[0]) < Math.abs(texMatrix[1])) ^ (rot % 180 != 0);
                    int w = swapped ? cameraH : cameraW;
                    int h = swapped ? cameraW : cameraH;
                    if (bindOffscreen(w, h)) {
                        // Export the entire frozen texture, independent of screen size and viewing crop.
                        drawQuad(w, h, true, rot, false);
                        pixelBuf.rewind();
                        GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pixelBuf);
                        if (GLES20.glGetError() == GLES20.GL_NO_ERROR) {
                            image = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                            image.copyPixelsFromBuffer(pixelBuf.rewind());
                        }
                    }
                }
            } catch (RuntimeException | OutOfMemoryError failure) {
                if (image != null) image.recycle();
                image = null;
            }
            result.accept(image);
        })) result.accept(null);
    }

    private void drawQuad(int w, int h, boolean flipY, int rot) {
        drawQuad(w, h, flipY, rot, true);
    }

    private void drawQuad(int w, int h, boolean flipY, int rot, boolean viewing) {
        GLES20.glViewport(0, 0, w, h);
        GLES20.glClearColor(0f, 0f, 0f, 1f);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT);


        boolean texSwapped = Math.abs(texMatrix[0]) < Math.abs(texMatrix[1]);
        boolean swapped = texSwapped ^ (rot == 90 || rot == 270);
        float effW = swapped ? cameraH : cameraW;
        float effH = swapped ? cameraW : cameraH;
        float camAspect = effW / Math.max(1f, effH);
        float viewAspect = w / (float) Math.max(1, h);
        float scaleX = 1f;
        float scaleY = 1f;
        if (camAspect > viewAspect) {
            scaleY = viewAspect / camAspect;
        } else {
            scaleX = camAspect / viewAspect;
        }

        Matrix.setIdentityM(modelMatrix, 0);
        if (flipY) {
            Matrix.scaleM(modelMatrix, 0, 1f, -1f, 1f);
        }
        if (viewing && frozen && frozenZoom > 1f) {
            Matrix.translateM(modelMatrix, 0, frozenPanX, frozenPanY, 0f);
            Matrix.scaleM(modelMatrix, 0, frozenZoom, frozenZoom, 1f);
        }
        float digitalScale = viewing ? extraZoom : 1f;
        Matrix.scaleM(modelMatrix, 0, scaleX * digitalScale, scaleY * digitalScale, 1f);
        if (mirrorX) {
            Matrix.scaleM(modelMatrix, 0, -1f, 1f, 1f);
        }
        if (rot != 0) {
            Matrix.rotateM(modelMatrix, 0, -rot, 0f, 0f, 1f);
        }

        if (!flipY) {
            synchronized (inversePreview) {
                hasPreviewTransform = Matrix.invertM(inversePreview, 0, modelMatrix, 0);
                System.arraycopy(texMatrix, 0, previewTexture, 0, 16);
            }
        }
        if (flipY && viewing) {
            synchronized (inverseStream) {
                hasStreamTransform = Matrix.invertM(inverseStream, 0, modelMatrix, 0);
                System.arraycopy(texMatrix, 0, streamTexture, 0, 16);
            }
        }
        GLES20.glUseProgram(program);
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTexId);
        GLES20.glUniform1i(uTexLoc, 0);
        GLES20.glUniformMatrix4fv(uModelMatrixLoc, 1, false, modelMatrix, 0);
        GLES20.glUniformMatrix4fv(uTexMatrixLoc, 1, false, texMatrix, 0);
        GLES20.glUniform1i(uFilterLoc, analysing ? 0 : filterOrdinal);
        GLES20.glUniform2f(uContrastLoc, autoContrast && !analysing ? contrastLow : 0f,
                autoContrast && !analysing ? contrastHigh : 0f);
        GLES20.glUniform1f(uSharpnessLoc, ImageTuning.sharpness(sharpness, sceneLuminance, automaticSharpness));
        GLES20.glUniform1f(uNoiseFloorLoc, ImageTuning.noiseFloor(sceneLuminance, automaticSharpness));
        GLES20.glUniform2f(uTexelLoc, 1f / cameraW, 1f / cameraH);

        quadBuffer.position(0);
        GLES20.glEnableVertexAttribArray(aPosLoc);
        GLES20.glVertexAttribPointer(aPosLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer);

        quadBuffer.position(2);
        GLES20.glEnableVertexAttribArray(aTexLoc);
        GLES20.glVertexAttribPointer(aTexLoc, 2, GLES20.GL_FLOAT, false, 16, quadBuffer);

        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4);
    }

    private static int buildProgram(String vs, String fs) {
        int v = compileShader(GLES20.GL_VERTEX_SHADER, vs);
        int f = compileShader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] status = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, status, 0);
        GLES20.glDeleteShader(v);
        GLES20.glDeleteShader(f);
        if (status[0] == 0) {
            String message = GLES20.glGetProgramInfoLog(p);
            GLES20.glDeleteProgram(p);
            throw new IllegalStateException("GLSL link failed: " + message);
        }
        return p;
    }

    private static int compileShader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] status = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String message = GLES20.glGetShaderInfoLog(s);
            GLES20.glDeleteShader(s);
            throw new IllegalStateException("GLSL compile failed: " + message);
        }
        return s;
    }

    @Override
    public void close() {
        closed = true;
        jpegExecutor.shutdownNow();
        glHandler.post(() -> {
            if (framebuffer != 0) GLES20.glDeleteFramebuffers(1, new int[]{framebuffer}, 0);
            if (colorTexture != 0) GLES20.glDeleteTextures(1, new int[]{colorTexture}, 0);
            if (analysisFramebuffer != 0) GLES20.glDeleteFramebuffers(1, new int[]{analysisFramebuffer}, 0);
            if (analysisTexture != 0) GLES20.glDeleteTextures(1, new int[]{analysisTexture}, 0);
            if (cameraSurface != null) cameraSurface.release();
            if (cameraTexture != null) cameraTexture.release();
            if (windowSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, windowSurface);
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(eglDisplay, pbufferSurface);
            if (eglContext != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(eglDisplay, eglContext);
            if (eglDisplay != EGL14.EGL_NO_DISPLAY) EGL14.eglTerminate(eglDisplay);
        });
        glThread.quitSafely();
    }
}
