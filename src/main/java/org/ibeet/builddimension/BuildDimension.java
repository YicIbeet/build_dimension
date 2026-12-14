package org.ibeet.builddimension;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.GrindstoneEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.ibeet.builddimension.client.ClientItemProperties;
import org.ibeet.builddimension.command.BuildDimensionCommand;
import org.ibeet.builddimension.registry.ModDataComponents;
import org.ibeet.builddimension.registry.ModItems;
import org.ibeet.builddimension.registry.ModRecipes;
import org.ibeet.builddimension.registry.ModSounds;
import org.ibeet.builddimension.registry.ModWorldgen;
import org.slf4j.Logger;

/**
 * 建筑维度（Build Dimension）。
 *
 * <p>超平坦建筑画布：y=-16 基岩、y=-15..-1 平滑石头、y=0 地表；地表按区块棋盘分
 * 亮块（平滑砂岩）/ 暗块（平滑红砂岩）。建筑范围 -16..271，固定白天、无怪、无结构。</p>
 *
 * <p>维度不是数据包里的固定维度，而是「用传送器现场造」：每次未绑定的传送器在非建筑维度使用，
 * 就注册一个新的 {@code build_dimension:build_N} 并绑定（机制取证见
 * {@code research/报告/实用世界-重复维度机制.md}）。</p>
 *
 * <p>天气：所有维度共用 `level.dat` 的天气状态，{@code DerivedLevelData} 的 setter 是空实现，
 * 所以本模组不写天气。为了让建筑维度恒为「晴天中午」，两个 mixin 把天气挡在外面：
 * {@code ServerLevelWeatherMixin} 跳过建筑维度的天气循环（不发任何天气包），
 * {@code LevelWeatherMixin} 把 {@code getRainLevel/getThunderLevel} 压成 0（客户端天光/雾色/
 * 雨声、服务端判定都读这两个 getter）。另外两个群系都是 {@code has_precipitation: false}，
 * 雨雪粒子和雷击本身也不会出现；维度类型用 {@code fixed_time: 6000} 固定太阳角度。</p>
 */
@Mod(BuildDimension.MOD_ID)
public final class BuildDimension {

    public static final String MOD_ID = "build_dimension";

    private static final Logger LOGGER = LogUtils.getLogger();

    public BuildDimension(IEventBus modBus) {
        ModWorldgen.register(modBus);
        ModDataComponents.register(modBus);
        ModItems.register(modBus);
        ModSounds.register(modBus);
        ModRecipes.register(modBus);

        modBus.addListener(BuildDimension::addCreativeTabItems);
        NeoForge.EVENT_BUS.addListener(BuildDimension::onGrindstonePlace);
        NeoForge.EVENT_BUS.addListener(BuildDimension::onRegisterCommands);

        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientItemProperties.register(modBus);
        }

        LOGGER.info("[build_dimension] v{} loaded — superflat checkerboard worlds + remote-control teleporter",
                BuildMetadata.MOD_VERSION);
    }

    private static void addCreativeTabItems(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(new ItemStack(ModItems.BUILD_TELEPORTER.get()),
                    CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
        }
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        BuildDimensionCommand.register(event.getDispatcher());
    }

    /**
     * 砂轮：放一个已绑定的传送器 ⇒ 结果变成未激活（去掉 {@code bound_dimension} 组件）。
     *
     * <p>原版砂轮只处理附魔/耐久，不碰组件，所以用 NeoForge 的 {@link GrindstoneEvent.OnPlaceItem}
     * 直接改写输出；XP 清零，避免白嫖经验。</p>
     */
    private static void onGrindstonePlace(GrindstoneEvent.OnPlaceItem event) {
        ItemStack top = event.getTopItem();
        ItemStack bottom = event.getBottomItem();
        // 只接受「一个槽有东西、另一个槽空」：两个槽各放一个会被砂轮一起吃掉，只出一个结果
        if (top.isEmpty() == bottom.isEmpty()) {
            return;
        }
        ItemStack source = boundTeleporter(top.isEmpty() ? bottom : top);
        if (source == null) {
            return;
        }
        ItemStack result = source.copy();
        result.setCount(1);
        result.remove(ModDataComponents.BOUND_DIMENSION.get());
        event.setOutput(result);
        event.setXp(0);
    }

    private static ItemStack boundTeleporter(ItemStack stack) {
        if (stack.is(ModItems.BUILD_TELEPORTER.get())
                && stack.has(ModDataComponents.BOUND_DIMENSION.get())) {
            return stack;
        }
        return null;
    }
}
