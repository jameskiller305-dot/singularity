package com.singularity;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;

/** Creates and recognises the Singularity sword. */
public final class SingularityItem {
    private final SingularityPlugin plugin;
    private final NamespacedKey key;

    SingularityItem(SingularityPlugin plugin) {
        this.plugin = plugin;
        this.key = new NamespacedKey(plugin, "singularity");
    }

    public ItemStack create() {
        ItemStack item = new ItemStack(Material.NETHERITE_SWORD);
        ItemMeta meta = item.getItemMeta();

        meta.displayName(Component.text("Singularity", TextColor.color(0x9B5DE5), TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));

        List<Component> lore = new ArrayList<>();
        lore.add(line("A blade forged from a collapsed star.", NamedTextColor.GRAY));
        lore.add(Component.empty());
        lore.add(line("Left Click  - Cosmic Slash", NamedTextColor.AQUA));
        lore.add(line("Right Click  - Black Hole", NamedTextColor.AQUA));
        lore.add(line("Sneak + Right Click  - Starfall", NamedTextColor.AQUA));
        lore.add(line("Sneak + Left Click  - Gravity Shift", NamedTextColor.AQUA));
        lore.add(line("Swap Hands (F)  - Universal Collapse", NamedTextColor.LIGHT_PURPLE));
        lore.add(Component.empty());
        lore.add(line("Passive: Cosmic Presence", NamedTextColor.DARK_PURPLE));
        lore.add(line("Passive: Gravitational Force", NamedTextColor.DARK_PURPLE));
        meta.lore(lore);

        meta.setUnbreakable(plugin.cfgBool("item.unbreakable", true));
        meta.setEnchantmentGlintOverride(true);

        String model = plugin.getConfig().getString("item.model", "");
        if (model != null && !model.isBlank()) {
            NamespacedKey modelKey = NamespacedKey.fromString(model.trim());
            if (modelKey != null) {
                meta.setItemModel(modelKey);
            }
        }

        meta.getPersistentDataContainer().set(key, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isSingularity(ItemStack stack) {
        if (stack == null || stack.getType() != Material.NETHERITE_SWORD || !stack.hasItemMeta()) {
            return false;
        }
        return stack.getItemMeta().getPersistentDataContainer().has(key, PersistentDataType.BYTE);
    }

    private static Component line(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }
}
