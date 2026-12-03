package example.showcase;

import edenmod.api.ModApi;

import java.io.File;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Which placed pieces are ours, and what they are.
 *
 * The loader gives each descriptor file a FIXED uid made from the mod id and the file name
 * ( ("edenmod:" + modId + ":" + fileName).hashCode(), then masked into the mod uid range ), and saves store it.
 * Code should not hard-code those numbers: ask ModApi.descriptorUid(modId, fileName) after the descriptors loaded.
 * Here the role is simply the file name without the "showcase-" prefix: showcase-lamp.json -> "lamp".
 *
 * Model parts (sub-parts of a placed piece) are identified by their PART uid = ("<Model name> FBX").hashCode(),
 * the same rule tools/gen_descriptors.py uses for "PartUid".
 */
final class Pieces {
    static final String PLATFORM = "platform", LAMP = "lamp", FAN = "fan", MUSICBOX = "musicbox";

    /** descriptor uid -> role */
    private static final Map<Integer, String> ROLES = new ConcurrentHashMap<>();
    /** role -> descriptor uid */
    private static final Map<String, Integer> UIDS = new ConcurrentHashMap<>();

    // part uids of the sub-parts the code animates
    static final int LAMP_SHADE_OFF = partUid("ShowcaseLampShadeOff");
    static final int LAMP_SHADE_ON = partUid("ShowcaseLampShadeOn");
    static final int FAN_ROTOR = partUid("ShowcaseFanRotor");
    static final int MUSIC_LID = partUid("ShowcaseMusicBoxLid");
    static final int MUSIC_DRUM = partUid("ShowcaseMusicBoxDrum");

    private Pieces() {}

    static int partUid(String modelName) { return (modelName.replace('_', '-').replace(' ', '-') + " FBX").hashCode(); }

    static boolean ready() { return !ROLES.isEmpty(); }
    static String role(int descriptorUid) { return ROLES.get(descriptorUid); }
    static int uid(String role) { Integer u = UIDS.get(role); return u == null ? 0 : u; }
    static Map<String, Integer> all() { return UIDS; }

    /** reads our descriptor folder and asks the loader for each file's uid */
    static void scan() {
        File dir = ModApi.modFolder(ShowcaseMod.ID);                       // C:\EdenMods\mods\example-showcase
        File[] files = dir == null ? null : new File(dir, "data/descriptors").listFiles((d, n) -> n.toLowerCase().endsWith(".json"));
        if (files == null) { ModApi.warn(ShowcaseMod.ID, "no descriptor folder found"); return; }
        Arrays.sort(files);
        for (File f : files) {
            String base = f.getName().substring(0, f.getName().length() - 5);
            Integer uid = ModApi.descriptorUid(ShowcaseMod.ID, base);       // null = the loader did not add it
            if (uid == null) { ModApi.warn(ShowcaseMod.ID, base + ": not added by the loader (see the log above)"); continue; }
            String role = base.startsWith("showcase-") ? base.substring("showcase-".length()) : base;
            if (!role.equals(ROLES.put(uid, role))) ModApi.log(ShowcaseMod.ID, base + " -> uid " + uid + ", role " + role);
            UIDS.put(role, uid);
        }
    }
}
