package com.example.bancutscenes;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.WeatherType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.time.Duration;

public final class CinematicUtil {

    private CinematicUtil() {}

    public static float yaw(Vector dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
    }

    public static float pitch(Vector dir) {
        double h = Math.hypot(dir.getX(), dir.getZ());
        return (float) Math.toDegrees(-Math.atan2(dir.getY(), h));
    }

    public static double ease(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    public static Vector lerp(Vector a, Vector b, double t) {
        return a.clone().multiply(1 - t).add(b.clone().multiply(t));
    }

    public static Vector cubicBezier(Vector p0, Vector p1, Vector p2, Vector p3, double t) {
        double u = 1 - t;
        return p0.clone().multiply(u * u * u)
                .add(p1.clone().multiply(3 * u * u * t))
                .add(p2.clone().multiply(3 * u * t * t))
                .add(p3.clone().multiply(t * t * t));
    }

    public static Vector right(Vector dir) {
        return new Vector(-dir.getZ(), 0, dir.getX());
    }

    public static Double floorY(Player player) {
        Location loc = player.getLocation();
        RayTraceResult hit = loc.getWorld().rayTraceBlocks(
                loc.clone().add(0, 0.1, 0), new Vector(0, -1, 0), 3.0,
                FluidCollisionMode.NEVER, true);
        return hit == null ? null : hit.getHitPosition().getY();
    }

    public static double groundY(World world, double x, double y, double z, double fallback) {
        for (int dy = 4; dy >= -6; dy--) {
            int by = (int) Math.floor(y) + dy;
            int bx = (int) Math.floor(x);
            int bz = (int) Math.floor(z);
            if (!world.getBlockAt(bx, by, bz).isPassable()
                    && world.getBlockAt(bx, by + 1, bz).isPassable()
                    && world.getBlockAt(bx, by + 2, bz).isPassable()) {
                return by + 1;
            }
        }
        return fallback;
    }

    public static TagResolver tags(CutsceneSession s) {
        return TagResolver.resolver(
                Placeholder.unparsed("player", s.targetName()),
                Placeholder.unparsed("executor", s.executorName()),
                Placeholder.unparsed("reason", s.reason()));
    }

    public static void titleAll(BanCutscenesPlugin plugin, CutsceneSession s, String prefix) {
        TagResolver tags = tags(s);
        Title title = Title.title(plugin.msg(prefix + "-title", tags), plugin.msg(prefix + "-subtitle", tags),
                Title.Times.times(Duration.ofMillis(300), Duration.ofSeconds(3), Duration.ofMillis(600)));
        for (Player p : Bukkit.getOnlinePlayers()) p.showTitle(title);
    }

    public static void sound(World world, Vector at, Sound sound, float volume, float pitch) {
        world.playSound(at.toLocation(world), sound, SoundCategory.MASTER, volume, pitch);
    }

    public static void darkSky(CutsceneSession s, boolean rain) {
        for (Player v : Bukkit.getOnlinePlayers()) {
            v.setPlayerTime(18000, false);
            if (rain) v.setPlayerWeather(WeatherType.DOWNFALL);
        }
        s.onFinish(() -> {
            for (Player v : Bukkit.getOnlinePlayers()) {
                v.resetPlayerTime();
                v.resetPlayerWeather();
            }
        });
    }

    public static void holdActors(CutsceneSession s) {
        Player ex = s.executor();
        Player tg = s.target();
        if (ex != null) s.manager().freeze(ex);
        if (tg != null) s.manager().freeze(tg);
    }

    public static void fakeMainHand(CutsceneSession s, ItemStack item) {
        Player executor = s.executor();
        if (executor == null) return;
        sendHand(executor, item);
        s.onFinish(() -> restoreHand(s));

    }

    public static void sendHand(Player executor, ItemStack item) {
        for (Player v : Bukkit.getOnlinePlayers()) {
            v.sendEquipmentChange(executor, EquipmentSlot.HAND, item);
        }
    }

    private static void restoreHand(CutsceneSession s) {
        final java.util.UUID id = s.executorId();
        resync(id);
        BanCutscenesPlugin plugin = s.plugin();
        if (!plugin.isEnabled()) return;
        for (long delay : new long[] {1L, 5L, 20L}) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> resync(id), delay);
        }
    }

    private static void resync(java.util.UUID id) {
        Player ex = Bukkit.getPlayer(id);
        if (ex == null) return;
        ItemStack real = ex.getInventory().getItemInMainHand();
        sendHand(ex, real);
        ex.updateInventory();
    }
}