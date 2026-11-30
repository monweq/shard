package dev.donutshards;

import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.Map;

public record SpawnerType(String id, String name, EntityType entity, int price, int interval,
                          Map<Material, Drop> drops) {
    public record Drop(int amount, double sell) {}
}
