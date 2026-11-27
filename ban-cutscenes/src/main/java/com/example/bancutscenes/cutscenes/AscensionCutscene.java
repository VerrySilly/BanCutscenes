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

public final class AscensionCutscene implements Cutscene {

    private static final int DEFAULT_RISE = 80;
    private static final int MIN_RISE = 50;
    private static final int ASCEND_TICKS = 40;
    private static final int SHOCK_TICKS = 18;
    private static final double LIFT = 26;

    private final BanCutscenesPlugin plugin;

    public AscensionCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "ascension";
    }

    @Override
    public int order() {
        return 8;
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

        final int rise = s.durationTicks() > 0
                ? Math.max(MIN_RISE, s.durationTicks() - ASCEND_TICKS - 20)
                : DEFAULT_RISE;
        final int ascendEnd = rise + ASCEND_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("ascension.aftermath-ticks", 50));
        final int endTick = ascendEnd + SHOCK_TICKS + aftermath;
        final float yawStart = tl.getYaw();

        final Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 215, 90), 1.2f);
        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("ascension-intro", tags));
        CinematicUtil.sound(world, chestT, Sound.BLOCK_BEACON_ACTIVATE, 6f, 1f);
        CinematicUtil.sound(world, chestT, Sound.BLOCK_BELL_RESONATE, 6f, 0.8f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            Mannequin angel;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < rise) {
                    charge();
                } else if (t < ascendEnd) {
                    ascend(t - rise);
                } else if (t < endTick) {
                    after(t - ascendEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void beam(double intensity) {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                int count = 1 + (int) (intensity * 3);
                for (double y = 0; y < 34; y += 1.2) {
                    for (int i = 0; i < count; i++) {
                        Location p = new Location(world,
                                tgt.getX() + rnd.nextDouble(-0.25, 0.25) * (1 + intensity),
                                tgt.getY() + y,
                                tgt.getZ() + rnd.nextDouble(-0.25, 0.25) * (1 + intensity));
                        world.spawnParticle(Particle.END_ROD, p, 1, 0, 0, 0, 0);
                    }
                }
            }

            private void helix(double radius) {
                Location base = tgt.toLocation(world);
                double shift = (t * 0.25) % 0.5;
                for (int strand = 0; strand < 2; strand++) {
                    for (int i = 0; i < 28; i++) {
                        double y = i * 0.5 + shift;
                        double a = y * 1.2 + t * 0.15 + strand * Math.PI;
                        Location p = base.clone().add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                        if (strand == 0) {
                            world.spawnParticle(Particle.END_ROD, p, 1, 0, 0, 0, 0);
                        } else {
                            world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, gold);
                        }
                    }
                }
            }

            private void rune(double radius) {
                Location base = tgt.toLocation(world);
                for (int i = 0; i < 36; i++) {
                    double a = t * 0.05 + i * (Math.PI * 2 / 36);
                    Location p = base.clone().add(Math.cos(a) * radius, 0.15, Math.sin(a) * radius);
                    world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, gold);
                    if (i % 6 == 0) world.spawnParticle(Particle.ENCHANT, p.clone().add(0, 0.4, 0), 2, 0.1, 0.1, 0.1, 0);
                }
            }

            private void halo(double y) {
                Location c = new Location(world, tgt.getX(), tgt.getY() + y, tgt.getZ());
                for (int i = 0; i < 20; i++) {
                    double a = i * (Math.PI * 2 / 20) + t * 0.1;
                    world.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * 0.5, 0, Math.sin(a) * 0.5),
                            1, 0, 0, 0, 0, gold);
                }
            }

            private void charge() {
                double u = t / (double) rise;
                beam(u);
                helix(1.5 - 0.6 * u);
                rune(2.6);
                halo(2.4 + u * 0.3);
                if (t % 6 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 4f, 0.5f + (float) u * 1.5f);
                }
                if (t == rise / 2) {
                    Bukkit.broadcast(plugin.msg("ascension-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "ascension");
                }
            }

            private void ascend(int f) {
                if (f == 0) {
                    Player victim = s.target();
                    if (victim != null) manager.hideTarget(victim);
                    Location at = tgt.toLocation(world);
                    at.setYaw(yawStart);
                    angel = spawnDouble(world, at, victimName);
                    s.track(angel);
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_BEACON_POWER_SELECT, 6f, 1.2f);
                }
                double u = Math.min(1, (f + 1) / (double) ASCEND_TICKS);
                double lift = LIFT * Math.pow(u, 2.2);

                if (angel != null && angel.isValid()) {
                    Location pos = new Location(world, tgt.getX(), tgt.getY() + lift, tgt.getZ());
                    pos.setYaw(yawStart + f * 9f);
                    angel.teleport(pos);
                    world.spawnParticle(Particle.END_ROD, pos.clone().add(0, 1, 0), 6, 0.3, 0.6, 0.3, 0.02);
                    world.spawnParticle(Particle.DUST, pos.clone().add(0, 1, 0), 6, 0.4, 0.7, 0.4, 0, gold);
                }

                beam(1.0);
                helix(0.9);
                rune(2.6 + u * 1.5);
                if (f % 3 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 4f, 1.4f + (float) u * 0.6f);
                }
                if (f == ASCEND_TICKS - 1) burst();
            }

            private void burst() {
                Location top = new Location(world, tgt.getX(), tgt.getY() + LIFT + 1, tgt.getZ());
                if (angel != null && angel.isValid()) angel.remove();

                world.spawnParticle(Particle.FLASH, top, 1, 0, 0, 0, 0, Color.WHITE);
                world.spawnParticle(Particle.END_ROD, top, 400, 0.3, 0.3, 0.3, 1.2);
                world.spawnParticle(Particle.FIREWORK, top, 150, 0.3, 0.3, 0.3, 0.6);
                world.spawnParticle(Particle.CHERRY_LEAVES, top, 80, 3, 3, 3, 0.1);

                CinematicUtil.sound(world, chestT, Sound.ENTITY_PLAYER_LEVELUP, 8f, 0.7f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 8f, 1f);
                CinematicUtil.sound(world, chestT, Sound.BLOCK_BELL_RESONATE, 8f, 0.6f);
                CinematicUtil.sound(world, chestT, Sound.BLOCK_BEACON_DEACTIVATE, 6f, 1.2f);

                Bukkit.broadcast(plugin.msg("ascension-executed", tags));
            }

            private void after(int k) {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                double topY = tgt.getY() + LIFT;
                for (int i = 0; i < 12; i++) {
                    Location p = new Location(world, tgt.getX() + rnd.nextDouble(-6, 6),
                            topY - rnd.nextDouble(0, 8), tgt.getZ() + rnd.nextDouble(-6, 6));
                    world.spawnParticle(Particle.END_ROD, p, 0, 0, -1, 0, 0.06);
                }
                world.spawnParticle(Particle.CHERRY_LEAVES,
                        new Location(world, tgt.getX(), topY - 2, tgt.getZ()), 3, 5, 3, 5, 0);

                if (k < SHOCK_TICKS) {
                    double radius = 1 + k * 1.5;
                    Location c = new Location(world, tgt.getX(), topY + 1, tgt.getZ());
                    for (int i = 0; i < 40; i++) {
                        double a = 2 * Math.PI * i / 40;
                        world.spawnParticle(Particle.DUST, c.clone().add(Math.cos(a) * radius, 0, Math.sin(a) * radius),
                                1, 0, 0, 0, 0, gold);
                    }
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
