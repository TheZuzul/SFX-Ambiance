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
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/**
 * Moteur de lecture. Chaque bouton actif possède son propre MediaPlayer.
 * Aucune demande de "focus audio" n'est faite : les lecteurs de musique du
 * téléphone ne sont donc ni mis en pause, ni baissés, ni arrêtés.
 */
public final class AudioEngine {

    public interface Listener {
        void onStateChanged();
        void onError(String message);
    }

    private static AudioEngine instance;

    public static synchronized AudioEngine get(Context c) {
        if (instance == null) instance = new AudioEngine(c.getApplicationContext());
        return instance;
    }

    static final class Voice {
        final Model.Btn cfg;
        final String path;
        MediaPlayer mp;
        boolean prepared;
        boolean released;
        boolean pendingRestart;
        Runnable timer;
        float fadeGain = 1f;      // multiplicateur de fondu (0..1)
        Runnable fadeTask;        // rampe de volume en cours
        Runnable endFadeTimer;    // déclenche le fondu de sortie avant la fin naturelle

        Voice(Model.Btn b) { cfg = b; path = b.soundPath; }
    }

    private final Context app;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Voice> voices = new HashMap<>();
    private final Random rnd = new Random();
    private Listener listener;
    private PowerManager.WakeLock wakeLock;

    private AudioEngine(Context app) { this.app = app; }

    public void setListener(Listener l) { listener = l; }

    public boolean isActive(String id) { return voices.containsKey(id); }

    /** Vrai si le son est réellement en train d'être joué (et pas en attente de répétition). */
    public boolean isSounding(String id) {
        Voice v = voices.get(id);
        if (v == null || !v.prepared || v.released || v.mp == null) return false;
        try { return v.mp.isPlaying(); } catch (Exception e) { return false; }
    }

    public int activeCount() { return voices.size(); }

    public void toggle(Model.Btn b) {
        if (isActive(b.id)) stop(b.id); else start(b);
    }

    public void start(Model.Btn b) {
        if (b.soundPath == null) return;
        stopQuiet(b.id);
        final Voice v = new Voice(b);
        voices.put(b.id, v);
        MediaPlayer mp = new MediaPlayer();
        v.mp = mp;
        try {
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setDataSource(b.soundPath);
            mp.setLooping(b.loop);
            applyVolume(v);
            mp.setOnPreparedListener(p -> {
                if (v.released) return;
                v.prepared = true;
                playNow(v);
            });
            mp.setOnCompletionListener(p -> onComplete(v));
            mp.setOnErrorListener((p, what, extra) -> {
                fail(v, "Lecture impossible du son « " + v.cfg.name + " » (" + what + "/" + extra + ")");
                return true;
            });
            mp.prepareAsync();
        } catch (Exception e) {
            fail(v, "Fichier illisible pour « " + b.name + " » : " + e.getMessage());
            return;
        }
        changed();
    }

    private static boolean fadeIn(Model.Btn b) { return (b.fade & 1) != 0; }
    private static boolean fadeOut(Model.Btn b) { return (b.fade & 2) != 0; }
    private static long fadeMs(Model.Btn b) { return Math.max(1, Math.min(3, b.fadeSec)) * 1000L; }

    private void playNow(Voice v) {
        if (v.released) return;
        cancelFade(v);
        cancelEndFade(v);
        v.fadeGain = fadeIn(v.cfg) ? 0f : 1f;
        applyVolume(v);
        try {
            v.mp.seekTo(0);
            v.mp.start();
        } catch (Exception e) {
            fail(v, "Lecture impossible : " + e.getMessage());
            return;
        }
        if (fadeIn(v.cfg)) ramp(v, 1f, fadeMs(v.cfg), null);
        if (fadeOut(v.cfg) && !v.cfg.loop) scheduleEndFade(v);
        if (v.cfg.interval && !v.cfg.loop) schedule(v);
        changed();
    }

    /** Fondu de sortie juste avant la fin naturelle d'un son joué une fois (ou répété). */
    private void scheduleEndFade(final Voice v) {
        int dur;
        try { dur = v.mp.getDuration(); } catch (Exception e) { return; }
        long ms = fadeMs(v.cfg);
        if (dur <= 0) return;
        if (ms * 2 > dur) ms = dur / 2;          // son très court : fondu raccourci
        final long fms = ms;
        v.endFadeTimer = () -> {
            v.endFadeTimer = null;
            if (!v.released) ramp(v, 0f, fms, null);
        };
        handler.postDelayed(v.endFadeTimer, Math.max(0, dur - ms));
    }

    /** Variation progressive du volume (pas de 40 ms ; actif seulement pendant un fondu). */
    private void ramp(final Voice v, final float target, final long ms, final Runnable done) {
        cancelFade(v);
        final float from = v.fadeGain;
        final long t0 = SystemClock.uptimeMillis();
        v.fadeTask = new Ramp(this, v, from, target, t0, ms, done);
        handler.post(v.fadeTask);
    }

    /** Une étape de rampe de volume, reprogrammée toutes les 40 ms jusqu'à la cible. */
    static final class Ramp implements Runnable {
        final AudioEngine e; final Voice v; final float from, target; final long t0, ms; final Runnable done;
        Ramp(AudioEngine e, Voice v, float from, float target, long t0, long ms, Runnable done) {
            this.e = e; this.v = v; this.from = from; this.target = target; this.t0 = t0; this.ms = ms; this.done = done;
        }
        @Override public void run() {
            float k = Math.min(1f, (SystemClock.uptimeMillis() - t0) / (float) ms);
            v.fadeGain = from + (target - from) * k;
            e.applyVolume(v);
            if (k < 1f) e.handler.postDelayed(this, 40);
            else {
                if (v.fadeTask == this) v.fadeTask = null;
                if (done != null) done.run();
            }
        }
    }

