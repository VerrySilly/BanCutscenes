package com.example.bancutscenes.cutscenes;

import com.example.bancutscenes.BanCutscenesPlugin;
import com.example.bancutscenes.CinematicUtil;
import com.example.bancutscenes.Cutscene;
import com.example.bancutscenes.CutsceneManager;
import com.example.bancutscenes.CutsceneSession;

import io.papermc.paper.datacomponent.item.ResolvableProfile;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.concurrent.ThreadLocalRandom;

/**
 * Tusk ACT 4 (JoJo's Bizarre Adventure: Steel Ball Run) ban cutscene.
 *
 * Timeline:
 *  1. Tusk appears next to the executor and dashes to the victim.
 *  2. Tusk grabs the victim and launches them into the air.
 *  3. Midair ORA barrage.
 *  4. The executor fires 3 blue nail shots at the victim.
 *  5. Tusk slams the victim into the ground, then another barrage.
 *  6. Tusk sinks into the ground, emerges behind the victim and punches them away.
 *  7. The victim is sent flying, then the ban / kick is applied.
 */
public final class TuskCutscene implements Cutscene {

    // ---- timeline (ticks) -------------------------------------------------
    private static final int SUMMON = 16;
    private static final int DASH = 12;
    private static final int GRAB = 6;
    private static final int LAUNCH = 16;
    private static final int BARRAGE_AIR = 38;
    private static final int NAILS = 42;
    private static final int SLAM = 8;
    private static final int BARRAGE_GROUND = 34;
    private static final int VANISH = 16;
    private static final int BEHIND = 22;
    private static final int FLIGHT = 36;

    private static final int E_SUMMON = SUMMON;
    private static final int E_DASH = E_SUMMON + DASH;
    private static final int E_GRAB = E_DASH + GRAB;
    private static final int E_LAUNCH = E_GRAB + LAUNCH;
    private static final int E_BARRAGE_AIR = E_LAUNCH + BARRAGE_AIR;
    private static final int E_NAILS = E_BARRAGE_AIR + NAILS;
    private static final int E_SLAM = E_NAILS + SLAM;
    private static final int E_BARRAGE_GROUND = E_SLAM + BARRAGE_GROUND;
    private static final int E_VANISH = E_BARRAGE_GROUND + VANISH;
    private static final int E_BEHIND = E_VANISH + BEHIND;
    private static final int E_FLIGHT = E_BEHIND + FLIGHT;

    // nail shots: start tick (inside the NAILS phase) and travel time
    private static final int[] SHOT_START = {8, 21, 34};
    private static final int SHOT_TICKS = 5;

    private static final double AIR_HEIGHT = 6.5;
    private static final double TUSK_SCALE = 1.3;

