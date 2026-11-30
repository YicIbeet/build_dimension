package org.ibeet.builddimension.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.recipe.TeleporterSmithingRecipe;

/**
 * 两个锻造台配方序列化器（无参数，固定实例）。
 *
 * <p>recipe JSON 只要写 {@code {"type": "build_dimension:teleporter_binding_copy"}} 或
 * {@code {"type": "build_dimension:teleporter_unbind"}}；配方类型仍走
 * {@code RecipeType.SMITHING}（{@link TeleporterSmithingRecipe} 的默认实现），所以锻造台会读到。</p>
 */
public final class ModRecipes {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(Registries.RECIPE_SERIALIZER, BuildDimension.MOD_ID);

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<TeleporterSmithingRecipe>> TELEPORTER_BINDING_COPY =
            SERIALIZERS.register("teleporter_binding_copy", () -> new FixedSerializer(TeleporterSmithingRecipe.COPY));

    public static final DeferredHolder<RecipeSerializer<?>, RecipeSerializer<TeleporterSmithingRecipe>> TELEPORTER_UNBIND =
            SERIALIZERS.register("teleporter_unbind", () -> new FixedSerializer(TeleporterSmithingRecipe.STRIP));

    private ModRecipes() {
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }

    /** 没有字段的配方：codec 与 stream codec 都是常量。 */
    private record FixedSerializer(TeleporterSmithingRecipe recipe) implements RecipeSerializer<TeleporterSmithingRecipe> {

        @Override
        public MapCodec<TeleporterSmithingRecipe> codec() {
            return MapCodec.unit(this.recipe);
        }

        @Override
        public StreamCodec<RegistryFriendlyByteBuf, TeleporterSmithingRecipe> streamCodec() {
            return StreamCodec.unit(this.recipe);
        }
    }
}
