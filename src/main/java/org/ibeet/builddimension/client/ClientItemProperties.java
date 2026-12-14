package org.ibeet.builddimension.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.item.BuildTeleporterItem;
import org.ibeet.builddimension.item.GlintState;
import org.ibeet.builddimension.registry.ModItems;

/**
 * 传送器的三套材质（原版物品模型 overrides）—— 1.18.2 版。
 *
 * <p>谓词 {@code build_dimension:state}：</p>
 * <ul>
 *   <li>{@code 0.0} 未激活（没有绑定标签）；</li>
 *   <li>{@code 0.5} 已绑定，但人不在绑定维度；</li>
 *   <li>{@code 1.0} 已绑定且人就站在绑定维度里（此时再用会回主世界重生点）。</li>
 * </ul>
 *
 * <p>模型里阈值 0.5 / 1.0 两条 override 从前往后匹配、最后命中的生效，所以 1.0 会盖过 0.5；
 * 0.0 没有 override 命中，落回基模型（未激活材质）。</p>
 */
public final class ClientItemProperties {

    /** 模型 overrides 用的谓词名。 */
    public static final ResourceLocation STATE = new ResourceLocation(BuildDimension.MOD_ID, "state");

    private ClientItemProperties() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ClientItemProperties::onClientSetup);
    }

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            ItemProperties.register(ModItems.BUILD_TELEPORTER.get(), STATE, (stack, level, entity, seed) -> {
                // 背包/快捷栏槽位会带本地玩家；物品展示框、配方书 ghost 这类 UI 两者都是 null
                Level context = level;
                if (context == null && entity != null) {
                    context = entity.level;
                }
                if (context == null) {
                    Player player = Minecraft.getInstance().player;
                    context = player == null ? null : player.level;
                }
                return BuildTeleporterItem.state(stack, context) * 0.5F;
            });
            // 附魔光效只在「当前维度」出现（isFoil 拿不到世界，只能借客户端谓词这条路）
            GlintState.install(stack -> {
                Player player = Minecraft.getInstance().player;
                return player != null && BuildTeleporterItem.state(stack, player.level)
                        == BuildTeleporterItem.STATE_CURRENT;
            });
        });
    }
}
