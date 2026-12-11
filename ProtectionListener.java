package dev.underworld;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.EquipmentSlot;

/** No Soul Totem in your off-hand = no breaking or placing in the Underworld. */
public class ProtectionListener implements Listener {

    private final UnderworldPlugin plugin;

    public ProtectionListener(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean deny(Player p) {
        if (!plugin.inUnderworld(p) || plugin.canBuild(p)) return false;
        p.sendActionBar(UnderworldPlugin.msg("The Underworld resists you. Hold your Soul Totem in your off-hand.", NamedTextColor.DARK_AQUA));
        p.playSound(p.getLocation(), Sound.BLOCK_SOUL_SAND_BREAK, 0.6f, 0.5f);
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        boolean special = plugin.isForge(e.getBlock()) || plugin.shrines().pieceAt(e.getBlock()) != null;
        if (special && !e.getPlayer().hasPermission("underworld.admin")) {
            e.setCancelled(true);
            return;
        }
        if (deny(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (deny(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (deny(e.getPlayer())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (deny(e.getPlayer())) e.setCancelled(true);
    }

    // Explosions never damage Underworld terrain
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (e.getLocation().getWorld().equals(plugin.underworld())) e.blockList().clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (e.getBlock().getWorld().equals(plugin.underworld())) e.blockList().clear();
    }

    // A Soul Totem is not a Totem of Undying
    @EventHandler(ignoreCancelled = true)
    public void onResurrect(EntityResurrectEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        EquipmentSlot hand = e.getHand();
        if (hand == null) return;
        if (plugin.items().isSoulTotem(p.getInventory().getItem(hand))) e.setCancelled(true);
    }
}
