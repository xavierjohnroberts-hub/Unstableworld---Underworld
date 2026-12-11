package dev.underworld;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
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
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.components.EquippableComponent;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;

/** Four shrines, each holding one piece of the Soulkeeper's armour. */
public class ShrineListener implements Listener {

    public static final List<String> PIECES = List.of("helmet", "chestplate", "leggings", "boots", "mace", "elytra", "spear", "stacker");

    private final UnderworldPlugin plugin;
    private final Map<UUID, Runnable> pendingFusions = new HashMap<>();
    private final Map<String, ItemDisplay> idleDisplays = new HashMap<>();
    private float spin = 0f;

    public ShrineListener(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::particleTick, 40L, 40L);
        Bukkit.getScheduler().runTaskTimer(plugin, this::displayTick, 20L, 2L);
    }

    /** The four pieces covered by the one-piece-per-player rule. The mace and elytra are separate prizes. */
    public static boolean isArmor(String piece) {
        return piece.equals("helmet") || piece.equals("chestplate") || piece.equals("leggings") || piece.equals("boots");
    }

    /** The item a shrine gives. */
    public ItemStack prize(String piece) {
        if (piece.equals("mace")) return plugin.items().mace();
        if (piece.equals("elytra")) return plugin.items().elytra();
        if (piece.equals("spear")) return plugin.items().spear();
        if (piece.equals("stacker")) return plugin.items().stacker();
        return armor(piece);
    }

    private static String prizeName(String piece, boolean capital) {
        String the = capital ? "The " : "the ";
        if (piece.equals("mace")) return the + "Soul Bound Mace";
        if (piece.equals("stacker")) return the + "Soul Stacker";
        return the + "Soulkeeper's " + label(piece);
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
        return p != null && has(claimed, p);
    }

    /** One line per shrine for /underworld places. */
    public List<String> describe() {
        List<String> lines = new ArrayList<>();
        for (String piece : PIECES) {
            Location loc = plugin.loadLoc("locations.shrines." + piece);
            if (loc == null) {
                lines.add(piece + " shrine: NOT SET - look at a block and run /underworld setshrine " + piece);
                continue;
            }
            List<String> takers = claimedBy(piece);
            String state = "unclaimed";
            if (!takers.isEmpty()) {
                String name = null;
                name = claimerName(takers);
                state = "claimed by " + (name == null ? "a player" : name) + " - /underworld resetshrine " + piece + " refills it";
            }
            lines.add(piece + " shrine: " + loc.getBlock().getType() + " at " + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ()
                    + " in " + loc.getWorld().getName() + " (" + state + ")");
        }
        return lines;
    }

    /** Entries in config.yml may be player names (new) or UUIDs (written by older versions). */
    private static boolean has(List<String> claimed, Player p) {
        String id = p.getUniqueId().toString();
        for (String entry : claimed) {
            if (entry.equalsIgnoreCase(p.getName()) || entry.equalsIgnoreCase(id)) return true;
        }
        return false;
    }

    private static String claimerName(List<String> claimed) {
        if (claimed.isEmpty()) return null;
        String entry = claimed.get(0);
        try {
            String name = Bukkit.getOfflinePlayer(UUID.fromString(entry)).getName();
            return name;
        } catch (IllegalArgumentException notAUuid) {
            return entry;
        }
    }

    /** Admin: mark a shrine as claimed by a named player, without giving anything. */
    public void setClaimedBy(String piece, String playerName) {
        plugin.getConfig().set("shrines-claimed." + piece, new ArrayList<>(List.of(playerName)));
        plugin.saveConfig();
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
        if (pendingFusions.containsKey(p.getUniqueId())) return;

        if (isEmptyFor(piece, p)) {
            List<String> takers = claimedBy(piece);
            String what = prizeName(piece, true);
            if (has(takers, p)) {
                p.sendMessage(UnderworldPlugin.msg(what + " has already been claimed by you.", NamedTextColor.RED));
            } else {
                String name = null;
                if (!takers.isEmpty()) {
                    name = claimerName(takers);
                }
                p.sendMessage(UnderworldPlugin.msg(what + " has already been claimed by " + (name == null ? "another player" : name) + ".", NamedTextColor.RED));
            }
            p.playSound(p.getLocation(), Sound.BLOCK_SOUL_SAND_BREAK, 0.8f, 0.5f);
            return;
        }

        // one armour piece per player: whoever holds one piece cannot take another
        if (isArmor(piece) && plugin.getConfig().getBoolean("shrines.one-armor-piece-per-player", true)) {
            for (String other : PIECES) {
                if (!isArmor(other) || other.equals(piece)) continue;
                if (has(claimedBy(other), p)) {
                    p.sendMessage(UnderworldPlugin.msg("You already claimed the Soulkeeper's " + label(other) + ". One soul may hold only one piece of the armour.", NamedTextColor.RED));
                    p.playSound(p.getLocation(), Sound.BLOCK_SOUL_SAND_BREAK, 0.8f, 0.5f);
                    return;
                }
            }
        }

        List<String> claimed = claimedBy(piece);
        claimed.add(p.getName()); // stored by name so the list is easy to read and edit in config.yml
        plugin.getConfig().set("shrines-claimed." + piece, claimed);
        plugin.saveConfig();

        ItemStack reward;
        try {
            reward = prize(piece);
        } catch (Throwable ex) {
            report("could not create the " + piece + ": " + ex);
            return;
        }
        try {
            fuse(p, piece, e.getClickedBlock(), reward);
        } catch (Throwable ex) {
            // the animation could not start: hand the prize over directly so nothing is lost
            report("animation could not start, giving the " + piece + " directly: " + ex);
            pendingFusions.remove(p.getUniqueId());
            for (ItemStack left : p.getInventory().addItem(reward).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
        }
    }

    // ---- the fusing ----------------------------------------------------

    private static ItemStack worn(PlayerInventory inv, String piece) {
        return switch (piece) {
            case "helmet" -> inv.getHelmet();
            case "chestplate" -> inv.getChestplate();
            case "leggings" -> inv.getLeggings();
            case "boots" -> inv.getBoots();
            default -> null;
        };
    }

    private static void setWorn(PlayerInventory inv, String piece, ItemStack item) {
        switch (piece) {
            case "helmet" -> inv.setHelmet(item);
            case "chestplate" -> inv.setChestplate(item);
            case "leggings" -> inv.setLeggings(item);
            case "boots" -> inv.setBoots(item);
            default -> { }
        }
    }

    /** Takes the player's own piece for that slot (worn first, then carried). Null if they have none. */
    private ItemStack takeOwnPiece(Player p, String piece) {
        if (!isArmor(piece)) return null;
        PlayerInventory inv = p.getInventory();
        ItemStack onBody = worn(inv, piece);
        if (onBody != null && !onBody.getType().isAir()) {
            ItemStack taken = onBody.clone();
            setWorn(inv, piece, null);
            return taken;
        }
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item != null && piece.equals(pieceOf(item.getType()))) {
                ItemStack taken = item.clone();
                inv.setItem(slot, null);
                return taken;
            }
        }
        return null;
    }

    /** A floating, lit item. Returns null (and reports why) if the server refuses to create it. */
    private ItemDisplay display(Location at, ItemStack item) {
        try {
            ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class);
            d.setItemStack(item);
            try { d.setBrightness(new Display.Brightness(15, 15)); } catch (Throwable ignored) { }
            try { d.setGlowing(true); } catch (Throwable ignored) { }
            try { d.setPersistent(false); } catch (Throwable ignored) { }
            d.addScoreboardTag("underworld_display");
            return d;
        } catch (Throwable ex) {
            report("could not create the floating item: " + ex);
            return null;
        }
    }

    private long lastReport = 0;

    /** Tells the console and every online admin what went wrong (at most once every 10 seconds). */
    private void report(String problem) {
        long now = System.currentTimeMillis();
        if (now - lastReport < 10_000) return;
        lastReport = now;
        plugin.getLogger().warning("Shrine problem: " + problem);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.hasPermission("underworld.admin")) online.sendMessage(UnderworldPlugin.msg("[UnderworldSMP] Shrine problem: " + problem, NamedTextColor.RED));
        }
    }

    /** The player's own piece and the Soulkeeper's piece spiral together above the shrine and fuse. */
    private void fuse(Player p, String piece, Block shrine, ItemStack reward) {
        UUID id = p.getUniqueId();
        ItemDisplay idle = idleDisplays.remove(piece);
        if (idle != null) idle.remove();
        ItemStack old = takeOwnPiece(p, piece);
        Location centre = shrine.getLocation().add(0.5, 1.0, 0.5);
        String prize = prizeName(piece, false);

        ItemDisplay newDisplay = display(centre.clone().add(1.4, 1.6, 0), reward);
        ItemDisplay oldDisplay = old == null ? null : display(centre.clone().add(-1.4, 1.6, 0), old);
        p.sendActionBar(UnderworldPlugin.msg(old == null ? "The shrine awakens..." : "Your " + piece + " is drawn into the shrine...", NamedTextColor.AQUA));

        Runnable finish = () -> {
            if (pendingFusions.remove(id) == null) return; // already finished
            if (newDisplay != null) newDisplay.remove();
            if (oldDisplay != null) oldDisplay.remove();

            PlayerInventory inv = p.getInventory();
            ItemStack onBody = worn(inv, piece);
            if (isArmor(piece) && (onBody == null || onBody.getType().isAir())) {
                setWorn(inv, piece, reward);
            } else {
                for (ItemStack left : inv.addItem(reward).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
            }

            Location top = centre.clone().add(0, 1.6, 0);
            top.getWorld().strikeLightningEffect(centre);
            top.getWorld().spawnParticle(Particle.END_ROD, top, 80, 0.2, 0.2, 0.2, 0.25);
            top.getWorld().spawnParticle(Particle.SOUL, top, 60, 0.5, 0.6, 0.5, 0.06);
            top.getWorld().playSound(top, Sound.BLOCK_ANVIL_USE, 1f, 0.6f);
            top.getWorld().playSound(top, Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN, 1f, 0.6f);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
            Bukkit.broadcast(UnderworldPlugin.msg(p.getName() + " has taken " + prize + " from its shrine.", NamedTextColor.DARK_AQUA));
        };
        pendingFusions.put(id, finish);

        final int length = 70; // ticks
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!pendingFusions.containsKey(id)) { cancel(); return; }
                if (t >= length) { cancel(); finish.run(); return; }
                try {
                    step();
                } catch (Throwable ex) {
                    // never leave a claim stuck half-way: hand over the prize and report the problem
                    report("animation failed part-way, finishing early: " + ex);
                    cancel();
                    finish.run();
                    return;
                }
                t++;
            }

            private void step() {
                double progress = t / (double) length;
                double radius = 1.4 * (1 - progress);
                double angle = t * 0.32;
                double height = 1.6 + Math.sin(progress * Math.PI) * 0.5;

                Location a = centre.clone().add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
                a.setYaw(t * 14f);
                if (newDisplay != null) newDisplay.teleport(a);
                a.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, a, 2, 0.05, 0.05, 0.05, 0.005);
                if (oldDisplay != null) {
                    Location b = centre.clone().add(-Math.cos(angle) * radius, height, -Math.sin(angle) * radius);
                    b.setYaw(-t * 14f);
                    oldDisplay.teleport(b);
                    b.getWorld().spawnParticle(Particle.SMOKE, b, 2, 0.05, 0.05, 0.05, 0.005);
                }
                if (t % 10 == 0) {
                    centre.getWorld().playSound(centre, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.9f, 0.5f + (float) progress * 1.3f);
                    centre.getWorld().spawnParticle(Particle.SOUL, centre.clone().add(0, 1.6, 0), 8, 0.6, 0.4, 0.6, 0.02);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // if the player leaves mid-animation, finish at once so nothing is lost
    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        Runnable finish = pendingFusions.get(e.getPlayer().getUniqueId());
        if (finish != null) finish.run();
    }

    /** Every unclaimed shrine shows its prize floating and slowly turning above it. */
    private void displayTick() {
        try {
            displayTickUnsafe();
        } catch (Throwable ex) {
            report("floating prize display failed: " + ex);
        }
    }

    private void displayTickUnsafe() {
        spin = (spin + 6f) % 360f;
        for (String piece : PIECES) {
            Location loc = plugin.loadLoc("locations.shrines." + piece);
            ItemDisplay shown = idleDisplays.get(piece);
            boolean want = loc != null && loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4) && !isEmptyFor(piece, null);
            if (!want) {
                if (shown != null) { shown.remove(); idleDisplays.remove(piece); }
                continue;
            }
            Location at = new Location(loc.getWorld(), loc.getBlockX() + 0.5, loc.getBlockY() + 1.7, loc.getBlockZ() + 0.5);
            if (shown == null || !shown.isValid() || shown.getLocation().distanceSquared(at) > 0.01) {
                if (shown != null) shown.remove();
                ItemDisplay made = display(at, prize(piece));
                if (made != null) idleDisplays.put(piece, made); else idleDisplays.remove(piece);
            } else {
                shown.setRotation(spin, 0f);
            }
        }
    }

    public void removeDisplays() {
        for (ItemDisplay d : idleDisplays.values()) d.remove();
        idleDisplays.clear();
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
        plugin.applyShrineEnchants(meta, "armor");
        plugin.applyPieceEnchants(meta, piece);
        meta.getPersistentDataContainer().set(plugin.keySoulkeeper, PersistentDataType.BYTE, (byte) 1);
        if (plugin.customTextures()) {
            // silver look: custom icon in the inventory, custom armour texture when worn (trims still draw on top)
            plugin.texture(meta, "soulkeeper_" + piece);
            try {
                EquippableComponent worn = meta.getEquippable();
                worn.setSlot(switch (piece) {
                    case "helmet" -> EquipmentSlot.HEAD;
                    case "chestplate" -> EquipmentSlot.CHEST;
                    case "leggings" -> EquipmentSlot.LEGS;
                    default -> EquipmentSlot.FEET;
                });
                worn.setModel(new NamespacedKey("underworld", "soulkeeper"));
                meta.setEquippable(worn);
            } catch (Throwable ex) {
                plugin.getLogger().warning("Could not set the worn armour texture: " + ex);
            }
        }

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
