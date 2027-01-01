package world.bentobox.acidisland.listeners;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.World.Environment;
import org.bukkit.block.Block;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitScheduler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockbukkit.mockbukkit.MockBukkit;
import org.mockbukkit.mockbukkit.ServerMock;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import com.earth2me.essentials.Essentials;
import com.earth2me.essentials.User;

import world.bentobox.acidisland.AISettings;
import world.bentobox.acidisland.AcidIsland;
import world.bentobox.bentobox.BentoBox;
import world.bentobox.bentobox.managers.IslandWorldManager;
import world.bentobox.bentobox.managers.IslandsManager;
import world.bentobox.bentobox.managers.PlayersManager;
import world.bentobox.bentobox.util.Util;

/**
 * @author tastybento
 *
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
public class LavaCheckTest {
    @Mock
    private AcidIsland addon;
    @Mock
    private BukkitScheduler scheduler;
    private AISettings settings;
    @Mock
    private Location from;
    @Mock
    private Location to;
    @Mock
    private World world;
    @Mock
    private Location location;
    @Mock
    private PlayersManager pm;
    @Mock
    private Block block;
    @Mock
    private Block airBlock;
    @Mock
    private Block solidBlock;
    @Mock
    private PlayerInventory inv;
    @Mock
    private ItemMeta itemMeta;
    @Mock
    private PluginManager pim;
    @Mock
    private Essentials essentials;
    @Mock
    private User essentialsUser;
    @Mock
    private BentoBox plugin;
    @Mock
    private IslandWorldManager iwm;
    @Mock
    private IslandsManager im;

    private LavaCheck lc;

    private ServerMock server;
    private MockedStatic<Bukkit> mockedBukkit;
    private MockedStatic<Util> mockedUtil;

    @BeforeEach
    void setUp() {
        server = MockBukkit.mock();
        mockedBukkit = Mockito.mockStatic(Bukkit.class, Mockito.RETURNS_DEEP_STUBS);
        mockedBukkit.when(Bukkit::getMinecraftVersion).thenReturn("1.21.11");
        mockedBukkit.when(Bukkit::getServer).thenReturn(server);
        mockedBukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        settings = new AISettings();
        when(addon.getSettings()).thenReturn(settings);
        when(addon.getOverWorld()).thenReturn(world);
        // Blocks
        when(block.getType()).thenReturn(Material.WATER);
        when(block.getWorld()).thenReturn(world);
        when(block.getLocation()).thenReturn(location);
        when(airBlock.getWorld()).thenReturn(world);

        mockedUtil = Mockito.mockStatic(Util.class);
        mockedUtil.when(() -> Util.getWorld(any())).thenAnswer(arg -> arg.getArgument(0, World.class));

        // CUT
        lc = new LavaCheck(addon);
    }

    @AfterEach
    void tearDown() {
        mockedUtil.closeOnDemand();
        mockedBukkit.closeOnDemand();
        Mockito.framework().clearInlineMocks();
        MockBukkit.unmock();
    }

    /**
     * Test method for {@link world.bentobox.acidisland.listeners.LavaCheck#onCleanstoneGen(org.bukkit.event.block.BlockFromToEvent)}.
     */
    @Test
    void testOnCleanstoneGen() {
        ArgumentCaptor<Runnable> argument = ArgumentCaptor.forClass(Runnable.class);

        BlockFromToEvent e = new BlockFromToEvent(airBlock, block);
        lc.onCleanstoneGen(e);

        verify(scheduler).runTask(any(), argument.capture());
        // make block now be stone
        when(block.getType()).thenReturn(Material.STONE);
        // Run runnable
        argument.getValue().run();
        verify(block).setType(Material.WATER);
        verify(world).playSound(location, Sound.ENTITY_CREEPER_PRIMED, 1F, 2F);
    }

    /**
     * Test method for {@link world.bentobox.acidisland.listeners.LavaCheck#onCleanstoneGen(org.bukkit.event.block.BlockFromToEvent)}.
     */
    @Test
    void testOnCleanstoneGenNoStone() {
        ArgumentCaptor<Runnable> argument = ArgumentCaptor.forClass(Runnable.class);

        BlockFromToEvent e = new BlockFromToEvent(airBlock, block);
        lc.onCleanstoneGen(e);

        verify(scheduler).runTask(any(), argument.capture());
        // make block now be obsidian
        when(block.getType()).thenReturn(Material.OBSIDIAN);
        // Run runnable
        argument.getValue().run();
        verify(block, never()).setType(any());
        verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(),anyFloat());
    }

    /**
     * Test method for {@link world.bentobox.acidisland.listeners.LavaCheck#onCleanstoneGen(org.bukkit.event.block.BlockFromToEvent)}.
     */
    @Test
    void testOnCleanstoneGenWrongWorld() {
        when(block.getWorld()).thenReturn(Mockito.mock(World.class));
        when(airBlock.getWorld()).thenReturn(Mockito.mock(World.class));
        BlockFromToEvent e = new BlockFromToEvent(airBlock, block);
        lc.onCleanstoneGen(e);
        verify(block, never()).setType(any());
        verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(),anyFloat());
    }


    /**
     * Test method for {@link world.bentobox.acidisland.listeners.LavaCheck#onCleanstoneGen(org.bukkit.event.block.BlockFromToEvent)}.
     */
    @Test
    void testOnCleanstoneGenNotWater() {
        when(block.getType()).thenReturn(Material.LAVA);

        BlockFromToEvent e = new BlockFromToEvent(airBlock, block);
        lc.onCleanstoneGen(e);
        verify(block, never()).setType(any());
        verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(),anyFloat());
    }

    /**
     * Test method for {@link world.bentobox.acidisland.listeners.LavaCheck#onCleanstoneGen(org.bukkit.event.block.BlockFromToEvent)}.
     */
    @Test
    void testOnCleanstoneGenNoAcid() {
        // No acid damage
        settings.setAcidDamage(0);

        BlockFromToEvent e = new BlockFromToEvent(airBlock, block);
        lc.onCleanstoneGen(e);

        verify(block, never()).setType(any());
        verify(world, never()).playSound(any(Location.class), any(Sound.class), anyFloat(),anyFloat());
    }

    /**
     * Test that stone is only kept in the world where the acid does no damage.
     */
    @Test
    void testOnCleanstoneGenNoAcidInNether() {
        settings.setAcidDamageNether(0);
        BlockFromToEvent e = new BlockFromToEvent(airBlock, block);

        when(world.getEnvironment()).thenReturn(Environment.NETHER);
        lc.onCleanstoneGen(e);
        verify(scheduler, never()).runTask(any(), any(Runnable.class));

        when(world.getEnvironment()).thenReturn(Environment.NORMAL);
        lc.onCleanstoneGen(e);
        verify(scheduler).runTask(any(), any(Runnable.class));
    }
}
