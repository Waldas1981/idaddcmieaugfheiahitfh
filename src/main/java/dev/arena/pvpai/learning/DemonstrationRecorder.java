package dev.arena.pvpai.learning;

import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.core.WorldSnapshot;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;

/**
 * Records (observation, action) pairs for imitation learning.
 *
 * <p>Only consented recordings are written, only what the client can already see is stored, and
 * the file is plain CSV in the mod's own folder - nothing is uploaded anywhere. The game will not
 * record chat, keystrokes outside the controlled inputs, or server addresses.
 */
public final class DemonstrationRecorder {

    public static final List<String> FEATURE_NAMES = List.of(
            "health", "food", "distance", "dHealth", "dVelocityX", "dVelocityZ",
            "blocking", "targetBlocking", "targetJumping", "attackCooldown", "onGround",
            "inCobweb", "sprinting", "targetHealthKnown", "myWeaponTier", "targetWeaponTier"
    );

    /**
     * Label width. The first {@link #FEATURE_NAMES} columns of a sample are the observation; the
     * labels follow. {@link ImitationModel#INPUTS} must equal {@code FEATURE_NAMES.size()}.
     */
    public static final int ACTION_WIDTH = 8;

    private final Path folder;
    private BufferedWriter writer;
    private long samples;
    private boolean consentGiven;

    public DemonstrationRecorder(Path folder) {
        this.folder = folder;
    }

    public void giveConsent(boolean consent) { this.consentGiven = consent; }

    public boolean recording() { return writer != null; }
    public long samples() { return samples; }
    public Path folder() { return folder; }

    public boolean start(String sessionName) {
        if (!consentGiven) return false;
        try {
            Files.createDirectories(folder);
            Path file = folder.resolve("session-" + sessionName + ".csv");
            writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            if (Files.size(file) == 0) {
                writer.write("tick," + String.join(",", FEATURE_NAMES) + "\n");
            }
            return true;
        } catch (IOException e) {
            writer = null;
            return false;
        }
    }

    public void stop() {
        if (writer == null) return;
        try { writer.flush(); writer.close(); } catch (IOException ignored) { }
        writer = null;
    }

    /** Writes one row. Safe to call every tick; a null writer is a no-op. */
    public void record(WorldSnapshot w, EntityState target, double[] actions) {
        if (writer == null) return;
        double[] f = features(w, target);
        StringBuilder sb = new StringBuilder();
        sb.append(w.tickIndex).append(',');
        for (int i = 0; i < f.length; i++) {
            sb.append(String.format("%.4f", f[i]));
            if (i < f.length - 1) sb.append(',');
        }
        sb.append(',');
        for (int i = 0; i < actions.length; i++) {
            sb.append(String.format("%.3f", actions[i]));
            if (i < actions.length - 1) sb.append(',');
        }
        sb.append('\n');
        try {
            writer.write(sb.toString());
            samples++;
        } catch (IOException e) {
            stop();
        }
    }

    private double[] features(WorldSnapshot w, EntityState t) {
        SelfState s = w.self;
        double[] f = new double[FEATURE_NAMES.size()];
        f[0] = s.health / 20.0;
        f[1] = s.food / 20.0;
        f[2] = t == null ? 1.0 : Math.min(1.0, t.distance / 20.0);
        f[3] = t == null ? 0 : Math.min(1.0, t.velocity.length() / 2.0);
        f[4] = t == null ? 0 : Math.max(-1, Math.min(1, t.velocity.x()));
        f[5] = t == null ? 0 : Math.max(-1, Math.min(1, t.velocity.z()));
        f[6] = t != null && t.blocking ? 1 : 0;
        // "target blocking" and "target using an item" are separate facts in 26.3: a shield is
        // blocking, an eaten apple is using. Recording the same bit twice taught the model nothing.
        f[7] = t != null && t.usingItem ? 1 : 0;
        f[8] = t != null && t.jumping ? 1 : 0;
        f[9] = s.attackCooldown;
        f[10] = s.onGround ? 1 : 0;
        f[11] = s.inCobweb ? 1 : 0;
        f[12] = s.sprinting ? 1 : 0;
        f[13] = t != null && t.healthKnown ? 1 : 0;
        f[14] = weaponTier(s.heldItem);
        f[15] = t == null ? 0 : weaponTier(t.heldItem);
        return f;
    }

    private double weaponTier(String item) {
        if (item == null) return 0;
        String i = item.toLowerCase();
        if (i.contains("netherite")) return 1.0;
        if (i.contains("diamond")) return 0.85;
        if (i.contains("iron")) return 0.65;
        if (i.contains("stone")) return 0.45;
        if (i.contains("gold")) return 0.5;
        if (i.contains("wood")) return 0.25;
        return 0.1;
    }

    public List<Path> listSessions() {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(folder)) return out;
        try (var stream = Files.list(folder)) {
            stream.filter(p -> p.toString().endsWith(".csv")).sorted().forEach(out::add);
        } catch (IOException ignored) { }
        return out;
    }

    public boolean deleteAll() {
        boolean ok = true;
        for (Path p : listSessions()) {
            try { Files.deleteIfExists(p); } catch (IOException e) { ok = false; }
        }
        return ok;
    }
}
