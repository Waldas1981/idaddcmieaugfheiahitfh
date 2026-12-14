package net.minecraft.client.input;
public final class MouseButtonInfo implements InputWithModifiers {
    private final int button, modifiers;
    public MouseButtonInfo(int button, int modifiers) { this.button = button; this.modifiers = modifiers; }
    public int button() { return button; }
    public int input() { return button; }
    public int modifiers() { return modifiers; }
}
