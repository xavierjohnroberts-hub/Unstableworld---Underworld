package dev.underworld;

import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

/** A huge dark cavern: soul-sand plains, a lava sea, basalt pillars and a sealed roof. */
public class UnderworldGenerator extends ChunkGenerator {

    private static final int LAVA_LEVEL = 31;

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        long seed = info.getSeed();
        SimplexOctaveGenerator floor = new SimplexOctaveGenerator(new Random(seed), 6);
        floor.setScale(0.008);
        SimplexOctaveGenerator roof = new SimplexOctaveGenerator(new Random(seed + 1), 3);
        roof.setScale(0.02);
        SimplexOctaveGenerator detail = new SimplexOctaveGenerator(new Random(seed + 2), 2);
        detail.setScale(0.06);
        SimplexOctaveGenerator pillar = new SimplexOctaveGenerator(new Random(seed + 3), 1);
        pillar.setScale(0.045);

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = chunkX * 16 + x;
                int wz = chunkZ * 16 + z;

                int h = 40 + (int) (floor.noise(wx, wz, 0.5, 0.5, true) * 28);   // 12..68
                int ceil = 120 + (int) (roof.noise(wx, wz, 0.5, 0.5, true) * 6); // 114..126
                double d = detail.noise(wx, wz, 0.5, 0.5, true);

                data.setBlock(x, 0, z, Material.BEDROCK);
                if (h > 5) data.setRegion(x, 1, z, x + 1, h - 3, z + 1, Material.DEEPSLATE);
                data.setRegion(x, Math.max(1, h - 3), z, x + 1, h, z + 1, Material.BLACKSTONE);

                if (h <= LAVA_LEVEL) {
                    data.setBlock(x, h, z, d > 0.5 ? Material.MAGMA_BLOCK : Material.BLACKSTONE);
                    data.setRegion(x, h + 1, z, x + 1, LAVA_LEVEL + 1, z + 1, Material.LAVA);
                } else {
                    Material top = d > 0.35 ? Material.SOUL_SAND : (d < -0.45 ? Material.BASALT : Material.SOUL_SOIL);
                    data.setBlock(x, h, z, top);
                    if (pillar.noise(wx, wz, 0.5, 0.5, true) > 0.8) {
                        data.setRegion(x, h + 1, z, x + 1, ceil, z + 1, Material.BASALT);
                    }
                }

                data.setRegion(x, ceil, z, x + 1, 127, z + 1, Material.BLACKSTONE);
                data.setBlock(x, 127, z, Material.BEDROCK);
                if (random.nextInt(70) == 0) data.setBlock(x, ceil - 1, z, Material.GLOWSTONE);
            }
        }
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo info, int x, int y, int z) {
                return Biome.SOUL_SAND_VALLEY;
            }

            @Override
            public List<Biome> getBiomes(WorldInfo info) {
                return List.of(Biome.SOUL_SAND_VALLEY);
            }
        };
    }
}
