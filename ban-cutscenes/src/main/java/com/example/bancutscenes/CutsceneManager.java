package com.example.bancutscenes;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.Location;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class CutsceneManager implements Listener {

    private final BanCutscenesPlugin plugin;
    private final Map<String, Cutscene> cutscenes = new LinkedHashMap<>();
    private final List<CutsceneSession> sessions = new ArrayList<>();
    private final Set<UUID> frozen = new HashSet<>();
    private final Map<UUID, Boolean> previousInvulnerable = new HashMap<>();
    private final Set<UUID> hidden = new HashSet<>();

    CutsceneManager(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    public void register(Cutscene cutscene) {
        registerPermission(cutscene);
        cutscenes.put(cutscene.id().toLowerCase(Locale.ROOT), cutscene);
    }

    private void registerPermission(Cutscene cutscene) {
        var pm = Bukkit.getPluginManager();
        String node = "bancutscene." + cutscene.id();
        Permission perm = pm.getPermission(node);
        if (perm == null) {
            perm = new Permission(node,
                    "Allows using the " + cutscene.displayName() + " cutscene (you still need essentials.ban / essentials.kick)",
                    PermissionDefault.TRUE);
            pm.addPermission(perm);
        }
        perm.addParent("bancutscene.*", true);
    }

    public static boolean canUse(Player player, Cutscene cutscene) {
        return player.hasPermission("bancutscene.*") || player.hasPermission("bancutscene." + cutscene.id());
    }

    public Cutscene get(String id) {
        return cutscenes.get(id.toLowerCase(Locale.ROOT));
    }

    public Collection<Cutscene> all() {
        return cutscenes.values();
    }

    public boolean isBusy(UUID id) {
        for (CutsceneSession s : sessions) {
            if (s.executorId().equals(id) || s.targetId().equals(id)) return true;
        }
        return false;
    }

    public boolean execute(Player executor, Player target, String reason,
                           Cutscene cutscene, int durationSeconds) {
        return execute(executor, target, reason, cutscene, durationSeconds, null);
    }

    public boolean execute(Player executor, Player target, String reason,
                           Cutscene cutscene, int durationSeconds, String banDuration) {
        return execute(executor, target, reason, cutscene, durationSeconds, banDuration, false);
    }

    public boolean execute(Player executor, Player target, String reason,
                           Cutscene cutscene, int durationSeconds, String banDuration, boolean kick) {
        if (target == null) {
            executor.sendMessage(plugin.msg("target-offline"));
            return false;
        }
        if (target.equals(executor)) {
            executor.sendMessage(plugin.msg("self"));
            return false;
        }
        if (target.hasPermission(kick ? "essentials.kick.exempt" : "essentials.ban.exempt")) {
            executor.sendMessage(plugin.msg("exempt"));
            return false;
        }
        if (isBusy(executor.getUniqueId()) || isBusy(target.getUniqueId())) {
            executor.sendMessage(plugin.msg("busy"));
            return false;
        }

        String cleaned = reason == null ? "" : reason.replaceAll("[\\r\\n]+", " ").trim();

        if (cutscene == null) {
            if (cleaned.isEmpty()) {
                cleaned = defaultReason(null, kick);
            }
            if (kick) {
                CutsceneSession.dispatchKick(executor, target.getName(), cleaned);
            } else {
                CutsceneSession.dispatchBan(executor, target.getName(), cleaned, banDuration);
            }
            return true;
        }

        String problem = cutscene.validate(executor, target);
        if (problem != null) {
            executor.sendMessage(plugin.msg(problem));
            return false;
        }
        if (cleaned.isEmpty()) {
            cleaned = defaultReason(cutscene, kick);
        }
        start(cutscene, executor, target, cleaned, durationSeconds > 0 ? durationSeconds * 20 : -1, banDuration, kick);
        return true;
    }

    private String defaultReason(Cutscene cutscene, boolean kick) {
        var cfg = plugin.getConfig();
        if (kick) {
            String fallback = cfg.getString("default-kick-reason", "Kicked");
            return cutscene == null ? fallback
                    : cfg.getString("default-kick-reason-" + cutscene.id(), fallback);
        }
        if (cutscene == null) return cfg.getString("default-ban-reason", "Banned");
        return cfg.getString("default-reason-" + cutscene.id(), cfg.getString("default-reason", "Executed"));
    }

    public void start(Cutscene cutscene, Player executor, Player target, String reason, int durationTicks,
                      String banDuration, boolean kick) {
        CutsceneSession session = new CutsceneSession(plugin, this, executor, target, reason, durationTicks,
                banDuration, kick);
        sessions.add(session);
        try {
            cutscene.play(session);
        } catch (RuntimeException ex) {
            plugin.getLogger().severe("Cutscene '" + cutscene.id() + "' failed: " + ex);

            session.finish(true);
        }
    }

    void remove(CutsceneSession session) {
        sessions.remove(session);
    }

    void finishAll() {
        for (CutsceneSession s : new ArrayList<>(sessions)) {
            s.finish(true);
        }
    }

    public void freeze(Player player) {
        frozen.add(player.getUniqueId());
        previousInvulnerable.putIfAbsent(player.getUniqueId(), player.isInvulnerable());
        player.setInvulnerable(true);
    }

    public void unfreeze(UUID id) {
        frozen.remove(id);
        Boolean previous = previousInvulnerable.remove(id);
        Player player = Bukkit.getPlayer(id);
        if (player != null && previous != null) {
            player.setInvulnerable(previous);
        }
    }

    public void hideTarget(Player target) {
        hidden.add(target.getUniqueId());
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(target)) viewer.hidePlayer(plugin, target);
        }
    }

    public void showTarget(UUID id) {
        if (!hidden.remove(id)) return;
        Player target = Bukkit.getPlayer(id);
        if (target == null) return;
        for (Player viewer : Bukkit.getOnlinePlayers()) {
            if (!viewer.equals(target)) viewer.showPlayer(plugin, target);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (frozen.isEmpty() || !frozen.contains(event.getPlayer().getUniqueId())) return;
        if (!event.hasChangedPosition()) return;
        Location to = event.getFrom().clone();
        to.setYaw(event.getTo().getYaw());
        to.setPitch(event.getTo().getPitch());
        event.setTo(to);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (frozen.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFlight(PlayerToggleFlightEvent event) {
        if (frozen.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        if (frozen.contains(event.getPlayer().getUniqueId())) {
            event.setCancelled(true);
            event.getPlayer().sendMessage(plugin.msg("frozen"));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        if (frozen.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (frozen.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (frozen.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {

        for (UUID id : hidden) {
            Player target = Bukkit.getPlayer(id);
            if (target != null) event.getPlayer().hidePlayer(plugin, target);
        }
    }
}
