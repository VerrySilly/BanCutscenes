package com.example.bancutscenes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import com.example.bancutscenes.command.BanCommandListener;
import com.example.bancutscenes.command.BanPanelCommand;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.util.List;
import java.util.stream.Collectors;

public final class BanCutscenesPlugin extends JavaPlugin {

    private CutsceneManager manager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        manager = new CutsceneManager(this);
        List<Cutscene> cutscenes = CutsceneLoader.discover(this);
        cutscenes.forEach(manager::register);
        getLogger().info("Loaded " + cutscenes.size() + " cutscene(s): "
                + cutscenes.stream().map(Cutscene::id).collect(Collectors.joining(", ")));

        getServer().getPluginManager().registerEvents(manager, this);
        getServer().getPluginManager().registerEvents(new BanCommandListener(this, manager), this);

        PluginCommand panel = getCommand("panel");
        if (panel != null) {
            BanPanelCommand panelCommand = new BanPanelCommand(this, manager);
            panel.setExecutor(panelCommand);
            getServer().getPluginManager().registerEvents(panelCommand, this);
        }

        if (getServer().getPluginManager().isPluginEnabled("Essentials")) {
            getLogger().info("EssentialsX detected: bans will go through Essentials' /ban.");
        } else {
            getLogger().warning("EssentialsX not found: falling back to the vanilla /ban command.");
        }
    }

    @Override
    public void onDisable() {

        if (manager != null) {
            manager.finishAll();
        }
    }

    File jarFile() {
        return getFile();
    }

    public Component msg(String key, TagResolver... resolvers) {
        String path = "messages." + key;

        String raw = getConfig().getString(path);
        if (raw == null) {
            var bundled = getResource("config.yml");
            if (bundled != null) {
                try (var reader = new java.io.InputStreamReader(bundled, java.nio.charset.StandardCharsets.UTF_8)) {
                    raw = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(reader).getString(path);
                } catch (java.io.IOException ignored) {

                }
            }
        }
        if (raw == null) raw = key;
        return MiniMessage.miniMessage().deserialize(raw, resolvers);
    }
}