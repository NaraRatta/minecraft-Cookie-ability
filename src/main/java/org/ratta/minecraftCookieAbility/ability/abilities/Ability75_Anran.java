package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 75번 - 안란
 *   [패시브] 기술 또는 기본 공격으로 한 대상을 5초 안에 두 번 이상 맞히면 불 6초.
 *            그 5초 동안 그 대상에게 준 피해 합계가 8 을 넘으면, 그 불이 탈 때마다 (1초마다) 내 공격력의 25% 추가 피해
 *   [기술 뒤 평타 대체] 달리기+F · 앉기+F 를 쓰면 10초 동안 좌·우클릭이 바뀜 (좌·우클릭을 쓰면 10초 다시 시작, 10초 동안 안 쓰면 끝)
 *            좌클릭 : 바라보는 방향으로 불씨 (공격력 25%) → 0.4초 뒤 파란 불 (공격력 25%, 그때 바라보는 방향). 1.4초마다. 초당 25m · 30m
 *            우클릭 : 앞으로 6m · 폭 1m 즉발 불 (공격력 25%). 불타고 있는 대상은 불 6초 연장 + 불 추가 피해 50% (조건 없이, 불이 꺼질 때까지). 2초마다
 *   [달리기 + F] 돌진 : 바라보는 방향 (위아래 포함) 으로 7m 밀려난 뒤, 2초 동안 바라보는 수평 방향으로 계속 밀려남 (위아래 이동은 그대로).
 *            1.5칸까지 그냥 올라감. 부딪힌 대상마다 한 번 공격력 25%. 토큰 2개, 토큰당 15초
 *   [앉기 + F] 3인칭으로 바뀌고 내가 사라짐. 6m + 마법 4당 1m 안의 대상을 0.8초 뒤부터 먼 순서로 0.3초마다 하나씩 불로 때리고 (공격력 50%),
 *            마지막 뒤 0.2초에 원래 자리로 다시 나타남. 불 이펙트는 내 자리 → 1 → 2 → … → 원래 자리.
 *            1명 맞히면 체력 4 회복, 2명 이상이면 1명당 1 회복. 대상이 없으면 바로 다시 나타남. 쿨타임 9초 (cool_ac, 끝난 뒤)
 */
public class Ability75_Anran implements Ability, Listener {

