package example.showcase;

import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector3;
import edenmod.api.ModApi;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Interactive and animated pieces: lamp, fan, music box (and the platform, which only needs to be found).
 *
 * State. Each switchable piece is ON or OFF. The state is kept per entity id and mirrored into the main sub-part's
 * state value (dB.m = 1 / 0). The game saves that value with the world, so a lamp that was on is on again after
 * loading, without any save code in the mod. The game's light part (uid 32, a child of the lamp) also follows it.
 *
 * One use, two calls. In singleplayer the game runs a local server: one use reaches onPieceUse for the server copy
 * AND the client copy of the piece. Toggling on each call would switch twice (= nothing). So a use is counted once
 * per piece id within 0.35 s, whoever the user object is.
 *
 * Animation. onFrame advances time-based values (fan speed / angle, lid opening) with the frame time, and
 * onPieceMatrix applies them to the sub-parts: rotate / translate the Matrix4, or hide a sub-part by moving it far
 * below the world and scaling it to nothing (it then has no collision either).
 */
final class Devices {
    private Devices() {}

    /** piece id -> on */
    private static final Map<Long, Boolean> ON = new ConcurrentHashMap<>();
    /** piece id -> {eased 0..1 "how on" value, fan angle in degrees, drum angle} */
    private static final Map<Long, float[]> ANIM = new ConcurrentHashMap<>();
    private static final Map<Long, Long> LAST_USE = new ConcurrentHashMap<>();
    /** every copy (client / local server) of our switchable pieces, to keep their saved state in sync */
    private static final Map<net.osaris.alchemist.d.c, Boolean> COPIES = new java.util.WeakHashMap<>();

    static boolean switchable(String role) { return Pieces.LAMP.equals(role) || Pieces.FAN.equals(role) || Pieces.MUSICBOX.equals(role); }

    static boolean isOn(net.osaris.alchemist.d.c c) {
        Boolean o = ON.get(c.A);
        return o != null ? o : (c.dB != null && c.dB.m > 0.5f);
    }

    // ------------------------------------------------------------------ onPieceUse
    static boolean onUse(Object part, Object user) {
        net.osaris.alchemist.d.c c = GameBridge.pieceOf(part);
        String r = GameBridge.role(c);
        if (r == null) return false;                       // not ours: let other mods / the game handle it
        if (!switchable(r)) return true;                   // e.g. the platform: nothing to use (and no elevator ride)
        long now = System.nanoTime();
        Long last = LAST_USE.get(c.A);
        if (last != null && now - last < 350_000_000L) return true;   // same use, second copy
        LAST_USE.put(c.A, now);
        if (!ModApi.isOn(ShowcaseMod.ID)) {                // switched off in the F8 menu: no gameplay
            GameBridge.say("Showcase Example is switched off in the mod menu (F8 or /mods)");
            return true;
        }
        boolean on = !isOn(c);
        set(c, on);
        switch (r) {
            case Pieces.LAMP:
                if (ShowcaseConfig.lampChime) Sounds.chime(c);
                if (ShowcaseConfig.chatMessages) GameBridge.say("Showcase Lamp " + (on ? "on" : "off"));
                break;
            case Pieces.FAN:
                GameBridge.gameSound(4, c, 0.6f);          // a game sound by id: the switch click
                if (ShowcaseConfig.chatMessages) GameBridge.say("Showcase Fan " + (on ? "on" : "off"));
                break;
            case Pieces.MUSICBOX:
                GameBridge.gameSound(4, c, 0.5f);
                if (ShowcaseConfig.chatMessages) GameBridge.say(on ? "Showcase Music Box: playing" : "Showcase Music Box: stopped");
                break;
            default: break;
        }
        return true;
    }

    static void set(net.osaris.alchemist.d.c c, boolean on) {
        ON.put(c.A, on);
        for (net.osaris.alchemist.d.c o : new java.util.ArrayList<>(COPIES.keySet()))
            if (o != null && o.A == c.A && o.dB != null) o.dB.m = on ? 1f : 0f;
        if (c.dB != null) c.dB.m = on ? 1f : 0f;
    }

