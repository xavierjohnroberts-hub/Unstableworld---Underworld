package dev.underworld;

import java.util.List;
import java.util.Random;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.block.Biome;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

/**
 * The Underworld: a vast cavern under a sealed roof, made of
 *   soul wastes, sculk fields, ashen badlands with crystal spikes, warped and crimson groves,
 *   giant snowy forests, void islands, a lava sea with volcano islands,
 *   the Great Chasm (bottomless) and the Labyrinth.
 */
public class UnderworldGenerator extends ChunkGenerator {

    private static final int LAVA_LEVEL = 31;

    // The Labyrinth: a square maze. Entrances are along its south and east edges.
    public static final int MAZE_MIN_X = 800, MAZE_MIN_Z = 800, MAZE_SIZE = 512, MAZE_CELL = 8, MAZE_FLOOR = 45;
    // The Great Chasm: runs east-west around this z, between these x values.
    public static final int CHASM_Z = -700, CHASM_MIN_X = -4200, CHASM_MAX_X = 4200;

    enum Zone { SOUL, SCULK, ASH, WARPED, CRIMSON, SNOW, VOID }

    private volatile Noise noise;
    private BlockData spruceLeaves;
    private BlockData returnPortal;

    /** Noise generators are built once per world seed and shared by terrain and biomes. */
    private static final class Noise {
        final long seed;
        final SimplexOctaveGenerator floor, roof, detail, pillar, zoneA, zoneB, island, volcano;

        Noise(long seed) {
            this.seed = seed;
            floor = gen(seed, 6, 0.008);
            roof = gen(seed + 1, 3, 0.02);
            detail = gen(seed + 2, 2, 0.06);
            pillar = gen(seed + 3, 1, 0.045);
            zoneA = gen(seed + 4, 2, 0.003);
            zoneB = gen(seed + 5, 2, 0.005);
            island = gen(seed + 6, 3, 0.02);
            volcano = gen(seed + 7, 2, 0.012);
        }

        private static SimplexOctaveGenerator gen(long seed, int octaves, double scale) {
            SimplexOctaveGenerator g = new SimplexOctaveGenerator(new Random(seed), octaves);
            g.setScale(scale);
            return g;
        }

        int floorHeight(int x, int z) {
            return 40 + (int) (floor.noise(x, z, 0.5, 0.5, true) * 28); // 12..68
        }

        Zone zone(int x, int z) {
            double a = zoneA.noise(x, z, 0.5, 0.5, true);
            if (a > 0.42) return Zone.VOID;
            if (a > 0.16) return Zone.SNOW;
            if (a < -0.42) return Zone.ASH;
            if (a < -0.16) return Zone.SCULK;
            double b = zoneB.noise(x, z, 0.5, 0.5, true);
            if (b > 0.3) return Zone.WARPED;
            if (b < -0.3) return Zone.CRIMSON;
            return Zone.SOUL;
        }
    }

    private Noise noise(long seed) {
        Noise n = noise;
        if (n == null || n.seed != seed) {
            synchronized (this) {
                n = noise;
                if (n == null || n.seed != seed) {
                    n = new Noise(seed);
                    noise = n;
                }
            }
        }
        return n;
    }

    public static boolean inMaze(int x, int z) {
        return x >= MAZE_MIN_X && x < MAZE_MIN_X + MAZE_SIZE && z >= MAZE_MIN_Z && z < MAZE_MIN_Z + MAZE_SIZE;
    }

    private static boolean inChasm(int x, int z) {
        if (x < CHASM_MIN_X || x > CHASM_MAX_X) return false;
        double centre = CHASM_Z + 90 * Math.sin(x / 350.0) + 25 * Math.sin(x / 47.0);
        double width = 9 + 5 * Math.sin(x / 130.0);
        // taper to a point at both ends
        double endDistance = Math.min(x - CHASM_MIN_X, CHASM_MAX_X - x);
        if (endDistance < 60) width *= endDistance / 60.0;
        return Math.abs(z - centre) < width;
    }

