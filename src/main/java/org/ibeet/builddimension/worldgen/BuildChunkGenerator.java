package org.ibeet.builddimension.worldgen;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * 建筑维度的超平坦生成器。
 *
 * <p>固定层：y=-16 基岩、y=-15..-1 平滑石头、y=0 地表（亮块 = 平滑砂岩，暗块 = 平滑红砂岩）。
 * 不生成结构、矿脉、植被、洞穴；群系只影响 y=0 那一层方块（{@code grass_color} 只影响
 * 玩家自己放的草方块）。</p>
 *
 * <p>地表方块由**区块**决定（与 {@link CheckerboardBiomeSource} 同一判据），所以每个区块
 * 是纯色，边界正好落在区块边界上。</p>
 */
public class BuildChunkGenerator extends ChunkGenerator {

    public static final MapCodec<BuildChunkGenerator> CODEC = RecordCodecBuilder.mapCodec(instance -> instance.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
            ResourceKey.codec(Registries.BIOME).fieldOf("bright_biome").forGetter(generator -> generator.brightBiome)
    ).apply(instance, BuildChunkGenerator::new));

    /** 与 dimension_type JSON 的 min_y 一致。 */
    public static final int MIN_Y = -16;
    /** 与 dimension_type JSON 的 height 一致（-16..271）。 */
    public static final int HEIGHT = 288;
    /** 地表那一层。 */
    public static final int SURFACE_Y = 0;

    /** 只用于 level.dat 的 {@code bright_biome} 字段（旧存档 / 前向兼容）；地表判定固定走棋盘。 */
    private final ResourceKey<Biome> brightBiome;

    public BuildChunkGenerator(BiomeSource biomeSource, ResourceKey<Biome> brightBiome) {
        super(biomeSource);
        this.brightBiome = brightBiome;
    }

    @Override
    protected MapCodec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomeManager,
                             StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {
        // 没有洞穴/峡谷
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        // 方块在 fillFromNoise 里一次铺完
    }

    @Override
    public void spawnOriginalMobs(WorldGenRegion region) {
        // 无怪
    }

    @Override
    public int getGenDepth() {
        return HEIGHT;
    }

    @Override
    public int getSeaLevel() {
        return SURFACE_Y;
    }

    @Override
    public int getMinY() {
        return MIN_Y;
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Blender blender, RandomState random, StructureManager structures,
                                                        ChunkAccess chunk) {
        ChunkPos pos = chunk.getPos();
        BlockState bedrock = Blocks.BEDROCK.defaultBlockState();
        BlockState stone = Blocks.SMOOTH_STONE.defaultBlockState();
        BlockState surface = surfaceFor(pos.x, pos.z);

        int minY = chunk.getMinBuildHeight();
        Heightmap surfaceMap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.WORLD_SURFACE_WG);
        Heightmap floorMap = chunk.getOrCreateHeightmapUnprimed(Heightmap.Types.OCEAN_FLOOR_WG);
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();

        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = pos.getMinBlockX() + dx;
                int z = pos.getMinBlockZ() + dz;
                chunk.setBlockState(cursor.set(x, minY, z), bedrock, false);
                for (int y = minY + 1; y < SURFACE_Y; y++) {
                    chunk.setBlockState(cursor.set(x, y, z), stone, false);
                }
                chunk.setBlockState(cursor.set(x, SURFACE_Y, z), surface, false);
                // Heightmap 的 x/z 是**区块内局部坐标**（0..15），y 才是绝对坐标
                surfaceMap.update(dx, SURFACE_Y, dz, surface);
                floorMap.update(dx, SURFACE_Y, dz, surface);
            }
        }
        return CompletableFuture.completedFuture(chunk);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        // 地表上方一格就是「可站立高度」
        return SURFACE_Y + 1;
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        int minY = level.getMinBuildHeight();
        BlockState[] states = new BlockState[level.getHeight()];
        BlockState surface = surfaceFor(Math.floorDiv(x, 16), Math.floorDiv(z, 16));
        for (int i = 0; i < states.length; i++) {
            int y = minY + i;
            if (y < minY + 1) {
                states[i] = Blocks.BEDROCK.defaultBlockState();
            } else if (y < SURFACE_Y) {
                states[i] = Blocks.SMOOTH_STONE.defaultBlockState();
            } else if (y == SURFACE_Y) {
                states[i] = surface;
            } else {
                states[i] = Blocks.AIR.defaultBlockState();
            }
        }
        return new NoiseColumn(minY, states);
    }

    @Override
    public void addDebugScreenInfo(List<String> info, RandomState random, BlockPos pos) {
        info.add("build_dimension superflat (bedrock@-16, surface@0)");
    }

    /** 地表方块只看区块坐标（与 {@link CheckerboardBiomeSource} 同一判据）。 */
    private static BlockState surfaceFor(int chunkX, int chunkZ) {
        return CheckerboardBiomeSource.isBrightChunk(chunkX, chunkZ)
                ? Blocks.SMOOTH_SANDSTONE.defaultBlockState()
                : Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState();
    }
}
