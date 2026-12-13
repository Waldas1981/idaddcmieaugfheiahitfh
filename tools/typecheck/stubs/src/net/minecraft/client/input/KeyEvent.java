package net.minecraft.client.input;
/** 26.3 record: (key, keycode, modifiers). */
public final class KeyEvent implements InputWithModifiers {
    private final int key, keycode, modifiers;
    public KeyEvent(int key, int keycode, int modifiers) { this.key = key; this.keycode = keycode; this.modifiers = modifiers; }
    public int key() { return key; }
    public int keycode() { return keycode; }
    public int input() { return key; }
    public int modifiers() { return modifiers; }
}
