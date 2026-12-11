package dev.underworld;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Sends resource packs to players when they join: the UnderworldSMP pack (resource-pack.url) plus any
 * others listed under resource-pack.extra-urls. Packs are ADDED, so a pack set in server.properties stays too.
 */
public class PackSender implements Listener {

    private final UnderworldPlugin plugin;
    private final Map<String, byte[]> hashes = new ConcurrentHashMap<>(); // url -> SHA-1, so players re-download when a pack changes

    public PackSender(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private String mainUrl() {
        String url = plugin.getConfig().getString("resource-pack.url", "");
        return url == null ? "" : url.trim();
    }

    /** The UnderworldSMP pack first, then the extras, in the order they are listed. */
    private List<String> urls() {
        List<String> all = new ArrayList<>();
        if (!mainUrl().isEmpty()) all.add(mainUrl());
        for (String extra : plugin.getConfig().getStringList("resource-pack.extra-urls")) {
            if (extra != null && !extra.trim().isEmpty() && !all.contains(extra.trim())) all.add(extra.trim());
        }
        return all;
    }

    /** False when the UnderworldSMP pack link is set but could not be downloaded: items then keep their vanilla look. */
    public boolean usable() {
        return mainUrl().isEmpty() || hashes.containsKey(mainUrl());
    }

    /** Downloads each pack once in the background to work out its fingerprint. */
    public void refreshHash() {
        hashes.clear();
        List<String> all = urls();
        if (all.isEmpty()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
            for (String url : all) {
                try {
                    HttpResponse<byte[]> response = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).build(),
                            HttpResponse.BodyHandlers.ofByteArray());
                    if (response.statusCode() != 200) {
                        plugin.getLogger().warning("Resource pack link answered " + response.statusCode() + ", so it will not be sent: " + url);
                        continue;
                    }
                    hashes.put(url, MessageDigest.getInstance("SHA-1").digest(response.body()));
                    plugin.getLogger().info("Resource pack found (" + response.body().length + " bytes): " + url);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Could not reach resource pack link " + url + " (" + ex + ")");
                }
            }
        });
    }

    public int send(Player p) {
        int sent = 0;
        for (String url : urls()) {
            byte[] hash = hashes.get(url);
            if (hash == null) continue; // unreachable link: skip it rather than show the player an error
            try {
                UUID id = UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8));
                p.addResourcePack(id, url, hash, null, false);
                sent++;
            } catch (Throwable ex) {
                plugin.getLogger().warning("Could not send a resource pack to " + p.getName() + ": " + ex);
            }
        }
        return sent;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) send(p);
        }, 40L);
    }
}
