package com.fleditor.core;

/**
 * Ability layout of the 44-byte player block (same layout in EDIT.bin at record+0x98
 * and in ML saves at record+0x24 / +0x50). Mapped by comparing in-game values of two players.
 * Each byte: low 7 bits = value, bit 7 = flag (kept untouched).
 */
public final class Abilities {
    public static final class F {
        public final int off; public final String name;
        F(int off, String name) { this.off = off; this.name = name; }
    }
    public static final F[] LIST = {
        new F(2, "Serang"), new F(3, "Bertahan"), new F(21, "Akurasi sundulan"), new F(10, "Akurasi dribel"),
        new F(12, "Akurasi op. pendek"), new F(13, "Kecepatan op. pendek"), new F(14, "Akurasi op. panjang"),
        new F(15, "Kecepatan op. panjang"), new F(16, "Akurasi tembakan"), new F(19, "Tendangan Placing"),
        new F(20, "Tikungan"), new F(24, "Kontrol bola"), new F(27, "Skill penjaga gawang"),
        new F(8, "Responsivitas"), new F(9, "Tenaga ledak"), new F(11, "Kecepatan dribel"),
        new F(6, "Kecepatan puncak"), new F(4, "Keseimbangan badan"), new F(5, "Stamina"),
        new F(17, "Tenaga tendangan"), new F(22, "Lompat"), new F(26, "Ketangguhan"), new F(23, "Kerja Sama Tim"),
    };
    /** Tendencies: stored value = displayed - 1 (1..3 shown). */
    public static final F ATTACK_TENDENCY = new F(25, "Kecenderungan serang");
    public static final F DEFENSE_TENDENCY = new F(7, "Kecenderungan bertahan");

    public static int get(byte[] b, int base, int off) { return b[base + off] & 0x7F; }
    public static void set(byte[] b, int base, int off, int v) {
        v = Math.max(0, Math.min(99, v));
        b[base + off] = (byte) ((b[base + off] & 0x80) | v);
    }
}
