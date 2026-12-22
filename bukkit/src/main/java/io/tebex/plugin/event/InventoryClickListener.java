package io.tebex.plugin.event;

import io.tebex.plugin.gui.ListingGui;
import io.tebex.plugin.gui.TebexGuiItem;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.lang.reflect.Method;

public class InventoryClickListener implements Listener {
    /** Inventory#getLocation, reflective because the 1.8.8 API we compile against predates it. */
    private static final Method GET_LOCATION = findGetLocation();

    private static Method findGetLocation() {
        try {
            return Inventory.class.getMethod("getLocation");
        } catch (NoSuchMethodException e) {
            return null;
        }
    }

    /**
     * The shop's inventories are virtual and have no location. Anything placed in the world is
     * skipped before getHolder(), which copies the whole block entity (every item in a chest)
     * each time it is called.
     */
    private static boolean isPlacedInWorld(Inventory inventory) {
        if (GET_LOCATION == null) return false;
        try {
            return GET_LOCATION.invoke(inventory) != null;
        } catch (ReflectiveOperationException e) {
            return false;
        }
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        Inventory inventory = event.getInventory();
        if (isPlacedInWorld(inventory)) {
            return;
        }
        InventoryHolder holder = inventory.getHolder();
        if (!(holder instanceof ListingGui)) {
            return;
        }
        ListingGui listingGui = (ListingGui) holder;

        event.setCancelled(true); // Cancel the default click behavior

        int slot = event.getRawSlot();
        TebexGuiItem guiItem = listingGui.getItemInSlot(slot);
        if (guiItem != null && guiItem.getAction() != null) {
            guiItem.getAction().execute(event);  // Invoke the action
        }
    }

    /**
     * A drag is a separate event from a click, so cancelling clicks alone still lets
     * items be dragged into the shop. The shop inventory is transient and never written
     * back anywhere, so anything left in it is destroyed when the view closes.
     */
    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        Inventory inventory = event.getInventory();
        if (isPlacedInWorld(inventory) || !(inventory.getHolder() instanceof ListingGui)) {
            return;
        }

        int topSize = inventory.getSize();
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < topSize) {
                event.setCancelled(true);
                return;
            }
        }
    }
}
