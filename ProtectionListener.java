package dev.underworld;

import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

/** No Soul Totem in your off-hand = no breaking or placing in the Underworld. */
public class ProtectionListener implements Listener {

    private final UnderworldPlugin plugin;

    public ProtectionListener(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean deny(Player p, Block block) {
        if (!plugin.inUnderworld(p)) return false;
        // the Labyrinth can never be changed, Soul Totem or not (admins excepted so they can set it up)
        if (UnderworldGenerator.inMaze(block.getX(), block.getZ()) && !p.hasPermission("underworld.admin")) {
            p.sendActionBar(UnderworldPlugin.msg("The Labyrinth cannot be broken or built in. Not even with a Soul Totem.", NamedTextColor.DARK_AQUA));
            p.playSound(p.getLocation(), Sound.BLOCK_SOUL_SAND_BREAK, 0.6f, 0.5f);
            return true;
        }
        if (plugin.canBuild(p)) return false;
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
        if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        if (deny(e.getPlayer(), e.getBlock())) e.setCancelled(true);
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

    // Teleports (/home, /tpa, /spawn, /warp ...) work inside the Underworld, but can never cross its border.
    // So /tpa works when both players are down there, and /home works when the home is down there too.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        if (!plugin.getConfig().getBoolean("teleport-lock", true)) return;
        if (e.getTo() == null || e.getTo().getWorld() == null) return;
        boolean fromUnder = e.getFrom().getWorld().equals(plugin.underworld());
        boolean toUnder = e.getTo().getWorld().equals(plugin.underworld());
        if (fromUnder == toUnder) return; // stays on one side: fine
        PlayerTeleportEvent.TeleportCause cause = e.getCause();
        if (cause != PlayerTeleportEvent.TeleportCause.COMMAND && cause != PlayerTeleportEvent.TeleportCause.PLUGIN
                && cause != PlayerTeleportEvent.TeleportCause.UNKNOWN) return;
        Player p = e.getPlayer();
        if (plugin.isAuthorized(p) || p.hasPermission("underworld.teleport.bypass")) return;
        e.setCancelled(true);
        p.sendMessage(UnderworldPlugin.msg(fromUnder
                ? "You cannot teleport out of the Underworld. Find a crying obsidian portal."
                : "You cannot teleport into the Underworld.", NamedTextColor.RED));
    }

    // An admin using the vanilla /tp command may still move people across the border
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAdminTp(PlayerCommandPreprocessEvent e) {
        Player sender = e.getPlayer();
        if (!sender.hasPermission("underworld.admin")) return;
        String[] words = e.getMessage().substring(1).trim().split(" ");
        String label = words[0].toLowerCase();
        if (!label.equals("tp") && !label.equals("teleport") && !label.equals("minecraft:tp") && !label.equals("minecraft:teleport")) return;
        plugin.authorize(sender);
        for (int i = 1; i < words.length; i++) {
            if (words[i].startsWith("@")) {
                for (Player online : org.bukkit.Bukkit.getOnlinePlayers()) plugin.authorize(online);
            } else {
                Player named = org.bukkit.Bukkit.getPlayerExact(words[i]);
                if (named != null) plugin.authorize(named);
            }
        }
    }

    // Commands listed under always-blocked-commands never work in the Underworld
    @EventHandler(ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (!plugin.inUnderworld(p)) return;
        String label = e.getMessage().substring(1).trim().split(" ")[0].toLowerCase();
        int colon = label.indexOf(':');
        if (colon >= 0) label = label.substring(colon + 1); // e.g. essentials:home
        for (String blocked : plugin.getConfig().getStringList("always-blocked-commands")) {
            if (blocked.equalsIgnoreCase(label)) {
                e.setCancelled(true);
                p.sendMessage(UnderworldPlugin.msg("That command has no power in the Underworld.", NamedTextColor.RED));
                return;
            }
        }
    }

    // A trim given by the Forge (or a shrine) can never be replaced
    @EventHandler
    public void onSmith(PrepareSmithingEvent e) {
        ItemStack armor = e.getInventory().getInputEquipment();
        ItemStack template = e.getInventory().getInputTemplate();
        if (armor == null || template == null || !armor.hasItemMeta()) return;
        if (!armor.getItemMeta().getPersistentDataContainer().has(plugin.keyRetrimmed, PersistentDataType.BYTE)) return;
        if (template.getType().name().endsWith("_ARMOR_TRIM_SMITHING_TEMPLATE")) e.setResult(null);
    }

    // Soul Stacker: held on the cursor and clicked onto a stackable item, it lets that stack hold 99
    @EventHandler(ignoreCancelled = true)
    public void onStackerClick(InventoryClickEvent e) {
        ItemStack cursor = e.getCursor();
        ItemStack target = e.getCurrentItem();
        if (!plugin.items().isStacker(cursor) || target == null || target.getType().isAir()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getClickedInventory() == null || e.getClickedInventory().getType() != InventoryType.PLAYER) return;
        e.setCancelled(true);
        if (plugin.items().isStacker(target)) return;
        ItemMeta meta = target.getItemMeta();
        if (target.getType().getMaxStackSize() <= 1 || meta == null) {
            p.sendMessage(UnderworldPlugin.msg("The Soul Stacker does nothing to items that cannot stack.", NamedTextColor.RED));
            p.playSound(p.getLocation(), Sound.BLOCK_SOUL_SAND_BREAK, 0.7f, 0.5f);
            return;
        }
        if (meta.hasMaxStackSize() && meta.getMaxStackSize() >= Items.STACKER_SIZE) {
            p.sendMessage(UnderworldPlugin.msg("That item already stacks to " + Items.STACKER_SIZE + ".", NamedTextColor.GRAY));
            return;
        }
        meta.setMaxStackSize(Items.STACKER_SIZE);
        target.setItemMeta(meta);
        e.setCurrentItem(target);
        p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.8f, 1.4f);
        p.sendMessage(UnderworldPlugin.msg("That stack can now hold " + Items.STACKER_SIZE + ".", NamedTextColor.AQUA));
    }

    // The Soul Bound Mace stays with its carrier through death
    @EventHandler
    public void onDeathKeepMace(PlayerDeathEvent e) {
        if (e.getKeepInventory()) return;
        java.util.Iterator<ItemStack> it = e.getDrops().iterator();
        while (it.hasNext()) {
            ItemStack item = it.next();
            if (plugin.items().isMace(item)) {
                it.remove();
                e.getItemsToKeep().add(item);
            }
        }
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
