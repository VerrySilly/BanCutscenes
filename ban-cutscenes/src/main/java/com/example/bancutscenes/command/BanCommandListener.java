package com.example.bancutscenes.command;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public final class BanCommandListener implements Listener {

    private static final List<String> BAN_LABELS =
            List.of("ban", "eban", "essentials:ban", "essentials:eban");

    private final BanCutscenesPlugin plugin;
    private final CutsceneManager manager;

    public BanCommandListener(BanCutscenesPlugin plugin, CutsceneManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        String message = event.getMessage();
        if (message.length() < 2) return;

        String[] args = message.substring(1).trim().split("\\s+");

        if (args.length < 3) return;
        if (!BAN_LABELS.contains(args[0].toLowerCase(Locale.ROOT))) return;

        Cutscene cutscene = manager.get(args[args.length - 1]);
        if (cutscene == null) return;

        event.setCancelled(true);
        Player executor = event.getPlayer();

        if (!executor.hasPermission("essentials.ban")
                || !CutsceneManager.canUse(executor, cutscene)) {
            executor.sendMessage(plugin.msg("no-permission"));
            return;
        }

        Player target = Bukkit.getPlayer(args[1]);
        String reason = String.join(" ", Arrays.copyOfRange(args, 2, args.length - 1)).trim();

        manager.execute(executor, target, reason, cutscene, -1);
    }
}
