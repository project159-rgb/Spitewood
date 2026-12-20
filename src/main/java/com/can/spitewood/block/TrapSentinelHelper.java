package com.can.spitewood.block;

import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModMobEffects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shared server-safe helper for Spitewood Sentinel trap alignment, Bait/Unsteady combat scaling,
 * and persistent temporary Sentinel expiry tracking.
 */
public final class TrapSentinelHelper {
    public static final EnumProperty<TrapAlignment> ALIGNMENT =
            EnumProperty.create("alignment", TrapAlignment.class);

    private static final String SAVED_DATA_NAME = "spitewood_sentinel_traps";
    private static final int MAX_VINE_PROPAGATION = 64;
    private static final long REFRESH_FEEDBACK_MIN_GAIN = 20L;
    private static final long UNLOADED_PRUNE_GRACE_TICKS = 24000L;

    private static final SavedData.Factory<TrapSentinelSavedData> SAVED_DATA_FACTORY =
            new SavedData.Factory<>(TrapSentinelSavedData::new, TrapSentinelSavedData::load);

    private static final Map<ResourceKey<Level>, Long> LAST_CHIME_TICK = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Long> LAST_FADE_TICK = new ConcurrentHashMap<>();
    private static final Map<ResourceKey<Level>, Set<Long>> PENDING_CHUNK_SWEEPS = new ConcurrentHashMap<>();

    private TrapSentinelHelper() {
    }

    private static TrapSentinelSavedData getSavedData(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(SAVED_DATA_FACTORY, SAVED_DATA_NAME);
    }

    public static boolean isSentinelAligned(BlockState state) {
        return state != null
                && state.hasProperty(ALIGNMENT)
                && state.getValue(ALIGNMENT).isSentinel();
    }

    public static TrapAlignment getAlignment(BlockState state) {
        return (state != null && state.hasProperty(ALIGNMENT))
                ? state.getValue(ALIGNMENT)
                : TrapAlignment.WILD;
    }

    public static int getTintColor(BlockState state) {
        return getAlignment(state).getTintColor();
    }

