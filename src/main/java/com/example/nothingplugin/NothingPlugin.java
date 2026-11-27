package com.example.nothingplugin;

import org.bukkit.plugin.java.JavaPlugin;

public final class NothingPlugin extends JavaPlugin {

    @Override
    public void onEnable() {
        getLogger().info("NothingPlugin enabled (no features).");
    }

    @Override
    public void onDisable() {
        getLogger().info("NothingPlugin disabled.");
    }
}
