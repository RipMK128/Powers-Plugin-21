package com.mythicpowers.gui;

import com.mythicpowers.MythicPowers;
import com.mythicpowers.util.Clients;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.InventoryHolder;

public final class GuiListener implements Listener {

    private final MythicPowers plugin;

    public GuiListener(MythicPowers plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        // false = no copy of the block (a chest's getHolder() copies the whole chest on every click)
        InventoryHolder holder = e.getView().getTopInventory().getHolder(false);
        if (holder instanceof PowersGui.Holder h) {
            e.setCancelled(true);
            if (!(e.getWhoClicked() instanceof Player p)) return;
            if (e.getRawSlot() < 0 || e.getRawSlot() >= e.getView().getTopInventory().getSize()) return;
            // the menus it opens are made for the player's own game (1.42.0: key names on Bedrock, icons)
            try (Clients.View v = Clients.view(p)) {
                plugin.gui().click(p, h, e.getRawSlot(), e.getClick().isRightClick());
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder(false) instanceof PowersGui.Holder) e.setCancelled(true);
    }
}
