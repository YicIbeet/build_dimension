package org.ibeet.builddimension.client;

import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.item.GlintState;
import org.ibeet.builddimension.registry.ModDataComponents;
import org.ibeet.builddimension.registry.ModItems;
import org.ibeet.builddimension.worldgen.BuildDimensions;

/**
 * 传送器的三套材质（原版物品模型 overrides）。
 *
 * <p>谓词 {@code build_dimension:state}：</p>
 * <ul>
 *   <li>{@code 0.0} 未激活（没有绑定组件）；</li>
 *   <li>{@code 0.5} 已绑定，但人不在绑定维度；</li>
 *   <li>{@code 1.0} 已绑定且人就站在绑定维度里（此时再用会回主世界重生点）。</li>
 * </ul>
 *
 * <p>模型里阈值 0.5 / 1.0 两条 override 从前往后匹配、最后命中的生效，所以 1.0 会盖过 0.5；
 * 0.0 没有 override 命中，落回基模型（未激活材质）。</p>
 */
public final class ClientItemProperties {

    /** 模型 overrides 用的谓词名。 */
    public static final ResourceLocation STATE = ResourceLocation.fromNamespaceAndPath(BuildDimension.MOD_ID, "state");

    private ClientItemProperties() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener((FMLClientSetupEvent event) -> event.enqueueWork(() -> {
            ItemProperties.register(ModItems.BUILD_TELEPORTER.get(), STATE, (stack, level, entity, seed) -> {
                ResourceLocation bound = stack.get(ModDataComponents.BOUND_DIMENSION.get());
                if (bound == null) {
                    return 0.0F;
                }
                if (entity != null && BuildDimensions.isInBoundDimension(entity.level(), bound)) {
                    return 1.0F;
                }
                return 0.5F;
            });
            // 附魔光效只在「当前维度」出现（isFoil 拿不到世界，只能借客户端谓词这条路）
            GlintState.install(ClientGlint::inBoundDimension);
        }));
    }
}
