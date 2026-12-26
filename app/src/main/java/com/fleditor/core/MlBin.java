package com.fleditor.core;

/**
 * PES2013 Master League save (ML01.bin etc). Player table: records of 124 bytes
 * (ID u32 @0, ability block 44 bytes @0x24 and a second copy @0x50). Names are not stored here:
 * they come from EDIT.bin via the player ID.
 */
public final class MlBin extends PesFile {
    public static final int REC = 124, OFF_BLOCK = 0x24, OFF_BLOCK2 = 0x50;
    private final int start, count;

    public static MlBin open(byte[] file) { return new MlBin(load(file), !isPlain(file)); }

    private MlBin(byte[] plain, boolean encrypted) {
        super(plain, encrypted);
        int[] r = findTable();
        if (r == null) throw new IllegalArgumentException("Tabel pemain tidak ditemukan (bukan save Master League?)");
        start = r[0]; count = r[1];
    }

    /**
     * strict: both ability copies identical (fresh save, the original check).
     * relaxed: copies only mostly equal (they drift apart once seasons are played); extra sanity checks
     * on club number and player ID (while locating the table) keep other data (zero-filled or text areas) from being mistaken for it.
     */
    private static final int MAX_CLUB_NO = 0x3FF;

    private boolean ok(int p, boolean strict, boolean checkId) {
        int o = HDR + p;
        if (p < 0 || o + REC > plain.length) return false;
        int eq = 0;
        for (int k = 0; k < 44; k++) if (plain[o + OFF_BLOCK + k] == plain[o + OFF_BLOCK2 + k]) eq++;
        if (strict) return eq == 44;
        if (eq < 20) return false;
        int cn = u16(plain, o + 0x0C);
        if (cn > MAX_CLUB_NO && cn != FREE_AGENTS) return false;   // club numbers reach ~245 depending on the save
        if (!checkId) return true;
        long id = u16(plain, o) | ((long) u16(plain, o + 2) << 16);
        return id >= 1 && id <= 0xFFFFFFL;
    }

    /** age 14..50 and sane club number: used to find the END of the table (ability copies can differ a lot after seasons are played) */
    private boolean plausible(int p) {
        int o = HDR + p;
        if (p < 0 || o + REC > plain.length) return false;
        long age = u16(plain, o + 8) | ((long) u16(plain, o + 10) << 16);
        int cn = u16(plain, o + 0x0C);
        return age >= 14 && age <= 50 && (cn <= MAX_CLUB_NO || cn == FREE_AGENTS);
    }

    private int[] findTable() {
        int[] r = scan(true);
        return r != null ? r : scan(false);
    }

    private int[] scan(boolean strict) {
        int lim = Math.min(plain.length - HDR - REC * 60, 0x40000);
        for (int p = 0; p < lim; p++) {
            boolean run = true;
            for (int k = 0; k < 60 && run; k++) run = ok(p + k * REC, strict, true);
            if (!run) continue;
            while (plausible(p - REC)) p -= REC;   // extend back with the loose age/club test: in played saves the first records can fail the strict test, and a wrong start shifts every player index (negotiations then point at the wrong players)
            int n = 0;
            // count with the relaxed test even when the start was found strictly: after seasons are played
            // some records no longer have identical ability copies, which would cut the table short
            while (plausible(p + n * REC)) n++;
            return new int[]{p, n};
        }
        return null;
    }

    public int playerCount() { return count; }
    private int rec(int i) {
        if (i < 0 || i >= count) throw new IndexOutOfBoundsException("pemain " + i);
        return HDR + start + i * REC;
    }
    public int playerId(int i) {
        int o = rec(i);
        return (plain[o] & 0xFF) | ((plain[o + 1] & 0xFF) << 8) | ((plain[o + 2] & 0xFF) << 16) | ((plain[o + 3] & 0xFF) << 24);
    }
    public int ability(int i, int off) { return Abilities.get(plain, rec(i) + OFF_BLOCK, off); }
    /** Writes both copies of the block. */
    public void setAbility(int i, int off, int v) {
        Abilities.set(plain, rec(i) + OFF_BLOCK, off, v);
        Abilities.set(plain, rec(i) + OFF_BLOCK2, off, v);
    }
    public int tableStart() { return start; }

