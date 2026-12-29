package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.abilities.Ability32_Swordsman;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 공용 대시 (모든 플레이어, 능력 상관없이) — 2026-12-16 사용자
 *   달리기 키를 0.2초 안에 두 번 → 누르고 있는 방향키 쪽으로 7m (이동 속도 100% 기준, 이속에 비례)
 *   텔레포트가 아니라 넉백처럼 밀림. 0.3초 동안 히트박스 없음 (근접 · 투사체 · 능력이 통과, 몸 충돌 X).
 *   가는 길에 1.1블록까지의 턱이 있으면 점프 없이 부드럽게 올라감 (2026-12-21 사용자).
 *   환경 피해 (낙하 · 불 · 용암 등) 는 막지 않음.
 *   쿨타임 3초 고정 (쿨타임 가속 X, 표시 X, 다 돌면 소리), 32 검사 = 50% 빠르게 (2초)
 *   사용 불가 : 두 번 다 땅 위에서 누르지 않았거나 그 사이에 뜬 적이 있음 · 방향키 없음 (제자리) · 탈것 ·
 *              활 당기기 · 창 찌르기 등 아이템 사용 중 · 속박 · 경직 · 이동 불가 · 위치 능력 중 (hold) · 다른 힘으로 밀리는 중
 */
public final class SprintDash implements Listener {

    private static final Patch.Val DISTANCE = Patch.of(0, "common dash", "distance", 7.0, "이속 100% 기준 거리");
    private static final Patch.Val COOLDOWN = Patch.of(0, "common dash", "cooldown", 3.0, "쿨타임 (가속 X)");
    private static final Patch.Val SWORDSMAN_RATE = Patch.of(0, "common dash", "swordsman_rate", 1.5, "32 검사 쿨타임 회복 배율");
    private static final Patch.Val GAP_TICKS = Patch.ofInt(0, "common dash", "gap_ticks", 4, "두 번 누르는 간격 0.2초");
    private static final Patch.Val GHOST_TICKS = Patch.ofInt(0, "common dash", "ghost_ticks", 6, "히트박스 없음 0.3초");
    private static final Patch.Val STEP = Patch.of(0, "common dash", "step", 1.1, "대시 중 걸어 오르는 높이 (블록)");
    private static final int STEP_EXTRA_TICKS = 3;          // 핑 때문에 늦게 도착하는 움직임까지 — 임의로 정한 값
    private static final int MOVE_TICKS = 6;                // 0.3초 동안 밀기 (판정 시간과 같게)
    private static final double FORCED_SPEED = 0.6;         // 한 틱에 이만큼 넘게 움직이면 다른 힘으로 밀리는 중 — 임의로 정한 값
    private static final int FORCED_MEMORY = 6;             // 그 뒤 0.3초 동안 대시 X — 임의로 정한 값
    private static final double BASE_SPEED = 0.1;           // 플레이어 기본 이동 속도 속성
    private static final double SPRINT_MULT = 1.3;          // 달리기 +30%

    private static SprintDash instance;
    private final MinecraftCookieAbility plugin;
    private final NamespacedKey oldStepKey, stepKey;

    private static final class State {
        boolean sprint;
        boolean moving;             // 방향키를 누르고 있었는지
        int firstTick = -1000;      // 첫 번째 누른 틱
        boolean grounded;           // 첫 번째부터 지금까지 계속 땅 위
        int readyTick;              // 이 틱부터 다시 사용 가능
        boolean waitSound;
        int ghostUntil = -1;
        int stepUntil = -1;         // 이 틱까지 1.1블록 오르기
        int forcedTick = -1000;
        Location last;
        Boolean collidable;         // 대시 전 값
    }

    private final Map<UUID, State> states = new HashMap<>();
    private static final Map<UUID, Set<String>> holds = new HashMap<>();
    private static final Map<UUID, Runnable> anchors = new HashMap<>();

    private SprintDash(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.oldStepKey = new NamespacedKey(plugin, "ability26_step");
        this.stepKey = new NamespacedKey(plugin, "sprint_dash_step");
    }