    /** Is this maze column a wall? A "binary tree" maze: every cell opens either north or west. */
    private static boolean mazeWall(long seed, int x, int z) {
        int lx = x - MAZE_MIN_X, lz = z - MAZE_MIN_Z;
        int cx = lx / MAZE_CELL, cz = lz / MAZE_CELL;
        int ix = lx % MAZE_CELL, iz = lz % MAZE_CELL;
        boolean westBand = ix < 2, northBand = iz < 2;
        if (!westBand && !northBand) return false;
        if (westBand && northBand) return true;
        long hash = seed ^ (cx * 73428767L) ^ (cz * 912931L);
        hash ^= (hash >>> 13);
        hash *= 0x5DEECE66DL;
        hash ^= (hash >>> 17);
        boolean openNorth;
        if (cx == 0 && cz == 0) return true;      // corner cell: both walls closed
        else if (cx == 0) openNorth = true;
        else if (cz == 0) openNorth = false;
        else openNorth = (hash & 1L) == 0;
        return northBand ? !openNorth : openNorth; // the band that is not opened stays a wall
    }

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        Noise n = noise(info.getSeed());
        if (spruceLeaves == null) spruceLeaves = Bukkit.createBlockData(Material.SPRUCE_LEAVES, "[persistent=true]");

        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int wx = chunkX * 16 + x;
                int wz = chunkZ * 16 + z;
                int ceil = 120 + (int) (n.roof.noise(wx, wz, 0.5, 0.5, true) * 6); // 114..126
                double d = n.detail.noise(wx, wz, 0.5, 0.5, true);
                boolean inner = x >= 2 && x <= 13 && z >= 2 && z <= 13; // room for a tree inside this chunk

                // ---- roof (everywhere) ----
                data.setRegion(x, ceil, z, x + 1, 127, z + 1, Material.BLACKSTONE);
                data.setBlock(x, 127, z, Material.BEDROCK);

                // ---- the Labyrinth ----
                if (inMaze(wx, wz)) {
                    data.setBlock(x, 0, z, Material.BEDROCK);
                    data.setRegion(x, 1, z, x + 1, MAZE_FLOOR, z + 1, Material.DEEPSLATE);
                    if (mazeWall(info.getSeed(), wx, wz)) {
                        data.setRegion(x, MAZE_FLOOR, z, x + 1, ceil, z + 1, Material.DEEPSLATE_BRICKS);
                        if (random.nextInt(12) == 0) data.setBlock(x, MAZE_FLOOR + 1 + random.nextInt(40), z, Material.CRACKED_DEEPSLATE_BRICKS);
                    } else {
                        data.setBlock(x, MAZE_FLOOR, z, d > 0.3 ? Material.DEEPSLATE_TILES : Material.POLISHED_DEEPSLATE);
                        int ix = (wx - MAZE_MIN_X) % MAZE_CELL, iz = (wz - MAZE_MIN_Z) % MAZE_CELL;
                        if (ix == 5 && iz == 5 && random.nextInt(5) == 0) data.setBlock(x, MAZE_FLOOR + 1, z, Material.SOUL_LANTERN);
                    }
                    continue;
                }

                // ---- the Great Chasm: nothing at all, straight into the void ----
                if (inChasm(wx, wz)) continue;

                Zone zone = n.zone(wx, wz);
                int h = n.floorHeight(wx, wz);

                // ---- void islands ----
                if (zone == Zone.VOID) {
                    double i = n.island.noise(wx, wz, 0.5, 0.5, true);
                    if (i > 0.3) {
                        int top = 50 + h / 2;                                   // 56..84
                        int thickness = Math.min(26, 2 + (int) ((i - 0.3) * 70));
                        data.setRegion(x, top - thickness, z, x + 1, top, z + 1, Material.DEEPSLATE);
                        data.setRegion(x, Math.max(top - thickness, top - 3), z, x + 1, top, z + 1, Material.STONE);
                        data.setBlock(x, top, z, d > 0.4 ? Material.MOSSY_COBBLESTONE : (d < -0.4 ? Material.ANDESITE : Material.COBBLESTONE));
                        if (random.nextInt(160) == 0) data.setBlock(x, top + 1, z, Material.AMETHYST_BLOCK);
                    }
                    continue;
                }

