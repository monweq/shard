package dev.donutshards;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

public final class SpawnerListener implements Listener {
    private final DonutShards plugin;

    public SpawnerListener(DonutShards plugin) {
        this.plugin = plugin;
    }

    private boolean canUse(Player p, SpawnerData sd) {
        return p.getUniqueId().equals(sd.owner) || p.hasPermission("donutshards.admin");
    }

    /** Placing a shard-shop spawner registers it. */
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        SpawnerType t = plugin.typeOf(e.getItemInHand());
        if (t == null) return;
        Block b = e.getBlockPlaced();
        if (b.getType() != Material.SPAWNER) return;

        SpawnerData sd = new SpawnerData(b, e.getPlayer().getUniqueId(), t.id());
        plugin.data.spawners.put(sd.key(), sd);

        if (b.getState() instanceof CreatureSpawner cs) {
            cs.setSpawnedType(t.entity());
            cs.setRequiredPlayerRange(0); // disable vanilla spawning, we generate items instead
            cs.update();
        }
        e.getPlayer().sendMessage(plugin.prefix("Placed a &e" + t.name() + " Spawner&7. Right-click it to open it."));
    }

    /**
     * Right click with the same spawner item on a spawner (= placing more on it) stacks it.
     * Right click with anything else opens the spawner menu. Sneak + block in hand = normal building.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || b.getType() != Material.SPAWNER) return;
        SpawnerData sd = plugin.data.get(b);
        if (sd == null) return;

        Player p = e.getPlayer();
        ItemStack hand = e.getItem();
        SpawnerType held = plugin.typeOf(hand);

        if (held != null) {
            if (!held.id().equals(sd.type)) return; // different type: normal placement next to it
            e.setCancelled(true);
            if (!canUse(p, sd)) {
                p.sendMessage(plugin.prefix("&cThis spawner isn't yours."));
                return;
            }
            int max = plugin.getConfig().getInt("spawners.max-stack", 1000);
            int n = p.isSneaking() ? hand.getAmount() : 1;
            n = Math.min(n, max - sd.stack);
            if (n <= 0) {
                p.sendMessage(plugin.prefix("&cThis spawner stack is full (&f" + max + "&c)."));
                return;
            }
            hand.setAmount(hand.getAmount() - n);
            sd.stack += n;
            p.sendMessage(plugin.prefix("Stack is now &e" + Util.fmt(sd.stack) + "x " + held.name() + " Spawner&7."));
            plugin.menus.refreshViewers(sd);
            return;
        }

        if (p.isSneaking() && hand != null && !hand.getType().isAir()) return; // let them build

        e.setCancelled(true);
        if (!canUse(p, sd)) {
            p.sendMessage(plugin.prefix("&cThis spawner isn't yours."));
            return;
        }
        plugin.menus.openSpawner(p, sd);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (b.getType() != Material.SPAWNER) return;
        SpawnerData sd = plugin.data.get(b);
        if (sd == null) return;

        Player p = e.getPlayer();
        if (!canUse(p, sd)) {
            e.setCancelled(true);
            p.sendMessage(plugin.prefix("&cThis spawner isn't yours."));
            return;
        }
        if (sd.total() > 0) {
            e.setCancelled(true);
            p.sendMessage(plugin.prefix("&cEmpty the spawner first (use &fDrop all&c or &fSell all&c)."));
            return;
        }
        SpawnerType t = plugin.types.get(sd.type);

        e.setDropItems(false);
        e.setExpToDrop(0);

        if (sd.stack > 1) {
            // break one spawner off the stack
            e.setCancelled(true);
            sd.stack--;
            if (t != null) plugin.give(p, plugin.spawnerItem(t, 1));
            p.sendMessage(plugin.prefix("Removed one. Stack is now &e" + Util.fmt(sd.stack) + "x&7."));
            plugin.menus.refreshViewers(sd);
            return;
        }

        plugin.data.remove(sd);
        if (t != null) plugin.give(p, plugin.spawnerItem(t, 1));
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> b.getType() == Material.SPAWNER && plugin.data.get(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> b.getType() == Material.SPAWNER && plugin.data.get(b) != null);
    }
}
