package dev.underworld;

import java.util.List;
import java.util.Random;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

/**
 * A huge dark cavern with three kinds of ground (soul wastes, sculk fields, ashen basalt flats),
 * a lava sea with obsidian shores, basalt pillars, bone spires, soul fire, and a sealed roof
 * hung with stalactites, amethyst and froglights.
 */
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
        SimplexOctaveGenerator zone = new SimplexOctaveGenerator(new Random(seed + 4), 2);
        zone.setScale(0.004);

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = chunkX * 16 + x;
                int wz = chunkZ * 16 + z;

                int h = 40 + (int) (floor.noise(wx, wz, 0.5, 0.5, true) * 28);   // 12..68
                int ceil = 120 + (int) (roof.noise(wx, wz, 0.5, 0.5, true) * 6); // 114..126
                double d = detail.noise(wx, wz, 0.5, 0.5, true);
                double zn = zone.noise(wx, wz, 0.5, 0.5, true);

                // ---- rock ----
                data.setBlock(x, 0, z, Material.BEDROCK);
                if (h > 5) data.setRegion(x, 1, z, x + 1, h - 3, z + 1, Material.DEEPSLATE);
                data.setRegion(x, Math.max(1, h - 3), z, x + 1, h, z + 1, Material.BLACKSTONE);
                if (h > 12 && random.nextInt(350) == 0) data.setBlock(x, 2 + random.nextInt(h - 8), z, Material.ANCIENT_DEBRIS);
                if (random.nextInt(60) == 0) data.setBlock(x, h - 1 - random.nextInt(3), z, Material.GILDED_BLACKSTONE);

                // ---- surface ----
                if (h <= LAVA_LEVEL) {
                    data.setBlock(x, h, z, d > 0.5 ? Material.MAGMA_BLOCK : Material.BLACKSTONE);
                    data.setRegion(x, h + 1, z, x + 1, LAVA_LEVEL + 1, z + 1, Material.LAVA);
                } else if (h <= LAVA_LEVEL + 2) {
                    // shoreline of the lava sea
                    data.setBlock(x, h, z, d > 0.2 ? Material.CRYING_OBSIDIAN : (d < -0.3 ? Material.MAGMA_BLOCK : Material.OBSIDIAN));
                } else {
                    boolean pillarHere = pillar.noise(wx, wz, 0.5, 0.5, true) > 0.8;
                    if (zn > 0.3) {
                        // sculk fields
                        Material top = d > 0.55 ? Material.SCULK_CATALYST : (d < -0.5 ? Material.DEEPSLATE_TILES : Material.SCULK);
                        data.setBlock(x, h, z, top);
                        if (!pillarHere && random.nextInt(140) == 0) {
                            data.setRegion(x, h + 1, z, x + 1, h + 2 + random.nextInt(4), z + 1, Material.REINFORCED_DEEPSLATE);
                        }
                    } else if (zn < -0.3) {
                        // ashen basalt flats
                        Material top = d > 0.45 ? Material.SMOOTH_BASALT : (d < -0.5 ? Material.MAGMA_BLOCK : (d < -0.1 ? Material.TUFF : Material.BASALT));
                        data.setBlock(x, h, z, top);
                        if (!pillarHere && random.nextInt(90) == 0) {
                            data.setRegion(x, h + 1, z, x + 1, h + 2 + random.nextInt(3), z + 1, Material.POLISHED_BASALT);
                        }
                    } else {
                        // soul wastes
                        boolean soulGround = d >= -0.45;
                        Material top = d > 0.35 ? Material.SOUL_SAND : (soulGround ? Material.SOUL_SOIL : Material.BASALT);
                        data.setBlock(x, h, z, top);
                        if (!pillarHere && soulGround) {
                            int roll = random.nextInt(400);
                            if (roll < 3) {
                                data.setBlock(x, h + 1, z, Material.SOUL_FIRE);
                            } else if (roll < 5) {
                                // bone spire
                                data.setRegion(x, h + 1, z, x + 1, h + 4 + random.nextInt(7), z + 1, Material.BONE_BLOCK);
                            }
                        }
                    }
                    if (pillarHere) data.setRegion(x, h + 1, z, x + 1, ceil, z + 1, Material.BASALT);
                }

                // ---- roof ----
                data.setRegion(x, ceil, z, x + 1, 127, z + 1, Material.BLACKSTONE);
                data.setBlock(x, 127, z, Material.BEDROCK);
                int roofRoll = random.nextInt(300);
                if (roofRoll < 4) {
                    data.setBlock(x, ceil - 1, z, Material.GLOWSTONE);
                } else if (roofRoll < 6) {
                    data.setBlock(x, ceil - 1, z, Material.PEARLESCENT_FROGLIGHT);
                } else if (roofRoll < 10) {
                    data.setRegion(x, ceil - 2 - random.nextInt(7), z, x + 1, ceil, z + 1, Material.BLACKSTONE); // stalactite
                } else if (roofRoll < 12) {
                    data.setRegion(x, ceil - 1 - random.nextInt(3), z, x + 1, ceil, z + 1, Material.AMETHYST_BLOCK);
                }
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
