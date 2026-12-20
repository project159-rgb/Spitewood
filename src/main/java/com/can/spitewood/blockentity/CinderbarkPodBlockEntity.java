package com.can.spitewood.blockentity;

import com.can.spitewood.registry.ModBlockEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 0-TPS (non-ticking) BlockEntity for {@link com.can.spitewood.block.CinderbarkPodBlock}.
 * Registers and unregisters itself in {@link CinderbarkPodRegistry} so nearby sound vibrations
 * can crack ripe pods without any per-tick scanning.
 */
public class CinderbarkPodBlockEntity extends BlockEntity {
    public CinderbarkPodBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.CINDERBARK_POD.get(), pos, state);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (this.level instanceof ServerLevel serverLevel) {
            CinderbarkPodRegistry.register(serverLevel, this.worldPosition);
        }
    }

    @Override
    public void setRemoved() {
        if (this.level instanceof ServerLevel serverLevel) {
            CinderbarkPodRegistry.unregister(serverLevel, this.worldPosition);
        }
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (this.level instanceof ServerLevel serverLevel) {
            CinderbarkPodRegistry.unregister(serverLevel, this.worldPosition);
        }
        super.onChunkUnloaded();
    }
}
