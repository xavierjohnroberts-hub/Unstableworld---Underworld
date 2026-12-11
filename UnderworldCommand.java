package dev.underworld;

import java.util.ArrayList;
import java.util.List;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

public class UnderworldCommand implements TabExecutor {

    private static final List<String> SUBS = List.of("give", "out", "sendpack", "setforge", "setprison", "setshrine", "resetshrine", "removeshrine", "setclaimed", "shrineenchant", "questreset", "queststart", "queststage", "testkeeper", "spawnkeeper", "trim", "places", "limit", "resetlimits", "release", "keeper", "tp", "reload");
    private final UnderworldPlugin plugin;

    public UnderworldCommand(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private void tell(CommandSender s, String text, NamedTextColor color) {
        s.sendMessage(UnderworldPlugin.msg(text, color));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            tell(sender, "/underworld give <totem|fragment|blade|mace|elytra|spear|stacker|armor|helmet|chestplate|leggings|boots> [player] [amount]", NamedTextColor.GRAY);
            tell(sender, "/underworld questreset <player> - restart their Trial of the Forge", NamedTextColor.GRAY);
            tell(sender, "/underworld queststart [player] - start the Trial for a player", NamedTextColor.GRAY);
            tell(sender, "/underworld queststage <player> <1-5> - jump a player to a step of the Trial", NamedTextColor.GRAY);
            tell(sender, "/underworld testkeeper - check why Soul Keepers are not spawning and try to spawn one", NamedTextColor.GRAY);
            tell(sender, "/underworld spawnkeeper [amount] - spawn Soul Keepers where you stand", NamedTextColor.GRAY);
            tell(sender, "/underworld trim - put the Soulkeeper trim on the armour you hold and wear (free)", NamedTextColor.GRAY);
            tell(sender, "/underworld places - where the Forge, prison, shrines, Labyrinth and Chasm are", NamedTextColor.GRAY);
            tell(sender, "/underworld limit - list how many of each item the Forge will make", NamedTextColor.GRAY);
            tell(sender, "/underworld limit <item> <amount> - set it (0 = unlimited)", NamedTextColor.GRAY);
            tell(sender, "/underworld resetlimits - let limited items be forged again", NamedTextColor.GRAY);
            tell(sender, "/underworld setforge - the block you are looking at becomes the Forge", NamedTextColor.GRAY);
            tell(sender, "/underworld setprison - where captured players are held", NamedTextColor.GRAY);
            tell(sender, "/underworld setshrine <helmet|chestplate|leggings|boots|mace|elytra|spear|stacker> - the block you are looking at becomes that shrine", NamedTextColor.GRAY);
            tell(sender, "/underworld resetshrine <piece> - refill a shrine", NamedTextColor.GRAY);
            tell(sender, "/underworld shrineenchant - list or change the enchantments on shrine armour and the mace", NamedTextColor.GRAY);
            tell(sender, "/underworld setclaimed <piece> <player|none> - mark a shrine as claimed by someone, or unclaimed", NamedTextColor.GRAY);
            tell(sender, "/underworld removeshrine <piece> - turn a shrine back into an ordinary block", NamedTextColor.GRAY);
            tell(sender, "/underworld release <player>", NamedTextColor.GRAY);
            tell(sender, "/underworld keeper <player> - toggle the Soul Keeper role", NamedTextColor.GRAY);
            tell(sender, "/underworld tp [player] - send to the Underworld", NamedTextColor.GRAY);
            tell(sender, "/underworld out <player> - send a player home from the Underworld", NamedTextColor.GRAY);
            tell(sender, "/underworld sendpack [player] - send the resource pack again", NamedTextColor.GRAY);
            tell(sender, "/underworld reload", NamedTextColor.GRAY);
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "give" -> {
                if (args.length < 2) { tell(sender, "Usage: /underworld give <totem|fragment> [player] [amount]", NamedTextColor.RED); return true; }
                Player target = args.length >= 3 ? Bukkit.getPlayerExact(args[2]) : (sender instanceof Player sp ? sp : null);
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                if (args[1].equalsIgnoreCase("totem")) {
                    target.getInventory().addItem(plugin.items().soulTotem(target));
                    tell(sender, "Gave " + target.getName() + " a Soul Totem bound to them.", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("fragment")) {
                    int amount = 1;
                    if (args.length >= 4) {
                        try { amount = Math.max(1, Math.min(64, Integer.parseInt(args[3]))); }
                        catch (NumberFormatException ex) { tell(sender, "Amount must be a number.", NamedTextColor.RED); return true; }
                    }
                    target.getInventory().addItem(plugin.items().fragment(amount));
                    tell(sender, "Gave " + target.getName() + " " + amount + " Soul Fragment(s).", NamedTextColor.AQUA);
                } else if (ShrineListener.isArmor(args[1].toLowerCase())) {
                    String piece = args[1].toLowerCase();
                    for (org.bukkit.inventory.ItemStack left : target.getInventory().addItem(plugin.shrines().armor(piece)).values()) target.getWorld().dropItemNaturally(target.getLocation(), left);
                    tell(sender, "Gave " + target.getName() + " the Soulkeeper's " + piece + ".", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("armor") || args[1].equalsIgnoreCase("armour")) {
                    for (String piece : List.of("helmet", "chestplate", "leggings", "boots")) {
                        for (org.bukkit.inventory.ItemStack left : target.getInventory().addItem(plugin.shrines().armor(piece)).values()) target.getWorld().dropItemNaturally(target.getLocation(), left);
                    }
                    tell(sender, "Gave " + target.getName() + " the full set of Soulkeeper's armour.", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("spear")) {
                    target.getInventory().addItem(plugin.items().spear());
                    tell(sender, "Gave " + target.getName() + " the Soulkeeper's Spear.", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("stacker")) {
                    target.getInventory().addItem(plugin.items().stacker());
                    tell(sender, "Gave " + target.getName() + " the Soul Stacker.", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("elytra")) {
                    target.getInventory().addItem(plugin.items().elytra());
                    tell(sender, "Gave " + target.getName() + " the Soulkeeper's Elytra.", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("mace")) {
                    target.getInventory().addItem(plugin.items().mace());
                    tell(sender, "Gave " + target.getName() + " the Soul Bound Mace.", NamedTextColor.AQUA);
                } else if (args[1].equalsIgnoreCase("blade")) {
                    target.getInventory().addItem(plugin.quest().blade());
                    tell(sender, "Gave " + target.getName() + " Soulbrand.", NamedTextColor.AQUA);
                } else {
                    tell(sender, "Give what? totem, fragment, blade, mace, elytra, spear, stacker, armor, helmet, chestplate, leggings or boots.", NamedTextColor.RED);
                }
            }
            case "setforge" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only.", NamedTextColor.RED); return true; }
                Block block = p.getTargetBlockExact(6);
                if (block == null) { tell(sender, "Look at a block within 6 blocks.", NamedTextColor.RED); return true; }
                plugin.saveLoc("locations.forge", block.getLocation());
                tell(sender, "The Forge is now the " + block.getType() + " at " + block.getX() + ", " + block.getY() + ", " + block.getZ() + ".", NamedTextColor.AQUA);
            }
            case "setprison" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only.", NamedTextColor.RED); return true; }
                plugin.saveLoc("locations.prison", p.getLocation());
                tell(sender, "Prison set where you stand. Captured players will be held here.", NamedTextColor.AQUA);
            }
            case "setshrine" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only.", NamedTextColor.RED); return true; }
                if (args.length < 2 || !ShrineListener.PIECES.contains(args[1].toLowerCase())) { tell(sender, "Usage: /underworld setshrine <helmet|chestplate|leggings|boots|mace|elytra|spear|stacker>", NamedTextColor.RED); return true; }
                Block block = p.getTargetBlockExact(6);
                if (block == null) { tell(sender, "Look at a block within 6 blocks.", NamedTextColor.RED); return true; }
                String piece = args[1].toLowerCase();
                plugin.saveLoc("locations.shrines." + piece, block.getLocation());
                plugin.shrines().reset(piece);
                tell(sender, "Right-click that block to claim it. Its prize should appear floating above it within two seconds.", NamedTextColor.GRAY);
                tell(sender, "The " + piece + " shrine is now the " + block.getType() + " at " + block.getX() + ", " + block.getY() + ", " + block.getZ() + ".", NamedTextColor.AQUA);
            }
            case "shrineenchant" -> {
                if (args.length < 4) {
                    for (String kind : List.of("armor", "helmet", "chestplate", "leggings", "boots", "mace", "elytra", "spear")) {
                        StringBuilder line = new StringBuilder(kind + ": ");
                        org.bukkit.configuration.ConfigurationSection sec = plugin.getConfig().getConfigurationSection("shrines." + kind + "-enchants");
                        if (sec == null || sec.getKeys(false).isEmpty()) line.append("no enchantments");
                        else for (String key : sec.getKeys(false)) line.append(key).append(" ").append(sec.getInt(key)).append(", ");
                        if (!ShrineListener.isArmor(kind)) line.append(plugin.getConfig().getBoolean("shrines." + kind + "-unbreakable", true) ? " unbreakable" : " breakable");
                        else line.append(" (extra, on top of armor)");
                        tell(sender, line.toString(), NamedTextColor.AQUA);
                    }
                    tell(sender, "Change: /underworld shrineenchant <armor|mace|elytra|spear> <enchantment> <level>   (level 0 removes it)", NamedTextColor.GRAY);
                    tell(sender, "Also:   /underworld shrineenchant <armor|mace|elytra|spear> unbreakable <1|0>", NamedTextColor.GRAY);
                    return true;
                }
                String kind = args[1].toLowerCase();
                if (kind.equals("armour")) kind = "armor";
                if (!List.of("armor", "helmet", "chestplate", "leggings", "boots", "mace", "elytra", "spear").contains(kind)) { tell(sender, "First word must be armor, helmet, chestplate, leggings, boots, mace, elytra or spear.", NamedTextColor.RED); return true; }
                String ench = args[2].toLowerCase();
                int level;
                try { level = Math.max(0, Math.min(255, Integer.parseInt(args[3]))); }
                catch (NumberFormatException ex) { tell(sender, "Level must be a number (0 removes the enchantment).", NamedTextColor.RED); return true; }
                if (ench.equals("unbreakable") && ShrineListener.isArmor(kind)) kind = "armor"; // one setting for the whole set
                if (ench.equals("unbreakable")) {
                    plugin.getConfig().set("shrines." + kind + "-unbreakable", level > 0);
                    plugin.saveConfig();
                    tell(sender, "Shrine " + kind + " is now " + (level > 0 ? "unbreakable." : "breakable."), NamedTextColor.AQUA);
                    return true;
                }
                if (UnderworldPlugin.enchantment(ench) == null) { tell(sender, "Unknown enchantment '" + ench + "'. Use vanilla names such as protection, thorns, unbreaking, mending.", NamedTextColor.RED); return true; }
                plugin.getConfig().set("shrines." + kind + "-enchants." + ench, level > 0 ? level : null);
                plugin.saveConfig();
                tell(sender, level > 0 ? "Shrine " + kind + " will now have " + ench + " " + level + "." : "Removed " + ench + " from shrine " + kind + ".", NamedTextColor.AQUA);
                tell(sender, "This applies to pieces claimed from now on, not ones already taken.", NamedTextColor.GRAY);
            }
            case "setclaimed" -> {
                if (args.length < 3 || !ShrineListener.PIECES.contains(args[1].toLowerCase())) { tell(sender, "Usage: /underworld setclaimed <helmet|chestplate|leggings|boots|mace|elytra|spear|stacker> <player|none>", NamedTextColor.RED); return true; }
                String piece = args[1].toLowerCase();
                if (args[2].equalsIgnoreCase("none")) {
                    plugin.shrines().reset(piece);
                    tell(sender, "The " + piece + " shrine is now unclaimed.", NamedTextColor.AQUA);
                } else {
                    plugin.shrines().setClaimedBy(piece, args[2]);
                    tell(sender, "The " + piece + " shrine is now marked as claimed by " + args[2] + ". Nothing was given.", NamedTextColor.AQUA);
                }
            }
            case "removeshrine" -> {
                if (args.length < 2 || !ShrineListener.PIECES.contains(args[1].toLowerCase())) { tell(sender, "Usage: /underworld removeshrine <helmet|chestplate|leggings|boots|mace|elytra|spear|stacker>", NamedTextColor.RED); return true; }
                String piece = args[1].toLowerCase();
                if (plugin.loadLoc("locations.shrines." + piece) == null && !plugin.getConfig().contains("locations.shrines." + piece)) {
                    tell(sender, "There is no " + piece + " shrine set.", NamedTextColor.RED);
                    return true;
                }
                plugin.getConfig().set("locations.shrines." + piece, null);
                plugin.saveConfig();
                plugin.shrines().reset(piece);
                tell(sender, "The " + piece + " shrine is gone. That block is ordinary again and nobody received the armour.", NamedTextColor.AQUA);
            }
            case "resetshrine" -> {
                if (args.length < 2 || !ShrineListener.PIECES.contains(args[1].toLowerCase())) { tell(sender, "Usage: /underworld resetshrine <helmet|chestplate|leggings|boots|mace|elytra|spear|stacker>", NamedTextColor.RED); return true; }
                plugin.shrines().reset(args[1].toLowerCase());
                tell(sender, "The " + args[1].toLowerCase() + " shrine holds its relic again.", NamedTextColor.AQUA);
            }
            case "queststart" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player sp ? sp : null);
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                String step = plugin.quest().forceStage(target, 1);
                tell(sender, "Started the Trial of the Forge for " + target.getName() + ". First task: " + step + ".", NamedTextColor.AQUA);
            }
            case "queststage" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null || args.length < 3) { tell(sender, "Usage: /underworld queststage <player> <1-5>", NamedTextColor.RED); return true; }
                int stage;
                try { stage = Integer.parseInt(args[2]); }
                catch (NumberFormatException ex) { tell(sender, "Step must be a number from 1 to 5.", NamedTextColor.RED); return true; }
                String step = plugin.quest().forceStage(target, stage);
                tell(sender, target.getName() + " is now on step " + Math.max(1, Math.min(5, stage)) + " of the Trial: " + step + ".", NamedTextColor.AQUA);
            }
            case "questreset" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                plugin.quest().reset(target);
                tell(sender, "Reset the Trial of the Forge for " + target.getName() + ".", NamedTextColor.AQUA);
            }
            case "testkeeper" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only.", NamedTextColor.RED); return true; }
                boolean inWorld = plugin.inUnderworld(p);
                boolean modeOk = p.getGameMode() == org.bukkit.GameMode.SURVIVAL || p.getGameMode() == org.bukkit.GameMode.ADVENTURE;
                boolean peaceful = p.getWorld().getDifficulty() == org.bukkit.Difficulty.PEACEFUL;
                boolean enabled = plugin.getConfig().getBoolean("keepers.enabled", true);
                tell(sender, "Soul Keeper check:", NamedTextColor.AQUA);
                tell(sender, " In the Underworld: " + (inWorld ? "yes" : "NO - you are in '" + p.getWorld().getName() + "'. Use /underworld tp"), inWorld ? NamedTextColor.GRAY : NamedTextColor.RED);
                tell(sender, " Game mode: " + p.getGameMode() + (modeOk ? "" : " - keepers spawn near you but only ATTACK survival or adventure players"), modeOk ? NamedTextColor.GRAY : NamedTextColor.YELLOW);
                tell(sender, " Difficulty: " + p.getWorld().getDifficulty() + (peaceful ? " - hostile mobs cannot exist on Peaceful. Use /difficulty easy" : ""), peaceful ? NamedTextColor.RED : NamedTextColor.GRAY);
                tell(sender, " Keepers enabled in config: " + (enabled ? "yes" : "NO"), enabled ? NamedTextColor.GRAY : NamedTextColor.RED);
                tell(sender, " You have the Soul Keeper role: " + (plugin.isKeeperRole(p) ? "YES - guards ignore you. /underworld keeper " + p.getName() + " turns it off" : "no"), plugin.isKeeperRole(p) ? NamedTextColor.RED : NamedTextColor.GRAY);
                tell(sender, " You are a prisoner: " + (plugin.isPrisoner(p) ? "YES - guards ignore prisoners" : "no"), plugin.isPrisoner(p) ? NamedTextColor.RED : NamedTextColor.GRAY);
                org.bukkit.entity.WitherSkeleton keeper = plugin.keepers().spawnKeeper(p.getLocation(), null);
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (keeper != null && keeper.isValid()) tell(sender, " Test spawn: worked - a Soul Keeper is standing where you ran the command.", NamedTextColor.GREEN);
                    else tell(sender, " Test spawn: FAILED - the keeper was removed straight away. Peaceful difficulty or another plugin (WorldGuard, a mob blocker) is stopping it.", NamedTextColor.RED);
                }, 10L);
            }
            case "spawnkeeper" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only.", NamedTextColor.RED); return true; }
                int amount = 1;
                if (args.length >= 2) {
                    try { amount = Math.max(1, Math.min(20, Integer.parseInt(args[1]))); }
                    catch (NumberFormatException ex) { tell(sender, "Amount must be a number.", NamedTextColor.RED); return true; }
                }
                for (int i = 0; i < amount; i++) plugin.keepers().spawnKeeper(p.getLocation(), null);
                tell(sender, "Spawned " + amount + " Soul Keeper(s). If they vanish at once, run /underworld testkeeper.", NamedTextColor.AQUA);
            }
            case "trim" -> {
                if (!(sender instanceof Player p)) { tell(sender, "Players only.", NamedTextColor.RED); return true; }
                int done = 0;
                org.bukkit.inventory.ItemStack[] worn = p.getInventory().getArmorContents();
                for (int i = 0; i < worn.length; i++) {
                    if (worn[i] == null || worn[i].getType().isAir()) continue;
                    String slot = ShrineListener.pieceOf(worn[i].getType());
                    if (slot != null && worn[i].getItemMeta() instanceof org.bukkit.inventory.meta.ArmorMeta meta && plugin.shrines().applyTrim(meta, slot)) {
                        worn[i].setItemMeta(meta);
                        done++;
                    }
                }
                p.getInventory().setArmorContents(worn);
                org.bukkit.inventory.ItemStack hand = p.getInventory().getItemInMainHand();
                String handSlot = hand.getType().isAir() ? null : ShrineListener.pieceOf(hand.getType());
                if (handSlot != null && hand.getItemMeta() instanceof org.bukkit.inventory.meta.ArmorMeta meta && plugin.shrines().applyTrim(meta, handSlot)) {
                    hand.setItemMeta(meta);
                    p.getInventory().setItemInMainHand(hand);
                    done++;
                }
                p.updateInventory();
                tell(sender, done > 0 ? "Trimmed " + done + " armour piece(s)." : "No armour found. Wear it or hold it, then run the command again.", done > 0 ? NamedTextColor.AQUA : NamedTextColor.RED);
            }
            case "places" -> {
                org.bukkit.Location forgeLoc = plugin.loadLoc("locations.forge");
                org.bukkit.Location prisonLoc = plugin.loadLoc("locations.prison");
                tell(sender, "Forge: " + (forgeLoc == null ? "NOT SET - /underworld setforge" : forgeLoc.getBlock().getType() + " at " + forgeLoc.getBlockX() + ", " + forgeLoc.getBlockY() + ", " + forgeLoc.getBlockZ() + " in " + forgeLoc.getWorld().getName()), forgeLoc == null ? NamedTextColor.RED : NamedTextColor.AQUA);
                tell(sender, "Prison: " + (prisonLoc == null ? "NOT SET - /underworld setprison" : prisonLoc.getBlockX() + ", " + prisonLoc.getBlockY() + ", " + prisonLoc.getBlockZ() + " in " + prisonLoc.getWorld().getName()), prisonLoc == null ? NamedTextColor.RED : NamedTextColor.AQUA);
                for (String line : plugin.shrines().describe()) tell(sender, line, line.contains("NOT SET") ? NamedTextColor.RED : NamedTextColor.AQUA);
                int mazeEnd = UnderworldGenerator.MAZE_MIN_X + UnderworldGenerator.MAZE_SIZE;
                tell(sender, "Labyrinth: x " + UnderworldGenerator.MAZE_MIN_X + " to " + mazeEnd + ", z " + UnderworldGenerator.MAZE_MIN_Z + " to " + (UnderworldGenerator.MAZE_MIN_Z + UnderworldGenerator.MAZE_SIZE) + " (enter from the south or east side).", NamedTextColor.AQUA);
                tell(sender, "Great Chasm: runs east-west near z " + UnderworldGenerator.CHASM_Z + ", from x " + UnderworldGenerator.CHASM_MIN_X + " to " + UnderworldGenerator.CHASM_MAX_X + ".", NamedTextColor.AQUA);
                tell(sender, "Try: /tp @s 1320 60 1056  (Labyrinth)   /tp @s 0 80 -640  (Chasm)", NamedTextColor.GRAY);
            }
            case "limit" -> {
                List<String> ids = plugin.limitIds();
                if (args.length < 3) {
                    tell(sender, "Forge limits (forged so far / limit):", NamedTextColor.AQUA);
                    for (String id : ids) {
                        int limit = plugin.limitOf(id);
                        tell(sender, " " + id + ": " + plugin.forgedCount(id) + " / " + (limit == 0 ? "unlimited" : String.valueOf(limit)), NamedTextColor.GRAY);
                    }
                    tell(sender, "Change one with /underworld limit <item> <amount>  (0 = unlimited)", NamedTextColor.GRAY);
                    return true;
                }
                String id = args[1].toLowerCase();
                if (!ids.contains(id)) { tell(sender, "Unknown item. Choose from: " + String.join(", ", ids), NamedTextColor.RED); return true; }
                int amount;
                try { amount = Math.max(0, Integer.parseInt(args[2])); }
                catch (NumberFormatException ex) { tell(sender, "Amount must be a number (0 = unlimited).", NamedTextColor.RED); return true; }
                plugin.setLimit(id, amount);
                tell(sender, "The Forge will now make " + (amount == 0 ? "unlimited" : "at most " + amount) + " of " + id + " (" + plugin.forgedCount(id) + " forged so far).", NamedTextColor.AQUA);
            }
            case "resetlimits" -> {
                plugin.resetForgedCounts();
                tell(sender, "Forge limits reset. Limited items can be forged again.", NamedTextColor.AQUA);
            }
            case "release" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                if (!plugin.isPrisoner(target)) { tell(sender, target.getName() + " is not a prisoner.", NamedTextColor.RED); return true; }
                plugin.keepers().release(target, true);
                tell(sender, "Released " + target.getName() + ".", NamedTextColor.AQUA);
            }
            case "keeper" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                boolean now = !plugin.isKeeperRole(target);
                plugin.setKeeperRole(target, now);
                tell(sender, target.getName() + (now ? " is now a Soul Keeper." : " is no longer a Soul Keeper."), NamedTextColor.AQUA);
            }
            case "tp" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player sp ? sp : null);
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                plugin.authorize(target);
                target.teleportAsync(plugin.safeUnderworldSpot());
                tell(sender, "Sent " + target.getName() + " to the Underworld.", NamedTextColor.AQUA);
            }
            case "out" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player sp ? sp : null);
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                org.bukkit.Location home = target.getRespawnLocation();
                if (home == null) home = Bukkit.getWorlds().get(0).getSpawnLocation();
                plugin.authorize(target);
                target.teleportAsync(home);
                tell(sender, "Sent " + target.getName() + " home.", NamedTextColor.AQUA);
            }
            case "sendpack" -> {
                Player target = args.length >= 2 ? Bukkit.getPlayerExact(args[1]) : (sender instanceof Player sp ? sp : null);
                if (target == null) { tell(sender, "Player not found.", NamedTextColor.RED); return true; }
                int sent = plugin.pack().send(target);
                tell(sender, sent > 0 ? "Sent " + sent + " resource pack(s) to " + target.getName() + "." : "No reachable resource pack links are set in config.yml.", sent > 0 ? NamedTextColor.AQUA : NamedTextColor.RED);
            }
            case "reload" -> {
                plugin.reloadConfig();
                plugin.pack().refreshHash();
                long seconds = plugin.keepers().restartSpawner();
                tell(sender, "Config reloaded. Soul Keepers now spawn every " + seconds + " seconds.", NamedTextColor.AQUA);
            }
            default -> tell(sender, "Unknown subcommand. Try /underworld", NamedTextColor.RED);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (args.length == 1) {
            for (String s : SUBS) if (s.startsWith(args[0].toLowerCase())) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (String s : List.of("totem", "fragment", "blade", "mace", "elytra", "spear", "stacker", "armor", "helmet", "chestplate", "leggings", "boots")) if (s.startsWith(args[1].toLowerCase())) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("shrineenchant")) {
            for (String s : List.of("armor", "helmet", "chestplate", "leggings", "boots", "mace", "elytra", "spear")) if (s.startsWith(args[1].toLowerCase())) out.add(s);
        } else if (args.length == 3 && args[0].equalsIgnoreCase("shrineenchant")) {
            for (String s : List.of("unbreakable", "protection", "fire_protection", "projectile_protection", "blast_protection", "thorns", "unbreaking", "mending",
                    "feather_falling", "respiration", "aqua_affinity", "depth_strider", "soul_speed", "swift_sneak", "density", "breach", "wind_burst",
                    "fire_aspect", "sharpness", "knockback", "looting", "lunge")) if (s.startsWith(args[2].toLowerCase())) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("limit")) {
            for (String s : plugin.limitIds()) if (s.startsWith(args[1].toLowerCase())) out.add(s);
        } else if (args.length == 2 && (args[0].equalsIgnoreCase("setshrine") || args[0].equalsIgnoreCase("resetshrine") || args[0].equalsIgnoreCase("removeshrine") || args[0].equalsIgnoreCase("setclaimed"))) {
            for (String s : ShrineListener.PIECES) if (s.startsWith(args[1].toLowerCase())) out.add(s);
        } else if ((args.length == 2 && List.of("release", "keeper", "tp", "out", "sendpack", "questreset", "queststart", "queststage").contains(args[0].toLowerCase()))
                || (args.length == 3 && args[0].equalsIgnoreCase("give"))) {
            String prefix = args[args.length - 1].toLowerCase();
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(prefix)) out.add(p.getName());
        }
        return out;
    }
}
