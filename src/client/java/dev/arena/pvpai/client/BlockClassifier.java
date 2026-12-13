package dev.arena.pvpai.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Classifies blocks by registry id plus collision shape, never by comparing against
 * {@code Blocks.<FIELD>} constants.
 *
 * <p>Two reasons, both learned the hard way:
 * <ul>
 *   <li>Yarn consistently places the block registry in {@code net.minecraft.block} and Mojang's own
 *       names move between drops, so id strings are the stable thing to key on.</li>
 *   <li>A collision-shape test answers the question the AI actually asks ("can I walk through
 *       this?") for vanilla and modded blocks alike, including blocks this build has never heard
 *       of, instead of depending on a hard-coded list that silently rots.</li>
 * </ul>
 * Unknown ids fall back to "solid, not a hazard", which is the safe direction to be wrong in.
 */
public final class BlockClassifier {

    private BlockClassifier() {}

    /** Registry path of the block behind a state, e.g. {@code lava}, {@code oak_planks}. */
    public static String idOf(BlockState state) {
        if (state == null) return "";
        Block block = state.getBlock();
        if (block == null) return "";
        Identifier id = BuiltInRegistries.BLOCK.getKey(block);
        return id == null ? "" : id.getPath();
    }

    /**
     * True when the block has any collision volume. Computed from the shape rather than a name
     * list, so a modded slab, fence or plant is handled correctly without being enumerated here.
     */
    public static boolean blocksMovement(BlockState state) {
        if (state == null || state.isAir()) return false;
        VoxelShape shape = state.getCollisionShape(null, BlockPos.ZERO);
        return shape != null && !shape.isEmpty();
    }

    /** Liquids, including the flowing variants and bubble columns. */
    public static boolean isLiquid(BlockState state) {
        String id = idOf(state);
        return id.equals("water") || id.equals("lava") || id.equals("bubble_column")
                || id.endsWith("flowing_water") || id.endsWith("flowing_lava");
    }

    /** Cobwebs get their own test because they slow movement while letting you walk through. */
    public static boolean isCobweb(BlockState state) {
        return idOf(state).equals("cobweb");
    }

    /** Blocks that damage or trap a player standing in them. */
    public static boolean isHazard(BlockState state) {
        String id = idOf(state);
        return switch (id) {
            case "lava", "fire", "soul_fire", "magma_block", "cactus", "sweet_berry_bush",
                 "powder_snow", "campfire", "soul_campfire", "cobweb", "wither_rose",
                 "pointed_dripstone", "bubble_column", "water" -> true;
            default -> false;
        };
    }

    /** Rough hardness, used to decide whether breaking a block is a realistic escape. */
    public static float hardness(BlockState state) {
        if (state == null) return 0f;
        try {
            float h = state.getDestroySpeed(null, BlockPos.ZERO);
            // Negative hardness means unbreakable (bedrock, barrier, portal frame).
            return h < 0 ? 100f : h;
        } catch (RuntimeException e) {
            // A modded block that needs a level to answer: assume "slow to break", not "instant".
            return 5f;
        }
    }
}
