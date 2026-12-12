package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Color;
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
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 48번 - 박사 (검을 들었을 때만)
 *   검을 들면 다른 사람에게는 손의 검이 안 보이고, 오른손에 검을 뒤로 60도 눕혀 끌고 다님. 1초 가만히 있으면 세로로 세움.
 *
 *   패시브 - 에너지 저장 (최대 100)
 *       돌진 +10, 앉기+F +20. 10초 동안 변하지 않으면 초당 7 감소.
 *       50 이상 : 기술 사용 중 모든 피해 무시, 화염저항 상시, 받은 피해의 20% 회복.
 *       100 도달 = 과부하 : 15초 동안 기술 차단 + 50 이상 효과 제거 → 15초 뒤 에너지 0, 돌진 토큰 0, 앉기+F 쿨타임 15초부터.
 *
 *   [우클릭 + F] 키네틱 돌진 (토큰 5개, 1개당 20초, 기술가속 적용)
 *       바라보던 수평 방향으로 10m + 마법 10당 1m 를 초당 7.5m 로 (신속·구속 무시, 물·용암 위 가능). 저항 I · 화염저항 I 2초.
 *       닿은 적 공격력 150% (밀지 않음, 적마다 1번). 끝나면 에너지 +10, 검을 아래(0도)에서 170도까지 올려 침, 후딜 0.3초.
 *       시작할 때 에너지 50 이상 : 돌진 중 무적 → 끝나면 4m 도약 (검을 위로) → 좌클릭으로 보는 방향(아래 기준 45도, 좌우 90도)으로 내려찍기
 *           3×3 범위 공격력 150%, 검 내려찍는 모션.
 *
 *   [앉기 + F] (쿨타임 15초, 기술가속 적용) 3인칭, 누를 때 방향으로 고정된 직사각형 범위
 *       길이 15m + 마법 4당 1m, 폭 3m (에너지 50 이상 3.5m) + 차지 1초당 1.5m (최대 5초). 5초 뒤 2초 더 버티면 자동 발동.
 *       좌클릭 = 발동 (검 앞으로 내려찍기). 맞은 엔티티 8m 띄움 + 2.5초 이동불가 (가로로 못 움직임). 3초 이상 차지하면 공격력 200% 피해.
 *       끝난 뒤 나는 0.8초 이동불가. 에너지 +20. 에너지 50 이상 : 차지 중 무적, 발동 후 1초 안에 한 번 더 사용 가능.
 */
public class Ability48_Doctor implements Ability, Listener {

