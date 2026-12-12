package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.bukkit.event.player.PlayerItemHeldEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Parrot;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 45번 - 생멸 (2026-12-04 이름 변경, 전: 앵무새와 춤을)
 *   [우클릭 + F] 조준 모드: 앵무새가 도착할 지점이 나에게만 보임
 *       (최소 3m, 우클릭을 꾹 누를수록 멀어짐, 최대 30m + 마법 7당 1m, 지형에 막힘)
 *       좌클릭 = 지정 / 앉기·F = 취소.  지정하면 1토큰 소모 → 앵무새가 초당 15m 로 그 지점까지 날아가서 45초 동안 머묾 (무적).
 *       날아가는 경로 위 또는 머무는 앵무새 0.5m 안에 엔티티(나 제외)가 닿으면 그 엔티티 머리 뒤에 30초 동안 달라붙음.
 *       한 번 붙으면 그 엔티티에게 고정 (다른 엔티티로 옮겨가지 않음).
 *       토큰 3개 + 마법 50당 1개, 1개당 45초마다 충전 (기술가속 적용)
 *   [앉기 + F] 생멸 : 조준점 15도 안의 내 앵무새(설치·달라붙은 것) 중 가장 가까운 것 위에 빨간 표시 (나에게만).
 *       누르면 그 위치로 초당 30m 로 지형을 뚫고 날아감 (지나간 길에 잔상이 남음). 쿨타임 cool_ac 10초
 *   패시브 - 내꺼야 : 생멸 후 3초 동안 주는 피해 +30%.
 *       내 앵무새가 달라붙은 대상을 때리면 피해 +200% 하고 그 앵무새는 바로 사라짐.
 */
