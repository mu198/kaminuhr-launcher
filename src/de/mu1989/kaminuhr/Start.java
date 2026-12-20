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

/** Startbildschirm (HOME) der Heim-Ausgabe: oben die Kamin-Szene, unten wenige grosse Kacheln,
 *  Seite 2 fuer weitere Apps, Einstellungen fuers Personal hinter einer PIN.
 *  Bewusst ruhig: keine Toene, kein Blinken, keine ploetzlichen Fenster fuer die Bewohner. */
public class Start extends MainActivity {
    static final String RADIO = "kaminuhr:radio";
    static final int MAX1 = 4, MAX2 = 12;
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
    private Raster kacheln;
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
            @JavascriptInterface public void vollbild(boolean an) { haupt.post(() -> vollbildSetzen(an)); }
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
    }

    // ---------- Aufbau ----------
    @Override protected View inhalt(WebView w) {
        Configuration c = getResources().getConfiguration();
        hoch = c.orientation == Configuration.ORIENTATION_PORTRAIT;
        px = getResources().getDisplayMetrics().heightPixels;
        float breite = getResources().getDisplayMetrics().widthPixels;
        wurzel = new FrameLayout(this);
        wurzel.setBackgroundColor(HOLZ);
        spalte = new LinearLayout(this);
        spalte.setOrientation(LinearLayout.VERTICAL);
        spalte.addView(w, new LinearLayout.LayoutParams(-1, 0, hoch ? 56 : 63));
        FrameLayout u = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF2A1A11, HOLZ });
        u.setBackground(bg);
        View kante = new View(this); kante.setBackgroundColor(0xFF4A2E1E);
        u.addView(kante, new FrameLayout.LayoutParams(-1, Math.max(2, (int) (px * .004f))));
        kacheln = new Raster(this);
        int rand = (int) ((hoch ? breite : px) * .026f);
        kacheln.setPadding(rand, (int) (px * .024f), rand, (int) (px * .046f));
        kacheln.abstand = (int) (breite * .022f);
        u.addView(kacheln, new FrameLayout.LayoutParams(-1, -1));
        unten = u;
        spalte.addView(u, new LinearLayout.LayoutParams(-1, 0, hoch ? 44 : 37));
        wurzel.addView(spalte, new FrameLayout.LayoutParams(-1, -1));

        personal = new TextView(this);
        personal.setTextColor(0x61FFE2BF);
        personal.setTextSize(TypedValue.COMPLEX_UNIT_PX, Math.max(px * .018f, dp(12)));
        personal.setPadding(dp(16), dp(10), dp(12), dp(6));
        personal.setOnClickListener(v -> personalOeffnen());
        personalText();
        wurzel.addView(personal, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END));
        return wurzel;
    }

    private void personalText() { if (personal != null) personal.setText(updateDa ? "Personal · Update" : "Personal"); }

    private void vollbildSetzen(boolean an) {
        unten.setVisibility(an ? View.GONE : View.VISIBLE);
        personal.setVisibility(an ? View.GONE : View.VISIBLE);
    }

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
            String ort = auto && !system && anzahl("s2") < MAX2 ? "s2" : "aus";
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

    // ---------- Kacheln ----------
    private View kachel(String text, Drawable bild, View.OnClickListener klick, boolean gross) {
        LinearLayout k = new LinearLayout(this);
        boolean quer = !hoch;
        k.setOrientation(LinearLayout.VERTICAL);
        k.setGravity(Gravity.CENTER);
        GradientDrawable n = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF4A2E1C, 0xFF382214 });
        GradientDrawable a = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, new int[] { 0xFF5C3A22, 0xFF4A2C18 });
        float r = (quer ? px : getResources().getDisplayMetrics().widthPixels) * (quer ? .035f : .034f);
        for (GradientDrawable g : new GradientDrawable[] { n, a }) { g.setCornerRadius(r); g.setStroke(Math.max(2, dp(1.5f)), RAND); }
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[] { android.R.attr.state_pressed }, a);
        s.addState(new int[] {}, n);
        k.setBackground(s);
        // Symbol deutlich kleiner als die Kachel: hoechstens 72 dp, die Schrift bleibt gross
        float bezug = Math.min(hoch ? getResources().getDisplayMetrics().widthPixels * .085f : px * .085f, dp(72));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(bild);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams((int) bezug, (int) bezug);
        ip.bottomMargin = (int) (px * .016f);
        k.addView(iv, ip);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(CREME);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setMaxLines(2);
        t.setTextSize(TypedValue.COMPLEX_UNIT_PX, hoch ? getResources().getDisplayMetrics().widthPixels * .046f : px * .036f);
        k.addView(t, new LinearLayout.LayoutParams(-2, -2));
        k.setPadding(dp(6), dp(6), dp(6), dp(6));
        k.setOnClickListener(klick);
        k.setContentDescription(text);
        return k;
    }

    private void kachelnBauen() {
        if (kacheln == null) return;
        kacheln.removeAllViews();
        List<Eintrag> s1 = new ArrayList<>(), s2 = new ArrayList<>();
        for (Eintrag e : liste) { if (e.ort.equals("s1") && s1.size() < MAX1) s1.add(e); if (e.ort.equals("s2") && s2.size() < MAX2) s2.add(e); }
        for (Eintrag e : s1) kacheln.addView(kachel(e.name, symbol(e), v -> oeffnen(e), true));
        if (!s2.isEmpty()) kacheln.addView(kachel("Mehr", new Zeichen(0xFF7A5A3A, false), v -> seite2Zeigen(), true));
        int n = kacheln.getChildCount();
        kacheln.spalten = hoch ? 2 : Math.max(1, n);
        if (seite2 != null) { wurzel.removeView(seite2); seite2 = null; }
    }

    // ---------- Seite 2 ----------
    private void seite2Zeigen() {
        if (seite2 == null) {
            LinearLayout l = new LinearLayout(this);
            l.setOrientation(LinearLayout.VERTICAL);
            l.setBackgroundColor(HOLZ);
            int r = (int) (px * .04f);
            l.setPadding(r, r, r, r);
            l.setClickable(true);
            TextView t = titel("Weitere Apps");
            l.addView(t, new LinearLayout.LayoutParams(-1, -2));
            Raster g = new Raster(this);
            g.spalten = hoch ? 2 : 3; g.abstand = (int) (px * .024f);
            g.setPadding(0, (int) (px * .03f), 0, (int) (px * .03f));
            for (Eintrag e : liste) if (e.ort.equals("s2") && g.getChildCount() < MAX2) g.addView(kachel(e.name, symbol(e), v -> { zeige(seite2, false); oeffnen(e); }, false));
            l.addView(g, new LinearLayout.LayoutParams(-1, 0, 1));
            Button z = knopf("Zurück zum Kamin", true);
            z.setOnClickListener(v -> zeige(seite2, false));
            LinearLayout.LayoutParams zp = new LinearLayout.LayoutParams(-2, -2); zp.gravity = Gravity.CENTER_HORIZONTAL;
            l.addView(z, zp);
            seite2 = l;
            wurzel.addView(l, new FrameLayout.LayoutParams(-1, -1));
        }
        zeige(seite2, true);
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
            pin = l;
            wurzel.addView(l, new FrameLayout.LayoutParams(-1, -1));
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

        l.addView(ueberschrift("Apps für die Bewohner: Seite 1 " + anzahl("s1") + " von " + MAX1 + ", Seite 2 " + anzahl("s2") + " von " + MAX2 + ". Name frei wählbar."));
        for (int i = 0; i < liste.size(); i++) l.addView(appZeile(i));

        l.addView(ueberschrift("Weiteres"));
        CheckBox auto = new CheckBox(this);
        auto.setText("Neu installierte Apps von selbst auf Seite 2");
        auto.setTextColor(CREME); auto.setTextSize(18);
        auto.setChecked(prefs.getBoolean("auto", true));
        auto.setOnCheckedChangeListener((b, an) -> prefs.edit().putBoolean("auto", an).apply());
        l.addView(auto);
        l.addView(aktion("Ort für das Wetter", () -> { zeige(einst, false); kachelnBauen(); web.evaluateJavascript("try{ortWaehlen()}catch(e){}", null); }));
        l.addView(aktion("Musik-Anzeige erlauben (Zugriff auf Benachrichtigungen)", () -> starte(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        if (!tabletGesperrt()) l.addView(aktion("PIN ändern (gilt nur, solange das Tablet keine eigene Bildschirmsperre hat)", this::pinAendern));
        l.addView(aktion("Alle Apps", this::alleApps));
        l.addView(aktion("Android-Einstellungen", () -> starte(new Intent(Settings.ACTION_SETTINGS))));
        l.addView(aktion("Anderen Startbildschirm wählen", () -> starte(new Intent(Settings.ACTION_HOME_SETTINGS))));
        l.addView(text("Schließt sich nach 2 Minuten ohne Eingabe von selbst."));
    }

    private String version() { try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; } catch (Exception e) { return "?"; } }

    private View appZeile(int i) {
        Eintrag e = liste.get(i);
        LinearLayout z = zeile();
        if (e.ort.equals("aus")) z.setAlpha(.6f);
        ImageView iv = new ImageView(this); iv.setImageDrawable(symbol(e));
        z.addView(iv, new LinearLayout.LayoutParams(dp(40), dp(40)));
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
        z.addView(mitte, mp);
        Button ort = knopf(e.ort.equals("s1") ? "Seite 1 (Kamin)" : e.ort.equals("s2") ? "Seite 2" : "Ausgeblendet", false);
        ort.setOnClickListener(v -> {
            String[] folge = { "s1", "s2", "aus" };
            int p = e.ort.equals("s1") ? 0 : e.ort.equals("s2") ? 1 : 2;
            for (int s = 1; s <= 3; s++) {
                String n = folge[(p + s) % 3];
                if (n.equals("s1") && anzahl("s1") >= MAX1) continue;
                if (n.equals("s2") && anzahl("s2") >= MAX2) continue;
                e.ort = n; break;
            }
            speichern(); einstellungenBauen();
        });
        z.addView(ort, new LinearLayout.LayoutParams(dp(170), -2));
        Button hochB = knopf("▲", false), runter = knopf("▼", false);
        hochB.setContentDescription("Nach vorn"); runter.setContentDescription("Nach hinten");
        hochB.setOnClickListener(v -> tauschen(i, i - 1));
        runter.setOnClickListener(v -> tauschen(i, i + 1));
        z.addView(hochB, new LinearLayout.LayoutParams(dp(52), -2));
        z.addView(runter, new LinearLayout.LayoutParams(dp(52), -2));
        return z;
    }

    private String herkunft(Eintrag e) {
        if (e.k.equals(RADIO)) return "Kaminuhr-Radio (eingebaut)";
        ResolveInfo r = installiert.get(e.k);
        return r == null ? e.k : String.valueOf(r.loadLabel(getPackageManager()));
    }

    private void tauschen(int a, int b) {
        if (b < 0 || b >= liste.size()) return;
        Eintrag x = liste.get(a); liste.set(a, liste.get(b)); liste.set(b, x);
        speichern(); einstellungenBauen();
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
    @Override public boolean dispatchTouchEvent(MotionEvent e) {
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

    @Override protected void onResume() { super.onResume(); abgleichen(); if (!offen(einst)) kachelnBauen(); }

    @Override protected void onDestroy() { try { unregisterReceiver(paketeAenderung); } catch (Exception e) { } haupt.removeCallbacksAndMessages(null); super.onDestroy(); }

    // ---------- Raster: Kinder gleichmaessig in Spalten und Zeilen ----------
    static final class Raster extends ViewGroup {
        int spalten = 4, abstand = 16;
        Raster(Context c) { super(c); }
        private int zeilen() { return Math.max(1, (getChildCount() + spalten - 1) / spalten); }
        @Override protected void onMeasure(int w, int h) {
            int bw = MeasureSpec.getSize(w), bh = MeasureSpec.getSize(h);
            int z = zeilen();
            int cw = (bw - getPaddingLeft() - getPaddingRight() - abstand * (spalten - 1)) / spalten;
            int ch = (bh - getPaddingTop() - getPaddingBottom() - abstand * (z - 1)) / z;
            for (int i = 0; i < getChildCount(); i++)
                getChildAt(i).measure(MeasureSpec.makeMeasureSpec(Math.max(0, cw), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(Math.max(0, ch), MeasureSpec.EXACTLY));
            setMeasuredDimension(bw, bh);
        }
        @Override protected void onLayout(boolean c, int l, int t, int r, int b) {
            int z = zeilen();
            int cw = (r - l - getPaddingLeft() - getPaddingRight() - abstand * (spalten - 1)) / spalten;
            int ch = (b - t - getPaddingTop() - getPaddingBottom() - abstand * (z - 1)) / z;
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
