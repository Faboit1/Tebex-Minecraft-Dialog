package io.tebex.plugin.util;

import com.google.gson.JsonObject;
import org.bukkit.Material;

import java.util.Locale;

public class SpriteUtil {
    public static boolean isSpriteSupported() {
        return ServerVersion.isAtLeast(21, 9);
    }

    /**
     * Reports what the version probes actually saw, so a server that renders no sprites
     * can be told apart from one that is simply too old for them.
     */
    public static String describeSupport() {
        return "sprites=" + isSpriteSupported()
                + ", minecraftVersion=" + describe(ServerVersion.minecraftVersion())
                + ", bukkitVersion=" + describe(ServerVersion.bukkitVersion())
                + ", dedicatedItemAtlas=" + itemsHaveDedicatedAtlas();
    }

    private static String describe(String value) {
        return value == null ? "unavailable" : value;
    }

    public static JsonObject spriteComponent(Material material) {
        if (material == null) {
            return null;
        }

        String name = material.name();
        if (name.equals("AIR") || name.endsWith("_AIR")) {
            return null;
        }

        boolean block = material.isBlock();
        String prefix = block ? "block/" : "item/";
        String atlas;
        if (block) {
            atlas = "minecraft:blocks";
        } else {
            atlas = itemsHaveDedicatedAtlas() ? "minecraft:items" : "minecraft:blocks";
        }

        // An atlas sprite is an "object" content type, inferred from the atlas/sprite
        // pair rather than declared, which is how every documented example writes it.
        // The sprite path is relative to the atlas, so it carries no namespace itself.
        JsonObject sprite = new JsonObject();
        sprite.addProperty("atlas", atlas);
        sprite.addProperty("sprite", prefix + name.toLowerCase(Locale.ENGLISH));
        return sprite;
    }

    private static boolean itemsHaveDedicatedAtlas() {
        return ServerVersion.isAtLeast(21, 11);
    }
}
