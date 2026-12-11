package dev.underworld;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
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
 * Sends resource packs to players: the UnderworldSMP pack (resource-pack.url) plus any listed under
 * resource-pack.extra-urls. Packs are ADDED, so a pack set in server.properties stays too.
 *
 * The packs are sent WITHOUT a checksum on purpose. A checksum makes the player's game reject the pack
 * whenever the host is still serving an older copy than the one the server looked at, which left every
 * custom item as a purple-and-black square. Instead the server re-checks each link every few minutes and
 * sends the pack again to everyone online when its contents change.
 */
public class PackSender implements Listener {

    private final UnderworldPlugin plugin;
    private final Map<String, String> fingerprints = new ConcurrentHashMap<>(); // url -> SHA-1 hex of what the link last served
    private boolean timerStarted = false;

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

    /** False when the UnderworldSMP pack link is set but has never been reachable: new items then keep their vanilla look. */
    public boolean usable() {
        return mainUrl().isEmpty() || fingerprints.containsKey(mainUrl());
    }

    /** Checks every link now, and keeps checking every five minutes. */
    public void refreshHash() {
        check(true);
        if (!timerStarted) {
            timerStarted = true;
            Bukkit.getScheduler().runTaskTimer(plugin, () -> check(false), 20L * 300, 20L * 300);
        }
    }

    private void check(boolean announce) {
        List<String> all = urls();
        fingerprints.keySet().retainAll(all);
        if (all.isEmpty()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            HttpClient client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build();
            boolean changed = false;
            for (String url : all) {
                try {
                    HttpResponse<byte[]> response = client.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).build(),
                            HttpResponse.BodyHandlers.ofByteArray());
                    if (response.statusCode() != 200) {
                        if (announce) plugin.getLogger().warning("Resource pack link answered " + response.statusCode() + ": " + url);
                        continue;
                    }
                    String print = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(response.body()));
                    String before = fingerprints.put(url, print);
                    if (before == null) {
                        plugin.getLogger().info("Resource pack found (" + response.body().length + " bytes): " + url);
                    } else if (!before.equals(print)) {
                        plugin.getLogger().info("Resource pack changed (" + response.body().length + " bytes), sending it to everyone again: " + url);
                        changed = true;
                    }
                } catch (Exception ex) {
                    if (announce) plugin.getLogger().warning("Could not reach resource pack link " + url + " (" + ex + ")");
                }
            }
            if (changed) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    for (Player online : Bukkit.getOnlinePlayers()) send(online);
                });
            }
        });
    }

    public int send(Player p) {
        int sent = 0;
        for (String url : urls()) {
            try {
                // the id changes when the pack's contents change, so the player's game treats it as a new pack
                String print = fingerprints.getOrDefault(url, "");
                UUID id = UUID.nameUUIDFromBytes((url + "#" + print).getBytes(StandardCharsets.UTF_8));
                p.addResourcePack(id, url, null, null, false);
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
