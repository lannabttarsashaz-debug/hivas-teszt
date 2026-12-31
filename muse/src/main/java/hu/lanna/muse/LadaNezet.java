package hu.lanna.muse;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** Egy nyitott kincsesláda vagy a zenedoboz: nagy képek, a legújabb elöl. */
public class LadaNezet extends LinearLayout {

    interface Valaszt { void kincs(Kincsek.Kincs k); }

    private final float dp;

    LadaNezet(Context c, Kincsek.Lada lada, int szelesseg, Valaszt valaszt, Runnable becsuk) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
        boolean zene = lada == Kincsek.Lada.ZENE;
        int ikon = new int[]{R.drawable.ik_lada_anna, R.drawable.ik_lada_sarkany, R.drawable.ik_zenedoboz}[lada.ordinal()];
        setOrientation(VERTICAL);
        setClickable(true); // ami mögötte van, az ne kapjon koppintást
        setBackgroundColor(new int[]{0xF53A1745, 0xF50F3B44, 0xF52A1C66}[lada.ordinal()]);

        FrameLayout fej = new FrameLayout(c);
        ImageView ik = new ImageView(c);
        ik.setImageResource(ikon);
        fej.addView(ik, new FrameLayout.LayoutParams(px(84), px(84), Gravity.CENTER));
        TextView x = new TextView(c);
        x.setText("✕");
        x.setTextSize(24);
        x.setTextColor(0xFFFFFFFF);
        x.setGravity(Gravity.CENTER);
        x.setContentDescription("Bezárás");
        x.setBackground(hatter(0x40FFFFFF, 30));
        x.setOnClickListener(v -> becsuk.run());
        FrameLayout.LayoutParams xl = new FrameLayout.LayoutParams(px(56), px(56), Gravity.END | Gravity.CENTER_VERTICAL);
        xl.rightMargin = px(16);
        fej.addView(x, xl);
        LayoutParams fl = new LayoutParams(-1, px(92));
        fl.topMargin = px(34);
        addView(fej, fl);

        List<Kincsek.Kincs> l = Kincsek.lada(c, lada);
        if (l.isEmpty()) { if (zene) ures(ikon); else ures(R.drawable.aj_doboz, R.drawable.aj_fedel); return; }
        int res = px(12), oszlop = Math.max(2, szelesseg / px(210)), meret = (szelesseg - res * (oszlop + 1)) / oszlop;
        GridView g = new GridView(c);
        g.setNumColumns(oszlop);
        g.setHorizontalSpacing(res);
        g.setVerticalSpacing(res);
        g.setPadding(res, res, res, px(48));
        g.setClipToPadding(false);
        g.setVerticalScrollBarEnabled(false);
        g.setSelector(android.R.color.transparent);
        g.setAdapter(new BaseAdapter() {
            @Override public int getCount() { return l.size(); }
            @Override public Object getItem(int i) { return l.get(i); }
            @Override public long getItemId(int i) { return i; }
            @Override public View getView(int i, View regi, ViewGroup szulo) {
                FrameLayout f = regi != null ? (FrameLayout) regi : kartya(meret);
                Kincsek.Kincs k = l.get(i);
                ImageView im = (ImageView) f.getChildAt(0);
                Bitmap b = Kincsek.kep(getContext(), k, true);
                if (b == null) im.setImageResource(R.drawable.ik_zene); else im.setImageBitmap(b);
                im.setScaleType(k.atlatszo || b == null ? ImageView.ScaleType.FIT_CENTER : ImageView.ScaleType.CENTER_CROP);
                f.getChildAt(1).setVisibility(k.uj ? VISIBLE : GONE);
                f.setContentDescription(k.nev);
                return f;
            }
        });
        g.setOnItemClickListener((a, v, i, id) -> valaszt.kincs(l.get(i)));
        addView(g, new LayoutParams(-1, 0, 1));
    }

    private int px(float d) { return Math.round(d * dp); }

    private GradientDrawable hatter(int szin, float sugar) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(szin);
        d.setCornerRadius(px(sugar));
        return d;
    }

    private FrameLayout kartya(int meret) {
        FrameLayout f = new FrameLayout(getContext());
        f.setLayoutParams(new AbsListView.LayoutParams(meret, meret));
        f.setBackground(hatter(0xFFFFD45A, 25));
        f.setPadding(px(3), px(3), px(3), px(3));
        ImageView im = new ImageView(getContext());
        im.setBackground(hatter(0xFF4A3B8C, 22));
        im.setClipToOutline(true);
        f.addView(im, new FrameLayout.LayoutParams(-1, -1));
        View uj = new View(getContext());
        GradientDrawable d = hatter(0xFFFF4F8B, 13);
        d.setStroke(px(3), 0xFFFFFFFF);
        uj.setBackground(d);
        FrameLayout.LayoutParams ul = new FrameLayout.LayoutParams(px(26), px(26), Gravity.TOP | Gravity.END);
        ul.setMargins(0, px(6), px(6), 0);
        f.addView(uj, ul);
        return f;
    }

    /** Üres láda: halvány rajz, alatta a szülőnek egy sor, miért üres. */
    private void ures(int... kepek) {
        FrameLayout d = new FrameLayout(getContext());
        for (int r : kepek) {
            ImageView i = new ImageView(getContext());
            i.setImageResource(r);
            d.addView(i, new FrameLayout.LayoutParams(-1, -1));
        }
        d.setAlpha(0.35f);
        LayoutParams dl = new LayoutParams(px(170), px(170));
        dl.gravity = Gravity.CENTER_HORIZONTAL;
        dl.topMargin = px(50);
        addView(d, dl);
        TextView t = new TextView(getContext());
        t.setText(Kincsek.allapot(getContext()));
        t.setTextSize(14);
        t.setTextColor(0xB3FFFFFF);
        t.setGravity(Gravity.CENTER);
        t.setPadding(px(24), px(18), px(24), 0);
        addView(t, new LayoutParams(-1, -2));
    }
}
