package org.ibeet.builddimension.item;

import com.mojang.logging.LogUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.Level;
import org.ibeet.builddimension.registry.ModDataComponents;
import org.ibeet.builddimension.registry.ModSounds;
import org.ibeet.builddimension.worldgen.BuildDimensions;
import org.slf4j.Logger;

import java.util.List;

/**
 * 建筑维度传送器（遥控器材质）。
 *
 * <p>用法与指路石同一套原版蓄力 API（{@code use → startUsingItem → onUseTick → finishUsingItem}，
 * 32 tick = 1.6 s，{@code UseAnim.BOW} 拉弓动画）：</p>
 * <ul>
 *   <li><b>未绑定</b> + 在非建筑维度使用 → 新造一个建筑维度并绑定，然后传送过去；</li>
 *   <li><b>未绑定</b> + 在建筑维度使用 → 绑定当前这个维度；</li>
 *   <li><b>已绑定</b> → 传送到绑定维度；如果人已经在该维度，蓄力完成后回主世界重生点。</li>
 * </ul>
 */
public class BuildTeleporterItem extends Item {

    private static final Logger LOGGER = LogUtils.getLogger();

    /** 与指路石默认值一致：32 tick = 1.6 s。 */
    public static final int CHARGE_TICKS = 32;

    public BuildTeleporterItem(Properties properties) {
        super(properties);
    }

