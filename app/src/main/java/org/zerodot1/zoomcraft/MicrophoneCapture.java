/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import android.annotation.SuppressLint;
import android.content.Context;
import android.media.AudioDeviceInfo;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;

/** Local PCM capture with explicit input-device preference; the caller owns RECORD_AUDIO permission. */
final class MicrophoneCapture implements AutoCloseable {
    interface Listener {
        void pcm(byte[] data);
        void status(AppStatus message);
        void active(boolean active);
        void sampleRate(int rate);
    }

    private final Listener listener;
    private final Context context;
    private final AtomicBoolean running = new AtomicBoolean(false);
    private volatile boolean desired;
    private volatile long generation;
    private volatile AudioRecord recorder;
    private volatile Thread thread;
    static final int SYSTEM_DEFAULT = -1;
    private volatile int deviceId = SYSTEM_DEFAULT;

    MicrophoneCapture(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
    }

    synchronized void select(int id) {
        if (deviceId == id) return;
        deviceId = id;
        if (desired) generation++;
        if (running.get()) {
            AudioRecord r = recorder;
            if (r != null) {
                try {
                    r.stop();
                } catch (RuntimeException ignored) {
                }
            }
        }
    }

    synchronized void start() {
        if (!desired) generation++;
        desired = true;
        if (!running.compareAndSet(false, true)) return;
        long attempt = generation;
        int selected = deviceId;
        thread = new Thread(() -> capture(attempt, selected), "ZoomCraft-Microphone");
        thread.setDaemon(true);
        thread.start();
    }

    @SuppressLint("MissingPermission")
    private void capture(long attempt, int selected) {
        AudioRecord local = null;
        try {
            int rate = 0, min = 0;
            for (int candidate : new int[]{48000, 44100, 16000}) {
                int size = AudioRecord.getMinBufferSize(candidate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
                if (size > 0) { rate = candidate; min = size; break; }
            }
            if (rate == 0) {
                throw new IllegalStateException("Unsupported microphone format");
            }
            local = new AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(new AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                            .build())
                    .setBufferSizeInBytes(Math.max(min * 2, 4096))
                    .build();
            if (selected != SYSTEM_DEFAULT) {
                AudioManager am = context.getSystemService(AudioManager.class);
                AudioDeviceInfo input = Arrays.stream(am.getDevices(AudioManager.GET_DEVICES_INPUTS))
                        .filter(d -> d.getId() == selected).findFirst().orElseThrow(IllegalStateException::new);
                if (!local.setPreferredDevice(input)) throw new IllegalStateException();
            }
            // Let Android resolve the default once. Never send PCM after a route change.
            int activeInput = selected;
            synchronized (this) {
                if (!desired || generation != attempt) return;
                recorder = local;
                local.startRecording();
            }
            listener.sampleRate(local.getSampleRate());
            byte[] block = new byte[Math.max(2, local.getSampleRate() / 50 * 2)];
            boolean reportedActive = false;
            while (running.get() && desired && generation == attempt) {
                int n = local.read(block, 0, block.length, AudioRecord.READ_BLOCKING);
                if (!desired || generation != attempt) break;
                AudioDeviceInfo route = local.getRoutedDevice();
                if (route == null || !route.isSource() || n <= 0) throw new IllegalStateException();
                if (activeInput == SYSTEM_DEFAULT) activeInput = route.getId();
                if (route.getId() != activeInput) throw new IllegalStateException();
                if (running.get()) {
                    if (!reportedActive) {
                        listener.active(true);
                        reportedActive = true;
                    }
                    listener.pcm(Arrays.copyOf(block, n));
                }
            }
        } catch (RuntimeException e) {
            synchronized (this) {
                // A stop or device change may interrupt an older blocking read.
                if (desired && generation == attempt) {
                    desired = false;
                    listener.status(AppStatus.of(AppStatus.Code.MIC_UNAVAILABLE));
                }
            }
        } finally {
            listener.active(false);
            recorder = null;
            if (local != null) {
                try {
                    if (local.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING) local.stop();
                } catch (RuntimeException ignored) {
                }
                local.release();
            }
            synchronized (this) {
                running.set(false);
                if (desired) start();
            }
        }
    }

    synchronized void stop() {
        if (desired) generation++;
        desired = false;
        if (!running.get()) return;
        AudioRecord r = recorder;
        if (r != null) {
            try {
                r.stop();
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Override
    public void close() {
        stop();
    }
}
