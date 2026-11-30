package net.lelanto.sgaddon.shuriken.crafting;

import net.lelanto.sgaddon.shuriken.init.SgAddonRecipes;
import net.lelanto.sgaddon.shuriken.item.SgShurikenBladeItem;
import net.minecraft.core.NonNullList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.silentchaos512.gear.crafting.recipe.ShapelessCompoundPartRecipe;
import net.silentchaos512.gear.gear.material.MaterialInstance;

import java.util.ArrayList;
import java.util.List;

public class ShurikenBladeCompoundRecipe extends ShapelessCompoundPartRecipe {

    public ShurikenBladeCompoundRecipe(
            Recipe.CommonInfo commonInfo,
            CraftingRecipe.CraftingBookInfo bookInfo,
            ItemStackTemplate result,
            List<Ingredient> ingredients) {
        super(commonInfo, bookInfo, result, ingredients);
    }

    @Override
    @SuppressWarnings("unchecked")
    public RecipeSerializer<ShapelessCompoundPartRecipe> getSerializer() {
        return (RecipeSerializer<ShapelessCompoundPartRecipe>) (RecipeSerializer<?>) SgAddonRecipes.SHURIKEN_BLADE_COMPOUND.get();
    }

    @Override
    public boolean matches(CraftingInput inv, Level level) {
        if (!super.matches(inv, level)) {
            return false;
        }

        List<MaterialInstance> materials = collectMaterials(inv);
        if (materials.isEmpty()) {
            return false;
        }

        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.isEmpty() && SgShurikenBladeItem.isCraftedBlade(stack)) {
                return false;
            }
        }

        return true;
    }

    @Override
    public ItemStack assemble(CraftingInput inv) {
        List<MaterialInstance> materials = collectMaterials(inv);
        if (materials.isEmpty()) {
            return ItemStack.EMPTY;
        }
        return super.assemble(inv);
    }

    @Override
    public NonNullList<ItemStack> getRemainingItems(CraftingInput inv) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(inv.size(), ItemStack.EMPTY);

        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) {
                continue;
            }

            // Se l'item ha un crafting remainder (es. blueprint/template), lo preserva;
            // i materiali (come il lingotto) non hanno remainder e vengono consumati.
            var remainderTemplate = stack.getCraftingRemainder();
            if (remainderTemplate != null) {
                ItemStack remainder = remainderTemplate.create();
                if (!remainder.isEmpty()) {
                    remaining.set(i, remainder);
                }
            }
        }

        return remaining;
    }

    private static List<MaterialInstance> collectMaterials(CraftingInput inv) {
        List<MaterialInstance> materials = new ArrayList<>();

        for (int i = 0; i < inv.size(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty() || SgShurikenBladeItem.isCraftedBlade(stack)) {
                continue;
            }

            ItemStack single = stack.copy();
            single.setCount(1);

            MaterialInstance material = MaterialInstance.from(single);
            if (material != null) {
                materials.add(material);
            }
        }

        return materials;
    }
}