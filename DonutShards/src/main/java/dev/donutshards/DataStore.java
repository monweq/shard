package dev.donutshards;

import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class DataStore {
    private final DonutShards plugin;
    private final File file;
    private final Map<UUID, Long> shards = new HashMap<>();
    public final Map<String, SpawnerData> spawners = new LinkedHashMap<>();

    public DataStore(DonutShards plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
    }

    public long getShards(UUID id) {
        return shards.getOrDefault(id, 0L);
    }

    public void setShards(UUID id, long amount) {
        shards.put(id, Math.max(0, amount));
    }

    public void addShards(UUID id, long amount) {
        setShards(id, getShards(id) + amount);
    }

    public SpawnerData get(Block b) {
        return spawners.get(SpawnerData.key(b));
    }

    public void remove(SpawnerData sd) {
        spawners.remove(sd.key());
    }

    public void load() {
        if (!file.exists()) return;
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);

        ConfigurationSection s = y.getConfigurationSection("shards");
        if (s != null) {
            for (String k : s.getKeys(false)) {
                try {
                    shards.put(UUID.fromString(k), s.getLong(k));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }

        ConfigurationSection sp = y.getConfigurationSection("spawners");
        if (sp != null) {
            for (String k : sp.getKeys(false)) {
                ConfigurationSection c = sp.getConfigurationSection(k);
                if (c == null) continue;
                try {
                    SpawnerData d = new SpawnerData(c.getString("world"), c.getInt("x"), c.getInt("y"), c.getInt("z"),
                            UUID.fromString(c.getString("owner", "")), c.getString("type", ""));
                    d.stack = Math.max(1, c.getInt("stack", 1));
                    ConfigurationSection it = c.getConfigurationSection("items");
                    if (it != null) {
                        for (String m : it.getKeys(false)) {
                            Material mat = Material.matchMaterial(m);
                            long amt = it.getLong(m);
                            if (mat != null && amt > 0) d.items.put(mat, amt);
                        }
                    }
                    spawners.put(d.key(), d);
                } catch (Exception ex) {
                    plugin.getLogger().warning("Skipping broken spawner entry " + k);
                }
            }
        }
    }

    public void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Long> e : shards.entrySet()) {
            y.set("shards." + e.getKey(), e.getValue());
        }
        int i = 0;
        for (SpawnerData d : spawners.values()) {
            String p = "spawners." + (i++);
            y.set(p + ".world", d.world);
            y.set(p + ".x", d.x);
            y.set(p + ".y", d.y);
            y.set(p + ".z", d.z);
            y.set(p + ".owner", d.owner.toString());
            y.set(p + ".type", d.type);
            y.set(p + ".stack", d.stack);
            for (Map.Entry<Material, Long> e : d.items.entrySet()) {
                y.set(p + ".items." + e.getKey().name(), e.getValue());
            }
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Could not save data.yml: " + ex.getMessage());
        }
    }
}
