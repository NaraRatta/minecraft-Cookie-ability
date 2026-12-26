package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.AfterImage;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.SprintDash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 108번 - 유리구두를 신지 못했지만 입술을 가져간 경쟁자 (2026-12-26, 사용자 기획)
 *   [앉기 + F] 무장 (CombatStance, 107 과 같은 방식 : 근접 무기만, 9번 칸 = 끝, 풀고 0.5초 F X). 1번 칸 = 총이 달린 체인소드
 *   자원 : 복수의 불꽃 = 80 + 마법 10당 20 (최대 240), 1초에 1. 열에너지 = 최대 120
 *   [패시브] 능력으로 맞힌 대상 = 4초 연소 (불은 안 붙고 작은 불꽃만), 1초마다 공격력 25%. 다시 맞히면 갱신
 *   [F] 재용련 : 불꽃 20 이상, 전부 씀. 살짝 떠올라 관통탄 난사 (4 = 1발, 0.06초, 10%, 발당 열 4.5) → 강화 사격 100%. 쓰는 동안 피해 X
 *   [평타 4타 뒤 0.4초 안 F] 차지사격 : 선딜 0.3초 (피해 X) → 100%, 불꽃 +25
 *   [좌클릭] 평타 5타 : 0.1초 간격, 30% 광역. 맞히면 불꽃 +2 · 3 · 5 · 5 · 5
 *   [우클릭] 차지평타 : 0.5초 → 80%, 불꽃 +10 (누를 때). 맞히면 다음 평타 3타부터. 열 120 이면 전부 쓰고 200%
 *   [공용 대시 뒤 0.3초 안 F] 체인소드 : 관통탄 4발 (25%, 불꽃 X), 한 발이라도 맞으면 열 +25. 5초 (cool_ps)
 *   [공용 대시 뒤 0.3초 안 좌클릭] 추격 : 107 과 같은 돌진, 100%. 맞히면 불꽃 +2 · 쿨타임 −4초. 평타 타수 초기화. 6초 (cool_ab)
 *   [Q] 담금질 : 12초, 주는 피해 +24%. 120초 (cool_ac, 켤 때부터), 피해를 줄 때마다 −6초 (1초에 한 번, 연소 X)
 *       평타 = 4타까지, 맞히면 열 +15 · 15 · 30 · 60 / 우클릭을 누르면 (안 맞아도) 다음 평타 3타부터
 *       F = 뒤로 뛰어 난사 (불꽃 전부, 한 번이라도 맞으면 열 +15 — 시전마다 한 번) → 떨어지는 동안 피해 X (땅 · 물 · 용암에 닿거나 4초까지)
 *           그동안 좌클릭 = 차지사격 (열 +30), 그 뒤 2초 안 평타는 4타부터
 *       [Q 다시, 1초 뒤부터] 담금질을 끝내고 마차 : 앞으로 20m, 폭 3m, 250% (대상마다 한 번)
 */
