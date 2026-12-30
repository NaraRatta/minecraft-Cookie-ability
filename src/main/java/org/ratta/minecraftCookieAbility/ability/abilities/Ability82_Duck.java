package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import com.destroystokyo.paper.entity.Pathfinder;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 82번 - 까까 클래식 (예전 이름 오리 군단)   [유틸: 앉기 + F] [공격: 우클릭 + F]
 *
 * 패시브 : 평타 게이지가 다 찬 (90% 이상) 근접 공격으로 피해를 주면 토큰 +1 (최대 8). 지속 2.5초, 피해를 줄 때마다 다시 2.5초 (끝나면 전부 사라짐)
 *          토큰 1개당 내가 주는 피해 (평타 · 투사체) +8%
 *          8토큰일 때 피해를 주면 헬창 오리 (동시에 1마리) 가 내 옆에 생김. 따라다니지 않고, 내가 피해를 주면 그 대상에게 아령을 던짐
 *          (초속 20m, 최대 60m, 피해 = 공격력 30% + 토큰당 8% — 임의로 정한 값). 5초 (피해를 줄 때마다 다시 5초), 토큰을 모두 잃어도 사라짐
 *          생기고 30초가 지나야 다시 생길 수 있음
 *          헬창 오리 8m 안에 있으면 0.5초마다 힘 II 3초
 *
 * [앉기 + F] 오리 소환 : 오리 4마리 + 마법 30당 1마리. 30초 (소환 때부터), 쿨타임 35초 (cool_ab, 소환 때부터)
 *   주변을 호기심 있게 돌아다니다 멈추다 함. 8m 멀어지면 몸을 내 쪽으로 다 돌린 뒤 천천히 (초속 3m) 따라오고 20m 멀어지면 내 옆으로 순간이동
 *   오리끼리는 겹치지 않게 밀어냄. 있는 동안 돌고래의 가호
 *   내가 피해를 주면 → 토큰의 절반 (최소 1 — 임의로 정한 값) 마리가 그 대상에게 달려감 (초속 5m, 물에서 12m, 최대 30m)
 *   닿으면 자폭 : 대상 + 주변 1.5m 에 공격력 10% + 토큰당 8%, 오리는 사라짐. 경로를 못 찾거나 3대 맞아도 사라짐
 *
 * [우클릭 + F] 회전 (검 · 도끼 · 괭이) : 2.5초 동안 무기를 돌림. 이동 속도 +20%, 받는 피해 무시 + 누적 (0 ~ 50)
 *   돌리는 중 슬롯 바꾸기 · 좌클릭 · 우클릭 = 3m 안 내려찍기 : 공격력 100% + 누적 피해 50%, 속박 1초 + 마법 10당 0.1초
 *   2.5초 동안 안 누르면 끝날 때 저절로 내려찍음 (임의로 정한 값). 쿨타임 13초 (cool_ac, 끝난 뒤)
 *   돌리는 중 F = 거대한 닭 소환 · 탑승 (회전은 계속). 닭이 쿨타임이면 F = 회전 취소
 *   닭 : 체력 = 내 최대 체력 50%, 최대 45초. 내 이동 속도의 200% 로 달림, 물 위에서는 통통 튀며 뜸
 *        점프 키 = 점프력 300% (땅에 닿아야 다시). 달리기 키 = 누르는 방향으로 8m 대시 (쿨타임 8초). 내려도 시간 안에는 닭을 우클릭 (또는 5m 안에서 우클릭) 하면 다시 탐
 *        쿨타임 120초 (cool_ps, 닭이 사라진 뒤). 닭 쿨타임은 우클릭을 누르고 있을 때만 액션바에 보임
 */
public class Ability82_Duck implements Ability, Listener {

    // ===== 패시브 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(82, "passive token", "max_tokens", 8, "MAX_TOKENS");
    private static final Patch.Val TOKEN_MS = Patch.ofInt(82, "passive token", "token_ms", 2500, "TOKEN_MS");
    private static final Patch.Val TOKEN_BONUS = Patch.of(82, "passive token", "token_bonus", 0.08, "토큰당 피해 +8%");
    private static final Patch.Val FULL_CHARGE = Patch.of(82, "passive token", "full_charge", 0.9, "평타 게이지 90% 이상 = 다 찬 것");
    private static final Patch.Val BUFF_MS = Patch.ofInt(82, "passive buff duck", "buff_ms", 5000, "5초, 내가 피해를 줄 때마다 다시 5초");
    private static final Patch.Val BUFF_EVERY_MS = Patch.ofInt(82, "passive buff duck", "buff_every_ms", 30000, "30초마다 한 번 생길 수 있음 (생길 때부터)");
    private static final Patch.Val BUFF_AURA = Patch.of(82, "passive buff duck", "buff_aura", 8, "BUFF_AURA");
    private static final Patch.Val BELL_DMG = Patch.of(82, "passive buff duck", "bell_dmg", 0.30, "공격력 30% — 임의로 정한 값");
    private static final Patch.Val BELL_DMG_PER_TOKEN = Patch.of(82, "passive buff duck", "bell_dmg_per_token", 0.08, "— 임의로 정한 값");
    private static final Patch.Val BELL_SPEED = Patch.of(82, "passive buff duck", "bell_speed", 20.0 / 20, "초속 20m");
    private static final Patch.Val BELL_RANGE = Patch.of(82, "passive buff duck", "bell_range", 60, "BELL_RANGE");
    private static final Patch.Val BELL_GAP_MS = Patch.ofInt(82, "passive buff duck", "bell_gap_ms", 250, "아령 최소 간격 — 임의로 정한 값");
    private static final Patch.Val DUCK_COOLDOWN = Patch.of(82, "sit F ducks", "duck_cooldown", 35, "DUCK_COOLDOWN");
    private static final Patch.Val DUCK_MS = Patch.ofInt(82, "sit F ducks", "duck_ms", 30000, "DUCK_MS");
    private static final Patch.Val BASE_DUCKS = Patch.ofInt(82, "sit F ducks", "base_ducks", 4, "BASE_DUCKS");
    private static final Patch.Val AP_PER_DUCK = Patch.of(82, "sit F ducks", "ap_per_duck", 30, "AP_PER_DUCK");
    private static final Patch.Val DUCK_DMG = Patch.of(82, "sit F ducks", "duck_dmg", 0.10, "공격력 10%");
    private static final Patch.Val DUCK_DMG_PER_TOKEN = Patch.of(82, "sit F ducks", "duck_dmg_per_token", 0.08, "DUCK_DMG_PER_TOKEN");
    private static final Patch.Val BLAST_RADIUS = Patch.of(82, "sit F ducks", "blast_radius", 1.5, "자폭 범위 — 임의로 정한 값");
    private static final Patch.Val DUCK_RUN = Patch.of(82, "sit F ducks", "duck_run", 5.0 / 20, "초속 5m (블록/틱)");
    private static final Patch.Val DUCK_SWIM = Patch.of(82, "sit F ducks", "duck_swim", 12.0 / 20, "물에서 초속 12m");
    private static final Patch.Val DUCK_CHASE_MAX = Patch.of(82, "sit F ducks", "duck_chase_max", 30, "최대 30m 달려감");
    private static final Patch.Val DUCK_MAX_HITS = Patch.ofInt(82, "sit F ducks", "duck_max_hits", 3, "DUCK_MAX_HITS");
    private static final Patch.Val DUCK_FOLLOW = Patch.of(82, "sit F ducks", "duck_follow", 8, "8m 넘으면 따라옴");
    private static final Patch.Val DUCK_TELEPORT = Patch.of(82, "sit F ducks", "duck_teleport", 20, "20m 넘으면 순간이동");
    private static final Patch.Val SPIN_COOLDOWN = Patch.of(82, "right F spin", "spin_cooldown", 13, "SPIN_COOLDOWN");
    private static final Patch.Val SPIN_MS = Patch.ofInt(82, "right F spin", "spin_ms", 2500, "SPIN_MS");
    private static final Patch.Val SPIN_SPEED = Patch.of(82, "right F spin", "spin_speed", 1.2, "이동 속도 +20%");
    private static final Patch.Val SPIN_STORE_MAX = Patch.of(82, "right F spin", "spin_store_max", 50, "SPIN_STORE_MAX");
    private static final Patch.Val SLAM_RADIUS = Patch.of(82, "right F spin", "slam_radius", 3, "SLAM_RADIUS");
    private static final Patch.Val SLAM_ATK = Patch.of(82, "right F spin", "slam_atk", 1.0, "SLAM_ATK");
    private static final Patch.Val SLAM_STORED = Patch.of(82, "right F spin", "slam_stored", 0.5, "SLAM_STORED");
    private static final Patch.Val ROOT_BASE = Patch.of(82, "right F spin", "root_base", 1.0, "1초");
    private static final Patch.Val ROOT_PER_10AP = Patch.of(82, "right F spin", "root_per_10ap", 0.1, "마법 10당 0.1초");
    private static final Patch.Val RIDE_COOLDOWN = Patch.of(82, "spin F chicken", "ride_cooldown", 120, "RIDE_COOLDOWN");
    private static final Patch.Val RIDE_MS = Patch.ofInt(82, "spin F chicken", "ride_ms", 45000, "RIDE_MS");
    private static final Patch.Val CHICKEN_HP = Patch.of(82, "spin F chicken", "chicken_hp", 0.5, "내 최대 체력 50%");
    private static final Patch.Val CHICKEN_SPEED = Patch.of(82, "spin F chicken", "chicken_speed", 2.0, "내 이동 속도의 200%");
    private static final Patch.Val CHICKEN_JUMP = Patch.of(82, "spin F chicken", "chicken_jump", 1.25 * 3.0, "점프력 300% (블록)");
    private static final Patch.Val CHICKEN_SIZE = Patch.of(82, "spin F chicken", "chicken_size", 3.0, "크기 3배 — 임의로 정한 값");
    private static final Patch.Val DASH_DIST = Patch.of(82, "spin F chicken", "dash_dist", 8, "달리기 키 대시 거리 — 임의로 정한 값");
    private static final Patch.Val DASH_COOLDOWN_MS = Patch.ofInt(82, "spin F chicken", "dash_cooldown_ms", 8000, "DASH_COOLDOWN_MS");
    // ===== 여기까지 =====

