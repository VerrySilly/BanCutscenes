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

public final class WardenCutscene implements Cutscene {

    private static final int DEFAULT_EMERGE = 70;
    private static final int MIN_EMERGE = 36;
    private static final int ROAR_TICKS = 34;
    private static final int CHARGE_TICKS = 36;
    private static final int SHOCK_TICKS = 16;

    private final BanCutscenesPlugin plugin;

    public WardenCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "warden";
    }

    @Override
    public int order() {
        return 5;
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

        Vector dirTmp = new Vector(0, 0, 1);
        if (executor.getWorld().equals(world)) {
            Vector d = tgt.clone().subtract(executor.getLocation().toVector()).setY(0);
            if (d.lengthSquared() > 1) dirTmp = d.normalize();
        }
        final Vector dir = dirTmp;

        CinematicUtil.holdActors(s);
        CinematicUtil.darkSky(s, false);

        Vector flat = tgt.clone().add(dir.clone().multiply(9));
        double wardenY = CinematicUtil.groundY(world, flat.getX(), tgt.getY(), flat.getZ(), tgt.getY());
        final Vector wpos = new Vector(flat.getX(), wardenY, flat.getZ());
        final Vector head = wpos.clone().add(new Vector(0, 2.3, 0));
        final float yaw = CinematicUtil.yaw(dir.clone().multiply(-1));

        final int emerge = s.durationTicks() > 0
                ? Math.max(MIN_EMERGE, s.durationTicks() - ROAR_TICKS - CHARGE_TICKS)
                : DEFAULT_EMERGE;
        final int roarEnd = emerge + ROAR_TICKS;
        final int chargeEnd = roarEnd + CHARGE_TICKS;
        final int aftermath = Math.max(30, plugin.getConfig().getInt("warden.aftermath-ticks", 70));
        final int endTick = chargeEnd + aftermath;

        Material floorMat = world.getBlockAt((int) Math.floor(wpos.getX()), (int) Math.floor(wpos.getY() - 0.1),
                (int) Math.floor(wpos.getZ())).getType();
        final BlockData debris = (floorMat.isAir() ? Material.DEEPSLATE : floorMat).createBlockData();

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("warden-intro", tags));

        s.setTask(new BukkitRunnable() {
            int t = 0;
            Warden warden;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < emerge) {
                    emerge(t);
                } else if (t < roarEnd) {
                    roar(t - emerge);
                } else if (t < chargeEnd) {
                    charge(t - roarEnd);
                } else if (t < endTick) {
                    after(t - chargeEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void pose(Pose pose, boolean fixed) {
                if (warden != null && warden.isValid()) warden.setPose(pose, fixed);
            }

            private void emerge(int f) {
                Location ground = wpos.toLocation(world);
                if (f == 0) {
                    Location spawnLoc = ground.clone();
                    spawnLoc.setYaw(yaw);
                    warden = world.spawn(spawnLoc, Warden.class, w -> {
                        w.setAI(false);
                        w.setSilent(true);
                        w.setInvulnerable(true);
                        w.setPersistent(false);
                        w.setRemoveWhenFarAway(false);
                        w.setPose(Pose.EMERGING, true);
                    });
                    s.track(warden);
                    CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_EMERGE, 6f, 1f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_EMERGE, 4f, 0.8f);
                }
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.2, 0), 8, 1.2, 0.1, 1.2, 0.1, debris);
                if (f % 12 == 0) {
                    CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_TENDRIL_CLICKS, 4f, 1f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 3f, 0.8f);
                }
                if (f == emerge - 1) {
                    CinematicUtil.sound(world, wpos, Sound.BLOCK_SCULK_SHRIEKER_SHRIEK, 5f, 0.7f);
                }
            }

            private void roar(int f) {
                if (f == 0) {
                    pose(Pose.ROARING, true);
                    CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_ROAR, 8f, 1f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_ROAR, 5f, 1f);
                    Bukkit.broadcast(plugin.msg("warden-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "warden");
                }
                world.spawnParticle(Particle.SCULK_SOUL, head.toLocation(world), 2, 0.6, 0.6, 0.6, 0.02);
            }

            private void charge(int f) {
                if (f == 0) {
                    pose(Pose.STANDING, false);
                    CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_SONIC_CHARGE, 8f, 1f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_SONIC_CHARGE, 6f, 1f);
                }
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                for (int i = 0; i < 3; i++) {
                    Location p = head.toLocation(world).add(
                            rnd.nextDouble(-2, 2), rnd.nextDouble(-1.5, 1.5), rnd.nextDouble(-2, 2));
                    world.spawnParticle(Particle.SCULK_SOUL, p, 1, 0, 0, 0, 0.02);
                }
                world.spawnParticle(Particle.SOUL, head.toLocation(world), 2, 0.4, 0.4, 0.4, 0.01);
                if (f % 10 == 0) {
                    CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_HEARTBEAT, 4f, 0.7f);
                }
                if (f == CHARGE_TICKS - 1) boom();
            }

            private void boom() {
                Vector from = head.clone().add(dir.clone().multiply(-0.6));
                Vector delta = chestT.clone().subtract(from);
                double len = delta.length();
                Vector step = delta.clone().normalize();
                for (double d = 0; d < len; d += 1.0) {
                    Vector p = from.clone().add(step.clone().multiply(d));
                    world.spawnParticle(Particle.SONIC_BOOM, p.toLocation(world), 1, 0, 0, 0, 0);
                }

                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);

                Location mid = chestT.toLocation(world);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, mid, 2, 0.8, 0.5, 0.8, 0);
                world.spawnParticle(Particle.SCULK_SOUL, mid, 100, 1.2, 1.2, 1.2, 0.15);
                world.spawnParticle(Particle.SONIC_BOOM, mid, 1, 0, 0, 0, 0);
                world.spawnParticle(Particle.BLOCK, tgt.toLocation(world).add(0, 0.3, 0), 100, 1.5, 0.4, 1.5, 0.3,
                        Material.DEEPSLATE.createBlockData());

                CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_SONIC_BOOM, 10f, 1f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_SONIC_BOOM, 10f, 1f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.7f);

                Bukkit.broadcast(plugin.msg("warden-executed", tags));
            }

            private void after(int k) {
                if (k == 6) {
                    pose(Pose.DIGGING, true);
                    CinematicUtil.sound(world, wpos, Sound.ENTITY_WARDEN_DIG, 5f, 1f);
                }
                if (k < SHOCK_TICKS) {
                    double radius = 1 + k * 1.2;
                    for (int i = 0; i < 28; i++) {
                        double a = 2 * Math.PI * i / 28;
                        Location p = tgt.toLocation(world).add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.SCULK_SOUL, p, 1, 0, 0.2, 0, 0.02);
                    }
                }
                if (k >= 6) {
                    world.spawnParticle(Particle.BLOCK, wpos.toLocation(world).add(0, 0.2, 0), 8, 1.2, 0.1, 1.2, 0.1, debris);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
