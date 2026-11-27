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
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

public final class ArcherCutscene implements Cutscene {

    private static final int DEFAULT_INTRO = 70;
    private static final int MIN_INTRO = 30;

    private final BanCutscenesPlugin plugin;

    public ArcherCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "archer";
    }

    @Override
    public int order() {
        return 1;
    }

    @Override
    public String validate(Player executor, Player target) {
        if (!executor.getWorld().equals(target.getWorld())) return "different-world";
        return CinematicUtil.floorY(target) == null ? "no-ground" : null;
    }

    private record Flight(List<Vector> frames, int slowStart) {}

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
        final Vector up = new Vector(0, 1, 0);
        final Vector r = CinematicUtil.right(dir);

        Location el = executor.getLocation();
        double exX = el.getX();
        double exY = el.getY();
        double exZ = el.getZ();

        CinematicUtil.holdActors(s);

        final ItemStack bow = new ItemStack(Material.BOW);
        CinematicUtil.fakeMainHand(s, bow);

        final Vector eyeA = new Vector(exX, exY + 1.62, exZ);
        final Vector chestT = tgt.clone().add(up.clone().multiply(1.1));
        final Vector bowPos = eyeA.clone().add(dir.clone().multiply(1.2)).add(new Vector(0, -0.2, 0));

        final Flight flight = buildFlight(bowPos, chestT, dir, r);
        final List<Vector> frames = flight.frames();
        final int flightTicks = frames.size();
        final int aftermath = Math.max(20, plugin.getConfig().getInt("archer.aftermath-ticks", 70));
        final boolean lightning = plugin.getConfig().getBoolean("archer.lightning", true);
        final int intro = s.durationTicks() > 0
                ? Math.max(MIN_INTRO, s.durationTicks() - flightTicks - aftermath)
                : DEFAULT_INTRO;
        final int flightEnd = intro + flightTicks;
        final int endTick = flightEnd + aftermath;

        final TagResolver tags = CinematicUtil.tags(s);
        final Vector lastPos = frames.get(flightTicks - 1);
        final Vector lastDir = flightTicks > 1
                ? lastPos.clone().subtract(frames.get(flightTicks - 2)).normalize()
                : dir.clone();

        Bukkit.broadcast(plugin.msg("archer-intro", tags));
        CinematicUtil.sound(world, eyeA, Sound.BLOCK_BELL_USE, 4f, 0.6f);
        CinematicUtil.sound(world, chestT, Sound.BLOCK_BELL_USE, 4f, 0.6f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            ItemDisplay arrow;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t % 20 == 0 && t < flightEnd) {
                    Player ex = s.executor();
                    if (ex != null) CinematicUtil.sendHand(ex, bow);
                }

                if (t < intro) {
                    tension();
                } else if (t < flightEnd) {
                    int f = t - intro;
                    if (f == 0) release();
                    fly(f);
                    if (f == flightTicks - 1) impact();
                } else if (t < endTick) {
                    if (t % 2 == 0) {
                        world.spawnParticle(Particle.SOUL, chestT.toLocation(world).add(0, -0.4, 0), 2, 0.3, 0.2, 0.3, 0.02);
                        world.spawnParticle(Particle.ASH, chestT.toLocation(world), 6, 1.5, 1.2, 1.5, 0);
                    }
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void tension() {
                if (t == intro / 2) {
                    Bukkit.broadcast(plugin.msg("archer-sentence", tags));
                    CinematicUtil.sound(world, eyeA, Sound.BLOCK_BELL_USE, 4f, 0.5f);
                    CinematicUtil.sound(world, chestT, Sound.BLOCK_BELL_USE, 4f, 0.5f);
                    CinematicUtil.sound(world, eyeA, Sound.ITEM_CROSSBOW_LOADING_START, 3f, 0.6f);
                }
                if (t % 10 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 3f, 0.9f);
                }
                if (t % 4 == 0) {
                    world.spawnParticle(Particle.ASH, tgt.toLocation(world).add(0, 1.5, 0), 8, 1.5, 1.2, 1.5, 0);
                }

                double charge = t / (double) intro;
                world.spawnParticle(Particle.END_ROD, bowPos.toLocation(world), 1 + (int) (4 * charge), 0.15, 0.15, 0.15, 0.01);
                if (t == intro - 12) {
                    CinematicUtil.sound(world, eyeA, Sound.ITEM_CROSSBOW_LOADING_END, 3f, 0.7f);
                }
            }

            private void release() {
                Player ex = s.executor();
                if (ex != null) ex.swingMainHand();
                CinematicUtil.titleAll(plugin, s, "archer");

                Location at = bowPos.toLocation(world);
                arrow = world.spawn(at, ItemDisplay.class, d -> {
                    d.setItemStack(new ItemStack(Material.ARROW));
                    d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                    d.setTransformation(new Transformation(new Vector3f(),
                            new Quaternionf().rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-45)),
                            new Vector3f(3f, 3f, 3f), new Quaternionf()));
                    d.setBrightness(new Display.Brightness(15, 15));
                    d.setGlowing(true);
                    d.setGlowColorOverride(Color.fromRGB(255, 190, 60));
                    d.setPersistent(false);
                    d.setTeleportDuration(1);
                    d.setViewRange(3f);
                });
                s.track(arrow);
                CinematicUtil.sound(world, bowPos, Sound.ENTITY_ARROW_SHOOT, 4f, 0.7f);
                CinematicUtil.sound(world, bowPos, Sound.ITEM_TRIDENT_RIPTIDE_3, 3f, 1.0f);
            }

            private void fly(int f) {
                Vector pos = frames.get(f);
                Vector a = frames.get(Math.max(0, f - 1));
                Vector b = frames.get(Math.min(flightTicks - 1, f + 2));
                Vector d = b.clone().subtract(a);
                if (d.lengthSquared() < 1e-9) d = lastDir.clone();
                d.normalize();

                if (arrow != null && arrow.isValid()) {
                    Location l = pos.toLocation(world);
                    l.setYaw(CinematicUtil.yaw(d));
                    l.setPitch(CinematicUtil.pitch(d));
                    arrow.teleport(l);
                }

                Location pl = pos.toLocation(world);
                world.spawnParticle(Particle.CRIT, pl, 3, 0.15, 0.15, 0.15, 0.05);
                world.spawnParticle(Particle.END_ROD, pl, 2, 0.05, 0.05, 0.05, 0.0);
                world.spawnParticle(Particle.FIREWORK, pl, 1, 0.1, 0.1, 0.1, 0.02);

                double progress = f / (double) flightTicks;
                if (f % 5 == 0) {
                    CinematicUtil.sound(world, pos, Sound.ITEM_ELYTRA_FLYING, 3f, (float) (0.8 + 0.5 * progress));
                }

                if (f >= flight.slowStart() && (f - flight.slowStart()) % 10 == 0) {
                    CinematicUtil.sound(world, pos, Sound.ENTITY_WARDEN_HEARTBEAT, 4f, 0.7f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 4f, 0.7f);
                }
            }

            private void impact() {
                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);
                Location it = chestT.toLocation(world);

                world.spawnParticle(Particle.EXPLOSION_EMITTER, it, 1);
                world.spawnParticle(Particle.BLOCK, it, 90, 0.3, 0.3, 0.3, 0.15, Material.REDSTONE_BLOCK.createBlockData());
                world.spawnParticle(Particle.DUST, it, 60, 0.4, 0.4, 0.4, 0, new Particle.DustOptions(Color.fromRGB(150, 0, 0), 1.8f));
                world.spawnParticle(Particle.FIREWORK, it, 70, 0.2, 0.2, 0.2, 0.35);
                world.spawnParticle(Particle.ELECTRIC_SPARK, it, 50, 0.5, 0.5, 0.5, 0.4);
                world.spawnParticle(Particle.SWEEP_ATTACK, it, 3, 0.4, 0.2, 0.4, 0);

                CinematicUtil.sound(world, chestT, Sound.ENTITY_ARROW_HIT_PLAYER, 4f, 0.6f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 3f, 1.4f);
                CinematicUtil.sound(world, chestT, Sound.ITEM_TRIDENT_THUNDER, 4f, 1.0f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_PLAYER_ATTACK_CRIT, 4f, 0.6f);
                if (lightning) world.strikeLightningEffect(tgt.toLocation(world));

                if (arrow != null && arrow.isValid()) {
                    arrow.setGlowing(false);
                }
                Bukkit.broadcast(plugin.msg("archer-executed", tags));
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }

    private Flight buildFlight(Vector p0, Vector p3, Vector dir, Vector r) {
        Vector up = new Vector(0, 1, 0);
        double d = p0.distance(p3);
        double h = Math.max(8, Math.min(22, 6 + d * 0.35));
        Vector p1 = p0.clone().add(dir.clone().multiply(d * 0.30)).add(up.clone().multiply(h)).add(r.clone().multiply(d * 0.18));
        Vector p2 = p3.clone().add(dir.clone().multiply(-d * 0.28)).add(up.clone().multiply(h * 0.2)).add(r.clone().multiply(-d * 0.05));

        boolean corkscrew = plugin.getConfig().getBoolean("archer.corkscrew", true);
        double speed = plugin.getConfig().getDouble("archer.speed", 1.1);
        double slowZone = plugin.getConfig().getDouble("archer.slow-zone", 12);
        double minF = 0.06;

        final int n = 400;
        Vector[] poly = new Vector[n + 1];
        double[] cum = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double s = i / (double) n;
            Vector v = CinematicUtil.cubicBezier(p0, p1, p2, p3, s);
            if (corkscrew) {
                Vector tan = CinematicUtil.cubicBezier(p0, p1, p2, p3, Math.min(1, s + 0.005))
                        .subtract(CinematicUtil.cubicBezier(p0, p1, p2, p3, Math.max(0, s - 0.005)));
                if (tan.lengthSquared() > 1e-9) {
                    tan.normalize();
                    Vector n1 = tan.clone().crossProduct(up);
                    if (n1.lengthSquared() < 1e-6) n1 = r.clone();
                    n1.normalize();
                    Vector n2 = tan.clone().crossProduct(n1).normalize();
                    double phi = s * 2 * 2 * Math.PI;
                    double amp = 1.0 * Math.sin(Math.PI * s);
                    v.add(n1.multiply(Math.cos(phi) * amp)).add(n2.multiply(Math.sin(phi) * amp));
                }
            }
            poly[i] = v;
            cum[i] = i == 0 ? 0 : cum[i - 1] + v.distance(poly[i - 1]);
        }
        double total = cum[n];

        List<Vector> out = new ArrayList<>();
        out.add(poly[0].clone());
        double covered = 0;
        int slowStart = -1;
        while (covered < total && out.size() < 1500) {
            double remain = total - covered;
            double factor = remain >= slowZone ? 1.0 : minF + (1 - minF) * Math.pow(remain / slowZone, 1.3);
            if (remain < slowZone && slowStart < 0) slowStart = out.size();
            double accel = Math.min(1.0, 0.3 + covered / 8.0);
            covered = Math.min(total, covered + speed * factor * accel);
            out.add(pointAt(poly, cum, covered));
        }
        if (slowStart < 0) slowStart = out.size();
        return new Flight(out, slowStart);
    }

    private static Vector pointAt(Vector[] poly, double[] cum, double dist) {
        int lo = 0, hi = cum.length - 1;
        while (lo < hi - 1) {
            int mid = (lo + hi) >>> 1;
            if (cum[mid] <= dist) lo = mid; else hi = mid;
        }
        double seg = cum[hi] - cum[lo];
        double t = seg < 1e-9 ? 0 : (dist - cum[lo]) / seg;
        return CinematicUtil.lerp(poly[lo], poly[hi], t);
    }
}
