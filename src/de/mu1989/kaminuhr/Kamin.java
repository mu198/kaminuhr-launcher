package de.mu1989.kaminuhr;

import android.content.Context;
import android.graphics.Color;
import android.webkit.WebSettings;
import android.webkit.WebView;

/** Gemeinsame WebView fuer App und Bildschirmschoner. Bewusst OHNE Ton:
 *  keine Audio-Fokus-Anfrage, keine MediaSession, Medien nur nach Geste (gibt es nie). */
final class Kamin {
    static WebView erstelle(Context ctx) { return erstelle(ctx, ""); }

    static WebView erstelle(Context ctx, String parameter) {
        WebView w = new WebView(ctx);
        w.setBackgroundColor(Color.BLACK);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(true);
        s.setAllowContentAccess(false);
        s.setDomStorageEnabled(true); // Ort fuer das Wetter merken
        w.setVerticalScrollBarEnabled(false);
        w.setHorizontalScrollBarEnabled(false);
        w.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        w.loadUrl("file:///android_asset/schoner.html" + parameter);
        return w;
    }
}