    // ===== 수치 설정 =====
    // 패시브
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HIT_WINDOW_MS = Patch.ofInt(75, "passive burn", "hit_window_ms", 5000, "HIT_WINDOW_MS");
    private static final Patch.Val BURN_TICKS = Patch.ofInt(75, "passive burn", "burn_ticks", 120, "6초");
    private static final Patch.Val BURN_THRESHOLD = Patch.of(75, "passive burn", "burn_threshold", 8.0, "BURN_THRESHOLD");
    private static final Patch.Val BURN_BONUS = Patch.of(75, "passive burn", "burn_bonus", 0.25, "BURN_BONUS");
    private static final Patch.Val BURN_BONUS_UP = Patch.of(75, "passive burn", "burn_bonus_up", 0.50, "BURN_BONUS_UP");
    private static final Patch.Val MODE_MS = Patch.ofInt(75, "after skill left · right", "mode_ms", 10_000, "MODE_MS");
    private static final Patch.Val SHOT_RATIO = Patch.of(75, "after skill left · right", "shot_ratio", 0.25, "SHOT_RATIO");
    private static final Patch.Val BLUE_DELAY_TICKS = Patch.ofInt(75, "after skill left · right", "blue_delay_ticks", 8, "0.4초");
    private static final Patch.Val LEFT_INTERVAL_MS = Patch.ofInt(75, "after skill left · right", "left_interval_ms", 1400, "2026-11-20 : 0.8초 → 1.4초");
    private static final Patch.Val SHOT_SPEED = Patch.of(75, "after skill left · right", "shot_speed", 1.25, "초당 25m");
    private static final Patch.Val SHOT_RANGE = Patch.of(75, "after skill left · right", "shot_range", 30.0, "— 임의로 정한 값");
    private static final Patch.Val SHOT_RADIUS = Patch.of(75, "after skill left · right", "shot_radius", 0.3, "— 임의로 정한 값");
    private static final Patch.Val LINE_LENGTH = Patch.of(75, "after skill left · right", "line_length", 6.0, "LINE_LENGTH");
    private static final Patch.Val LINE_WIDTH = Patch.of(75, "after skill left · right", "line_width", 1.0, "LINE_WIDTH");
    private static final Patch.Val LINE_RATIO = Patch.of(75, "after skill left · right", "line_ratio", 0.25, "— 임의로 정한 값 (기획에 피해 없음)");
    private static final Patch.Val RIGHT_INTERVAL_MS = Patch.ofInt(75, "after skill left · right", "right_interval_ms", 2000, "RIGHT_INTERVAL_MS");
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(75, "sprint F dash", "max_tokens", 2, "MAX_TOKENS");
    private static final Patch.Val TOKEN_SECONDS = Patch.of(75, "sprint F dash", "token_seconds", 15.0, "TOKEN_SECONDS");
    private static final Patch.Val KNOCK_TICKS = Patch.ofInt(75, "sprint F dash", "knock_ticks", 7, "틱당 1칸 × 7틱 = 7m");
    private static final Patch.Val KNOCK_SPEED = Patch.of(75, "sprint F dash", "knock_speed", 1.0, "KNOCK_SPEED");
    private static final Patch.Val DASH_TICKS = Patch.ofInt(75, "sprint F dash", "dash_ticks", 40, "2초");
    private static final Patch.Val DASH_SPEED = Patch.of(75, "sprint F dash", "dash_speed", 0.5, "초당 10m — 임의로 정한 값");
    private static final Patch.Val STEP_HEIGHT = Patch.of(75, "sprint F dash", "step_height", 1.5, "STEP_HEIGHT");
    private static final Patch.Val DASH_RATIO = Patch.of(75, "sprint F dash", "dash_ratio", 0.25, "DASH_RATIO");
    private static final Patch.Val DASH_HIT_RANGE = Patch.of(75, "sprint F dash", "dash_hit_range", 0.6, "몸 사이 거리 — 임의로 정한 값");
    private static final Patch.Val BURST_COOLDOWN = Patch.of(75, "sit F burst", "burst_cooldown", 9.0, "BURST_COOLDOWN");
    private static final Patch.Val BURST_RADIUS = Patch.of(75, "sit F burst", "burst_radius", 6.0, "BURST_RADIUS");
    private static final Patch.Val BURST_PER_4AP = Patch.of(75, "sit F burst", "burst_per_4ap", 1.0, "BURST_PER_4AP");
    private static final Patch.Val BURST_WINDUP = Patch.ofInt(75, "sit F burst", "burst_windup", 16, "0.8초");
    private static final Patch.Val BURST_GAP = Patch.ofInt(75, "sit F burst", "burst_gap", 6, "0.3초");
    private static final Patch.Val BURST_END = Patch.ofInt(75, "sit F burst", "burst_end", 4, "0.2초 후딜");
    private static final Patch.Val BURST_RATIO = Patch.of(75, "sit F burst", "burst_ratio", 0.50, "— 임의로 정한 값 (기획에 피해 없음)");
    private static final Patch.Val HEAL_ONE = Patch.of(75, "sit F burst", "heal_one", 4.0, "HEAL_ONE");
    private static final Patch.Val HEAL_EACH = Patch.of(75, "sit F burst", "heal_each", 1.0, "HEAL_EACH");
    // ===== 여기까지 =====
    // 평타 대체
    // 달리기 + F
    private static final long NO_FALL_MS = 1500;              // 돌진 뒤 낙하 피해 X — 임의로 정한 값
    // 앉기 + F
    private static final double CAM_DIST = 5.0;                // — 임의로 정한 값
    private static final double CAM_UP = 1.5;                  // — 임의로 정한 값

    private static final NamedTextColor COLOR = NamedTextColor.GOLD;
    private static final Particle.DustOptions EMBER = new Particle.DustOptions(org.bukkit.Color.fromRGB(255, 120, 30), 1.1f);
    private static final Particle.DustOptions BLUE = new Particle.DustOptions(org.bukkit.Color.fromRGB(70, 170, 255), 1.1f);

    private static final class State {
        // 토큰
        int tokens = MAX_TOKENS.i();
        long nextTokenAt;
        // 돌진
        boolean dashing;
        int dashTick;
        final Set<UUID> dashHit = new HashSet<>();
        long noFallUntil;
        // 앉기 + F
        boolean bursting;
        int burstTick;
        Location origin;
        final List<LivingEntity> targets = new ArrayList<>();
        int hitIdx;
        int hitCount;
        Location lastPoint;
        ItemDisplay camera;
        double eyeOffset = 1.6;
        boolean addedInvis;
        PotionEffect prevInvis;
        // 평타 대체
        long modeUntil;
        long nextLeft, nextRight;
    }

