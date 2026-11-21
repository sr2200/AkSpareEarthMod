package com.akf.sparearth.command;

import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.ResourceWorldState;
import com.akf.sparearth.data.WorldStatus;
import com.akf.sparearth.player.EntryResult;
import com.akf.sparearth.player.EntrySource;
import com.akf.sparearth.player.LeaveReason;
import com.akf.sparearth.player.StayTimer;
import com.akf.sparearth.text.Messages;
import com.akf.sparearth.world.ResourceWorldManager;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

/** /akspareearth コマンド（基本設計 10章）。本 Mod のコマンドは ak で始め、別名は付けない。 */
public final class SpareEarthCommand {
	public static final String ROOT = "akspareearth";
	private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

	private SpareEarthCommand() {
	}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(ROOT)
				.then(Commands.literal("enter")
						.requires(s -> SpareEarthPermissions.canEnter(s, ConfigManager.get().enterPermissionLevel))
						.executes(SpareEarthCommand::enter))
				.then(Commands.literal("leave")
						.executes(SpareEarthCommand::leave))
				.then(Commands.literal("info")
						.executes(SpareEarthCommand::info))
				.then(Commands.literal("reset")
						.requires(SpareEarthPermissions::isAdmin)
						.executes(ctx -> reset(ctx, null))
						.then(Commands.literal("cancel")
								.executes(SpareEarthCommand::resetCancel))
						.then(Commands.argument("seed", LongArgumentType.longArg())
								.executes(ctx -> reset(ctx, LongArgumentType.getLong(ctx, "seed")))))
				.then(Commands.literal("name")
						.requires(SpareEarthPermissions::isAdmin)
						.executes(ctx -> rename(ctx, null))
						.then(Commands.argument("name", StringArgumentType.greedyString())
								.executes(ctx -> rename(ctx, StringArgumentType.getString(ctx, "name")))))
				.then(Commands.literal("reload")
						.requires(SpareEarthPermissions::isAdmin)
						.executes(SpareEarthCommand::reload)));
	}

	private static ResourceWorldManager manager(CommandSourceStack source) {
		return ResourceWorldManager.get(source.getServer());
	}

	private static int enter(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		ResourceWorldManager manager = manager(ctx.getSource());
		if (player == null || manager == null) {
			ctx.getSource().sendFailure(Messages.playerOnly());
			return 0;
		}
		return manager.entryService().enter(player, EntrySource.COMMAND) == EntryResult.OK ? 1 : 0;
	}

	private static int leave(CommandContext<CommandSourceStack> ctx) {
		ServerPlayer player = ctx.getSource().getPlayer();
		ResourceWorldManager manager = manager(ctx.getSource());
		if (player == null || manager == null) {
			ctx.getSource().sendFailure(Messages.playerOnly());
			return 0;
		}
		if (!manager.entryService().leave(player, LeaveReason.COMMAND)) {
			ctx.getSource().sendFailure(Messages.notInside());
			return 0;
		}
		return 1;
	}

	private static int info(CommandContext<CommandSourceStack> ctx) {
		CommandSourceStack source = ctx.getSource();
		ResourceWorldManager manager = manager(source);
		if (manager == null) {
			return 0;
		}
		ResourceWorldState state = manager.state();
		SpareEarthConfig config = ConfigManager.get();

		source.sendSuccess(Messages::infoHeader, false);
		if (state.status == WorldStatus.NONE) {
			source.sendSuccess(() -> Messages.infoNone(state.generation), false);
		} else {
			Component status = Messages.infoStatus(state.status.getSerializedName());
			source.sendSuccess(() -> Messages.infoGeneration(state.generation, status), false);
			source.sendSuccess(() -> Messages.infoCreatedAt(formatTime(state.createdAt)), false);
			source.sendSuccess(() -> Messages.infoNextDelete(nextDeletion(state, config)), false);
			ServerLevel level = manager.level();
			int count = level != null ? level.players().size() : 0;
			source.sendSuccess(() -> Messages.infoPlayers(count), false);
			if (SpareEarthPermissions.isAdmin(source)) {
				source.sendSuccess(() -> Messages.infoSeed(state.seed), false);
			}
		}

		ServerPlayer player = source.getPlayer();
		if (player != null && manager.level() != null && player.level() == manager.level()) {
			if (config.stayLimitMinutes <= 0 || StayTimer.isExempt(player)) {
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

	private static Component nextDeletion(ResourceWorldState state, SpareEarthConfig config) {
		return switch (config.deletionTiming) {
			case ON_EMPTY -> Messages.infoWhenEmpty(config.emptyGraceSeconds);
			case ON_SERVER_STOP -> Messages.infoWhenStop();
			case MANUAL -> Messages.infoManual();
			case INTERVAL, DAILY -> Component.literal(formatTime(state.deleteAt));
		};
	}

	private static String formatTime(long epochMillis) {
		if (epochMillis <= 0) {
			return "-";
		}
		return DATE_TIME.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()));
	}

	/** 状態ごとの reset の動き（基本設計 10章）。 */
	private static int reset(CommandContext<CommandSourceStack> ctx, Long seed) {
		CommandSourceStack source = ctx.getSource();
		ResourceWorldManager manager = manager(source);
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
					source.sendFailure(Messages.resetNoWorld());
					return 0;
				}
				source.sendSuccess(() -> Messages.nextSeedSet(seed), true);
				if (ConfigManager.get().regenerateImmediately) {
					manager.ensureCreated();
				}
				return 1;
			}
			case DELETING -> {
				if (seed == null) {
					source.sendFailure(Messages.resetDeleting());
					return 0;
				}
				source.sendSuccess(() -> Messages.nextSeedSet(seed), true);
				return 1;
			}
			default -> {
				source.sendSuccess(Messages::resetStarted, true);
				if (seed != null) {
					source.sendSuccess(() -> Messages.nextSeedSet(seed), true);
				}
				manager.startDeletion();
				return 1;
			}
		}
	}

	private static int resetCancel(CommandContext<CommandSourceStack> ctx) {
		ResourceWorldManager manager = manager(ctx.getSource());
		if (manager == null || !manager.cancelPendingDeletion()) {
			ctx.getSource().sendFailure(Messages.resetCancelNothing());
			return 0;
		}
		manager.broadcast(Messages.resetCancelled());
		return 1;
	}

	/** 今の世代に名前を付ける。name が null なら設定の worldName に戻す（基本設計 10章）。 */
	private static int rename(CommandContext<CommandSourceStack> ctx, String name) {
		CommandSourceStack source = ctx.getSource();
		ResourceWorldManager manager = manager(source);
		if (manager == null) {
			return 0;
		}
		if (name != null && !SpareEarthConfig.isValidWorldName(name)) {
			source.sendFailure(Messages.renameTooLong(SpareEarthConfig.WORLD_NAME_MAX_LENGTH));
			return 0;
		}
		if (!manager.rename(name)) {
			source.sendFailure(manager.status() == WorldStatus.DELETING ? Messages.resetDeleting() : Messages.resetNoWorld());
			return 0;
		}
		if (name != null) {
			String trimmed = name.trim();
			source.sendSuccess(() -> Messages.renamed(trimmed), true);
		} else {
			source.sendSuccess(Messages::renameCleared, true);
		}
		return 1;
	}

	private static int reload(CommandContext<CommandSourceStack> ctx) {
		SpareEarthConfig old = ConfigManager.get().copy();
		boolean ok = ConfigManager.load();
		ResourceWorldManager manager = manager(ctx.getSource());
		if (manager != null) {
			manager.onConfigReloaded(old);
		}
		if (ok) {
			ctx.getSource().sendSuccess(Messages::reloaded, true);
			return 1;
		}
		ctx.getSource().sendFailure(Messages.reloadFailed());
		return 0;
	}
}