    // ------------------------------------------------------------------ onPieceUpdate
    static void tick(Object part) {
        net.osaris.alchemist.d.c c = GameBridge.pieceOf(part);
        String r = GameBridge.role(c);
        if (r == null) return;
        if (c.dL != null) c.dL.setZero();                  // behaviour 35 would otherwise lift the piece like an elevator
        GameBridge.remember(c);
        if (!switchable(r) || c.A <= 0L || c.dB == null) return;
        COPIES.put(c, Boolean.TRUE);
        Boolean on = ON.get(c.A);
        if (on == null) ON.put(c.A, c.dB.m > 0.5f);        // first time this session (e.g. after loading): saved state
        else c.dB.m = on ? 1f : 0f;                        // keep every copy's saved state = ours
    }

    // ------------------------------------------------------------------ onFrame
    private static long lastFrame;

    static void frame() {
        long now = System.nanoTime();
        float dt = lastFrame == 0 ? 0f : Math.min(0.1f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        boolean modOn = ModApi.isOn(ShowcaseMod.ID);
        java.util.Set<Long> done = new java.util.HashSet<>();
        for (net.osaris.alchemist.d.c c : GameBridge.seen()) {
            String r = GameBridge.role(c);
            if (!switchable(r) || !done.add(c.A)) continue;
            float[] a = ANIM.computeIfAbsent(c.A, k -> new float[]{isOn(c) ? 1f : 0f, 0f, 0f});
            float target = modOn && isOn(c) ? 1f : 0f;     // mod switched off: everything runs down
            float time = Pieces.FAN.equals(r) ? ShowcaseConfig.fanSpinUp : Pieces.MUSICBOX.equals(r) ? 0.6f : 0f;
            a[0] = time <= 0f ? target : approach(a[0], target, dt / time);
            if (Pieces.FAN.equals(r)) a[1] = (a[1] + ease(a[0]) * ShowcaseConfig.fanSpeed * 360f * dt) % 360f;
            if (Pieces.MUSICBOX.equals(r)) a[2] = (a[2] + ease(a[0]) * 120f * dt) % 360f;
        }
    }

    private static float approach(float v, float target, float step) { return v < target ? Math.min(target, v + step) : Math.max(target, v - step); }
    private static float ease(float t) { t = Math.max(0f, Math.min(1f, t)); return t * t * (3f - 2f * t); }

    /** eased 0..1 "how on" value of a piece (0 when not animated yet) */
    static float level(net.osaris.alchemist.d.c c) { float[] a = ANIM.get(c.A); return a == null ? (isOn(c) ? 1f : 0f) : ease(a[0]); }

    // ------------------------------------------------------------------ onPieceMatrix
    static void matrix(Object partObj, Object matrixObj) {
        if (!(partObj instanceof net.osaris.alchemist.e.a_K)) return;
        net.osaris.alchemist.e.a_K part = (net.osaris.alchemist.e.a_K) partObj;
        net.osaris.alchemist.d.c c = part.a;
        if (c == null || part.h == null || part == c.dB) return;          // only sub-parts move; the main part stays
        String r = GameBridge.role(c);
        if (r == null) return;
        Matrix4 m = (Matrix4) matrixObj;
        int uid = part.h.partUid;
        float[] a = ANIM.get(c.A);
        if (uid == Pieces.LAMP_SHADE_ON) { if (!isOn(c)) hide(m); }
        else if (uid == Pieces.LAMP_SHADE_OFF) { if (isOn(c)) hide(m); }
        else if (uid == Pieces.FAN_ROTOR) { if (a != null && a[1] != 0f) m.rotate(Vector3.Z, a[1]); }
        else if (uid == Pieces.MUSIC_LID) { float e = level(c); if (e > 0f) m.rotate(Vector3.X, -75f * e); }    // hinge = model origin
        else if (uid == Pieces.MUSIC_DRUM) { if (a != null && a[2] != 0f) m.rotate(Vector3.Z, a[2]); }
    }

    /** hides a sub-part: far below the world and scaled to nothing (its collision goes with it) */
    static void hide(Matrix4 m) { m.translate(0f, -4000f, 0f).scale(0.0001f, 0.0001f, 0.0001f); }

    static int countOn() { int n = 0; for (Boolean b : ON.values()) if (b) n++; return n; }
}
