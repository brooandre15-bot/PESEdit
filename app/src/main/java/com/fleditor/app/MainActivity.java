package com.fleditor.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.TextView;

import com.fleditor.core.EditBin;
import com.fleditor.core.MlBin;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Simple transfer tool: pick a player, pick a destination club, create a transfer/loan negotiation in an ML save. */
public class MainActivity extends Activity {
    private static final int REQ_EDIT = 1, REQ_ML = 2;

    private EditBin edit; private MlBin ml; private Uri mlUri; private byte[] mlOrig;
    private Map<Integer, Integer> idMap;                 // player ID -> EDIT index
    private TreeMap<Integer, String> clubNames;           // club code -> name
    private final List<Integer> shown = new ArrayList<>();
    private ArrayAdapter<String> adapter;
    private TextView status, subtitle, emptyView;
    private EditText search;
    private Button btnSave, btnMy, bEdit, bMl, bGp, bPick, bLang, btnTargets;
    private boolean en = false;           // English UI (default: follows phone language, switchable)
    private int myClubCode = -1;          // club code of the user's own club (remembered)
    private boolean showMy = false;       // list only my club's squad
    private boolean showTargets = false;  // list only the wish-list (players I want to buy)
    private final java.util.Set<Integer> targets = new java.util.HashSet<>();   // wish-list: player IDs (same ID in EDIT.bin and ML)

