package com.can.spitewood.blockentity;

import com.can.spitewood.block.TimberTrapBaseBlock;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.FallingTimberEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Server-side controller for {@link TimberTrapBaseBlock}.
 * <p>
 * Watches every 4 ticks for any alive non-Creative/Spectator {@link LivingEntity} within
 * {@link SpitewoodConfig#TIMBER_TRIGGER_RANGE} (default 4.2 blocks), or activates immediately when
 * a connected trunk log above is struck/broken. Locks {@code fallYaw} at creak start, plays a
 * 13-tick (0.65s) wood-creaking tell with directional sawdust so players can sidestep, then
 * removes 1..5 connected trunk logs above and spawns a {@link FallingTimberEntity}. ZERO owner immunity.
 */
public class TimberTrapBlockEntity extends BlockEntity {
    private static final int STATE_ARMED = 0;
    private static final int STATE_CREAKING = 1;
    private static final int STATE_FELL = 2;

    private static final int CREAK_TICKS = 13;
    private static final int MAX_TRUNK_LOGS = 5;
    private static final int MAX_CANOPY_LEAVES = 96;

    private int state = STATE_ARMED;
    private int creakTicks = 0;
    private int scanTicker;
    private float fallYaw = 0.0F;

    public TimberTrapBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.TIMBER_TRAP.get(), pos, state);
        if (state.hasProperty(TimberTrapBaseBlock.TRIGGERED) && state.getValue(TimberTrapBaseBlock.TRIGGERED)) {
            this.state = STATE_FELL;
        }
        this.scanTicker = Math.abs(pos.hashCode()) & 3;
    }

    /**
     * Triggers the timber trap to begin its 13-tick creaking tell toward {@code target}.
     * Locks {@code fallYaw} immediately so the victim can react and dodge sideways.
     */
    public boolean triggerFall(ServerLevel level, LivingEntity target) {
        if (level.getDifficulty() == Difficulty.PEACEFUL || this.state != STATE_ARMED || target == null || !isValidTarget(target)) {
            return false;
        }
        BlockState currentState = this.getBlockState();
        if (!currentState.is(ModBlocks.TIMBER_TRAP_BASE.get())
                || currentState.getValue(TimberTrapBaseBlock.TRIGGERED)) {
            this.state = STATE_FELL;
            return false;
        }

        if (!hasTrunkLogAbove(level, this.worldPosition)) {
            return false;
        }

        double dx = target.getX() - (this.worldPosition.getX() + 0.5);
        double dz = target.getZ() - (this.worldPosition.getZ() + 0.5);
        this.fallYaw = (dx * dx + dz * dz) > 1.0E-4
                ? (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG)
                : level.random.nextFloat() * 360.0F;

        this.state = STATE_CREAKING;
        this.creakTicks = 0;
        this.setChanged();

        level.playSound(null, this.worldPosition, SoundEvents.WOOD_BREAK,
                SoundSource.BLOCKS, 1.15F, 0.55F);
        level.playSound(null, this.worldPosition, SoundEvents.WOODEN_DOOR_OPEN,
                SoundSource.BLOCKS, 1.0F, 0.52F);
        spawnCreakSawdust(level, 10);
        return true;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, TimberTrapBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (blockState.getValue(TimberTrapBaseBlock.TRIGGERED)) {
            be.state = STATE_FELL;
            return;
        }

        if (be.state == STATE_FELL || serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }

        if (be.state == STATE_ARMED) {
            be.scanTicker++;
            if ((be.scanTicker & 3) != 0) {
                return;
            }

            if (!hasTrunkLogAbove(serverLevel, pos)) {
                return;
            }

            double range = SpitewoodConfig.TIMBER_TRIGGER_RANGE.get();
            double rangeSq = range * range;
            double cx = pos.getX() + 0.5;
            double cy = pos.getY() + 0.5;
            double cz = pos.getZ() + 0.5;

            AABB searchBox = new AABB(
                    cx - range, cy - 1.5, cz - range,
                    cx + range, cy + 3.0, cz + range
            );

            List<LivingEntity> candidates = serverLevel.getEntitiesOfClass(
                    LivingEntity.class,
                    searchBox,
                    e -> isValidTarget(e) && e.distanceToSqr(cx, cy, cz) <= rangeSq
            );

            LivingEntity nearest = null;
            double nearestDistSq = Double.MAX_VALUE;
            for (LivingEntity candidate : candidates) {
                double distSq = candidate.distanceToSqr(cx, cy, cz);
                if (distSq < nearestDistSq) {
                    nearestDistSq = distSq;
                    nearest = candidate;
                }
            }

            if (nearest != null) {
                be.triggerFall(serverLevel, nearest);
            }
            return;
        }

        if (be.state == STATE_CREAKING) {
            be.creakTicks++;

            // Escalating wood-creaking pitch sweep & directional sawdust tell
            if (be.creakTicks == 4 || be.creakTicks == 8 || be.creakTicks == 11) {
                float progress = be.creakTicks / (float) CREAK_TICKS;
                serverLevel.playSound(null, pos, SoundEvents.WOOD_BREAK,
                        SoundSource.BLOCKS, 1.05F, 0.50F + progress * 0.45F);
                serverLevel.playSound(null, pos, SoundEvents.WOOD_HIT,
                        SoundSource.BLOCKS, 0.85F, 0.60F + progress * 0.50F);
                be.spawnCreakSawdust(serverLevel, 7);
            }

            if (be.creakTicks >= CREAK_TICKS) {
                be.releaseFallingTrunk(serverLevel, pos, blockState);
            }
        }
    }

    private void releaseFallingTrunk(ServerLevel level, BlockPos pos, BlockState blockState) {
        float lockedYaw = this.fallYaw;
        List<BlockPos> trunkLogs = collectVerticalTrunkLogs(level, pos);
        int logCount = trunkLogs.size();
        List<BlockPos> canopyLeaves = collectCanopyLeaves(level, pos, trunkLogs);

        this.state = STATE_FELL;

        // Leave behind a normal full-height Spitewood log stump so chopping it yields a full log cleanly
        level.setBlock(pos, ModBlocks.SPITEWOOD_LOG.get().defaultBlockState(), Block.UPDATE_ALL);

        if (logCount <= 0) {
            return;
        }

        // Remove connected canopy leaves and vertical trunk logs cleanly (carried together by FallingTimberEntity)
        int[] packedLeaves = new int[canopyLeaves.size()];
        for (int i = 0; i < canopyLeaves.size(); i++) {
            BlockPos leafPos = canopyLeaves.get(i);
            packedLeaves[i] = FallingTimberEntity.packLeafOffset(
                    leafPos.getX() - pos.getX(),
                    leafPos.getY() - (pos.getY() + 1),
                    leafPos.getZ() - pos.getZ()
            );
            level.setBlock(leafPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        for (BlockPos logPos : trunkLogs) {
            level.setBlock(logPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }

        Vec3 pivot = new Vec3(pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5);
        FallingTimberEntity timber = new FallingTimberEntity(
                level, pivot, lockedYaw, logCount, pos, packedLeaves
        );
        level.addFreshEntity(timber);

        level.playSound(null, pos, SoundEvents.ZOMBIE_BREAK_WOODEN_DOOR,
                SoundSource.BLOCKS, 0.75F, 0.55F);
        level.playSound(null, pos, SoundEvents.WOOD_BREAK,
                SoundSource.BLOCKS, 1.10F, 0.65F);
        spawnCreakSawdust(level, 16);
    }

    private void spawnCreakSawdust(ServerLevel level, int count) {
        float yawRad = this.fallYaw * Mth.DEG_TO_RAD;
        double fx = -Mth.sin(yawRad);
        double fz = Mth.cos(yawRad);
        double px = this.worldPosition.getX() + 0.5 + fx * 0.55;
        double py = this.worldPosition.getY() + 1.0;
        double pz = this.worldPosition.getZ() + 0.5 + fz * 0.55;

        level.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LOG.get().defaultBlockState()),
                px, py, pz,
                count, 0.22, 0.25, 0.22, 0.08
        );
    }

    private static List<BlockPos> collectCanopyLeaves(
            ServerLevel level, BlockPos basePos, List<BlockPos> trunkLogs
    ) {
        if (trunkLogs.isEmpty()) {
            return List.of();
        }

        BlockPos topLog = trunkLogs.get(trunkLogs.size() - 1);
        Set<BlockPos> ownTrunk = new HashSet<>(trunkLogs);
        ownTrunk.add(basePos);

        List<BlockPos> foreignTrunks = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        int scanMinY = basePos.getY() + 1;
        int scanMaxY = topLog.getY() + 2;

        for (int y = scanMinY; y <= scanMaxY; y++) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    cursor.set(basePos.getX() + dx, y, basePos.getZ() + dz);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    BlockPos candidate = cursor.immutable();
                    if (!ownTrunk.contains(candidate) && isAnyTrunkLog(level.getBlockState(candidate))) {
                        foreignTrunks.add(candidate);
                    }
                }
            }
        }

        List<BlockPos> leaves = new ArrayList<>();
        int leafMinY = Math.max(basePos.getY() + 1, topLog.getY() - 2);
        for (int y = leafMinY; y <= scanMaxY && leaves.size() < MAX_CANOPY_LEAVES; y++) {
            for (int dx = -2; dx <= 2 && leaves.size() < MAX_CANOPY_LEAVES; dx++) {
                for (int dz = -2; dz <= 2 && leaves.size() < MAX_CANOPY_LEAVES; dz++) {
                    int leafX = basePos.getX() + dx;
                    int leafZ = basePos.getZ() + dz;
                    cursor.set(leafX, y, leafZ);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (!state.is(ModBlocks.SPITEWOOD_LEAVES.get()) || state.getValue(LeavesBlock.PERSISTENT)) {
                        continue;
                    }

                    int ownDistSq = dx * dx + dz * dz;
                    boolean belongsToForeignTree = false;
                    for (BlockPos ft : foreignTrunks) {
                        if (Math.abs(ft.getY() - y) <= 3) {
                            int fdx = leafX - ft.getX();
                            int fdz = leafZ - ft.getZ();
                            if (fdx * fdx + fdz * fdz < ownDistSq) {
                                belongsToForeignTree = true;
                                break;
                            }
                        }
                    }
                    if (!belongsToForeignTree) {
                        leaves.add(cursor.immutable());
                    }
                }
            }
        }
        return leaves;
    }

    private static boolean isAnyTrunkLog(BlockState state) {
        return state.is(ModBlocks.SPITEWOOD_LOG.get())
                || state.is(ModBlocks.STRIPPED_SPITEWOOD_LOG.get())
                || state.is(ModBlocks.AMBUSH_TREE_CORE.get())
                || state.is(ModBlocks.TIMBER_TRAP_BASE.get());
    }

    private static boolean hasTrunkLogAbove(ServerLevel level, BlockPos basePos) {
        BlockPos above = basePos.above();
        if (!level.isLoaded(above)) {
            return false;
        }
        BlockState aboveState = level.getBlockState(above);
        return aboveState.is(ModBlocks.SPITEWOOD_LOG.get())
                || aboveState.is(ModBlocks.STRIPPED_SPITEWOOD_LOG.get());
    }

    private static List<BlockPos> collectVerticalTrunkLogs(ServerLevel level, BlockPos basePos) {
        List<BlockPos> logs = new ArrayList<>(MAX_TRUNK_LOGS);
        for (int dy = 1; dy <= MAX_TRUNK_LOGS; dy++) {
            BlockPos candidatePos = basePos.above(dy);
            if (!level.isLoaded(candidatePos)) {
                break;
            }
            BlockState candidateState = level.getBlockState(candidatePos);
            if (candidateState.is(ModBlocks.SPITEWOOD_LOG.get())
                    || candidateState.is(ModBlocks.STRIPPED_SPITEWOOD_LOG.get())) {
                logs.add(candidatePos);
            } else {
                break;
            }
        }
        return logs;
    }

    private static boolean isValidTarget(LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player && player.isCreative()) {
            return false;
        }
        return true;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("State", this.state);
        tag.putInt("CreakTicks", this.creakTicks);
        tag.putFloat("FallYaw", this.fallYaw);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.state = tag.getInt("State");
        this.creakTicks = tag.getInt("CreakTicks");
        this.fallYaw = tag.getFloat("FallYaw");
    }
}
