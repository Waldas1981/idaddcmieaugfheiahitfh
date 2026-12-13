package dev.arena.pvpai.ai;

import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.core.SelfState;
import dev.arena.pvpai.math.AngleMath;
import dev.arena.pvpai.math.Vec3;
import dev.arena.pvpai.nav.MotionPredictor;

import java.util.Random;

/**
 * Aims the crosshair with a human-like turn rate, a predictive lead and a small deliberate error.
 *
 * <p>Two things matter for fairness here: the turn rate is capped (no instant snapping) and the
 * aim error is a real, persistent bias that decays - not a fake random wobble. Both are exposed as
 * settings so a user can make the AI slower, or (in a private test world) faster.
 */
public final class AimController {

    private final Random random;
    private final MotionPredictor predictor = new MotionPredictor();

    private double aimYaw;
    private double aimPitch;
    private double biasYaw;
    private double biasPitch;
    private int biasTicksLeft;
    private double currentStepDeg;

    public AimController(long seed) {
        this.random = new Random(seed);
    }

    public record AimResult(double yaw, double pitch, boolean onTarget, double errorDegrees) {}

    public AimResult aimAt(SelfState self, EntityState target, double maxTurnDegPerTick,
                           double aimErrorDegrees, int predictionTicks) {
        Vec3 eye = self.pos.add(0, 1.62, 0);
        Vec3 point = target == null ? eye.add(self.look.scale(10))
                : predictor.aimPoint(target, predictionTicks);
        return aimAtPoint(self, point, maxTurnDegPerTick, aimErrorDegrees, target);
    }

    public AimResult aimAtPoint(SelfState self, Vec3 point, double maxTurnDegPerTick,
                                double aimErrorDegrees, EntityState target) {
        Vec3 eye = self.pos.add(0, 1.62, 0);
        Vec3 delta = point.sub(eye);

        // Persistent bias, re-rolled every few ticks: this is what makes aim feel human and
        // also what makes the AI miss occasionally instead of being a perfect machine.
        if (biasTicksLeft <= 0) {
            biasYaw = (random.nextDouble() * 2 - 1) * aimErrorDegrees;
            biasPitch = (random.nextDouble() * 2 - 1) * aimErrorDegrees * 0.5;
            biasTicksLeft = 6 + random.nextInt(6);
        }
        biasTicksLeft--;

        double desiredYaw = delta.yawDegrees() + biasYaw;
        double desiredPitch = AngleMath.clampPitch(delta.pitchDegrees() + biasPitch);

        if (aimYaw == 0 && aimPitch == 0) {
            aimYaw = self.yaw;
            aimPitch = self.pitch;
        }

        double step = Math.max(0.35, maxTurnDegPerTick);
        currentStepDeg = step;
        aimYaw = AngleMath.step(aimYaw, desiredYaw, step);
        aimPitch = AngleMath.step(aimPitch, desiredPitch, step * 0.8);
        aimPitch = AngleMath.clampPitch(aimPitch);

        double error = Math.abs(AngleMath.delta(aimYaw, desiredYaw)) + Math.abs(aimPitch - desiredPitch);
        boolean onTarget = target != null && error < 4.0
                && withinFov(self.look, delta, 38.0);
        return new AimResult(aimYaw, aimPitch, onTarget, error);
    }

    /** True when the target is close enough to the crosshair that a click would connect. */
    public static boolean withinFov(Vec3 look, Vec3 towardTarget, double degrees) {
        double cos = look.normalized().dot(towardTarget.normalized());
        return cos >= Math.cos(Math.toRadians(degrees));
    }

    public void resetTo(SelfState self) {
        aimYaw = self.yaw;
        aimPitch = self.pitch;
        biasTicksLeft = 0;
    }

    public double currentStep() { return currentStepDeg; }
}
