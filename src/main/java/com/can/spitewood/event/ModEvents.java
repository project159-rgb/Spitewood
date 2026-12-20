package com.can.spitewood.event;

import com.can.spitewood.block.CinderbarkLogBlock;
import com.can.spitewood.block.HangingGrappleVineBlock;
import com.can.spitewood.block.SnareVineBlock;
import com.can.spitewood.block.SpitewoodLogBlock;
import com.can.spitewood.block.TrapAlignment;
import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.blockentity.AmbushTreeRegistry;
import com.can.spitewood.blockentity.CinderbarkPodRegistry;
import com.can.spitewood.blockentity.SpiteAppleRegistry;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModItems;
import com.can.spitewood.registry.ModMobEffects;
import com.can.spitewood.registry.ModPotions;
import com.can.spitewood.registry.ModWorldGen;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.GameEventTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.MemoryStatus;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownPotion;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionBrewing;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.BasicItemListing;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.damagesource.DamageContainer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.VanillaGameEvent;
import net.neoforged.neoforge.event.brewing.RegisterBrewingRecipesEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingKnockBackEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.event.village.WandererTradesEvent;

import javax.annotation.Nullable;
import java.util.List;

/**
 * Server-side event handlers registered on {@code NeoForge.EVENT_BUS} by {@link com.can.spitewood.SpitewoodMod}.
 * <p>
 * Note: Intentionally NOT annotated with {@code @EventBusSubscriber} because {@code SpitewoodMod}
 * registers {@code ModEvents.class} directly on {@code NeoForge.EVENT_BUS}.
 */
public final class ModEvents {
    private static final String TAG_SENTINEL_CLOUD_DURATION = "spitewood_sentinel_cloud_dur";

    private ModEvents() {
    }

