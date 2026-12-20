package com.can.spitewood.item;

import com.can.spitewood.registry.ModArmorMaterials;
import com.can.spitewood.registry.ModBlocks;
import com.can.spitewood.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

import java.util.List;

/**
 * Reward armor boots crafted from Cinder Beetle carapace shards and leather.
 * <p>
 * Grants reliable footing over ground-level forest traps (Snare Vine, Catapult Shroom,
 * and Stranglebriar) with a 40-tick wear cooldown so standing on a trap never shreds
 * durability every tick.
 */
public class BarkBootsItem extends ArmorItem {
    public static final String TAG_WEAR_UNTIL = "spitewood_bark_boots_wear_until";
    private static final long WEAR_COOLDOWN_TICKS = 40L;
    private static final int DURABILITY_MULTIPLIER = 14;

    public BarkBootsItem() {
        super(
                ModArmorMaterials.BARK,
                ArmorItem.Type.BOOTS,
                new Item.Properties().durability(ArmorItem.Type.BOOTS.getDurability(DURABILITY_MULTIPLIER))
        );
    }

    @Override
    public void appendHoverText(
            ItemStack stack,
            Item.TooltipContext context,
            List<Component> tooltipComponents,
            TooltipFlag tooltipFlag
    ) {
        super.appendHoverText(stack, context, tooltipComponents, tooltipFlag);
        tooltipComponents.add(Component.translatable("tooltip.spitewood.bark_boots").withStyle(ChatFormatting.GRAY));
    }

    /**
     * Checks whether {@code entity} is wearing Bark Boots and thus protected from ground traps
     * (Snare Vine, Catapult Shroom, Stranglebriar).
     * <p>
     * On the server side, applies 1 durability wear at most once every 40 ticks per entity
     * along with a subtle wood step sound and bark particles at the wearer's feet.
     */
    public static boolean tryConsumeTrapProtection(LivingEntity entity) {
        if (entity == null) {
            return false;
        }
        ItemStack boots = entity.getItemBySlot(EquipmentSlot.FEET);
        if (!boots.is(ModItems.BARK_BOOTS.get())) {
            return false;
        }

        if (entity.level() instanceof ServerLevel serverLevel) {
            long now = serverLevel.getGameTime();
            CompoundTag pdc = entity.getPersistentData();
            if (now >= pdc.getLong(TAG_WEAR_UNTIL)) {
                pdc.putLong(TAG_WEAR_UNTIL, now + WEAR_COOLDOWN_TICKS);
                boots.hurtAndBreak(1, entity, EquipmentSlot.FEET);

                serverLevel.playSound(
                        null,
                        entity.getX(), entity.getY(), entity.getZ(),
                        SoundEvents.WOOD_STEP,
                        entity.getSoundSource(),
                        0.7F, 1.2F
                );
                serverLevel.sendParticles(
                        new BlockParticleOption(ParticleTypes.BLOCK, ModBlocks.CINDERBARK_LOG.get().defaultBlockState()),
                        entity.getX(), entity.getY() + 0.12, entity.getZ(),
                        4, 0.22, 0.06, 0.22, 0.02
                );
            }
        }
        return true;
    }
}
