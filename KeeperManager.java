package dev.underworld;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Soul Keepers: guards that hunt intruders and drag them to the prison. */
public class KeeperManager implements Listener {

    private final UnderworldPlugin plugin;

    public KeeperManager(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private org.bukkit.scheduler.BukkitTask spawnTask;

    public void start() {
        restartSpawner();
        Bukkit.getScheduler().runTaskTimer(plugin, this::releaseTick, 100L, 100L);
    }

    /** (Re)starts the keeper spawner with the interval currently in the config. Returns the interval in seconds. */
    public long restartSpawner() {
        if (spawnTask != null) spawnTask.cancel();
        long seconds = Math.max(5, plugin.getConfig().getInt("keepers.spawn-interval-seconds", 20));
        spawnTask = Bukkit.getScheduler().runTaskTimer(plugin, this::spawnTick, seconds * 20L, seconds * 20L);
        return seconds;
    }

    public boolean isKeeperMob(Entity entity) {
        return entity instanceof WitherSkeleton
                && entity.getPersistentDataContainer().has(plugin.keyKeeperMob, PersistentDataType.BYTE);
    }

    private boolean isIntruder(Player p) {
        return (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                && !plugin.isKeeperRole(p) && !plugin.isPrisoner(p);
    }

    /** Keepers appear around everyone except spectators, Soul Keeper players and prisoners. */
    private boolean spawnsFor(Player p) {
        return p.getGameMode() != GameMode.SPECTATOR && !plugin.isKeeperRole(p) && !plugin.isPrisoner(p);
    }

    /** Other plugins (region or mob blockers) must not stop Soul Keepers from spawning. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onKeeperSpawn(CreatureSpawnEvent e) {
        if (e.isCancelled() && isKeeperMob(e.getEntity())) e.setCancelled(false);
    }

    // ---- spawning -----------------------------------------------------

    private void spawnTick() {
        if (!plugin.getConfig().getBoolean("keepers.enabled", true)) return;
        int max = plugin.getConfig().getInt("keepers.max-per-player", 3);
        ThreadLocalRandom rng = ThreadLocalRandom.current();

        // hostile mobs cannot exist on Peaceful, so keep the Underworld off it
        if (plugin.getConfig().getBoolean("keepers.fix-peaceful", true)
                && plugin.underworld().getDifficulty() == Difficulty.PEACEFUL) {
            plugin.underworld().setDifficulty(Difficulty.EASY);
            plugin.getLogger().info("The Underworld was on Peaceful, which deletes Soul Keepers. Set it to Easy.");
        }

        for (Player p : plugin.underworld().getPlayers()) {
            if (!spawnsFor(p)) continue;
            long nearby = p.getNearbyEntities(40, 30, 40).stream().filter(this::isKeeperMob).count();
            if (nearby >= max) continue;

            for (int attempt = 0; attempt < 24; attempt++) {
                double angle = rng.nextDouble(Math.PI * 2);
                double dist = rng.nextDouble(14, 24);
                int x = p.getLocation().getBlockX() + (int) (Math.cos(angle) * dist);
                int z = p.getLocation().getBlockZ() + (int) (Math.sin(angle) * dist);
                if (!p.getWorld().isChunkLoaded(x >> 4, z >> 4)) continue;
                int py = p.getLocation().getBlockY();
                Location loc = UnderworldPlugin.findGround(p.getWorld(), x, z, Math.min(py + 10, 112), Math.max(py - 20, 2));
                if (loc == null) continue;
                spawnKeeper(loc, isIntruder(p) ? p : null);
                break;
            }
        }
    }

    public WitherSkeleton spawnKeeper(Location loc, Player target) {
        WitherSkeleton keeper = loc.getWorld().spawn(loc, WitherSkeleton.class, k -> {
            k.getPersistentDataContainer().set(plugin.keyKeeperMob, PersistentDataType.BYTE, (byte) 1);
            k.customName(UnderworldPlugin.msg("Soul Keeper", NamedTextColor.DARK_AQUA));
            k.setCustomNameVisible(true);
            k.setRemoveWhenFarAway(true);
            k.setCanPickupItems(false);
            if (k.getEquipment() != null) {
                k.getEquipment().setItemInMainHand(new ItemStack(Material.NETHERITE_SWORD));
                k.getEquipment().setItemInMainHandDropChance(0f);
                k.getEquipment().setHelmet(new ItemStack(Material.NETHERITE_HELMET));
                k.getEquipment().setHelmetDropChance(0f);
            }
            k.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, PotionEffect.INFINITE_DURATION, 0, false, false));
            k.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false));
            if (target != null) k.setTarget(target);
        });
        loc.getWorld().spawnParticle(Particle.SOUL, loc.clone().add(0, 1, 0), 25, 0.3, 0.8, 0.3, 0.02);
        loc.getWorld().playSound(loc, Sound.ENTITY_WITHER_SKELETON_AMBIENT, 1f, 0.5f);
        return keeper;
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent e) {
        if (!isKeeperMob(e.getEntity())) return;
        if (e.getTarget() instanceof Player p && !isIntruder(p)) e.setCancelled(true);
    }

    @EventHandler
    public void onKeeperDeath(EntityDeathEvent e) {
        if (!isKeeperMob(e.getEntity())) return;
        e.getDrops().clear();
        if (e.getEntity().getKiller() != null) {
            int max = Math.max(1, plugin.getConfig().getInt("keepers.max-fragment-drop", 2));
            e.getDrops().add(plugin.items().fragment(ThreadLocalRandom.current().nextInt(1, max + 1)));
        }
    }

    // ---- capture ------------------------------------------------------

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKeeperHit(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Player p) || !isKeeperMob(e.getDamager())) return;
        if (plugin.isPrisoner(p)) { e.setCancelled(true); return; }
        if (e.getFinalDamage() < p.getHealth()) return;
        Location prison = plugin.loadLoc("locations.prison");
        if (prison == null) return; // no prison set: the keeper simply kills
        e.setCancelled(true);
        capture(p, prison);
    }

    public void capture(Player p, Location prison) {
        long minutes = Math.max(1, plugin.getConfig().getInt("keepers.capture-minutes", 10));
        long until = System.currentTimeMillis() + minutes * 60_000L;
        p.getPersistentDataContainer().set(plugin.keyCapturedUntil, PersistentDataType.LONG, until);
        p.setFireTicks(0);
        p.setFallDistance(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 20 * 15, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 20 * 4, 0));
        plugin.authorize(p);
        p.teleportAsync(prison).thenAccept(ok -> {
            p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 1f, 0.5f);
            p.showTitle(Title.title(
                    UnderworldPlugin.msg("CAPTURED", NamedTextColor.DARK_RED),
                    UnderworldPlugin.msg("The Soul Keepers hold you for " + minutes + " minutes.", NamedTextColor.GRAY),
                    Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(4), Duration.ofSeconds(1))));
        });
    }

    public void release(Player p, boolean teleport) {
        p.getPersistentDataContainer().remove(plugin.keyCapturedUntil);
        if (teleport) { plugin.authorize(p); p.teleportAsync(plugin.safeUnderworldSpot()); }
        p.sendMessage(UnderworldPlugin.msg("The Soul Keepers have released you. Run.", NamedTextColor.DARK_AQUA));
    }

    private void releaseTick() {
        long now = System.currentTimeMillis();
        for (Player p : Bukkit.getOnlinePlayers()) {
            Long until = p.getPersistentDataContainer().get(plugin.keyCapturedUntil, PersistentDataType.LONG);
            if (until != null && until <= now) release(p, true);
        }
    }

    // prisoners cannot wander off
    @EventHandler(ignoreCancelled = true)
    public void onPrisonerMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (!plugin.isPrisoner(p)) return;
        if (e.getFrom().getBlockX() == e.getTo().getBlockX() && e.getFrom().getBlockZ() == e.getTo().getBlockZ()
                && e.getFrom().getBlockY() == e.getTo().getBlockY()) return;
        Location prison = plugin.loadLoc("locations.prison");
        if (prison == null) return;
        double radius = plugin.getConfig().getDouble("keepers.prison-radius", 6);
        if (!e.getTo().getWorld().equals(prison.getWorld()) || e.getTo().distanceSquared(prison) > radius * radius) {
            e.setTo(prison);
            p.sendActionBar(UnderworldPlugin.msg("You are a prisoner of the Soul Keepers.", NamedTextColor.RED));
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getEntity().getPersistentDataContainer().remove(plugin.keyCapturedUntil);
    }
}
