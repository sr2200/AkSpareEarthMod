package com.akf.sparearth.client.config;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.ConfigManager;
import com.akf.sparearth.config.DeletionTiming;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.world.ResourceWorldManager;
import dev.isxander.yacl3.api.ConfigCategory;
import dev.isxander.yacl3.api.LabelOption;
import dev.isxander.yacl3.api.Option;
import dev.isxander.yacl3.api.OptionDescription;
import dev.isxander.yacl3.api.YetAnotherConfigLib;
import com.akf.sparearth.client.portal.SparePortalClient;
import dev.isxander.yacl3.api.controller.ColorControllerBuilder;
import dev.isxander.yacl3.api.controller.EnumControllerBuilder;
import dev.isxander.yacl3.api.controller.IntegerFieldControllerBuilder;
import dev.isxander.yacl3.api.controller.StringControllerBuilder;
import dev.isxander.yacl3.api.controller.TickBoxControllerBuilder;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;

import java.awt.Color;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * YACL で設定画面を組み立てる（詳細設計 11.4）。YACL のクラスを参照するのはこのクラスだけ。
 * 文言は日本語。翻訳キー（config.ak_spare_earth.*）と日本語の文の組で作る（詳細設計 12.2）。
 */
public final class SpareEarthConfigScreen {
	private SpareEarthConfigScreen() {
	}

	private static Component t(String key, String japanese) {
		return Component.translatableWithFallback("config." + ModConstants.MOD_ID + "." + key, japanese);
	}

