package com.akf.sparearth.data;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.player.EntryPoint;
import com.akf.sparearth.player.ReturnKind;
import com.akf.sparearth.player.StayRecord;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jspecify.annotations.Nullable;

import com.akf.sparearth.world.ResourceDimension;
import com.akf.sparearth.world.WorldTheme;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * 資源ワールド・資源ネザーの永続データ（詳細設計 10章）。次元ごとに 1 つ。
 * ワールド全体の保存領域（server.getDataStorage()）に data/ak_spare_earth/state.dat（資源ワールド）・
 * nether_state.dat（資源ネザー）として保存する。
 * 値を変えたら必ず setDirty() を呼ぶ。
 */
public final class ResourceWorldState extends SavedData {
	/** 1 つの group には 16 項目までしか書けないので、残りをまとめたもの。ファイルの中では、ほかの項目と同じ段に並ぶ。 */
	private record More(Optional<String> theme, Optional<Long> countFrom) {
		static final MapCodec<More> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
				Codec.STRING.optionalFieldOf("theme").forGetter(More::theme),
				Codec.LONG.optionalFieldOf("countFrom").forGetter(More::countFrom)
		).apply(i, More::new));
	}

	public static final Codec<ResourceWorldState> CODEC = RecordCodecBuilder.create(i -> i.group(
			Codec.LONG.optionalFieldOf("generation", 0L).forGetter(s -> s.generation),
			WorldStatus.CODEC.optionalFieldOf("status", WorldStatus.NONE).forGetter(s -> s.status),
			Codec.LONG.optionalFieldOf("seed", 0L).forGetter(s -> s.seed),
			Codec.LONG.optionalFieldOf("createdAt", 0L).forGetter(s -> s.createdAt),
			Codec.LONG.optionalFieldOf("deleteAt", 0L).forGetter(s -> s.deleteAt),
			Codec.LONG.optionalFieldOf("nextSeed").forGetter(s -> Optional.ofNullable(s.nextSeed)),
			BlockPos.CODEC.optionalFieldOf("spawnPos").forGetter(s -> Optional.ofNullable(s.spawnPos)),
			BlockPos.CODEC.optionalFieldOf("returnPortal").forGetter(s -> Optional.ofNullable(s.returnPortal)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, ReturnKind.CODEC).optionalFieldOf("pendingNotify", Map.of())
					.forGetter(s -> s.pendingNotify),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, EntryPoint.CODEC).optionalFieldOf("entryPoints", Map.of())
					.forGetter(s -> s.entryPoints),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, Codec.LONG).optionalFieldOf("lastEntry", Map.of())
					.forGetter(s -> s.lastEntry),
			Codec.STRING.optionalFieldOf("customName").forGetter(s -> Optional.ofNullable(s.customName)),
			Codec.STRING.optionalFieldOf("terrainPreset").forGetter(s -> Optional.ofNullable(s.terrainPreset)),
			Codec.LONG.optionalFieldOf("expireAt").forGetter(s -> Optional.ofNullable(s.expireAt)),
			Codec.unboundedMap(UUIDUtil.STRING_CODEC, StayRecord.CODEC).optionalFieldOf("stays", Map.of())
					.forGetter(s -> s.stays),
			More.CODEC.forGetter(s -> new More(Optional.ofNullable(s.theme), Optional.ofNullable(s.countFrom)))
	).apply(i, ResourceWorldState::new));

	/** 次元ごとの保存先。資源ワールドは state.dat（前の版と同じ）、資源ネザーは nether_state.dat。 */
	private static final Map<ResourceDimension, SavedDataType<ResourceWorldState>> TYPES = new EnumMap<>(ResourceDimension.class);

	static {
		for (ResourceDimension d : ResourceDimension.values()) {
			TYPES.put(d, new SavedDataType<>(ModConstants.id(d.stateId()), ResourceWorldState::new, CODEC, null));
		}
	}

	/** 今の世代番号（0 = まだ作ったことがない）。 */
	public long generation;
	public WorldStatus status = WorldStatus.NONE;
	/** 今の世代のシード値。 */
	public long seed;
	/** 作成日時（エポックミリ秒）。 */
	public long createdAt;
	/** 削除予定時刻（エポックミリ秒。INTERVAL / DAILY のときだけ。それ以外は 0）。 */
	public long deleteAt;
	/** 削除の予告を取り消したときの、次の周期の数え始め（エポックミリ秒）。無ければ createdAt から数える。世代を作るときに消す。 */
	public @Nullable Long countFrom;
	/** reset &lt;seed&gt; で指定された、次の世代のシード値。使ったら消す。 */
	public @Nullable Long nextSeed;
	/** 資源ワールドの出現位置。 */
	public @Nullable BlockPos spawnPos;
	/** 帰還用ポータルの左下（ポータルの内側の左下）。まだ作っていなければ null（詳細設計 12.1）。 */
	public @Nullable BlockPos returnPortal;
	/** 次のログインで通知する人と、戻った先の種類。 */
	public final Map<UUID, ReturnKind> pendingNotify;
	/** 入場地点（今、資源ワールドにいる人の分だけ）。 */
	public final Map<UUID, EntryPoint> entryPoints;
	/** クールダウン用の最終入場時刻（エポックミリ秒）。 */
	public final Map<UUID, Long> lastEntry;
	/** /akspareearth name で付けた今の世代の名前。無ければ設定の worldName を使う。世代を作るときに消す。 */
	public @Nullable String customName;
	/**
	 * 今の世代の地形タイプ（ワールドプリセットの ID。詳細設計 4.7）。資源ワールドだけ。世代を作るときに設定 terrainPreset から決める。
	 * 前の版で作った世代など、無ければ minecraft:normal として扱う。
	 */
	public @Nullable String terrainPreset;
	/**
	 * 今の世代だけに決めた、消える日時（エポックミリ秒。コマンド lifetime・API）。あれば設定 deletionTiming より優先する。
	 * 世代を作るときに消す。
	 */
	public @Nullable Long expireAt;
	/** 今の世代で使った滞在時間（詳細設計 7.8）。世代を作るときに消す。 */
	public final Map<UUID, StayRecord> stays;

	/** 今の世代のテーマ（WorldTheme の id。基本設計 4.5）。平常・前の版の世代・資源ネザー・資源エンドは null。 */
	public @Nullable String theme;

	public ResourceWorldState() {
		this.pendingNotify = new HashMap<>();
		this.entryPoints = new HashMap<>();
		this.lastEntry = new HashMap<>();
		this.stays = new HashMap<>();
	}

	private ResourceWorldState(long generation, WorldStatus status, long seed, long createdAt, long deleteAt,
							   Optional<Long> nextSeed, Optional<BlockPos> spawnPos, Optional<BlockPos> returnPortal,
							   Map<UUID, ReturnKind> pendingNotify, Map<UUID, EntryPoint> entryPoints,
							   Map<UUID, Long> lastEntry, Optional<String> customName, Optional<String> terrainPreset,
							   Optional<Long> expireAt, Map<UUID, StayRecord> stays, More more) {
		this.generation = generation;
		this.status = status;
		this.seed = seed;
		this.createdAt = createdAt;
		this.deleteAt = deleteAt;
		this.nextSeed = nextSeed.orElse(null);
		this.spawnPos = spawnPos.orElse(null);
		this.returnPortal = returnPortal.orElse(null);
		this.pendingNotify = new HashMap<>(pendingNotify);
		this.entryPoints = new HashMap<>(entryPoints);
		this.lastEntry = new HashMap<>(lastEntry);
		this.customName = customName.orElse(null);
		this.terrainPreset = terrainPreset.orElse(null);
		this.expireAt = expireAt.orElse(null);
		this.stays = new HashMap<>(stays);
		this.theme = more.theme().orElse(null);
		this.countFrom = more.countFrom().orElse(null);
	}

	/** 今の世代のテーマ。無い・知らない名前なら平常。 */
	public WorldTheme theme() {
		WorldTheme t = WorldTheme.byId(theme);
		return t != null ? t : WorldTheme.NORMAL;
	}

	public static ResourceWorldState get(MinecraftServer server, ResourceDimension dimension) {
		return server.getDataStorage().computeIfAbsent(TYPES.get(dimension));
	}

	/** クラッシュに備えて、すぐ保存する（状態を DELETING にしたときなど）。 */
	public void saveNow(MinecraftServer server) {
		setDirty();
		server.getDataStorage().scheduleSave();
	}
}