    // ===== 오리 =====
    private static final double DUCK_FOLLOW_SPEED = 3.0 / 20;    // 따라올 때 초속 3m — 임의로 정한 값
    private static final float DUCK_TURN = 15;                   // 따라오기 전 몸 돌리기 (틱당 15도) — 임의로 정한 값
    private static final double DUCK_GAP = 0.9;                  // 오리끼리 이 거리 안이면 밀어냄 — 임의로 정한 값
    private static final double DUCK_WANDER_R = 3.5;             // 돌아다니는 범위 (내 주변) — 임의로 정한 값
    private static final double DUCK_WALK = 2.0 / 20;            // 돌아다닐 때 초속 2m — 임의로 정한 값
    private static final float DUCK_SCALE = 0.4f;                // 모델 크기 (원본 2.6블록 → 약 1블록) — 임의로 정한 값

    // ===== 헬창 오리 =====
    private static final float BUFF_SCALE = 0.55f;               // 원본 3.3블록 → 약 1.8블록 — 임의로 정한 값

    // ===== 회전 · 내려찍기 =====
    private static final long SPIN_INPUT_GUARD_MS = 250;         // 시작 직후 우클릭은 무시 (우클릭 + F 의 우클릭) — 임의로 정한 값

    // ===== 거대한 닭 =====
    private static final double CHICKEN_FLOAT = 0.22;            // 물 위 통통 — 임의로 정한 값
    private static final double REMOUNT_RANGE = 5;
    private static final int DASH_TICKS = 5;                     // 0.25초에 — 임의로 정한 값

    private enum Mode { PAUSE, WANDER, FOLLOW, CHASE }

    private static final class Duck {
        Chicken body;
        CubeModel.Instance model;
        Mode mode = Mode.PAUSE;
        long modeUntil;
        Location goal;
        LivingEntity target;
        double travelled;
        int hits;
        int fails;
        int stuckTicks;
        double mod = 1;
        double speedAvg;
        Location last;
        double phase;
        float yaw;
        int tick;
        boolean turned;
        boolean dead;
    }

    private static final class Bell {
        final WaterShot water = new WaterShot(BELL_RANGE.d());
        AbilityUtil.Pierce pc;      // 관통 인챈트
        CubeModel.Instance model;
        Location pos;
        Vector vel;
        double travelled;
        float spin;
        double damage;
    }

    private static final class Buff {
        CubeModel.Instance model;
        Location at;
        long until;
        float yaw;
        long nextAura;
        long lastThrow;
        int hop;
    }

    private static final class Spin {
        long start;
        long end;
        double stored;
        ItemDisplay weapon;
        float angle;
    }

    private static final class Ride {
        Chicken chicken;
        long until;
        boolean sprintPrev;
        int dashTicks;
        Vector dashDir;
        long dashReadyAt;
    }

    private static final class State {
        int tokens;
        long tokenUntil;
        float charge;
        long chargeAt;
        final List<Duck> ducks = new ArrayList<>();
        long ducksUntil;
        Buff buff;
        long buffReadyAt;
        final List<Bell> bells = new ArrayList<>();
        Spin spin;
        Ride ride;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey ownKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final CubeModel yellow, white, buffModel, bellModel;

    public Ability82_Duck(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.ownKey = new NamespacedKey(plugin, "duck_owner");
        this.yellow = CubeModel.load(plugin, "models/duck_yellow.txt");
        this.white = CubeModel.load(plugin, "models/duck_white.txt");
        this.buffModel = CubeModel.load(plugin, "models/duck_buff.txt");
        this.bellModel = CubeModel.load(plugin, "models/duck_dumbbell.txt");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 82;
    }

