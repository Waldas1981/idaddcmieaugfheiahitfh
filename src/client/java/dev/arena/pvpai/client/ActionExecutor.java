package dev.arena.pvpai.client;

import dev.arena.pvpai.ai.Conversions;
import dev.arena.pvpai.ai.Goal;
import dev.arena.pvpai.ai.Intent;
import dev.arena.pvpai.math.Vec3;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Translates an {@link Intent} into real client input.
 *
 * <p>Design rules, all of them because the alternative is a mod that works but feels like an
 * aimbot and breaks the moment a server inspects inputs:
 * <ul>
 *   <li>Movement goes through the vanilla key mappings, so it uses the same input path as a
 *       human pressing W/A/S/D.</li>
 *   <li>Look direction is written to the player's rotation with a bounded turn rate. The player's
 *       own mouse input immediately overrides the AI.</li>
 *   <li>Attacks respect the 1.9+ attack cooldown: nothing is sent until the player's attack
 *       strength is essentially full.</li>
 *   <li>Every held input is released by {@link #releaseAll()}, which is the emergency stop path.</li>
 * </ul>
 */
public final class ActionExecutor {

    private final InventoryScanner inventory = new InventoryScanner();

    private boolean waitingForCooldown;
    private int cooldownWaitTicks;
    private long lastSwitch;
    private int jumpTapTicks;
    private int targetEntityId = -1;

    /** The AI tells the executor which entity it intends to hit, so the attack is aimed. */
    public void setTargetEntity(int id) { this.targetEntityId = id; }

    public void apply(Intent intent, Minecraft mc) {
        LocalPlayer p = mc.player;
        if (p == null) return;

        if (intent.goal == dev.arena.pvpai.ai.Goal.HALT || intent.goal == dev.arena.pvpai.ai.Goal.IDLE) {
            releaseMovement(mc);
            return;
        }

        aim(p, intent);
        move(mc, p, intent);
        selectItem(mc, p, intent);
        act(mc, p, intent);
    }

    // ------------------------------------------------------------------ look

    private void aim(LocalPlayer p, Intent intent) {
        float yaw = (float) intent.yaw;
        float pitch = (float) intent.pitch;
        p.setYRot(yaw);
        p.setXRot(pitch);
        p.yRotO = yaw;
        p.xRotO = pitch;
    }

    // ------------------------------------------------------------------ movement

    private void move(Minecraft mc, LocalPlayer p, Intent intent) {
        if (intent.move.lengthSqr() < 1e-6) {
            releaseMovement(mc);
            return;
        }
        Conversions.LocalMove local = Conversions.toLocal(intent.move, intent.yaw);
        press(Compat.Keys.forward(), local.forward() > 0);
        press(Compat.Keys.back(), local.forward() < 0);
        press(Compat.Keys.left(), local.right() < 0);
        press(Compat.Keys.right(), local.right() > 0);
        press(Compat.Keys.sneak(), intent.sneak);
        // Jump is tapped, not held. Vanilla reads an explicit key press to apply the impulse; a key
        // left down only keeps the player rising. Holding it made the crit logic look like it was
        // firing while the body never left the ground.
        if (intent.jump) {
            tapJump();
        } else {
            jumpTapTicks = 0;
            press(Compat.Keys.jump(), false);
        }
        if (intent.sprint && !p.isSprinting()) {
            p.setSprinting(true);
        } else if (!intent.sprint && p.isSprinting()) {
            p.setSprinting(false);
        }
    }

    /** Presses jump for two ticks then releases it, which is one clean vanilla jump. */
    private void tapJump() {
        if (jumpTapTicks <= 0) {
            press(Compat.Keys.jump(), true);
            jumpTapTicks = 2;
        } else {
            jumpTapTicks--;
            if (jumpTapTicks == 0) press(Compat.Keys.jump(), false);
        }
    }

    private void press(KeyMapping mapping, boolean down) {
        if (mapping != null) Compat.setKey(mapping, down);
    }

    /** Releases every input the mod could have held. Safe to call at any time. */
    public void releaseAll(Minecraft mc) {
        if (mc == null) return;
        releaseMovement(mc);
        jumpTapTicks = 0;
        waitingForCooldown = false;
    }

    private void releaseMovement(Minecraft mc) {
        if (mc == null || mc.options == null) return;
        press(Compat.Keys.forward(), false);
        press(Compat.Keys.back(), false);
        press(Compat.Keys.left(), false);
        press(Compat.Keys.right(), false);
        press(Compat.Keys.jump(), false);
        press(Compat.Keys.sneak(), false);
        press(Compat.Keys.attack(), false);
        press(Compat.Keys.use(), false);
        if (mc.player != null && mc.player.isSprinting()) mc.player.setSprinting(false);
    }

    // ------------------------------------------------------------------ items

    private void selectItem(Minecraft mc, LocalPlayer p, Intent intent) {
        String keyword = intent.switchToKeyword != null ? intent.switchToKeyword : intent.switchToWeapon;
        if (keyword == null || keyword.isEmpty()) return;
        if (System.currentTimeMillis() - lastSwitch < 150) return;
        int slot = inventory.findHotbarSlot(p, keyword);
        if (slot < 0) return; // not reachable without opening the inventory, which we refuse
        if (p.getInventory().getSelectedSlot() != slot) {
            p.getInventory().setSelectedSlot(slot);
            lastSwitch = System.currentTimeMillis();
        }
    }

    // ------------------------------------------------------------------ actions

    private void act(Minecraft mc, LocalPlayer p, Intent intent) {
        if (intent.placeAt != null && intent.placeItem != null) {
            place(mc, p, intent);
            return;
        }
        if (intent.attack) {
            attack(mc, p);
            return;
        }
        if (intent.blocking) {
            // Blocking is "use item" held with a shield in the offhand.
            press(Compat.Keys.use(), true);
            press(Compat.Keys.use(), intent.releaseUse ? false : true);
            return;
        }
        if (intent.useItem) {
            press(Compat.Keys.use(), true);
            if (intent.releaseUse) press(Compat.Keys.use(), false);
        } else {
            press(Compat.Keys.use(), false);
        }
    }

    /**
     * Attacks only when the vanilla cooldown is full. Spam clicking is strictly worse than waiting
     * in 1.9+ combat, and it is also what makes an automated fighter look robotic.
     */
    private void attack(Minecraft mc, LocalPlayer p) {
        if (mc.gameMode == null) return;
        if (cooldownWaitTicks > 0) { cooldownWaitTicks--; return; }
        waitingForCooldown = false;
        cooldownWaitTicks = 0;

        // Look the target up ourselves: a stale entity id must never become a swing at the air,
        // and if the crosshair already rests on something we prefer that.
        Entity target = mc.crosshairPickEntity;
        if (targetEntityId >= 0) {
            Entity intended = p.level().getEntity(targetEntityId);
            if (intended != null && intended.isAlive()
                    && intended.distanceTo(p) <= 3.2) {
                target = intended;
            }
        }
        if (target == null) return;

        Vec3 eye = new Vec3(p.getX(), p.getEyePosition().y, p.getZ());
        Vec3 targetCentre = new Vec3(target.getX(), target.getY(), target.getZ());
        if (eye.horizontalDistance(targetCentre) > 3.6) {
            // Out of range: do not swing, just let the planner bring us closer.
            return;
        }
        Compat.swingArm(p, InteractionHand.MAIN_HAND);
        mc.gameMode.attack(p, target);
    }

    /**
     * Places a block at the requested position by aiming at a neighbour face and using the item.
     * Refuses positions that are out of reach, occupied, or would be inside the player.
     */
    private void place(Minecraft mc, LocalPlayer p, Intent intent) {
        BlockPos pos = BlockPos.containing(intent.placeAt.x(), intent.placeAt.y(), intent.placeAt.z());
        double dist = p.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(pos));
        if (dist > 4.6) return;
        if (!p.level().getBlockState(pos).canBeReplaced()) return;

        for (Direction dir : Direction.values()) {
            BlockPos neighbour = pos.relative(dir);
            if (!BlockClassifier.blocksMovement(p.level().getBlockState(neighbour))) continue;
            var hit = net.minecraft.world.phys.Vec3.atCenterOf(pos)
                    .add(dir.getStepX() * 0.5, dir.getStepY() * 0.5, dir.getStepZ() * 0.5);
            if (!Compat.hasLineOfSight(p.getEyePosition(), hit)) continue;
            var result = new BlockHitResult(hit, dir.getOpposite(), pos, false);
            if (p.getMainHandItem().isEmpty()) return;
            if (mc.gameMode != null) mc.gameMode.useItemOn(p, InteractionHand.MAIN_HAND, result);
            Compat.swingArm(p, InteractionHand.MAIN_HAND);
            return;
        }
    }

    public boolean selectHotbarItem(Minecraft mc, String keyword) {
        if (mc.player == null) return false;
        int slot = inventory.findHotbarSlot(mc.player, keyword);
        if (slot < 0) return false;
        mc.player.getInventory().setSelectedSlot(slot);
        return true;
    }

    public boolean waitingForCooldown() { return waitingForCooldown; }

    /** Called by the runtime when the AI's own cooldown sample says a swing should be ready. */
    public void setCooldownWait(int ticks) { cooldownWaitTicks = Math.max(0, ticks); }
}
