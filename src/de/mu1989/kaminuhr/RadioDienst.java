package de.mu1989.kaminuhr;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaMetadata;
import android.media.MediaPlayer;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import org.json.JSONArray;
import org.json.JSONObject;

/** Eingebautes Radio als Hintergrunddienst: spielt weiter bei gesperrtem Bildschirm,
 *  Steuerung ueber die Medien-Benachrichtigung und den Sperrbildschirm. */
public class RadioDienst extends Service {
    static final String SPIELEN = "spielen", STEUERN = "steuern";
    static Runnable beobachter;           // MainActivity meldet sich hier fuer Zustandsaenderungen an
    static JSONArray liste = new JSONArray();
    static int nr = -1;
    static boolean spielt;

    private MediaPlayer mp;
    private MediaSession ms;
    private AudioManager am;
    private AudioFocusRequest fokus;
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private int versuche;
    private boolean hatFokus, kurzWeg, imVordergrund;
    // EIN Fokus-Beobachter fuer die ganze Laufzeit: jede neue Anfrage mit neuem Beobachter
    // haette den alten mit AUDIOFOCUS_LOSS beendet (= Radio ging an und aus)
    private final AudioManager.OnAudioFocusChangeListener fokusBeobachter = f -> {
        if (f == AudioManager.AUDIOFOCUS_LOSS) { hatFokus = false; pause(); }
        else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) { if (mp != null && spielt) { try { mp.pause(); } catch (Exception e) { } kurzWeg = true; } }
        else if (f == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) { if (mp != null) try { mp.setVolume(0.3f, 0.3f); } catch (Exception e) { } }
        else if (f == AudioManager.AUDIOFOCUS_GAIN) {
            hatFokus = true;
            if (mp != null) { try { mp.setVolume(1f, 1f); if (kurzWeg && spielt) mp.start(); } catch (Exception e) { } }
            kurzWeg = false;
        }
    };

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        super.onCreate();
        am = (AudioManager) getSystemService(AUDIO_SERVICE);
        ms = new MediaSession(this, "Kaminuhr-Radio");
        ms.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { weiterSpielen(); }
            @Override public void onPause() { pause(); }
            @Override public void onStop() { beenden(); }
            @Override public void onSkipToNext() { wechseln(1); }
            @Override public void onSkipToPrevious() { wechseln(-1); }
        });
        ms.setActive(true);
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel k = new NotificationChannel("radio", "Radio", NotificationManager.IMPORTANCE_LOW);
            k.setShowBadge(false);
            ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(k);
        }
    }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        String a = i != null ? i.getAction() : null;
        if (SPIELEN.equals(a)) {
            try { liste = new JSONArray(i.getStringExtra("liste")); } catch (Exception e) { }
            nr = i.getIntExtra("nr", 0);
            starten();
        } else if (STEUERN.equals(a)) {
            String was = i.getStringExtra("was");
            if ("playpause".equals(was)) { if (spielt) pause(); else weiterSpielen(); }
            else if ("weiter".equals(was)) wechseln(1);
            else if ("zurueck".equals(was)) wechseln(-1);
            else if ("stopp".equals(was)) beenden();
        }
        return START_NOT_STICKY;
    }

    private JSONObject sender() { try { return liste.getJSONObject(nr); } catch (Exception e) { return null; } }

    private boolean fokusHolen() {
        if (hatFokus) return true;
        if (Build.VERSION.SDK_INT >= 26) {
            if (fokus == null) fokus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attr()).setOnAudioFocusChangeListener(fokusBeobachter).build();
            hatFokus = am.requestAudioFocus(fokus) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } else hatFokus = am.requestAudioFocus(fokusBeobachter, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return hatFokus;
    }

    private static AudioAttributes attr() { return new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build(); }

    private void starten() {
        JSONObject s = sender(); if (s == null) return;
        freigeben();
        fokusHolen();
        mp = new MediaPlayer();
        mp.setAudioAttributes(attr());
        mp.setWakeMode(this, PowerManager.PARTIAL_WAKE_LOCK);
        mp.setOnPreparedListener(p -> { versuche = 0; if (spielt) { p.start(); melden(); } });
        mp.setOnErrorListener((p, w, x) -> { neuVerbinden(); return true; });
        mp.setOnCompletionListener(p -> neuVerbinden());
        try { mp.setDataSource(s.optString("url")); mp.prepareAsync(); } catch (Exception e) { neuVerbinden(); }
        spielt = true;
        melden();
    }

    private boolean wartet;
    private void neuVerbinden() {
        if (wartet || !spielt) return;
        if (versuche++ > 5) { spielt = false; melden(); return; }
        wartet = true;
        haupt.postDelayed(() -> { wartet = false; if (spielt) starten(); }, 3000 + versuche * 2000L);
    }

    private void weiterSpielen() { if (mp == null) { starten(); return; } fokusHolen(); try { mp.start(); } catch (Exception e) { starten(); return; } spielt = true; melden(); }
    private void pause() { if (mp != null) try { mp.pause(); } catch (Exception e) { } spielt = false; melden(); }
    private void wechseln(int r) { if (liste.length() == 0) return; nr = (nr + r + liste.length()) % liste.length(); starten(); }

    private void beenden() {
        spielt = false; nr = -1; freigeben();
        if (Build.VERSION.SDK_INT >= 26 && fokus != null) am.abandonAudioFocusRequest(fokus); else am.abandonAudioFocus(fokusBeobachter);
        hatFokus = false; imVordergrund = false;
        melden();
        stopForeground(true); stopSelf();
    }

    private void freigeben() { if (mp != null) { try { mp.release(); } catch (Exception e) { } mp = null; } }

    private Bitmap bild(JSONObject s) {
        Bitmap b = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888); Canvas c = new Canvas(b);
        try { c.drawColor(Color.parseColor(s.optString("farbe", "#3a2418"))); } catch (Exception e) { c.drawColor(Color.DKGRAY); }
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setColor(Color.WHITE); p.setTextAlign(Paint.Align.CENTER); p.setFakeBoldText(true);
        String k = s.optString("kurz", "R"); p.setTextSize(k.length() > 3 ? 64 : 84);
        c.drawText(k, 128, 128 - (p.descent() + p.ascent()) / 2, p); return b;
    }

    private PendingIntent aktion(String was, int code) {
        Intent i = new Intent(this, RadioDienst.class).setAction(STEUERN).putExtra("was", was);
        return PendingIntent.getService(this, code, i, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
    }

    @SuppressWarnings("deprecation")
    private void melden() {
        JSONObject s = sender();
        if (s != null) {
            Bitmap b = bild(s);
            ms.setMetadata(new MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, s.optString("name"))
                .putString(MediaMetadata.METADATA_KEY_ARTIST, s.optString("info").replace(" · nur in der Weihnachtszeit", ""))
                .putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, b).build());
            ms.setPlaybackState(new PlaybackState.Builder()
                .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP)
                .setState(spielt ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f).build());
            Intent auf = getPackageManager().getLaunchIntentForPackage(getPackageName());
            PendingIntent oeffnen = auf == null ? null : PendingIntent.getActivity(this, 9, auf, PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 23 ? PendingIntent.FLAG_IMMUTABLE : 0));
            Notification.Builder nb = Build.VERSION.SDK_INT >= 26 ? new Notification.Builder(this, "radio") : new Notification.Builder(this);
            nb.setSmallIcon(android.R.drawable.ic_media_play).setLargeIcon(b)
              .setContentTitle(s.optString("name")).setContentText("Radio · live")
              .setVisibility(Notification.VISIBILITY_PUBLIC).setOngoing(spielt).setShowWhen(false).setContentIntent(oeffnen)
              .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous, "Zurück", aktion("zurueck", 1)).build())
              .addAction(new Notification.Action.Builder(spielt ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play, spielt ? "Pause" : "Abspielen", aktion("playpause", 2)).build())
              .addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next, "Weiter", aktion("weiter", 3)).build())
              .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel, "Aus", aktion("stopp", 4)).build())
              .setStyle(new Notification.MediaStyle().setMediaSession(ms.getSessionToken()).setShowActionsInCompactView(0, 1, 2));
            Notification n = nb.build();
            // nur einmal in den Vordergrund, danach nur die Benachrichtigung aktualisieren
            if (!imVordergrund) { if (Build.VERSION.SDK_INT >= 29) startForeground(42, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK); else startForeground(42, n); imVordergrund = true; }
            else ((NotificationManager) getSystemService(NOTIFICATION_SERVICE)).notify(42, n);
        }
        if (beobachter != null) haupt.post(beobachter);
    }

    @Override public void onDestroy() { freigeben(); ms.release(); spielt = false; if (beobachter != null) haupt.post(beobachter); super.onDestroy(); }
}
