package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 42번 - 여우 (2026-12-04 메모 : 새날리기 → 여우 리메이크)
 *
 *   [우클릭 + F] 매혹 ↔ 영혼구슬 을 번갈아 씀 (처음 = 매혹).
 *       지금 차례의 기술이 쿨타임이고 다른 기술이 준비됐으면 그쪽, 둘 다 쿨타임이면 먼저 끝나는 쪽이 지금 기술.
 *     매혹 (cool_ab 25초) : 하트를 초당 16m 로 최대 20m 날림, 한 명만 맞음.
 *       맞은 대상 = 경직 2.5초 + 마법 3당 0.1초 (공격 · 기술 X) 이지만 내 쪽으로 자기 이동 속도의 25% 로 걸어옴.
 *     영혼구슬 (cool_ac 14초) : 떨어지지 않는 구슬을 초당 16m 로 일직선 발사, 맞은 대상 공격력 70%.
 *       최대 거리에 가까워지면 느려졌다가 다시 빨라지며 나에게 돌아옴, 돌아올 때 맞으면 120%.
 *   [앉기 + F] 질주 10초 : 그동안 F = 대시 (누르고 있는 방향키 쪽으로 빠르게 7m + 마법 5당 1m, 방향키가 없으면 위로 5m). 최대 3번.
 *       대시할 때마다 매혹 · 영혼구슬 쿨타임 3초 감소. 질주 쿨타임 (cool_ps) 60초는 끝난 뒤부터.
 */
