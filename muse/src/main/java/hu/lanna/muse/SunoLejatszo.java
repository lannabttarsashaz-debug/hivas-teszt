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
 * Megnyomja a lejátszó gombját, és a kiírt időből tudja, hogy megy-e még. Ha közben valami megállítja (például megszólal
 * a ChatGPT, és az Android neki adja a hangot), onnan folytatja, ahol abbamaradt. Ha végleg elakad, magától feladja.
 */
@SuppressLint({"SetJavaScriptEnabled", "ViewConstructor"})
class SunoLejatszo extends WebView {

    private static final long NEZ_MS = 500, FELADJA_MS = 30_000, VEGE_MS = 4000, FOLYTAT_MS = 2000, RAADAS_MS = 120_000;

    /** Az „eltelt/összes” másodpercet adja vissza. A két idő melletti gombot nyomja meg, de csak amíg az az indítás gombja. Ha ALL igaz és a dal áll, folytatja. */
    private static final String JS = "(function(){if(!window.sarkanyFigyel){window.sarkanyFigyel=1;var M=HTMLMediaElement.prototype,ind=M.play;"
            + "M.play=function(){window.sarkanyDal=this;return ind.apply(this,arguments)}}var i=[].filter.call(document.querySelectorAll('*'),function(e){"
            + "return !e.children.length&&/^\\d+:\\d\\d$/.test(e.textContent.trim())});if(i.length<2)return '';"
            + "function s(e){var p=e.textContent.trim().split(':');return p[0]*60+ +p[1]}"
            + "var e=i[0],b=null;while(e&&!(b=e.querySelector('button')))e=e.parentElement;"
            + "if(b&&!s(i[0])){window.sarkanyGomb=window.sarkanyGomb||b.innerHTML;if(b.innerHTML===window.sarkanyGomb)b.click()}"
            + "var d=window.sarkanyDal;if(ALL&&d&&d.paused&&d.currentTime>0){var q=d.play();if(q)q.catch(function(){})}"
            + "return s(i[0])+'/'+s(i[1])})()";

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable vege;
    private int eltelt;
    private long haladt = SystemClock.uptimeMillis(), kezdet; // mikor ment előre utoljára, mikor szólalt meg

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
            evaluateJavascript(JS.replace("ALL", String.valueOf(SystemClock.uptimeMillis() - haladt > FOLYTAT_MS)), SunoLejatszo.this::ido);
        }
    };

    private void ido(String s) {
        long now = SystemClock.uptimeMillis(), all = now - haladt;
        String[] p = s == null ? new String[0] : s.replace("\"", "").split("/");
        int a = p.length == 2 ? Integer.parseInt(p[0]) : eltelt, z = p.length == 2 ? Integer.parseInt(p[1]) : 0;
        boolean vegen = z > 0 && eltelt >= z - 2;
        if (a > eltelt) {
            if (kezdet == 0) kezdet = now;
            eltelt = a;
            haladt = now;
        } else if (vegen && (a < eltelt || all > VEGE_MS) // lejárt: a lejátszó újrakezdené
                || all > FELADJA_MS || kezdet > 0 && z > 0 && now - kezdet > z * 1000L + RAADAS_MS) vege.run();
        else if (a > 0 && a < eltelt) eltelt = a; // dal közben visszaugrott: megy tovább onnan
    }

    void leall() {
        h.removeCallbacksAndMessages(null);
        stopLoading();
        destroy();
    }
}
