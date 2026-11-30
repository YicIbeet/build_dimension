package org.ibeet.builddimension.registry;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.worldgen.BuildChunkGenerator;
import org.ibeet.builddimension.worldgen.CheckerboardBiomeSource;

/**
 * 世界生成编解码器注册。
 *
 * <p>动态维度必须能被写进 {@code level.dat}（{@code WorldGenSettings.encode} 会编码
 * {@code LevelStem} → 生成器 → 群系源），所以这两个 Codec 必须注册在
 * {@code Registries.CHUNK_GENERATOR} / {@code Registries.BIOME_SOURCE} 里。</p>
 */
public final class ModWorldgen {

    public static final DeferredRegister<MapCodec<? extends ChunkGenerator>> CHUNK_GENERATORS =
            DeferredRegister.create(Registries.CHUNK_GENERATOR, BuildDimension.MOD_ID);

    public static final DeferredRegister<MapCodec<? extends BiomeSource>> BIOME_SOURCES =
            DeferredRegister.create(Registries.BIOME_SOURCE, BuildDimension.MOD_ID);

    private ModWorldgen() {
    }

    public static void register(IEventBus modBus) {
        CHUNK_GENERATORS.register("build", () -> BuildChunkGenerator.CODEC);
        BIOME_SOURCES.register("checkerboard", () -> CheckerboardBiomeSource.CODEC);
        CHUNK_GENERATORS.register(modBus);
        BIOME_SOURCES.register(modBus);
    }
}
