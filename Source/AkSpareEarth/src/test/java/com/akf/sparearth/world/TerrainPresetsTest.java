package com.akf.sparearth.world;

import com.akf.sparearth.TestBootstrap;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.level.dimension.BuiltinDimensionTypes;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** 地形タイプの決め方（詳細設計 4.7）。バニラのレジストリで確かめる。 */
class TerrainPresetsTest {
	private static HolderLookup.Provider registries;

	@BeforeAll
	static void bootstrap() {
		TestBootstrap.init();
		registries = VanillaRegistries.createWorldLookup();
	}

	private static boolean usesNoise(TerrainPresets.Resolved resolved, net.minecraft.resources.ResourceKey<NoiseGeneratorSettings> key) {
		return resolved.stem().generator() instanceof NoiseBasedChunkGenerator g && g.generatorSettings().is(key);
	}

	@Test
	void normal() {
		TerrainPresets.Resolved r = TerrainPresets.resolve(registries, "minecraft:normal");
		assertEquals(TerrainPresets.DEFAULT, r.id());
		assertTrue(usesNoise(r, NoiseGeneratorSettings.OVERWORLD));
		assertNull(TerrainPresets.check(registries, "minecraft:normal"));
	}

	@Test
	void amplifiedAndLargeBiomes() {
		TerrainPresets.Resolved amplified = TerrainPresets.resolve(registries, "minecraft:amplified");
		assertEquals("minecraft:amplified", amplified.id().toString());
		assertTrue(usesNoise(amplified, NoiseGeneratorSettings.AMPLIFIED));

		TerrainPresets.Resolved large = TerrainPresets.resolve(registries, " large_biomes ");
		assertEquals("minecraft:large_biomes", large.id().toString());
		assertTrue(usesNoise(large, NoiseGeneratorSettings.LARGE_BIOMES));
		assertNull(TerrainPresets.check(registries, "large_biomes"));
	}

	@Test
	void unusablePresetsFallBackToNormal() {
		for (String id : new String[]{"minecraft:flat", "minecraft:debug_all_block_states", "minecraft:no_such_preset", "Not Valid"}) {
			TerrainPresets.Resolved r = TerrainPresets.resolve(registries, id);
			assertEquals(TerrainPresets.DEFAULT, r.id(), id);
			assertTrue(usesNoise(r, NoiseGeneratorSettings.OVERWORLD), id);
		}
		TerrainPresets.Resolved r = TerrainPresets.resolve(registries, null);
		assertEquals(TerrainPresets.DEFAULT, r.id());
	}

	@Test
	void checkReasons() {
		assertEquals("superflat is not allowed", TerrainPresets.check(registries, "minecraft:flat"));
		assertEquals("debug is not allowed", TerrainPresets.check(registries, "minecraft:debug_all_block_states"));
		assertEquals("no such world preset", TerrainPresets.check(registries, "minecraft:no_such_preset"));
		assertEquals("not a valid ID", TerrainPresets.check(registries, "Not Valid"));
	}

	@Test
	void standardAndEnd() {
		var overworld = TerrainPresets.standard(registries, false);
		assertTrue(overworld.type().is(BuiltinDimensionTypes.OVERWORLD));
		assertTrue(overworld.generator() instanceof NoiseBasedChunkGenerator g && g.generatorSettings().is(NoiseGeneratorSettings.OVERWORLD));

		var nether = TerrainPresets.standard(registries, true);
		assertTrue(nether.type().is(BuiltinDimensionTypes.NETHER));
		assertTrue(nether.generator() instanceof NoiseBasedChunkGenerator g && g.generatorSettings().is(NoiseGeneratorSettings.NETHER));

		var end = TerrainPresets.end(registries);
		assertTrue(end.type().is(BuiltinDimensionTypes.END));
		assertTrue(end.generator() instanceof NoiseBasedChunkGenerator g && g.generatorSettings().is(NoiseGeneratorSettings.END));
	}

	@Test
	void displayName() {
		assertTranslation(TerrainPresets.displayName("minecraft:amplified"), "generator.minecraft.amplified", "minecraft:amplified");
		assertTranslation(TerrainPresets.displayName("othermod:islands"), "generator.othermod.islands", "othermod:islands");
		assertTranslation(TerrainPresets.displayName(null), "generator.minecraft.normal", "minecraft:normal");
		assertTranslation(TerrainPresets.displayName("Not Valid"), "generator.minecraft.normal", "minecraft:normal");
	}

	private static void assertTranslation(Component component, String key, String fallback) {
		TranslatableContents contents = assertInstanceOf(TranslatableContents.class, component.getContents());
		assertEquals(key, contents.getKey());
		assertEquals(fallback, contents.getFallback());
	}
}
