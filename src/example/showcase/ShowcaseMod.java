package example.showcase;

import edenmod.api.EdenMod;
import edenmod.api.ModApi;

import java.util.List;

/**
 * SHOWCASE EXAMPLE - entry point (mod.json  "entrypoint": "example.showcase.ShowcaseMod").
 *
 * This class implements EVERY callback of edenmod.api.EdenMod and uses EVERY method of edenmod.api.ModApi, so it
 * doubles as a map of the loader API. Each callback only routes to a small, focused class:
 *
 *   callback                    what this mod does with it                           where
 *   -------------------------   --------------------------------------------------   ----------------------
 *   constructor                 hello line in the loader log                         here
 *   onDescriptorsLoaded         loader version check, config, descriptor uids        here, ShowcaseConfig, Pieces
 *   onBuildMenu                 moves our sections into an own "Showcase" tab         ShowcaseTab
 *   onFrame                     animation, positional sound, walkable platform,      Devices, Sounds, Floors,
 *                               tab button                                            ShowcaseTab
 *   onPieceUse                  lamp / fan / music box on-off                        Devices
 *   onPieceUpdate               finds placed pieces, keeps the saved on/off state     Devices
 *   onPieceMatrix               moves / turns / hides sub-parts every frame           Devices
 *   onPlacementTarget           platforms snap next to each other while building      Snapping
 *   onCompartmentNeighbours     read-only observer (counts the calls)                 here
 *   onChatCommand               /showcase ...                                         Commands
 *
 * Rules the loader enforces (see edenmod.api.EdenMod):
 *  - ONE instance is created with the public no-argument constructor.
 *  - Every callback runs on the game thread.
 *  - An exception thrown out of a callback switches off ONLY that callback for this mod for the session
 *    (onDescriptorsLoaded / onBuildMenu: the whole mod). Status in C:\EdenMods\logs\status.txt.
 *    This mod catches its own errors anyway, so one bad frame never costs a whole feature.
 *  - Callbacks still arrive while the player has switched the mod OFF in the F8 menu, so placed pieces keep looking
 *    right. Gameplay features check ModApi.isOn(ID) first.
 */
public final class ShowcaseMod implements EdenMod {
    /** Must equal "id" in mod.json. Piece uids are made from it: never change it after release. */
    public static final String ID = "example-showcase";
    /** Same value as mod.json "minLoaderVersion" (the loader itself does not read that key). */
    static final String MIN_LOADER = "0.7.2";

    /** how often onCompartmentNeighbours fired (shown by /showcase status) */
    static volatile long neighbourCalls;
    static volatile int lastNeighbourCount = -1;

    public ShowcaseMod() {
        // ModApi.log / warn / error write to the loader log (C:\EdenMods\logs\loader-*.log) with a [mod id] prefix.
        ModApi.log(ID, "Showcase Example created (loader " + ModApi.loaderVersion() + ", loader API " + ModApi.LOADER_API + ")");
    }

    // ------------------------------------------------------------------ loader API 1

    /** After the game (re)loaded its item / building descriptors and the loader added ours. Can run more than once. */
    @Override
    public void onDescriptorsLoaded() {
        checkLoaderVersion();
        ShowcaseConfig.load();
        Pieces.scan();                                   // descriptor file -> fixed uid (ModApi.descriptorUid)
        ModApi.log(ID, "game build " + shortHash(ModApi.gameBuild()) + (ModApi.exactGameBuild()
                ? " (checked build: all hooks active)" : " (unknown build: game-bound hooks are off)"));
    }

    /** While the build menu is built, after the loader added our menu.json sections. */
    @Override
    public void onBuildMenu(List<Object> buildMenu) {
        ShowcaseTab.move(buildMenu);
    }

    // ------------------------------------------------------------------ loader API 2

    /** Start of every rendered frame (~60 per second). Keep it cheap. */
    @Override
    public void onFrame() {
        ShowcaseTab.frame();
        if (!Pieces.ready()) return;
        // Each feature in its own try/catch: an error costs one feature one frame, not the whole onFrame callback
        // (an exception escaping a callback makes the loader switch that callback off for the session).
        safe("animation", Devices::frame);
        safe("sound", Sounds::frame);
        safe("walkable platform", Floors::frame);
    }

    private static int frameErrors;
    private static void safe(String what, Runnable r) {
        try { r.run(); }
        catch (Throwable t) { if (frameErrors++ < 10) ModApi.error(ID, what + " failed (skipped this frame)", t); }
    }

    /** A placed piece with CustomBehaviourId 35 was used. true = handled (the game's elevator action is skipped). */
    @Override
    public boolean onPieceUse(int behaviourId, Object behaviour, Object part, Object user) {
        if (behaviourId != ModApi.BEHAVIOUR_ELEVATOR || !Pieces.ready()) return false;
        return Devices.onUse(part, user);              // false for pieces that are not ours: other mods / vanilla
    }

    /** Every game update of a placed behaviour-35 piece (descriptor "UpdateRate", here 0.1 s). */
    @Override
    public void onPieceUpdate(int behaviourId, Object behaviour, Object part) {
        if (behaviourId == ModApi.BEHAVIOUR_ELEVATOR && Pieces.ready()) Devices.tick(part);
    }

    /** Every frame, for every sub-part of a placed behaviour-35 piece: change the libGDX Matrix4 to move it. */
    @Override
    public void onPieceMatrix(int behaviourId, Object behaviour, Object part, Object matrix) {
        if (behaviourId == ModApi.BEHAVIOUR_ELEVATOR && Pieces.ready()) Devices.matrix(part, matrix);
    }

    /** Every frame while the player holds a piece to build: we may move the game's placement target. */
    @Override
    public void onPlacementTarget() {
        if (Pieces.ready()) safe("placement snapping", Snapping::placement);
    }

    /**
     * End of a game base compartment's neighbour lookup. A mod can put stand-in neighbours into the compartment so
     * walls open towards its own pieces (the Elevators mod does that). Here it is only observed, read-only: changing
     * game compartments is risky, and this example must never touch saves.
     */
    @Override
    public void onCompartmentNeighbours(Object compartment) {
        neighbourCalls++;
        try {
            net.osaris.alchemist.b.i ci = (net.osaris.alchemist.b.i) compartment;
            int n = 0;
            if (ci != null && ci.i != null) for (Object o : ci.i) if (o != null) n++;
            lastNeighbourCount = n;
        } catch (Throwable ignored) {}
    }

    /** Chat command typed as /something (the text without the slash). true = handled. */
    @Override
    public boolean onChatCommand(String cmd) {
        return Commands.handle(cmd);
    }

    // ------------------------------------------------------------------ helpers

    /** mod.json "minLoaderVersion" is informational, so the mod checks it itself and warns in the log. */
    private static void checkLoaderVersion() {
        try {
            if (versionNumber(ModApi.loaderVersion()) < versionNumber(MIN_LOADER))
                ModApi.warn(ID, "needs Eden Mod Loader " + MIN_LOADER + " or newer (this is " + ModApi.loaderVersion() + "); some pieces may be missing");
        } catch (Throwable t) {
            ModApi.warn(ID, "could not read the loader version: " + t);
        }
    }

    static int versionNumber(String v) {
        String[] p = v.split("\\.");
        int n = 0;
        for (int i = 0; i < 3; i++) n = n * 100 + (i < p.length ? Integer.parseInt(p[i].replaceAll("\\D.*", "")) : 0);
        return n;
    }

    static String shortHash(String h) { return h == null ? "(not known yet)" : h.substring(0, Math.min(12, h.length())) + "..."; }
}
