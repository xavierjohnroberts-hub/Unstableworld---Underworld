package dev.underworld;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

public class Items {

    private final UnderworldPlugin plugin;

    public Items(UnderworldPlugin plugin) {
        this.plugin = plugin;
    }

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    public ItemStack soulTotem(Player owner) {
        ItemStack item = new ItemStack(Material.TOTEM_OF_UNDYING);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plain("Soul Totem", NamedTextColor.AQUA));
        meta.lore(List.of(
                plain("Bound to " + owner.getName(), NamedTextColor.DARK_AQUA),
                plain("Off-hand: break and place blocks in the Underworld", NamedTextColor.GRAY),
                plain("Main hand: sneak + right-click to escape", NamedTextColor.GRAY),
                plain("It will not save you from death.", NamedTextColor.DARK_GRAY)));
        meta.setEnchantmentGlintOverride(true);
        plugin.texture(meta, "soul_totem");
        meta.getPersistentDataContainer().set(plugin.keyTotemOwner, PersistentDataType.STRING, owner.getUniqueId().toString());
        item.setItemMeta(meta);
        return item;
    }

    public boolean isSoulTotem(ItemStack item) {
        return item != null && item.getType() == Material.TOTEM_OF_UNDYING && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(plugin.keyTotemOwner, PersistentDataType.STRING);
    }

    public boolean isOwnTotem(ItemStack item, Player p) {
        if (!isSoulTotem(item)) return false;
        String owner = item.getItemMeta().getPersistentDataContainer().get(plugin.keyTotemOwner, PersistentDataType.STRING);
        return p.getUniqueId().toString().equals(owner);
    }

    public ItemStack fragment(int amount) {
        ItemStack item = new ItemStack(Material.ECHO_SHARD, amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(plain("Soul Fragment", NamedTextColor.LIGHT_PURPLE));
        meta.lore(List.of(plain("Torn from a Soul Keeper. The Forge hungers for these.", NamedTextColor.GRAY)));
        meta.setEnchantmentGlintOverride(true);
        plugin.texture(meta, "soul_fragment");
        meta.getPersistentDataContainer().set(plugin.keyFragment, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isFragment(ItemStack item) {
        return item != null && item.getType() == Material.ECHO_SHARD && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(plugin.keyFragment, PersistentDataType.BYTE);
    }

    public ItemStack mace() {
        ItemStack item = new ItemStack(Material.MACE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Soul Bound Mace", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(
                plain("Bound to the soul of whoever carries it.", NamedTextColor.DARK_AQUA),
                plain("It stays with you through death.", NamedTextColor.GRAY)));
        plugin.applyShrineEnchants(meta, "mace");
        plugin.texture(meta, "soul_mace");
        meta.getPersistentDataContainer().set(plugin.keyMace, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack elytra() {
        ItemStack item = new ItemStack(Material.ELYTRA);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Soulkeeper's Elytra", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(plain("Wings that never wear out.", NamedTextColor.DARK_AQUA)));
        plugin.applyShrineEnchants(meta, "elytra");
        plugin.texture(meta, "soul_elytra");
        if (plugin.customTextures()) {
            try {
                org.bukkit.inventory.meta.components.EquippableComponent worn = meta.getEquippable();
                worn.setSlot(org.bukkit.inventory.EquipmentSlot.CHEST);
                worn.setModel(new org.bukkit.NamespacedKey("underworld", "soul_elytra"));
                worn.setDamageOnHurt(false);
                meta.setEquippable(worn);
            } catch (Throwable ex) {
                plugin.getLogger().warning("Could not set the worn elytra texture: " + ex);
            }
        }
        meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    /** A netherite spear with beyond-vanilla enchantments. Falls back to a trident if this server has no spears. */
    public ItemStack spear() {
        Material material = Material.matchMaterial("NETHERITE_SPEAR");
        if (material == null) material = Material.TRIDENT;
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Soulkeeper's Spear", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(plain("It remembers every soul it has passed through.", NamedTextColor.DARK_AQUA)));
        plugin.applyShrineEnchants(meta, "spear");
        item.setItemMeta(meta);
        return item;
    }

    /** Hold it on your cursor and click a stackable item in your inventory: that stack can then hold 99. */
    public ItemStack stacker() {
        ItemStack item = new ItemStack(Material.HEART_OF_THE_SEA);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("Soul Stacker", NamedTextColor.AQUA)
                .decoration(TextDecoration.ITALIC, false).decoration(TextDecoration.BOLD, true));
        meta.lore(List.of(
                plain("Pick this up in your inventory, then click", NamedTextColor.GRAY),
                plain("a stackable item to let it stack to " + STACKER_SIZE + ".", NamedTextColor.GRAY),
                plain("Does nothing to items that cannot stack.", NamedTextColor.DARK_GRAY)));
        meta.setEnchantmentGlintOverride(true);
        meta.setMaxStackSize(1);
        plugin.texture(meta, "soul_stacker");
        meta.getPersistentDataContainer().set(plugin.keyStacker, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    /** Minecraft does not allow any stack above 99. */
    public static final int STACKER_SIZE = 99;

    public boolean isStacker(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(plugin.keyStacker, PersistentDataType.BYTE);
    }

    public boolean isMace(ItemStack item) {
        return item != null && item.getType() == Material.MACE && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(plugin.keyMace, PersistentDataType.BYTE);
    }

    public int countFragments(Player p) {
        int total = 0;
        for (ItemStack item : p.getInventory().getContents()) {
            if (isFragment(item)) total += item.getAmount();
        }
        return total;
    }

    /** Removes fragments; call only after checking countFragments. */
    public void takeFragments(Player p, int amount) {
        ItemStack[] contents = p.getInventory().getContents();
        for (int i = 0; i < contents.length && amount > 0; i++) {
            ItemStack item = contents[i];
            if (!isFragment(item)) continue;
            int take = Math.min(amount, item.getAmount());
            amount -= take;
            if (take >= item.getAmount()) p.getInventory().setItem(i, null);
            else item.setAmount(item.getAmount() - take);
        }
    }
}
