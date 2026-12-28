package community.coins.plugin.type.registrar;

import community.coins.plugin.CoinsCore;
import community.coins.plugin.type.EventTypeService;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.view.AnvilView;

/**
 * @author Eli
 * @since April 29, 2026
 */
public final class ItemRepairType extends EventType {
    public ItemRepairType(CoinsCore coins, EventTypeService service) {
        super(coins, service, "item_repair", filter -> filter
            .hasInitiatorPlayer()
            .hasTargetType()
            .hasLocationWorld()
            .hasLocationCooldown()
        );
    }

    // https://github.com/justEli/Coins2/wiki/Defining-drop-filters#item_repair

    @EventHandler(ignoreCancelled = true)
    void onInventoryClick(InventoryClickEvent event) {
        if (event.getClickedInventory() == null || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        Inventory inventory = event.getInventory();
        if (!(inventory instanceof AnvilInventory anvilInventory) || !(event.getView() instanceof AnvilView view)) {
            return;
        }

        var location = anvilInventory.getLocation();
        if (location == null) {
            return;
        }

        // compare raw slot to the inventory view to make sure we are in the upper inventory
        int rawSlot = event.getRawSlot();
        if (rawSlot != view.convertSlot(rawSlot)) {
            return;
        }

        // 2 = result slot
        if (rawSlot != 2) {
            return;
        }

        ItemStack[] items = anvilInventory.getContents(); // all three items in the anvil inventory
        ItemStack inputItem = items[0]; // item in the left slot, the input
        ItemStack middleItem = items[1]; // item in the middle slot
        ItemStack resultItem = event.getCurrentItem(); // item in the result slot

        if (inputItem == null || middleItem == null || resultItem == null) {
            return; // no item in one of the slots
        }

        Material resultItemType = resultItem.getType();
        if (inputItem.getType().isAir() || middleItem.getType().isAir() || resultItemType.isAir()) {
            return; // no item in one of the slots
        }

        // damage must be less in the result slot, otherwise it's not a repair
        if (!(inputItem.getItemMeta() instanceof Damageable inputMeta)) {
            return;
        }
        if (!(resultItem.getItemMeta() instanceof Damageable resultMeta)) {
            return;
        }
        if (resultMeta.getDamage() >= inputMeta.getDamage()) {
            return; // damage cannot be equal or more in the result
        }

        // can the player afford to repair the item
        int repairCost = view.getRepairCost();
        if (repairCost >= view.getMaximumRepairCost() || player.getLevel() < repairCost) {
            return;
        }

        int levelBefore = player.getLevel();
        var block = location.getBlock();

        // run the following tick, to check if the anvil is now empty
        coins.getScheduler().runEntityTaskLater(player, 1L, () -> {
            ItemStack updatedInputItem = anvilInventory.getContents()[0];
            if (updatedInputItem != null) {
                return; // input still there, so repair not successful
            }

            if (player.getLevel() != levelBefore - repairCost) {
                return; // levels were not paid
            }

            var filter = createFilter()
                .withInitiatorEntity(player)
                .withTargetType(resultItem.getType())
                .withLocationWorld(block.getWorld())
                .withLocationCooldown(block.getLocation());

            callEvent(filter, block.getRelative(BlockFace.UP));
        });
    }
}
