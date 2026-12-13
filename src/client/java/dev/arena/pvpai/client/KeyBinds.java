package dev.arena.pvpai.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registers the mod's key mappings. The menu key is {@code [} by default and is a normal,
 * rebindable Minecraft key mapping, so it shows up in Options > Controls like any other key.
 */
public final class KeyBinds {
    private KeyBinds() {}

    public static KeyMapping openMenu;
    public static KeyMapping emergencyStop;
    public static KeyMapping toggleAi;
    public static KeyMapping showOverlay;

    /** 26.3 moved key mappings into named categories registered by Identifier. */
    public static final KeyMapping.Category CATEGORY =
            KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvpai", "main"));

    public static void register() {
        // The constructor shape below is the one Fabric's own 26.3 key-mapping test mod uses:
        //   new KeyMapping(translationKey, InputConstants.Type.KEYBOARD, code, Category)
        // Key codes come from InputConstants (a Minecraft class that is always on the compile
        // classpath), never from org.lwjgl.glfw directly: GLFW is a runtime dependency that Loom
        // does not put on the compile classpath, so importing it does not build.
        openMenu = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pvpai.menu", InputConstants.Type.KEYBOARD,
                InputConstants.KEY_LEFTBRACKET, CATEGORY));
        emergencyStop = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pvpai.emergency_stop", InputConstants.Type.KEYBOARD,
                InputConstants.KEY_BACKSPACE, CATEGORY));
        toggleAi = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pvpai.toggle", InputConstants.Type.KEYBOARD,
                InputConstants.KEY_RIGHTBRACKET, CATEGORY));
        showOverlay = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.pvpai.overlay", InputConstants.Type.KEYBOARD,
                InputConstants.KEY_F9, CATEGORY));
    }

    /** Human readable list of the mod's bindings plus a conflict check. */
    public static Map<String, String> describe() {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("Open AI menu", Compat.keyName(openMenu));
        out.put("Emergency stop", Compat.keyName(emergencyStop));
        out.put("Toggle AI", Compat.keyName(toggleAi));
        out.put("Toggle overlay", Compat.keyName(showOverlay));
        return out;
    }

    /**
     * True when the mod's menu key is also bound to a vanilla action. Minecraft itself allows
     * this, but it is worth surfacing so the user does not think the menu is broken.
     */
    public static boolean hasConflict(net.minecraft.client.Minecraft mc) {
        if (mc == null || mc.options == null || openMenu == null) return false;
        for (KeyMapping other : mc.options.keyMappings) {
            if (other == openMenu) continue;
            if (Compat.boundKey(other).equals(Compat.boundKey(openMenu))) return true;
        }
        return false;
    }
}