                // ---- rock ----
                data.setBlock(x, 0, z, Material.BEDROCK);
                if (h > 5) data.setRegion(x, 1, z, x + 1, h - 3, z + 1, Material.DEEPSLATE);
                data.setRegion(x, Math.max(1, h - 3), z, x + 1, h, z + 1, Material.BLACKSTONE);
                if (h > 12 && random.nextInt(350) == 0) data.setBlock(x, 2 + random.nextInt(h - 8), z, Material.ANCIENT_DEBRIS);
                if (random.nextInt(60) == 0) data.setBlock(x, h - 1 - random.nextInt(3), z, Material.GILDED_BLACKSTONE);

                // ---- lava sea and volcano islands ----
                if (h <= LAVA_LEVEL) {
                    data.setBlock(x, h, z, d > 0.5 ? Material.MAGMA_BLOCK : Material.BLACKSTONE);
                    double v = n.volcano.noise(wx, wz, 0.5, 0.5, true);
                    if (v > 0.55) {
                        int top = LAVA_LEVEL + 1 + (int) ((v - 0.55) * 120);   // rises to about +55
                        if (v > 0.9) {
                            // crater
                            int rim = LAVA_LEVEL + 1 + (int) (0.35 * 120);
                            data.setRegion(x, h + 1, z, x + 1, rim - 4, z + 1, Material.BLACKSTONE);
                            data.setRegion(x, rim - 4, z, x + 1, rim - 1, z + 1, Material.LAVA);
                        } else {
                            data.setRegion(x, h + 1, z, x + 1, top, z + 1, d > 0.2 ? Material.BASALT : Material.BLACKSTONE);
                            data.setBlock(x, top, z, d > 0.45 ? Material.MAGMA_BLOCK : (d < -0.3 ? Material.SMOOTH_BASALT : Material.BLACKSTONE));
                            if (random.nextInt(170) == 0) {
                                data.setRegion(x, top + 1, z, x + 1, top + 3 + random.nextInt(3), z + 1, Material.DARK_OAK_LOG); // dead tree
                            }
                        }
                    } else {
                        data.setRegion(x, h + 1, z, x + 1, LAVA_LEVEL + 1, z + 1, Material.LAVA);
                    }
                    continue;
                }

                // ---- shoreline ----
                if (h <= LAVA_LEVEL + 2) {
                    data.setBlock(x, h, z, d > 0.2 ? Material.CRYING_OBSIDIAN : (d < -0.3 ? Material.MAGMA_BLOCK : Material.OBSIDIAN));
                    if (random.nextInt(45) == 0) {
                        // golden crystals beside the lava
                        data.setBlock(x, h, z, Material.OCHRE_FROGLIGHT);
                        data.setRegion(x, h + 1, z, x + 1, h + 3 + random.nextInt(4), z + 1, Material.YELLOW_STAINED_GLASS);
                    }
                    continue;
                }