    public static boolean isPermanentItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return false;
        }
        BlockItemStateProperties props = stack.get(DataComponents.BLOCK_STATE);
        if (props == null || props.isEmpty()) {
            return false;
        }
        TrapAlignment alignment = props.get(ALIGNMENT);
        return alignment == TrapAlignment.PERMANENT
                || TrapAlignment.PERMANENT.getSerializedName().equals(props.properties().get(ALIGNMENT.getName()));
    }

    public static boolean isTrapTargetAllowed(BlockState state, LivingEntity entity) {
        return !isSentinelAligned(state) || entity instanceof Enemy;
    }

    public static boolean isBaitTarget(LivingEntity entity) {
        return entity != null && entity.hasEffect(ModMobEffects.BAIT);
    }

    public static double getKnockbackMultiplier(LivingEntity victim) {
        double resist = Math.max(0.0, 1.0 - victim.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        MobEffectInstance unsteady = victim.getEffect(ModMobEffects.UNSTEADY);
        double mult = unsteady != null ? 1.0 + 0.5 * (unsteady.getAmplifier() + 1) : 1.0;
        return resist * mult;
    }

    public static boolean isBoss(LivingEntity entity) {
        return entity != null && (
                entity.getType().is(Tags.EntityTypes.BOSSES)
                        || entity instanceof Warden
                        || entity instanceof ElderGuardian
        );
    }

    /**
     * Temporarily aligns a trap block (or entire connected {@link HangingGrappleVineBlock} column)
     * to {@link TrapAlignment#TEMP}. Never downgrades {@link TrapAlignment#PERMANENT}.
     *
     * @return {@code true} if at least one block was set or had its temporary duration refreshed
     */
    public static boolean applyTemporarySentinel(ServerLevel level, BlockPos pos, int durationTicks) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState initialState = level.getBlockState(pos);
        if (!initialState.hasProperty(ALIGNMENT)) {
            return false;
        }
        if (initialState.getValue(ALIGNMENT) == TrapAlignment.PERMANENT) {
            return false;
        }

        List<BlockPos> targets = collectAlignedTargets(level, pos, initialState);
        TrapSentinelSavedData data = getSavedData(level);
        long gameTime = level.getGameTime();
        long expiryTick = gameTime + Math.max(20, durationTicks);

        boolean affected = false;
        boolean playFeedback = false;

        for (BlockPos targetPos : targets) {
            BlockState targetState = level.getBlockState(targetPos);
            if (!targetState.hasProperty(ALIGNMENT)) {
                continue;
            }
            TrapAlignment current = targetState.getValue(ALIGNMENT);
            if (current == TrapAlignment.PERMANENT) {
                continue;
            }

            if (current != TrapAlignment.TEMP) {
                level.setBlock(targetPos, targetState.setValue(ALIGNMENT, TrapAlignment.TEMP), Block.UPDATE_ALL);
                playFeedback = true;
            }

            BlockPos key = targetPos.immutable();
            Long previous = data.get(key);
            long updated = previous != null ? Math.max(previous, expiryTick) : expiryTick;
            if (previous == null || updated != previous) {
                data.put(key, updated);
            }
            if (previous == null || (updated - previous) >= REFRESH_FEEDBACK_MIN_GAIN) {
                playFeedback = true;
            }
            affected = true;
        }

        if (affected && playFeedback) {
            long lastChime = LAST_CHIME_TICK.getOrDefault(level.dimension(), Long.MIN_VALUE);
            if (gameTime != lastChime) {
                LAST_CHIME_TICK.put(level.dimension(), gameTime);
                level.playSound(
                        null,
                        pos,
                        SoundEvents.AMETHYST_BLOCK_CHIME,
                        SoundSource.BLOCKS,
                        0.55F,
                        1.2F
                );
            }
            level.sendParticles(
                    ParticleTypes.GLOW,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    6, 0.3, 0.3, 0.3, 0.02
            );
        }

        return affected;
    }

    /**
     * Permanently locks a {@link TrapAlignment#TEMP} trap block (or entire connected
     * {@link HangingGrappleVineBlock} column) to {@link TrapAlignment#PERMANENT} via Bone Meal.
     */
    public static boolean tryLockPermanentWithBonemeal(ServerLevel level, BlockPos pos, BlockState state) {
        if (state == null || !state.hasProperty(ALIGNMENT) || state.getValue(ALIGNMENT) != TrapAlignment.TEMP) {
            return false;
        }

        List<BlockPos> targets = collectAlignedTargets(level, pos, state);
        TrapSentinelSavedData data = getSavedData(level);

        boolean lockedAny = false;
        for (BlockPos targetPos : targets) {
            BlockState targetState = level.getBlockState(targetPos);
            if (!targetState.hasProperty(ALIGNMENT)) {
                continue;
            }
            if (targetState.getValue(ALIGNMENT) != TrapAlignment.PERMANENT) {
                level.setBlock(targetPos, targetState.setValue(ALIGNMENT, TrapAlignment.PERMANENT), Block.UPDATE_ALL);
                lockedAny = true;
            }
            data.remove(targetPos);
        }

        if (!lockedAny) {
            return false;
        }

        level.playSound(
                null,
                pos,
                SoundEvents.BONE_MEAL_USE,
                SoundSource.BLOCKS,
                1.0F,
                1.0F
        );
        level.playSound(
                null,
                pos,
                SoundEvents.AMETHYST_BLOCK_RESONATE,
                SoundSource.BLOCKS,
                0.85F,
                1.1F
        );
        level.sendParticles(
                ParticleTypes.HAPPY_VILLAGER,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                10, 0.35, 0.35, 0.35, 0.02
        );
        level.sendParticles(
                ParticleTypes.GLOW,
                pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                8, 0.3, 0.3, 0.3, 0.03
        );
        return true;
    }

    /**
     * Schedules an immediate post-load expiry sweep for a newly loaded chunk if it contains any
     * tracked temporary Sentinel entries. Deferred to {@link #tickServerLevel} to avoid reentrant
     * chunk-loading deadlocks inside {@code ChunkEvent.Load}.
     */
    public static void onChunkLoad(ServerLevel level, ChunkPos chunkPos) {
        TrapSentinelSavedData data = getSavedData(level);
        long chunkKey = chunkPos.toLong();
        if (data.hasEntriesInChunk(chunkKey)) {
            PENDING_CHUNK_SWEEPS
                    .computeIfAbsent(level.dimension(), k -> ConcurrentHashMap.newKeySet())
                    .add(chunkKey);
        }
    }

    /**
     * Ticks active temporary Sentinel traps for a dimension: sweeps newly loaded chunks for expired
     * entries, reverts expired loaded blocks back to {@link TrapAlignment#WILD}, prunes long-expired
     * unloaded entries to prevent leaks, and emits subtle periodic glow particles.
     */
    public static void tickServerLevel(ServerLevel level) {
        TrapSentinelSavedData data = getSavedData(level);
        long gameTime = level.getGameTime();

        Set<Long> pendingChunks = PENDING_CHUNK_SWEEPS.get(level.dimension());
        if (pendingChunks != null && !pendingChunks.isEmpty()) {
            Iterator<Long> chunkIt = pendingChunks.iterator();
            while (chunkIt.hasNext()) {
                long chunkKey = chunkIt.next();
                chunkIt.remove();
                sweepChunkEntries(level, data, chunkKey, gameTime);
            }
        }

        if (data.isEmpty() || (gameTime & 3L) != 0L) {
            return;
        }
        boolean emitGlow = (gameTime % 20L) == 0L;

        for (Map.Entry<BlockPos, Long> entry : data.entries()) {
            BlockPos pos = entry.getKey();
            long expiry = entry.getValue();
            if (!level.isLoaded(pos)) {
                if (gameTime - expiry >= UNLOADED_PRUNE_GRACE_TICKS) {
                    data.remove(pos);
                }
                continue;
            }

            BlockState state = level.getBlockState(pos);
            if (!state.hasProperty(ALIGNMENT) || state.getValue(ALIGNMENT) != TrapAlignment.TEMP) {
                data.remove(pos);
                continue;
            }

            if (gameTime >= expiry) {
                revertExpiredTrap(level, pos, state, gameTime);
                data.remove(pos);
                continue;
            }

            if (emitGlow && shouldEmitGlowParticle(state)) {
                level.sendParticles(
                        ParticleTypes.GLOW,
                        pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        1, 0.25, 0.25, 0.25, 0.01
                );
            }
        }
    }

    public static void clearLevel(ServerLevel level) {
        ResourceKey<Level> dim = level.dimension();
        LAST_CHIME_TICK.remove(dim);
        LAST_FADE_TICK.remove(dim);
        PENDING_CHUNK_SWEEPS.remove(dim);
    }

    private static void sweepChunkEntries(ServerLevel level, TrapSentinelSavedData data, long chunkKey, long gameTime) {
        Set<BlockPos> bucket = data.getEntriesInChunk(chunkKey);
        if (bucket == null || bucket.isEmpty()) {
            return;
        }
        for (BlockPos pos : bucket) {
            if (!level.isLoaded(pos)) {
                continue;
            }
            Long expiry = data.get(pos);
            if (expiry == null) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (!state.hasProperty(ALIGNMENT) || state.getValue(ALIGNMENT) != TrapAlignment.TEMP) {
                data.remove(pos);
                continue;
            }
            if (gameTime >= expiry) {
                revertExpiredTrap(level, pos, state, gameTime);
                data.remove(pos);
            }
        }
    }

    private static void revertExpiredTrap(ServerLevel level, BlockPos pos, BlockState state, long gameTime) {
        level.setBlock(pos, state.setValue(ALIGNMENT, TrapAlignment.WILD), Block.UPDATE_ALL);
        if (shouldEmitGlowParticle(state)) {
            long lastFade = LAST_FADE_TICK.getOrDefault(level.dimension(), Long.MIN_VALUE);
            if (gameTime != lastFade) {
                LAST_FADE_TICK.put(level.dimension(), gameTime);
                level.playSound(
                        null,
                        pos,
                        SoundEvents.AMETHYST_BLOCK_BREAK,
                        SoundSource.BLOCKS,
                        0.45F,
                        0.85F
                );
            }
            level.sendParticles(
                    ParticleTypes.SMOKE,
                    pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    5, 0.25, 0.25, 0.25, 0.02
            );
        }
    }

    private static boolean shouldEmitGlowParticle(BlockState state) {
        if (state.is(ModBlocks.HANGING_GRAPPLE_VINE.get())) {
            return state.getValue(HangingGrappleVineBlock.TIP);
        }
        return true;
    }

    private static List<BlockPos> collectAlignedTargets(ServerLevel level, BlockPos origin, BlockState originState) {
        if (!originState.is(ModBlocks.HANGING_GRAPPLE_VINE.get())) {
            return List.of(origin.immutable());
        }

        List<BlockPos> targets = new ArrayList<>();
        targets.add(origin.immutable());

        BlockPos.MutableBlockPos cursor = origin.mutable();
        for (int step = 1; step <= MAX_VINE_PROPAGATION; step++) {
            cursor.set(origin.getX(), origin.getY() + step, origin.getZ());
            if (!level.isLoaded(cursor) || !level.getBlockState(cursor).is(ModBlocks.HANGING_GRAPPLE_VINE.get())) {
                break;
            }
            targets.add(cursor.immutable());
        }
        for (int step = 1; step <= MAX_VINE_PROPAGATION; step++) {
            cursor.set(origin.getX(), origin.getY() - step, origin.getZ());
            if (!level.isLoaded(cursor) || !level.getBlockState(cursor).is(ModBlocks.HANGING_GRAPPLE_VINE.get())) {
                break;
            }
            targets.add(cursor.immutable());
        }
        return targets;
    }

    private static final class TrapSentinelSavedData extends SavedData {
        private static final String TAG_ENTRIES = "Entries";
        private static final String TAG_POS = "Pos";
        private static final String TAG_EXPIRY = "Expiry";

        private final Map<BlockPos, Long> expiries = new ConcurrentHashMap<>();
        private final Map<Long, Set<BlockPos>> byChunk = new ConcurrentHashMap<>();

        private TrapSentinelSavedData() {
        }

        @Nullable
        Long get(BlockPos pos) {
            return this.expiries.get(pos);
        }

        void put(BlockPos pos, long expiry) {
            BlockPos key = pos.immutable();
            this.expiries.put(key, expiry);
            this.byChunk.computeIfAbsent(ChunkPos.asLong(key), k -> ConcurrentHashMap.newKeySet()).add(key);
            this.setDirty();
        }

        boolean remove(BlockPos pos) {
            if (this.expiries.remove(pos) != null) {
                long chunkKey = ChunkPos.asLong(pos);
                Set<BlockPos> bucket = this.byChunk.get(chunkKey);
                if (bucket != null) {
                    bucket.remove(pos);
                    if (bucket.isEmpty()) {
                        this.byChunk.remove(chunkKey, bucket);
                    }
                }
                this.setDirty();
                return true;
            }
            return false;
        }

        boolean isEmpty() {
            return this.expiries.isEmpty();
        }

        boolean hasEntriesInChunk(long chunkKey) {
            Set<BlockPos> bucket = this.byChunk.get(chunkKey);
            return bucket != null && !bucket.isEmpty();
        }

        @Nullable
        Set<BlockPos> getEntriesInChunk(long chunkKey) {
            return this.byChunk.get(chunkKey);
        }

        Set<Map.Entry<BlockPos, Long>> entries() {
            return this.expiries.entrySet();
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (Map.Entry<BlockPos, Long> entry : this.expiries.entrySet()) {
                CompoundTag item = new CompoundTag();
                item.putLong(TAG_POS, entry.getKey().asLong());
                item.putLong(TAG_EXPIRY, entry.getValue());
                list.add(item);
            }
            tag.put(TAG_ENTRIES, list);
            return tag;
        }

        private static TrapSentinelSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
            TrapSentinelSavedData data = new TrapSentinelSavedData();
            ListTag list = tag.getList(TAG_ENTRIES, Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag item = list.getCompound(i);
                if (item.contains(TAG_POS, Tag.TAG_LONG) && item.contains(TAG_EXPIRY, Tag.TAG_LONG)) {
                    BlockPos pos = BlockPos.of(item.getLong(TAG_POS)).immutable();
                    long expiry = item.getLong(TAG_EXPIRY);
                    data.expiries.put(pos, expiry);
                    data.byChunk.computeIfAbsent(ChunkPos.asLong(pos), k -> ConcurrentHashMap.newKeySet()).add(pos);
                }
            }
            return data;
        }
    }
}