    // ===== 검 들고 다니기 =====
    private static final float TRAIL_ANGLE = -60f;          // 아래(0도) 기준 뒤로 60도
    private static final float STILL_ANGLE = 0f;            // 세로
    private static final long STILL_MS = 1000;
    private static final float SWORD_SCALE = 1.3f;
    private static final double HAND_SIDE = 0.38;           // 몸 중심에서 오른손까지
    private static final double HAND_HEIGHT = 0.75;
    private static final double GRIP_OFFSET = 0.42;         // 손잡이가 손에 오도록 검 중심을 날 방향으로 이동
    // ===== 에너지 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val ENERGY_MAX = Patch.of(48, "passive energy", "energy_max", 100, "ENERGY_MAX");
    private static final Patch.Val ENERGY_HIGH = Patch.of(48, "passive energy", "energy_high", 50, "ENERGY_HIGH");
    private static final Patch.Val ENERGY_DASH = Patch.of(48, "passive energy", "energy_dash", 10, "ENERGY_DASH");
    private static final Patch.Val ENERGY_CHARGE = Patch.of(48, "passive energy", "energy_charge", 20, "ENERGY_CHARGE");
    private static final Patch.Val ENERGY_IDLE_MS = Patch.ofInt(48, "passive energy", "energy_idle_ms", 10_000, "ENERGY_IDLE_MS");
    private static final Patch.Val ENERGY_DECAY_PER_SEC = Patch.of(48, "passive energy", "energy_decay_per_sec", 7, "ENERGY_DECAY_PER_SEC");
    private static final Patch.Val OVERLOAD_MS = Patch.ofInt(48, "passive energy", "overload_ms", 15_000, "OVERLOAD_MS");
    private static final Patch.Val HIGH_HEAL_RATIO = Patch.of(48, "passive energy", "high_heal_ratio", 0.2, "HIGH_HEAL_RATIO");
    private static final Patch.Val MAX_TOKENS = Patch.ofInt(48, "right F dash", "max_tokens", 5, "MAX_TOKENS");
    private static final Patch.Val TOKEN_SECONDS = Patch.of(48, "right F dash", "token_seconds", 20, "TOKEN_SECONDS");
    private static final Patch.Val DASH_BASE = Patch.of(48, "right F dash", "dash_base", 13, "2026-12-04 메모 : 10 → 13m");
    private static final Patch.Val DASH_PER_AP = Patch.ofInt(48, "right F dash", "dash_per_ap", 10, "마법 10당 +1m");
    private static final Patch.Val DASH_SPEED = Patch.of(48, "right F dash", "dash_speed", 13 / 20.0, "블록/틱 — 2026-12-04 메모 : 초당 7.5 → 13m");
    private static final Patch.Val DASH_RATIO = Patch.of(48, "right F dash", "dash_ratio", 1.5, "DASH_RATIO");
    private static final Patch.Val DASH_HIT_RADIUS = Patch.of(48, "right F dash", "dash_hit_radius", 1.2, "DASH_HIT_RADIUS");
    private static final Patch.Val DASH_BUFF_TICKS = Patch.ofInt(48, "right F dash", "dash_buff_ticks", 40, "저항 I · 화염저항 I 2초");
    private static final Patch.Val RECOVER_TICKS = Patch.ofInt(48, "right F dash", "recover_ticks", 6, "후딜 0.3초");
    private static final Patch.Val LEAP_HEIGHT = Patch.of(48, "dash leap · left slam", "leap_height", 4.0, "LEAP_HEIGHT");
    private static final Patch.Val SLAM_SPEED = Patch.of(48, "dash leap · left slam", "slam_speed", 1.6, "블록/틱");
    private static final Patch.Val SLAM_HALF = Patch.of(48, "dash leap · left slam", "slam_half", 1.5, "3×3");
    private static final Patch.Val SLAM_WINDOW_TICKS = Patch.ofInt(48, "dash leap · left slam", "slam_window_ticks", 60, "도약 후 좌클릭을 기다리는 최대 시간 (임의)");
    private static final Patch.Val CHARGE_COOLDOWN = Patch.of(48, "sit F charge", "charge_cooldown", 15, "CHARGE_COOLDOWN");
    private static final Patch.Val CHARGE_RATIO = Patch.of(48, "sit F charge", "charge_ratio", 2.0, "CHARGE_RATIO");
    private static final Patch.Val CHARGE_LEN_BASE = Patch.of(48, "sit F charge", "charge_len_base", 15, "CHARGE_LEN_BASE");
    private static final Patch.Val CHARGE_LEN_PER_AP = Patch.ofInt(48, "sit F charge", "charge_len_per_ap", 4, "마법 4당 +1m");
    private static final Patch.Val CHARGE_WIDTH = Patch.of(48, "sit F charge", "charge_width", 3.0, "CHARGE_WIDTH");
    private static final Patch.Val CHARGE_WIDTH_HIGH = Patch.of(48, "sit F charge", "charge_width_high", 3.5, "CHARGE_WIDTH_HIGH");
    private static final Patch.Val CHARGE_WIDTH_PER_SEC = Patch.of(48, "sit F charge", "charge_width_per_sec", 1.5, "CHARGE_WIDTH_PER_SEC");
    private static final Patch.Val CHARGE_GROW_TICKS = Patch.ofInt(48, "sit F charge", "charge_grow_ticks", 100, "5초");
    private static final Patch.Val CHARGE_FORCE_TICKS = Patch.ofInt(48, "sit F charge", "charge_force_ticks", 140, "5초 + 2초 → 자동 발동");
    private static final Patch.Val CHARGE_DAMAGE_TICKS = Patch.ofInt(48, "sit F charge", "charge_damage_ticks", 60, "3초부터 피해");
    private static final Patch.Val LAUNCH_HEIGHT = Patch.of(48, "sit F charge", "launch_height", 8.0, "LAUNCH_HEIGHT");
    private static final Patch.Val ROOT_TICKS = Patch.ofInt(48, "sit F charge", "root_ticks", 50, "2.5초");
    private static final Patch.Val SELF_ROOT_TICKS = Patch.ofInt(48, "sit F charge", "self_root_ticks", 16, "0.8초");
    private static final Patch.Val RECAST_MS = Patch.ofInt(48, "sit F charge", "recast_ms", 1000, "RECAST_MS");
    // ===== 여기까지 =====
    // ===== 키네틱 돌진 =====
    private static final double SLAM_MAX_DOWN_ANGLE = 45;   // 바로 아래 기준
    private static final double SLAM_MAX_SIDE_ANGLE = 90;   // 돌진 방향 기준 좌우
    // ===== 앉기 + F =====
    private static final double CAM_DIST = 7.0;
    private static final double CAM_PIVOT_Y = 1.4;

