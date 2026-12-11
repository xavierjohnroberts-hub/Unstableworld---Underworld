package dev.underworld;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityPortalEnterEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * Crying obsidian portals.
 * Outside the Underworld: build a frame of crying obsidian, light it with flint and steel, step in -> the Underworld (one way).
 * Inside the Underworld: find a crying obsidian portal and step in -> home.
 */
public class PortalListener implements Listener {

    private static final int MAX_SIZE = 21;
    private static final BlockFace[] SIDES = {BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST};

    private final UnderworldPlugin plugin;
    private final EntryListener entry;
    private final Map<UUID, int[]> charging = new HashMap<>();   // {ticks inside, last tick seen}
    private final Map<UUID, Long> lastTrip = new HashMap<>();

    public PortalListener(UnderworldPlugin plugin, EntryListener entry) {
        this.plugin = plugin;
        this.entry = entry;
    }

    private static boolean isFrame(Block b) {
        return b.getType() == Material.CRYING_OBSIDIAN;
    }

    private static boolean isOpen(Block b) {
        Material t = b.getType();
        return t.isAir() || t == Material.FIRE || t == Material.SOUL_FIRE;
    }

    /** A portal block belongs to a crying portal if the frame block underneath its column is crying obsidian. */
    public static boolean isCryingPortal(Block portal) {
        if (portal.getType() != Material.NETHER_PORTAL) return false;
        Block b = portal;
        for (int i = 0; i < MAX_SIZE + 2 && b.getType() == Material.NETHER_PORTAL; i++) b = b.getRelative(BlockFace.DOWN);
        return isFrame(b);
    }

    // ---- lighting -----------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onLight(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        if (!plugin.getConfig().getBoolean("portals.enabled", true)) return;
        Material held = e.getPlayer().getInventory().getItemInMainHand().getType();
        if (held != Material.FLINT_AND_STEEL && held != Material.FIRE_CHARGE) return;
        if (!isFrame(e.getClickedBlock())) return;

        Player p = e.getPlayer();
        if (plugin.inUnderworld(p) && !p.hasPermission("underworld.admin")
                && !plugin.getConfig().getBoolean("portals.allow-lighting-in-underworld", false)) {
            p.sendActionBar(UnderworldPlugin.msg("A way out cannot be made here. It must be found.", NamedTextColor.DARK_AQUA));
            e.setCancelled(true);
            return;
        }

        Block start = e.getClickedBlock().getRelative(e.getBlockFace());
        if (!isOpen(start)) return;
        boolean alongX = true;
        List<Block> interior = findInterior(start, true);
        if (interior == null) { interior = findInterior(start, false); alongX = false; }
        if (interior == null) return; // not a complete frame: let flint and steel behave normally

