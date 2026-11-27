package com.example.bancutscenes;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CameraService implements Listener {

    private record Saved(GameMode mode, Location location, boolean allowFlight, boolean flying) {}

    private final BanCutscenesPlugin plugin;
    private final Map<UUID, Saved> saved = new LinkedHashMap<>();
    private Entity camera;
    private BukkitTask task;

    public CameraService(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean isActive() {
        return !saved.isEmpty();
    }

    public List<Player> viewers() {
        List<Player> out = new ArrayList<>();
        for (UUID id : saved.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) out.add(p);
        }
        return out;
    }

    public void start(Collection<? extends Player> audience) {
        for (Player p : audience) {
            if (saved.containsKey(p.getUniqueId())) continue;
            p.leaveVehicle();
            saved.put(p.getUniqueId(), new Saved(p.getGameMode(), p.getLocation().clone(),
                    p.getAllowFlight(), p.isFlying()));
            p.setGameMode(GameMode.SPECTATOR);
        }
        if (task == null) {
            task = Bukkit.getScheduler().runTaskTimer(plugin, this::apply, 1L, 1L);
        }
    }

    public void setCamera(Entity entity) {
        this.camera = entity;
        apply();
    }

    private void apply() {
        if (camera == null || !camera.isValid()) return;
        for (UUID id : saved.keySet()) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) continue;
            Entity current = p.getSpectatorTarget();
            if (current == null || !current.getUniqueId().equals(camera.getUniqueId())) {
                p.setSpectatorTarget(camera);
            }
        }
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
        camera = null;
        Map<UUID, Saved> copy = new LinkedHashMap<>(saved);
        saved.clear();
        for (Map.Entry<UUID, Saved> e : copy.entrySet()) {
            restore(e.getKey(), e.getValue());
        }
    }

    private void restore(UUID id, Saved s) {
        Player p = Bukkit.getPlayer(id);
        if (p == null) return;
        p.setSpectatorTarget(null);
        p.setGameMode(s.mode());
        p.teleport(s.location(), PlayerTeleportEvent.TeleportCause.PLUGIN);
        if (s.allowFlight()) {
            p.setAllowFlight(true);
            p.setFlying(s.flying());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {

        if (event.getCause() == PlayerTeleportEvent.TeleportCause.SPECTATE
                && saved.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (saved.containsKey(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.msg("frozen"));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {

        Saved s = saved.remove(event.getPlayer().getUniqueId());
        if (s != null) restore(event.getPlayer().getUniqueId(), s);
    }
}