    /** 불 추가 피해 표시 */
    private static final class Mark {
        UUID owner;
        double rate;
        double damageMult = 1;
        boolean active;            // 추가 피해가 켜졌는지 (합계 8 초과 또는 우클릭)
    }

    private static final class Shot {
        final WaterShot water = new WaterShot(SHOT_RANGE.d());
        UUID owner;
        Location pos;
        Vector dir;
        double traveled;
        double damage;
        boolean blue;
        AbilityUtil.Pierce pierce;
    }

    private static final class Pending {
        UUID owner;
        int ticks;
        double damage;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey stepKey;
    private final Map<UUID, State> states = new HashMap<>();
    /** 대상 → (때린 사람 → [시각, 피해] 목록) */
    private final Map<UUID, Map<UUID, ArrayDeque<double[]>>> hits = new HashMap<>();
    private final Map<UUID, Mark> marks = new HashMap<>();
    private final List<Shot> shots = new ArrayList<>();
    private final List<Pending> pendings = new ArrayList<>();

    public Ability75_Anran(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.stepKey = new NamespacedKey(plugin, "anran_step");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 75;
    }

    @Override
    public String name() {
        return "안란";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private boolean has(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private static boolean canHit(Player owner, Entity e) {
        return e.isValid() && AbilityUtil.canHit(owner, e);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.bursting) return true;
        if (AbilityUtil.isUtilCombo(player)) {                         // 앉기 + F
            if (!manager.isReady(player, Cool.AC)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            startBurst(player, s);
            return true;
        }
        if (player.isSprinting() || player.getCurrentInput().isSprint()) {   // 달리기 + F
            if (s.dashing) return true;
            refillTokens(player, s);
            if (s.tokens <= 0) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            if (s.tokens == MAX_TOKENS.i()) s.nextTokenAt = System.currentTimeMillis() + tokenMs(player);
            s.tokens--;
            startDash(player, s);
            return true;
        }
        return false;
    }

    private boolean inMode(State s) {
        return s != null && System.currentTimeMillis() < s.modeUntil;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.bursting) return true;
        if (!inMode(s)) return false;
        long now = System.currentTimeMillis();
        if (now >= s.nextLeft) {
            s.nextLeft = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, LEFT_INTERVAL_MS.l());   // 공격속도 (2026-12-01)
            s.modeUntil = now + MODE_MS.l();
            double dmg = StatBridge.getAttackDamage(player) * SHOT_RATIO.d();
            shoot(player, false, dmg);
            Pending pd = new Pending();
            pd.owner = player.getUniqueId();
            pd.ticks = BLUE_DELAY_TICKS.i();
            pd.damage = dmg;
            pendings.add(pd);
            if (AbilityUtil.multishot(player)) {        // 다중 발사 : 앞으로 3발 (같은 간격으로 한 발 더)
                Pending p3 = new Pending();
                p3.owner = player.getUniqueId();
                p3.ticks = BLUE_DELAY_TICKS.i() * 2;
                p3.damage = dmg;
                pendings.add(p3);
            }
            manager.showActionBar(player);
        }
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.bursting) return true;
        if (!inMode(s)) return false;
        long now = System.currentTimeMillis();
        if (now >= s.nextRight) {
            s.nextRight = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, RIGHT_INTERVAL_MS.l());
            s.modeUntil = now + MODE_MS.l();
            flameLine(player);
            manager.showActionBar(player);
        }
        return true;
    }

    private void startMode(Player p, State s) {
        s.modeUntil = System.currentTimeMillis() + MODE_MS.l();
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 패시브 : 두 번 맞히면 불
    // =========================================================================

    /** 기술 피해 (맞힌 횟수로 셈) */
    private void skillHit(Player owner, LivingEntity target, double dmg) {
        skillHit(owner, target, dmg, AbilityUtil.Kind.ATTACK);
    }

    private void skillHit(Player owner, LivingEntity target, double dmg, AbilityUtil.Kind kind) {
        skillHit(owner, target, dmg, kind, 1);
    }

    private void skillHit(Player owner, LivingEntity target, double dmg, AbilityUtil.Kind kind, double damageMult) {
        target.setNoDamageTicks(0);
        double damage = dmg * damageMult;
        AbilityUtil.abilityDamage(target, damage, owner, kind);
        registerHit(owner, target, damage, damageMult);
    }

    private void registerHit(Player owner, LivingEntity target, double dmg, double damageMult) {
        if (target.isDead() || !target.isValid()) return;
        long now = System.currentTimeMillis();
        ArrayDeque<double[]> list = hits.computeIfAbsent(target.getUniqueId(), k -> new HashMap<>())
                .computeIfAbsent(owner.getUniqueId(), k -> new ArrayDeque<>());
        while (!list.isEmpty() && now - list.peekFirst()[0] > HIT_WINDOW_MS.l()) list.pollFirst();
        list.addLast(new double[]{now, dmg});
        if (list.size() < 2) return;
        double sum = 0;
        for (double[] h : list) sum += h[1];
        target.setFireTicks(Math.max(target.getFireTicks(), BURN_TICKS.i()));
        Mark m = marks.get(target.getUniqueId());
        if (m == null || !m.owner.equals(owner.getUniqueId())) {
            m = new Mark();
            m.owner = owner.getUniqueId();
            m.rate = BURN_BONUS.d();
            marks.put(target.getUniqueId(), m);
        }
        if (sum > BURN_THRESHOLD.d() && !m.active) {
            m.active = true;
            m.damageMult = damageMult;
        }
    }

    /** 기본 공격 (근접 · 내가 쏜 화살 등) 도 맞힌 횟수로 셈 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBasicHit(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        Entity d = event.getDamager();
        Player p = d instanceof Player pl ? pl : (d instanceof Projectile pr && pr.getShooter() instanceof Player pl2 ? pl2 : null);
        if (p == null || p == target || !has(p)) return;
        registerHit(p, target, event.getFinalDamage(), 1);
    }

    /** 불이 탈 때마다 추가 피해 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBurnTick(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FIRE_TICK) return;
        if (!(event.getEntity() instanceof LivingEntity target)) return;
        Mark m = marks.get(target.getUniqueId());
        if (m == null || !m.active) return;
        Player owner = plugin.getServer().getPlayer(m.owner);
        if (owner == null) return;
        double extra = StatBridge.getAttackDamage(owner) * m.rate * m.damageMult;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!target.isValid() || target.isDead() || !owner.isOnline()) return;
            target.setNoDamageTicks(0);
            try (var look = DamageLook.minor(owner)) {
                AbilityUtil.abilityDamage(target, extra, owner, AbilityUtil.Kind.EXTRA);
            }
            target.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, target.getLocation().add(0, target.getHeight() / 2, 0),
                    6, 0.25, 0.3, 0.25, 0.02);
        });
    }

    // =========================================================================
    // 좌클릭 불씨 · 파란 불
    // =========================================================================

    private void shoot(Player p, boolean blue, double dmg) {
        AbilityUtil.useWear(p, null);
        Shot sh = new Shot();
        sh.owner = p.getUniqueId();
        Location eye = p.getEyeLocation();
        sh.dir = eye.getDirection().normalize();
        sh.pos = eye.clone().add(sh.dir.clone().multiply(0.3)).subtract(0, 0.1, 0);
        sh.damage = dmg;
        sh.blue = blue;
        sh.pierce = new AbilityUtil.Pierce(p);
        shots.add(sh);
        p.getWorld().playSound(p.getLocation(), blue ? Sound.ENTITY_BLAZE_SHOOT : Sound.ITEM_FIRECHARGE_USE, 0.6f, blue ? 1.6f : 1.3f);
    }

    private void tickShots() {
        Iterator<Shot> it = shots.iterator();
        while (it.hasNext()) {
            Shot sh = it.next();
            Player owner = plugin.getServer().getPlayer(sh.owner);
            if (owner == null || sh.traveled >= SHOT_RANGE.d() || owner.getWorld() != sh.pos.getWorld()) {
                it.remove();
                continue;
            }
            World w = sh.pos.getWorld();
            double len = Math.min(SHOT_SPEED.d() * sh.water.speed(), SHOT_RANGE.d() - sh.traveled);
            RayTraceResult hit = w.rayTrace(sh.pos, sh.dir, len, FluidCollisionMode.NEVER, true, SHOT_RADIUS.d(), e -> canHit(owner, e) && sh.pierce.fresh(e));
            Vector next = hit != null ? hit.getHitPosition() : sh.pos.toVector().add(sh.dir.clone().multiply(len));
            if (!sh.water.advance(w, sh.pos.toVector(), next) && (sh.water.range() < SHOT_RANGE.d() || sh.water.speed() < WaterShot.MIN_SPEED)) {
                it.remove();
                continue;
            }
            // 꼬리 파티클
            for (double t = 0; t < len; t += 0.4) {
                Location at = sh.pos.clone().add(sh.dir.clone().multiply(t));
                w.spawnParticle(Particle.DUST, at, 1, 0.03, 0.03, 0.03, 0, sh.blue ? BLUE : EMBER);
                w.spawnParticle(sh.blue ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, at, 1, 0.02, 0.02, 0.02, 0.005);
            }
            if (hit != null) {
                Location at = hit.getHitPosition().toLocation(w);
                if (hit.getHitEntity() instanceof LivingEntity target) {
                    skillHit(owner, target, sh.damage, AbilityUtil.Kind.PROJECTILE, sh.water.damage() * sh.pierce.mult());
                    w.spawnParticle(sh.blue ? Particle.SOUL_FIRE_FLAME : Particle.FLAME, at, 10, 0.15, 0.15, 0.15, 0.04);
                    w.playSound(at, Sound.ENTITY_BLAZE_HURT, 0.4f, sh.blue ? 1.8f : 1.4f);
                    if (sh.pierce.after(target)) {          // 관통 : 계속 날아감
                        double moved = sh.pos.toVector().distance(next);
                        sh.pos.add(sh.dir.clone().multiply(moved));
                        sh.traveled += moved;
                        continue;
                    }
                } else {
                    w.spawnParticle(Particle.SMOKE, at, 5, 0.05, 0.05, 0.05, 0.01);
                }
                it.remove();
                continue;
            }
            sh.pos.add(sh.dir.clone().multiply(len));
            sh.traveled += len;
        }
        Iterator<Pending> pi = pendings.iterator();
        while (pi.hasNext()) {
            Pending pd = pi.next();
            if (--pd.ticks > 0) continue;
            pi.remove();
            Player owner = plugin.getServer().getPlayer(pd.owner);
            State s = owner == null ? null : states.get(pd.owner);
            if (owner == null || owner.isDead() || s == null || s.bursting || !has(owner)) continue;
            shoot(owner, true, pd.damage);
        }
    }

    // =========================================================================
    // 우클릭 즉발 불
    // =========================================================================

    private void flameLine(Player p) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Vector a = eye.toVector();
        // 벽에 막히면 거기까지 — 임의로 정한 값
        double len = WaterShot.clip(p.getWorld(), a, dir, LINE_LENGTH.d());
        RayTraceResult wall = p.getWorld().rayTraceBlocks(eye, dir, len, FluidCollisionMode.NEVER, true);
        if (wall != null) len = wall.getHitPosition().distance(a);
        Vector b = a.clone().add(dir.clone().multiply(len));
        World w = p.getWorld();
        for (double t = 0.3; t <= len; t += 0.25) {
            Location at = a.clone().add(dir.clone().multiply(t)).toLocation(w);
            w.spawnParticle(Particle.FLAME, at, 2, 0.15, 0.15, 0.15, 0.02);
            if (((int) (t * 4)) % 3 == 0) w.spawnParticle(Particle.DUST, at, 1, 0.2, 0.2, 0.2, 0, EMBER);
        }
        w.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.9f, 0.8f);
        w.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.7f);
        double dmg = StatBridge.getAttackDamage(p) * LINE_RATIO.d();
        Location mid = a.clone().add(b).multiply(0.5).toLocation(w);
        for (Entity e : w.getNearbyEntities(mid, len / 2 + 2, len / 2 + 2, len / 2 + 2)) {
            if (!canHit(p, e)) continue;
            LivingEntity le = (LivingEntity) e;
            if (AbilityUtil.distanceToSegment(a, b, le) > LINE_WIDTH.d() / 2) continue;
            boolean burning = le.getFireTicks() > 0;
            if (burning) {
                le.setFireTicks(le.getFireTicks() + BURN_TICKS.i());         // 6초 연장
                Mark m = marks.get(le.getUniqueId());
                if (m == null || !m.owner.equals(p.getUniqueId())) {
                    m = new Mark();
                    m.owner = p.getUniqueId();
                    marks.put(le.getUniqueId(), m);
                }
                m.rate = BURN_BONUS_UP.d();
                m.damageMult = 1;
                m.active = true;
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, le.getLocation().add(0, le.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0.03);
            }
            skillHit(p, le, dmg);
        }
    }

    // =========================================================================
    // 달리기 + F 돌진
    // =========================================================================

    private long tokenMs(Player p) {
        double haste = Math.min(90, Math.max(0, StatBridge.getSkillHaste(p)));
        return (long) (TOKEN_SECONDS.d() * 1000 * (1 - haste / 100.0));
    }

    private void refillTokens(Player p, State s) {
        long now = System.currentTimeMillis();
        while (s.tokens < MAX_TOKENS.i() && now >= s.nextTokenAt) {
            s.tokens++;
            if (s.tokens < MAX_TOKENS.i()) s.nextTokenAt += tokenMs(p);
        }
    }

    private void startDash(Player p, State s) {
        s.dashing = true;
        s.dashTick = 0;
        s.dashHit.clear();
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) {
            step.removeModifier(stepKey);
            step.addModifier(new AttributeModifier(stepKey, STEP_HEIGHT.d() - step.getBaseValue(), AttributeModifier.Operation.ADD_NUMBER,
                    EquipmentSlotGroup.ANY));
        }
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1.0f, 0.6f);
        p.getWorld().spawnParticle(Particle.FLAME, p.getLocation().add(0, 1, 0), 25, 0.3, 0.5, 0.3, 0.08);
        startMode(p, s);
    }

    private void tickDash(Player p, State s) {
        s.dashTick++;
        p.setFallDistance(0);
        if (s.dashTick <= KNOCK_TICKS.i()) {
            Vector v = p.getLocation().getDirection().multiply(KNOCK_SPEED.d());
            if (s.dashTick == 1 && p.isOnGround() && v.getY() < 0.15) v.setY(0.15);      // 땅 마찰 줄이기
            p.setVelocity(v);
        } else {
            Vector h = AbilityUtil.horizontalForward(p).multiply(DASH_SPEED.d());
            h.setY(p.getVelocity().getY());                    // 위아래 이동은 그대로
            p.setVelocity(h);
        }
        if (s.dashTick % 2 == 0) p.getWorld().spawnParticle(Particle.FLAME, p.getLocation().add(0, 0.6, 0), 4, 0.25, 0.3, 0.25, 0.01);
        // 부딪힌 대상
        double dmg = StatBridge.getAttackDamage(p) * DASH_RATIO.d();
        for (Entity e : p.getNearbyEntities(2, 2, 2)) {
            if (!canHit(p, e) || s.dashHit.contains(e.getUniqueId())) continue;
            LivingEntity le = (LivingEntity) e;
            if (!p.getBoundingBox().clone().expand(DASH_HIT_RANGE.d()).overlaps(le.getBoundingBox())) continue;
            s.dashHit.add(le.getUniqueId());
            try (var look = DamageLook.special(p)) {
                skillHit(p, le, dmg);
            }
            p.getWorld().playSound(le.getLocation(), Sound.ENTITY_GENERIC_BURN, 0.6f, 1.2f);
        }
        if (s.dashTick >= KNOCK_TICKS.i() + DASH_TICKS.i()) endDash(p, s);
    }

    private void endDash(Player p, State s) {
        if (!s.dashing) return;
        s.dashing = false;
        s.dashHit.clear();
        s.noFallUntil = System.currentTimeMillis() + NO_FALL_MS;
        if (p != null) {
            AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) step.removeModifier(stepKey);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.bursting) {
            event.setCancelled(true);                          // 사라져 있는 동안 피해 X — 임의로 정한 값
            return;
        }
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && (s.dashing || System.currentTimeMillis() < s.noFallUntil)) event.setCancelled(true);
    }

    // =========================================================================
    // 앉기 + F
    // =========================================================================

    private void startBurst(Player p, State s) {
        if (s.dashing) endDash(p, s);
        Location c = p.getLocation();
        double r = BURST_RADIUS.d() + BURST_PER_4AP.d() * StatBridge.getMagic(p) / 4.0;
        s.targets.clear();
        Vector center = c.toVector().add(new Vector(0, p.getHeight() / 2, 0));
        for (Entity e : p.getWorld().getNearbyEntities(c, r + 2, r + 2, r + 2)) {
            if (!canHit(p, e)) continue;
            LivingEntity le = (LivingEntity) e;
            if (AbilityUtil.distanceToBody(center, le) <= r) s.targets.add(le);
        }
        s.targets.sort(Comparator.comparingDouble((LivingEntity le) -> le.getLocation().distanceSquared(c)).reversed());   // 먼 순서
        AbilityUtil.ring(c.clone().add(0, 0.1, 0), r, EMBER, (int) Math.max(48, r * 10));
        p.getWorld().playSound(c, Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.6f);
        p.getWorld().spawnParticle(Particle.FLAME, c.clone().add(0, 1, 0), 40, 0.4, 0.7, 0.4, 0.08);
        if (s.targets.isEmpty()) {                               // 아무도 없으면 바로 다시 나타남
            plugin.getAbilityManager().setCooldown(p, Cool.AC, BURST_COOLDOWN.d());
            startMode(p, s);
            return;
        }
        s.bursting = true;
        s.burstTick = 0;
        s.hitIdx = 0;
        s.hitCount = 0;
        s.origin = c.clone();
        s.lastPoint = c.clone().add(0, 1, 0);
        // 숨기 + 3인칭 카메라 (43번 슬라이드킥 방식)
        for (Player other : plugin.getServer().getOnlinePlayers()) if (other != p) other.hidePlayer(plugin, p);
        s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        s.addedInvis = true;
        p.sendEquipmentChange(p, EquipmentSlot.HAND, ItemStack.of(Material.AIR));
        for (Entity e : p.getNearbyEntities(48, 48, 48)) {
            if (e instanceof Mob mob && mob.getTarget() == p) mob.setTarget(null);
        }
        Location camAt = cameraSpot(p, s);
        s.camera = p.getWorld().spawn(camAt, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        s.camera.addPassenger(p);
    }

    private Location cameraSpot(Player p, State s) {
        World w = s.origin.getWorld();
        Location pivot = s.origin.clone().add(0, 1.6 + CAM_UP, 0);
        Vector back = p.getEyeLocation().getDirection().multiply(-1);
        double dist = CAM_DIST;
        RayTraceResult hit = w.rayTraceBlocks(pivot, back, CAM_DIST, FluidCollisionMode.NEVER, true);
        if (hit != null) dist = Math.max(0.6, hit.getHitPosition().distance(pivot.toVector()) - 0.3);
        Location cam = pivot.toVector().add(back.multiply(dist)).toLocation(w).subtract(0, s.eyeOffset, 0);
        cam.setYaw(0);
        cam.setPitch(0);
        return cam;
    }

    private void tickBurst(Player p, State s) {
        s.burstTick++;
        if (s.camera == null || !s.camera.isValid()) {
            endBurst(p, s, false);
            return;
        }
        if (p.getVehicle() != s.camera) s.camera.addPassenger(p);
        double off = p.getEyeLocation().getY() - s.camera.getLocation().getY();
        if (off > 0.1 && off < 3) s.eyeOffset = off;
        s.camera.teleport(cameraSpot(p, s));
        if (s.burstTick % 3 == 0) {
            p.getWorld().spawnParticle(Particle.FLAME, s.origin.clone().add(0, 1, 0), 3, 0.3, 0.5, 0.3, 0.01);
        }
        int n = s.targets.size();
        int t = s.burstTick - BURST_WINDUP.i();
        if (t >= 0 && t % BURST_GAP.i() == 0 && s.hitIdx < n) {
            LivingEntity le = s.targets.get(s.hitIdx++);
            if (le.isValid() && !le.isDead() && le.getWorld() == s.origin.getWorld()) {
                Location to = le.getLocation().add(0, le.getHeight() / 2, 0);
                trail(s.lastPoint, to);
                s.lastPoint = to;
                try (var look = DamageLook.special(p)) {
                    skillHit(p, le, StatBridge.getAttackDamage(p) * BURST_RATIO.d());
                }
                s.hitCount++;
                le.getWorld().spawnParticle(Particle.FLAME, to, 25, 0.3, 0.4, 0.3, 0.06);
                le.getWorld().playSound(to, Sound.ENTITY_BLAZE_SHOOT, 0.8f, 1.2f);
            }
        }
        if (s.burstTick >= BURST_WINDUP.i() + BURST_GAP.i() * n + BURST_END.i() && s.hitIdx >= n) {
            endBurst(p, s, true);
        }
    }

    private void trail(Location a, Location b) {
        if (a.getWorld() != b.getWorld()) return;
        Vector d = b.toVector().subtract(a.toVector());
        int k = Math.max(2, (int) (d.length() * 3));
        for (int i = 0; i <= k; i++) {
            Location at = a.clone().add(d.clone().multiply(i / (double) k));
            a.getWorld().spawnParticle(Particle.FLAME, at, 1, 0.05, 0.05, 0.05, 0.01);
            if (i % 2 == 0) a.getWorld().spawnParticle(Particle.DUST, at, 1, 0.05, 0.05, 0.05, 0, EMBER);
        }
    }

    /** 다시 나타남 (apply = 정상 종료 → 회복 · 쿨타임 · 평타 대체) */
    private void endBurst(Player p, State s, boolean apply) {
        if (!s.bursting) return;
        s.bursting = false;
        if (s.camera != null && s.camera.isValid()) {
            s.camera.eject();
            s.camera.remove();
        }
        s.camera = null;
        if (p != null) {
            if (p.isInsideVehicle()) p.leaveVehicle();
            if (s.origin != null && p.isOnline() && !p.isDead()) {
                Location back = s.origin.clone();
                back.setYaw(p.getLocation().getYaw());
                back.setPitch(p.getLocation().getPitch());
                p.teleport(back);
                trail(s.lastPoint, s.origin.clone().add(0, 1, 0));
                p.getWorld().spawnParticle(Particle.FLAME, s.origin.clone().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.06);
                p.getWorld().playSound(s.origin, Sound.ITEM_FIRECHARGE_USE, 0.9f, 1.2f);
            }
            for (Player other : plugin.getServer().getOnlinePlayers()) other.showPlayer(plugin, p);
            if (s.addedInvis) {
                p.removePotionEffect(PotionEffectType.INVISIBILITY);
                if (s.prevInvis != null && !s.prevInvis.isInfinite()) p.addPotionEffect(s.prevInvis);
            }
            p.updateInventory();
            if (apply) {
                double heal = s.hitCount == 1 ? HEAL_ONE.d() : s.hitCount * HEAL_EACH.d();
                AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
                double max = mh == null ? 20 : mh.getValue();
                if (heal > 0 && !p.isDead()) p.setHealth(Math.min(max, p.getHealth() + heal));
                plugin.getAbilityManager().setCooldown(p, Cool.AC, BURST_COOLDOWN.d());
                startMode(p, s);
            }
        }
        s.addedInvis = false;
        s.prevInvis = null;
        s.targets.clear();
        s.origin = null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.bursting) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.bursting) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joined = event.getPlayer();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (!en.getValue().bursting) continue;
            Player hidden = plugin.getServer().getPlayer(en.getKey());
            if (hidden != null && hidden != joined) joined.hidePlayer(plugin, hidden);
        }
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (p.isDead()) {
                stopActive(p, s);
                continue;
            }
            refillTokens(p, s);
            if (s.dashing) tickDash(p, s);
            if (s.bursting) tickBurst(p, s);
        }
        tickShots();
        // 불 꺼진 표시 · 오래된 기록 정리
        if (plugin.getServer().getCurrentTick() % 20 == 0) {
            long now = System.currentTimeMillis();
            marks.entrySet().removeIf(en -> {
                Entity e = plugin.getServer().getEntity(en.getKey());
                return e == null || e.isDead() || e.getFireTicks() <= 0;
            });
            hits.values().forEach(m -> m.values().removeIf(l -> l.isEmpty() || now - l.peekLast()[0] > HIT_WINDOW_MS.l()));
            hits.values().removeIf(Map::isEmpty);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        List<Component> parts = new ArrayList<>();
        long now = System.currentTimeMillis();
        if (s.bursting) parts.add(Component.text("업화 " + s.hitIdx + "/" + s.targets.size(), COLOR));
        else if (manager.get(player, Cool.AC) > 0) parts.add(Component.text("업화 " + Cool.format(manager.get(player, Cool.AC)) + "s", NamedTextColor.GRAY));
        if (s.tokens < MAX_TOKENS.i()) {
            String dots = "●".repeat(s.tokens) + "○".repeat(MAX_TOKENS.i() - s.tokens);
            parts.add(Component.text("돌진 " + dots + " (" + Cool.format(Math.max(0, (s.nextTokenAt - now) / 1000.0)) + "s)",
                    s.tokens > 0 ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        }
        if (inMode(s)) parts.add(Component.text("불꽃 평타 " + Cool.format((s.modeUntil - now) / 1000.0) + "s", COLOR));
        if (parts.isEmpty()) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    // =========================================================================
    // 초기화 · 퇴장
    // =========================================================================

    /** 진행 중인 것만 끝내기 (토큰은 남김) */
    private void stopActive(Player p, State s) {
        endDash(p, s);
        endBurst(p, s, false);
        s.modeUntil = 0;
        pendings.removeIf(pd -> p != null && pd.owner.equals(p.getUniqueId()));
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) stopActive(plugin.getServer().getPlayer(uuid), s);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) stopActive(plugin.getServer().getPlayer(uuid), s);
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.tokens < MAX_TOKENS.i()) s.nextTokenAt += offlineMs;
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) {
            stopActive(plugin.getServer().getPlayer(en.getKey()), en.getValue());
        }
        shots.clear();
        pendings.clear();
    }
}
