package example.showcase;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.audio.Sound;
import edenmod.api.ModApi;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * Custom sounds from the mod folder (sounds/*.ogg, synthesized by sound/gen_sounds.py - no recordings or samples).
 *
 * The game uses libGDX, so a mod loads its own file with  Gdx.audio.newSound(Gdx.files.absolute(path))  on the game
 * thread (any callback is fine) and plays it with play() / loop(). libGDX sounds are not positional, so the mod
 * does "3D" itself: volume falls off with distance and the pan follows where the camera looks. It also follows the
 * game's own sound switch and volume (GameBridge.soundOn / soundVolume).
 *
 * If a file is missing the mod falls back to one of the game's OWN sounds by id (GameBridge.gameSound).
 */
final class Sounds {
    private Sounds() {}

    private static Sound chime, music;
    private static boolean loaded;
    /** music box piece id -> libGDX loop id */
    private static final Map<Long, Long> LOOPS = new HashMap<>();
    private static final int MAX_LOOPS = 4;

    private static Sound load(String name) {
        try {
            File dir = ModApi.modFolder(ShowcaseMod.ID);
            File f = dir == null ? null : new File(dir, "sounds/" + name);
            if (f != null && f.isFile() && Gdx.audio != null) return Gdx.audio.newSound(Gdx.files.absolute(f.getAbsolutePath()));
            ModApi.warn(ShowcaseMod.ID, "sound " + name + " not found (" + f + "), using a game sound instead");
        } catch (Throwable t) {
            ModApi.warn(ShowcaseMod.ID, "could not load sound " + name + ": " + t);
        }
        return null;
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;                                     // load once per session, lazily (the audio system is up by then)
        chime = load("chime.ogg");
        music = load("musicbox.ogg");
        ModApi.log(ShowcaseMod.ID, "sounds: chime " + (chime != null ? "loaded" : "missing") + ", music box " + (music != null ? "loaded" : "missing"));
    }

    /** {volume 0..1, pan -1..1} for a sound at piece c heard by the player */
    private static float[] spatial(net.osaris.alchemist.d.c c, float baseVol, float range) {
        net.osaris.alchemist.c.x p = GameBridge.player();
        if (p == null) return new float[]{0f, 0f};
        float dx = c.ak.x - p.ak.x, dy = c.ak.y + 1f - (p.ak.y + 1.6f), dz = c.ak.z - p.ak.z;
        float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        float vol = baseVol * GameBridge.soundVolume() * Math.max(0f, 1f - d / range);
        float pan = 0f;
        com.badlogic.gdx.graphics.PerspectiveCamera cam = GameBridge.camera();
        if (cam != null && d > 0.5f) {                     // camera right = direction x up, in the horizontal plane
            float rx = -cam.direction.z, rz = cam.direction.x, rl = (float) Math.hypot(rx, rz);
            if (rl > 1e-4f) pan = Math.max(-0.8f, Math.min(0.8f, (dx * rx + dz * rz) / (rl * Math.max(0.5f, (float) Math.hypot(dx, dz)))));
        }
        return new float[]{Math.min(1f, vol), pan};
    }

    /** one-shot: the lamp chime */
    static void chime(net.osaris.alchemist.d.c c) {
        if (!GameBridge.soundOn()) return;
        ensureLoaded();
        if (chime == null) { GameBridge.gameSound(87, c, 0.6f); return; }      // fallback: a game beep
        float[] s = spatial(c, 0.9f, 30f);
        try { chime.play(s[0], 1f, s[1]); } catch (Throwable ignored) {}
    }

    /** every frame: start / update / stop the music box loops */
    static void frame() {
        boolean active = ModApi.isOn(ShowcaseMod.ID) && GameBridge.soundOn();
        net.osaris.alchemist.c.x p = GameBridge.player();
        Set<Long> keep = new HashSet<>();
        if (active && p != null) {
            ensureLoaded();
            float range = ShowcaseConfig.musicRange;
            for (net.osaris.alchemist.d.c c : GameBridge.near(p.ak.x, p.ak.z, range)) {
                if (!Pieces.MUSICBOX.equals(GameBridge.role(c)) || !Devices.isOn(c) || keep.contains(c.A)) continue;
                if (music == null) continue;               // no fallback loop: the game has no fitting sound
                float[] s = spatial(c, ShowcaseConfig.musicVolume, range);
                if (s[0] <= 0.001f) continue;
                Long id = LOOPS.get(c.A);
                try {
                    if (id == null) {
                        if (LOOPS.size() >= MAX_LOOPS) continue;
                        long l = music.loop(s[0], 1f, s[1]);
                        if (l == -1L) continue;            // no free voice right now
                        LOOPS.put(c.A, l);
                    } else music.setPan(id, s[1], s[0]);
                } catch (Throwable t) { continue; }
                keep.add(c.A);
            }
        }
        for (Iterator<Map.Entry<Long, Long>> it = LOOPS.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Long, Long> e = it.next();
            if (keep.contains(e.getKey())) continue;
            try { if (music != null) music.stop(e.getValue()); } catch (Throwable ignored) {}
            it.remove();
        }
    }

    static int playing() { return LOOPS.size(); }

    /** /showcase sound: plays the chime at the player */
    static String test() {
        ensureLoaded();
        net.osaris.alchemist.c.x p = GameBridge.player();
        if (chime != null) { try { chime.play(0.9f * GameBridge.soundVolume()); } catch (Throwable ignored) {} return "chime.ogg played"; }
        if (p != null) GameBridge.gameSound(87, p, 0.6f);
        return "chime.ogg missing, played a game sound instead";
    }
}
