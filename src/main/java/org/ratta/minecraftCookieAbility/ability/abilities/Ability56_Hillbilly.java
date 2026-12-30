package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 56번 - 힐빌리 : 전기톱 (검을 든 상태에서만)
 *   [우클릭 꾹] 시동 : 누른 만큼 차고(초당 1), 떼면 초당 1씩 줄어듦. 최대 2.5 (오버드라이브 중 2.0). 시동 중 이동속도 -20%.
 *   [시동 최대 + 좌클릭] 돌진 : 지금 이동속도(신속 등 포함)의 400% (오버드라이브 470%), 최대 시간 없음. 돌진 = 불, 오버드라이브 = 파란 불.
 *       방향 꺾기 최대 : 처음 2초 초당 145°, 이후 초당 40° (오버드라이브는 속도 비율만큼 증가).
 *       엔티티에 닿으면 멈추고 공격력 400% (오버드라이브 650%).
 *       좌클릭·F·아이템 교체·앉기 = 스스로 멈춤. 벽에 부딪히면 멈춤.
 *       물·용암 위를 달림, 화염 저항, 1.5칸 + 마법 30당 1칸 오르기.
 *   멈춘 뒤 : 스스로 멈춤·엔티티 적중 = 0.75초 공격 불가 + 이속 -40% / 벽 충돌 = 0.9초 제자리 정지 + 공격 불가.
 *       (오버드라이브 중 각각 0.2초 짧음). 돌진이 끝나면 시동 0.
 *   오버드라이브 게이지 : 시동·돌진 중 초당 3%. 4초 동안 오르지 않으면 초당 5% 감소.
 *       100% → 오버드라이브 60초 + 마법 1당 1초 (돌진 중에도 들어감). 그동안 게이지는 과열로 바뀜.
 *   과열 (오버드라이브 중에만) : 시동·돌진 중 초당 3%, 1초 쉬면 초당 5% 감소.
 *       100% → 45초 동안 시동·돌진 불가 (오버드라이브는 계속 흐름). 돌진 중 100% 면 유지했다가 돌진이 끝날 때 적용.
 *       오버드라이브가 끝나면 그때의 과열 수치가 오버드라이브 게이지로 넘어감.
 */
