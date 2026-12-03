package example.showcase;

import edenmod.api.ModApi;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.util.Properties;

/**
 * Mod settings from  <mod folder>/showcase.properties.
 *
 * The loader has no per-mod config API (its own loader.properties is only for the loader). A mod simply reads its
 * own file from ModApi.modFolder(id). Missing file or bad values fall back to the defaults below; values are
 * clamped to safe ranges. "/showcase reload" reads the file again while the game runs.
 */
final class ShowcaseConfig {
    static volatile float fanSpeed = 2.5f;        // turns per second
    static volatile float fanSpinUp = 1.5f;       // seconds
    static volatile float musicVolume = 0.8f;
    static volatile float musicRange = 25f;       // metres
    static volatile boolean lampChime = true;
    static volatile boolean platformSnap = true;
    static volatile boolean chatMessages = true;
    static volatile boolean allowCrashTest = false;

    private ShowcaseConfig() {}

    static File file() {
        File dir = ModApi.modFolder(ShowcaseMod.ID);
        return dir == null ? null : new File(dir, "showcase.properties");
    }

    /** @return a short summary for the log / chat */
    static String load() {
        File f = file();
        Properties p = new Properties();
        if (f != null && f.isFile()) {
            try (InputStream in = new FileInputStream(f)) { p.load(in); }
            catch (Exception e) { ModApi.warn(ShowcaseMod.ID, "could not read " + f + ", using defaults: " + e); }
        } else {
            ModApi.warn(ShowcaseMod.ID, "showcase.properties not found, using defaults");
        }
        fanSpeed = num(p, "fanSpeed", 2.5f, 0.2f, 10f);
        fanSpinUp = num(p, "fanSpinUp", 1.5f, 0f, 10f);
        musicVolume = num(p, "musicVolume", 0.8f, 0f, 1f);
        musicRange = num(p, "musicRange", 25f, 5f, 80f);
        lampChime = bool(p, "lampChime", true);
        platformSnap = bool(p, "platformSnap", true);
        chatMessages = bool(p, "chatMessages", true);
        allowCrashTest = bool(p, "allowCrashTest", false);
        String s = String.format(java.util.Locale.ROOT, "config: fanSpeed=%.2f fanSpinUp=%.2f musicVolume=%.2f musicRange=%.0f lampChime=%b platformSnap=%b chatMessages=%b allowCrashTest=%b",
                fanSpeed, fanSpinUp, musicVolume, musicRange, lampChime, platformSnap, chatMessages, allowCrashTest);
        ModApi.log(ShowcaseMod.ID, s);
        return s;
    }

    private static float num(Properties p, String k, float def, float min, float max) {
        String v = p.getProperty(k);
        if (v == null) return def;
        try { return Math.max(min, Math.min(max, Float.parseFloat(v.trim()))); }
        catch (NumberFormatException e) { ModApi.warn(ShowcaseMod.ID, "showcase.properties: " + k + "=" + v + " is not a number, using " + def); return def; }
    }

    private static boolean bool(Properties p, String k, boolean def) {
        String v = p.getProperty(k);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }
}
