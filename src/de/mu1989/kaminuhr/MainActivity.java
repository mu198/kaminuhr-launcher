package de.mu1989.kaminuhr;

import android.app.Activity;
import android.app.WallpaperManager;
import android.media.AudioManager;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.webkit.JavascriptInterface;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.webkit.WebView;

public class MainActivity extends Activity {
    protected WebView web;
    protected Musik musik;
    protected Updater updater;
    private long letzteSuche;
    private Runnable radioBeobachter;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        web = Kamin.erstelle(this, parameter());
        musik = new Musik(this, web);
        updater = new Updater(this, web);
        web.addJavascriptInterface(new Object() {
            // System-Lautstaerke (Medien) fuer das eingebaute Radio
            @JavascriptInterface public String lautstaerke() {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                return am.getStreamVolume(AudioManager.STREAM_MUSIC) + "/" + am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            }
            @JavascriptInterface public String lautstaerkeAendern(int richtung) {
                AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, richtung > 0 ? AudioManager.ADJUST_RAISE : AudioManager.ADJUST_LOWER, 0);
                return lautstaerke();
            }
            // Bildschirm sperren (Musik laeuft weiter); braucht einmalig die Geraeteadministrator-Freigabe „Bildschirm sperren“
            @JavascriptInterface public void sperren() {
                runOnUiThread(() -> {
                    DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
                    ComponentName adm = new ComponentName(MainActivity.this, KaminAdmin.class);
                    if (dpm.isAdminActive(adm)) dpm.lockNow();
                    else {
                        Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
                        i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, adm);
                        i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Damit der Knopf „Sperren“ den Bildschirm ausschalten kann. Die Kaminuhr darf damit nur sperren, sonst nichts.");
                        startActivity(i);
                    }
                });
            }
            @JavascriptInterface public void hintergrundSetzen() {
                runOnUiThread(() -> {
                    try {
                        Intent i = new Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER);
                        i.putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, new ComponentName(MainActivity.this, KaminHintergrund.class));
                        startActivity(i);
                    } catch (Exception e) {
                        try { startActivity(new Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)); } catch (Exception e2) { }
                    }
                });
            }
        }, "KaminSystem");
        web.addJavascriptInterface(new Object() {
            @JavascriptInterface public void spielen(String liste, int nr) {
                Intent i = new Intent(MainActivity.this, RadioDienst.class).setAction(RadioDienst.SPIELEN).putExtra("liste", liste).putExtra("nr", nr);
                if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
            }
            @JavascriptInterface public void steuern(String was) {
                if (RadioDienst.nr < 0) return;
                startService(new Intent(MainActivity.this, RadioDienst.class).setAction(RadioDienst.STEUERN).putExtra("was", was));
            }
            @JavascriptInterface public String zustand() { return RadioDienst.nr + "," + RadioDienst.spielt; }
        }, "KaminRadio");
        radioBeobachter = () -> { if (web != null) web.evaluateJavascript("try{radioZustand(" + RadioDienst.nr + "," + RadioDienst.spielt + ")}catch(e){}", null); };
        RadioDienst.beobachter = radioBeobachter;
        setContentView(inhalt(web));
        vollbild();
    }

    /** Fuer den Startbildschirm (Heim): andere Szenen-Parameter und eine Huelle um die Szene. */
    protected String parameter() { return ""; }
    protected View inhalt(WebView w) { return w; }

    @SuppressWarnings("deprecation")
    private void vollbild() {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c = getWindow().getInsetsController();
            if (c != null) {
                c.hide(WindowInsets.Type.statusBars() | WindowInsets.Type.navigationBars());
                c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
            }
        } else {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
        }
    }

    @Override public void onWindowFocusChanged(boolean f) { super.onWindowFocusChanged(f); if (f) vollbild(); }
    @Override protected void onResume() { super.onResume(); RadioDienst.beobachter = radioBeobachter; if (web != null) radioBeobachter.run(); if (web != null) { web.onResume(); web.resumeTimers(); } if (musik != null) web.postDelayed(musik::start, 1500);
        // hoechstens alle 12 Stunden still nach Updates sehen
        if (updater != null && System.currentTimeMillis() - letzteSuche > 12 * 3600000L) { letzteSuche = System.currentTimeMillis(); web.postDelayed(() -> updater.suchen(true), 8000); } }
    @Override protected void onPause() { if (musik != null) musik.stop(); if (web != null) { web.onPause(); } super.onPause(); }
    @Override protected void onDestroy() { if (RadioDienst.beobachter == radioBeobachter) RadioDienst.beobachter = null; if (web != null) { web.destroy(); web = null; } super.onDestroy(); }
}
