package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.hud.MenuLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/**
 * New, empty menus of six rows, the way the player's game can show them (2.7.0). With the resource pack that is a dark panel like
 * the skill bar (hud.MenuLook). Everybody else, and everybody with hud.menus: false, gets Minecraft's grey chest filled with glass
 * panes, like before.
 */
public final class Menus {

    private Menus() {}

    /** True if this player's menus have the dark look: then nothing has to be put between the buttons, and light text can be read. */
    public static boolean dark(MythicPowers plugin, Player p) {
        return plugin.getConfig().getBoolean("hud.menus", true) && plugin.sounds().skillBar(p);
    }

    /**
     * @param colour the menu's colour, for its lines
     * @param edge   the glass around the menu where there is no dark look (inside it is black)
     */
    public static Inventory create(MythicPowers plugin, Player p, InventoryHolder holder, Component title, TextColor colour, Material edge) {
        if (dark(plugin, p)) return Bukkit.createInventory(holder, 54, MenuLook.title(title, colour));
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        ItemStack inside = Items.pane(Material.BLACK_STAINED_GLASS_PANE);
        ItemStack around = Items.pane(edge);
        for (int i = 0; i < inv.getSize(); i++) {
            int row = i / 9, col = i % 9;
            inv.setItem(i, row == 0 || row == 5 || col == 0 || col == 8 ? around : inside);
        }
        return inv;
    }
}
