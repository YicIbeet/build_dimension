package org.ibeet.builddimension.item;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.network.chat.TranslatableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.ibeet.builddimension.registry.ModSounds;
import org.ibeet.builddimension.worldgen.BuildDimensions;
import org.slf4j.Logger;

import java.util.List;

/**
 * 建筑维度传送器（遥控器材质）—— 1.18.2 版。
 *
 * <p>用法与指路石同一套原版蓄力 API（{@code use → startUsingItem → onUseTick → finishUsingItem}，
 * 32 tick = 1.6 s，{@code UseAnim.BOW} 拉弓动画）：</p>
 * <ul>
 *   <li><b>未绑定</b> + 在非建筑维度使用 → 新造一个建筑维度并绑定，然后传送过去；</li>
 *   <li><b>未绑定</b> + 在建筑维度使用 → 绑定当前这个维度；</li>
 *   <li><b>已绑定</b> → 传送到绑定维度；如果人已经在该维度，蓄力完成后回主世界重生点。</li>
 * </ul>
 *
 * <p>1.18.2 没有数据组件，绑定信息走物品 NBT（{@link TeleporterBinding}）；
 * 完整版本差异见 {@code docs/当前状态.md} §3。</p>
 */
public class BuildTeleporterItem extends Item {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 与指路石默认值一致：32 tick = 1.6 s。 */
    public static final int CHARGE_TICKS = 32;

    /** 未绑定。 */
    public static final int STATE_INACTIVE = 0;
    /** 已绑定，但人不在绑定维度。 */
    public static final int STATE_BOUND = 1;
    /** 已绑定，且人就在绑定维度里（再用会回主世界重生点）。 */
    public static final int STATE_CURRENT = 2;

