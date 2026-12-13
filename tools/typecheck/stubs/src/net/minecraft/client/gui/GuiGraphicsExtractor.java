package net.minecraft.client.gui;
public interface GuiGraphicsExtractor {
    void fill(int x1, int y1, int x2, int y2, int color);
    void text(Font font, String text, int x, int y, int color);
    void centeredText(Font font, String text, int centerX, int y, int color);
    int guiWidth();
    int guiHeight();
    void enableScissor(int x1, int y1, int x2, int y2);
    void disableScissor();
    com.mojang.blaze3d.vertex.PoseStack pose();
}
