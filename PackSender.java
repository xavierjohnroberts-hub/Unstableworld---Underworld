package dev.underworld;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.time.Duration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/** Sends the UnderworldSMP resource pack to players when they join, if a download link is set in the config. */
public class PackSender implements Listener {

    private final UnderworldPlugin plugin;
    private volatile byte[] hash; // SHA-1 of the pack, so players re-download when it changes

    public PackSender(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private String url() {
        String url = plugin.getConfig().getString("resource-pack.url", "");
        return url == null ? "" : url.trim();
    }

    /** False when a link is set but could not be downloaded: then items keep their vanilla look instead of a broken texture. */
    public boolean usable() {
        return url().isEmpty() || hash != null;
    }

    /** Downloads the pack once in the background to work out its fingerprint. */
    public void refreshHash() {
        String url = url();
        hash = null;
        if (url.isEmpty()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
                HttpResponse<byte[]> response = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() != 200) {
                    plugin.getLogger().warning("Resource pack link answered " + response.statusCode() + ". Players will not get the textures: " + url);
                    return;
                }
                hash = MessageDigest.getInstance("SHA-1").digest(response.body());
                plugin.getLogger().info("Resource pack found (" + response.body().length + " bytes). It will be sent to players as they join.");
            } catch (Exception ex) {
                plugin.getLogger().warning("Could not reach the resource pack link (" + ex + "). Players will not get the textures.");
            }
        });
    }

    public void send(Player p) {
        String url = url();
        if (url.isEmpty()) return;
        byte[] h = hash;
        try {
            if (h != null) p.setResourcePack(url, h);
            else p.setResourcePack(url);
        } catch (Throwable ex) {
            plugin.getLogger().warning("Could not send the resource pack to " + p.getName() + ": " + ex);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) send(p);
        }, 40L);
    }
}