                // ---- surface by biome ----
                boolean pillarHere = zone != Zone.SNOW && n.pillar.noise(wx, wz, 0.5, 0.5, true) > 0.8;
                switch (zone) {
                    case SCULK -> {
                        Material top = d > 0.55 ? Material.SCULK_CATALYST : (d < -0.5 ? Material.DEEPSLATE_TILES : Material.SCULK);
                        data.setBlock(x, h, z, top);
                        if (!pillarHere && random.nextInt(140) == 0) {
                            data.setRegion(x, h + 1, z, x + 1, h + 2 + random.nextInt(4), z + 1, Material.REINFORCED_DEEPSLATE);
                        }
                    }
                    case ASH -> {
                        // ashen badlands with green crystal spikes
                        Material top = d > 0.45 ? Material.SMOOTH_BASALT : (d < -0.5 ? Material.COAL_BLOCK : (d < -0.1 ? Material.TUFF : Material.BASALT));
                        data.setBlock(x, h, z, top);
                        if (!pillarHere && inner && random.nextInt(110) == 0) {
                            int height = 5 + random.nextInt(10);
                            data.setRegion(x - 1, h + 1, z, x + 2, h + 1 + height / 3, z + 1, Material.GREEN_STAINED_GLASS);
                            data.setRegion(x, h + 1, z - 1, x + 1, h + 1 + height / 3, z + 2, Material.GREEN_STAINED_GLASS);
                            data.setRegion(x, h + 1, z, x + 1, h + 1 + height, z + 1, Material.GREEN_STAINED_GLASS);
                            data.setBlock(x, h + 1 + height, z, Material.LIME_STAINED_GLASS);
                            data.setBlock(x, h, z, Material.VERDANT_FROGLIGHT);
                        }
                    }
                    case WARPED -> {
                        data.setBlock(x, h, z, d < -0.55 ? Material.WARPED_WART_BLOCK : Material.WARPED_NYLIUM);
                        if (!pillarHere && d >= -0.55) {
                            int roll = random.nextInt(100);
                            if (roll < 2 && inner) fungusTree(data, random, x, h + 1, z, Material.WARPED_STEM, Material.WARPED_WART_BLOCK);
                            else if (roll < 14) data.setBlock(x, h + 1, z, Material.WARPED_ROOTS);
                            else if (roll < 22) data.setBlock(x, h + 1, z, Material.NETHER_SPROUTS);
                            else if (roll < 24) data.setBlock(x, h + 1, z, Material.WARPED_FUNGUS);
                        }
                    }
                    case CRIMSON -> {
                        data.setBlock(x, h, z, d < -0.55 ? Material.NETHER_WART_BLOCK : Material.CRIMSON_NYLIUM);
                        if (!pillarHere && d >= -0.55) {
                            int roll = random.nextInt(100);
                            if (roll < 2 && inner) fungusTree(data, random, x, h + 1, z, Material.CRIMSON_STEM, Material.NETHER_WART_BLOCK);
                            else if (roll < 14) data.setBlock(x, h + 1, z, Material.CRIMSON_ROOTS);
                            else if (roll < 16) data.setBlock(x, h + 1, z, Material.CRIMSON_FUNGUS);
                        }
                    }
                    case SNOW -> {
                        // giant snowy forest
                        data.setRegion(x, h - 2, z, x + 1, h, z + 1, Material.PACKED_ICE);
                        data.setBlock(x, h, z, d < -0.6 ? Material.BLUE_ICE : Material.SNOW_BLOCK);
                        int roll = random.nextInt(100);
                        if (roll < 3 && inner) giantSpruce(data, random, x, h + 1, z);
                        else if (roll < 40 && d >= -0.6) data.setBlock(x, h + 1, z, Material.SNOW);
                    }
                    default -> {
                        boolean soulGround = d >= -0.45;
                        Material top = d > 0.35 ? Material.SOUL_SAND : (soulGround ? Material.SOUL_SOIL : Material.BASALT);
                        data.setBlock(x, h, z, top);
                        if (!pillarHere && soulGround) {
                            int roll = random.nextInt(400);
                            if (roll < 3) {
                                data.setBlock(x, h + 1, z, Material.SOUL_FIRE);
                            } else if (roll < 5) {
                                data.setRegion(x, h + 1, z, x + 1, h + 4 + random.nextInt(7), z + 1, Material.BONE_BLOCK); // bone spire
                            }
                        }
                    }
                }
                if (pillarHere) data.setRegion(x, h + 1, z, x + 1, ceil, z + 1, Material.BASALT);

                // ---- things hanging from the roof ----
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