    @Override
    public String name() {
        return "까까 클래식";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private double atk(Player p) {
        return StatBridge.getAttackDamage(p);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = state(p);
        if (s.spin != null) {
            if (AbilityUtil.isUtilCombo(p)) summonDucks(p, s, m);
            else chickenKey(p, s, m);
            return true;
        }
        if (AbilityUtil.isUtilCombo(p)) {
            summonDucks(p, s, m);
            return true;
        }
        if (AbilityUtil.isAttackCombo(m, p)) {
            startSpin(p, s, m);
            return true;
        }
        return false;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.spin == null) return false;
        endSpin(p, s, true);
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return false;
        long now = System.currentTimeMillis();
        if (s.spin != null) {
            if (now - s.spin.start >= SPIN_INPUT_GUARD_MS && m.isFreshRightClick(p)) {
                endSpin(p, s, true);
                return true;
            }
            return false;
        }
        if (s.ride != null && s.ride.chicken.isValid() && !s.ride.chicken.getPassengers().contains(p) && !p.isInsideVehicle()
                && p.getWorld().equals(s.ride.chicken.getWorld())
                && p.getLocation().distance(s.ride.chicken.getLocation()) <= REMOUNT_RANGE) {
            mount(p, s.ride);
            return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.spin == null || !owns(p)) return;
        event.setCancelled(true);
        endSpin(p, s, true);
    }

    // =========================================================================
    // 패시브 : 토큰 · 오리 출동 · 아령
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPreAttack(PrePlayerAttackEntityEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        s.charge = p.getAttackCooldown();
        s.chargeAt = System.currentTimeMillis();
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeal(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return;
        Entity damager = event.getDamager();
        boolean projectile = false;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player sh) {
            damager = sh;
            projectile = true;
        }
        if (!(damager instanceof Player p) || !owns(p)) return;
        if (!(event.getEntity() instanceof LivingEntity target) || target == p) return;
        State s = state(p);
        if (isMine(s, target)) {
            event.setCancelled(true);
            return;
        }
        long now = System.currentTimeMillis();
        if (s.tokens > 0 && now >= s.tokenUntil) loseTokens(s);
        if (s.tokens > 0) event.setDamage(event.getDamage() * (1 + TOKEN_BONUS.d() * s.tokens));

        boolean direct = projectile || event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK;
        if (!direct) return;                                   // 휩쓸기 등은 배율만
        boolean full = !projectile && now - s.chargeAt < 300 && s.charge >= FULL_CHARGE.d();
        boolean wasMax = s.tokens >= MAX_TOKENS.i();
        if (full && s.tokens < MAX_TOKENS.i()) s.tokens++;
        if (s.tokens > 0) s.tokenUntil = now + TOKEN_MS.l();

        if (s.buff != null) {
            s.buff.until = now + BUFF_MS.l();
            throwBell(p, s, target);
        } else if (wasMax && now >= s.buffReadyAt) spawnBuff(p, s);
        if (!s.ducks.isEmpty()) dispatch(p, s, target);
    }

    private void loseTokens(State s) {
        s.tokens = 0;
        removeBuff(s);
    }

    private boolean isMine(State s, Entity e) {
        for (Duck d : s.ducks) if (d.body == e) return true;
        return s.ride != null && s.ride.chicken == e;
    }

    private UUID ownerOf(Entity e) {
        String v = e.getPersistentDataContainer().get(ownKey, PersistentDataType.STRING);
        if (v == null) return null;
        try {
            return UUID.fromString(v);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    // =========================================================================
    // 오리 소환
    // =========================================================================

    private void summonDucks(Player p, State s, AbilityManager m) {
        if (!s.ducks.isEmpty() || !m.isReady(p, Cool.AB)) return;
        if (yellow.isEmpty()) {
            m.flashError(p, "오리 모델을 찾지 못했습니다");
            return;
        }
        int n = BASE_DUCKS.i() + (int) Math.floor(StatBridge.getMagic(p) / AP_PER_DUCK.d()) + (AbilityUtil.multishot(p) ? 2 : 0);   // 다중 발사 : 오리 떼 +2
        Location c = p.getLocation();
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n + Math.random() * 0.4;
            Location at = c.clone().add(Math.cos(a) * 1.6, 0.6, Math.sin(a) * 1.6);
            Location g = AbilityUtil.groundBelow(at, 4);
            if (g == null || !g.getBlock().isPassable()) g = c.clone();
            s.ducks.add(spawnDuck(p, g, i % 4 == 3));
        }
        s.ducksUntil = System.currentTimeMillis() + DUCK_MS.l();
        m.setCooldown(p, Cool.AB, DUCK_COOLDOWN.d());
        World w = p.getWorld();
        w.playSound(c, Sound.ENTITY_CHICKEN_AMBIENT, 1.2f, 1.6f);
        w.playSound(c, Sound.ENTITY_CHICKEN_EGG, 1.0f, 1.2f);
        w.spawnParticle(Particle.CLOUD, c.clone().add(0, 0.4, 0), 24, 1.2, 0.2, 1.2, 0.02);
        m.showActionBar(p);
    }

    private Duck spawnDuck(Player p, Location at, boolean isWhite) {
        Duck d = new Duck();
        d.yaw = (float) (Math.random() * 360);
        Location l = at.clone();
        l.setYaw(d.yaw);
        l.setPitch(0);
        d.body = at.getWorld().spawn(l, Chicken.class, c -> {
            AbilityUtil.own(c, p);
            c.setPersistent(false);
            c.setInvisible(true);
            c.setSilent(true);
            c.setCollidable(false);
            c.setEggLayTime(Integer.MAX_VALUE);
            c.setAdult();
            c.setAgeLock(true);
            c.setRemoveWhenFarAway(false);
            attr(c, Attribute.SCALE, 1.3);
            attr(c, Attribute.MOVEMENT_SPEED, 0.3);
            attr(c, Attribute.STEP_HEIGHT, 1.0);
            c.getPersistentDataContainer().set(ownKey, PersistentDataType.STRING, p.getUniqueId().toString());
        });
        Bukkit.getMobGoals().removeAllGoals(d.body);
        d.body.getPathfinder().setCanFloat(true);
        p.hideEntity(plugin, d.body);                    // 주인이 오리를 잘못 때리지 않게 (몸통은 주인에게 안 보임)
        d.model = (isWhite ? white : yellow).spawn(at, duckRot(d.yaw, 0), DUCK_SCALE, new Vector3f(-0.6f, 0, 0), 1.0f);
        d.last = d.body.getLocation();
        d.modeUntil = System.currentTimeMillis() + (long) (Math.random() * 1200);
        return d;
    }

    private static void attr(LivingEntity e, Attribute a, double v) {
        AttributeInstance ai = e.getAttribute(a);
        if (ai != null) ai.setBaseValue(v);
    }

    private static Quaternionf duckRot(float yaw, float roll) {
        return CubeModel.look(yaw, 0).rotateZ(roll).mul(CubeModel.X_TO_Z);
    }

    /** 내가 때린 대상에게 토큰 절반 마리 출동 (가까운 오리부터) */
    private void dispatch(Player p, State s, LivingEntity target) {
        int n = Math.max(1, s.tokens / 2);
        List<Duck> free = new ArrayList<>();
        for (Duck d : s.ducks) if (!d.dead && d.mode != Mode.CHASE) free.add(d);
        Location t = target.getLocation();
        free.sort((a, b) -> Double.compare(dist2(a.body.getLocation(), t), dist2(b.body.getLocation(), t)));
        for (int i = 0; i < n && i < free.size(); i++) {
            Duck d = free.get(i);
            d.mode = Mode.CHASE;
            d.target = target;
            d.travelled = 0;
            d.fails = 0;
            d.stuckTicks = 0;
            d.mod = guessMod(DUCK_RUN.d());
            d.tick = 0;
            d.body.getWorld().playSound(d.body.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 0.8f, 1.9f);
        }
    }

    private static double dist2(Location a, Location b) {
        return a.getWorld().equals(b.getWorld()) ? a.distanceSquared(b) : Double.MAX_VALUE;
    }

    /** 원하는 속도 (블록/틱) 의 첫 길찾기 속도 배율 추정 (이동 속성 0.3 기준). 실제 속도를 보고 계속 맞춰 감 */
    private static double guessMod(double v) {
        return Math.sqrt(v / 1.596) / 0.3;
    }

    private void tickDucks(Player p, State s, long now) {
        if (s.ducks.isEmpty()) return;
        if (now >= s.ducksUntil) {
            endDucks(s);
            return;
        }
        for (Duck d : new ArrayList<>(s.ducks)) if (!d.dead) tickDuck(p, s, d, now);
        s.ducks.removeIf(d -> d.dead);
        separate(s.ducks);
        if (s.ducks.isEmpty()) {
            endDucks(s);
            return;
        }
        if (now % 500 < 50 || p.getPotionEffect(PotionEffectType.DOLPHINS_GRACE) == null) {
            p.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, 30, 0, true, false, true));
        }
    }

