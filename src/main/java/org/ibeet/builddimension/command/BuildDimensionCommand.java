package org.ibeet.builddimension.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import org.ibeet.builddimension.BuildDimension;
import org.ibeet.builddimension.worldgen.BuildDimensions;

import java.util.ArrayList;
import java.util.List;

/**
 * 建筑维度命令（1.21.1）。
 *
 * <p>根命令要求命令权限 2：单人世界 = 作弊打开（房主 4 级），专用服 = OP 2 级及以上，
 * 控制台 4 级。作弊关闭时命令不可用；不要用 {@code isAllowCommands} 做根门，否则会禁掉专用服 OP。</p>
 *
 * <ul>
 *   <li>{@code /builddim new} —— 造一个新建筑维度并传送过去；</li>
 *   <li>{@code /builddim list} —— 列出当前所有建筑维度（控制台也可用）；</li>
 *   <li>{@code /builddim goto <id>} —— 传送到已存在的建筑维度。</li>
 * </ul>
 */
public final class BuildDimensionCommand {

    private BuildDimensionCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("builddim")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("new").executes(context -> create(context.getSource())))
                .then(Commands.literal("list").executes(context -> list(context.getSource())))
                .then(Commands.literal("goto").executes(context -> list(context.getSource()))
                        .then(Commands.argument("id", StringArgumentType.word())
                                .suggests((context, builder) -> {
                                    for (ResourceKey<Level> key
                                            : buildDimensions(context.getSource().getServer())) {
                                        builder.suggest(key.location().getPath());
                                    }
                                    return builder.buildFuture();
                                })
                                .executes(context -> goTo(context.getSource(),
                                        StringArgumentType.getString(context, "id"))))));
    }

    private static int create(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ServerLevel level = BuildDimensions.create(source.getServer());
        player.teleportTo(level,
                BuildDimensions.SPAWN_X + 0.5, BuildDimensions.SPAWN_Y, BuildDimensions.SPAWN_Z + 0.5, 0.0F, 0.0F);
        // 反馈参数必须能进 TranslationArgument（String/数字/布尔/Component）；
        // 直接传 ResourceLocation 会在发包（system_chat）时编码失败，客户端掉线。
        source.sendSuccess(() -> Component.translatable("command.build_dimension.created",
                level.dimension().location().toString()), true);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        MinecraftServer server = source.getServer();
        List<String> names = new ArrayList<>();
        for (ResourceKey<Level> key : buildDimensions(server)) {
            names.add(key.location().toString());
        }
        source.sendSuccess(() -> Component.translatable("command.build_dimension.listed",
                names.size(), String.join(", ", names)), false);
        return names.size();
    }

    private static List<ResourceKey<Level>> buildDimensions(MinecraftServer server) {
        List<ResourceKey<Level>> keys = new ArrayList<>();
        for (ResourceKey<Level> key : server.levelKeys()) {
            if (BuildDimensions.isBuildDimension(key)) {
                keys.add(key);
            }
        }
        return keys;
    }

    private static int goTo(CommandSourceStack source, String id) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ResourceKey<Level> key = ResourceKey.create(Registries.DIMENSION,
                ResourceLocation.fromNamespaceAndPath(BuildDimension.MOD_ID, id));
        ServerLevel level = source.getServer().getLevel(key);
        if (level == null) {
            source.sendFailure(Component.translatable("command.build_dimension.missing", id));
            return 0;
        }
        player.teleportTo(level,
                BuildDimensions.SPAWN_X + 0.5, BuildDimensions.SPAWN_Y, BuildDimensions.SPAWN_Z + 0.5, 0.0F, 0.0F);
        source.sendSuccess(() -> Component.translatable("command.build_dimension.teleported",
                key.location().toString()), true);
        return 1;
    }
}
