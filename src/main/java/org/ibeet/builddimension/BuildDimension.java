package org.ibeet.builddimension;

import com.mojang.logging.LogUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.GrindstoneEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.ibeet.builddimension.client.ClientItemProperties;
import org.ibeet.builddimension.command.BuildDimensionCommand;
import org.ibeet.builddimension.item.TeleporterBinding;
import org.ibeet.builddimension.registry.ModItems;
import org.ibeet.builddimension.registry.ModRecipes;
import org.ibeet.builddimension.registry.ModSounds;
import org.ibeet.builddimension.registry.ModWorldgen;
import org.slf4j.Logger;

/**
 * 建筑维度（Build Dimension）—— 1.18.2 / Forge 40.3.11。
 *
 * <p>只做组装：注册表、砂轮事件、客户端初始化；阶段与版本差异见 {@code docs/当前状态.md}。</p>
 */
@Mod(BuildDimension.MOD_ID)
public final class BuildDimension {

    public static final String MOD_ID = "build_dimension";

    private static final Logger LOGGER = LogUtils.getLogger();

    public BuildDimension() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        ModWorldgen.register(modBus);
        ModItems.register(modBus);
        ModSounds.register(modBus);
        ModRecipes.register(modBus);

        MinecraftForge.EVENT_BUS.addListener(BuildDimension::onGrindstonePlace);
        MinecraftForge.EVENT_BUS.addListener(BuildDimension::onRegisterCommands);

        // 客户端类只在客户端加载：DistExecutor 保证服务端根本不解析 ClientItemProperties
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> () -> ClientItemProperties.register(modBus));

        LOGGER.info("[build_dimension] v{} loaded", BuildMetadata.MOD_VERSION);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        BuildDimensionCommand.register(event.getDispatcher());
    }

    /**
     * 砂轮：放一个已绑定的传送器 ⇒ 结果变成未激活（去掉绑定标签）。
     *
     * <p>原版砂轮只处理附魔/耐久，不碰 NBT，所以用 Forge 的 {@link GrindstoneEvent.OnPlaceItem}
     * 直接改写输出；XP 清零，避免白嫖经验。</p>
     */
    private static void onGrindstonePlace(GrindstoneEvent.OnPlaceItem event) {
        ItemStack top = event.getTopItem();
        ItemStack bottom = event.getBottomItem();
        // 只接受「一个槽有东西、另一个槽空」：两个槽各放一个会被砂轮一起吃掉，只出一个结果
        if (top.isEmpty() == bottom.isEmpty()) {
            return;
        }
        ItemStack source = top.isEmpty() ? bottom : top;
        if (!source.is(ModItems.BUILD_TELEPORTER.get()) || !TeleporterBinding.has(source)) {
            return;
        }
        event.setOutput(TeleporterBinding.unboundCopy(source));
        event.setXp(0);
    }
}
