// SPDX-License-Identifier: AGPL-3.0-or-later
package org.zerodot1.zoomcraft;

/** A language-independent status delivered across worker and UI threads. */
record AppStatus(Code code, int detail) {
    enum Code {
        NONE, CAMERA_CONTROL_FAILED, CAMERA_MONITOR_FAILED, CAMERA_LIST_FAILED,
        GPU_UNAVAILABLE, GPU_PREPARING, CAMERA_START_FAILED, CAMERA_CONFIG_FAILED,
        CAMERA_DISCONNECTED, CAMERA_ERROR, CAMERA_UNAVAILABLE, FIXED_FOCUS, FOCUS_FAILED,
        GPU_INIT_FAILED, GPU_RENDER_FAILED, GPU_STREAM_REDUCED, STREAM_MEMORY,
        MIC_UNAVAILABLE, SERVER_ACTIVE, SERVER_INTERRUPTED, SERVER_STOPPED, SERVER_START_FAILED,
        CAMERA_PERMISSION_DENIED, MIC_PERMISSION_DENIED, LAN_PERMISSION_DENIED
    }

    static AppStatus of(Code code) { return new AppStatus(code, 0); }
    static AppStatus of(Code code, int detail) { return new AppStatus(code, detail); }

    boolean isError() {
        return switch (code) {
            case NONE, GPU_PREPARING, FIXED_FOCUS, GPU_STREAM_REDUCED, SERVER_ACTIVE, SERVER_STOPPED -> false;
            default -> true;
        };
    }
}