    public static void init(JavaPlugin plugin) {
        if (instance != null) return;
        instance = new SprintDash((MinecraftCookieAbility) plugin);
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, instance::tick, 1L, 1L);
    }

    /** 위치에 관한 능력이 작동 중 → 대시 X (출처별로, 겹쳐도 먼저 끝난 쪽이 풀지 않음) */
    public static void hold(Player p, String source) {
        holds.computeIfAbsent(p.getUniqueId(), k -> new HashSet<>()).add(source);
    }

    public static void release(Player p, String source) {
        release(p.getUniqueId(), source);
    }

    public static void release(UUID id, String source) {
        Set<String> s = holds.get(id);
        if (s == null) return;
        s.remove(source);
        if (s.isEmpty()) holds.remove(id);
    }

    /** 대시 쿨타임 초기화 (105 유리브레이커 사격) */
    public static void resetCooldown(Player p) {
        State s = instance == null ? null : instance.states.get(p.getUniqueId());
        if (s != null) s.readyTick = Math.min(s.readyTick, Bukkit.getCurrentTick());   // 소리는 다음 틱에 원래대로 남
    }

    /** 제자리에 고정하지만 대시로는 풀 수 있는 자세 (109 사격 자세) : 달리기 한 번으로 대시 (방향키 → 달리기, 달리기 → 방향키 둘 다), 나가기 직전에 release 를 부름 */
    public static void anchor(Player p, Runnable release) {
        anchors.put(p.getUniqueId(), release);
    }

    public static void unanchor(Player p) {
        anchors.remove(p.getUniqueId());
    }

    /** 대시 판정 중 (히트박스 없음) */
    public static boolean isGhost(Player p) {
        if (instance == null) return false;
        State s = instance.states.get(p.getUniqueId());
        return s != null && Bukkit.getCurrentTick() <= s.ghostUntil;
    }

    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        State s = states.computeIfAbsent(p.getUniqueId(), k -> new State());
        Input in = event.getInput();
        boolean pressed = in.isSprint() && !s.sprint;
        s.sprint = in.isSprint();
        boolean moving = direction(p, in) != null, steered = moving && !s.moving;
        s.moving = moving;
        boolean anchored = anchors.containsKey(p.getUniqueId());          // 고정된 자세에서는 한 번만 눌러도 대시 (달리기를 누른 채 방향키를 눌러도)
        if (!pressed && !(anchored && s.sprint && steered)) return;
        int now = Bukkit.getCurrentTick();
        boolean onGround = p.isOnGround();
        if (!anchored && (now - s.firstTick > GAP_TICKS.i() || !s.grounded)) {   // 첫 번째 누름
            s.firstTick = now;
            s.grounded = onGround;
            return;
        }
        s.firstTick = -1000;                                              // 두 번째 누름 (세 번째는 다시 첫 번째)
        if (!onGround || !anchored && !s.grounded) return;
        Vector dir = direction(p, in);
        if (dir == null) return;                                          // 제자리
        if (now < s.readyTick) return;                                    // 쿨타임 : 표시 · 소리 X (달리기를 자주 눌러서)
        if (!usable(p, s, now)) return;
        Runnable release = anchors.remove(p.getUniqueId());
        if (release != null) release.run();                               // 걷기 속도가 돌아온 뒤에 거리를 잼
        dash(p, s, dir, now);
    }

    private static Vector direction(Player p, Input in) {
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        Vector d = new Vector();
        if (in.isForward()) d.add(f);
        if (in.isBackward()) d.subtract(f);
        if (in.isRight()) d.add(r);
        if (in.isLeft()) d.subtract(r);
        return d.lengthSquared() < 1e-6 ? null : d.normalize();
    }

    private boolean usable(Player p, State s, int now) {
        if (p.getGameMode() == GameMode.SPECTATOR || p.isDead()) return false;
        if (p.isInsideVehicle() || p.isGliding() || p.isFlying() || p.isSwimming() || p.isRiptiding() || p.isSleeping()) return false;
        if (p.isInWater() || p.isInLava() || p.isClimbing()) return false;
        if (p.hasActiveItem() || p.isHandRaised()) return false;          // 활 당기기 · 석궁 장전 · 창 찌르기 · 방패 · 먹기
        boolean anchored = anchors.containsKey(p.getUniqueId());
        if (Root.isRooted(p) || Root.isStaggered(p) || !anchored && p.getWalkSpeed() <= 0.0001f) return false;
        if (AbilityUtil.isSilenced(p)) return false;
        Set<String> h = holds.get(p.getUniqueId());
        if (h != null && !h.isEmpty()) return false;
        return anchored || now - s.forcedTick > FORCED_MEMORY;            // 고정 직전에 미끄러진 것은 상관 X
    }

    /** 이동 속도 비율 (100% = 1) : 달리기 보너스는 빼고, 이속 효과 · 속성 · 걷기 속도 (PlayerSpeed) 포함 */
    private static double speedRatio(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MOVEMENT_SPEED);
        double v = a == null ? BASE_SPEED : a.getValue();
        if (p.isSprinting()) v /= SPRINT_MULT;
        return Math.max(0, v / BASE_SPEED * (p.getWalkSpeed() / PlayerSpeed.DEFAULT_WALK));
    }

    private void dash(Player p, State s, Vector dir, int now) {
        double dist = DISTANCE.d() * speedRatio(p);
        if (dist <= 0.05) return;
        UUID id = p.getUniqueId();
        double rate = plugin.getAbilityManager().getAbility(p) instanceof Ability32_Swordsman ? SWORDSMAN_RATE.d() : 1.0;
        s.readyTick = now + (int) Math.round(COOLDOWN.d() * 20 / Math.max(0.01, rate));
        s.waitSound = true;
        s.ghostUntil = now + GHOST_TICKS.i();
        if (s.collidable == null) s.collidable = p.isCollidable();
        p.setCollidable(false);
        p.addScoreboardTag(AbilityUtil.GHOST_TAG);

        boolean climb = stepAhead(p, dir, dist);
        if (climb) addStep(p, s, now + MOVE_TICKS + STEP_EXTRA_TICKS);
        Vector perTick = dir.clone().multiply(dist / MOVE_TICKS);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.6f, 1.7f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 6, 0.2, 0.05, 0.2, 0.02);
        final int[] t = {0};
        Ability ability = plugin.getAbilityManager().getAbility(p);
        PathScan scan = ability == null ? null : PathScan.of(p, ability.dashPath(p));
        if (scan != null) Bukkit.getScheduler().runTaskTimer(plugin, scan::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            Player q = Bukkit.getPlayer(id);
            if (q == null || q.isDead() || t[0]++ >= MOVE_TICKS || q.isInsideVehicle()) {
                if (q != null && !q.isDead()) q.setVelocity(q.getVelocity().multiply(0.3));   // 끝나면 바로 멈춤
                task.cancel();
                return;
            }
            Vector v = perTick.clone();
            // 처음에 살짝 띄워 땅 마찰을 피하고, 그 뒤로 위아래는 상쇄. 턱이 있으면 땅에 붙임 (떠 있으면 걸어 오르지 못함)
            v.setY(climb ? -0.1 : t[0] == 1 ? 0.12 : 0);
            q.setVelocity(v);
            q.getWorld().spawnParticle(Particle.CLOUD, q.getLocation().add(0, 0.15, 0), 1, 0.1, 0.02, 0.1, 0.005);
        }, 0L, 1L);
    }

    /** 대시로 지나간 길에 닿은 대상 찾기 (애드온). 핑 때문에 늦게 도착하는 움직임까지 조금 더 봄 */
    private static final class PathScan {
        private static final double WIDEN = 0.4;                          // 판정 여유 (1번 돌진과 같게)
        final Player p;
        final java.util.function.Predicate<LivingEntity> hit;
        final Set<UUID> seen = new HashSet<>();
        Location last;
        int left = MOVE_TICKS + STEP_EXTRA_TICKS;

        private PathScan(Player p, java.util.function.Predicate<LivingEntity> hit) {
            this.p = p;
            this.hit = hit;
            this.last = p.getLocation();
        }

        static PathScan of(Player p, java.util.function.Predicate<LivingEntity> hit) {
            return hit == null ? null : new PathScan(p, hit);
        }

        void tick(org.bukkit.scheduler.BukkitTask task) {
            Location now = p.getLocation();
            if (left-- <= 0 || !p.isOnline() || p.isDead() || now.getWorld() != last.getWorld()) {
                task.cancel();
                return;
            }
            Vector back = last.toVector().subtract(now.toVector());
            Location from = last;
            last = now;
            double len = back.length();
            if (len > 8) return;                                          // 순간이동
            Set<LivingEntity> near = new HashSet<>();
            int steps = Math.max(1, (int) Math.ceil(len / 0.5));
            for (int i = 0; i <= steps; i++) {                            // 비스듬히 가도 길에서 벗어난 대상은 안 맞게 나눠서
                BoundingBox at = p.getBoundingBox().shift(back.clone().multiply(i / (double) steps)).expand(WIDEN, 0, WIDEN);
                for (Entity e : p.getWorld().getNearbyEntities(at)) {
                    if (e instanceof LivingEntity le && !seen.contains(e.getUniqueId()) && AbilityUtil.canHit(p, e)) near.add(le);
                }
            }
            for (LivingEntity le : near.stream().sorted(java.util.Comparator.comparingDouble(e -> e.getLocation().distanceSquared(from))).toList()) {
                seen.add(le.getUniqueId());
                if (hit.test(le)) {
                    task.cancel();
                    return;
                }
            }
        }
    }

    /** 가는 길에 처음 부딪히는 것이 걸어 오를 수 있는 턱인지 (위에 몸이 들어갈 자리까지 봄) */
    private static boolean stepAhead(Player p, Vector dir, double dist) {
        BoundingBox body = p.getBoundingBox().expand(-0.01, 0, -0.01);
        double y = body.getMinY(), h = body.getHeight() - 0.02;
        for (double d = 0.2; d <= dist + 0.2; d += 0.2) {
            BoundingBox at = body.clone().shift(dir.getX() * d, 0, dir.getZ() * d);
            if (!p.getWorld().isChunkLoaded((int) Math.floor(at.getCenterX()) >> 4, (int) Math.floor(at.getCenterZ()) >> 4)) return false;
            if (!blocked(p, at, y + 0.13, h)) continue;                   // 0.13 아래는 원래 대시로도 넘어감
            for (double up : new double[]{0.51, 1.01, STEP.d() + 0.01}) {
                if (up <= STEP.d() + 0.011 && !blocked(p, at, y + up, h)) return true;
            }
            return false;                                                 // 벽
        }
        return false;
    }

    private static boolean blocked(Player p, BoundingBox at, double minY, double h) {
        return p.getWorld().hasCollisionsIn(new BoundingBox(at.getMinX(), minY, at.getMinZ(), at.getMaxX(), minY + h, at.getMaxZ()));
    }

    private void addStep(Player p, State s, int until) {
        removeStep(p, s);
        AttributeInstance a = p.getAttribute(Attribute.STEP_HEIGHT);
        if (a == null) return;
        s.stepUntil = until;
        double add = STEP.d() - a.getValue();                             // 능력으로 이미 더 높으면 그대로
        if (add > 0) a.addTransientModifier(new AttributeModifier(stepKey, add, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void removeStep(Player p, State s) {
        s.stepUntil = -1;
        AttributeInstance a = p.getAttribute(Attribute.STEP_HEIGHT);
        if (a != null) a.removeModifier(stepKey);
    }

    // =========================================================================
    // 매 틱 : 땅 확인 · 밀리는 중 확인 · 판정 끝 · 쿨타임 소리
    // =========================================================================

    private void tick() {
        int now = Bukkit.getCurrentTick();
        for (Player p : Bukkit.getOnlinePlayers()) {
            State s = states.get(p.getUniqueId());
            if (s == null) continue;
            if (s.grounded && now - s.firstTick <= GAP_TICKS.i() && !p.isOnGround()) s.grounded = false;
            Location loc = p.getLocation();
            if (s.last != null && s.last.getWorld() == loc.getWorld() && now > s.ghostUntil + 1) {
                double dx = loc.getX() - s.last.getX(), dz = loc.getZ() - s.last.getZ();
                if (dx * dx + dz * dz > FORCED_SPEED * FORCED_SPEED * Math.max(1, speedRatio(p))) s.forcedTick = now;
            }
            s.last = loc;
            if (s.ghostUntil >= 0 && now > s.ghostUntil) endGhost(p, s);
            if (s.stepUntil >= 0 && now > s.stepUntil) removeStep(p, s);
            if (s.waitSound && now >= s.readyTick) {
                s.waitSound = false;
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1.6f);   // 쿨타임 끝 — 임의로 정한 소리
            }
        }
    }

    private static void endGhost(Player p, State s) {
        s.ghostUntil = -1;
        if (s.collidable != null) p.setCollidable(s.collidable);
        s.collidable = null;
        p.removeScoreboardTag(AbilityUtil.GHOST_TAG);
    }

    // =========================================================================
    // 히트박스 없음 : 공격 · 투사체 · 노리기 · 능력 (canHit) 이 통과. 환경 피해는 그대로
    // =========================================================================

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !isGhost(p)) return;
        if (event instanceof EntityDamageByEntityEvent || event.getDamageSource().getCausingEntity() != null) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectile(ProjectileHitEvent event) {
        if (event.getHitEntity() instanceof Player p && isGhost(p)) event.setCancelled(true);   // 그냥 지나감
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player p && isGhost(p)) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        p.removeScoreboardTag(AbilityUtil.GHOST_TAG);                     // 대시 중 나갔던 사람
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);   // 없앤 26 대시가 남겼을 수 있는 수정자
        if (step != null) for (AttributeModifier m : new ArrayList<>(step.getModifiers())) if (m.getKey().equals(oldStepKey)) step.removeModifier(m);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        anchors.remove(p.getUniqueId());
        State s = states.remove(p.getUniqueId());
        if (s == null) return;
        if (s.ghostUntil >= 0) endGhost(p, s);
        if (s.stepUntil >= 0) removeStep(p, s);
    }

    /** 플러그인 종료 : 판정 중인 사람 원래대로 */
    public static void shutdown() {
        if (instance == null) return;
        for (Player p : Bukkit.getOnlinePlayers()) {
            State s = instance.states.get(p.getUniqueId());
            if (s == null) continue;
            if (s.ghostUntil >= 0) endGhost(p, s);
            if (s.stepUntil >= 0) instance.removeStep(p, s);
        }
    }
}
