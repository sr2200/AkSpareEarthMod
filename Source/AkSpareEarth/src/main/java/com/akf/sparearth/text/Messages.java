package com.akf.sparearth.text;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.player.ReturnKind;
import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.ResourceWorldManager;
import com.akf.sparearth.world.WorldTheme;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * メッセージの組み立て（詳細設計 12.2）。
 * 翻訳キーと日本語の文（フォールバック）の組で作る。訳は言語ファイル（assets/ak_spare_earth/lang/ja_jp.json・en_us.json）。
 * 本 Mod を入れていないクライアント（専用サーバーにつないだバニラのクライアント）には言語ファイルが無いので、日本語の文が出る。
 * 文言を変えたり足したりしたら、両方の言語ファイルも直す。
 * 資源ワールド・資源ネザーを指す所は、引数 name（今の世代の名前。ResourceWorldManager.displayName）を %s で埋め込む
 * （基本設計 9.5）。
 */
public final class Messages {
	private Messages() {
	}

	private static MutableComponent t(String name, String japanese, Object... args) {
		return Component.translatableWithFallback("message." + ModConstants.MOD_ID + "." + name, japanese, args);
	}

	/** 名前の付いた世代が無いときの呼び名（「資源ワールド」「資源ネザー」「資源エンド」）。 */
	public static MutableComponent genericWorldName(ResourceDimension dimension) {
		return switch (dimension) {
			case OVERWORLD -> t("world_name.generic", "資源ワールド");
			case NETHER -> t("world_name.generic_nether", "資源ネザー");
			case END -> t("world_name.generic_end", "資源エンド");
		};
	}

	/** 設定の書式がデフォルトのままの世代の名前。見る人の言語で出す（基本設計 9.5）。 */
	public static MutableComponent numberedWorldName(ResourceDimension dimension, long generation) {
		return switch (dimension) {
			case OVERWORLD -> t("world_name.numbered", "資源ワールド 第 %s 世代", generation);
			case NETHER -> t("world_name.numbered_nether", "資源ネザー 第 %s 世代", generation);
			case END -> t("world_name.numbered_end", "資源エンド 第 %s 世代", generation);
		};
	}

	/**
	 * 今のその次元の名前（ResourceWorldManager.displayName）。サーバーが動いていなければ「資源ワールド」「資源ネザー」。
	 * Mixin などから、マネージャーを持っていないときに使う。
	 */
	public static Component nameOf(ResourceDimension dimension) {
		ResourceWorldManager manager = ResourceWorldManager.get(dimension);
		return manager != null ? manager.displayName() : genericWorldName(dimension);
	}

	// ---- 入場 ----

	public static MutableComponent preparing(Component name) {
		return t("preparing", "%sを準備しています…", name).withStyle(ChatFormatting.GRAY);
	}

