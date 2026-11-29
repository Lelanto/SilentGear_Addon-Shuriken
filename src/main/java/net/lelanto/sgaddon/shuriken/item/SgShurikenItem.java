package net.lelanto.sgaddon.shuriken.item;

import net.lelanto.sgaddon.shuriken.compat.ApotheosisCompat;
import net.lelanto.sgaddon.shuriken.entity.SgShurikenEntity;
import net.lelanto.sgaddon.shuriken.event.ShurikenCraftingEvents;
import net.lelanto.sgaddon.shuriken.init.SgShurikenEntityTypes;
import net.lelanto.sgaddon.shuriken.init.SgShurikenGearTypes;
import net.lelanto.sgaddon.shuriken.render.ShurikenRenderState;
import net.minecraft.client.color.item.ItemColor;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.silentchaos512.gear.api.item.GearRangedWeapon;
import net.silentchaos512.gear.api.item.GearType;
import net.silentchaos512.gear.client.util.GearClientHelper;
import net.silentchaos512.gear.setup.gear.GearProperties;
import net.silentchaos512.gear.util.GearData;
import net.silentchaos512.gear.util.GearHelper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.annotation.Nonnull;
import java.util.List;

public class SgShurikenItem extends BowItem implements GearRangedWeapon {
    private static final Logger LOGGER = LoggerFactory.getLogger(ShurikenCraftingEvents.class);
    private static final int THROW_COOLDOWN = 10;
    private static final int MIN_THROW_COOLDOWN = 2;
    private static final float BASE_VELOCITY = 2.5f;
    private static final float BASE_INACCURACY = 0.3f;

    public SgShurikenItem(Item.Properties properties) {
        super(properties);
    }

    @Nonnull
    @Override
    public InteractionResultHolder<ItemStack> use(
            @Nonnull Level level,
            @Nonnull Player player,
            @Nonnull InteractionHand hand) {

        ItemStack stack = player.getItemInHand(hand);
        int cooldown = computeThrowCooldown(player);

        if (GearHelper.isBroken(stack)) {
            player.getCooldowns().addCooldown(this.asItem(), cooldown);
            return InteractionResultHolder.fail(stack);
        }

        if (!level.isClientSide() && level instanceof ServerLevel serverLevel) {
            float finalDamage = ShurikenDamage.computeThrowDamageWithEnchants(
                    stack, getGearType(), serverLevel.registryAccess());
            int projectileCount = EnchantmentHelper.processProjectileCount(serverLevel, stack, player, 1);
            float maxSpread = EnchantmentHelper.processProjectileSpread(serverLevel, stack, player, 0.0F);
            float angleStep = projectileCount == 1 ? 0.0F : 2.0F * maxSpread / (projectileCount - 1);
            float angleOffset = (projectileCount - 1) % 2 * angleStep / 2.0F;
            float direction = 1.0F;

            for (int i = 0; i < projectileCount; i++) {
                float angle = angleOffset + direction * ((i + 1) / 2) * angleStep;
                direction = -direction;

                SgShurikenEntity projectile = new SgShurikenEntity(
                        SgShurikenEntityTypes.SHURIKEN_PROJECTILE.get(),
                        level,
                        player,
                        stack,
                        finalDamage
                );

                projectile.shootFromRotation(
                        player,
                        player.getXRot(),
                        player.getYRot() + angle,
                        0.0f,
                        BASE_VELOCITY,
                        BASE_INACCURACY
                );

                level.addFreshEntity(projectile);
            }

            level.playSound(null,
                    player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SNOWBALL_THROW,
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    0.5f,
                    0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f)
            );

            if (!player.hasInfiniteMaterials()) {
                syncMaxDamageComponent(stack);

                int beforeDmg = stack.getDamageValue();
                int maxDmg = getMaxDamage(stack);
                boolean hasMaxComp = stack.has(DataComponents.MAX_DAMAGE);
                Integer compVal = stack.get(DataComponents.MAX_DAMAGE);

                stack.hurtAndBreak(1, serverLevel, player, item -> {});

                LOGGER.info(
                        "[Durability] item={} max={} hasMaxComp={} compVal={} dmg: {} -> {}",
                        stack.getItem(),
                        maxDmg,
                        hasMaxComp,
                        compVal,
                        beforeDmg,
                        stack.getDamageValue()
                );
            }
        }

