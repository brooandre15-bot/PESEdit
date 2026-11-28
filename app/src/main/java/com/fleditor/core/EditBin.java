package com.fleditor.core;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * PES2013 EDIT.bin reader/writer (format reverse-engineered from decrypt.dll of 2013 FLEditor).
 *
 * File layout (plain = after decrypt):
 *   0x000..0x303  header (bytes 4..0x305 are XOR-encrypted with an LCG stream seeded by u16@0x306)
 *   0x304 u16     CRC16-CCITT(poly 0x1021, init 0, final NOT) of data
 *   0x306 u16     CRC16 of plain bytes [0..0x306); also the header stream seed
 *   0x308..       data, XOR-encrypted with LCG seeded by (u16@0x304 ^ u16@0x306)
 *   0x310 u32     CRC32 of data with this field zeroed
 * Data: player table, record size 0xE4, record 0 is the "DUMMY" player.
 */
public final class EditBin extends PesFile {
    public static final int REC = 0xE4;
    public static final int OFF_ID = 0x20, OFF_KANA = 0x24, OFF_NAME = 0x52, OFF_SHIRT = 0x80;
    public static final int LEN_KANA = 0x2E, LEN_NAME = 0x2E, LEN_SHIRT = 0x10;

    private int playerCount;

    public static EditBin open(byte[] file) { return new EditBin(load(file), !isPlain(file)); }

    private EditBin(byte[] plain, boolean encrypted) {
        super(plain, encrypted);
        this.playerCount = detectPlayerCount();
    }

    // ---------- players ----------
    private int detectPlayerCount() {
        int max = (plain.length - HDR) / REC, i = 0;
        while (i < max && validPlayer(i)) i++;
        return i;
    }

    private boolean validPlayer(int i) {
        int o = HDR + i * REC;
        if (o + REC > plain.length) return false;
        if (i == 0) return true;
        if (plain[o + OFF_NAME] == 0) return false;
        for (int k = 0; k < LEN_NAME; k++) { // name must be NUL-terminated valid text
            int c = plain[o + OFF_NAME + k] & 0xFF;
            if (c == 0) return true;
            if (c < 0x20 || c == 0x7F) return false;
        }
        return false;
    }

    public int playerCount() { return playerCount; }

    private int rec(int i) {
        if (i < 0 || i >= playerCount) throw new IndexOutOfBoundsException("pemain " + i);
        return HDR + i * REC;
    }

    private String str(int off, int len) {
        int n = 0;
        while (n < len && plain[off + n] != 0) n++;
        return new String(plain, off, n, StandardCharsets.UTF_8);
    }

    private void putStr(int off, int len, String s) {
        byte[] src = s.getBytes(StandardCharsets.UTF_8);
        int n = Math.min(src.length, len - 1);
        // do not cut in the middle of a UTF-8 sequence
        while (n > 0 && n < src.length && (src[n] & 0xC0) == 0x80) n--;
        java.util.Arrays.fill(plain, off, off + len, (byte) 0);
        System.arraycopy(src, 0, plain, off, n);
    }

    public int playerId(int i) { return ByteBuffer.wrap(plain, rec(i) + OFF_ID, 4).order(ByteOrder.LITTLE_ENDIAN).getInt(); }
    public String name(int i) { return str(rec(i) + OFF_NAME, LEN_NAME); }
    public String shirtName(int i) { return str(rec(i) + OFF_SHIRT, LEN_SHIRT); }
    public String kanaName(int i) { return str(rec(i) + OFF_KANA, LEN_KANA); }
    public void setName(int i, String s) { putStr(rec(i) + OFF_NAME, LEN_NAME, s); }
    public void setShirtName(int i, String s) { putStr(rec(i) + OFF_SHIRT, LEN_SHIRT, s); }
    public void setKanaName(int i, String s) { putStr(rec(i) + OFF_KANA, LEN_KANA, s); }

