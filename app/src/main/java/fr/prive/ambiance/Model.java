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

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Données de l'application : dossiers et boutons, sauvegardés en JSON. */
public final class Model {

    public static String newId() { return UUID.randomUUID().toString(); }

    /** Un bouton = un son d'ambiance. */
    public static final class Btn {
        public String id = newId();
        public String name = "Son";
        public Integer bg = null;      // null = hérite du dossier
        public Integer fg = null;      // null = hérite du dossier
        public int span = 1;           // largeur en cases
        public String soundPath = null;
        public String soundLabel = null;
        public float volume = 0.8f;
        public boolean loop = false;
        public boolean interval = false;
        public int intervalSec = 30;
        public boolean random = false;
        public int randomPct = 20;
        public int fade = 0;           // 0 aucun, 1 entrée, 2 sortie, 3 entrée et sortie
        public int fadeSec = 2;        // durée du fondu : 1 à 3 s

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            if (bg != null) o.put("bg", bg.intValue());
            if (fg != null) o.put("fg", fg.intValue());
            o.put("span", span);
            if (soundPath != null) o.put("soundPath", soundPath);
            if (soundLabel != null) o.put("soundLabel", soundLabel);
            o.put("volume", (double) volume);
            o.put("loop", loop);
            o.put("interval", interval);
            o.put("intervalSec", intervalSec);
            o.put("random", random);
            o.put("randomPct", randomPct);
            o.put("fade", fade);
            o.put("fadeSec", fadeSec);
            return o;
        }

        static Btn fromJson(JSONObject o) {
            Btn b = new Btn();
            b.id = o.optString("id", newId());
            b.name = o.optString("name", "Son");
            b.bg = o.has("bg") ? Integer.valueOf(o.optInt("bg")) : null;
            b.fg = o.has("fg") ? Integer.valueOf(o.optInt("fg")) : null;
            b.span = Math.max(1, o.optInt("span", 1));
            b.soundPath = o.has("soundPath") ? o.optString("soundPath") : null;
            b.soundLabel = o.has("soundLabel") ? o.optString("soundLabel") : null;
            b.volume = (float) o.optDouble("volume", 0.8);
            b.loop = o.optBoolean("loop", false);
            b.interval = o.optBoolean("interval", false);
            b.intervalSec = o.optInt("intervalSec", 30);
            b.random = o.optBoolean("random", false);
            b.randomPct = o.optInt("randomPct", 20);
            b.fade = Math.max(0, Math.min(3, o.optInt("fade", 0)));
            b.fadeSec = Math.max(1, Math.min(3, o.optInt("fadeSec", 2)));
            return b;
        }

        /** Copie conservant le même identifiant (brouillon d'édition). */
        public Btn draft() {
            Btn c = new Btn();
            c.assign(this);
            c.id = id;
            return c;
        }

        /** Copie avec un nouvel identifiant (duplication). */
        public Btn duplicate() {
            Btn c = new Btn();
            c.assign(this);
            c.id = newId();
            return c;
        }

        public void assign(Btn s) {
            name = s.name; bg = s.bg; fg = s.fg; span = s.span;
            soundPath = s.soundPath; soundLabel = s.soundLabel; volume = s.volume;
            loop = s.loop; interval = s.interval; intervalSec = s.intervalSec;
            random = s.random; randomPct = s.randomPct;
            fade = s.fade; fadeSec = s.fadeSec;
        }
    }

    /** Un dossier regroupe de 0 à N boutons. */
    public static final class Folder {
        public String id = newId();
        public String name = "Dossier";
        public int bg = 0xFF37474F;
        public int fg = 0xFFFFFFFF;
        public int columns = 4;
        public boolean expanded = true;
        public final List<Btn> buttons = new ArrayList<>();

        JSONObject toJson() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("id", id);
            o.put("name", name);
            o.put("bg", bg);
            o.put("fg", fg);
            o.put("columns", columns);
            o.put("expanded", expanded);
            JSONArray a = new JSONArray();
            for (Btn b : buttons) a.put(b.toJson());
            o.put("buttons", a);
            return o;
        }

        static Folder fromJson(JSONObject o) {
            Folder f = new Folder();
            f.id = o.optString("id", newId());
            f.name = o.optString("name", "Dossier");
            f.bg = o.optInt("bg", 0xFF37474F);
            f.fg = o.optInt("fg", 0xFFFFFFFF);
            f.columns = Math.max(1, Math.min(8, o.optInt("columns", 4)));
            f.expanded = o.optBoolean("expanded", true);
            JSONArray a = o.optJSONArray("buttons");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject bo = a.optJSONObject(i);
                    if (bo != null) f.buttons.add(Btn.fromJson(bo));
                }
            }
            return f;
        }

        public Folder duplicate() {
            Folder c = new Folder();
            c.name = name + " (copie)";
            c.bg = bg; c.fg = fg; c.columns = columns; c.expanded = expanded;
            for (Btn b : buttons) c.buttons.add(b.duplicate());
            return c;
        }
    }

    public final List<Folder> folders = new ArrayList<>();

    public Folder folderOf(Btn b) {
        for (Folder f : folders) if (f.buttons.contains(b)) return f;
        return null;
    }

    public static Model load(File file) {
        Model m = new Model();
        if (!file.exists()) return m;
        try (FileInputStream in = new FileInputStream(file)) {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            JSONObject root = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
            JSONArray a = root.optJSONArray("folders");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject fo = a.optJSONObject(i);
                    if (fo != null) m.folders.add(Folder.fromJson(fo));
                }
            }
        } catch (Exception ignored) {
        }
        return m;
    }

    public void save(File file) {
        try {
            JSONObject root = new JSONObject();
            root.put("version", 1);
            JSONArray a = new JSONArray();
            for (Folder f : folders) a.put(f.toJson());
            root.put("folders", a);
            File tmp = new File(file.getPath() + ".tmp");
            try (FileOutputStream out = new FileOutputStream(tmp)) {
                out.write(root.toString(1).getBytes(StandardCharsets.UTF_8));
                out.getFD().sync();
            }
            if (!tmp.renameTo(file)) {
                file.delete();
                tmp.renameTo(file);
            }
        } catch (Exception ignored) {
        }
    }
}
