package com.mythicpowers.gui;

import com.mythicpowers.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

public final class Items {

    private Items() {}

    public static ItemStack item(Material mat, Component name, List<Component> lore, boolean glint) {
        return item(new ItemStack(mat), name, lore, glint);
    }

    /** Same, but starting from an existing item (e.g. a power's orb or an ability's icon, see Heads). */
    public static ItemStack item(ItemStack base, Component name, List<Component> lore, boolean glint) {
        ItemStack it = base.clone();
        ItemMeta meta = it.getItemMeta();
        if (meta != null) {
            meta.displayName(Text.plain(name));
            List<Component> l = new ArrayList<>();
            for (Component c : lore) l.add(Text.plain(c));
            meta.lore(l);
            if (glint) meta.setEnchantmentGlintOverride(true);
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
            it.setItemMeta(meta);
        }
        return it;
    }

    public static ItemStack pane(Material mat) {
        return item(mat, Component.text(" "), List.of(), false);
    }
}
