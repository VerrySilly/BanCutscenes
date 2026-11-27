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
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

public final class ElytraMaceCutscene implements Cutscene {

    private static final String NAME = "Wemmbu";
    private static final int PREP_TICKS = 16;
    private static final int CLIMB_TICKS = 54;
    private static final int DEFAULT_HOVER = 22;
    private static final int MIN_HOVER = 10;
    private static final int DIVE_TICKS = 36;
    private static final int SHOCK_TICKS = 18;
    private static final double MAX_HEIGHT = 55;
    private static final double MIN_HEIGHT = 14;

    private final BanCutscenesPlugin plugin;

    public ElytraMaceCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "elytramace";
    }

    @Override
    public int order() {
        return 3;
    }

    @Override
    public String displayName() {
        return "Elytra Mace";
    }

    @Override
    public String validate(Player executor, Player target) {
        return clearHeight(target) < MIN_HEIGHT ? "no-space" : null;
    }

    private static double clearHeight(Player target) {
        Location eye = target.getLocation().add(0, 2, 0);
        RayTraceResult hit = eye.getWorld().rayTraceBlocks(eye, new Vector(0, 1, 0),
                MAX_HEIGHT + 5, FluidCollisionMode.NEVER, true);
        double free = hit == null ? MAX_HEIGHT + 5 : hit.getHitPosition().getY() - eye.getY();
        return Math.min(MAX_HEIGHT, free - 2);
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

        final double height = Math.max(MIN_HEIGHT, Math.min(MAX_HEIGHT, clearHeight(target)));
        CinematicUtil.holdActors(s);

        final Vector chestT = tgt.clone().add(new Vector(0, 1.1, 0));
        Vector padFlat = tgt.clone().add(dir.clone().multiply(-14)).add(r.clone().multiply(5));
        double padY = CinematicUtil.groundY(world, padFlat.getX(), tgt.getY(), padFlat.getZ(), tgt.getY());
        final Vector pad = new Vector(padFlat.getX(), padY, padFlat.getZ());
        final Vector apex = tgt.clone().add(dir.clone().multiply(-9)).add(new Vector(0, height, 0));

        final int hover = s.durationTicks() > 0
                ? Math.max(MIN_HOVER, s.durationTicks() - PREP_TICKS - CLIMB_TICKS - DIVE_TICKS - 10)
                : DEFAULT_HOVER;
        final int prepEnd = PREP_TICKS;
        final int launchEnd = prepEnd + CLIMB_TICKS;
        final int hoverEnd = launchEnd + hover;
        final int diveEnd = hoverEnd + DIVE_TICKS;
        final int aftermath = Math.max(20, plugin.getConfig().getInt("elytramace.aftermath-ticks", 50));
        final int endTick = diveEnd + SHOCK_TICKS + aftermath;
        final boolean lightning = plugin.getConfig().getBoolean("elytramace.lightning", true);

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("elytramace-intro", tags));
        
        s.setTask(new BukkitRunnable() {
            int t = 0;
            Mannequin wem;
            Vector last = pad.clone();

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < prepEnd) {
                    prep(t);
                } else if (t < launchEnd) {
                    launch(t - prepEnd);
                } else if (t < hoverEnd) {
                    hover(t - launchEnd);
                } else if (t < diveEnd) {
                    dive(t - hoverEnd);
                } else if (t < endTick) {
                    after(t - diveEnd);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            private void spawn() {
                Location start = pad.toLocation(world);
                start.setYaw(CinematicUtil.yaw(dir));
                wem = world.spawn(start, Mannequin.class, m -> {
                    m.setProfile(ResolvableProfile.resolvableProfile().name(NAME).build());
                    m.setDescription(Component.text(NAME, NamedTextColor.GOLD));
                    m.setImmovable(true);
                    m.setGravity(false);
                    m.setInvulnerable(true);
                    m.setSilent(true);
                    m.setPersistent(false);
                    EntityEquipment eq = m.getEquipment();
                    eq.setItemInMainHand(new ItemStack(Material.MACE));
                    eq.setItemInOffHand(new ItemStack(Material.FIREWORK_ROCKET));
                    eq.setChestplate(new ItemStack(Material.NETHERITE_CHESTPLATE));
                });
                s.track(wem);
            }

            private void glide(boolean on) {
                if (wem == null || !wem.isValid()) return;
                wem.setGliding(on);
                wem.setPose(on ? Pose.FALL_FLYING : Pose.STANDING, on);
            }

            private void chest(Material material) {
                if (wem == null || !wem.isValid()) return;
                wem.getEquipment().setChestplate(new ItemStack(material));
            }

            private void place(Vector pos, Vector look) {
                if (wem == null || !wem.isValid()) return;
                Location loc = pos.toLocation(world);
                loc.setYaw(CinematicUtil.yaw(look));
                loc.setPitch(CinematicUtil.pitch(look));
                wem.teleport(loc);
            }

            private Vector motionLook(Vector pos, Vector fallback) {
                Vector look = pos.clone().subtract(last);
                if (look.lengthSquared() < 1e-6) look = fallback.clone();
                last = pos.clone();
                return look.normalize();
            }

            private void boost(Vector pos) {
                Location pl = pos.toLocation(world);
                world.spawnParticle(Particle.FIREWORK, pl, 30, 0.3, 0.3, 0.3, 0.12);
                world.spawnParticle(Particle.FLASH, pl, 1, 0, 0, 0, 0, Color.WHITE);
                CinematicUtil.sound(world, pos, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 4f, 1f);
                CinematicUtil.sound(world, pos, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 3f, 1.1f);
            }

            private void prep(int p) {
                if (p == 0) {
                    spawn();
                    last = pad.clone();
                    place(pad, dir);
                    CinematicUtil.sound(world, pad, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 3f, 1f);
                }
                if (p == 6) {
                    chest(Material.ELYTRA);
                    CinematicUtil.sound(world, pad, Sound.ITEM_ARMOR_EQUIP_ELYTRA, 4f, 1f);
                }
                if (p == 11) {
                    Location feet = pad.toLocation(world);
                    CinematicUtil.sound(world, pad, Sound.ENTITY_WIND_CHARGE_THROW, 4f, 1f);
                    world.spawnParticle(Particle.GUST_EMITTER_SMALL, feet, 1, 0, 0, 0, 0);
                    world.spawnParticle(Particle.CLOUD, feet, 20, 0.5, 0.1, 0.5, 0.1);
                }
                if (p == 13 && wem != null) {
                    CinematicUtil.sound(world, pad, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 4f, 1f);
                    glide(true);
                    Vector lifted = pad.clone().add(new Vector(0, 0.6, 0));
                    place(lifted, new Vector(0, 1, 0).add(dir.clone().multiply(0.3)).normalize());
                    last = lifted.clone();
                }
            }

            private void launch(int f) {
                double u = (f + 1) / (double) CLIMB_TICKS;
                double e = Math.min(1, u + 0.02 * Math.sin(u * Math.PI * 6));
                Vector pos = CinematicUtil.lerp(pad, apex, e);
                double radius = 4.5 * (1 - u * 0.6);
                double ang = u * Math.PI * 3;
                pos.add(r.clone().multiply(radius * (Math.cos(ang) - 1)));
                pos.add(dir.clone().multiply(radius * Math.sin(ang)));

                place(pos, motionLook(pos, new Vector(0, 1, 0)));

                Location pl = pos.toLocation(world);
                world.spawnParticle(Particle.FIREWORK, pl, 4, 0.12, 0.12, 0.12, 0.03);
                world.spawnParticle(Particle.CLOUD, pl, 2, 0.15, 0.15, 0.15, 0.01);
                if (f == 0 || f == 18 || f == 36) boost(pos);
                if (f % 6 == 0) {
                    CinematicUtil.sound(world, pos, Sound.ITEM_ELYTRA_FLYING, 3f, 1f);
                }
                if (f == CLIMB_TICKS - 1 && wem != null) {
                    wem.getEquipment().setItemInOffHand(new ItemStack(Material.AIR));
                }
            }

            private void hover(int h) {
                if (h == 0) {
                    glide(false);
                    chest(Material.NETHERITE_CHESTPLATE);
                    CinematicUtil.sound(world, apex, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 4f, 1f);
                    world.spawnParticle(Particle.CLOUD, apex.toLocation(world), 25, 0.6, 0.6, 0.6, 0.05);
                }
                double fallen = 1.6 * CinematicUtil.ease(h / (double) hover);
                Vector pos = apex.clone().add(new Vector(0, -fallen + Math.sin(h * 0.4) * 0.08, 0));
                Vector look = chestT.clone().subtract(pos).normalize();
                last = pos.clone();
                place(pos, look);

                if (h == hover / 2) {
                    Bukkit.broadcast(plugin.msg("elytramace-sentence", tags));
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_SONIC_CHARGE, 4f, 0.8f);
                }
                if (h % 6 == 0) {
                    world.spawnParticle(Particle.GUST, pos.toLocation(world).add(0, 0.3, 0), 1, 0.4, 0.1, 0.4, 0);
                }
                world.spawnParticle(Particle.ASH, chestT.toLocation(world), 6, 1.5, 1, 1.5, 0);
                if (h % 10 == 0) {
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_HEARTBEAT, 3f, 0.9f);
                }
            }

            private void dive(int d) {
                Vector from = apex.clone().add(new Vector(0, -1.6, 0));
                if (d == 0) {
                    chest(Material.ELYTRA);
                    glide(true);
                    last = from.clone();
                    CinematicUtil.sound(world, from, Sound.ITEM_ARMOR_EQUIP_ELYTRA, 4f, 1f);
                    CinematicUtil.sound(world, from, Sound.ENTITY_PHANTOM_SWOOP, 4f, 0.6f);
                    CinematicUtil.titleAll(plugin, s, "elytramace");
                }
                double u = (d + 1) / (double) DIVE_TICKS;
                double tt = Math.pow(Math.min(1, u), 1.9);
                Vector c1 = from.clone().add(dir.clone().multiply(4)).add(new Vector(0, -height * 0.12, 0));
                Vector c2 = chestT.clone().add(dir.clone().multiply(-3)).add(new Vector(0, height * 0.45, 0));
                Vector pos = CinematicUtil.cubicBezier(from, c1, c2, chestT, tt);

                place(pos, motionLook(pos, chestT.clone().subtract(from)));

                Location pl = pos.toLocation(world);
                world.spawnParticle(Particle.FIREWORK, pl, 3, 0.2, 0.2, 0.2, 0.03);
                world.spawnParticle(Particle.CLOUD, pl, 5, 0.3, 0.3, 0.3, 0.02);
                if (d % 3 == 0) {
                    CinematicUtil.sound(world, pos, Sound.ITEM_ELYTRA_FLYING, 4f, 0.8f + (float) u * 0.8f);
                    CinematicUtil.sound(world, chestT, Sound.ENTITY_PHANTOM_SWOOP, 3f, 0.5f + (float) u);
                }
                if (d == 14) boost(pos);

                if (d == DIVE_TICKS - 6) {
                    glide(false);
                    chest(Material.NETHERITE_CHESTPLATE);
                    CinematicUtil.sound(world, pos, Sound.ITEM_ARMOR_EQUIP_NETHERITE, 4f, 1.2f);
                }
                if (d == DIVE_TICKS - 3 && wem != null) {
                    wem.swingMainHand();
                    CinematicUtil.sound(world, pos, Sound.ITEM_MACE_SMASH_AIR, 4f, 1f);
                }
                if (d == DIVE_TICKS - 1) impact();
            }

            private void impact() {
                Vector standing = tgt.clone();
                if (wem != null && wem.isValid()) {
                    glide(false);
                    place(standing, dir.clone().multiply(-1).setY(0).normalize());
                    wem.swingMainHand();
                }
                Player victim = s.target();
                if (victim != null) manager.hideTarget(victim);

                Location ground = tgt.toLocation(world);
                Material floorMat = world.getBlockAt(tgt.getBlockX(), (int) Math.floor(tgt.getY() - 0.1),
                        tgt.getBlockZ()).getType();
                BlockData debris = (floorMat.isAir() ? Material.DIRT : floorMat).createBlockData();

                world.spawnParticle(Particle.GUST_EMITTER_LARGE, ground.clone().add(0, 1, 0), 3, 0.5, 0.2, 0.5, 0);
                world.spawnParticle(Particle.GUST_EMITTER_LARGE, ground.clone().add(0, 0.3, 0), 2, 1.5, 0.1, 1.5, 0);
                world.spawnParticle(Particle.CRIT, ground.clone().add(0, 1, 0), 60, 1, 1, 1, 0.5);
                world.spawnParticle(Particle.EXPLOSION_EMITTER, ground.clone().add(0, 1, 0), 3, 1.5, 0.5, 1.5, 0);
                world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.5, 0), 200, 2, 0.6, 2, 0.5, debris);
                world.spawnParticle(Particle.SONIC_BOOM, ground.clone().add(0, 1, 0), 1, 0, 0, 0, 0);
                world.spawnParticle(Particle.CLOUD, ground.clone().add(0, 0.5, 0), 60, 1.5, 0.4, 1.5, 0.2);

                CinematicUtil.sound(world, chestT, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 4f, 0.8f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_GENERIC_EXPLODE, 4f, 0.7f);
                CinematicUtil.sound(world, chestT, Sound.ENTITY_WARDEN_SONIC_BOOM, 4f, 0.9f);
                if (lightning) world.strikeLightningEffect(ground);

                Bukkit.broadcast(plugin.msg("elytramace-executed", tags));
            }

            private void after(int k) {
                if (k < SHOCK_TICKS) {
                    double radius = 1.0 + k * 1.2;
                    int points = 40;
                    BlockData debris = Material.DIRT.createBlockData();
                    for (int i = 0; i < points; i++) {
                        double a = 2 * Math.PI * i / points;
                        Location p = tgt.toLocation(world).add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                        world.spawnParticle(Particle.CLOUD, p, 1, 0, 0.2, 0, 0.02);
                        if (k % 2 == 0) world.spawnParticle(Particle.BLOCK, p, 2, 0.1, 0.1, 0.1, 0, debris);
                    }
                }
                if (k % 4 == 0) {
                    world.spawnParticle(Particle.CLOUD, tgt.toLocation(world).add(0, 0.5, 0), 6, 1.2, 0.3, 1.2, 0.02);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}