public class Ability108_Rival extends CombatStance {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val REARM_MS = Patch.ofInt(108, "sit F", "rearm_ms", 500, "무장을 풀고 이 동안 F X");
    private static final Patch.Val FIRE_BASE = Patch.of(108, "pt", "fire_base", 80, "복수의 불꽃 상한");
    private static final Patch.Val FIRE_AP = Patch.of(108, "pt", "fire_ap", 20, "+ 마법 10당 20");
    private static final Patch.Val FIRE_MAX = Patch.of(108, "pt", "fire_max", 240, "최대 상한");
    private static final Patch.Val FIRE_REGEN = Patch.of(108, "pt", "fire_regen", 1, "초당 회복");
    private static final Patch.Val HEAT_MAX = Patch.of(108, "pt", "heat_max", 120, "열에너지 상한");
    private static final Patch.Val BURN_RATIO = Patch.of(108, "passive", "burn_ratio", 0.25, "연소 1초마다 공격력 25%");
    private static final Patch.Val BURN_MS = Patch.ofInt(108, "passive", "burn_ms", 4000, "4초");
    private static final Patch.Val FLURRY_MIN = Patch.of(108, "F", "flurry_min", 20, "20 이상일 때만");
    private static final Patch.Val FLURRY_COST = Patch.of(108, "F", "flurry_cost", 4, "발당 불꽃 4");
    private static final Patch.Val FLURRY_GAP_MS = Patch.of(108, "F", "flurry_gap_ms", 60, "발사 간격 0.06초");
    private static final Patch.Val FLURRY_RATIO = Patch.of(108, "F", "flurry_ratio", 0.10, "1발 10%");
    private static final Patch.Val FLURRY_HEAT = Patch.of(108, "F", "flurry_heat", 4.5, "발당 열 4.5");
    private static final Patch.Val SHOT_RATIO = Patch.of(108, "F shot", "shot_ratio", 1.0, "강화 사격 · 차지사격 100%");
    private static final Patch.Val SHOT_WIND_MS = Patch.ofInt(108, "F shot", "shot_wind_ms", 300, "차지사격 선딜 0.3초");
    private static final Patch.Val SHOT_WINDOW_MS = Patch.ofInt(108, "F shot", "shot_window_ms", 400, "평타 4타 뒤 0.4초 안 F");
    private static final Patch.Val SHOT_FIRE = Patch.of(108, "F shot", "shot_fire", 25, "차지사격 = 불꽃 +25");
    private static final Patch.Val SHOT_RANGE = Patch.of(108, "F shot", "shot_range", 40, "모든 사격의 사거리");
    private static final Patch.Val SWORD_RATIO = Patch.of(108, "left", "sword_ratio", 0.30, "평타 30%");
    private static final Patch.Val SWORD_MS = Patch.ofInt(108, "left", "sword_ms", 100, "평타 간격 0.1초 (검 기준)");
    private static final Patch.Val SWORD_REACH = Patch.of(108, "left", "sword_reach", 1.1, "내 사거리 × 1.1 — 임의로 정한 값");
    private static final Patch.Val SWORD_KEEP_MS = Patch.ofInt(108, "left", "sword_keep_ms", 1000, "이만큼 쉬면 1타부터 — 임의로 정한 값");
    private static final Patch.Val SWORD_FIRE = Patch.ofList(108, "left", "sword_fire", new double[]{2, 3, 5, 5, 5}, "1~5타 적중 = 불꽃");
    private static final Patch.Val FAN_HALF_DEG = Patch.of(108, "left", "fan_half_deg", 60, "부채꼴 120도 — 임의로 정한 값");
    private static final Patch.Val HEAVY_RATIO = Patch.of(108, "right", "heavy_ratio", 0.80, "차지평타 80%");
    private static final Patch.Val HEAVY_HOT_RATIO = Patch.of(108, "right", "heavy_hot_ratio", 2.0, "강화 200%");
    private static final Patch.Val HEAVY_WIND_MS = Patch.ofInt(108, "right", "heavy_wind_ms", 500, "시전 0.5초 (검 기준)");
    private static final Patch.Val HEAVY_FIRE = Patch.of(108, "right", "heavy_fire", 10, "불꽃 +10");
    private static final Patch.Val HEAVY_REACH = Patch.of(108, "right", "heavy_reach", 1.2, "내 사거리 × 1.2 — 임의로 정한 값");
    private static final Patch.Val HEAVY_NEXT_MS = Patch.ofInt(108, "right", "heavy_next_ms", 3000, "3타부터 시작을 기억하는 시간 — 임의로 정한 값");
    private static final Patch.Val DASH_WINDOW_MS = Patch.ofInt(108, "dash", "dash_window_ms", 300, "대시 뒤 0.3초 안 F · 좌클릭");
    private static final Patch.Val CHAIN_COOLDOWN = Patch.of(108, "dash F", "chain_cooldown", 5, "체인소드 쿨타임 (cool_ps)");
    private static final Patch.Val CHAIN_SHOTS = Patch.ofInt(108, "dash F", "chain_shots", 4, "4회");
    private static final Patch.Val CHAIN_RATIO = Patch.of(108, "dash F", "chain_ratio", 0.25, "1발 25%");
    private static final Patch.Val CHAIN_HEAT = Patch.of(108, "dash F", "chain_heat", 25, "한 번이라도 맞으면 열 +25");
    private static final Patch.Val CHASE_COOLDOWN = Patch.of(108, "dash left", "chase_cooldown", 6, "추격 쿨타임 (cool_ab)");
    private static final Patch.Val CHASE_CUT = Patch.of(108, "dash left", "chase_cut", 4, "적중 = −4초");
    private static final Patch.Val CHASE_FIRE = Patch.of(108, "dash left", "chase_fire", 2, "적중 = 불꽃 +2");
    private static final Patch.Val CHASE_RATIO = Patch.of(108, "dash left", "chase_ratio", 1.0, "100%");
    private static final Patch.Val CHASE_BASE = Patch.of(108, "dash left", "chase_base", 8, "8m");
    private static final Patch.Val CHASE_AP = Patch.of(108, "dash left", "chase_ap", 5, "+ 마법 5당 1m");
    private static final Patch.Val CHASE_SPEED = Patch.of(108, "dash left", "chase_speed", 1.5, "블록/틱 (초속 30m)");
    private static final Patch.Val CHASE_DETECT = Patch.of(108, "dash left", "chase_detect", 1.2, "이 안에 대상이 있으면 멈춰서 벰");
    private static final Patch.Val CHASE_REACH = Patch.of(108, "dash left", "chase_reach", 1.2, "내 사거리 × 1.2");
    private static final Patch.Val CHASE_AFTER_MS = Patch.ofInt(108, "dash left", "chase_after_ms", 350, "후딜 (검 기준)");
    private static final Patch.Val TEMPER_COOLDOWN = Patch.of(108, "Q", "temper_cooldown", 120, "담금질 쿨타임 (cool_ac)");
    private static final Patch.Val TEMPER_CUT = Patch.of(108, "Q", "temper_cut", 6, "피해를 줄 때마다 −6초 (1초에 한 번)");
    private static final Patch.Val TEMPER_MS = Patch.ofInt(108, "Q", "temper_ms", 12_000, "12초");
    private static final Patch.Val TEMPER_BONUS = Patch.of(108, "Q", "temper_bonus", 0.24, "주는 피해 +24%");
    private static final Patch.Val TEMPER_HEAT = Patch.ofList(108, "Q", "temper_heat", new double[]{15, 15, 30, 60}, "담금질 평타 1~4타 적중 = 열");
    private static final Patch.Val RETREAT_HEAT = Patch.of(108, "Q F", "retreat_heat", 15, "담금질 F 가 맞으면 열 +15 (시전마다 한 번)");
    private static final Patch.Val HANG_MS = Patch.ofInt(108, "Q F", "hang_ms", 4000, "난사 뒤 땅에 닿을 때까지 피해 X (최대 4초)");
    private static final Patch.Val HANG_SHOT_HEAT = Patch.of(108, "Q F", "hang_shot_heat", 30, "떨어지며 차지사격 = 열 +30");
    private static final Patch.Val HANG_NEXT_MS = Patch.ofInt(108, "Q F", "hang_next_ms", 2000, "그 뒤 2초 안 평타는 4타부터");
    private static final Patch.Val CART_AFTER_MS = Patch.ofInt(108, "Q Q", "cart_after_ms", 1000, "담금질 1초 뒤부터");
    private static final Patch.Val CART_RATIO = Patch.of(108, "Q Q", "cart_ratio", 2.5, "마차 250%");
    private static final Patch.Val CART_RANGE = Patch.of(108, "Q Q", "cart_range", 20, "20m");
    private static final Patch.Val CART_WIDTH = Patch.of(108, "Q Q", "cart_width", 3, "폭 3m");
    private static final Patch.Val CART_SPEED = Patch.of(108, "Q Q", "cart_speed", 1.0, "블록/틱 (초속 20m) — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final int REPEAT_TICKS = 2;               // F · Q 신호가 이 안에 이어서 오면 꾹 누르는 것
    private static final long FIRST_REPEAT_MS = 1100;        // 누른 뒤 첫 반복 신호까지 걸릴 수 있는 시간
    private static final long BUFFER_MS = 150;
    private static final int HOP_TICKS = 6;                  // 난사 전에 떠오르는 틱
    private static final long SWING_MS = 170;
    private static final float CART_SCALE = 1.7f;
    private static final String AIR = "rival_air", CHASE = "rival_chase", LOCK = "rival_shot";
    private static final TextColor EMBER = TextColor.color(0xFF8A3D), HOT = TextColor.color(0xFF4326), IDLE = TextColor.color(0xAAAAAA);
    private static final Particle.DustTransition SLASH = new Particle.DustTransition(Color.fromRGB(0xFFE2A8), Color.fromRGB(0xD8321A), 1.1f);
    private static final Particle.DustOptions BULLET = new Particle.DustOptions(Color.fromRGB(0xFF9A4A), 0.6f);
    private static final Particle.DustOptions BEAM = new Particle.DustOptions(Color.fromRGB(0xFF5A26), 1.4f);
    private static final double[] ROLL = {-20, 20, -35, 35, -10};     // 타마다 베는 기울기 (도) — 임의로 정한 값

    private enum Mode {
        NONE,
        FLURRY,                              // 난사 (재용련 · 담금질 F)
        HANG,                                // 담금질 난사 뒤 떨어지는 중
        SHOT,                                // 차지사격 선딜
        HEAVY,                               // 차지평타 선딜
        CHAIN,                               // 체인소드 4발
        CHASE
    }

    private static final class Extra {
        double reach = 3;
        long exitAt;
        double fire = -1, heat;              // fire −1 = 아직 안 정함 (꽉 채움)
        Mode mode = Mode.NONE;
        int t;                               // 이 동작의 틱
        long until;                          // SHOT · HEAVY 가 나갈 시각
        // 난사
        int shots;
        double shotAcc;
        boolean retreat, hitOnce;
        long hangUntil;
        boolean hangShot, fromHang;          // 떨어지며 차지사격을 이미 씀 / 지금 선딜이 그것
        boolean hotHeavy;
        // 추격
        Vector dir;
        double left;
        int wait;
        AfterImage trail;
        // F
        int lastSignalTick = -1000, deferTick;
        long signalAt, deferAt, queueF;
        // 평타
        int count;
        long lastSword, nextSword, queueSword, fourAt;
        int startAt;                         // 다음 평타가 시작할 타 (0 = 없음)
        long startUntil;
        long dashAt;
        // Q
        long temperAt, temperUntil, cutAt;
        int lastQTick = -1000, dropTick = -1000;
        // 모습
        long swingAt, kickAt;
        int swingSide = 1;

        boolean tempered() {
            return temperUntil != 0;
        }

        boolean safe() {
            return mode == Mode.FLURRY || mode == Mode.HANG || mode == Mode.SHOT;
        }
    }

    /** 연소 하나 (대상마다, 시전자마다) */
    private static final class Burn {
        final UUID owner;
        final LivingEntity e;
        double atk;
        long until, next;

        Burn(UUID owner, LivingEntity e) {
            this.owner = owner;
            this.e = e;
        }
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final Map<String, Burn> burns = new HashMap<>();
    private final Weapon sword;
    private final List<Weapon> weapons;
    private final CubeModel cart;
    private boolean burning;                 // 지금 주는 피해 = 연소 (쿨타임 감소 · 다시 붙이기 X)

    public Ability108_Rival(MinecraftCookieAbility plugin) {
        super(plugin, "rival");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        sword = new Weapon(0, "체인소드", EMBER, Material.STICK, false, CubeModel.load(plugin, "models/ember_chainsword.txt"),
                new Vector3f(), 0.6f, CubeModel.X_TO_Z, 0.5, 0.42, 0.42, false, 0, 0);
        weapons = List.of(sword);
        cart = CubeModel.load(plugin, "models/pumpkin_carriage.txt");
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickBurns, 1L, 1L);
    }

    @Override
    public int id() {
        return 108;
    }

    @Override
    public String name() {
        return "유리구두를 신지 못했지만 입술을 가져간 경쟁자";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 1;                            // 탄약 대신 복수의 불꽃
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    @Override
    protected boolean hideSwing(Player p) {
        return false;
    }

    private Extra extra(Player p) {
        Extra x = extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
        if (x.fire < 0) x.fire = maxFire(p);
        return x;
    }

    private AbilityManager m() {
        return plugin.getAbilityManager();
    }

    private static double maxFire(Player p) {
        return Math.min(FIRE_MAX.d(), FIRE_BASE.d() + Math.floor(Math.max(0, StatBridge.getMagic(p)) / 10) * FIRE_AP.d());
    }

    private static void addFire(Player p, Extra x, double n) {
        x.fire = Math.min(maxFire(p), x.fire + n);
    }

    private static void addHeat(Player p, Extra x, double n) {
        double was = x.heat;
        x.heat = Math.min(HEAT_MAX.d(), x.heat + n);
        if (was < HEAT_MAX.d() && x.heat >= HEAT_MAX.d()) p.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.7f, 1.6f);
    }

    private static boolean melee(ItemStack it) {
        if (it == null) return false;
        if (AbilityUtil.isMeleeWeapon(it)) return true;
        Material t = it.getType();
        return t == Material.MACE || t == Material.TRIDENT || t.name().endsWith("_SPEAR");
    }

    private static boolean weaponSlot(Player p) {
        return p.getInventory().getHeldItemSlot() == 0;
    }

    // =========================================================================
    // 무장
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (inStance(p)) {
            signal(p, data(p), x, now);
            return true;
        }
        if (now - x.exitAt < REARM_MS.l()) return true;
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (!melee(p.getInventory().getItemInMainHand())) {
            m.flashError(p, "근접 무기를 들고 쓸 수 있습니다");
            return true;
        }
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        x.reach = reach == null ? 3 : reach.getValue();                              // 무장하면 0 이 되므로 먼저
        super.onSwapHand(p, m);
        x.lastSignalTick = Bukkit.getCurrentTick();                                  // 무장할 때 누른 F 를 꾹 누르고 있어도 안 나가게
        x.signalAt = now;
        return true;
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extra(p);
        x.exitAt = System.currentTimeMillis();
        stop(p, x);
        x.temperUntil = 0;
        x.count = 0;
        x.startAt = 0;
        x.fourAt = x.queueF = x.queueSword = x.deferAt = 0;
    }

