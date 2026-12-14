package org.ibeet.builddimension.worldgen;

import com.mojang.logging.LogUtils;
import com.mojang.serialization.Lifecycle;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.progress.ChunkProgressListenerFactory;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.border.BorderChangeListener;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.WorldGenSettings;
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.minecraft.world.level.storage.ServerLevelData;
import net.minecraft.world.level.storage.WorldData;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.world.WorldEvent;
import org.ibeet.builddimension.BuildDimension;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.Map;

/**
 * 动态建筑维度的创建 / 记账（1.18.2 版）。
 *
 * <p>1.18.2 的维度表在 {@link WorldGenSettings} 自己手里（不在 {@code RegistryAccess}），
 * {@link MappedRegistry} 又没有 {@code unfreeze()}：只能复制一张新表，注册新 stem 后反射写回
 * {@code dimensions} 字段。建关用 {@link ServerLevel} 的 12 参构造（收
 * {@code Holder<DimensionType>} + {@code ChunkGenerator}）。</p>
 *
 * <p>{@code storageSource} / {@code progressListenerFactory} / {@code levels} 仍是私有字段，
 * 走反射（开发环境按 official 名；运行时 jar 是 SRG 名 {@code f_...}，按名找不到时按字段类型兜底）。
 * 完整版本差异见 {@code docs/当前状态.md} §3；这里只留实现不变量。</p>
 *
 * <p><b>executor 不能走反射，也不能传 {@code server} 本身：</b>
 * 按类型兜底会抓到 {@code IntegratedServer} 里的 {@code Minecraft} 字段（客户端也实现 Executor），
 * 区块保存任务会排到客户端线程；传 {@code server} 又会在 {@code ChunkMap} 构造时自锁
 * （构造器要向 executor 提交任务并 join，server 线程正在构造里）。
 * 用 {@link net.minecraft.Util#backgroundExecutor()}，与 vanilla {@code MinecraftServer.executor}
 * 是同一个后台线程池。</p>
 */
public final class BuildDimensions {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 进入维度时的落点（y=0 是地表，站 y=1）。 */
    public static final int SPAWN_X = 0;
    public static final int SPAWN_Y = 1;
    public static final int SPAWN_Z = 0;

    /** 维度 id：6 位小写字母 + 数字。 */
    public static final int ID_LENGTH = 6;
    private static final String ID_ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789";
    public static final ResourceKey<DimensionType> DIMENSION_TYPE = ResourceKey.create(
            Registry.DIMENSION_TYPE_REGISTRY, new ResourceLocation(BuildDimension.MOD_ID, "build"));

    public static final ResourceKey<Biome> BRIGHT_BIOME = ResourceKey.create(
            Registry.BIOME_REGISTRY, new ResourceLocation(BuildDimension.MOD_ID, "bright"));

    public static final ResourceKey<Biome> DARK_BIOME = ResourceKey.create(
            Registry.BIOME_REGISTRY, new ResourceLocation(BuildDimension.MOD_ID, "dark"));

    private static final Object LOCK = new Object();

    private BuildDimensions() {
    }

    /** 维度键是不是本模组造的建筑维度（6 位 id）。 */
    public static boolean isBuildDimension(ResourceKey<Level> key) {
        ResourceLocation id = key.location();
        if (!id.getNamespace().equals(BuildDimension.MOD_ID)) {
            return false;
        }
        return isId(id.getPath());
    }

    /**
     * 玩家/客户端当前所在维度，是不是 {@code bound} 指的那个维度。
     *
     * <p>用于 tooltip、三态材质与光效：参数 {@code level} 可能为 null（物品栏渲染时没有世界），
     * 这种时候一律按「不在」处理。</p>
     */
    public static boolean isInBoundDimension(Level level, ResourceLocation bound) {
        return level != null && bound != null && level.dimension().location().equals(bound);
    }

    /** 6 位、只含 {@link #ID_ALPHABET} 里的字符（与 {@link #newId} 共用同一个字符集）。 */
    public static boolean isId(String path) {
        if (path.length() != ID_LENGTH) {
            return false;
        }
        for (int i = 0; i < path.length(); i++) {
            if (ID_ALPHABET.indexOf(path.charAt(i)) < 0) {
                return false;
            }
        }
        return true;
    }

