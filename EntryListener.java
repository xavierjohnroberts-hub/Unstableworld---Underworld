package dev.underworld;

import java.time.Duration;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/** Fall into the void beneath the Nether and you land in the Underworld. */
public class EntryListener implements Listener {

    private final UnderworldPlugin plugin;
    private final Set<UUID> falling = new HashSet<>();

    public EntryListener(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        World w = p.getWorld();
        if (!plugin.getConfig().getBoolean("entry-from-nether-void", true)) return;
        if (w.getEnvironment() != World.Environment.NETHER || w.equals(plugin.underworld())) return;
        if (e.getTo().getY() >= w.getMinHeight() - 4) return;
        if (!falling.add(p.getUniqueId())) return;
        sendToUnderworld(p, e.getTo().getBlockX(), e.getTo().getBlockZ());
    }

    public void sendToUnderworld(Player p, int x, int z) {
        World uw = plugin.underworld();
        falling.add(p.getUniqueId());
        uw.getChunkAtAsync(new Location(uw, x, 0, z)).thenAccept(chunk -> {
            Location target = null;
            // look for open air under the roof so the player "falls in"
            for (int i = 0; i < 16 && target == null; i++) {
                int tx = (chunk.getX() << 4) + ((x + i * 5) & 15);
                int tz = (chunk.getZ() << 4) + ((z + i * 3) & 15);
                if (uw.getBlockAt(tx, 105, tz).getType().isAir() && uw.getBlockAt(tx, 106, tz).getType().isAir()
                        && UnderworldPlugin.findGround(uw, tx, tz, 104, 5) != null) {
                    target = new Location(uw, tx + 0.5, 105, tz + 0.5);
                }
            }
            // nothing solid below (void, chasm or lava sea): look further out for land
            for (int ring = 1; ring <= 12 && target == null; ring++) {
                int[][] offsets = {{ring * 24, 0}, {-ring * 24, 0}, {0, ring * 24}, {0, -ring * 24}};
                for (int[] o : offsets) {
                    Location ground = UnderworldPlugin.findGround(uw, x + o[0], z + o[1], 104, 5);
                    if (ground != null) { target = ground; break; }
                }
            }
            if (target == null) target = plugin.safeUnderworldSpot();
            target.setYaw(p.getLocation().getYaw());
            target.setPitch(p.getLocation().getPitch());

            p.setFallDistance(0);
            plugin.authorize(p);
            p.teleportAsync(target).thenAccept(ok -> {
                falling.remove(p.getUniqueId());
                if (!ok) return;
                p.setFallDistance(0);
                p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 20 * 20, 0));
                p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 20 * 30, 0));
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 20 * 6, 0));
                p.playSound(p.getLocation(), Sound.AMBIENT_SOUL_SAND_VALLEY_MOOD, 1f, 0.6f);
                p.showTitle(Title.title(
                        UnderworldPlugin.msg("THE UNDERWORLD", NamedTextColor.DARK_AQUA),
                        UnderworldPlugin.msg("The Soul Keepers know you are here.", NamedTextColor.GRAY),
                        Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(1))));
            });
        });
    }

    // no void damage while being pulled through
    @EventHandler(ignoreCancelled = true)
    public void onVoidDamage(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.VOID && falling.contains(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        falling.remove(e.getPlayer().getUniqueId());
    }
}
