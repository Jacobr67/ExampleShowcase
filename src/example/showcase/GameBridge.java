package example.showcase;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * ALL direct use of the game's own (obfuscated) classes that the gameplay code needs, in one place.
 *
 * Why this class exists: the loader API (edenmod.api) is small and stable, but anything a piece DOES (where it is,
 * who used it, playing a game sound, chat text) needs game objects. Their names are obfuscated
 * (net.osaris.alchemist.d.c, field ak, ...) and can change with every game update. That is why mod.json lists the
 * exact "gameBuild", and why the build compiles against a private copy of the game jar (see build.sh).
 * Keeping these names in one file makes a future update a one-file job.
 *
 * Names used (game build be41d0ea..., v1.11):
 *   net.osaris.alchemist.u.Z            the local player (class c.x)
 *     .ak  position (libGDX Vector3)    .al  velocity       .ap  on-ground flag   .aZ  removed / dead
 *     .aA  the world the player is in   .bY  chat (message)  .bz  build state: .ep = element held to build
 *   net.osaris.alchemist.d.c            a placed piece
 *     .A   entity id (long, stable for the session)   .ak  position   .at  front direction   .ab  build angle (deg)
 *     .dr  its descriptor (.uid = descriptor uid)      .dB  main sub-part (.m = part state, saved with the world)
 *     .dL  lift offset used by behaviour 35 (we keep it at zero)     .aZ  removed
 *   net.osaris.alchemist.e.a            a sub-part of a placed piece ("e.a_K" while compiling, see build.sh)
 *     .a   its piece   .h  its descriptor part (.partUid, .offsetX ...)
 *   net.osaris.alchemist.aj.a(id, at, volume)   plays one of the game's own sounds;  aj.A = sound on, aj.a = volume
 *   net.osaris.alchemist.l.R / l.T     build placement target (Vector3) / build angle;  l.e = camera
 */
final class GameBridge {
    private GameBridge() {}

    /** placed pieces of ours seen by onPieceUpdate (weak: unloaded pieces disappear by themselves) */
    private static final Map<net.osaris.alchemist.d.c, Boolean> SEEN = new WeakHashMap<>();

    static net.osaris.alchemist.c.x player() {
        net.osaris.alchemist.c.x p = net.osaris.alchemist.u.Z;
        return p == null || p.aZ ? null : p;
    }

    /** the piece a sub-part belongs to (the objects the loader passes to onPieceUse / Update / Matrix are sub-parts) */
    static net.osaris.alchemist.d.c pieceOf(Object part) {
        if (!(part instanceof net.osaris.alchemist.e.a_K)) return null;
        return ((net.osaris.alchemist.e.a_K) part).a;
    }

    /** our role for a piece ("lamp", "fan", ...), or null when the piece is not one of ours */
    static String role(Object e) {
        if (!(e instanceof net.osaris.alchemist.d.c)) return null;
        net.osaris.alchemist.d.c c = (net.osaris.alchemist.d.c) e;
        return c.dr == null ? null : Pieces.role(c.dr.uid);
    }

    static void remember(net.osaris.alchemist.d.c c) { if (placed(c)) SEEN.put(c, Boolean.TRUE); }
    static List<net.osaris.alchemist.d.c> seen() { return new ArrayList<>(SEEN.keySet()); }

    /** a real placed piece in the player's world (not removed, not the build ghost) */
    static boolean placed(net.osaris.alchemist.d.c c) {
        net.osaris.alchemist.c.x p = net.osaris.alchemist.u.Z;
        return c != null && !c.aZ && (p == null || p.aA == null || c.aA == null || c.aA == p.aA)
                && (p == null || p.bz == null || p.bz.eu != c);
    }

    /** our placed pieces within radius of (x, z): the world's collision chunks around the point + all seen pieces */
    static List<net.osaris.alchemist.d.c> near(float x, float z, float radius) {
        List<net.osaris.alchemist.d.c> out = new ArrayList<>();
        Map<Object, Boolean> dup = new IdentityHashMap<>();
        net.osaris.alchemist.c.x p = net.osaris.alchemist.u.Z;
        if (p != null && p.aA != null) {
            Map<Object, Boolean> chunks = new IdentityHashMap<>();
            for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) {
                try {
                    net.osaris.alchemist.world.r r = p.aA.getCollisionChunk(x + i * 4f, z + j * 4f);
                    if (r != null && r != net.osaris.alchemist.world.ae.EMPTY) chunks.put(r, true);
                } catch (Throwable ignored) {}
            }
            for (Object o : chunks.keySet()) {
                java.util.Set<net.osaris.alchemist.c.be> set = ((net.osaris.alchemist.world.r) o).aY;
                if (set == null) continue;
                synchronized (set) {
                    for (net.osaris.alchemist.c.be e : set) {
                        if (role(e) == null || dup.put(e, true) != null) continue;
                        net.osaris.alchemist.d.c c = (net.osaris.alchemist.d.c) e;
                        if (placed(c) && Math.abs(c.ak.x - x) < radius && Math.abs(c.ak.z - z) < radius) out.add(c);
                    }
                }
            }
        }
        for (net.osaris.alchemist.d.c c : seen())
            if (dup.put(c, true) == null && placed(c) && Math.abs(c.ak.x - x) < radius && Math.abs(c.ak.z - z) < radius) out.add(c);
        return out;
    }

    // ------------------------------------------------------------------ piece-local coordinates
    // local +X = (at.z, -at.x), local +Z = at (the piece's front, = +Z of our models)
    static float[] toLocal(net.osaris.alchemist.d.c c, float dx, float dz) { return new float[]{dx * c.at.z - dz * c.at.x, dx * c.at.x + dz * c.at.z}; }
    static float worldX(net.osaris.alchemist.d.c c, float lx, float lz) { return lx * c.at.z + lz * c.at.x; }
    static float worldZ(net.osaris.alchemist.d.c c, float lx, float lz) { return -lx * c.at.x + lz * c.at.z; }

    // ------------------------------------------------------------------ feedback
    /** a line in the player's chat */
    static void say(String msg) {
        try {
            net.osaris.alchemist.c.x p = net.osaris.alchemist.u.Z;
            if (p != null && p.bY != null) p.bY.message(msg); else net.osaris.alchemist.i.g.e(msg);
        } catch (Throwable ignored) {}
    }

    /** plays one of the game's OWN sounds (by the game's sound id) at a piece: no sound file needed */
    static void gameSound(int id, net.osaris.alchemist.c.be at, float vol) {
        try { net.osaris.alchemist.aj.a(id, at, vol); } catch (Throwable ignored) {}
    }

    static boolean soundOn() { return net.osaris.alchemist.aj.A; }
    static float soundVolume() { return net.osaris.alchemist.aj.a; }
    static com.badlogic.gdx.graphics.PerspectiveCamera camera() { return net.osaris.alchemist.l.e; }
}
