package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 61번 - 폭탄광   [앉은 상태 + 좌클릭 (블록을 때린 좌클릭은 제외)]
 *   0.2 크기 곡사 폭탄 (초당 14m, 날아가는 방향이 초당 20도씩 아래로 꺾임, 지나간 길에 불꽃 선)
 *   - 엔티티에 맞으면 즉시 폭발 (직격) : 공격력 60%
 *   - 벽에 닿으면 반대로 튕기고 속도가 줄어듦, 땅에 닿으면 살짝만 튀고 확 느려짐. 튕긴 뒤에는 중력이 세짐
 *     처음 튕긴 순간부터 2.5초 뒤 폭발 : 공격력 54% (직격의 90%)
 *   - 폭발 반지름 0.8m. 내가 맞으면 피해 없이 폭발 반대쪽으로 4m + 마법 1당 0.1m 넉백 (로켓 점프)
 *   최소 발사 간격 0.3초, 5발. 8초 동안 안 쓰면 5발 모두 재장전
 */
public class Ability61_Bomber implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val DAMAGE_RATIO = Patch.of(61, "sit left", "damage_ratio", 0.6, "DAMAGE_RATIO");
    private static final Patch.Val FUSE_DAMAGE_MULT = Patch.of(61, "sit left", "fuse_damage_mult", 0.9, "직격 아닐 때 10% 감소");
    private static final Patch.Val EXPLOSION_RADIUS = Patch.of(61, "sit left", "explosion_radius", 0.8, "EXPLOSION_RADIUS");
    private static final Patch.Val MAX_AMMO = Patch.ofInt(61, "sit left", "max_ammo", 5, "MAX_AMMO");
    private static final Patch.Val SHOT_INTERVAL_MS = Patch.ofInt(61, "sit left", "shot_interval_ms", 300, "SHOT_INTERVAL_MS");
    private static final Patch.Val RELOAD_MS = Patch.ofInt(61, "sit left", "reload_ms", 8000, "RELOAD_MS");
    private static final Patch.Val SPEED = Patch.of(61, "sit left", "speed", 14.0 / 20.0, "블록/틱 (초당 14m)");
    private static final Patch.Val TURN_DEG_PER_TICK = Patch.of(61, "sit left", "turn_deg_per_tick", 20.0 / 20.0, "튕기기 전 : 초당 20도 아래로");
    private static final Patch.Val FUSE_TICKS = Patch.ofInt(61, "sit left", "fuse_ticks", 50, "튕긴 뒤 2.5초");
    private static final Patch.Val SELF_KNOCK_BASE = Patch.of(61, "self knockback", "self_knock_base", 4.0, "SELF_KNOCK_BASE");
    private static final Patch.Val SELF_KNOCK_PER_AP = Patch.of(61, "self knockback", "self_knock_per_ap", 0.1, "SELF_KNOCK_PER_AP");
    // ===== 여기까지 =====
    private static final double GRAVITY = 0.05;              // 튕긴 뒤 중력 (블록/틱²) — 임의로 정한 값
    private static final double WALL_KEEP = 0.55;            // 벽에 튕길 때 남는 속도 — 임의로 정한 값
    private static final double GROUND_BOUNCE = 0.25;        // 땅에 닿으면 위로 튀는 정도 (수직 속도 비율) — 임의로 정한 값
    private static final double GROUND_FRICTION = 0.35;      // 땅에 닿으면 남는 수평 속도 — 임의로 정한 값
    private static final double MIN_SPEED = 0.03;            // 이보다 느려지면 그 자리에 멈춤
    private static final int MAX_LIFE_TICKS = 20 * 10;       // 안전장치: 10초 지나면 그 자리 폭발
    private static final float SIZE = 0.2f;
    private static final double HIT_RADIUS = 0.1 + 0.15;     // 엔티티 맞음 판정 (폭탄 반지름 + 여유)

    private static final class State {
        int ammo = MAX_AMMO.i();
        long lastShot;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability61_Bomber(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    @Override
    public int id() {
        return 61;
    }

    @Override
    public String name() {
        return "폭탄광";
    }

    /** 재장전 시간 (기술가속 적용, 최대 90%) */
    private static long reloadMs(Player p) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (RELOAD_MS.l() * (1 - haste / 100.0));
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (!player.isSneaking()) return false;
        if (aimingAtBlock(player)) return false;   // 블록을 때린 좌클릭은 그냥 캐기
        State s = state(player);
        long now = System.currentTimeMillis();
        if (now - s.lastShot < org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, SHOT_INTERVAL_MS.l())) return true;   // 공격속도 (2026-12-01)
        if (s.ammo <= 0) {
            manager.flashError(player, "폭탄이 없습니다");
            return true;
        }
        s.ammo--;
        s.lastShot = now;
        throwBomb(player);
        manager.showActionBar(player);
        return true;
    }

    /** 지금 좌클릭이 블록을 때린 것인지 (엔티티가 더 가까우면 엔티티) */
    private static boolean aimingAtBlock(Player p) {
        var attr = p.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        double range = attr == null ? 4.5 : attr.getValue();
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), range, FluidCollisionMode.NEVER, true, 0.0,
                e -> e != p && e instanceof LivingEntity);
        return r != null && r.getHitBlock() != null && r.getHitEntity() == null;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.ammo >= MAX_AMMO.i()) return;
        if (System.currentTimeMillis() - s.lastShot >= reloadMs(player)) {
            s.ammo = MAX_AMMO.i();
            player.playSound(player.getLocation(), Sound.BLOCK_DISPENSER_DISPENSE, 0.7f, 1.4f);
        }
        manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.ammo >= MAX_AMMO.i()) return null;
        double reload = Math.max(0, (s.lastShot + reloadMs(player) - System.currentTimeMillis()) / 1000.0);
        return Component.text("폭탄 " + s.ammo + "/" + MAX_AMMO.i(), s.ammo > 0 ? NamedTextColor.GOLD : NamedTextColor.RED)
                .append(Component.text("  (재장전 " + Cool.format(reload) + "s)", NamedTextColor.GRAY));
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }

    /** 나갈 때 : 남은 폭탄 수는 그대로 (clear 처럼 지우지 않음) */
    @Override
    public void onQuit(UUID uuid) {
    }

    /** 다시 들어오면 나가 있던 시간만큼 재장전 시계를 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.lastShot > 0) s.lastShot += offlineMs;
    }

    // =========================================================================
    // 폭탄
    // =========================================================================

    private void throwBomb(Player owner) {
        Location eye = owner.getEyeLocation();
        World world = eye.getWorld();
        Vector start = eye.toVector().add(eye.getDirection().multiply(0.6));
        double damage = StatBridge.getAttackDamage(owner) * DAMAGE_RATIO.d();
        double ap = StatBridge.getMagic(owner);

        BlockDisplay bomb = world.spawn(start.toLocation(world), BlockDisplay.class, d -> {
            d.setBlock(Material.TNT.createBlockData());
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(-SIZE / 2, -SIZE / 2, -SIZE / 2), new Quaternionf(),
                    new Vector3f(SIZE, SIZE, SIZE), new Quaternionf()));
        });
        world.playSound(eye, Sound.ENTITY_SNOWBALL_THROW, 0.8f, 0.7f);

        final double af = AbilityUtil.arcSlow(owner);   // 곡사 = 공격속도 (2026-12-01)
        Particle.DustOptions trailDust = new Particle.DustOptions(org.bukkit.Color.fromRGB(0xFF7A2E), 0.7f);

        new BukkitRunnable() {
            private final Vector pos = start.clone();
            /** 속도 벡터 (블록/틱). 튕기기 전에는 크기 고정 + 아래로 꺾임, 튕긴 뒤에는 중력 */
            private final Vector vel = eye.getDirection().normalize().multiply(SPEED.d() / af);
            private final WaterShot water = new WaterShot(MAX_LIFE_TICKS * (vel.length() + GRAVITY * af * MAX_LIFE_TICKS / 2));
            private int life = 0;
            private int fuse = -1;          // -1 = 아직 안 튕김
            private boolean resting = false;

            @Override
            public void run() {
                if (!bomb.isValid()) {
                    cancel();
                    return;
                }
                life++;
                if (fuse >= 0 && ++fuse >= FUSE_TICKS.i() || life >= MAX_LIFE_TICKS) {
                    finish(pos, damage * FUSE_DAMAGE_MULT.d(), null);
                    return;
                }
                if (fuse >= 0 && life % 4 == 0) world.spawnParticle(Particle.SMOKE, pos.toLocation(world), 1, 0, 0, 0, 0);

                if (!resting) {
                    if (fuse < 0) {
                        // 튕기기 전 : 방향만 아래로 1도 꺾기
                        double sp = vel.length();
                        Vector d = vel.clone().normalize();
                        bendDown(d, Math.toRadians(TURN_DEG_PER_TICK.d() * af));
                        vel.copy(d.multiply(sp));
                    } else {
                        vel.setY(vel.getY() - GRAVITY * af);
                    }
                    double remain = vel.length() * water.speed();
                    int guard = 0;
                    while (remain > 1e-4 && guard++ < 4) {
                        Vector dir = vel.clone().normalize();
                        Vector from = pos.clone();
                        RayTraceResult hit = world.rayTraceBlocks(from.toLocation(world), dir, remain + SIZE / 2,
                                FluidCollisionMode.NEVER, true);
                        double travel = remain;
                        if (hit != null) travel = Math.max(0, hit.getHitPosition().distance(from) - SIZE / 2);
                        Vector to = from.clone().add(dir.clone().multiply(travel));

                        if (!water.advance(world, from, to)) {
                            if (water.speed() < WaterShot.MIN_SPEED) {
                                bomb.remove();
                                cancel();
                            } else finish(to, damage * FUSE_DAMAGE_MULT.d(), null);
                            return;
                        }
                        LivingEntity target = entityOnPath(owner, from, to);
                        if (target != null) {
                            finish(to, damage, target);   // 직격
                            return;
                        }
                        trail(from, to);
                        pos.copy(to);
                        remain -= travel;
                        if (hit == null || hit.getHitBlockFace() == null) break;

                        // 튕기기
                        Vector n = hit.getHitBlockFace().getDirection();
                        double before = vel.length();
                        double dot = vel.dot(n);
                        Vector normal = n.clone().multiply(dot);
                        Vector tangent = vel.clone().subtract(normal);
                        if (n.getY() > 0.5) {
                            // 땅 : 거의 안 튀고 확 느려짐
                            vel.copy(tangent.multiply(GROUND_FRICTION).add(normal.multiply(-GROUND_BOUNCE)));
                        } else {
                            // 벽·천장 : 반대로 튕기고 속도가 꽤 줄어듦
                            vel.copy(tangent.add(normal.multiply(-1)).multiply(WALL_KEEP));
                        }
                        remain *= before < 1e-6 ? 0 : vel.length() / before;
                        if (fuse < 0) fuse = 0;
                        world.playSound(pos.toLocation(world), Sound.BLOCK_STONE_HIT, 0.6f, 1.6f);
                        if (vel.length() < MIN_SPEED) {
                            resting = true;
                            break;
                        }
                    }
                }
                Location loc = pos.toLocation(world);
                bomb.teleport(loc);
            }

            /** 지나간 길에 불꽃 선 */
            private void trail(Vector from, Vector to) {
                double len = from.distance(to);
                if (len < 1e-3) return;
                Vector step = to.clone().subtract(from).multiply(0.2 / len);
                Vector p = from.clone();
                for (double t = 0; t < len; t += 0.2) {
                    world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, trailDust);
                    p.add(step);
                }
                world.spawnParticle(Particle.SMALL_FLAME, to.getX(), to.getY(), to.getZ(), 1, 0, 0, 0, 0);
            }

            private void finish(Vector at, double dmg, LivingEntity direct) {
                bomb.remove();
                cancel();
                explode(owner, at, dmg * water.damage(), direct, ap);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 방향 벡터를 수직 아래쪽으로 angle 만큼 돌림 (이미 거의 아래면 그대로) */
    private static void bendDown(Vector dir, double angle) {
        Vector horiz = dir.clone().setY(0);
        double h = horiz.length();
        double pitch = Math.atan2(-dir.getY(), h);          // 아래가 +
        if (pitch >= Math.PI / 2 - 1e-3) return;
        pitch = Math.min(Math.PI / 2, pitch + angle);
        if (h < 1e-6) {
            dir.setX(0).setY(-1).setZ(0);
            return;
        }
        horiz.multiply(1 / h);
        dir.setX(horiz.getX() * Math.cos(pitch)).setY(-Math.sin(pitch)).setZ(horiz.getZ() * Math.cos(pitch));
    }

    private static LivingEntity entityOnPath(Player owner, Vector from, Vector to) {
        World w = owner.getWorld();
        Location mid = from.clone().add(to).multiply(0.5).toLocation(w);
        double r = from.distance(to) / 2 + 2;
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity e : w.getNearbyEntities(mid, r, r, r)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(owner, le)) continue;
            double d = AbilityUtil.distanceToSegment(from, to, le);
            if (d <= HIT_RADIUS && d < bestD) {
                best = le;
                bestD = d;
            }
        }
        return best;
    }

    private void explode(Player owner, Vector at, double damage, LivingEntity direct, double ap) {
        World world = owner.getWorld();
        Location loc = at.toLocation(world);
        world.spawnParticle(Particle.EXPLOSION, loc, 1);
        world.spawnParticle(Particle.FLAME, loc, 12, 0.3, 0.3, 0.3, 0.05);
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.5f);

        if (direct != null && direct.isValid()) AbilityUtil.abilityDamage(direct, damage, owner);
        for (LivingEntity le : world.getNearbyLivingEntities(loc, EXPLOSION_RADIUS.d() + 2)) {
            if (le.equals(direct) || le != owner && !AbilityUtil.canHit(owner, le)) continue;
            if (AbilityUtil.distanceToBody(at, le) > EXPLOSION_RADIUS.d()) continue;
            if (le.equals(owner)) {
                // 로켓 점프 : 피해 없이 넉백
                Vector away = owner.getBoundingBox().getCenter().subtract(at);
                if (away.lengthSquared() < 1e-6) away = new Vector(0, 1, 0);
                double dist = SELF_KNOCK_BASE.d() + ap * SELF_KNOCK_PER_AP.d();
                Vector v = away.normalize().multiply(dist / 8.0);
                v.setY(Math.max(v.getY(), 0.3));            // 최소한 살짝은 뜨게 — 임의로 정한 값
                owner.setVelocity(v);
                owner.setFallDistance(0);
                continue;
            }
            AbilityUtil.abilityDamage(le, damage, owner);
        }
    }
}
