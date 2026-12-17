package fr.senaxzzonyt.atouts;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;

public class Messages {

    private final Main plugin;

    public Messages(Main plugin) {
        this.plugin = plugin;
    }

    public String get(String key) {
        String value = plugin.getConfig().getString("messages." + key);
        if (value == null) {
            value = key;
        }
        return ChatColor.translateAlternateColorCodes('&', value);
    }

    public List<String> getList(String key) {
        List<String> lines = new ArrayList<String>();
        for (String line : plugin.getConfig().getStringList("messages." + key)) {
            lines.add(ChatColor.translateAlternateColorCodes('&', line));
        }
        return lines;
    }

    public void send(CommandSender receiver, String key, String... replacements) {
        receiver.sendMessage(get("prefix") + format(key, replacements));
    }

    public String format(String key, String... replacements) {
        return replace(get(key), replacements);
    }

    private String replace(String text, String... replacements) {
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace("{" + replacements[i] + "}", replacements[i + 1]);
        }
        return text;
    }
}
