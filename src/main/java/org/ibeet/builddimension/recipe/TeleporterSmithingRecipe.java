package org.ibeet.builddimension.recipe;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.UpgradeRecipe;
import net.minecraft.world.level.Level;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.item.TeleporterBinding;
import org.ibeet.builddimension.registry.ModItems;
import org.ibeet.builddimension.registry.ModRecipes;

/**
 * 锻造台上的两种「改绑定」操作（1.18.2 两槽版）。
 *
 * <p>1.18.2 的锻造台只有 base（槽 0）+ addition（槽 1），没有独立的模板槽，
 * 所以口径改成：</p>
 * <ul>
 *   <li>{@link #COPY}：base = 任意传送器，addition = <b>已绑定</b>的传送器 ⇒ 结果的 id 变成
 *       addition 的 id；</li>
 *   <li>{@link #STRIP}：base = <b>已绑定</b>的传送器，addition 留空 ⇒ 结果变成未激活。</li>
 * </ul>
 *
 * <p>两个配方用「addition 是否为空」区分，匹配条件互斥。addition 被原版锻造台扣掉 1 个，
 * 由 {@code BuildTeleporterItem#onCraftedBy} 在取走结果时补回，净效果 = 模板不消耗。</p>
 *
 * <p><b>为什么继承 {@link UpgradeRecipe}：</b>1.18.2 的 {@code SmithingMenu} 把配方表硬转成
 * {@code List<UpgradeRecipe>}（元素处 checkcast），自写一个只实现 {@code Recipe<Container>}
 * 的类会在锻造台里 ClassCastException。UpgradeRecipe 的构造参数只是占位，匹配与产物全部覆写。</p>
 */
public final class TeleporterSmithingRecipe extends UpgradeRecipe {

    public static final TeleporterSmithingRecipe COPY = new TeleporterSmithingRecipe(false);
    public static final TeleporterSmithingRecipe STRIP = new TeleporterSmithingRecipe(true);

    private final boolean strip;

    private TeleporterSmithingRecipe(boolean strip) {
        // 父类的三个配方字段只是占位：matches / assemble / getResultItem 都覆写了，
        // 这里也刻意不碰 ModItems，避免类初始化早于物品注册。
        super(new ResourceLocation(BuildDimension.MOD_ID, strip ? "teleporter_unbind" : "teleporter_binding_copy"),
                Ingredient.EMPTY, Ingredient.EMPTY, ItemStack.EMPTY);
        this.strip = strip;
    }

    @Override
    public boolean matches(Container container, Level level) {
        ItemStack base = container.getItem(0);
        if (!base.is(ModItems.BUILD_TELEPORTER.get())) {
            return false;
        }
        ItemStack addition = container.getItem(1);
        if (this.strip) {
            return addition.isEmpty() && TeleporterBinding.has(base);
        }
        return addition.is(ModItems.BUILD_TELEPORTER.get()) && TeleporterBinding.has(addition);
    }

    @Override
    public ItemStack assemble(Container container) {
        ItemStack base = container.getItem(0);
        if (this.strip) {
            return TeleporterBinding.unboundCopy(base);
        }
        ItemStack result = base.copy();
        result.setCount(1);
        TeleporterBinding.set(result, TeleporterBinding.get(container.getItem(1)));
        return result;
    }

    @Override
    public ItemStack getResultItem() {
        return new ItemStack(ModItems.BUILD_TELEPORTER.get());
    }

    @Override
    public RecipeSerializer<?> getSerializer() {
        return this.strip ? ModRecipes.TELEPORTER_UNBIND.get() : ModRecipes.TELEPORTER_BINDING_COPY.get();
    }

    @Override
    public RecipeType<?> getType() {
        return RecipeType.SMITHING;
    }

    @Override
    public boolean isSpecial() {
        // 不让配方书/配方列表把它当成「可展示的配方」去缓存
        return true;
    }
}
