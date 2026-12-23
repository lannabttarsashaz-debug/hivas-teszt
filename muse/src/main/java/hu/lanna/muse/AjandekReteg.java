package hu.lanna.muse;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaPlayer;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

/**
 * A kék nézet és a játék fölötti réteg: amíg a ChatGPT rajzol, kis doboz rezeg a szélén (a játék közben mehet tovább),
 * amikor megjött a kép, nagy doboz ugrik elő, amit Anna kibonthat.
 */
public class AjandekReteg extends FrameLayout {

    /** Ahol a réteg fölötte van: kiírja az üzenetet a ChatGPT-nek (null = nincs), és örül a sárkány. */
    public interface Gazda {
        void ajandekUzenet(String s);
        void ajandekOrom();
    }

    private final Gazda gazda;
    private final FrameLayout corner;
    private final ObjectAnimator shake;
    private final Runnable valtozas = this::frissit;
    private KepNezo nezo;
    private final TextView sav;
    private boolean fut, vanSav;

    public AjandekReteg(Context c, Gazda g) {
        super(c);
        gazda = g;
        float dp = c.getResources().getDisplayMetrics().density;
        corner = new FrameLayout(c);
        for (int r : new int[]{R.drawable.aj_doboz, R.drawable.aj_fedel}) {
            ImageView i = new ImageView(c);
            i.setImageResource(r);
            corner.addView(i, new LayoutParams(-1, -1));
        }
        LayoutParams lp = new LayoutParams((int) (78 * dp), (int) (78 * dp), Gravity.TOP | Gravity.START);
        lp.leftMargin = (int) (10 * dp);
        lp.topMargin = (int) (112 * dp);
        corner.setVisibility(GONE);
        corner.setOnClickListener(v -> { // Anna megbökheti: ugrik egyet
            corner.animate().cancel();
            corner.setTranslationY(0);
            corner.animate().translationY(-24 * dp).setDuration(160)
                    .withEndAction(() -> corner.animate().translationY(0).setDuration(220).start()).start();
        });
        addView(corner, lp);
        sav = new TextView(c);
        sav.setTextSize(13);
        sav.setTextColor(0xFFFFFFFF);
        sav.setBackgroundColor(0xF02A1B4D);
        sav.setPadding((int) (12 * dp), (int) (7 * dp), (int) (12 * dp), (int) (9 * dp));
        sav.setVisibility(GONE);
        addView(sav, new LayoutParams(-1, -2, Gravity.BOTTOM));
        shake = ObjectAnimator.ofFloat(corner, "rotation", -8, 8);
        shake.setDuration(130);
        shake.setRepeatMode(ValueAnimator.REVERSE);
        shake.setRepeatCount(ValueAnimator.INFINITE);
    }

    /** vanSav: a képernyőnek van saját üzenetsávja, a várakozó üzenet oda kerül. */
    public void indul(boolean vanSav) {
        this.vanSav = vanSav;
        fut = true;
        setVisibility(VISIBLE);
        Ajandek.figyel(getContext(), valtozas);
        frissit();
    }

    public void megall() {
        fut = false;
        Ajandek.leall(valtozas);
        shake.cancel();
        setVisibility(GONE);
    }

    private void frissit() {
        if (!fut || nezo != null) return;
        Ajandek.Kep k = Ajandek.kovetkezo(getContext());
        Bitmap b = k == null ? null : Ajandek.kep(getContext(), k, false);
        if (k != null && b == null) Ajandek.kibontva(getContext(), k.id); // sérült fájl ne akassza meg a sort
        boolean var = b == null && Ajandek.var(getContext()) > 0;
        corner.setVisibility(var ? VISIBLE : GONE);
        if (var && !shake.isStarted()) shake.start();
        if (!var) shake.cancel();
        if (b != null) megjott(k, b);
        else uzen(var ? "🎁 ANNA AJÁNDÉKOT NYERT! " + Ajandek.keres(getContext()) : null);
    }

    private void uzen(String s) {
        boolean itt = s != null && (nezo != null || !vanSav);
        sav.setText(s == null ? "" : s);
        sav.setVisibility(itt ? VISIBLE : GONE);
        if (itt) sav.bringToFront();
        gazda.ajandekUzenet(s);
    }

    private void megjott(Ajandek.Kep k, Bitmap b) {
        hang(R.raw.h_hoppa);
        nezo = new KepNezo(getContext(), b, k.atlatszo, () -> {
            Ajandek.kibontva(getContext(), k.id);
            hang(R.raw.h_szint);
            gazda.ajandekOrom();
            uzen("🎁 Kinyílt a doboz! Ez van benne: " + nev(k) + ". Örüljetek neki együtt! Bekerült a kincsesládába (🧰 a kék nézetben).");
        }, () -> {
            removeView(nezo);
            nezo = null;
            frissit();
        });
        addView(nezo, new LayoutParams(-1, -1));
        uzen("🎁 Megérkezett az ajándék! Anna bökjön a dobozra, és bontsa ki!");
    }

    static String nev(Ajandek.Kep k) { return k.nev.replaceAll("\\.[A-Za-z0-9]{2,5}$", ""); }

    private void hang(int res) {
        MediaPlayer m = MediaPlayer.create(getContext(), res);
        if (m == null) return;
        m.setOnCompletionListener(MediaPlayer::release);
        m.start();
    }
}
