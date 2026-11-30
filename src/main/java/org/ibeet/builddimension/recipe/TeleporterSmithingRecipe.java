package org.ibeet.builddimension.recipe;

import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.SmithingRecipe;
import net.minecraft.world.item.crafting.SmithingRecipeInput;
import net.minecraft.world.level.Level;
import org.ibeet.builddimension.registry.ModDataComponents;
import org.ibeet.builddimension.registry.ModItems;
import org.ibeet.builddimension.registry.ModRecipes;

/**
 * 锻造台上的两种「改绑定」操作。
 *
 * <ul>
 *   <li>{@link #COPY}：模板槽放**已绑定**的传送器，基础槽放任意传送器 ⇒ 结果的 id 变成模板的 id
 *       （模板不消耗，符合「模板不消耗」的要求）；</li>
 *   <li>{@link #STRIP}：模板槽留空，基础槽放**已绑定**的传送器 ⇒ 结果变成未激活。</li>
 * </ul>
 *
 * <p>两个配方用「模板槽是否为空」区分，匹配条件互斥，不会出现两个配方同时命中的歧义。
 * 附魔台槽（addition）不参与匹配，可以空着。</p>
 */
public final class TeleporterSmithingRecipe implements SmithingRecipe {

    public static final TeleporterSmithingRecipe COPY = new TeleporterSmithingRecipe(false);
    public static final TeleporterSmithingRecipe STRIP = new TeleporterSmithingRecipe(true);

    private final boolean strip;

    private TeleporterSmithingRecipe(boolean strip) {
        this.strip = strip;
    }

    @Override
    public boolean matches(SmithingRecipeInput input, Level level) {
        // 附魔台槽（addition）必须空着：否则玩家能再塞一个传送器，被锻造台白白扣掉
        if (!input.addition().isEmpty()) {
            return false;
        }
        ItemStack base = input.base();
        if (!base.is(ModItems.BUILD_TELEPORTER.get())) {
            return false;
        }
        if (this.strip) {
            return input.template().isEmpty() && isBound(base);
        }
        ItemStack template = input.template();
        return template.is(ModItems.BUILD_TELEPORTER.get()) && isBound(template);
    }

    @Override
    public ItemStack assemble(SmithingRecipeInput input, HolderLookup.Provider registries) {
        ItemStack result = input.base().copy();
        result.setCount(1);
        if (this.strip) {
            result.remove(ModDataComponents.BOUND_DIMENSION.get());
        } else {
            ResourceLocation id = input.template().get(ModDataComponents.BOUND_DIMENSION.get());
            result.set(ModDataComponents.BOUND_DIMENSION.get(), id);
        }
        return result;
    }

    @Override
    public ItemStack getResultItem(HolderLookup.Provider registries) {
        return new ItemStack(ModItems.BUILD_TELEPORTER.get());
    }

    @Override
    public boolean isTemplateIngredient(ItemStack stack) {
        if (this.strip) {
            return stack.isEmpty();
        }
        return stack.is(ModItems.BUILD_TELEPORTER.get()) && isBound(stack);
    }

    @Override
    public boolean isBaseIngredient(ItemStack stack) {
        return stack.is(ModItems.BUILD_TELEPORTER.get());
    }

    @Override
    public boolean isAdditionIngredient(ItemStack stack) {
        return true;
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return this.strip ? ModRecipes.TELEPORTER_UNBIND.get() : ModRecipes.TELEPORTER_BINDING_COPY.get();
    }

    private static boolean isBound(ItemStack stack) {
        return stack.has(ModDataComponents.BOUND_DIMENSION.get());
    }
}
