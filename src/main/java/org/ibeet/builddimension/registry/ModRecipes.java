package org.ibeet.builddimension.registry;

import com.google.gson.JsonObject;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.ForgeRegistryEntry;
import net.minecraftforge.registries.RegistryObject;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.recipe.TeleporterSmithingRecipe;

/**
 * 两个锻造台配方序列化器（无参数，固定实例）—— 1.18.2 版。
 *
 * <p>recipe JSON 只要写 {@code {"type": "build_dimension:teleporter_binding_copy"}} 或
 * {@code {"type": "build_dimension:teleporter_unbind"}}；配方类型仍走
 * {@code RecipeType.SMITHING}，所以锻造台会读到。</p>
 */
public final class ModRecipes {

    public static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS =
            DeferredRegister.create(ForgeRegistries.RECIPE_SERIALIZERS, BuildDimension.MOD_ID);

    public static final RegistryObject<RecipeSerializer<?>> TELEPORTER_BINDING_COPY =
            SERIALIZERS.register("teleporter_binding_copy", () -> new FixedSerializer(TeleporterSmithingRecipe.COPY));

    public static final RegistryObject<RecipeSerializer<?>> TELEPORTER_UNBIND =
            SERIALIZERS.register("teleporter_unbind", () -> new FixedSerializer(TeleporterSmithingRecipe.STRIP));

    private ModRecipes() {
    }

    public static void register(IEventBus modBus) {
        SERIALIZERS.register(modBus);
    }

    /**
     * 没有字段的配方：JSON / 网络两侧都返回同一个固定实例。
     *
     * <p>1.18.2 的 {@code IForgeRegistryEntry} 把 {@code setRegistryName / getRegistryName /
     * getRegistryType} 都声明成抽象方法，所以这里继承 {@link ForgeRegistryEntry} 拿到这三个实现
     * （注册名由 {@code DeferredRegister} 在注册时写入）。</p>
     */
    private static final class FixedSerializer extends ForgeRegistryEntry<RecipeSerializer<?>>
            implements RecipeSerializer<TeleporterSmithingRecipe> {

        private final TeleporterSmithingRecipe recipe;

        private FixedSerializer(TeleporterSmithingRecipe recipe) {
            this.recipe = recipe;
        }

        @Override
        public TeleporterSmithingRecipe fromJson(ResourceLocation id, JsonObject json) {
            return this.recipe;
        }

        @Override
        public TeleporterSmithingRecipe fromNetwork(ResourceLocation id, FriendlyByteBuf buffer) {
            return this.recipe;
        }

        @Override
        public void toNetwork(FriendlyByteBuf buffer, TeleporterSmithingRecipe recipe) {
            // 没有字段要同步
        }
    }
}