    /** 하던 동작 끝 */
    private static void stop(Player p, Extra x) {
        if (x.mode == Mode.CHASE) {
            SprintDash.release(p, CHASE);
            Unstoppable.release(p, CHASE);
            p.setVelocity(new Vector());
        }
        SprintDash.release(p, AIR);
        PlayerSpeed.clear(p, LOCK);
        p.setFallDistance(0);
        x.mode = Mode.NONE;
        x.t = 0;
        x.trail = null;
    }

    private static void begin(Extra x, Mode mode) {
        x.mode = mode;
        x.t = 0;
        x.queueF = x.queueSword = x.deferAt = 0;
    }

    // =========================================================================
    // F
    // =========================================================================

    private void signal(Player p, Data d, Extra x, long now) {
        int tick = Bukkit.getCurrentTick();
        long gap = now - x.signalAt;
        boolean repeat = tick - x.lastSignalTick <= REPEAT_TICKS;
        x.lastSignalTick = tick;
        x.signalAt = now;
        if (repeat) {                                                                 // 꾹 누르는 중
            x.deferAt = 0;
            return;
        }
        if (!weaponSlot(p)) return;
        if (gap <= FIRST_REPEAT_MS) {                                                 // 꾹의 첫 반복일 수 있어 0.1초 확인 (불꽃을 실수로 다 쓰지 않게)
            x.deferAt = now;
            x.deferTick = tick;
            return;
        }
        pressF(p, d, x, now);
    }

