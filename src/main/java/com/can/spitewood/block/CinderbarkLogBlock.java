package com.can.spitewood.block;

import com.can.spitewood.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.common.ItemAbility;

import javax.annotation.Nullable;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Cinderbark ("Kiziloz") forest log block. Supports axe stripping into
 * {@link ModBlocks#STRIPPED_CINDERBARK_LOG} and shakes connected canopies (including
 * 2x2 giant Ancient Cinderbark trees) to drop ripe {@link CinderbarkPodBlock} pods
 * when struck or broken.
 */
public class CinderbarkLogBlock extends RotatedPillarBlock {
    private static final int MAX_XZ_OFFSET = 5;
    private static final int MAX_Y_OFFSET = 18;
    private static final int MAX_VISITED_BLOCKS = 320;
    private static final int POD_SCAN_BELOW_DEPTH = 2;

    public CinderbarkLogBlock(BlockBehaviour.Properties properties) {
        super(properties);
    }

    @Nullable
    @Override
    public BlockState getToolModifiedState(
            BlockState state, UseOnContext context, ItemAbility itemAbility, boolean simulate
    ) {
        if (itemAbility == ItemAbilities.AXE_STRIP) {
            return ModBlocks.STRIPPED_CINDERBARK_LOG.get()
                    .defaultBlockState()
                    .setValue(AXIS, state.getValue(AXIS));
        }
        return super.getToolModifiedState(state, context, itemAbility, simulate);
    }

    /**
     * Performs a bounded BFS across connected {@code cinderbark_log} and {@code cinderbark_leaves}
     * (up to ±18 Y, ±5 XZ, max 320 visited blocks so it reaches 2x2 giant canopies), prioritizing
     * trunk logs before leaves, and scans up to 2 blocks below visited leaves/logs for ripe
     * {@link CinderbarkPodBlock}s ({@code AGE >= 2}) to trigger {@link CinderbarkPodBlock#triggerPodDrop}.
     */
    public static void triggerConnectedPods(
            ServerLevel level, BlockPos originPos, @Nullable LivingEntity attacker
    ) {
        LivingEntity validTarget = (attacker != null && attacker.isAlive() && !attacker.isRemoved())
                ? attacker
                : null;

        BlockPos origin = originPos.immutable();
        if (!level.isLoaded(origin)) {
            return;
        }
        BlockState originState = level.getBlockState(origin);

        // If the struck block itself is a ripe Cinderbark Pod, drop it immediately
        if (originState.is(ModBlocks.CINDERBARK_POD.get())
                && originState.getValue(CinderbarkPodBlock.AGE) >= CinderbarkPodBlock.MAX_AGE) {
            CinderbarkPodBlock.triggerPodDrop(level, origin, originState, validTarget);
        }

        Deque<BlockPos> queue = new ArrayDeque<>();
        Set<BlockPos> visited = new HashSet<>();

        if (isTreeBlock(originState)) {
            visited.add(origin);
            queue.addFirst(origin);
        } else {
            // Seed from adjacent Cinderbark leaves/logs if invoked from a pod or freshly broken block
            visited.add(origin);
            for (int dy = -1; dy <= 1; dy++) {
                for (int dx = -1; dx <= 1; dx++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        BlockPos seed = origin.offset(dx, dy, dz);
                        if (!level.isLoaded(seed)) {
                            continue;
                        }
                        BlockState seedState = level.getBlockState(seed);
                        if (isTreeBlock(seedState) && visited.add(seed)) {
                            if (seedState.is(ModBlocks.CINDERBARK_LOG.get())) {
                                queue.addFirst(seed);
                            } else {
                                queue.addLast(seed);
                            }
                        }
                    }
                }
            }
        }

        BlockPos.MutableBlockPos belowCursor = new BlockPos.MutableBlockPos();

        while (!queue.isEmpty() && visited.size() <= MAX_VISITED_BLOCKS) {
            BlockPos current = queue.pollFirst();
            BlockState currentState = level.getBlockState(current);

            // Scan 1..2 blocks below leaves (and branch logs) for hanging ripe pods
            if (currentState.is(ModBlocks.CINDERBARK_LEAVES.get())
                    || currentState.is(ModBlocks.CINDERBARK_LOG.get())) {
                for (int depth = 1; depth <= POD_SCAN_BELOW_DEPTH; depth++) {
                    belowCursor.set(current.getX(), current.getY() - depth, current.getZ());
                    if (!level.isLoaded(belowCursor)) {
                        break;
                    }
                    BlockState belowState = level.getBlockState(belowCursor);
                    if (belowState.is(ModBlocks.CINDERBARK_POD.get())
                            && belowState.getValue(CinderbarkPodBlock.AGE) >= CinderbarkPodBlock.MAX_AGE) {
                        CinderbarkPodBlock.triggerPodDrop(level, belowCursor.immutable(), belowState, validTarget);
                    }
                }
            }

            if (visited.size() >= MAX_VISITED_BLOCKS) {
                continue;
            }

            // 26-connected traversal so gnarled leaning trunks and layered canopies stay connected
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
                        if (nextState.is(ModBlocks.CINDERBARK_LOG.get())) {
                            visited.add(next);
                            queue.addFirst(next);
                            if (visited.size() >= MAX_VISITED_BLOCKS) {
                                break;
                            }
                        } else if (nextState.is(ModBlocks.CINDERBARK_LEAVES.get())) {
                            visited.add(next);
                            queue.addLast(next);
                            if (visited.size() >= MAX_VISITED_BLOCKS) {
                                break;
                            }
                        }
                    }
                    if (visited.size() >= MAX_VISITED_BLOCKS) {
                        break;
                    }
                }
                if (visited.size() >= MAX_VISITED_BLOCKS) {
                    break;
                }
            }
        }
    }

    private static boolean isTreeBlock(BlockState state) {
        return state.is(ModBlocks.CINDERBARK_LOG.get())
                || state.is(ModBlocks.CINDERBARK_LEAVES.get());
    }
}
