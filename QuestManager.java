package dev.underworld;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * The Trial of the Forge.
 * 0 not started -> 1 slay Soul Keepers -> 2 visit every shrine -> 3 defeat the Forge Guardian
 * -> 4 bring a netherite sword and fragments to the Forge -> 5 complete (Soulbrand).
 */
public class QuestManager implements Listener {

    private final UnderworldPlugin plugin;

    public QuestManager(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    // ---- state --------------------------------------------------------

    public int stage(Player p) {
        Integer s = p.getPersistentDataContainer().get(plugin.keyQuestStage, PersistentDataType.INTEGER);
        return s == null ? 0 : s;
    }

    private void setStage(Player p, int stage) {
        p.getPersistentDataContainer().set(plugin.keyQuestStage, PersistentDataType.INTEGER, stage);
    }

    private int kills(Player p) {
        Integer k = p.getPersistentDataContainer().get(plugin.keyQuestKills, PersistentDataType.INTEGER);
        return k == null ? 0 : k;
    }

    private List<String> visited(Player p) {
        String raw = p.getPersistentDataContainer().get(plugin.keyQuestShrines, PersistentDataType.STRING);
        if (raw == null || raw.isEmpty()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(raw.split(",")));
    }

    /** Admin: put a player at a given step. 1 = just started ... 5 = complete. */
    public String forceStage(Player p, int stage) {
        stage = Math.max(1, Math.min(5, stage));
        setStage(p, stage);
        if (stage == 1) p.getPersistentDataContainer().set(plugin.keyQuestKills, PersistentDataType.INTEGER, 0);
        if (stage <= 2) p.getPersistentDataContainer().remove(plugin.keyQuestShrines);
        String step = switch (stage) {
            case 1 -> "slay " + killsNeeded() + " Soul Keepers";
            case 2 -> "touch every shrine";
            case 3 -> "return to the Forge empty-handed and defeat the Guardian";
            case 4 -> "bring a netherite sword and " + bladeCost() + " Soul Fragments to the Forge";
            default -> "complete";
        };
        if (stage < 5) {
            banner(p, "TRIAL OF THE FORGE", "Your trial has begun.");
            say(p, "Your next task: " + step + ".");
        }
        return step;
    }

    public void reset(Player p) {
        p.getPersistentDataContainer().remove(plugin.keyQuestStage);
        p.getPersistentDataContainer().remove(plugin.keyQuestKills);
        p.getPersistentDataContainer().remove(plugin.keyQuestShrines);
    }

    private int killsNeeded() { return Math.max(1, plugin.getConfig().getInt("quest.keeper-kills", 15)); }
    private int bladeCost() { return Math.max(0, plugin.getConfig().getInt("quest.blade-cost", 24)); }

    private List<String> activeShrines() {
        List<String> out = new ArrayList<>();
        for (String piece : ShrineListener.PIECES) {
            if (plugin.loadLoc("locations.shrines." + piece) != null) out.add(piece);
        }
        return out;
    }

    /** Hands out the mini reward for finishing a step. Lines in the config look like "GOLDEN_APPLE 4" or "SOUL_FRAGMENT 6". */
    private void reward(Player p, String step) {
        List<String> given = new ArrayList<>();
        for (String line : plugin.getConfig().getStringList("quest.rewards." + step)) {
            String[] parts = line.trim().split("\\s+");
            if (parts.length == 0 || parts[0].isEmpty()) continue;
            int amount = 1;
            if (parts.length > 1) {
                try { amount = Math.max(1, Math.min(64, Integer.parseInt(parts[1]))); } catch (NumberFormatException ignored) { }
            }
            ItemStack item;
            String label;
            if (parts[0].equalsIgnoreCase("SOUL_FRAGMENT")) {
                item = plugin.items().fragment(amount);
                label = amount + " Soul Fragment" + (amount == 1 ? "" : "s");
            } else {
                Material material = Material.matchMaterial(parts[0]);
                if (material == null) { plugin.getLogger().warning("Unknown quest reward item in config: " + parts[0]); continue; }
                item = new ItemStack(material, amount);
                label = amount + " " + material.name().toLowerCase().replace('_', ' ');
            }
            for (ItemStack left : p.getInventory().addItem(item).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
            given.add(label);
        }
        if (!given.isEmpty()) {
            say(p, "A reward for your progress: " + String.join(", ", given) + ".");
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.2f);
        }
    }

    private void say(Player p, String text) {
        p.sendMessage(Component.text("[The Forge] ", NamedTextColor.DARK_AQUA).append(Component.text(text, NamedTextColor.GRAY)));
    }

    private void banner(Player p, String title, String subtitle) {
        p.showTitle(Title.title(UnderworldPlugin.msg(title, NamedTextColor.AQUA), UnderworldPlugin.msg(subtitle, NamedTextColor.GRAY),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1))));
        p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 1f, 0.6f);
    }

    // ---- at the Forge -------------------------------------------------

    /** Called when the Forge is right-clicked. Returns true if the quest handled the click. */
    public boolean handleForge(Player p, Block forge) {
        if (!plugin.getConfig().getBoolean("quest.enabled", true)) return false;
        ItemStack held = p.getInventory().getItemInMainHand();
        int stage = stage(p);

        // final step: trade a netherite sword for the blade
        if (stage == 4 && held.getType() == Material.NETHERITE_SWORD && !isBlade(held)) {
            if (plugin.limitReached("soulbrand")) {
                say(p, "You are too late. Soulbrand has already been forged, and I will not make another.");
                return true;
            }
            int cost = bladeCost();
            int have = plugin.items().countFragments(p);
            if (have < cost) {
                say(p, "The blade needs " + cost + " Soul Fragments. You carry " + have + ".");
                return true;
            }
            plugin.items().takeFragments(p, cost);
            plugin.countForged("soulbrand");
            p.getInventory().setItemInMainHand(blade());
            setStage(p, 5);
            Location centre = forge.getLocation().add(0.5, 1.2, 0.5);
            forge.getWorld().strikeLightningEffect(centre);
            forge.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, centre, 150, 0.5, 0.9, 0.5, 0.08);
            forge.getWorld().playSound(centre, Sound.BLOCK_ANVIL_USE, 1f, 0.4f);
            forge.getWorld().playSound(centre, Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 0.8f);
            banner(p, "SOULBRAND", "The Forge has answered.");
            Bukkit.broadcast(UnderworldPlugin.msg(p.getName() + " has completed the Trial of the Forge and wields Soulbrand.", NamedTextColor.AQUA));
            return true;
        }

        if (!held.getType().isAir()) return false; // let the normal forge recipes handle held items

        if (stage < 5 && plugin.limitReached("soulbrand")) {
            say(p, "Soulbrand has already been forged. There is no trial left to give.");
            return true;
        }

        switch (stage) {
            case 0 -> {
                setStage(p, 1);
                p.getPersistentDataContainer().set(plugin.keyQuestKills, PersistentDataType.INTEGER, 0);
                banner(p, "TRIAL OF THE FORGE", "Prove yourself against the Soul Keepers.");
                say(p, "You want a blade of mine? Then feed me. Slay " + killsNeeded() + " Soul Keepers and return.");
            }
            case 1 -> say(p, "Soul Keepers slain: " + kills(p) + " / " + killsNeeded() + ". Keep hunting.");
            case 2 -> {
                List<String> left = activeShrines();
                left.removeAll(visited(p));
                say(p, "Touch every shrine of the Soulkeeper's armour. Still to find: " + String.join(", ", left) + ".");
            }
            case 3 -> {
                if (guardianAlive(p)) {
                    say(p, "Your Guardian still lives. Finish it.");
                } else {
                    spawnGuardian(p, forge);
                    banner(p, "THE FORGE GUARDIAN", "Defeat it.");
                }
            }
            case 4 -> say(p, "Hold a netherite sword and bring " + bladeCost() + " Soul Fragments. I will do the rest.");
            default -> {
                say(p, "Your trial is complete. Soulbrand is yours.");
                return false;
            }
        }
        return true;
    }

    // ---- progress -----------------------------------------------------

    @EventHandler
    public void onDeath(EntityDeathEvent e) {
        if (!plugin.keepers().isKeeperMob(e.getEntity())) return;
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;

        String owner = e.getEntity().getPersistentDataContainer().get(plugin.keyGuardianOwner, PersistentDataType.STRING);
        if (owner != null) {
            if (owner.equals(killer.getUniqueId().toString()) && stage(killer) == 3) {
                setStage(killer, 4);
                reward(killer, "guardian");
                banner(killer, "GUARDIAN DEFEATED", "Return to the Forge.");
                say(killer, "Good. Bring me a netherite sword and " + bladeCost() + " Soul Fragments.");
            }
            return;
        }

        if (stage(killer) != 1) return;
        int kills = kills(killer) + 1;
        killer.getPersistentDataContainer().set(plugin.keyQuestKills, PersistentDataType.INTEGER, kills);
        if (kills < killsNeeded()) {
            killer.sendActionBar(UnderworldPlugin.msg("Trial of the Forge: " + kills + " / " + killsNeeded() + " Soul Keepers", NamedTextColor.AQUA));
            return;
        }
        reward(killer, "kills");
        if (activeShrines().isEmpty()) {
            setStage(killer, 3);
            banner(killer, "THE FORGE CALLS", "Return to the Forge with empty hands.");
            say(killer, "Enough. Come back to me, with empty hands, and face my Guardian.");
        } else {
            setStage(killer, 2);
            banner(killer, "THE SHRINES", "Touch every shrine of the Soulkeeper's armour.");
            say(killer, "Enough blood. Now find the shrines and lay a hand on each.");
        }
    }

    @EventHandler
    public void onShrineTouch(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND || e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null) return;
        Player p = e.getPlayer();
        if (stage(p) != 2) return;
        String piece = plugin.shrines().pieceAt(e.getClickedBlock());
        if (piece == null) return;

        List<String> visited = visited(p);
        if (visited.contains(piece)) return;
        visited.add(piece);
        p.getPersistentDataContainer().set(plugin.keyQuestShrines, PersistentDataType.STRING, String.join(",", visited));

        List<String> active = activeShrines();
        if (visited.containsAll(active)) {
            setStage(p, 3);
            reward(p, "shrines");
            banner(p, "THE FORGE CALLS", "Return to the Forge with empty hands.");
            say(p, "Every shrine knows you now. Come back to me, with empty hands, and face my Guardian.");
        } else {
            long done = active.stream().filter(visited::contains).count();
            p.sendActionBar(UnderworldPlugin.msg("Trial of the Forge: " + done + " / " + active.size() + " shrines", NamedTextColor.AQUA));
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.7f);
        }
    }

    // ---- the Guardian -------------------------------------------------

    private boolean guardianAlive(Player p) {
        String id = p.getUniqueId().toString();
        for (WitherSkeleton w : plugin.underworld().getEntitiesByClass(WitherSkeleton.class)) {
            if (id.equals(w.getPersistentDataContainer().get(plugin.keyGuardianOwner, PersistentDataType.STRING))) return true;
        }
        for (WitherSkeleton w : p.getWorld().getEntitiesByClass(WitherSkeleton.class)) {
            if (id.equals(w.getPersistentDataContainer().get(plugin.keyGuardianOwner, PersistentDataType.STRING))) return true;
        }
        return false;
    }

    private void spawnGuardian(Player p, Block forge) {
        Location loc = forge.getLocation().add(0.5, 1, 0.5);
        double health = Math.max(20, plugin.getConfig().getDouble("quest.guardian-health", 150));
        loc.getWorld().strikeLightningEffect(loc);
        loc.getWorld().spawn(loc, WitherSkeleton.class, g -> {
            g.getPersistentDataContainer().set(plugin.keyKeeperMob, PersistentDataType.BYTE, (byte) 1);
            g.getPersistentDataContainer().set(plugin.keyGuardianOwner, PersistentDataType.STRING, p.getUniqueId().toString());
            g.customName(Component.text("Forge Guardian", NamedTextColor.DARK_RED).decoration(TextDecoration.BOLD, true));
            g.setCustomNameVisible(true);
            g.setRemoveWhenFarAway(false);
            g.setCanPickupItems(false);
            if (g.getEquipment() != null) {
                g.getEquipment().setItemInMainHand(new ItemStack(Material.NETHERITE_AXE));
                g.getEquipment().setHelmet(new ItemStack(Material.NETHERITE_HELMET));
                g.getEquipment().setChestplate(new ItemStack(Material.NETHERITE_CHESTPLATE));
                g.getEquipment().setLeggings(new ItemStack(Material.NETHERITE_LEGGINGS));
                g.getEquipment().setBoots(new ItemStack(Material.NETHERITE_BOOTS));
                g.getEquipment().setItemInMainHandDropChance(0f);
                g.getEquipment().setHelmetDropChance(0f);
                g.getEquipment().setChestplateDropChance(0f);
                g.getEquipment().setLeggingsDropChance(0f);
                g.getEquipment().setBootsDropChance(0f);
            }
            AttributeInstance max = g.getAttribute(Attribute.MAX_HEALTH);
            if (max != null) {
                max.setBaseValue(health);
                g.setHealth(health);
            }
            g.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, PotionEffect.INFINITE_DURATION, 1, false, false));
            g.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
            g.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
            g.setTarget(p);
        });
        loc.getWorld().playSound(loc, Sound.ENTITY_WITHER_SPAWN, 1f, 0.7f);
    }

    // ---- Soulbrand ----------------------------------------------------

    public ItemStack blade() {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Soulbrand", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(
                Component.text("Forged in the Underworld.", NamedTextColor.DARK_AQUA).decoration(TextDecoration.ITALIC, false),
                Component.text("Each full strike withers its victim", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false),
                Component.text("and feeds a little life to its wielder.", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
        meta.addEnchant(Enchantment.SHARPNESS, 8, true);
        meta.addEnchant(Enchantment.LOOTING, 4, true);
        meta.addEnchant(Enchantment.SWEEPING_EDGE, 3, true);
        meta.setUnbreakable(true);
        plugin.texture(meta, "soul_blade");
        meta.getPersistentDataContainer().set(plugin.keyQuestBlade, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(plugin.keyForged, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isBlade(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(plugin.keyQuestBlade, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBladeHit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || !(e.getEntity() instanceof LivingEntity victim)) return;
        if (!isBlade(p.getInventory().getItemInMainHand())) return;
        if (p.getAttackCooldown() < 0.9f) return; // only full-strength swings
        victim.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 80, 1));
        p.heal(2.0);
        victim.getWorld().spawnParticle(Particle.SOUL, victim.getLocation().add(0, 1, 0), 12, 0.3, 0.5, 0.3, 0.03);
        victim.getWorld().playSound(victim.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 1f, 1f);
    }
}
