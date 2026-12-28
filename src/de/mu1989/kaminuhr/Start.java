package de.mu1989.kaminuhr;

import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Startbildschirm (HOME): die Kamin-Szene ueber den ganzen Bildschirm, davor schwebend eine Leiste mit bis zu 5 Apps,
 *  Seite 2 fuer weitere Apps, Einstellungen fuers Personal hinter einer PIN.
 *  Bewusst ruhig: keine Toene, kein Blinken, keine ploetzlichen Fenster fuer die Bewohner. */
public class Start extends MainActivity {
    static final String RADIO = "kaminuhr:radio";
    static final int MAX1 = 6;
    /** Platz je Seite 2 und 3: so viele Apps, wie auf den Bildschirm passen (mindestens 12, hoechstens 36). */
    private int max2() {
        android.util.DisplayMetrics m = getResources().getDisplayMetrics();
        int spalten = Math.max(3, Math.min(8, m.widthPixels / dp(150)));
        int zeilen = Math.max(1, (m.heightPixels - dp(230)) / (dp(118) + dp(12)));
        return Math.max(12, Math.min(36, spalten * zeilen));
    }
    static final long SEITE2_ZU = 5 * 60000L, EINST_ZU = 2 * 60000L;
    static final int HOLZ = 0xFF1B110B, CREME = 0xFFFFE9CC, RAND = 0x38FFE2BF;

    /** Ein Eintrag: App (Paket/Aktivitaet) oder das eingebaute Radio. ort: s1, s2 oder aus. */
    static final class Eintrag { String k, name, ort; Eintrag(String k, String n, String o) { this.k = k; name = n; ort = o; } }

    private final Handler haupt = new Handler(Looper.getMainLooper());
    private SharedPreferences prefs;
    private final List<Eintrag> liste = new ArrayList<>();
    private final Map<String, ResolveInfo> installiert = new HashMap<>();
    private final Map<String, Drawable> symbole = new HashMap<>();
    private FrameLayout wurzel;
    private LinearLayout spalte;
    private LinearLayout kacheln;
    private View unten;
    private TextView personal;
    private View seite2, pin, einst;
    private String updateText = "";
    private boolean updateDa;
    private boolean hoch;
    private float px; // Bezugsgroesse: Bildschirmhoehe in Pixeln

    private final Runnable seite2Zu = () -> zeige(seite2, false);
    private final Runnable einstZu = () -> { zeige(einst, false); kachelnBauen(); };

