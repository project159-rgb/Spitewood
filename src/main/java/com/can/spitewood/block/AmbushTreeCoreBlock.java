package com.can.spitewood.block;

import com.can.spitewood.blockentity.AmbushTreeBlockEntity;
import com.can.spitewood.registry.ModBlockEntities;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModItems;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.Tags;

import javax.annotation.Nullable;

/**
 * Eye-level core block hidden inside Ambush Trees.
 * <p>
 * Remains dormant until its trunk is struck or a Bait Berry alarm fires. Right-clicking
 * with Shears permanently disarms the core ({@link #DISARMED} = {@code true}) with a snip
 * sound and leaf particle burst. ZERO owner immunity.
 */
public class AmbushTreeCoreBlock extends BaseEntityBlock {
    public static final MapCodec<AmbushTreeCoreBlock> CODEC = simpleCodec(AmbushTreeCoreBlock::new);
    public static final BooleanProperty DISARMED = BooleanProperty.create("disarmed");

    public AmbushTreeCoreBlock(BlockBehaviour.Properties properties) {
        super(properties);
        this.registerDefaultState(this.stateDefinition.any().setValue(DISARMED, false));
    }

    @Override
    protected MapCodec<? extends BaseEntityBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DISARMED);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hitResult
    ) {
        if (!state.getValue(DISARMED) && (stack.is(Items.SHEARS) || stack.is(Tags.Items.TOOLS_SHEAR))) {
            if (!level.isClientSide) {
                BlockState disarmedState = state.setValue(DISARMED, true);
                level.setBlock(pos, disarmedState, Block.UPDATE_ALL);

                BlockEntity be = level.getBlockEntity(pos);
                if (be instanceof AmbushTreeBlockEntity ambush) {
                    ambush.disarm();
                }

                stack.hurtAndBreak(1, player, LivingEntity.getSlotForHand(hand));
                popResourceFromFace(level, pos, hitResult.getDirection(), new ItemStack(ModItems.AMBUSH_SAPLING.get(), 1));

                level.playSound(null, pos, SoundEvents.SHEEP_SHEAR, SoundSource.BLOCKS, 1.0F, 1.1F);
                level.playSound(null, pos, SoundEvents.TRIPWIRE_DETACH, SoundSource.BLOCKS, 0.85F, 1.0F);

                if (level instanceof ServerLevel serverLevel) {
                    serverLevel.sendParticles(
                            new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.SPITEWOOD_LEAVES.get().defaultBlockState()),
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            12, 0.4, 0.4, 0.4, 0.08
                    );
                }

                level.gameEvent(player, GameEvent.SHEAR, pos);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }

        return super.useItemOn(stack, state, level, pos, player, hand, hitResult);
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AmbushTreeBlockEntity(pos, state);
    }

    @Nullable
    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> blockEntityType
    ) {
        if (!level.isClientSide && state.getValue(DISARMED)) {
            return null;
        }
        return createTickerHelper(
                blockEntityType,
                ModBlockEntities.AMBUSH_TREE.get(),
                level.isClientSide ? AmbushTreeBlockEntity::clientTick : AmbushTreeBlockEntity::serverTick
        );
    }
}
