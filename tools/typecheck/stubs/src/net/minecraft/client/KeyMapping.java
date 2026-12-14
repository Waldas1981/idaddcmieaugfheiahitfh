package net.minecraft.client;
public class KeyMapping {
    // Real 26.3 shapes, from javap on the resolved jar:
    //   KeyMapping(String, InputConstants.Type, int, Category)
    //   KeyMapping(String, InputConstants.Type, int, Category, int)
    public KeyMapping(String id, com.mojang.blaze3d.platform.InputConstants.Type type,
                      int keyCode, Category category) {}
    public KeyMapping(String id, com.mojang.blaze3d.platform.InputConstants.Type type,
                      int keyCode, Category category, int order) {}
    public static void set(com.mojang.blaze3d.platform.InputConstants.Key key, boolean pressed) {}
    public static void click(com.mojang.blaze3d.platform.InputConstants.Key key) {}
    public com.mojang.blaze3d.platform.InputConstants.Key getDefaultKey() { return new com.mojang.blaze3d.platform.InputConstants.Key(); }
    public String getName() { return ""; }
    public net.minecraft.network.chat.Component getTranslatedKeyMessage() { return net.minecraft.network.chat.Component.literal(""); }
    public String saveString() { return ""; }
    public boolean isDown() { return false; }
    public boolean consumeClick() { return false; }
    /** Real 26.3 member: compares against a KeyEvent, honouring rebinding. */
    public boolean matches(net.minecraft.client.input.KeyEvent event) { return false; }
    public static final class Category {
        public static Category register(net.minecraft.resources.Identifier id) { return new Category(); }
    }
}
