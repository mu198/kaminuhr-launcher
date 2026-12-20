package de.mu1989.kaminuhr;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.util.List;

/** Zeigt an, was gerade laeuft (Spotify, Transistor, ...), ueber die Android-Mediensitzungen.
 *  Braucht einmalig "Zugriff auf Benachrichtigungen" fuer die Kaminuhr. */
final class Musik {
    private final Context ctx;
    private final WebView web;
    private final ComponentName horcher;
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private MediaSessionManager msm;
    private MediaController aktiv;
    private boolean laeuft;

    Musik(Context c, WebView w) {
        ctx = c; web = w;
        horcher = new ComponentName(c, KaminHorcher.class);
        w.addJavascriptInterface(new Bruecke(), "KaminApp");
    }

    static boolean erlaubt(Context c) {
        String s = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return s != null && s.contains(c.getPackageName());
    }

    void start() {
        if (laeuft) return;
        if (!erlaubt(ctx)) { js("musikBerechtigung(false)"); return; }
        try {
            msm = (MediaSessionManager) ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            msm.addOnActiveSessionsChangedListener(liste, horcher, haupt);
            laeuft = true;
            js("musikBerechtigung(true)");
            waehlen(msm.getActiveSessions(horcher));
        } catch (SecurityException e) { js("musikBerechtigung(false)"); }
    }

    void stop() {
        if (msm != null && laeuft) msm.removeOnActiveSessionsChangedListener(liste);
        if (aktiv != null) aktiv.unregisterCallback(cb);
        aktiv = null; laeuft = false;
    }

    private final MediaSessionManager.OnActiveSessionsChangedListener liste = this::waehlen;

    private void waehlen(List<MediaController> l) {
        MediaController neu = null;
        if (l != null) for (MediaController m : l) {
            if (ctx.getPackageName().equals(m.getPackageName())) continue; // eigenes Radio nicht doppelt anzeigen
            PlaybackState p = m.getPlaybackState();
            if (p != null && p.getState() == PlaybackState.STATE_PLAYING) { neu = m; break; }
            if (neu == null) neu = m;
        }
        if (aktiv != null && (neu == null || !aktiv.getSessionToken().equals(neu.getSessionToken()))) aktiv.unregisterCallback(cb);
        if (neu != null && (aktiv == null || !aktiv.getSessionToken().equals(neu.getSessionToken()))) neu.registerCallback(cb, haupt);
        aktiv = neu;
        senden();
    }

    private final MediaController.Callback cb = new MediaController.Callback() {
        @Override public void onMetadataChanged(MediaMetadata m) { senden(); }
        @Override public void onPlaybackStateChanged(PlaybackState s) { senden(); }
        @Override public void onSessionDestroyed() { aktiv = null; senden(); }
        @Override public void onAudioInfoChanged(MediaController.PlaybackInfo info) { senden(); }
    };

    private void senden() {
        try {
            JSONObject o = new JSONObject();
            if (aktiv == null) { js("jetztLaeuft(null)"); return; }
            MediaMetadata m = aktiv.getMetadata();
            PlaybackState p = aktiv.getPlaybackState();
            String pkg = aktiv.getPackageName();
            o.put("app", appName(pkg));
            o.put("paket", pkg);
            o.put("spielt", p != null && p.getState() == PlaybackState.STATE_PLAYING);
            MediaController.PlaybackInfo pi = aktiv.getPlaybackInfo();
            if (pi != null && pi.getMaxVolume() > 0) { o.put("laut", pi.getCurrentVolume()); o.put("lautMax", pi.getMaxVolume()); }
            if (m != null) {
                o.put("titel", text(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE));
                o.put("kuenstler", text(m, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE));
                o.put("album", text(m, MediaMetadata.METADATA_KEY_ALBUM, MediaMetadata.METADATA_KEY_DISPLAY_DESCRIPTION));
                Bitmap b = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
                if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
                if (b == null) b = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
                if (b != null) {
                    Bitmap k = Bitmap.createScaledBitmap(b, 192, Math.max(1, 192 * b.getHeight() / Math.max(1, b.getWidth())), true);
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    k.compress(Bitmap.CompressFormat.JPEG, 80, bos);
                    o.put("bild", "data:image/jpeg;base64," + Base64.encodeToString(bos.toByteArray(), Base64.NO_WRAP));
                }
            }
            js("jetztLaeuft(" + o + ")");
        } catch (Exception e) { /* nichts anzeigen */ }
    }

    private static String text(MediaMetadata m, String a, String b) {
        CharSequence s = m.getText(a);
        if (s == null || s.length() == 0) s = m.getText(b);
        return s == null ? "" : s.toString();
    }

    private String appName(String pkg) {
        try { PackageManager pm = ctx.getPackageManager(); return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString(); }
        catch (Exception e) { return pkg; }
    }

    private void js(String code) { haupt.post(() -> { if (web != null) web.evaluateJavascript("try{" + code + "}catch(e){}", null); }); }

    final class Bruecke {
        @JavascriptInterface public void steuern(String was) {
            haupt.post(() -> {
                if (aktiv == null) return;
                MediaController.TransportControls t = aktiv.getTransportControls();
                PlaybackState p = aktiv.getPlaybackState();
                switch (was) {
                    case "playpause": if (p != null && p.getState() == PlaybackState.STATE_PLAYING) t.pause(); else t.play(); break;
                    case "weiter": t.skipToNext(); break;
                    case "zurueck": t.skipToPrevious(); break;
                    case "lauter": aktiv.adjustVolume(AudioManager.ADJUST_RAISE, 0); haupt.postDelayed(Musik.this::senden, 150); break;
                    case "leiser": aktiv.adjustVolume(AudioManager.ADJUST_LOWER, 0); haupt.postDelayed(Musik.this::senden, 150); break;
                }
            });
        }
        @JavascriptInterface public void oeffnen() {
            haupt.post(() -> {
                if (aktiv == null) return;
                Intent i = ctx.getPackageManager().getLaunchIntentForPackage(aktiv.getPackageName());
                if (i != null) { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); ctx.startActivity(i); }
            });
        }
        @JavascriptInterface public void berechtigung() {
            haupt.post(() -> {
                Intent i = new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(i);
            });
        }
    }
}
