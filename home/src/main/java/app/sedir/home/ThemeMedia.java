package app.sedir.home;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * Pure-Java image header reader (PNG, WebP, JPEG) so Sedir and companion tools can validate
 * theme asset pixel bounds without relying on Android bitmap decoders.
 */
final class ThemeMedia {
    private ThemeMedia() { }

    static int[] imageDimensions(File file) throws IOException {
        try (InputStream in = new BufferedInputStream(new FileInputStream(file))) {
            return imageDimensions(in);
        }
    }

    /** Returns {width, height}, or null when the header is missing, corrupt, or unsupported. */
    static int[] imageDimensions(InputStream in) throws IOException {
        byte[] h = new byte[32];
        int n = readUpTo(in, h, 32);
        if (n >= 24 && h[0] == (byte) 0x89 && h[1] == 'P' && h[2] == 'N' && h[3] == 'G'
                && h[4] == 0x0D && h[5] == 0x0A && h[6] == 0x1A && h[7] == 0x0A
                && h[12] == 'I' && h[13] == 'H' && h[14] == 'D' && h[15] == 'R') {
            int w = ((h[16] & 0xFF) << 24) | ((h[17] & 0xFF) << 16) | ((h[18] & 0xFF) << 8) | (h[19] & 0xFF);
            int ht = ((h[20] & 0xFF) << 24) | ((h[21] & 0xFF) << 16) | ((h[22] & 0xFF) << 8) | (h[23] & 0xFF);
            return valid(w, ht);
        }
        if (n >= 25 && h[0] == 'R' && h[1] == 'I' && h[2] == 'F' && h[3] == 'F'
                && h[8] == 'W' && h[9] == 'E' && h[10] == 'B' && h[11] == 'P') {
            if (h[12] == 'V' && h[13] == 'P' && h[14] == '8' && h[15] == ' ' && n >= 30
                    && h[23] == (byte) 0x9D && h[24] == 0x01 && h[25] == 0x2A) {
                int w = ((h[26] & 0xFF) | ((h[27] & 0xFF) << 8)) & 0x3FFF;
                int ht = ((h[28] & 0xFF) | ((h[29] & 0xFF) << 8)) & 0x3FFF;
                return valid(w, ht);
            }
            if (h[12] == 'V' && h[13] == 'P' && h[14] == '8' && h[15] == 'L' && h[20] == 0x2F) {
                int bits = (h[21] & 0xFF) | ((h[22] & 0xFF) << 8) | ((h[23] & 0xFF) << 16) | ((h[24] & 0xFF) << 24);
                return valid((bits & 0x3FFF) + 1, ((bits >> 14) & 0x3FFF) + 1);
            }
            if (h[12] == 'V' && h[13] == 'P' && h[14] == '8' && h[15] == 'X' && n >= 30) {
                int w = ((h[24] & 0xFF) | ((h[25] & 0xFF) << 8) | ((h[26] & 0xFF) << 16)) + 1;
                int ht = ((h[27] & 0xFF) | ((h[28] & 0xFF) << 8) | ((h[29] & 0xFF) << 16)) + 1;
                return valid(w, ht);
            }
            return null;
        }
        if (n >= 4 && (h[0] & 0xFF) == 0xFF && (h[1] & 0xFF) == 0xD8) {
            return jpegDimensions(h, n, in);
        }
        return null;
    }

    private static int[] jpegDimensions(byte[] head, int headLen, InputStream rest) throws IOException {
        ByteSource src = new ByteSource(head, headLen, rest);
        src.skip(2);
        while (true) {
            int b = src.read();
            if (b < 0) return null;
            if (b != 0xFF) continue;
            int marker;
            do { marker = src.read(); } while (marker == 0xFF);
            if (marker < 0 || marker == 0xD9 || marker == 0xDA) return null;
            if (marker == 0x00 || (marker >= 0xD0 && marker <= 0xD8) || marker == 0x01) continue;
            int len = src.readU16Be();
            if (len < 2) return null;
            if ((marker >= 0xC0 && marker <= 0xC3) || (marker >= 0xC5 && marker <= 0xC7)
                    || (marker >= 0xC9 && marker <= 0xCB) || (marker >= 0xCD && marker <= 0xCF)) {
                if (len < 7 || src.read() < 0) return null;
                int ht = src.readU16Be();
                int w = src.readU16Be();
                return valid(w, ht);
            }
            if (!src.skipBytes(len - 2)) return null;
        }
    }

    private static final class ByteSource {
        final byte[] buf;
        final int len;
        final InputStream in;
        int idx;

        ByteSource(byte[] b, int l, InputStream s) { buf = b; len = l; in = s; }

        void skip(int n) { idx = Math.min(len, idx + n); }

        int read() throws IOException { return idx < len ? (buf[idx++] & 0xFF) : in.read(); }

        int readU16Be() throws IOException {
            int hi = read(), lo = read();
            return (hi < 0 || lo < 0) ? -1 : ((hi << 8) | lo);
        }

        boolean skipBytes(int count) throws IOException {
            for (int i = 0; i < count; i++) if (read() < 0) return false;
            return true;
        }
    }

    private static int readUpTo(InputStream in, byte[] dst, int max) throws IOException {
        int off = 0;
        while (off < max) {
            int r = in.read(dst, off, max - off);
            if (r < 0) break;
            off += r;
        }
        return off;
    }

    private static int[] valid(int w, int h) { return (w > 0 && h > 0) ? new int[]{w, h} : null; }
}
