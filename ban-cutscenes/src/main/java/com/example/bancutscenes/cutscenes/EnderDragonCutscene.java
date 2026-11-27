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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.EnderDragon;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

public final class EnderDragonCutscene implements Cutscene {

    private static final int OMEN_TICKS = 50;
    private static final int DESCENT_TICKS = 70;
    private static final int ROAR_TICKS = 40;
    private static final int CHARGE_TICKS = 45;
    private static final int BEAM_TICKS = 36;
    private static final int DOME_TICKS = 18;

    private static final Particle.DustOptions VIOLET = new Particle.DustOptions(Color.fromRGB(176, 64, 255), 1.8f);
    private static final Particle.DustOptions MAGENTA = new Particle.DustOptions(Color.fromRGB(255, 80, 220), 2.2f);

    private final BanCutscenesPlugin plugin;

    public EnderDragonCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "enderdragon";
    }

    @Override
    public String displayName() {
        return "Ender Dragon";
    }

    @Override
    public int order() {
        return 13;
    }

    @Override
    public String validate(Player executor, Player target) {
        return null;
    }

    private static final class DragonGuard implements Listener {
        private final Entity dragon;

        DragonGuard(Entity dragon) {
            this.dragon = dragon;
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onChange(EntityChangeBlockEvent e) {
            if (e.getEntity().equals(dragon)) e.setCancelled(true);
        }

        @EventHandler(priority = EventPriority.LOWEST)
        public void onExplode(EntityExplodeEvent e) {
            if (e.getEntity().equals(dragon)) {
                e.blockList().clear();
                e.setCancelled(true);
            }
        }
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
        CinematicUtil.darkSky(s, false);

        final double scale = s.durationTicks() > 0 ? Math.max(1.0, s.durationTicks() / 280.0) : 1.0;
        final int omenEnd = (int) (OMEN_TICKS * scale);
        final int descentEnd = omenEnd + (int) (DESCENT_TICKS * scale);
        final int roarEnd = descentEnd + (int) (ROAR_TICKS * scale);
        final int chargeEnd = roarEnd + (int) (CHARGE_TICKS * scale);
        final int beamLen = (int) (BEAM_TICKS * scale);
        final int beamEnd = chargeEnd + beamLen;
        final int departLen = Math.max(40, plugin.getConfig().getInt("enderdragon.aftermath-ticks", 60));
        final int endTick = beamEnd + departLen;
        final int descentLen = descentEnd - omenEnd;
        final int roarLen = roarEnd - descentEnd;
        final int chargeLen = chargeEnd - roarEnd;

        final double aEnd = Math.atan2(dir.getZ(), dir.getX());
        final double spin = Math.PI * 3;
        final double baseY = chestT.getY();
        final Vector hoverPos = chestT.clone().add(dir.clone().multiply(14)).add(new Vector(0, 14, 0));
        final Vector exitDir = dir.clone().multiply(0.7).add(r.clone().multiply(0.7)).normalize();
        final Vector exitPos = hoverPos.clone().add(exitDir.multiply(110)).add(new Vector(0, 70, 0));

        final double a0 = aEnd - spin;
        final Vector portal = new Vector(tgt.getX() + Math.cos(a0) * 36, baseY + 50, tgt.getZ() + Math.sin(a0) * 36);
        final Vector portalRadial = new Vector(Math.cos(a0), 0, Math.sin(a0));

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("enderdragon-intro", tags));
        CinematicUtil.sound(world, chestT, Sound.BLOCK_END_PORTAL_SPAWN, 8f, 0.6f);
        CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_AMBIENT, 6f, 0.5f);

        s.setTask(new BukkitRunnable() {
            int t = 0;
            EnderDragon dragon;
            BlockDisplay orb;
            Vector last = portal.clone();
            Vector facing = dir.clone().multiply(-1);
            boolean warned = false;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }
                try {
                    if (t < omenEnd) {
                        omen(t);
                    } else if (t < descentEnd) {
                        descent(t - omenEnd);
                    } else if (t < roarEnd) {
                        roar(t - descentEnd);
                    } else if (t < chargeEnd) {
                        charge(t - roarEnd);
                    } else if (t < beamEnd) {
                        beam(t - chargeEnd);
                    } else if (t < endTick) {
                        depart(t - beamEnd);
                    } else {
                        cancel();
                        s.finish(true);
                        return;
                    }
                } catch (RuntimeException ex) {
                    plugin.getLogger().severe("EnderDragon cutscene failed at tick " + t + ": " + ex);
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void breath(Location l, int n, double dx, double dy, double dz, double speed) {
                world.spawnParticle(Particle.DRAGON_BREATH, l, n, dx, dy, dz, speed, 1.0f);
            }

            private void dust(Location l, int n, double spread, Particle.DustOptions o) {
                world.spawnParticle(Particle.DUST, l, n, spread, spread, spread, 0, o);
            }

            private Location at(Vector v) {
                return v.toLocation(world);
            }

            private Location pose(Vector pos, Vector lookAt) {
                Vector d = lookAt.clone().subtract(pos).setY(0);
                if (d.lengthSquared() < 1e-4) d = dir.clone().multiply(-1);
                Location loc = pos.toLocation(world);
                loc.setYaw(CinematicUtil.yaw(d.multiply(-1)));
                loc.setPitch(0);
                return loc;
            }

            private void move(Vector pos, Vector lookAt) {
                Vector delta = pos.clone().subtract(last).setY(0);
                if (delta.lengthSquared() > 1e-4) facing = delta.normalize();
                last = pos.clone();
                if (dragon == null) return;
                if (!dragon.isValid()) {
                    if (!warned) {
                        warned = true;
                        plugin.getLogger().warning("EnderDragon cutscene: dragon entity is no longer valid");
                    }
                    return;
                }
                if (dragon.getPhase() != EnderDragon.Phase.HOVER) dragon.setPhase(EnderDragon.Phase.HOVER);
                dragon.setVelocity(new Vector(0, 0, 0));
                dragon.teleport(pose(pos, lookAt));
            }

            private Vector helix(double u) {
                double e = CinematicUtil.ease(Math.max(0, Math.min(1, u)));
                double a = aEnd - spin * (1 - e);
                double rad = 36 + (14 - 36) * e;
                double h = 50 + (14 - 50) * e;
                return new Vector(tgt.getX() + Math.cos(a) * rad, baseY + h, tgt.getZ() + Math.sin(a) * rad);
            }

            private Vector mouth() {
                Vector d = chestT.clone().subtract(hoverPos).setY(0).normalize();
                return hoverPos.clone().add(d.multiply(6.5)).add(new Vector(0, 1.0, 0));
            }

            private Vector hoverBob() {
                return hoverPos.clone().add(new Vector(0, Math.sin(t * 0.13) * 0.7, 0));
            }

            private void wingTrails(Vector pos, int density) {
                Vector side = CinematicUtil.right(facing).normalize();
                for (int sg = -1; sg <= 1; sg += 2) {
                    for (int w = 0; w < 3; w++) {
                        double reach = 4 + w * 3.5;
                        Vector p = pos.clone().add(side.clone().multiply(sg * reach)).add(new Vector(0, 0.8, 0));
                        breath(at(p), density, 0.25, 0.25, 0.25, 0.01);
                        if (w == 2) world.spawnParticle(Particle.END_ROD, at(p), 1, 0.15, 0.15, 0.15, 0.01);
                    }
                }
                Vector tail = pos.clone().add(facing.clone().multiply(-7));
                breath(at(tail), density, 0.4, 0.3, 0.4, 0.01);
                world.spawnParticle(Particle.PORTAL, at(pos), density * 3, 3, 1.5, 3, 0.4);
            }

            private void rune(double intensity) {
                double spinA = t * 0.07;
                Location base = tgt.toLocation(world).add(0, 0.15, 0);
                int pts = 26;
                for (int i = 0; i < pts; i++) {
                    double a = spinA + 2 * Math.PI * i / pts;
                    dust(base.clone().add(Math.cos(a) * 4.6, 0, Math.sin(a) * 4.6), 1, 0.02, VIOLET);
                    double b = -spinA * 1.4 + 2 * Math.PI * i / pts;
                    dust(base.clone().add(Math.cos(b) * 3.0, 0, Math.sin(b) * 3.0), 1, 0.02, MAGENTA);
                }
                for (int p = 0; p < 6; p++) {
                    double a = spinA * 0.8 + p * Math.PI / 3;
                    double b = a + Math.PI * 2 / 3;
                    for (double k = 0; k < 1; k += 0.1) {
                        double x = Math.cos(a) * 4.4 * (1 - k) + Math.cos(b) * 4.4 * k;
                        double z = Math.sin(a) * 4.4 * (1 - k) + Math.sin(b) * 4.4 * k;
                        if (intensity > 0.5 && p % 2 == 0) {
                            world.spawnParticle(Particle.END_ROD, base.clone().add(x, 0.05, z), 1, 0, 0, 0, 0);
                        }
                    }
                }
            }

            private void pillar(double strength) {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                int n = 2 + (int) (strength * 10);
                for (int i = 0; i < n; i++) {
                    double a = rnd.nextDouble(0, Math.PI * 2);
                    double rad = rnd.nextDouble(0.3, 1.6);
                    Location p = tgt.toLocation(world).add(Math.cos(a) * rad, 0.2, Math.sin(a) * rad);
                    world.spawnParticle(Particle.END_ROD, p, 0, 0, 1, 0, 0.25 + strength * 0.5);
                }
                if (strength > 0.3) {
                    for (int i = 0; i < 2; i++) {
                        double a = rnd.nextDouble(0, Math.PI * 2);
                        Location p = tgt.toLocation(world).add(Math.cos(a) * 2.2, 0.2, Math.sin(a) * 2.2);
                        world.spawnParticle(Particle.DRAGON_BREATH, p, 0, 0, 1, 0, 0.3, 1.0f);
                    }
                }
            }

            private void stars() {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                for (int i = 0; i < 6; i++) {
                    Location p = tgt.toLocation(world).add(rnd.nextDouble(-16, 16), rnd.nextDouble(14, 30), rnd.nextDouble(-16, 16));
                    world.spawnParticle(Particle.END_ROD, p, 0, 0, -1, 0, 0.12);
                }
            }

            private void portalRing(double radius, double spinOffset, int points) {
                for (int i = 0; i < points; i++) {
                    double a = spinOffset + 2 * Math.PI * i / points;
                    Vector p = portal.clone()
                            .add(new Vector(0, Math.sin(a) * radius, 0))
                            .add(portalRadial.clone().multiply(Math.cos(a) * radius));
                    dust(at(p), 1, 0.05, MAGENTA);
                    if (i % 3 == 0) world.spawnParticle(Particle.END_ROD, at(p), 1, 0.05, 0.05, 0.05, 0.02);
                    if (i % 2 == 0) world.spawnParticle(Particle.REVERSE_PORTAL, at(p), 2, 0.2, 0.2, 0.2, 0.05);
                }
            }

            private void omen(int f) {
                double k = f / (double) omenEnd;
                rune(k);
                pillar(k * 0.5);
                stars();
                double radius = 1 + CinematicUtil.ease(k) * 11;
                portalRing(radius, t * 0.15, 40);
                portalRing(radius * 0.6, -t * 0.2, 26);
                if (f % 4 == 0) world.spawnParticle(Particle.PORTAL, at(portal), 40, radius * 0.6, radius * 0.6, radius * 0.6, 0.6);
                if (f == 12) CinematicUtil.sound(world, portal, Sound.ENTITY_ENDER_DRAGON_GROWL, 10f, 0.5f);
                if (f == 30) CinematicUtil.sound(world, portal, Sound.ENTITY_ENDER_DRAGON_AMBIENT, 10f, 0.4f);
                if (f % 10 == 0) CinematicUtil.sound(world, chestT, Sound.BLOCK_BEACON_AMBIENT, 4f, 0.5f + (float) k * 0.5f);
                if (f % 8 == 0) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                }
            }

            private void spawnDragon() {
                dragon = world.spawn(pose(portal, tgt), EnderDragon.class, d -> {
                    d.setSilent(true);
                    d.setInvulnerable(true);
                    d.setGravity(false);
                    d.setPersistent(false);
                    d.setRemoveWhenFarAway(false);
                    d.setPhase(EnderDragon.Phase.HOVER);
                });
                s.track(dragon);
                DragonGuard guard = new DragonGuard(dragon);
                Bukkit.getPluginManager().registerEvents(guard, plugin);
                s.onFinish(() -> HandlerList.unregisterAll(guard));
                world.spawnParticle(Particle.EXPLOSION_EMITTER, at(portal), 3, 2, 2, 2, 0);
                world.spawnParticle(Particle.END_ROD, at(portal), 120, 4, 4, 4, 0.5);
                breath(at(portal), 150, 5, 5, 5, 0.1);
                CinematicUtil.sound(world, portal, Sound.ENTITY_ENDER_DRAGON_GROWL, 12f, 0.8f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_GROWL, 6f, 0.8f);
                CinematicUtil.sound(world, portal, Sound.ENTITY_GENERIC_EXPLODE, 6f, 0.6f);
            }

            private void descent(int f) {
                if (f == 0) spawnDragon();
                double u = f / (double) descentLen;
                Vector p = helix(u);
                Vector ahead = helix(u + 0.03);
                Vector lookAt = u < 0.85 ? ahead : CinematicUtil.lerp(ahead, chestT, (u - 0.85) / 0.15);
                move(p, lookAt);
                wingTrails(p, 2);
                rune(0.6 + u * 0.4);
                pillar(0.5 + u * 0.3);
                stars();
                if (u < 0.3) portalRing(12 * (1 - u / 0.3), t * 0.2, 36);
                if (f % 14 == 0) CinematicUtil.sound(world, p, Sound.ENTITY_ENDER_DRAGON_FLAP, 10f, 0.8f);
                if (f % 14 == 7) CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_FLAP, 4f, 0.7f);
                if (f == descentLen / 2) {
                    Bukkit.broadcast(plugin.msg("enderdragon-sentence", tags));
                    CinematicUtil.sound(world, p, Sound.ENTITY_ENDER_DRAGON_AMBIENT, 10f, 0.6f);
                }
                if (f % 8 == 0) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                }
            }

            private void shockRing(double radius, double y, int points, Particle.DustOptions o) {
                for (int i = 0; i < points; i++) {
                    double a = 2 * Math.PI * i / points;
                    Location p = tgt.toLocation(world).add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                    dust(p, 1, 0.05, o);
                    if (i % 4 == 0) world.spawnParticle(Particle.END_ROD, p, 1, 0.05, 0.05, 0.05, 0.01);
                }
            }

            private void roar(int f) {
                move(hoverBob(), chestT);
                double u = f / (double) roarLen;
                wingTrails(hoverBob(), 2);
                rune(1);
                pillar(0.8);
                stars();
                if (f == 0) {
                    CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_GROWL, 14f, 0.7f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_GROWL, 8f, 0.7f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 5f, 0.6f);
                    CinematicUtil.titleAll(plugin, s, "enderdragon");
                    world.strikeLightningEffect(at(tgt.clone().add(r.clone().multiply(14))));
                    world.strikeLightningEffect(at(tgt.clone().add(r.clone().multiply(-14))));
                }
                if (f % 14 == 0) CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_FLAP, 10f, 0.75f);
                if (f == roarLen / 2) CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_GROWL, 14f, 0.9f);
                double wave = f * 1.1;
                if (wave < 26) shockRing(wave, 0.3, 48, VIOLET);
                double wave2 = (f - 14) * 1.1;
                if (wave2 > 0 && wave2 < 26) shockRing(wave2, 0.3, 48, MAGENTA);
                breath(at(mouth()), 8, 0.7, 0.5, 0.7, 0.03);
                world.spawnParticle(Particle.PORTAL, at(hoverPos), 25, 6, 3, 6, 0.5);
            }

            private void orbSize(double size, Vector pos) {
                if (orb == null || !orb.isValid()) return;
                float sz = (float) size;
                Quaternionf q = new Quaternionf().rotateXYZ(t * 0.2f, t * 0.13f, t * 0.09f);
                Vector3f half = new Vector3f(-sz / 2, -sz / 2, -sz / 2);
                q.transform(half);
                orb.teleport(at(pos));
                orb.setInterpolationDelay(0);
                orb.setInterpolationDuration(1);
                orb.setTransformation(new Transformation(half, q, new Vector3f(sz, sz, sz), new Quaternionf()));
            }

            private void charge(int f) {
                move(hoverBob(), chestT);
                double k = f / (double) chargeLen;
                wingTrails(hoverBob(), 1);
                rune(1);
                pillar(0.8 + k * 0.2);
                stars();
                Vector m = mouth();
                if (f == 0) {
                    CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_SHOOT, 10f, 0.5f);
                    orb = world.spawn(at(m), BlockDisplay.class, d -> {
                        d.setBlock(Material.CRYING_OBSIDIAN.createBlockData());
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setPersistent(false);
                        d.setTeleportDuration(1);
                        d.setViewRange(6f);
                    });
                    s.track(orb);
                }
                orbSize(0.4 + CinematicUtil.ease(k) * 3.2, m);
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                for (int i = 0; i < 8; i++) {
                    double a = rnd.nextDouble(0, Math.PI * 2);
                    double b = rnd.nextDouble(-Math.PI / 2, Math.PI / 2);
                    double rad = 7 * (1 - k) + 1.5;
                    Location p = at(m).add(Math.cos(a) * Math.cos(b) * rad, Math.sin(b) * rad, Math.sin(a) * Math.cos(b) * rad);
                    Vector toward = m.clone().subtract(new Vector(p.getX(), p.getY(), p.getZ())).normalize();
                    world.spawnParticle(Particle.END_ROD, p, 0, toward.getX(), toward.getY(), toward.getZ(), 0.35);
                }
                breath(at(m), 10, 0.6, 0.6, 0.6, 0.02);
                dust(at(m), 8, 0.8 + k, MAGENTA);
                if (f % 9 == 0) CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 4f, 0.6f + (float) k * 0.7f);
                if (f % 12 == 0) CinematicUtil.sound(world, hoverPos, Sound.BLOCK_BEACON_POWER_SELECT, 6f, 0.5f + (float) k);
                if (f % 14 == 0) CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_FLAP, 10f, 0.75f);
                if (f % 6 == 0) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                }
                if (f == chargeLen - 6) CinematicUtil.sound(world, hoverPos, Sound.ENTITY_WARDEN_SONIC_CHARGE, 10f, 0.8f);
            }

            private void beam(int f) {
                move(hoverBob(), chestT);
                double k = f / (double) beamLen;
                wingTrails(hoverBob(), 2);
                rune(1);
                pillar(1);
                Vector m = mouth();
                if (f == 0) {
                    CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_SHOOT, 14f, 0.9f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_SHOOT, 10f, 0.7f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 8f, 0.6f);
                }
                orbSize(3.6 - Math.min(1, k * 4) * 1.6, m);
                Vector delta = chestT.clone().subtract(m);
                double len = delta.length();
                Vector step = delta.clone().normalize();
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                double sweep = Math.min(1, (f + 1) / 6.0);
                for (double d = 0; d < len * sweep; d += 0.7) {
                    Vector p = m.clone().add(step.clone().multiply(d));
                    double wob = 0.25 + 0.12 * Math.sin(d * 1.3 + t * 0.8);
                    breath(at(p), 2, wob, wob, wob, 0.01);
                    dust(at(p), 1, wob, MAGENTA);
                    if (((int) (d / 0.7)) % 2 == 0) world.spawnParticle(Particle.END_ROD, at(p), 1, 0.1, 0.1, 0.1, 0.02);
                }
                for (int i = 0; i < 3; i++) {
                    double a = rnd.nextDouble(0, Math.PI * 2);
                    Location p = at(chestT).add(Math.cos(a) * 1.5, rnd.nextDouble(-1, 1), Math.sin(a) * 1.5);
                    world.spawnParticle(Particle.END_ROD, p, 0, Math.cos(a), 0.4, Math.sin(a), 0.4);
                }
                breath(at(chestT), 30, 1.2, 1.0, 1.2, 0.08);
                world.spawnParticle(Particle.PORTAL, at(chestT), 40, 1.5, 1.5, 1.5, 1.0);
                double ringR = (f % 12) * 0.9;
                shockRing(ringR, 0.25, 40, VIOLET);
                if (f % 5 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 6f, 0.6f + rnd.nextFloat() * 0.4f);
                    CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_FLAP, 10f, 0.8f);
                }
                if (f == beamLen / 3) {
                    Player victim = s.target();
                    if (victim != null) manager.hideTarget(victim);
                    world.spawnParticle(Particle.EXPLOSION_EMITTER, at(chestT), 3, 0.8, 0.5, 0.8, 0);
                    world.spawnParticle(Particle.END_ROD, at(chestT), 160, 1.2, 1.4, 1.2, 0.35);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 8f, 0.6f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_ENDER_DRAGON_DEATH, 4f, 1.5f);
                    Bukkit.broadcast(plugin.msg("enderdragon-executed", tags));
                }
                if (f == beamLen - 1) finale();
            }

            private void finale() {
                if (orb != null) orb.remove();
                Location ground = tgt.toLocation(world);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, ground.clone().add(0, 1, 0), 8, 2.5, 1, 2.5, 0);
                world.spawnParticle(Particle.END_ROD, ground.clone().add(0, 2, 0), 300, 3, 3, 3, 0.7);
                world.spawnParticle(Particle.PORTAL, ground.clone().add(0, 2, 0), 400, 3, 3, 3, 1.4);
                breath(ground.clone().add(0, 0.6, 0), 300, 3, 0.6, 3, 0.06);
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.4, 0), 220, 3, 0.5, 3, 0.5,
                        Material.END_STONE.createBlockData());
                CinematicUtil.sound(world, chestT, Sound.ENTITY_DRAGON_FIREBALL_EXPLODE, 10f, 0.5f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 8f, 0.5f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, 8f, 0.5f);
                CinematicUtil.sound(world, hoverPos, Sound.ENTITY_ENDER_DRAGON_GROWL, 14f, 0.6f);
                scorch(ground, 0f, Material.OBSIDIAN, 7f);
                scorch(ground, 45f, Material.PURPLE_CONCRETE, 5f);
                scorch(ground, 22f, Material.CRYING_OBSIDIAN, 3f);
            }

            private void scorch(Location ground, float degrees, Material material, float size) {
                Quaternionf q = new Quaternionf().rotateY((float) Math.toRadians(degrees));
                Vector3f half = new Vector3f(-size / 2, 0, -size / 2);
                q.transform(half);
                BlockDisplay d = world.spawn(ground.clone().add(0, 0.02 + degrees * 0.0005, 0),
                        BlockDisplay.class, bd -> {
                            bd.setBlock(material.createBlockData());
                            bd.setTransformation(new Transformation(half, q, new Vector3f(size, 0.05f, size),
                                    new Quaternionf()));
                            bd.setPersistent(false);
                        });
                s.track(d);
            }

            private void dome(int k) {
                double u = k / (double) DOME_TICKS;
                double radius = 1.5 + u * 18;
                int points = 70;
                double golden = Math.PI * (3 - Math.sqrt(5));
                for (int i = 0; i < points; i++) {
                    double y = 1 - (i / (double) (points - 1)) * 2;
                    double rr = Math.sqrt(Math.max(0, 1 - y * y));
                    double th = golden * i + k * 0.3;
                    if (y < -0.1) continue;
                    Location p = at(chestT).add(Math.cos(th) * rr * radius, y * radius * 0.7, Math.sin(th) * rr * radius);
                    if (i % 2 == 0) world.spawnParticle(Particle.END_ROD, p, 1, 0, 0, 0, 0);
                    else dust(p, 1, 0.05, MAGENTA);
                }
                shockRing(radius, 0.3, 64, VIOLET);
                shockRing(radius * 0.7, 0.3, 48, MAGENTA);
            }

            private void depart(int k) {
                double u = k / (double) departLen;
                if (k < DOME_TICKS) dome(k);
                if (k % 2 == 0) breath(tgt.toLocation(world).add(0, 0.4, 0), 18, 2.6, 0.3, 2.6, 0.01);
                if (k < departLen * 0.7) {
                    double fade = 1 - k / (departLen * 0.7);
                    pillar(fade);
                    rune(fade);
                }
                stars();
                double e = Math.pow(CinematicUtil.ease(u), 1.3);
                Vector p = CinematicUtil.lerp(hoverPos, exitPos, e);
                Vector lookAt = p.clone().add(exitPos.clone().subtract(hoverPos));
                move(p, lookAt);
                wingTrails(p, 2);
                if (k % 12 == 0) CinematicUtil.sound(world, p, Sound.ENTITY_ENDER_DRAGON_FLAP, 10f, 0.8f);
                if (k == 6) CinematicUtil.sound(world, p, Sound.ENTITY_ENDER_DRAGON_GROWL, 14f, 0.6f);
                if (k == departLen / 2) CinematicUtil.sound(world, p, Sound.ENTITY_ENDER_DRAGON_AMBIENT, 12f, 0.5f);
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}