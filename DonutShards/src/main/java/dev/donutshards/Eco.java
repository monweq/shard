package dev.donutshards;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Thin Vault wrapper. Only loaded when Vault is installed. */
public final class Eco {
    private Economy get() {
        RegisteredServiceProvider<Economy> r = Bukkit.getServicesManager().getRegistration(Economy.class);
        return r == null ? null : r.getProvider();
    }

    public boolean available() {
        return get() != null;
    }

    public void deposit(OfflinePlayer p, double amount) {
        Economy e = get();
        if (e != null) e.depositPlayer(p, amount);
    }
}
