package app.sedir.home;

import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Sedir's own keyboard for one-key scanning (row-column scanning). The system keyboard is a window of its own that
 * Sedir's scan cannot walk, so a one-switch user could not type at all. Here the scan visits the rows; OK opens a row
 * and the scan walks its keys; choosing a key types it and the scan goes back to the rows. Every row ends with a key
 * that closes it, so a wrong row costs one more press, never a trap.
 */
final class ScanKeys extends LinearLayout {
    interface Done { void run(); }

    private EditText field;   // the field the keys type into; a form with two fields switches it (wrap with names)
    private final Done search;

    ScanKeys(Context c, EditText field, Done search) { this(c, field, search, false); }

    /**
     * {@code view} as a question shows it, with Sedir's keyboard under it while one-key scanning is on (the field then
     * takes no system keyboard). {@code digits}: numbers only, for a PIN.
     */
    static View wrap(Context c, View view, EditText field, boolean digits) {
        if (!Access.on(c, Access.SCAN)) return view;
        field.setShowSoftInputOnFocus(false);
        field.setFocusable(false);
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        col.addView(view);
        ScanKeys keys = new ScanKeys(c, field, null, digits);
        keys.setPadding(Ui.px(40), 0, Ui.px(40), 0);
        col.addView(keys, new LayoutParams(Ui.px(900), -2));
        return col;
    }

    /**
     * A form with several fields (user name and password): a first row picks the field the keys type into, said aloud
     * and shown by dimming the others, so a one-key user can fill each of them.
     */
    static View wrap(Context c, View view, EditText[] fields, String[] names) {
        if (!Access.on(c, Access.SCAN)) return view;
        for (EditText f : fields) { f.setShowSoftInputOnFocus(false); f.setFocusable(false); }
        LinearLayout col = new LinearLayout(c);
        col.setOrientation(VERTICAL);
        col.addView(view);
        ScanKeys keys = new ScanKeys(c, fields[0], null, false);
        Row pick = new Row(c, L.t("Yazılan alan: ", "Typing into: ") + names[0]);
        for (int i = 0; i < fields.length; i++) {
            final int n = i;
            pick.key((i == 0 ? "✓ " : "") + names[i], names[i], () -> {
                keys.target(fields, n);
                for (int j = 0; j < fields.length; j++) ((TextView) pick.getChildAt(j)).setText((j == n ? "✓ " : "") + names[j]);
                pick.setContentDescription(L.t("Yazılan alan: ", "Typing into: ") + names[n]);
                keys.post(keys::toTop);   // back on this row: the spoken guide reads its new name
            });
        }
        keys.add(pick, 0);
        keys.target(fields, 0);
        keys.setPadding(Ui.px(40), 0, Ui.px(40), 0);
        col.addView(keys, new LayoutParams(Ui.px(900), -2));
        return col;
    }

    /** Points the keys at {@code fields[n]}; the other fields are dimmed so the one being typed into stands out. */
    void target(EditText[] fields, int n) {
        field = fields[n];
        for (int i = 0; i < fields.length; i++) fields[i].setAlpha(i == n ? 1f : 0.45f);
        android.util.Log.i("SedirAccess", "scan keys type into field " + n);
    }