    public BuildTeleporterItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack) {
        return CHARGE_TICKS;
    }

    @Override
    public UseAnim getUseAnimation(ItemStack stack) {
        return UseAnim.BOW;
    }

    /** 只有「当前维度」（人在自己绑定的维度里）才发光；判断在客户端做，服务端恒 false。 */
    @Override
    public boolean isFoil(ItemStack stack) {
        return GlintState.glint(stack);
    }

    /** 创造栏「工具与实用物品」页。1.18.2 是覆写 {@code fillItemCategory}，不是 NeoForge 的事件。 */
    @Override
    public void fillItemCategory(CreativeModeTab tab, NonNullList<ItemStack> items) {
        if (tab == CreativeModeTab.TAB_TOOLS) {
            items.add(new ItemStack(this));
        }
    }

    /**
     * 锻造台「复制 id」时把作为模板的那件传送器补回来。
     *
     * <p>1.18.2 的锻造台只有 base + addition 两槽，没有独立的模板槽：复制配方拿 addition
     * 当模板，原版锻造台会把两个槽各扣 1 个。这里在结果被取走时（{@code SmithingMenu} 会调
     * {@code result.onCraftedBy}）把模板补回给玩家，净效果 = 模板不消耗，与 1.21 版一致。</p>
     */
    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        super.onCraftedBy(stack, level, player);
        if (level.isClientSide) {
            return;
        }
        ResourceLocation id = TeleporterBinding.get(stack);
        if (id == null) {
            return;
        }
        ItemStack returned = new ItemStack(this);
        TeleporterBinding.set(returned, id);
        if (!player.getInventory().add(returned)) {
            player.drop(returned, false);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        player.startUsingItem(hand);
        return InteractionResultHolder.consume(stack);
    }

    @Override
    public void onUseTick(Level level, LivingEntity living, ItemStack stack, int remainingUseDuration) {
        if (!level.isClientSide) {
            return;
        }
        int elapsed = CHARGE_TICKS - remainingUseDuration;
        if (elapsed <= 0 || elapsed % 5 != 0) {
            return;
        }
        double radius = 0.7;
        double baseAngle = elapsed * 0.55;
        for (int i = 0; i < 4; i++) {
            double angle = baseAngle + i * (Math.PI / 2.0);
            level.addParticle(ParticleTypes.PORTAL,
                    living.getX() + Math.cos(angle) * radius,
                    living.getY() + 0.5 + i * 0.15,
                    living.getZ() + Math.sin(angle) * radius,
                    0.0, 0.02, 0.0);
        }
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (!level.isClientSide && entity instanceof ServerPlayer player) {
            apply(player, stack);
        }
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation bound = TeleporterBinding.get(stack);
        int mode = state(bound, level);
        if (mode == STATE_INACTIVE) {
            tooltip.add(new TranslatableComponent("item.build_dimension.build_teleporter.state_inactive")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        if (mode == STATE_CURRENT) {
            tooltip.add(new TranslatableComponent("item.build_dimension.build_teleporter.state_here")
                    .withStyle(ChatFormatting.GREEN));
        } else {
            tooltip.add(new TranslatableComponent("item.build_dimension.build_teleporter.state_active")
                    .withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(new TranslatableComponent("item.build_dimension.build_teleporter.id",
                        new TextComponent(bound.getPath()).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    /**
     * 绑定维度的三态：{@link #STATE_INACTIVE} / {@link #STATE_BOUND} / {@link #STATE_CURRENT}。
     *
     * <p>tooltip、模型谓词、附魔光效共用这一个判定，不再各自写一遍
     * 「有没有绑定 + 人在不在绑定维度」。{@code level} 可能为 null（GUI 渲染时没有世界），
     * 按「不在」处理。</p>
     */
    public static int state(ItemStack stack, Level level) {
        return state(TeleporterBinding.get(stack), level);
    }

    private static int state(ResourceLocation bound, Level level) {
        if (bound == null) {
            return STATE_INACTIVE;
        }
        return BuildDimensions.isInBoundDimension(level, bound) ? STATE_CURRENT : STATE_BOUND;
    }

    private static void apply(ServerPlayer player, ItemStack stack) {
        try {
            applyOrThrow(player, stack);
        } catch (RuntimeException exception) {
            // 建维度/传送失败不能把服务端主线程一起带走；打个标记 + 动作栏提示即可
            LOGGER.error("[build_dimension] teleporter use failed", exception);
            player.displayClientMessage(
                    new TranslatableComponent("item.build_dimension.build_teleporter.failed"), true);
        }
    }

    private static void applyOrThrow(ServerPlayer player, ItemStack stack) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerLevel current = player.getLevel();
        ResourceLocation bound = TeleporterBinding.get(stack);

        if (bound == null) {
            if (BuildDimensions.isBuildDimension(current.dimension())) {
                bind(player, stack, current.dimension().location());
                return;
            }
            ServerLevel created = BuildDimensions.create(server);
            bind(player, stack, created.dimension().location());
            teleportToSpawn(player, created);
            return;
        }

        ServerLevel target = server.getLevel(ResourceKey.create(Registry.DIMENSION_REGISTRY, bound));
        if (target == null) {
            TeleporterBinding.clear(stack);
            player.displayClientMessage(
                    new TranslatableComponent("item.build_dimension.build_teleporter.missing"), true);
            return;
        }
        if (target == current) {
            // 人已经站在绑定维度里：传送到主世界重生点（床/重生锚；没有则主世界出生点）
            returnToOverworld(player, server);
            return;
        }
        teleportToSpawn(player, target);
    }

    private static void bind(ServerPlayer player, ItemStack stack, ResourceLocation dimension) {
        TeleporterBinding.set(stack, dimension);
        player.displayClientMessage(new TranslatableComponent("item.build_dimension.build_teleporter.bound_to",
                new TextComponent(dimension.toString())), true);
        player.playNotifySound(ModSounds.BIND.get(), SoundSource.PLAYERS, 0.7F, 1.4F);
    }

    /** 回主世界：优先玩家自己的重生点（床 / 重生锚），没有就用主世界出生点。 */
    private static void returnToOverworld(ServerPlayer player, MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        BlockPos respawn = player.getRespawnPosition();
        BlockPos target;
        float yaw;
        if (respawn != null && Level.OVERWORLD.equals(player.getRespawnDimension())) {
            target = respawn;
            yaw = player.getRespawnAngle();
        } else {
            target = overworld.getSharedSpawnPos();
            yaw = overworld.getSharedSpawnAngle();
        }
        teleport(player, overworld, target.getX() + 0.5, target.getY(), target.getZ() + 0.5, yaw);
        player.displayClientMessage(
                new TranslatableComponent("item.build_dimension.build_teleporter.returned"), true);
    }

    /** 传送到建筑维度的固定落点 (0.5, 1, 0.5)。 */
    private static void teleportToSpawn(ServerPlayer player, ServerLevel target) {
        teleport(player, target, BuildDimensions.SPAWN_X + 0.5, BuildDimensions.SPAWN_Y,
                BuildDimensions.SPAWN_Z + 0.5, 0.0F);
    }

    private static void teleport(ServerPlayer player, ServerLevel target, double x, double y, double z, float yaw) {
        ServerLevel from = player.getLevel();
        if (from == target) {
            return;
        }
        // 不在这里 getChunk 阻塞等服务端线程：原版 teleportTo 自己会下发 POST_TELEPORT 票并加载落点区块。
        from.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 0.9, player.getZ(),
                48, 0.4, 0.6, 0.4, 0.08);
        from.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.TELEPORT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);

        player.teleportTo(target, x, y, z, yaw, 0.0F);

        target.sendParticles(ParticleTypes.PORTAL, x, y + 0.9, z, 64, 0.4, 0.6, 0.4, 0.08);
        target.playSound(null, x, y, z, ModSounds.TELEPORT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
