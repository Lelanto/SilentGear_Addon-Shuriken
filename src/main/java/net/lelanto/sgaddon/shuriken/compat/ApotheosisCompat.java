package net.lelanto.sgaddon.shuriken.compat;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.player.Player;

import javax.annotation.Nullable;
import java.util.Optional;

/**
 * Ponte con Apotheosis / Apothic Attributes.
 * <p>
 * Non importa nessuna classe di Apotheosis: gli attributi vengono cercati per id nel registro,
 * quindi la mod funziona identica anche se Apotheosis non e' installato.
 */
public final class ApotheosisCompat {

    public static final ResourceLocation DRAW_SPEED_ID =
            ResourceLocation.fromNamespaceAndPath("apothic_attributes", "draw_speed");

    @Nullable
    private static Holder<Attribute> drawSpeed;
    private static boolean drawSpeedResolved;

    private ApotheosisCompat() {}

    @Nullable
    private static Holder<Attribute> drawSpeed() {
        if (!drawSpeedResolved) {
            Optional<Holder.Reference<Attribute>> holder = BuiltInRegistries.ATTRIBUTE.getHolder(DRAW_SPEED_ID);
            drawSpeed = holder.orElse(null);
            drawSpeedResolved = true;
        }
        return drawSpeed;
    }

    /**
     * Riduce il cooldown di lancio in base all'attributo "Draw Speed" (1.0 = invariato,
     * 1.5 = 50% piu' veloce). Se Apothic Attributes non c'e', restituisce il cooldown originale.
     */
    public static int applyDrawSpeed(Player player, int baseCooldown, int minCooldown) {
        Holder<Attribute> attribute = drawSpeed();
        if (attribute == null) {
            return baseCooldown;
        }

        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) {
            return baseCooldown;
        }

        double speed = instance.getValue();
        if (speed <= 0.0D || speed == 1.0D) {
            return baseCooldown;
        }

        return Math.max(minCooldown, (int) Math.round(baseCooldown / speed));
    }
}
