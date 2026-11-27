package com.example.bancutscenes.cutscenes;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.CinematicUtil;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

public final class FreezeCutscene implements Cutscene {

    private static final int DEFAULT_BUILD = 70;
    private static final int MIN_BUILD = 46;
    private static final int ENCASE_TICKS = 22;
    private static final int SPIKES = 6;
    private static final int SHOCK_TICKS = 14;

    private final BanCutscenesPlugin plugin;

    public FreezeCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "freeze";
    }

    @Override
    public String displayName() {
        return "Absolute Zero";
    }

    @Override
    public int order() {
        return 11;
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
        final String victimName = s.targetName();

        CinematicUtil.holdActors(s);
        CinematicUtil.darkSky(s, false);

        s.onFinish(() -> {
            Player p = s.target();
            if (p != null) p.setFreezeTicks(0);
        });

        final int build = s.durationTicks() > 0
                ? Math.max(MIN_BUILD, s.durationTicks() - 20)
                : DEFAULT_BUILD;
        final int prisonStart = build - ENCASE_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("freeze.aftermath-ticks", 50));
        final int endTick = build + SHOCK_TICKS + aftermath;

        final Particle.DustOptions ice = new Particle.DustOptions(Color.fromRGB(160, 220, 255), 1.2f);
        final BlockData iceData = Material.ICE.createBlockData();

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("freeze-intro", tags));
        CinematicUtil.sound(world, chestT, Sound.ENTITY_PLAYER_HURT_FREEZE, 6f, 0.6f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            final BlockDisplay[] spikes = new BlockDisplay[SPIKES];
            BlockDisplay prison;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < build) {
                    frost();
                } else if (t < endTick) {
                    after(t - build);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private double spikeAngle(int i) {
                return i * (Math.PI * 2 / SPIKES) + 0.3;
            }

            private Quaternionf spikeRotation(int i) {
                return new Quaternionf().rotateY((float) (Math.PI - spikeAngle(i))).rotateZ(0.35f);
            }

            private void spawnSpike(int i) {
                double a = spikeAngle(i);
                Location at = tgt.toLocation(world).add(Math.cos(a) * 1.5, 0, Math.sin(a) * 1.5);
                final Quaternionf rot = spikeRotation(i);
                spikes[i] = world.spawn(at, BlockDisplay.class, d -> {
                    d.setBlock(Material.BLUE_ICE.createBlockData());
                    d.setTransformation(new Transformation(new Vector3f(), rot,
                            new Vector3f(0.5f, 0.05f, 0.5f), new Quaternionf()));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.setViewRange(3f);
                });
                s.track(spikes[i]);
                CinematicUtil.sound(world, at.toVector(), Sound.BLOCK_AMETHYST_CLUSTER_PLACE, 4f, 0.6f + i * 0.1f);
            }

            private void growSpike(int i) {
                BlockDisplay d = spikes[i];
                if (d == null || !d.isValid()) return;
                float height = 2.2f + (i % 2) * 0.6f;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(20);
                d.setTransformation(new Transformation(new Vector3f(), spikeRotation(i),
                        new Vector3f(0.5f, height, 0.5f), new Quaternionf()));
            }

            private void spawnPrison() {
                prison = world.spawn(tgt.toLocation(world), BlockDisplay.class, d -> {
                    d.setBlock(Material.ICE.createBlockData());
                    d.setTransformation(new Transformation(new Vector3f(-0.15f, 0.9f, -0.15f), new Quaternionf(),
                            new Vector3f(0.3f, 0.3f, 0.3f), new Quaternionf()));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.setViewRange(3f);
                });
                s.track(prison);
                CinematicUtil.sound(world, chestT, Sound.BLOCK_GLASS_PLACE, 6f, 0.5f);
            }

            private void growPrison() {
                if (prison == null || !prison.isValid()) return;
                prison.setInterpolationDelay(0);
                prison.setInterpolationDuration(ENCASE_TICKS - 2);
                prison.setTransformation(new Transformation(new Vector3f(-0.65f, 0f, -0.65f), new Quaternionf(),
                        new Vector3f(1.3f, 2.1f, 1.3f), new Quaternionf()));
            }

            private void frost() {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                Location base = tgt.toLocation(world);
                double u = t / (double) build;

                Player victim = s.target();
                if (victim != null) victim.setFreezeTicks(victim.getMaxFreezeTicks());

                world.spawnParticle(Particle.SNOWFLAKE, base.clone().add(0, 2.5, 0), 8, 4, 2.5, 4, 0.01);
                world.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.1, 0), 4, 2.5 * u + 0.5, 0.05,
                        2.5 * u + 0.5, 0, iceData);

                double shift = (t * 0.2) % 0.5;
                for (int strand = 0; strand < 2; strand++) {
                    for (int i = 0; i < 12; i++) {
                        double y = i * 0.5 + shift;
                        double a = y * 1.4 + t * 0.2 + strand * Math.PI;
                        Location p = base.clone().add(Math.cos(a) * 1.3, y, Math.sin(a) * 1.3);
                        world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, ice);
                    }
                }
                for (int i = 0; i < 24; i++) {
                    double a = t * 0.06 + i * (Math.PI * 2 / 24);
                    double radius = 3 * u + 0.5;
                    world.spawnParticle(Particle.DUST,
                            base.clone().add(Math.cos(a) * radius, 0.1, Math.sin(a) * radius), 1, 0, 0, 0, 0, ice);
                }
                world.spawnParticle(Particle.CLOUD, chestT.toLocation(world).add(0, 0.6, 0), 1, 0.1, 0.1, 0.1, 0.01);

                for (int i = 0; i < SPIKES; i++) {
                    int at = 8 + i * 4;
                    if (t == at) spawnSpike(i);
                    if (t == at + 1) growSpike(i);
                }
                if (t == prisonStart) spawnPrison();
                if (t == prisonStart + 1) growPrison();

                if (t % 8 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 4f, 0.5f + (float) u);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_PLAYER_HURT_FREEZE, 3f, 0.7f);
                }
                if (t == build / 2) {
                    Bukkit.broadcast(plugin.msg("freeze-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "freeze");
                }
                if (t == build - 1) shatter();
            }

            private void shatter() {
                Player victim = s.target();
                if (victim != null) {
                    victim.setFreezeTicks(0);
                    manager.hideTarget(victim);
                }
                if (prison != null && prison.isValid()) prison.remove();
                for (BlockDisplay d : spikes) {
                    if (d != null && d.isValid()) d.remove();
                }

                Location mid = chestT.toLocation(world);
                world.spawnParticle(Particle.BLOCK, mid, 300, 0.8, 1, 0.8, 0.4, iceData);
                world.spawnParticle(Particle.BLOCK, mid, 120, 2, 1.2, 2, 0.5, Material.BLUE_ICE.createBlockData());
                world.spawnParticle(Particle.SNOWFLAKE, mid, 200, 0.5, 0.8, 0.5, 0.35);
                world.spawnParticle(Particle.CLOUD, mid, 60, 1, 1, 1, 0.15);
                world.spawnParticle(Particle.END_ROD, mid, 60, 0.5, 0.8, 0.5, 0.5);
                world.spawnParticle(Particle.FLASH, mid, 1, 0, 0, 0, 0, Color.fromRGB(190, 230, 255));

                CinematicUtil.sound(world, chestT, Sound.BLOCK_GLASS_BREAK, 10f, 0.7f);
                CinematicUtil.sound(world, chestT, Sound.BLOCK_GLASS_BREAK, 10f, 1.1f);
                CinematicUtil.sound(world, chestT, Sound.BLOCK_AMETHYST_BLOCK_BREAK, 8f, 0.8f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_PLAYER_HURT_FREEZE, 8f, 1.4f);

                Bukkit.broadcast(plugin.msg("freeze-executed", tags));
            }

            private void after(int k) {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                Location base = tgt.toLocation(world);
                if (k < SHOCK_TICKS) {
                    double radius = 1 + k * 1.2;
                    for (int i = 0; i < 30; i++) {
                        double a = 2 * Math.PI * i / 30;
                        Location p = base.clone().add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.SNOWFLAKE, p, 1, 0, 0.15, 0, 0.02);
                        world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, ice);
                    }
                }
                world.spawnParticle(Particle.SNOWFLAKE, base.clone().add(0, 3, 0), 6, 4, 2, 4, 0.01);
                if (k % 10 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 3f, 1.6f);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
