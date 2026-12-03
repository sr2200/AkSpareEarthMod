package com.akf.sparearth.world;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.TestBootstrap;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class ResourceDimensionTest {
	@BeforeAll
	static void bootstrap() {
		TestBootstrap.init();
	}

	@Test
	void keys() {
		assertEquals("ak_spare_earth:resource", ResourceDimension.OVERWORLD.key().identifier().toString());
		assertEquals("ak_spare_earth:resource_nether", ResourceDimension.NETHER.key().identifier().toString());
		assertEquals("ak_spare_earth:resource_end", ResourceDimension.END.key().identifier().toString());
	}

	@Test
	void stateIdsKeepSaveCompatibility() {
		// 保存先のファイル名。変えると前の版のデータが読めなくなる
		assertEquals("state", ResourceDimension.OVERWORLD.stateId());
		assertEquals("nether_state", ResourceDimension.NETHER.stateId());
		assertEquals("end_state", ResourceDimension.END.stateId());
	}

	@Test
	void commandNames() {
		assertEquals("", ResourceDimension.OVERWORLD.commandName());
		assertEquals("nether", ResourceDimension.NETHER.commandName());
		assertEquals("end", ResourceDimension.END.commandName());
		assertEquals(ResourceDimension.values().length,
				Arrays.stream(ResourceDimension.values()).map(ResourceDimension::commandName).distinct().count());
	}

	@Test
	void ofKey() {
		for (ResourceDimension d : ResourceDimension.values()) {
			assertSame(d, ResourceDimension.of(d.key()));
		}
		assertNull(ResourceDimension.of(Level.OVERWORLD));
		assertNull(ResourceDimension.of(Level.NETHER));
		assertNull(ResourceDimension.of(Level.END));
		assertNull(ResourceDimension.of((net.minecraft.resources.ResourceKey<Level>) null));
		assertNull(ResourceDimension.of((Level) null));
	}

	@Test
	void isResourceLevel() {
		for (ResourceDimension d : ResourceDimension.values()) {
			assertTrue(ModConstants.isResourceLevel(d.key()));
		}
		assertFalse(ModConstants.isResourceLevel(Level.OVERWORLD));
		assertFalse(ModConstants.isResourceLevel(Level.NETHER));
		assertFalse(ModConstants.isResourceLevel(Level.END));
		assertFalse(ModConstants.isResourceLevel((net.minecraft.resources.ResourceKey<Level>) null));
		assertFalse(ModConstants.isResourceLevel((Level) null));
	}
}