    private void tickDuck(Player p, State s, Duck d, long now) {
        Chicken b = d.body;
        if (!b.isValid() || b.isDead()) {
            killDuck(d, true);
            return;
        }
        d.tick++;
        Location cur = b.getLocation();
        Location own = p.getLocation();
        boolean sameWorld = cur.getWorld().equals(own.getWorld());
        double moved = sameWorld && d.last.getWorld().equals(cur.getWorld())
                ? Math.hypot(cur.getX() - d.last.getX(), cur.getZ() - d.last.getZ()) : 0;
        double dx = cur.getX() - d.last.getX(), dz = cur.getZ() - d.last.getZ();
        d.last = cur;
        d.speedAvg = d.speedAvg * 0.7 + moved * 0.3;
        double od = sameWorld ? cur.distance(own) : Double.MAX_VALUE;
        boolean water = b.isInWater();
        if (water && b.getVelocity().getY() < 0.05) b.setVelocity(b.getVelocity().setY(0.08));   // 물에 뜸

        if (d.mode != Mode.CHASE && od > DUCK_TELEPORT.d()) {
            teleportNear(p, d);
            return;
        }
        Pathfinder pf = b.getPathfinder();
        switch (d.mode) {
            case CHASE -> {
                LivingEntity t = d.target;
                if (t == null || !t.isValid() || t.isDead() || !t.getWorld().equals(cur.getWorld())) {
                    toFollow(d);
                    break;
                }
                d.travelled += moved;
                if (d.travelled > DUCK_CHASE_MAX.d()) {                 // 30m 다 달림 → 돌아옴
                    toFollow(d);
                    break;
                }
                if (AbilityUtil.distanceToBody(cur.toVector().add(new Vector(0, 0.35, 0)), t) <= 0.9) {
                    peck(p, s, d, t);
                    break;
                }
                double want = water ? DUCK_SWIM.d() : DUCK_RUN.d();
                if (d.tick % 5 == 1) {
                    var path = pf.findPath(t);
                    if (path == null || !path.canReachFinalPoint()) {
                        if (++d.fails >= 3) {                       // 경로를 못 찾음 → 사라짐
                            killDuck(d, true);
                            return;
                        }
                    } else {
                        d.fails = 0;
                        adjust(d, want);
                        pf.moveTo(path, d.mod);
                    }
                }
                d.stuckTicks = d.speedAvg < 0.015 ? d.stuckTicks + 1 : 0;
                if (d.stuckTicks > 40) {                            // 2초 동안 못 움직임 → 길이 막힘
                    killDuck(d, true);
                    return;
                }
            }
            case FOLLOW -> {
                if (od <= 2.2) {
                    toPause(d, now);
                    pf.stopPathfinding();
                    break;
                }
                if (!d.turned) {                                    // 주인 쪽으로 몸을 다 돌린 다음 출발
                    float want = yawTo(cur, own);
                    float diff = ((want - d.yaw) % 360 + 540) % 360 - 180;
                    if (Math.abs(diff) <= DUCK_TURN) {
                        d.yaw = want;
                        d.turned = true;
                        d.tick = 0;
                    } else {
                        d.yaw += Math.signum(diff) * DUCK_TURN;
                    }
                    pf.stopPathfinding();
                    break;
                }
                if (d.tick % 5 == 1) {
                    adjust(d, water ? DUCK_SWIM.d() : DUCK_FOLLOW_SPEED);
                    pf.moveTo(own, d.mod);
                }
            }
            case PAUSE -> {
                if (od > DUCK_FOLLOW.d()) {
                    toFollow(d);
                    break;
                }
                if (now >= d.modeUntil) {
                    double a = Math.random() * Math.PI * 2, r = 1 + Math.random() * (DUCK_WANDER_R - 1);
                    d.goal = own.clone().add(Math.cos(a) * r, 0, Math.sin(a) * r);
                    d.mode = Mode.WANDER;
                    d.modeUntil = now + 4000;
                    d.mod = guessMod(DUCK_WALK);
                    d.tick = 0;
                } else if (Math.random() < 0.03) {
                    d.yaw += (float) (Math.random() * 120 - 60);   // 두리번
                }
            }
            case WANDER -> {
                if (od > DUCK_FOLLOW.d()) {
                    toFollow(d);
                    break;
                }
                if (now >= d.modeUntil || Math.hypot(cur.getX() - d.goal.getX(), cur.getZ() - d.goal.getZ()) < 0.8) {
                    toPause(d, now);
                    pf.stopPathfinding();
                    break;
                }
                if (d.tick % 5 == 1) {
                    adjust(d, water ? DUCK_SWIM.d() * 0.5 : DUCK_WALK);
                    pf.moveTo(d.goal, d.mod);
                }
            }
        }
        if (d.dead) return;

        // 모델 : 몸통 따라가기 + 걸을 때 통통 · 뒤뚱
        boolean moving = moved > 0.012;
        if (moving) {
            d.phase += moved * (d.mode == Mode.CHASE ? 10 : 8);
            float want = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float diff = ((want - d.yaw) % 360 + 540) % 360 - 180;
            d.yaw += diff * 0.35f;
        }
        double bob = moving ? Math.abs(Math.sin(d.phase)) * 0.07 : 0;
        float roll = moving ? (float) (Math.sin(d.phase) * 0.12) : 0;
        d.model.moveTo(cur.clone().add(0, bob, 0));
        d.model.pose(duckRot(d.yaw, roll), DUCK_SCALE, 2);
    }

    /** 실제 속도를 보고 길찾기 속도 배율을 맞춤 */
    private static void adjust(Duck d, double want) {
        if (d.speedAvg > 0.01) {
            double r = Math.max(0.75, Math.min(1.35, want / d.speedAvg));
            d.mod *= r;
        }
        d.mod = Math.max(0.2, Math.min(8, d.mod));
    }

    private void toFollow(Duck d) {
        d.mode = Mode.FOLLOW;
        d.target = null;
        d.turned = false;
        d.body.getPathfinder().stopPathfinding();
        d.mod = guessMod(DUCK_FOLLOW_SPEED);
        d.tick = 0;
    }