    @Override
    public int getUseDuration(ItemStack stack, LivingEntity entity) {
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

    /** 砂轮默认只收「可修复/有附魔」的物品；传送器不是耐久物，这里放行，好让砂轮能洗掉绑定。 */
    @Override
    public boolean canGrindstoneRepair(ItemStack stack) {
        return true;
    }

    /**
     * 锻造台「复制 id」：原版锻造台会把模板槽也扣掉 1 个，没法在配方层阻止。
     *
     * <p>所以在结果被取走时（{@code SmithingMenu#onTake} 会调 {@code result.onCraftedBy}）把模板补回来：
     * 只要结果带着 id（只有复制配方会产生这种结果），就再给玩家一个同 id 的传送器。
     * 净效果 = 模板不消耗，基础传送器被替换成带模板 id 的版本。</p>
     */
    @Override
    public void onCraftedBy(ItemStack stack, Level level, Player player) {
        super.onCraftedBy(stack, level, player);
        if (level.isClientSide) {
            return;
        }
        ResourceLocation id = stack.get(ModDataComponents.BOUND_DIMENSION.get());
        if (id == null) {
            return;
        }
        ItemStack returned = new ItemStack(this);
        returned.set(ModDataComponents.BOUND_DIMENSION.get(), id);
        if (!player.getInventory().add(returned)) {
            player.drop(returned, false);
        }
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        // 绑定维度里再使用 = 回主世界重生点（0.1.0 第 3 轮行为调整：原来是「无效果」）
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
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        ResourceLocation bound = stack.get(ModDataComponents.BOUND_DIMENSION.get());
        if (bound == null) {
            tooltip.add(Component.translatable("item.build_dimension.build_teleporter.state_inactive")
                    .withStyle(ChatFormatting.GRAY));
            return;
        }
        boolean here = BuildDimensions.isInBoundDimension(context.level(), bound);
        tooltip.add(Component.translatable(here
                        ? "item.build_dimension.build_teleporter.state_here"
                        : "item.build_dimension.build_teleporter.state_active")
                .withStyle(here ? ChatFormatting.GREEN : ChatFormatting.AQUA));
        tooltip.add(Component.translatable("item.build_dimension.build_teleporter.id",
                        Component.literal(bound.getPath()).withStyle(ChatFormatting.WHITE))
                .withStyle(ChatFormatting.DARK_GRAY));
    }

    private static void apply(ServerPlayer player, ItemStack stack) {
        try {
            applyOrThrow(player, stack);
        } catch (RuntimeException exception) {
            // 建维度/传送失败不能把服务端主线程一起带走；打个标记 + 动作栏提示即可
            LOGGER.error("[build_dimension] teleporter use failed", exception);
            player.displayClientMessage(
                    Component.translatable("item.build_dimension.build_teleporter.failed"), true);
        }
    }

    private static void applyOrThrow(ServerPlayer player, ItemStack stack) {
        MinecraftServer server = player.getServer();
        if (server == null) {
            return;
        }
        ServerLevel current = player.serverLevel();
        ResourceLocation bound = stack.get(ModDataComponents.BOUND_DIMENSION.get());

        if (bound == null) {
            if (BuildDimensions.isBuildDimension(current.dimension())) {
                bind(player, stack, current.dimension().location());
                return;
            }
            ServerLevel created = BuildDimensions.create(server);
            bind(player, stack, created.dimension().location());
            teleport(player, created, BuildDimensions.SPAWN_X + 0.5, BuildDimensions.SPAWN_Y,
                    BuildDimensions.SPAWN_Z + 0.5, 0.0F);
            return;
        }

        ServerLevel target = server.getLevel(ResourceKey.create(Registries.DIMENSION, bound));
        if (target == null) {
            stack.remove(ModDataComponents.BOUND_DIMENSION.get());
            player.displayClientMessage(
                    Component.translatable("item.build_dimension.build_teleporter.missing"), true);
            return;
        }
        if (target == current) {
            // 人已经站在绑定维度里：传送到主世界重生点（床/重生锚；没有则主世界出生点）
            returnToOverworld(player, server);
            return;
        }
        teleport(player, target, BuildDimensions.SPAWN_X + 0.5, BuildDimensions.SPAWN_Y,
                BuildDimensions.SPAWN_Z + 0.5, 0.0F);
    }

    private static void bind(ServerPlayer player, ItemStack stack, ResourceLocation dimension) {
        stack.set(ModDataComponents.BOUND_DIMENSION.get(), dimension);
        player.displayClientMessage(Component.translatable("item.build_dimension.build_teleporter.bound_to",
                Component.literal(dimension.toString())), true);
        player.playNotifySound(ModSounds.BIND.get(), SoundSource.PLAYERS, 0.7F, 1.4F);
    }

    /** 回主世界：优先玩家自己的重生点（床 / 重生锚），没有就用主世界出生点。 */
    private static void returnToOverworld(ServerPlayer player, MinecraftServer server) {
        ServerLevel overworld = server.overworld();
        BlockPos respawn = player.getRespawnPosition();
        ResourceKey<Level> respawnDimension = player.getRespawnDimension();
        if (respawn != null && Level.OVERWORLD.equals(respawnDimension)) {
            teleport(player, overworld, respawn.getX() + 0.5, respawn.getY(), respawn.getZ() + 0.5,
                    player.getRespawnAngle());
            player.displayClientMessage(
                    Component.translatable("item.build_dimension.build_teleporter.returned"), true);
            return;
        }
        BlockPos spawn = overworld.getSharedSpawnPos();
        teleport(player, overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5,
                overworld.getSharedSpawnAngle());
        player.displayClientMessage(
                Component.translatable("item.build_dimension.build_teleporter.returned"), true);
    }

    private static void teleport(ServerPlayer player, ServerLevel target, double x, double y, double z, float yaw) {
        ServerLevel from = player.serverLevel();
        if (from == target) {
            return;
        }
        // 不在这里 getChunk 阻塞等服务端线程：原版 teleportTo 自己会下发 POST_TELEPORT 票并加载落点区块。
        // 之前用 getChunk + 生成器异常 => 服务端线程永久等待，表现就是“卡住”。
        from.sendParticles(ParticleTypes.PORTAL, player.getX(), player.getY() + 0.9, player.getZ(),
                48, 0.4, 0.6, 0.4, 0.08);
        from.playSound(null, player.getX(), player.getY(), player.getZ(),
                ModSounds.TELEPORT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);

        player.teleportTo(target, x, y, z, yaw, 0.0F);

        target.sendParticles(ParticleTypes.PORTAL, x, y + 0.9, z, 64, 0.4, 0.6, 0.4, 0.08);
        target.playSound(null, x, y, z, ModSounds.TELEPORT.get(), SoundSource.PLAYERS, 1.0F, 1.0F);
    }
}