    // ---------- GP (Master League points) ----------
    /** GP is a 4-byte little-endian value at this offset of the data area (the PC editor caps it at 10000). */
    public static final int OFF_GP = 0x1b82bc;
    public long gp() {
        int o = HDR + OFF_GP;
        return (plain[o] & 0xFFL) | ((plain[o + 1] & 0xFFL) << 8) | ((plain[o + 2] & 0xFFL) << 16) | ((plain[o + 3] & 0xFFL) << 24);
    }
    public void setGp(long v) {
        v = Math.max(0L, Math.min(v, 0xFFFFFFFFL));
        int o = HDR + OFF_GP;
        for (int k = 0; k < 4; k++) plain[o + k] = (byte) (v >>> (8 * k));
    }

    // ---------- clubs ----------
    public static final int FREE_AGENTS = 0xFFFF;
    /** club number (0..230, 0xFFFF = no club) of ML player i */
    public int clubNumber(int i) { return u16(plain, rec(i) + 0x0C); }
    /** club code (matches the EDIT.bin club "id"); national teams have codes < 1000 */
    public int clubCode(int i) { return u16(plain, rec(i) + 0x0E); }

    /** club number -> club code, taken from player records */
    public java.util.TreeMap<Integer, Integer> clubs() {
        java.util.TreeMap<Integer, Integer> m = new java.util.TreeMap<>();
        for (int i = 0; i < count; i++) {
            int n = clubNumber(i);
            if (n == FREE_AGENTS) continue;
            int c = clubCode(i);
            Integer old = m.get(n);
            if (old == null || (old == 0 && c != 0)) m.put(n, c);   // club number 0 also holds unassigned players with code 0
        }
        return m;
    }

    public int clubSize(int clubNumber) {
        Integer code = clubs().get(clubNumber);
        int c = 0;
        for (int i = 0; i < count; i++)
            if (clubNumber(i) == clubNumber && (code == null || clubCode(i) == code)) c++;
        return c;
    }

    // ---------- negotiations (transfer / loan) ----------
    public static final int NEG = 0x50, NEG_COUNT = 1000;
    private int negStart = -2;

    private int negStart() {
        if (negStart != -2) return negStart;
        negStart = -1;
        int end = plain.length - HDR;
        for (int e = 0; e + NEG * NEG_COUNT + 4 <= end && negStart < 0; e++) {
            if (u32(HDR + e + NEG * NEG_COUNT) != NEG_COUNT) continue;
            // free slots all look the same, but slots already used by the game (offers, loans in progress)
            // carry other status bytes, so only require that most of the 1000 entries look valid
            int good = 0;
            for (int k = 0; k < NEG_COUNT; k++) if (negValid(e + k * NEG)) good++;
            if (good >= NEG_COUNT * 8 / 10) negStart = e;
        }
        return negStart;
    }

    private boolean negValid(int e) { return (plain[HDR + e + 2] & 0xF8) == 0xE0 && plain[HDR + e + 3] == 0x38; }
    private int u32(int o) {
        return (plain[o] & 0xFF) | ((plain[o + 1] & 0xFF) << 8) | ((plain[o + 2] & 0xFF) << 16) | ((plain[o + 3] & 0xFF) << 24);
    }
    /** money fields are 5 bytes (40 bit) little-endian, value x100 (the PC editor writes 9,999,999,999 this way) */
    private long u40(int o) { long v = 0; for (int k = 4; k >= 0; k--) v = (v << 8) | (plain[o + k] & 0xFF); return v; }
    private void p40(int o, long v) { for (int k = 0; k < 5; k++) plain[o + k] = (byte) (v >>> (8 * k)); }
    private void p32(int o, int v) { for (int k = 0; k < 4; k++) plain[o + k] = (byte) (v >>> (8 * k)); }

    private boolean negFree(int e) { return plain[HDR + e + 1] == 0 && u32(HDR + e + 4) == -1; }

    public boolean hasNegotiationTable() { return negStart() >= 0; }

    public int freeNegotiationSlots() {
        int s = negStart(), n = 0;
        if (s < 0) return 0;
        for (int k = 0; k < NEG_COUNT; k++) if (negFree(s + k * NEG)) n++;
        return n;
    }

