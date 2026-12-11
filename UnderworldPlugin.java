package dev.underworld;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class UnderworldPlugin extends JavaPlugin {

    public NamespacedKey keyTotemOwner;
    public NamespacedKey keyFragment;
    public NamespacedKey keyForged;
    public NamespacedKey keyKeeperMob;
    public NamespacedKey keyKeeperRole;
    public NamespacedKey keyCapturedUntil;
    public NamespacedKey keyHasForgedTotem;
    public NamespacedKey keyQuestStage;
    public NamespacedKey keyQuestKills;
    public NamespacedKey keyQuestShrines;
    public NamespacedKey keyQuestBlade;
    public NamespacedKey keyGuardianOwner;
    public NamespacedKey keyRetrimmed;
    public NamespacedKey keyMace;
    public NamespacedKey keyStacker;
    public NamespacedKey keySoulkeeper;

    private World underworld;
    private Items items;
    private KeeperManager keepers;
    private ShrineListener shrines;
    private QuestManager quest;
    private PackSender pack;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        keyTotemOwner = new NamespacedKey(this, "totem_owner");
        keyFragment = new NamespacedKey(this, "soul_fragment");
        keyForged = new NamespacedKey(this, "soulforged");
        keyKeeperMob = new NamespacedKey(this, "soul_keeper");
        keyKeeperRole = new NamespacedKey(this, "keeper_role");
        keyCapturedUntil = new NamespacedKey(this, "captured_until");
        keyHasForgedTotem = new NamespacedKey(this, "has_forged_totem");
        keyQuestStage = new NamespacedKey(this, "quest_stage");
        keyQuestKills = new NamespacedKey(this, "quest_kills");
        keyQuestShrines = new NamespacedKey(this, "quest_shrines");
        keyQuestBlade = new NamespacedKey(this, "quest_blade");
        keyGuardianOwner = new NamespacedKey(this, "guardian_owner");
        keyRetrimmed = new NamespacedKey(this, "forge_trim");
        keyMace = new NamespacedKey(this, "soul_bound_mace");
        keyStacker = new NamespacedKey(this, "soul_stacker");
        keySoulkeeper = new NamespacedKey(this, "soulkeeper_armor");

        items = new Items(this);
        ensureEnchantDefaults();

        String worldName = getConfig().getString("world-name", "underworld");
        underworld = new WorldCreator(worldName)
                .environment(World.Environment.NETHER)
                .generator(new UnderworldGenerator())
                .createWorld();
        if (underworld == null) {
            getLogger().severe("Could not create the Underworld world - disabling.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        if (getConfig().getBoolean("keepers.fix-peaceful", true) && underworld.getDifficulty() == org.bukkit.Difficulty.PEACEFUL) {
            underworld.setDifficulty(org.bukkit.Difficulty.EASY);
            getLogger().info("The Underworld was on Peaceful, which deletes Soul Keepers. Set it to Easy.");
        }
        getLogger().info("UnderworldSMP " + getPluginMeta().getVersion() + " ready. World: " + underworld.getName() + ", difficulty: " + underworld.getDifficulty());

        keepers = new KeeperManager(this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        EntryListener entry = new EntryListener(this);
        getServer().getPluginManager().registerEvents(entry, this);
        getServer().getPluginManager().registerEvents(new PortalListener(this, entry), this);
        getServer().getPluginManager().registerEvents(new ForgeListener(this), this);
        getServer().getPluginManager().registerEvents(keepers, this);
        keepers.start();
        shrines = new ShrineListener(this);
        getServer().getPluginManager().registerEvents(shrines, this);
        shrines.start();
        pack = new PackSender(this);
        getServer().getPluginManager().registerEvents(pack, this);
        pack.refreshHash();
        quest = new QuestManager(this);
        Bukkit.getScheduler().runTaskTimer(this, this::armorBonusTick, 40L, 40L);
        getServer().getPluginManager().registerEvents(quest, this);

        PluginCommand cmd = getCommand("underworld");
        if (cmd != null) {
            UnderworldCommand executor = new UnderworldCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (shrines != null) shrines.removeDisplays();
    }

    public World underworld() { return underworld; }
    public Items items() { return items; }
    public KeeperManager keepers() { return keepers; }
    public ShrineListener shrines() { return shrines; }
    public QuestManager quest() { return quest; }

    public boolean inUnderworld(Player p) {
        return p.getWorld().equals(underworld);
    }

    // ---- player state -------------------------------------------------

    public boolean isKeeperRole(Player p) {
        return p.getPersistentDataContainer().has(keyKeeperRole, PersistentDataType.BYTE);
    }

    public void setKeeperRole(Player p, boolean keeper) {
        if (keeper) p.getPersistentDataContainer().set(keyKeeperRole, PersistentDataType.BYTE, (byte) 1);
        else p.getPersistentDataContainer().remove(keyKeeperRole);
    }

    public boolean isPrisoner(Player p) {
        return p.getPersistentDataContainer().has(keyCapturedUntil, PersistentDataType.LONG);
    }

    /** May this player break / place blocks in the Underworld right now? */
    public boolean canBuild(Player p) {
        if (p.hasPermission("underworld.bypass") || isKeeperRole(p)) return true;
        if (isPrisoner(p)) return false;
        return items.isOwnTotem(p.getInventory().getItemInOffHand(), p);
    }

    // ---- saved locations ----------------------------------------------

    public void saveLoc(String path, Location loc) {
        getConfig().set(path + ".world", loc.getWorld().getName());
        getConfig().set(path + ".x", loc.getX());
        getConfig().set(path + ".y", loc.getY());
        getConfig().set(path + ".z", loc.getZ());
        saveConfig();
    }

    public Location loadLoc(String path) {
        String worldName = getConfig().getString(path + ".world");
        if (worldName == null) return null;
        World w = Bukkit.getWorld(worldName);
        if (w == null) return null;
        return new Location(w, getConfig().getDouble(path + ".x"), getConfig().getDouble(path + ".y"), getConfig().getDouble(path + ".z"));
    }

    public boolean isForge(Block block) {
        Location forge = loadLoc("locations.forge");
        return forge != null && block.getWorld().equals(forge.getWorld())
                && block.getX() == forge.getBlockX() && block.getY() == forge.getBlockY() && block.getZ() == forge.getBlockZ();
    }

    // ---- shrine prize enchantments (editable with /underworld shrineenchant) ----

    /** Writes the default enchantments into config.yml the first time, so they can be edited. */
    private void ensureEnchantDefaults() {
        boolean changed = false;
        // make the saved state visible in config.yml so it can be edited by hand
        for (String piece : ShrineListener.PIECES) {
            if (!getConfig().isList("shrines-claimed." + piece)) {
                getConfig().set("shrines-claimed." + piece, new java.util.ArrayList<String>());
                changed = true;
            }
        }
        if (getConfig().get("forged-counts.soulbrand", null) == null) {
            getConfig().set("forged-counts.soulbrand", 0);
            changed = true;
        }
        if (getConfig().get("shrines.armor-enchants", null) == null && !getConfig().getBoolean("shrines.enchants-written", false)) {
            getConfig().set("shrines.armor-enchants.protection", 5);
            getConfig().set("shrines.armor-enchants.fire_protection", 4);
            getConfig().set("shrines.armor-enchants.projectile_protection", 4);
            getConfig().set("shrines.armor-unbreakable", true);
            getConfig().set("shrines.mace-enchants.density", 7);
            getConfig().set("shrines.mace-enchants.breach", 5);
            getConfig().set("shrines.mace-enchants.wind_burst", 4);
            getConfig().set("shrines.mace-enchants.fire_aspect", 3);
            getConfig().set("shrines.mace-unbreakable", true);
            getConfig().set("shrines.enchants-written", true);
            changed = true;
        }
        if (getConfig().get("shrines.spear-enchants", null) == null && !getConfig().getBoolean("shrines.spear-enchants-written", false)) {
            getConfig().set("shrines.spear-enchants.sharpness", 7);
            getConfig().set("shrines.spear-enchants.lunge", 4);
            getConfig().set("shrines.spear-enchants.looting", 4);
            getConfig().set("shrines.spear-unbreakable", true);
            getConfig().set("shrines.spear-enchants-written", true);
            changed = true;
        }
        // 1.16.0: Soulkeeper's armour maxed out (added once; edit afterwards with /underworld shrineenchant)
        if (!getConfig().getBoolean("shrines.maxed-written", false)) {
            setIfAbsent("shrines.armor-enchants.protection", 5);
            setIfAbsent("shrines.armor-enchants.fire_protection", 4);
            setIfAbsent("shrines.armor-enchants.projectile_protection", 4);
            setIfAbsent("shrines.armor-enchants.blast_protection", 4);
            setIfAbsent("shrines.armor-enchants.thorns", 3);
            setIfAbsent("shrines.helmet-enchants.respiration", 3);
            setIfAbsent("shrines.helmet-enchants.aqua_affinity", 1);
            setIfAbsent("shrines.leggings-enchants.swift_sneak", 3);
            setIfAbsent("shrines.boots-enchants.feather_falling", 4);
            setIfAbsent("shrines.boots-enchants.depth_strider", 3);
            setIfAbsent("shrines.boots-enchants.soul_speed", 3);
            getConfig().set("shrines.maxed-written", true);
            changed = true;
        }
        // 1.16.0: the Soulforged Chestplate is no longer offered by the Forge
        if (!getConfig().getBoolean("forge.chestplate-removed", false)) {
            getConfig().set("forge.upgrades.chestplate", null);
            getConfig().set("forge.chestplate-removed", true);
            changed = true;
        }
        if (changed) saveConfig();
    }

    private void setIfAbsent(String path, Object value) {
        if (getConfig().get(path, null) == null) getConfig().set(path, value);
    }

    /** Extra enchantments for one armour slot (helmet, chestplate, leggings or boots), on top of the shared armour ones. */
    public void applyPieceEnchants(org.bukkit.inventory.meta.ItemMeta meta, String piece) {
        org.bukkit.configuration.ConfigurationSection section = getConfig().getConfigurationSection("shrines." + piece + "-enchants");
        if (section == null) return;
        for (String key : section.getKeys(false)) {
            org.bukkit.enchantments.Enchantment ench = enchantment(key);
            int level = section.getInt(key);
            if (ench != null && level > 0) meta.addEnchant(ench, Math.min(level, 255), true);
        }
    }

    /** True for armour that came from a Soulkeeper shrine (or /underworld give). */
    public boolean isSoulkeeperArmor(org.bukkit.inventory.ItemStack item) {
        if (item == null || !item.hasItemMeta()) return false;
        org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
        if (meta.getPersistentDataContainer().has(keySoulkeeper, PersistentDataType.BYTE)) return true;
        // pieces claimed before 1.16.0 carry no tag: recognise them by trim mark + unbreakable + netherite
        return meta.getPersistentDataContainer().has(keyRetrimmed, PersistentDataType.BYTE) && meta.isUnbreakable()
                && item.getType().name().startsWith("NETHERITE_") && ShrineListener.pieceOf(item.getType()) != null;
    }

    /** Each Soulkeeper piece worn gives one level of Strength and one of Speed. */
    private void armorBonusTick() {
        if (!getConfig().getBoolean("armor-bonus.enabled", true)) return;
        boolean stack = getConfig().getBoolean("armor-bonus.stack-per-piece", true);
        for (Player p : Bukkit.getOnlinePlayers()) {
            int worn = 0;
            for (org.bukkit.inventory.ItemStack piece : p.getInventory().getArmorContents()) {
                if (isSoulkeeperArmor(piece)) worn++;
            }
            if (worn == 0) continue;
            int level = stack ? worn : 1;
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.STRENGTH, 100, level - 1, true, false, true));
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SPEED, 100, level - 1, true, false, true));
        }
    }

    public static org.bukkit.enchantments.Enchantment enchantment(String name) {
        try {
            return io.papermc.paper.registry.RegistryAccess.registryAccess()
                    .getRegistry(io.papermc.paper.registry.RegistryKey.ENCHANTMENT)
                    .get(NamespacedKey.minecraft(name.toLowerCase()));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    /** kind is "armor" or "mace". Puts that prize's configured enchantments on the item. */
    public void applyShrineEnchants(org.bukkit.inventory.meta.ItemMeta meta, String kind) {
        org.bukkit.configuration.ConfigurationSection section = getConfig().getConfigurationSection("shrines." + kind + "-enchants");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                org.bukkit.enchantments.Enchantment ench = enchantment(key);
                int level = section.getInt(key);
                if (ench == null) { getLogger().warning("Unknown enchantment in config: " + key); continue; }
                if (level > 0) meta.addEnchant(ench, Math.min(level, 255), true);
            }
        }
        meta.setUnbreakable(getConfig().getBoolean("shrines." + kind + "-unbreakable", true));
    }

    // ---- custom textures ----------------------------------------------

    public boolean customTextures() {
        return getConfig().getBoolean("custom-textures", true) && getConfig().getBoolean("quest.custom-texture", true)
                && (pack == null || pack.usable());
    }

    /** Points an item at a model in the UnderworldSMP resource pack (assets/underworld/items/<name>.json). */
    public void texture(org.bukkit.inventory.meta.ItemMeta meta, String name) {
        if (customTextures()) meta.setItemModel(new NamespacedKey("underworld", name));
    }

    // ---- teleports the plugin itself performs --------------------------

    private final java.util.Map<java.util.UUID, Integer> authorized = new java.util.HashMap<>();

    /** Call just before the plugin moves a player across the Underworld's border. */
    public void authorize(Player p) {
        authorized.put(p.getUniqueId(), Bukkit.getCurrentTick() + 200);
    }

    public boolean isAuthorized(Player p) {
        Integer until = authorized.get(p.getUniqueId());
        return until != null && Bukkit.getCurrentTick() <= until;
    }

    public PackSender pack() { return pack; }

    // ---- server-wide forging limits -----------------------------------

    /** Every item the Forge can make: soulbrand, soul-totem, trim, plus each upgrade id from the config. */
    public java.util.List<String> limitIds() {
        java.util.List<String> ids = new java.util.ArrayList<>(java.util.List.of("soulbrand", "soul-totem", "trim"));
        org.bukkit.configuration.ConfigurationSection upgrades = getConfig().getConfigurationSection("forge.upgrades");
        if (upgrades != null) {
            for (String id : upgrades.getKeys(false)) if (!ids.contains(id)) ids.add(id);
        }
        return ids;
    }

    /** Max that may ever be forged server-wide (0 = unlimited). */
    public int limitOf(String id) {
        return Math.max(0, getConfig().getInt("limits." + id, 0));
    }

    public int forgedCount(String id) {
        return getConfig().getInt("forged-counts." + id, 0);
    }

    public void setLimit(String id, int limit) {
        getConfig().set("limits." + id, Math.max(0, limit));
        saveConfig();
    }

    public boolean limitReached(String id) {
        int limit = limitOf(id);
        return limit > 0 && forgedCount(id) >= limit;
    }

    public void countForged(String id) {
        getConfig().set("forged-counts." + id, getConfig().getInt("forged-counts." + id, 0) + 1);
        saveConfig();
    }

    public void resetForgedCounts() {
        getConfig().set("forged-counts", null);
        saveConfig();
    }

    // ---- helpers ------------------------------------------------------

    /** Highest standable spot in a column between two heights, or null. */
    public static Location findGround(World w, int x, int z, int fromY, int toY) {
        for (int y = fromY; y >= toY; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType().isSolid() && isOpen(b.getRelative(0, 1, 0)) && isOpen(b.getRelative(0, 2, 0))) {
                return new Location(w, x + 0.5, y + 1, z + 0.5);
            }
        }
        return null;
    }

    /** Air, or something walk-through such as a snow layer, roots or sprouts (never lava, water or fire). */
    private static boolean isOpen(Block b) {
        org.bukkit.Material type = b.getType();
        if (type.isAir()) return true;
        if (type.isSolid() || b.isLiquid()) return false;
        return type != org.bukkit.Material.SOUL_FIRE && type != org.bukkit.Material.FIRE;
    }

    /** A safe standing spot near the middle of the Underworld. */
    public Location safeUnderworldSpot() {
        for (int i = 0; i < 120; i++) {
            Location loc = findGround(underworld, i * 9, i * 5, 110, 5);
            if (loc != null) return loc;
            loc = findGround(underworld, -i * 9, i * 5, 110, 5);
            if (loc != null) return loc;
        }
        return new Location(underworld, 0.5, 100, 0.5);
    }

    public static Component msg(String text, NamedTextColor color) {
        return Component.text(text, color);
    }
}