    /** Raw byte access inside a player record (0..REC-1), for fields not mapped yet. */
    public int rawByte(int i, int off) { return plain[rec(i) + off] & 0xFF; }
    public void setRawByte(int i, int off, int v) {
        if (off < 0 || off >= REC) throw new IndexOutOfBoundsException("offset " + off);
        plain[rec(i) + off] = (byte) v;
    }
    public byte[] rawRecord(int i) { return java.util.Arrays.copyOfRange(plain, rec(i), rec(i) + REC); }

    /** Ability block of a player (44 bytes, starts at record+0x98). */
    public int abilityBase(int i) { return rec(i) + 0x98; }
    public int ability(int i, int blockOff) { return Abilities.get(plain, abilityBase(i), blockOff); }
    public void setAbility(int i, int blockOff, int v) { Abilities.set(plain, abilityBase(i), blockOff, v); }
    /** player ID -> index (for MlBin name lookup) */
    public java.util.Map<Integer, Integer> idMap() {
        java.util.Map<Integer, Integer> m = new java.util.HashMap<>();
        for (int i = 1; i < playerCount; i++) m.put(playerId(i), i);
        return m;
    }

    public List<Integer> search(String q) {
        List<Integer> r = new ArrayList<>();
        String s = q.trim().toLowerCase();
        for (int i = 1; i < playerCount; i++)
            if (s.isEmpty() || name(i).toLowerCase().contains(s) || shirtName(i).toLowerCase().contains(s)) r.add(i);
        return r;
    }

    // ---------- clubs ----------
    public static final int CLUB_REC = 1460, CLUB_NAME = 0x20, CLUB_SLOT = 0x48, CLUB_NAME_SLOT = 6;
    private java.util.TreeMap<Integer, String> clubByCode;

    private String clubNameAt(int p) {
        int o = HDR + p + CLUB_NAME + CLUB_NAME_SLOT * CLUB_SLOT, n = 0;
        while (n < CLUB_SLOT && plain[o + n] != 0) n++;
        return new String(plain, o, n, StandardCharsets.UTF_8);
    }

    private boolean clubValid(int p) {
        if (p < 0 || HDR + p + CLUB_REC * 2 > plain.length) return false;
        int o = HDR + p + CLUB_NAME + CLUB_NAME_SLOT * CLUB_SLOT;
        int c = plain[o] & 0xFF;
        if (c < 0x20 || c >= 0x7F) return false;
        for (int k = 0; k < CLUB_SLOT; k++) { int b = plain[o + k] & 0xFF; if (b == 0) return true; if (b < 0x20) return false; }
        return false;
    }

    private boolean clubHeader(int p) {
        if (!clubValid(p)) return false;
        int o = HDR + p;
        for (int k = 0; k < 12; k++) if (plain[o + k] != 0) return false;
        for (int k = 12; k < 15; k++) { int b = plain[o + k] & 0xFF; if (!((b >= 'A' && b <= 'Z') || (b >= '0' && b <= '9'))) return false; }
        return plain[o + 15] == 0;
    }

    /** club code -> club name (English). Code = the id that Master League saves use for the club. */
    public java.util.TreeMap<Integer, String> clubsByCode() {
        if (clubByCode != null) return clubByCode;
        java.util.TreeMap<Integer, String> m = new java.util.TreeMap<>();
        int end = plain.length - HDR, first = -1;
        for (int p = 0x200000; p < end - CLUB_REC * 150 && first < 0; p++) {
            if (!clubHeader(p)) continue;
            int good = 0;
            for (int k = 0; k < 150; k++) if (clubHeader(p + k * CLUB_REC)) good++;
            if (good >= 110) first = p;
        }
        if (first >= 0) {
            while (clubValid(first - CLUB_REC)) first -= CLUB_REC;
            int bad = 0;
            for (int p = first; bad < 40 && HDR + p + CLUB_REC * 2 <= plain.length; p += CLUB_REC) {
                if (!clubValid(p)) { bad++; continue; }
                bad = 0;
                int code = u16(plain, HDR + p + CLUB_REC + 0x1C);
                if (code != 0) m.putIfAbsent(code, clubNameAt(p));
            }
        }
        clubByCode = m;
        return m;
    }
}
