package dev.arena.pvpai.client.ui;

import dev.arena.pvpai.client.widgets.WidgetKit;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

/**
 * The one screen this mod shows, for both the dashboard and settings.
 *
 * <p>This is a normal {@code Screen} subclass, which is the only reliable way to put a panel on the
 * 26.3 client: {@code Minecraft} exposes no {@code screen} field and no accessor for one, so a mod
 * cannot find an existing screen to attach widgets to. Owning the screen also means input, Escape,
 * resize and focus all follow vanilla's own paths instead of being re-implemented.
 *
 * <p>It is deliberately not a pause screen: the AI keeps thinking while you are configuring it, and
 * that is also why the emergency stop is one click away on every tab.
 */
public final class PvpAiScreen extends Screen {

    private boolean settings;
    private final WidgetKit kit;

    private PvpAiScreen(Component title, boolean settings, WidgetKit kit) {
        super(title);
        this.settings = settings;
        this.kit = kit;
    }

    /**
     * Builds and returns the screen. Construction is separated from showing so the caller decides
     * when the client switches to it.
     */
    public static Screen dashboard() {
        WidgetKit kit = new WidgetKit();
        return new PvpAiScreen(Component.literal("Arena PvP AI"), false, kit);
    }

    public static Screen settings() {
        WidgetKit kit = new WidgetKit();
        return new PvpAiScreen(Component.literal("Arena PvP AI Settings"), true, kit);
    }

    public boolean isSettings() { return settings; }

    /** Switches between the dashboard and settings without leaving the screen. */
    void switchTo(boolean toSettings) {
        this.settings = toSettings;
        layout();
    }

    /** The layout function. Called from {@link #init()} and again after a resize. */
    private void layout() {
        kit.screen = this;
        kit.controls().clear();
        if (settings) SettingsSurface.build(kit, width, height);
        else AiSurface.build(kit, width, height);
    }

    @Override
    protected void init() {
        layout();
    }

    /** Rebuilds the panel in place, which is how a tab change re-lays-out without leaving the screen. */
    void rebuild() {
        layout();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // 26.3 draws screens through extractRenderState; there is no render() to override any more.
        // The panel paints its own scrim, so the world behind it is dimmed but still visible.
        kit.render(g, mouseX, mouseY);
    }

    /**
     * Redraws the panel's state after every input, so a button's enabled/highlighted look always
     * matches what the AI is actually doing.
     *
     * <p>Without this a panel built once at open time goes stale: press Start and "Start" still
     * looks available while "Stop" still looks unavailable, which reads as buttons that do not work
     * even though the click landed. Re-laying-out re-reads the live state; it is a few dozen
     * rectangles, so it is cheaper than tracking which controls depend on what.
     *
     * <p>The hover state is handled by the render pass reading live mouse coordinates, so this does
     * not fight it.
     */
    @Override
    public void tick() {
        super.tick();
        layout();
    }

    /**
     * Deliberately does not call super: the vanilla implementation draws a menu background, which
     * would fight the panel's own scrim and hide the game.
     */
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (kit.mouseClicked(event)) return true;
        if (!kit.contains(event.x(), event.y())) {
            close();
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        kit.mouseReleased();
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        kit.mouseDragged(event);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        return kit.mouseScrolled(mouseX, mouseY, vertical);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == 256) { // Escape closes the panel, not the world.
            close();
            return true;
        }
        return kit.keyPressed(event);
    }

    /** Escape is handled here so the panel closes without the world pausing or a menu appearing. */
    @Override
    public boolean shouldCloseOnEsc() {
        return true;
    }

    private void close() {
        ScreenRegistry.close();
    }

    @Override
    public boolean isPauseScreen() {
        // False so single-player keeps running: the AI must be able to keep acting while the
        // dashboard is open, and pausing would silently stop it from doing anything.
        return false;
    }
}
