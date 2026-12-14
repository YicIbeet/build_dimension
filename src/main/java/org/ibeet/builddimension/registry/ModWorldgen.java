package org.ibeet.builddimension.registry;

import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.worldgen.BuildChunkGenerator;
import org.ibeet.builddimension.worldgen.CheckerboardBiomeSource;

/**
 * 世界生成编解码器注册（1.18.2）。
 *
 * <p>1.18.2 的生成器 / 群系源注册是<b>裸注册表</b>：{@code Registry.CHUNK_GENERATOR} /
 * {@code Registry.BIOME_SOURCE} 里放的是 {@code Codec}（不是 1.21 的 {@code MapCodec} +
 * {@code DeferredRegister}）。动态维度必须能被写进 {@code level.dat}，所以这两个 Codec
 * 必须在服务器启动前注册好。</p>
 */
public final class ModWorldgen {

    private ModWorldgen() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(ModWorldgen::commonSetup);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        Registry.register(Registry.CHUNK_GENERATOR,
                new ResourceLocation(BuildDimension.MOD_ID, "build"), BuildChunkGenerator.CODEC);
        Registry.register(Registry.BIOME_SOURCE,
                new ResourceLocation(BuildDimension.MOD_ID, "checkerboard"), CheckerboardBiomeSource.CODEC);
    }
}
