/*
 * SFX Ambiance — sons d'ambiance pour Android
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

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MainActivity extends Activity implements AudioEngine.Listener {

    private static final int REQ_PICK = 10;

    private static final int[] INTERVALS = {5, 10, 15, 30, 60, 120, 300, 600, 1200, 1800};
    private static final String[] INTERVAL_LABELS = {"5 s", "10 s", "15 s", "30 s", "1 min", "2 min", "5 min", "10 min", "20 min", "30 min"};
    private static final int[] PCTS = {5, 10, 15, 20, 25, 30, 40, 50};
    private static final String[] FADE_LABELS = {"Aucun", "En introduction", "En sortie", "Introduction et sortie"};
    private static final String[] FADE_SEC_LABELS = {"1 s", "2 s", "3 s"};

    private static final int MATCH = LinearLayout.LayoutParams.MATCH_PARENT;
    private static final int WRAP = LinearLayout.LayoutParams.WRAP_CONTENT;

    /** Modèle unique pour tout le processus (partagé avec le moteur audio). */
    private static Model sModel;

    private Model model;
    private File dataFile;
    private AudioEngine engine;
    private LinearLayout list;
    private final Map<String, Tile> tiles = new HashMap<>();
    private final Map<String, TextView> headers = new HashMap<>();
    private SoundTarget pendingTarget;

    static final class Tile {
        Model.Folder f;
        Model.Btn b;
        LinearLayout view;
        TextView name;
        SeekBar vol;
    }

    /** Destination d'un son importé : le brouillon du bouton en cours d'édition. */
    static final class SoundTarget {
        final Model.Btn draft;
        final TextView label;
        final EditText nameEdit;
        String defaultName;

        SoundTarget(Model.Btn d, TextView l, EditText n) {
            draft = d; label = l; nameEdit = n; defaultName = d.name;
        }

        void apply(String path, String lbl) {
            draft.soundPath = path;
            draft.soundLabel = lbl;
            label.setText(lbl);
            String cur = nameEdit.getText().toString().trim();
            if (cur.isEmpty() || cur.equals(defaultName)) {
                defaultName = SoundImporter.baseName(lbl);
                nameEdit.setText(defaultName);
            }
        }
    }

    // ------------------------------------------------------------------ cycle de vie

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        dataFile = new File(getFilesDir(), "ambiance.json");
        if (sModel == null) {
            boolean firstRun = !dataFile.exists();
            sModel = Model.load(dataFile);
            if (firstRun && sModel.folders.isEmpty()) {
                Model.Folder f = new Model.Folder();
                f.name = "Mon premier dossier";
                f.bg = 0xFF3949AB;
                sModel.folders.add(f);
                sModel.save(dataFile);
            }
            SoundImporter.cleanup(this, sModel.folders);
        }
        model = sModel;
        engine = AudioEngine.get(this);
        setContentView(buildRoot());
        rebuild();
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        engine.setListener(this);
        refreshState();
    }

    @Override
    protected void onPause() {
        engine.setListener(null);
        super.onPause();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        rebuild();
    }

    @Override
    public void onBackPressed() {
        // On garde l'appli vivante : les sons continuent.
        moveTaskToBack(true);
    }

    @Override
    public void onStateChanged() { refreshState(); }

    @Override
    public void onError(String message) { toast(message, true); }

    private void save() { model.save(dataFile); }

    private int dp(float v) { return Ui.dp(this, v); }

    private void toast(String s, boolean longer) {
        Toast.makeText(this, s, longer ? Toast.LENGTH_LONG : Toast.LENGTH_SHORT).show();
    }

    // ------------------------------------------------------------------ écran principal

    private View buildRoot() {
        LinearLayout root = Ui.vbox(this);
        root.setBackgroundColor(Ui.BG);
        root.setFitsSystemWindows(true);

        LinearLayout bar = Ui.hbox(this);
        bar.setPadding(dp(14), dp(10), dp(10), dp(10));
        TextView title = Ui.text(this, "SFX Ambiance", 24, Ui.TEXT, true);
        title.setOnClickListener(v -> helpDialog());
        bar.addView(title, new LinearLayout.LayoutParams(0, WRAP, 1));
        Button stop = Ui.button(this, "■ Tout arrêter", 0xFF7F2A2A, Color.WHITE);
        stop.setOnClickListener(v -> {
            engine.stopAll();
            for (Model.Folder f : model.folders) f.expanded = false; // replie tous les dossiers
            save();
            rebuild();
        });
        bar.addView(stop, Ui.lpMargins(this, WRAP, WRAP, 0, 0, 8, 0));
        Button add = Ui.button(this, "+ Dossier", Ui.SURFACE, Ui.TEXT);
        add.setOnClickListener(v -> folderDialog(null));
        bar.addView(add, Ui.lp(WRAP, WRAP));
        root.addView(bar, Ui.lp(MATCH, WRAP));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        list = Ui.vbox(this);
        list.setPadding(dp(10), dp(4), dp(10), dp(24));
        sv.addView(list, new ScrollView.LayoutParams(MATCH, WRAP));
        root.addView(sv, new LinearLayout.LayoutParams(MATCH, 0, 1));
        return root;
    }

    private void rebuild() {
        list.removeAllViews();
        tiles.clear();
        headers.clear();
        int avail = getResources().getDisplayMetrics().widthPixels - dp(20);
        for (Model.Folder f : model.folders) list.addView(folderView(f, avail));
        TextView hint = Ui.text(this, model.folders.isEmpty()
                        ? "Touchez « + Dossier » pour créer votre premier dossier."
                        : "Appui court : jouer / arrêter · Appui long : propriétés",
                13, Ui.TEXT_DIM, false);
        hint.setGravity(Gravity.CENTER);
        hint.setPadding(0, dp(12), 0, dp(12));
        list.addView(hint, Ui.lp(MATCH, WRAP));
        refreshState();
    }

    private View folderView(final Model.Folder f, int avail) {
        LinearLayout box = Ui.vbox(this);
        TextView h = Ui.text(this, "", 20, f.fg, true);
        h.setGravity(Gravity.CENTER_VERTICAL);
        h.setPadding(dp(16), dp(8), dp(16), dp(8));
        h.setMinHeight(dp(62));
        h.setSingleLine(true);
        h.setEllipsize(TextUtils.TruncateAt.END);
        h.setBackground(f.expanded ? Ui.rounded(this, f.bg, 14, 14, 0, 0) : Ui.rounded(this, f.bg, 14));
        h.setOnClickListener(v -> {
            f.expanded = !f.expanded;
            save();
            rebuild();
        });
        h.setOnLongClickListener(v -> {
            folderDialog(f);
            return true;
        });
        headers.put(f.id, h);
        box.addView(h, Ui.lp(MATCH, WRAP));
        if (f.expanded) box.addView(grid(f, avail), Ui.lp(MATCH, WRAP));
        box.setLayoutParams(Ui.lpMargins(this, MATCH, WRAP, 0, 0, 0, 12));
        return box;
    }

    private View grid(final Model.Folder f, int avail) {
        LinearLayout g = Ui.vbox(this);
        g.setPadding(dp(5), dp(5), dp(5), dp(5));
        g.setBackground(Ui.rounded(this, Ui.blend(f.bg, Ui.BG, 0.72f), 0, 0, 14, 14));
        int cols = Math.max(1, f.columns);
        int cell = (avail - dp(10)) / cols;
        int height = Math.max(dp(68), Math.min((int) (cell * 0.95f), dp(150)));

        List<Model.Btn> items = new ArrayList<>(f.buttons);
        items.add(null); // case « + »
        LinearLayout row = null;
        int used = 0;
        for (Model.Btn b : items) {
            int span = b == null ? 1 : Math.max(1, Math.min(b.span, cols));
            if (row == null || used + span > cols) {
                row = Ui.hbox(this);
                row.setWeightSum(cols);
                g.addView(row, Ui.lp(MATCH, WRAP));
                used = 0;
            }
            View t = b == null ? addTile(f) : tile(f, b);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, height, span);
            p.setMargins(dp(3), dp(3), dp(3), dp(3));
            row.addView(t, p);
            used += span;
        }
        return g;
    }

    private View tile(final Model.Folder f, final Model.Btn b) {
        final Tile t = new Tile();
        t.f = f;
        t.b = b;
        LinearLayout v = Ui.vbox(this);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(5), dp(6), dp(5), dp(2));

        TextView name = Ui.text(this, "", 16, Color.WHITE, true);
        name.setGravity(Gravity.CENTER);
        name.setMaxLines(3);
        name.setAutoSizeTextTypeUniformWithConfiguration(9, 20, 1, TypedValue.COMPLEX_UNIT_SP);
        v.addView(name, new LinearLayout.LayoutParams(MATCH, 0, 1));

        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(Math.round(b.volume * 100));
        sb.setPadding(dp(10), 0, dp(10), 0);
        sb.setOnSeekBarChangeListener(new SeekListener((p, fromUser) -> {
            if (fromUser) {
                b.volume = p / 100f;
                engine.setVolume(b.id, b.volume);
            }
        }, this::save));
        v.addView(sb, new LinearLayout.LayoutParams(MATCH, dp(28)));

        v.setOnClickListener(x -> {
            if (b.soundPath == null) buttonDialog(f, b, false);
            else engine.toggle(b);
        });
        v.setOnLongClickListener(x -> {
            buttonDialog(f, b, false);
            return true;
        });
        t.view = v;
        t.name = name;
        t.vol = sb;
        tiles.put(b.id, t);
        return v;
    }

    private View addTile(final Model.Folder f) {
        TextView v = Ui.text(this, "+", 30, f.fg, false);
        v.setGravity(Gravity.CENTER);
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x00000000);
        d.setCornerRadius(dp(14));
        d.setStroke(dp(2), (f.fg & 0x00FFFFFF) | 0x77000000, dp(8), dp(6));
        v.setBackground(d);
        v.setOnClickListener(x -> {
            Model.Btn b = new Model.Btn();
            b.name = "Son " + (f.buttons.size() + 1);
            buttonDialog(f, b, true);
        });
        return v;
    }

    /** Met à jour l'aspect des boutons (joue / en attente / arrêté) sans tout reconstruire. */
    private void refreshState() {
        for (Tile t : tiles.values()) styleTile(t);
        for (Model.Folder f : model.folders) {
            TextView h = headers.get(f.id);
            if (h == null) continue;
            int playing = 0;
            for (Model.Btn b : f.buttons) if (engine.isActive(b.id)) playing++;
            String s = (f.expanded ? "▾  " : "▸  ") + f.name + "   (" + f.buttons.size() + ")";
            if (playing > 0) s += "   ♪ " + playing;
            h.setText(s);
            h.setTextColor(f.fg);
        }
    }

    private void styleTile(Tile t) {
        Model.Btn b = t.b;
        int bg = b.bg != null ? b.bg : t.f.bg;
        int fg = b.fg != null ? b.fg : t.f.fg;
        boolean active = engine.isActive(b.id);
        boolean waiting = active && b.interval && !b.loop && !engine.isSounding(b.id);
        boolean randomOn = active && b.interval && b.random && !b.loop;
        if (randomOn) {
            // Mode aléatoire actif : fond éclairci, bordure épaisse + anneau intérieur contrasté.
            GradientDrawable outer = Ui.rounded(this, Ui.blend(bg, 0xFFFFFFFF, 0.28f), 14);
            outer.setStroke(dp(7), fg);
            GradientDrawable inner = Ui.rounded(this, 0x00000000, 9);
            inner.setStroke(dp(2), bg);
            android.graphics.drawable.LayerDrawable ld =
                    new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{outer, inner});
            ld.setLayerInset(1, dp(9), dp(9), dp(9), dp(9));
            t.view.setBackground(ld);
        } else {
            GradientDrawable d = Ui.rounded(this, bg, 14);
            if (active) d.setStroke(dp(4), fg);
            t.view.setBackground(d);
        }
        String prefix = !active ? "" : (waiting ? "⏱ " : "▶ ");
        if (randomOn) prefix = "≈ " + prefix;
        String label = b.name;
        if (b.soundPath == null) label += "\n(aucun son)";
        t.name.setText(prefix + label);
        t.name.setTextColor(fg);
        t.view.setAlpha(b.soundPath == null ? 0.55f : 1f);
        t.vol.setProgressTintList(Ui.tint(fg));
        t.vol.setThumbTintList(Ui.tint(fg));
        t.vol.setProgressBackgroundTintList(Ui.tint(fg));
        t.vol.setVisibility(b.soundPath == null ? View.INVISIBLE : View.VISIBLE);
        int p = Math.round(b.volume * 100);
        if (t.vol.getProgress() != p) t.vol.setProgress(p);
    }

    // ------------------------------------------------------------------ éléments de formulaire

    private LinearLayout form() {
        LinearLayout c = Ui.vbox(this);
        c.setPadding(dp(20), dp(8), dp(20), dp(8));
        return c;
    }

    private View scroll(View content) {
        ScrollView s = new ScrollView(this);
        s.addView(content);
        return s;
    }

    private TextView section(LinearLayout c, String title) {
        TextView t = Ui.text(this, title, 13, Ui.ACCENT, true);
        t.setPadding(0, dp(14), 0, dp(4));
        c.addView(t);
        return t;
    }

    private EditText edit(LinearLayout c, String label, String value) {
        TextView l = Ui.text(this, label, 13, Ui.TEXT_DIM, false);
        l.setPadding(0, dp(8), 0, 0);
        c.addView(l);
        EditText e = new EditText(this);
        e.setText(value);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setSelectAllOnFocus(true);
        c.addView(e, Ui.lp(MATCH, WRAP));
        return e;
    }

    private static String nonEmpty(EditText e, String def) {
        String s = e.getText().toString().trim();
        return s.isEmpty() ? def : s;
    }

    private Button action(LinearLayout parent, String label, int bg, Runnable r) {
        Button b = Ui.button(this, label, bg, Color.WHITE);
        b.setOnClickListener(v -> r.run());
        parent.addView(b, Ui.lpMargins(this, MATCH, WRAP, 0, 4, 0, 4));
        return b;
    }

    private LinearLayout actionRow(LinearLayout parent) {
        LinearLayout r = Ui.hbox(this);
        parent.addView(r, Ui.lp(MATCH, WRAP));
        return r;
    }

    private Button rowAction(LinearLayout row, String label, int bg, Runnable r) {
        Button b = Ui.button(this, label, bg, Color.WHITE);
        b.setOnClickListener(v -> r.run());
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, WRAP, 1);
        p.setMargins(dp(3), dp(4), dp(3), dp(4));
        row.addView(b, p);
        return b;
    }

    /** Ligne « libellé  − valeur + ». */
    private void stepper(LinearLayout c, String label, final int[] holder, final int min, final int max) {
        LinearLayout r = Ui.hbox(this);
        r.setPadding(0, dp(6), 0, dp(6));
        r.addView(Ui.text(this, label, 15, Ui.TEXT, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        final TextView val = Ui.text(this, String.valueOf(holder[0]), 18, Ui.TEXT, true);
        val.setGravity(Gravity.CENTER);
        Button minus = Ui.button(this, "−", Ui.SURFACE, Ui.TEXT);
        Button plus = Ui.button(this, "+", Ui.SURFACE, Ui.TEXT);
        minus.setOnClickListener(v -> {
            if (holder[0] > min) holder[0]--;
            val.setText(String.valueOf(holder[0]));
        });
        plus.setOnClickListener(v -> {
            if (holder[0] < max) holder[0]++;
            val.setText(String.valueOf(holder[0]));
        });
        r.addView(minus, Ui.lp(dp(52), WRAP));
        r.addView(val, Ui.lp(dp(44), WRAP));
        r.addView(plus, Ui.lp(dp(52), WRAP));
        c.addView(r, Ui.lp(MATCH, WRAP));
    }

    static final class ColorRow {
        final MainActivity a;
        Integer value;
        final Integer inheritColor; // non nul = « hériter » autorisé
        View swatch;
        TextView txt;

        ColorRow(MainActivity a, Integer v, Integer inherit) { this.a = a; value = v; inheritColor = inherit; }

        void update() {
            int col = value != null ? value : (inheritColor != null ? inheritColor : Color.GRAY);
            GradientDrawable d = Ui.rounded(a, col, 8);
            d.setStroke(a.dp(1), 0x88FFFFFF);
            swatch.setBackground(d);
            txt.setText(value == null ? "hérité" : "");
        }
    }

    private ColorRow colorRow(LinearLayout c, String label, Integer value, Integer inheritColor) {
        final ColorRow cr = new ColorRow(this, value, inheritColor);
        LinearLayout r = Ui.hbox(this);
        r.setPadding(0, dp(8), 0, dp(8));
        r.addView(Ui.text(this, label, 15, Ui.TEXT, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        cr.txt = Ui.text(this, "", 13, Ui.TEXT_DIM, false);
        cr.txt.setPadding(0, 0, dp(8), 0);
        r.addView(cr.txt);
        cr.swatch = new View(this);
        r.addView(cr.swatch, Ui.lp(dp(64), dp(36)));
        cr.update();
        r.setOnClickListener(v -> paletteDialog(cr.inheritColor != null, col -> {
            cr.value = col;
            cr.update();
        }));
        c.addView(r, Ui.lp(MATCH, WRAP));
        return cr;
    }

    interface ColorCb { void picked(Integer color); }

    private void paletteDialog(boolean allowInherit, final ColorCb cb) {
        LinearLayout c = form();
        final AlertDialog[] holder = new AlertDialog[1];
        if (allowInherit) {
            action(c, "Hériter de la couleur du dossier", Ui.SURFACE, () -> {
                cb.picked(null);
                holder[0].dismiss();
            });
        }
        // Grille en lignes de 6 cases de largeur égale : elle occupe exactement la largeur
        // disponible du dialogue et reste centrée quel que soit l'écran.
        LinearLayout gridBox = Ui.vbox(this);
        int size = dp(36);
        LinearLayout row = null;
        for (int i = 0; i < Ui.PALETTE.length; i++) {
            final int col = Ui.PALETTE[i];
            if (i % 6 == 0) {
                row = Ui.hbox(this);
                gridBox.addView(row, Ui.lp(MATCH, dp(48)));
            }
            View sw = new View(this);
            GradientDrawable d = new GradientDrawable();
            d.setShape(GradientDrawable.OVAL);
            d.setColor(col);
            d.setStroke(dp(1), 0x88FFFFFF);
            sw.setBackground(d);
            FrameLayout cell = new FrameLayout(this);
            cell.addView(sw, new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
            cell.setOnClickListener(v -> {
                cb.picked(col);
                holder[0].dismiss();
            });
            row.addView(cell, new LinearLayout.LayoutParams(0, MATCH, 1));
        }
        c.addView(gridBox, Ui.lp(MATCH, WRAP));
        holder[0] = new AlertDialog.Builder(this).setTitle("Couleur").setView(scroll(c))
                .setNegativeButton("Annuler", null).create();
        holder[0].show();
    }

    private void confirm(String msg, Runnable yes) {
        new AlertDialog.Builder(this).setMessage(msg)
                .setPositiveButton("Supprimer", (d, w) -> yes.run())
                .setNegativeButton("Annuler", null).show();
    }

    // ------------------------------------------------------------------ propriétés d'un dossier

    private void folderDialog(final Model.Folder existing) {
        final boolean isNew = existing == null;
        final Model.Folder f = isNew ? new Model.Folder() : existing;
        if (isNew) {
            f.name = "Dossier " + (model.folders.size() + 1);
            f.bg = Ui.PALETTE[(model.folders.size() * 5 + 5) % 24];
        }
        LinearLayout c = form();
        final EditText name = edit(c, "Nom du dossier", f.name);
        section(c, "Apparence");
        final ColorRow bg = colorRow(c, "Couleur du dossier", f.bg, null);
        final ColorRow fg = colorRow(c, "Couleur du texte", f.fg, null);
        final int[] cols = {f.columns};
        stepper(c, "Boutons en largeur", cols, 1, 8);

        final Runnable apply = () -> {
            f.name = nonEmpty(name, "Dossier");
            f.bg = bg.value;
            f.fg = fg.value;
            f.columns = cols[0];
            if (isNew && !model.folders.contains(f)) model.folders.add(f);
            save();
        };

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Nouveau dossier" : "Propriétés du dossier")
                .setView(scroll(c))
                .setPositiveButton("OK", (d, w) -> { apply.run(); rebuild(); })
                .setNegativeButton("Annuler", null)
                .create();

        if (!isNew) {
            section(c, "Actions");
            action(c, "+ Ajouter un bouton", 0xFF2E7D32, () -> {
                apply.run();
                dlg.dismiss();
                rebuild();
                Model.Btn b = new Model.Btn();
                b.name = "Son " + (f.buttons.size() + 1);
                buttonDialog(f, b, true);
            });
            action(c, "Dupliquer le dossier", Ui.SURFACE, () -> {
                apply.run();
                dlg.dismiss();
                int i = model.folders.indexOf(f);
                model.folders.add(i + 1, f.duplicate());
                save();
                rebuild();
                toast("Dossier dupliqué", false);
            });
            LinearLayout r = actionRow(c);
            rowAction(r, "▲ Monter", Ui.SURFACE, () -> {
                apply.run();
                dlg.dismiss();
                int i = model.folders.indexOf(f);
                if (i > 0) { model.folders.remove(i); model.folders.add(i - 1, f); save(); }
                rebuild();
            });
            rowAction(r, "▼ Descendre", Ui.SURFACE, () -> {
                apply.run();
                dlg.dismiss();
                int i = model.folders.indexOf(f);
                if (i >= 0 && i < model.folders.size() - 1) { model.folders.remove(i); model.folders.add(i + 1, f); save(); }
                rebuild();
            });
            action(c, "Supprimer le dossier", 0xFF8E2424, () -> {
                dlg.dismiss();
                confirm("Supprimer le dossier « " + f.name + " » et ses " + f.buttons.size() + " bouton(s) ?", () -> {
                    for (Model.Btn b : f.buttons) engine.stop(b.id);
                    model.folders.remove(f);
                    save();
                    rebuild();
                });
            });
        }
        dlg.show();
    }

    // ------------------------------------------------------------------ propriétés d'un bouton

    private static int indexOf(int[] arr, int v) {
        int best = 0;
        for (int i = 0; i < arr.length; i++)
            if (Math.abs(arr[i] - v) < Math.abs(arr[best] - v)) best = i;
        return best;
    }

    private Spinner spinner(String[] labels, int selected) {
        Spinner s = new Spinner(this, Spinner.MODE_DIALOG);
        ArrayAdapter<String> a = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(a);
        s.setSelection(selected);
        return s;
    }

    private CheckBox check(String label, boolean on) {
        CheckBox cb = new CheckBox(this);
        cb.setText(label);
        cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        cb.setTextColor(Ui.TEXT);
        cb.setChecked(on);
        cb.setMinHeight(dp(44));
        return cb;
    }

    private void buttonDialog(final Model.Folder f, final Model.Btn b, final boolean isNew) {
        final Model.Btn d = b.draft();
        final float originalVolume = b.volume;
        LinearLayout c = form();
        final EditText name = edit(c, "Nom du bouton", d.name);

        // --- son
        section(c, "Son");
        final TextView soundLbl = Ui.text(this, d.soundPath == null ? "Aucun son affecté"
                : (d.soundLabel != null ? d.soundLabel : "(fichier)"), 14, Ui.TEXT, false);
        soundLbl.setPadding(0, 0, 0, dp(4));
        c.addView(soundLbl);
        final SoundTarget target = new SoundTarget(d, soundLbl, name);
        LinearLayout r1 = actionRow(c);
        rowAction(r1, "Fichier du téléphone", 0xFF1565C0, () -> pickFile(target));
        rowAction(r1, "Lien web (URL)", 0xFF1565C0, () -> urlDialog(target));
        LinearLayout r2 = actionRow(c);
        rowAction(r2, "Retirer le son", 0xFF5D4037, () -> {
            d.soundPath = null;
            d.soundLabel = null;
            soundLbl.setText("Aucun son affecté");
        });

        // --- volume
        final TextView volLbl = Ui.text(this, "Volume : " + Math.round(d.volume * 100) + " %", 15, Ui.TEXT, false);
        volLbl.setPadding(0, dp(12), 0, 0);
        c.addView(volLbl);
        final SeekBar vol = new SeekBar(this);
        vol.setMax(100);
        vol.setProgress(Math.round(d.volume * 100));
        vol.setOnSeekBarChangeListener(new SeekListener((p, u) -> {
            volLbl.setText("Volume : " + p + " %");
            d.volume = p / 100f;
            engine.setVolume(b.id, d.volume); // aperçu en direct si le son joue
        }, null));
        c.addView(vol, Ui.lpMargins(this, MATCH, dp(40), 0, 0, 0, 0));

        // --- lecture
        section(c, "Lecture");
        final CheckBox loop = check("Répétition du son en boucle", d.loop);
        c.addView(loop);
        LinearLayout repRow = Ui.hbox(this);
        final CheckBox rep = check("Répéter toutes les", d.interval);
        repRow.addView(rep, new LinearLayout.LayoutParams(0, WRAP, 1));
        final Spinner intSp = spinner(INTERVAL_LABELS, indexOf(INTERVALS, d.intervalSec));
        repRow.addView(intSp, Ui.lp(WRAP, WRAP));
        c.addView(repRow, Ui.lp(MATCH, WRAP));

        final LinearLayout rndRow = Ui.hbox(this);
        final CheckBox rnd = check("Aléatoire sur la répétition", d.random && d.interval);
        rndRow.addView(rnd, new LinearLayout.LayoutParams(0, WRAP, 1));
        String[] pctLabels = new String[PCTS.length];
        for (int i = 0; i < PCTS.length; i++) pctLabels[i] = "± " + PCTS[i] + " %";
        final Spinner pctSp = spinner(pctLabels, indexOf(PCTS, d.randomPct));
        rndRow.addView(pctSp, Ui.lp(WRAP, WRAP));
        c.addView(rndRow, Ui.lp(MATCH, WRAP));
        final TextView rndHint = Ui.text(this, "Nécessite que « Répéter toutes les » soit cochée.", 12, Ui.TEXT_DIM, false);
        c.addView(rndHint);

        final Runnable syncChecks = () -> {
            boolean on = rep.isChecked();
            rnd.setEnabled(on);
            pctSp.setEnabled(on);
            rndRow.setAlpha(on ? 1f : 0.4f);
            rndHint.setVisibility(on ? View.GONE : View.VISIBLE);
        };
        loop.setOnCheckedChangeListener((v, on) -> { if (on) rep.setChecked(false); });
        rep.setOnCheckedChangeListener((v, on) -> {
            if (on) loop.setChecked(false);
            else rnd.setChecked(false);
            syncChecks.run();
        });
        syncChecks.run();

        // --- fondus (montée / baisse progressive du volume)
        LinearLayout fadeRow = Ui.hbox(this);
        fadeRow.addView(Ui.text(this, "Fondu", 15, Ui.TEXT, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        final Spinner fadeSp = spinner(FADE_LABELS, Math.max(0, Math.min(3, d.fade)));
        fadeRow.addView(fadeSp, Ui.lp(WRAP, WRAP));
        c.addView(fadeRow, Ui.lpMargins(this, MATCH, WRAP, 0, 8, 0, 0));
        final LinearLayout fadeSecRow = Ui.hbox(this);
        fadeSecRow.addView(Ui.text(this, "Durée du fondu", 15, Ui.TEXT, false), new LinearLayout.LayoutParams(0, WRAP, 1));
        final Spinner fadeSecSp = spinner(FADE_SEC_LABELS, Math.max(1, Math.min(3, d.fadeSec)) - 1);
        fadeSecRow.addView(fadeSecSp, Ui.lp(WRAP, WRAP));
        c.addView(fadeSecRow, Ui.lp(MATCH, WRAP));
        final Runnable syncFade = () -> {
            boolean on = fadeSp.getSelectedItemPosition() > 0;
            fadeSecSp.setEnabled(on);
            fadeSecRow.setAlpha(on ? 1f : 0.4f);
        };
        fadeSp.setOnItemSelectedListener(new SpinnerListener(syncFade));
        syncFade.run();

        // --- apparence
        section(c, "Apparence");
        final ColorRow bg = colorRow(c, "Couleur du bouton", d.bg, f.bg);
        final ColorRow fg = colorRow(c, "Couleur du texte", d.fg, f.fg);
        final int[] span = {Math.max(1, Math.min(d.span, f.columns))};
        stepper(c, "Largeur (en cases)", span, 1, Math.max(1, f.columns));

        final Runnable apply = () -> {
            d.name = nonEmpty(name, "Son");
            d.bg = bg.value;
            d.fg = fg.value;
            d.span = span[0];
            d.loop = loop.isChecked();
            d.interval = rep.isChecked();
            d.intervalSec = INTERVALS[intSp.getSelectedItemPosition()];
            d.random = rnd.isChecked() && d.interval;
            d.randomPct = PCTS[pctSp.getSelectedItemPosition()];
            d.fade = fadeSp.getSelectedItemPosition();
            d.fadeSec = fadeSecSp.getSelectedItemPosition() + 1;
            b.assign(d);
            if (isNew && !f.buttons.contains(b)) f.buttons.add(b);
            save();
            engine.updateConfig(b);
        };

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(isNew ? "Nouveau bouton" : "Propriétés du bouton")
                .setView(scroll(c))
                .setPositiveButton("OK", (x, w) -> { apply.run(); rebuild(); })
                .setNegativeButton("Annuler", (x, w) -> engine.setVolume(b.id, originalVolume))
                .create();
        dlg.setOnCancelListener(x -> engine.setVolume(b.id, originalVolume));
        dlg.setOnDismissListener(x -> { if (pendingTarget == target) pendingTarget = null; });

        if (!isNew) {
            section(c, "Actions");
            action(c, "Dupliquer le bouton", Ui.SURFACE, () -> {
                apply.run();
                dlg.dismiss();
                Model.Btn copy = b.duplicate();
                copy.name = b.name + " (copie)";
                f.buttons.add(f.buttons.indexOf(b) + 1, copy);
                save();
                rebuild();
            });
            LinearLayout r = actionRow(c);
            rowAction(r, "◀ Avancer", Ui.SURFACE, () -> {
                apply.run();
                dlg.dismiss();
                int i = f.buttons.indexOf(b);
                if (i > 0) { f.buttons.remove(i); f.buttons.add(i - 1, b); save(); }
                rebuild();
            });
            rowAction(r, "Reculer ▶", Ui.SURFACE, () -> {
                apply.run();
                dlg.dismiss();
                int i = f.buttons.indexOf(b);
                if (i >= 0 && i < f.buttons.size() - 1) { f.buttons.remove(i); f.buttons.add(i + 1, b); save(); }
                rebuild();
            });
            if (model.folders.size() > 1) {
                action(c, "Déplacer vers un autre dossier…", Ui.SURFACE, () -> {
                    apply.run();
                    dlg.dismiss();
                    moveDialog(f, b);
                });
            }
            action(c, "Supprimer le bouton", 0xFF8E2424, () -> {
                dlg.dismiss();
                confirm("Supprimer le bouton « " + b.name + " » ?", () -> {
                    engine.stop(b.id);
                    f.buttons.remove(b);
                    save();
                    rebuild();
                });
            });
        }
        dlg.show();
    }

    private void moveDialog(final Model.Folder from, final Model.Btn b) {
        final List<Model.Folder> others = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Model.Folder f : model.folders) if (f != from) { others.add(f); names.add(f.name); }
        new AlertDialog.Builder(this).setTitle("Déplacer vers…")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    Model.Folder to = others.get(which);
                    from.buttons.remove(b);
                    to.buttons.add(b);
                    save();
                    rebuild();
                })
                .setNegativeButton("Annuler", (d, w) -> rebuild())
                .show();
    }

    // ------------------------------------------------------------------ origine des sons

    private void pickFile(SoundTarget t) {
        pendingTarget = t;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/*", "application/ogg"});
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (Exception e) {
            Intent g = new Intent(Intent.ACTION_GET_CONTENT);
            g.addCategory(Intent.CATEGORY_OPENABLE);
            g.setType("audio/*");
            try { startActivityForResult(g, REQ_PICK); } catch (Exception e2) { toast("Aucun sélecteur de fichiers disponible", true); }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        SoundTarget t = pendingTarget;
        if (t == null) return;
        Uri uri = data.getData();
        SoundImporter.importUri(this, uri, progress(t, "Import du son…", null));
    }

    private SoundImporter.Callback progress(final SoundTarget t, String title, final Runnable after) {
        final AlertDialog pd = new AlertDialog.Builder(this).setTitle(title)
                .setMessage("Préparation…").setCancelable(false).create();
        pd.show();
        return new ProgressCb(this, pd, t, after);
    }

    /** Listener de glissière (classe nommée : l'outil d8 utilisé gère mal les classes anonymes). */
    static final class SpinnerListener implements android.widget.AdapterView.OnItemSelectedListener {
        private final Runnable r;
        SpinnerListener(Runnable r) { this.r = r; }
        @Override public void onItemSelected(android.widget.AdapterView<?> p, View v, int pos, long id) { r.run(); }
        @Override public void onNothingSelected(android.widget.AdapterView<?> p) { }
    }

    static final class SeekListener implements SeekBar.OnSeekBarChangeListener {
        interface Change { void on(int progress, boolean fromUser); }
        private final Change change;
        private final Runnable stop;
        SeekListener(Change c, Runnable s) { change = c; stop = s; }
        @Override public void onProgressChanged(SeekBar s, int p, boolean u) { change.on(p, u); }
        @Override public void onStartTrackingTouch(SeekBar s) { }
        @Override public void onStopTrackingTouch(SeekBar s) { if (stop != null) stop.run(); }
    }

    static final class ProgressCb implements SoundImporter.Callback {
        final MainActivity a;
        private final AlertDialog pd;
        private final SoundTarget t;
        private final Runnable after;
        ProgressCb(MainActivity a, AlertDialog pd, SoundTarget t, Runnable after) { this.a = a; this.pd = pd; this.t = t; this.after = after; }

        @Override public void onProgress(long bytes, long total) {
            try {
                pd.setMessage(total > 0
                        ? String.format(Locale.FRANCE, "%.1f / %.1f Mo", bytes / 1048576.0, total / 1048576.0)
                        : String.format(Locale.FRANCE, "%.1f Mo", bytes / 1048576.0));
            } catch (Exception ignored) { }
        }
        @Override public void onDone(String path, String label) {
            try { pd.dismiss(); } catch (Exception ignored) { }
            t.apply(path, label);
            a.toast("Son affecté : " + label + " — validez avec OK", true);
            if (after != null) after.run();
        }
        @Override public void onError(String message) {
            try { pd.dismiss(); } catch (Exception ignored) { }
            a.toast(message, true);
        }
    }


    private void urlDialog(final SoundTarget t) {
        LinearLayout c = form();
        TextView info = Ui.text(this, "Adresse directe d'un fichier audio (mp3, ogg, wav, m4a…).", 13, Ui.TEXT_DIM, false);
        c.addView(info);
        final EditText e = new EditText(this);
        e.setHint("https://…/son.mp3");
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        c.addView(e, Ui.lp(MATCH, WRAP));
        new AlertDialog.Builder(this).setTitle("Lien web").setView(c)
                .setPositiveButton("Télécharger", (d, w) -> {
                    String u = e.getText().toString().trim();
                    if (!u.startsWith("http")) u = "https://" + u;
                    SoundImporter.download(this, u, null, null, null, progress(t, "Téléchargement…", null));
                })
                .setNegativeButton("Annuler", null).show();
    }

    // ------------------------------------------------------------------ aide

    private void helpDialog() {
        new AlertDialog.Builder(this).setTitle("SFX Ambiance — mode d'emploi")
                .setMessage("• Appui court sur un bouton : jouer / arrêter le son.\n"
                        + "• Glissière sous le bouton : volume propre à ce son.\n"
                        + "• Appui long sur un bouton ou un dossier : propriétés.\n"
                        + "• Appui court sur un dossier : le replier / déplier.\n"
                        + "• « + » dans un dossier : nouveau bouton.\n\n"
                        + "Les sons sont joués en parallèle de votre lecteur de musique sans l'interrompre. "
                        + "Le volume de chaque bouton s'applique à l'intérieur du volume « multimédia » du téléphone.\n\n"
                        + "▶ = en lecture · ⏱ = en attente de la prochaine répétition · ≈ = répétition aléatoire (bouton en surbrillance renforcée)."
                        + "\n\nLogiciel libre sous licence GNU GPL version 3 ou ultérieure : "
                        + "vous pouvez l'utiliser, l'étudier, le modifier et le redistribuer selon les termes de cette licence. "
                        + "Fourni sans aucune garantie.\n"
                        + "Code source : github.com/TheZuzul/SFX-Ambiance")
                .setPositiveButton("OK", null).show();
    }
}
