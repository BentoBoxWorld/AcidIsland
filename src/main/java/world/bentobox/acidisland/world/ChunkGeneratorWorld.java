package world.bentobox.acidisland.world;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.Vector;
import org.bukkit.util.noise.PerlinOctaveGenerator;
import org.eclipse.jdt.annotation.NonNull;

import world.bentobox.acidisland.AcidIsland;

/**
 * Generates the AcidIsland world
 * @author tastybento
 *
 */
public class ChunkGeneratorWorld extends ChunkGenerator {

    private record FloorMats(Material base, Material top) {
    }

    private final AcidIsland addon;
    private final Random rand = new Random();
    private final Map<Environment, WorldConfig> seaHeight = new EnumMap<>(Environment.class);
    private final Map<Vector, Material> roofChunk = new HashMap<>();
    private static final Map<Environment, FloorMats> floorMats = Map.of(Environment.NETHER,
            new FloorMats(Material.NETHERRACK, Material.SOUL_SAND), Environment.NORMAL,
            new FloorMats(Material.SANDSTONE, Material.SAND), Environment.THE_END,
            new FloorMats(Material.END_STONE, Material.END_STONE));
    // Only exist on Minecraft 26.2 and later; null on older servers
    private static final Material SULFUR = Material.getMaterial("SULFUR");
    private static final Material CINNABAR = Material.getMaterial("CINNABAR");
    private PerlinOctaveGenerator gen;
    // Populators run after vanilla decoration, so sulfur vents are not overwritten by biome features
    private final List<BlockPopulator> populators;

    private record WorldConfig(int seaHeight, Material waterBlock) {}

    /**
     * @param addon - addon
     */
    public ChunkGeneratorWorld(AcidIsland addon) {
        super();
        this.addon = addon;
        seaHeight.put(Environment.NORMAL, new WorldConfig(addon.getSettings().getSeaHeight(), addon.getSettings().getWaterBlock()));
        seaHeight.put(Environment.NETHER, new WorldConfig(addon.getSettings().getNetherSeaHeight(), addon.getSettings().getNetherWaterBlock()));
        seaHeight.put(Environment.THE_END, new WorldConfig(addon.getSettings().getEndSeaHeight(), addon.getSettings().getEndWaterBlock()));
        populators = SulfurVentPopulator.isSupported() ? List.of(new SulfurVentPopulator(addon)) : List.of();
        rand.setSeed(System.currentTimeMillis());
        gen = new PerlinOctaveGenerator((long) (rand.nextLong() * rand.nextGaussian()), 8);
        gen.setScale(1.0/30.0);
        makeNetherRoof();
    }

    /**
     * Places the sea, the ocean floor and the nether roof.
     * <p>
     * This must not be done in {@code generateNoise}. From Minecraft 26.4 the noise stage only
     * keeps air, fluids and "solid", so every solid block placed there turns into stone.
     */
    @Override
    public void generateSurface(@NonNull WorldInfo worldInfo, @NonNull Random random, int chunkX, int chunkZ, @NonNull ChunkData chunkData) {
        WorldConfig wc = seaHeight.get(worldInfo.getEnvironment());
        int sh = wc.seaHeight();
        if (sh > worldInfo.getMinHeight()) {
            chunkData.setRegion(0, worldInfo.getMinHeight() + 1, 0, 16, sh + 1, 16, wc.waterBlock());
            // Add some noise
            if (addon.getSettings().isOceanFloor()) {
                chunkData.setRegion(0, worldInfo.getMinHeight(), 0, 16, worldInfo.getMinHeight() + 1, 16, Material.BEDROCK);
                addNoise(worldInfo, chunkX, chunkZ, chunkData);
            }
        }
        if (worldInfo.getEnvironment().equals(Environment.NETHER) && addon.getSettings().isNetherRoof()) {
            roofChunk.forEach((k,v) -> chunkData.setBlock(k.getBlockX(), worldInfo.getMaxHeight() + k.getBlockY(), k.getBlockZ(), v));
        }
    }