    private static final Particle.DustOptions BLUE = new Particle.DustOptions(Color.fromRGB(120, 205, 255), 1.3f);
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(255, 200, 40), 1.2f);
    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(255, 120, 170), 1.4f);

    private static final String[] ORA = {"ORA!", "ORA ORA!", "ORAORAORA!", "ORA!!", "ORARARARA!"};

    private final BanCutscenesPlugin plugin;

    public TuskCutscene(BanCutscenesPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String id() {
        return "tusk";
    }

    @Override
    public int order() {
        return 6;
    }

    @Override
    public String displayName() {
        return "Tusk ACT 4";
    }

    @Override
    public String validate(Player executor, Player target) {
        if (!executor.getWorld().equals(target.getWorld())) return "different-world";
        if (CinematicUtil.floorY(target) == null) return "no-ground";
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
        final double floorY = floor != null ? floor : tl.getY();
        final Vector tgt = new Vector(tl.getBlockX() + 0.5, floorY, tl.getBlockZ() + 0.5);

        // dir = executor -> victim (flat)
        Vector dirTmp = new Vector(0, 0, 1);
        Vector d0 = tgt.clone().subtract(executor.getLocation().toVector()).setY(0);
        if (d0.lengthSquared() > 1) dirTmp = d0.normalize();
        final Vector dir = dirTmp;
        final Vector r = CinematicUtil.right(dir).normalize();

        // look = where the victim is facing (flat) - "behind the victim" is relative to this
        Vector lookTmp = tl.getDirection().setY(0);
        if (lookTmp.lengthSquared() < 1e-4) lookTmp = dir.clone();
        final Vector look = lookTmp.normalize();

        final Vector up = new Vector(0, 1, 0);
        final Vector executorFeet = executor.getLocation().toVector();
        final Vector tuskStart = executorFeet.clone().add(r.clone().multiply(1.4));
        final Vector grabPos = tgt.clone().add(dir.clone().multiply(-1.4));
        final Vector apex = tgt.clone().add(up.clone().multiply(AIR_HEIGHT));
        final Vector apexDrift = dir.clone().multiply(1.2);

        // landing spot after the slam (victim drifted away from Tusk during the barrage)
        final double lx = tgt.getX() + dir.getX() * 1.2;
        final double lz = tgt.getZ() + dir.getZ() * 1.2;
        final double landY = CinematicUtil.groundY(world, lx, tgt.getY(), lz, tgt.getY());
        final Vector landing = new Vector(lx, landY, lz);
        final Vector tuskGround = landing.clone().add(r.clone().multiply(1.5));
        final Vector behind = landing.clone().add(look.clone().multiply(-2.1));
        final double behindY = CinematicUtil.groundY(world, behind.getX(), landY, behind.getZ(), landY);

        Material floorMat = world.getBlockAt((int) Math.floor(lx), (int) Math.floor(landY - 0.1),
                (int) Math.floor(lz)).getType();
        final BlockData debris = (floorMat.isAir() ? Material.DIRT : floorMat).createBlockData();

        final int aftermath = Math.max(20, plugin.getConfig().getInt("tusk.aftermath-ticks", 40));
        final int endTick = E_FLIGHT + aftermath;

        CinematicUtil.holdActors(s);

        final TagResolver tags = CinematicUtil.tags(s);
        Bukkit.broadcast(plugin.msg("tusk-intro", tags));

        s.setTask(new BukkitRunnable() {
            int t = 0;
            Mannequin tusk;
            Mannequin doll;
            Vector dollPos = tgt.clone();
            Vector kick = new Vector(0, 0, 0);
            Vector tuskPos = tuskStart.clone();
            Vector flightOrigin = landing.clone();

            @Override
            public void run() {
                if (s.isFinished()) {
                    cancel();
                    return;
                }

                if (t < E_SUMMON) {
                    summon(t);
                } else if (t < E_DASH) {
                    dash(t - E_SUMMON);
                } else if (t < E_GRAB) {
                    grab(t - E_DASH);
                } else if (t < E_LAUNCH) {
                    launch(t - E_GRAB);
                } else if (t < E_BARRAGE_AIR) {
                    barrageAir(t - E_LAUNCH);
                } else if (t < E_NAILS) {
                    nails(t - E_BARRAGE_AIR);
                } else if (t < E_SLAM) {
                    slam(t - E_NAILS);
                } else if (t < E_BARRAGE_GROUND) {
                    barrageGround(t - E_SLAM);
                } else if (t < E_VANISH) {
                    vanish(t - E_BARRAGE_GROUND);
                } else if (t < E_BEHIND) {
                    behind(t - E_VANISH);
                } else if (t < E_FLIGHT) {
                    flight(t - E_BEHIND);
                } else if (t < endTick) {
                    after(t - E_FLIGHT);
                } else {
                    cancel();
                    s.finish(true);
                    return;
                }
                t++;
            }

            // ---------------------------------------------------------------
            // helpers
            // ---------------------------------------------------------------

            private ItemStack pink(Material material, int rgb) {
                ItemStack item = new ItemStack(material);
                LeatherArmorMeta meta = (LeatherArmorMeta) item.getItemMeta();
                meta.setColor(Color.fromRGB(rgb));
                item.setItemMeta(meta);
                return item;
            }

            private void spawnTusk(Vector pos, float yaw) {
                Location loc = pos.toLocation(world);
                loc.setYaw(yaw);
                tusk = world.spawn(loc, Mannequin.class, m -> {
                    m.setDescription(Component.text("Tusk ACT 4", TextColor.color(0xFF7AA8)));
                    m.setImmovable(true);
                    m.setGravity(false);
                    m.setInvulnerable(true);
                    m.setSilent(true);
                    m.setPersistent(false);
                    AttributeInstance scale = m.getAttribute(Attribute.SCALE);
                    if (scale != null) scale.setBaseValue(TUSK_SCALE);
                    EntityEquipment eq = m.getEquipment();
                    eq.setHelmet(pink(Material.LEATHER_HELMET, 0xE8789F));
                    eq.setChestplate(pink(Material.LEATHER_CHESTPLATE, 0xE8789F));
                    eq.setLeggings(pink(Material.LEATHER_LEGGINGS, 0xD8608C));
                    eq.setBoots(pink(Material.LEATHER_BOOTS, 0xE0B020));
                });
                s.track(tusk);
            }

            private void spawnDoll(Vector pos, float yaw) {
                Location loc = pos.toLocation(world);
                loc.setYaw(yaw);
                final String name = s.targetName();
                doll = world.spawn(loc, Mannequin.class, m -> {
                    m.setProfile(ResolvableProfile.resolvableProfile().name(name).build());
                    m.setDescription(Component.text(name, NamedTextColor.RED));
                    m.setImmovable(true);
                    m.setGravity(false);
                    m.setInvulnerable(true);
                    m.setSilent(true);
                    m.setPersistent(false);
                });
                s.track(doll);
            }

            private void place(Mannequin m, Vector pos, float yaw, float pitch) {
                if (m == null || !m.isValid()) return;
                Location loc = pos.toLocation(world);
                loc.setYaw(yaw);
                loc.setPitch(pitch);
                m.teleport(loc);
            }

            private void glide(Mannequin m, boolean on) {
                if (m == null || !m.isValid()) return;
                m.setGliding(on);
                m.setPose(on ? Pose.FALL_FLYING : Pose.STANDING, on);
            }

            private float yawTo(Vector from, Vector to) {
                Vector v = to.clone().subtract(from).setY(0);
                if (v.lengthSquared() < 1e-6) return CinematicUtil.yaw(dir);
                return CinematicUtil.yaw(v.normalize());
            }

            private void swing(int f) {
                if (tusk == null || !tusk.isValid()) return;
                if (f % 2 == 0) tusk.swingMainHand();
                else tusk.swingOffHand();
            }

            private void ora(int f) {
                if (f % 3 != 0) return;
                Component text = Component.text(ORA[ThreadLocalRandom.current().nextInt(ORA.length)],
                        TextColor.color(0xFF7AA8));
                for (Player p : Bukkit.getOnlinePlayers()) p.sendActionBar(text);
            }

            private Vector jitter(double amount) {
                ThreadLocalRandom rnd = ThreadLocalRandom.current();
                return new Vector(rnd.nextDouble(-amount, amount), rnd.nextDouble(-amount, amount),
                        rnd.nextDouble(-amount, amount));
            }

            private Vector chest(Vector pos) {
                return pos.clone().add(new Vector(0, 1.0, 0));
            }

            private void hitFx(Vector at, int f, boolean heavy) {
                Location l = at.toLocation(world);
                world.spawnParticle(Particle.CRIT, l, heavy ? 40 : 8, 0.4, 0.4, 0.4, 0.4);
                world.spawnParticle(Particle.DAMAGE_INDICATOR, l, heavy ? 6 : 1, 0.3, 0.3, 0.3, 0);
                world.spawnParticle(Particle.DUST, l, heavy ? 20 : 4, 0.5, 0.5, 0.5, 0, PINK);
                world.spawnParticle(Particle.DUST, l, heavy ? 15 : 3, 0.5, 0.5, 0.5, 0, GOLD);
                if (f % 2 == 0) {
                    float pitch = 0.8f + ThreadLocalRandom.current().nextFloat() * 0.5f;
                    CinematicUtil.sound(world, at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 3f, pitch);
                }
                if (f % 6 == 0) {
                    CinematicUtil.sound(world, at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 3f, 0.9f);
                }
                if (heavy) {
                    world.spawnParticle(Particle.EXPLOSION, l, 3, 0.5, 0.5, 0.5, 0);
                    CinematicUtil.sound(world, at, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 4f, 0.8f);
                    CinematicUtil.sound(world, at, Sound.ENTITY_GENERIC_EXPLODE, 3f, 1.2f);
                }
            }

            private void goldRing(Vector center, double radius, double y, int points) {
                for (int i = 0; i < points; i++) {
                    double a = 2 * Math.PI * i / points;
                    Location p = center.toLocation(world).add(Math.cos(a) * radius, y, Math.sin(a) * radius);
                    world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, GOLD);
                }
            }

            private Vector hand() {
                Player ex = s.executor();
                Vector base = ex != null ? ex.getEyeLocation().toVector() : executorFeet.clone().add(new Vector(0, 1.6, 0));
                return base.add(dir.clone().multiply(0.5)).add(r.clone().multiply(0.35)).add(new Vector(0, -0.3, 0));
            }

            private void aimExecutor(Vector at) {
                Player ex = s.executor();
                if (ex == null) return;
                Vector v = at.clone().subtract(ex.getEyeLocation().toVector());
                if (v.lengthSquared() < 1e-6) return;
                v.normalize();
                ex.setRotation(CinematicUtil.yaw(v), CinematicUtil.pitch(v));
            }

            /** Blue spinning "nail" projectile: helix + rings, drawn between u0 and u1 of the path a->b. */
            private void drawNail(Vector a, Vector b, double u0, double u1) {
                Vector d = b.clone().subtract(a);
                double len = d.length();
                if (len < 1e-4) return;
                Vector n = d.clone().normalize();
                Vector n1 = n.clone().crossProduct(up);
                if (n1.lengthSquared() < 1e-4) n1 = new Vector(1, 0, 0);
                n1.normalize();
                Vector n2 = n.clone().crossProduct(n1).normalize();

                for (double x = len * u0; x < len * u1; x += 0.2) {
                    double ph = x * 2.6;
                    Vector p = a.clone().add(n.clone().multiply(x))
                            .add(n1.clone().multiply(Math.cos(ph) * 0.3))
                            .add(n2.clone().multiply(Math.sin(ph) * 0.3));
                    world.spawnParticle(Particle.DUST, p.toLocation(world), 1, 0, 0, 0, 0, BLUE);
                }
                Vector head = a.clone().add(n.clone().multiply(len * u1));
                for (int i = 0; i < 14; i++) {
                    double ang = 2 * Math.PI * i / 14;
                    Vector p = head.clone()
                            .add(n1.clone().multiply(Math.cos(ang) * 0.45))
                            .add(n2.clone().multiply(Math.sin(ang) * 0.45));
                    world.spawnParticle(Particle.DUST, p.toLocation(world), 1, 0, 0, 0, 0, BLUE);
                }
                world.spawnParticle(Particle.ELECTRIC_SPARK, head.toLocation(world), 3, 0.1, 0.1, 0.1, 0.05);
            }

            // ---------------------------------------------------------------
            // 1. Summon: Tusk appears next to the executor (golden rotation)
            // ---------------------------------------------------------------
            private void summon(int f) {
                if (f == 0) {
                    spawnTusk(tuskStart, CinematicUtil.yaw(dir));
                    place(tusk, tuskStart, CinematicUtil.yaw(dir), 0);
                    aimExecutor(tgt.clone().add(new Vector(0, 1.2, 0)));
                    CinematicUtil.sound(world, tuskStart, Sound.BLOCK_BEACON_ACTIVATE, 3f, 1.7f);
                    CinematicUtil.sound(world, tuskStart, Sound.ENTITY_ENDERMAN_TELEPORT, 3f, 1.4f);
                }
                double rise = (f / (double) SUMMON) * 2.6;
                for (int k = 0; k < 2; k++) {
                    double a = f * 0.7 + k * Math.PI;
                    Location p = tuskStart.toLocation(world).add(Math.cos(a) * 0.9, rise, Math.sin(a) * 0.9);
                    world.spawnParticle(Particle.DUST, p, 2, 0.05, 0.05, 0.05, 0, GOLD);
                    world.spawnParticle(Particle.END_ROD, p, 1, 0, 0, 0, 0);
                }
                world.spawnParticle(Particle.DUST, tuskStart.toLocation(world).add(0, 1.4, 0), 3, 0.6, 0.9, 0.6, 0, PINK);
                if (f % 5 == 0) {
                    CinematicUtil.sound(world, tuskStart, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 2f, 0.8f + f * 0.04f);
                }
            }

            // ---------------------------------------------------------------
            // 2. Dash toward the victim
            // ---------------------------------------------------------------
            private void dash(int f) {
                if (f == 0) {
                    CinematicUtil.sound(world, tuskStart, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 3f, 0.7f);
                    CinematicUtil.sound(world, tuskStart, Sound.ENTITY_PHANTOM_SWOOP, 3f, 1.2f);
                }
                double u = CinematicUtil.ease((f + 1) / (double) DASH);
                tuskPos = CinematicUtil.lerp(tuskStart, grabPos, u);
                place(tusk, tuskPos, CinematicUtil.yaw(dir), 0);
                Location tl2 = tuskPos.toLocation(world).add(0, 1.2, 0);
                world.spawnParticle(Particle.CLOUD, tl2, 4, 0.3, 0.5, 0.3, 0.02);
                world.spawnParticle(Particle.DUST, tl2, 6, 0.4, 0.7, 0.4, 0, GOLD);
                world.spawnParticle(Particle.DUST, tl2, 4, 0.4, 0.7, 0.4, 0, PINK);
            }

            // ---------------------------------------------------------------
            // 3. Grab
            // ---------------------------------------------------------------
            private void grab(int f) {
                if (f == 0) {
                    Player victim = s.target();
                    if (victim != null) manager.hideTarget(victim);
                    spawnDoll(tgt, CinematicUtil.yaw(look));
                    dollPos = tgt.clone();
                    if (tusk != null && tusk.isValid()) tusk.swingMainHand();
                    hitFx(chest(tgt), 0, true);
                    CinematicUtil.sound(world, tgt, Sound.ITEM_ARMOR_EQUIP_CHAIN, 3f, 0.6f);
                }
                place(tusk, grabPos, CinematicUtil.yaw(dir), 0);
                place(doll, tgt.clone().add(jitter(0.06)), CinematicUtil.yaw(look), 0);
                world.spawnParticle(Particle.DUST, chest(tgt).toLocation(world), 6, 0.4, 0.5, 0.4, 0, GOLD);
            }

            // ---------------------------------------------------------------
            // 4. Launch into the air
            // ---------------------------------------------------------------
            private void launch(int f) {
                if (f == 0) {
                    CinematicUtil.titleAll(plugin, s, "tusk");
                    CinematicUtil.sound(world, tgt, Sound.ENTITY_WIND_CHARGE_WIND_BURST, 4f, 1f);
                    CinematicUtil.sound(world, tgt, Sound.ITEM_MACE_SMASH_AIR, 4f, 0.8f);
                    world.spawnParticle(Particle.GUST_EMITTER_SMALL, tgt.toLocation(world).add(0, 0.5, 0), 1, 0, 0, 0, 0);
                    glide(doll, true);
                    if (tusk != null && tusk.isValid()) tusk.swingMainHand();
                }
                double u = (f + 1) / (double) LAUNCH;
                double e = 1 - (1 - u) * (1 - u);
                dollPos = tgt.clone().add(up.clone().multiply(AIR_HEIGHT * e));
                float pitch = (float) (-55 + 35 * e);
                place(doll, dollPos, CinematicUtil.yaw(dir.clone().multiply(-1)), pitch);
                Vector tp = dollPos.clone().add(dir.clone().multiply(-1.4)).add(new Vector(0, -0.5, 0));
                tuskPos = tp;
                place(tusk, tp, CinematicUtil.yaw(dir), 0);
                Location dl = dollPos.toLocation(world).add(0, 0.8, 0);
                world.spawnParticle(Particle.CLOUD, dl, 5, 0.3, 0.3, 0.3, 0.02);
                world.spawnParticle(Particle.DUST, dl, 5, 0.4, 0.4, 0.4, 0, PINK);
                world.spawnParticle(Particle.DUST, dl, 5, 0.4, 0.4, 0.4, 0, GOLD);
            }

            // ---------------------------------------------------------------
            // 5. Midair barrage
            // ---------------------------------------------------------------
            private void barrageAir(int f) {
                if (f == 0) {
                    Bukkit.broadcast(plugin.msg("tusk-sentence", tags));
                }
                double u = f / (double) BARRAGE_AIR;
                dollPos = apex.clone().add(apexDrift.clone().multiply(u)).add(jitter(0.12));
                place(doll, dollPos, CinematicUtil.yaw(dir.clone().multiply(-1)), -20f);
                Vector tp = dollPos.clone().add(dir.clone().multiply(-1.4 + 0.2 * Math.sin(f * 1.3)))
                        .add(new Vector(0, -0.5, 0));
                tuskPos = tp;
                place(tusk, tp, CinematicUtil.yaw(dir), 0);
                swing(f);
                hitFx(chest(dollPos), f, false);
                ora(f);
                if (f == BARRAGE_AIR - 1) {
                    hitFx(chest(dollPos), 0, true);
                    kick = dir.clone().multiply(0.5).add(new Vector(0, 0.2, 0));
                }
            }

            // ---------------------------------------------------------------
            // 6. Three blue nail shots from the executor
            // ---------------------------------------------------------------
            private void nails(int k) {
                Vector hover = apex.clone().add(apexDrift).add(new Vector(0, Math.sin(k * 0.3) * 0.12, 0));
                kick.multiply(0.8);
                dollPos = hover.clone().add(kick);
                place(doll, dollPos, CinematicUtil.yaw(dir.clone().multiply(-1)), -15f);

                // Tusk steps aside so the shots have a clear line
                double side = CinematicUtil.ease(Math.min(1.0, k / 6.0));
                Vector from = hover.clone().add(dir.clone().multiply(-1.4)).add(new Vector(0, -0.5, 0));
                Vector to = hover.clone().add(r.clone().multiply(2.4)).add(dir.clone().multiply(-0.6))
                        .add(new Vector(0, -0.5, 0));
                tuskPos = CinematicUtil.lerp(from, to, side);
                place(tusk, tuskPos, yawTo(tuskPos, dollPos), 0);

                aimExecutor(chest(dollPos));

                for (int i = 0; i < SHOT_START.length; i++) {
                    int start = SHOT_START[i];
                    Vector h = hand();
                    if (k >= start - 5 && k < start) {
                        // charge: glowing blue nail
                        world.spawnParticle(Particle.DUST, h.toLocation(world), 4, 0.12, 0.12, 0.12, 0, BLUE);
                        if (k == start - 5) {
                            CinematicUtil.sound(world, h, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 3f, 1.6f);
                        }
                    }
                    if (k >= start && k < start + SHOT_TICKS) {
                        int f = k - start;
                        if (f == 0) {
                            Player ex = s.executor();
                            if (ex != null) ex.swingMainHand();
                            CinematicUtil.sound(world, h, Sound.ENTITY_ARROW_SHOOT, 3f, 1.8f);
                            CinematicUtil.sound(world, h, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 3f, 2f);
                        }
                        double u0 = f / (double) SHOT_TICKS;
                        double u1 = (f + 1) / (double) SHOT_TICKS;
                        drawNail(h, chest(dollPos), u0, u1);
                        if (f == SHOT_TICKS - 1) {
                            Vector hit = chest(dollPos);
                            Location hl = hit.toLocation(world);
                            world.spawnParticle(Particle.CRIT, hl, 30, 0.4, 0.4, 0.4, 0.5);
                            world.spawnParticle(Particle.ELECTRIC_SPARK, hl, 30, 0.5, 0.5, 0.5, 0.3);
                            world.spawnParticle(Particle.DUST, hl, 30, 0.5, 0.5, 0.5, 0, BLUE);
                            world.spawnParticle(Particle.FLASH, hl, 1, 0, 0, 0, 0, Color.fromRGB(150, 220, 255));
                            CinematicUtil.sound(world, hit, Sound.ENTITY_ARROW_HIT_PLAYER, 3f, 1.4f);
                            CinematicUtil.sound(world, hit, Sound.ENTITY_PLAYER_ATTACK_CRIT, 3f, 1.1f);
                            kick = dir.clone().multiply(0.3).add(new Vector(0, 0.25, 0)).add(jitter(0.1));
                        }
                    }
                }
            }

            // ---------------------------------------------------------------
            // 7. Ground slam
            // ---------------------------------------------------------------
            private void slam(int f) {
                Vector from = apex.clone().add(apexDrift);
                Vector end = landing.clone().add(new Vector(0, 0.35, 0));
                double u = (f + 1) / (double) SLAM;
                double ud = u * u;
                dollPos = CinematicUtil.lerp(from, end, ud);
                float pitch = (float) (-15 + 75 * Math.min(1, u * 1.2));
                if (f == SLAM - 1) pitch = 0f;
                place(doll, dollPos, CinematicUtil.yaw(dir.clone().multiply(-1)), pitch);

                Vector tFrom = tuskPos.clone();
                Vector tTo = landing.clone().add(dir.clone().multiply(-0.9)).add(new Vector(0, 0.2, 0));
                Vector tp = CinematicUtil.lerp(tFrom, tTo, ud);
                if (f == 0) {
                    CinematicUtil.sound(world, dollPos, Sound.ENTITY_PHANTOM_SWOOP, 4f, 0.6f);
                    if (tusk != null && tusk.isValid()) tusk.swingMainHand();
                }
                tuskPos = tp;
                place(tusk, tp, CinematicUtil.yaw(dir), 0);
                world.spawnParticle(Particle.CLOUD, dollPos.toLocation(world).add(0, 0.8, 0), 6, 0.3, 0.5, 0.3, 0.05);
                world.spawnParticle(Particle.DUST, dollPos.toLocation(world).add(0, 0.8, 0), 6, 0.3, 0.5, 0.3, 0, PINK);

                if (f == SLAM - 1) {
                    Location g = landing.toLocation(world);
                    world.spawnParticle(Particle.EXPLOSION_EMITTER, g.clone().add(0, 0.5, 0), 2, 0.8, 0.2, 0.8, 0);
                    world.spawnParticle(Particle.BLOCK, g.clone().add(0, 0.4, 0), 220, 1.6, 0.4, 1.6, 0.5, debris);
                    world.spawnParticle(Particle.GUST_EMITTER_LARGE, g.clone().add(0, 0.3, 0), 1, 0, 0, 0, 0);
                    CinematicUtil.sound(world, landing, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 5f, 0.8f);
                    CinematicUtil.sound(world, landing, Sound.ENTITY_GENERIC_EXPLODE, 5f, 0.7f);
                    CinematicUtil.sound(world, landing, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 4f, 0.6f);
                }
            }

            private void shockRing(int k) {
                double radius = 1 + k * 0.9;
                for (int i = 0; i < 32; i++) {
                    double a = 2 * Math.PI * i / 32;
                    Location p = landing.toLocation(world).add(Math.cos(a) * radius, 0.3, Math.sin(a) * radius);
                    world.spawnParticle(Particle.CLOUD, p, 1, 0, 0.1, 0, 0.02);
                    if (k % 2 == 0) world.spawnParticle(Particle.BLOCK, p, 2, 0.1, 0.1, 0.1, 0, debris);
                }
            }

            // ---------------------------------------------------------------
            // 8. Ground barrage
            // ---------------------------------------------------------------
            private void barrageGround(int f) {
                if (f < 8) shockRing(f);
                Vector doll0 = landing.clone().add(new Vector(0, 0.35, 0));
                boolean hitTick = f % 2 == 0;
                double bounce = hitTick ? 0.18 : 0.0;
                dollPos = doll0.clone().add(jitter(0.07)).add(new Vector(0, bounce, 0));
                place(doll, dollPos, CinematicUtil.yaw(dir.clone().multiply(-1)), 0f);

                // Tusk steps next to the victim, facing them
                double settle = CinematicUtil.ease(Math.min(1.0, f / 5.0));
                tuskPos = CinematicUtil.lerp(tuskPos, tuskGround.clone().add(new Vector(0, 0, 0)), settle * 0.5);
                tuskPos.setY(landing.getY() + 0.0);
                place(tusk, tuskPos, yawTo(tuskPos, doll0), 0);
                swing(f);
                hitFx(chest(doll0).add(new Vector(0, -0.5, 0)), f, false);
                if (hitTick) {
                    world.spawnParticle(Particle.BLOCK, landing.toLocation(world).add(0, 0.3, 0), 10, 0.6, 0.1, 0.6, 0.2, debris);
                }
                ora(f);
                if (f == BARRAGE_GROUND - 1) {
                    hitFx(chest(doll0).add(new Vector(0, -0.5, 0)), 0, true);
                    world.spawnParticle(Particle.BLOCK, landing.toLocation(world).add(0, 0.4, 0), 120, 1.4, 0.3, 1.4, 0.4, debris);
                }
            }

            // ---------------------------------------------------------------
            // 9. Tusk vanishes into the ground
            // ---------------------------------------------------------------
            private void vanish(int f) {
                Vector doll0 = landing.clone().add(new Vector(0, 0.35, 0));
                place(doll, doll0.clone().add(jitter(0.02)), CinematicUtil.yaw(dir.clone().multiply(-1)), 0f);

                double u = CinematicUtil.ease((f + 1) / (double) VANISH);
                Vector tp = tuskPos.clone().add(new Vector(0, -2.8 * u, 0));
                place(tusk, tp, yawTo(tuskPos, doll0), 0);

                Location g = tuskPos.toLocation(world).add(0, 0.2, 0);
                world.spawnParticle(Particle.BLOCK, g, 10, 0.5, 0.1, 0.5, 0.1, debris);
                world.spawnParticle(Particle.DUST, g.clone().add(0, 0.5, 0), 3, 0.4, 0.3, 0.4, 0, GOLD);
                if (f == 0) {
                    CinematicUtil.sound(world, tuskPos, Sound.ENTITY_WARDEN_DIG, 5f, 1f);
                }
                if (f % 4 == 0) {
                    CinematicUtil.sound(world, tuskPos, Sound.BLOCK_GRAVEL_BREAK, 3f, 0.7f);
                }
                if (f == VANISH - 1) {
                    if (tusk != null && tusk.isValid()) tusk.remove();
                    tusk = null;
                    world.spawnParticle(Particle.POOF, g, 20, 0.5, 0.2, 0.5, 0.05);
                    goldRing(tuskPos, 1.2, 0.2, 24);
                    CinematicUtil.sound(world, tuskPos, Sound.BLOCK_BEACON_DEACTIVATE, 3f, 1.8f);
                }
            }

            // ---------------------------------------------------------------
            // 10. Tusk emerges behind the victim, winds up
            // ---------------------------------------------------------------
            private void behind(int f) {
                Vector standPos = landing.clone();
                float victimYaw = CinematicUtil.yaw(look);

                if (f == 0) {
                    glide(doll, false);
                    CinematicUtil.sound(world, standPos, Sound.ENTITY_PLAYER_BIG_FALL, 3f, 0.8f);
                }
                // the victim struggles upright, swaying
                Vector sway = new Vector(Math.sin(f * 0.5) * 0.05, 0, Math.cos(f * 0.4) * 0.05);
                place(doll, standPos.clone().add(sway), victimYaw, 0f);

                Vector ground = new Vector(behind.getX(), behindY, behind.getZ());
                // cracks in the ground where Tusk will appear
                if (f < 10) {
                    Location g = ground.toLocation(world).add(0, 0.1, 0);
                    world.spawnParticle(Particle.BLOCK, g, 8, 0.5, 0.05, 0.5, 0.1, debris);
                    world.spawnParticle(Particle.DUST, g.clone().add(0, 0.3, 0), 3, 0.3, 0.1, 0.3, 0, GOLD);
                }
                if (f == 2) {
                    spawnTusk(ground.clone().add(new Vector(0, -2.8, 0)), victimYaw);
                    CinematicUtil.sound(world, ground, Sound.ENTITY_WARDEN_EMERGE, 4f, 1.2f);
                }
                if (f >= 2 && f < 10) {
                    double u = CinematicUtil.ease((f - 2) / 8.0);
                    Vector tp = ground.clone().add(new Vector(0, -2.8 * (1 - u), 0));
                    tuskPos = tp;
                    place(tusk, tp, victimYaw, 0);
                    world.spawnParticle(Particle.BLOCK, ground.toLocation(world).add(0, 0.2, 0), 12, 0.6, 0.1, 0.6, 0.2, debris);
                }
                if (f >= 10) {
                    // wind-up: pull the fist back, golden energy gathers
                    double pull = CinematicUtil.ease((f - 10) / (double) (BEHIND - 10));
                    Vector tp = ground.clone().add(look.clone().multiply(-0.5 * pull));
                    tuskPos = tp;
                    place(tusk, tp, victimYaw, 0);
                    Location fist = tp.toLocation(world).add(0, 1.6, 0);
                    world.spawnParticle(Particle.DUST, fist, 5, 0.5, 0.5, 0.5, 0, GOLD);
                    world.spawnParticle(Particle.END_ROD, fist, 1, 0.4, 0.4, 0.4, 0.02);
                    if (f % 4 == 0) {
                        CinematicUtil.sound(world, tp, Sound.ENTITY_WARDEN_HEARTBEAT, 4f, 0.7f + (float) pull * 0.5f);
                    }
                }
            }

            // ---------------------------------------------------------------
            // 11. The punch: victim is sent flying
            // ---------------------------------------------------------------
            private void flight(int f) {
                if (f == 0) {
                    flightOrigin = landing.clone();
                    Vector ground = new Vector(behind.getX(), behindY, behind.getZ());
                    Vector lunge = ground.clone().add(look.clone().multiply(0.8));
                    tuskPos = lunge;
                    place(tusk, lunge, CinematicUtil.yaw(look), 0);
                    if (tusk != null && tusk.isValid()) tusk.swingMainHand();
                    glide(doll, true);

                    Vector hit = chest(flightOrigin);
                    Location hl = hit.toLocation(world);
                    world.spawnParticle(Particle.EXPLOSION_EMITTER, hl, 2, 0.4, 0.4, 0.4, 0);
                    world.spawnParticle(Particle.FLASH, hl, 1, 0, 0, 0, 0, Color.WHITE);
                    world.spawnParticle(Particle.CRIT, hl, 80, 0.6, 0.6, 0.6, 0.7);
                    world.spawnParticle(Particle.GUST_EMITTER_LARGE, hl, 2, 0.3, 0.3, 0.3, 0);
                    world.spawnParticle(Particle.DUST, hl, 40, 0.8, 0.8, 0.8, 0, PINK);
                    world.spawnParticle(Particle.DUST, hl, 40, 0.8, 0.8, 0.8, 0, GOLD);
                    CinematicUtil.sound(world, hit, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 6f, 0.7f);
                    CinematicUtil.sound(world, hit, Sound.ENTITY_GENERIC_EXPLODE, 6f, 0.9f);
                    CinematicUtil.sound(world, hit, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 6f, 0.5f);
                    CinematicUtil.sound(world, hit, Sound.ENTITY_WARDEN_SONIC_BOOM, 5f, 1.1f);
                    Bukkit.broadcast(plugin.msg("tusk-executed", tags));
                }

                double n = f + 1;
                Vector pos = flightOrigin.clone()
                        .add(look.clone().multiply(1.7 * n))
                        .add(new Vector(0, 0.4 + 1.2 * n - 0.02 * n * n, 0));
                Vector vel = look.clone().multiply(1.7).add(new Vector(0, 1.2 - 0.04 * n, 0));
                place(doll, pos, CinematicUtil.yaw(vel), CinematicUtil.pitch(vel));

                Location pl = pos.toLocation(world).add(0, 0.5, 0);
                world.spawnParticle(Particle.CLOUD, pl, 6, 0.3, 0.3, 0.3, 0.03);
                world.spawnParticle(Particle.CRIT, pl, 4, 0.3, 0.3, 0.3, 0.2);
                world.spawnParticle(Particle.DUST, pl, 4, 0.3, 0.3, 0.3, 0, GOLD);
                if (f % 3 == 0) {
                    CinematicUtil.sound(world, pos, Sound.ITEM_ELYTRA_FLYING, 4f, 1.2f);
                }

                if (f == 12 && tusk != null && tusk.isValid()) {
                    Location tl3 = tuskPos.toLocation(world).add(0, 1.2, 0);
                    tusk.remove();
                    tusk = null;
                    world.spawnParticle(Particle.POOF, tl3, 20, 0.5, 0.8, 0.5, 0.05);
                    world.spawnParticle(Particle.DUST, tl3, 30, 0.6, 0.9, 0.6, 0, GOLD);
                    CinematicUtil.sound(world, tuskPos, Sound.BLOCK_BEACON_DEACTIVATE, 3f, 1.8f);
                }

                if (f == FLIGHT - 1) {
                    if (doll != null && doll.isValid()) doll.remove();
                    doll = null;
                    world.spawnParticle(Particle.FIREWORK, pl, 100, 0.5, 0.5, 0.5, 0.35);
                    world.spawnParticle(Particle.END_ROD, pl, 60, 0.5, 0.5, 0.5, 0.4);
                    world.spawnParticle(Particle.FLASH, pl, 1, 0, 0, 0, 0, Color.WHITE);
                    CinematicUtil.sound(world, pos, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 5f, 1f);
                    CinematicUtil.sound(world, pos, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 5f, 1f);
                }
            }

            private void after(int k) {
                if (k == 0) {
                    CinematicUtil.sound(world, behind, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 3f, 1.2f);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L));
    }
}