        maybeReturnPortal(n, info.getSeed(), chunkX, chunkZ, data);
    }

    /** Roughly one chunk in 260 holds a lit crying obsidian portal: the way home. */
    private void maybeReturnPortal(Noise n, long seed, int chunkX, int chunkZ, ChunkData data) {
        long hash = seed ^ (chunkX * 341873128712L) ^ (chunkZ * 132897987541L);
        hash ^= (hash >>> 15);
        hash *= 0x5DEECE66DL;
        hash ^= (hash >>> 19);
        if (Math.floorMod(hash, 260L) != 0) return;

        int z = 8;
        int base = 0;
        for (int x = 6; x <= 9; x++) {
            int wx = chunkX * 16 + x, wz = chunkZ * 16 + z;
            if (inMaze(wx, wz) || inChasm(wx, wz) || n.zone(wx, wz) == Zone.VOID) return;
            int h = n.floorHeight(wx, wz);
            if (h <= LAVA_LEVEL + 2) return;
            base = Math.max(base, h + 1);
        }
        if (base + 6 > 108) return;

        if (returnPortal == null) returnPortal = Bukkit.createBlockData(Material.NETHER_PORTAL, "[axis=x]");
        data.setRegion(5, base - 8, z - 1, 11, base, z + 2, Material.BLACKSTONE);        // footing
        data.setRegion(5, base, z - 1, 11, base + 6, z + 2, Material.AIR);               // clear space
        data.setRegion(6, base, z, 10, base + 5, z + 1, Material.CRYING_OBSIDIAN);       // 4 x 5 frame
        data.setRegion(7, base + 1, z, 9, base + 4, z + 1, returnPortal);                // 2 x 3 portal
    }

    /** A small huge-fungus: a stem with a wart cap and a shroomlight. Only called away from chunk edges. */
    private void fungusTree(ChunkData data, Random random, int x, int y, int z, Material stem, Material cap) {
        int height = 4 + random.nextInt(5);
        if (y + height + 2 > 108) return;
        data.setRegion(x - 2, y + height - 2, z - 2, x + 3, y + height - 1, z + 3, cap);
        data.setRegion(x - 1, y + height - 1, z - 1, x + 2, y + height + 1, z + 2, cap);
        data.setRegion(x, y, z, x + 1, y + height, z + 1, stem);
        data.setBlock(x + (random.nextBoolean() ? 1 : -1), y + height - 2, z, Material.SHROOMLIGHT);
    }

    /** A very tall snow-capped spruce. Only called away from chunk edges. */
    private void giantSpruce(ChunkData data, Random random, int x, int y, int z) {
        int height = 14 + random.nextInt(13);
        if (y + height + 4 > 108) height = 108 - y - 4;
        if (height < 8) return;
        for (int ly = y + 4; ly < y + height; ly++) {
            int radius = ((y + height - ly) % 4 < 2) ? 2 : 1;
            data.setRegion(x - radius, ly, z - radius, x + radius + 1, ly + 1, z + radius + 1, spruceLeaves);
        }
        data.setRegion(x, y + height, z, x + 1, y + height + 2, z + 1, spruceLeaves);
        data.setBlock(x, y + height + 2, z, Material.SNOW);
        data.setRegion(x, y, z, x + 1, y + height, z + 1, Material.SPRUCE_LOG);
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return new BiomeProvider() {
            @Override
            public Biome getBiome(WorldInfo info, int x, int y, int z) {
                Noise n = noise(info.getSeed());
                if (inMaze(x, z)) return Biome.DEEP_DARK;
                Zone zone = n.zone(x, z);
                if (zone != Zone.VOID && n.floorHeight(x, z) <= LAVA_LEVEL) return Biome.BASALT_DELTAS;
                return switch (zone) {
                    case SCULK -> Biome.DEEP_DARK;
                    case ASH -> Biome.BASALT_DELTAS;
                    case WARPED -> Biome.WARPED_FOREST;
                    case CRIMSON -> Biome.CRIMSON_FOREST;
                    case SNOW -> Biome.SNOWY_TAIGA;
                    case VOID -> Biome.THE_VOID;
                    default -> Biome.SOUL_SAND_VALLEY;
                };
            }

            @Override
            public List<Biome> getBiomes(WorldInfo info) {
                return List.of(Biome.SOUL_SAND_VALLEY, Biome.DEEP_DARK, Biome.BASALT_DELTAS, Biome.WARPED_FOREST,
                        Biome.CRIMSON_FOREST, Biome.SNOWY_TAIGA, Biome.THE_VOID);
            }
        };
    }
}