    /** at = F 를 누른 시각 */
    private void pressF(Player p, Data d, Extra x, long at) {
        x.queueF = 0;
        if (x.mode != Mode.NONE) return;
        long now = System.currentTimeMillis();
        if (SprintDash.isGhost(p)) {                                                  // 대시가 끝난 바로 뒤에
            x.queueF = at;
            return;
        }
        if (at - x.dashAt <= DASH_WINDOW_MS.l() && m().isReady(p, Cool.PS)) {
            startChain(p, d, x);
            return;
        }
        if (!x.tempered() && x.fourAt != 0 && at - x.fourAt <= SHOT_WINDOW_MS.l()) {
            startShot(p, d, x, now, false);
            return;
        }
        if (x.fire < FLURRY_MIN.d()) {
            m().coolSound(p);
            return;
        }
        startFlurry(p, d, x, x.tempered());
    }

    // ----- 난사 -----

    private void startFlurry(Player p, Data d, Extra x, boolean retreat) {
        markAction(d);
        begin(x, Mode.FLURRY);
        x.retreat = retreat;
        x.hitOnce = false;
        x.shots = (int) Math.floor(x.fire / FLURRY_COST.d());
        x.shotAcc = 0;
        x.count = 0;
        x.fourAt = 0;
        SprintDash.hold(p, AIR);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.9f, 0.7f);
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.1f);
    }

    private void tickFlurry(Player p, Extra x, long now) {
        p.setFallDistance(0);
        if (x.t < HOP_TICKS) {
            double k = 1 - x.t / (double) HOP_TICKS;
            Vector v = x.retreat ? AbilityUtil.horizontalForward(p).multiply(-0.85 * k) : new Vector();
            p.setVelocity(v.setY((x.retreat ? 0.5 : 0.38) * k));
            x.t++;
            return;
        }
        x.t++;
        p.setVelocity(new Vector());                                                  // 쏘는 동안 떠 있음
        x.shotAcc += 50 / Math.max(10, FLURRY_GAP_MS.d());
        while (x.shotAcc >= 1 && x.shots > 0) {
            x.shotAcc -= 1;
            x.shots--;
            x.fire = Math.max(0, x.fire - FLURRY_COST.d());
            boolean hit = shoot(p, x, FLURRY_RATIO.d(), 0.2, 1.5, BULLET, 0.9);
            if (!x.retreat) addHeat(p, x, FLURRY_HEAT.d());
            else if (hit && !x.hitOnce) addHeat(p, x, RETREAT_HEAT.d());
            x.hitOnce |= hit;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.5f, 1.5f + ThreadLocalRandom.current().nextFloat() * 0.3f);
        }
        if (x.shots > 0) return;
        x.fire = 0;                                                                   // 4 로 안 나눠지는 나머지도 씀
        if (!x.retreat) {
            strongShot(p, x);
            stop(p, x);
            return;
        }
        begin(x, Mode.HANG);
        x.hangUntil = now + HANG_MS.l();
        x.hangShot = false;
    }

    private void tickHang(Player p, Extra x, long now) {
        p.setFallDistance(0);
        if (x.t++ < 2) return;
        if (now >= x.hangUntil || ((org.bukkit.entity.Entity) p).isOnGround() || p.isInWater() || p.isInLava() || p.isClimbing()) {
            if (x.hangShot) x.startUntil = now + HANG_NEXT_MS.l();                    // 떨어지는 동안은 평타를 못 치므로 끝난 뒤부터 2초
            stop(p, x);
        }
    }

    // ----- 차지사격 -----

    private void startShot(Player p, Data d, Extra x, long now, boolean hang) {
        markAction(d);
        begin(x, Mode.SHOT);
        x.fromHang = hang;
        x.fourAt = 0;
        x.count = 0;
        x.until = now + AbilityUtil.attackInterval(p, SHOT_WIND_MS.l());
        SprintDash.hold(p, AIR);
        PlayerSpeed.lock(p, LOCK);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_QUICK_CHARGE_3, 1f, 1.2f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.5f, 1.8f);
    }

    private void tickShot(Player p, Extra x, long now) {
        p.setFallDistance(0);
        if (x.fromHang) p.setVelocity(new Vector());
        Location at = muzzle(p, sword, 0.9);
        p.getWorld().spawnParticle(Particle.DUST, at, 4, 0.1, 0.1, 0.1, 0, BEAM);
        if (now < x.until) return;
        strongShot(p, x);
        if (!x.fromHang) {
            addFire(p, x, SHOT_FIRE.d());
            stop(p, x);
            return;
        }
        addHeat(p, x, HANG_SHOT_HEAT.d());
        x.startAt = 4;
        x.startUntil = now + HANG_NEXT_MS.l();
        PlayerSpeed.clear(p, LOCK);
        begin(x, Mode.HANG);                                                          // 계속 떨어짐 (남은 시간은 그대로)
        x.hangShot = true;
    }

    /** 강화 사격 (굵은 관통탄) */
    private void strongShot(Player p, Extra x) {
        shoot(p, x, SHOT_RATIO.d(), 0.5, 0, BEAM, 0.3);
        x.kickAt = System.currentTimeMillis();
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.5f);
        w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.8f);
        w.spawnParticle(Particle.FLAME, muzzle(p, sword, 0.9), 14, 0.08, 0.08, 0.08, 0.05);
    }

    // ----- 체인소드 (대시 + F) -----

    private void startChain(Player p, Data d, Extra x) {
        markAction(d);
        begin(x, Mode.CHAIN);
        x.dashAt = 0;                                                                 // 추격과 같이 쓸 수 없음
        x.shots = CHAIN_SHOTS.i();
        x.shotAcc = 1;
        x.hitOnce = false;
        m().setCooldown(p, Cool.PS, CHAIN_COOLDOWN.d());
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 0.7f, 1.4f);
    }

    private void tickChain(Player p, Extra x) {
        while (x.shotAcc >= 1 && x.shots > 0) {
            x.shotAcc -= 1;
            x.shots--;
            boolean hit = shoot(p, x, CHAIN_RATIO.d(), 0.25, 0.8, BULLET, 0.6);
            if (hit && !x.hitOnce) addHeat(p, x, CHAIN_HEAT.d());
            x.hitOnce |= hit;
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1.2f);
        }
        x.shotAcc += 50 / Math.max(10, FLURRY_GAP_MS.d());
        if (x.shots <= 0) stop(p, x);
    }

    /** 관통 즉시 명중. 하나라도 맞으면 true */
    private boolean shoot(Player p, Extra x, double ratio, double size, double spreadDeg, Particle.DustOptions dust, double step) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        if (spreadDeg > 0) {
            ThreadLocalRandom r = ThreadLocalRandom.current();
            double s = Math.tan(Math.toRadians(spreadDeg));
            dir.add(new Vector(r.nextDouble(-s, s), r.nextDouble(-s, s), r.nextDouble(-s, s))).normalize();
        }
        double far = WaterShot.clip(w, eye.toVector(), dir, SHOT_RANGE.d());
        RayTraceResult block = w.rayTraceBlocks(eye, dir, far, FluidCollisionMode.NEVER, true);
        Vector a = eye.toVector(), b = block != null ? block.getHitPosition() : a.clone().add(dir.clone().multiply(far));
        boolean hit = false;
        BoundingBox area = BoundingBox.of(a, b).expand(size + 2);
        for (org.bukkit.entity.Entity o : w.getNearbyEntities(area)) {
            if (o == p || !(o instanceof LivingEntity e) || !AbilityUtil.canHit(p, e) || AbilityUtil.distanceToSegment(a, b, e) > size) continue;
            hit = true;
            damage(p, x, e, ratio, AbilityUtil.Kind.HITSCAN, 0);
            w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 3, 0.2, 0.2, 0.2, 0.1);
        }
        AbilityUtil.useWear(p, null);
        x.kickAt = System.currentTimeMillis();
        Vector from = muzzle(p, sword, 0.9).toVector(), seg = b.clone().subtract(from);
        double len = seg.length();
        for (double t = 0.3; t < len; t += step) {
            Vector q = from.clone().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, dust);
        }
        return hit;
    }

    // =========================================================================
    // 피해 · 연소
    // =========================================================================

    private static double bonus(Extra x) {
        return x.tempered() ? 1 + TEMPER_BONUS.d() : 1;
    }

    private void damage(Player p, Extra x, LivingEntity e, double ratio, AbilityUtil.Kind kind, double knock) {
        damage(p, e, atk(p) * ratio * bonus(x), kind, knock);
    }

    private void damage(Player p, LivingEntity e, double total, AbilityUtil.Kind kind, double knock) {
        e.setNoDamageTicks(0);
        AbilityUtil.noRangedCount(() -> AbilityUtil.withKnockback(knock, () -> AbilityUtil.abilityDamage(e, total, p, kind)));
        if (e.isDead()) return;
        long now = System.currentTimeMillis();
        Burn b = burns.computeIfAbsent(p.getUniqueId() + "/" + e.getUniqueId(), k -> new Burn(p.getUniqueId(), e));
        if (b.next == 0) b.next = now + 1000;
        b.atk = atk(p);
        b.until = now + BURN_MS.l();
    }

    private void tickBurns() {
        if (burns.isEmpty()) return;
        long now = System.currentTimeMillis();
        boolean fx = Bukkit.getCurrentTick() % 5 == 0;
        for (Map.Entry<String, Burn> en : List.copyOf(burns.entrySet())) {            // 피해를 주는 동안 목록이 바뀔 수 있음
            Burn b = en.getValue();
            Player p = Bukkit.getPlayer(b.owner);
            if (p == null || !owns(p) || !b.e.isValid() || b.e.isDead() || b.e.getWorld() != p.getWorld() || !AbilityUtil.canHit(p, b.e)) {
                burns.remove(en.getKey());
                continue;
            }
            if (now >= b.next) {
                b.next += 1000;
                double total = b.atk * BURN_RATIO.d() * bonus(extra(p));
                burning = true;
                try {
                    int was = b.e.getNoDamageTicks();
                    b.e.setNoDamageTicks(0);
                    AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(b.e, total, p, AbilityUtil.Kind.EXTRA));
                    b.e.setNoDamageTicks(was);
                } finally {
                    burning = false;
                }
            }
            if (now >= b.until && b.next > b.until) burns.remove(en.getKey());
            else if (fx) burnFx(b.e);
        }
    }

    /** 작은 불꽃. 맞은 본인에게는 발밑에만 (시야를 가리지 않게) */
    private static void burnFx(LivingEntity e) {
        Location at = e.getLocation(), mid = at.clone().add(0, e.getHeight() / 2, 0);
        for (Player v : e.getWorld().getPlayers()) {
            if (v.getLocation().distanceSquared(at) > 48 * 48) continue;
            if (v == e) v.spawnParticle(Particle.SMALL_FLAME, at, 1, 0.3, 0.05, 0.3, 0.01);
            else v.spawnParticle(Particle.FLAME, mid, 3, e.getWidth() / 3, e.getHeight() / 4, e.getWidth() / 3, 0.02);
        }
    }

    /** 피해를 줄 때마다 담금질 쿨타임 −6초 (1초에 한 번, 연소 X) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealt(EntityDamageByEntityEvent event) {
        if (burning || !(event.getDamageSource().getCausingEntity() instanceof Player p) || event.getEntity() == p) return;
        if (!(event.getEntity() instanceof LivingEntity) || event.getEntity() instanceof ArmorStand || event.getFinalDamage() <= 0 || !owns(p)) return;
        double left = m().get(p, Cool.AC);
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (left <= 0 || now - x.cutAt < 1000) return;
        x.cutAt = now;
        m().set(p, Cool.AC, Math.max(0, left - TEMPER_CUT.d()));
    }

    /** 난사 · 떨어지는 동안 · 차지사격 준비 = 피해 X (공허 · /kill 은 그대로) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Extra x = extras.get(p.getUniqueId());
        if (x == null || !x.safe()) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c != EntityDamageEvent.DamageCause.VOID && c != EntityDamageEvent.DamageCause.KILL) event.setCancelled(true);
    }

    // =========================================================================
    // 좌클릭 : 평타 · 추격
    // =========================================================================

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        if (slot != 0 || Bukkit.getCurrentTick() - x.dropTick <= 1) return;           // Q 를 누를 때 같이 오는 팔 휘두름
        long now = System.currentTimeMillis();
        if (x.mode == Mode.HANG && !x.hangShot) {
            startShot(p, d, x, now, true);
            return;
        }
        if (x.mode == Mode.NONE) press(p, d, x, now);
    }

    private void press(Player p, Data d, Extra x, long at) {
        x.queueSword = 0;
        long now = System.currentTimeMillis();
        if (at - x.dashAt <= DASH_WINDOW_MS.l() && m().isReady(p, Cool.AB) && now >= x.nextSword && !Root.isRooted(p) && !Root.isStaggered(p)) {
            if (SprintDash.isGhost(p)) x.queueSword = at;
            else startChase(p, d, x);
            return;
        }
        if (now < x.nextSword) {
            if (x.nextSword - now <= BUFFER_MS) x.queueSword = at;
            return;
        }
        slash(p, d, x, now);
    }

    private void slash(Player p, Data d, Extra x, long now) {
        markAction(d);
        int max = x.tempered() ? 4 : 5;
        int n;
        if (x.startAt != 0 && now <= x.startUntil) n = Math.min(max, x.startAt);
        else n = x.count >= max || now - x.lastSword > SWORD_KEEP_MS.l() ? 1 : x.count + 1;
        x.startAt = 0;
        x.count = n;
        x.lastSword = now;
        x.nextSword = now + AbilityUtil.attackInterval(p, SWORD_MS.l());
        x.fourAt = n == 4 ? now : 0;
        swing(x, now);
        double r = x.reach * SWORD_REACH.d();
        boolean hit = cut(p, x, r, SWORD_RATIO.d(), 0);
        arc(p, r, ROLL[n - 1], n == max);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.1f + n * 0.1f);
        if (!hit) return;
        addFire(p, x, SWORD_FIRE.d(n - 1));
        if (x.tempered()) addHeat(p, x, TEMPER_HEAT.d(n - 1));
    }

    /** 앞쪽 부채꼴의 모두를 벰. 하나라도 맞으면 true */
    private boolean cut(Player p, Extra x, double reach, double ratio, double knock) {
        Location eye = p.getEyeLocation();
        Vector ev = eye.toVector(), look = eye.getDirection();
        double cos = Math.cos(Math.toRadians(FAN_HALF_DEG.d()));
        boolean hit = false;
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(eye, reach + 3)) {
            if (e == p || !AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(ev, e) > reach) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(ev);
            boolean close = e.getBoundingBox().expand(0.4).overlaps(p.getBoundingBox());
            if (!close && to.lengthSquared() > 1e-6 && to.normalize().dot(look) < cos) continue;
            if (!p.hasLineOfSight(e)) continue;
            hit = true;
            damage(p, x, e, ratio, AbilityUtil.Kind.ATTACK, knock);
        }
        return hit;
    }

    private void startChase(Player p, Data d, Extra x) {
        markAction(d);
        begin(x, Mode.CHASE);
        x.dashAt = 0;                                                                 // 체인소드와 같이 쓸 수 없음
        x.count = 0;                                                                  // 따로 치는 평타 : 타수 초기화
        x.startAt = 0;
        x.fourAt = 0;
        x.dir = p.getEyeLocation().getDirection().normalize();
        x.left = CHASE_BASE.d() + Math.floor(StatBridge.getMagic(p) / CHASE_AP.d());
        x.wait = -1;
        x.trail = new AfterImage(plugin, p, 1.5, 4);
        m().setCooldown(p, Cool.AB, CHASE_COOLDOWN.d());
        SprintDash.hold(p, CHASE);
        Unstoppable.apply(p, CHASE, Math.round(x.left / CHASE_SPEED.d() * 50) + 1000);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.3f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.6f, 1.2f);
    }

    private void tickChase(Player p, Extra x) {
        p.setFallDistance(0);
        x.trail.step();
        Vector mid = p.getBoundingBox().getCenter();
        p.getWorld().spawnParticle(Particle.FLAME, mid.getX(), mid.getY(), mid.getZ(), 4, 0.25, 0.45, 0.25, 0.01);
        double ahead = Math.min(CHASE_SPEED.d(), Math.max(0, x.left));
        boolean found = found(p, mid, mid.clone().add(x.dir.clone().multiply(ahead)));
        if (!found && x.left > 1e-6) {
            p.setVelocity(x.dir.clone().multiply(ahead));
            x.left -= ahead;
            if (x.left <= 1e-6) x.wait = 1 + Math.min(4, p.getPing() / 50);
            return;
        }
        if (!found) {
            p.setVelocity(new Vector());
            if (--x.wait > 0) return;
        }
        stop(p, x);
        long now = System.currentTimeMillis();
        double r = x.reach * CHASE_REACH.d();
        swing(x, now);
        boolean hit = cut(p, x, r, CHASE_RATIO.d(), 0.5);
        arc(p, r, -40, true);
        p.swingMainHand();
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
        x.nextSword = now + AbilityUtil.attackInterval(p, CHASE_AFTER_MS.l());
        if (!hit) return;
        addFire(p, x, CHASE_FIRE.d());
        m().set(p, Cool.AB, Math.max(0, m().get(p, Cool.AB) - CHASE_CUT.d()));
    }

    private static boolean found(Player p, Vector a, Vector b) {
        double r = CHASE_DETECT.d();
        Location at = a.clone().midpoint(b).toLocation(p.getWorld());
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(at, a.distance(b) / 2 + r + 2)) {
            if (e != p && AbilityUtil.canHit(p, e) && AbilityUtil.distanceToSegment(a, b, e) <= r && p.hasLineOfSight(e)) return true;
        }
        return false;
    }

    // =========================================================================
    // 우클릭 : 차지평타
    // =========================================================================

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        if (!inStance(p)) return false;
        Extra x = extra(p);
        if (!weaponSlot(p) || !m.isFreshRightClick(p) || x.mode != Mode.NONE || SprintDash.isGhost(p)) return true;
        long now = System.currentTimeMillis();
        if (now < x.nextSword) return true;
        markAction(data(p));
        begin(x, Mode.HEAVY);
        x.hotHeavy = x.heat >= HEAT_MAX.d();
        if (x.hotHeavy) x.heat = 0;
        x.count = 0;
        x.startAt = 0;
        x.fourAt = 0;
        x.until = now + AbilityUtil.attackInterval(p, HEAVY_WIND_MS.l());
        addFire(p, x, HEAVY_FIRE.d());
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.7f, x.hotHeavy ? 0.8f : 1.4f);
        if (x.hotHeavy) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
        return true;
    }

    private void tickHeavy(Player p, Extra x, long now) {
        p.getWorld().spawnParticle(x.hotHeavy ? Particle.FLAME : Particle.SMALL_FLAME, muzzle(p, sword, 0.5), x.hotHeavy ? 4 : 1, 0.1, 0.1, 0.1, 0.02);
        if (now < x.until) return;
        boolean hot = x.hotHeavy;
        stop(p, x);
        swing(x, now);
        double r = x.reach * HEAVY_REACH.d();
        boolean hit = cut(p, x, r, hot ? HEAVY_HOT_RATIO.d() : HEAVY_RATIO.d(), 0.5);
        arc(p, r, 25, true);
        p.swingMainHand();
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, hot ? 0.5f : 0.8f);
        if (hot) {
            w.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 1.2f);
            Location at = p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(r * 0.6));
            w.spawnParticle(Particle.FLAME, at, 40, 0.8, 0.5, 0.8, 0.08);
        }
        x.nextSword = now + AbilityUtil.attackInterval(p, SWORD_MS.l());
        if (hit || x.tempered()) {                                                    // 담금질 중에는 안 맞아도
            x.startAt = 3;
            x.startUntil = now + HEAVY_NEXT_MS.l();
        }
    }

    // =========================================================================
    // Q : 담금질 · 마차
    // =========================================================================

    @Override
    protected void onDropKey(Player p, Data d) {
        Extra x = extra(p);
        int tick = Bukkit.getCurrentTick();
        boolean repeat = tick - x.lastQTick <= REPEAT_TICKS;
        x.dropTick = x.lastQTick = tick;
        if (repeat || AbilityUtil.isSilenced(p) || Root.isDisarmed(p)) return;
        long now = System.currentTimeMillis();
        if (x.tempered()) {
            if (now - x.temperAt < CART_AFTER_MS.l() || x.mode != Mode.NONE && x.mode != Mode.HANG) return;
            markAction(d);
            double total = atk(p) * CART_RATIO.d() * bonus(x);                        // 담금질 피해 증가 포함
            endTemper(p, x);
            launchCart(p, total);
            return;
        }
        if (x.mode != Mode.NONE) return;
        if (!m().isReady(p, Cool.AC)) {
            m().coolSound(p);
            return;
        }
        markAction(d);
        m().setCooldown(p, Cool.AC, TEMPER_COOLDOWN.d());
        x.temperAt = now;
        x.temperUntil = now + TEMPER_MS.l();
        x.count = 0;
        x.startAt = 0;
        x.fourAt = 0;
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.BLOCK_ANVIL_USE, 0.6f, 0.8f);
        w.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.7f);
        w.spawnParticle(Particle.FLAME, p.getLocation().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.08);
    }

    private static void endTemper(Player p, Extra x) {
        x.temperUntil = 0;
        x.count = 0;
        x.startAt = 0;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.7f, 1f);
    }

    /** 마차 : 앞으로 (수평) 달림. 1.25m 까지 오르고, 벽에 막히면 멈춤 */
    private void launchCart(Player p, double total) {
        World w = p.getWorld();
        Vector dir = AbilityUtil.horizontalForward(p).normalize();
        Quaternionf rot = CubeModel.look(p.getLocation().getYaw(), 0).mul(CubeModel.X_TO_Z);
        Location at = p.getLocation().add(dir.clone().multiply(0.5));
        CubeModel.Instance model = cart.isEmpty() ? null : cart.spawn(at, rot, CART_SCALE, new Vector3f(), 2f);
        if (model != null) trackModel(model);
        w.playSound(at, Sound.ENTITY_HORSE_ANGRY, 1f, 0.8f);
        w.playSound(at, Sound.BLOCK_BELL_USE, 1f, 1.2f);
        Set<UUID> struck = new HashSet<>();
        new BukkitRunnable() {
            double gone;
            int t;

            @Override
            public void run() {
                double step = Math.min(CART_SPEED.d(), CART_RANGE.d() - gone);
                boolean end = step <= 1e-6 || !p.isOnline() || p.getWorld() != w;
                if (!end) {
                    Location next = at.clone().add(dir.clone().multiply(step));
                    RayTraceResult wall = w.rayTraceBlocks(at.clone().add(0, 1.3, 0), dir, step + 1, FluidCollisionMode.NEVER, true);
                    if (wall != null) end = true;
                    else {
                        RayTraceResult floor = w.rayTraceBlocks(next.clone().add(0, 1.3, 0), new Vector(0, -1, 0), 2.3, FluidCollisionMode.NEVER, true);
                        next.setY(floor != null ? floor.getHitPosition().getY() : next.getY() - 0.6);   // 바닥이 없으면 천천히 떨어짐
                        at.setX(next.getX());
                        at.setY(next.getY());
                        at.setZ(next.getZ());
                        gone += step;
                    }
                }
                if (p.isOnline() && p.getWorld() == w) run(at);
                if (model != null) model.moveTo(at);
                if (t++ % 3 == 0) w.playSound(at, Sound.ENTITY_HORSE_GALLOP, 1f, 1f);
                w.spawnParticle(Particle.FLAME, at.getX(), at.getY() + 0.2, at.getZ(), 6, 0.8, 0.1, 0.8, 0.02);
                if (!end) return;
                w.spawnParticle(Particle.POOF, at.getX(), at.getY() + 1.2, at.getZ(), 30, 0.9, 0.8, 0.9, 0.05);
                w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
                if (model != null) {
                    model.remove();
                    untrackModel(model);
                }
                cancel();
            }

            private void run(Location c) {
                double half = CART_WIDTH.d() / 2;
                for (LivingEntity e : w.getNearbyLivingEntities(c, half + 5)) {
                    if (e == p || struck.contains(e.getUniqueId()) || !AbilityUtil.canHit(p, e)) continue;
                    BoundingBox b = e.getBoundingBox();
                    if (b.getMaxY() < c.getY() - 0.5 || b.getMinY() > c.getY() + 3.5) continue;
                    Vector to = b.getCenter().subtract(c.toVector()).setY(0);
                    double along = to.dot(dir), side = Math.abs(to.getX() * dir.getZ() - to.getZ() * dir.getX()), body = e.getWidth() / 2;
                    if (side > half + body || along > 2 + body || along < -1.8 - body) continue;
                    struck.add(e.getUniqueId());
                    damage(p, e, total, AbilityUtil.Kind.EXTRA, 1.5);
                    w.playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.6f);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        int tick = Bukkit.getCurrentTick();
        if (x.tempered()) {
            if (now >= x.temperUntil) endTemper(p, x);
            else if (tick % 4 == 0) p.getWorld().spawnParticle(Particle.SMALL_FLAME, p.getLocation().add(0, 0.2, 0), 2, 0.3, 0.1, 0.3, 0.01);
        }
        boolean dash = SprintDash.isGhost(p);
        if (dash) x.dashAt = now;
        switch (x.mode) {
            case FLURRY -> tickFlurry(p, x, now);
            case HANG -> tickHang(p, x, now);
            case SHOT -> tickShot(p, x, now);
            case HEAVY -> tickHeavy(p, x, now);
            case CHAIN -> tickChain(p, x);
            case CHASE -> tickChase(p, x);
            case NONE -> tickInput(p, d, x, now, tick, dash);
        }
    }

    /** 기억해 둔 입력 */
    private void tickInput(Player p, Data d, Extra x, long now, int tick, boolean dash) {
        if (!weaponSlot(p) || AbilityUtil.isSilenced(p) || Root.isDisarmed(p)) {
            x.queueF = x.queueSword = x.deferAt = 0;
            return;
        }
        if (x.deferAt != 0 && tick - x.deferTick > REPEAT_TICKS) {
            long at = x.deferAt;
            x.deferAt = 0;
            pressF(p, d, x, at);
        }
        if (x.mode == Mode.NONE && x.queueF != 0 && !dash) pressF(p, d, x, x.queueF);
        if (x.mode == Mode.NONE && x.queueSword != 0 && !dash && now >= x.nextSword) press(p, d, x, x.queueSword);
    }

    /** 복수의 불꽃 자연 회복 (0.1초마다, 무장과 상관없이, 난사 중 X) */
    @Override
    public void onTick(Player p, AbilityManager m) {
        Extra x = extra(p);
        double max = maxFire(p);
        if (x.fire > max) x.fire = max;
        else if (x.mode != Mode.FLURRY) x.fire = Math.min(max, x.fire + FIRE_REGEN.d() / 10);
        super.onTick(p, m);
    }

    // =========================================================================
    // 모습
    // =========================================================================

    private static void swing(Extra x, long now) {
        x.swingAt = now;
        x.swingSide = -x.swingSide;
    }

    /** 체인소드를 휘두름 / 쏠 때 위로 튐 */
    @Override
    protected Quaternionf heldRotation(Player p, Weapon w, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return super.heldRotation(p, w, d);
        long now = System.currentTimeMillis();
        Location eye = p.getEyeLocation();
        double s = (now - x.swingAt) / (double) SWING_MS, kick = Math.max(0, 1 - (now - x.kickAt) / 150.0);
        Quaternionf q = CubeModel.look(eye.getYaw(), (float) (eye.getPitch() - 12 * kick));
        if (x.mode == Mode.HEAVY) q.rotateY((float) Math.toRadians(-75)).rotateX((float) Math.toRadians(-35));
        else if (s < 1) q.rotateY((float) Math.toRadians(x.swingSide * (65 - 130 * s))).rotateX((float) Math.toRadians(-10));
        else if (x.mode == Mode.NONE) q.rotateX((float) Math.toRadians(-25));          // 평소에는 날을 살짝 세움
        return q.mul(w.modelFix());
    }

    /** 베는 궤적 (3틱) */
    private void arc(Player p, double reach, double rollDeg, boolean big) {
        Location eye = p.getEyeLocation().subtract(0, 0.35, 0);
        Vector look = eye.getDirection(), right = AbilityUtil.horizontalRight(p), up = right.clone().crossProduct(look).normalize();
        double roll = Math.toRadians(rollDeg);
        Vector side = right.clone().multiply(Math.cos(roll)).add(up.multiply(Math.sin(roll)));
        World w = p.getWorld();
        int points = big ? 36 : 21, rows = big ? 3 : 2;
        double half = big ? 75 : 60;
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                for (int i = t * points / 3; i < (t + 1) * points / 3; i++) {
                    double k = i / (double) (points - 1), a = Math.toRadians(half - 2 * half * k);
                    Vector d = look.clone().multiply(Math.cos(a)).add(side.clone().multiply(Math.sin(a)));
                    double thick = Math.sin(Math.PI * k) * (big ? 0.6 : 0.3);
                    for (int j = 0; j < rows; j++) {
                        Vector q = d.clone().multiply(reach - thick * j / rows);
                        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, eye.getX() + q.getX(), eye.getY() + q.getY(), eye.getZ() + q.getZ(), 1, 0, 0, 0, 0, SLASH);
                    }
                }
                if (++t >= 3) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 액션바 · 초기화
    // =========================================================================

    private static Component sep() {
        return Component.text("  |  ", NamedTextColor.DARK_GRAY);
    }

    private Component cool(Player p, Cool c, String name) {
        double left = m().get(p, c);
        return Component.text(left > 0 ? name + " " + Cool.format(left) + "s" : name, left > 0 ? IDLE : NamedTextColor.WHITE);
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        Data d = data.get(p.getUniqueId());
        Extra x = extras.get(p.getUniqueId());
        if (d == null || !d.active || x == null) return idleBar(p);
        boolean hot = x.heat >= HEAT_MAX.d();
        Component out = Component.text("불꽃 " + (int) Math.max(0, x.fire) + "/" + (int) maxFire(p), x.fire >= FLURRY_MIN.d() ? EMBER : IDLE)
                .append(sep()).append(Component.text(hot ? "열 " + (int) x.heat + " · 우클릭" : "열 " + (int) x.heat, hot ? HOT : NamedTextColor.WHITE))
                .append(sep()).append(cool(p, Cool.AB, "추격"))
                .append(sep()).append(cool(p, Cool.PS, "체인소드")).append(sep());
        if (!x.tempered()) return out.append(cool(p, Cool.AC, "Q 담금질"));
        long now = System.currentTimeMillis();
        String left = Cool.format(Math.max(0, x.temperUntil - now) / 1000.0) + "s";
        return out.append(Component.text(now - x.temperAt >= CART_AFTER_MS.l() ? "담금질 " + left + " · Q 마차" : "담금질 " + left, HOT));
    }

    @Override
    protected Component idleBar(Player p) {
        Component out = null;
        for (Cool c : new Cool[]{Cool.AB, Cool.AC}) {
            if (m().get(p, c) <= 0) continue;
            Component one = cool(p, c, c == Cool.AB ? "추격" : "담금질");
            out = out == null ? one : out.append(sep()).append(one);
        }
        return out;
    }

    @Override
    public boolean inUse(Player p) {
        return inStance(p);
    }

    /** 능력을 새로 받을 때 : 불꽃 꽉 채움 */
    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        extras.remove(uuid);
        burns.values().removeIf(b -> b.owner.equals(uuid));
    }
}
