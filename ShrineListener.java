package dev.underworld;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;

/** Four shrines, each holding one piece of the Soulkeeper's armour. */
public class ShrineListener implements Listener {

    public static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots", "mace");

    private final UnderworldPlugin plugin;

    public ShrineListener(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::particleTick, 40L, 40L);
    }

    /** Which piece's shrine is this block, or null. */
    public String pieceAt(Block block) {
        for (String piece : PIECES) {
            Location loc = plugin.loadLoc("locations.shrines." + piece);
            if (loc != null && block.getWorld().equals(loc.getWorld())
                    && block.getX() == loc.getBlockX() && block.getY() == loc.getBlockY() && block.getZ() == loc.getBlockZ()) {
                return piece;
            }
        }
        return null;
    }

    private List<String> claimedBy(String piece) {
        return new ArrayList<>(plugin.getConfig().getStringList("shrines-claimed." + piece));
    }

    private boolean isEmptyFor(String piece, Player p) {
        List<String> claimed = claimedBy(piece);
        if (plugin.getConfig().getBoolean("shrines.one-of-a-kind", true)) return !claimed.isEmpty();
        return p != null && claimed.contains(p.getUniqueId().toString());
    }

    public void reset(String piece) {
        plugin.getConfig().set("shrines-claimed." + piece, null);
        plugin.saveConfig();
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        String piece = pieceAt(e.getClickedBlock());
        if (piece == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();

        if (isEmptyFor(piece, p)) {
            p.sendMessage(UnderworldPlugin.msg("This shrine is empty. Its relic has already been taken.", NamedTextColor.RED));
            p.playSound(p.getLocation(), Sound.BLOCK_SOUL_SAND_BREAK, 0.8f, 0.5f);
            return;
        }

        List<String> claimed = claimedBy(piece);
        claimed.add(p.getUniqueId().toString());
        plugin.getConfig().set("shrines-claimed." + piece, claimed);
        plugin.saveConfig();

        ItemStack armor = piece.equals("mace") ? plugin.items().mace() : armor(piece);
        for (ItemStack left : p.getInventory().addItem(armor).values()) {
            p.getWorld().dropItemNaturally(p.getLocation(), left);
        }

        Location centre = e.getClickedBlock().getLocation().add(0.5, 1.2, 0.5);
        centre.getWorld().strikeLightningEffect(centre);
        centre.getWorld().spawnParticle(Particle.SOUL, centre, 60, 0.5, 0.8, 0.5, 0.04);
        centre.getWorld().playSound(centre, Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 1f, 0.6f);
        String prize = piece.equals("mace") ? "the Soul Bound Mace" : "the Soulkeeper's " + label(piece);
        Bukkit.broadcast(UnderworldPlugin.msg(p.getName() + " has taken " + prize + " from its shrine.", NamedTextColor.DARK_AQUA));
    }

    private void particleTick() {
        for (String piece : PIECES) {
            Location loc = plugin.loadLoc("locations.shrines." + piece);
            if (loc == null || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) continue;
            if (isEmptyFor(piece, null)) continue;
            Location centre = new Location(loc.getWorld(), loc.getBlockX() + 0.5, loc.getBlockY() + 1.4, loc.getBlockZ() + 0.5);
            loc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, centre, 12, 0.25, 0.4, 0.25, 0.01);
        }
    }

    // ---- the armour ---------------------------------------------------

    private static String label(String piece) {
        return piece.substring(0, 1).toUpperCase() + piece.substring(1);
    }

    public ItemStack armor(String piece) {
        Material material = switch (piece) {
            case "helmet" -> Material.NETHERITE_HELMET;
            case "chestplate" -> Material.NETHERITE_CHESTPLATE;
            case "leggings" -> Material.NETHERITE_LEGGINGS;
            default -> Material.NETHERITE_BOOTS;
        };

        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Soulkeeper's " + label(piece), NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false)
                .decoration(TextDecoration.BOLD, true));
        meta.addEnchant(Enchantment.PROTECTION, 5, true);
        meta.addEnchant(Enchantment.FIRE_PROTECTION, 4, true);
        meta.addEnchant(Enchantment.PROJECTILE_PROTECTION, 4, true);

        if (meta instanceof ArmorMeta armorMeta) applyTrim(armorMeta, piece);
        item.setItemMeta(meta);
        return item;
    }

    /** helmet / chestplate / leggings / boots for any armour material, or null. */
    public static String pieceOf(Material type) {
        String name = type.name();
        if (name.endsWith("_HELMET")) return "helmet";
        if (name.endsWith("_CHESTPLATE")) return "chestplate";
        if (name.endsWith("_LEGGINGS")) return "leggings";
        if (name.endsWith("_BOOTS")) return "boots";
        return null;
    }

    /** Applies the Soulkeeper trim for that piece and marks it as permanent. */
    public boolean applyTrim(ArmorMeta meta, String piece) {
        String pattern = (piece.equals("helmet") || piece.equals("boots")) ? "dune" : "tide";
        String trimMaterial = (piece.equals("helmet") || piece.equals("chestplate")) ? "emerald" : "netherite";
        TrimPattern trimPattern = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_PATTERN).get(NamespacedKey.minecraft(pattern));
        TrimMaterial trimMat = RegistryAccess.registryAccess().getRegistry(RegistryKey.TRIM_MATERIAL).get(NamespacedKey.minecraft(trimMaterial));
        if (trimPattern == null || trimMat == null) {
            plugin.getLogger().warning("Could not find armour trim " + pattern + " / " + trimMaterial);
            return false;
        }
        meta.setTrim(new ArmorTrim(trimMat, trimPattern));
        meta.getPersistentDataContainer().set(plugin.keyRetrimmed, PersistentDataType.BYTE, (byte) 1);
        return true;
    }
}
