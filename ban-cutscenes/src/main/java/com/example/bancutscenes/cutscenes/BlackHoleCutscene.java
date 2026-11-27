package com.example.bancutscenes.cutscenes;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.CinematicUtil;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Warden;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

public final class BlackHoleCutscene implements Cutscene {

    private static final int DEFAULT_GROW = 80;
    private static final int MIN_GROW = 40;
    private static final int COLLAPSE_TICKS = 14;
    private static final int SHOCK_TICKS = 18;
    private static final double MAX_RADIUS = 2.5;

    private final BanCutscenesPlugin plugin;

    public BlackHoleCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "blackhole";
    }

    @Override
    public String displayName() {
        return "Black Hole";
    }

    @Override
    public int order() {
        return 6;
    }

    @Override
    public String validate(Player executor, Player target) {
        return null;
    }

    @Override
    public void play(CutsceneSession s) {
        Player executor = s.executor();
        Player target = s.target();
        if (executor == null || target == null) {
            s.finish(true);
            return;
        }
        final World world = target.getWorld();
        final CutsceneManager manager = s.manager();

        Double floor = CinematicUtil.floorY(target);
        Location tl = target.getLocation();
        double floorY = floor != null ? floor : tl.getY();
        final Vector tgt = new Vector(tl.getBlockX() + 0.5, floorY, tl.getBlockZ() + 0.5);
        final Vector chestT = tgt.clone().add(new Vector(0, 1.1, 0));
        final Vector center = tgt.clone().add(new Vector(0, 5.5, 0));

        CinematicUtil.holdActors(s);
        CinematicUtil.darkSky(s, false);

        final int grow = s.durationTicks() > 0
                ? Math.max(MIN_GROW, s.durationTicks() - COLLAPSE_TICKS - 20)
                : DEFAULT_GROW;
        final int collapseEnd = grow + COLLAPSE_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("blackhole.aftermath-ticks", 40));
        final int endTick = collapseEnd + SHOCK_TICKS + aftermath;

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("blackhole-intro", tags));
        CinematicUtil.sound(world, center, Sound.ENTITY_WARDEN_SONIC_CHARGE, 8f, 0.5f);

        s.setTask(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < grow) {
                    grow();
                } else if (t < collapseEnd) {
                    collapse(t - grow);
                } else if (t < endTick) {
                    after(t - collapseEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void drawHole(double radius) {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                Particle.DustOptions black = new Particle.DustOptions(Color.BLACK, 2.4f);
                Particle.DustOptions glow = new Particle.DustOptions(Color.fromRGB(255, 140, 40), 1.4f);

                for (int i = 0; i < 35; i++) {
                    double theta = rnd.nextDouble() * Math.PI * 2;
                    double phi = Math.acos(2 * rnd.nextDouble() - 1);
                    Location p = center.toLocation(world).add(
                            radius * Math.sin(phi) * Math.cos(theta),
                            radius * Math.cos(phi),
                            radius * Math.sin(phi) * Math.sin(theta));
                    world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, black);
                }
                for (int i = 0; i < 36; i++) {
                    double a = t * 0.15 + i * (Math.PI * 2 / 36);
                    double rr = radius * 1.8 + 0.25 * Math.sin(i * 3.0 + t * 0.3);
                    Location p = center.toLocation(world).add(Math.cos(a) * rr, Math.sin(a) * rr * 0.25, Math.sin(a) * rr);
                    world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, glow);
                }
            }

            private void grow() {
                double u = (t + 1) / (double) grow;
                double radius = 0.5 + 2.0 * CinematicUtil.ease(Math.min(1, u));
                drawHole(radius);

                int arms = 4;
                for (int a = 0; a < arms; a++) {
                    for (int j = 0; j < 3; j++) {
                        double phase = (t * 0.02 + j / 3.0 + a / (double) arms) % 1.0;
                        double rad = 7 * (1 - phase) + radius;
                        double ang = a * (Math.PI * 2 / arms) + phase * 5 + t * 0.1;
                        Location p = center.toLocation(world).add(
                                Math.cos(ang) * rad, (rad - radius) * 0.12 * Math.sin(a + 1.0), Math.sin(ang) * rad);
                        world.spawnParticle(Particle.PORTAL, p, 1, 0, 0, 0, 0);
                    }
                }

                if (u > 0.4) {
                    ThreadLocalRandom rnd = ThreadLocalRandom.current();
                    for (int i = 0; i < 2; i++) {
                        Vector p = CinematicUtil.lerp(chestT, center, rnd.nextDouble());
                        world.spawnParticle(Particle.PORTAL, p.toLocation(world), 2, 0.25, 0.25, 0.25, 0.1);
                    }
                }

                if (t % 12 == 0) {
                    CinematicUtil.sound(world, center, Sound.BLOCK_PORTAL_AMBIENT, 4f, 0.5f + (float) u);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDERMAN_TELEPORT, 2f, 0.5f);
                }
                if (t == grow / 2) {
                    Bukkit.broadcast(plugin.msg("blackhole-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "blackhole");
                }
            }

            private void collapse(int c) {
                if (c == 0) {
                    Player victim = s.target();
                    if (victim != null) manager.hideTarget(victim);
                    CinematicUtil.sound(world, center, Sound.BLOCK_END_PORTAL_SPAWN, 6f, 0.6f);
                }
                double radius = MAX_RADIUS * (1 - (c + 1) / (double) COLLAPSE_TICKS);
                drawHole(Math.max(0.2, radius));

                for (int i = 0; i < 10; i++) {
                    Vector p = CinematicUtil.lerp(chestT, center, i / 10.0);
                    world.spawnParticle(Particle.PORTAL, p.toLocation(world), 4, 0.2, 0.2, 0.2, 0.2);
                }

                if (c == COLLAPSE_TICKS - 1) burst();
            }

            private void burst() {
                Location loc = center.toLocation(world);
                world.spawnParticle(Particle.FLASH, loc, 1, 0, 0, 0, 0, Color.WHITE);
                world.spawnParticle(Particle.END_ROD, loc, 200, 0.2, 0.2, 0.2, 0.9);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, loc, 2, 0.5, 0.5, 0.5, 0);
                world.spawnParticle(Particle.SONIC_BOOM, loc, 1, 0, 0, 0, 0);
                world.spawnParticle(Particle.PORTAL, chestT.toLocation(world), 80, 0.6, 0.9, 0.6, 0.8);

                CinematicUtil.sound(world, center, Sound.ENTITY_GENERIC_EXPLODE, 8f, 0.6f);
                CinematicUtil.sound(world, center, Sound.ENTITY_WARDEN_SONIC_BOOM, 8f, 0.8f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 6f, 0.6f);

                Bukkit.broadcast(plugin.msg("blackhole-executed", tags));
            }

            private void after(int k) {
                if (k < SHOCK_TICKS) {
                    ThreadLocalRandom rnd = ThreadLocalRandom.current();
                    double radius = 1 + k * 1.3;
                    for (int i = 0; i < 30; i++) {
                        double theta = rnd.nextDouble() * Math.PI * 2;
                        double phi = Math.acos(2 * rnd.nextDouble() - 1);
                        Location p = center.toLocation(world).add(
                                radius * Math.sin(phi) * Math.cos(theta),
                                radius * Math.cos(phi),
                                radius * Math.sin(phi) * Math.sin(theta));
                        world.spawnParticle(Particle.END_ROD, p, 1, 0, 0, 0, 0);
                    }
                }
                if (k % 4 == 0) {
                    world.spawnParticle(Particle.PORTAL, center.toLocation(world), 10, 0.8, 0.8, 0.8, 0.3);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
