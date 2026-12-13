package dev.arena.pvpai.client.widgets;

/** One place for every colour, radius and text size in the UI, so it stays coherent. */
public final class Theme {
    private Theme() {}

    // Backgrounds
    public static final int SCRIM = 0xC8060A12;
    public static final int PANEL = 0xF21A2030;
    public static final int PANEL_ALT = 0xFF232B3D;
    public static final int SURFACE = 0xFF2C3547;
    public static final int SURFACE_HOVER = 0xFF3A4660;
    public static final int SURFACE_DISABLED = 0xFF1E2431;
    public static final int BORDER = 0xFF3B4761;
    public static final int BORDER_STRONG = 0xFF56648A;

    // Text
    public static final int TEXT = 0xFFE9EEF8;
    public static final int TEXT_DIM = 0xFF9AA6BF;
    public static final int TEXT_FAINT = 0xFF6C7791;
    public static final int TEXT_ON_ACCENT = 0xFF0B0F18;

    // Accents
    public static final int ACCENT = 0xFF7AA2FF;
    public static final int ACCENT_DIM = 0xFF4A69A8;
    public static final int SUCCESS = 0xFF5AD68A;
    public static final int WARN = 0xFFE8B44A;
    public static final int DANGER = 0xFFEF5D6B;
    public static final int ENERGY = 0xFF6FE3C9;

    // Priority colours for goal chips
    public static final int GOAL_ATTACK = 0xFFE0673F;
    public static final int GOAL_APPROACH = 0xFFC9944A;
    public static final int GOAL_DEFEND = 0xFF6C8FD0;
    public static final int GOAL_HEAL = 0xFF5AD68A;
    public static final int GOAL_RETREAT = 0xFFB47AE0;
    public static final int GOAL_HALT = 0xFFEF5D6B;

    public static int goalColor(String goal) {
        if (goal == null) return TEXT_DIM;
        return switch (goal) {
            case "ATTACK", "EXPLOIT" -> GOAL_ATTACK;
            case "APPROACH", "POKE" -> GOAL_APPROACH;
            case "DEFEND", "REPOSITION" -> GOAL_DEFEND;
            case "HEAL" -> GOAL_HEAL;
            case "RETREAT", "SURVIVE_IMMEDIATE" -> GOAL_RETREAT;
            case "HALT" -> GOAL_HALT;
            default -> TEXT_DIM;
        };
    }

    /** Colour for an arbitrary goal name (the dashboard passes whatever the engine reported). */
    public static int goalColor(Enum<?> goal) {
        return goal == null ? TEXT_DIM : goalColor(goal.name());
    }

    public static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    // Metrics
    public static final int PAD = 10;
    public static final int ROW = 18;
    public static final int RADIUS = 6;
    public static final int HEADER_H = 46;
    public static final int SIDEBAR_W = 132;
    public static final int FOOTER_H = 30;
}
