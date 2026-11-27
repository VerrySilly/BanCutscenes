package com.example.bancutscenes;

import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class CutsceneSession {

    private final BanCutscenesPlugin plugin;
    private final CutsceneManager manager;
    private final UUID executorId;
    private final UUID targetId;
    private final String executorName;
    private final String targetName;
    private final String reason;
    private final int durationTicks;
    private final String banDuration;
    private final boolean kick;
    private final List<Entity> entities = new ArrayList<>();
    private final List<Runnable> cleanups = new ArrayList<>();
    private BukkitTask task;
    private boolean finished;

    CutsceneSession(BanCutscenesPlugin plugin, CutsceneManager manager,
                    Player executor, Player target, String reason, int durationTicks,
                    String banDuration, boolean kick) {
        this.plugin = plugin;
        this.manager = manager;
        this.executorId = executor.getUniqueId();
        this.targetId = target.getUniqueId();
        this.executorName = executor.getName();
        this.targetName = target.getName();
        this.reason = reason.replaceAll("[\\r\\n]+", " ").trim();
        this.durationTicks = durationTicks;
        this.banDuration = banDuration;
        this.kick = kick;
    }

    public BanCutscenesPlugin plugin() { return plugin; }
    public UUID executorId() { return executorId; }
    public UUID targetId() { return targetId; }
    public String executorName() { return executorName; }
    public String targetName() { return targetName; }
    public String reason() { return reason; }

    public String banDuration() { return banDuration; }
    public boolean isKick() { return kick; }
    public int durationTicks() { return durationTicks; }
    public Player executor() { return Bukkit.getPlayer(executorId); }
    public Player target() { return Bukkit.getPlayer(targetId); }
    public CutsceneManager manager() { return manager; }
    public void track(Entity entity) { entities.add(entity); }
    public void onFinish(Runnable cleanup) { cleanups.add(cleanup); }
    public void setTask(BukkitTask task) { this.task = task; }
    public boolean isFinished() { return finished; }

    public void finish(boolean ban) {
        if (finished) return;
        finished = true;

        if (task != null) task.cancel();

        for (Entity entity : entities) {
            if (entity.isValid()) entity.remove();
        }
        entities.clear();

        manager.showTarget(targetId);
        manager.unfreeze(executorId);
        manager.unfreeze(targetId);
        manager.remove(this);

        for (Runnable cleanup : cleanups) {
            try {
                cleanup.run();
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("Cutscene cleanup failed: " + ex);
            }
        }
        cleanups.clear();

        if (ban) {
            runBan();
        }
    }

    private void runBan() {
        if (kick) {
            dispatchKick(executor(), targetName, reason);
        } else {
            dispatchBan(executor(), targetName, reason, banDuration);
        }
    }

    static void dispatchKick(Player executor, String targetName, String reason) {
        boolean essentials = Bukkit.getPluginManager().isPluginEnabled("Essentials");
        String command = (essentials ? "essentials:kick " : "kick ") + targetName
                + (reason.isEmpty() ? "" : " " + reason);
        if (executor != null && executor.isOnline()) {
            executor.performCommand(command);
        } else {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        }
    }

    static void dispatchBan(Player executor, String targetName, String reason, String duration) {
        boolean essentials = Bukkit.getPluginManager().isPluginEnabled("Essentials");
        String command;
        if (essentials && duration != null && !duration.isEmpty()) {
            command = "essentials:tempban " + targetName + " " + duration + (reason.isEmpty() ? "" : " " + reason);
        } else {
            command = (essentials ? "essentials:ban " : "ban ") + targetName
                    + (reason.isEmpty() ? "" : " " + reason);
        }
        if (executor != null && executor.isOnline()) {
            executor.performCommand(command);
        } else {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
        }
    }
}
