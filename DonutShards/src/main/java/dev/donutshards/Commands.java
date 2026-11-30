package dev.donutshards;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public final class Commands implements CommandExecutor, TabCompleter {
    private final DonutShards plugin;

    public Commands(DonutShards plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (cmd.getName().equalsIgnoreCase("shardshop")) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Players only.");
                return true;
            }
            plugin.menus.openShop(p);
            return true;
        }

        // /shard, /shards
        if (args.length == 0) {
            if (!(sender instanceof Player p)) {
                sender.sendMessage("Players only.");
                return true;
            }
            p.sendMessage(plugin.prefix("You have &b" + Util.fmt(plugin.data.getShards(p.getUniqueId())) + " &7shards."));
            return true;
        }

        if (!sender.hasPermission("donutshards.admin")) {
            sender.sendMessage(plugin.prefix("&cNo permission."));
            return true;
        }

        if (args[0].equalsIgnoreCase("reload")) {
            plugin.reload();
            sender.sendMessage(plugin.prefix("Config reloaded."));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(plugin.prefix("Usage: /shard <give|take|set> <player> <amount> | /shard reload"));
            return true;
        }
        OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[1]);
        if (target == null) {
            Player online = Bukkit.getPlayerExact(args[1]);
            target = online;
        }
        if (target == null) {
            sender.sendMessage(plugin.prefix("&cUnknown player."));
            return true;
        }
        long amount;
        try {
            amount = Long.parseLong(args[2]);
        } catch (NumberFormatException ex) {
            sender.sendMessage(plugin.prefix("&cInvalid number."));
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "give" -> plugin.data.addShards(target.getUniqueId(), amount);
            case "take" -> plugin.data.addShards(target.getUniqueId(), -amount);
            case "set" -> plugin.data.setShards(target.getUniqueId(), amount);
            default -> {
                sender.sendMessage(plugin.prefix("Usage: /shard <give|take|set> <player> <amount>"));
                return true;
            }
        }
        sender.sendMessage(plugin.prefix(args[1] + " now has &b" + Util.fmt(plugin.data.getShards(target.getUniqueId())) + " &7shards."));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("donutshards.admin")) return out;
        if (args.length == 1) {
            for (String s : List.of("give", "take", "set", "reload")) if (s.startsWith(args[0].toLowerCase())) out.add(s);
        } else if (args.length == 2 && !args[0].equalsIgnoreCase("reload")) {
            for (Player p : Bukkit.getOnlinePlayers()) if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(p.getName());
        }
        return out;
    }
}
