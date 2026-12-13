/*
 * SFX Ambiance — sons d'ambiance pour Android
 * Copyright (C) 2026 TheZuzul
 *
 * Ce programme est un logiciel libre : vous pouvez le redistribuer et/ou le
 * modifier selon les termes de la Licence publique générale GNU (GNU GPL),
 * publiée par la Free Software Foundation, soit la version 3 de la licence,
 * soit (à votre choix) toute version ultérieure.
 *
 * Ce programme est distribué dans l'espoir qu'il sera utile, mais SANS AUCUNE
 * GARANTIE, sans même la garantie implicite de QUALITÉ MARCHANDE ou
 * d'ADÉQUATION À UN USAGE PARTICULIER. Voir le fichier LICENSE (texte officiel
 * en anglais) ou <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package fr.prive.ambiance;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.OpenableColumns;
import android.webkit.URLUtil;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Copie les sons (fichier du téléphone ou téléchargement) dans le stockage privé de l'appli. */
final class SoundImporter {

    interface Callback {
        void onProgress(long bytes, long total);
        void onDone(String path, String label);
        void onError(String message);
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    static File soundsDir(Context c) {
        File d = new File(c.getFilesDir(), "sounds");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    private static String ext(String name) {
        if (name == null) return ".mp3";
        int q = name.indexOf('?');
        if (q >= 0) name = name.substring(0, q);
        int i = name.lastIndexOf('.');
        if (i < 0 || name.length() - i > 6) return ".mp3";
        return name.substring(i).toLowerCase(Locale.ROOT);
    }

    static String baseName(String label) {
        if (label == null) return "Son";
        String s = label;
        int i = s.lastIndexOf('.');
        if (i > 0) s = s.substring(0, i);
        s = s.replace('_', ' ').trim();
        return s.isEmpty() ? "Son" : s;
    }

    /** Import d'un fichier choisi dans le sélecteur Android. */
    static void importUri(final Context ctx, final Uri uri, final Callback cb) {
        new Thread(() -> {
            String label = null;
            long size = -1;
            try (Cursor cur = ctx.getContentResolver().query(uri, null, null, null, null)) {
                if (cur != null && cur.moveToFirst()) {
                    int ni = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    int si = cur.getColumnIndex(OpenableColumns.SIZE);
                    if (ni >= 0) label = cur.getString(ni);
                    if (si >= 0 && !cur.isNull(si)) size = cur.getLong(si);
                }
            } catch (Exception ignored) { }
            if (label == null) label = uri.getLastPathSegment();
            File out = new File(soundsDir(ctx), UUID.randomUUID() + ext(label));
            try (InputStream in = ctx.getContentResolver().openInputStream(uri)) {
                if (in == null) throw new Exception("flux vide");
                copy(in, out, size, cb);
                final String l = label;
                MAIN.post(() -> cb.onDone(out.getAbsolutePath(), l));
            } catch (Exception e) {
                out.delete();
                MAIN.post(() -> cb.onError("Import impossible : " + e.getMessage()));
            }
        }).start();
    }

    /** Téléchargement depuis une adresse web . */
    static void download(final Context ctx, final String url, final String userAgent,
                         final String contentDisposition, final String mime, final Callback cb) {
        new Thread(() -> {
            HttpURLConnection con = null;
            File out = null;
            try {
                String current = url;
                for (int hop = 0; hop < 6; hop++) {
                    con = (HttpURLConnection) new URL(current).openConnection();
                    con.setInstanceFollowRedirects(false);
                    con.setConnectTimeout(15000);
                    con.setReadTimeout(30000);
                    con.setRequestProperty("User-Agent", userAgent != null ? userAgent
                            : "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 (KHTML, like Gecko) Chrome Mobile Safari/537.36");
                    int code = con.getResponseCode();
                    if (code >= 300 && code < 400) {
                        String loc = con.getHeaderField("Location");
                        con.disconnect();
                        if (loc == null) throw new Exception("redirection invalide");
                        current = new URL(new URL(current), loc).toString();
                        continue;
                    }
                    if (code != 200) throw new Exception("réponse HTTP " + code);
                    break;
                }
                String type = con.getContentType();
                if (type != null && type.toLowerCase(Locale.ROOT).startsWith("text/html"))
                    throw new Exception("ce lien mène à une page web, pas à un fichier audio");
                String cd = con.getHeaderField("Content-Disposition");
                if (cd == null) cd = contentDisposition;
                String label = URLUtil.guessFileName(current, cd, mime != null ? mime : type);
                if (label != null && label.endsWith(".bin")) label = label.substring(0, label.length() - 4) + ".mp3";
                out = new File(soundsDir(ctx), UUID.randomUUID() + ext(label));
                long total = con.getContentLengthLong();
                try (InputStream in = con.getInputStream()) {
                    copy(in, out, total, cb);
                }
                final String l = label;
                final File f = out;
                MAIN.post(() -> cb.onDone(f.getAbsolutePath(), l));
            } catch (Exception e) {
                if (out != null) out.delete();
                MAIN.post(() -> cb.onError("Téléchargement impossible : " + e.getMessage()));
            } finally {
                if (con != null) con.disconnect();
            }
        }).start();
    }

    private static void copy(InputStream in, File out, long total, Callback cb) throws Exception {
        try (OutputStream os = new FileOutputStream(out)) {
            byte[] buf = new byte[64 * 1024];
            long done = 0, lastPost = 0;
            int n;
            while ((n = in.read(buf)) > 0) {
                os.write(buf, 0, n);
                done += n;
                if (done - lastPost > 256 * 1024) {
                    lastPost = done;
                    final long d = done;
                    MAIN.post(() -> cb.onProgress(d, total));
                }
            }
        }
    }

    /** Supprime les fichiers sons qui ne sont plus référencés par aucun bouton. */
    static void cleanup(Context ctx, List<Model.Folder> folders) {
        Set<String> used = new HashSet<>();
        for (Model.Folder f : folders)
            for (Model.Btn b : f.buttons)
                if (b.soundPath != null) used.add(b.soundPath);
        File[] files = soundsDir(ctx).listFiles();
        if (files == null) return;
        for (File f : files) if (!used.contains(f.getAbsolutePath())) f.delete();
    }
}