    private static void toPause(Duck d, long now) {
        d.mode = Mode.PAUSE;
        d.target = null;
        d.modeUntil = now + 800 + (long) (Math.random() * 1800);
    }

    /** 닿으면 자폭 : 대상 + 주변 1.5m 에 피해, 오리는 사라짐 */
    private void peck(Player p, State s, Duck d, LivingEntity t) {
        double dmg = atk(p) * (DUCK_DMG.d() + DUCK_DMG_PER_TOKEN.d() * s.tokens);
        Location at = d.body.getLocation().add(0, 0.3, 0);
        World w = at.getWorld();
        try (var look = DamageLook.special(p)) {
            AbilityUtil.abilityDamage(t, dmg, p, AbilityUtil.Kind.EXTRA);
        }
        for (LivingEntity e : w.getNearbyLivingEntities(at, BLAST_RADIUS.d() + 2)) {
            if (!AbilityUtil.canHit(p, e) || e == t || e == p || isMine(s, e) || ownerOf(e) != null) continue;
            if (AbilityUtil.distanceToBody(at.toVector(), e) > BLAST_RADIUS.d()) continue;
            try (var look = DamageLook.special(p)) {
                AbilityUtil.abilityDamage(e, dmg, p, AbilityUtil.Kind.EXTRA);
            }
        }
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.6f);
        w.playSound(at, Sound.ENTITY_CHICKEN_HURT, 1.0f, 1.8f);
        w.spawnParticle(Particle.EXPLOSION, at, 1, 0, 0, 0, 0);
        killDuck(d, true);
    }

    /** 오리끼리 겹치지 않게 서로 밀어냄 */
    private static void separate(List<Duck> ducks) {
        for (int i = 0; i < ducks.size(); i++) {
            Duck a = ducks.get(i);
            if (a.dead) continue;
            Location la = a.body.getLocation();
            for (int j = i + 1; j < ducks.size(); j++) {
                Duck b = ducks.get(j);
                if (b.dead) continue;
                Location lb = b.body.getLocation();
                if (!la.getWorld().equals(lb.getWorld()) || Math.abs(la.getY() - lb.getY()) > 1) continue;
                double dx = lb.getX() - la.getX(), dz = lb.getZ() - la.getZ();
                double dd = Math.hypot(dx, dz);
                if (dd >= DUCK_GAP) continue;
                if (dd < 1e-3) {
                    double r = Math.random() * Math.PI * 2;
                    dx = Math.cos(r);
                    dz = Math.sin(r);
                    dd = 1;
                }
                double push = (DUCK_GAP - dd) * 0.25 + 0.02;
                Vector v = new Vector(dx / dd * push, 0, dz / dd * push);
                a.body.setVelocity(a.body.getVelocity().subtract(v));
                b.body.setVelocity(b.body.getVelocity().add(v));
            }
        }
    }

    private void teleportNear(Player p, Duck d) {
        Location own = p.getLocation();
        double a = Math.random() * Math.PI * 2;
        Location at = own.clone().add(Math.cos(a) * 1.5, 0.6, Math.sin(a) * 1.5);
        Location g = AbilityUtil.groundBelow(at, 6);
        if (g == null || !g.getBlock().isPassable()) g = own.clone();
        g.setYaw(0);
        g.setPitch(0);
        d.body.getPathfinder().stopPathfinding();
        d.body.teleport(g);
        d.last = g;
        d.model.moveTo(g);
        toPause(d, System.currentTimeMillis());
        g.getWorld().spawnParticle(Particle.CLOUD, g.clone().add(0, 0.3, 0), 6, 0.2, 0.1, 0.2, 0.01);
    }

    private void killDuck(Duck d, boolean poof) {
        if (d.dead) return;
        d.dead = true;
        Location at = d.body.isValid() ? d.body.getLocation() : d.model.location();
        if (poof && at.getWorld() != null) {
            at.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.3, 0), 10, 0.25, 0.2, 0.25, 0.02);
            at.getWorld().spawnParticle(Particle.ITEM, at.clone().add(0, 0.3, 0), 6, 0.2, 0.2, 0.2, 0.05, new ItemStack(Material.FEATHER));
            at.getWorld().playSound(at, Sound.ENTITY_CHICKEN_DEATH, 0.8f, 1.6f);
        }
        d.body.remove();
        d.model.remove();
    }

    private void endDucks(State s) {
        for (Duck d : s.ducks) killDuck(d, true);
        s.ducks.clear();
    }

    // =========================================================================
    // 헬창 오리 · 아령
    // =========================================================================

    private void spawnBuff(Player p, State s) {
        if (buffModel.isEmpty()) return;
        Vector right = AbilityUtil.horizontalRight(p), fwd = AbilityUtil.horizontalForward(p);
        Location at = p.getLocation().add(right.multiply(2.2)).add(fwd.multiply(-0.8)).add(0, 1.5, 0);
        Location g = AbilityUtil.groundBelow(at, 6);
        if (g == null || !g.getBlock().isPassable()) g = p.getLocation();
        g.setPitch(0);
        Buff b = new Buff();
        b.at = g;
        b.until = System.currentTimeMillis() + BUFF_MS.l();
        s.buffReadyAt = System.currentTimeMillis() + BUFF_EVERY_MS.l();
        b.yaw = yawTo(g, p.getLocation());
        b.model = buffModel.spawn(g, CubeModel.look(b.yaw, 0), BUFF_SCALE, new Vector3f(), 1.0f);
        s.buff = b;
        World w = g.getWorld();
        w.spawnParticle(Particle.CLOUD, g.clone().add(0, 0.8, 0), 30, 0.6, 0.6, 0.6, 0.04);
        w.playSound(g, Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 0.6f);
        w.playSound(g, Sound.ENTITY_CHICKEN_AMBIENT, 1.4f, 0.5f);
    }

    private static float yawTo(Location from, Location to) {
        return (float) Math.toDegrees(Math.atan2(-(to.getX() - from.getX()), to.getZ() - from.getZ()));
    }

    private void removeBuff(State s) {
        if (s.buff == null) return;
        Location at = s.buff.at;
        if (at.getWorld() != null) {
            at.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.8, 0), 20, 0.5, 0.5, 0.5, 0.03);
            at.getWorld().playSound(at, Sound.ENTITY_CHICKEN_HURT, 1.0f, 0.5f);
        }
        s.buff.model.remove();
        s.buff = null;
    }

    private void throwBell(Player p, State s, LivingEntity target) {
        Buff b = s.buff;
        long now = System.currentTimeMillis();
        if (now - b.lastThrow < BELL_GAP_MS.l() || bellModel.isEmpty()) return;
        if (!target.getWorld().equals(b.at.getWorld())) return;
        b.lastThrow = now;
        AbilityUtil.useWear(p, null);
        b.yaw = yawTo(b.at, target.getLocation());
        b.model.pose(CubeModel.look(b.yaw, 0), BUFF_SCALE, 3);
        b.hop = 6;
        Vector face = new Vector(-Math.sin(Math.toRadians(b.yaw)), 0, Math.cos(Math.toRadians(b.yaw)));
        Location start = b.at.clone().add(0, 1.4, 0).add(face.multiply(0.7));
        Vector aim = target.getLocation().add(0, target.getHeight() * 0.5, 0).toVector().subtract(start.toVector());
        if (aim.lengthSquared() < 1e-6) return;
        Bell bell = new Bell();
        bell.pos = start;
        bell.vel = aim.normalize().multiply(BELL_SPEED.d());
        bell.pc = new AbilityUtil.Pierce(p);
        bell.damage = atk(p) * (BELL_DMG.d() + BELL_DMG_PER_TOKEN.d() * s.tokens);
        bell.model = bellModel.spawn(start, CubeModel.lookAlong(bell.vel), 1.5f, new Vector3f(30.08f, -45.28f, -6.66f), 1.0f);
        s.bells.add(bell);
        start.getWorld().playSound(start, Sound.ENTITY_WITCH_THROW, 1.0f, 0.7f);
    }

    private void tickBuff(Player p, State s, long now) {
        Buff b = s.buff;
        if (b == null) return;
        if (s.tokens <= 0 || now >= b.until || !b.model.isValid()) {
            removeBuff(s);
            return;
        }
        if (b.hop > 0) {
            b.hop--;
            double y = Math.sin((6 - b.hop) / 6.0 * Math.PI) * 0.35;
            b.model.moveTo(b.at.clone().add(0, y, 0));
        }
        if (now >= b.nextAura) {
            b.nextAura = now + 500;
            if (p.getWorld().equals(b.at.getWorld()) && p.getLocation().distance(b.at) <= BUFF_AURA.d()) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 60, 1, true, true, true));
            }
            if (Math.random() < 0.3) {
                b.at.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, b.at.clone().add(0, 1.6, 0), 2, 0.5, 0.4, 0.5, 0);
            }
        }
    }

    private void tickBells(Player p, State s) {
        for (Iterator<Bell> it = s.bells.iterator(); it.hasNext(); ) {
            Bell b = it.next();
            if (!b.model.isValid() || b.travelled >= BELL_RANGE.d()) {
                b.model.remove();
                it.remove();
                continue;
            }
            World w = b.pos.getWorld();
            Vector dir = b.vel.clone().normalize();
            Vector move = b.vel.clone().multiply(b.water.speed());
            double step = move.length();
            RayTraceResult blk = w.rayTraceBlocks(b.pos, dir, step, FluidCollisionMode.NEVER, true);
            RayTraceResult ent = w.rayTraceEntities(b.pos, dir, step, 0.35,
                    e -> AbilityUtil.canHit(p, e) && !isMine(s, e) && b.pc.fresh(e));
            double blkD = blk == null ? Double.MAX_VALUE : blk.getHitPosition().distance(b.pos.toVector());
            double entD = ent == null ? Double.MAX_VALUE : ent.getHitPosition().distance(b.pos.toVector());
            Vector next = ent != null && entD <= blkD ? ent.getHitPosition() : blk != null ? blk.getHitPosition() : b.pos.toVector().add(move);
            if (!b.water.advance(w, b.pos.toVector(), next) && (b.water.range() < BELL_RANGE.d() || b.water.speed() < WaterShot.MIN_SPEED)) {
                b.model.remove();
                it.remove();
                continue;
            }
            if (ent != null && entD <= blkD && ent.getHitEntity() instanceof LivingEntity t) {
                AbilityUtil.abilityDamage(t, b.damage * b.water.damage() * b.pc.mult(), p, AbilityUtil.Kind.PROJECTILE, b.pos.toVector());
                Location at = ent.getHitPosition().toLocation(w);
                w.playSound(at, Sound.BLOCK_ANVIL_LAND, 0.6f, 1.6f);
                w.spawnParticle(Particle.CRIT, at, 12, 0.2, 0.2, 0.2, 0.2);
                if (b.pc.after(t)) {                    // 관통 : 계속 날아감
                    b.travelled += entD;
                    b.pos = at;
                    continue;
                }
                b.model.remove();
                it.remove();
                continue;
            }
            if (blk != null) {
                Location at = blk.getHitPosition().toLocation(w);
                w.playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.5f, 1.8f);
                w.spawnParticle(Particle.SMOKE, at, 6, 0.1, 0.1, 0.1, 0.02);
                b.model.remove();
                it.remove();
                continue;
            }
            b.pos.add(move);
            b.travelled += step;
            b.spin += 0.5f;
            b.model.moveTo(b.pos);
            b.model.pose(CubeModel.lookAlong(b.vel).rotateX(b.spin), 1.5f, 1);
        }
    }

    // =========================================================================
    // 회전 · 내려찍기
    // =========================================================================

    private void startSpin(Player p, State s, AbilityManager m) {
        if (!m.isReady(p, Cool.AC)) return;
        ItemStack hand = AbilityUtil.mainHand(p);
        if (!AbilityUtil.isMeleeWeapon(hand)) {
            m.flashError(p, "검 · 도끼 · 괭이를 들어야 합니다");
            return;
        }
        Spin sp = new Spin();
        sp.start = System.currentTimeMillis();
        sp.end = sp.start + SPIN_MS.l();
        ItemStack shown = hand.clone();
        Location at = p.getLocation().add(0, 1.0, 0);
        at.setYaw(0);
        at.setPitch(0);
        sp.weapon = p.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(shown);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
        });
        s.spin = sp;
        PlayerSpeed.set(p, "duck_spin", SPIN_SPEED.d(), 1.0, false);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.7f);
        m.showActionBar(p);
    }

    private void tickSpin(Player p, State s, long now) {
        Spin sp = s.spin;
        if (sp == null) return;
        if (now >= sp.end) {
            endSpin(p, s, true);                               // 안 누르면 끝날 때 저절로 내려찍음
            return;
        }
        sp.angle += 36;
        Location at = p.getLocation().add(0, 1.0, 0);
        at.setYaw(0);
        at.setPitch(0);
        if (sp.weapon.isValid()) {
            sp.weapon.teleport(at);
            Quaternionf yaw = new Quaternionf().rotateY((float) Math.toRadians(-sp.angle));
            Quaternionf rot = new Quaternionf(yaw).mul(new Quaternionf().rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135)));
            Vector3f off = yaw.transform(new Vector3f(0, 0, 1.0f));
            sp.weapon.setInterpolationDelay(0);
            sp.weapon.setInterpolationDuration(1);
            sp.weapon.setTransformation(new Transformation(off, rot, new Vector3f(1.3f), new Quaternionf()));
        }
        if ((now / 50) % 3 == 0) {
            double a = Math.toRadians(sp.angle);
            p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, at.clone().add(-Math.sin(a) * 1.4, 0, Math.cos(a) * 1.4), 1, 0, 0, 0, 0);
        }
        if ((now / 50) % 6 == 0) p.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.5f, 1.3f);
    }

    /** 회전 끝. slam = 내려찍기 */
    private void endSpin(Player p, State s, boolean slam) {
        Spin sp = s.spin;
        if (sp == null) return;
        s.spin = null;
        sp.weapon.remove();
        PlayerSpeed.clear(p, "duck_spin");
        plugin.getAbilityManager().setCooldown(p, Cool.AC, SPIN_COOLDOWN.d());
        if (slam) slam(p, s, sp.stored);
    }

    private void slam(Player p, State s, double stored) {
        Location c = p.getLocation();
        World w = c.getWorld();
        double dmg = atk(p) * SLAM_ATK.d() + stored * SLAM_STORED.d();
        long rootMs = (long) ((ROOT_BASE.d() + Math.floor(StatBridge.getMagic(p) / 10) * ROOT_PER_10AP.d()) * 1000);
        for (LivingEntity e : w.getNearbyLivingEntities(c, SLAM_RADIUS.d() + 2)) {
            if (!AbilityUtil.canHit(p, e) || isMine(s, e) || ownerOf(e) != null) continue;
            if (AbilityUtil.distanceToBody(c.toVector(), e) > SLAM_RADIUS.d()) continue;
            AbilityUtil.abilityDamage(e, dmg, p);
            Root.apply(e, rootMs);
        }
        Location front = c.clone().add(AbilityUtil.horizontalForward(p).multiply(1.2));
        w.playSound(c, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 0.9f);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.4f);
        w.spawnParticle(Particle.EXPLOSION, front.clone().add(0, 0.2, 0), 2, 0.3, 0, 0.3, 0);
        Material floor = c.clone().subtract(0, 0.5, 0).getBlock().getType();
        if (!floor.isSolid()) floor = Material.DIRT;
        for (int i = 0; i < 36; i++) {
            double a = Math.PI * 2 * i / 36;
            w.spawnParticle(Particle.BLOCK, c.clone().add(Math.cos(a) * SLAM_RADIUS.d(), 0.15, Math.sin(a) * SLAM_RADIUS.d()), 3, 0.1, 0.05, 0.1, 0,
                    floor.createBlockData());
        }
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 회전 중 피해 무시 + 누적 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        Entity ent = event.getEntity();
        if (ent instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s == null || s.spin == null) return;
            EntityDamageEvent.DamageCause c = event.getCause();
            if (c == EntityDamageEvent.DamageCause.VOID || c == EntityDamageEvent.DamageCause.KILL) return;
            s.spin.stored = Math.min(SPIN_STORE_MAX.d(), s.spin.stored + event.getDamage());
            event.setCancelled(true);
            return;
        }
        if (!(ent instanceof Chicken)) return;
        UUID owner = ownerOf(ent);
        if (owner == null) return;
        State s = states.get(owner);
        if (s == null) return;
        // 큰 닭 : 주인 공격 · 낙하만 막고 나머지는 그대로 체력이 깎임
        if (s.ride != null && s.ride.chicken == ent) {
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL) event.setCancelled(true);
            if (event instanceof EntityDamageByEntityEvent ev && attacker(ev) instanceof Player pl && pl.getUniqueId().equals(owner)) event.setCancelled(true);
            return;
        }
        // 오리 : 체력 대신 맞은 횟수 (3대)
        for (Duck d : s.ducks) {
            if (d.body != ent) continue;
            event.setCancelled(true);
            if (event instanceof EntityDamageByEntityEvent ev) {
                Entity a = attacker(ev);
                if (a instanceof Player pl && pl.getUniqueId().equals(owner)) return;
                d.hits++;
                Location at = d.body.getLocation();
                at.getWorld().playSound(at, Sound.ENTITY_CHICKEN_HURT, 1.0f, 1.5f);
                at.getWorld().spawnParticle(Particle.ITEM, at.clone().add(0, 0.4, 0), 3, 0.1, 0.1, 0.1, 0.05, new ItemStack(Material.FEATHER));
                if (d.hits >= DUCK_MAX_HITS.i()) killDuck(d, true);
            }
            return;
        }
    }

    private static Entity attacker(EntityDamageByEntityEvent ev) {
        Entity a = ev.getDamager();
        if (a instanceof Projectile pr && pr.getShooter() instanceof Entity sh) return sh;
        return a;
    }

    // =========================================================================
    // 거대한 닭
    // =========================================================================

    private void chickenKey(Player p, State s, AbilityManager m) {
        if (s.ride != null) {
            if (s.ride.chicken.isValid() && !s.ride.chicken.getPassengers().contains(p)) mount(p, s.ride);
            return;
        }
        if (!m.isReady(p, Cool.PS)) {
            endSpin(p, s, false);
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        if (p.isInsideVehicle()) {
            m.flashError(p, "이미 무언가를 타고 있습니다");
            return;
        }
        startRide(p, s);
    }

    private void startRide(Player p, State s) {
        AttributeInstance maxAttr = p.getAttribute(Attribute.MAX_HEALTH);
        double hp = Math.max(1, (maxAttr == null ? 20 : maxAttr.getValue()) * CHICKEN_HP.d());
        Location at = p.getLocation();
        Ride r = new Ride();
        r.until = System.currentTimeMillis() + RIDE_MS.l();
        r.chicken = p.getWorld().spawn(at, Chicken.class, c -> {
            AbilityUtil.own(c, p);
            c.setPersistent(false);
            c.setAware(false);
            c.setEggLayTime(Integer.MAX_VALUE);
            c.setAdult();
            c.setAgeLock(true);
            c.setRemoveWhenFarAway(false);
            attr(c, Attribute.SCALE, CHICKEN_SIZE.d());
            attr(c, Attribute.STEP_HEIGHT, 1.5);
            attr(c, Attribute.MAX_HEALTH, hp);
            c.setHealth(hp);
            c.getPersistentDataContainer().set(ownKey, PersistentDataType.STRING, p.getUniqueId().toString());
        });
        s.ride = r;
        mount(p, r);
        World w = p.getWorld();
        w.playSound(at, Sound.ENTITY_CHICKEN_AMBIENT, 1.5f, 0.5f);
        w.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 30, 1.0, 0.8, 1.0, 0.04);
    }

    private void mount(Player p, Ride r) {
        if (!r.chicken.isValid() || p.isInsideVehicle()) return;
        r.chicken.addPassenger(p);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_CHICKEN_EGG, 1.0f, 0.6f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInteractChicken(PlayerInteractEntityEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.ride == null || event.getRightClicked() != s.ride.chicken) return;
        event.setCancelled(true);
        mount(p, s.ride);
    }

    private void tickRide(Player p, State s, long now) {
        Ride r = s.ride;
        if (r == null) return;
        Chicken c = r.chicken;
        if (!c.isValid() || c.isDead() || now >= r.until) {
            endRide(p, s);
            return;
        }
        Vector v = c.getVelocity();
        if (c.getPassengers().contains(p)) {
            Input in = p.getCurrentInput();
            Vector fwd = AbilityUtil.horizontalForward(p), right = AbilityUtil.horizontalRight(p);
            Vector move = new Vector();
            if (in.isForward()) move.add(fwd);
            if (in.isBackward()) move.subtract(fwd);
            if (in.isRight()) move.add(right);
            if (in.isLeft()) move.subtract(right);
            AttributeInstance ms = p.getAttribute(Attribute.MOVEMENT_SPEED);
            double walk = (ms == null ? 0.1 : ms.getValue()) / 0.1 * 4.317 / 20;     // 내 걷기 속도 (블록/틱)
            double speed = walk * CHICKEN_SPEED.d();
            if (move.lengthSquared() > 0) {
                move.normalize().multiply(speed);
                c.setRotation((float) Math.toDegrees(Math.atan2(-move.getX(), move.getZ())), 0);
            }
            double vy = v.getY();
            if (in.isJump() && c.isOnGround()) {
                vy = AbilityUtil.upwardSpeedForHeight(CHICKEN_JUMP.d());
                c.getWorld().playSound(c.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1.0f, 1.3f);
                c.getWorld().spawnParticle(Particle.CLOUD, c.getLocation(), 8, 0.6, 0.1, 0.6, 0.02);
            }
            if (c.isInWater() && vy < CHICKEN_FLOAT * 0.5) vy = CHICKEN_FLOAT;       // 물 위에서 통통
            // 달리기 키 (새로 누름) = 대시, 쿨타임 8초
            long now2 = System.currentTimeMillis();
            boolean sprint = in.isSprint();
            if (sprint && !r.sprintPrev && r.dashTicks <= 0 && now2 >= r.dashReadyAt) {
                r.dashReadyAt = now2 + DASH_COOLDOWN_MS.l();
                r.dashTicks = DASH_TICKS;
                r.dashDir = move.lengthSquared() > 0 ? move.clone().normalize() : fwd.clone();
                c.setRotation((float) Math.toDegrees(Math.atan2(-r.dashDir.getX(), r.dashDir.getZ())), 0);
                c.getWorld().playSound(c.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1.2f, 0.8f);
                c.getWorld().playSound(c.getLocation(), Sound.ENTITY_CHICKEN_AMBIENT, 1.2f, 0.6f);
            }
            r.sprintPrev = sprint;
            if (r.dashTicks > 0) {
                r.dashTicks--;
                Vector dv = r.dashDir.clone().multiply(DASH_DIST.d() / DASH_TICKS);
                c.getWorld().spawnParticle(Particle.CLOUD, c.getLocation().add(0, 0.5, 0), 4, 0.5, 0.3, 0.5, 0.02);
                c.setVelocity(new Vector(dv.getX(), Math.max(vy, 0), dv.getZ()));
            } else {
                c.setVelocity(new Vector(move.getX(), vy, move.getZ()));
            }
        } else {
            double vy = v.getY();
            if (c.isInWater() && vy < CHICKEN_FLOAT * 0.5) vy = CHICKEN_FLOAT;
            c.setVelocity(new Vector(0, vy, 0));
        }
        c.setFallDistance(0);
    }

    private void endRide(Player p, State s) {
        Ride r = s.ride;
        if (r == null) return;
        s.ride = null;
        if (r.chicken.isValid()) {
            Location at = r.chicken.getLocation();
            at.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 30, 1.0, 0.8, 1.0, 0.04);
            at.getWorld().spawnParticle(Particle.ITEM, at.clone().add(0, 1, 0), 16, 0.6, 0.6, 0.6, 0.08, new ItemStack(Material.FEATHER));
            at.getWorld().playSound(at, Sound.ENTITY_CHICKEN_DEATH, 1.2f, 0.6f);
            r.chicken.eject();
            r.chicken.remove();
        }
        if (p != null) plugin.getAbilityManager().setCooldown(p, Cool.PS, RIDE_COOLDOWN.d());
    }

    @EventHandler
    public void onChickenDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Chicken) || ownerOf(event.getEntity()) == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // =========================================================================
    // 틱 · 액션바 · 정리
    // =========================================================================

    private void tickAll() {
        if (states.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !p.isOnline()) continue;
            if (s.tokens > 0 && now >= s.tokenUntil) loseTokens(s);
            tickSpin(p, s, now);
            tickDucks(p, s, now);
            tickBuff(p, s, now);
            tickBells(p, s);
            tickRide(p, s, now);
        }
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s != null && s.tokens > 0) {
            parts.add(Component.text("토큰 " + s.tokens + "/" + MAX_TOKENS.i() + " (" + Cool.format(Math.max(0, s.tokenUntil - now) / 1000.0) + "s)",
                    s.tokens >= MAX_TOKENS.i() ? NamedTextColor.GOLD : NamedTextColor.YELLOW));
        }
        if (s != null && !s.ducks.isEmpty()) {
            parts.add(Component.text("오리 " + s.ducks.size() + "마리 " + Cool.format((s.ducksUntil - now) / 1000.0) + "s", NamedTextColor.YELLOW));
        } else if (!m.isReady(p, Cool.AB)) {
            parts.add(Component.text("오리 " + Cool.format(m.get(p, Cool.AB)) + "s", NamedTextColor.GRAY));
        }
        if (s != null && s.buff != null) {
            parts.add(Component.text("헬창 오리 " + Cool.format((s.buff.until - now) / 1000.0) + "s", NamedTextColor.GOLD));
        } else if (s != null && s.tokens > 0 && now < s.buffReadyAt) {
            parts.add(Component.text("헬창 오리 " + Cool.format((s.buffReadyAt - now) / 1000.0) + "s", NamedTextColor.GRAY));
        }
        if (s != null && s.spin != null) {
            parts.add(Component.text("회전 " + Cool.format((s.spin.end - now) / 1000.0) + "s · 누적 " + String.format("%.1f", s.spin.stored), NamedTextColor.AQUA));
        } else if (!m.isReady(p, Cool.AC)) {
            parts.add(Component.text("회전 " + Cool.format(m.get(p, Cool.AC)) + "s", NamedTextColor.GRAY));
        }
        if (s != null && s.ride != null) {
            double hp = s.ride.chicken.isValid() ? s.ride.chicken.getHealth() : 0;
            parts.add(Component.text("닭 " + Cool.format((s.ride.until - now) / 1000.0) + "s · 체력 " + String.format("%.0f", hp), NamedTextColor.WHITE));
            parts.add(now >= s.ride.dashReadyAt ? Component.text("대시", NamedTextColor.WHITE)
                    : Component.text("대시 " + Cool.format((s.ride.dashReadyAt - now) / 1000.0) + "s", NamedTextColor.GRAY));
        } else if (m.isHoldingRightClick(p) || (s != null && s.spin != null)) {
            parts.add(m.isReady(p, Cool.PS) ? Component.text("닭 준비", NamedTextColor.WHITE)
                    : Component.text("닭 " + Cool.format(m.get(p, Cool.PS)) + "s", NamedTextColor.GRAY));
        }
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            out = out.append(parts.get(i));
        }
        return out;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s != null && (s.tokens > 0 || !s.ducks.isEmpty() || s.buff != null || s.spin != null || s.ride != null)) m.showActionBar(p);
        else if (m.isHoldingRightClick(p)) m.showActionBar(p);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        endDucks(s);
        removeBuff(s);
        for (Bell b : s.bells) b.model.remove();
        s.bells.clear();
        if (s.spin != null) {
            s.spin.weapon.remove();
            s.spin = null;
            if (p != null) PlayerSpeed.clear(p, "duck_spin");
        }
        if (s.ride != null) {
            if (s.ride.chicken.isValid()) {
                s.ride.chicken.eject();
                s.ride.chicken.remove();
            }
            s.ride = null;
        }
        if (p != null) p.removePotionEffect(PotionEffectType.DOLPHINS_GRACE);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        endDucks(s);
        loseTokens(s);
        if (s.spin != null) endSpin(p, s, false);
        if (s.ride != null) endRide(p, s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(states.keySet())) clear(id);
    }
}
