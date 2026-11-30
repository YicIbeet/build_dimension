package org.ibeet.builddimension.worldgen;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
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
import net.minecraft.world.level.storage.DerivedLevelData;
import net.minecraft.world.level.storage.LevelStorageSource;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.slf4j.Logger;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

/**
 * 动态建筑维度的创建/记账。
 *
 * <p>机制与「实用世界」1.1.8 同款（取证见
 * {@code research/报告/实用世界-重复维度机制.md}）：</p>
 * <ol>
 *   <li>分配下一个编号 {@code build_dimension:build_N}（N = 现有最大 + 1）；</li>
 *   <li>从维度类型注册表拿 {@code build_dimension:build} 的 holder，组一个 {@link LevelStem}；</li>
 *   <li>把 {@code LEVEL_STEM} 注册表复制成新的未冻结 {@link MappedRegistry}，注册新 stem 后
 *       替换 {@code RegistryAccess.ImmutableRegistryAccess.registries} 里那一层 —— 这样
 *       {@code MinecraftServer.createLevels} 与存档序列化（{@code WorldGenSettings.encode}）都能看到它；</li>
 *   <li>{@code new ServerLevel(...)}，种子用主世界的（与所有实例一致）；</li>
 *   <li>挂进 {@code forgeGetWorldMap()}、{@code markWorldsDirty()}、发 {@link LevelEvent.Load}。</li>
 * </ol>
 *
 * <p>第 3/4 步要碰的 {@code registries} / {@code executor} / {@code storageSource} /
 * {@code progressListenerFactory} 在 1.21.1 都是私有字段；本模组用反射读写，所以
 * <b>不需要 accesstransformer.cfg</b>（离线构建的 joined jar 没有应用 AT，反射是唯一稳的走法）。</p>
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
    /** 0.1.0 第一版的编号前缀，兼容旧存档里的 {@code build_1}。 */
    private static final String LEGACY_PREFIX = "build_";


    public static final ResourceKey<DimensionType> DIMENSION_TYPE = ResourceKey.create(
            Registries.DIMENSION_TYPE, ResourceLocation.fromNamespaceAndPath("build_dimension", "build"));

    public static final ResourceKey<Biome> BRIGHT_BIOME = ResourceKey.create(
            Registries.BIOME, ResourceLocation.fromNamespaceAndPath("build_dimension", "bright"));

    public static final ResourceKey<Biome> DARK_BIOME = ResourceKey.create(
            Registries.BIOME, ResourceLocation.fromNamespaceAndPath("build_dimension", "dark"));

    private static final Object LOCK = new Object();

    private BuildDimensions() {
    }

    /** 维度键是不是本模组造的建筑维度（新 id 六位；旧存档的 {@code build_N} 也认）。 */
    public static boolean isBuildDimension(ResourceKey<Level> key) {
        ResourceLocation id = key.location();
        if (!id.getNamespace().equals("build_dimension")) {
            return false;
        }
        String path = id.getPath();
        return isId(path) || path.startsWith(LEGACY_PREFIX);
    }

    /** 6 位、只含小写字母与数字。 */
    public static boolean isId(String path) {
        if (path.length() != ID_LENGTH) {
            return false;
        }
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            boolean lower = c >= 'a' && c <= 'z';
            boolean digit = c >= '0' && c <= '9';
            if (!lower && !digit) {
                return false;
            }
        }
        return true;
    }

    /** 给定维度是不是绑定的那个维度（tooltip / 模型谓词 / 光效共用；null 安全）。 */
    public static boolean isInBoundDimension(Level level, ResourceLocation bound) {
        return level != null && bound != null && level.dimension().location().equals(bound);
    }

    /** 主世界 → 新建筑维度。必须在服务端主线程调用。 */
    @SuppressWarnings("deprecation") // 1.21.1 给 ServerLevel 构造器打了 @Deprecated，但动态建维度没有公开替代
    public static ServerLevel create(MinecraftServer server) {
        synchronized (LOCK) {
            String id = newId(server);
            ResourceKey<Level> levelKey = ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.fromNamespaceAndPath("build_dimension", id));

            RegistryAccess.Frozen access = server.registryAccess();
            Holder<DimensionType> dimensionType = access.registryOrThrow(Registries.DIMENSION_TYPE)
                    .getHolderOrThrow(DIMENSION_TYPE);
            Registry<Biome> biomes = access.registryOrThrow(Registries.BIOME);

            BiomeSource biomeSource = new CheckerboardBiomeSource(
                    biomes.getHolderOrThrow(BRIGHT_BIOME), biomes.getHolderOrThrow(DARK_BIOME));
            ChunkGenerator generator = new BuildChunkGenerator(biomeSource, BRIGHT_BIOME);
            LevelStem stem = new LevelStem(dimensionType, generator);

            registerStem(server, ResourceKey.create(Registries.LEVEL_STEM, levelKey.location()), stem);

            DerivedLevelData levelData = new DerivedLevelData(server.getWorldData(),
                    server.getWorldData().overworldData());

            long seed = BiomeManager.obfuscateSeed(server.getWorldData().worldGenOptions().seed());
            ServerLevel level = new ServerLevel(
                    server,
                    read(server, "executor", Executor.class),
                    read(server, "storageSource", LevelStorageSource.LevelStorageAccess.class),
                    levelData,
                    levelKey,
                    stem,
                    read(server, "progressListenerFactory", ChunkProgressListenerFactory.class).create(11),
                    false,
                    seed,
                    List.of(),
                    false,
                    null);

            level.setDefaultSpawnPos(new net.minecraft.core.BlockPos(SPAWN_X, SPAWN_Y, SPAWN_Z), 0.0F);

            server.forgeGetWorldMap().put(levelKey, level);
            server.markWorldsDirty();
            NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
            server.overworld().getWorldBorder().addListener(
                    new BorderChangeListener.DelegateBorderChangeListener(level.getWorldBorder()));
            server.getPlayerList().addWorldborderListener(level);

            LOGGER.info("[build_dimension] created {}", levelKey.location());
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
            ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.fromNamespaceAndPath("build_dimension", candidate));
            if (server.getLevel(key) == null) {
                return candidate;
            }
        }
        throw new IllegalStateException("cannot allocate a free build dimension id");
    }

    /**
     * 把新维度写进 {@code LEVEL_STEM} 注册表。
     *
     * <p>不能直接 {@code register}：合成注册表在启动时就冻结了。这里照「实用世界」的做法，
     * 复制一份未冻结的 {@link MappedRegistry}（保留全部旧条目），注册新 stem，再把
     * {@code ImmutableRegistryAccess.registries} 里对应的那一层换掉。</p>
     */
    @SuppressWarnings("unchecked")
    private static void registerStem(MinecraftServer server, ResourceKey<LevelStem> key, LevelStem stem) {
        RegistryAccess.Frozen frozen = server.registryAccess();
        if (!(frozen instanceof RegistryAccess.ImmutableRegistryAccess immutable)) {
            throw new IllegalStateException("unexpected RegistryAccess implementation: " + frozen.getClass());
        }
        try {
            Field field = findField(immutable.getClass(), "registries");
            field.setAccessible(true);
            Map<ResourceKey<? extends Registry<?>>, Registry<?>> original =
                    (Map<ResourceKey<? extends Registry<?>>, Registry<?>>) field.get(immutable);
            Map<ResourceKey<? extends Registry<?>>, Registry<?>> copy = new HashMap<>(original);

            MappedRegistry<LevelStem> old = (MappedRegistry<LevelStem>) copy.get(Registries.LEVEL_STEM);
            MappedRegistry<LevelStem> fresh = new MappedRegistry<>(Registries.LEVEL_STEM,
                    old.registryLifecycle(), false);
            for (Map.Entry<ResourceKey<LevelStem>, LevelStem> entry : old.entrySet()) {
                fresh.register(entry.getKey(), entry.getValue(), RegistrationInfo.BUILT_IN);
            }
            fresh.register(key, stem, RegistrationInfo.BUILT_IN);
            copy.put(Registries.LEVEL_STEM, fresh);
            field.set(immutable, copy);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("cannot register level stem " + key.location(), exception);
        }
    }

    @SuppressWarnings("unchecked")
    private static <T> T read(Object target, String name, Class<T> type) {
        try {
            Field field = findField(target.getClass(), name);
            field.setAccessible(true);
            Object value = field.get(target);
            if (value == null) {
                throw new IllegalStateException("field " + name + " is null on " + target.getClass());
            }
            return (T) value;
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("cannot read MinecraftServer." + name, exception);
        }
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> current = type; current != null; current = current.getSuperclass()) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // 继续往父类找
            }
        }
        throw new NoSuchFieldException(name);
    }
}
