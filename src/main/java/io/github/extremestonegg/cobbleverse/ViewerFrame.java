package io.github.extremestonegg.cobbleverse;

import java.util.Arrays;

/** Independent RGB565 frames. Full-size runs where possible, 120x80 otherwise. */
final class ViewerFrame {
    static final int MAX_BYTES = 24576;
    private static final int PIXELS = 240 * 160;
    private static final int HALF = 1 + PIXELS / 2;
    private final byte[] scratch = new byte[MAX_BYTES];

    private static int pixel(byte[] rgb, int i) {
        int p = i * 3;
        return ((rgb[p] & 248) << 8) | ((rgb[p+1] & 252) << 3) | ((rgb[p+2] & 255) >> 3);
    }

    byte[] encode(byte[] rgb) {
        if (rgb.length != PIXELS * 3) throw new IllegalArgumentException();
        scratch[0] = 1;
        int offset = 1;
        for (int i = 0; i < PIXELS; ) {
            if (offset + 3 > MAX_BYTES) return reduced(rgb);
            int color = pixel(rgb, i);
            int end = i + 1;
            while (end < PIXELS && end - i < 255 && pixel(rgb, end) == color) end++;
            scratch[offset++] = (byte)(end - i);
            scratch[offset++] = (byte)(color >> 8);
            scratch[offset++] = (byte)color;
            i = end;
        }
        return Arrays.copyOf(scratch, offset);
    }

    private byte[] reduced(byte[] rgb) {
        byte[] result = new byte[HALF];
        int offset = 1;
        for (int y = 0; y < 160; y += 2) {
            for (int x = 0; x < 240; x += 2) {
                int color = pixel(rgb, y * 240 + x);
                result[offset++] = (byte)(color >> 8);
                result[offset++] = (byte)color;
            }
        }
        return result;
    }

    static boolean valid(byte[] frame) {
        if (frame.length == 0 || frame.length > MAX_BYTES) return false;
        if (frame[0] == 0) return frame.length == HALF;
        if (frame[0] != 1 || frame.length % 3 != 1) return false;
        int total = 0;
        for (int p = 1; p < frame.length; p += 3) {
            if (frame[p] == 0) return false;
            total += frame[p] & 255;
        }
        return total == PIXELS;
    }

    static boolean decode(byte[] frame, byte[] rgb) {
        if (!valid(frame) || rgb.length != PIXELS * 3) return false;
        for (int i = 0, p = 1; p < frame.length; ) {
            int n = frame[0] == 1 ? frame[p++] & 255 : 1;
            int color = (frame[p++] & 255) << 8 | (frame[p++] & 255);
            if (frame[0] == 1) {
                for (int end = i + n; i < end; i++) put(rgb, i, color);
            } else {
                int j = i / 120 * 480 + (i % 120) * 2;
                put(rgb, j, color);
                put(rgb, j + 1, color);
                put(rgb, j + 240, color);
                put(rgb, j + 241, color);
                i++;
            }
        }
        return true;
    }

    private static void put(byte[] rgb, int i, int color) {
        rgb[3*i] = (byte)((color >>> 11) * 255 / 31);
        rgb[3*i+1] = (byte)(((color >>> 5) & 63) * 255 / 63);
        rgb[3*i+2] = (byte)((color & 31) * 255 / 31);
    }
}