    // ---- look & feel (dark, football-green accent) ----
    private static final int BG = 0xFF0B0F14, CARD = 0xFF151B23, CARD_P = 0xFF1E2733;
    private static final int TEXT = 0xFFE6EDF3, SUB = 0xFF8B9BB0, HINT = 0xFF6B7684;
    private static final int BTN = 0xFF232D3B, BTN_P = 0xFF2E3B4E;
    private static final int OK = 0xFF1F7A4D, OK_P = 0xFF27965F, SAVE = 0xFF1FA463, SAVE_P = 0xFF27BF74, OFF = 0xFF2A2F36;
    private static final int[] PALETTE = {0xFF2E86DE, 0xFFE17055, 0xFF8E44AD, 0xFF16A085, 0xFFD35400, 0xFFC0392B, 0xFF2C3E50, 0xFF27AE60};

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        String lang = getSharedPreferences("pes", MODE_PRIVATE).getString("lang", null);
        if (lang != null) en = lang.equals("en");
        else { String dl = java.util.Locale.getDefault().getLanguage(); en = !(dl.equals("in") || dl.equals("id")); }
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);
        if (getActionBar() != null) getActionBar().hide();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(14), dp(14), dp(14), dp(10));
        root.setBackgroundColor(BG);

        // header: app name + language pill
        bLang = new Button(this);
        styleButton(bLang, BTN, BTN_P);
        bLang.setTextSize(12);
        bLang.setPadding(dp(16), dp(7), dp(16), dp(7));
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(this);
        title.setText(getTitle());
        title.setTextColor(TEXT);
        title.setTextSize(22);
        title.setTypeface(null, Typeface.BOLD);
        subtitle = new TextView(this);
        subtitle.setTextColor(SUB);
        subtitle.setTextSize(12);
        titles.addView(title);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        header.addView(bLang, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(header);

        // action buttons
        bEdit = new Button(this); bMl = new Button(this);
        btnSave = new Button(this); btnSave.setEnabled(false);
        bGp = new Button(this); bGp.setText("GP");
        btnMy = new Button(this); bPick = new Button(this);
        btnTargets = new Button(this);
        styleButton(bEdit, BTN, BTN_P); styleButton(bMl, BTN, BTN_P); styleButton(btnSave, SAVE, SAVE_P);
        styleButton(bGp, BTN, BTN_P); styleButton(btnMy, BTN, BTN_P); styleButton(bPick, BTN, BTN_P);
        styleButton(btnTargets, BTN, BTN_P);
        LinearLayout buttons = card();
        buttons.addView(buttonRow(bEdit, bMl, btnSave));
        buttons.addView(buttonRow(bGp, btnMy, bPick));
        buttons.addView(buttonRow(btnTargets));
        root.addView(buttons, topMargin(12));
        myClubCode = getSharedPreferences("pes", MODE_PRIVATE).getInt("myClubCode", -1);
        loadTargets();

        status = new TextView(this);
        status.setTextColor(SUB);
        status.setTextSize(13);
        status.setBackground(shape(CARD, 12));
        status.setPadding(dp(12), dp(10), dp(12), dp(10));
        root.addView(status, topMargin(10));

        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextColor(TEXT);
        search.setHintTextColor(HINT);
        search.setTextSize(15);
        search.setBackground(shape(CARD, 12));
        search.setPadding(dp(14), dp(12), dp(14), dp(12));
        root.addView(search, topMargin(10));

        ListView list = new ListView(this);
        adapter = new RowAdapter();
        list.setAdapter(adapter);
        list.setDivider(null);
        list.setDividerHeight(0);
        list.setCacheColorHint(0);
        list.setSelector(new ColorDrawable(0x00000000));
        emptyView = new TextView(this);
        emptyView.setTextColor(HINT);
        emptyView.setTextSize(15);
        emptyView.setGravity(Gravity.CENTER);
        FrameLayout listBox = new FrameLayout(this);
        listBox.addView(list, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        listBox.addView(emptyView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        list.setEmptyView(emptyView);
        LinearLayout.LayoutParams listLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1);
        listLp.topMargin = dp(10);
        root.addView(listBox, listLp);
        setContentView(root);

        bEdit.setOnClickListener(v -> pick(REQ_EDIT));
        bMl.setOnClickListener(v -> pick(REQ_ML));
        btnSave.setOnClickListener(v -> save());
        bGp.setOnClickListener(v -> editGp());
        btnMy.setOnClickListener(v -> toggleMyClub());
        btnTargets.setOnClickListener(v -> viewNego());
        bPick.setOnClickListener(v -> chooseMyClub());
        bLang.setOnClickListener(v -> {
            en = !en;
            getSharedPreferences("pes", MODE_PRIVATE).edit().putString("lang", en ? "en" : "id").apply();
            applyLanguage();
        });
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            public void onTextChanged(CharSequence a, int b, int c, int d) {}
            public void afterTextChanged(Editable e) { refresh(); }
        });
        list.setOnItemClickListener((p, v, pos, id) -> chooseClub(shown.get(pos)));
        
        applyLanguage();
    }

    // ---------- UI helpers ----------
    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private GradientDrawable oval(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(color);
        return g;
    }

    /** Rounded background that darkens when pressed and greys out when disabled. */
    private StateListDrawable pressable(int normal, int pressed, int radiusDp) {
        StateListDrawable sl = new StateListDrawable();
        sl.addState(new int[]{-android.R.attr.state_enabled}, shape(OFF, radiusDp));
        sl.addState(new int[]{android.R.attr.state_pressed}, shape(pressed, radiusDp));
        sl.addState(new int[]{}, shape(normal, radiusDp));
        return sl;
    }

    private void styleButton(Button b, int normal, int pressed) {
        b.setBackground(pressable(normal, pressed, 12));
        b.setTextColor(new ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}}, new int[]{HINT, 0xFFFFFFFF}));
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setMinHeight(0); b.setMinimumHeight(0); b.setMinWidth(0); b.setMinimumWidth(0);
        b.setPadding(dp(8), dp(13), dp(8), dp(13));
        b.setStateListAnimator(null);
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(shape(CARD, 16));
        c.setPadding(dp(6), dp(6), dp(6), dp(6));
        return c;
    }

    private LinearLayout buttonRow(Button... bs) {
        LinearLayout r = new LinearLayout(this);
        for (Button b : bs) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            lp.setMargins(dp(4), dp(4), dp(4), dp(4));
            r.addView(b, lp);
        }
        return r;
    }

    private LinearLayout.LayoutParams topMargin(int dpValue) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(dpValue);
        return lp;
    }

    /** Green when EDIT.bin / ML are loaded, so it is clear what has been opened. */
    private void updateFileButtons() {
        styleButton(bEdit, edit != null ? OK : BTN, edit != null ? OK_P : BTN_P);
        styleButton(bMl, ml != null ? OK : BTN, ml != null ? OK_P : BTN_P);
    }

    /** "My Club Squad" button: text + highlighted while the squad filter is on. */
    private void updateMyBtn() {
        btnMy.setText(showMy ? tr("Semua Pemain", "All Players") : tr("Skuad Klub Saya", "My Club Squad"));
        styleButton(btnMy, showMy ? OK : BTN, showMy ? OK_P : BTN_P);
    }

    private void updateEmptyText() {
        if (edit == null || ml == null)
            emptyView.setText(tr("Buka EDIT.bin dan file ML\nuntuk memulai", "Open EDIT.bin and the ML file\nto get started"));
        else if (showTargets && targets.isEmpty())
            emptyView.setText(tr("Belum ada pemain incaran.\nTahan lama pemain di daftar untuk menandai ★",
                    "No target players yet.\nLong-press a player in the list to mark ★"));
        else
            emptyView.setText(tr("Tidak ada pemain yang cocok", "No matching players"));
    }

    /** One player per card: club badge, name, club, chevron. Items are "NAME  —  CLUB" strings. */
    private class RowAdapter extends ArrayAdapter<String> {
        RowAdapter() { super(MainActivity.this, 0, new ArrayList<String>()); }

        @Override public View getView(int pos, View convert, ViewGroup parent) {
            LinearLayout outer;
            if (convert == null) {
                outer = new LinearLayout(MainActivity.this);
                outer.setPadding(0, 0, 0, dp(8));
                LinearLayout card = new LinearLayout(MainActivity.this);
                card.setGravity(Gravity.CENTER_VERTICAL);
                card.setBackground(pressable(CARD, CARD_P, 14));
                card.setPadding(dp(12), dp(10), dp(14), dp(10));
                TextView badge = new TextView(MainActivity.this);
                badge.setGravity(Gravity.CENTER);
                badge.setTextColor(0xFFFFFFFF);
                badge.setTextSize(15);
                badge.setTypeface(null, Typeface.BOLD);
                card.addView(badge, new LinearLayout.LayoutParams(dp(40), dp(40)));
                LinearLayout texts = new LinearLayout(MainActivity.this);
                texts.setOrientation(LinearLayout.VERTICAL);
                TextView name = new TextView(MainActivity.this);
                name.setTextColor(TEXT);
                name.setTextSize(16);
                name.setTypeface(null, Typeface.BOLD);
                name.setSingleLine(true);
                TextView club = new TextView(MainActivity.this);
                club.setTextColor(SUB);
                club.setTextSize(13);
                club.setSingleLine(true);
                texts.addView(name);
                texts.addView(club);
                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                tlp.leftMargin = dp(12);
                card.addView(texts, tlp);
                TextView chevron = new TextView(MainActivity.this);
                chevron.setText("›");
                chevron.setTextColor(HINT);
                chevron.setTextSize(22);
                card.addView(chevron);
                outer.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                outer.setTag(new TextView[]{badge, name, club, chevron});
            } else {
                outer = (LinearLayout) convert;
            }
            TextView[] tv = (TextView[]) outer.getTag();
            String item = getItem(pos);
            int cut = item.indexOf("  —  ");
            String n = cut < 0 ? item : item.substring(0, cut);
            String c = cut < 0 ? "" : item.substring(cut + 5);
            tv[1].setText(n);
            tv[2].setText(c);
            tv[0].setText(c.isEmpty() ? "?" : c.substring(0, 1).toUpperCase());
            tv[0].setBackground(oval(PALETTE[(c.hashCode() & 0x7fffffff) % PALETTE.length]));
            boolean star = ml != null && pos < shown.size() && targets.contains(ml.playerId(shown.get(pos)));
            tv[3].setText(star ? "★" : "›");
            tv[3].setTextColor(star ? 0xFFF1C40F : HINT);
            return outer;
        }
    }

    private String tr(String id, String english) { return en ? english : id; }

    /** Error messages from the core library are Indonesian; translate the known ones. */
    private String errText(Exception e) {
        String m = String.valueOf(e.getMessage());
        if (!en) return m;
        if (m.startsWith("Tabel pemain tidak ditemukan")) return "Player table not found (not a Master League save?)";
        if (m.startsWith("Tabel negosiasi")) return "Negotiation table not found in this file";
        if (m.startsWith("CRC tidak cocok")) return "CRC mismatch - not a valid PES2013 EDIT.bin / ML file";
        if (m.startsWith("File terlalu kecil")) return "File too small, not a PES2013 file";
        return m;
    }

    // ---------- wish-list ("incaran") ----------
    private void loadTargets() {
        targets.clear();
        String raw = getSharedPreferences("pes", MODE_PRIVATE).getString("targets", "");
        if (raw == null || raw.isEmpty()) return;
        for (String t : raw.split(",")) {
            try { targets.add(Integer.parseInt(t.trim())); } catch (NumberFormatException ignored) { }
        }
    }

    private void saveTargets() {
        StringBuilder sb = new StringBuilder();
        for (int id : targets) { if (sb.length() > 0) sb.append(','); sb.append(id); }
        getSharedPreferences("pes", MODE_PRIVATE).edit().putString("targets", sb.toString()).apply();
    }

    private void updateTargetsBtn() {
        btnTargets.setText(tr("Lihat Nego", "View Nego"));
        styleButton(btnTargets, BTN, BTN_P);
    }

    /** Long-press on a player: add / remove from the wish-list. */
    private void toggleTarget(int mi) {
        int id = ml.playerId(mi);
        boolean added = targets.add(id);
        if (!added) targets.remove(id);
        saveTargets();
        updateTargetsBtn();
        if (showTargets) refresh(); else adapter.notifyDataSetChanged();
        status.setText((added ? "★ " + tr("Ditambahkan ke incaran: ", "Added to targets: ") : tr("Dihapus dari incaran: ", "Removed from targets: "))
                + playerName(mi) + " (" + targets.size() + ")");
    }

    private void toggleTargets() {
        if (edit == null || ml == null) { status.setText(tr("Buka EDIT.bin dan file ML dulu.", "Open EDIT.bin and the ML file first.")); return; }
        showTargets = !showTargets;
        if (showTargets) { showMy = false; updateMyBtn(); }
        updateTargetsBtn();
        refresh();
        if (showTargets)
            status.setText("★ " + tr("Pemain incaran: ", "Target players: ") + shown.size()
                    + tr(". Ketuk untuk beli / transfer, tahan lama untuk hapus.", ". Tap to buy / transfer, long-press to remove."));
        else
            status.setText(ml.playerCount() + tr(" pemain, slot negosiasi kosong: ", " players, free negotiation slots: ") + ml.freeNegotiationSlots());
    }

    private String squadMsg() {
        String cn = clubNames.get(myClubCode);
        return tr("Skuad ", "Squad ") + (cn == null ? tr("klub kode ", "club code ") + myClubCode : cn) + ": " + shown.size()
                + tr(" pemain. Ketuk untuk jual / pinjamkan, tahan lama untuk tandai ★ incaran.", " players. Tap to sell / loan out, long-press to mark a ★ target.");
    }

    private void applyLanguage() {
        bEdit.setText(tr("1. Buka EDIT.bin", "1. Open EDIT.bin"));
        bMl.setText(tr("2. Buka ML", "2. Open ML"));
        btnSave.setText(tr("3. Simpan", "3. Save"));
        bPick.setText(tr("Ganti Klub Saya", "Change My Club"));
        bLang.setText(en ? "EN" : "ID");
        subtitle.setText(tr("Editor transfer & GP", "Transfer & GP editor"));
        updateMyBtn();
        updateTargetsBtn();
        updateFileButtons();
        updateEmptyText();
        search.setHint(tr("Cari nama pemain...", "Search player name..."));
        if (edit == null && ml == null)
            status.setText(tr("Buka EDIT.bin (untuk nama), lalu file ML. Setelah itu cari pemain dan ketuk untuk transfer.",
                    "Open EDIT.bin (for names), then the ML file. Then search for a player and tap to transfer."));
        else if (showMy && myClubValid()) { refresh(); status.setText(squadMsg()); }
        else afterLoad();
    }

    private void pick(int req) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(i, req);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try { getContentResolver().takePersistableUriPermission(uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION); }
        catch (Exception ignored) {}
        load(uri, req == REQ_ML);
    }

    private void load(final Uri uri, final boolean isMl) {
        status.setText(tr("Membaca & mendekripsi...", "Reading & decrypting..."));
        new Thread(() -> {
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                ByteArrayOutputStream bo = new ByteArrayOutputStream(8 << 20);
                byte[] buf = new byte[65536]; int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                final byte[] raw = bo.toByteArray();
                if (isMl) {
                    final MlBin m = MlBin.open(raw);
                    if (!m.hasNegotiationTable()) throw new IllegalArgumentException("Tabel negosiasi tidak ditemukan di file ini");
                    runOnUiThread(() -> { ml = m; mlUri = uri; mlOrig = raw; btnSave.setEnabled(true); afterLoad(); });
                } else {
                    final EditBin b = EditBin.open(raw);
                    final Map<Integer, Integer> map = b.idMap();
                    final TreeMap<Integer, String> clubs = b.clubsByCode();
                    runOnUiThread(() -> { edit = b; idMap = map; clubNames = clubs; afterLoad(); });
                }
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(tr("Gagal: ", "Failed: ") + errText(e)));
            }
        }).start();
    }

    /** True if my club (saved by club code) exists in the currently loaded EDIT.bin and ML file. */
    private boolean myClubValid() {
        if (edit == null || ml == null || myClubCode < 0) return false;
        for (Map.Entry<Integer, Integer> c : ml.clubs().entrySet())
            if (c.getValue() == myClubCode) return true;
        return false;
    }

    private void afterLoad() {
        updateFileButtons();
        if (showMy && !myClubValid()) {            // other patch / save: the remembered club is not in these files
            showMy = false;
            updateMyBtn();
        }
        if (edit == null) status.setText(tr("Sekarang buka EDIT.bin (untuk nama pemain & klub).", "Now open EDIT.bin (for player & club names)."));
        else if (ml == null) status.setText(tr("Sekarang buka file ML.", "Now open the ML file."));
        else status.setText(ml.playerCount() + tr(" pemain, slot negosiasi kosong: ", " players, free negotiation slots: ") + ml.freeNegotiationSlots());
        refresh();
    }

    private String playerName(int mi) {
        Integer ei = idMap.get(ml.playerId(mi));
        return ei == null ? "ID " + ml.playerId(mi) : edit.name(ei);
    }

    private String clubName(int number, int code) {
        if (number == MlBin.FREE_AGENTS) return tr("tanpa klub", "free agent");
        String n = clubNames.get(code);
        return n == null ? tr("klub #", "club #") + number : n;
    }

    private void refresh() {
        shown.clear(); adapter.clear();
        if (edit == null || ml == null) { adapter.notifyDataSetChanged(); updateEmptyText(); return; }
        String q = search.getText().toString().trim().toLowerCase();
        for (int i = 0; i < ml.playerCount() && shown.size() < 300; i++) {
            if (showMy && (ml.clubNumber(i) == MlBin.FREE_AGENTS || ml.clubCode(i) != myClubCode)) continue;
            if (showTargets && !targets.contains(ml.playerId(i))) continue;
            String n = playerName(i);
            if (q.isEmpty() || n.toLowerCase().contains(q)) {
                shown.add(i);
                adapter.add(n + "  —  " + clubName(ml.clubNumber(i), ml.clubCode(i)));
            }
        }
        adapter.notifyDataSetChanged();
        updateEmptyText();
    }

    /** Show only my club's squad (handy for selling players); first use asks which club is mine. */
    private void toggleMyClub() {
        if (edit == null || ml == null) { status.setText(tr("Buka EDIT.bin dan file ML dulu.", "Open EDIT.bin and the ML file first.")); return; }
        if (!myClubValid()) { chooseMyClub(); return; }
        showMy = !showMy;
        if (showMy) { showTargets = false; updateTargetsBtn(); }
        updateMyBtn();
        refresh();
        if (showMy) status.setText(squadMsg());
        else status.setText(ml.playerCount() + tr(" pemain, slot negosiasi kosong: ", " players, free negotiation slots: ") + ml.freeNegotiationSlots());
    }

    private void chooseMyClub() {
        if (edit == null || ml == null) { status.setText(tr("Buka EDIT.bin dan file ML dulu.", "Open EDIT.bin and the ML file first.")); return; }
        pickClub(tr("Pilih klub kamu", "Choose your club"), (number, code, name) -> {
            myClubCode = code;
            getSharedPreferences("pes", MODE_PRIVATE).edit().putInt("myClubCode", code).apply();
            showMy = true;
            showTargets = false;
            updateTargetsBtn();
            updateMyBtn();
            refresh();
            status.setText(squadMsg());
        });
    }

    private interface ClubPick { void picked(int number, int code, String name); }

    /** Searchable club list; calls back with the chosen club. */
    private void pickClub(String title, final ClubPick cb) {
        final List<Integer> nums = new ArrayList<>();
        final List<Integer> codes = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        for (Map.Entry<Integer, Integer> c : ml.clubs().entrySet()) {
            String n = clubNames.get(c.getValue());
            if (n == null) n = tr("Klub #", "Club #") + c.getKey() + " [" + c.getValue() + "]";   // no name in EDIT.bin
            nums.add(c.getKey()); codes.add(c.getValue()); labels.add(n + " (" + ml.clubSize(c.getKey()) + ")");
        }
        final List<Integer> order = new ArrayList<>();     // alphabetical order of the clubs
        for (int k = 0; k < labels.size(); k++) order.add(k);
        java.util.Collections.sort(order, (x, y) -> labels.get(x).compareToIgnoreCase(labels.get(y)));
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(30, 10, 30, 0);
        final EditText q = new EditText(this); q.setHint(tr("Cari klub...", "Search club...")); q.setSingleLine(true);
        box.addView(q);
        final ListView lv = new ListView(this);
        final List<Integer> idx = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 700));
        final Runnable fill = () -> {
            String s = q.getText().toString().trim().toLowerCase();
            idx.clear(); ad.clear();
            for (int k : order)
                if (s.isEmpty() || labels.get(k).toLowerCase().contains(s)) { idx.add(k); ad.add(labels.get(k)); }
            ad.notifyDataSetChanged();
        };
        fill.run();
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            public void onTextChanged(CharSequence a, int b, int c, int d) {}
            public void afterTextChanged(Editable e) { fill.run(); }
        });
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(title + " (" + labels.size() + ")").setView(box).setNegativeButton(tr("Batal", "Cancel"), null).create();
        lv.setOnItemClickListener((p, v, pos, id) -> {
            dlg.dismiss();
            int k = idx.get(pos);
            cb.picked(nums.get(k), codes.get(k), clubNames.get(codes.get(k)));
        });
        dlg.show();
    }

    /** Step 2: choose destination club (searchable list). */
    private void chooseClub(final int mi) {
        final List<Integer> nums = new ArrayList<>();      // club numbers
        final List<String> labels = new ArrayList<>();
        for (Map.Entry<Integer, Integer> c : ml.clubs().entrySet()) {
            String n = clubNames.get(c.getValue());
            if (n == null) n = tr("Klub #", "Club #") + c.getKey() + " [" + c.getValue() + "]";   // no name in EDIT.bin
            nums.add(c.getKey()); labels.add(n + " (" + ml.clubSize(c.getKey()) + ")");
        }
        final List<Integer> order = new ArrayList<>();     // alphabetical order of the clubs
        for (int k = 0; k < labels.size(); k++) order.add(k);
        java.util.Collections.sort(order, (x, y) -> labels.get(x).compareToIgnoreCase(labels.get(y)));
        if (myClubValid()) {            // my club first: handy when buying a target player
            int myNum = -1;
            for (Map.Entry<Integer, Integer> c : ml.clubs().entrySet()) if (c.getValue() == myClubCode) myNum = c.getKey();
            for (int k = 0; k < nums.size(); k++)
                if (nums.get(k) == myNum) {
                    order.remove(Integer.valueOf(k));
                    order.add(0, k);
                    labels.set(k, tr("[Klub saya] ", "[My club] ") + labels.get(k));
                    break;
                }
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(30, 10, 30, 0);
        final EditText q = new EditText(this); q.setHint(tr("Cari klub tujuan...", "Search destination club...")); q.setSingleLine(true);
        box.addView(q);
        final ListView lv = new ListView(this);
        final List<Integer> idx = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 700));
        final Runnable fill = () -> {
            String s = q.getText().toString().trim().toLowerCase();
            idx.clear(); ad.clear();
            for (int k : order)
                if (s.isEmpty() || labels.get(k).toLowerCase().contains(s)) { idx.add(k); ad.add(labels.get(k)); }
            ad.notifyDataSetChanged();
        };
        fill.run();
        q.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            public void onTextChanged(CharSequence a, int b, int c, int d) {}
            public void afterTextChanged(Editable e) { fill.run(); }
        });
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(playerName(mi) + tr(" pindah ke...", " moves to...") + " (" + labels.size() + ")").setView(box).setNegativeButton(tr("Batal", "Cancel"), null).create();
        lv.setOnItemClickListener((p, v, pos, id) -> {
            dlg.dismiss();
            int k = idx.get(pos);
            terms(mi, nums.get(k), labels.get(k));
        });
        dlg.show();
    }

    /** Step 3: transfer/loan, fee, salary, years. */
    private void terms(final int mi, final int destClub, String destName) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 0);
        final RadioGroup rg = new RadioGroup(this);
        RadioButton rt = new RadioButton(this); rt.setText("Transfer"); rt.setId(1001);
        RadioButton rl = new RadioButton(this); rl.setText(tr("Pinjam", "Loan")); rl.setId(1002);
        rg.addView(rt); rg.addView(rl); rg.check(1001);
        box.addView(rg);
        final EditText fee = num(box, tr("Biaya transfer (£, maks 9.999.999.999)", "Transfer fee (£, max 9,999,999,999)"), "0");
        final EditText sal = num(box, tr("Gaji (£, maks 9.999.999.999)", "Salary (£, max 9,999,999,999)"), "0");
        final EditText yrs = num(box, tr("Lama kontrak (1-5 tahun)", "Contract length (1-5 years)"), "5");
        new AlertDialog.Builder(this).setTitle(playerName(mi) + " → " + destName).setView(box)
                .setNegativeButton(tr("Batal", "Cancel"), null)
                .setPositiveButton(tr("Buat", "Create"), (d, w) -> {
                    long f = parse(fee), sl = parse(sal);
                    boolean capped = f > MlBin.MAX_MONEY || sl > MlBin.MAX_MONEY;
                    int cleared = ml.clearNegotiations(mi);   // one negotiation per player: duplicates can crash the game
                    int slot = ml.addNegotiation(mi, destClub, rg.getCheckedRadioButtonId() == 1002,
                            f, sl, (int) parse(yrs));
                    status.setText(slot < 0 ? tr("Slot negosiasi penuh", "Negotiation slots full")
                            : tr("Negosiasi dibuat (status: Saya Setujui). Tekan Simpan, lalu setujui di game. Slot kosong: ",
                                 "Negotiation created (status: I Will Approve). Press Save, then approve it in the game. Free slots: ")
                            + ml.freeNegotiationSlots()
                            + (cleared > 0 ? tr(" (negosiasi lama pemain ini diganti)", " (old negotiation of this player replaced)") : "")
                            + (capped && slot >= 0 ? tr(" (nominal dibatasi ke 9.999.999.999)", " (amount capped to 9,999,999,999)") : ""));
                }).show();
    }

    /** Lists the negotiations stored in the ML save; tap one to delete it. */
    private void viewNego() {
        if (ml == null) { status.setText(tr("Buka file ML dulu.", "Open the ML file first.")); return; }
        final List<MlBin.Nego> all = ml.negotiations();
        final List<String> rows = new ArrayList<>();
        Map<Integer, Integer> cl = ml.clubs();
        for (MlBin.Nego n : all) {
            String pn = n.player < ml.playerCount() ? playerName(n.player) : "#" + n.player;
            Integer code = cl.get(n.destClub);
            String cn = code == null ? "#" + n.destClub : (clubNames.get(code) == null ? "#" + n.destClub : clubNames.get(code));
            rows.add(pn + " → " + cn + "\n" + (n.loan ? tr("Pinjam", "Loan") : "Transfer")
                    + " | £" + String.format(java.util.Locale.US, "%,d", n.fee)
                    + " | " + tr("Gaji", "Salary") + " £" + String.format(java.util.Locale.US, "%,d", n.salary)
                    + " | " + n.years + tr(" th", " yr"));
        }
        if (all.isEmpty()) { status.setText(tr("Tidak ada negosiasi.", "No negotiations.")); return; }
        ListView lv = new ListView(this);
        lv.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows));
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(tr("Negosiasi", "Negotiations") + " (" + all.size() + ")" + " — " + tr("ketuk untuk hapus", "tap to delete"))
                .setView(lv).setNegativeButton(tr("Tutup", "Close"), null).create();
        lv.setOnItemClickListener((p, v, pos, id) -> {
            dlg.dismiss();
            final MlBin.Nego n = all.get(pos);
            new AlertDialog.Builder(this).setMessage(rows.get(pos))
                    .setNegativeButton(tr("Hapus", "Delete"), (d, w) -> {
                        ml.clearSlot(n.slot);
                        status.setText(tr("Negosiasi dihapus. Tekan Simpan.", "Negotiation deleted. Press Save.")
                                + " " + tr("Slot kosong: ", "Free slots: ") + ml.freeNegotiationSlots());
                    })
                    .setPositiveButton(tr("Ubah", "Edit"), (d, w) -> editNego(n))
                    .setNeutralButton(tr("Batal", "Cancel"), null).show();
        });
        dlg.show();
    }

    /** Edit terms of an existing negotiation. */
    private void editNego(final MlBin.Nego n) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 0);
        final RadioGroup rg = new RadioGroup(this);
        RadioButton rt = new RadioButton(this); rt.setText("Transfer"); rt.setId(1001);
        RadioButton rl = new RadioButton(this); rl.setText(tr("Pinjam", "Loan")); rl.setId(1002);
        rg.addView(rt); rg.addView(rl); rg.check(n.loan ? 1002 : 1001);
        box.addView(rg);
        final EditText fee = num(box, tr("Biaya transfer (£, maks 9.999.999.999)", "Transfer fee (£, max 9,999,999,999)"), String.valueOf(n.fee));
        final EditText sal = num(box, tr("Gaji (£, maks 9.999.999.999)", "Salary (£, max 9,999,999,999)"), String.valueOf(n.salary));
        final EditText yrs = num(box, tr("Lama kontrak (1-5 tahun)", "Contract length (1-5 years)"), String.valueOf(Math.max(1, n.years)));
        final android.widget.CheckBox ap = new android.widget.CheckBox(this);
        ap.setText(tr("Status: Saya Setujui (I Will Approve)", "Status: I Will Approve")); ap.setChecked(true);
        box.addView(ap);
        new AlertDialog.Builder(this).setTitle(rows(n)).setView(box)
                .setNegativeButton(tr("Batal", "Cancel"), null)
                .setPositiveButton(tr("Simpan perubahan", "Apply"), (d, w) -> {
                    ml.updateNegotiation(n.slot, rg.getCheckedRadioButtonId() == 1002, parse(fee), parse(sal), (int) parse(yrs), ap.isChecked());
                    status.setText(tr("Negosiasi diubah. Tekan Simpan.", "Negotiation updated. Press Save."));
                }).show();
    }

    private String rows(MlBin.Nego n) { return n.player < ml.playerCount() ? playerName(n.player) : "#" + n.player; }

    /** Edit GP (Master League points) of the loaded ML save. */
    private void editGp() {
        if (ml == null) { status.setText(tr("Buka file ML dulu.", "Open the ML file first.")); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 0);
        final EditText gp = num(box, "GP (0 - 99999999)", String.valueOf(ml.gp()));
        new AlertDialog.Builder(this).setTitle(tr("Ubah GP", "Edit GP")).setView(box)
                .setNegativeButton(tr("Batal", "Cancel"), null)
                .setPositiveButton("Set", (d, w) -> {
                    ml.setGp(Math.min(parse(gp), 99999999L));
                    status.setText(tr("GP diubah menjadi ", "GP set to ") + ml.gp() + tr(". Tekan Simpan.", ". Press Save."));
                }).show();
    }

    private EditText num(LinearLayout parent, String label, String def) {
        TextView t = new TextView(this); t.setText(label); parent.addView(t);
        EditText e = new EditText(this); e.setInputType(InputType.TYPE_CLASS_NUMBER); e.setText(def); e.setSingleLine(true);
        parent.addView(e);
        return e;
    }

    private static long parse(EditText e) {
        try { return Long.parseLong(e.getText().toString().trim()); } catch (Exception x) { return 0; }
    }

    private void save() {
        if (ml == null || mlUri == null) return;
        final byte[] out = ml.save();
        new Thread(() -> {
            try {
                File dir = getExternalFilesDir(null);
                if (dir != null && mlOrig != null)
                    try (FileOutputStream fo = new FileOutputStream(new File(dir, "ML.bin.bak"))) { fo.write(mlOrig); }
                try (OutputStream os = getContentResolver().openOutputStream(mlUri, "wt")) { os.write(out); }
                runOnUiThread(() -> status.setText(tr("Tersimpan. Cadangan asli: ML.bin.bak (folder data app)", "Saved. Original backup: ML.bin.bak (app data folder)")));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText(tr("Gagal simpan: ", "Save failed: ") + errText(e)));
            }
        }).start();
    }
}
