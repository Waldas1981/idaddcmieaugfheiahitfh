package net.minecraft.client.multiplayer;
public class ClientLevel extends net.minecraft.world.level.Level {
    /** Real 26.3 member: whether the client has the chunk at chunk coordinates (cx, cz). */
    public boolean hasChunk(int cx, int cz) { return true; }
}
