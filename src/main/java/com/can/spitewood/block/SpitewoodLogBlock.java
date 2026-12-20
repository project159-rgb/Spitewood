package com.can.spitewood.block;

import com.can.spitewood.blockentity.AmbushTreeBlockEntity;
import com.can.spitewood.blockentity.TimberTrapBlockEntity;
import com.can.spitewood.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * Spitewood forest log block. Looks like eerie dark moss-oak timber, supports axe stripping
 * into {@link ModBlocks#STRIPPED_SPITEWOOD_LOG}, and camouflages both
 * {@link AmbushTreeCoreBlock} and {@link TimberTrapBaseBlock} tree trunks.
 * <p>
 * When struck or broken by a player, {@link #alertConnectedAmbushCores} wakes connected
 * Ambush Tree Cores and {@link #triggerConnectedTimberAndApples} triggers connected
 * Timber Trap bases and ripe canopy {@link SpiteAppleClusterBlock}s.
 */
public class SpitewoodLogBlock extends RotatedPillarBlock {
    private static final int MAX_XZ_OFFSET = 2;
    private static final int MAX_Y_OFFSET = 6;
    private static final int MAX_VISITED_BLOCKS = 96;
    private static final int CANOPY_APPLE_XZ_RADIUS = 3;

    public SpitewoodLogBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockState getToolModifiedState(
            BlockState state, UseOnContext context, ItemAbility itemAbility, boolean simulate
    ) {
        if (itemAbility == ItemAbilities.AXE_STRIP) {
            return ModBlocks.STRIPPED_SPITEWOOD_LOG.get()
                    .defaultBlockState()
                    .setValue(AXIS, state.getValue(AXIS));
        }
        return super.getToolModifiedState(state, context, itemAbility, simulate);
    }

    /**
     * Performs a bounded connected-trunk BFS (up to ±6 Y, ±2 XZ from {@code originPos}) across
     * {@code spitewood_log} and {@code ambush_tree_core} blocks, alerting every connected
     * non-disarmed {@link AmbushTreeBlockEntity} to target {@code attacker}.
     */
    public static void alertConnectedAmbushCores(ServerLevel level, BlockPos originPos, LivingEntity attacker) {
        if (attacker == null || !attacker.isAlive()) {
            return;
        }

        BlockPos origin = originPos.immutable();
        if (!level.isLoaded(origin)) {
            return;
        }
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(origin);
        visited.add(origin);

        while (!queue.isEmpty() && visited.size() < MAX_VISITED_BLOCKS) {
            BlockPos current = queue.poll();
            BlockState currentState = level.getBlockState(current);

            if (currentState.is(ModBlocks.AMBUSH_TREE_CORE.get())
                    && !currentState.getValue(AmbushTreeCoreBlock.DISARMED)) {
                BlockEntity be = level.getBlockEntity(current);
                if (be instanceof AmbushTreeBlockEntity ambush) {
                    ambush.triggerFromTrunk(level, attacker, false);
                }
            }

            // Traverse connected trunk blocks (26-connected for straight or slightly gnarled trunks)
            for (int dy = -1; dy <= 1; dy++) {
                int ny = current.getY() + dy;
                if (Math.abs(ny - origin.getY()) > MAX_Y_OFFSET) {
                    continue;
                }
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = current.getX() + dx;
                    if (Math.abs(nx - origin.getX()) > MAX_XZ_OFFSET) {
                        continue;
                    }
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        int nz = current.getZ() + dz;
                        if (Math.abs(nz - origin.getZ()) > MAX_XZ_OFFSET) {
                            continue;
                        }

                        BlockPos next = new BlockPos(nx, ny, nz);
                        if (visited.contains(next) || !level.isLoaded(next)) {
                            continue;
                        }

                        BlockState nextState = level.getBlockState(next);
                        if (nextState.is(ModBlocks.SPITEWOOD_LOG.get())
                                || nextState.is(ModBlocks.AMBUSH_TREE_CORE.get())) {
                            visited.add(next);
                            queue.add(next);
                        }
                    }
                }
            }
        }
    }

    /**
     * Scans a connected Spitewood trunk (and nearby canopy if starting from leaves/log/base)
     * to trigger any connected untrigged {@link TimberTrapBaseBlock} and drop any ripe
     * {@link SpiteAppleClusterBlock}s hanging on the shaken tree.
     */
    public static void triggerConnectedTimberAndApples(
            ServerLevel level, BlockPos originPos, @Nullable LivingEntity attacker
    ) {
        if (attacker == null || !attacker.isAlive()) {
            return;
        }

        BlockPos origin = originPos.immutable();
        if (!level.isLoaded(origin)) {
            return;
        }
        BlockState originState = level.getBlockState(origin);

        // If the struck block itself is a ripe Spite Apple Cluster, drop it directly
        if (originState.is(ModBlocks.SPITE_APPLE_CLUSTER.get())
                && originState.getValue(SpiteAppleClusterBlock.AGE) >= SpiteAppleClusterBlock.MAX_AGE) {
            SpiteAppleClusterBlock.triggerClusterDrop(level, origin, originState, attacker, false);
        }

        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();
        queue.add(origin);
        visited.add(origin);

        // If starting on leaves or apple cluster, seed BFS with any adjacent/nearby trunk logs
        if (originState.is(ModBlocks.SPITEWOOD_LEAVES.get())
                || originState.is(ModBlocks.SPITE_APPLE_CLUSTER.get())) {
            for (int dy = -2; dy <= 1; dy++) {
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        BlockPos probe = origin.offset(dx, dy, dz);
                        if (!visited.contains(probe) && level.isLoaded(probe) && isTrunkBlock(level.getBlockState(probe))) {
                            visited.add(probe);
                            queue.add(probe);
                        }
                    }
                }
            }
        }

        int minX = origin.getX();
        int maxX = origin.getX();
        int minY = origin.getY();
        int maxY = origin.getY();
        int minZ = origin.getZ();
        int maxZ = origin.getZ();
        boolean foundTrunk = isTrunkBlock(originState);

        while (!queue.isEmpty() && visited.size() < MAX_VISITED_BLOCKS) {
            BlockPos current = queue.poll();
            BlockState currentState = level.getBlockState(current);

            if (isTrunkBlock(currentState)) {
                foundTrunk = true;
                minX = Math.min(minX, current.getX());
                maxX = Math.max(maxX, current.getX());
                minY = Math.min(minY, current.getY());
                maxY = Math.max(maxY, current.getY());
                minZ = Math.min(minZ, current.getZ());
                maxZ = Math.max(maxZ, current.getZ());
            }

            if (currentState.is(ModBlocks.TIMBER_TRAP_BASE.get())
                    && !currentState.getValue(TimberTrapBaseBlock.TRIGGERED)) {
                BlockEntity be = level.getBlockEntity(current);
                if (be instanceof TimberTrapBlockEntity timber) {
                    timber.triggerFall(level, attacker);
                }
            }

            // Traverse connected trunk blocks
            for (int dy = -1; dy <= 1; dy++) {
                int ny = current.getY() + dy;
                if (Math.abs(ny - origin.getY()) > MAX_Y_OFFSET) {
                    continue;
                }
                for (int dx = -1; dx <= 1; dx++) {
                    int nx = current.getX() + dx;
                    if (Math.abs(nx - origin.getX()) > MAX_XZ_OFFSET) {
                        continue;
                    }
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        int nz = current.getZ() + dz;
                        if (Math.abs(nz - origin.getZ()) > MAX_XZ_OFFSET) {
                            continue;
                        }

                        BlockPos next = new BlockPos(nx, ny, nz);
                        if (visited.contains(next) || !level.isLoaded(next)) {
                            continue;
                        }

                        BlockState nextState = level.getBlockState(next);
                        if (isTrunkBlock(nextState)) {
                            visited.add(next);
                            queue.add(next);
                        }
                    }
                }
            }
        }

        // Scan canopy volume around discovered trunk (or struck leaves) for ripe Spite Apple Clusters
        int scanMinX = (foundTrunk ? minX : origin.getX()) - CANOPY_APPLE_XZ_RADIUS;
        int scanMaxX = (foundTrunk ? maxX : origin.getX()) + CANOPY_APPLE_XZ_RADIUS;
        int scanMinY = foundTrunk ? minY : origin.getY() - 2;
        int scanMaxY = foundTrunk ? maxY + 3 : origin.getY() + 2;
        int scanMinZ = (foundTrunk ? minZ : origin.getZ()) - CANOPY_APPLE_XZ_RADIUS;
        int scanMaxZ = (foundTrunk ? maxZ : origin.getZ()) + CANOPY_APPLE_XZ_RADIUS;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int y = scanMinY; y <= scanMaxY; y++) {
            for (int x = scanMinX; x <= scanMaxX; x++) {
                for (int z = scanMinZ; z <= scanMaxZ; z++) {
                    cursor.set(x, y, z);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    BlockState candidate = level.getBlockState(cursor);
                    if (candidate.is(ModBlocks.SPITE_APPLE_CLUSTER.get())
                            && candidate.getValue(SpiteAppleClusterBlock.AGE) >= SpiteAppleClusterBlock.MAX_AGE) {
                        SpiteAppleClusterBlock.triggerClusterDrop(
                                level, cursor.immutable(), candidate, attacker, false
                        );
                    }
                }
            }
        }
    }

    private static boolean isTrunkBlock(BlockState state) {
        return state.is(ModBlocks.SPITEWOOD_LOG.get())
                || state.is(ModBlocks.TIMBER_TRAP_BASE.get())
                || state.is(ModBlocks.AMBUSH_TREE_CORE.get());
    }
}
