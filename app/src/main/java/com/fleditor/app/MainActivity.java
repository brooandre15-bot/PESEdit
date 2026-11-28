package com.fleditor.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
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
    private TextView status;
    private EditText search;
    private Button btnSave, btnMy;
    private int myClubCode = -1;          // club code of the user's own club (remembered)
    private boolean showMy = false;       // list only my club's squad

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(24, 24, 24, 24);
        root.setBackgroundColor(0xFF000000);

        LinearLayout bar = new LinearLayout(this);
        Button bEdit = new Button(this); bEdit.setText("1. Buka EDIT.bin");
        Button bMl = new Button(this); bMl.setText("2. Buka ML");
        btnSave = new Button(this); btnSave.setText("3. Simpan");
        btnSave.setEnabled(false);
        Button bGp = new Button(this); bGp.setText("GP");
        for (Button b : new Button[]{bEdit, bMl, bGp, btnSave})
            bar.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(bar);

        LinearLayout bar2 = new LinearLayout(this);
        btnMy = new Button(this); btnMy.setText("Skuad Klub Saya");
        Button bPick = new Button(this); bPick.setText("Ganti Klub Saya");
        for (Button b : new Button[]{btnMy, bPick})
            bar2.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        root.addView(bar2);
        myClubCode = getSharedPreferences("pes", MODE_PRIVATE).getInt("myClubCode", -1);

        status = new TextView(this);
        status.setText("Buka EDIT.bin (untuk nama), lalu file ML. Setelah itu cari pemain dan ketuk untuk transfer.");
        status.setTextColor(0xFFCCCCCC);
        root.addView(status);

        search = new EditText(this);
        search.setHint("Cari nama pemain...");
        search.setSingleLine(true);
        search.setTextColor(0xFFFFFFFF);
        search.setHintTextColor(0x99FFFFFF);
        root.addView(search);

        ListView list = new ListView(this);
        adapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        list.setAdapter(adapter);
        list.setCacheColorHint(0);
        list.setDivider(new ColorDrawable(0x33FFFFFF));
        list.setDividerHeight(1);
        root.addView(list, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);

        bEdit.setOnClickListener(v -> pick(REQ_EDIT));
        bMl.setOnClickListener(v -> pick(REQ_ML));
        btnSave.setOnClickListener(v -> save());
        bGp.setOnClickListener(v -> editGp());
        btnMy.setOnClickListener(v -> toggleMyClub());
        bPick.setOnClickListener(v -> chooseMyClub());
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) {}
            public void onTextChanged(CharSequence a, int b, int c, int d) {}
            public void afterTextChanged(Editable e) { refresh(); }
        });
        list.setOnItemClickListener((p, v, pos, id) -> chooseClub(shown.get(pos)));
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
        status.setText("Membaca & mendekripsi...");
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
                runOnUiThread(() -> status.setText("Gagal: " + e.getMessage()));
            }
        }).start();
    }

    private void afterLoad() {
        if (edit == null) status.setText("Sekarang buka EDIT.bin (untuk nama pemain & klub).");
        else if (ml == null) status.setText("Sekarang buka file ML.");
        else status.setText(ml.playerCount() + " pemain, slot negosiasi kosong: " + ml.freeNegotiationSlots());
        refresh();
    }

    private String playerName(int mi) {
        Integer ei = idMap.get(ml.playerId(mi));
        return ei == null ? "ID " + ml.playerId(mi) : edit.name(ei);
    }

    private String clubName(int number, int code) {
        if (number == MlBin.FREE_AGENTS) return "tanpa klub";
        String n = clubNames.get(code);
        return n == null ? "klub #" + number : n;
    }

    private void refresh() {
        shown.clear(); adapter.clear();
        if (edit == null || ml == null) { adapter.notifyDataSetChanged(); return; }
        String q = search.getText().toString().trim().toLowerCase();
        for (int i = 0; i < ml.playerCount() && shown.size() < 300; i++) {
            if (showMy && (ml.clubNumber(i) == MlBin.FREE_AGENTS || ml.clubCode(i) != myClubCode)) continue;
            String n = playerName(i);
            if (q.isEmpty() || n.toLowerCase().contains(q)) {
                shown.add(i);
                adapter.add(n + "  —  " + clubName(ml.clubNumber(i), ml.clubCode(i)));
            }
        }
        adapter.notifyDataSetChanged();
    }

    /** Show only my club's squad (handy for selling players); first use asks which club is mine. */
    private void toggleMyClub() {
        if (edit == null || ml == null) { status.setText("Buka EDIT.bin dan file ML dulu."); return; }
        if (myClubCode < 0) { chooseMyClub(); return; }
        showMy = !showMy;
        btnMy.setText(showMy ? "Semua Pemain" : "Skuad Klub Saya");
        refresh();
        if (showMy) status.setText("Skuad " + clubNames.get(myClubCode) + ": " + shown.size() + " pemain. Ketuk pemain untuk jual / pinjamkan.");
        else status.setText(ml.playerCount() + " pemain, slot negosiasi kosong: " + ml.freeNegotiationSlots());
    }

    private void chooseMyClub() {
        if (edit == null || ml == null) { status.setText("Buka EDIT.bin dan file ML dulu."); return; }
        pickClub("Pilih klub kamu", (number, code, name) -> {
            myClubCode = code;
            getSharedPreferences("pes", MODE_PRIVATE).edit().putInt("myClubCode", code).apply();
            showMy = true;
            btnMy.setText("Semua Pemain");
            refresh();
            status.setText("Skuad " + name + ": " + shown.size() + " pemain. Ketuk pemain untuk jual / pinjamkan.");
        });
    }

    private interface ClubPick { void picked(int number, int code, String name); }

    /** Searchable club list; calls back with the chosen club. */
    private void pickClub(String title, final ClubPick cb) {
        final List<Integer> nums = new ArrayList<>();
        final List<Integer> codes = new ArrayList<>();
        final List<String> labels = new ArrayList<>();
        for (Map.Entry<Integer, Integer> c : ml.clubs().entrySet()) {
            if (c.getValue() < 1000) continue;             // national teams
            String n = clubNames.get(c.getValue());
            if (n == null) continue;
            nums.add(c.getKey()); codes.add(c.getValue()); labels.add(n + " (" + ml.clubSize(c.getKey()) + ")");
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(30, 10, 30, 0);
        final EditText q = new EditText(this); q.setHint("Cari klub..."); q.setSingleLine(true);
        box.addView(q);
        final ListView lv = new ListView(this);
        final List<Integer> idx = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 700));
        final Runnable fill = () -> {
            String s = q.getText().toString().trim().toLowerCase();
            idx.clear(); ad.clear();
            for (int k = 0; k < labels.size(); k++)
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
                .setTitle(title).setView(box).setNegativeButton("Batal", null).create();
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
            if (c.getValue() < 1000) continue;             // national teams
            String n = clubNames.get(c.getValue());
            if (n == null) continue;
            nums.add(c.getKey()); labels.add(n + " (" + ml.clubSize(c.getKey()) + ")");
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(30, 10, 30, 0);
        final EditText q = new EditText(this); q.setHint("Cari klub tujuan..."); q.setSingleLine(true);
        box.addView(q);
        final ListView lv = new ListView(this);
        final List<Integer> idx = new ArrayList<>();
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        lv.setAdapter(ad);
        box.addView(lv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 700));
        final Runnable fill = () -> {
            String s = q.getText().toString().trim().toLowerCase();
            idx.clear(); ad.clear();
            for (int k = 0; k < labels.size(); k++)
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
                .setTitle(playerName(mi) + " pindah ke...").setView(box).setNegativeButton("Batal", null).create();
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
        RadioButton rl = new RadioButton(this); rl.setText("Pinjam"); rl.setId(1002);
        rg.addView(rt); rg.addView(rl); rg.check(1001);
        box.addView(rg);
        final EditText fee = num(box, "Biaya transfer (£)", "0");
        final EditText sal = num(box, "Gaji (£)", "0");
        final EditText yrs = num(box, "Lama kontrak (1-5 tahun)", "5");
        new AlertDialog.Builder(this).setTitle(playerName(mi) + " → " + destName).setView(box)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Buat", (d, w) -> {
                    int slot = ml.addNegotiation(mi, destClub, rg.getCheckedRadioButtonId() == 1002,
                            parse(fee), parse(sal), (int) parse(yrs));
                    status.setText(slot < 0 ? "Slot negosiasi penuh"
                            : "Negosiasi dibuat (status: Saya Setujui). Tekan Simpan, lalu setujui di game. Slot kosong: "
                            + ml.freeNegotiationSlots());
                }).show();
    }

    /** Edit GP (Master League points) of the loaded ML save. */
    private void editGp() {
        if (ml == null) { status.setText("Buka file ML dulu."); return; }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 20, 40, 0);
        final EditText gp = num(box, "GP (0 - 99999999)", String.valueOf(ml.gp()));
        new AlertDialog.Builder(this).setTitle("Ubah GP").setView(box)
                .setNegativeButton("Batal", null)
                .setPositiveButton("Set", (d, w) -> {
                    ml.setGp(Math.min(parse(gp), 99999999L));
                    status.setText("GP diubah menjadi " + ml.gp() + ". Tekan Simpan.");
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
                runOnUiThread(() -> status.setText("Tersimpan. Cadangan asli: ML.bin.bak (folder data app)"));
            } catch (Exception e) {
                runOnUiThread(() -> status.setText("Gagal simpan: " + e.getMessage()));
            }
        }).start();
    }
}
