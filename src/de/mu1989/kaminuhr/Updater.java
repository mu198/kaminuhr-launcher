package de.mu1989.kaminuhr;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Sucht neue Versionen auf GitHub (mu198/kaminuhr) und installiert sie nach einer Bestaetigung.
 *  Android erlaubt keine stillen Updates: der Nutzer bestaetigt die Installation einmal. */
final class Updater {
    private static final String API = "https://api.github.com/repos/mu198/kaminuhr-launcher/releases/latest";
    private final Activity akt;
    private final WebView web;
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private String apkUrl, neueVersion;

    Updater(Activity a, WebView w) { akt = a; web = w; w.addJavascriptInterface(new Bruecke(), "KaminUpdate"); }


    private String eigeneVersion() {
        try { return akt.getPackageManager().getPackageInfo(akt.getPackageName(), 0).versionName; } catch (Exception e) { return "0"; }
    }

    static int vergleiche(String a, String b) {
        String[] x = a.replaceAll("[^0-9.]", "").split("\\."), y = b.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0, q = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p < q ? -1 : 1;
        }
        return 0;
    }

    private void js(String code) { haupt.post(() -> web.evaluateJavascript("try{" + code + "}catch(e){}", null)); }
    private static String q(String s) { return JSONObject.quote(s); }

    void suchen(boolean leise) {
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(API).openConnection();
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setConnectTimeout(10000); c.setReadTimeout(15000);
                InputStream in = c.getInputStream();
                String txt = new String(lesen(in), "UTF-8"); in.close();
                JSONObject r = new JSONObject(txt);
                String tag = r.getString("tag_name");
                JSONArray as = r.getJSONArray("assets");
                String url = null;
                for (int i = 0; i < as.length(); i++) {
                    String n = as.getJSONObject(i).getString("name");
                    if (n.startsWith("kaminuhr-launcher-") && n.endsWith(".apk")) url = as.getJSONObject(i).getString("browser_download_url");
                }
                String meine = eigeneVersion();
                if (url != null && vergleiche(meine, tag) < 0) {
                    apkUrl = url; neueVersion = tag.replaceFirst("^v", "");
                    js("updateVerfuegbar(" + q(neueVersion) + ")");
                } else if (!leise) js("updateStatus(" + q("Die Kaminuhr ist aktuell (Version " + meine + ").") + ")");
            } catch (Exception e) {
                if (!leise) js("updateStatus(" + q("Keine Verbindung zu GitHub. Später noch einmal versuchen.") + ")");
            }
        }).start();
    }

    private static byte[] lesen(InputStream in) throws Exception {
        java.io.ByteArrayOutputStream b = new java.io.ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n); return b.toByteArray();
    }

    void installieren() {
        if (apkUrl == null) { suchen(false); return; }
        if (Build.VERSION.SDK_INT >= 26 && !akt.getPackageManager().canRequestPackageInstalls()) {
            js("updateStatus(" + q("Bitte einmal erlauben, dass die Kaminuhr Updates installieren darf, dann erneut tippen.") + ")");
            haupt.post(() -> akt.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + akt.getPackageName()))));
            return;
        }
        js("updateStatus(" + q("Update " + neueVersion + " wird geladen …") + ")");
        new Thread(() -> {
            try {
                PackageInstaller pi = akt.getPackageManager().getPackageInstaller();
                PackageInstaller.SessionParams p = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                p.setAppPackageName(akt.getPackageName());
                int id = pi.createSession(p);
                PackageInstaller.Session s = pi.openSession(id);
                HttpURLConnection c = (HttpURLConnection) new URL(apkUrl).openConnection();
                c.setInstanceFollowRedirects(true); c.setConnectTimeout(15000); c.setReadTimeout(60000);
                try (InputStream in = c.getInputStream(); OutputStream out = s.openWrite("kaminuhr.apk", 0, -1)) {
                    byte[] buf = new byte[65536]; int n; while ((n = in.read(buf)) > 0) out.write(buf, 0, n); s.fsync(out);
                }
                Intent i = new Intent(akt, UpdateEmpfaenger.class);
                int fl = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
                PendingIntent pe = PendingIntent.getBroadcast(akt, id, i, fl);
                s.commit(pe.getIntentSender());
                s.close();
                js("updateStatus(" + q("Bitte die Installation bestätigen.") + ")");
            } catch (Exception e) {
                js("updateStatus(" + q("Update fehlgeschlagen: " + e.getMessage()) + ")");
            }
        }).start();
    }

    final class Bruecke {
        @JavascriptInterface public void suchen() { Updater.this.suchen(false); }
        @JavascriptInterface public void installieren() { Updater.this.installieren(); }
        @JavascriptInterface public String version() { return eigeneVersion(); }
    }
}
