package com.fleditor.core;

import java.util.zip.CRC32;

/** Common container for PES2013 EDIT.bin / ML / BL files (same encryption + checksums). */
public abstract class PesFile {
    public static final int HDR = 0x308;
    protected final byte[] plain;

    protected final boolean encrypted;   // false when the file on disk is already plain (decrypted)

    protected PesFile(byte[] plain, boolean encrypted) { this.plain = plain; this.encrypted = encrypted; }

    /** true when the file is already decrypted (valid CRCs without any decryption) */
    protected static boolean isPlain(byte[] f) {
        return f.length >= HDR + 128 && u16(f, 0x304) == crc16(f, HDR, f.length - HDR) && u16(f, 0x306) == crc16(f, 0, 0x306);
    }

    protected static byte[] load(byte[] file) { return isPlain(file) ? file.clone() : decryptFile(file); }

    // ---------- crypto ----------
    private static byte[] stream(int seed, int n) {
        byte[] out = new byte[n];
        int eax = seed & 0xFFFF;
        for (int i = 0; i < n; i++) {
            int cl = (eax >>> 16) & 0xF;
            out[i] = (byte) (eax >>> cl);
            eax = eax * 0x41c64e6d + 0x3039;
        }
        return out;
    }

    protected static int u16(byte[] b, int o) { return (b[o] & 0xFF) | ((b[o + 1] & 0xFF) << 8); }
    protected static void p16(byte[] b, int o, int v) { b[o] = (byte) v; b[o + 1] = (byte) (v >>> 8); }

    private static int[] T16;
    static int crc16(byte[] b, int off, int len) {
        if (T16 == null) {
            int[] t = new int[256];
            for (int i = 0; i < 256; i++) {
                int a = (i << 8) & 0xFFFF;
                for (int k = 0; k < 8; k++) a = ((a & 0x8000) != 0) ? (((a << 1) ^ 0x1021) & 0xFFFF) : ((a << 1) & 0xFFFF);
                t[i] = a;
            }
            T16 = t;
        }
        int c = 0;
        for (int i = 0; i < len; i++) c = ((c << 8) & 0xFFFF) ^ T16[((c >> 8) & 0xFF) ^ (b[off + i] & 0xFF)];
        return (~c) & 0xFFFF;
    }

    /** Decrypt a raw EDIT.bin. Throws if size/CRC look wrong. */
    static byte[] decryptFile(byte[] file) {
        if (file.length < HDR + 128) throw new IllegalArgumentException("File terlalu kecil, bukan file PES2013");
        byte[] b = file.clone();
        byte[] ks = stream(u16(b, 0x306), 0x302);
        for (int i = 0; i < 0x302; i++) b[4 + i] ^= ks[i];
        int key = u16(b, 0x304) ^ u16(b, 0x306);
        ks = stream(key, b.length - HDR);
        for (int i = 0; i < ks.length; i++) b[HDR + i] ^= ks[i];
        if (u16(b, 0x304) != crc16(b, HDR, b.length - HDR))
            throw new IllegalArgumentException("CRC tidak cocok - ini bukan EDIT.bin PES2013 yang valid");
        return b;
    }

    /** Recalculate checksums and encrypt. Returns bytes ready to write as EDIT.bin. */
    public byte[] save() {
        byte[] b = plain.clone();
        for (int i = 0; i < 4; i++) b[0x310 + i] = 0;
        CRC32 c = new CRC32();
        c.update(b, HDR, b.length - HDR);
        long v = c.getValue();
        for (int i = 0; i < 4; i++) b[0x310 + i] = (byte) (v >>> (8 * i));
        p16(b, 0x304, crc16(b, HDR, b.length - HDR));
        p16(b, 0x306, crc16(b, 0, 0x306));
        if (!encrypted) return b;
        byte[] ks = stream(u16(b, 0x304) ^ u16(b, 0x306), b.length - HDR);
        for (int i = 0; i < ks.length; i++) b[HDR + i] ^= ks[i];
        ks = stream(u16(b, 0x306), 0x302);
        for (int i = 0; i < 0x302; i++) b[4 + i] ^= ks[i];
        return b;
    }


    public int dataSize() { return plain.length - HDR; }
    public String title() {
        StringBuilder sb = new StringBuilder();
        for (int i = 4; i + 1 < 0x100; i += 2) { char c = (char) ((plain[i] & 0xFF) | ((plain[i + 1] & 0xFF) << 8)); if (c == 0) break; sb.append(c); }
        return sb.toString();
    }
}
