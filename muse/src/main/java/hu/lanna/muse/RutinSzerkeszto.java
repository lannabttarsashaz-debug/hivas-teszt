package hu.lanna.muse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Collections;
import java.util.List;

/** Az esti rutin szerkesztője a szülőnek: feladatok írása, törlése, sorrendje, képe, ChatGPT megjegyzése. Minden azonnal mentődik. */
public class RutinSzerkeszto extends Activity {

    private static final int KEP = 7, KEP_MERET = 384;
    private static final int INK = 0xFF261C4F, GOLD = 0xFFF3D98B, LIGHT = 0xFFE6DDF7;

    private List<Rutin.Feladat> lista;
    private LinearLayout box, cards;
    private String kepId; // melyik feladathoz választ épp képet
    private boolean lebegett; // a lebegő sárkány addig elbújik, bezáráskor visszajön
    private float dp;

    private interface Ment { void set(String s); }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        dp = getResources().getDisplayMetrics().density;
        if (b != null) { kepId = b.getString("kepId"); lebegett = b.getBoolean("lebegett"); }
        lista = Rutin.lista(this);
        build();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (OverlayService.visible) {
            lebegett = true;
            startService(new Intent(this, OverlayService.class).setAction(OverlayService.ACTION_HIDE));
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle o) {
        super.onSaveInstanceState(o);
        o.putString("kepId", kepId);
        o.putBoolean("lebegett", lebegett);
    }

    @Override
    public void finish() {
        if (lebegett) startForegroundService(new Intent(this, OverlayService.class));
        super.finish();
    }

    private void save() { Rutin.mentLista(this, lista); }

    // ------------------------------------------------------------ felület

    private int px(float d) { return (int) (d * dp); }

    private void build() {
        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(INK);
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(16), px(36), px(16), px(40));
        sv.addView(box);

        text(box, "Esti rutin szerkesztése", 24, GOLD);
        text(box, "Minden azonnal mentődik.", 13, LIGHT);
        box.addView(button("✓ Kész, vissza", this::finish), wide(8));

        text(box, "Feladatok", 19, GOLD).setPadding(0, px(20), 0, px(4));
        cards = new LinearLayout(this);
        cards.setOrientation(LinearLayout.VERTICAL);
        box.addView(cards);
        buildCards();
        box.addView(button("＋ Új feladat", () -> {
            lista.add(new Rutin.Feladat());
            save();
            buildCards();
            View last = cards.getChildAt(cards.getChildCount() - 1);
            last.post(() -> last.requestRectangleOnScreen(new Rect(0, 0, last.getWidth(), last.getHeight())));
        }), wide(8));

        text(box, "Idő", 19, GOLD).setPadding(0, px(24), 0, px(4));
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView perc = new TextView(this);
        perc.setTextSize(20);
        perc.setTextColor(0xFFFFFFFF);
        perc.setGravity(Gravity.CENTER);
        perc.setText(Rutin.perc(this) + " perc");
        row.addView(button("−", () -> { Rutin.setPerc(this, Rutin.perc(this) - 1); perc.setText(Rutin.perc(this) + " perc"); }), new LinearLayout.LayoutParams(px(64), -2));
        row.addView(perc, new LinearLayout.LayoutParams(px(120), -2));
        row.addView(button("＋", () -> { Rutin.setPerc(this, Rutin.perc(this) + 1); perc.setText(Rutin.perc(this) + " perc"); }), new LinearLayout.LayoutParams(px(64), -2));
        box.addView(row);
        text(box, "Ha épp megy a rutin, az új idő a következő indításkor lép életbe.", 12, LIGHT);

        text(box, "Indító üzenet a ChatGPT-nek", 19, GOLD).setPadding(0, px(24), 0, px(4));
        text(box, "A teendők listáját és a hátralévő időt az app magától mögé írja.", 12, LIGHT);
        box.addView(field("Mit mondjunk a ChatGPT-nek induláskor?", Rutin.indito(this), Rutin.MAX_INDITO, true, s -> Rutin.setIndito(this, s)), wide(4));

