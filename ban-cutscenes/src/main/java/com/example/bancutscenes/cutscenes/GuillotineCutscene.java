package com.example.bancutscenes.cutscenes;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.CinematicUtil;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.time.Duration;

public final class GuillotineCutscene implements Cutscene {

    private static final int DEFAULT_DROP_TICK = 80;
    private static final int MIN_DROP_TICK = 40;
    private static final int DROP_DURATION = 4;

    private static final double BLADE_REST_BOTTOM = 2.9;
    private static final double BLADE_HEIGHT = 0.5;
    private static final double NECK_HEIGHT = 1.38;

    private final BanCutscenesPlugin plugin;

    public GuillotineCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "guillotine";
    }

    @Override
    public int order() {
        return 0;
    }

    @Override
    public String validate(Player executor, Player target) {
        if (floorY(target) == null) return "no-ground";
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
        CutsceneManager manager = s.manager();

        Double floor = floorY(target);
        World world = target.getWorld();
        Location tl = target.getLocation();
        double floorY = floor != null ? floor : tl.getY();
        Location origin = new Location(world, tl.getBlockX() + 0.5, floorY, tl.getBlockZ() + 0.5);

        Vector f = new Vector(0, 0, 1);
        if (executor.getWorld().equals(world)) {
            double dx = executor.getLocation().getX() - origin.getX();
            double dz = executor.getLocation().getZ() - origin.getZ();
            if (Math.abs(dx) >= Math.abs(dz) && dx != 0) {
                f = new Vector(Math.signum(dx), 0, 0);
            } else if (dz != 0) {
                f = new Vector(0, 0, Math.signum(dz));
            }
        }
        Vector r = new Vector(-f.getZ(), 0, f.getX());

        Material wood = Material.DARK_OAK_PLANKS;
        Material log = Material.DARK_OAK_LOG;

        box(s, origin, r, f, log, -0.95, 1.9, 0, 0.3, 3.8, 0.3, 0.3);
        box(s, origin, r, f, log, 0.95, 1.9, 0, 0.3, 3.8, 0.3, 0.3);
        box(s, origin, r, f, wood, 0, 3.75, 0, 2.2, 0.3, 0.3, 0.3);
        box(s, origin, r, f, wood, -0.95, 0.1, 0, 0.6, 0.2, 1.0, 0.2);
        box(s, origin, r, f, wood, 0.95, 0.1, 0, 0.6, 0.2, 1.0, 0.2);
        box(s, origin, r, f, wood, 0, NECK_HEIGHT, 0, 1.6, 0.08, 0.35, 0.35);
        box(s, origin, r, f, Material.BARREL, 0, 0.3, 0.95, 0.6, 0.6, 0.6, 0.6);

        Part blade = box(s, origin, r, f, Material.IRON_BLOCK, 0,
                BLADE_REST_BOTTOM + BLADE_HEIGHT / 2, 0, 1.5, BLADE_HEIGHT, 0.05, 0.5);
        Part weight = box(s, origin, r, f, Material.DEEPSLATE_BRICKS, 0,
                BLADE_REST_BOTTOM + BLADE_HEIGHT + 0.1, 0, 1.5, 0.2, 0.3, 0.3);

        manager.freeze(target);
        manager.freeze(executor);

        TagResolver tags = TagResolver.resolver(
                Placeholder.unparsed("player", s.targetName()),
                Placeholder.unparsed("executor", s.executorName()),
                Placeholder.unparsed("reason", s.reason()));

        Bukkit.broadcast(plugin.msg("intro", tags));
        Title title = Title.title(plugin.msg("title", tags), plugin.msg("subtitle", tags),
                Title.Times.times(Duration.ofMillis(400), Duration.ofSeconds(3), Duration.ofMillis(600)));
        for (Player online : Bukkit.getOnlinePlayers()) {
            online.showTitle(title);
            online.playSound(online.getLocation(), Sound.BLOCK_BELL_USE, 0.7f, 0.6f);
        }
        world.playSound(origin, Sound.BLOCK_ANVIL_PLACE, 2f, 0.6f);

        final int aftermath = Math.max(0, plugin.getConfig().getInt("guillotine.aftermath-ticks", 40));

        final int dropTick = s.durationTicks() > 0
                ? Math.max(MIN_DROP_TICK, s.durationTicks() - DROP_DURATION - aftermath)
                : DEFAULT_DROP_TICK;
        final int impactTick = dropTick + DROP_DURATION;
        final int sentenceTick = dropTick * 5 / 8;
        final int swingTick = Math.max(sentenceTick + 1, dropTick - 5);
        final int firstBellTick = dropTick * 5 / 16;
        final boolean lightning = plugin.getConfig().getBoolean("guillotine.lightning", true);
        final Location center = origin;
        final Vector forward = f.clone();

        s.setTask(new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < dropTick && t % 4 == 0) {
                    world.spawnParticle(Particle.ASH, center.clone().add(0, 1.5, 0), 10, 1.5, 1.2, 1.5, 0);
                }
                if (t == firstBellTick || t == sentenceTick) {
                    world.playSound(center, Sound.BLOCK_BELL_USE, 2f, 0.5f);
                }

                if (t == sentenceTick) {
                    Bukkit.broadcast(plugin.msg("sentence", tags));
                }

                if (t == swingTick) {
                    Player ex = s.executor();
                    if (ex != null) ex.swingMainHand();
                    world.playSound(center, Sound.BLOCK_LEVER_CLICK, 2f, 0.7f);
                }

                if (t == dropTick) {
                    drop(blade, weight);
                    world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 2f, 0.5f);
                }

                if (t == impactTick) {
                    impact(s, center, forward, lightning, tags);
                }

                if (t >= impactTick + aftermath) {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }

    private void drop(Part blade, Part weight) {
        double dy = BLADE_REST_BOTTOM - NECK_HEIGHT;
        slide(blade, -dy);
        slide(weight, -dy);
    }

    private void slide(Part part, double dy) {
        for (Cell cell : part.cells()) {
            Vector3f moved = new Vector3f(cell.translation()).add(0, (float) dy, 0);
            cell.display().setInterpolationDelay(0);
            cell.display().setInterpolationDuration(DROP_DURATION);
            cell.display().setTransformation(
                    new Transformation(moved, new Quaternionf(), cell.scale(), new Quaternionf()));
        }
    }

    private void impact(CutsceneSession s, Location origin, Vector forward, boolean lightning, TagResolver tags) {
        World world = origin.getWorld();
        Location neck = origin.clone().add(0, NECK_HEIGHT + 0.1, 0);

        world.playSound(origin, Sound.BLOCK_ANVIL_LAND, 2f, 0.8f);
        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_CRIT, 2f, 0.6f);
        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 2f, 0.8f);
        if (lightning) {
            world.strikeLightningEffect(origin);
        }

        world.spawnParticle(Particle.BLOCK, neck, 80, 0.25, 0.2, 0.25, 0.1,
                Material.REDSTONE_BLOCK.createBlockData());
        world.spawnParticle(Particle.DUST, neck, 50, 0.3, 0.3, 0.3, 0,
                new Particle.DustOptions(Color.fromRGB(150, 0, 0), 1.6f));
        world.spawnParticle(Particle.SWEEP_ATTACK, neck, 3, 0.3, 0.1, 0.3, 0);

        Player target = s.target();
        if (target != null) {

            s.manager().hideTarget(target);

            ItemStack skull = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) skull.getItemMeta();
            meta.setOwningPlayer(target);
            skull.setItemMeta(meta);

            Item head = world.dropItem(neck, skull);
            head.setPickupDelay(Short.MAX_VALUE);
            head.setCanPlayerPickup(false);
            head.setCanMobPickup(false);
            head.setUnlimitedLifetime(true);
            head.setPersistent(false);
            head.setVelocity(forward.clone().multiply(0.18).setY(0.22));
            s.track(head);
        }

        Bukkit.broadcast(plugin.msg("executed", tags));
    }

    private record Cell(BlockDisplay display, Vector3f translation, Vector3f scale) {}

    private record Part(java.util.List<Cell> cells) {}

    private Part box(CutsceneSession s, Location origin, Vector r, Vector f, Material material,
                     double cu, double cv, double cw, double su, double sv, double sw, double tile) {
        int nu = Math.max(1, (int) Math.round(su / tile));
        int nv = Math.max(1, (int) Math.round(sv / tile));
        int nw = Math.max(1, (int) Math.round(sw / tile));
        double du = su / nu, dv = sv / nv, dw = sw / nw;

        Vector3f scale = new Vector3f(
                (float) (Math.abs(r.getX()) * du + Math.abs(f.getX()) * dw),
                (float) dv,
                (float) (Math.abs(r.getZ()) * du + Math.abs(f.getZ()) * dw));

        java.util.List<Cell> cells = new java.util.ArrayList<>(nu * nv * nw);
        for (int i = 0; i < nu; i++) {
            for (int j = 0; j < nv; j++) {
                for (int k = 0; k < nw; k++) {
                    double lu = cu - su / 2 + (i + 0.5) * du;
                    double lv = cv - sv / 2 + (j + 0.5) * dv;
                    double lw = cw - sw / 2 + (k + 0.5) * dw;
                    Vector center = r.clone().multiply(lu).add(new Vector(0, lv, 0)).add(f.clone().multiply(lw));

                    Vector3f translation = new Vector3f(
                            (float) (center.getX() - scale.x / 2),
                            (float) (center.getY() - scale.y / 2),
                            (float) (center.getZ() - scale.z / 2));

                    BlockDisplay display = origin.getWorld().spawn(origin, BlockDisplay.class, d -> {
                        d.setBlock(material.createBlockData());
                        d.setTransformation(new Transformation(translation, new Quaternionf(), scale, new Quaternionf()));
                        d.setBrightness(new Display.Brightness(15, 15));
                        d.setPersistent(false);
                    });
                    s.track(display);
                    cells.add(new Cell(display, translation, scale));
                }
            }
        }
        return new Part(cells);
    }

    private static float yawToward(Vector direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.getX(), direction.getZ()));
    }

    private static Double floorY(Player player) {
        Location loc = player.getLocation();
        RayTraceResult hit = loc.getWorld().rayTraceBlocks(
                loc.clone().add(0, 0.1, 0), new Vector(0, -1, 0), 3.0,
                FluidCollisionMode.NEVER, true);
        return hit == null ? null : hit.getHitPosition().getY();
    }

    private static double groundY(World world, double x, double y, double z, double fallback) {
        for (int dy = 2; dy >= -4; dy--) {
            int by = (int) Math.floor(y) + dy;
            if (!world.getBlockAt((int) Math.floor(x), by, (int) Math.floor(z)).isPassable()) {
                boolean feet = world.getBlockAt((int) Math.floor(x), by + 1, (int) Math.floor(z)).isPassable();
                boolean head = world.getBlockAt((int) Math.floor(x), by + 2, (int) Math.floor(z)).isPassable();
                if (feet && head) {
                    return by + 1;
                }
            }
        }
        return fallback;
    }
}
