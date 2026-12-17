package fr.senaxzzonyt.atouts;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class AtoutsCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = Arrays.asList("give", "delete", "check", "reload", "help");

    private final Main plugin;
    private final AtoutsGUI gui;
    private final Messages messages;

    public AtoutsCommand(Main plugin, AtoutsGUI gui, Messages messages) {
        this.plugin = plugin;
        this.gui = gui;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player) {
                Player player = (Player) sender;
                if (require(player, "atouts.use")) {
                    gui.openMenu(player);
                }
            } else {
                messages.send(sender, "player-only");
            }
            return true;
        }

        switch (args[0].toLowerCase(Locale.ENGLISH)) {
            case "reload":
                reload(sender);
                break;
            case "give":
                changePerk(sender, args, true);
                break;
            case "delete":
                changePerk(sender, args, false);
                break;
            case "check":
                check(sender, args);
                break;
            case "help":
                help(sender);
                break;
            default:
                messages.send(sender, "unknown-subcommand", "sub", args[0]);
        }
        return true;
    }

    private boolean require(CommandSender sender, String permission) {
        if (sender.hasPermission(permission)) {
            return true;
        }
        messages.send(sender, "no-permission");
        return false;
    }

    private void reload(CommandSender sender) {
        if (!require(sender, "atouts.reload")) {
            return;
        }
        plugin.reloadConfig();
        messages.send(sender, "reload-success");
    }

    private void changePerk(CommandSender sender, String[] args, boolean grant) {
        if (!require(sender, grant ? "atouts.give" : "atouts.delete")) {
            return;
        }
        if (args.length != 3) {
            messages.send(sender, "usage", "usage",
                    "/atouts " + (grant ? "give" : "delete") + " <joueur> <atout>");
            return;
        }

        Player target = Bukkit.getServer().getPlayer(args[1]);
        if (target == null) {
            messages.send(sender, "player-not-found", "player", args[1]);
            return;
        }
        Perk perk = Perk.fromKey(args[2]);
        if (perk == null) {
            messages.send(sender, "invalid-perk", "perk", args[2], "list", Perk.keyList());
            return;
        }

        boolean owned = target.hasPermission(perk.getPermission());
        if (owned == grant) {
            messages.send(sender, grant ? "give-already" : "delete-not-owned",
                    "player", target.getName(), "perk", perk.getColoredName());
            return;
        }
        if (!plugin.hasLuckPerms()) {
            messages.send(sender, "luckperms-missing");
            return;
        }
        plugin.setPermission(target, perk, grant, success -> {
            if (!success) {
                if (!(sender instanceof Player) || ((Player) sender).isOnline()) {
                    messages.send(sender, "permission-failed");
                }
                return;
            }
            if (target.isOnline()) {
                if (grant) {
                    gui.giveEffect(target, perk);
                } else {
                    gui.removeEffect(target, perk);
                }
            }
            if (sender instanceof Player && !((Player) sender).isOnline()) {
                return;
            }
            messages.send(sender, grant ? "give-success" : "delete-success",
                    "player", target.getName(), "perk", perk.getColoredName());
        });
    }

    private void check(CommandSender sender, String[] args) {
        if (!require(sender, "atouts.checkpurchases")) {
            return;
        }
        if (args.length != 2) {
            messages.send(sender, "usage", "usage", "/atouts check <joueur>");
            return;
        }

        Player target = Bukkit.getServer().getPlayer(args[1]);
        if (target == null) {
            messages.send(sender, "player-not-found", "player", args[1]);
            return;
        }

        messages.send(sender, "check-header", "player", target.getName());
        for (Perk perk : Perk.values()) {
            String status = messages.format(target.hasPermission(perk.getPermission())
                    ? "check-owned" : "check-not-owned");
            sender.sendMessage(perk.getColoredName() + " §7- " + status);
        }
    }

    private void help(CommandSender sender) {
        if (!require(sender, "atouts.help")) {
            return;
        }
        messages.send(sender, "help-header");
        for (String line : messages.getList("help")) {
            sender.sendMessage(line);
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 3 && (args[0].equalsIgnoreCase("give") || args[0].equalsIgnoreCase("delete"))) {
            return filter(Perk.keys(), args[2]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("give")
                || args[0].equalsIgnoreCase("delete")
                || args[0].equalsIgnoreCase("check"))) {
            List<String> names = new ArrayList<String>();
            String typed = args[1].toLowerCase(Locale.ENGLISH);
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ENGLISH).startsWith(typed)) {
                    names.add(player.getName());
                }
            }
            return names;
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> options, String prefix) {
        List<String> matches = new ArrayList<String>();
        String lower = prefix.toLowerCase(Locale.ENGLISH);
        for (String option : options) {
            if (option.toLowerCase(Locale.ENGLISH).startsWith(lower)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
