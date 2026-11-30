package net.lelanto.sgaddon.shuriken.item;

import net.lelanto.sgaddon.shuriken.entity.SgShurikenEntity;
import net.lelanto.sgaddon.shuriken.init.SgShurikenEntityTypes;
import net.lelanto.sgaddon.shuriken.init.SgShurikenGearTypes;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.silentchaos512.gear.api.item.GearItem;
import net.silentchaos512.gear.api.item.GearType;
import net.silentchaos512.gear.setup.gear.GearProperties;
import net.silentchaos512.gear.util.GearData;
import net.silentchaos512.gear.util.GearHelper;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nonnull;
import java.util.function.Consumer;

public class SgShurikenItem extends Item implements GearItem {

    private static final int THROW_COOLDOWN = 10;
    private static final int MIN_THROW_COOLDOWN = 2;
    private static final int QUICK_CHARGE_TICKS_PER_LEVEL = 2;
    private static final float BASE_VELOCITY = 2.5f;
    private static final float BASE_INACCURACY = 0.3f;

    public SgShurikenItem(Item.Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        int cooldown = computeThrowCooldown(stack, level);

        if (GearHelper.isBroken(stack)) {
            player.getCooldowns().addCooldown(stack, cooldown);
            return InteractionResult.FAIL;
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

            level.playSound(
                    null,
                    player.getX(), player.getY(), player.getZ(),
                    SoundEvents.SNOWBALL_THROW,
                    net.minecraft.sounds.SoundSource.PLAYERS,
                    0.5f,
                    0.4f / (level.getRandom().nextFloat() * 0.4f + 0.8f)
            );

            if (!player.hasInfiniteMaterials()) {
                GearHelper.damageItem(stack, 1, player, slot -> {});
                syncMaxDamageComponent(stack);

                int beforeDmg = stack.getDamageValue();
                int maxDmg = getMaxDamage(stack);
                boolean hasMaxComp = stack.has(DataComponents.MAX_DAMAGE);
                Integer compVal = stack.get(DataComponents.MAX_DAMAGE);

                stack.hurtAndBreak(1, serverLevel, player, item -> {});
            }
        }

        player.awardStat(Stats.ITEM_USED.get(this));
        player.getCooldowns().addCooldown(stack, cooldown);

        return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.CONSUME;
    }

    private static int computeThrowCooldown(ItemStack stack, Level level) {
        int quickCharge = enchantmentLevel(stack, level, Enchantments.QUICK_CHARGE);
        return Math.max(MIN_THROW_COOLDOWN, THROW_COOLDOWN - quickCharge * QUICK_CHARGE_TICKS_PER_LEVEL);
    }

    private static boolean hasInfinity(ItemStack stack, Level level) {
        return enchantmentLevel(stack, level, Enchantments.INFINITY) > 0;
    }

    private static int enchantmentLevel(ItemStack stack, Level level, net.minecraft.resources.ResourceKey<Enchantment> key) {
        Holder<Enchantment> holder = level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(key);
        return EnchantmentHelper.getItemEnchantmentLevel(holder, stack);
    }

    @Override
    public void appendHoverText(
            @NotNull ItemStack stack,
            @NotNull TooltipContext context,
            @NotNull TooltipDisplay display,
            @NotNull Consumer<Component> tooltip,
            @NotNull TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);

        if (GearHelper.isGear(stack)) {
            var registries = context.registries();
            float throwDamage = registries != null
                    ? ShurikenDamage.computeThrowDamageWithEnchants(stack, getGearType(), registries)
                    : ShurikenDamage.computeThrowDamage(stack, getGearType());
            tooltip.accept(Component.translatable(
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
}
