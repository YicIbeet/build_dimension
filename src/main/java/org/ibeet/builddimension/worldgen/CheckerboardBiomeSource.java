package org.ibeet.builddimension.worldgen;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.RegistryFixedCodec;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.util.stream.Stream;

/**
 * 棋盘群系源：群系按**区块**分，不是按方块。
 *
 * <p>规则：{@code (chunkX + chunkZ)} 为偶数 → 亮块，奇数 → 暗块，所以 (0,0) 是亮块；
 * 四邻必然是同一种群系的「另一种」，整张图就是国际象棋棋盘。</p>
 *
 * <p>噪声群系坐标是 quart（4 方块），这里 {@code qx >> 2} 正好拿到区块坐标，
 * 因此一个区块内 4×4 个 quart 全部一样。</p>
 */
public class CheckerboardBiomeSource extends BiomeSource {

    public static final Codec<CheckerboardBiomeSource> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            RegistryFixedCodec.create(Registry.BIOME_REGISTRY).fieldOf("bright").forGetter(source -> source.bright),
            RegistryFixedCodec.create(Registry.BIOME_REGISTRY).fieldOf("dark").forGetter(source -> source.dark)
    ).apply(instance, CheckerboardBiomeSource::new));

    private final Holder<Biome> bright;
    private final Holder<Biome> dark;

    public CheckerboardBiomeSource(Holder<Biome> bright, Holder<Biome> dark) {
        super(Stream.of(bright, dark));
        this.bright = bright;
        this.dark = dark;
    }

    /** (0,0) 是亮块；四邻必为暗块。 */
    public static boolean isBrightChunk(int chunkX, int chunkZ) {
        return Math.floorMod(chunkX + chunkZ, 2) == 0;
    }

    @Override
    protected Codec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    public BiomeSource withSeed(long seed) {
        return this;
    }

    @Override
    public Holder<Biome> getNoiseBiome(int quartX, int quartY, int quartZ, Climate.Sampler sampler) {
        int chunkX = quartX >> 2;
        int chunkZ = quartZ >> 2;
        return isBrightChunk(chunkX, chunkZ) ? this.bright : this.dark;
    }
}
