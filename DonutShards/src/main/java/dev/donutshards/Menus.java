package dev.donutshards;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import net.kyori.adventure.text.Component;

import java.util.*;

public final class Menus implements Listener {
    private static final int PER_PAGE = 45;
    private static final int SLOT_PREV = 45, SLOT_DROP = 47, SLOT_INFO = 49, SLOT_SELL = 51, SLOT_NEXT = 53;

    private final DonutShards plugin;

    public Menus(DonutShards plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ holders

    public static final class ShopHolder implements InventoryHolder {
        Inventory inv;

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    public static final class SpawnerHolder implements InventoryHolder {
        final SpawnerData data;
        int page = 0;
        Inventory inv;

        SpawnerHolder(SpawnerData data) {
            this.data = data;
        }

        @Override
        public Inventory getInventory() {
            return inv;
        }
    }

    private record Entry(Material mat, int amount) {}

    // ------------------------------------------------------------------ shop

    public void openShop(Player p) {
        ShopHolder h = new ShopHolder();
        Inventory inv = Bukkit.createInventory(h, 27, Util.c("&8Shard Shop"));
        h.inv = inv;
        renderShop(inv, p);
        p.openInventory(inv);
    }

    private void renderShop(Inventory inv, Player p) {
        ItemStack pane = Util.item(Material.GRAY_STAINED_GLASS_PANE, 1, " ");
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);

        long shards = plugin.data.getShards(p.getUniqueId());
        List<SpawnerType> list = new ArrayList<>(plugin.types.values());
        // the 9 middle slots (row 2)
        for (int i = 0; i < Math.min(9, list.size()); i++) {
            SpawnerType t = list.get(i);
            ItemStack it = plugin.spawnerItem(t, 1);
            ItemMeta m = it.getItemMeta();
            List<Component> lore = new ArrayList<>(m.lore());
            lore.add(Component.empty());
            lore.add(Util.c("&7Price: " + (shards >= t.price() ? "&a" : "&c") + Util.fmt(t.price()) + " shards"));
            lore.add(Util.c("&eClick to buy"));
            m.lore(lore);
            it.setItemMeta(m);
            inv.setItem(9 + i, it);
        }
        inv.setItem(22, Util.item(Material.NETHER_STAR, 1, "&bYour shards", "&f" + Util.fmt(shards)));
    }

    // ------------------------------------------------------------------ spawner gui

    public void openSpawner(Player p, SpawnerData sd) {
        SpawnerType t = plugin.types.get(sd.type);
        if (t == null) {
            p.sendMessage(plugin.prefix("&cUnknown spawner type '" + sd.type + "'."));
            return;
        }
        SpawnerHolder h = new SpawnerHolder(sd);
        Inventory inv = Bukkit.createInventory(h, 54, Util.c("&8" + t.name() + " Spawner"));
        h.inv = inv;
        renderSpawner(h);
        p.openInventory(inv);
    }

    public void refreshViewers(SpawnerData sd) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof SpawnerHolder h && h.data == sd) {
                renderSpawner(h);
            }
        }
    }

    private List<Entry> entries(SpawnerData sd) {
        List<Entry> list = new ArrayList<>();
        for (Map.Entry<Material, Long> e : sd.items.entrySet()) {
            int per = Math.max(1, e.getKey().getMaxStackSize());
            long left = e.getValue();
            while (left > 0) {
                int n = (int) Math.min(per, left);
                list.add(new Entry(e.getKey(), n));
                left -= n;
            }
        }
        return list;
    }

    private double worth(SpawnerData sd, SpawnerType t) {
        double total = 0;
        for (Map.Entry<Material, Long> e : sd.items.entrySet()) {
            SpawnerType.Drop d = t.drops().get(e.getKey());
            if (d != null) total += d.sell() * e.getValue();
        }
        return total;
    }

    private void renderSpawner(SpawnerHolder h) {
        SpawnerData sd = h.data;
        SpawnerType t = plugin.types.get(sd.type);
        Inventory inv = h.inv;
        inv.clear();
        if (t == null) return;

        List<Entry> entries = entries(sd);
        int pages = Math.max(1, (entries.size() + PER_PAGE - 1) / PER_PAGE);
        h.page = Math.max(0, Math.min(h.page, pages - 1));

        int start = h.page * PER_PAGE;
        for (int i = 0; i < PER_PAGE && start + i < entries.size(); i++) {
            Entry en = entries.get(start + i);
            inv.setItem(i, Util.item(en.mat(), en.amount(), "&f" + Util.pretty(en.mat()),
                    "&7Stored in total: &f" + Util.fmt(sd.items.getOrDefault(en.mat(), 0L)),
                    "&eClick to take"));
        }

        ItemStack bar = Util.item(Material.BLACK_STAINED_GLASS_PANE, 1, " ");
        for (int i = 45; i < 54; i++) inv.setItem(i, bar);

        if (h.page > 0) inv.setItem(SLOT_PREV, Util.item(Material.ARROW, 1, "&e\u2191 Previous page", "&7Page " + (h.page + 1) + "/" + pages));
        if (h.page < pages - 1) inv.setItem(SLOT_NEXT, Util.item(Material.ARROW, 1, "&e\u2193 Next page", "&7Page " + (h.page + 1) + "/" + pages));

        inv.setItem(SLOT_DROP, Util.item(Material.HOPPER, 1, "&aDrop all",
                "&7Moves everything into your inventory.",
                "&7Overflow is dropped on the ground."));

        String sellLine = plugin.eco != null && plugin.eco.available()
                ? "&7Worth: &6$" + Util.money(worth(sd, t))
                : "&cNo economy found (Vault)";
        inv.setItem(SLOT_SELL, Util.item(Material.GOLD_INGOT, 1, "&6Sell all", sellLine, "&eClick to sell everything"));

        List<String> info = new ArrayList<>();
        info.add("&7Stack: &f" + Util.fmt(sd.stack) + "x");
        info.add("&7Every &f" + t.interval() + "s &7it makes:");
        for (Map.Entry<Material, SpawnerType.Drop> e : t.drops().entrySet()) {
            info.add(" &8- &f" + Util.fmt((long) e.getValue().amount() * sd.stack) + "x " + Util.pretty(e.getKey()));
        }
        info.add("&7Stored: &f" + Util.fmt(sd.total()) + "&7/&f"
                + Util.fmt(plugin.getConfig().getLong("spawners.max-stored-items", 100000)));
        info.add("&7Page: &f" + (h.page + 1) + "/" + pages);
        ItemStack icon = plugin.spawnerItem(t, 1);
        ItemMeta m = icon.getItemMeta();
        m.displayName(Util.c("&e" + t.name() + " Spawner"));
        List<Component> lore = new ArrayList<>();
        for (String s : info) lore.add(Util.c(s));
        m.lore(lore);
        icon.setItemMeta(m);
        inv.setItem(SLOT_INFO, icon);
    }

    // ------------------------------------------------------------------ events

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        InventoryHolder h = e.getView().getTopInventory().getHolder();
        if (h instanceof ShopHolder || h instanceof SpawnerHolder) e.setCancelled(true);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof ShopHolder) && !(holder instanceof SpawnerHolder)) return;

        e.setCancelled(true);
        if (e.getClickedInventory() != top) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getSlot();

        if (holder instanceof ShopHolder sh) {
            clickShop(p, sh, slot);
        } else if (holder instanceof SpawnerHolder h) {
            clickSpawner(p, h, slot);
        }
    }

    private void clickShop(Player p, ShopHolder sh, int slot) {
        int idx = slot - 9;
        List<SpawnerType> list = new ArrayList<>(plugin.types.values());
        if (idx < 0 || idx >= 9 || idx >= list.size()) return;
        SpawnerType t = list.get(idx);

        long bal = plugin.data.getShards(p.getUniqueId());
        if (bal < t.price()) {
            p.sendMessage(plugin.prefix("&cYou need &f" + Util.fmt(t.price()) + " &cshards (you have &f" + Util.fmt(bal) + "&c)."));
            return;
        }
        plugin.data.setShards(p.getUniqueId(), bal - t.price());
        plugin.give(p, plugin.spawnerItem(t, 1));
        p.sendMessage(plugin.prefix("Bought a &e" + t.name() + " Spawner &7for &b" + Util.fmt(t.price()) + " shards&7."));
        renderShop(sh.inv, p);
    }

    private void clickSpawner(Player p, SpawnerHolder h, int slot) {
        SpawnerData sd = h.data;
        if (slot == SLOT_PREV) {
            if (h.page > 0) h.page--;
            renderSpawner(h);
        } else if (slot == SLOT_NEXT) {
            h.page++;
            renderSpawner(h);
        } else if (slot == SLOT_DROP) {
            dropAll(p, h);
        } else if (slot == SLOT_SELL) {
            sellAll(p, h);
        } else if (slot >= 0 && slot < PER_PAGE) {
            List<Entry> list = entries(sd);
            int idx = h.page * PER_PAGE + slot;
            if (idx >= list.size()) return;
            Entry en = list.get(idx);
            long have = sd.items.getOrDefault(en.mat(), 0L);
            int amt = (int) Math.min(en.amount(), have);
            if (amt <= 0) return;
            Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(en.mat(), amt));
            int notAdded = left.values().stream().mapToInt(ItemStack::getAmount).sum();
            int taken = amt - notAdded;
            if (taken <= 0) {
                p.sendMessage(plugin.prefix("&cYour inventory is full."));
                return;
            }
            setCount(sd, en.mat(), have - taken);
            renderSpawner(h);
        }
    }

    private void setCount(SpawnerData sd, Material m, long count) {
        if (count <= 0) sd.items.remove(m);
        else sd.items.put(m, count);
    }

    private void dropAll(Player p, SpawnerHolder h) {
        SpawnerData sd = h.data;
        int limit = plugin.getConfig().getInt("spawners.drop-all-ground-stacks", 20);
        int ground = 0;
        long moved = 0;

        outer:
        for (Map.Entry<Material, Long> en : new ArrayList<>(sd.items.entrySet())) {
            Material m = en.getKey();
            long count = en.getValue();
            int per = Math.max(1, m.getMaxStackSize());
            while (count > 0) {
                int n = (int) Math.min(per, count);
                Map<Integer, ItemStack> left = p.getInventory().addItem(new ItemStack(m, n));
                if (left.isEmpty()) {
                    count -= n;
                    moved += n;
                    continue;
                }
                int notAdded = left.values().stream().mapToInt(ItemStack::getAmount).sum();
                int added = n - notAdded;
                count -= added;
                moved += added;
                if (ground >= limit) {
                    setCount(sd, m, count);
                    break outer;
                }
                for (ItemStack r : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
                count -= notAdded;
                moved += notAdded;
                ground++;
            }
            setCount(sd, m, count);
        }

        p.sendMessage(plugin.prefix("Took &f" + Util.fmt(moved) + " &7items."
                + (sd.total() > 0 ? " &cSome items are still stored (inventory full)." : "")));
        renderSpawner(h);
    }

    private void sellAll(Player p, SpawnerHolder h) {
        SpawnerData sd = h.data;
        SpawnerType t = plugin.types.get(sd.type);
        if (t == null) return;
        if (plugin.eco == null || !plugin.eco.available()) {
            p.sendMessage(plugin.prefix("&cNo economy found. Install Vault and an economy plugin to sell."));
            return;
        }
        double total = worth(sd, t);
        if (sd.total() <= 0 || total <= 0) {
            p.sendMessage(plugin.prefix("&cNothing to sell."));
            return;
        }
        long count = sd.total();
        plugin.eco.deposit(p, total);
        sd.items.clear();
        p.sendMessage(plugin.prefix("Sold &f" + Util.fmt(count) + " &7items for &6$" + Util.money(total) + "&7."));
        renderSpawner(h);
    }
}
