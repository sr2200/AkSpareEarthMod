package com.akf.sparearth.text;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.player.ReturnKind;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * メッセージの組み立て（詳細設計 12.2）。
 * 初版は日本語だけ。翻訳キーと日本語の文（フォールバック）の組で作り、言語ファイルは作らない。
 * 多言語にするときは言語ファイルを足すだけでよい。
 */
public final class Messages {
	private Messages() {
	}

	private static MutableComponent t(String name, String japanese, Object... args) {
		return Component.translatableWithFallback("message." + ModConstants.MOD_ID + "." + name, japanese, args);
	}

	// ---- 入場 ----

	public static MutableComponent preparing() {
		return t("preparing", "資源ワールドを準備しています…").withStyle(ChatFormatting.GRAY);
	}

	public static MutableComponent alreadyInside() {
		return t("already_inside", "すでに資源ワールドにいます。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent alreadyPreparing() {
		return t("already_preparing", "資源ワールドを準備しています。少し待ってください。").withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent rebuilding() {
		return t("rebuilding", "資源ワールドを作り直しています。しばらくしてから入ってください。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent cooldown(long seconds) {
		return t("cooldown", "あと %s 秒たつと入れます。", seconds).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent entryFailed() {
		return t("entry_failed", "資源ワールドに入れませんでした。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent entryCancelledByReset() {
		return t("entry_cancelled_by_reset", "資源ワールドが作り直されたため、入場を取り消しました。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent pearlBlocked() {
		return t("pearl_blocked", "エンダーパールでは資源ワールドに入れません。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent portalNoPermission() {
		return t("portal_no_permission", "このポータルから資源ワールドに入る権限がありません。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent returnPortalHint() {
		return t("return_portal_hint", "出現位置のポータルに入るか、/akspareearth leave で元の場所に戻れます。").withStyle(ChatFormatting.GRAY);
	}

	/** 出現位置をずらしたとき（spawnSpreadRadius）。帰還用ポータルの場所を教える。 */
	public static MutableComponent returnPortalHintAt(int x, int y, int z) {
		return t("return_portal_hint_at", "帰還用ポータル（%s, %s, %s）に入るか、/akspareearth leave で元の場所に戻れます。", x, y, z)
				.withStyle(ChatFormatting.GRAY);
	}

	public static MutableComponent enterNotice() {
		return t("enter_notice", "資源ワールドに入りました。置いたブロック・チェストの中身・落ちたアイテム（死んで落とした持ち物を含む）・連れてきた動物や乗り物は、資源ワールドを作り直すときに消えます。")
				.withStyle(ChatFormatting.YELLOW);
	}

	// ---- 退出・帰還 ----

	public static MutableComponent notInside() {
		return t("not_inside", "資源ワールドにいません。").withStyle(ChatFormatting.RED);
	}

	private static MutableComponent place(ReturnKind kind) {
		return switch (kind) {
			case ENTRY_POINT -> t("place.entry_point", "入場した場所");
			case RESPAWN_POINT -> t("place.respawn_point", "リスポーン地点");
			case WORLD_SPAWN -> t("place.world_spawn", "スポーン地点");
		};
	}

	public static MutableComponent returned(ReturnKind kind) {
		return t("returned", "%sに戻りました。", place(kind));
	}

	public static MutableComponent returnedByLogout(ReturnKind kind) {
		MutableComponent message = switch (kind) {
			case ENTRY_POINT -> t("returned_logout.entry_point", "資源ワールドでログアウトしたため、入場した場所に戻りました。");
			case RESPAWN_POINT -> t("returned_logout.respawn_point", "資源ワールドでログアウトしたため、リスポーン地点に戻りました（入場した場所が使えなかったため）。");
			case WORLD_SPAWN -> t("returned_logout.world_spawn", "資源ワールドでログアウトしたため、スポーン地点に戻りました（入場した場所・リスポーン地点が使えなかったため）。");
		};
		return message.withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent returnedByReset(ReturnKind kind) {
		return t("returned_reset", "資源ワールドを作り直すため、%sに戻りました。", place(kind)).withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent returnedByTimeLimit(int limitMinutes, ReturnKind kind) {
		return t("returned_time_limit", "滞在時間（%s 分）が過ぎたため、%sに戻りました。", limitMinutes, place(kind))
				.withStyle(ChatFormatting.YELLOW);
	}

	// ---- 滞在時間 ----

	public static MutableComponent stayBar(String remaining) {
		return t("stay_bar", "資源ワールド 残り %s", remaining);
	}

	public static MutableComponent stayWarning(String remaining) {
		return t("stay_warning", "資源ワールドの滞在時間は、あと %s です。", remaining).withStyle(ChatFormatting.YELLOW);
	}

	/** 死亡画面のまま滞在時間が切れて、リスポーンさせたとき（基本設計 8.6）。 */
	public static MutableComponent respawnedByTimeLimit(int limitMinutes) {
		return t("respawned_time_limit", "滞在時間（%s 分）が過ぎたため、リスポーンしました。", limitMinutes)
				.withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent stayLimitChanged() {
		return t("stay_limit_changed", "設定が変わったため、60 秒後に資源ワールドから戻ります。").withStyle(ChatFormatting.YELLOW);
	}

	// ---- 世代・削除 ----

	public static MutableComponent created(long generation) {
		return t("created", "資源ワールド 第 %s 世代を作成しました。", generation).withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent createdWithSeed(long generation, long seed) {
		return t("created_seed", "資源ワールド 第 %s 世代を作成しました（シード値：%s）。", generation, String.valueOf(seed))
				.withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent deleted(long generation) {
		return t("deleted", "資源ワールド 第 %s 世代を削除しました。", generation).withStyle(ChatFormatting.GRAY);
	}

	/** ON_EMPTY で最後の 1 人が出たとき（基本設計 7.1）。 */
	public static MutableComponent emptyWarning(String remaining) {
		return t("empty_warning", "資源ワールドに誰もいなくなりました。%s 以内に誰も入らなければ、資源ワールドを削除します（落ちているアイテムも消えます）。", remaining)
				.withStyle(ChatFormatting.GOLD);
	}

	public static MutableComponent deleteWarning(String remaining) {
		return t("delete_warning", "資源ワールドは %s 後に作り直されます。中にいる人は戻されます。", remaining).withStyle(ChatFormatting.GOLD);
	}

	// ---- コマンド ----

	public static MutableComponent resetStarted() {
		return t("reset_started", "資源ワールドを削除します。").withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent resetNoWorld() {
		return t("reset_no_world", "資源ワールドはまだありません。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent resetDeleting() {
		return t("reset_deleting", "資源ワールドは削除中です。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent nextSeedSet(long seed) {
		return t("next_seed_set", "次の世代のシード値を %s にしました。", String.valueOf(seed));
	}

	public static MutableComponent resetCancelled() {
		return t("reset_cancelled", "削除の予告を取り消しました。").withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent resetCancelNothing() {
		return t("reset_cancel_nothing", "取り消せる削除の予告はありません。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent reloaded() {
		return t("reloaded", "設定を読み直しました。").withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent reloadFailed() {
		return t("reload_failed", "設定ファイルを読めなかったため、デフォルト値を使います。ログを確認してください。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent playerOnly() {
		return t("player_only", "プレイヤーだけが実行できます。").withStyle(ChatFormatting.RED);
	}

	// ---- info ----

	public static MutableComponent infoHeader() {
		return t("info.header", "―― 資源ワールド ――").withStyle(ChatFormatting.AQUA);
	}

	public static MutableComponent infoNone(long generation) {
		return t("info.none", "まだ作られていません（これまでの世代：%s）。", generation);
	}

	public static MutableComponent infoGeneration(long generation, Component status) {
		return t("info.generation", "世代：第 %s 世代（%s）", generation, status);
	}

	public static MutableComponent infoStatus(String name) {
		return switch (name) {
			case "active" -> t("info.status.active", "稼働中");
			case "pending_delete" -> t("info.status.pending_delete", "削除待ち");
			case "deleting" -> t("info.status.deleting", "削除中");
			default -> t("info.status.none", "未生成");
		};
	}

	public static MutableComponent infoCreatedAt(String time) {
		return t("info.created_at", "作成日時：%s", time);
	}

	public static MutableComponent infoNextDelete(Component when) {
		return t("info.next_delete", "次の削除：%s", when);
	}

	public static MutableComponent infoWhenEmpty(int seconds) {
		return t("info.when_empty", "全員いなくなって %s 秒後", seconds);
	}

	public static MutableComponent infoWhenStop() {
		return t("info.when_stop", "サーバー停止時");
	}

	public static MutableComponent infoManual() {
		return t("info.manual", "手動（/akspareearth reset）");
	}

	public static MutableComponent infoPlayers(int count) {
		return t("info.players", "中にいる人数：%s 人", count);
	}

	public static MutableComponent infoSeed(long seed) {
		return t("info.seed", "シード値：%s", String.valueOf(seed));
	}

	public static MutableComponent infoStayRemaining(String remaining) {
		return t("info.stay_remaining", "残りの滞在時間：%s", remaining);
	}

	public static MutableComponent infoStayUnlimited() {
		return t("info.stay_unlimited", "滞在時間の制限：なし");
	}

	/** 秒数を mm:ss（1 時間以上なら h:mm:ss）にする。 */
	public static String formatDuration(long totalSeconds) {
		long s = Math.max(0, totalSeconds);
		long h = s / 3600;
		long m = (s % 3600) / 60;
		long sec = s % 60;
		return h > 0 ? String.format("%d:%02d:%02d", h, m, sec) : String.format("%02d:%02d", m, sec);
	}

	/** 予告用に「5 分」「30 秒」のような文にする。 */
	public static String formatWarning(long seconds) {
		if (seconds >= 60 && seconds % 60 == 0) {
			return (seconds / 60) + " 分";
		}
		return seconds + " 秒";
	}
}
