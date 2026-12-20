package com.can.spitewood.blockentity;

import com.can.spitewood.block.TrapSentinelHelper;
import com.can.spitewood.config.SpitewoodConfig;
import com.can.spitewood.entity.CinderBeetleEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import javax.annotation.Nullable;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * BlockEntity for {@link com.can.spitewood.block.AxeStumpBlock}.
 * <p>
 * Lifecycle:
 * <ul>
 *   <li>Idle: every 2 ticks when {@code cooldown == 0}, checks 3x3 XZ footprint ({@code AABB(pos).inflate(1.0, 0.5, 1.0)}).</li>
 *   <li>Windup (7 ticks): extends hidden wooden arm + iron axe ({@code armExtension: 0 -> 1}) with metallic draw tell.</li>
 *   <li>Sweep (9 ticks): rapid 360-degree cleave ({@code swingAngle: 0 -> 360}), hitting every target in the 3x3
 *       footprint ONCE for {@link SpitewoodConfig#AXE_STUMP_DAMAGE} (5.0F) + knockback, blockable by a Shield.</li>
 *   <li>Retract (5 ticks): folds arm back into stump ({@code armExtension: 1 -> 0}) and enters
 *       {@link SpitewoodConfig#AXE_STUMP_COOLDOWN_TICKS} (50 ticks = 2.5s) cooldown.</li>
 * </ul>
 * ZERO owner immunity.
 */
public class AxeStumpBlockEntity extends BlockEntity {
    private static final int STATE_IDLE = 0;
    private static final int STATE_WINDUP = 1;
    private static final int STATE_SWEEPING = 2;
    private static final int STATE_RETRACTING = 3;

    private static final int WINDUP_TICKS = 7;
    private static final int SWEEP_TICKS = 9;
    private static final int RETRACT_TICKS = 5;

    private int state = STATE_IDLE;
    private int stateTicks = 0;
    private int cooldown = 0;
    private int scanTicker;
    private final Set<UUID> hitThisSweep = new HashSet<>();

    // Client-interpolated visual state read by AxeStumpRenderer
    private int lastSyncedState = STATE_IDLE;
    private int clientPhaseTicks = 0;
    private float armExtension = 0.0F;
    private float prevArmExtension = 0.0F;
    private float swingAngle = 0.0F;
    private float prevSwingAngle = 0.0F;

    public AxeStumpBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.AXE_STUMP.get(), pos, state);
        this.scanTicker = Math.abs(pos.hashCode()) & 1;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState blockState, AxeStumpBlockEntity be) {
        if (!(level instanceof ServerLevel serverLevel)) {
            return;
        }

        if (be.state == STATE_IDLE) {
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                return;
            }
            if (be.cooldown > 0) {
                be.cooldown--;
                return;
            }
            be.scanTicker++;
            if ((be.scanTicker & 1) != 0) {
                return;
            }

            AABB triggerBox = new AABB(pos).inflate(1.0, 0.5, 1.0);
            List<LivingEntity> victims = serverLevel.getEntitiesOfClass(
                    LivingEntity.class, triggerBox, e -> isValidTarget(blockState, e)
            );
            if (!victims.isEmpty()) {
                be.state = STATE_WINDUP;
                be.stateTicks = 0;
                be.hitThisSweep.clear();

                // Sharp metallic draw tell ("şak!")
                serverLevel.playSound(null, pos, SoundEvents.ARMOR_EQUIP_IRON.value(),
                        SoundSource.BLOCKS, 1.15F, 1.25F);
                serverLevel.playSound(null, pos, SoundEvents.ANVIL_PLACE,
                        SoundSource.BLOCKS, 0.35F, 1.85F);
                serverLevel.sendParticles(ParticleTypes.CRIT,
                        pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5,
                        6, 0.3, 0.1, 0.3, 0.08);
                be.sync();
            }
            return;
        }

        be.stateTicks++;

        if (be.state == STATE_WINDUP) {
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                be.state = STATE_IDLE;
                be.stateTicks = 0;
                be.hitThisSweep.clear();
                be.sync();
                return;
            }
            if (be.stateTicks >= WINDUP_TICKS) {
                be.state = STATE_SWEEPING;
                be.stateTicks = 0;
                be.hitThisSweep.clear();

                serverLevel.playSound(null, pos, SoundEvents.PLAYER_ATTACK_SWEEP,
                        SoundSource.BLOCKS, 1.15F, 0.85F);
                serverLevel.playSound(null, pos, SoundEvents.PLAYER_ATTACK_STRONG,
                        SoundSource.BLOCKS, 0.9F, 1.1F);
                be.sync();
            }
            return;
        }

        if (be.state == STATE_SWEEPING) {
            if (serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
                be.state = STATE_IDLE;
                be.stateTicks = 0;
                be.hitThisSweep.clear();
                be.sync();
                return;
            }
            be.performSweepTick(serverLevel, pos, blockState, be.stateTicks);

            if (be.stateTicks >= SWEEP_TICKS) {
                be.state = STATE_RETRACTING;
                be.stateTicks = 0;
                be.hitThisSweep.clear();
                be.cooldown = Math.max(10, SpitewoodConfig.AXE_STUMP_COOLDOWN_TICKS.get());

                serverLevel.playSound(null, pos, SoundEvents.WOODEN_TRAPDOOR_CLOSE,
                        SoundSource.BLOCKS, 0.75F, 1.1F);
                be.sync();
            }
            return;
        }

        if (be.state == STATE_RETRACTING) {
            if (be.stateTicks >= RETRACT_TICKS) {
                be.state = STATE_IDLE;
                be.stateTicks = 0;
                be.sync();
            }
        }
    }

    public static void clientTick(Level level, BlockPos pos, BlockState blockState, AxeStumpBlockEntity be) {
        be.prevArmExtension = be.armExtension;
        be.prevSwingAngle = be.swingAngle;

        if (be.state != be.lastSyncedState) {
            int oldState = be.lastSyncedState;
            be.lastSyncedState = be.state;
            be.clientPhaseTicks = 0;

            if (be.state == STATE_WINDUP) {
                be.swingAngle = 0.0F;
                be.prevSwingAngle = 0.0F;
            } else if (be.state == STATE_SWEEPING) {
                be.armExtension = 1.0F;
                be.prevArmExtension = 1.0F;
                be.swingAngle = 0.0F;
                be.prevSwingAngle = 0.0F;
            } else if (be.state == STATE_RETRACTING) {
                be.swingAngle = 360.0F;
                be.prevSwingAngle = 360.0F;
            } else if (be.state == STATE_IDLE && oldState == STATE_RETRACTING) {
                be.armExtension = 0.0F;
                be.prevArmExtension = 0.0F;
                be.swingAngle = 0.0F;
                be.prevSwingAngle = 0.0F;
            }
        } else {
            be.clientPhaseTicks++;
        }

        switch (be.state) {
            case STATE_WINDUP -> {
                float p = Mth.clamp((be.clientPhaseTicks + 1) / (float) WINDUP_TICKS, 0.0F, 1.0F);
                be.armExtension = p;
                be.swingAngle = 0.0F;
            }
            case STATE_SWEEPING -> {
                be.armExtension = 1.0F;
                float p = Mth.clamp((be.clientPhaseTicks + 1) / (float) SWEEP_TICKS, 0.0F, 1.0F);
                be.swingAngle = p * 360.0F;
            }
            case STATE_RETRACTING -> {
                float p = Mth.clamp((be.clientPhaseTicks + 1) / (float) RETRACT_TICKS, 0.0F, 1.0F);
                be.armExtension = 1.0F - p;
                be.swingAngle = 360.0F;
            }
            default -> {
                be.armExtension = Mth.lerp(0.45F, be.armExtension, 0.0F);
                if (be.armExtension < 0.01F) {
                    be.armExtension = 0.0F;
                    be.swingAngle = 0.0F;
                    be.prevSwingAngle = 0.0F;
                }
            }
        }
    }

    private void performSweepTick(ServerLevel level, BlockPos pos, BlockState blockState, int sweepTick) {
        double cx = pos.getX() + 0.5;
        double cy = pos.getY() + 0.55;
        double cz = pos.getZ() + 0.5;

        // Sweep ring visual particles synced to current blade angle
        float prevDeg = ((sweepTick - 1) / (float) SWEEP_TICKS) * 360.0F;
        float currDeg = (sweepTick / (float) SWEEP_TICKS) * 360.0F;
        float midRad = ((prevDeg + currDeg) * 0.5F) * Mth.DEG_TO_RAD;
        double px = cx - Mth.sin(midRad) * 1.25;
        double pz = cz + Mth.cos(midRad) * 1.25;

        level.sendParticles(ParticleTypes.CRIT, px, cy + 0.05, pz, 3, 0.12, 0.06, 0.12, 0.04);
        if (sweepTick == 1 || sweepTick == 4 || sweepTick == 7) {
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, px, cy + 0.08, pz, 1, 0.0, 0.0, 0.0, 0.0);
        }
        if (sweepTick == 5) {
            level.playSound(null, pos, SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.BLOCKS, 1.0F, 1.05F);
        }

        // Hit every valid LivingEntity in the 3x3 footprint ONCE per 360-degree sweep
        AABB hitBox = new AABB(pos).inflate(1.05, 0.55, 1.05);
        List<LivingEntity> candidates = level.getEntitiesOfClass(
                LivingEntity.class, hitBox, e -> isValidTarget(blockState, e)
        );
        float damage = SpitewoodConfig.AXE_STUMP_DAMAGE.get().floatValue();

        for (LivingEntity victim : candidates) {
            if (this.hitThisSweep.contains(victim.getUUID())) {
                continue;
            }

            double dx = victim.getX() - cx;
            double dz = victim.getZ() - cz;
            double horiz = Math.sqrt(dx * dx + dz * dz);

            // Sync hit timing roughly to the sweeping blade's angle, with full catch-all on final tick
            if (sweepTick < SWEEP_TICKS && horiz >= 0.3) {
                float entityYaw = (float) (Mth.atan2(-dx, dz) * Mth.RAD_TO_DEG);
                float normalizedDeg = (entityYaw % 360.0F + 360.0F) % 360.0F;
                if (normalizedDeg < prevDeg - 25.0F || normalizedDeg > currDeg + 25.0F) {
                    continue;
                }
            }

            this.hitThisSweep.add(victim.getUUID());

            // Source position sits at stump center (or slightly in front of victim if standing directly on center)
            Vec3 sourcePos;
            if (horiz >= 0.25) {
                sourcePos = new Vec3(cx, cy, cz);
            } else {
                Vec3 look = victim.getLookAngle();
                sourcePos = victim.position().add(look.x * 0.8, 0.4, look.z * 0.8);
            }

            DamageSource axeSource = new DamageSource(
                    level.damageSources().damageTypes.getHolderOrThrow(ModDamageTypes.AXE_STUMP),
                    null,
                    null,
                    sourcePos
            );

            boolean blockedByShield = victim.isDamageSourceBlocked(axeSource);
            boolean didHurt = victim.hurt(axeSource, damage);

            double dirX = horiz > 1.0E-4 ? dx / horiz : -Mth.sin(midRad);
            double dirZ = horiz > 1.0E-4 ? dz / horiz : Mth.cos(midRad);
            double kbScale = TrapSentinelHelper.getKnockbackMultiplier(victim);

            if (blockedByShield) {
                level.sendParticles(ParticleTypes.CRIT,
                        victim.getX(), victim.getY(0.55), victim.getZ(),
                        8, 0.2, 0.2, 0.2, 0.12);
                if (kbScale > 0.0) {
                    Vec3 cur = victim.getDeltaMovement();
                    victim.setDeltaMovement(cur.x + dirX * 0.35 * kbScale, Math.max(cur.y, 0.12 * kbScale), cur.z + dirZ * 0.35 * kbScale);
                    victim.hasImpulse = true;
                    victim.hurtMarked = true;
                }
            } else if (didHurt) {
                level.playSound(null, pos, SoundEvents.PLAYER_ATTACK_CRIT,
                        SoundSource.BLOCKS, 1.0F, 0.9F);
                if (kbScale > 0.0) {
                    Vec3 cur = victim.getDeltaMovement();
                    victim.setDeltaMovement(cur.x + dirX * 0.85 * kbScale, Math.max(cur.y, 0.28 * kbScale), cur.z + dirZ * 0.85 * kbScale);
                    victim.hasImpulse = true;
                    victim.hurtMarked = true;
                }
            }
        }
    }

    private static boolean isValidTarget(BlockState state, LivingEntity entity) {
        if (!entity.isAlive() || entity.isRemoved() || entity.isSpectator()) {
            return false;
        }
        if (entity instanceof Player player && player.isCreative()) {
            return false;
        }
        boolean isSentinel = TrapSentinelHelper.isSentinelAligned(state);
        if (entity instanceof CinderBeetleEntity && !isSentinel) {
            return false;
        }
        return TrapSentinelHelper.isTrapTargetAllowed(state, entity);
    }

    private void sync() {
        this.setChanged();
        if (this.level != null && !this.level.isClientSide) {
            BlockState blockState = this.getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, blockState, blockState, Block.UPDATE_CLIENTS);
        }
    }

    // -------------------------------------------------------------------------
    // Renderer Synced Getters (Contract with p2-art-client)
    // -------------------------------------------------------------------------

    public float getArmExtension(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, this.prevArmExtension, this.armExtension), 0.0F, 1.0F);
    }

    public float getSwingAngle(float partialTick) {
        return Mth.lerp(partialTick, this.prevSwingAngle, this.swingAngle);
    }

    public boolean isArmVisible() {
        return this.state != STATE_IDLE || this.armExtension > 0.01F || this.prevArmExtension > 0.01F;
    }

    // -------------------------------------------------------------------------
    // NBT & Client Sync
    // -------------------------------------------------------------------------

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("State", this.state);
        tag.putInt("StateTicks", this.stateTicks);
        tag.putInt("Cooldown", this.cooldown);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        this.state = tag.getInt("State");
        this.stateTicks = tag.getInt("StateTicks");
        this.cooldown = tag.getInt("Cooldown");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = new CompoundTag();
        tag.putInt("State", this.state);
        return tag;
    }

    @Override
    @Nullable
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
