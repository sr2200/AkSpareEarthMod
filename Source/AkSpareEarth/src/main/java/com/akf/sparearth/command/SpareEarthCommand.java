package com.akf.sparearth.command;

import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.DimensionSettings;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.player.EntryResult;
import com.akf.sparearth.player.EntrySource;
import com.akf.sparearth.player.LeaveReason;
import com.akf.sparearth.player.StayTimer;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import com.akf.sparearth.world.TerrainPresets;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/**
 * /akspareearth コマンド（基本設計 10章）。本 Mod のコマンドは ak で始め、別名は付けない。
 * 資源ネザー・資源エンドを対象にするときは、サブコマンドのあとに nether・end を付ける（enter nether・reset end など）。
 */
public final class SpareEarthCommand {
	public static final String ROOT = "akspareearth";
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private SpareEarthCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(ROOT)
				.then(Commands.literal("enter")
						.requires(SpareEarthPermissions.require(s -> SpareEarthPermissions.canEnter(s, ConfigManager.get().enterPermissionLevel)))
						.executes(ctx -> enter(ctx, ResourceDimension.OVERWORLD))
						.then(Commands.literal(ResourceDimension.NETHER.commandName())
								.executes(ctx -> enter(ctx, ResourceDimension.NETHER)))
						.then(Commands.literal(ResourceDimension.END.commandName())
								.executes(ctx -> enter(ctx, ResourceDimension.END))))
				.then(Commands.literal("leave")
						.executes(SpareEarthCommand::leave))
				.then(Commands.literal("info")
						.executes(ctx -> info(ctx, null))
						.then(Commands.literal(ResourceDimension.NETHER.commandName())
								.executes(ctx -> info(ctx, ResourceDimension.NETHER)))
						.then(Commands.literal(ResourceDimension.END.commandName())
								.executes(ctx -> info(ctx, ResourceDimension.END))))
				.then(withDimensions(Commands.literal("reset").requires(SpareEarthPermissions.require(SpareEarthPermissions::isAdmin)),
						SpareEarthCommand::resetNode))
				.then(withDimensions(Commands.literal("name").requires(SpareEarthPermissions.require(SpareEarthPermissions::isAdmin)),
						SpareEarthCommand::nameNode))
				.then(withDimensions(Commands.literal("lifetime").requires(SpareEarthPermissions.require(SpareEarthPermissions::isAdmin)),
						SpareEarthCommand::lifetimeNode))
				.then(withDimensions(Commands.literal("stay").requires(SpareEarthPermissions.require(SpareEarthPermissions::isAdmin)),
						SpareEarthCommand::stayNode))
				.then(Commands.literal("reload")
						.requires(SpareEarthPermissions.require(SpareEarthPermissions::isAdmin))
						.executes(SpareEarthCommand::reload)));
	}

	private interface NodeBuilder {
		void build(LiteralArgumentBuilder<CommandSourceStack> node, ResourceDimension dimension);
	}

	/**
	 * 同じ形の引数を、資源ワールド用（そのまま）と、資源ネザー・資源エンド用（nether・end のあと）に付ける。
	 * nether・end は引数（シード値・名前）より先に調べられる（Brigadier は一致する固定の言葉を優先する）。
	 */
	private static LiteralArgumentBuilder<CommandSourceStack> withDimensions(LiteralArgumentBuilder<CommandSourceStack> node,
																			 NodeBuilder builder) {
		for (ResourceDimension d : ResourceDimension.values()) {
			if (d == ResourceDimension.OVERWORLD) {
				builder.build(node, d);
				continue;
			}
			LiteralArgumentBuilder<CommandSourceStack> sub = Commands.literal(d.commandName());
			builder.build(sub, d);
			node.then(sub);
		}
		return node;
	}

	private static void resetNode(LiteralArgumentBuilder<CommandSourceStack> node, ResourceDimension d) {
		node.executes(ctx -> reset(ctx, d, null))
				.then(Commands.literal("cancel")
						.executes(ctx -> resetCancel(ctx, d)))
				.then(Commands.argument("seed", LongArgument.longArg())
						.executes(ctx -> reset(ctx, d, LongArgument.getLong(ctx, "seed"))));
	}

	private static void nameNode(LiteralArgumentBuilder<CommandSourceStack> node, ResourceDimension d) {
		node.executes(ctx -> rename(ctx, d, null))
				.then(Commands.argument("name", StringArgument.greedyString())
						.executes(ctx -> rename(ctx, d, StringArgument.getString(ctx, "name"))));
	}

	private static void lifetimeNode(LiteralArgumentBuilder<CommandSourceStack> node, ResourceDimension d) {
		node.then(Commands.literal("default")
						.executes(ctx -> lifetime(ctx, d, null)))
				.then(Commands.argument("minutes", LongArgument.longArg(1, 525600))
						.executes(ctx -> lifetime(ctx, d, LongArgument.getLong(ctx, "minutes"))));
	}

	private static void stayNode(LiteralArgumentBuilder<CommandSourceStack> node, ResourceDimension d) {
		node.then(Commands.argument("player", EntityArgument.player())
				.then(Commands.argument("minutes", LongArgument.longArg(-1440, 1440))
						.executes(ctx -> stay(ctx, d))));
	}

	private static ResourceWorldManager manager(CommandSourceStack source, ResourceDimension dimension) {
		return ResourceWorldManager.get(source.getServer(), dimension);
	}

	private static int enter(CommandContext<CommandSourceStack> ctx, ResourceDimension dimension) {
		ServerPlayer player = ctx.getSource().getPlayer();
		ResourceWorldManager manager = manager(ctx.getSource(), dimension);
		if (player == null || manager == null) {
			ctx.getSource().sendFailure(Messages.playerOnly());
			return 0;
		}
		return manager.entryService().enter(player, EntrySource.COMMAND) == EntryResult.OK ? 1 : 0;
	}

	/** いる次元（資源ワールド・資源ネザー）から戻る。 */
	private static int leave(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		if (player == null) {
			ctx.getSource().sendFailure(Messages.playerOnly());
			return 0;
		}
		ResourceWorldManager manager = ResourceWorldManager.of(player.level());
		if (manager == null || !manager.entryService().leave(player, LeaveReason.COMMAND)) {
			ctx.getSource().sendFailure(Messages.notInside(Messages.genericWorldName(ResourceDimension.OVERWORLD)));
			return 0;
		}
		return 1;
	}

	/**
	 * @param requested 指定された次元。null なら、資源ネザー・資源エンドの中で実行したときはその次元、それ以外は資源ワールド
	 */
	private static int info(CommandContext<CommandSourceStack> ctx, ResourceDimension requested) {
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = source.getPlayer();
		ResourceDimension dimension = requested;
		if (dimension == null) {
			ResourceDimension inside = player != null ? ResourceDimension.of(player.level()) : null;
			dimension = inside != null ? inside : ResourceDimension.OVERWORLD;
		}
		ResourceWorldManager manager = manager(source, dimension);
		if (manager == null) {
			return 0;
		}
		ResourceWorldState state = manager.state();
		DimensionSettings settings = manager.settings();

		Component name = manager.displayName();
		source.sendSuccess(() -> Messages.infoHeader(name), false);
		if (!settings.enabled()) {
			source.sendSuccess(() -> Messages.disabled(manager.genericName()), false);
		}
		if (state.status == WorldStatus.NONE) {
			source.sendSuccess(() -> Messages.infoNone(state.generation), false);
		} else {
			Component status = Messages.infoStatus(state.status.getSerializedName());
			source.sendSuccess(() -> Messages.infoGeneration(state.generation, status), false);
			source.sendSuccess(() -> Messages.infoCreatedAt(formatTime(state.createdAt)), false);
			if (dimension == ResourceDimension.OVERWORLD) {
				Component terrain = TerrainPresets.displayName(state.terrainPreset);
				source.sendSuccess(() -> Messages.infoTerrain(terrain), false);
				source.sendSuccess(() -> Messages.infoTheme(Messages.themeName(state.theme())), false);
			}
			source.sendSuccess(() -> Messages.infoNextDelete(nextDeletion(manager, settings)), false);
			ServerLevel level = manager.level();
			int count = level != null ? level.players().size() : 0;
			source.sendSuccess(() -> Messages.infoPlayers(count), false);
			if (SpareEarthPermissions.isAdmin(source)) {
				source.sendSuccess(() -> Messages.infoSeed(state.seed), false);
			}
		}

		if (player != null && manager.level() != null && player.level() == manager.level()) {
			if (settings.stayLimitMinutes() <= 0 || StayTimer.isExempt(player)) {
				source.sendSuccess(Messages::infoStayUnlimited, false);
			} else {
				long remaining = manager.stayTimer().remainingMs(player);
				if (remaining >= 0) {
					String text = Messages.formatDuration((remaining + 999) / 1000);
					source.sendSuccess(() -> Messages.infoStayRemaining(text), false);
				}
			}
		}
		return 1;
	}

	private static Component nextDeletion(ResourceWorldManager manager, DimensionSettings settings) {
		return switch (manager.timing()) {
			case ON_EMPTY -> Messages.infoWhenEmpty(settings.emptyGraceSeconds());
			case ON_SERVER_STOP -> Messages.infoWhenStop();
			case MANUAL -> Messages.infoManual();
			case INTERVAL, DAILY -> Component.literal(formatTime(manager.state().deleteAt));
		};
	}

	private static String formatTime(long epochMillis) {
		if (epochMillis <= 0) {
			return "-";
		}
		return DATE_TIME.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
	}

	/** 状態ごとの reset の動き（基本設計 10章）。 */
	private static int reset(CommandContext<CommandSourceStack> ctx, ResourceDimension dimension, Long seed) {
		CommandSourceStack source = ctx.getSource();
		ResourceWorldManager manager = manager(source, dimension);
		if (manager == null) {
			return 0;
		}
		ResourceWorldState state = manager.state();
		if (seed != null) {
			state.nextSeed = seed;
			state.setDirty();
		}
		switch (state.status) {
			case NONE -> {
				if (seed == null) {
					source.sendFailure(Messages.resetNoWorld(manager.genericName()));
					return 0;
				}
				source.sendSuccess(() -> Messages.nextSeedSet(seed), true);
				DimensionSettings settings = manager.settings();
				if (settings.enabled() && settings.regenerateImmediately()) {
					manager.ensureCreated();
				}
				return 1;
			}
			case DELETING -> {
				if (seed == null) {
					source.sendFailure(Messages.resetDeleting(manager.displayName()));
					return 0;
				}
				source.sendSuccess(() -> Messages.nextSeedSet(seed), true);
				return 1;
			}
			default -> {
				Component name = manager.displayName();
				source.sendSuccess(() -> Messages.resetStarted(name), true);
				if (seed != null) {
					source.sendSuccess(() -> Messages.nextSeedSet(seed), true);
				}
				manager.startDeletion();
				return 1;
			}
		}
	}

	private static int resetCancel(CommandContext<CommandSourceStack> ctx, ResourceDimension dimension) {
		ResourceWorldManager manager = manager(ctx.getSource(), dimension);
		if (manager == null || !manager.cancelPendingDeletion()) {
			ctx.getSource().sendFailure(Messages.resetCancelNothing());
			return 0;
		}
		manager.broadcast(Messages.resetCancelled(manager.displayName()));
		return 1;
	}

	/** 今の世代に名前を付ける。name が null なら設定の書式（worldName・netherWorldName・endWorldName）に戻す（基本設計 10章）。 */
	private static int rename(CommandContext<CommandSourceStack> ctx, ResourceDimension dimension, String name) {
		CommandSourceStack source = ctx.getSource();
		ResourceWorldManager manager = manager(source, dimension);
		if (manager == null) {
			return 0;
		}
		if (name != null && !SpareEarthConfig.isValidWorldName(name)) {
			source.sendFailure(Messages.renameTooLong(SpareEarthConfig.WORLD_NAME_MAX_LENGTH));
			return 0;
		}
		if (!manager.rename(name)) {
			source.sendFailure(manager.status() == WorldStatus.DELETING
					? Messages.resetDeleting(manager.displayName())
					: Messages.resetNoWorld(manager.genericName()));
			return 0;
		}
		if (name != null) {
			String trimmed = name.trim();
			source.sendSuccess(() -> Messages.renamed(trimmed), true);
		} else {
			Component current = manager.displayName();
			source.sendSuccess(() -> Messages.renameCleared(current), true);
		}
		return 1;
	}

	/** 今の世代を、今から minutes 分後に消すことにする。null なら設定どおりに戻す（基本設計 7.2）。 */
	private static int lifetime(CommandContext<CommandSourceStack> ctx, ResourceDimension dimension, Long minutes) {
		CommandSourceStack source = ctx.getSource();
		ResourceWorldManager manager = manager(source, dimension);
		if (manager == null) {
			return 0;
		}
		if (!manager.setExpiry(minutes == null ? null : System.currentTimeMillis() + minutes * 60_000L)) {
			source.sendFailure(manager.status() == WorldStatus.DELETING
					? Messages.resetDeleting(manager.displayName())
					: Messages.resetNoWorld(manager.genericName()));
			return 0;
		}
		Component name = manager.displayName();
		if (minutes == null) {
			source.sendSuccess(() -> Messages.lifetimeCleared(name), true);
		} else {
			String time = formatTime(manager.state().deleteAt);
			source.sendSuccess(() -> Messages.lifetimeSet(name, time), true);
		}
		return 1;
	}

	/** 今の世代の滞在時間を、その人だけ延ばす・縮める（基本設計 8.6）。 */
	private static int stay(CommandContext<CommandSourceStack> ctx, ResourceDimension dimension) throws CommandSyntaxException {
		CommandSourceStack source = ctx.getSource();
		ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
		ResourceWorldManager manager = manager(source, dimension);
		if (manager == null || !manager.stayTimer().extend(player, LongArgument.getLong(ctx, "minutes") * 60_000L)) {
			source.sendFailure(Messages.stayNotLimited(Messages.nameOf(dimension)));
			return 0;
		}
		String left = Messages.formatDuration((Math.max(0, manager.stayTimer().availableMs(player)) + 999) / 1000);
		source.sendSuccess(() -> Messages.stayExtended(player.getDisplayName(), manager.displayName(), left), true);
		return 1;
	}

	private static int reload(CommandContext<CommandSourceStack> ctx) {
		SpareEarthConfig old = ConfigManager.get().copy();
		boolean ok = ConfigManager.load();
		MinecraftServer server = ctx.getSource().getServer();
		ResourceWorldManager.configReloadedAll(server, old);
		if (ok) {
			ctx.getSource().sendSuccess(Messages::reloaded, true);
			String preset = ConfigManager.get().terrainPreset;
			if (TerrainPresets.check(server.registryAccess(), preset) != null) {
				// 作るときに標準の地形にする（TerrainPresets.resolve）。先に知らせておく
				ctx.getSource().sendFailure(Messages.terrainUnusable(preset));
			}
			return 1;
		}
		ctx.getSource().sendFailure(Messages.reloadFailed());
		return 0;
	}
}
