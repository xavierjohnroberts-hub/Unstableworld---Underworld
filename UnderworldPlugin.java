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

    private World underworld;
    private Items items;
    private KeeperManager keepers;
    private ShrineListener shrines;
    private QuestManager quest;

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

        items = new Items(this);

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

        keepers = new KeeperManager(this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getPluginManager().registerEvents(new EntryListener(this), this);
        getServer().getPluginManager().registerEvents(new ForgeListener(this), this);
        getServer().getPluginManager().registerEvents(keepers, this);
        keepers.start();
        shrines = new ShrineListener(this);
        getServer().getPluginManager().registerEvents(shrines, this);
        shrines.start();
        quest = new QuestManager(this);
        getServer().getPluginManager().registerEvents(quest, this);

        PluginCommand cmd = getCommand("underworld");
        if (cmd != null) {
            UnderworldCommand executor = new UnderworldCommand(this);
            cmd.setExecutor(executor);
            cmd.setTabCompleter(executor);
        }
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

    // ---- helpers ------------------------------------------------------

    /** Highest standable spot in a column between two heights, or null. */
    public static Location findGround(World w, int x, int z, int fromY, int toY) {
        for (int y = fromY; y >= toY; y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType().isSolid()
                    && b.getRelative(0, 1, 0).getType().isAir()
                    && b.getRelative(0, 2, 0).getType().isAir()) {
                return new Location(w, x + 0.5, y + 1, z + 0.5);
            }
        }
        return null;
    }

    /** A safe standing spot near the middle of the Underworld. */
    public Location safeUnderworldSpot() {
        for (int i = 0; i < 40; i++) {
            Location loc = findGround(underworld, i * 5, i * 3, 110, 5);
            if (loc != null) return loc;
        }
        return new Location(underworld, 0.5, 100, 0.5);
    }

    public static Component msg(String text, NamedTextColor color) {
        return Component.text(text, color);
    }
}