        player.awardStat(Stats.ITEM_USED.get(this.asItem()));
        player.getCooldowns().addCooldown(this.asItem(), cooldown);

        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide());
    }

    /** Cooldown base, accorciato dall'attributo Draw Speed di Apothic Attributes (no-op se assente). */
    private static int computeThrowCooldown(Player player) {
        return ApotheosisCompat.applyDrawSpeed(player, THROW_COOLDOWN, MIN_THROW_COOLDOWN);
    }

    /**
     * Lo shuriken accetta solo gli incantamenti di un arco (Power, Punch, Flame, Unbreaking, Mending, ...
     * e quelli aggiunti da altre mod/Apotheosis ai tag dell'arco), con l'eccezione di Infinity.
     */
    @Override
    public boolean supportsEnchantment(@Nonnull ItemStack stack, @Nonnull Holder<Enchantment> enchantment) {
        if (enchantment.is(Enchantments.INFINITY)) {
            return false;
        }
        return super.supportsEnchantment(stack, enchantment)
                || enchantment.value().isSupportedItem(Items.BOW.getDefaultInstance());
    }

    @Override
    public boolean isPrimaryItemFor(@Nonnull ItemStack stack, @Nonnull Holder<Enchantment> enchantment) {
        if (enchantment.is(Enchantments.INFINITY)) {
            return false;
        }
        return super.isPrimaryItemFor(stack, enchantment)
                || enchantment.value().isPrimaryItem(Items.BOW.getDefaultInstance());
    }

    @Override
    public boolean isEnchantable(@Nonnull ItemStack stack) {
        return stack.getCount() == 1;
    }

    @Override
    public int getEnchantmentValue(@Nonnull ItemStack stack) {
        if (!GearHelper.isGear(stack)) {
            return 1;
        }
        return Math.max(1, GearHelper.getEnchantmentValue(stack));
    }


    @Override
    public void appendHoverText(@Nonnull ItemStack stack, @Nonnull TooltipContext context, @Nonnull List<Component> tooltip, @Nonnull TooltipFlag flag) {
        super.appendHoverText(stack, context, tooltip, flag);

        if (GearHelper.isGear(stack)) {
            GearClientHelper.addInformation(stack, context, tooltip, flag);
            var registries = context.registries();
            float throwDamage = registries != null
                    ? ShurikenDamage.computeThrowDamageWithEnchants(stack, getGearType(), registries)
                    : ShurikenDamage.computeThrowDamage(stack, getGearType());
            tooltip.add(Component.translatable(
                    "item.sg_addon_shuriken.shuriken.throw_damage",
                    String.format("%.1f", throwDamage)
            ));
        }
    }

    @Override
    public GearType getGearType() {
        return SgShurikenGearTypes.SHURIKEN.get();
    }

    @Override
    public ItemColor getItemColors() {
        return (stack, tintIndex) -> {
            SgShurikenEntity entity = ShurikenRenderState.CURRENT_ENTITY.get();
            if (entity != null) {
                return entity.getBladeColor(tintIndex);
            }
            return ShurikenColors.getBladeColor(stack, tintIndex);
        };
    }

    @Override
    public void setDamage(@Nonnull ItemStack stack, int damage) {
        GearHelper.setDamage(stack, damage, super::setDamage);
    }

    @Override
    public int getMaxDamage(@Nonnull ItemStack stack) {
        return GearData.getProperties(stack).getNumberInt(GearProperties.DURABILITY);
    }


    @Override
    public boolean isBarVisible(@Nonnull ItemStack stack) {
        return GearHelper.isGear(stack) && stack.isDamaged();
    }

    @Override
    public int getBarWidth(@Nonnull ItemStack stack) {
        return GearHelper.getBarWidth(stack);
    }

    @Override
    public int getBarColor(@Nonnull ItemStack stack) {
        return GearHelper.getBarColor(stack);
    }
    @Override
    public boolean isDamageable(@Nonnull ItemStack stack) {
        return GearHelper.isGear(stack) && getMaxDamage(stack) > 0;
    }
    private static void syncMaxDamageComponent(ItemStack stack) {
        int calculatedMax = GearData.getProperties(stack).getNumberInt(GearProperties.DURABILITY);
        int targetMax = Math.max(1, calculatedMax);
        Integer currentComp = stack.get(DataComponents.MAX_DAMAGE);
        if (currentComp == null || currentComp != targetMax) {
            stack.set(DataComponents.MAX_DAMAGE, targetMax);
        }
    }
}