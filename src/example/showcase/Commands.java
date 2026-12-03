package example.showcase;

import edenmod.api.ModApi;

import java.util.Locale;
import java.util.Map;

/**
 * Chat commands (onChatCommand). The loader passes the text typed after "/" and owns /mods, /modmenu, /edenmods.
 * Return true only for commands this mod handled; anything else goes on to other mods and the game.
 *
 *   /showcase            help
 *   /showcase status     loader / game / hook / piece information (every ModApi query)
 *   /showcase reload     reads showcase.properties again
 *   /showcase sound      plays the chime (custom sound test)
 *   /showcase crashtest  throws an error on purpose (only with allowCrashTest=true): the loader then switches off
 *                        this mod's chat callback for the session and the rest of the mod keeps running
 */
final class Commands {
    private Commands() {}

    static final String[] HOOKS = {"descriptors", "buildMenu", "models", "frame", "chat", "pieceUse", "pieceUpdate", "pieceMatrix", "placement", "compartmentNeighbours"};

    static boolean handle(String cmd) {
        if (cmd == null) return false;
        String[] w = cmd.trim().toLowerCase(Locale.ROOT).split("\\s+");
        if (w.length == 0 || !"showcase".equals(w[0])) return false;      // not ours
        String sub = w.length > 1 ? w[1] : "help";
        switch (sub) {
            case "status": status(); return true;
            case "reload": GameBridge.say("Showcase: " + ShowcaseConfig.load()); return true;
            case "sound": GameBridge.say("Showcase: " + Sounds.test()); return true;
            case "crashtest":
                if (!ShowcaseConfig.allowCrashTest) { GameBridge.say("Showcase: set allowCrashTest=true in showcase.properties first"); return true; }
                GameBridge.say("Showcase: throwing an error now - see C:\\EdenMods\\logs\\status.txt");
                throw new IllegalStateException("crash test requested with /showcase crashtest");
            default:
                GameBridge.say("Showcase commands: /showcase status | reload | sound | crashtest");
                return true;
        }
    }

    private static void status() {
        String id = ShowcaseMod.ID;
        StringBuilder hooks = new StringBuilder();
        for (String h : HOOKS) hooks.append(h).append(ModApi.hookReady(h) ? "+ " : "- ");
        StringBuilder uids = new StringBuilder();
        for (Map.Entry<String, Integer> e : new java.util.TreeMap<>(Pieces.all()).entrySet())
            uids.append(e.getKey()).append('=').append(ModApi.descriptorUid(id, "showcase-" + e.getKey())).append(' ');
        String[] lines = {
            "Showcase " + (ModApi.isOn(id) ? "ON" : "OFF (F8)") + ", loader " + ModApi.loaderVersion() + " (API " + ModApi.LOADER_API + "), folder " + ModApi.modFolder(id),
            "Game build " + ShowcaseMod.shortHash(ModApi.gameBuild()) + (ModApi.exactGameBuild() ? " (checked)" : " (unknown: game hooks off)"),
            "Hooks: " + hooks.toString().trim(),
            "Pieces: " + uids.toString().trim(),
            "Placed seen: " + GameBridge.seen().size() + ", switched on: " + Devices.countOn() + ", music loops: " + Sounds.playing()
                    + ", on platform: " + Floors.standing() + ", compartment lookups: " + ShowcaseMod.neighbourCalls,
        };
        for (String l : lines) { GameBridge.say(l); ModApi.log(id, "status: " + l); }
    }
}