	public static MutableComponent alreadyInside(Component name) {
		return t("already_inside", "すでに%sにいます。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent alreadyPreparing(Component name) {
		return t("already_preparing", "%sを準備しています。少し待ってください。", name).withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent rebuilding(Component name) {
		return t("rebuilding", "%sを作り直しています。しばらくしてから入ってください。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent cooldown(long seconds) {
		return t("cooldown", "あと %s 秒たつと入れます。", seconds).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent entryFailed(Component name) {
		return t("entry_failed", "%sに入れませんでした。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent entryCancelledByReset(Component name) {
		return t("entry_cancelled_by_reset", "%sが作り直されたため、入場を取り消しました。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent pearlBlocked(Component name) {
		return t("pearl_blocked", "エンダーパールでは%sに入れません。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent portalNoPermission(Component name) {
		return t("portal_no_permission", "このポータルから%sに入る権限がありません。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent returnPortalHint() {
		return t("return_portal_hint", "出現位置のポータルに入るか、/akspareearth leave で元の場所に戻れます。").withStyle(ChatFormatting.GRAY);
	}

	/** 出現位置をずらしたとき（spawnSpreadRadius）。帰還用ポータルの場所を教える。 */
	public static MutableComponent returnPortalHintAt(int x, int y, int z) {
		return t("return_portal_hint_at", "帰還用ポータル（%s, %s, %s）に入るか、/akspareearth leave で元の場所に戻れます。", x, y, z)
				.withStyle(ChatFormatting.GRAY);
	}

	public static MutableComponent enterNotice(Component name) {
		return t("enter_notice", "%1$sに入りました。置いたブロック・チェストの中身・落ちたアイテム（死んで落とした持ち物を含む）・連れてきた動物や乗り物は、%1$sを作り直すときに消えます。", name)
				.withStyle(ChatFormatting.YELLOW);
	}

	// ---- 退出・帰還 ----

	public static MutableComponent notInside(Component name) {
		return t("not_inside", "%sにいません。", name).withStyle(ChatFormatting.RED);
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

	public static MutableComponent returnedByLogout(Component name, ReturnKind kind) {
		MutableComponent message = switch (kind) {
			case ENTRY_POINT -> t("returned_logout.entry_point", "%sでログアウトしたため、入場した場所に戻りました。", name);
			case RESPAWN_POINT -> t("returned_logout.respawn_point", "%sでログアウトしたため、リスポーン地点に戻りました（入場した場所が使えなかったため）。", name);
			case WORLD_SPAWN -> t("returned_logout.world_spawn", "%sでログアウトしたため、スポーン地点に戻りました（入場した場所・リスポーン地点が使えなかったため）。", name);
		};
		return message.withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent returnedByReset(Component name, ReturnKind kind) {
		return t("returned_reset", "%sを作り直すため、%sに戻りました。", name, place(kind)).withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent returnedByTimeLimit(int limitMinutes, ReturnKind kind) {
		return t("returned_time_limit", "滞在時間（%s 分）が過ぎたため、%sに戻りました。", limitMinutes, place(kind))
				.withStyle(ChatFormatting.YELLOW);
	}

	// ---- 滞在時間 ----

	public static MutableComponent stayBar(Component name, String remaining) {
		return t("stay_bar", "%s 残り %s", name, remaining);
	}

	public static MutableComponent stayWarning(Component name, Component remaining) {
		return t("stay_warning", "%sの滞在時間は、あと %s です。", name, remaining).withStyle(ChatFormatting.YELLOW);
	}

	/** 滞在時間を使い切っていて、次の世代まで入れない（stayRecoveryPercent = 0）。 */
	public static MutableComponent stayUsedUp(Component name) {
		return t("stay_used_up", "%sの滞在時間を使い切りました。次の世代まで入れません。", name).withStyle(ChatFormatting.RED);
	}

	/** 滞在時間を使い切っているが、待てば入れる。 */
	public static MutableComponent stayUsedUpWait(Component name, String wait) {
		return t("stay_used_up_wait", "%sの滞在時間を使い切りました。あと %s たつと入れます（外にいる間に回復します）。", name, wait)
				.withStyle(ChatFormatting.RED);
	}

	public static MutableComponent stayExtended(Component player, Component name, String remaining) {
		return t("stay_extended", "%s が%sにいられる残り時間を %s にしました。", player, name, remaining);
	}

	public static MutableComponent stayNotLimited(Component name) {
		return t("stay_not_limited", "%sの滞在時間に制限が無いか、まだ作られていません。", name).withStyle(ChatFormatting.RED);
	}

	/** 死亡画面のまま滞在時間が切れて、リスポーンさせたとき（基本設計 8.6）。 */
	public static MutableComponent respawnedByTimeLimit(int limitMinutes) {
		return t("respawned_time_limit", "滞在時間（%s 分）が過ぎたため、リスポーンしました。", limitMinutes)
				.withStyle(ChatFormatting.YELLOW);
	}

	public static MutableComponent stayLimitChanged(Component name) {
		return t("stay_limit_changed", "設定が変わったため、60 秒後に%sから戻ります。", name).withStyle(ChatFormatting.YELLOW);
	}

	// ---- 世代・削除 ----

	public static MutableComponent created(Component name) {
		return t("created", "%sを作成しました。", name).withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent createdWithSeed(Component name, long seed) {
		return t("created_seed", "%sを作成しました（シード値：%s）。", name, String.valueOf(seed))
				.withStyle(ChatFormatting.GREEN);
	}

	/** 削除し終わったとき。状態はもう NONE なので、消した世代の名前を受け取る。 */
	public static MutableComponent deleted(Component worldName) {
		return t("deleted", "%sを削除しました。", worldName).withStyle(ChatFormatting.GRAY);
	}

	/** ON_EMPTY で最後の 1 人が出たとき（基本設計 7.1）。 */
	public static MutableComponent emptyWarning(Component name, Component remaining) {
		return t("empty_warning", "%1$sに誰もいなくなりました。%2$s 以内に誰も入らなければ、%1$sを削除します（落ちているアイテムも消えます）。", name, remaining)
				.withStyle(ChatFormatting.GOLD);
	}

	public static MutableComponent deleteWarning(Component name, Component remaining) {
		return t("delete_warning", "%sは %s 後に作り直されます。中にいる人は戻されます。", name, remaining).withStyle(ChatFormatting.GOLD);
	}

	// ---- コマンド ----

	public static MutableComponent resetStarted(Component name) {
		return t("reset_started", "%sを削除します。", name).withStyle(ChatFormatting.YELLOW);
	}

	/** 未生成のとき。name は世代に関係ない呼び名（「資源ワールド」「資源ネザー」）。 */
	public static MutableComponent resetNoWorld(Component name) {
		return t("reset_no_world", "%sはまだありません。", name).withStyle(ChatFormatting.RED);
	}

	/** 設定で使えなくしてあるとき（netherEnabled = false）。 */
	public static MutableComponent disabled(Component name) {
		return t("disabled", "%sは設定で使えなくなっています。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent resetDeleting(Component name) {
		return t("reset_deleting", "%sは削除中です。", name).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent nextSeedSet(long seed) {
		return t("next_seed_set", "次の世代のシード値を %s にしました。", String.valueOf(seed));
	}

	public static MutableComponent resetCancelled(Component name) {
		return t("reset_cancelled", "%sの削除の予告を取り消しました。", name).withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent resetCancelNothing() {
		return t("reset_cancel_nothing", "取り消せる削除の予告はありません。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent lifetimeSet(Component name, String time) {
		return t("lifetime_set", "%sが消える日時を %s にしました。", name, time);
	}

	public static MutableComponent lifetimeCleared(Component name) {
		return t("lifetime_cleared", "%sが消えるタイミングを設定どおりに戻しました。", name);
	}

	public static MutableComponent reloaded() {
		return t("reloaded", "設定を読み直しました。").withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent reloadFailed() {
		return t("reload_failed", "設定ファイルを読めなかったため、デフォルト値を使います。ログを確認してください。").withStyle(ChatFormatting.RED);
	}

	public static MutableComponent renamed(String worldName) {
		return t("renamed", "今の世代の名前を「%s」にしました。", worldName).withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent renameCleared(Component name) {
		return t("rename_cleared", "今の世代の名前を設定の書式に戻しました（%s）。", name).withStyle(ChatFormatting.GREEN);
	}

	public static MutableComponent renameTooLong(int max) {
		return t("rename_too_long", "名前は %s 文字までです。", max).withStyle(ChatFormatting.RED);
	}

	public static MutableComponent playerOnly() {
		return t("player_only", "プレイヤーだけが実行できます。").withStyle(ChatFormatting.RED);
	}

	// ---- info ----

	public static MutableComponent infoHeader(Component name) {
		return t("info.header", "―― %s ――", name).withStyle(ChatFormatting.AQUA);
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

	public static MutableComponent infoTerrain(Component terrain) {
		return t("info.terrain", "地形タイプ：%s", terrain);
	}

	// ---- 世代のテーマ（基本設計 4.5） ----

	public static MutableComponent themeName(WorldTheme theme) {
		return switch (theme) {
			case NORMAL -> t("theme.normal", "平常");
			case RUGGED -> t("theme.rugged", "険しい山の世代");
			case VAST -> t("theme.vast", "広い大地の世代");
			case RUINS -> t("theme.ruins", "遺跡の世代");
			case VEINS -> t("theme.veins", "鉱脈の世代");
			case GEMS -> t("theme.gems", "宝石の世代");
		};
	}

	public static MutableComponent themeNotice(WorldTheme theme) {
		return (switch (theme) {
			case NORMAL -> t("theme_notice.normal", "今回は、いつもの世界です。");
			case RUGGED -> t("theme_notice.rugged", "今回は「険しい山の世代」：とても高い山と深い谷が続きます。");
			case VAST -> t("theme_notice.vast", "今回は「広い大地の世代」：1 つの土地がとても広く続きます。");
			case RUINS -> t("theme_notice.ruins", "今回は「遺跡の世代」：村や遺跡などの構造物が、いつもの約 2 倍あります。");
			case VEINS -> t("theme_notice.veins", "今回は「鉱脈の世代」：石炭・鉄・銅・金の鉱石が、いつもの約 2 倍あります。");
			case GEMS -> t("theme_notice.gems", "今回は「宝石の世代」：ダイヤモンド・エメラルド・ラピスラズリ・レッドストーンの鉱石が、いつもの約 2 倍あります。");
		}).withStyle(ChatFormatting.AQUA);
	}

	public static MutableComponent infoTheme(Component theme) {
		return t("info.theme", "テーマ：%s", theme);
	}

	public static MutableComponent terrainUnusable(String id) {
		return t("terrain_unusable", "地形タイプ %s は使えないため、次の世代は標準の地形で作ります（スーパーフラット・デバッグ・天井のあるものと、無い ID は使えません）。", id);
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

	/** 予告用に「5 分」「30 秒」のような文にする（言語ごとに訳す）。 */
	public static MutableComponent formatWarning(long seconds) {
		if (seconds >= 60 && seconds % 60 == 0) {
			return t("duration.minutes", "%s 分", seconds / 60);
		}
		return t("duration.seconds", "%s 秒", seconds);
	}
}
