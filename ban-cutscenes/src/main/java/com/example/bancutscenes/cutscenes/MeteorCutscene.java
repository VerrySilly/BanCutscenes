package com.example.bancutscenes.cutscenes;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.CinematicUtil;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.WeatherType;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class MeteorCutscene implements Cutscene {

    private static final int DEFAULT_INTRO = 70;
    private static final int MIN_INTRO = 30;
    private static final int FALL_TICKS = 60;
    private static final int SHOCK_TICKS = 18;

    private final BanCutscenesPlugin plugin;

    public MeteorCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "meteor";
    }

    @Override
    public int order() {
        return 2;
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

        Vector dirTmp = new Vector(0, 0, 1);
        if (executor.getWorld().equals(world)) {
            Vector d = tgt.clone().subtract(executor.getLocation().toVector()).setY(0);
            if (d.lengthSquared() > 1) dirTmp = d.normalize();
        }
        final Vector dir = dirTmp;
        final Vector r = CinematicUtil.right(dir);

        Location el = executor.getLocation();
        double exX = el.getX();
        double exY = el.getY();
        double exZ = el.getZ();
        CinematicUtil.holdActors(s);

        for (Player v : Bukkit.getOnlinePlayers()) {
            v.setPlayerTime(18000, false);
            v.setPlayerWeather(WeatherType.DOWNFALL);
        }
        s.onFinish(() -> {
            for (Player v : Bukkit.getOnlinePlayers()) {
                v.resetPlayerTime();
                v.resetPlayerWeather();
            }
        });

        final Vector eyeE = new Vector(exX, exY + 1.62, exZ);
        final Vector chestT = tgt.clone().add(new Vector(0, 1.1, 0));
        final Vector start = chestT.clone().add(dir.clone().multiply(-38)).add(r.clone().multiply(22)).add(new Vector(0, 85, 0));

        final int intro = s.durationTicks() > 0
                ? Math.max(MIN_INTRO, s.durationTicks() - FALL_TICKS - 30)
                : DEFAULT_INTRO;
        final int fallEnd = intro + FALL_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("meteor.aftermath-ticks", 50));
        final int endTick = fallEnd + SHOCK_TICKS + aftermath;
        final boolean lightning = plugin.getConfig().getBoolean("meteor.lightning", true);

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("meteor-intro", tags));
        CinematicUtil.sound(world, eyeE, Sound.ENTITY_ENDER_DRAGON_GROWL, 4f, 0.5f);
        CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_GROWL, 4f, 0.5f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            BlockDisplay meteor;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < intro) {
                    cast();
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

            private void cast() {
                if (t == intro / 2) {
                    Bukkit.broadcast(plugin.msg("meteor-sentence", tags));
                    CinematicUtil.sound(world, eyeE, Sound.ENTITY_WARDEN_SONIC_CHARGE, 4f, 0.6f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_SONIC_CHARGE, 4f, 0.6f);
                }
                if (t % 8 == 0) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                }
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, eyeE.toLocation(world).add(0, 0.4, 0), 4, 0.5, 0.4, 0.5, 0.02);

                world.spawnParticle(Particle.FLAME, chestT.toLocation(world).add(0, 18, 0), 12, 4, 2, 4, 0.01);
                if (t % 10 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 3f, 0.8f);
                }
                if (t % 4 == 0) {
                    world.spawnParticle(Particle.ASH, tgt.toLocation(world).add(0, 1.5, 0), 8, 2, 1.5, 2, 0);
                }
            }

            private void fall(int f) {
                double u = (f + 1) / (double) FALL_TICKS;
                Vector mpos = CinematicUtil.lerp(start, chestT, Math.pow(Math.min(1, u), 1.8));

                if (f == 0) {
                    spawnMeteor(mpos);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.5f);
                    CinematicUtil.titleAll(plugin, s, "meteor");
                }
                moveMeteor(mpos, f);

                Location ml = mpos.toLocation(world);
                world.spawnParticle(Particle.FLAME, ml, 25, 1.0, 1.0, 1.0, 0.05);
                world.spawnParticle(Particle.LARGE_SMOKE, ml, 15, 1.2, 1.2, 1.2, 0.02);
                world.spawnParticle(Particle.LAVA, ml, 4, 1.0, 1.0, 1.0, 0);
                if (f % 4 == 0) {
                    CinematicUtil.sound(world, mpos, Sound.ENTITY_BLAZE_SHOOT, 4f, 0.5f + (float) u * 0.5f);
                    CinematicUtil.sound(world, chestT, Sound.ITEM_ELYTRA_FLYING, 3f, 0.7f);
                }

                if (f == FALL_TICKS - 1) impact();
            }

            private void spawnMeteor(Vector at) {
                meteor = world.spawn(at.toLocation(world), BlockDisplay.class, d -> {
                    d.setBlock(Material.MAGMA_BLOCK.createBlockData());
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.setTeleportDuration(1);
                    d.setViewRange(4f);
                });
                s.track(meteor);
            }

            private void moveMeteor(Vector pos, int f) {
                if (meteor == null || !meteor.isValid()) return;
                float size = 5f;
                Quaternionf q = new Quaternionf().rotateXYZ(f * 0.11f, f * 0.07f, f * 0.05f);
                Vector3f half = new Vector3f(-size / 2, -size / 2, -size / 2);
                q.transform(half);
                meteor.teleport(pos.toLocation(world));
                meteor.setInterpolationDelay(0);
                meteor.setInterpolationDuration(1);
                meteor.setTransformation(new Transformation(half, q, new Vector3f(size, size, size), new Quaternionf()));
            }

            private void impact() {
                if (meteor != null) meteor.remove();
                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);
                Location ground = tgt.toLocation(world);

                world.spawnParticle(Particle.EXPLOSION_EMITTER, ground.clone().add(0, 1, 0), 8, 2.5, 1, 2.5, 0);
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 1, 0), 250, 2.5, 1.5, 2.5, 0.6,
                        Material.MAGMA_BLOCK.createBlockData());
                world.spawnParticle(Particle.LAVA, ground.clone().add(0, 1, 0), 60, 3, 1, 3, 0);
                world.spawnParticle(Particle.FLAME, ground.clone().add(0, 1, 0), 120, 2, 1, 2, 0.35);
                world.spawnParticle(Particle.LARGE_SMOKE, ground.clone().add(0, 1, 0), 80, 2, 3, 2, 0.1);

                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.5f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 4f, 0.6f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_SONIC_BOOM, 4f, 0.7f);
                if (lightning) world.strikeLightningEffect(ground);

                scorch(ground, 0f, Material.BLACKSTONE);
                scorch(ground, 45f, Material.COAL_BLOCK);

                Bukkit.broadcast(plugin.msg("meteor-executed", tags));
            }

            private void scorch(Location ground, float degrees, Material material) {
                float size = 7f;
                Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(degrees));
                Vector3f half = new Vector3f(-size / 2, 0, -size / 2);
                q.transform(half);
                BlockDisplay d = world.spawn(ground.clone().add(0, 0.02 + (degrees > 0 ? 0.01 : 0), 0), BlockDisplay.class, bd -> {
                    bd.setBlock(material.createBlockData());
                    bd.setTransformation(new Transformation(half, q, new Vector3f(size, 0.05f, size), new Quaternionf()));
                    bd.setPersistent(false);
                });
                s.track(d);
            }

            private void after(int k) {
                if (k < SHOCK_TICKS) {
                    double radius = 1.0 + k * 1.3;
                    int points = 44;
                    for (int i = 0; i < points; i++) {
                        double a = 2 * Math.PI * i / points;
                        Location p = tgt.toLocation(world).add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.CLOUD, p, 1, 0, 0.2, 0, 0.02);
                        if (k % 2 == 0) world.spawnParticle(Particle.FLAME, p, 1, 0, 0.1, 0, 0.01);
                    }
                }
                if (k % 3 == 0) {
                    world.spawnParticle(Particle.LARGE_SMOKE, tgt.toLocation(world).add(0, 1, 0), 6, 1.5, 1, 1.5, 0.02);
                    world.spawnParticle(Particle.LAVA, tgt.toLocation(world).add(0, 0.5, 0), 2, 2, 0.3, 2, 0);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
