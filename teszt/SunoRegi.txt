package hu.lanna.muse;

import android.annotation.SuppressLint;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

/**
 * Egy dal a Suno hivatalos beágyazható lejátszójával, letöltés és bejelentkezés nélkül.
 * Megnyomja a lejátszó gombját, és a kiírt időből tudja, hogy megy-e még. Ha nem indul el vagy elakad, magától feladja.
 */
@SuppressLint({"SetJavaScriptEnabled", "ViewConstructor"})
class SunoLejatszo extends WebView {

    private static final long NEZ_MS = 500, FELADJA_MS = 25_000, VEGE_MS = 1500;

    /** Az „eltelt/összes” másodpercet adja vissza. A két idő melletti gombot nyomja meg, de csak amíg az az indítás gombja. */
    private static final String JS = "(function(){var i=[].filter.call(document.querySelectorAll('*'),function(e){"
            + "return !e.children.length&&/^\\d+:\\d\\d$/.test(e.textContent.trim())});if(i.length<2)return '';"
            + "function s(e){var p=e.textContent.trim().split(':');return p[0]*60+ +p[1]}"
            + "var e=i[0],b=null;while(e&&!(b=e.querySelector('button')))e=e.parentElement;"
            + "if(b&&!s(i[0])){window.sarkanyGomb=window.sarkanyGomb||b.innerHTML;if(b.innerHTML===window.sarkanyGomb)b.click()}"
            + "return s(i[0])+'/'+s(i[1])})()";

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable vege;
    private int eltelt;
    private long haladt = SystemClock.uptimeMillis();

    SunoLejatszo(Context c, String dal, Runnable vege) {
        super(c);
        this.vege = vege;
        getSettings().setJavaScriptEnabled(true);
        getSettings().setDomStorageEnabled(true);
        getSettings().setMediaPlaybackRequiresUserGesture(false);
        setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return r.isForMainFrame(); } // a lejátszóról nem megy el sehová
            @Override public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) { if (r.isForMainFrame()) h.post(vege); }
            @Override public void onReceivedHttpError(WebView v, WebResourceRequest r, WebResourceResponse e) { if (r.isForMainFrame()) h.post(vege); }
            @Override public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail r) { h.post(vege); return true; } // ha a rendszer kilövi a böngészőmotort, a sárkány maradjon
        });
        loadUrl(Kincsek.SUNO + dal);
        h.postDelayed(nez, NEZ_MS);
    }

    private final Runnable nez = new Runnable() {
        @Override public void run() {
            h.postDelayed(this, NEZ_MS);
            evaluateJavascript(JS, SunoLejatszo.this::ido);
        }
    };

    private void ido(String s) {
        long now = SystemClock.uptimeMillis(), all = now - haladt;
        String[] p = s == null ? new String[0] : s.replace("\"", "").split("/");
        int a = p.length == 2 ? Integer.parseInt(p[0]) : eltelt, z = p.length == 2 ? Integer.parseInt(p[1]) : 0;
        if (a > eltelt) { eltelt = a; haladt = now; }
        else if (a < eltelt || z > 0 && a >= z - 1 && all > VEGE_MS || all > FELADJA_MS) vege.run(); // lejárt, újrakezdené, vagy elakadt
    }

    void leall() {
        h.removeCallbacksAndMessages(null);
        stopLoading();
        destroy();
    }
}
