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

public final class AnvilCutscene implements Cutscene {

    private static final int DEFAULT_INTRO = 50;
    private static final int MIN_INTRO = 30;
    private static final int FALL_TICKS = 24;
    private static final int SHOCK_TICKS = 14;
    private static final double DROP_HEIGHT = 38;
    private static final float SIZE = 2.4f;

    private final BanCutscenesPlugin plugin;

    public AnvilCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "anvil";
    }

    @Override
    public int order() {
        return 7;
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

        final int intro = s.durationTicks() > 0
                ? Math.max(MIN_INTRO, s.durationTicks() - FALL_TICKS - 20)
                : DEFAULT_INTRO;
        final int fallEnd = intro + FALL_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("anvil.aftermath-ticks", 50));
        final int endTick = fallEnd + SHOCK_TICKS + aftermath;

        Material floorMat = world.getBlockAt(tgt.getBlockX(), (int) Math.floor(tgt.getY() - 0.1),
                tgt.getBlockZ()).getType();
        final BlockData debris = (floorMat.isAir() ? Material.DIRT : floorMat).createBlockData();

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("anvil-intro", tags));

        s.setTask(new BukkitRunnable() {
            int t = 0;
            BlockDisplay anvil;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < intro) {
                    warn();
                } else if (t < fallEnd) {
                    fall(t - intro);
                } else if (t < endTick) {
                    after(t - fallEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void warn() {
                double u = t / (double) intro;
                double radius = 0.6 + 2.0 * u;
                Particle.DustOptions red = new Particle.DustOptions(Color.RED, 1.3f);
                Location ground = tgt.toLocation(world);
                for (int i = 0; i < 28; i++) {
                    double a = 2 * Math.PI * i / 28;
                    world.spawnParticle(Particle.DUST, ground.clone().add(Math.cos(a) * radius, 0.1, Math.sin(a) * radius),
                            1, 0, 0, 0, 0, red);
                }
                if (t % 10 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_NOTE_BLOCK_BASS, 4f, 0.5f + (float) u * 1.2f);
                }
                if (t == intro / 2) {
                    Bukkit.broadcast(plugin.msg("anvil-sentence", tags));
                }
            }

            private void fall(int f) {
                if (f == 0) {
                    Location spawn = tgt.clone().add(new Vector(0, DROP_HEIGHT, 0)).toLocation(world);
                    anvil = world.spawn(spawn, BlockDisplay.class, d -> {
                        d.setBlock(Material.ANVIL.createBlockData());
                        d.setTransformation(new Transformation(new Vector3f(-SIZE / 2, 0, -SIZE / 2),
                                new Quaternionf(), new Vector3f(SIZE, SIZE, SIZE), new Quaternionf()));
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setPersistent(false);
                        d.setTeleportDuration(1);
                        d.setViewRange(6f);
                    });
                    s.track(anvil);
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_ANVIL_FALL, 8f, 0.6f);
                    CinematicUtil.titleAll(plugin, s, "anvil");
                }
                double u = Math.min(1, (f + 1) / (double) FALL_TICKS);
                double y = tgt.getY() + DROP_HEIGHT * (1 - u * u);
                if (anvil != null && anvil.isValid()) {
                    anvil.teleport(new Location(world, tgt.getX(), y, tgt.getZ()));
                }
                world.spawnParticle(Particle.CLOUD, new Location(world, tgt.getX(), y + SIZE, tgt.getZ()), 3, 0.6, 0.2, 0.6, 0.01);
                if (f % 4 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_PHANTOM_SWOOP, 4f, 1.5f - (float) u);
                }
                if (f == FALL_TICKS - 1) impact();
            }

            private void impact() {
                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);
                if (anvil != null && anvil.isValid()) {
                    anvil.setBlock(Material.DAMAGED_ANVIL.createBlockData());
                }

                Location ground = tgt.toLocation(world);
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.4, 0), 200, 2, 0.4, 2, 0.5, debris);
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.6, 0), 80, 1.4, 0.4, 1.4, 0.5,
                        Material.ANVIL.createBlockData());
                world.spawnParticle(Particle.CLOUD, ground.clone().add(0, 0.5, 0), 70, 1.8, 0.3, 1.8, 0.2);
                world.spawnParticle(Particle.CRIT, ground.clone().add(0, 1, 0), 60, 1.2, 0.8, 1.2, 0.6);
                world.spawnParticle(Particle.EXPLOSION, ground.clone().add(0, 0.5, 0), 3, 1, 0.2, 1, 0);

                CinematicUtil.sound(world, chestT, Sound.BLOCK_ANVIL_LAND, 10f, 0.6f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_IRON_GOLEM_DAMAGE, 8f, 0.5f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.8f);

                Bukkit.broadcast(plugin.msg("anvil-executed", tags));
            }

            private void after(int k) {
                if (k < SHOCK_TICKS) {
                    double radius = 1.5 + k * 1.1;
                    Location ground = tgt.toLocation(world);
                    for (int i = 0; i < 30; i++) {
                        double a = 2 * Math.PI * i / 30;
                        Location p = ground.clone().add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.CLOUD, p, 1, 0, 0.15, 0, 0.02);
                        if (k % 2 == 0) world.spawnParticle(Particle.BLOCK, p, 2, 0.1, 0.1, 0.1, 0, debris);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
