package net.fabricmc.fabric.api.client.event.lifecycle.v1;
public final class ClientTickEvents {
    public interface EndTick { void onEndTick(net.minecraft.client.Minecraft client); }
    public static final net.fabricmc.fabric.api.event.Event<EndTick> END_CLIENT_TICK =
        new net.fabricmc.fabric.api.event.Event<EndTick>() { public void register(EndTick l) {} };
}
