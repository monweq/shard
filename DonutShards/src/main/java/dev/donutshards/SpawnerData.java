package dev.donutshards;

import org.bukkit.Material;
import org.bukkit.block.Block;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public final class SpawnerData {
    public final String world;
    public final int x, y, z;
    public UUID owner;
    public String type;
    public int stack = 1;
    public final Map<Material, Long> items = new LinkedHashMap<>();
    public long next; // next generation time (ms), not persisted

    public SpawnerData(String world, int x, int y, int z, UUID owner, String type) {
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.owner = owner;
        this.type = type;
    }

    public SpawnerData(Block b, UUID owner, String type) {
        this(b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), owner, type);
    }

    public String key() {
        return key(world, x, y, z);
    }

    public static String key(Block b) {
        return key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    public static String key(String world, int x, int y, int z) {
        return world + ";" + x + ";" + y + ";" + z;
    }

    public long total() {
        long t = 0;
        for (long v : items.values()) t += v;
        return t;
    }
}
