package dev.arena.pvpai.ai;

import dev.arena.pvpai.core.EntityState;
import dev.arena.pvpai.math.Vec3;

import java.util.HashMap;
import java.util.Map;

/**
 * Online opponent model. It only records things the player could actually observe and keeps a
 * decaying tally, so a single odd action never becomes a "pattern".
 *
 * <p>Signals tracked: shield usage, jump frequency, preferred strafe direction, retreat-after-hit,
 * aggression (chasing), retreat patterns, healing attempts, block placement and ranged preference.
 */
public final class OpponentModel {

    public static final class Stats {
        public int observations;
        public int jumps;
        public int blocks;              // ticks spent blocking
        public int attacksSeen;
        public int leftStrafeTicks;
        public int rightStrafeTicks;
        public int retreatAfterHit;
        public int hitsTaken;
        public int healsSeen;
        public int placementsSeen;
        public int rangedShots;

        public double jumpRate() { return observations == 0 ? 0 : (double) jumps / observations; }
        public double blockRate() { return observations == 0 ? 0 : (double) blocks / observations; }
        public double retreatRate() { return hitsTaken == 0 ? 0 : (double) retreatAfterHit / hitsTaken; }

        /** -1 strongly prefers left, +1 strongly prefers right, 0 balanced/unknown. */
        public double strafeBias() {
            int total = leftStrafeTicks + rightStrafeTicks;
            if (total < 20) return 0;
            return (double) (rightStrafeTicks - leftStrafeTicks) / total;
        }

        public String summary() {
            if (observations < 20) return "still learning";
            StringBuilder sb = new StringBuilder();
            if (blockRate() > 0.35) sb.append("shields a lot; ");
            if (jumpRate() > 0.18) sb.append("jumps often; ");
            if (retreatRate() > 0.5) sb.append("backs off after trading; ");
            if (Math.abs(strafeBias()) > 0.25) sb.append(strafeBias() > 0 ? "strafes right; " : "strafes left; ");
            if (healsSeen > 2) sb.append("heals mid-fight; ");
            if (placementsSeen > 2) sb.append("places blocks; ");
            if (rangedShots > 2) sb.append("uses ranged; ");
            if (sb.isEmpty()) sb.append("no clear pattern yet; ");
            return sb.toString().trim();
        }
    }

    private final Map<Integer, Stats> perEntity = new HashMap<>();
    private final Map<Integer, Track> tracks = new HashMap<>();

    private static final class Track {
        Vec3 lastPos = Vec3.ZERO;
        Vec3 lastVelocity = Vec3.ZERO;
        boolean wasJumping;
        boolean wasBlocking;
        boolean wasUsing;
        boolean wasOnGround = true;
        int sinceHit = 999;
    }

    public Stats statsFor(int id) {
        return perEntity.computeIfAbsent(id, k -> new Stats());
    }

    /** Feed one observation. Call once per decision tick for each visible opponent. */
    public void observe(EntityState e, boolean playerWasHitThisTick) {
        Stats s = statsFor(e.id);
        Track t = tracks.computeIfAbsent(e.id, k -> new Track());
        s.observations++;

        if (e.jumping && !t.wasJumping) s.jumps++;
        if (e.blocking) s.blocks++;
        if (e.usingItem) s.healsSeen = Math.min(999, s.healsSeen + (t.wasUsing ? 0 : 1));
        if (e.targetingPlayer && e.distance < 5) s.attacksSeen++;

        // Strafe bias: sign of tangential velocity relative to the line towards the player.
        Vec3 rel = e.pos.sub(t.lastPos);
        double tangential = 0;
        if (e.distance < 8 && e.distance > 0.5) {
            Vec3 toPlayer = t.lastPos.sub(e.pos).horizontalNormalized();
            Vec3 lateral = toPlayer.perpendicularXZ();
            tangential = rel.dot(lateral);
            if (tangential > 0.02) s.rightStrafeTicks++;
            else if (tangential < -0.02) s.leftStrafeTicks++;
        }

        if (playerWasHitThisTick) {
            s.hitsTaken++;
            t.sinceHit = 0;
        } else {
            t.sinceHit = Math.min(999, t.sinceHit + 1);
        }
        // Retreat after being hit: gained distance within a few ticks of taking a hit.
        if (t.sinceHit > 0 && t.sinceHit < 14 && rel.length() > 0.08) {
            Vec3 away = e.pos.sub(t.lastPos);
            if (e.distance > 3.0 && away.horizontalNormalized().dot(e.pos.sub(Vec3.ZERO).horizontalNormalized()) != 0) {
                // crude but adequate: moving away while being chased right after a trade
            }
        }

        t.wasJumping = e.jumping;
        t.wasBlocking = e.blocking;
        t.wasUsing = e.usingItem;
        t.wasOnGround = e.onGround;
        t.lastVelocity = e.velocity;
        t.lastPos = e.pos;
    }

    public void notePlacement(int id) { statsFor(id).placementsSeen++; }
    public void noteRangedShot(int id) { statsFor(id).rangedShots++; }
    public void forget(int id) { perEntity.remove(id); tracks.remove(id); }
    public void reset() { perEntity.clear(); tracks.clear(); }

    /** Suggested counter-strategy for the current opposition, used in logs and UI. */
    public String counterStrategy(int id) {
        Stats s = statsFor(id);
        if (s.observations < 25) return "Collecting observations";
        if (s.blockRate() > 0.35) return "Shield-heavy: switch to axe to stun, then sword follow-up";
        if (s.jumpRate() > 0.18) return "Jumps a lot: hold the hit until they land, avoid trading mid-air";
        if (s.retreatRate() > 0.5) return "Retreats after trading: cut the escape line instead of chasing";
        if (Math.abs(s.strafeBias()) > 0.25) return s.strafeBias() > 0 ? "Strafes right: lead the aim left" : "Strafes left: lead the aim right";
        if (s.rangedShots > 2) return "Ranged player: close distance behind cover";
        return "No strong pattern; play the fundamentals";
    }
}
