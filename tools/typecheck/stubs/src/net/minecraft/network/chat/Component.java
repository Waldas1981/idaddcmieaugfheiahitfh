package net.minecraft.network.chat;
public interface Component {
    static Component literal(String s) { return new Component() { public String getString() { return s; } }; }
    String getString();
}