	public static Screen create(Screen parent) {
		SpareEarthConfig defaults = new SpareEarthConfig();
		SpareEarthConfig edit = ConfigManager.get().copy();

		ConfigCategory.Builder deletion = ConfigCategory.createBuilder()
				.name(t("category.deletion", "削除タイミング"));
		ConfigCategory.Builder entry = ConfigCategory.createBuilder()
				.name(t("category.entry", "入場・滞在時間"));
		ConfigCategory.Builder guard = ConfigCategory.createBuilder()
				.name(t("category.guard", "強制転送・リスポーン"));
		ConfigCategory.Builder other = ConfigCategory.createBuilder()
				.name(t("category.other", "その他"));

		if (isConnectedToRemoteServer()) {
			Component warning = t("remote_warning",
					"この画面はこのパソコンの設定を変更します。サーバーの設定は変わりません。").copy().withStyle(ChatFormatting.YELLOW);
			deletion.option(LabelOption.create(warning));
		}

		// ---- 削除タイミング ----
		deletion.option(Option.<DeletionTiming>createBuilder()
				.name(t("deletionTiming", "削除タイミング"))
				.description(OptionDescription.of(t("deletionTiming.desc",
						"ON_EMPTY：全員いなくなってから / ON_SERVER_STOP：サーバー停止時 / INTERVAL：一定時間ごと / DAILY：毎日決まった時刻 / MANUAL：コマンドだけ")))
				.binding(defaults.deletionTiming, () -> edit.deletionTiming, v -> edit.deletionTiming = v)
				.controller(opt -> EnumControllerBuilder.create(opt).enumClass(DeletionTiming.class))
				.build());
		deletion.option(intOption("emptyGraceSeconds", "全員いなくなってから削除するまでの秒数",
				"ON_EMPTY のとき、資源ワールドから全員いなくなってから削除するまでの秒数",
				0, 3600, defaults.emptyGraceSeconds, () -> edit.emptyGraceSeconds, v -> edit.emptyGraceSeconds = v));
		deletion.option(intOption("intervalMinutes", "リセット間隔（分）",
				"INTERVAL のときのリセット間隔（分、実時間）",
				5, 525600, defaults.intervalMinutes, () -> edit.intervalMinutes, v -> edit.intervalMinutes = v));
		deletion.option(Option.<String>createBuilder()
				.name(t("dailyResetTime", "毎日のリセット時刻"))
				.description(OptionDescription.of(t("dailyResetTime.desc",
						"DAILY のときのリセット時刻（HH:mm、サーバーのローカル時刻）。読めない値は保存されません")))
				.binding(defaults.dailyResetTime, () -> edit.dailyResetTime, v -> {
					if (SpareEarthConfig.parseTime(v) != null) {
						edit.dailyResetTime = v.trim();
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		deletion.option(intOption("warningSeconds", "削除予告を始める秒数",
				"INTERVAL / DAILY のとき、削除の何秒前から予告するか（0 で予告しない）",
				0, 3600, defaults.warningSeconds, () -> edit.warningSeconds, v -> edit.warningSeconds = v));
		deletion.option(boolOption("regenerateImmediately", "削除のすぐ後に次の世代を作る",
				"オフなら、次に誰かが入場するときに作る",
				defaults.regenerateImmediately, () -> edit.regenerateImmediately, v -> edit.regenerateImmediately = v));

		// ---- 入場・滞在時間 ----
		entry.option(intOption("stayLimitMinutes", "滞在時間の制限（分）",
				"資源ワールドの 1 つの世代に滞在できる時間（分、実時間）。過ぎると帰還ポイントへ戻される。0 で制限しない",
				0, 1440, defaults.stayLimitMinutes, () -> edit.stayLimitMinutes, v -> edit.stayLimitMinutes = v));
		entry.option(boolOption("stayLimitExemptAdmins", "管理者・スペクテイターは滞在時間を制限しない",
				"権限レベル 2 以上の人（ソロプレイでは自分）と、スペクテイターモードの人を滞在時間の制限から外す",
				defaults.stayLimitExemptAdmins, () -> edit.stayLimitExemptAdmins, v -> edit.stayLimitExemptAdmins = v));
		entry.option(boolOption("stayCarryOver", "使った滞在時間を持ち越す",
				"同じ世代に入り直したとき、残りの滞在時間から続ける。オフなら入るたびに最初から数える。資源ネザー・資源エンドにも効く",
				defaults.stayCarryOver, () -> edit.stayCarryOver, v -> edit.stayCarryOver = v));
		entry.option(intOption("stayRecoveryPercent", "外にいる間に滞在時間が回復する割合（%）",
				"持ち越すとき、外にいる時間のこの割合だけ残りの滞在時間が戻る。100 で外の 1 分につき 1 分、0 で次の世代まで戻らない",
				0, 10000, defaults.stayRecoveryPercent, () -> edit.stayRecoveryPercent, v -> edit.stayRecoveryPercent = v));
		entry.option(intOption("enterCooldownSeconds", "入場のクールダウン（秒）",
				"一度入場してから次に入場できるまでの秒数",
				0, 86400, defaults.enterCooldownSeconds, () -> edit.enterCooldownSeconds, v -> edit.enterCooldownSeconds = v));
		entry.option(intOption("spawnSpreadRadius", "出現位置をずらす距離",
				"入場するたびに、帰還用ポータルの位置から最大この距離（ブロック）までずらして出現させる。0 なら毎回帰還用ポータルの前に出る",
				0, 10000, defaults.spawnSpreadRadius, () -> edit.spawnSpreadRadius, v -> edit.spawnSpreadRadius = v));
		entry.option(intOption("enterPermissionLevel", "入場に必要な権限レベル",
				"/akspareearth enter に必要な権限レベル（0〜4）。ソロプレイでは関係ない",
				0, 4, defaults.enterPermissionLevel, () -> edit.enterPermissionLevel, v -> edit.enterPermissionLevel = v));

		// ---- 強制転送・リスポーン ----
		guard.option(boolOption("allowSetRespawnInResourceWorld", "資源ワールドでリスポーン地点を設定できる",
				"資源ワールドのベッド・リスポーンアンカーでリスポーン地点を設定できるようにする",
				defaults.allowSetRespawnInResourceWorld, () -> edit.allowSetRespawnInResourceWorld,
				v -> edit.allowSetRespawnInResourceWorld = v));
		guard.option(boolOption("sleepSkipsNight", "資源ワールドで 1 人でも寝たら朝にする",
				"オフなら、資源ワールドで寝ることはできるが夜は明けない。時間はサーバー全体で 1 つなので、現世も朝になる",
				defaults.sleepSkipsNight, () -> edit.sleepSkipsNight, v -> edit.sleepSkipsNight = v));

		// ---- その他 ----
		other.option(Option.<String>createBuilder()
				.name(t("worldName", "資源ワールドの名前"))
				.description(OptionDescription.of(t("worldName.desc",
						"メッセージやボスバーに出す名前。{n} は世代番号になる。/akspareearth name で付けた名前があればそちらが優先される。空・"
								+ SpareEarthConfig.WORLD_NAME_MAX_LENGTH + " 文字を超える値は保存されません")))
				.binding(defaults.worldName, () -> edit.worldName, v -> {
					if (SpareEarthConfig.isValidWorldName(v)) {
						edit.worldName = v.trim();
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		other.option(intOption("worldBorderDiameter", "ワールドボーダーの直径",
				"資源ワールドのワールドボーダーの直径（ブロック）。次の世代から反映される",
				1000, 59999968, defaults.worldBorderDiameter, () -> edit.worldBorderDiameter, v -> edit.worldBorderDiameter = v));
		other.option(Option.<String>createBuilder()
				.name(t("terrainPreset", "資源ワールドの地形タイプ"))
				.description(OptionDescription.of(t("terrainPreset.desc",
						"ワールドプリセットの ID。minecraft:normal（標準）・minecraft:large_biomes（大きなバイオーム）・"
								+ "minecraft:amplified（アンプリファイド）など。データパックや他の Mod のプリセットも書ける。"
								+ "次の世代から反映される。スーパーフラット・デバッグ・無い ID のときは標準の地形で作る")))
				.binding(defaults.terrainPreset, () -> edit.terrainPreset, v -> {
					String id = SpareEarthConfig.normalizePresetId(v);
					if (id != null) {
						edit.terrainPreset = id;
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		other.option(intOption("themeChancePercent", "世代にテーマが付く確率（%）",
				"資源ワールドを作り直すたびに、この確率で「険しい山」「広い大地」「遺跡」「鉱脈」「宝石」のどれかのテーマが付く。0 で付かない。付けるテーマは設定ファイルの themes で選べる。次の世代から反映される",
				0, 100, defaults.themeChancePercent, () -> edit.themeChancePercent, v -> edit.themeChancePercent = v));
		other.option(boolOption("allowPortals", "資源ワールドでポータルを使える",
				"オフなら、資源ワールドのネザーポータル・エンドポータルに入っても移動しない",
				defaults.allowPortals, () -> edit.allowPortals, v -> edit.allowPortals = v));
		other.option(boolOption("announceSeed", "作成時にシード値をチャットに出す",
				"世代を作ったときにシード値をチャットに出す（ログには常に出る）",
				defaults.announceSeed, () -> edit.announceSeed, v -> edit.announceSeed = v));
		other.option(boolOption("disableJourneyMap", "資源ワールドで JourneyMap の地図を使えなくする",
				"JourneyMap のサーバー設定に、資源ワールドの地図・ミニマップを無効にする値を書き込む。オフにしても書き込んだ値は戻さない",
				defaults.disableJourneyMap, () -> edit.disableJourneyMap, v -> edit.disableJourneyMap = v));
		other.option(Option.<Color>createBuilder()
				.name(t("portalColor", "入場用ポータルの色"))
				.description(OptionDescription.of(t("portalColor.desc",
						"ネザライトブロックとダイヤブロックで作った入場用ポータルの中と粒子の色。この項目は自分の画面だけに反映される（マルチプレイでも同じ）")))
				.binding(new Color(defaults.portalRgb()),
						() -> new Color(edit.portalRgb()),
						v -> edit.portalColor = SpareEarthConfig.formatColor(v.getRGB()))
				.controller(opt -> ColorControllerBuilder.create(opt).allowAlpha(false))
				.build());

		// ---- 資源ネザー（資源ワールドとは別に管理する。基本設計 9.2） ----
		ConfigCategory.Builder nether = ConfigCategory.createBuilder()
				.name(t("category.nether", "資源ネザー"));
		nether.option(boolOption("netherEnabled", "資源ネザーを使う",
				"オフにすると、資源ネザーに入れなくなり、今の世代も削除する（中にいる人は戻される）",
				defaults.netherEnabled, () -> edit.netherEnabled, v -> edit.netherEnabled = v));
		nether.option(Option.<DeletionTiming>createBuilder()
				.name(t("netherDeletionTiming", "削除タイミング"))
				.description(OptionDescription.of(t("netherDeletionTiming.desc",
						"資源ネザーの削除タイミング。選び方は資源ワールドと同じ")))
				.binding(defaults.netherDeletionTiming, () -> edit.netherDeletionTiming, v -> edit.netherDeletionTiming = v)
				.controller(opt -> EnumControllerBuilder.create(opt).enumClass(DeletionTiming.class))
				.build());
		nether.option(intOption("netherEmptyGraceSeconds", "全員いなくなってから削除するまでの秒数",
				"ON_EMPTY のとき、資源ネザーから全員いなくなってから削除するまでの秒数",
				0, 3600, defaults.netherEmptyGraceSeconds, () -> edit.netherEmptyGraceSeconds, v -> edit.netherEmptyGraceSeconds = v));
		nether.option(intOption("netherIntervalMinutes", "リセット間隔（分）",
				"INTERVAL のときのリセット間隔（分、実時間）",
				5, 525600, defaults.netherIntervalMinutes, () -> edit.netherIntervalMinutes, v -> edit.netherIntervalMinutes = v));
		nether.option(Option.<String>createBuilder()
				.name(t("netherDailyResetTime", "毎日のリセット時刻"))
				.description(OptionDescription.of(t("netherDailyResetTime.desc",
						"DAILY のときのリセット時刻（HH:mm、サーバーのローカル時刻）。読めない値は保存されません")))
				.binding(defaults.netherDailyResetTime, () -> edit.netherDailyResetTime, v -> {
					if (SpareEarthConfig.parseTime(v) != null) {
						edit.netherDailyResetTime = v.trim();
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		nether.option(intOption("netherWarningSeconds", "削除予告を始める秒数",
				"INTERVAL / DAILY のとき、削除の何秒前から予告するか（0 で予告しない）",
				0, 3600, defaults.netherWarningSeconds, () -> edit.netherWarningSeconds, v -> edit.netherWarningSeconds = v));
		nether.option(boolOption("netherRegenerateImmediately", "削除のすぐ後に次の世代を作る",
				"オフなら、次に誰かが入場するときに作る",
				defaults.netherRegenerateImmediately, () -> edit.netherRegenerateImmediately, v -> edit.netherRegenerateImmediately = v));
		nether.option(intOption("netherStayLimitMinutes", "滞在時間の制限（分）",
				"資源ネザーに一度に滞在できる時間（分、実時間）。0 で制限しない",
				0, 1440, defaults.netherStayLimitMinutes, () -> edit.netherStayLimitMinutes, v -> edit.netherStayLimitMinutes = v));
		nether.option(intOption("netherSpawnSpreadRadius", "出現位置をずらす距離",
				"入場するたびに、帰還用ポータルの位置から最大この距離（ブロック）までずらして出現させる。0 なら毎回帰還用ポータルの中に出る",
				0, 10000, defaults.netherSpawnSpreadRadius, () -> edit.netherSpawnSpreadRadius, v -> edit.netherSpawnSpreadRadius = v));
		nether.option(intOption("netherWorldBorderDiameter", "ワールドボーダーの直径",
				"資源ネザーのワールドボーダーの直径（ブロック）。次の世代から反映される",
				1000, 59999968, defaults.netherWorldBorderDiameter, () -> edit.netherWorldBorderDiameter,
				v -> edit.netherWorldBorderDiameter = v));
		nether.option(Option.<String>createBuilder()
				.name(t("netherWorldName", "資源ネザーの名前"))
				.description(OptionDescription.of(t("netherWorldName.desc",
						"メッセージやボスバーに出す名前。{n} は世代番号になる。/akspareearth name nether で付けた名前があればそちらが優先される。空・"
								+ SpareEarthConfig.WORLD_NAME_MAX_LENGTH + " 文字を超える値は保存されません")))
				.binding(defaults.netherWorldName, () -> edit.netherWorldName, v -> {
					if (SpareEarthConfig.isValidWorldName(v)) {
						edit.netherWorldName = v.trim();
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		nether.option(Option.<Color>createBuilder()
				.name(t("netherPortalColor", "資源ネザー用の入場用ポータルの色"))
				.description(OptionDescription.of(t("netherPortalColor.desc",
						"ネザライトブロックと古代の残骸で作った入場用ポータルの中と粒子の色。この項目は自分の画面だけに反映される（マルチプレイでも同じ）")))
				.binding(new Color(defaults.netherPortalRgb()),
						() -> new Color(edit.netherPortalRgb()),
						v -> edit.netherPortalColor = SpareEarthConfig.formatColor(v.getRGB()))
				.controller(opt -> ColorControllerBuilder.create(opt).allowAlpha(false))
				.build());

		// ---- 資源エンド（資源ワールド・資源ネザーとは別に管理する。基本設計 9.2） ----
		ConfigCategory.Builder end = ConfigCategory.createBuilder()
				.name(t("category.end", "資源エンド"));
		end.option(boolOption("endEnabled", "資源エンドを使う",
				"オフにすると、資源エンドに入れなくなり、今の世代も削除する（中にいる人は戻される）",
				defaults.endEnabled, () -> edit.endEnabled, v -> edit.endEnabled = v));
		end.option(Option.<DeletionTiming>createBuilder()
				.name(t("endDeletionTiming", "削除タイミング"))
				.description(OptionDescription.of(t("endDeletionTiming.desc",
						"資源エンドの削除タイミング。選び方は資源ワールドと同じ")))
				.binding(defaults.endDeletionTiming, () -> edit.endDeletionTiming, v -> edit.endDeletionTiming = v)
				.controller(opt -> EnumControllerBuilder.create(opt).enumClass(DeletionTiming.class))
				.build());
		end.option(intOption("endEmptyGraceSeconds", "全員いなくなってから削除するまでの秒数",
				"ON_EMPTY のとき、資源エンドから全員いなくなってから削除するまでの秒数",
				0, 3600, defaults.endEmptyGraceSeconds, () -> edit.endEmptyGraceSeconds, v -> edit.endEmptyGraceSeconds = v));
		end.option(intOption("endIntervalMinutes", "リセット間隔（分）",
				"INTERVAL のときのリセット間隔（分、実時間）",
				5, 525600, defaults.endIntervalMinutes, () -> edit.endIntervalMinutes, v -> edit.endIntervalMinutes = v));
		end.option(Option.<String>createBuilder()
				.name(t("endDailyResetTime", "毎日のリセット時刻"))
				.description(OptionDescription.of(t("endDailyResetTime.desc",
						"DAILY のときのリセット時刻（HH:mm、サーバーのローカル時刻）。読めない値は保存されません")))
				.binding(defaults.endDailyResetTime, () -> edit.endDailyResetTime, v -> {
					if (SpareEarthConfig.parseTime(v) != null) {
						edit.endDailyResetTime = v.trim();
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		end.option(intOption("endWarningSeconds", "削除予告を始める秒数",
				"INTERVAL / DAILY のとき、削除の何秒前から予告するか（0 で予告しない）",
				0, 3600, defaults.endWarningSeconds, () -> edit.endWarningSeconds, v -> edit.endWarningSeconds = v));
		end.option(boolOption("endRegenerateImmediately", "削除のすぐ後に次の世代を作る",
				"オフなら、次に誰かが入場するときに作る",
				defaults.endRegenerateImmediately, () -> edit.endRegenerateImmediately, v -> edit.endRegenerateImmediately = v));
		end.option(intOption("endStayLimitMinutes", "滞在時間の制限（分）",
				"資源エンドに一度に滞在できる時間（分、実時間）。0 で制限しない",
				0, 1440, defaults.endStayLimitMinutes, () -> edit.endStayLimitMinutes, v -> edit.endStayLimitMinutes = v));
		end.option(intOption("endSpawnSpreadRadius", "出現位置をずらす距離",
				"入場するたびに、帰還用ポータルの位置から最大この距離（ブロック）までずらして、島の上に出現させる。島が見つからなければ帰還用ポータルの中に出る",
				0, 10000, defaults.endSpawnSpreadRadius, () -> edit.endSpawnSpreadRadius, v -> edit.endSpawnSpreadRadius = v));
		end.option(intOption("endWorldBorderDiameter", "ワールドボーダーの直径",
				"資源エンドのワールドボーダーの直径（ブロック）。出現位置の外側の島が入るように "
						+ SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER + " 以上。次の世代から反映される",
				SpareEarthConfig.MIN_END_WORLD_BORDER_DIAMETER, 59999968, defaults.endWorldBorderDiameter,
				() -> edit.endWorldBorderDiameter, v -> edit.endWorldBorderDiameter = v));
		end.option(Option.<String>createBuilder()
				.name(t("endWorldName", "資源エンドの名前"))
				.description(OptionDescription.of(t("endWorldName.desc",
						"メッセージやボスバーに出す名前。{n} は世代番号になる。/akspareearth name end で付けた名前があればそちらが優先される。空・"
								+ SpareEarthConfig.WORLD_NAME_MAX_LENGTH + " 文字を超える値は保存されません")))
				.binding(defaults.endWorldName, () -> edit.endWorldName, v -> {
					if (SpareEarthConfig.isValidWorldName(v)) {
						edit.endWorldName = v.trim();
					}
				})
				.controller(StringControllerBuilder::create)
				.build());
		end.option(Option.<Color>createBuilder()
				.name(t("endPortalColor", "資源エンド用の入場用ポータルの色"))
				.description(OptionDescription.of(t("endPortalColor.desc",
						"ネザライトブロックと紫珀ブロックで作った入場用ポータルの中と粒子の色。この項目は自分の画面だけに反映される（マルチプレイでも同じ）")))
				.binding(new Color(defaults.endPortalRgb()),
						() -> new Color(edit.endPortalRgb()),
						v -> edit.endPortalColor = SpareEarthConfig.formatColor(v.getRGB()))
				.controller(opt -> ColorControllerBuilder.create(opt).allowAlpha(false))
				.build());

		return YetAnotherConfigLib.createBuilder()
				.title(t("title", "AK Spare Earth の設定"))
				.category(deletion.build())
				.category(entry.build())
				.category(guard.build())
				.category(other.build())
				.category(nether.build())
				.category(end.build())
				.save(() -> save(edit))
				.build()
				.generateScreen(parent);
	}

	private static Option<Integer> intOption(String key, String name, String desc, int min, int max, int def,
											 Supplier<Integer> getter, Consumer<Integer> setter) {
		return Option.<Integer>createBuilder()
				.name(t(key, name))
				.description(OptionDescription.of(t(key + ".desc", desc)))
				.binding(def, getter, setter)
				.controller(opt -> IntegerFieldControllerBuilder.create(opt).range(min, max))
				.build();
	}

	private static Option<Boolean> boolOption(String key, String name, String desc, boolean def,
											  Supplier<Boolean> getter, Consumer<Boolean> setter) {
		return Option.<Boolean>createBuilder()
				.name(t(key, name))
				.description(OptionDescription.of(t(key + ".desc", desc)))
				.binding(def, getter, setter)
				.controller(TickBoxControllerBuilder::create)
				.build();
	}

	/** マルチプレイのサーバー（専用サーバー・他人の LAN ワールド）に接続しているか。 */
	private static boolean isConnectedToRemoteServer() {
		Minecraft mc = Minecraft.getInstance();
		return mc.level != null && mc.getSingleplayerServer() == null;
	}

	/** 設定ファイルに書き込み、ソロプレイ中なら内蔵サーバーのスレッドで再読み込みと同じ処理をする（詳細設計 11.4.5）。 */
	private static void save(SpareEarthConfig edit) {
		SpareEarthConfig old = ConfigManager.get().copy();
		ConfigManager.saveAndApply(edit);
		SpareEarthConfig now = ConfigManager.get();
		if (!old.portalColor.equalsIgnoreCase(now.portalColor) || !old.netherPortalColor.equalsIgnoreCase(now.netherPortalColor)
				|| !old.endPortalColor.equalsIgnoreCase(now.endPortalColor)) {
			SparePortalClient.redraw();  // ポータルの色はクライアントで描き直す（詳細設計 11.3）
		}
		IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
		if (server != null) {
			server.execute(() -> ResourceWorldManager.configReloadedAll(server, old));
		}
	}
}