public class Ability42_Fox implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val CHARM_COOLDOWN = Patch.of(42, "right F charm", "charm_cooldown", 25, "CHARM_COOLDOWN");
    private static final Patch.Val PROJ_SPEED = Patch.of(42, "right F charm", "proj_speed", 16.0 / 20, "블록/틱");
    private static final Patch.Val CHARM_RANGE = Patch.of(42, "right F charm", "charm_range", 20, "하트 판정 반지름 — 임의로 정한 값");
    private static final Patch.Val CHARM_HIT = Patch.of(42, "right F charm", "charm_hit", 0.6, "하트 판정 반지름 — 임의로 정한 값");
    private static final Patch.Val CHARM_MS = Patch.ofInt(42, "right F charm", "charm_ms", 2500, "CHARM_MS");
    private static final Patch.Val CHARM_PER_3AP_MS = Patch.ofInt(42, "right F charm", "charm_per_3ap_ms", 100, "CHARM_PER_3AP_MS");
    private static final Patch.Val CHARM_WALK = Patch.of(42, "right F charm", "charm_walk", 0.25, "자기 이동 속도의 25% 로 나에게 걸어옴");
    private static final Patch.Val ORB_COOLDOWN = Patch.of(42, "right F orb", "orb_cooldown", 14, "ORB_COOLDOWN");
    private static final Patch.Val ORB_OUT = Patch.of(42, "right F orb", "orb_out", 0.7, "ORB_OUT");
    private static final Patch.Val ORB_BACK = Patch.of(42, "right F orb", "orb_back", 1.2, "ORB_BACK");
    private static final Patch.Val ORB_RANGE = Patch.of(42, "right F orb", "orb_range", 15, "최대 거리 · 판정 반지름 — 임의로 정한 값");
    private static final Patch.Val ORB_HIT = Patch.of(42, "right F orb", "orb_hit", 0.8, "최대 거리 · 판정 반지름 — 임의로 정한 값");
    private static final Patch.Val ORB_SLOW_ZONE = Patch.of(42, "right F orb", "orb_slow_zone", 4, "최대 거리 4m 전부터 느려짐 — 임의로 정한 값");
    private static final Patch.Val ORB_MIN_SPEED = Patch.of(42, "right F orb", "orb_min_speed", 0.08, "돌아올 때 0.08 블록/틱에서 틱마다 +0.05 (최대 초당 16m) — 임의로 정한 값");
    private static final Patch.Val ORB_ACCEL = Patch.of(42, "right F orb", "orb_accel", 0.05, "돌아올 때 0.08 블록/틱에서 틱마다 +0.05 (최대 초당 16m) — 임의로 정한 값");
    private static final Patch.Val ORB_MAX_TICKS = Patch.ofInt(42, "right F orb", "orb_max_ticks", 200, "ORB_MAX_TICKS");
    private static final Patch.Val MODE_COOLDOWN = Patch.of(42, "sit F sprint", "mode_cooldown", 60, "MODE_COOLDOWN");
    private static final Patch.Val MODE_MS = Patch.ofInt(42, "sit F sprint", "mode_ms", 10_000, "MODE_MS");
    private static final Patch.Val MODE_DASHES = Patch.ofInt(42, "sit F sprint", "mode_dashes", 3, "MODE_DASHES");
    private static final Patch.Val DASH_DIST = Patch.of(42, "sit F sprint", "dash_dist", 7, "대시 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val DASH_PER_5AP = Patch.of(42, "sit F sprint", "dash_per_5ap", 1, "대시 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val DASH_UP = Patch.of(42, "sit F sprint", "dash_up", 5, "대시 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val DASH_SPEED = Patch.of(42, "sit F sprint", "dash_speed", 1.4, "대시 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val DASH_CUT = Patch.of(42, "sit F sprint", "dash_cut", 3, "대시마다 두 기술 쿨타임 −3초");
    private static final Patch.Val HIT_HEAL = Patch.of(42, "passive", "hit_heal", 4.0, "HIT_HEAL");
    // ===== 여기까지 =====
    private static final double SPEED_PER_ATTRIBUTE = 2.16;     // 이동속도 속성 0.1 ≈ 걷기 0.216 블록/틱
    private static final Particle.DustOptions SOUL = new Particle.DustOptions(Color.fromRGB(0x7FE3FF), 1.3f);
    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(0xFF7FB8), 1.1f);

    private static final class State {
        boolean orbNext;             // false = 매혹 차례
        long modeUntil;              // 질주 끝 (0 = 아님)
        int dashesLeft;
        boolean dashing;
        long readyAt;                // 쿨타임이 다 돈 시각 (5초 뒤 UI 끔)
    }

    private static final class Charm {
        UUID owner;
        long until;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Charm> charmed = new HashMap<>();

    public Ability42_Fox(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        Root.init(plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCharms();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 42;
    }

    @Override
    public String name() {
        return "여우";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean inMode(State s) {
        return s.modeUntil > System.currentTimeMillis();
    }

    /** 지금 쓸 기술 : true = 영혼구슬 */
    private boolean current(Player p, AbilityManager m, State s) {
        return s.orbNext;                                          // 2026-12-04 : 그냥 번갈아 (차례인 기술이 쿨타임이면 기다림)
    }

    /** 기술이 맞힐 때마다 체력 4 회복 (2026-12-04) */

    private static void healOnHit(Player p) {
        if (p == null || !p.isOnline() || p.isDead()) return;
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double max = mh == null ? 20 : mh.getValue();
        p.setHealth(Math.min(max, p.getHealth() + HIT_HEAL.d()));
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = state(p);
        if (AbilityUtil.isAttackCombo(m, p)) {
            boolean orb = current(p, m, s);
            Cool cool = orb ? Cool.AC : Cool.AB;
            if (!m.isReady(p, cool)) {
                m.coolSound(p);
                return true;
            }
            if (orb) {
                orb(p);
                m.setCooldown(p, Cool.AC, ORB_COOLDOWN.d());
            } else {
                charm(p);
                m.setCooldown(p, Cool.AB, CHARM_COOLDOWN.d());
            }
            s.orbNext = !orb;
            m.showActionBar(p);
            return true;
        }
        if (inMode(s)) {                                          // 질주 중 F = 대시
            if (!s.dashing && s.dashesLeft > 0 && !Root.isRooted(p)) dash(p, m, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (!m.isReady(p, Cool.PS)) {
            m.coolSound(p);
            return true;
        }
        s.modeUntil = System.currentTimeMillis() + MODE_MS.l();
        s.dashesLeft = MODE_DASHES.i();
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FOX_AMBIENT, 1f, 1.3f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.3, 0), 10, 0.3, 0.1, 0.3, 0.02);
        m.showActionBar(p);
        return true;
    }

    // =========================================================================
    // 매혹
    // =========================================================================

    private void charm(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World w = p.getWorld();
        long ms = CHARM_MS.l() + (long) Math.floor(StatBridge.getMagic(p) / 3) * CHARM_PER_3AP_MS.l();
        w.playSound(eye, Sound.ENTITY_FOX_SNIFF, 1f, 1.6f);
        new BukkitRunnable() {
            Vector pos = eye.toVector();
            final WaterShot water = new WaterShot(CHARM_RANGE.d());
            double traveled = 0;
            final Set<UUID> dodged = new HashSet<>();

            @Override
            public void run() {
                if (!p.isOnline() || !p.getWorld().equals(w)) {
                    cancel();
                    return;
                }
                double step = Math.min(PROJ_SPEED.d() * water.speed(), CHARM_RANGE.d() - traveled);
                Vector next = pos.clone().add(dir.clone().multiply(step));
                RayTraceResult wall = w.rayTraceBlocks(pos.toLocation(w), dir, step, FluidCollisionMode.NEVER, true);
                Vector end = wall != null ? wall.getHitPosition() : next;
                if (!water.advance(w, pos, end) && (water.range() < CHARM_RANGE.d() || water.speed() < WaterShot.MIN_SPEED)) {
                    cancel();
                    return;
                }
                LivingEntity hit = null;
                double best = Double.MAX_VALUE;
                for (LivingEntity e : w.getNearbyLivingEntities(pos.clone().midpoint(end).toLocation(w), step / 2 + 2)) {
                    if (!AbilityUtil.canHit(p, e) || dodged.contains(e.getUniqueId()) || AbilityUtil.distanceToSegment(pos, end, e) > CHARM_HIT.d()) continue;
                    double d = e.getLocation().toVector().distanceSquared(pos);
                    if (d < best) {
                        best = d;
                        hit = e;
                    }
                }
                w.spawnParticle(Particle.HEART, end.toLocation(w), 1, 0.05, 0.05, 0.05, 0);
                w.spawnParticle(Particle.DUST, end.toLocation(w), 3, 0.1, 0.1, 0.1, 0, PINK);
                if (hit != null) {
                    var r = AbilityUtil.projectileHit(hit, pos, p);     // 투사체 판정 : 방패에 막힘 · 엔더맨은 피함 (2026-12-04)
                    if (r == AbilityUtil.ProjectileResult.DODGED) {
                        dodged.add(hit.getUniqueId());
                    } else {
                        if (r == AbilityUtil.ProjectileResult.HIT) {
                            applyCharm(p, hit, ms);
                            healOnHit(p);
                        }
                        cancel();
                        return;
                    }
                }
                traveled += step;
                pos = end;
                if (wall != null || traveled >= CHARM_RANGE.d() - 1e-6) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void applyCharm(Player owner, LivingEntity e, long ms) {
        if (AbilityUtil.isCcImmune(e)) return;
        ms = Cc.ms(e, Cc.Type.CHARM, ms);                     // CC 중앙 관리
        if (ms <= 0) return;
        Root.disarm(e, ms);
        if (e instanceof Player t) {
            Root.hack(t, ms);
            Ability ab = plugin.getAbilityManager().getAbility(t);
            if (ab != null) ab.interrupt(t);
            PlayerSpeed.lock(t, "fox_charm");                     // 스스로는 못 걷고, 나에게 끌려옴
        }
        if (e instanceof Mob mob) mob.setTarget(null);
        Charm c = new Charm();
        c.owner = owner.getUniqueId();
        c.until = System.currentTimeMillis() + ms;
        Charm old = charmed.get(e.getUniqueId());
        if (old != null) c.until = Math.max(c.until, old.until);
        charmed.put(e.getUniqueId(), c);
        e.getWorld().playSound(e.getLocation(), Sound.ENTITY_FOX_EAT, 1f, 1.5f);
        e.getWorld().spawnParticle(Particle.HEART, e.getLocation().add(0, e.getHeight() + 0.3, 0), 5, 0.3, 0.2, 0.3, 0);
    }

    private void tickCharms() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Charm>> it = charmed.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Charm> en = it.next();
            org.bukkit.entity.Entity ent = Bukkit.getEntity(en.getKey());
            Player owner = Bukkit.getPlayer(en.getValue().owner);
            boolean over = now >= en.getValue().until || !(ent instanceof LivingEntity e) || e.isDead()
                    || owner == null || !owner.getWorld().equals(ent.getWorld());
            if (over) {
                if (ent instanceof Player t) PlayerSpeed.clear(t, "fox_charm");
                if (ent instanceof Mob mob) mob.getPathfinder().stopPathfinding();
                it.remove();
                continue;
            }
            LivingEntity e = (LivingEntity) ent;
            if (Root.isRooted(e)) continue;                        // 다른 속박이 우선
            Vector to = owner.getLocation().toVector().subtract(e.getLocation().toVector()).setY(0);
            if (to.lengthSquared() < 1.5 * 1.5) {
                if (!(e instanceof Mob)) Cc.push(e, Cc.Type.CHARM, new Vector(0, e.getVelocity().getY(), 0));
            } else if (e instanceof Mob mob) {
                mob.getPathfinder().moveTo(owner.getLocation(), CHARM_WALK.d());
            } else {
                AttributeInstance sp = e.getAttribute(Attribute.MOVEMENT_SPEED);
                double speed = (sp == null ? 0.1 : sp.getBaseValue()) * SPEED_PER_ATTRIBUTE * CHARM_WALK.d();
                Vector v = to.normalize().multiply(speed);
                Cc.push(e, Cc.Type.CHARM, v.setY(e.getVelocity().getY()));
            }
            if (now % 500 < 50) e.getWorld().spawnParticle(Particle.HEART, e.getLocation().add(0, e.getHeight() + 0.3, 0), 1, 0.2, 0.1, 0.2, 0);
        }
    }

    // =========================================================================
    // 영혼구슬
    // =========================================================================

    private void orb(Player p) {
        Vector aim = p.getEyeLocation().getDirection().normalize();
        orb(p, aim);
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(aim)) orb(p, d);   // 다중 발사 : 구슬 3개
    }

    private void orb(Player p, Vector dir) {
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        double atk = StatBridge.getAttackDamage(p);
        ItemStack weapon = AbilityUtil.mainHand(p).clone();
        AbilityUtil.useWear(p, weapon);
        w.playSound(eye, Sound.PARTICLE_SOUL_ESCAPE, 1.5f, 1.2f);
        new BukkitRunnable() {
            Vector pos = eye.toVector();
            final WaterShot water = new WaterShot(ORB_RANGE.d());
            final WaterShot returnWater = new WaterShot(PROJ_SPEED.d() * ORB_MAX_TICKS.i());
            double traveled = 0, backSpeed = ORB_MIN_SPEED.d();
            boolean back = false;
            int ticks = 0;
            final Set<UUID> hitOut = new HashSet<>(), hitBack = new HashSet<>();

            @Override
            public void run() {
                if (!p.isOnline() || !p.getWorld().equals(w) || ++ticks > ORB_MAX_TICKS.i()) {
                    cancel();
                    return;
                }
                Vector next;
                if (!back) {
                    double left = ORB_RANGE.d() - traveled;
                    double speed = PROJ_SPEED.d() * Math.max(0.15, Math.min(1, left / ORB_SLOW_ZONE.d()));   // 끝에 가까울수록 느려짐
                    double step = Math.min(speed * water.speed(), left);
                    RayTraceResult wall = w.rayTraceBlocks(pos.toLocation(w), dir, Math.max(0.01, step), FluidCollisionMode.NEVER, true);
                    next = wall != null ? wall.getHitPosition().subtract(dir.clone().multiply(0.1)) : pos.clone().add(dir.clone().multiply(step));
                    traveled += step;
                    boolean active = water.advance(w, pos, wall != null ? wall.getHitPosition() : next);
                    if (water.speed() < WaterShot.MIN_SPEED) {
                        cancel();
                        return;
                    }
                    boolean shortened = !active && water.range() < ORB_RANGE.d();
                    boolean blocked = !shortened && hits(pos, next, hitOut, ORB_OUT.d() * water.damage());
                    if (shortened || blocked || wall != null || traveled >= ORB_RANGE.d() - 1e-3) back = true;     // 방패 · 벽 · 최대 거리 = 돌아옴
                } else {
                    Vector target = p.getLocation().toVector().add(new Vector(0, 1.1, 0));
                    Vector to = target.clone().subtract(pos);
                    double dist = to.length();
                    backSpeed = Math.min(PROJ_SPEED.d(), backSpeed + ORB_ACCEL.d());          // 다시 빨라짐
                    double speed = backSpeed * water.speed() * returnWater.speed();
                    boolean arrived = dist <= speed + 0.5;
                    next = arrived ? target : pos.clone().add(to.multiply(speed / dist));
                    if (!returnWater.advance(w, pos, next) || water.speed() * returnWater.speed() < WaterShot.MIN_SPEED) {
                        cancel();
                        return;
                    }
                    double ratio = ORB_BACK.d() * water.damage() * returnWater.damage();
                    if (arrived) {
                        if (hits(pos, target, hitBack, ratio)) {
                            cancel();
                            return;
                        }
                        w.playSound(target.toLocation(w), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.4f);
                        cancel();
                        return;
                    }
                    if (hits(pos, next, hitBack, ratio)) {                          // 돌아오다 방패에 막히면 사라짐
                        cancel();
                        return;
                    }
                }
                Location at = next.toLocation(w);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, at, 2, 0.08, 0.08, 0.08, 0.005);
                w.spawnParticle(Particle.DUST, at, 4, 0.15, 0.15, 0.15, 0, SOUL);
                pos = next;
            }

            /** true = 방패에 막힘 */
            private boolean hits(Vector a, Vector b, Set<UUID> done, double ratio) {
                for (LivingEntity e : w.getNearbyLivingEntities(a.clone().midpoint(b).toLocation(w), a.distance(b) / 2 + 2)) {
                    if (!AbilityUtil.canHit(p, e) || done.contains(e.getUniqueId())) continue;
                    if (AbilityUtil.distanceToSegment(a, b, e) > ORB_HIT.d()) continue;
                    done.add(e.getUniqueId());
                    var r = AbilityUtil.projectileHit(e, a, p);              // 투사체 판정 (2026-12-04)
                    if (r == AbilityUtil.ProjectileResult.DODGED) continue;
                    if (r == AbilityUtil.ProjectileResult.BLOCKED) return true;
                    e.setNoDamageTicks(0);
                    try (var look = DamageLook.special(p)) {
                        AbilityUtil.abilityDamage(e, atk * ratio * AbilityUtil.pierceStack(p, done.size() - 1), p, weapon, AbilityUtil.Kind.PROJECTILE, a);   // 관통 인챈트 = 뚫을 때마다 +10%
                    }
                    healOnHit(p);
                    w.spawnParticle(Particle.SOUL, e.getLocation().add(0, e.getHeight() / 2, 0), 6, 0.2, 0.3, 0.2, 0.02);
                }
                return false;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 질주 · 대시
    // =========================================================================

    private void dash(Player p, AbilityManager m, State s) {
        s.dashesLeft--;
        for (Cool c : new Cool[]{Cool.AB, Cool.AC}) m.set(p, c, Math.max(0, m.get(p, c) - DASH_CUT.d()));
        org.bukkit.Input in = p.getCurrentInput();
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p), dir = new Vector();
        if (in.isForward()) dir.add(f);
        if (in.isBackward()) dir.subtract(f);
        if (in.isRight()) dir.add(r);
        if (in.isLeft()) dir.subtract(r);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_FOX_AGGRO, 1f, 1.4f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 8, 0.3, 0.1, 0.3, 0.03);
        p.setFallDistance(0);
        if (dir.lengthSquared() < 1e-6) {                         // 방향키 없음 = 위로 5m
            p.setVelocity(new Vector(0, AbilityUtil.upwardSpeedForHeight(DASH_UP.d()), 0));
            afterDash(p, m, s);
            return;
        }
        Vector d = dir.normalize();
        double dist = DASH_DIST.d() + Math.floor(StatBridge.getMagic(p) / 5) * DASH_PER_5AP.d();
        s.dashing = true;
        new BukkitRunnable() {
            double left = dist;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || Root.isRooted(p) || left <= 1e-3) {
                    finish();
                    return;
                }
                double step = Math.min(DASH_SPEED.d(), left);
                Vector off = d.clone().multiply(step);
                if (!AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), off) && !AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), off.clone().setY(1.05))) {
                    finish();                                      // 벽 = 멈춤
                    return;
                }
                p.setVelocity(off.clone().setY(p.isOnGround() ? 0.05 : Math.max(-0.1, p.getVelocity().getY())));
                p.setFallDistance(0);
                p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.6, 0), 3, 0.2, 0.3, 0.2, 0, new Particle.DustOptions(Color.fromRGB(0xFF8A3D), 1.2f));
                left -= step;
            }

            private void finish() {
                cancel();
                s.dashing = false;
                if (p.isOnline()) {
                    Vector v = p.getVelocity();
                    p.setVelocity(new Vector(v.getX() * 0.25, Math.min(v.getY(), 0.1), v.getZ() * 0.25));
                    afterDash(p, m, s);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 3번 다 쓰면 질주 끝 → 쿨타임 */
    private void afterDash(Player p, AbilityManager m, State s) {
        if (s.dashesLeft <= 0) endMode(p, m, s);
        m.showActionBar(p);
    }

    private void endMode(Player p, AbilityManager m, State s) {
        if (s.modeUntil == 0) return;
        s.modeUntil = 0;
        s.dashesLeft = 0;
        m.setCooldown(p, Cool.PS, MODE_COOLDOWN.d());
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.modeUntil != 0 && !inMode(s) && !s.dashing) endMode(p, m, s);
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = state(p);
        boolean orb = current(p, m, s);
        double cd = m.get(p, orb ? Cool.AC : Cool.AB);
        Component skill = Component.text(orb ? "영혼구슬" : "매혹", orb ? NamedTextColor.AQUA : NamedTextColor.LIGHT_PURPLE)
                .append(Component.text(cd > 0 ? " " + Cool.format(cd) + "s" : " 준비", NamedTextColor.GRAY));
        boolean anyCd = !m.isReady(p, Cool.AB) || !m.isReady(p, Cool.AC);
        if (inMode(s)) {
            double left = (s.modeUntil - System.currentTimeMillis()) / 1000.0;
            return Component.text("질주 " + Cool.format(left) + "s  F 대시 " + s.dashesLeft + "/" + MODE_DASHES.i(), NamedTextColor.GOLD)
                    .append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(skill);
        }
        double ps = m.get(p, Cool.PS);
        if (!anyCd && ps <= 0) {                                    // 다 준비 → 5초 뒤 표시 X (2026-12-04)
            long now = System.currentTimeMillis();
            if (s.readyAt == 0) s.readyAt = now;
            if (now - s.readyAt >= 5000) return null;
        } else {
            s.readyAt = 0;
        }
        Component out = skill;
        if (ps > 0) out = out.append(Component.text("  |  질주 " + Cool.format(ps) + "s", NamedTextColor.GRAY));
        return out;
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
    }
}
