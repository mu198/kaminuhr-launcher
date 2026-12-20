package de.mu1989.kaminuhr;

import android.app.Presentation;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.service.wallpaper.WallpaperService;
import android.view.SurfaceHolder;
import android.webkit.WebView;

/** Live-Hintergrund: die Szene laeuft hinter den App-Symbolen (ohne Uhr und Text).
 *  Die WebView wird auf einem privaten virtuellen Bildschirm gezeichnet, der direkt
 *  in die Flaeche des Hintergrunds malt (hardwarebeschleunigt). */
public class KaminHintergrund extends WallpaperService {
    @Override public Engine onCreateEngine() { return new Szene(); }

    private class Szene extends Engine {
        private VirtualDisplay vd;
        private Presentation pr;
        private WebView web;

        @Override public void onCreate(SurfaceHolder sh) { super.onCreate(sh); setTouchEventsEnabled(false); }

        @Override public void onSurfaceChanged(SurfaceHolder sh, int format, int w, int h) {
            super.onSurfaceChanged(sh, format, w, h);
            abbauen();
            try {
                DisplayManager dm = (DisplayManager) getSystemService(DISPLAY_SERVICE);
                int dpi = getResources().getDisplayMetrics().densityDpi;
                vd = dm.createVirtualDisplay("kaminuhr-hintergrund", w, h, dpi, sh.getSurface(), 0);
                pr = new Presentation(KaminHintergrund.this, vd.getDisplay());
                web = Kamin.erstelle(pr.getContext(), "?hintergrund=1");
                pr.setContentView(web);
                pr.show();
                web.resumeTimers();
                if (!isVisible()) web.onPause();
            } catch (Exception e) { abbauen(); }
        }

        @Override public void onVisibilityChanged(boolean sichtbar) {
            // pauseTimers gilt fuer alle WebViews im Prozess, darum hier nur onPause; beim Sichtbarwerden Timer sicherheitshalber wieder an
            if (web != null) { if (sichtbar) { web.onResume(); web.resumeTimers(); } else web.onPause(); }
        }

        @Override public void onSurfaceDestroyed(SurfaceHolder sh) { abbauen(); super.onSurfaceDestroyed(sh); }
        @Override public void onDestroy() { abbauen(); super.onDestroy(); }

        private void abbauen() {
            try { if (pr != null) pr.dismiss(); } catch (Exception e) { }
            if (web != null) { web.destroy(); web = null; }
            if (vd != null) { vd.release(); vd = null; }
            pr = null;
        }
    }
}
