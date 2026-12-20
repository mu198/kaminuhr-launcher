package de.mu1989.kaminuhr;

import android.service.dreams.DreamService;
import android.webkit.WebView;

/** Android-Bildschirmschoner (Einstellungen > Anzeige > Bildschirmschoner). */
public class KaminDream extends DreamService {
    private WebView web;
    private Musik musik;

    @Override public void onAttachedToWindow() {
        super.onAttachedToWindow();
        setInteractive(false);
        setFullscreen(true);
        setScreenBright(true);
        web = Kamin.erstelle(this);
        musik = new Musik(this, web);
        setContentView(web);
    }

    @Override public void onDreamingStarted() { super.onDreamingStarted(); if (web != null) { web.onResume(); web.resumeTimers(); } if (musik != null) web.postDelayed(musik::start, 1500); }
    @Override public void onDreamingStopped() { if (musik != null) musik.stop(); if (web != null) { web.onPause(); } super.onDreamingStopped(); }
    @Override public void onDetachedFromWindow() { if (web != null) { web.destroy(); web = null; } super.onDetachedFromWindow(); }
}