    /** 主世界 → 新建筑维度。必须在服务端主线程调用。 */
    public static ServerLevel create(MinecraftServer server) {
        synchronized (LOCK) {
            String id = newId(server);
            ResourceKey<Level> levelKey = ResourceKey.create(Registry.DIMENSION_REGISTRY,
                    new ResourceLocation(BuildDimension.MOD_ID, id));

            RegistryAccess access = server.registryAccess();
            Holder<DimensionType> dimensionType = access.registryOrThrow(Registry.DIMENSION_TYPE_REGISTRY)
                    .getHolderOrThrow(DIMENSION_TYPE);
            Registry<Biome> biomes = access.registryOrThrow(Registry.BIOME_REGISTRY);

            BiomeSource biomeSource = new CheckerboardBiomeSource(
                    biomes.getHolderOrThrow(BRIGHT_BIOME), biomes.getHolderOrThrow(DARK_BIOME));
            ChunkGenerator generator = new BuildChunkGenerator(biomeSource);
            LevelStem stem = new LevelStem(dimensionType, generator);

            registerStem(server, ResourceKey.create(Registry.LEVEL_STEM_REGISTRY, levelKey.location()), stem);

            ServerLevelData levelData = new DerivedLevelData(server.getWorldData(),
                    server.getWorldData().overworldData());

            long seed = BiomeManager.obfuscateSeed(server.getWorldData().worldGenSettings().seed());
            ServerLevel level = new ServerLevel(
                    server,
                    Util.backgroundExecutor(),
                    read(server, "storageSource", LevelStorageSource.LevelStorageAccess.class),
                    levelData,
                    levelKey,
                    dimensionType,
                    read(server, "progressListenerFactory", ChunkProgressListenerFactory.class).create(11),
                    generator,
                    false,
                    seed,
                    java.util.List.of(),
                    false);

            level.setDefaultSpawnPos(new BlockPos(SPAWN_X, SPAWN_Y, SPAWN_Z), 0.0F);

            @SuppressWarnings("unchecked")
            Map<ResourceKey<Level>, ServerLevel> levels = (Map<ResourceKey<Level>, ServerLevel>)
                    (Map<?, ?>) read(server, "levels", Map.class);
            levels.put(levelKey, level);

            server.markWorldsDirty();
            MinecraftForge.EVENT_BUS.post(new WorldEvent.Load(level));
            server.overworld().getWorldBorder().addListener(
                    new BorderChangeListener.DelegateBorderChangeListener(level.getWorldBorder()));
            server.getPlayerList().addWorldborderListener(level);

            LOGGER.info("[build_dimension] created {} (seed {})", levelKey.location(), seed);
            return level;
        }
    }

    /** 随机分配一个还没人用的 6 位 id。 */
    private static String newId(MinecraftServer server) {
        java.util.concurrent.ThreadLocalRandom random = java.util.concurrent.ThreadLocalRandom.current();
        for (int attempt = 0; attempt < 256; attempt++) {
            StringBuilder builder = new StringBuilder(ID_LENGTH);
            for (int i = 0; i < ID_LENGTH; i++) {
                builder.append(ID_ALPHABET.charAt(random.nextInt(ID_ALPHABET.length())));
            }
            String candidate = builder.toString();
            ResourceKey<Level> key = ResourceKey.create(Registry.DIMENSION_REGISTRY,
                    new ResourceLocation(BuildDimension.MOD_ID, candidate));
            if (server.getLevel(key) == null) {
                return candidate;
            }
        }
        throw new IllegalStateException("cannot allocate a free build dimension id");
    }

    /**
     * 把新维度写进 {@code WorldGenSettings} 的维度表。
     *
     * <p>1.18.2 的表是一张**已冻结**的 {@link MappedRegistry}，没有 {@code unfreeze()}：
     * 复制一份未冻结的新表（保留全部旧条目，但跳过同名键），注册新 stem，再用反射写回
     * {@link WorldGenSettings} 的 {@code dimensions} 字段。写回之后：</p>
     * <ul>
     *   <li>{@code createLevels}（下次启动）会遍历这张表建出所有维度；</li>
     *   <li>{@code level.dat} 的 {@code WorldGenSettings} 编码读的就是这张表。</li>
     * </ul>
     */
    private static void registerStem(MinecraftServer server, ResourceKey<LevelStem> key, LevelStem stem) {
        WorldData data = server.getWorldData();
        WorldGenSettings settings = data.worldGenSettings();
        Registry<LevelStem> original = settings.dimensions();

        // 复制原表的 lifecycle（表本身 + 每个条目），不硬编码：复制出来的表语义应与原表一致
        MappedRegistry<LevelStem> fresh = new MappedRegistry<>(Registry.LEVEL_STEM_REGISTRY,
                original.lifecycle(), null);
        for (Map.Entry<ResourceKey<LevelStem>, LevelStem> entry : original.entrySet()) {
            if (entry.getKey().equals(key)) {
                continue;
            }
            fresh.register(entry.getKey(), entry.getValue(), original.lifecycle(entry.getValue()));
        }
        fresh.register(key, stem, Lifecycle.stable());

        Field field = findField(WorldGenSettings.class, "dimensions", Registry.class);
        try {
            field.setAccessible(true);
            field.set(settings, fresh);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("cannot replace WorldGenSettings.dimensions", exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T read(Object target, String name, Class<T> type) {
        Field field = findField(target.getClass(), name, type);
        try {
            field.setAccessible(true);
            Object value = field.get(target);
            if (value == null) {
                throw new IllegalStateException("field " + field.getName() + " is null on " + target.getClass());
            }
            return (T) value;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("cannot read field " + name + " from " + target.getClass(), exception);
        }
    }

    /**
     * 先按官方名找（{@code name}），找不到再按字段类型找。
     *
     * <p>开发环境用 official mappings；运行时 jar 被 reobfuscate 成 SRG 名（{@code f_...}），
     * 所以按名找不到是常态，按类型兜底是动态建维度的必需路径（同类型字段各只有一个）。</p>
     */
    private static Field findField(Class<?> owner, String name, Class<?> fieldType) {
        for (Class<?> current = owner; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 继续往父类找
            }
        }
        for (Class<?> current = owner; current != null; current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (fieldType.isAssignableFrom(field.getType())) {
                    LOGGER.warn("[build_dimension] field '{}' not found on {}, falling back to '{}' ({})",
                            name, owner.getName(), field.getName(), field.getType().getName());
                    return field;
                }
            }
        }
        throw new IllegalStateException("no field named '" + name + "' or of type "
                + fieldType.getName() + " on " + owner.getName());
    }
}