public class Ability56_Hillbilly implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val CHARGE_MAX = Patch.of(56, "right hold", "charge_max", 2.5, "CHARGE_MAX");
    private static final Patch.Val CHARGE_MAX_OD = Patch.of(56, "right hold", "charge_max_od", 2.0, "CHARGE_MAX_OD");
    private static final Patch.Val CHARGE_PER_TICK = Patch.of(56, "right hold", "charge_per_tick", 1.0 / 20.0, "CHARGE_PER_TICK");
    private static final Patch.Val CHARGE_SLOW = Patch.of(56, "right hold", "charge_slow", -0.20, "CHARGE_SLOW");
    private static final Patch.Val DASH_MULT = Patch.of(56, "left dash", "dash_mult", 4.0, "이동속도 400%");
    private static final Patch.Val DASH_MULT_OD = Patch.of(56, "left dash", "dash_mult_od", 4.7, "오버드라이브 = 기존 250% + 220%");
    private static final Patch.Val TURN_FAST = Patch.of(56, "left dash", "turn_fast", 145.0, "초당 (처음 2초)");
    private static final Patch.Val TURN_SLOW = Patch.of(56, "left dash", "turn_slow", 40.0, "초당 (그 뒤)");
    private static final Patch.Val TURN_FAST_TICKS = Patch.ofInt(56, "left dash", "turn_fast_ticks", 40, "TURN_FAST_TICKS");
    private static final Patch.Val DAMAGE = Patch.of(56, "left dash", "damage", 4.0, "DAMAGE");
    private static final Patch.Val DAMAGE_OD = Patch.of(56, "left dash", "damage_od", 6.5, "DAMAGE_OD");
    private static final Patch.Val HIT_RANGE = Patch.of(56, "left dash", "hit_range", 0.9, "몸 앞쪽 판정");
    private static final Patch.Val STEP_BASE = Patch.of(56, "left dash", "step_base", 1.5, "STEP_BASE");
    private static final Patch.Val STEP_PER_MAGIC = Patch.of(56, "left dash", "step_per_magic", 30.0, "STEP_PER_MAGIC");
    private static final Patch.Val STOP_MS = Patch.ofInt(56, "after dash", "stop_ms", 750, "스스로 멈춤·적중");
    private static final Patch.Val CRASH_MS = Patch.ofInt(56, "after dash", "crash_ms", 900, "벽 충돌");
    private static final Patch.Val OD_RECOVERY_CUT = Patch.ofInt(56, "after dash", "od_recovery_cut", 200, "OD_RECOVERY_CUT");
    private static final Patch.Val STOP_SLOW = Patch.of(56, "after dash", "stop_slow", -0.40, "STOP_SLOW");
    private static final Patch.Val RECOVERY_MULT = Patch.of(56, "after dash", "recovery_mult", 1.4, "적중 · 벽 충돌 후딜 ×1.4 (2026-12-04 메모, 스스로 멈춤은 그대로)");
    private static final Patch.Val GAUGE_UP = Patch.of(56, "overdrive", "gauge_up", 3.0 / 20.0, "%/틱");
    private static final Patch.Val GAUGE_DOWN = Patch.of(56, "overdrive", "gauge_down", 5.0 / 20.0, "GAUGE_DOWN");
    private static final Patch.Val GAUGE_IDLE_MS = Patch.ofInt(56, "overdrive", "gauge_idle_ms", 4000, "GAUGE_IDLE_MS");
    private static final Patch.Val HEAT_IDLE_MS = Patch.ofInt(56, "overdrive", "heat_idle_ms", 1000, "HEAT_IDLE_MS");
    private static final Patch.Val OD_BASE_SEC = Patch.of(56, "overdrive", "od_base_sec", 60, "OD_BASE_SEC");
    private static final Patch.Val OVERHEAT_MS = Patch.ofInt(56, "overdrive", "overheat_ms", 45_000, "OVERHEAT_MS");
    // 애드온 (2026-12-29, 사용자)
    private static final Patch.Val LUBE_TURN = Patch.of(56, "addon", "lube_turn", 1.1, "발화된 윤활제 : 처음 (선회율이 높은 동안) 선회율 배율");
    private static final Patch.Val COOLANT_LIMIT = Patch.of(56, "addon", "coolant_limit", 120, "냉각수 : 과열되는 수치 (%)");
    private static final Patch.Val COOLANT_TIME = Patch.of(56, "addon", "coolant_time", 0.7, "냉각수 : 과열 시간 배율");
    private static final Patch.Val OIL_SPEED = Patch.of(56, "addon", "oil_speed", 1.15, "엔진오일 : 돌진 속도 배율");
    private static final Patch.Val BUMPER_MS = Patch.ofInt(56, "addon", "bumper_ms", 700, "범퍼 : 벽 충돌 정지 (오버드라이브면 원래 비율대로 더 짧음)");
    private static final Patch.Val GEAR_TIME = Patch.of(56, "addon", "gear_time", 1.3, "엔진 기어 : 오버드라이브 시간 배율");
    private static final Patch.Val RUST_TICKS = Patch.ofInt(56, "addon", "rust_ticks", 160, "부식된 쇳돌 : 위더 I 8초");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int LUBE = 0, COOLANT = 1, OIL = 2, BUMPER = 3, GEAR = 4, RUST = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("발화된 윤활제", Material.BLAZE_POWDER, "돌진 처음 2초 동안", "선회율이 10% 증가한다."),
            AddOn.of("냉각수", Material.WATER_BUCKET, "과열되기까지의 허용치가 20% 증가한다.", "과열 시간이 30% 감소한다."),
            AddOn.of("엔진오일", Material.INK_SAC, "돌진 속도가 15% 증가한다."),
            AddOn.of("범퍼", Material.SHIELD, "벽 충돌 정지가 1.26초에서", "0.7초로 줄어든다."),
            AddOn.of("엔진 기어", Material.COMPARATOR, "오버드라이브의 지속시간이", "30% 증가한다."),
            AddOn.of("부식된 쇳돌", Material.RAW_IRON, "톱에 맞은 대상에게", "8초 동안 위더 효과를 건다."));
    // ===== 여기까지 =====
    private static final double BLOCKS_PER_TICK_PER_SPEED = 2.1585;   // 이동속도 속성 0.1 = 걷기 초당 약 4.3m

    private static final class Dash {
        Vector dir;
        int ticks;
        boolean od;
    }

    private static final class State {
        double charge;
        double gauge;               // 오버드라이브 게이지 %
        double heat;                // 과열 %
        long gaugeRoseAt;
        long heatUsedAt;
        long odUntil;
        long overheatUntil;
        boolean pendingOverheat;
        Dash dash;
        long noAttackUntil;
        long slowUntil;
        long freezeUntil;
        long guardUntil;            // 적중 후딜 동안 받는 피해 X
        boolean charging;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final NamespacedKey chargeKey, slowKey, freezeKey, stepKey;

    public Ability56_Hillbilly(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.chargeKey = new NamespacedKey(plugin, "hillbilly_charge");
        this.slowKey = new NamespacedKey(plugin, "hillbilly_slow");
        this.freezeKey = new NamespacedKey(plugin, "hillbilly_freeze");
        this.stepKey = new NamespacedKey(plugin, "hillbilly_step");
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
        return 56;
    }

    @Override
    public String name() {
        return "힐빌리";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return owns(p) && AddOns.on(p, 56, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        State s = states.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        return s != null && (s.dash != null || s.charge > 0 || od(s, now) || overheated(s, now) || now < s.freezeUntil);
    }

    /** 과열되는 수치 */
    private double heatLimit(Player p) {
        return on(p, COOLANT) ? COOLANT_LIMIT.d() : 100;
    }

    /** 돌진으로 맞힌 뒤 후딜 동안 받는 피해 X */
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.HIGH, ignoreCancelled = true)
    public void onGuardHurt(org.bukkit.event.entity.EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || System.currentTimeMillis() >= s.guardUntil || !owns(p)) return;
        event.setCancelled(true);
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static boolean od(State s, long now) {
        return s.odUntil > now;
    }

    private static boolean overheated(State s, long now) {
        return s.overheatUntil > now;
    }

    private static double chargeMax(State s, long now) {
        return od(s, now) ? CHARGE_MAX_OD.d() : CHARGE_MAX.d();
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = state(player);                            // 처음 우클릭부터 매 틱 감시 대상
        return AbilityUtil.isSword(AbilityUtil.mainHand(player)) || s.dash != null;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = state(player);
        long now = System.currentTimeMillis();
        if (s.dash != null) {                               // 돌진 중 좌클릭 = 스스로 멈춤
            stopDash(player, s, StopReason.SELF);
            return true;
        }
        if (now < s.noAttackUntil || now < s.freezeUntil) return true;   // 후딜 중 공격 불가
        if (!AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (overheated(s, now)) return false;
        if (s.charge < chargeMax(s, now) - 1e-6) return false;
        startDash(player, s);
        return true;
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.dash == null) return false;
        stopDash(player, s, StopReason.SELF);
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.dash != null) stopDash(event.getPlayer(), s, StopReason.SELF);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneak(PlayerToggleSneakEvent event) {
        if (!event.isSneaking()) return;
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.dash != null) stopDash(event.getPlayer(), s, StopReason.SELF);
    }

    /** 후딜 중 공격 불가 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return;
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(damager instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        long now = System.currentTimeMillis();
        if (now < s.noAttackUntil || now < s.freezeUntil || s.dash != null) event.setCancelled(true);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !owns(p)) continue;
            if (p.isDead()) {
                if (s.dash != null) stopDash(p, s, StopReason.SELF);
                s.charge = 0;
                continue;
            }
            tick(p, s, now);
        }
    }

    private void tick(Player p, State s, long now) {
        // 오버드라이브 끝 → 과열 수치가 게이지로
        if (s.odUntil != 0 && now >= s.odUntil) {
            s.odUntil = 0;
            s.gauge = Math.min(100, s.heat);
            s.heat = 0;
            s.gaugeRoseAt = now;
            p.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 0.8f);
        }

        boolean used = false;
        if (s.dash != null) {
            tickDash(p, s, now);
            used = true;
        } else {
            boolean canCharge = AbilityUtil.isSword(AbilityUtil.mainHand(p)) && !overheated(s, now)
                    && now >= s.freezeUntil && plugin.getAbilityManager().isHoldingRightClick(p);
            double max = chargeMax(s, now);
            if (canCharge) {
                s.charge = Math.min(max, s.charge + CHARGE_PER_TICK.d() / org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackIntervalMult(p));   // 시동 = 공격속도 비례 (2026-12-01)
                used = true;
                if (!s.charging) {
                    s.charging = true;
                    setMod(p, Attribute.MOVEMENT_SPEED, chargeKey, CHARGE_SLOW.d());
                }
                if (s.charge < max && p.getTicksLived() % 4 == 0) {
                    p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 0.6f, (float) (0.6 + s.charge / max));
                } else if (s.charge >= max && p.getTicksLived() % 6 == 0) {
                    p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.5f, 1.4f);
                    p.getWorld().spawnParticle(Particle.SMOKE, p.getLocation().add(0, 1, 0), 2, 0.2, 0.2, 0.2, 0.01);
                }
            } else {
                s.charge = Math.max(0, Math.min(max, s.charge - CHARGE_PER_TICK.d()));
                if (s.charging) {
                    s.charging = false;
                    removeMod(p, Attribute.MOVEMENT_SPEED, chargeKey);
                }
            }
        }

        // 게이지 / 과열
        if (od(s, now)) {
            if (used && !overheated(s, now)) {
                double limit = heatLimit(p);
                s.heat = Math.min(limit, s.heat + GAUGE_UP.d());
                s.heatUsedAt = now;
                if (s.heat >= limit) {
                    if (s.dash != null) s.pendingOverheat = true;   // 돌진 중이면 100% 유지 → 끝날 때 적용
                    else applyOverheat(p, s, now);
                }
            } else if (now - s.heatUsedAt >= HEAT_IDLE_MS.l() && !s.pendingOverheat) {
                s.heat = Math.max(0, s.heat - GAUGE_DOWN.d());
            }
        } else {
            if (used) {
                s.gauge = Math.min(100, s.gauge + GAUGE_UP.d());
                s.gaugeRoseAt = now;
                if (s.gauge >= 100) enterOverdrive(p, s, now);
            } else if (now - s.gaugeRoseAt >= GAUGE_IDLE_MS.l()) {
                s.gauge = Math.max(0, s.gauge - GAUGE_DOWN.d());
            }
        }

        // 후딜 효과 정리
        if (s.slowUntil != 0 && now >= s.slowUntil) {
            s.slowUntil = 0;
            removeMod(p, Attribute.MOVEMENT_SPEED, slowKey);
        }
        if (s.freezeUntil != 0) {
            if (now >= s.freezeUntil) {
                s.freezeUntil = 0;
                removeMod(p, Attribute.MOVEMENT_SPEED, freezeKey);
                removeMod(p, Attribute.JUMP_STRENGTH, freezeKey);
            } else {
                Vector v = p.getVelocity();
                p.setVelocity(new Vector(0, Math.min(0, v.getY()), 0));
            }
        }
        if (s.charge > 0 || s.gauge > 0 || s.heat > 0 || od(s, now) || overheated(s, now) || s.dash != null) {
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    private void enterOverdrive(Player p, State s, long now) {
        double sec = (OD_BASE_SEC.d() + Math.floor(StatBridge.getMagic(p))) * (on(p, GEAR) ? GEAR_TIME.d() : 1);
        s.odUntil = now + (long) (sec * 1000);
        s.gauge = 100;
        s.heat = 0;
        s.heatUsedAt = now;
        if (s.dash != null) s.dash.od = true;               // 돌진 중에도 승격
        s.charge = Math.min(s.charge, CHARGE_MAX_OD.d());
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.0f, 1.3f);
        w.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 1.0f, 0.6f);
        w.spawnParticle(Particle.SOUL_FIRE_FLAME, p.getLocation().add(0, 1, 0), 25, 0.4, 0.5, 0.4, 0.02);
    }

    private void applyOverheat(Player p, State s, long now) {
        s.pendingOverheat = false;
        long ms = Math.round(OVERHEAT_MS.l() * (on(p, COOLANT) ? COOLANT_TIME.d() : 1));
        s.overheatUntil = now + ms;
        s.heat = 0;
        s.charge = 0;
        if (s.charging) {
            s.charging = false;
            removeMod(p, Attribute.MOVEMENT_SPEED, chargeKey);
        }
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 1.0f, 0.6f);
        w.playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_DAMAGE, 0.8f, 0.6f);
        w.spawnParticle(Particle.LARGE_SMOKE, p.getLocation().add(0, 1.2, 0), 25, 0.3, 0.4, 0.3, 0.02);
        plugin.getAbilityManager().flash(p, Component.text("과열! " + Cool.format(ms / 1000.0) + "초 동안 사용할 수 없습니다", NamedTextColor.RED), 2.0);
    }

    // =========================================================================
    // 돌진
    // =========================================================================

    private enum StopReason { SELF, HIT, CRASH }

    private void startDash(Player p, State s) {
        Dash d = new Dash();
        d.dir = AbilityUtil.horizontalForward(p);
        d.od = od(s, System.currentTimeMillis());
        s.dash = d;
        s.charge = 0;
        if (s.charging) {
            s.charging = false;
            removeMod(p, Attribute.MOVEMENT_SPEED, chargeKey);
        }
        double step = STEP_BASE.d() + Math.floor(StatBridge.getMagic(p) / STEP_PER_MAGIC.d());
        AttributeInstance stepAttr = p.getAttribute(Attribute.STEP_HEIGHT);
        if (stepAttr != null) setModAdd(p, Attribute.STEP_HEIGHT, stepKey, step - stepAttr.getBaseValue());
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ATTACK, 1.0f, 1.2f);
        w.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 1.0f, 1.0f);
        p.swingMainHand();
    }

    private void tickDash(Player p, State s, long now) {
        Dash d = s.dash;
        d.ticks++;
        if (od(s, now)) d.od = true;
        World w = p.getWorld();

        // 방향 꺾기 (최대 선회율)
        double mult = d.od ? DASH_MULT_OD.d() : DASH_MULT.d();
        double rate = (d.ticks <= TURN_FAST_TICKS.i() ? TURN_FAST.d() : TURN_SLOW.d()) * (mult / DASH_MULT.d()) / 20.0;
        if (d.ticks <= TURN_FAST_TICKS.i() && on(p, LUBE)) rate *= LUBE_TURN.d();
        Vector want = AbilityUtil.horizontalForward(p);
        double cur = Math.atan2(d.dir.getZ(), d.dir.getX());
        double tgt = Math.atan2(want.getZ(), want.getX());
        double diff = Math.toDegrees(tgt - cur);
        while (diff > 180) diff -= 360;
        while (diff < -180) diff += 360;
        double turn = Math.max(-rate, Math.min(rate, diff));
        double na = cur + Math.toRadians(turn);
        d.dir = new Vector(Math.cos(na), 0, Math.sin(na));

        // 속도 = 지금 이동속도 (신속 등 포함, 이 능력의 감속은 뺌) × 배율
        double speed = baseSpeed(p) * BLOCKS_PER_TICK_PER_SPEED * mult * (on(p, OIL) ? OIL_SPEED.d() : 1);

        // 엔티티 적중 → 멈추고 피해
        Vector front = p.getLocation().toVector().add(new Vector(0, 0.9, 0)).add(d.dir.clone().multiply(0.6));
        for (LivingEntity e : w.getNearbyLivingEntities(front.toLocation(w), 2.0)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            if (AbilityUtil.distanceToBody(front, e) > HIT_RANGE.d() + speed * 0.5) continue;
            e.setNoDamageTicks(0);
            try (var look = DamageLook.special(p, od(s, now) && s.heat >= 100 - 1e-6)) {
                AbilityUtil.abilityDamage(e, StatBridge.getAttackDamage(p) * (d.od ? DAMAGE_OD.d() : DAMAGE.d()), p);
            }
            if (on(p, RUST)) e.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, RUST_TICKS.i(), 0));
            w.spawnParticle(Particle.DAMAGE_INDICATOR, e.getLocation().add(0, 1, 0), 8, 0.3, 0.3, 0.3, 0.1);
            w.spawnParticle(Particle.BLOCK, e.getLocation().add(0, 1, 0), 20, 0.3, 0.4, 0.3, 0,
                    Material.REDSTONE_BLOCK.createBlockData());
            w.playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
            w.playSound(e.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 1.2f, 0.7f);
            stopDash(p, s, StopReason.HIT);
            return;
        }

        // 벽 충돌 : 앞이 막혔고 오를 수 있는 높이로도 못 넘어가면
        BoundingBox box = p.getBoundingBox();
        AttributeInstance stepAttr = p.getAttribute(Attribute.STEP_HEIGHT);
        double step = stepAttr == null ? 1.0 : stepAttr.getValue();
        Vector ahead = d.dir.clone().multiply(Math.max(0.3, speed));
        if (d.ticks > 2 && !AbilityUtil.canFit(w, box, ahead)
                && !AbilityUtil.canFit(w, box, ahead.clone().add(new Vector(0, step + 0.01, 0)))) {
            w.playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 1.0f, 0.6f);
            w.spawnParticle(Particle.CRIT, p.getLocation().add(d.dir).add(0, 1, 0), 15, 0.3, 0.4, 0.3, 0.2);
            stopDash(p, s, StopReason.CRASH);
            return;
        }

        // 이동 (물·용암 위를 달림)
        Vector v = d.dir.clone().multiply(speed);
        Location feet = p.getLocation();
        Block at = feet.getBlock();
        Block below = feet.clone().subtract(0, 0.2, 0).getBlock();
        double vy = p.getVelocity().getY();
        if (at.isLiquid()) vy = 0.2;                        // 물·용암 안이면 위로 떠오름
        else if (below.isLiquid() && feet.getY() - Math.floor(feet.getY()) < 0.3) vy = Math.max(0, vy);   // 수면 위에 머묾
        v.setY(vy);
        p.setVelocity(v);
        p.setFallDistance(0);
        if (d.ticks % 10 == 1) p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 40, 0, false, false, false));

        // 소리·이펙트
        if (d.ticks % 3 == 0) w.playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.7f, d.od ? 1.5f : 1.1f);
        // 돌진 = 불, 오버드라이브 = 파란 불
        Particle fire = d.od ? Particle.SOUL_FIRE_FLAME : Particle.FLAME;
        Location back = p.getLocation().subtract(d.dir.clone().multiply(0.4));
        w.spawnParticle(fire, back.clone().add(0, 0.3, 0), 4, 0.25, 0.15, 0.25, 0.02);
        w.spawnParticle(fire, p.getLocation().add(d.dir.clone().multiply(0.7)).add(0, 1.0, 0), 2, 0.1, 0.1, 0.1, 0.01);
        if (d.ticks % 2 == 0) w.spawnParticle(Particle.SMOKE, back.clone().add(0, 0.8, 0), 2, 0.15, 0.15, 0.15, 0.02);
    }

    private void stopDash(Player p, State s, StopReason reason) {
        Dash d = s.dash;
        if (d == null) return;
        s.dash = null;
        s.charge = 0;
        long now = System.currentTimeMillis();
        boolean isOd = d.od || od(s, now);
        removeMod(p, Attribute.STEP_HEIGHT, stepKey);
        long cut = isOd ? OD_RECOVERY_CUT.l() : 0;
        if (reason == StopReason.CRASH) {
            s.freezeUntil = now + (on(p, BUMPER) ? Math.round(BUMPER_MS.d() * (CRASH_MS.l() - cut) / CRASH_MS.d())
                    : Math.round((CRASH_MS.l() - cut) * RECOVERY_MULT.d()));
            setMod(p, Attribute.MOVEMENT_SPEED, freezeKey, -1.0);
            setMod(p, Attribute.JUMP_STRENGTH, freezeKey, -1.0);
            p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        } else {
            long rec = STOP_MS.l() - cut;
            if (reason == StopReason.HIT) rec = Math.round(rec * RECOVERY_MULT.d());
            s.noAttackUntil = now + rec;
            s.slowUntil = s.noAttackUntil;
            if (reason == StopReason.HIT) s.guardUntil = s.noAttackUntil;
            setMod(p, Attribute.MOVEMENT_SPEED, slowKey, STOP_SLOW.d());
            Vector v = p.getVelocity();
            p.setVelocity(new Vector(v.getX() * 0.2, Math.min(v.getY(), 0.1), v.getZ() * 0.2));
        }
        if (s.pendingOverheat) applyOverheat(p, s, now);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 이 능력이 건 감속을 뺀 지금 이동속도 속성값 */
    private double baseSpeed(Player p) {
        AttributeInstance inst = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (inst == null) return 0.1;
        double base = inst.getBaseValue();
        double add = 0, mulBase = 0, mulTotal = 1;
        for (AttributeModifier m : inst.getModifiers()) {
            NamespacedKey k = m.getKey();
            if (k.equals(chargeKey) || k.equals(slowKey) || k.equals(freezeKey)) continue;
            switch (m.getOperation()) {
                case ADD_NUMBER -> add += m.getAmount();
                case ADD_SCALAR -> mulBase += m.getAmount();
                case MULTIPLY_SCALAR_1 -> mulTotal *= 1 + m.getAmount();
            }
        }
        return Math.max(0.01, (base + add) * (1 + mulBase) * mulTotal);
    }

    // =========================================================================
    // 속성 도우미
    // =========================================================================

    private static void setMod(Player p, Attribute attribute, NamespacedKey key, double multiplier) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        removeMod(p, attribute, key);
        inst.addModifier(new AttributeModifier(key, multiplier, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    private static void setModAdd(Player p, Attribute attribute, NamespacedKey key, double amount) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        removeMod(p, attribute, key);
        inst.addModifier(new AttributeModifier(key, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private static void removeMod(Player p, Attribute attribute, NamespacedKey key) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        for (AttributeModifier m : new ArrayList<>(inst.getModifiers())) {
            if (m.getKey().equals(key)) inst.removeModifier(m);
        }
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        long now = System.currentTimeMillis();
        boolean isOd = od(s, now);
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        Component odTime = Component.text("오버드라이브 " + Math.max(0, (s.odUntil - now) / 1000) + "s", NamedTextColor.BLUE);
        Component gauge = isOd
                ? Component.text("과열 : " + (int) s.heat + "%", s.heat >= heatLimit(player) * 0.7 ? NamedTextColor.RED : NamedTextColor.WHITE)
                : Component.text("오버드라이브 : " + (int) s.gauge + "%", NamedTextColor.BLUE);
        if (s.dash != null) return isOd ? odTime.append(sep).append(gauge) : gauge;   // 돌진 중 : 오버드라이브 시간 + 과열 (또는 게이지)
        if (overheated(s, now)) {
            return Component.text("과열 " + String.format("%.1f", (s.overheatUntil - now) / 1000.0) + "s", NamedTextColor.RED)
                    .append(isOd ? sep.append(odTime) : Component.empty());
        }
        double max = chargeMax(s, now);
        if (s.charge <= 0 && s.gauge <= 0 && s.heat <= 0 && !isOd) return null;
        Component charge = Component.text("시동 " + String.format("%.1f", s.charge) + " / " + String.format("%.1f", max),
                s.charge >= max - 1e-6 ? NamedTextColor.GREEN : NamedTextColor.GRAY);
        Component bar = charge.append(sep).append(gauge);
        if (isOd) bar = bar.append(sep).append(odTime);
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s == null || p == null) return;
        removeMod(p, Attribute.MOVEMENT_SPEED, chargeKey);
        removeMod(p, Attribute.MOVEMENT_SPEED, slowKey);
        removeMod(p, Attribute.MOVEMENT_SPEED, freezeKey);
        removeMod(p, Attribute.JUMP_STRENGTH, freezeKey);
        removeMod(p, Attribute.STEP_HEIGHT, stepKey);
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 오버드라이브 게이지·과열은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        clear(uuid);
        if (old == null) return;
        State keep = new State();
        keep.gauge = old.gauge;
        keep.heat = old.heat;
        keep.gaugeRoseAt = old.gaugeRoseAt;
        keep.heatUsedAt = old.heatUsedAt;
        keep.overheatUntil = old.overheatUntil;
        states.put(uuid, keep);
    }

    /** 다시 들어오면 나가 있던 시간만큼 시각들을 미룸 (나가 있는 동안 게이지·과열이 안 변하게) */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        if (s.gaugeRoseAt > 0) s.gaugeRoseAt += offlineMs;
        if (s.heatUsedAt > 0) s.heatUsedAt += offlineMs;
        if (s.overheatUntil > System.currentTimeMillis() - offlineMs) s.overheatUntil += offlineMs;
    }
}
