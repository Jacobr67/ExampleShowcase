package example.showcase;

import edenmod.api.ModApi;

/**
 * Walkable surfaces for custom models.
 *
 * Mod models collide only through the few points in their .colliders file (spheres). That keeps doorways and
 * rooms free, but nothing holds the player up on a raised deck: you would sink through it. So every frame the mod
 * looks for a Showcase Platform under the player, works out the surface height at the player's position from the
 * piece's own shape (flat deck, sloped ramp), puts the player on it and marks them as standing on the ground.
 *
 * The heights below must match models/gen_models.py (deck top 0.6 m, ramp from z = 1.0 down to z = 3.4).
 */
final class Floors {
    private Floors() {}

    static final float DECK = 0.6f;
    private static boolean onFloor;

    /** surface height above the piece origin at piece-local (lx, lz), or NaN when (lx, lz) is not on the piece */
    static float surface(float lx, float lz) {
        float ax = Math.abs(lx);
        if (ax <= 1.0f && lz >= -1.0f && lz <= 1.0f) return DECK;                       // deck
        if (ax <= 0.6f && lz > 1.0f && lz <= 3.4f) return DECK * (3.4f - lz) / 2.4f;     // ramp
        return Float.NaN;
    }

    static void frame() {
        boolean was = onFloor;
        onFloor = false;
        if (!ModApi.isOn(ShowcaseMod.ID)) return;
        net.osaris.alchemist.c.x p = GameBridge.player();
        if (p == null) return;
        if (p.al != null && p.al.y > 0.5f) return;                       // jumping up: let them
        float best = Float.NaN;
        for (net.osaris.alchemist.d.c c : GameBridge.near(p.ak.x, p.ak.z, 5f)) {
            if (!Pieces.PLATFORM.equals(GameBridge.role(c))) continue;
            float[] l = GameBridge.toLocal(c, p.ak.x - c.ak.x, p.ak.z - c.ak.z);
            float h = surface(l[0], l[1]);
            if (Float.isNaN(h)) continue;
            float fy = c.ak.y + h;
            float d = p.ak.y - fy;                                       // + = player above the surface
            if (d > (was ? 0.4f : 0.08f) || d < -0.75f) continue;        // walking down the ramp: stay on it
            if (Float.isNaN(best) || fy > best) best = fy;
        }
        if (Float.isNaN(best)) return;
        p.ak.y = best;
        if (p.al != null && p.al.y < 0f) p.al.y = 0f;
        p.ap = true;                                                      // "on ground": no falling, can jump
        onFloor = true;
    }

    static boolean standing() { return onFloor; }
}
