package dev.arena.pvpai.client;

import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import org.lwjgl.glfw.GLFW;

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
        // Fabric's 26.3 key-mapping module documents exactly these two constructor shapes:
        //   new KeyMapping(id, InputConstants.Type, int code, Category)   <- the "legacy" form
        //   new KeyMapping(id, int keyCode, Category)                     <- the short form
        // The short form is used for bindings purely because it is the one the 26.3 test mod calls
        // most, and it keeps every binding in this class on one API.
        openMenu = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.pvpai.menu", GLFW.GLFW_KEY_LEFT_BRACKET, CATEGORY));
        emergencyStop = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.pvpai.emergency_stop", GLFW.GLFW_KEY_BACKSPACE, CATEGORY));
        toggleAi = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.pvpai.toggle", GLFW.GLFW_KEY_RIGHT_BRACKET, CATEGORY));
        showOverlay = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.pvpai.overlay", GLFW.GLFW_KEY_F9, CATEGORY));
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