        CheckBox zar = check("Szülői zár a pipálásnál (összeadás)", Rutin.zar(this));
        zar.setOnCheckedChangeListener((v, on) -> Rutin.setZar(this, on));
        box.addView(zar, wide(14));

        if (Rutin.fut(this)) box.addView(button("■ A mai rutin leállítása", () -> ask("Leállítsuk a mai esti rutint?", "A pipák és az óra törlődnek, a feladatok megmaradnak.", "Leállítom", () -> {
            Rutin.leallit(this);
            build();
        })), wide(20));
        setContentView(sv);
    }

    private void buildCards() {
        cards.removeAllViews();
        for (int i = 0; i < lista.size(); i++) cards.addView(card(lista.get(i), i), wide(10));
    }

    private View card(Rutin.Feladat f, int i) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(px(12), px(12), px(12), px(8));
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF382B6B);
        g.setCornerRadius(px(18));
        c.setBackground(g);

        LinearLayout top = new LinearLayout(this);
        LinearLayout pic = new LinearLayout(this);
        pic.setOrientation(LinearLayout.VERTICAL);
        ImageView im = new ImageView(this);
        im.setImageBitmap(Rutin.kep(this, f));
        GradientDrawable ib = new GradientDrawable();
        ib.setColor(0xFFFFF8E6);
        ib.setCornerRadius(px(14));
        im.setBackground(ib);
        im.setPadding(px(5), px(5), px(5), px(5));
        im.setContentDescription("Kép cseréje");
        pic.addView(im, new LinearLayout.LayoutParams(px(84), px(84)));
        TextView csere = text(pic, "📷 képcsere", 12, GOLD);
        csere.setGravity(Gravity.CENTER);
        pic.setOnClickListener(v -> pick(f));
        top.addView(pic, new LinearLayout.LayoutParams(px(84), -2));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.addView(field("Feladat neve", f.nev, Rutin.MAX_NEV, false, s -> { f.nev = s; save(); }), new LinearLayout.LayoutParams(-1, -2));
        right.addView(field("Megjegyzés a ChatGPT-nek (legfeljebb " + Rutin.MAX_MEGJ + " betű)", f.megj, Rutin.MAX_MEGJ, true, s -> { f.megj = s; save(); }), wide(6));
        LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(0, -2, 1);
        rl.leftMargin = px(12);
        top.addView(right, rl);
        c.addView(top);

        CheckBox neha = check("Nem minden este (indításkor kell hozzátenni)", f.neha);
        neha.setOnCheckedChangeListener((v, on) -> { f.neha = on; save(); });
        c.addView(neha);

        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        if (i > 0) btns.addView(button("▲", () -> move(i, i - 1)), new LinearLayout.LayoutParams(px(56), -2));
        if (i < lista.size() - 1) btns.addView(button("▼", () -> move(i, i + 1)), small());
        btns.addView(button("🗑 Törlés", () -> ask("Töröljük ezt a feladatot?", f.neve(), "Törlöm", () -> {
            lista.remove(f);
            save();
            Rutin.torolKep(this, f.kep);
            buildCards();
        })), small2());
        c.addView(btns);
        return c;
    }

    private LinearLayout.LayoutParams small() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(px(56), -2); l.leftMargin = px(8); return l; }
    private LinearLayout.LayoutParams small2() { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-2, -2); l.leftMargin = px(8); return l; }
    private LinearLayout.LayoutParams wide(int top) { LinearLayout.LayoutParams l = new LinearLayout.LayoutParams(-1, -2); l.topMargin = px(top); return l; }

    private void move(int a, int b) { Collections.swap(lista, a, b); save(); buildCards(); }

    private void ask(String title, String msg, String yes, Runnable r) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(msg)
                .setPositiveButton(yes, (d, w) -> r.run()).setNegativeButton("Mégse", null).show();
    }

    private TextView text(LinearLayout to, String s, int size, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        to.addView(t);
        return t;
    }

    private CheckBox check(String s, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(s);
        c.setTextColor(LIGHT);
        c.setTextSize(14);
        c.setChecked(on);
        return c;
    }

    private Button button(String s, Runnable r) {
        Button bt = new Button(this);
        bt.setText(s);
        bt.setAllCaps(false);
        bt.setTextColor(INK);
        bt.setPadding(px(12), 0, px(12), 0);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(GOLD);
        bg.setCornerRadius(px(14));
        bt.setBackground(bg);
        bt.setOnClickListener(v -> r.run());
        return bt;
    }

    private EditText field(String hint, String value, int max, boolean multi, Ment m) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setTextSize(multi ? 14 : 17);
        e.setTextColor(INK);
        e.setHintTextColor(0xFF8A80A8);
        e.setSaveEnabled(false); // a mentett listából töltődik, nem a rendszer emlékezetéből
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (multi ? InputType.TYPE_TEXT_FLAG_MULTI_LINE : 0));
        e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});
        if (multi) e.setMinLines(2);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFFFFFFFF);
        g.setCornerRadius(px(10));
        e.setBackground(g);
        e.setPadding(px(10), px(8), px(10), px(8));
        e.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) { m.set(s.toString()); }
        });
        return e;
    }

    // ------------------------------------------------------------ kép csatolása

    private void pick(Rutin.Feladat f) {
        kepId = f.id;
        try {
            startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), KEP);
        } catch (Exception e) {
            Toast.makeText(this, "Nem találok képválasztót a telefonon.", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != KEP || res != RESULT_OK || data == null || data.getData() == null) return;
        for (Rutin.Feladat f : lista) {
            if (!f.id.equals(kepId)) continue;
            try {
                Bitmap b = square(load(data.getData()));
                String name = f.id + "_" + System.currentTimeMillis() + ".png";
                File file = Rutin.kepFajl(this, name);
                file.getParentFile().mkdirs();
                try (FileOutputStream o = new FileOutputStream(file)) { b.compress(Bitmap.CompressFormat.PNG, 100, o); }
                Rutin.torolKep(this, f.kep);
                f.kep = "f:" + name;
                save();
                buildCards();
            } catch (Throwable e) {
                Toast.makeText(this, "Ezt a képet nem sikerült megnyitni, próbálj egy másikat.", Toast.LENGTH_LONG).show();
            }
            return;
        }
    }

    private Bitmap load(Uri u) throws Exception {
        if (Build.VERSION.SDK_INT >= 28) { // az elforgatott fotókat is helyesen nyitja meg
            return android.graphics.ImageDecoder.decodeBitmap(android.graphics.ImageDecoder.createSource(getContentResolver(), u), (d, info, s) -> {
                d.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE);
                int m = Math.min(info.getSize().getWidth(), info.getSize().getHeight());
                if (m > KEP_MERET * 2) d.setTargetSampleSize(m / KEP_MERET);
            });
        }
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream i = getContentResolver().openInputStream(u)) { BitmapFactory.decodeStream(i, null, o); }
        o.inSampleSize = Math.max(1, Math.min(o.outWidth, o.outHeight) / KEP_MERET);
        o.inJustDecodeBounds = false;
        try (InputStream i = getContentResolver().openInputStream(u)) { return BitmapFactory.decodeStream(i, null, o); }
    }

    /** Középről négyzetre vágva, kicsire méretezve. */
    private static Bitmap square(Bitmap b) {
        int m = Math.min(b.getWidth(), b.getHeight()), x = (b.getWidth() - m) / 2, y = (b.getHeight() - m) / 2;
        Bitmap o = Bitmap.createBitmap(KEP_MERET, KEP_MERET, Bitmap.Config.ARGB_8888);
        new Canvas(o).drawBitmap(b, new Rect(x, y, x + m, y + m), new Rect(0, 0, KEP_MERET, KEP_MERET), new Paint(Paint.FILTER_BITMAP_FLAG));
        return o;
    }
}
