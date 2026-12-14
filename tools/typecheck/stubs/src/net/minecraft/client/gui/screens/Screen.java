package net.minecraft.client.gui.screens;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
/**
 * Mirrors the 26.3 contract: Screen is an abstract class with an overridable render path and
 * record-shaped input events. Widgets are added through protected addRenderableWidget, which is
 * why a mod has to own its screen rather than attach to someone else's.
 */
public abstract class Screen {
    public int width = 427;
    public int height = 240;
    protected final Font font = new Font();
    protected final Component title;
    protected final net.minecraft.client.Minecraft minecraft = net.minecraft.client.Minecraft.getInstance();
    protected Screen(Component title) { this.title = title; }
    protected void init() {}
    /** 26.3: sets width/height, then calls init() the first time and repositionElements() after. */
    public final void init(int width, int height) { this.width = width; this.height = height; init(); }
    protected void clearWidgets() {}
    /** Re-layout hook called by init(int,int) once the screen is already initialised. */
    protected void repositionElements() {}
    /** Real 26.3 member. Present here so a colliding helper name fails the offline check too. */
    protected void rebuildWidgets() {}
    protected <T extends net.minecraft.client.gui.components.Renderable> T addRenderableWidget(T widget) { return widget; }
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}
    public void tick() {}
    public void added() {}
    public void removed() {}
    public void resize(int w, int h) { this.width = w; this.height = h; }
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {}
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) { return false; }
    public boolean mouseReleased(MouseButtonEvent event) { return false; }
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) { return false; }
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) { return false; }
    public boolean keyPressed(KeyEvent event) { return false; }
    public boolean shouldCloseOnEsc() { return true; }
    public boolean isPauseScreen() { return true; }
    public void onClose() {}
    public Font getFont() { return font; }
}