    /**
     * Triggers connected Ambush Tree cores (within ±6 Y, ±2 XZ connected trunk), connected
     * Timber Trap bases, and nearby ripe canopy Spite Apple Clusters when a non-Creative/Spectator
     * player starts hitting/mining Spitewood tree blocks, or shakes connected Cinderbark Pods when
     * striking Cinderbark logs/leaves (without pre-resetting a Cinderbark Pod being mined directly).
     */
    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (event.getAction() != PlayerInteractEvent.LeftClickBlock.Action.START) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }

        Player player = event.getEntity();
        if (player.isSpectator()) {
            return;
        }

        BlockPos pos = event.getPos();
        BlockState state = serverLevel.getBlockState(pos);

        if (player.isCreative()) {
            return;
        }

        if (state.is(ModBlocks.SPITEWOOD_LOG.get()) || state.is(ModBlocks.AMBUSH_TREE_CORE.get())) {
            SpitewoodLogBlock.alertConnectedAmbushCores(serverLevel, pos, player);
        }
        if (isTimberOrAppleTriggerBlock(state)) {
            SpitewoodLogBlock.triggerConnectedTimberAndApples(serverLevel, pos, player);
        }
        if (isCinderbarkTriggerBlock(state)) {
            CinderbarkLogBlock.triggerConnectedPods(serverLevel, pos, player);
        }
    }

    /**
     * Handles:
     * <ul>
     *   <li>Breaking a Spitewood Log or Ambush Tree Core -> wakes any connected non-disarmed cores.</li>
     *   <li>Breaking a Spitewood Log, Leaves, Timber Trap Base, or Spite Apple Cluster -> triggers
     *       connected Timber Traps and drops nearby ripe canopy Spite Apples.</li>
     *   <li>Breaking Cinderbark Logs/Leaves (or a Cinderbark Pod without Silk Touch outside Peaceful)
     *       -> shakes connected ripe Cinderbark Pods loose.</li>
     *   <li>Breaking a Snare Vine / Hanging Grapple Vine -> immediately releases trapped victims.</li>
     * </ul>
     */
    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }

        BlockState state = event.getState();
        BlockPos pos = event.getPos();
        Player player = event.getPlayer();

        if (player != null && !player.isCreative() && !player.isSpectator()) {
            if (state.is(ModBlocks.SPITEWOOD_LOG.get()) || state.is(ModBlocks.AMBUSH_TREE_CORE.get())) {
                SpitewoodLogBlock.alertConnectedAmbushCores(serverLevel, pos, player);
            }
            if (isTimberOrAppleTriggerBlock(state)) {
                SpitewoodLogBlock.triggerConnectedTimberAndApples(serverLevel, pos, player);
            }
            if (isCinderbarkTriggerBlock(state)
                    || (state.is(ModBlocks.CINDERBARK_POD.get())
                            && serverLevel.getDifficulty() != Difficulty.PEACEFUL
                            && !hasSilkTouch(player.getMainHandItem(), serverLevel))) {
                CinderbarkLogBlock.triggerConnectedPods(serverLevel, pos, player);
            }
        }

        if (state.is(ModBlocks.SNARE_VINE.get())) {
            SnareVineBlock.releaseEntitiesAt(serverLevel, pos, player);
        }
        if (state.is(ModBlocks.HANGING_GRAPPLE_VINE.get())) {
            HangingGrappleVineBlock.releaseEntitiesAt(serverLevel, pos, player);
        }
    }

    /**
     * Maintains Snare Vine / Hanging Grapple Vine hold physics, Lingering Sentinel cloud trap alignment,
     * Bait mob aggro pulsing, and Sentinel mob retargeting.
     */
    @SubscribeEvent
    public static void onEntityTickPost(EntityTickEvent.Post event) {
        if (!(event.getEntity().level() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (event.getEntity() instanceof AreaEffectCloud cloud) {
            if (!cloud.isWaiting() && cloud.tickCount % 5 == 0) {
                tickSentinelCloud(serverLevel, cloud);
            }
            return;
        }
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return;
        }
        if (SnareVineBlock.needsSnareTick(living)) {
            SnareVineBlock.tickSnaredEntity(living);
        }
        if (HangingGrappleVineBlock.needsGrappleTick(living)) {
            HangingGrappleVineBlock.tickGrappledEntity(living);
        }
        if (!living.isAlive()) {
            return;
        }
        if (living.tickCount % 10 == 0 && living.hasEffect(ModMobEffects.BAIT)) {
            tickBaitAggro(serverLevel, living);
        }
        if (living.tickCount % 8 == 0
                && living instanceof Mob mob
                && mob.hasEffect(ModMobEffects.SENTINEL)
                && !TrapSentinelHelper.isBoss(mob)) {
            tickSentinelMobTarget(serverLevel, mob);
        }
    }

    /**
     * Alerts nearby Ambush Trees, Cinderbark Pods, and Spite Apple Clusters when a living entity
     * creates a loud vibration/sound. Sneaking suppresses movement vibrations (and shears while sneaking).
     */
    @SubscribeEvent
    public static void onVanillaGameEvent(VanillaGameEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)
                || serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            return;
        }
        Holder<GameEvent> gameEvent = event.getVanillaEvent();
        if (!gameEvent.is(GameEventTags.VIBRATIONS)) {
            return;
        }

        Entity cause = event.getCause();
        if (!(cause instanceof LivingEntity living) || !living.isAlive() || living.isRemoved() || living.isSpectator()) {
            return;
        }
        if (living instanceof Player player && player.isCreative()) {
            return;
        }
        if (living.isSteppingCarefully()
                && (gameEvent.is(GameEventTags.IGNORE_VIBRATIONS_SNEAKING) || gameEvent.is(GameEvent.SHEAR))) {
            return;
        }

        AmbushTreeRegistry.alertNearbyBySound(
                serverLevel,
                event.getEventPosition(),
                SpitewoodConfig.AMBUSH_SOUND_RANGE.get(),
                living
        );
        CinderbarkPodRegistry.alertNearbyBySound(
                serverLevel,
                event.getEventPosition(),
                SpitewoodConfig.CINDERBARK_POD_SOUND_RANGE.get(),
                living
        );
        SpiteAppleRegistry.alertNearbyBySound(
                serverLevel,
                event.getEventPosition(),
                5.0,
                living
        );
    }

    /**
     * When Bone Meal is applied to a valid Grass Block inside Spitewood or Ancient Spitewood,
     * lets vanilla grass bonemeal run normally while giving a configurable chance to sprout 1
     * nearby natural biome trap on an open dirt/grass tile with no adjacent existing trap.
     */
    @SubscribeEvent
    public static void onBonemeal(BonemealEvent event) {
        if (!(event.getLevel() instanceof ServerLevel serverLevel)) {
            return;
        }
        if (!event.getState().is(Blocks.GRASS_BLOCK) || !event.isValidBonemealTarget()) {
            return;
        }

        BlockPos pos = event.getPos();
        Holder<Biome> biome = serverLevel.getBiome(pos);
        boolean isAncient = biome.is(ModWorldGen.ANCIENT_SPITEWOOD_BIOME);
        boolean isSpitewood = biome.is(ModWorldGen.SPITEWOOD_BIOME);
        if (!isSpitewood && !isAncient) {
            return;
        }

        RandomSource random = serverLevel.getRandom();
        if (random.nextDouble() >= SpitewoodConfig.BIOME_BONEMEAL_TRAP_CHANCE.get()) {
            return;
        }

        Block trapBlock = pickNaturalBiomeTrap(random, isAncient);
        BlockState trapState = trapBlock.defaultBlockState();
        BlockPos aboveClicked = pos.above();

        for (int attempt = 0; attempt < 6; attempt++) {
            int dx = random.nextInt(7) - 3;
            int dz = random.nextInt(7) - 3;
            int dy = random.nextInt(3) - 1;
            BlockPos candidate = aboveClicked.offset(dx, dy, dz);

            // Leave the block directly above the bonemealed Grass Block open so vanilla
            // GrassBlock#isValidBonemealTarget still succeeds and consumes the Bone Meal.
            if (candidate.equals(aboveClicked) || !serverLevel.isLoaded(candidate)) {
                continue;
            }
            if (!serverLevel.getBlockState(candidate).isAir()) {
                continue;
            }

            BlockState belowState = serverLevel.getBlockState(candidate.below());
            if (!belowState.is(BlockTags.DIRT) && !belowState.is(Blocks.GRASS_BLOCK)) {
                continue;
            }
            if (hasExistingTrapNearby(serverLevel, candidate)) {
                continue;
            }
            if (!trapState.canSurvive(serverLevel, candidate)) {
                continue;
            }

            serverLevel.setBlock(candidate, trapState, Block.UPDATE_ALL);
            serverLevel.sendParticles(
                    ParticleTypes.HAPPY_VILLAGER,
                    candidate.getX() + 0.5, candidate.getY() + 0.35, candidate.getZ() + 0.5,
                    6, 0.3, 0.2, 0.3, 0.02
            );
            serverLevel.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, trapState),
                    candidate.getX() + 0.5, candidate.getY() + 0.25, candidate.getZ() + 0.5,
                    5, 0.25, 0.15, 0.25, 0.03
            );
            break;
        }
    }

    /**
     * Registers Spitewood/Cinderbark saplings and rare biome flora for the Wandering Trader.
     */
    @SubscribeEvent
    public static void onWandererTrades(WandererTradesEvent event) {
        event.getGenericTrades().add(new BasicItemListing(
                5, new ItemStack(ModItems.SPITEWOOD_SAPLING.get()), 8, 1, 0.05F
        ));
        event.getGenericTrades().add(new BasicItemListing(
                5, new ItemStack(ModItems.CINDERBARK_SAPLING.get()), 8, 1, 0.05F
        ));

        event.getRareTrades().add(new BasicItemListing(
                7, new ItemStack(ModItems.AMBUSH_SAPLING.get()), 4, 2, 0.05F
        ));
        event.getRareTrades().add(new BasicItemListing(
                7, new ItemStack(ModItems.SPITE_APPLE_SAPLING.get()), 4, 2, 0.05F
        ));
        event.getRareTrades().add(new BasicItemListing(
                7, new ItemStack(ModItems.TIMBER_TRAP_SAPLING.get()), 4, 2, 0.05F
        ));
        event.getRareTrades().add(new BasicItemListing(
                6, new ItemStack(ModItems.GLOOM_PUFFSHROOM.get()), 4, 2, 0.05F
        ));
    }

    /**
     * Registers vanilla Brewing Stand recipes for all five Spitewood potion lines:
     * <ul>
     *   <li>Awkward + Carapace Shard -> Steadfast (+ Redstone / Glowstone); corrupted with Fermented Spider Eye -> Unsteady (+ Redstone / Glowstone)</li>
     *   <li>Awkward + Slap Bush -> Thornskin (+ Redstone / Glowstone)</li>
     *   <li>Awkward + Bait Berry -> Bait (+ Redstone)</li>
     *   <li>Awkward + Vortex Bloom -> Sentinel (+ Redstone)</li>
     * </ul>
     */
    @SubscribeEvent
    public static void onRegisterBrewingRecipes(RegisterBrewingRecipesEvent event) {
        PotionBrewing.Builder builder = event.getBuilder();

        builder.addMix(Potions.AWKWARD, ModItems.CARAPACE_SHARD.get(), ModPotions.STEADFAST);
        builder.addMix(ModPotions.STEADFAST, Items.REDSTONE, ModPotions.LONG_STEADFAST);
        builder.addMix(ModPotions.STEADFAST, Items.GLOWSTONE_DUST, ModPotions.STRONG_STEADFAST);

        builder.addMix(ModPotions.STEADFAST, Items.FERMENTED_SPIDER_EYE, ModPotions.UNSTEADY);
        builder.addMix(ModPotions.LONG_STEADFAST, Items.FERMENTED_SPIDER_EYE, ModPotions.LONG_UNSTEADY);
        builder.addMix(ModPotions.STRONG_STEADFAST, Items.FERMENTED_SPIDER_EYE, ModPotions.STRONG_UNSTEADY);
        builder.addMix(ModPotions.UNSTEADY, Items.REDSTONE, ModPotions.LONG_UNSTEADY);
        builder.addMix(ModPotions.UNSTEADY, Items.GLOWSTONE_DUST, ModPotions.STRONG_UNSTEADY);

        builder.addMix(Potions.AWKWARD, ModItems.SLAP_BUSH.get(), ModPotions.THORNSKIN);
        builder.addMix(ModPotions.THORNSKIN, Items.REDSTONE, ModPotions.LONG_THORNSKIN);
        builder.addMix(ModPotions.THORNSKIN, Items.GLOWSTONE_DUST, ModPotions.STRONG_THORNSKIN);

        builder.addMix(Potions.AWKWARD, ModItems.BAIT_BERRY.get(), ModPotions.BAIT);
        builder.addMix(ModPotions.BAIT, Items.REDSTONE, ModPotions.LONG_BAIT);

        builder.addMix(Potions.AWKWARD, ModItems.VORTEX_BLOOM.get(), ModPotions.SENTINEL);
        builder.addMix(ModPotions.SENTINEL, Items.REDSTONE, ModPotions.LONG_SENTINEL);
    }

    /**
     * Amplifies incoming knockback strength when the entity is afflicted with {@link ModMobEffects#UNSTEADY}.
     */
    @SubscribeEvent
    public static void onLivingKnockBack(LivingKnockBackEvent event) {
        MobEffectInstance unsteady = event.getEntity().getEffect(ModMobEffects.UNSTEADY);
        if (unsteady != null) {
            double mult = 1.0 + 0.5 * (unsteady.getAmplifier() + 1);
            event.setStrength((float) (event.getStrength() * mult));
        }
    }

    /**
     * Prevents entities with {@link ModMobEffects#SENTINEL} from dealing non-thorns damage to
     * non-{@link Enemy} targets, and grants +2.0 bonus damage against {@link Enemy} targets
     * ONLY when incoming damage is strictly positive (preventing 0-damage Snowball/Egg exploits).
     */
    @SubscribeEvent
    public static void onLivingIncomingDamage(LivingIncomingDamageEvent event) {
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.THORNS)) {
            return;
        }
        if (source.getEntity() instanceof LivingEntity attacker && attacker.hasEffect(ModMobEffects.SENTINEL)) {
            LivingEntity victim = event.getEntity();
            if (victim != attacker) {
                if (!(victim instanceof Enemy)) {
                    event.setCanceled(true);
                } else if (event.getAmount() > 0.0F) {
                    event.setAmount(event.getAmount() + 2.0F);
                }
            }
        }
    }

    /**
     * Prevents non-boss mobs affected by {@link ModMobEffects#SENTINEL} from targeting non-{@link Enemy} entities,
     * including Brain-based mobs ({@code Piglin}, {@code Hoglin}, {@code Breeze}, etc.).
     */
    @SubscribeEvent
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Mob mob
                && mob.hasEffect(ModMobEffects.SENTINEL)
                && !TrapSentinelHelper.isBoss(mob)) {
            LivingEntity newTarget = event.getNewAboutToBeSetTarget();
            if (newTarget != null && !(newTarget instanceof Enemy)) {
                event.setNewAboutToBeSetTarget(null);
                syncBrainAttackTarget(mob, null);
            }
        }
    }

    /**
     * Applies temporary Sentinel alignment to nearby traps when a Splash or Lingering Sentinel potion impacts.
     */
    @SubscribeEvent
    public static void onProjectileImpact(ProjectileImpactEvent event) {
        if (!(event.getProjectile() instanceof ThrownPotion potion)) {
            return;
        }
        if (!(potion.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        PotionContents contents = potion.getItem().get(DataComponents.POTION_CONTENTS);
        int sentinelDuration = getSentinelDuration(contents);
        if (sentinelDuration <= 0) {
            return;
        }

        int duration = Math.max(400, sentinelDuration);
        BlockPos center = BlockPos.containing(event.getRayTraceResult().getLocation());
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = -4; dy <= 4; dy++) {
            for (int dx = -4; dx <= 4; dx++) {
                for (int dz = -4; dz <= 4; dz++) {
                    if (dx * dx + dy * dy + dz * dz > 16) {
                        continue;
                    }
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!serverLevel.isLoaded(cursor)) {
                        continue;
                    }
                    BlockState state = serverLevel.getBlockState(cursor);
                    if (state.hasProperty(TrapSentinelHelper.ALIGNMENT)) {
                        TrapSentinelHelper.applyTemporarySentinel(serverLevel, cursor.immutable(), duration);
                    }
                }
            }
        }
    }

    /**
     * Allows sneaking + Shears right-clicks to invoke {@code Block#useItemOn} on shearable trap blocks,
     * and locks a temporarily Sentinel-aligned trap permanently when right-clicked with Bone Meal.
     * Runs on both sides so client hand swing / interaction cancellation matches server state.
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (player.isSpectator()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);

        if ((stack.is(Items.SHEARS) || stack.is(Tags.Items.TOOLS_SHEAR))
                && (state.is(ModBlocks.AMBUSH_TREE_CORE.get())
                        || state.is(ModBlocks.CINDERBARK_POD.get())
                        || state.is(ModBlocks.SPITE_APPLE_CLUSTER.get()))) {
            event.setUseBlock(TriState.TRUE);
            return;
        }

        if (!stack.is(Items.BONE_MEAL)) {
            return;
        }
        if (!state.hasProperty(TrapSentinelHelper.ALIGNMENT)
                || state.getValue(TrapSentinelHelper.ALIGNMENT) != TrapAlignment.TEMP) {
            return;
        }

        if (level instanceof ServerLevel serverLevel) {
            // Fire ITEM_USED_ON_BLOCK while the block is still alignment=temp and stack is unshrunk
            // so sentinel_garden's location_check (state: {alignment: "temp"}) matches cleanly.
            if (player instanceof ServerPlayer serverPlayer && serverLevel.isLoaded(pos)) {
                CriteriaTriggers.ITEM_USED_ON_BLOCK.trigger(serverPlayer, pos, stack);
            }
            if (!TrapSentinelHelper.tryLockPermanentWithBonemeal(serverLevel, pos, state)) {
                return;
            }
            if (!player.getAbilities().instabuild) {
                stack.shrink(1);
            }
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    /**
     * Ticks temporary Sentinel trap expiries and subtle glow particles per server dimension.
     */
    @SubscribeEvent
    public static void onLevelTickPost(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            TrapSentinelHelper.tickServerLevel(serverLevel);
        }
    }

    /**
     * Reflects melee contact damage back at attackers when the victim has {@link ModMobEffects#THORNSKIN}.
     * Zero armor durability loss; allows Absorption hits to reflect while shield blocks do not;
     * guarded against recursion, self-hits, and indirect projectiles.
     */
    @SubscribeEvent
    public static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (event.getNewDamage() + event.getReduction(DamageContainer.Reduction.ABSORPTION) <= 0.0F) {
            return;
        }
        LivingEntity victim = event.getEntity();
        if (!(victim.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        MobEffectInstance thornskin = victim.getEffect(ModMobEffects.THORNSKIN);
        if (thornskin == null) {
            return;
        }
        DamageSource source = event.getSource();
        if (source.is(DamageTypes.THORNS) || source.is(DamageTypeTags.AVOIDS_GUARDIAN_THORNS)) {
            return;
        }
        if (!(source.getDirectEntity() instanceof LivingEntity attacker) || attacker != source.getEntity()) {
            return;
        }
        if (attacker == victim || !attacker.isAlive() || attacker.isRemoved()) {
            return;
        }

        float reflectDamage = 2.0F * (thornskin.getAmplifier() + 1);
        if (attacker.hurt(serverLevel.damageSources().thorns(victim), reflectDamage)) {
            serverLevel.playSound(
                    null,
                    victim.blockPosition(),
                    SoundEvents.THORNS_HIT,
                    victim.getSoundSource(),
                    0.9F,
                    1.0F + serverLevel.getRandom().nextFloat() * 0.2F
            );
            serverLevel.sendParticles(
                    ParticleTypes.CRIT,
                    attacker.getX(), attacker.getY(0.55), attacker.getZ(),
                    5, 0.2, 0.2, 0.2, 0.1
            );
        }
    }

    /**
     * Cleans up snare/grapple tracking when a player disconnects in multiplayer.
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        Player player = event.getEntity();
        if (!player.level().isClientSide) {
            SnareVineBlock.onEntityLeaveOrDimensionChange(player);
            HangingGrappleVineBlock.onEntityLeaveOrDimensionChange(player);
        }
    }

    /**
     * Cleans up snare/grapple tracking when a living entity leaves a server level
     * (despawn, discard, logout, or dimension transfer).
     */
    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel() instanceof ServerLevel && event.getEntity() instanceof LivingEntity living) {
            SnareVineBlock.onEntityLeaveOrDimensionChange(living);
            HangingGrappleVineBlock.onEntityLeaveOrDimensionChange(living);
        }
    }

    /**
     * Queues a post-load sweep for expired temporary Sentinel traps inside newly loaded chunks.
     */
    @SubscribeEvent
    public static void onChunkLoad(ChunkEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            TrapSentinelHelper.onChunkLoad(serverLevel, event.getChunk().getPos());
        }
    }

    /**
     * Cleans up per-dimension trap tracking when a server level unloads.
     */
    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel serverLevel) {
            AmbushTreeRegistry.clearLevel(serverLevel);
            CinderbarkPodRegistry.clearLevel(serverLevel);
            SpiteAppleRegistry.clearLevel(serverLevel);
            TrapSentinelHelper.clearLevel(serverLevel);
            SnareVineBlock.clearLevelTracking(serverLevel.dimension());
            HangingGrappleVineBlock.clearLevelTracking(serverLevel.dimension());
        }
    }

    private static void tickSentinelCloud(ServerLevel level, AreaEffectCloud cloud) {
        CompoundTag pdc = cloud.getPersistentData();
        int sentinelDuration;
        if (pdc.contains(TAG_SENTINEL_CLOUD_DURATION, Tag.TAG_INT)) {
            sentinelDuration = pdc.getInt(TAG_SENTINEL_CLOUD_DURATION);
        } else {
            sentinelDuration = parseSentinelCloudDuration(level, cloud);
            pdc.putInt(TAG_SENTINEL_CLOUD_DURATION, sentinelDuration);
        }
        if (sentinelDuration <= 0) {
            return;
        }

        float radius = cloud.getRadius();
        if (radius <= 0.0F) {
            return;
        }
        int r = Mth.ceil(radius);
        double maxDistSq = (radius + 0.5) * (radius + 0.5);
        BlockPos center = cloud.blockPosition();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    double ddx = (cursor.getX() + 0.5) - cloud.getX();
                    double ddz = (cursor.getZ() + 0.5) - cloud.getZ();
                    if (ddx * ddx + ddz * ddz > maxDistSq) {
                        continue;
                    }
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    BlockState state = level.getBlockState(cursor);
                    if (state.hasProperty(TrapSentinelHelper.ALIGNMENT)) {
                        TrapSentinelHelper.applyTemporarySentinel(level, cursor.immutable(), sentinelDuration);
                    }
                }
            }
        }
    }

    private static int parseSentinelCloudDuration(ServerLevel level, AreaEffectCloud cloud) {
        CompoundTag tag = cloud.saveWithoutId(new CompoundTag());
        if (!tag.contains("potion_contents")) {
            return -1;
        }
        RegistryOps<Tag> registryOps = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        PotionContents contents = PotionContents.CODEC
                .parse(registryOps, tag.get("potion_contents"))
                .result()
                .orElse(null);
        int duration = getSentinelDuration(contents);
        return duration > 0 ? duration : -1;
    }

    private static int getSentinelDuration(@Nullable PotionContents contents) {
        if (contents == null) {
            return 0;
        }
        int maxDuration = 0;
        for (MobEffectInstance effect : contents.getAllEffects()) {
            if (effect.getEffect().is(ModMobEffects.SENTINEL)) {
                maxDuration = Math.max(maxDuration, effect.getDuration());
            }
        }
        return maxDuration;
    }

    private static void tickBaitAggro(ServerLevel level, LivingEntity living) {
        if (living.isSpectator() || (living instanceof Player player && player.isCreative())) {
            return;
        }
        AABB scanBox = living.getBoundingBox().inflate(18.0);
        List<Mob> nearbyEnemies = level.getEntitiesOfClass(
                Mob.class,
                scanBox,
                mob -> mob != living
                        && mob.isAlive()
                        && !mob.isRemoved()
                        && mob instanceof Enemy
                        && !TrapSentinelHelper.isBoss(mob)
                        && mob.distanceToSqr(living) <= 324.0
                        && (mob.getSensing().hasLineOfSight(living) || mob.distanceToSqr(living) <= 100.0)
        );
        for (Mob mob : nearbyEnemies) {
            if (mob.hasEffect(ModMobEffects.SENTINEL) && !(living instanceof Enemy)) {
                continue;
            }
            if (mob.getTarget() != living
                    || (mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)
                            && !mob.getBrain().isMemoryValue(MemoryModuleType.ATTACK_TARGET, living))) {
                setMobTarget(mob, living);
            }
        }
    }

    private static void tickSentinelMobTarget(ServerLevel level, Mob mob) {
        LivingEntity currentTarget = mob.getTarget();
        boolean hasBrainAttackTarget = mob.getBrain().checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED);
        LivingEntity brainTarget = hasBrainAttackTarget
                ? mob.getBrain().getMemory(MemoryModuleType.ATTACK_TARGET).orElse(null)
                : null;
        LivingEntity active = currentTarget != null ? currentTarget : brainTarget;

        boolean invalidActive = active == null
                || !active.isAlive()
                || active.isRemoved()
                || !(active instanceof Enemy)
                || (mob instanceof CinderBeetleEntity && active instanceof CinderBeetleEntity)
                || !mob.canAttack(active);

        if (invalidActive) {
            LivingEntity nextTarget = findSentinelEnemyTarget(level, mob);
            if (nextTarget != currentTarget || nextTarget != brainTarget) {
                setMobTarget(mob, nextTarget);
            }
        } else if (currentTarget != active || (hasBrainAttackTarget && brainTarget != active)) {
            setMobTarget(mob, active);
        }
    }

    private static void setMobTarget(Mob mob, @Nullable LivingEntity target) {
        mob.setTarget(target);
        syncBrainAttackTarget(mob, target);
    }

    private static void syncBrainAttackTarget(Mob mob, @Nullable LivingEntity target) {
        Brain<?> brain = mob.getBrain();
        if (brain.checkMemory(MemoryModuleType.ATTACK_TARGET, MemoryStatus.REGISTERED)) {
            if (target != null) {
                brain.setMemory(MemoryModuleType.ATTACK_TARGET, target);
            } else {
                brain.eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
        }
    }

    @Nullable
    private static LivingEntity findSentinelEnemyTarget(ServerLevel level, Mob mob) {
        AABB scanBox = mob.getBoundingBox().inflate(16.0);
        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class,
                scanBox,
                e -> e != mob
                        && e.isAlive()
                        && !e.isRemoved()
                        && e instanceof Enemy
                        && !(mob instanceof CinderBeetleEntity && e instanceof CinderBeetleEntity)
                        && mob.canAttack(e)
                        && mob.distanceToSqr(e) <= 256.0
                        && mob.getSensing().hasLineOfSight(e)
        );

        LivingEntity bestDiffNonSentinel = null;
        double bestDiffNonSentinelDistSq = Double.MAX_VALUE;
        LivingEntity bestSameNonSentinel = null;
        double bestSameNonSentinelDistSq = Double.MAX_VALUE;
        LivingEntity bestDiffSentinel = null;
        double bestDiffSentinelDistSq = Double.MAX_VALUE;
        LivingEntity bestSameSentinel = null;
        double bestSameSentinelDistSq = Double.MAX_VALUE;

        for (LivingEntity candidate : candidates) {
            double distSq = mob.distanceToSqr(candidate);
            boolean differentClass = candidate.getClass() != mob.getClass();
            if (!candidate.hasEffect(ModMobEffects.SENTINEL)) {
                if (differentClass) {
                    if (distSq < bestDiffNonSentinelDistSq) {
                        bestDiffNonSentinelDistSq = distSq;
                        bestDiffNonSentinel = candidate;
                    }
                } else if (distSq < bestSameNonSentinelDistSq) {
                    bestSameNonSentinelDistSq = distSq;
                    bestSameNonSentinel = candidate;
                }
            } else if (differentClass) {
                if (distSq < bestDiffSentinelDistSq) {
                    bestDiffSentinelDistSq = distSq;
                    bestDiffSentinel = candidate;
                }
            } else if (distSq < bestSameSentinelDistSq) {
                bestSameSentinelDistSq = distSq;
                bestSameSentinel = candidate;
            }
        }
        if (bestDiffNonSentinel != null) {
            return bestDiffNonSentinel;
        }
        if (bestSameNonSentinel != null) {
            return bestSameNonSentinel;
        }
        return bestDiffSentinel != null ? bestDiffSentinel : bestSameSentinel;
    }

    private static boolean hasSilkTouch(ItemStack stack, ServerLevel level) {
        if (stack.isEmpty()) {
            return false;
        }
        return level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .get(Enchantments.SILK_TOUCH)
                .map(holder -> stack.getEnchantmentLevel(holder) > 0)
                .orElse(false);
    }

    private static Block pickNaturalBiomeTrap(RandomSource random, boolean isAncient) {
        int roll = random.nextInt(isAncient ? 5 : 4);
        return switch (roll) {
            case 0 -> ModBlocks.SNARE_VINE.get();
            case 1 -> ModBlocks.CATAPULT_SHROOM.get();
            case 2 -> ModBlocks.SLAP_BUSH.get();
            case 3 -> ModBlocks.SPITTER_BLOOM.get();
            default -> ModBlocks.GLOOM_PUFFSHROOM.get();
        };
    }

    private static boolean hasExistingTrapNearby(ServerLevel level, BlockPos center) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (!level.isLoaded(cursor)) {
                        continue;
                    }
                    if (isTrapBlock(level.getBlockState(cursor))) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isTrapBlock(BlockState state) {
        return state.is(ModBlocks.SNARE_VINE.get())
                || state.is(ModBlocks.CATAPULT_SHROOM.get())
                || state.is(ModBlocks.SLAP_BUSH.get())
                || state.is(ModBlocks.SPITTER_BLOOM.get())
                || state.is(ModBlocks.GLOOM_PUFFSHROOM.get())
                || state.is(ModBlocks.VORTEX_BLOOM.get())
                || state.is(ModBlocks.AXE_STUMP.get())
                || state.is(ModBlocks.BAIT_BERRY_BUSH.get())
                || state.is(ModBlocks.HANGING_GRAPPLE_VINE.get());
    }

    private static boolean isTimberOrAppleTriggerBlock(BlockState state) {
        return state.is(ModBlocks.SPITEWOOD_LOG.get())
                || state.is(ModBlocks.SPITEWOOD_LEAVES.get())
                || state.is(ModBlocks.TIMBER_TRAP_BASE.get())
                || state.is(ModBlocks.SPITE_APPLE_CLUSTER.get());
    }

    private static boolean isCinderbarkTriggerBlock(BlockState state) {
        return state.is(ModBlocks.CINDERBARK_LOG.get())
                || state.is(ModBlocks.CINDERBARK_LEAVES.get());
    }
}