    /** One negotiation (transfer or loan) as shown in the game's transfer screen. */
    public static final class Nego { public int slot, player, destClub, years; public boolean loan; public long fee, salary; }

    public java.util.List<Nego> negotiations() {
        java.util.List<Nego> r = new java.util.ArrayList<>();
        int s = negStart();
        if (s < 0) return r;
        for (int k = 0; k < NEG_COUNT; k++) {
            int e = s + k * NEG;
            if (negFree(e)) continue;
            Nego n = new Nego();
            n.slot = k; n.player = u16(plain, HDR + e + 4); n.destClub = u16(plain, HDR + e + 6);
            n.loan = (plain[HDR + e + 2] & 4) != 0;
            n.fee = u40(HDR + e + 8) / 100; n.salary = u40(HDR + e + 0x18) / 100;
            n.years = plain[HDR + e + 0x30] & 0xFF;
            r.add(n);
        }
        return r;
    }

    /**
     * Adds a negotiation with status "I Will Approve" (the same entry the original editor writes).
     * fee and salary are in pounds (stored x100). Returns slot index, or -1 if the table is full/missing.
     */
    /** Highest fee/salary in pounds (same as the PC editor): stored x100 in a 40-bit field. */
    public static final long MAX_MONEY = 9999999999L;

    /** Clears every negotiation of this ML player (copies a free slot over it). Returns how many were cleared. */
    public int clearNegotiations(int player) {
        int s = negStart();
        if (s < 0) return 0;
        int free = -1;
        for (int k = 0; k < NEG_COUNT && free < 0; k++) if (negFree(s + k * NEG)) free = k;
        if (free < 0) return 0;
        int n = 0;
        for (int k = 0; k < NEG_COUNT; k++) {
            int e = s + k * NEG;
            if (negFree(e) || u16(plain, HDR + e + 4) != player) continue;
            System.arraycopy(plain, HDR + s + free * NEG, plain, HDR + e, NEG);
            n++;
        }
        return n;
    }

    /** Edits an existing negotiation in place; approve=true sets status "I Will Approve". */
    public void updateNegotiation(int slot, boolean loan, long fee, long salary, int years, boolean approve) {
        int s = negStart();
        if (s < 0 || slot < 0 || slot >= NEG_COUNT) return;
        int o = HDR + s + slot * NEG;
        if (approve) { plain[o + 1] = 0x30; plain[o + 2] = (byte) (loan ? 0xE4 : 0xE0); plain[o + 3] = 0x38; }
        else plain[o + 2] = (byte) ((plain[o + 2] & ~4) | (loan ? 4 : 0));
        p40(o + 8, Math.max(0L, Math.min(fee, MAX_MONEY)) * 100);
        p40(o + 0x18, Math.max(0L, Math.min(salary, MAX_MONEY)) * 100);
        plain[o + 0x30] = (byte) Math.max(1, Math.min(years, 5));
    }

    /** Frees one negotiation slot. */
    public void clearSlot(int slot) {
        int s = negStart();
        if (s < 0) return;
        int free = -1;
        for (int k = 0; k < NEG_COUNT && free < 0; k++) if (negFree(s + k * NEG)) free = k;
        if (free < 0 || free == slot) return;
        System.arraycopy(plain, HDR + s + free * NEG, plain, HDR + s + slot * NEG, NEG);
    }

    public int addNegotiation(int player, int destClub, boolean loan, long fee, long salary, int years) {
        int s = negStart();
        if (s < 0) return -1;
        for (int k = 0; k < NEG_COUNT; k++) {
            int e = s + k * NEG, o = HDR + e;
            if (!negFree(e)) continue;
            plain[o + 1] = 0x30;
            plain[o + 2] = (byte) (loan ? 0xE4 : 0xE0);
            p16(plain, o + 4, player);
            p16(plain, o + 6, destClub);
            p40(o + 8, Math.max(0L, Math.min(fee, MAX_MONEY)) * 100);
            p40(o + 0x18, Math.max(0L, Math.min(salary, MAX_MONEY)) * 100);
            plain[o + 0x30] = (byte) Math.max(1, Math.min(years, 5));
            return k;
        }
        return -1;
    }
}