    ScanKeys(Context c, EditText field, Done search, boolean digits) {
        super(c);
        this.field = field;
        this.search = search;
        setOrientation(VERTICAL);
        boolean tr = L.tr();
        String[][] rows = digits ? new String[][]{{"1", "2", "3", "4", "5"}, {"6", "7", "8", "9", "0"}} : tr
                ? new String[][]{{"A", "B", "C", "Ç", "D", "E", "F", "G", "Ğ", "H"}, {"I", "İ", "J", "K", "L", "M", "N", "O", "Ö", "P"},
                                 {"R", "S", "Ş", "T", "U", "Ü", "V", "Y", "Z"}, {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
                                 {".", ",", "-", "_", "/", ":", "?", "=", "&", "@"}}
                : new String[][]{{"A", "B", "C", "D", "E", "F", "G", "H", "I"}, {"J", "K", "L", "M", "N", "O", "P", "Q", "R"},
                                 {"S", "T", "U", "V", "W", "X", "Y", "Z"}, {"1", "2", "3", "4", "5", "6", "7", "8", "9", "0"},
                                 {".", ",", "-", "_", "/", ":", "?", "=", "&", "@"}};
        for (String[] r : rows) {
            Row row = new Row(c, r[0] + " – " + r[r.length - 1]);
            for (String k : r) row.key(k, k, () -> { type(k); post(this::toTop); });   // the walk starts over at the first row
            add(row);
        }
        Row edit = new Row(c, digits ? L.t("Sil, temizle", "Delete, clear") : search != null ? L.t("Boşluk, büyük harf, sil, ara", "Space, capitals, delete, search") : L.t("Boşluk, büyük harf, sil", "Space, capitals, delete"));
        if (!digits) edit.key("␣", L.t("Boşluk", "Space"), () -> { type(" "); post(this::toTop); });
        if (!digits) edit.key("⇧", L.t("Büyük harf", "Capitals"), () -> {
            caps = !caps;
            android.util.Log.i("SedirAccess", "scan keys capitals " + caps);
            // an announcement, so the row's name read next doesn't cut it off; not with TalkBack (it reads the key itself)
            Access.announce(getContext(), caps ? L.t("Büyük harf açık", "Capitals on") : L.t("Büyük harf kapalı", "Capitals off"));
            showCaps();
            post(this::toTop);
        });
        edit.key("⌫", L.t("Sil", "Delete"), this::delete);
        edit.key(L.t("Temizle", "Clear"), L.t("Temizle", "Clear"), () -> field.setText(""));
        if (search != null) edit.key(L.t("Ara  ›", "Search  ›"), L.t("Ara", "Search"), () -> post(search::run));   // after the row has closed: the results take the focus
        add(edit);
        showCaps();   // small letters until the capitals key is chosen
    }

    private void add(Row row) { add(row, -1); }

    private void add(Row row, int at) {
        row.key("✕", L.t("Satırı kapat", "Close row"), () -> { });   // every row can be left without typing
        LayoutParams lp = new LayoutParams(-1, Ui.px(64));
        lp.topMargin = Ui.px(8);
        addView(row, at, lp);
    }

    void toTop() { if (getChildCount() > 0) getChildAt(0).requestFocus(); }

    private boolean caps;   // capital letters, for a password with capitals

    /** The letter keys show what they will type: capitals or small letters. */
    private void showCaps() {
        java.util.Locale loc = L.tr() ? new java.util.Locale("tr") : java.util.Locale.ROOT;
        for (int i = 0; i < getChildCount(); i++) {
            if (!(getChildAt(i) instanceof Row)) continue;
            Row row = (Row) getChildAt(i);
            for (int j = 0; j < row.getChildCount(); j++) {
                TextView k = (TextView) row.getChildAt(j);
                String t = k.getText().toString();
                if (t.length() == 1 && Character.isLetter(t.charAt(0))) {
                    String up = t.toUpperCase(loc), low = t.toLowerCase(loc);
                    k.setText(caps ? up : low);
                    k.setContentDescription(keyName(low, caps, up));   // a guide user hears what will be typed
                }
                else if (t.startsWith("⇧")) k.setText(caps ? "⇧ ABC" : "⇧");
            }
        }
    }

    /** What a letter key is called: "a", or "büyük A" while capitals are on. */
    static String keyName(String small, boolean caps, String capital) {
        return caps ? L.t("büyük ", "capital ") + capital : small;
    }

    private void type(String s) {
        java.util.Locale loc = L.tr() ? new java.util.Locale("tr") : java.util.Locale.ROOT;
        field.append(caps ? s.toUpperCase(loc) : s.toLowerCase(loc));
        field.setSelection(field.length());
    }

    private void delete() {
        int n = field.length();
        if (n > 0) field.getText().delete(n - 1, n);
    }

    /** The row the focus is in while its keys are being walked, or null. */
    static Row openRow(View focus) {
        for (View v = focus; v != null && v.getParent() instanceof View; v = (View) v.getParent())
            if (v instanceof Row && ((Row) v).open) return (Row) v;
        return null;
    }

    /** One row: a single item for the scan until OK opens it. */
    static final class Row extends LinearLayout {
        boolean open;
        private final android.graphics.drawable.GradientDrawable bg = Ui.rounded(14, 0x22FFFFFF, 0x44FFFFFF);

        Row(Context c, String name) {
            super(c);
            setGravity(Gravity.CENTER_VERTICAL);
            setPadding(Ui.px(6), Ui.px(5), Ui.px(6), Ui.px(5));
            setBackground(bg);
            setContentDescription(name);
            setFocusable(true);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            setOnFocusChangeListener((v, has) -> paint(has));
            setOnClickListener(v -> open());
        }

        private void paint(boolean has) {
            bg.setColor(has ? 0xFFFFE14D : 0x22FFFFFF);
            for (int i = 0; i < getChildCount(); i++) ((TextView) getChildAt(i)).setTextColor(has ? 0xFF000000 : 0xFFFFFFFF);
        }

        void key(String face, String name, Runnable act) {
            TextView k = new TextView(getContext());
            k.setText(face);
            k.setContentDescription(name);
            k.setGravity(Gravity.CENTER);
            k.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            k.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, Ui.px(30));
            k.setTextColor(0xFFFFFFFF);
            k.setFocusable(false);
            k.setOnFocusChangeListener((v, has) -> {
                v.setBackground(has ? Ui.rounded(10, 0xFFFFE14D, 0) : null);
                ((TextView) v).setTextColor(has ? 0xFF000000 : 0xFFFFFFFF);
            });
            k.setOnClickListener(v -> { act.run(); close(); });
            addView(k, new LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, face.length() > 2 ? 2.4f : 1f));
        }

        void open() {
            open = true;
            bg.setColor(0x33FFFFFF);
            setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
            setFocusable(false);
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).setFocusable(true);
            getChildAt(0).requestFocus();
        }

        void close() {
            open = false;
            for (int i = 0; i < getChildCount(); i++) getChildAt(i).setFocusable(false);
            setFocusable(true);
            setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            requestFocus();
        }

        /** The keys the scan walks while the row is open. */
        java.util.List<View> keys() {
            java.util.ArrayList<View> out = new java.util.ArrayList<>();
            for (int i = 0; i < getChildCount(); i++) out.add(getChildAt(i));
            return out;
        }
    }
}
