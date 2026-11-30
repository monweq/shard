package dev.donutshards;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.registry.FlagConflictException;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public final class DonutShards extends JavaPlugin {

    /** /rg flag <region> shards allow */
    public static StateFlag SHARDS_FLAG;

    public final Map<String, SpawnerType> types = new LinkedHashMap<>();
    public NamespacedKey typeKey;
    public DataStore data;
    public Eco eco; // null when Vault is missing
    public Menus menus;

    private final Map<UUID, Integer> secondsInside = new HashMap<>();

    @Override
    public void onLoad() {
        FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
        try {
            StateFlag flag = new StateFlag("shards", false);
            registry.register(flag);
            SHARDS_FLAG = flag;
        } catch (FlagConflictException ex) {
            Flag<?> existing = registry.get("shards");
            if (existing instanceof StateFlag sf) SHARDS_FLAG = sf;
        }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        typeKey = new NamespacedKey(this, "spawner_type");
        loadTypes();

        data = new DataStore(this);
        data.load();

        if (getServer().getPluginManager().getPlugin("Vault") != null) {
            eco = new Eco();
        } else {
            getLogger().warning("Vault not found - 'Sell all' will not work until Vault + an economy plugin is installed.");
        }

        menus = new Menus(this);
        getServer().getPluginManager().registerEvents(menus, this);
        getServer().getPluginManager().registerEvents(new SpawnerListener(this), this);

        Commands cmds = new Commands(this);
        Objects.requireNonNull(getCommand("shard")).setExecutor(cmds);
        Objects.requireNonNull(getCommand("shard")).setTabCompleter(cmds);
        Objects.requireNonNull(getCommand("shardshop")).setExecutor(cmds);

        Bukkit.getScheduler().runTaskTimer(this, this::shardTick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::spawnerTick, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, () -> data.save(), 6000L, 6000L);
    }

    @Override
    public void onDisable() {
        if (data != null) data.save();
    }

    public void reload() {
        reloadConfig();
        loadTypes();
    }

    // ------------------------------------------------------------------ config

    private void loadTypes() {
        types.clear();
        ConfigurationSection root = getConfig().getConfigurationSection("spawners.types");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            if (s == null) continue;
            EntityType et;
            try {
                et = EntityType.valueOf(s.getString("entity", "PIG").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ex) {
                getLogger().warning("Unknown entity for spawner '" + id + "'");
                continue;
            }
            Map<Material, SpawnerType.Drop> drops = new LinkedHashMap<>();
            ConfigurationSection ds = s.getConfigurationSection("drops");
            if (ds != null) {
                for (String key : ds.getKeys(false)) {
                    Material m = Material.matchMaterial(key);
                    if (m == null) {
                        getLogger().warning("Unknown material '" + key + "' in spawner '" + id + "'");
                        continue;
                    }
                    drops.put(m, new SpawnerType.Drop(ds.getInt(key + ".amount", 1), ds.getDouble(key + ".sell", 0)));
                }
            }
            types.put(id, new SpawnerType(id, s.getString("name", id), et,
                    s.getInt("price", 250), Math.max(1, s.getInt("interval", 50)), drops));
        }
    }

    // ------------------------------------------------------------------ items

    public ItemStack spawnerItem(SpawnerType t, int amount) {
        ItemStack it = new ItemStack(Material.SPAWNER, amount);
        BlockStateMeta meta = (BlockStateMeta) it.getItemMeta();
        CreatureSpawner cs = (CreatureSpawner) meta.getBlockState();
        cs.setSpawnedType(t.entity());
        meta.setBlockState(cs);
        meta.displayName(Util.c("&e" + t.name() + " Spawner"));
        meta.lore(spawnerLore(t));
        meta.getPersistentDataContainer().set(typeKey, PersistentDataType.STRING, t.id());
        it.setItemMeta(meta);
        return it;
    }

    public List<Component> spawnerLore(SpawnerType t) {
        List<Component> lore = new ArrayList<>();
        lore.add(Util.c("&7Generates every &f" + t.interval() + "s &7per spawner:"));
        for (Map.Entry<Material, SpawnerType.Drop> e : t.drops().entrySet()) {
            lore.add(Util.c(" &8- &f" + e.getValue().amount() + "x " + Util.pretty(e.getKey())));
        }
        lore.add(Util.c("&8Place more on it to stack them."));
        return lore;
    }

    /** Returns the spawner type of a spawner item made by this plugin, or null. */
    public SpawnerType typeOf(ItemStack it) {
        if (it == null || it.getType() != Material.SPAWNER || !it.hasItemMeta()) return null;
        ItemMeta meta = it.getItemMeta();
        String id = meta.getPersistentDataContainer().get(typeKey, PersistentDataType.STRING);
        return id == null ? null : types.get(id);
    }

    public void give(Player p, ItemStack item) {
        Map<Integer, ItemStack> left = p.getInventory().addItem(item);
        for (ItemStack r : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), r);
    }

    public Component prefix(String msg) {
        return Util.c(getConfig().getString("messages.prefix", "&b&lShards &8» &7") + msg);
    }

    // ------------------------------------------------------------------ ticks

    private boolean inShardRegion(Player p) {
        if (SHARDS_FLAG == null) return false;
        LocalPlayer lp = WorldGuardPlugin.inst().wrapPlayer(p);
        RegionQuery q = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        return q.queryState(BukkitAdapter.adapt(p.getLocation()), lp, SHARDS_FLAG) == StateFlag.State.ALLOW;
    }

    private void shardTick() {
        int need = Math.max(1, getConfig().getInt("shards.interval-seconds", 60));
        long amount = getConfig().getLong("shards.amount", 1);
        boolean bar = getConfig().getBoolean("shards.actionbar", true);

        for (Player p : Bukkit.getOnlinePlayers()) {
            UUID id = p.getUniqueId();
            if (!inShardRegion(p)) {
                secondsInside.remove(id);
                continue;
            }
            int s = secondsInside.merge(id, 1, Integer::sum);
            if (s >= need) {
                secondsInside.put(id, 0);
                data.addShards(id, amount);
                if (bar) {
                    p.sendActionBar(Util.c("&b+" + amount + " shard" + (amount == 1 ? "" : "s")
                            + " &7(total &f" + Util.fmt(data.getShards(id)) + "&7)"));
                }
            }
        }
    }

    private void spawnerTick() {
        long now = System.currentTimeMillis();
        long cap = getConfig().getLong("spawners.max-stored-items", 100000);
        for (SpawnerData sd : data.spawners.values()) {
            SpawnerType t = types.get(sd.type);
            if (t == null) continue;
            if (sd.next == 0) sd.next = now + t.interval() * 1000L;
            if (now < sd.next) continue;
            sd.next = now + t.interval() * 1000L;
            if (sd.total() >= cap) continue;
            for (Map.Entry<Material, SpawnerType.Drop> e : t.drops().entrySet()) {
                sd.items.merge(e.getKey(), (long) e.getValue().amount() * sd.stack, Long::sum);
            }
            menus.refreshViewers(sd);
        }
    }
}
