package com.akf.sparearth.data;

import com.akf.sparearth.TestBootstrap;
import com.akf.sparearth.player.EntryPoint;
import com.akf.sparearth.player.ReturnKind;
import com.akf.sparearth.player.StayRecord;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/** 永続データ（詳細設計 10章）の保存と読み込み。 */
class ResourceWorldStateTest {
	@BeforeAll
	static void bootstrap() {
		TestBootstrap.init();
	}

	private static Tag encode(ResourceWorldState state) {
		return ResourceWorldState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow();
	}

	private static ResourceWorldState decode(Tag tag) {
		return ResourceWorldState.CODEC.parse(NbtOps.INSTANCE, tag).getOrThrow();
	}

	@Test
	void roundTrip() {
		UUID a = UUID.fromString("00000000-0000-0000-0000-00000000000a");
		UUID b = UUID.fromString("00000000-0000-0000-0000-00000000000b");
		ResourceWorldState s = new ResourceWorldState();
		s.generation = 7;
		s.status = WorldStatus.PENDING_DELETE;
		s.seed = -1234567890123L;
		s.createdAt = 1_700_000_000_000L;
		s.deleteAt = 1_700_000_600_000L;
		s.nextSeed = 42L;
		s.spawnPos = new BlockPos(10, 64, -20);
		s.returnPortal = new BlockPos(11, 65, -21);
		s.pendingNotify.put(a, ReturnKind.RESPAWN_POINT);
		s.entryPoints.put(b, new EntryPoint(Level.NETHER, new Vec3(1.5, 70, -2.5), 90f, -10f));
		s.lastEntry.put(a, 123L);
		s.customName = "採掘場";
		s.terrainPreset = "minecraft:amplified";
		s.theme = "rugged";
		s.countFrom = 1_700_000_300_000L;
		s.expireAt = 1_700_000_900_000L;
		s.stays.put(a, new StayRecord(60_000, -5_000, 99L));

		ResourceWorldState r = decode(encode(s));
		assertEquals(7, r.generation);
		assertEquals(WorldStatus.PENDING_DELETE, r.status);
		assertEquals(-1234567890123L, r.seed);
		assertEquals(1_700_000_000_000L, r.createdAt);
		assertEquals(1_700_000_600_000L, r.deleteAt);
		assertEquals(42L, r.nextSeed);
		assertEquals(new BlockPos(10, 64, -20), r.spawnPos);
		assertEquals(new BlockPos(11, 65, -21), r.returnPortal);
		assertEquals(ReturnKind.RESPAWN_POINT, r.pendingNotify.get(a));
		assertEquals(new EntryPoint(Level.NETHER, new Vec3(1.5, 70, -2.5), 90f, -10f), r.entryPoints.get(b));
		assertEquals(123L, r.lastEntry.get(a));
		assertEquals("採掘場", r.customName);
		assertEquals("minecraft:amplified", r.terrainPreset);
		assertEquals("rugged", r.theme);
		assertEquals(1_700_000_300_000L, r.countFrom);
		assertEquals(1_700_000_900_000L, r.expireAt);
		assertEquals(new StayRecord(60_000, -5_000, 99L), r.stays.get(a));
	}

	@Test
	void decodedMapsAreMutable() {
		ResourceWorldState r = decode(encode(new ResourceWorldState()));
		UUID id = UUID.randomUUID();
		r.pendingNotify.put(id, ReturnKind.WORLD_SPAWN);
		r.lastEntry.put(id, 1L);
		r.entryPoints.put(id, new EntryPoint(Level.OVERWORLD, Vec3.ZERO, 0f, 0f));
		r.stays.put(id, StayRecord.EMPTY);
		assertEquals(1, r.pendingNotify.size());
	}

	@Test
	void emptyTagGivesDefaults() {
		// 前の版のデータ・項目が足りないデータも読める
		ResourceWorldState r = decode(new CompoundTag());
		assertEquals(0, r.generation);
		assertEquals(WorldStatus.NONE, r.status);
		assertEquals(0, r.seed);
		assertEquals(0, r.deleteAt);
		assertNull(r.nextSeed);
		assertNull(r.spawnPos);
		assertNull(r.returnPortal);
		assertNull(r.customName);
		assertNull(r.terrainPreset);
		assertEquals(com.akf.sparearth.world.WorldTheme.NORMAL, r.theme());
		assertNull(r.expireAt);
		assertNull(r.countFrom);
		assertTrue(r.stays.isEmpty());
		assertTrue(r.pendingNotify.isEmpty());
		assertTrue(r.entryPoints.isEmpty());
		assertTrue(r.lastEntry.isEmpty());
	}

	@Test
	void nullFieldsAreNotWritten() {
		CompoundTag tag = (CompoundTag) encode(new ResourceWorldState());
		assertFalse(tag.contains("nextSeed"));
		assertFalse(tag.contains("spawnPos"));
		assertFalse(tag.contains("returnPortal"));
		assertFalse(tag.contains("customName"));
		assertFalse(tag.contains("terrainPreset"));
		assertFalse(tag.contains("theme"));
		assertFalse(tag.contains("countFrom"));
		assertFalse(tag.contains("expireAt"));
	}

	@Test
	void themeStaysAtTheTopLevel() {
		// theme と countFrom は別にまとめて読み書きするが、保存の形は前の版と同じ（入れ子にしない）
		ResourceWorldState s = new ResourceWorldState();
		s.theme = "rugged";
		s.countFrom = 5L;
		CompoundTag tag = (CompoundTag) encode(s);
		assertTrue(tag.contains("theme"));
		assertTrue(tag.contains("countFrom"));

		CompoundTag old = new CompoundTag();
		old.putString("theme", "rugged");
		assertEquals("rugged", decode(old).theme);
	}

	@Test
	void enumNamesKeepSaveCompatibility() {
		// 保存される名前。変えると前の版のデータが読めなくなる
		assertEquals("none", WorldStatus.NONE.getSerializedName());
		assertEquals("active", WorldStatus.ACTIVE.getSerializedName());
		assertEquals("pending_delete", WorldStatus.PENDING_DELETE.getSerializedName());
		assertEquals("deleting", WorldStatus.DELETING.getSerializedName());
		assertEquals("entry_point", ReturnKind.ENTRY_POINT.getSerializedName());
		assertEquals("respawn_point", ReturnKind.RESPAWN_POINT.getSerializedName());
		assertEquals("world_spawn", ReturnKind.WORLD_SPAWN.getSerializedName());

		CompoundTag tag = new CompoundTag();
		tag.putString("status", "deleting");
		tag.putLong("generation", 3);
		ResourceWorldState r = decode(tag);
		assertEquals(WorldStatus.DELETING, r.status);
		assertEquals(3, r.generation);
	}
}
