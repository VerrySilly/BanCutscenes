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
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Ghast;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

public final class GhastCutscene implements Cutscene {

    private static final int DEFAULT_ARRIVE = 70;
    private static final int MIN_ARRIVE = 36;
    private static final int CHARGE_TICKS = 34;
    private static final int VOLLEY_GAP = 9;
    private static final int FLIGHT_TICKS = 14;
    private static final int SHOCK_TICKS = 16;
    private static final int GHASTS = 3;
    private static final int KILLER = 2;
    private static final int FIRE_TICKS = (GHASTS - 1) * VOLLEY_GAP + FLIGHT_TICKS + 1;

    private final BanCutscenesPlugin plugin;

    public GhastCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "ghast";
    }

    @Override
    public int order() {
        return 12;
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
        final Vector r = CinematicUtil.right(dir);

        CinematicUtil.holdActors(s);
        CinematicUtil.darkSky(s, true);

        final Vector[] home = new Vector[GHASTS];
        final Vector[] origin = new Vector[GHASTS];
        final double[] lateral = {-9, 9, 0};
        final double[] forward = {13, 13, 17};
        final double[] height = {10, 10, 13};
        for (int i = 0; i < GHASTS; i++) {
            home[i] = chestT.clone()
                    .add(dir.clone().multiply(forward[i]))
                    .add(r.clone().multiply(lateral[i]))
                    .add(new Vector(0, height[i], 0));
            origin[i] = home[i].clone().add(dir.clone().multiply(14)).add(new Vector(0, 8, 0));
        }

        final int arrive = s.durationTicks() > 0
                ? Math.max(MIN_ARRIVE, s.durationTicks() - CHARGE_TICKS - FIRE_TICKS)
                : DEFAULT_ARRIVE;
        final int chargeEnd = arrive + CHARGE_TICKS;
        final int fireEnd = chargeEnd + FIRE_TICKS;
        final int aftermath = Math.max(30, plugin.getConfig().getInt("ghast.aftermath-ticks", 60));
        final int endTick = fireEnd + SHOCK_TICKS + aftermath;

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("ghast-intro", tags));
        CinematicUtil.sound(world, chestT, Sound.ENTITY_GHAST_AMBIENT, 4f, 0.6f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            final Ghast[] ghasts = new Ghast[GHASTS];
            final ItemDisplay[] balls = new ItemDisplay[GHASTS];

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < arrive) {
                    arrive(t);
                } else if (t < chargeEnd) {
                    charge(t - arrive);
                } else if (t < fireEnd) {
                    fire(t - chargeEnd);
                } else if (t < endTick) {
                    after(t - fireEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private Vector hover(int i) {
                double bob = Math.sin((t + i * 11) * 0.12) * 0.5;
                return home[i].clone().add(new Vector(0, bob, 0));
            }

            private Location facing(Vector centre, Vector at) {
                Vector d = at.clone().subtract(centre);
                Location loc = centre.clone().add(new Vector(0, -2, 0)).toLocation(world);
                loc.setYaw(CinematicUtil.yaw(d));
                loc.setPitch(CinematicUtil.pitch(d));
                return loc;
            }

            private Vector mouth(int i, Vector centre) {
                Vector d = chestT.clone().subtract(centre).normalize();
                return centre.clone().add(d.multiply(2.2)).add(new Vector(0, -0.4, 0));
            }

            private void place(int i, Vector centre) {
                Ghast g = ghasts[i];
                if (g == null || !g.isValid()) return;
                g.teleport(facing(centre, chestT));
            }

            private void arrive(int f) {
                if (f == 0) {
                    for (int i = 0; i < GHASTS; i++) {
                        final int idx = i;
                        ghasts[i] = world.spawn(facing(origin[i], chestT), Ghast.class, g -> {
                            g.setAI(false);
                            g.setSilent(true);
                            g.setInvulnerable(true);
                            g.setGravity(false);
                            g.setPersistent(false);
                            g.setRemoveWhenFarAway(false);
                        });
                        s.track(ghasts[idx]);
                    }
                }
                double u = CinematicUtil.ease(f / (double) arrive);
                for (int i = 0; i < GHASTS; i++) {
                    Vector p = CinematicUtil.lerp(origin[i], home[i], u);
                    place(i, p);
                    world.spawnParticle(Particle.LARGE_SMOKE, p.toLocation(world), 2, 1.2, 1.0, 1.2, 0.01);
                    world.spawnParticle(Particle.SOUL, p.toLocation(world), 1, 1.0, 1.0, 1.0, 0.01);
                }
                if (f % 14 == 0) {
                    int i = (f / 14) % GHASTS;
                    CinematicUtil.sound(world, home[i], Sound.ENTITY_GHAST_AMBIENT, 6f, 0.6f + 0.2f * i);
                }
                if (f % 8 == 0) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                }
                if (f == arrive / 2) {
                    Bukkit.broadcast(plugin.msg("ghast-sentence", tags));
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_GHAST_SCREAM, 5f, 0.5f);
                }
                if (f == arrive - 1) {
                    CinematicUtil.titleAll(plugin, s, "ghast");
                }
                if (f % 4 == 0) {
                    world.spawnParticle(Particle.ASH, tgt.toLocation(world).add(0, 1.5, 0), 8, 2, 1.5, 2, 0);
                }
            }

            private void charge(int f) {
                double k = f / (double) CHARGE_TICKS;
                for (int i = 0; i < GHASTS; i++) {
                    Vector c = hover(i);
                    place(i, c);
                    Ghast g = ghasts[i];
                    if (f == i * 6 && g != null && g.isValid()) {
                        g.setCharging(true);
                        CinematicUtil.sound(world, c, Sound.ENTITY_GHAST_WARN, 6f, 0.9f);
                    }
                    Location m = mouth(i, c).toLocation(world);
                    int count = 1 + (int) (k * 5);
                    world.spawnParticle(Particle.FLAME, m, count, 0.35, 0.35, 0.35, 0.01);
                    if (f % 3 == 0) world.spawnParticle(Particle.LAVA, m, 1, 0.3, 0.3, 0.3, 0);
                }
                if (f % 10 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 3f, 0.7f + (float) k * 0.5f);
                }
                if (f % 6 == 0) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                }
            }

            private Vector aim(int i) {
                if (i == KILLER) return chestT.clone();
                return tgt.clone().add(r.clone().multiply(i == 0 ? -2.4 : 2.4)).add(new Vector(0, 0.2, 0));
            }

            private void fire(int f) {
                for (int i = 0; i < GHASTS; i++) {
                    Vector c = hover(i);
                    place(i, c);
                    int start = i * VOLLEY_GAP;
                    if (f == start) launch(i, c);
                    if (f > start && f <= start + FLIGHT_TICKS) {
                        flight(i, c, (f - start) / (double) FLIGHT_TICKS);
                    }
                }
            }

            private void launch(int i, Vector c) {
                Ghast g = ghasts[i];
                if (g != null && g.isValid()) g.setCharging(false);
                CinematicUtil.sound(world, c, Sound.ENTITY_GHAST_SHOOT, 8f, 0.8f);
                Vector m = mouth(i, c);
                balls[i] = world.spawn(m.toLocation(world), ItemDisplay.class, d -> {
                    d.setItemStack(new ItemStack(Material.FIRE_CHARGE));
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setPersistent(false);
                    d.setTeleportDuration(1);
                    d.setViewRange(4f);
                    d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                            new Vector3f(2.2f, 2.2f, 2.2f), new Quaternionf()));
                });
                s.track(balls[i]);
            }

            private void flight(int i, Vector c, double u) {
                ItemDisplay ball = balls[i];
                if (ball == null || !ball.isValid()) return;
                Vector pos = CinematicUtil.lerp(mouth(i, c), aim(i), u);
                ball.teleport(pos.toLocation(world));
                Location l = pos.toLocation(world);
                world.spawnParticle(Particle.FLAME, l, 6, 0.3, 0.3, 0.3, 0.02);
                world.spawnParticle(Particle.LARGE_SMOKE, l, 3, 0.3, 0.3, 0.3, 0.01);
                if (u >= 1.0) {
                    ball.remove();
                    impact(i);
                }
            }

            private void impact(int i) {
                Location at = aim(i).toLocation(world);
                if (i != KILLER) {
                    world.spawnParticle(Particle.EXPLOSION, at, 2, 0.4, 0.2, 0.4, 0);
                    world.spawnParticle(Particle.FLAME, at, 40, 0.6, 0.3, 0.6, 0.15);
                    world.spawnParticle(Particle.BLOCK, at, 40, 0.8, 0.2, 0.8, 0.3,
                            Material.NETHERRACK.createBlockData());
                    CinematicUtil.sound(world, aim(i), Sound.ENTITY_GENERIC_EXPLODE, 4f, 1.1f);
                    return;
                }
                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);

                world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 4, 1.2, 0.6, 1.2, 0);
                world.spawnParticle(Particle.FLAME, at, 140, 1.4, 1.0, 1.4, 0.3);
                world.spawnParticle(Particle.LAVA, at, 50, 2, 1, 2, 0);
                world.spawnParticle(Particle.LARGE_SMOKE, at, 70, 1.5, 2, 1.5, 0.08);
                world.spawnParticle(Particle.BLOCK, tgt.toLocation(world).add(0, 0.5, 0), 160, 2, 0.6, 2, 0.4,
                        Material.NETHERRACK.createBlockData());
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 6f, 0.7f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GHAST_DEATH, 4f, 0.8f);
                scorch(tgt.toLocation(world), 0f, Material.BLACKSTONE);
                scorch(tgt.toLocation(world), 45f, Material.COAL_BLOCK);

                Bukkit.broadcast(plugin.msg("ghast-executed", tags));
            }

            private void scorch(Location ground, float degrees, Material material) {
                float size = 5f;
                Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(degrees));
                Vector3f half = new Vector3f(-size / 2, 0, -size / 2);
                q.transform(half);
                BlockDisplay d = world.spawn(ground.clone().add(0, 0.02 + (degrees > 0 ? 0.01 : 0), 0),
                        BlockDisplay.class, bd -> {
                            bd.setBlock(material.createBlockData());
                            bd.setTransformation(new Transformation(half, q, new Vector3f(size, 0.05f, size),
                                    new Quaternionf()));
                            bd.setPersistent(false);
                        });
                s.track(d);
            }

            private void after(int k) {
                if (k < SHOCK_TICKS) {
                    double radius = 1.0 + k * 1.1;
                    int points = 36;
                    for (int i = 0; i < points; i++) {
                        double a = 2 * Math.PI * i / points;
                        Location p = tgt.toLocation(world).add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.CLOUD, p, 1, 0, 0.2, 0, 0.02);
                        if (k % 2 == 0) world.spawnParticle(Particle.FLAME, p, 1, 0, 0.1, 0, 0.01);
                    }
                }
                if (k % 3 == 0) {
                    world.spawnParticle(Particle.LARGE_SMOKE, tgt.toLocation(world).add(0, 1, 0), 5, 1.5, 1, 1.5, 0.02);
                }
                if (k == 12) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_GHAST_SCREAM, 5f, 0.9f);
                }
                for (int i = 0; i < GHASTS; i++) {
                    Vector c = home[i].clone()
                            .add(dir.clone().multiply(k * 0.45))
                            .add(new Vector(0, k * 0.3, 0));
                    place(i, c);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