    private static final Particle.DustOptions AREA_WHITE = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 0.9f);
    private static final Particle.DustOptions AREA_RED = new Particle.DustOptions(Color.fromRGB(0xFF3030), 1.0f);
    private static final Particle.DustOptions KINETIC = new Particle.DustOptions(Color.fromRGB(0x7FE3FF), 1.0f);

    private enum Phase { NONE, DASH, RECOVER, LEAP, SLAM, CHARGE }

    private static final class State {
        // 검
        ItemDisplay sword;
        float swordAngle = TRAIL_ANGLE;
        Float animAngle;            // 기술 모션 중이면 이 각도 (null = 자동)
        Location lastPos;
        long stillSince;
        boolean handHidden;
        // 에너지
        double energy;
        long energyChangedAt;
        long overloadUntil;
        boolean fireByUs;
        // 돌진
        int tokens = MAX_TOKENS.i();
        long nextTokenAt;
        Phase phase = Phase.NONE;
        boolean highSkill;          // 이 기술을 에너지 50 이상으로 시작함 → 무적
        BukkitRunnable task;
        Vector dashDir;
        // 앉기 + F
        Mannequin body;
        ItemDisplay camera;
        double eyeOffset = 1.6;
        PotionEffect prevInvis;
        int chargeTicks;
        Vector chargeDir;
        Location chargeOrigin;
        long recastUntil;
        boolean recastUsed;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey dashKey;
    private final Map<UUID, State> states = new HashMap<>();
    private boolean forwarding = false;

    public Ability48_Doctor(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        Root.init(plugin);
        this.dashKey = new NamespacedKey(plugin, "doctor_dash");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        // 매 틱 : 검 위치 · 이동불가 처리 (부드럽게)
        new BukkitRunnable() {
            @Override
            public void run() {
                tickSwords();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 48;
    }

    @Override
    public String name() {
        return "박사";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static long hasteMs(Player p, double seconds) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        return (long) (seconds * (1 - haste / 100.0) * 1000);
    }

    private static boolean holdingSword(Player p) {
        return AbilityUtil.isSword(AbilityUtil.mainHand(p));
    }

    // =========================================================================
    // 에너지
    // =========================================================================

    private boolean overloaded(State s) {
        return s.overloadUntil > System.currentTimeMillis();
    }

    private boolean high(State s) {
        return !overloaded(s) && s.energy >= ENERGY_HIGH.d();
    }

    private void addEnergy(Player p, State s, double amount) {
        if (overloaded(s)) return;
        s.energy = Math.min(ENERGY_MAX.d(), s.energy + amount);
        s.energyChangedAt = System.currentTimeMillis();
        if (s.energy >= ENERGY_MAX.d()) {
            s.overloadUntil = System.currentTimeMillis() + OVERLOAD_MS.l();
            removeHighEffects(p, s);
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1.0f, 0.6f);
            p.getWorld().spawnParticle(Particle.LARGE_SMOKE, p.getLocation().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
            plugin.getAbilityManager().flash(p, Component.text("과부하! 15초 동안 기술 사용 불가", NamedTextColor.RED), 2.0);
        }
    }

    private void removeHighEffects(Player p, State s) {
        if (s.fireByUs) {
            p.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
            s.fireByUs = false;
        }
    }

    /** 0.1초마다 : 감소 · 과부하 해제 · 50 이상 효과 */
    private void tickEnergy(Player p, State s, AbilityManager manager) {
        long now = System.currentTimeMillis();
        if (s.overloadUntil > 0 && now >= s.overloadUntil) {          // 과부하 끝
            s.overloadUntil = 0;
            s.energy = 0;
            s.energyChangedAt = now;
            s.tokens = 0;
            s.nextTokenAt = now + hasteMs(p, TOKEN_SECONDS.d());
            manager.setCooldown(p, Cool.AB, CHARGE_COOLDOWN.d());
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        }
        if (!overloaded(s) && s.energy > 0 && now - s.energyChangedAt >= ENERGY_IDLE_MS.l()) {
            s.energy = Math.max(0, s.energy - ENERGY_DECAY_PER_SEC.d() / 10.0);
        }
        if (high(s)) {
            PotionEffect fire = p.getPotionEffect(PotionEffectType.FIRE_RESISTANCE);
            if (fire == null || (s.fireByUs && fire.getDuration() < 30)) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 60, 0, true, false, true));
                s.fireByUs = true;
            }
        } else {
            removeHighEffects(p, s);
        }
        // 돌진 토큰 충전
        while (s.tokens < MAX_TOKENS.i() && s.nextTokenAt > 0 && now >= s.nextTokenAt) {
            s.tokens++;
            s.nextTokenAt = s.tokens < MAX_TOKENS.i() ? s.nextTokenAt + hasteMs(p, TOKEN_SECONDS.d()) : 0;
        }
    }

    // =========================================================================
    // 검 들고 다니기 (매 틱)
    // =========================================================================

    private void tickSwords() {
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !owns(p)) {
                removeSword(p, s);
                continue;
            }
            boolean show = holdingSword(p) || s.phase != Phase.NONE;
            if (!show || p.isDead()) {
                removeSword(p, s);
                continue;
            }
            LivingEntity anchor = s.body != null && s.body.isValid() ? s.body : p;
            if (s.sword == null || !s.sword.isValid() || !s.sword.getWorld().equals(anchor.getWorld())) {
                removeSword(p, s);
                s.sword = spawnSword(p, anchor);
            }
            ItemStack item = AbilityUtil.mainHand(p);
            if (AbilityUtil.isSword(item) && !item.isSimilar(s.sword.getItemStack())) s.sword.setItemStack(item.clone());

            // 가만히 1초 → 세로, 움직이면 뒤로 눕힘
            Location now = p.getLocation();
            long t = System.currentTimeMillis();
            if (s.lastPos == null || !s.lastPos.getWorld().equals(now.getWorld()) || s.lastPos.distanceSquared(now) > 0.0004) {
                s.stillSince = t;
            }
            s.lastPos = now;
            float target = s.animAngle != null ? s.animAngle : (t - s.stillSince >= STILL_MS ? STILL_ANGLE : TRAIL_ANGLE);
            placeSword(s.sword, anchor, target, s.animAngle != null ? 2 : 5);
            s.swordAngle = target;

            // 손의 검은 다른 사람에게 안 보이게 (0.25초마다 다시 보냄)
            if (holdingSword(p) && (p.getTicksLived() % 5 == 0 || !s.handHidden)) {
                for (Player viewer : p.getWorld().getPlayers()) {
                    if (viewer != p) viewer.sendEquipmentChange(p, EquipmentSlot.HAND, new ItemStack(Material.AIR));
                }
                s.handHidden = true;
            } else if (!holdingSword(p) && s.handHidden) {
                showHand(p);
                s.handHidden = false;
            }
            // 내 화면에는 검 디스플레이를 숨김 (1인칭에서 가리지 않게) — 3인칭 차지 중에만 보임
            boolean ownerSees = s.camera != null;
            if (ownerSees) p.showEntity(plugin, s.sword);
            else p.hideEntity(plugin, s.sword);
        }
    }

    private ItemDisplay spawnSword(Player p, LivingEntity anchor) {
        ItemStack item = AbilityUtil.isSword(AbilityUtil.mainHand(p)) ? AbilityUtil.mainHand(p).clone() : new ItemStack(Material.IRON_SWORD);
        ItemDisplay d = anchor.getWorld().spawn(anchor.getLocation(), ItemDisplay.class, e -> {
            e.setItemStack(item);
            e.setPersistent(false);
            e.setTeleportDuration(1);
            e.setInterpolationDuration(5);
            e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
        });
        p.hideEntity(plugin, d);
        return d;
    }

    /**
     * 검을 오른손 위치에 두고, 날이 몸 기준 angle 방향을 보게 함.
     * angle : 0 = 아래, 90 = 앞, 180 = 위, -60 = 뒤로 60도 (몸의 앞뒤·위아래 평면 안)
     */
    private static void placeSword(ItemDisplay d, LivingEntity anchor, float angle, int interp) {
        float yaw = anchor instanceof Player pl ? pl.getBodyYaw() : anchor.getBodyYaw();
        double rad = Math.toRadians(yaw);
        Vector right = new Vector(-Math.cos(rad), 0, -Math.sin(rad));
        Location at = anchor.getLocation().add(right.multiply(HAND_SIDE)).add(0, HAND_HEIGHT, 0);
        at.setYaw(yaw);
        at.setPitch(0);
        d.teleport(at);
        double phi = Math.toRadians(angle);
        float theta = (float) Math.toRadians(90 - angle);
        // 날 방향 (몸 기준) = (0, -cos φ, sin φ) → 손잡이가 손에 오도록 그만큼 이동
        Vector3f blade = new Vector3f(0, (float) -Math.cos(phi), (float) Math.sin(phi)).mul((float) (GRIP_OFFSET * SWORD_SCALE));
        // 칼 아이템의 날 끝을 앞(+Z)으로 : rotateY(-90).rotateZ(-135) (검증된 값), 그다음 X 축으로 각도
        Quaternionf rot = new Quaternionf().rotateX(theta).rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135));
        Transformation tr = new Transformation(blade, rot, new Vector3f(SWORD_SCALE, SWORD_SCALE, SWORD_SCALE), new Quaternionf());
        if (!tr.equals(d.getTransformation())) {
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(interp);
            d.setTransformation(tr);
        }
    }

    private void removeSword(Player p, State s) {
        if (s.sword != null) s.sword.remove();
        s.sword = null;
        if (p != null && s.handHidden) {
            showHand(p);
            s.handHidden = false;
        }
    }

    private static void showHand(Player p) {
        ItemStack real = p.getInventory().getItemInMainHand();
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, EquipmentSlot.HAND, real);
        }
    }

    /** 검 모션 : from → to 각도로 ticks 동안 */
    private void animate(State s, float from, float to, int ticks) {
        s.animAngle = from;
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                t++;
                s.animAngle = from + (to - from) * Math.min(1f, (float) t / ticks);
                if (t >= ticks) cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.phase != Phase.NONE) return true;
        if (!holdingSword(player)) return false;
        boolean util = AbilityUtil.isUtilCombo(player);
        boolean attack = AbilityUtil.isAttackCombo(manager, player);
        if (!util && !attack) return false;
        if (overloaded(s)) {
            manager.flashError(player, "과부하 중에는 기술을 쓸 수 없습니다");
            return true;
        }
        if (util) {
            boolean recast = high(s) && System.currentTimeMillis() < s.recastUntil && !s.recastUsed;
            if (!recast && !manager.isReady(player, Cool.AB)) return true;
            if (recast) s.recastUsed = true;
            startCharge(player, s);
            return true;
        }
        tickEnergy(player, s, manager);
        if (s.tokens <= 0) {
            manager.flashError(player, "키네틱 돌진 토큰이 없습니다");
            return true;
        }
        if (s.tokens >= MAX_TOKENS.i()) s.nextTokenAt = System.currentTimeMillis() + hasteMs(player, TOKEN_SECONDS.d());
        s.tokens--;
        startDash(player, s);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.phase == Phase.LEAP) {
            startSlam(player, s);
            return true;
        }
        if (s.phase == Phase.CHARGE) {
            releaseCharge(player, s);
            return true;
        }
        return s.phase != Phase.NONE;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        return s != null && s.phase == Phase.CHARGE;
    }

    // =========================================================================
    // 키네틱 돌진
    // =========================================================================

    private void startDash(Player p, State s) {
        s.phase = Phase.DASH;
        s.highSkill = high(s);
        s.dashDir = AbilityUtil.horizontalForward(p);
        double distance = DASH_BASE.d() + Math.floor(StatBridge.getMagic(p) / DASH_PER_AP.i());
        int totalTicks = (int) Math.ceil(distance / DASH_SPEED.d());
        p.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, DASH_BUFF_TICKS.i(), 0, false, true, true));
        p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, DASH_BUFF_TICKS.i(), 0, false, true, true));
        // 내 이동 입력·신속·구속이 섞이지 않도록 걷기 속도 0 + 1블록은 그냥 오름
        Root.hold(p, "doctor_dash");                 // 돌진 중 걷기 · 점프 X (공용 Root, 시야 변화 X)
        addMod(p, Attribute.STEP_HEIGHT, dashKey, 0.5, AttributeModifier.Operation.ADD_NUMBER);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 0.8f, 1.5f);
        Set<UUID> hit = new HashSet<>();
        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            private int t = 0;
            private int stuck = 0;
            private Location last = p.getLocation();

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.phase != Phase.DASH) {
                    if (q != null) endDashMods(q);
                    cancel();
                    return;
                }
                t++;
                Location at = q.getLocation();
                // 수평은 일정한 속도, 수직은 물·용암이면 위로 띄우고 아니면 바닥을 따라감
                double vy;
                Block feet = at.getBlock();
                Block below = at.clone().subtract(0, 0.1, 0).getBlock();
                if (feet.isLiquid()) vy = 0.22;
                else if (below.isLiquid()) vy = 0.04;
                else vy = Math.min(q.getVelocity().getY(), -0.08);
                q.setVelocity(s.dashDir.clone().multiply(DASH_SPEED.d()).setY(vy));
                q.setFallDistance(0);

                for (LivingEntity e : q.getWorld().getNearbyLivingEntities(at, DASH_HIT_RADIUS.d() + 1.5)) {
                    if (!AbilityUtil.canHit(q, e) || hit.contains(e.getUniqueId())) continue;
                    if (AbilityUtil.distanceToBody(q.getBoundingBox().getCenter(), e) > DASH_HIT_RADIUS.d()) continue;
                    hit.add(e.getUniqueId());
                    hitNoKnockback(q, e, StatBridge.getAttackDamage(q) * DASH_RATIO.d());
                }
                if (t % 2 == 0) {
                    q.getWorld().spawnParticle(Particle.DUST, at.clone().add(0, 0.9, 0), 3, 0.25, 0.4, 0.25, 0, KINETIC);
                    q.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.1, 0), 1, 0.1, 0, 0.1, 0.01);
                }
                double moved = at.toVector().setY(0).distance(last.toVector().setY(0));
                stuck = moved < DASH_SPEED.d() * 0.25 ? stuck + 1 : 0;
                last = at;
                if (t >= totalTicks || (t > 3 && stuck >= 3)) {
                    cancel();
                    endDash(q, s);
                }
            }
        };
        s.task.runTaskTimer(plugin, 0L, 1L);
    }

    private void endDashMods(Player p) {
        Root.release(p, "doctor_dash");
        removeMod(p, Attribute.STEP_HEIGHT, dashKey);
    }

    private void endDash(Player p, State s) {
        endDashMods(p);
        Vector v = p.getVelocity();
        p.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));
        addEnergy(p, s, ENERGY_DASH.d());
        if (s.highSkill && !overloaded(s)) {
            leap(p, s);
            return;
        }
        // 검을 아래(0도)에서 170도까지 빠르게 올려 침 → 후딜 0.3초 → 원위치
        s.phase = Phase.RECOVER;
        animate(s, 0f, 170f, 3);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.8f);
        p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, p.getLocation().add(s.dashDir.clone().multiply(1.2)).add(0, 1.2, 0), 1);
        root(p, RECOVER_TICKS.i());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            s.animAngle = null;
            if (s.phase == Phase.RECOVER) s.phase = Phase.NONE;
            s.highSkill = false;
        }, RECOVER_TICKS.i());
    }

    private void leap(Player p, State s) {
        s.phase = Phase.LEAP;
        animate(s, s.swordAngle, 180f, 4);                 // 검을 위로
        p.setVelocity(new Vector(0, AbilityUtil.upwardSpeedForHeight(LEAP_HEIGHT.d()), 0));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.0f, 1.0f);
        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.phase != Phase.LEAP) {
                    cancel();
                    return;
                }
                t++;
                if (t % 2 == 0) q.getWorld().spawnParticle(Particle.DUST, q.getLocation().add(0, 0.5, 0), 2, 0.2, 0.2, 0.2, 0, KINETIC);
                // 좌클릭 없이 착지하거나 너무 오래 지나면 그냥 끝
                if ((t > 5 && q.isOnGround()) || t > SLAM_WINDOW_TICKS.i()) {
                    cancel();
                    s.phase = Phase.NONE;
                    s.animAngle = null;
                    s.highSkill = false;
                }
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 보는 방향으로 내려찍기 : 아래 기준 최대 45도, 돌진 방향 기준 좌우 90도까지 */
    private void startSlam(Player p, State s) {
        if (s.task != null) s.task.cancel();
        s.phase = Phase.SLAM;
        Vector look = p.getEyeLocation().getDirection();
        Vector fwd = s.dashDir.clone();
        Vector flat = look.clone().setY(0);
        double side = 0;
        if (flat.lengthSquared() > 1e-6) {
            flat.normalize();
            double cross = fwd.getX() * flat.getZ() - fwd.getZ() * flat.getX();
            side = Math.toDegrees(Math.atan2(cross, fwd.dot(flat)));
            side = Math.max(-SLAM_MAX_SIDE_ANGLE, Math.min(SLAM_MAX_SIDE_ANGLE, side));
        }
        Vector horiz = rotateY(fwd, side);
        double down = Math.toDegrees(look.angle(new Vector(0, -1, 0)));
        down = Math.min(SLAM_MAX_DOWN_ANGLE, down);
        double r = Math.toRadians(down);
        Vector dir = horiz.multiply(Math.sin(r)).setY(-Math.cos(r)).normalize();
        animate(s, 180f, 60f, 4);                           // 내려찍는 모션
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 1.0f, 0.6f);
        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.phase != Phase.SLAM) {
                    cancel();
                    return;
                }
                t++;
                q.setVelocity(dir.clone().multiply(SLAM_SPEED.d()));
                q.setFallDistance(0);
                q.getWorld().spawnParticle(Particle.DUST, q.getLocation().add(0, 1, 0), 3, 0.2, 0.3, 0.2, 0, KINETIC);
                Location at = q.getLocation();
                boolean ground = q.isOnGround() || !at.clone().subtract(0, 0.3, 0).getBlock().isPassable();
                if ((t > 1 && ground) || t > 40) {
                    cancel();
                    slamImpact(q, s);
                }
            }
        };
        s.task.runTaskTimer(plugin, 0L, 1L);
    }

    private static Vector rotateY(Vector v, double deg) {
        double r = Math.toRadians(deg), c = Math.cos(r), sn = Math.sin(r);
        // 왼쪽(+)·오른쪽(-) : atan2(cross, dot) 와 같은 방향
        return new Vector(v.getX() * c - v.getZ() * sn, 0, v.getX() * sn + v.getZ() * c).normalize();
    }

    private void slamImpact(Player p, State s) {
        p.setVelocity(new Vector(0, 0, 0));
        p.setFallDistance(0);
        Location c = p.getLocation();
        World w = p.getWorld();
        double damage = StatBridge.getAttackDamage(p) * DASH_RATIO.d();
        for (LivingEntity e : w.getNearbyLivingEntities(c, SLAM_HALF.d() + 1, 3, SLAM_HALF.d() + 1)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            Location l = e.getLocation();
            if (Math.abs(l.getX() - c.getX()) > SLAM_HALF.d() || Math.abs(l.getZ() - c.getZ()) > SLAM_HALF.d()) continue;
            if (l.getY() < c.getY() - 1.5 || l.getY() > c.getY() + 2.5) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, damage, p);
        }
        Block ground = c.clone().subtract(0, 0.5, 0).getBlock();
        if (!ground.getType().isAir()) {
            w.spawnParticle(Particle.BLOCK, c.clone().add(0, 0.1, 0), 50, SLAM_HALF.d() * 0.7, 0.1, SLAM_HALF.d() * 0.7, 0.1, ground.getBlockData());
        }
        for (double x = -SLAM_HALF.d(); x <= SLAM_HALF.d(); x += 0.5) {
            for (double z : new double[]{-SLAM_HALF.d(), SLAM_HALF.d()}) {
                w.spawnParticle(Particle.DUST, c.getX() + x, c.getY() + 0.1, c.getZ() + z, 1, 0, 0, 0, 0, KINETIC);
                w.spawnParticle(Particle.DUST, c.getX() + z, c.getY() + 0.1, c.getZ() + x, 1, 0, 0, 0, 0, KINETIC);
            }
        }
        w.playSound(c, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.0f, 0.9f);
        s.phase = Phase.RECOVER;
        root(p, RECOVER_TICKS.i());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            s.animAngle = null;
            if (s.phase == Phase.RECOVER) s.phase = Phase.NONE;
            s.highSkill = false;
        }, RECOVER_TICKS.i());
    }

    /** 밀지 않는 피해 */
    private void hitNoKnockback(Player owner, LivingEntity e, double damage) {
        Vector before = e.getVelocity();
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, damage, owner);
        e.setVelocity(before);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (e.isValid()) e.setVelocity(before);
        });
        e.getWorld().spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 8, 0.2, 0.3, 0.2, 0.1);
    }

    // =========================================================================
    // 앉기 + F : 차지 공격
    // =========================================================================

    private void startCharge(Player p, State s) {
        s.phase = Phase.CHARGE;
        s.highSkill = high(s);
        s.chargeTicks = 0;
        s.chargeDir = AbilityUtil.horizontalForward(p);
        s.chargeOrigin = p.getLocation();
        World world = p.getWorld();

        // 3인칭 : 내 자리에 분신(마네킹), 나는 투명해져서 뒤쪽 카메라에 탐 (43번 방식)
        s.body = AbilityUtil.spawnClone(p);
        EntityEquipment beq = s.body.getEquipment();
        if (beq != null) beq.setItemInMainHand(null);       // 검은 디스플레이로 보여줌
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance mMax = s.body.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            s.body.setHealth(Math.min(pMax.getValue(), p.getHealth()));
        }
        float yaw = (float) Math.toDegrees(Math.atan2(-s.chargeDir.getX(), s.chargeDir.getZ()));
        s.body.setRotation(yaw, 0);
        s.body.setBodyYaw(yaw);
        s.camera = world.spawn(p.getEyeLocation().subtract(0, s.eyeOffset, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        s.camera.addPassenger(p);
        s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        hideArmor(p);
        animate(s, s.swordAngle, 150f, 6);                  // 검을 머리 위로 들고 기다림
        world.playSound(s.chargeOrigin, Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 0.8f);

        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.phase != Phase.CHARGE || s.body == null || !s.body.isValid()) {
                    cancel();
                    if (q != null) endCharge(q, s, false);
                    return;
                }
                s.chargeTicks++;
                if (q.getVehicle() != s.camera) s.camera.addPassenger(q);
                updateCamera(q, s);
                drawArea(q, s);
                if (s.chargeTicks % 5 == 0) hideArmor(q);
                if (s.chargeTicks == CHARGE_DAMAGE_TICKS.i()) {
                    q.getWorld().playSound(s.chargeOrigin, Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.6f);
                }
                plugin.getAbilityManager().showActionBar(q);
                if (s.chargeTicks >= CHARGE_FORCE_TICKS.i()) {
                    cancel();
                    releaseCharge(q, s);
                }
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    private double chargeLength(Player p) {
        return CHARGE_LEN_BASE.d() + Math.floor(StatBridge.getMagic(p) / CHARGE_LEN_PER_AP.i());
    }

    private double chargeWidth(State s) {
        double base = s.highSkill ? CHARGE_WIDTH_HIGH.d() : CHARGE_WIDTH.d();
        return base + CHARGE_WIDTH_PER_SEC.d() * Math.min(s.chargeTicks, CHARGE_GROW_TICKS.i()) / 20.0;
    }

    /** 바닥에 직사각형 테두리 (3초가 지나면 빨간색) */
    private void drawArea(Player p, State s) {
        if (s.chargeTicks % 2 != 0) return;
        World w = s.chargeOrigin.getWorld();
        Particle.DustOptions dust = s.chargeTicks >= CHARGE_DAMAGE_TICKS.i() ? AREA_RED : AREA_WHITE;
        double len = chargeLength(p), half = chargeWidth(s) / 2;
        Vector f = s.chargeDir, r = new Vector(-f.getZ(), 0, f.getX());
        Vector o = s.chargeOrigin.toVector().add(new Vector(0, 0.15, 0));
        for (double a = 0; a <= len; a += 0.5) {
            for (double side : new double[]{-half, half}) {
                Vector q = o.clone().add(f.clone().multiply(a)).add(r.clone().multiply(side));
                w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, dust);
            }
        }
        for (double b = -half; b <= half; b += 0.5) {
            Vector q = o.clone().add(f.clone().multiply(len)).add(r.clone().multiply(b));
            w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    private void releaseCharge(Player p, State s) {
        if (s.phase != Phase.CHARGE) return;
        if (s.task != null) s.task.cancel();
        s.phase = Phase.RECOVER;                            // 두 번 발동되지 않게 (분신이 사라질 때까지 잠깐)
        World w = s.chargeOrigin.getWorld();
        double len = chargeLength(p), half = chargeWidth(s) / 2;
        boolean damaging = s.chargeTicks >= CHARGE_DAMAGE_TICKS.i();
        double damage = StatBridge.getAttackDamage(p) * CHARGE_RATIO.d();
        Vector f = s.chargeDir, r = new Vector(-f.getZ(), 0, f.getX());
        Vector o = s.chargeOrigin.toVector();
        Location mid = s.chargeOrigin.clone().add(f.clone().multiply(len / 2));
        double reach = Math.sqrt(len * len / 4 + half * half) + 1;
        for (LivingEntity e : w.getNearbyLivingEntities(mid, reach, 4, reach)) {
            if (!AbilityUtil.canHit(p, e) || e == s.body) continue;
            Vector rel = e.getLocation().toVector().subtract(o);
            double along = rel.dot(f), across = Math.abs(rel.dot(r));
            if (along < 0 || along > len || across > half + e.getWidth() / 2) continue;
            if (Math.abs(rel.getY()) > 3) continue;
            if (damaging) {
                e.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(e, damage, p);
            }
            launchAndRoot(e);
        }
        // 검을 앞으로 내려찍는 모션 + 이펙트
        animate(s, 150f, 75f, 3);
        for (double a = 0; a <= len; a += 1.0) {
            Location at = s.chargeOrigin.clone().add(f.clone().multiply(a)).add(0, 0.2, 0);
            w.spawnParticle(Particle.SWEEP_ATTACK, at, 1, half * 0.4, 0, half * 0.4, 0);
        }
        w.playSound(s.chargeOrigin, Sound.ITEM_MACE_SMASH_GROUND, 1.0f, damaging ? 0.7f : 1.1f);
        w.playSound(s.chargeOrigin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        boolean wasHigh = s.highSkill;
        // 분신 모션이 보이도록 0.15초 뒤 원래 자리로 돌아옴
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> endCharge(p, s, true), 3L);
        addEnergy(p, s, ENERGY_CHARGE.d());
        AbilityManager manager = plugin.getAbilityManager();
        manager.setCooldown(p, Cool.AB, CHARGE_COOLDOWN.d());
        if (wasHigh && !s.recastUsed) {
            s.recastUntil = System.currentTimeMillis() + RECAST_MS.l() + 150;
        } else {
            s.recastUntil = 0;
            s.recastUsed = false;
        }
    }

    private void endCharge(Player p, State s, boolean rootSelf) {
        Location back = s.body != null && s.body.isValid() ? s.body.getLocation() : s.chargeOrigin;
        if (s.camera != null && s.camera.isValid()) {
            p.leaveVehicle();
            s.camera.remove();
        }
        s.camera = null;
        if (s.body != null) s.body.remove();
        s.body = null;
        if (back != null) {
            back.setYaw(p.getLocation().getYaw());
            back.setPitch(p.getLocation().getPitch());
            p.teleport(back);
        }
        p.setFallDistance(0);
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (s.prevInvis != null) p.addPotionEffect(s.prevInvis);
        s.prevInvis = null;
        showArmor(p);
        s.animAngle = null;
        s.phase = Phase.NONE;
        s.highSkill = false;
        if (rootSelf) root(p, SELF_ROOT_TICKS.i());
        // 재사용 창이 끝나면 다시 사용 가능 상태 초기화
        if (s.recastUsed && System.currentTimeMillis() >= s.recastUntil) s.recastUsed = false;
    }

    /** 8m 띄우고 2.5초 동안 가로로 못 움직임 (높이는 그대로 떨어짐) */
    private void launchAndRoot(LivingEntity e) {
        Vector up = new Vector(0, AbilityUtil.upwardSpeedForHeight(LAUNCH_HEIGHT.d()), 0);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (e.isValid() && !e.isDead()) Cc.push(e, Cc.Type.LAUNCH, up);
        });
        root(e, ROOT_TICKS.i());
    }

    // =========================================================================
    // 이동불가
    // =========================================================================

    /** 이동불가 = 공용 Root (가로로만 못 움직임 — 띄운 대상은 그대로 뜸) */
    private void root(LivingEntity e, int ticks) {
        Root.apply(e, ticks * 50L, null, true);
    }

    private static void addMod(LivingEntity e, Attribute attribute, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        AttributeInstance instance = e.getAttribute(attribute);
        if (instance == null) return;
        removeMod(e, attribute, key);
        instance.addModifier(new AttributeModifier(key, amount, op));
    }

    private static void removeMod(LivingEntity e, Attribute attribute, NamespacedKey key) {
        AttributeInstance instance = e.getAttribute(attribute);
        if (instance == null) return;
        for (AttributeModifier mod : new ArrayList<>(instance.getModifiers())) {
            if (mod.getKey().equals(key)) instance.removeModifier(mod);
        }
    }

    // =========================================================================
    // 3인칭 카메라 (43번과 같은 방식) · 갑옷 숨기기
    // =========================================================================

    private static void updateCamera(Player q, State s) {
        World world = s.body.getWorld();
        Location pivot = s.body.getLocation().add(0, CAM_PIVOT_Y, 0);
        Vector back = q.getEyeLocation().getDirection().multiply(-1);
        double dist = CAM_DIST;
        RayTraceResult hit = world.rayTraceBlocks(pivot, back, CAM_DIST, FluidCollisionMode.NEVER, true);
        if (hit != null) dist = Math.max(0.6, hit.getHitPosition().distance(pivot.toVector()) - 0.3);
        Vector eye = pivot.toVector().add(back.multiply(dist));
        double off = q.getEyeLocation().getY() - s.camera.getLocation().getY();
        if (off > 0.1 && off < 3) s.eyeOffset = off;
        Location camLoc = eye.toLocation(world).subtract(0, s.eyeOffset, 0);
        camLoc.setYaw(0);
        camLoc.setPitch(0);
        s.camera.teleport(camLoc);
    }

    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.OFF_HAND};

    /** 투명한 본체의 갑옷을 다른 사람에게 숨김 (내 손은 숨기지 않음 → 좌클릭 입력 유지) */
    private static void hideArmor(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : ARMOR) air.put(slot, new ItemStack(Material.AIR));
        air.put(EquipmentSlot.HAND, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showArmor(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot slot : ARMOR) {
            ItemStack it = eq.getItem(slot);
            real.put(slot, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
        p.updateInventory();
    }

    // =========================================================================
    // 피해 처리 : 50 이상 기술 중 무적 · 20% 회복 · 분신 → 본체
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        if (victim instanceof Player p && !forwarding) {
            State s = states.get(p.getUniqueId());
            if (s == null) return;
            if (s.phase == Phase.CHARGE) {                  // 카메라에 탄 투명한 본체는 맞지 않음
                event.setCancelled(true);
                return;
            }
            if (s.phase != Phase.NONE && s.highSkill) {     // 50 이상으로 시작한 기술 중 무적
                event.setCancelled(true);
                return;
            }
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    && (s.phase == Phase.SLAM || s.phase == Phase.LEAP || s.phase == Phase.RECOVER)) {
                event.setCancelled(true);
            }
            return;
        }
        if (!(victim instanceof Mannequin m)) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            if (s.body != m) continue;
            event.setCancelled(true);
            if (s.highSkill || event.getCause() == EntityDamageEvent.DamageCause.FALL) return;
            Player owner = plugin.getServer().getPlayer(en.getKey());
            if (owner == null) return;
            Entity source = null;
            if (event instanceof EntityDamageByEntityEvent by) {
                source = by.getDamager();
                if (source instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) source = shooter;
            }
            forwarding = true;
            try {
                owner.setNoDamageTicks(0);
                if (source != null && source != owner) owner.damage(event.getDamage(), source);
                else owner.damage(event.getDamage());
            } finally {
                forwarding = false;
            }
            m.playHurtAnimation(0);
            return;
        }
    }

    /** 에너지 50 이상 : 받은 피해의 20% 회복 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamaged(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !high(s)) return;
        double heal = event.getFinalDamage() * HIGH_HEAL_RATIO.d();
        if (heal <= 0) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.isDead()) return;
            AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
            double maxHp = max == null ? 20 : max.getValue();
            p.setHealth(Math.min(maxHp, p.getHealth() + heal));
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.phase == Phase.CHARGE && event.getDismounted() == s.camera) event.setCancelled(true);
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        tickEnergy(player, s, manager);
        if (s.recastUsed && System.currentTimeMillis() >= s.recastUntil && s.phase == Phase.NONE) s.recastUsed = false;
        manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        long now = System.currentTimeMillis();
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s.phase == Phase.CHARGE) {
            boolean red = s.chargeTicks >= CHARGE_DAMAGE_TICKS.i();
            NamedTextColor c = red ? NamedTextColor.RED : NamedTextColor.WHITE;
            String left = s.chargeTicks >= CHARGE_GROW_TICKS.i()
                    ? "최대! " + String.format("%.1f", (CHARGE_FORCE_TICKS.i() - s.chargeTicks) / 20.0) + "s 뒤 자동 발동"
                    : "폭 " + String.format("%.1f", chargeWidth(s)) + "m";
            return Component.text("차지 " + String.format("%.1f", s.chargeTicks / 20.0) + "s", c, TextDecoration.BOLD)
                    .append(sep).append(Component.text(left, c))
                    .append(sep).append(Component.text("좌클릭 - 발동", NamedTextColor.WHITE));
        }
        if (s.phase == Phase.LEAP) {
            return Component.text("좌클릭 - 내려찍기", NamedTextColor.WHITE, TextDecoration.BOLD);
        }
        // 에너지 0 · 돌진 토큰 가득 · 차지 쿨타임 없음 · 재사용 창 없음 → 아무것도 띄우지 않음
        if (!overloaded(s) && s.energy < 1 && s.tokens >= MAX_TOKENS.i() && manager.get(player, Cool.AB) <= 0
                && !(s.recastUntil > now && !s.recastUsed)) {
            return null;
        }
        Component bar;
        if (overloaded(s)) {
            bar = Component.text("과부하 " + String.format("%.1f", (s.overloadUntil - now) / 1000.0) + "s", NamedTextColor.RED, TextDecoration.BOLD);
        } else {
            NamedTextColor c = s.energy >= ENERGY_HIGH.d() ? NamedTextColor.AQUA : NamedTextColor.WHITE;
            bar = Component.text("에너지 " + (int) Math.floor(s.energy), c);
        }
        String dash = "돌진 " + s.tokens + "/" + MAX_TOKENS.i();
        if (s.tokens < MAX_TOKENS.i()) dash += " (" + String.format("%.1f", Math.max(0, (s.nextTokenAt - now) / 1000.0)) + "s)";
        bar = bar.append(sep).append(Component.text(dash, NamedTextColor.GRAY));
        if (s.recastUntil > now && !s.recastUsed) {
            bar = bar.append(sep).append(Component.text("앉기+F 한 번 더!", NamedTextColor.AQUA));
        } else {
            double ab = manager.get(player, Cool.AB);
            if (ab > 0) bar = bar.append(sep).append(Component.text("차지 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s == null) return;
        if (s.task != null) s.task.cancel();
        if (p != null) {
            if (s.phase == Phase.CHARGE) endCharge(p, s, false);
            endDashMods(p);
            Root.clear(p);
            removeHighEffects(p, s);
        } else {
            if (s.camera != null) s.camera.remove();
            if (s.body != null) s.body.remove();
        }
        removeSword(p, s);
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 돌진 토큰은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        clear(uuid);
        if (old != null) {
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
