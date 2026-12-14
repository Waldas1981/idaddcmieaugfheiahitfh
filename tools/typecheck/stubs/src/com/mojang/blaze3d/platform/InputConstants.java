package com.mojang.blaze3d.platform;

/**
 * Stand-in for the real class. The constants and the {@code Type} enum below are the ones javap
 * reported from the actual 26.3 jar, so code that compiles against this stub compiles against the
 * game. (The first version of this stub invented {@code Type.KEYSYM}; the real enum has KEYBOARD
 * and MOUSE, and the real key constants are KEY_LBRACKET / KEY_RBRACKET, not KEY_LEFTBRACKET.)
 */
public final class InputConstants {
    public static final int KEY_LBRACKET = 91;
    public static final int KEY_RBRACKET = 93;
    public static final int KEY_BACKSPACE = 259;
    public static final int KEY_F9 = 298;
    public static final int KEY_SPACE = 32;
    public static final int KEY_ESCAPE = 256;
    public static final int KEY_T = 84;
    public static final int KEY_SLASH = 47;
    public static final int KEY_RETURN = 257;
    public static final int MOUSE_BUTTON_LEFT = 0;
    public static final int MOUSE_BUTTON_RIGHT = 1;
    public static final Key UNKNOWN = new Key();

    public static final class Key {
        public static Key getKey(String name) { return new Key(); }
    }

    public static final class Type {
        public static final Type KEYBOARD = new Type();
        public static final Type MOUSE = new Type();
    }
}
