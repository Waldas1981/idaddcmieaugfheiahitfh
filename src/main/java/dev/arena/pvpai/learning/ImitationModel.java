package dev.arena.pvpai.learning;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * A small, honestly-labelled imitation model: a two layer perceptron trained with plain SGD on
 * recorded features. It is <b>not</b> a deep reinforcement learner and it does not claim to play
 * better than the rule engine - it is an optional blending layer that nudges movement, sprint,
 * jump and attack probabilities towards what the recorded player did.
 *
 * <p>If no trained model file exists, {@link #loaded()} is false and the engine falls back to the
 * deterministic rule set. Nothing pretends to be trained.
 */
public final class ImitationModel {

    /** Observation width. Derived from the recorder so the two cannot drift apart. */
    public static final int INPUTS = DemonstrationRecorder.FEATURE_NAMES.size();
    public static final int HIDDEN = 24;
    public static final int OUTPUTS = DemonstrationRecorder.ACTION_WIDTH; // moveX, moveZ, sprint, jump, attack, useItem, block, hotbar

    private final double[][] w1 = new double[HIDDEN][INPUTS];
    private final double[] b1 = new double[HIDDEN];
    private final double[][] w2 = new double[OUTPUTS][HIDDEN];
    private final double[] b2 = new double[OUTPUTS];
    private boolean loaded;

    public boolean loaded() { return loaded; }

    /** One-line description for the UI. Never claims a model exists when it does not. */
    public String describe() {
        return loaded
                ? "trained checkpoint loaded (" + INPUTS + " inputs -> " + OUTPUTS + " outputs)"
                : "no model loaded - rule engine only";
    }

    public ImitationModel(long seed) {
        Random r = new Random(seed);
        for (int i = 0; i < HIDDEN; i++) {
            for (int j = 0; j < INPUTS; j++) w1[i][j] = (r.nextDouble() * 2 - 1) * Math.sqrt(2.0 / INPUTS);
            b1[i] = 0;
        }
        for (int i = 0; i < OUTPUTS; i++) {
            for (int j = 0; j < HIDDEN; j++) w2[i][j] = (r.nextDouble() * 2 - 1) * Math.sqrt(2.0 / HIDDEN);
            b2[i] = 0;
        }
    }

    public double[] forward(double[] x) {
        double[] h = new double[HIDDEN];
        for (int i = 0; i < HIDDEN; i++) {
            double s = b1[i];
            for (int j = 0; j < INPUTS; j++) s += w1[i][j] * x[j];
            h[i] = Math.tanh(s);
        }
        double[] o = new double[OUTPUTS];
        for (int i = 0; i < OUTPUTS; i++) {
            double s = b2[i];
            for (int j = 0; j < HIDDEN; j++) s += w2[i][j] * h[j];
            o[i] = Math.tanh(s);
        }
        return o;
    }

    /**
     * Trains on a CSV produced by {@link DemonstrationRecorder}. Returns the final mean squared
     * error over the last epoch, or -1 when the file cannot be read.
     */
    public double train(Path csv, int epochs, double learningRate) {
        List<double[]> rows = readCsv(csv);
        if (rows.isEmpty()) return -1;

        double lastMse = -1;
        for (int epoch = 0; epoch < epochs; epoch++) {
            double mse = 0;
            for (double[] row : rows) {
                double[] x = new double[INPUTS];
                System.arraycopy(row, 0, x, 0, INPUTS);
                double[] y = new double[OUTPUTS];
                int available = Math.min(OUTPUTS, row.length - INPUTS);
                for (int i = 0; i < available; i++) y[i] = row[INPUTS + i];

                double[] h = new double[HIDDEN];
                for (int i = 0; i < HIDDEN; i++) {
                    double s = b1[i];
                    for (int j = 0; j < INPUTS; j++) s += w1[i][j] * x[j];
                    h[i] = Math.tanh(s);
                }
                double[] o = new double[OUTPUTS];
                for (int i = 0; i < OUTPUTS; i++) {
                    double s = b2[i];
                    for (int j = 0; j < HIDDEN; j++) s += w2[i][j] * h[j];
                    o[i] = Math.tanh(s);
                    mse += (o[i] - y[i]) * (o[i] - y[i]);
                }

                for (int i = 0; i < OUTPUTS; i++) {
                    double delta = (o[i] - y[i]) * (1 - o[i] * o[i]);
                    if (i >= available) delta = 0;
                    b2[i] -= learningRate * delta;
                    for (int j = 0; j < HIDDEN; j++) w2[i][j] -= learningRate * delta * h[j];
                    for (int j = 0; j < HIDDEN; j++) {
                        double hDelta = delta * w2[i][j] * (1 - h[j] * h[j]);
                        b1[j] -= learningRate * hDelta * 0.1;
                        for (int k = 0; k < INPUTS; k++) w1[j][k] -= learningRate * hDelta * 0.1 * x[k];
                    }
                }
            }
            lastMse = mse / rows.size();
        }
        loaded = true;
        return lastMse;
    }

    public void save(Path file) throws IOException {
        Files.createDirectories(file.getParent());
        StringBuilder sb = new StringBuilder();
        sb.append("# pvpai imitation model v1 inputs=").append(INPUTS)
          .append(" hidden=").append(HIDDEN).append(" outputs=").append(OUTPUTS).append('\n');
        for (int i = 0; i < HIDDEN; i++) {
            sb.append("w1 ").append(i);
            for (int j = 0; j < INPUTS; j++) sb.append(' ').append(w1[i][j]);
            sb.append('\n');
        }
        for (int i = 0; i < HIDDEN; i++) sb.append("b1 ").append(i).append(' ').append(b1[i]).append('\n');
        for (int i = 0; i < OUTPUTS; i++) {
            sb.append("w2 ").append(i);
            for (int j = 0; j < HIDDEN; j++) sb.append(' ').append(w2[i][j]);
            sb.append('\n');
        }
        for (int i = 0; i < OUTPUTS; i++) sb.append("b2 ").append(i).append(' ').append(b2[i]).append('\n');
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    public boolean load(Path file) {
        if (!Files.isRegularFile(file)) return false;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] parts = line.trim().split("\\s+");
                int idx = Integer.parseInt(parts[1]);
                switch (parts[0]) {
                    case "w1" -> { for (int j = 0; j < INPUTS; j++) w1[idx][j] = Double.parseDouble(parts[2 + j]); }
                    case "b1" -> b1[idx] = Double.parseDouble(parts[2]);
                    case "w2" -> { for (int j = 0; j < HIDDEN; j++) w2[idx][j] = Double.parseDouble(parts[2 + j]); }
                    case "b2" -> b2[idx] = Double.parseDouble(parts[2]);
                    default -> { }
                }
            }
            loaded = true;
            return true;
        } catch (Exception e) {
            loaded = false;
            return false;
        }
    }

    private List<double[]> readCsv(Path csv) {
        List<double[]> out = new ArrayList<>();
        try {
            List<String> lines = Files.readAllLines(csv, StandardCharsets.UTF_8);
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i).trim();
                if (line.isEmpty()) continue;
                String[] parts = line.split(",");
                if (parts.length < INPUTS + 1) continue;
                double[] row = new double[parts.length - 1]; // skip the tick column
                for (int k = 1; k < parts.length; k++) row[k - 1] = Double.parseDouble(parts[k]);
                out.add(row);
            }
        } catch (Exception ignored) { }
        return out;
    }
}
