package example.showcase;

import com.badlogic.gdx.math.Vector3;
import edenmod.api.ModApi;

/**
 * onPlacementTarget: while the player holds a Showcase Platform to build, the build ghost snaps right beside
 * (local +X or -X, 2 m) the nearest platform already placed, with the same angle, so platforms join into one wide
 * deck with parallel ramps. The game's own placement code already ran; the mod only changes its result:
 *   l.R = placement target (Vector3, where the piece will be built)      l.T = build angle in degrees
 */
final class Snapping {
    private Snapping() {}

    static void placement() {
        if (!ShowcaseConfig.platformSnap || !ModApi.isOn(ShowcaseMod.ID)) return;
        net.osaris.alchemist.c.x p = GameBridge.player();
        if (p == null || p.bz == null || p.bz.ep == null) return;
        if (p.bz.ep.uid != Pieces.uid(Pieces.PLATFORM)) return;             // only while holding OUR platform
        Vector3 R = net.osaris.alchemist.l.R;
        if (R == null) return;
        net.osaris.alchemist.d.c best = null;
        float bd = 3.2f;
        for (net.osaris.alchemist.d.c c : GameBridge.near(R.x, R.z, 6f)) {
            if (!Pieces.PLATFORM.equals(GameBridge.role(c)) || Math.abs(c.ak.y - R.y) > 1.0f) continue;
            float d = (float) Math.hypot(R.x - c.ak.x, R.z - c.ak.z);
            if (d < bd) { bd = d; best = c; }
        }
        if (best == null) return;
        float[] l = GameBridge.toLocal(best, R.x - best.ak.x, R.z - best.ak.z);
        float side = l[0] >= 0f ? 2.0f : -2.0f;                            // the side the player aims at
        R.set(best.ak.x + GameBridge.worldX(best, side, 0f), best.ak.y, best.ak.z + GameBridge.worldZ(best, side, 0f));
        net.osaris.alchemist.l.T = best.ab;                                 // same angle: ramps point the same way
    }
}
