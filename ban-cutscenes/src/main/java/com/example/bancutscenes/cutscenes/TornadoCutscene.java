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

public final class TornadoCutscene implements Cutscene {

    private static final int DEFAULT_GATHER = 60;
    private static final int MIN_GATHER = 36;
    private static final int CARRY_TICKS = 44;
    private static final int FLING_TICKS = 12;
    private static final double HEIGHT = 18;

    private final BanCutscenesPlugin plugin;

    public TornadoCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "tornado";
    }

    @Override
    public int order() {
        return 9;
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

        Vector dirTmp = new Vector(0, 0, 1);
        if (executor.getWorld().equals(world)) {
            Vector d = tgt.clone().subtract(executor.getLocation().toVector()).setY(0);
            if (d.lengthSquared() > 1) dirTmp = d.normalize();
        }
        final Vector dir = dirTmp;

        CinematicUtil.holdActors(s);
        CinematicUtil.darkSky(s, true);

        final int gather = s.durationTicks() > 0
                ? Math.max(MIN_GATHER, s.durationTicks() - CARRY_TICKS - FLING_TICKS - 12)
                : DEFAULT_GATHER;
        final int carryEnd = gather + CARRY_TICKS;
        final int flingEnd = carryEnd + FLING_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("tornado.aftermath-ticks", 40));
        final int endTick = flingEnd + aftermath;
        final float yawStart = tl.getYaw();

        Material floorMat = world.getBlockAt(tgt.getBlockX(), (int) Math.floor(tgt.getY() - 0.1),
                tgt.getBlockZ()).getType();
        final BlockData debris = (floorMat.isAir() ? Material.DIRT : floorMat).createBlockData();

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("tornado-intro", tags));
        CinematicUtil.sound(world, chestT, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 6f, 0.5f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            Mannequin victim;
            Vector flingStart = tgt.clone();

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < gather) {
                    gather();
                } else if (t < carryEnd) {
                    carry(t - gather);
                } else if (t < flingEnd) {
                    fling(t - carryEnd);
                } else if (t < endTick) {
                    after(t - flingEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void funnel(double fill, double widen) {
                Location base = tgt.toLocation(world);
                for (double y = 0; y < fill; y += 0.8) {
                    double r = 0.5 + y * 0.3 * widen;
                    double speed = 0.45 + (HEIGHT - y) * 0.015;
                    for (int k = 0; k < 6; k++) {
                        double a = t * speed + k * (Math.PI * 2 / 6) + y * 0.45;
                        Location p = base.clone().add(Math.cos(a) * r, y, Math.sin(a) * r);
                        world.spawnParticle(Particle.CLOUD, p, 1, 0.08, 0.08, 0.08, 0.01);
                        if (k == 0) world.spawnParticle(Particle.BLOCK, p, 1, 0.1, 0.1, 0.1, 0, debris);
                        if (k == 3 && y > 6) world.spawnParticle(Particle.LARGE_SMOKE, p, 1, 0.1, 0.1, 0.1, 0.01);
                    }
                }
                world.spawnParticle(Particle.BLOCK, base.clone().add(0, 0.3, 0), 6, 2, 0.2, 2, 0.3, debris);
            }

            private void gather() {
                double u = (t + 1) / (double) gather;
                funnel(HEIGHT * CinematicUtil.ease(Math.min(1, u)), 1);
                if (t % 6 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ITEM_ELYTRA_FLYING, 4f, 0.5f);
                }
                if (t % 20 == 10) {
                    double a = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
                    world.strikeLightningEffect(tgt.toLocation(world).add(Math.cos(a) * 6, 0, Math.sin(a) * 6));
                }
                if (t == gather / 2) {
                    Bukkit.broadcast(plugin.msg("tornado-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "tornado");
                }
            }

            private void carry(int c) {
                if (c == 0) {
                    Player who = s.target();
                    if (who != null) manager.hideTarget(who);
                    Location at = tgt.toLocation(world);
                    at.setYaw(yawStart);
                    victim = spawnDouble(world, at, victimName);
                    s.track(victim);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_BREEZE_WIND_BURST, 6f, 0.8f);
                }
                double u = Math.min(1, (c + 1) / (double) CARRY_TICKS);
                double y = HEIGHT * 0.85 * CinematicUtil.ease(u);
                double radius = 0.3 + y * 0.12;
                double a = t * 0.5;
                Vector pos = tgt.clone().add(new Vector(Math.cos(a) * radius, y, Math.sin(a) * radius));
                flingStart = pos.clone();
                moveVictim(pos, t * 30f);

                funnel(HEIGHT, 1);
                if (c % 5 == 0) {
                    CinematicUtil.sound(world, pos, Sound.ITEM_ELYTRA_FLYING, 4f, 0.6f);
                }
            }

            private void moveVictim(Vector pos, float yaw) {
                if (victim == null || !victim.isValid()) return;
                Location loc = pos.toLocation(world);
                loc.setYaw(yaw);
                victim.teleport(loc);
            }

            private void fling(int f) {
                if (f == 0) {
                    CinematicUtil.sound(world, flingStart, Sound.ENTITY_BREEZE_WIND_BURST, 8f, 0.6f);
                    world.spawnParticle(Particle.GUST_EMITTER_LARGE, flingStart.toLocation(world), 2, 0.5, 0.5, 0.5, 0);
                }
                double n = f + 1;
                Vector pos = flingStart.clone()
                        .add(dir.clone().multiply(n * n * 0.9))
                        .add(new Vector(0, n * 1.1, 0));
                moveVictim(pos, t * 40f);
                Location pl = pos.toLocation(world);
                world.spawnParticle(Particle.FIREWORK, pl, 5, 0.2, 0.2, 0.2, 0.03);
                world.spawnParticle(Particle.CLOUD, pl, 4, 0.3, 0.3, 0.3, 0.02);
                funnel(HEIGHT, 1);

                if (f == FLING_TICKS - 1) {
                    if (victim != null && victim.isValid()) victim.remove();
                    world.spawnParticle(Particle.FLASH, pl, 1, 0, 0, 0, 0, Color.WHITE);
                    world.spawnParticle(Particle.FIREWORK, pl, 100, 0.2, 0.2, 0.2, 0.5);
                    world.spawnParticle(Particle.END_ROD, pl, 80, 0.2, 0.2, 0.2, 0.4);
                    CinematicUtil.sound(world, pos, Sound.ENTITY_FIREWORK_ROCKET_BLAST_FAR, 10f, 1f);
                    CinematicUtil.sound(world, pos, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE_FAR, 10f, 1f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 6f, 0.8f);
                    Bukkit.broadcast(plugin.msg("tornado-executed", tags));
                }
            }

            private void after(int k) {
                double u = k / (double) aftermath;
                double fill = HEIGHT * (1 - u);
                if (fill > 1) funnel(fill, Math.max(0.2, 1 - u));
                if (k % 8 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ITEM_ELYTRA_FLYING, 3f, 0.4f);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }

    private static Mannequin spawnDouble(World world, Location at, String name) {
        return world.spawn(at, Mannequin.class, m -> {
            m.setProfile(ResolvableProfile.resolvableProfile().name(name).build());
            m.setDescription(Component.text(name, NamedTextColor.WHITE));
            m.setImmovable(true);
            m.setGravity(false);
            m.setInvulnerable(true);
            m.setSilent(true);
            m.setPersistent(false);
        });
    }
}
