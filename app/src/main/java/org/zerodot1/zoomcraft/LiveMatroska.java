/* Copyright (C) 2026 ZeroDot1. SPDX-License-Identifier: AGPL-3.0-or-later. */
package org.zerodot1.zoomcraft;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

/** Streaming Matroska with independent JPEG frames and mono PCM, millisecond time base. */
final class LiveMatroska {
    private final OutputStream out;

    LiveMatroska(OutputStream out, int width, int height, int sampleRate) throws IOException {
        this.out = out;
        out.write(element(0x1a45dfa3, number(0x4286, 1), number(0x42f7, 1),
                number(0x42f2, 4), number(0x42f3, 8), string(0x4282, "matroska"),
                number(0x4287, 4), number(0x4285, 2)));
        out.write(new byte[]{0x18, 0x53, (byte)0x80, 0x67, 1, -1, -1, -1, -1, -1, -1, -1}); // unknown length
        out.write(element(0x1549a966, number(0x2ad7b1, 1000000),
                string(0x4d80, "ZoomCraft"), string(0x5741, "ZoomCraft")));
        byte[] bitmapInfo = ByteBuffer.allocate(40).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(40).putInt(width).putInt(height).putShort((short)1).putShort((short)24)
                .putInt(0x47504a4d).putInt(width * height * 3).array();
        out.write(element(0x1654ae6b,
                element(0xae, number(0xd7, 1), number(0x73c5, 1), number(0x83, 1),
                        string(0x86, "V_MS/VFW/FOURCC"), element(0x63a2, bitmapInfo),
                        element(0xe0, number(0xb0, width), number(0xba, height))),
                element(0xae, number(0xd7, 2), number(0x73c5, 2), number(0x83, 2),
                        string(0x86, "A_PCM/INT/LIT"), element(0xe1, number(0x9f, 1),
                                number(0x6264, 16), element(0xb5, ByteBuffer.allocate(4).putFloat(sampleRate).array())))));
    }

    void write(long ms, byte[] jpeg, byte[] pcm) throws IOException {
        byte[] time = number(0xe7, ms);
        header(out, 0x1f43b675, time.length + pcm.length + 9 + (jpeg == null ? 0 : jpeg.length + 9));
        out.write(time);
        if (jpeg != null) block(1, jpeg);
        block(2, pcm);
    }

    private void block(int track, byte[] data) throws IOException {
        header(out, 0xa3, data.length + 4);
        out.write(128 | track);
        out.write(0);
        out.write(0);
        out.write(128);
        out.write(data);
    }

    private static void header(OutputStream out, int id, int length) throws IOException {
        for (int shift = 24; shift >= 0; shift -= 8)
            if ((id >>> shift) != 0) out.write(id >>> shift);
        // Four-byte EBML size, including for blocks to keep cluster lengths predictable.
        out.write(0x10 | (length >>> 24));
        out.write(length >>> 16);
        out.write(length >>> 8);
        out.write(length);
    }

    private static byte[] number(int id, long value) throws IOException {
        int bytes = Math.max(1, (71 - Long.numberOfLeadingZeros(value)) / 8);
        byte[] data = new byte[bytes];
        for (int i = bytes - 1; i >= 0; i--, value >>>= 8) data[i] = (byte)value;
        return element(id, data);
    }

    private static byte[] string(int id, String value) throws IOException {
        return element(id, value.getBytes(StandardCharsets.US_ASCII));
    }

    private static byte[] element(int id, byte[]... parts) throws IOException {
        ByteArrayOutputStream result = new ByteArrayOutputStream();
        int length = 0;
        for (byte[] part : parts) length += part.length;
        header(result, id, length);
        for (byte[] part : parts) result.write(part);
        return result.toByteArray();
    }
}
