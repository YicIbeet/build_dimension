package org.ibeet.builddimension.registry;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ibeet.builddimension.BuildDimension;

/**
 * 数据组件。
 *
 * <p>只写 {@code persistent(...)}、不覆盖 {@code networkSynchronized(...)}：
 * 1.21.1 的 {@code DataComponentType$Builder#build()} 会用
 * {@code ByteBufCodecs.fromCodecWithRegistries(persistentCodec)} 兜底成网络编码器，
 * 所以绑定信息默认就会同步到客户端（tooltip 要显示绑定的维度 id）。</p>
 */
public final class ModDataComponents {

    public static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, BuildDimension.MOD_ID);

    /** 传送器绑定的维度 id（如 {@code build_dimension:build_3}）；没有这个组件就是未绑定。 */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<ResourceLocation>> BOUND_DIMENSION =
            COMPONENTS.registerComponentType("bound_dimension", builder -> builder.persistent(ResourceLocation.CODEC));

    private ModDataComponents() {
    }

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
