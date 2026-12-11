package dev.underworld;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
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
import org.bukkit.configuration.ConfigurationSection;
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
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

/** The Forge (right-click the forge block) and the Soul Totem escape. */
public class ForgeListener implements Listener {

    private final UnderworldPlugin plugin;
    private final Set<UUID> escaping = new HashSet<>();

    public ForgeListener(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        Player p = e.getPlayer();
        Block clicked = e.getClickedBlock();

        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && clicked != null && plugin.isForge(clicked)) {
            e.setCancelled(true);
            useForge(p, clicked);
            return;
        }

        if ((e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)
                && p.isSneaking() && plugin.inUnderworld(p)
                && (clicked == null || plugin.shrines().pieceAt(clicked) == null)
                && plugin.items().isOwnTotem(p.getInventory().getItemInMainHand(), p)) {
            e.setCancelled(true);
            startEscape(p);
        }
    }

    // ---- the Forge ----------------------------------------------------

    private void useForge(Player p, Block forge) {
        if (plugin.quest().handleForge(p, forge)) return;
        Items items = plugin.items();
        ItemStack held = p.getInventory().getItemInMainHand();
        int have = items.countFragments(p);

        // Totem of Undying -> Soul Totem
        if (held.getType() == Material.TOTEM_OF_UNDYING && !items.isSoulTotem(held)) {
            int cost = plugin.getConfig().getInt("forge.totem-cost", 8);
            boolean once = plugin.getConfig().getBoolean("forge.one-totem-per-player", true);
            if (once && p.getPersistentDataContainer().has(plugin.keyHasForgedTotem, PersistentDataType.BYTE)) {
                p.sendMessage(UnderworldPlugin.msg("The Forge has already bound a totem to your soul. It will not make another.", NamedTextColor.RED));
                return;
            }
            if (plugin.limitReached("soul-totem")) {
                p.sendMessage(UnderworldPlugin.msg("The Forge will bind no more Soul Totems. Every one it will ever make already exists.", NamedTextColor.RED));
                return;
            }
            if (have < cost) {
                p.sendMessage(UnderworldPlugin.msg("The Forge demands " + cost + " Soul Fragments (you have " + have + ").", NamedTextColor.RED));
                return;
            }
            items.takeFragments(p, cost);
            plugin.countForged("soul-totem");
            p.getInventory().setItemInMainHand(items.soulTotem(p));
            p.getPersistentDataContainer().set(plugin.keyHasForgedTotem, PersistentDataType.BYTE, (byte) 1);
            forgeEffects(p, forge);
            p.sendMessage(UnderworldPlugin.msg("The Forge binds a Soul Totem to you. Do not lose it.", NamedTextColor.AQUA));
            return;
        }

        // Holding a Soul Fragment -> trim every armour piece you are WEARING
        if (items.isFragment(held)) {
            int cost = plugin.getConfig().getInt("forge.retrim-cost", 4);
            ItemStack[] worn = p.getInventory().getArmorContents();
            int done = 0;
            boolean hadUntrimmed = false;
            for (int i = 0; i < worn.length; i++) {
                ItemStack piece = worn[i];
                if (piece == null || piece.getType().isAir()) continue;
                String slot = ShrineListener.pieceOf(piece.getType());
                if (slot == null || !(piece.getItemMeta() instanceof ArmorMeta wornMeta)) continue;
                if (wornMeta.getPersistentDataContainer().has(plugin.keyRetrimmed, PersistentDataType.BYTE)) continue;
                hadUntrimmed = true;
                if (plugin.limitReached("trim") || items.countFragments(p) < cost) break;
                if (!plugin.shrines().applyTrim(wornMeta, slot)) continue;
                items.takeFragments(p, cost);
                plugin.countForged("trim");
                piece.setItemMeta(wornMeta);
                worn[i] = piece;
                done++;
            }
            if (done > 0) {
                p.getInventory().setArmorContents(worn);
                p.updateInventory();
                forgeEffects(p, forge);
                p.sendMessage(UnderworldPlugin.msg("The Forge brands " + done + " piece(s) of the armour you wear with the Soulkeeper's mark.", NamedTextColor.AQUA));
            } else if (hadUntrimmed) {
                p.sendMessage(UnderworldPlugin.msg("The Forge demands " + cost + " Soul Fragments per armour piece (you have " + items.countFragments(p) + ").", NamedTextColor.RED));
            } else {
                p.sendMessage(UnderworldPlugin.msg("Wear the armour you want marked, then offer a Soul Fragment again.", NamedTextColor.GRAY));
            }
            return;
        }

        // Any armour piece -> permanent Soulkeeper trim
        String armorPiece = held.getType().isAir() ? null : ShrineListener.pieceOf(held.getType());
        if (armorPiece != null && held.getItemMeta() instanceof ArmorMeta armorMeta
                && !armorMeta.getPersistentDataContainer().has(plugin.keyRetrimmed, PersistentDataType.BYTE)) {
            if (plugin.limitReached("trim")) {
                p.sendMessage(UnderworldPlugin.msg("The Forge will mark no more armour.", NamedTextColor.RED));
                return;
            }
            int cost = plugin.getConfig().getInt("forge.retrim-cost", 4);
            if (have < cost) {
                p.sendMessage(UnderworldPlugin.msg("The Forge demands " + cost + " Soul Fragments to mark this armour (you have " + have + ").", NamedTextColor.RED));
                return;
            }
            if (!plugin.shrines().applyTrim(armorMeta, armorPiece)) {
                p.sendMessage(UnderworldPlugin.msg("The Forge could not mark this armour.", NamedTextColor.RED));
                return;
            }
            items.takeFragments(p, cost);
            plugin.countForged("trim");
            held.setItemMeta(armorMeta);
            p.getInventory().setItemInMainHand(held);
            Bukkit.getScheduler().runTask(plugin, p::updateInventory);
            forgeEffects(p, forge);
            p.sendMessage(UnderworldPlugin.msg("The Forge brands your " + armorPiece + " with the Soulkeeper's mark. It can never be changed.", NamedTextColor.AQUA));
            return;
        }

        // Weapon / tool / armour upgrades
        ConfigurationSection upgrades = plugin.getConfig().getConfigurationSection("forge.upgrades");
        if (upgrades != null && !held.getType().isAir()) {
            for (String id : upgrades.getKeys(false)) {
                ConfigurationSection up = upgrades.getConfigurationSection(id);
                if (up == null) continue;
                Material base = Material.matchMaterial(up.getString("material", ""));
                if (base == null || base != held.getType()) continue;

                ItemMeta meta = held.getItemMeta();
                if (meta.getPersistentDataContainer().has(plugin.keyForged, PersistentDataType.BYTE)) {
                    p.sendMessage(UnderworldPlugin.msg("This has already been through the Forge.", NamedTextColor.RED));
                    return;
                }
                if (plugin.limitReached(id)) {
                    p.sendMessage(UnderworldPlugin.msg("The Forge will never make another " + up.getString("name", id) + ".", NamedTextColor.RED));
                    return;
                }
                int cost = up.getInt("cost", 16);
                if (have < cost) {
                    p.sendMessage(UnderworldPlugin.msg("The Forge demands " + cost + " Soul Fragments (you have " + have + ").", NamedTextColor.RED));
                    return;
                }
                items.takeFragments(p, cost);
                plugin.countForged(id);

                String name = up.getString("name", "Soulforged");
                meta.displayName(Component.text(name, NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
                ConfigurationSection ench = up.getConfigurationSection("enchants");
                if (ench != null) {
                    for (String key : ench.getKeys(false)) {
                        Enchantment enchantment = RegistryAccess.registryAccess()
                                .getRegistry(RegistryKey.ENCHANTMENT)
                                .get(NamespacedKey.minecraft(key.toLowerCase()));
                        if (enchantment == null) {
                            plugin.getLogger().warning("Unknown enchantment in config: " + key);
                            continue;
                        }
                        meta.addEnchant(enchantment, ench.getInt(key), true);
                    }
                }
                String model = null;
                if (held.getType() == Material.NETHERITE_SWORD) model = "soulforged_sword";
                else if (held.getType() == Material.NETHERITE_AXE) model = "soulforged_axe";
                else if (held.getType() == Material.NETHERITE_PICKAXE) model = "soulforged_pickaxe";
                if (model != null) plugin.texture(meta, model); // silver, matching the Soulkeeper's armour
                meta.getPersistentDataContainer().set(plugin.keyForged, PersistentDataType.BYTE, (byte) 1);
                held.setItemMeta(meta);
                p.getInventory().setItemInMainHand(held);
                forgeEffects(p, forge);
                p.sendMessage(UnderworldPlugin.msg("The Forge reshapes your " + name + ".", NamedTextColor.AQUA));
                return;
            }
        }

        // Nothing forgeable in hand: explain
        p.sendMessage(UnderworldPlugin.msg("The Forge waits. You carry " + have + " Soul Fragments.", NamedTextColor.DARK_AQUA));
        p.sendMessage(UnderworldPlugin.msg(" Totem of Undying -> Soul Totem: " + plugin.getConfig().getInt("forge.totem-cost", 8) + " fragments", NamedTextColor.GRAY));
        p.sendMessage(UnderworldPlugin.msg(" Armour -> permanent Soulkeeper trim: " + plugin.getConfig().getInt("forge.retrim-cost", 4) + " fragments per piece. Wear it and click the Forge holding a Soul Fragment.", NamedTextColor.GRAY));
        if (upgrades != null) {
            for (String id : upgrades.getKeys(false)) {
                ConfigurationSection up = upgrades.getConfigurationSection(id);
                if (up == null) continue;
                p.sendMessage(UnderworldPlugin.msg(" " + up.getString("material", "?") + " -> " + up.getString("name", id) + ": " + up.getInt("cost", 16) + " fragments", NamedTextColor.GRAY));
            }
        }
        p.sendMessage(UnderworldPlugin.msg("Hold the item and right-click the Forge.", NamedTextColor.GRAY));
    }

    private void forgeEffects(Player p, Block forge) {
        Location centre = forge.getLocation().add(0.5, 1.2, 0.5);
        forge.getWorld().strikeLightningEffect(centre);
        forge.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, centre, 80, 0.4, 0.6, 0.4, 0.05);
        forge.getWorld().spawnParticle(Particle.SOUL, centre, 30, 0.6, 0.8, 0.6, 0.02);
        forge.getWorld().playSound(centre, Sound.BLOCK_ANVIL_USE, 1f, 0.5f);
        forge.getWorld().playSound(centre, Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 1f, 0.7f);
    }

    // ---- escaping with the totem --------------------------------------

    private void startEscape(Player p) {
        if (plugin.isPrisoner(p)) {
            p.sendActionBar(UnderworldPlugin.msg("Your totem is silent while you are a prisoner.", NamedTextColor.RED));
            return;
        }
        if (!escaping.add(p.getUniqueId())) return;

        int seconds = Math.max(1, plugin.getConfig().getInt("totem.escape-seconds", 5));
        Location start = p.getLocation().clone();

        new BukkitRunnable() {
            int left = seconds;

            @Override
            public void run() {
                boolean valid = p.isOnline() && !p.isDead() && plugin.inUnderworld(p)
                        && p.getLocation().distanceSquared(start) < 2.25
                        && plugin.items().isOwnTotem(p.getInventory().getItemInMainHand(), p);
                if (!valid) {
                    escaping.remove(p.getUniqueId());
                    if (p.isOnline()) p.sendActionBar(UnderworldPlugin.msg("The escape was broken.", NamedTextColor.RED));
                    cancel();
                    return;
                }
                if (left <= 0) {
                    escaping.remove(p.getUniqueId());
                    cancel();
                    Location home = p.getRespawnLocation();
                    if (home == null) home = Bukkit.getWorlds().get(0).getSpawnLocation();
                    p.getWorld().spawnParticle(Particle.SOUL, p.getLocation().add(0, 1, 0), 60, 0.4, 0.8, 0.4, 0.05);
                    plugin.authorize(p);
                    p.teleportAsync(home).thenAccept(ok -> {
                        if (ok) p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.2f);
                    });
                    return;
                }
                p.sendActionBar(UnderworldPlugin.msg("The totem pulls you home... " + left + " (stand still)", NamedTextColor.AQUA));
                p.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, p.getLocation().add(0, 1, 0), 20, 0.4, 0.8, 0.4, 0.01);
                p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.7f, 0.6f + (seconds - left) * 0.15f);
                left--;
            }
        }.runTaskTimer(plugin, 0L, 20L);
    }
}
