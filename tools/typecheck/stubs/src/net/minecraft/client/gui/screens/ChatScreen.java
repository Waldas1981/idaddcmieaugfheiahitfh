package net.minecraft.client.gui.screens;

/** 26.3's chat screen takes a second, "is this a draft" style flag. */
public class ChatScreen extends Screen {
    public ChatScreen(String text, boolean keepHistory) { super(net.minecraft.network.chat.Component.literal(text)); }
}