    private void addNoise(@NonNull WorldInfo worldInfo, int chunkX, int chunkZ, @NonNull ChunkData chunkData) {
        FloorMats mats = floorMats.get(worldInfo.getEnvironment());
        boolean overworld = worldInfo.getEnvironment().equals(Environment.NORMAL);
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                int n = (int)(25 * gen.noise((chunkX << 4) + (double)x, (chunkZ << 4) + (double)z, 0.5, 0.5, true));
                int top = 25 + n;
                for (int y = worldInfo.getMinHeight(); y < top; y++) {
                    chunkData.setBlock(x, y, z, rand.nextBoolean() ? mats.top() : mats.base());
                }
                if (overworld && top - 1 > worldInfo.getMinHeight()) {
                    chunkData.setBlock(x, top - 1, z, floorSurface());
                }
            }
        }
        // Make an solid base so sand doesn't fall into the void
        chunkData.setRegion(0, worldInfo.getMinHeight(), 0, 16, worldInfo.getMinHeight() + 1 , 16, Material.BEDROCK);
    }

    /**
     * Picks the ocean floor surface block: mostly sand, broken up with gravel and tuff
     * patches, the odd magma block bubbling away, and on Minecraft 26.2+ scatterings
     * of sulfur and cinnabar as found around vanilla sulfur springs
     */
    private Material floorSurface() {
        int r = rand.nextInt(100);
        Material m;
        if (r < 55) {
            m = Material.SAND;
        } else if (r < 70) {
            m = Material.GRAVEL;
        } else if (r < 80) {
            m = Material.SANDSTONE;
        } else if (r < 88) {
            m = Material.TUFF;
        } else if (r < 93) {
            m = Material.MAGMA_BLOCK;
        } else if (r < 97) {
            m = SULFUR == null ? Material.GRAVEL : SULFUR;
        } else {
            m = CINNABAR == null ? Material.TUFF : CINNABAR;
        }
        return m;
    }

    @Override
    public boolean shouldGenerateNoise() {
        return false;
    }
    @Override
    public boolean shouldGenerateSurface()  {
        return addon.getSettings().isOceanFloor();
    }
    @Override
    public boolean shouldGenerateCaves()  {
        return addon.getSettings().isMakeCaves();
    }
    @Override
    public boolean shouldGenerateDecorations()  {
        return addon.getSettings().isMakeDecorations();
    }
    @Override
    public boolean shouldGenerateMobs()  {
        return true;
    }
    @Override
    public boolean shouldGenerateStructures()  {
        return addon.getSettings().isMakeStructures();
    }

    @Override
    public BiomeProvider getDefaultBiomeProvider(WorldInfo worldInfo) {
        return addon.getBiomeProvider();
    }

    // This needs to be set to return true to override minecraft's default
    // behavior
    @Override
    public boolean canSpawn(World world, int x, int z) {
        return true;
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(final World world) {
        return populators;
    }

    /*
     * Nether Section
     */
    private void makeNetherRoof() {
        for (int x = 0; x < 16; x++) {
            for (int z = 0; z < 16; z++) {
                setBlock(x, -1, z, Material.BEDROCK);
                makeBedrockLayers(x, z);
                makeNetherrackLayers(x, z);
                makeGlowstoneLayer(x, z);
            }
        }
    }

    /** Layers y=2..4: solid bedrock where noise > 0. */
    private void makeBedrockLayers(int x, int z) {
        for (int y = 2; y < 5; y++) {
            if (gen.noise(x, -y, z, 0.5, 0.5) > 0D) {
                setBlock(x, -y, z, Material.BEDROCK);
            }
        }
    }

    /** Layers y=5..7: netherrack or air based on noise. */
    private void makeNetherrackLayers(int x, int z) {
        for (int y = 5; y < 8; y++) {
            Material m = gen.noise(x, -y, z, 0.5, 0.5) > 0D ? Material.NETHERRACK : Material.AIR;
            setBlock(x, -y, z, m);
        }
    }

    /** Layer y=8: glowstone blobs or air based on noise. */
    private void makeGlowstoneLayer(int x, int z) {
        if (gen.noise(x, -8, z, rand.nextFloat(), rand.nextFloat()) > 0.5D) {
            placeGlowstoneBlob(x, z);
            setBlock(x, -8, z, Material.GLOWSTONE);
        } else {
            setBlock(x, -8, z, Material.AIR);
        }
    }

    private void placeGlowstoneBlob(int x, int z) {
        switch (rand.nextInt(4)) {
            case 1 -> {
                setBlock(x, -8, z, Material.GLOWSTONE);
                if (x < 14 && z < 14) {
                    setBlock(x + 1, -8, z + 1, Material.GLOWSTONE);
                    setBlock(x + 2, -8, z + 2, Material.GLOWSTONE);
                    setBlock(x + 1, -8, z + 2, Material.GLOWSTONE);
                }
            }
            case 2 -> {
                // Stalactite
                for (int i = 0; i < rand.nextInt(10); i++) {
                    setBlock(x, -8 - i, z, Material.GLOWSTONE);
                }
            }
            case 3 -> {
                setBlock(x, -8, z, Material.GLOWSTONE);
                if (x > 3 && z > 3) {
                    for (int xx = 0; xx < 3; xx++) {
                        for (int zz = 0; zz < 3; zz++) {
                            setBlock(x - xx, -8 - rand.nextInt(2), z - zz, Material.GLOWSTONE);
                        }
                    }
                }
            }
            default -> setBlock(x, -8, z, Material.GLOWSTONE);
        }
    }

    private void setBlock(int x, int y, int z, Material m) {
        roofChunk.put(new Vector(x, y, z), m);
    }

}
