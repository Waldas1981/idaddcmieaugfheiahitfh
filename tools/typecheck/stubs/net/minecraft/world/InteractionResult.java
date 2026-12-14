package net.minecraft.world;
public class InteractionResult {
    public static final InteractionResult SUCCESS = new InteractionResult();
    public boolean consumesAction() { return true; }
}