    private final BroadcastReceiver paketeAenderung = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { abgleichen(); kachelnBauen(); }
    };

    @Override protected String parameter() { return "?start=1"; }

    @Override protected void onCreate(Bundle b) {
        prefs = getSharedPreferences("start", MODE_PRIVATE);
        super.onCreate(b);
        web.addJavascriptInterface(new Object() {
            /** Heutige Gerichte, eins je Zeile, leer wenn ausgeschaltet oder nichts eingetragen. */
            @JavascriptInterface public String speiseplan() { return prefs.getBoolean("speise", false) ? gerichte(tag(0)) : ""; }
            @JavascriptInterface public void vollbild(boolean an) { haupt.post(() -> vollbildSetzen(an)); }
            /** Tagesplan des Heims (Zeilen „12:00 Mittagessen“), leer wenn ausgeschaltet. */
            @JavascriptInterface public String tagesplan() { return prefs.getBoolean("plan", false) ? prefs.getString("planText", "") : ""; }
            @JavascriptInterface public boolean nacht() { return istNacht(); }
            @JavascriptInterface public void update(String text, boolean neu) {
                haupt.post(() -> { updateText = text; if (neu) updateDa = true; personalText(); if (einst != null && einst.getVisibility() == View.VISIBLE) einstellungenBauen(); });
            }
        }, "KaminStart");
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_PACKAGE_ADDED); f.addAction(Intent.ACTION_PACKAGE_REMOVED); f.addAction(Intent.ACTION_PACKAGE_CHANGED);
        f.addDataScheme("package");
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(paketeAenderung, f, Context.RECEIVER_NOT_EXPORTED); else registerReceiver(paketeAenderung, f);
        abgleichen();
        kachelnBauen();
        fotos = new Fotoschau(this, wurzel);
        haupt.post(ticker);
    }

    // ---------- Aufbau ----------
    @Override protected View inhalt(WebView w) {
        Configuration c = getResources().getConfiguration();
        hoch = c.orientation == Configuration.ORIENTATION_PORTRAIT;
        px = getResources().getDisplayMetrics().heightPixels;
        float breite = getResources().getDisplayMetrics().widthPixels;
        wurzel = new FrameLayout(this);
        wurzel.setBackgroundColor(HOLZ);
        // Szene ueber den ganzen Bildschirm
        wurzel.addView(w, new FrameLayout.LayoutParams(-1, -1));
        // davor schwebend: Leiste mit den Apps, wie das Dock eines normalen Tablets
        kacheln = new LinearLayout(this);
        kacheln.setOrientation(LinearLayout.VERTICAL);
        kacheln.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0x99140C08); bg.setCornerRadius(dp(26)); bg.setStroke(Math.max(1, dp(1)), 0x30FFE2BF);
        kacheln.setBackground(bg);
        kacheln.setPadding(dp(6), dp(8), dp(6), dp(8));
        // hochkant am rechten Rand, senkrecht mittig
        FrameLayout.LayoutParams dp = new FrameLayout.LayoutParams(-2, -2, Gravity.END | Gravity.CENTER_VERTICAL);
        dp.rightMargin = dp(18);
        unten = kacheln;
        wurzel.addView(kacheln, dp);

        personal = new TextView(this);
        personal.setTextColor(0x61FFE2BF);
        personal.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(px * .018f, dp(12)));
        personal.setPadding(dp(16), dp(10), dp(12), dp(6));
        personal.setOnClickListener(v -> personalOeffnen());
        personalText();
        // oben rechts, damit es der Leiste am rechten Rand nicht im Weg ist
        wurzel.addView(personal, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END));
        return wurzel;
    }

    private void personalText() { if (personal != null) personal.setText(updateDa ? "Personal · Update" : "Personal"); }

    /** Ein App-Symbol in normaler Groesse mit Namen darunter (Leiste und Seite 2). */
    private View appSymbol(String text, Drawable bild, View.OnClickListener klick) { return appSymbol(text, bild, klick, 60); }
    private View appSymbol(String text, Drawable bild, View.OnClickListener klick, int symbolDp) {
        LinearLayout k = new LinearLayout(this);
        k.setOrientation(LinearLayout.VERTICAL);
        k.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        GradientDrawable a = new GradientDrawable(); a.setColor(0x33FFE2BF); a.setCornerRadius(dp(16));
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, a);
        s.addState(new int[] {}, new GradientDrawable());
        k.setBackground(s);
        k.setPadding(dp(6), dp(8), dp(6), dp(6));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(bild);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        k.addView(iv, new LinearLayout.LayoutParams(dp(symbolDp), dp(symbolDp)));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(0xFFFFF8EC);
        t.setTextSize(16);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        t.setShadowLayer(dp(3), 0, dp(1), 0xCC000000);
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2); tp.topMargin = dp(6);
        k.addView(t, tp);
        k.setOnClickListener(klick);
        k.setContentDescription(text);
        return k;
    }

    // ---------- Extras (alle unter „Personal“ abschaltbar, anfangs aus) ----------
    private Fotoschau fotos;
    private boolean vorne, warNacht;

    /** Nachtmodus: zwischen nachtVon und nachtBis Uhr. */
    private boolean istNacht() {
        if (prefs == null || !prefs.getBoolean("nacht", false)) return false;
        int h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        int von = prefs.getInt("nachtVon", 21), bis = prefs.getInt("nachtBis", 7);
        return von > bis ? (h >= von || h < bis) : (h >= von && h < bis);
    }

    /** Einmal pro Minute: Nachtmodus umschalten, Fotos ab und zu neu laden. */
    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            boolean n = istNacht();
            if (n != warNacht) {
                warNacht = n;
                if (n) {
                    // abends leiser: Lautstaerke hoechstens auf den Nachtwert senken, nie anheben
                    android.media.AudioManager am = (android.media.AudioManager) getSystemService(AUDIO_SERVICE);
                    int max = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC);
                    int ziel = Math.round(max * prefs.getInt("nachtLaut", 30) / 100f);
                    if (am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC) > ziel) am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, ziel, 0);
                }
                if (web != null) web.evaluateJavascript("try{startExtras()}catch(e){}", null);
            }
            // nur solange die Leiste zu sehen ist, sonst holt der Minutentakt die ausgeblendete Leiste zurueck
            if (kacheln != null && !leistenWeg) kacheln.setAlpha(leistenDeckkraft());
            if (fotos != null && prefs.getBoolean("fotos", false)) fotos.auffrischen(prefs.getString("fotoLink", ""), null);
            haupt.postDelayed(this, 60000);
        }
    };

    /** Fotoschau starten, wenn so lange niemand den Bildschirm beruehrt hat. */
    private final Runnable fotoStart = () -> {
        if (fotos == null || !vorne || !prefs.getBoolean("fotos", false)) return;
        if (offen(seite2) || offen(einst) || offen(pin)) { fotoWecker(); return; }
        fotos.zeigen();
    };
    private void fotoWecker() {
        haupt.removeCallbacks(fotoStart);
        if (prefs.getBoolean("fotos", false)) haupt.postDelayed(fotoStart, prefs.getInt("fotoMin", 5) * 60000L);
    }

    @Override protected void onPause() { vorne = false; haupt.removeCallbacks(fotoStart); haupt.removeCallbacks(leistenAus); if (fotos != null) fotos.beenden(); super.onPause(); }

    private void vollbildSetzen(boolean an) {
        unten.setVisibility(an ? View.GONE : View.VISIBLE);
        personal.setVisibility(an ? View.GONE : View.VISIBLE);
    }

    /** Handy-Breite: weniger als 520 dp (z. B. Huawei Mate 20 lite hochkant mit 360 dp) */
    private boolean schmal() { android.util.DisplayMetrics m = getResources().getDisplayMetrics(); return m.widthPixels / m.density < 520; }
    private int dp(float d) { return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, d, getResources().getDisplayMetrics()); }

    // ---------- Apps und Einstellungen ----------
    private void laden() {
        liste.clear();
        try {
            JSONArray a = new JSONArray(prefs.getString("apps", "[]"));
            for (int i = 0; i < a.length(); i++) { JSONObject o = a.getJSONObject(i); liste.add(new Eintrag(o.getString("k"), o.getString("n"), o.getString("o"))); }
        } catch (Exception e) { liste.clear(); }
    }

    private void speichern() {
        JSONArray a = new JSONArray();
        try { for (Eintrag e : liste) a.put(new JSONObject().put("k", e.k).put("n", e.name).put("o", e.ort)); } catch (Exception e) { }
        prefs.edit().putString("apps", a.toString()).apply();
    }

    /** Liste fuers Personal: Leiste, Seite 2, Seite 3 in ihrer gezogenen Reihenfolge, ausgeblendete Apps unten nach dem Alphabet */
    private void ordnen() {
        final java.text.Collator abc = java.text.Collator.getInstance(java.util.Locale.GERMAN);
        abc.setStrength(java.text.Collator.SECONDARY);
        List<Eintrag> vorher = new ArrayList<>(liste);
        java.util.Collections.sort(liste, (x, y) -> {
            int a = rang(x.ort), b = rang(y.ort);
            if (a != b) return a - b;
            return a == 3 ? abc.compare(x.name, y.name) : 0; // stabil: gezogene Reihenfolge bleibt
        });
        if (!vorher.equals(liste)) speichern();
    }
    private static int rang(String ort) { return ort.equals("s1") ? 0 : ort.equals("s2") ? 1 : ort.equals("s3") ? 2 : 3; }
    private int anzahl(String ort) { int n = 0; for (Eintrag e : liste) if (e.ort.equals(ort)) n++; return n; }

    /** Installierte Apps mit der gespeicherten Liste abgleichen: neue kommen (falls erlaubt) auf Seite 2, geloeschte verschwinden. */
    private void abgleichen() {
        laden();
        boolean erst = !prefs.contains("apps");
        boolean auto = prefs.getBoolean("auto", true);
        installiert.clear(); symbole.clear();
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            if (r.activityInfo.packageName.equals(getPackageName())) continue;
            installiert.put(r.activityInfo.packageName + "/" + r.activityInfo.name, r);
        }
        List<Eintrag> neu = new ArrayList<>();
        boolean radio = false;
        for (Eintrag e : liste) {
            if (e.k.equals(RADIO)) { radio = true; neu.add(e); }
            else if (installiert.containsKey(e.k)) neu.add(e);
        }
        liste.clear(); liste.addAll(neu);
        if (!radio) liste.add(0, new Eintrag(RADIO, "Radio", erst ? "s1" : "aus"));
        for (Map.Entry<String, ResolveInfo> m : installiert.entrySet()) {
            boolean bekannt = false;
            for (Eintrag e : liste) if (e.k.equals(m.getKey())) { bekannt = true; break; }
            if (bekannt) continue;
            ApplicationInfo ai = m.getValue().activityInfo.applicationInfo;
            boolean system = (ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0 && (ai.flags & ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0;
            String ort = !auto || system ? "aus" : anzahl("s2") < max2() ? "s2" : anzahl("s3") < max2() ? "s3" : "aus";
            liste.add(new Eintrag(m.getKey(), String.valueOf(m.getValue().loadLabel(pm)), ort));
        }
        speichern();
    }

    private Drawable symbol(Eintrag e) {
        if (e.k.equals(RADIO)) return new Zeichen(0xFFC0601A, true);
        Drawable d = symbole.get(e.k);
        if (d == null) { ResolveInfo r = installiert.get(e.k); if (r != null) { d = r.loadIcon(getPackageManager()); symbole.put(e.k, d); } }
        return d;
    }

    private void oeffnen(Eintrag e) {
        if (e.k.equals(RADIO)) { zeige(seite2, false); web.evaluateJavascript("try{radioWaehlen()}catch(e){}", null); return; }
        ResolveInfo r = installiert.get(e.k);
        if (r == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(new ComponentName(r.activityInfo.packageName, r.activityInfo.name))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
            startActivity(i);
        } catch (Exception x) { }
    }

    // ---------- Leiste ----------
    private void kachelnBauen() {
        if (kacheln == null) return;
        kacheln.removeAllViews();
        List<Eintrag> s1 = new ArrayList<>(), s2 = new ArrayList<>();
        for (Eintrag e : liste) { if (e.ort.equals("s1") && s1.size() < MAX1) s1.add(e); if (e.ort.equals("s2") || e.ort.equals("s3")) s2.add(e); }
        // Symbolgroesse so, dass alle Eintraege uebereinander auf den Bildschirm passen (hoechstens 60 dp)
        int n = s1.size() + (s2.isEmpty() ? 0 : 1);
        float dichte = getResources().getDisplayMetrics().density;
        int hoehe = (int) (getResources().getDisplayMetrics().heightPixels / dichte) - 40 - 16;
        int sym = Math.max(36, Math.min(60, n > 0 ? hoehe / n - 44 : 60));
        for (Eintrag e : s1) kacheln.addView(appSymbol(e.name, symbol(e), v -> oeffnen(e), sym), new LinearLayout.LayoutParams(dp(96), -2));
        if (!s2.isEmpty()) kacheln.addView(appSymbol("Mehr", new Zeichen(0xFF7A5A3A, false), v -> seite2Zeigen(anzahl("s2") > 0 ? 2 : 3), sym), new LinearLayout.LayoutParams(dp(96), -2));
        kacheln.setVisibility(kacheln.getChildCount() == 0 ? View.GONE : View.VISIBLE);
        if (seite2 != null) { wurzel.removeView(seite2); seite2 = null; }
    }

    // ---------- Seite 2 ----------
    /** Seite 2 oder 3: weitere Apps in normaler Groesse, ueber dem leicht durchscheinenden Kamin. */
    private void seite2Zeigen(int nr) {
        if (seite2 != null) { wurzel.removeView(seite2); seite2 = null; }
        String ort = "s" + nr;
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(0xF2140C08); // Kamin schimmert nur noch leicht durch
        int r = (int) (px * .04f);
        l.setPadding(r, r, r, r);
        l.setClickable(true);
        l.addView(titel(anzahl("s3") > 0 ? "Weitere Apps · Seite " + nr : "Weitere Apps"), new LinearLayout.LayoutParams(-1, -2));
        Raster g = new Raster(this);
        int breite = getResources().getDisplayMetrics().widthPixels;
        g.spalten = Math.max(3, Math.min(8, breite / dp(150))); g.abstand = dp(12);
        g.zelle = Math.min(dp(118), (breite - 2 * r - (g.spalten - 1) * g.abstand) / g.spalten);
        g.setPadding(0, dp(24), 0, dp(24));
        for (Eintrag e : liste) if (e.ort.equals(ort) && g.getChildCount() < max2()) g.addView(appSymbol(e.name, symbol(e), v -> { zeige(seite2, false); oeffnen(e); }));
        l.addView(g, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout unten2 = new LinearLayout(this); unten2.setGravity(Gravity.CENTER);
        final boolean eng = schmal(); if (eng) unten2.setOrientation(LinearLayout.VERTICAL); // Handy: Knoepfe untereinander
        if (nr == 3 && anzahl("s2") > 0) { Button b = knopf("‹ Seite 2", false); b.setOnClickListener(v -> seite2Zeigen(2)); unten2.addView(b); }
        Button z = knopf("Zurück zum Kamin", true);
        z.setOnClickListener(v -> zeige(seite2, false));
        LinearLayout.LayoutParams zp = eng ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(-2, -2);
        if (eng) zp.topMargin = dp(6); else { zp.leftMargin = dp(16); zp.rightMargin = dp(16); }
        unten2.addView(z, zp);
        if (nr == 2 && anzahl("s3") > 0) { Button b = knopf("Seite 3 ›", false); b.setOnClickListener(v -> seite2Zeigen(3)); unten2.addView(b); }
        // gut sichtbarer Zugang fuer das Personal (fragt die PIN ab)
        Button pers = knopf(updateDa ? "Personal · Update" : "Personal", false);
        pers.setOnClickListener(v -> { zeige(seite2, false); personalOeffnen(); });
        LinearLayout.LayoutParams pp = eng ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(-2, -2);
        if (eng) pp.topMargin = dp(6); else pp.leftMargin = dp(40);
        unten2.addView(pers, pp);
        l.addView(unten2, new LinearLayout.LayoutParams(-1, -2));
        seite2 = l;
        wurzel.addView(l, new FrameLayout.LayoutParams(-1, -1));
        l.setAlpha(1f); l.setVisibility(View.VISIBLE);
        if (nr == 2 || anzahl("s2") == 0) { l.setAlpha(0f); l.animate().alpha(1f).setDuration(350).start(); }
        haupt.removeCallbacks(seite2Zu); haupt.postDelayed(seite2Zu, SEITE2_ZU);
    }

    // ---------- PIN ----------
    private String eingabe = "";
    private TextView punkte, pinHinweis;

    static final int TABLET_PIN = 41;

    /** Hat das Tablet eine Bildschirmsperre, fragt Android dessen PIN ab; sonst die eigene PIN des Launchers. */
    private boolean tabletGesperrt() {
        KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
        return km != null && km.isDeviceSecure();
    }

    private void personalOeffnen() {
        if (tabletGesperrt()) {
            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
            @SuppressWarnings("deprecation")
            Intent i = km.createConfirmDeviceCredentialIntent("Einstellungen fürs Personal", "Bitte die PIN des Tablets eingeben.");
            if (i != null) { try { startActivityForResult(i, TABLET_PIN); return; } catch (Exception e) { } }
        }
        pinZeigen();
    }

    @Override protected void onActivityResult(int code, int ergebnis, Intent daten) {
        super.onActivityResult(code, ergebnis, daten);
        if (code == TABLET_PIN && ergebnis == RESULT_OK) haupt.post(this::einstellungenZeigen);
    }

    private void pinZeigen() {
        if (pin == null) {
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL); l.setGravity(Gravity.CENTER);
            l.setBackgroundColor(0xF5140C08); l.setClickable(true);
            l.addView(titel("PIN für das Personal"));
            punkte = new TextView(this); punkte.setTextColor(CREME); punkte.setTextSize(TypedValue.COMPLEX_UNIT_PX, px * .05f); punkte.setGravity(Gravity.CENTER);
            l.addView(punkte);
            pinHinweis = new TextView(this); pinHinweis.setTextColor(CREME); pinHinweis.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(px * .024f, dp(13))); pinHinweis.setGravity(Gravity.CENTER);
            l.addView(pinHinweis);
            Raster t = new Raster(this); t.spalten = 3; t.abstand = (int) (px * .016f);
            String[] tasten = { "1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫" };
            for (String s : tasten) {
                if (s.isEmpty()) { t.addView(new View(this)); continue; }
                Button b = knopf(s, false);
                b.setTextSize(TypedValue.COMPLEX_UNIT_PX, px * .04f);
                b.setOnClickListener(v -> pinTaste(s));
                t.addView(b);
            }
            int seite = (int) Math.max(px * .1f, dp(48));
            l.addView(t, new LinearLayout.LayoutParams(seite * 3 + t.abstand * 2, seite * 4 + t.abstand * 3));
            Button ab = knopf("Abbrechen", false);
            ab.setOnClickListener(v -> zeige(pin, false));
            LinearLayout.LayoutParams ap = new LinearLayout.LayoutParams(-2, -2); ap.topMargin = (int) (px * .03f);
            l.addView(ab, ap);
            android.widget.ScrollView sv = new android.widget.ScrollView(this); sv.setFillViewport(true);
            sv.setBackgroundColor(0xF5140C08); sv.setClickable(true);
            sv.addView(l, new FrameLayout.LayoutParams(-1, -2));
            pin = sv;
            wurzel.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        }
        eingabe = ""; punkteZeigen(); pinHinweis.setText("");
        zeige(pin, true);
    }

    private void punkteZeigen() { StringBuilder s = new StringBuilder(); for (int i = 0; i < 4; i++) s.append(i < eingabe.length() ? "● " : "○ "); punkte.setText(s.toString().trim()); }

    private void pinTaste(String s) {
        eingabe = s.equals("⌫") ? (eingabe.isEmpty() ? "" : eingabe.substring(0, eingabe.length() - 1)) : (eingabe.length() < 4 ? eingabe + s : eingabe);
        punkteZeigen();
        if (eingabe.length() == 4) {
            if (eingabe.equals(prefs.getString("pin", "1234"))) { zeige(pin, false); einstellungenZeigen(); }
            else { pinHinweis.setText("Die PIN stimmt nicht. Bitte noch einmal."); eingabe = ""; haupt.postDelayed(this::punkteZeigen, 400); }
        }
    }

    // ---------- Einstellungen fuers Personal ----------
    private LinearLayout einstInhalt;

    private void einstellungenZeigen() {
        if (einst == null) {
            ScrollView sv = new ScrollView(this);
            sv.setBackgroundColor(0xFF160D08); sv.setClickable(true);
            einstInhalt = new LinearLayout(this);
            einstInhalt.setOrientation(LinearLayout.VERTICAL);
            int r = dp(20); einstInhalt.setPadding(r, r, r, r);
            sv.addView(einstInhalt);
            einst = sv;
            wurzel.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        }
        einstellungenBauen();
        zeige(einst, true);
        weckerEinst();
    }

    private void weckerEinst() { haupt.removeCallbacks(einstZu); haupt.postDelayed(einstZu, EINST_ZU); }

    private void einstellungenBauen() {
        LinearLayout l = einstInhalt;
        l.removeAllViews();
        LinearLayout kopf = new LinearLayout(this); kopf.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = titel("Einstellungen fürs Personal"); t.setGravity(Gravity.START);
        kopf.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        Button fertig = knopf("Fertig", true);
        fertig.setOnClickListener(v -> { zeige(einst, false); kachelnBauen(); });
        kopf.addView(fertig);
        l.addView(kopf);

        // Update
        LinearLayout up = zeile();
        TextView ut = text(updateText.isEmpty() ? "Version " + version() : updateText + "  (installiert: " + version() + ")");
        up.addView(ut, new LinearLayout.LayoutParams(0, -2, 1));
        Button such = knopf("Nach Update suchen", false);
        such.setOnClickListener(v -> { updateText = "Suche nach Updates …"; einstellungenBauen(); updater.suchen(false); });
        up.addView(such);
        if (updateDa) {
            Button inst = knopf("Update installieren", true);
            inst.setOnClickListener(v -> { updater.installieren(); });
            up.addView(inst);
        }
        l.addView(up);

        l.addView(ueberschrift("Apps für die Bewohner: Leiste " + anzahl("s1") + " von " + MAX1 + ", Seite 2 " + anzahl("s2") + " von " + max2() + ", Seite 3 " + anzahl("s3") + " von " + max2() + ". Name frei wählbar."));
        l.addView(text("Reihenfolge ändern: das Zeichen ≡ rechts festhalten und die App nach oben oder unten ziehen."));
        zeilen.clear();
        ordnen();
        for (int i = 0; i < liste.size(); i++) { View z = appZeile(i); zeilen.add(z); l.addView(z); }

        l.addView(ueberschrift("Weiteres"));
        CheckBox auto = new CheckBox(this);
        auto.setText("Neu installierte Apps von selbst auf Seite 2");
        auto.setTextColor(CREME); auto.setTextSize(18);
        auto.setChecked(prefs.getBoolean("auto", true));
        auto.setOnCheckedChangeListener((b, an) -> prefs.edit().putBoolean("auto", an).apply());
        l.addView(auto);
        extrasEinstellungen(l);
        l.addView(ueberschrift("Sonstiges"));
        l.addView(aktion("Ort für das Wetter", () -> { zeige(einst, false); kachelnBauen(); web.evaluateJavascript("try{ortWaehlen()}catch(e){}", null); }));
        l.addView(aktion("Musik-Anzeige erlauben (Zugriff auf Benachrichtigungen)", () -> starte(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        if (!tabletGesperrt()) l.addView(aktion("PIN ändern (gilt nur, solange das Tablet keine eigene Bildschirmsperre hat)", this::pinAendern));
        l.addView(aktion("Alle Apps", this::alleApps));
        l.addView(aktion("Android-Einstellungen", () -> starte(new Intent(Settings.ACTION_SETTINGS))));
        l.addView(aktion("Anderen Startbildschirm wählen", () -> starte(new Intent(Settings.ACTION_HOME_SETTINGS))));
        l.addView(text("Schließt sich nach 2 Minuten ohne Eingabe von selbst."));
    }

    private CheckBox schalter(String text, String key) {
        CheckBox c = new CheckBox(this);
        c.setText(text); c.setTextColor(CREME); c.setTextSize(18);
        c.setChecked(prefs.getBoolean(key, false));
        return c;
    }

    private EditText feld(String wert, String hinweis, boolean mehrzeilig) {
        EditText e = new EditText(this);
        e.setText(wert); e.setHint(hinweis); e.setHintTextColor(0x80FFE9CC); e.setTextColor(0xFFFFF3E2); e.setTextSize(17);
        if (mehrzeilig) { e.setMinLines(3); e.setGravity(Gravity.TOP | Gravity.START); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE); }
        else { e.setSingleLine(true); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI); }
        return e;
    }

    /** Knopf, der durch feste Werte weiterschaltet (z. B. 19, 20, 21 … Uhr). */
    private Button wahl(String vor, String nach, String key, int[] werte, int standard, Runnable danach) {
        Button b = knopf("", false);
        Runnable beschriften = () -> b.setText(vor + prefs.getInt(key, standard) + nach);
        beschriften.run();
        b.setOnClickListener(v -> {
            int jetzt = prefs.getInt(key, standard), i = 0;
            while (i < werte.length && werte[i] != jetzt) i++;
            prefs.edit().putInt(key, werte[(i + 1) % werte.length]).apply();
            beschriften.run(); if (danach != null) danach.run();
        });
        return b;
    }

    // ---- Speiseplan: je Tag ein oder zwei Gerichte, gespeichert unter speise.<Datum>.<1|2> ----
    static final int SPEISE_TAGE = 14;
    /** Heute plus so viele Tage. */
    private static java.util.Date tag(int plus) { java.util.Calendar c = java.util.Calendar.getInstance(); c.add(java.util.Calendar.DAY_OF_MONTH, plus); return c.getTime(); }
    private static String speiseKey(java.util.Date tag) { return "speise." + new java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(tag); }
    private static String speiseKey(java.util.Date tag, int nr) { return speiseKey(tag) + "." + nr; }
    private String gerichte(java.util.Date tag) {
        String a = prefs.getString(speiseKey(tag, 1), ""), b = prefs.getString(speiseKey(tag, 2), "");
        return a.isEmpty() ? b : b.isEmpty() ? a : a + "\n" + b;
    }
    /** Eintraege vergangener Tage loeschen. */
    private void speisenAufraeumen() {
        String heute = speiseKey(tag(0));
        SharedPreferences.Editor ed = prefs.edit();
        for (String k : prefs.getAll().keySet()) if (k.startsWith("speise.") && k.compareTo(heute) < 0) ed.remove(k);
        ed.apply();
    }
    private void extrasNeu() { if (web != null) web.evaluateJavascript("try{startExtras()}catch(e){}", null); }

    private void speiseplanEinstellungen(LinearLayout l) {
        CheckBox an = schalter("Speiseplan unter der Uhr (täglich ein oder zwei Gerichte)", "speise");
        l.addView(an);
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL); b.setPadding(dp(32), 0, 0, dp(8));
        b.addView(text("Für heute und die nächsten 13 Tage. Gibt es nur ein Gericht, bleibt das zweite Feld leer. Zu sehen ist das Essen des Tages bis 14 Uhr, vergangene Tage verschwinden von selbst."));
        speisenAufraeumen();
        java.text.SimpleDateFormat form = new java.text.SimpleDateFormat("EEEE, d. MMMM", java.util.Locale.GERMAN);
        for (int i = 0; i < SPEISE_TAGE; i++) {
            java.util.Date tag = tag(i);
            TextView kopf = text((i == 0 ? "Heute, " : i == 1 ? "Morgen, " : "") + form.format(tag));
            kopf.setPadding(0, dp(12), 0, 0);
            b.addView(kopf);
            LinearLayout z = new LinearLayout(this);
            boolean eng = schmal(); if (eng) z.setOrientation(LinearLayout.VERTICAL);
            for (int nr = 1; nr <= 2; nr++) {
                String key = speiseKey(tag, nr);
                EditText f = feld(prefs.getString(key, ""), nr == 1 ? "Gericht 1" : "Gericht 2 (falls vorhanden)", false);
                f.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
                f.addTextChangedListener(new TextWatcher() {
                    public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
                    public void onTextChanged(CharSequence a, int b, int c, int d) { }
                    public void afterTextChanged(Editable e) { prefs.edit().putString(key, e.toString().trim()).apply(); weckerEinst(); extrasNeu(); }
                });
                z.addView(f, eng ? new LinearLayout.LayoutParams(-1, -2) : new LinearLayout.LayoutParams(0, -2, 1));
            }
            b.addView(z);
        }
        b.setVisibility(an.isChecked() ? View.VISIBLE : View.GONE);
        l.addView(b);
        an.setOnCheckedChangeListener((c, ja) -> { prefs.edit().putBoolean("speise", ja).apply(); b.setVisibility(ja ? View.VISIBLE : View.GONE); extrasNeu(); });
    }

    private void extrasEinstellungen(LinearLayout l) {
        l.addView(ueberschrift("Extras (jedes einzeln abschaltbar)"));

        // Leisten ausblenden, damit Kamin und Tiere frei stehen
        CheckBox ab = schalter("App-Leiste und Radio nach 1 Minute ohne Berührung ausblenden", "ausblenden");
        ab.setChecked(prefs.getBoolean("ausblenden", true));
        ab.setOnCheckedChangeListener((b, an) -> { prefs.edit().putBoolean("ausblenden", an).apply(); leistenZeigen(); });
        l.addView(ab);
        TextView abt = text("Die Uhr und die Schrift bleiben stehen. Die erste Berührung holt die Leisten nur zurück und startet nichts. Das Radio spielt weiter.");
        abt.setPadding(dp(32), 0, 0, dp(8)); abt.setAlpha(.75f); l.addView(abt);

        // Familien-Fotoschau
        CheckBox fs = schalter("Fotoschau, wenn niemand den Bildschirm benutzt", "fotos");
        l.addView(fs);
        LinearLayout fb = new LinearLayout(this); fb.setOrientation(LinearLayout.VERTICAL); fb.setPadding(dp(32), 0, 0, dp(8));
        fb.addView(text("Fotos kommen aus einem Nextcloud-Ordner, den Angehörige befüllen. Dafür im Ordner „Teilen“ > „Link teilen“ wählen (ohne Passwort) und den Link hier eintragen. Eine Berührung beendet die Fotoschau."));
        EditText link = feld(prefs.getString("fotoLink", ""), "https://cloud.beispiel.de/s/AbC123", false);
        link.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
            public void onTextChanged(CharSequence a, int b, int c, int d) { }
            public void afterTextChanged(Editable e) { prefs.edit().putString("fotoLink", e.toString().trim()).apply(); weckerEinst(); }
        });
        fb.addView(link);
        TextView fstatus = text(fotos == null || fotos.anzahl() == 0 ? "Noch keine Fotos geladen." : fotos.anzahl() + " Fotos bereit.");
        LinearLayout fz = new LinearLayout(this); fz.setGravity(Gravity.CENTER_VERTICAL);
        Button laden = knopf("Fotos jetzt laden", false);
        laden.setOnClickListener(v -> { fstatus.setText("Lädt …"); fotos.holen(prefs.getString("fotoLink", ""), t -> fstatus.setText(t)); });
        fz.addView(laden);
        LinearLayout.LayoutParams wp = new LinearLayout.LayoutParams(-2, -2); wp.leftMargin = dp(12);
        fz.addView(wahl("Startet nach ", " Minuten", "fotoMin", new int[] { 2, 5, 10, 15, 30 }, 5, this::fotoWecker), wp);
        Button probe = knopf("Jetzt zeigen", false);
        probe.setOnClickListener(v -> { if (fotos.anzahl() == 0) { fstatus.setText("Erst Fotos laden."); return; } zeige(einst, false); kachelnBauen(); fotos.zeigen(); });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-2, -2); pp.leftMargin = dp(12);
        fz.addView(probe, pp);
        fb.addView(fz);
        fb.addView(fstatus);
        fb.setVisibility(fs.isChecked() ? View.VISIBLE : View.GONE);
        l.addView(fb);
        fs.setOnCheckedChangeListener((b, an) -> {
            prefs.edit().putBoolean("fotos", an).apply(); fb.setVisibility(an ? View.VISIBLE : View.GONE); fotoWecker();
            if (an && fotos.anzahl() == 0 && !prefs.getString("fotoLink", "").isEmpty()) { fstatus.setText("Lädt …"); fotos.holen(prefs.getString("fotoLink", ""), t -> fstatus.setText(t)); }
        });

        // Tagesplan
        CheckBox tp = schalter("Tagesplan unter der Uhr (zeigt den nächsten Termin)", "plan");
        l.addView(tp);
        LinearLayout tb = new LinearLayout(this); tb.setOrientation(LinearLayout.VERTICAL); tb.setPadding(dp(32), 0, 0, dp(8));
        tb.addView(text("Eine Zeile je Termin mit Uhrzeit, zum Beispiel „ab 12:00 Mittagessen“. Nur an bestimmten Tagen: „Mo-Fr 10:00 Beschäftigungsrunde“ oder „Samstag 15 Uhr Kaffee“."));
        EditText plan = feld(prefs.getString("planText", ""), "08:00 Frühstück\n12:00 Mittagessen\n15:00 Kaffee und Kuchen\n16:00 Singkreis", true);
        plan.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence a, int b, int c, int d) { }
            public void onTextChanged(CharSequence a, int b, int c, int d) { }
            public void afterTextChanged(Editable e) { prefs.edit().putString("planText", e.toString()).apply(); weckerEinst(); if (web != null) web.evaluateJavascript("try{startExtras()}catch(e){}", null); }
        });
        tb.addView(plan);
        tb.setVisibility(tp.isChecked() ? View.VISIBLE : View.GONE);
        l.addView(tb);
        tp.setOnCheckedChangeListener((b, an) -> { prefs.edit().putBoolean("plan", an).apply(); tb.setVisibility(an ? View.VISIBLE : View.GONE); if (web != null) web.evaluateJavascript("try{startExtras()}catch(e){}", null); });

        speiseplanEinstellungen(l);

        // Nachtmodus
        CheckBox nm = schalter("Nachtmodus: abends gedimmt und leiser", "nacht");
        l.addView(nm);
        LinearLayout nb = new LinearLayout(this); nb.setGravity(Gravity.CENTER_VERTICAL); nb.setPadding(dp(32), 0, 0, dp(8));
        final boolean nbEng = schmal(); if (nbEng) { nb.setOrientation(LinearLayout.VERTICAL); nb.setGravity(Gravity.START); }
        Runnable neu = () -> { warNacht = !istNacht(); haupt.removeCallbacks(ticker); haupt.post(ticker); };
        nb.addView(wahl("Von ", " Uhr", "nachtVon", new int[] { 18, 19, 20, 21, 22, 23 }, 21, neu));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(-2, -2); if (nbEng) np.topMargin = dp(6); else np.leftMargin = dp(12);
        nb.addView(wahl("bis ", " Uhr", "nachtBis", new int[] { 5, 6, 7, 8, 9 }, 7, neu), np);
        LinearLayout.LayoutParams np2 = new LinearLayout.LayoutParams(-2, -2); if (nbEng) np2.topMargin = dp(6); else np2.leftMargin = dp(12);
        nb.addView(wahl("Lautstärke höchstens ", " %", "nachtLaut", new int[] { 10, 20, 30, 40, 50 }, 30, null), np2);
        nb.setVisibility(nm.isChecked() ? View.VISIBLE : View.GONE);
        l.addView(nb);
        nm.setOnCheckedChangeListener((b, an) -> { prefs.edit().putBoolean("nacht", an).apply(); nb.setVisibility(an ? View.VISIBLE : View.GONE); neu.run(); });
    }

    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; } }

    private View appZeile(int i) {
        Eintrag e = liste.get(i);
        LinearLayout z = zeile();
        if (e.ort.equals("aus")) z.setAlpha(.6f);
        // Handy: oben Symbol, Name und Griff, darunter der Ort-Knopf in voller Breite
        final boolean eng = schmal();
        LinearLayout reihe = z;
        if (eng) { z.setOrientation(LinearLayout.VERTICAL); reihe = new LinearLayout(this); reihe.setGravity(Gravity.CENTER_VERTICAL); z.addView(reihe, new LinearLayout.LayoutParams(-1, -2)); }
        ImageView iv = new ImageView(this); iv.setImageDrawable(symbol(e));
        reihe.addView(iv, new LinearLayout.LayoutParams(dp(40), dp(40)));
        LinearLayout mitte = new LinearLayout(this); mitte.setOrientation(LinearLayout.VERTICAL);
        EditText name = new EditText(this);
        name.setText(e.name); name.setSingleLine(true); name.setTextColor(0xFFFFF3E2); name.setTextSize(18);
        name.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            public void onTextChanged(CharSequence s, int a, int b, int c) { }
            public void afterTextChanged(Editable s) { String n = s.toString().trim(); e.name = n.isEmpty() ? herkunft(e) : n; speichern(); weckerEinst(); }
        });
        mitte.addView(name);
        TextView h = text("App: " + herkunft(e)); h.setTextSize(13);
        mitte.addView(h);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(0, -2, 1); mp.leftMargin = dp(12); mp.rightMargin = dp(12);
        reihe.addView(mitte, mp);
        Button ort = knopf(e.ort.equals("s1") ? "Leiste (Kamin)" : e.ort.equals("s2") ? "Seite 2" : e.ort.equals("s3") ? "Seite 3" : "Ausgeblendet", false);
        ort.setOnClickListener(v -> {
            String[] folge = { "s1", "s2", "s3", "aus" };
            int p = e.ort.equals("s1") ? 0 : e.ort.equals("s2") ? 1 : e.ort.equals("s3") ? 2 : 3;
            for (int s = 1; s <= 4; s++) {
                String n = folge[(p + s) % 4];
                if (n.equals("s1") && anzahl("s1") >= MAX1) continue;
                if ((n.equals("s2") || n.equals("s3")) && anzahl(n) >= max2()) continue;
                e.ort = n; break;
            }
            speichern(); einstellungenBauen();
        });
        if (!eng) reihe.addView(ort, new LinearLayout.LayoutParams(dp(170), -2));
        // Griff zum Verschieben: festhalten und nach oben oder unten ziehen
        TextView griff = new TextView(this);
        griff.setText("≡"); griff.setTextColor(CREME); griff.setTextSize(34); griff.setGravity(Gravity.CENTER);
        griff.setContentDescription("Zum Verschieben festhalten und ziehen");
        griff.setOnTouchListener((v, ev) -> ziehen(i, z, ev));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(dp(56), dp(56)); gp.leftMargin = dp(8);
        reihe.addView(griff, gp);
        if (eng) { LinearLayout.LayoutParams op = new LinearLayout.LayoutParams(-1, -2); op.topMargin = dp(4); z.addView(ort, op); }
        return z;
    }

    // ---------- Verschieben per Hand ----------
    private final List<View> zeilen = new ArrayList<>();
    private float ziehStartY; private int ziehScroll; private int ziehtZeile = -1;

    private boolean ziehen(int i, View z, MotionEvent ev) {
        if (!(einst instanceof ScrollView)) return false;
        ScrollView sv = (ScrollView) einst;
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                ziehtZeile = i;
                ziehStartY = ev.getRawY(); ziehScroll = sv.getScrollY();
                sv.requestDisallowInterceptTouchEvent(true);
                z.setElevation(dp(10)); z.setScaleX(1.02f); z.setScaleY(1.02f); z.setAlpha(1f);
                weckerEinst();
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (ziehtZeile != i) return false;
                // am oberen/unteren Rand von selbst weiterrollen
                int[] p = new int[2]; sv.getLocationOnScreen(p);
                float y = ev.getRawY() - p[1], rand = dp(72);
                if (y < rand) sv.scrollBy(0, -dp(14)); else if (y > sv.getHeight() - rand) sv.scrollBy(0, dp(14));
                z.setTranslationY(ev.getRawY() - ziehStartY + sv.getScrollY() - ziehScroll);
                int ziel = zielIndex(i, z), schritt = z.getHeight() + dp(6);
                for (int j = 0; j < zeilen.size(); j++) {
                    if (j == i) continue;
                    float t = (ziel > i && j > i && j <= ziel) ? -schritt : (ziel < i && j >= ziel && j < i) ? schritt : 0;
                    View w = zeilen.get(j);
                    if (w.getTranslationY() != t) w.animate().translationY(t).setDuration(120).start();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                // nur einmal auswerten: das Neuaufbauen der Liste loest selbst ein CANCEL fuer den Griff aus
                if (ziehtZeile != i) return true;
                ziehtZeile = -1;
                int ziel = zielIndex(i, z);
                sv.requestDisallowInterceptTouchEvent(false);
                if (ziel != i && i < liste.size() && ziel >= 0 && ziel < liste.size()) { Eintrag e = liste.remove(i); liste.add(ziel, e); speichern(); }
                int scroll = sv.getScrollY();
                // erst nach dem laufenden Touch-Ereignis neu aufbauen, nie mittendrin
                haupt.post(() -> { kachelnBauen(); einstellungenBauen(); sv.post(() -> sv.scrollTo(0, scroll)); weckerEinst(); });
                return true;
            }
        }
        return false;
    }

    /** Neue Position der gezogenen Zeile: dort, wo ihre Mitte gerade steht. */
    private int zielIndex(int i, View z) {
        float mitte = z.getTop() + z.getHeight() / 2f + z.getTranslationY();
        int ziel = i;
        for (int j = i + 1; j < zeilen.size(); j++) { View w = zeilen.get(j); if (mitte > w.getTop() + w.getHeight() / 2f) ziel = j; }
        for (int j = i - 1; j >= 0; j--) { View w = zeilen.get(j); if (mitte < w.getTop() + w.getHeight() / 2f) ziel = j; }
        return ziel;
    }

    private String herkunft(Eintrag e) {
        if (e.k.equals(RADIO)) return "Kaminuhr-Radio (eingebaut)";
        ResolveInfo r = installiert.get(e.k);
        return r == null ? e.k : String.valueOf(r.loadLabel(getPackageManager()));
    }

    private void pinAendern() {
        EditText e = new EditText(this);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setHint("Neue PIN, 4 Ziffern");
        new AlertDialog.Builder(this).setTitle("PIN ändern").setView(e)
            .setPositiveButton("Speichern", (d, w) -> {
                String p = e.getText().toString();
                if (p.matches("\\d{4}")) { prefs.edit().putString("pin", p).apply(); updateText = "Neue PIN gespeichert."; }
                else updateText = "PIN nicht geändert: bitte genau 4 Ziffern.";
                einstellungenBauen();
            })
            .setNegativeButton("Abbrechen", null).show();
    }

    private void alleApps() {
        List<String> k = new ArrayList<>(installiert.keySet());
        PackageManager pm = getPackageManager();
        k.sort((a, b) -> String.valueOf(installiert.get(a).loadLabel(pm)).compareToIgnoreCase(String.valueOf(installiert.get(b).loadLabel(pm))));
        String[] namen = new String[k.size()];
        for (int i = 0; i < k.size(); i++) namen[i] = String.valueOf(installiert.get(k.get(i)).loadLabel(pm));
        new AlertDialog.Builder(this).setTitle("Alle Apps")
            .setItems(namen, (d, w) -> oeffnen(new Eintrag(k.get(w), namen[w], "aus")))
            .setNegativeButton("Schließen", null).show();
    }

    private void starte(Intent i) { try { i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(i); } catch (Exception e) { } }

    // ---------- kleine Bausteine ----------
    private TextView titel(String s) {
        TextView t = new TextView(this); t.setText(s); t.setTextColor(CREME); t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(px * .044f, dp(20))); t.setGravity(Gravity.CENTER);
        return t;
    }
    private TextView ueberschrift(String s) { TextView t = text(s); t.setTypeface(Typeface.DEFAULT_BOLD); t.setPadding(0, dp(18), 0, dp(6)); t.setAlpha(.8f); return t; }
    private TextView text(String s) { TextView t = new TextView(this); t.setText(s); t.setTextColor(CREME); t.setTextSize(16); return t; }
    private LinearLayout zeile() {
        LinearLayout z = new LinearLayout(this); z.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable g = new GradientDrawable(); g.setColor(0x10FFE2BF); g.setCornerRadius(dp(10)); z.setBackground(g);
        z.setPadding(dp(10), dp(6), dp(10), dp(6));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(6); z.setLayoutParams(p);
        return z;
    }
    private Button knopf(String s, boolean betont) {
        Button b = new Button(this); b.setText(s); b.setAllCaps(false); b.setTextColor(CREME); b.setTextSize(betont ? 20 : 16);
        GradientDrawable n = new GradientDrawable(); n.setColor(betont ? 0xFF4A2C18 : 0xFF3A2418); n.setCornerRadius(dp(10)); n.setStroke(dp(1), 0xFF7A4A2A);
        GradientDrawable a = new GradientDrawable(); a.setColor(0xFF5A3A1E); a.setCornerRadius(dp(10)); a.setStroke(dp(1), 0xFF7A4A2A);
        StateListDrawable st = new StateListDrawable(); st.addState(new int[] { android.R.attr.state_pressed }, a); st.addState(new int[] {}, n);
        b.setBackground(st); b.setMinHeight(dp(48)); b.setPadding(dp(16), dp(8), dp(16), dp(8));
        return b;
    }
    private View aktion(String s, Runnable r) {
        Button b = knopf(s, false); b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2); p.topMargin = dp(6); b.setLayoutParams(p);
        return b;
    }

    /** Sanftes Ein- und Ausblenden, kein Aufpoppen. */
    private void zeige(View v, boolean an) {
        if (v == null) return;
        v.animate().cancel();
        if (an) { v.setAlpha(0f); v.setVisibility(View.VISIBLE); v.bringToFront(); v.animate().alpha(1f).setDuration(350).start(); }
        else if (v.getVisibility() == View.VISIBLE) v.animate().alpha(0f).setDuration(300).withEndAction(() -> v.setVisibility(View.GONE)).start();
    }
    private boolean offen(View v) { return v != null && v.getVisibility() == View.VISIBLE; }

    // ---------- Systemtasten ----------
    // ---- Leisten ausblenden: nach RUHE ohne Beruehrung verschwinden App-Leiste, Radio und „Personal“ sanft ----
    static final long RUHE = 60000L;
    private boolean leistenWeg = false, beruehrungSchlucken = false;
    private final Runnable leistenAus = () -> leistenAusJetzt();
    private void leistenAusJetzt() {
        if (!prefs.getBoolean("ausblenden", true) || !vorne) return;
        if (offen(seite2) || offen(pin) || offen(einst)) { haupt.postDelayed(leistenAus, RUHE); return; }
        leistenWeg = true;
        for (View v : new View[] { unten, personal }) if (v != null) v.animate().alpha(0f).setDuration(1600).start();
        if (web != null) web.evaluateJavascript("try{document.body.classList.add('leistenWeg')}catch(e){}", null);
    }
    /** Deckkraft der sichtbaren App-Leiste: im Nachtmodus gedimmt. */
    private float leistenDeckkraft() { return istNacht() ? .6f : 1f; }
    private void leistenZeigen() {
        haupt.removeCallbacks(leistenAus);
        if (leistenWeg) {
            leistenWeg = false;
            if (unten != null) unten.animate().alpha(leistenDeckkraft()).setDuration(500).start();
            if (personal != null) personal.animate().alpha(1f).setDuration(500).start();
            if (web != null) web.evaluateJavascript("try{document.body.classList.remove('leistenWeg')}catch(e){}", null);
        }
        if (prefs.getBoolean("ausblenden", true)) haupt.postDelayed(leistenAus, RUHE);
    }

    @Override public boolean dispatchTouchEvent(MotionEvent e) {
        fotoWecker();
        // sind die Leisten ausgeblendet, holt die erste Beruehrung sie nur zurueck und loest nichts dahinter aus
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) { beruehrungSchlucken = leistenWeg && !(fotos != null && fotos.laeuft()); leistenZeigen(); }
        if (beruehrungSchlucken) { if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) beruehrungSchlucken = false; return true; }
        // eine Beruehrung beendet die Fotoschau und loest sonst nichts aus
        if (fotos != null && fotos.laeuft()) { if (e.getActionMasked() == MotionEvent.ACTION_DOWN) fotos.beenden(); return true; }
        if (offen(seite2)) { haupt.removeCallbacks(seite2Zu); haupt.postDelayed(seite2Zu, SEITE2_ZU); }
        if (offen(einst)) weckerEinst();
        return super.dispatchTouchEvent(e);
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { allesZu(); } // Startbildschirm: Zurueck fuehrt nirgendwo hin

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); allesZu(); } // Home-Taste: zurueck zum Kamin

    private void allesZu() {
        if (offen(einst)) kachelnBauen();
        zeige(seite2, false); zeige(pin, false); zeige(einst, false);
        if (web != null) web.evaluateJavascript("try{allesZu()}catch(e){}", null);
    }

    @Override protected void onResume() { super.onResume(); vorne = true; abgleichen(); if (!offen(einst)) kachelnBauen(); fotoWecker(); leistenZeigen(); }

    @Override protected void onDestroy() { try { unregisterReceiver(paketeAenderung); } catch (Exception e) { } haupt.removeCallbacksAndMessages(null); super.onDestroy(); }

    // ---------- Raster: Kinder gleichmaessig in Spalten und Zeilen ----------
    static final class Raster extends ViewGroup {
        int spalten = 4, abstand = 16, zelle = 0; // zelle > 0: feste Zeilenhoehe statt Flaeche fuellen
        Raster(Context c) { super(c); }
        private int zeilen() { return Math.max(1, (getChildCount() + spalten - 1) / spalten); }
        @Override protected void onMeasure(int w, int h) {
            int bw = MeasureSpec.getSize(w), bh = MeasureSpec.getSize(h);
            int z = zeilen();
            int cw = (bw - getPaddingLeft() - getPaddingRight() - abstand * (spalten - 1)) / spalten;
            int ch = zelle > 0 ? zelle : (bh - getPaddingTop() - getPaddingBottom() - abstand * (z - 1)) / z;
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.max(0, cw), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, ch), MeasureSpec.EXACTLY));
            setMeasuredDimension(bw, bh);
        }
        @Override protected void onLayout(boolean c, int l, int t, int r, int b) {
            int z = zeilen();
            int cw = (r - l - getPaddingLeft() - getPaddingRight() - abstand * (spalten - 1)) / spalten;
            int ch = zelle > 0 ? zelle : (b - t - getPaddingTop() - getPaddingBottom() - abstand * (z - 1)) / z;
            for (int i = 0; i < getChildCount(); i++) {
                int x = getPaddingLeft() + (i % spalten) * (cw + abstand), y = getPaddingTop() + (i / spalten) * (ch + abstand);
                getChildAt(i).layout(x, y, x + cw, y + ch);
            }
        }
    }

    /** Selbst gezeichnete Symbole: Radio oder „Mehr“ (neun Quadrate) auf farbigem Grund. */
    static final class Zeichen extends Drawable {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int farbe; private final boolean radio;
        Zeichen(int f, boolean r) { farbe = f; radio = r; }
        @Override public void draw(Canvas c) {
            RectF b = new RectF(getBounds()); float s = Math.min(b.width(), b.height());
            RectF q = new RectF(b.centerX() - s / 2, b.centerY() - s / 2, b.centerX() + s / 2, b.centerY() + s / 2);
            p.setColor(farbe); p.setStyle(Paint.Style.FILL); c.drawRoundRect(q, s * .22f, s * .22f, p);
            p.setColor(Color.WHITE);
            float x = q.left, y = q.top;
            if (radio) {
                c.drawRoundRect(new RectF(x + s * .17f, y + s * .38f, x + s * .83f, y + s * .78f), s * .05f, s * .05f, p);
                p.setStrokeWidth(s * .05f); c.drawLine(x + s * .3f, y + s * .36f, x + s * .68f, y + s * .2f, p);
                p.setColor(farbe); c.drawCircle(x + s * .36f, y + s * .58f, s * .1f, p);
                c.drawRect(x + s * .55f, y + s * .5f, x + s * .74f, y + s * .54f, p);
                c.drawRect(x + s * .55f, y + s * .62f, x + s * .74f, y + s * .66f, p);
            } else {
                float k = s * .14f, a = s * .08f, st = x + (s - 3 * k - 2 * a) / 2, sy = y + (s - 3 * k - 2 * a) / 2;
                for (int i = 0; i < 9; i++) c.drawRoundRect(new RectF(st + (i % 3) * (k + a), sy + (i / 3) * (k + a), st + (i % 3) * (k + a) + k, sy + (i / 3) * (k + a) + k), k * .2f, k * .2f, p);
            }
        }
        @Override public void setAlpha(int a) { p.setAlpha(a); }
        @Override public void setColorFilter(ColorFilter f) { p.setColorFilter(f); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
