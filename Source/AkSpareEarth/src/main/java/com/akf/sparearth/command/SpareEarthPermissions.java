package com.akf.sparearth.command;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;

/**
 * 権限の判定（詳細設計 9.1）。
 * バニラの net.minecraft.server.permissions.Permissions と名前がぶつからないようにしている。
 */
public final class SpareEarthPermissions {
	public static final int ADMIN_LEVEL = 2;

	private SpareEarthPermissions() {
	}

	/** ソロプレイ（専用サーバーではなく、LAN 公開していない）か。 */
	public static boolean isSolo(MinecraftServer server) {
		return !server.isDedicatedServer() && !server.isPublished();
	}

	/** ソロプレイのワールドの持ち主か。 */
	public static boolean isSoloOwner(CommandSourceStack source) {
		MinecraftServer server = source.getServer();
		ServerPlayer player = source.getPlayer();
		return player != null && isSolo(server) && server.isSingleplayerOwner(player.nameAndId());
	}

	/** 権限レベル（0〜4）を持っているか。0 は誰でも通す。 */
	public static boolean hasLevel(CommandSourceStack source, int level) {
		if (level <= 0) {
			return true;
		}
		return source.permissions().hasPermission(new Permission.HasCommandLevel(PermissionLevel.byId(level)));
	}

	/** enter / leave / info：ソロプレイなら誰でも。それ以外は enterPermissionLevel 以上。 */
	public static boolean canEnter(CommandSourceStack source, int enterPermissionLevel) {
		return isSoloOwner(source) || hasLevel(source, enterPermissionLevel);
	}

	/** reset / reload：ソロプレイの持ち主はチートの許可に関係なく使える。それ以外は権限レベル 2 以上。 */
	public static boolean isAdmin(CommandSourceStack source) {
		return isSoloOwner(source) || hasLevel(source, ADMIN_LEVEL);
	}
}