        e.setCancelled(true);
        BlockData portal = Bukkit.createBlockData(Material.NETHER_PORTAL, alongX ? "[axis=x]" : "[axis=z]");
        for (Block b : interior) b.setBlockData(portal, false);
        Location mid = interior.get(interior.size() / 2).getLocation().add(0.5, 0.5, 0.5);
        mid.getWorld().playSound(mid, Sound.BLOCK_END_PORTAL_SPAWN, 0.6f, 0.6f);
        mid.getWorld().playSound(mid, Sound.BLOCK_PORTAL_TRIGGER, 0.8f, 0.7f);
        mid.getWorld().spawnParticle(Particle.SOUL, mid, 60, 0.8, 1.2, 0.8, 0.05);
    }

    /** The open rectangle inside a complete crying obsidian frame containing 'start', or null. */
    private List<Block> findInterior(Block start, boolean alongX) {
        BlockFace neg = alongX ? BlockFace.WEST : BlockFace.NORTH;
        BlockFace pos = alongX ? BlockFace.EAST : BlockFace.SOUTH;

        Block corner = start;
        for (int i = 0; i < MAX_SIZE + 1 && isOpen(corner.getRelative(BlockFace.DOWN)); i++) corner = corner.getRelative(BlockFace.DOWN);
        if (!isFrame(corner.getRelative(BlockFace.DOWN))) return null;
        for (int i = 0; i < MAX_SIZE + 1 && isOpen(corner.getRelative(neg)); i++) corner = corner.getRelative(neg);
        if (!isFrame(corner.getRelative(neg))) return null;

        int width = 0;
        while (width <= MAX_SIZE && isOpen(corner.getRelative(pos, width))) width++;
        if (width < 2 || width > MAX_SIZE) return null;

        int height = 0;
        rows:
        while (height <= MAX_SIZE) {
            for (int i = 0; i < width; i++) {
                if (!isOpen(corner.getRelative(pos, i).getRelative(BlockFace.UP, height))) break rows;
            }
            height++;
        }
        if (height < 3 || height > MAX_SIZE) return null;

        for (int i = 0; i < width; i++) {
            if (!isFrame(corner.getRelative(pos, i).getRelative(BlockFace.DOWN))) return null;
            if (!isFrame(corner.getRelative(pos, i).getRelative(BlockFace.UP, height))) return null;
        }
        for (int j = 0; j < height; j++) {
            if (!isFrame(corner.getRelative(neg).getRelative(BlockFace.UP, j))) return null;
            if (!isFrame(corner.getRelative(pos, width).getRelative(BlockFace.UP, j))) return null;
        }

        List<Block> interior = new ArrayList<>();
        for (int i = 0; i < width; i++) {
            for (int j = 0; j < height; j++) interior.add(corner.getRelative(pos, i).getRelative(BlockFace.UP, j));
        }
        return interior;
    }

    // ---- keeping the portal alive -------------------------------------

    // vanilla removes portal blocks that are not inside a normal obsidian frame; stop that for ours
    @EventHandler(ignoreCancelled = true)
    public void onDestroy(BlockDestroyEvent e) {
        if (isCryingPortal(e.getBlock())) e.setCancelled(true);
    }

    // breaking the frame closes the portal
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFrameBreak(BlockBreakEvent e) {
        if (!isFrame(e.getBlock())) return;
        List<Block> touching = new ArrayList<>();
        for (BlockFace face : SIDES) {
            Block n = e.getBlock().getRelative(face);
            if (n.getType() == Material.NETHER_PORTAL) touching.add(n);
        }
        if (touching.isEmpty()) return;
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Block seed : touching) closePortal(seed);
        });
    }

    private void closePortal(Block seed) {
        ArrayDeque<Block> queue = new ArrayDeque<>();
        Set<Block> seen = new HashSet<>();
        queue.add(seed);
        while (!queue.isEmpty() && seen.size() < 600) {
            Block b = queue.poll();
            if (b.getType() != Material.NETHER_PORTAL || !seen.add(b)) continue;
            for (BlockFace face : SIDES) queue.add(b.getRelative(face));
        }
        for (Block b : seen) b.setType(Material.AIR, false);
    }

    // ---- travelling ---------------------------------------------------

    @EventHandler
    public void onEnter(EntityPortalEnterEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (!plugin.getConfig().getBoolean("portals.enabled", true)) return;
        if (!isCryingPortal(e.getLocation().getBlock())) return;

        UUID id = p.getUniqueId();
        int now = Bukkit.getCurrentTick();
        int[] state = charging.computeIfAbsent(id, k -> new int[]{0, now});
        if (now - state[1] > 5) state[0] = 0; // stepped out and back in
        state[1] = now;
        state[0]++;

        Long last = lastTrip.get(id);
        if (last != null && System.currentTimeMillis() - last < 5000) return;
        int needed = p.getGameMode() == GameMode.CREATIVE ? 1 : 60;
        if (state[0] < needed) return;

        state[0] = 0;
        lastTrip.put(id, System.currentTimeMillis());
        if (plugin.inUnderworld(p)) {
            if (plugin.isPrisoner(p)) return;
            Location home = p.getRespawnLocation();
            if (home == null) home = Bukkit.getWorlds().get(0).getSpawnLocation();
            plugin.authorize(p);
            p.teleportAsync(home).thenAccept(ok -> {
                if (ok) p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.4f, 1.2f);
            });
        } else {
            p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRAVEL, 0.4f, 0.6f);
            entry.sendToUnderworld(p, p.getLocation().getBlockX(), p.getLocation().getBlockZ());
        }
    }

    // never let vanilla send someone to the Nether through one of these
    @EventHandler(ignoreCancelled = true)
    public void onVanillaPortal(PlayerPortalEvent e) {
        int[] state = charging.get(e.getPlayer().getUniqueId());
        if (state != null && Bukkit.getCurrentTick() - state[1] <= 5) e.setCancelled(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        charging.remove(e.getPlayer().getUniqueId());
        lastTrip.remove(e.getPlayer().getUniqueId());
    }
}
