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

public final class SmiteCutscene implements Cutscene {

    private static final int DEFAULT_BUILDUP = 80;
    private static final int MIN_BUILDUP = 40;
    private static final int SHOCK_TICKS = 16;

    private final BanCutscenesPlugin plugin;

    public SmiteCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "smite";
    }

    @Override
    public int order() {
        return 4;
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

        CinematicUtil.holdActors(s);
        CinematicUtil.darkSky(s, true);

        final int buildup = s.durationTicks() > 0
                ? Math.max(MIN_BUILDUP, s.durationTicks() - 30)
                : DEFAULT_BUILDUP;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("smite.aftermath-ticks", 40));
        final int endTick = buildup + SHOCK_TICKS + aftermath;

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("smite-intro", tags));
        CinematicUtil.sound(world, chestT, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 6f, 0.6f);

        s.setTask(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < buildup) {
                    charge();
                } else if (t < endTick) {
                    after(t - buildup);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void charge() {
                double u = t / (double) buildup;
                double radius = 9 - 7.5 * u;
                double spin = t * 0.25;
                Location base = tgt.toLocation(world);

                for (int i = 0; i < 12; i++) {
                    double a = spin + i * (Math.PI * 2 / 12);
                    double h = (i % 3) * 0.8 + 0.3 + Math.sin(t * 0.2 + i) * 0.3;
                    Location p = base.clone().add(Math.cos(a) * radius, h, Math.sin(a) * radius);
                    world.spawnParticle(Particle.ELECTRIC_SPARK, p, 2, 0.1, 0.1, 0.1, 0.02);
                }
                for (int y = 0; y < 6; y++) {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, base.clone().add(0, 2 + y * 3, 0), 1, 0.3, 0.3, 0.3, 0);
                }
                world.spawnParticle(Particle.ELECTRIC_SPARK, chestT.toLocation(world), 8, 0.7, 0.9, 0.7, 0.05);

                int interval = Math.max(4, 14 - (int) (u * 10));
                if (t > 10 && t % interval == 0) {
                    double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    world.strikeLightningEffect(base.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius));
                }
                if (t % 8 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3f, 0.5f + (float) u * 1.5f);
                }
                if (t == buildup / 2) {
                    Bukkit.broadcast(plugin.msg("smite-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "smite");
                }
            }

            private void strike() {
                Location ground = tgt.toLocation(world);
                for (int i = 0; i < 3; i++) world.strikeLightningEffect(ground);
                for (int i = 0; i < 6; i++) {
                    double a = i * Math.PI / 3;
                    world.strikeLightningEffect(ground.clone().add(Math.cos(a) * 3.5, 0, Math.sin(a) * 3.5));
                }

                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);

                Material floorMat = world.getBlockAt(tgt.getBlockX(), (int) Math.floor(tgt.getY() - 0.1),
                        tgt.getBlockZ()).getType();
                BlockData debris = (floorMat.isAir() ? Material.DIRT : floorMat).createBlockData();

                Location mid = ground.clone().add(0, 1, 0);
                world.spawnParticle(Particle.FLASH, mid, 1, 0, 0, 0, 0, Color.WHITE);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, mid, 2, 1, 0.5, 1, 0);
                world.spawnParticle(Particle.ELECTRIC_SPARK, mid, 150, 2, 2, 2, 0.4);
                world.spawnParticle(Particle.LARGE_SMOKE, mid, 80, 1.2, 1.2, 1.2, 0.05);
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.4, 0), 150, 2, 0.5, 2, 0.4, debris);

                CinematicUtil.sound(world, chestT, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 10f, 0.8f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, 10f, 0.9f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 6f, 0.7f);

                Bukkit.broadcast(plugin.msg("smite-executed", tags));
            }

            private void after(int k) {
                if (k == 0) strike();
                Location ground = tgt.toLocation(world);
                if (k < SHOCK_TICKS) {
                    double radius = 1 + k * 1.4;
                    for (int i = 0; i < 32; i++) {
                        double a = 2 * Math.PI * i / 32;
                        Location p = ground.clone().add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.ELECTRIC_SPARK, p, 1, 0, 0.2, 0, 0.05);
                    }
                }
                if (k % 3 == 0) {
                    world.spawnParticle(Particle.LARGE_SMOKE, ground.clone().add(0, 0.5, 0), 5, 0.8, 0.4, 0.8, 0.02);
                    world.spawnParticle(Particle.FLAME, ground.clone().add(0, 0.2, 0), 4, 1.2, 0.1, 1.2, 0.01);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
