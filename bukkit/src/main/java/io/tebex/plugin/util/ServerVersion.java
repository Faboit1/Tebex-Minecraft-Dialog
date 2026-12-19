package io.tebex.plugin.util;

import org.bukkit.Bukkit;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The running Minecraft version, compared the way it actually orders.
 *
 * <p>Minecraft left the {@code 1.x} scheme behind after 1.21.11 and now versions by year, so
 * 26.1 and later are newer than every 1.x release. The pattern is anchored at the start of the
 * string: an unanchored {@code 1\.(\d+)} finds the "1.2" buried inside "26.1.2" and reads it as
 * version 2, which is what silently turned off sprites and then dialogs on 26.x servers.</p>
 */
public final class ServerVersion {
    private static final Pattern VERSION_PATTERN = Pattern.compile("^(\\d+)\\.(\\d+)(?:\\.(\\d+))?");

    private ServerVersion() {
    }

    /** Whether the server is at least {@code 1.<minor>.<patch>}, counting every 26.x and later as newer. */
    public static boolean isAtLeast(int targetMinor, int targetPatch) {
        // Paper/Folia/Canvas expose the real MC version via getMinecraftVersion();
        // vanilla Spigot/CraftBukkit only has getBukkitVersion().
        Boolean fromMinecraft = compare(minecraftVersion(), targetMinor, targetPatch);
        if (fromMinecraft != null) return fromMinecraft;

        Boolean fromBukkit = compare(bukkitVersion(), targetMinor, targetPatch);
        return fromBukkit != null && fromBukkit;
    }

    /** {@code Bukkit.getMinecraftVersion()} where the server has it, otherwise null. */
    public static String minecraftVersion() {
        try {
            return (String) Bukkit.class.getMethod("getMinecraftVersion").invoke(null);
        } catch (Exception e) {
            return null;
        }
    }

    /** {@code Bukkit.getBukkitVersion()}, or null if it could not be read. */
    public static String bukkitVersion() {
        try {
            return Bukkit.getBukkitVersion();
        } catch (Throwable e) {
            return null;
        }
    }

    static Boolean compare(String version, int targetMinor, int targetPatch) {
        if (version == null) return null;

        Matcher match = VERSION_PATTERN.matcher(version.trim());
        if (!match.find()) return null;

        int major = Integer.parseInt(match.group(1));
        if (major != 1) return major > 1;

        int minor = Integer.parseInt(match.group(2));
        int patch = match.group(3) != null ? Integer.parseInt(match.group(3)) : 0;
        if (minor != targetMinor) return minor > targetMinor;
        return patch >= targetPatch;
    }
}
