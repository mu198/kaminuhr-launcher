package de.mu1989.kaminuhr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Familien-Fotoschau: Bilder aus einem oeffentlichen Nextcloud-Freigabelink,
 *  ruhig ueberblendet, solange niemand den Bildschirm benutzt. Eine Beruehrung beendet sie. */
final class Fotoschau {
    static final int MAX_BILDER = 80;
    static final long WECHSEL = 20000L, NEU_LADEN = 6 * 3600000L;

    interface Status { void melden(String text); }

    private final Context ctx;
    private final FrameLayout huelle;
    private final ImageView[] bild = new ImageView[2];
    private final TextView uhr;
    private final Handler haupt = new Handler(Looper.getMainLooper());
    private final File ordner;
    private final List<File> dateien = new ArrayList<>();
    private int nr = -1, oben = 0;
    private boolean laedt;
    private long geladen, versucht;

    Fotoschau(Context c, FrameLayout wurzel) {
        ctx = c;
        ordner = new File(c.getFilesDir(), "fotos");
        ordner.mkdirs();
        huelle = new FrameLayout(c);
        huelle.setBackgroundColor(Color.BLACK);
        huelle.setVisibility(View.GONE);
        huelle.setClickable(true);
        for (int i = 0; i < 2; i++) {
            bild[i] = new ImageView(c);
            bild[i].setScaleType(ImageView.ScaleType.FIT_CENTER);
            bild[i].setAlpha(0f);
            huelle.addView(bild[i], new FrameLayout.LayoutParams(-1, -1));
        }
        uhr = new TextView(c);
        uhr.setTextColor(0xCCFFE9CC);
        uhr.setShadowLayer(8, 0, 2, 0xCC000000);
        uhr.setTextSize(26);
        int r = (int) (24 * c.getResources().getDisplayMetrics().density);
        uhr.setPadding(r, r, r, r);
        huelle.addView(uhr, new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START));
        wurzel.addView(huelle, new FrameLayout.LayoutParams(-1, -1));
        vorhandeneLesen();
    }

    View ansicht() { return huelle; }
    boolean laeuft() { return huelle.getVisibility() == View.VISIBLE; }
    int anzahl() { return dateien.size(); }

    void zeigen() {
        if (laeuft() || dateien.isEmpty()) return;
        Collections.shuffle(dateien);
        nr = -1;
        huelle.setAlpha(0f); huelle.setVisibility(View.VISIBLE); huelle.bringToFront();
        huelle.animate().alpha(1f).setDuration(1500).start();
        weiter.run();
    }

    void beenden() {
        haupt.removeCallbacks(weiter);
        if (!laeuft()) return;
        huelle.animate().cancel();
        huelle.animate().alpha(0f).setDuration(400).withEndAction(() -> {
            huelle.setVisibility(View.GONE);
            for (ImageView b : bild) { b.setImageDrawable(null); b.setAlpha(0f); }
        }).start();
    }

    private final Runnable weiter = new Runnable() {
        @Override public void run() {
            if (dateien.isEmpty()) { beenden(); return; }
            nr = (nr + 1) % dateien.size();
            Bitmap b = laden(dateien.get(nr));
            uhr.setText(new SimpleDateFormat("HH:mm · EEEE", Locale.GERMANY).format(new Date()));
            if (b != null) {
                ImageView alt = bild[oben], neu = bild[1 - oben];
                neu.setImageBitmap(b); neu.setAlpha(0f); neu.bringToFront(); uhr.bringToFront();
                neu.animate().alpha(1f).setDuration(2500).start();
                alt.animate().alpha(0f).setDuration(2500).start();
                oben = 1 - oben;
            }
            haupt.postDelayed(this, WECHSEL);
        }
    };

    /** Bild passend zur Bildschirmgroesse laden (spart Speicher auf schwachen Tablets). */
    private Bitmap laden(File f) {
        try {
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(f.getPath(), o);
            int ziel = Math.max(ctx.getResources().getDisplayMetrics().widthPixels, ctx.getResources().getDisplayMetrics().heightPixels);
            int s = 1;
            while (Math.max(o.outWidth, o.outHeight) / (s * 2) >= ziel) s *= 2;
            o = new BitmapFactory.Options(); o.inSampleSize = s;
            return BitmapFactory.decodeFile(f.getPath(), o);
        } catch (Throwable t) { return null; }
    }

    private void vorhandeneLesen() {
        dateien.clear();
        File[] l = ordner.listFiles();
        if (l != null) for (File f : l) if (f.isFile() && f.length() > 0 && !f.getName().endsWith(".tmp")) dateien.add(f);
    }

    /** Neu laden, wenn es noch nie geschah oder schon lange her ist. */
    void auffrischen(String link, Status st) {
        long t = System.currentTimeMillis();
        if (t - geladen > NEU_LADEN && t - versucht > 30 * 60000L) holen(link, st);
    }

    /** Freigabe als ZIP holen (Nextcloud: …/s/TOKEN/download) und die Bilder daraus ablegen (im Hintergrund).
     *  Ohne WebDAV, damit es auf jedem Android und jeder Nextcloud-Version geht. */
    void holen(String link, Status st) {
        if (laedt || link == null || link.trim().isEmpty()) return;
        laedt = true; versucht = System.currentTimeMillis();
        new Thread(() -> {
            String meldung;
            File tmpOrdner = new File(ctx.getCacheDir(), "fotos-neu");
            try {
                Matcher m = Pattern.compile("^(https?://.+?)/(?:index\\.php/)?s/([A-Za-z0-9]+)").matcher(link.trim());
                if (!m.find()) throw new Exception("Das ist kein Nextcloud-Freigabelink (…/s/…).");
                String basis = m.group(1), token = m.group(2);
                HttpURLConnection c = (HttpURLConnection) new URL(basis + "/s/" + token + "/download").openConnection();
                c.setConnectTimeout(15000); c.setReadTimeout(120000);
                int code = c.getResponseCode();
                if (code == 401 || code == 403 || code == 404) throw new Exception("Freigabe nicht gefunden oder mit Passwort geschützt (" + code + ").");
                if (code >= 400) throw new Exception("Server antwortet mit " + code + ".");
                loeschen(tmpOrdner); tmpOrdner.mkdirs();
                String typ = String.valueOf(c.getContentType()).toLowerCase(Locale.ROOT);
                int n = 0;
                try (InputStream in = c.getInputStream()) {
                    if (typ.startsWith("image/")) {
                        speichern(in, new File(tmpOrdner, "einzeln" + (typ.contains("png") ? ".png" : ".jpg"))); n = 1;
                    } else {
                        java.util.zip.ZipInputStream z = new java.util.zip.ZipInputStream(in);
                        java.util.zip.ZipEntry e;
                        while ((e = z.getNextEntry()) != null && n < MAX_BILDER) {
                            String name = e.getName(), k = name.toLowerCase(Locale.ROOT);
                            if (e.isDirectory() || k.contains("/.") || k.startsWith(".")) continue;
                            if (!(k.endsWith(".jpg") || k.endsWith(".jpeg") || k.endsWith(".png") || k.endsWith(".webp"))) continue;
                            speichern(z, new File(tmpOrdner, hash(name) + endung(name))); n++;
                        }
                    }
                } finally { c.disconnect(); }
                if (n == 0) throw new Exception("In der Freigabe sind keine Fotos (JPG, PNG, WebP).");
                // erst jetzt austauschen: bei einem Fehler bleiben die alten Fotos erhalten
                File[] alt = ordner.listFiles(); if (alt != null) for (File f : alt) f.delete();
                File[] neu = tmpOrdner.listFiles(); if (neu != null) for (File f : neu) f.renameTo(new File(ordner, f.getName()));
                geladen = System.currentTimeMillis();
                meldung = n + " Fotos bereit.";
            } catch (Exception e) {
                meldung = "Fotos konnten nicht geladen werden: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            } finally { loeschen(tmpOrdner); }
            final String text = meldung;
            haupt.post(() -> { laedt = false; vorhandeneLesen(); if (st != null) st.melden(text); });
        }).start();
    }

    private static void speichern(InputStream in, File f) throws Exception {
        try (OutputStream out = new FileOutputStream(f)) {
            byte[] p = new byte[16384]; int n;
            while ((n = in.read(p)) > 0) out.write(p, 0, n);
        }
    }

    private static void loeschen(File d) {
        File[] l = d.listFiles(); if (l != null) for (File f : l) f.delete();
        d.delete();
    }

    private static String endung(String p) {
        String k = p.toLowerCase(Locale.ROOT);
        return k.endsWith(".png") ? ".png" : k.endsWith(".webp") ? ".webp" : ".jpg";
    }

    private static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-1").digest(s.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append(String.format("%02x", d[i]));
            return sb.toString();
        } catch (Exception e) { return Integer.toHexString(s.hashCode()); }
    }
}
