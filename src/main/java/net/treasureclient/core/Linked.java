package net.treasureclient.core;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Treasure mods that another installed mod already does (AppleSkin shows saturation, Zoomify zooms...).
 * Such a Treasure mod shows as on in the Mod Menu with "Using <that mod>", its switch and gear open that
 * mod's own settings, and our own version stays out of the way so nothing is drawn or done twice.
 * Mods are matched by their id or their exact name (ignoring case, spaces and dashes).
 */
public final class Linked {
    private Linked() {}

    /** Treasure mod key -> the ids and names of mods that do the same thing. */
    private static final Map<String, List<String>> SAME = Map.ofEntries(
        Map.entry("satDisplay", List.of("appleskin")),
        Map.entry("chAddons", List.of("crosshairaddons", "crosshair_addons")),
        Map.entry("crosshair", List.of("dynamiccrosshair", "customcrosshair")),
        Map.entry("zoom", List.of("zoomify", "ok_zoomer", "okzoomer", "wi_zoom", "wizoom", "logical_zoom", "logicalzoom")),
        Map.entry("keystrokes", List.of("keystrokes", "keystrokesmod")),
        Map.entry("cps", List.of("cpsdisplay", "cpscounter")),
        Map.entry("fullbright", List.of("gammautils", "fullbright", "fullbrightnesstoggle")),
        Map.entry("tntTimer", List.of("tnttimer")),
        Map.entry("noHurtCam", List.of("nohurtcam")),
        Map.entry("lowFire", List.of("lowfire")),
        Map.entry("timeChanger", List.of("timechanger")),
        Map.entry("autoGG", List.of("autogg")),
        Map.entry("armorStatus", List.of("armorhud", "armorstatus")));

    private static Map<String, ModContainer> found;

    private static String norm(String s) {
        return s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static Map<String, ModContainer> found() {
        if (found != null) return found;
        Map<String, ModContainer> out = new HashMap<>();
        try {
            Map<String, ModContainer> byKey = new HashMap<>();
            for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
                String id = c.getMetadata().getId();
                if (id.equals("treasureclient") || c.getContainingMod().isPresent()) continue; // ours, or a library inside a mod
                byKey.putIfAbsent(norm(id), c);
                byKey.putIfAbsent(norm(c.getMetadata().getName()), c);
            }
            for (Map.Entry<String, List<String>> e : SAME.entrySet())
                for (String name : e.getValue()) {
                    ModContainer c = byKey.get(norm(name));
                    if (c != null) {
                        out.put(e.getKey(), c);
                        break;
                    }
                }
        } catch (Throwable t) {
            org.slf4j.LoggerFactory.getLogger("treasureclient").warn("Couldn't check the other installed mods", t);
        }
        found = out;
        return out;
    }

    /** The name of the installed mod that does this Treasure mod's job, or null. */
    public static String by(String key) {
        ModContainer c = found().get(key);
        return c == null ? null : c.getMetadata().getName();
    }

    /** That mod's id (to open its settings), or null. */
    public static String id(String key) {
        ModContainer c = found().get(key);
        return c == null ? null : c.getMetadata().getId();
    }
}
