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

public final class FireworksCutscene implements Cutscene {

    private static final int ROCKETS = 8;
    private static final int ROCKET_GAP = 5;
    private static final int DEFAULT_BUILD = 64;
    private static final int MIN_BUILD = 50;

    private static final Color[] PALETTE = {
            Color.RED, Color.ORANGE, Color.YELLOW, Color.LIME, Color.AQUA, Color.FUCHSIA, Color.WHITE,
            Color.fromRGB(255, 105, 180), Color.fromRGB(120, 200, 255)
    };
    private static final FireworkEffect.Type[] TYPES = {
            FireworkEffect.Type.BALL, FireworkEffect.Type.BALL_LARGE, FireworkEffect.Type.STAR,
            FireworkEffect.Type.BURST
    };

    private final BanCutscenesPlugin plugin;

    public FireworksCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "fireworks";
    }

    @Override
    public String displayName() {
        return "Grand Finale";
    }

    @Override
    public int order() {
        return 10;
    }

    @Override
    public String validate(Player executor, Player target) {
        return null;
    }

    private static FireworkEffect effect(FireworkEffect.Type type) {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Color a = PALETTE[rnd.nextInt(PALETTE.length)];
        Color b = PALETTE[rnd.nextInt(PALETTE.length)];
        Color c = PALETTE[rnd.nextInt(PALETTE.length)];
        return FireworkEffect.builder().with(type).withColor(a, b).withFade(c)
                .trail(true).flicker(rnd.nextBoolean()).build();
    }

    private static FireworkEffect.Type randomType() {
        return TYPES[ThreadLocalRandom.current().nextInt(TYPES.length)];
    }

    private static void rocket(World world, Location at, FireworkEffect fx) {
        world.spawn(at, Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.clearEffects();
            meta.addEffect(fx);
            meta.setPower(2);
            fw.setFireworkMeta(meta);
        });
    }

    private static void burst(World world, Location at, FireworkEffect fx) {
        Firework f = world.spawn(at, Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.clearEffects();
            meta.addEffect(fx);
            meta.setPower(0);
            fw.setFireworkMeta(meta);
        });
        f.detonate();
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

        final int build = s.durationTicks() > 0
                ? Math.max(MIN_BUILD, s.durationTicks() - 20)
                : DEFAULT_BUILD;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("fireworks.aftermath-ticks", 50));
        final int endTick = build + aftermath;

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("fireworks-intro", tags));

        s.setTask(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < build) {
                    launch();
                } else if (t < endTick) {
                    after(t - build);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void launch() {
                int index = t / ROCKET_GAP;
                if (t % ROCKET_GAP == 0 && index < ROCKETS) {
                    double a = index * (Math.PI * 2 / ROCKETS);
                    Location at = tgt.toLocation(world).add(Math.cos(a) * 3.5, 0.2, Math.sin(a) * 3.5);
                    rocket(world, at, effect(randomType()));
                    world.spawnParticle(Particle.FIREWORK, at, 20, 0.2, 0.1, 0.2, 0.08);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 5f, 1f);
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_NOTE_BLOCK_PLING, 4f, 0.6f + index * 0.1f);
                }

                double u = t / (double) build;
                double radius = 3.5 - 1.5 * u;
                for (int i = 0; i < 20; i++) {
                    double a = t * 0.2 + i * (Math.PI * 2 / 20);
                    world.spawnParticle(Particle.END_ROD,
                            tgt.toLocation(world).add(Math.cos(a) * radius, 0.2 + (i % 4) * 0.5, Math.sin(a) * radius),
                            1, 0, 0, 0, 0);
                }
                world.spawnParticle(Particle.FIREWORK, chestT.toLocation(world), 3, 0.5, 0.8, 0.5, 0.02);

                if (t == build / 2) {
                    Bukkit.broadcast(plugin.msg("fireworks-sentence", tags));
                    CinematicUtil.titleAll(plugin, s, "fireworks");
                }
            }

            private void finale() {
                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);

                Location center = tgt.toLocation(world).add(0, 9, 0);
                FireworkEffect big = FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE)
                        .withColor(Color.RED, Color.ORANGE, Color.YELLOW, Color.WHITE)
                        .withFade(Color.FUCHSIA, Color.AQUA).trail(true).flicker(true).build();
                burst(world, center, big);
                burst(world, tgt.toLocation(world).add(0, 1.2, 0), effect(FireworkEffect.Type.STAR));

                FireworkEffect.Type[] ring = {FireworkEffect.Type.CREEPER, FireworkEffect.Type.STAR,
                        FireworkEffect.Type.BALL_LARGE, FireworkEffect.Type.BURST,
                        FireworkEffect.Type.CREEPER, FireworkEffect.Type.STAR};
                for (int i = 0; i < ring.length; i++) {
                    double a = i * (Math.PI * 2 / ring.length);
                    burst(world, tgt.toLocation(world).add(Math.cos(a) * 4.5, 3 + (i % 3) * 2.5, Math.sin(a) * 4.5),
                            effect(ring[i]));
                }

                CinematicUtil.sound(world, chestT, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 10f, 0.9f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 10f, 1f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_PLAYER_LEVELUP, 6f, 1.2f);

                Bukkit.broadcast(plugin.msg("fireworks-executed", tags));
            }

            private void after(int k) {
                if (k == 0) finale();
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                if (k > 0 && k < 40 && k % 8 == 0) {
                    Location at = tgt.toLocation(world).add(rnd.nextDouble(-6, 6), rnd.nextDouble(5, 12), rnd.nextDouble(-6, 6));
                    burst(world, at, effect(randomType()));
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 6f, 1f);
                }
                for (int i = 0; i < 8; i++) {
                    Location p = new Location(world, tgt.getX() + rnd.nextDouble(-6, 6),
                            tgt.getY() + rnd.nextDouble(6, 14), tgt.getZ() + rnd.nextDouble(-6, 6));
                    world.spawnParticle(Particle.END_ROD, p, 0, 0, -1, 0, 0.05);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