    private void cancelFade(Voice v) {
        if (v.fadeTask != null) { handler.removeCallbacks(v.fadeTask); v.fadeTask = null; }
    }

    private void cancelEndFade(Voice v) {
        if (v.endFadeTimer != null) { handler.removeCallbacks(v.endFadeTimer); v.endFadeTimer = null; }
    }

    /** Programme la prochaine lecture (intervalle mesuré depuis le début de la lecture). */
    private void schedule(final Voice v) {
        cancelTimer(v);
        double factor = 1.0;
        if (v.cfg.random) {
            double p = Math.max(0, Math.min(100, v.cfg.randomPct)) / 100.0;
            factor = 1.0 + (rnd.nextDouble() * 2.0 - 1.0) * p;
        }
        long delay = Math.max(500L, (long) (v.cfg.intervalSec * 1000L * factor));
        v.timer = () -> {
            v.timer = null;
            if (v.released) return;
            boolean playing;
            try { playing = v.mp.isPlaying(); } catch (Exception e) { playing = false; }
            if (playing) v.pendingRestart = true;   // le son est plus long que l'intervalle
            else playNow(v);
        };
        handler.postDelayed(v.timer, delay);
    }

    private void onComplete(Voice v) {
        if (v.released) return;
        if (v.cfg.interval && !v.cfg.loop) {
            if (v.pendingRestart) {
                v.pendingRestart = false;
                playNow(v);
            } else {
                changed(); // en attente de la prochaine répétition
            }
        } else if (!v.cfg.loop) {
            stop(v.cfg.id);
        }
    }

    private void cancelTimer(Voice v) {
        if (v.timer != null) {
            handler.removeCallbacks(v.timer);
            v.timer = null;
        }
    }

    private void applyVolume(Voice v) {
        float x = Math.max(0f, Math.min(1f, v.cfg.volume));
        float g = x * x * Math.max(0f, Math.min(1f, v.fadeGain)); // courbe perceptive × fondu
        try { v.mp.setVolume(g, g); } catch (Exception ignored) { }
    }

    public void setVolume(String id, float vol) {
        Voice v = voices.get(id);
        if (v == null) return;
        v.cfg.volume = vol;
        applyVolume(v);
    }

    /** À appeler après modification des propriétés d'un bouton. */
    public void updateConfig(Model.Btn b) {
        Voice v = voices.get(b.id);
        if (v == null) return;
        if (v.cfg != b || b.soundPath == null || !b.soundPath.equals(v.path)) {
            if (b.soundPath == null) stop(b.id); else start(b);
            return;
        }
        try { v.mp.setLooping(b.loop); } catch (Exception ignored) { }
        applyVolume(v);
        if (!(b.interval && !b.loop)) {
            cancelTimer(v);
            v.pendingRestart = false;
            if (!b.loop && !isSounding(b.id)) { stop(b.id); return; }
        } else if (v.timer == null && v.prepared) {
            schedule(v);
        }
        changed();
    }

    public void stop(String id) {
        if (stopFaded(id)) changed();
    }

    /** Arrêt demandé par l'utilisateur : fondu de sortie si l'option est cochée. */
    private boolean stopFaded(String id) {
        final Voice v = voices.get(id);
        if (v == null) return false;
        boolean sounding;
        try { sounding = v.prepared && v.mp.isPlaying(); } catch (Exception e) { sounding = false; }
        if (!fadeOut(v.cfg) || !sounding || v.fadeGain <= 0.01f) return stopQuiet(id);
        voices.remove(id);                 // le bouton apparaît arrêté tout de suite
        v.released = true;                 // plus de répétition ni d'événement de fin
        cancelTimer(v);
        cancelEndFade(v);
        long ms = (long) (fadeMs(v.cfg) * Math.max(0.2f, v.fadeGain));
        ramp(v, 0f, ms, () -> releasePlayer(v));
        return true;
    }

    private boolean stopQuiet(String id) {
        Voice v = voices.remove(id);
        if (v == null) return false;
        v.released = true;
        cancelTimer(v);
        cancelEndFade(v);
        cancelFade(v);
        releasePlayer(v);
        return true;
    }

    private static void releasePlayer(Voice v) {
        try { v.mp.stop(); } catch (Exception ignored) { }
        try { v.mp.release(); } catch (Exception ignored) { }
    }

    public void stopAll() {
        for (String id : new ArrayList<>(voices.keySet())) stopFaded(id);
        changed();
    }

    private void fail(Voice v, String msg) {
        stopQuiet(v.cfg.id);
        changed();
        if (listener != null) listener.onError(msg);
    }

    private void changed() {
        updateWakeLock();
        PlaybackService.sync(app, voices.size());
        if (listener != null) listener.onStateChanged();
    }

    /** Garde le processeur éveillé tant qu'un son est actif (répétitions écran éteint). */
    private void updateWakeLock() {
        try {
            if (!voices.isEmpty()) {
                if (wakeLock == null) {
                    PowerManager pm = (PowerManager) app.getSystemService(Context.POWER_SERVICE);
                    wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Ambiance:playback");
                    wakeLock.setReferenceCounted(false);
                }
                if (!wakeLock.isHeld()) wakeLock.acquire();
            } else if (wakeLock != null && wakeLock.isHeld()) {
                wakeLock.release();
            }
        } catch (Exception ignored) {
        }
    }
}
