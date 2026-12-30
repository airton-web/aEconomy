package io.github.airtonweb.aeconomy;

import net.kyori.adventure.text.Component;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

public class Messages {

    private static final String DEFAULT_PREFIX = "<dark_gray>[<gradient:#F7971E:#FFD200>aEconomy</gradient><dark_gray>]<white> ";

    private final JavaPlugin plugin;
    private FileConfiguration messages;
    private String rawPrefix;
    private boolean smallCaps;

    public Messages(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        var config = plugin.getConfig();
        smallCaps = config.getBoolean("small-caps.enabled", true);
        rawPrefix = config.getString("prefix", DEFAULT_PREFIX);

        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        messages = YamlConfiguration.loadConfiguration(file);
        try (InputStream stream = plugin.getResource("messages.yml")) {
            if (stream != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(stream, StandardCharsets.UTF_8));
                messages.setDefaults(defaults);
                messages.options().copyDefaults(true);
                messages.save(file);
            }
        } catch (IOException e) {
            plugin.getLogger().warning("Falha ao mesclar defaults de messages.yml: " + e.getMessage());
        }
    }

    public boolean isSmallCaps() {
        return smallCaps;
    }

    public String raw(String path) {
        return messages.getString(path, path);
    }

    public Component get(String path, String... placeholders) {
        String raw = messages.getString(path, "&cMensagem não encontrada: &f" + path)
                .replace("%prefix%", rawPrefix);
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            raw = raw.replace("%" + placeholders[i] + "%", placeholders[i + 1]);
        }
        return format(raw);
    }

    public Component format(String text) {
        return TextUtil.toComponent(text, smallCaps);
    }

    public void send(CommandSender sender, String path, String... placeholders) {
        sender.sendMessage(get(path, placeholders));
    }
}