public class Ability45_ParrotDance implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val BASE_TOKENS = Patch.ofInt(45, "right F", "base_tokens", 3, "BASE_TOKENS");
    private static final Patch.Val TOKEN_PER_AP = Patch.ofInt(45, "right F", "token_per_ap", 50, "마법 50당 +1");
    private static final Patch.Val TOKEN_SECONDS = Patch.of(45, "right F", "token_seconds", 45.0, "TOKEN_SECONDS");
    private static final Patch.Val AIM_MIN = Patch.of(45, "right F", "aim_min", 3.0, "AIM_MIN");
    private static final Patch.Val AIM_MAX = Patch.of(45, "right F", "aim_max", 30.0, "AIM_MAX");
    private static final Patch.Val AIM_MAX_PER_AP = Patch.ofInt(45, "right F", "aim_max_per_ap", 7, "마법 7당 최대 거리 +1m");
    private static final Patch.Val AIM_GROW_PER_TICK = Patch.of(45, "right F", "aim_grow_per_tick", 0.5, "우클릭을 누르고 있으면 초당 10m 씩 멀어짐");
    private static final Patch.Val FLY_SPEED = Patch.of(45, "right F", "fly_speed", 0.75, "초당 15m");
    private static final Patch.Val PARROT_LIFE_MS = Patch.ofInt(45, "right F", "parrot_life_ms", 45000, "PARROT_LIFE_MS");
    private static final Patch.Val ATTACH_MS = Patch.ofInt(45, "right F", "attach_ms", 30000, "ATTACH_MS");
    private static final Patch.Val ATTACH_RANGE = Patch.of(45, "right F", "attach_range", 0.5, "ATTACH_RANGE");
    private static final Patch.Val BLINK_COOLDOWN = Patch.of(45, "sit F", "blink_cooldown", 10.0, "cool_ac");
    private static final Patch.Val BLINK_ANGLE = Patch.of(45, "sit F", "blink_angle", 15.0, "BLINK_ANGLE");
    private static final Patch.Val BLINK_RANGE = Patch.of(45, "sit F", "blink_range", 80.0, "BLINK_RANGE");
    private static final Patch.Val BLINK_SPEED = Patch.of(45, "sit F", "blink_speed", 1.5, "초당 30m");
    private static final Patch.Val AFTER_BLINK_MS = Patch.ofInt(45, "passive", "after_blink_ms", 3000, "AFTER_BLINK_MS");
    private static final Patch.Val AFTER_BLINK_BONUS = Patch.of(45, "passive", "after_blink_bonus", 0.3, "AFTER_BLINK_BONUS");
    private static final Patch.Val ATTACHED_BONUS = Patch.of(45, "passive", "attached_bonus", 2.0, "+200%");
    // ===== 여기까지 =====
    private static final double BEHIND_HEAD_GAP = 0.25;     // 머리 뒤 간격 (몸 두께 절반 + 이만큼)
    private static final Particle.DustOptions AIM_MARK = new Particle.DustOptions(Color.fromRGB(0x3CD43C), 1.0f);
    private static final Particle.DustOptions TARGET_RED = new Particle.DustOptions(Color.fromRGB(0xFF2A2A), 1.1f);
    // 생멸 잔상
    private static final Particle.DustOptions TRAIL = new Particle.DustOptions(Color.fromRGB(0x2FD86A), 1.3f);
    private static final Particle.DustOptions TRAIL_EDGE = new Particle.DustOptions(Color.fromRGB(0xFF3B3B), 0.9f);
    private static final int TRAIL_TICKS = 30;              // 잔상 유지 1.5초

    private static final class Bird {
        WaterShot water;
        double range;
        Parrot parrot;
        UUID owner;
        Vector spot;            // 날아가는 목표 / 머무는 자리
        boolean arrived;
        long placedUntil;       // 머무는 동안 끝나는 시각
        LivingEntity host;      // 달라붙은 대상
        long hostUntil;
        BukkitRunnable task;
    }

    private static final class State {
        int tokens = -1;        // -1 = 아직 초기화 안 됨
        long nextTokenAt;
        // 조준
        boolean aiming;
        double aimDist;
        boolean rcReleased;
        BukkitRunnable aimTask;
        long cancelledAt;
        // 생멸
        Bird target;
        long blinkBuffUntil;
        GameMode travelMode;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final List<Bird> birds = new ArrayList<>();

    public Ability45_ParrotDance(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 45;
    }

    @Override
    public String name() {
        return "생멸";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        State s = states.computeIfAbsent(p.getUniqueId(), id -> new State());
        if (s.tokens < 0) s.tokens = maxTokens(p);
        return s;
    }

    private static int maxTokens(Player p) {
        return BASE_TOKENS.i() + (int) Math.floor(StatBridge.getMagic(p) / TOKEN_PER_AP.i());
    }

    private static double aimMax(Player p) {
        return AIM_MAX.d() + Math.floor(StatBridge.getMagic(p) / AIM_MAX_PER_AP.i());
    }

    private static long tokenMs(Player p) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (TOKEN_SECONDS.d() * (1 - haste / 100.0) * 1000);
    }

    private void tickTokens(Player p, State s) {
        int max = maxTokens(p);
        long now = System.currentTimeMillis();
        if (s.tokens >= max) {
            s.tokens = Math.min(s.tokens, max);
            s.nextTokenAt = 0;
            return;
        }
        if (s.nextTokenAt == 0) s.nextTokenAt = now + tokenMs(p);
        while (s.tokens < max && now >= s.nextTokenAt) {
            s.tokens++;
            s.nextTokenAt = s.tokens < max ? s.nextTokenAt + tokenMs(p) : 0;
        }
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.aiming) {                                 // 조준 중 F = 취소
            cancelAim(player, s);
            return true;
        }
        if (System.currentTimeMillis() - s.cancelledAt < 300) return true;   // 앉기로 취소한 직후 F 는 무시
        if (AbilityUtil.isUtilCombo(player)) {
            blink(player, s, manager);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {
            tickTokens(player, s);
            if (s.tokens <= 0) {
                manager.flashError(player, "앵무새가 없습니다");
                return true;
            }
            startAim(player, s, manager);
            return true;
        }
        return false;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.aiming) return false;
        confirmAim(player, s);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && s.aiming;                  // 조준 중 우클릭은 거리 증가에만 씀
    }

    @EventHandler
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.aiming) cancelAim(event.getPlayer(), s);
    }

    // =========================================================================
    // 조준
    // =========================================================================

    private void startAim(Player p, State s, AbilityManager manager) {
        s.aiming = true;
        s.aimDist = AIM_MIN.d();
        s.rcReleased = false;
        UUID uuid = p.getUniqueId();
        s.aimTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !s.aiming) {
                    s.aiming = false;
                    if (q != null) HotbarWheel.restore(q);
                    cancel();
                    return;
                }
                AbilityManager m = plugin.getAbilityManager();
                boolean holding = m.isHoldingRightClick(q);
                if (!holding) s.rcReleased = true;
                else if (s.rcReleased) s.aimDist = Math.min(aimMax(q), s.aimDist + AIM_GROW_PER_TICK.d());
                Vector[] path = aimPath(q, s.aimDist);
                drawAim(q, path[1]);
                m.showActionBar(q);
                HotbarWheel.restoreIfIdle(q);
            }
        };
        s.aimTask.runTaskTimer(plugin, 0L, 1L);
        manager.showActionBar(p);
    }

    /** [눈 위치, 도착 지점] — 지형에 막히면 그 앞 */
    private static Vector[] aimPath(Player p, double dist) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, dir, dist, FluidCollisionMode.NEVER, true);
        Vector end = hit != null ? hit.getHitPosition().subtract(dir.clone().multiply(0.4)) : eye.toVector().add(dir.clone().multiply(dist));
        return new Vector[]{eye.toVector(), end};
    }

    /** 나에게만 보이는 도착 표시 (조준선은 시야를 가려서 없앰) */
    private static void drawAim(Player p, Vector to) {
        for (int i = 0; i < 12; i++) {
            double a = Math.PI * 2 * i / 12;
            p.spawnParticle(Particle.DUST, to.getX() + Math.cos(a) * 0.45, to.getY(), to.getZ() + Math.sin(a) * 0.45, 1, 0, 0, 0, 0, AIM_MARK);
        }
        p.spawnParticle(Particle.DUST, to.getX(), to.getY(), to.getZ(), 1, 0, 0, 0, 0, AIM_MARK);
    }

    /** 조준 중 마우스 휠 : 움직인 칸 수 × 2m (앞으로 = 연장, 뒤로 = 감소), 멈추면 처음 슬롯으로 되돌림 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onWheel(PlayerItemHeldEvent event) {
        Player q = event.getPlayer();
        State s = states.get(q.getUniqueId());
        if (s == null || !s.aiming) return;
        int steps = HotbarWheel.steps(event);
        if (steps == 0) return;
        s.aimDist = Math.max(AIM_MIN.d(), Math.min(aimMax(q), s.aimDist + steps * HotbarWheel.METERS_PER_STEP));
        plugin.getAbilityManager().showActionBar(q);
    }

    private void cancelAim(Player p, State s) {
        s.aiming = false;
        HotbarWheel.restore(p);
        s.cancelledAt = System.currentTimeMillis();
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        plugin.getAbilityManager().showActionBar(p);
    }

    private void confirmAim(Player p, State s) {
        Vector[] path = aimPath(p, s.aimDist);
        s.aiming = false;
        HotbarWheel.restore(p);
        if (s.aimTask != null) s.aimTask.cancel();
        s.aimTask = null;
        tickTokens(p, s);
        if (s.tokens <= 0) return;
        if (s.tokens >= maxTokens(p)) s.nextTokenAt = System.currentTimeMillis() + tokenMs(p);
        s.tokens--;
        launch(p, path[0], path[1]);
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 앵무새
    // =========================================================================

    private void launch(Player owner, Vector from, Vector to) {
        World world = owner.getWorld();
        Vector dir = to.clone().subtract(from);
        Location start = from.clone().add(dir.clone().normalize().multiply(0.6)).toLocation(world);
        start.setDirection(dir);
        Parrot.Variant[] variants = Parrot.Variant.values();
        Bird b = new Bird();
        b.owner = owner.getUniqueId();
        b.spot = to.clone();
        b.range = b.spot.distance(start.toVector());
        b.water = new WaterShot(b.range);
        b.parrot = world.spawn(start, Parrot.class, x -> {
            x.setAI(false);
            x.setGravity(false);
            x.setInvulnerable(true);
            x.setSilent(true);
            x.setPersistent(false);
            x.setCollidable(false);
            x.setVariant(variants[ThreadLocalRandom.current().nextInt(variants.length)]);
        });
        birds.add(b);
        b.task = new BukkitRunnable() {
            @Override
            public void run() {
                tickBird(b);
            }
        };
        b.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void tickBird(Bird b) {
        Parrot pr = b.parrot;
        if (pr == null || !pr.isValid()) {
            removeBird(b);
            return;
        }
        World world = pr.getWorld();
        long now = System.currentTimeMillis();

        // ----- 달라붙은 상태 -----
        if (b.host != null) {
            if (!b.host.isValid() || b.host.isDead() || now > b.hostUntil || !b.host.getWorld().equals(world)) {
                removeBird(b);
                return;
            }
            pr.teleport(behindHead(b.host));
            return;
        }

        // ----- 날아가는 중 -----
        if (!b.arrived) {
            Vector pos = pr.getLocation().toVector();
            Vector to = b.spot.clone().subtract(pos);
            double dist = to.length();
            double step = FLY_SPEED.d() * b.water.speed();
            boolean arrived = dist <= step;
            Vector next = arrived ? b.spot : pos.clone().add(to.clone().multiply(step / dist));
            if (!b.water.advance(world, pos, next) && (b.water.range() < b.range || b.water.speed() < WaterShot.MIN_SPEED)) {
                removeBird(b);
                return;
            }
            if (arrived) {
                b.arrived = true;
                b.placedUntil = now + PARROT_LIFE_MS.l();
                Location at = b.spot.toLocation(world);
                at.setYaw(pr.getLocation().getYaw());
                pr.teleport(at);
            } else {
                // 날아가는 경로 위에 닿은 엔티티 → 바로 달라붙음
                LivingEntity onPath = findHost(b, world, pos, next);
                if (onPath != null) {
                    attach(b, onPath, now);
                    return;
                }
                Location at = next.toLocation(world);
                at.setDirection(to);
                at.setPitch(0);
                pr.teleport(at);
                pr.setVelocity(to.clone().multiply(0.01));   // 날갯짓 모양 유지용
                return;
            }
        }

        // ----- 머무는 중 : 0.5m 안에 다가온 엔티티에게 달라붙음 -----
        if (now > b.placedUntil) {
            removeBird(b);
            return;
        }
        Vector here = pr.getLocation().toVector();
        LivingEntity e = findHost(b, world, here, here);
        if (e != null) attach(b, e, now);
    }

    /** 선분 from→to 에 닿은 엔티티 (나·앵무새·마네킹·관전자 제외). 가장 앞쪽(from 에 가까운) 것 */
    private LivingEntity findHost(Bird b, World world, Vector from, Vector to) {
        Vector mid = from.clone().add(to).multiply(0.5);
        double reach = from.distance(to) / 2 + ATTACH_RANGE.d() + 2;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (LivingEntity e : world.getNearbyLivingEntities(mid.toLocation(world), reach)) {
            if (!AbilityUtil.canHit(b.owner, e) || e == b.parrot || e instanceof Parrot) continue;
            if (e.getUniqueId().equals(b.owner)) continue;                     // 나에게는 붙지 않음
            if (AbilityUtil.distanceToSegment(from, to, e) > ATTACH_RANGE.d()) continue;
            double d = e.getLocation().toVector().distanceSquared(from);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        return best;
    }

    /** 달라붙기 — 한 번 정해지면 그 엔티티에게 고정 */
    private static void attach(Bird b, LivingEntity host, long now) {
        b.host = host;
        b.hostUntil = now + ATTACH_MS.l();
        b.arrived = true;
        b.parrot.teleport(behindHead(host));
    }

    /** 대상의 머리 바로 뒤 (대상이 바라보는 방향 기준) */
    private static Location behindHead(LivingEntity host) {
        Location eye = host.getEyeLocation();
        float yaw = eye.getYaw();
        double rad = Math.toRadians(yaw);
        Vector back = new Vector(Math.sin(rad), 0, -Math.cos(rad));          // 바라보는 방향의 반대
        double gap = host.getBoundingBox().getWidthX() / 2 + BEHIND_HEAD_GAP;
        Location at = eye.clone().add(back.multiply(gap)).add(0, -0.1, 0);
        at.setYaw(yaw);
        at.setPitch(0);
        return at;
    }

    private void removeBird(Bird b) {
        if (b.task != null) b.task.cancel();
        if (b.parrot != null) b.parrot.remove();
        birds.remove(b);
        for (State s : states.values()) if (s.target == b) s.target = null;
    }

    // =========================================================================
    // 생멸
    // =========================================================================

    /** 조준점 15도 안의 내 앵무새 중 가장 가까운 것 */
    private Bird pickTarget(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        Bird best = null;
        double bestAngle = BLINK_ANGLE.d();
        for (Bird b : birds) {
            if (!b.owner.equals(p.getUniqueId()) || b.parrot == null || !b.parrot.isValid()) continue;
            if (!b.parrot.getWorld().equals(p.getWorld())) continue;
            Vector to = b.parrot.getLocation().toVector().subtract(eye.toVector());
            if (to.lengthSquared() < 1e-4 || to.length() > BLINK_RANGE.d()) continue;
            double angle = Math.toDegrees(to.angle(look));
            if (angle <= bestAngle) {
                bestAngle = angle;
                best = b;
            }
        }
        return best;
    }

    private void blink(Player p, State s, AbilityManager manager) {
        if (s.travelMode != null || !manager.isReady(p, Cool.AC)) return;
        Bird b = pickTarget(p);
        if (b == null) {
            manager.flashError(p, "조준점 근처에 앵무새가 없습니다");
            return;
        }
        manager.setCooldown(p, Cool.AC, BLINK_COOLDOWN.d());
        UUID uuid = p.getUniqueId();
        s.travelMode = p.getGameMode();
        Location startAt = p.getLocation().add(0, 1, 0);
        burst(startAt);
        p.setGameMode(GameMode.SPECTATOR);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null) {
                    cancel();
                    return;
                }
                Location dest = birdFeet(b, q);
                if (dest == null || ++t > 200) {      // 앵무새가 사라졌거나 너무 오래 걸리면 그 자리에서 멈춤
                    arrive(q, s, q.getLocation());
                    cancel();
                    return;
                }
                Location now = q.getLocation();
                Vector to = dest.toVector().subtract(now.toVector());
                if (!now.getWorld().equals(dest.getWorld()) || to.length() <= BLINK_SPEED.d()) {
                    arrive(q, s, dest);
                    cancel();
                    return;
                }
                Location next = now.clone().add(to.normalize().multiply(BLINK_SPEED.d()));
                next.setYaw(now.getYaw());
                next.setPitch(now.getPitch());
                q.teleport(next);
                trail(now.clone().add(0, 1, 0), next.clone().add(0, 1, 0));
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 앵무새 자리 (달라붙었으면 그 대상의 발 위치) */
    private static Location birdFeet(Bird b, Player p) {
        if (b.parrot == null || !b.parrot.isValid()) return null;
        if (b.host != null && b.host.isValid()) return b.host.getLocation();
        return b.parrot.getLocation().subtract(0, 0.5, 0);
    }

    private void arrive(Player p, State s, Location dest) {
        GameMode original = s.travelMode;
        s.travelMode = null;
        Location at = safeSpot(p, dest);
        at.setYaw(p.getLocation().getYaw());
        at.setPitch(p.getLocation().getPitch());
        p.teleport(at);
        p.setGameMode(original != null ? original : GameMode.SURVIVAL);
        p.setFallDistance(0);
        s.blinkBuffUntil = System.currentTimeMillis() + AFTER_BLINK_MS.l();
        burst(at.clone().add(0, 1, 0));
    }

    /** 생멸 잔상 : 지나간 구간을 TRAIL_TICKS 동안 남겨 둠 (모두에게 보임) */
    private void trail(Location from, Location to) {
        if (!from.getWorld().equals(to.getWorld())) return;
        World world = from.getWorld();
        Vector a = from.toVector(), d = to.toVector().subtract(a);
        double len = d.length();
        if (len < 0.01) return;
        d.multiply(1 / len);
        List<Vector> points = new ArrayList<>();
        for (double t = 0; t <= len; t += 0.3) points.add(a.clone().add(d.clone().multiply(t)));
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (t++ >= TRAIL_TICKS) {
                    cancel();
                    return;
                }
                if (t % 3 != 1) return;
                for (Vector v : points) {
                    world.spawnParticle(Particle.DUST, v.getX(), v.getY(), v.getZ(), 1, 0.05, 0.25, 0.05, 0, TRAIL);
                    if (ThreadLocalRandom.current().nextInt(3) == 0) {
                        world.spawnParticle(Particle.DUST, v.getX(), v.getY(), v.getZ(), 1, 0.2, 0.4, 0.2, 0, TRAIL_EDGE);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 생멸 시작·도착 지점 이펙트 */
    private static void burst(Location at) {
        World w = at.getWorld();
        w.spawnParticle(Particle.DUST, at, 25, 0.3, 0.6, 0.3, 0, TRAIL);
        w.spawnParticle(Particle.DUST, at, 15, 0.35, 0.6, 0.35, 0, TARGET_RED);
    }

    /** 몸이 들어갈 수 있는 가까운 자리 */
    private static Location safeSpot(Player p, Location dest) {
        Vector feet = p.getLocation().toVector();
        double[] ups = {0, 0.5, 1, 1.5, 2, -0.5, -1};
        for (double up : ups) {
            Vector c = dest.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(dest.getWorld(), p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(dest.getWorld());
        }
        for (int r = 1; r <= 2; r++) {
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    for (double up : ups) {
                        Vector c = dest.toVector().add(new Vector(dx, up, dz));
                        if (AbilityUtil.canFit(dest.getWorld(), p.getBoundingBox(), c.clone().subtract(feet))) {
                            return c.toLocation(dest.getWorld());
                        }
                    }
                }
            }
        }
        return dest.clone();
    }

    /** 이동 중 다른 곳에서 모드를 바꾸려 하면 막음 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onModeChange(PlayerGameModeChangeEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.travelMode != null && event.getNewGameMode() != GameMode.SPECTATOR
                && event.getCause() != PlayerGameModeChangeEvent.Cause.PLUGIN) {
            event.setCancelled(true);
        }
    }

    // =========================================================================
    // 패시브 - 내꺼야
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p) || event.getEntity() == p || !owns(p)) return;
        State s = states.get(p.getUniqueId());
        double bonus = 0;
        if (s != null && System.currentTimeMillis() < s.blinkBuffUntil) bonus += AFTER_BLINK_BONUS.d();
        for (Bird b : new ArrayList<>(birds)) {
            if (b.host == event.getEntity() && b.owner.equals(p.getUniqueId())) {
                bonus += ATTACHED_BONUS.d() * b.water.damage();
                removeBird(b);
                break;
            }
        }
        if (bonus > 0) event.setDamage(event.getDamage() * (1 + bonus));
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        tickTokens(player, s);
        // 생멸 가능 → 조준점 근처 앵무새 위에 빨간 표시 (나에게만)
        s.target = manager.isReady(player, Cool.AC) && s.travelMode == null ? pickTarget(player) : null;
        if (s.target != null) {
            Location top = s.target.parrot.getLocation().add(0, 0.9, 0);
            for (int i = 0; i < 8; i++) {
                double a = Math.PI * 2 * i / 8;
                player.spawnParticle(Particle.DUST, top.getX() + Math.cos(a) * 0.3, top.getY(), top.getZ() + Math.sin(a) * 0.3,
                        1, 0, 0, 0, 0, TARGET_RED);
            }
            player.spawnParticle(Particle.DUST, top.clone().add(0, 0.25, 0), 2, 0.03, 0.1, 0.03, 0, TARGET_RED);
        }
        if (s.aiming || s.tokens < maxTokens(player)) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        int max = maxTokens(player);
        if (s.aiming) {
            return Component.text("앵무새 " + s.tokens + " / " + max + "  |  " + String.format("%.1f", s.aimDist)
                    + "m  |  좌클릭: 지정  |  우클릭 - 거리증가  |  앉기, F: 시전취소", NamedTextColor.GREEN);
        }
        double ac = manager.get(player, Cool.AC);
        StringBuilder text = new StringBuilder();
        if (s.tokens < max) {
            double left = Math.max(0, (s.nextTokenAt - System.currentTimeMillis()) / 1000.0);
            text.append("앵무새 ").append(s.tokens).append(" / ").append(max).append(" (").append(Cool.format(left)).append("s)");
        }
        if (ac > 0) text.append(text.isEmpty() ? "" : "  |  ").append("생멸 ").append(Cool.format(ac)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s != null) {
            if (s.aimTask != null) s.aimTask.cancel();
            if (s.travelMode != null && p != null) p.setGameMode(s.travelMode);
        }
        for (Bird b : new ArrayList<>(birds)) if (b.owner.equals(uuid)) removeBird(b);
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 토큰은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        clear(uuid);
        if (old != null && old.tokens >= 0) {
            State keep = new State();
            keep.tokens = old.tokens;
            keep.nextTokenAt = old.nextTokenAt;
            states.put(uuid, keep);
        }
    }

    /** 다시 들어오면 나가 있던 시간만큼 다음 충전을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.nextTokenAt > 0) s.nextTokenAt += offlineMs;
    }
}
