package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.AfterImage;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.OffhandStash;
import org.ratta.minecraftCookieAbility.ability.PackModel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.SoftBurn;
import org.ratta.minecraftCookieAbility.ability.SprintDash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.SwordSwing;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 108번 - 유리구두를 신지 못했지만 입술을 가져간 경쟁자 (2026-12-26, 사용자 기획)
 *   [앉기 + F] 무장 (CombatStance, 107 과 같은 방식 : 근접 무기만, 9번 칸 = 끝, 풀고 0.5초 F X). 1번 칸 = 검, 왼손 = 개틀링 (원래 왼손 아이템은 보관)
 *   자원 : 복수의 불꽃 = 80 + 마법 10당 20 (최대 240), 1초에 1. 열에너지 = 최대 120
 *   [패시브] 능력으로 맞힌 대상 = 4초 연소 (불은 안 붙고 작은 불꽃만), 1초마다 공격력 25%. 다시 맞히면 갱신
 *   [F] 재용련 : 불꽃 20 이상, 전부 씀. 살짝 떠올라 관통탄 난사 (4 = 1발, 0.06초, 10%, 발당 열 4.5) → 강화 사격 100%. 쓰는 동안 피해 X
 *   [평타 4타 뒤 0.4초 안 F] 차지사격 : 선딜 0.3초 (피해 X) → 100%, 불꽃 +25
 *   [좌클릭] 평타 5타 : 0.23초 간격, 30% 광역. 맞히면 불꽃 +2 · 3 · 5 · 5 · 5
 *       1타 = 오른쪽 아래 → 왼쪽 위로 살짝, 2타 = 왼쪽 아래 → 오른쪽 위로 살짝, 3타 = 찌르기, 4타 = 아래 → 위 (15도 기울임), 5타 = 땅에 X 자 (사용자, 2026-12-28)
 *       모델 = 리소스팩 Eclipse (사용자 제공) : 잔화 eclipse:vesper, 담금질 중 = 불붙은 잔화 eclipse:sol. 왼손 개틀링 = Helios (사용자 제공), 평소 = 총구를 아래로, 쏠 때 = 석궁 자세 + 총열이 돎
 *       마지막 타 뒤 0.5초 더 평타 · 우클릭 X (107 · 109 도 마지막 타 뒤 평타 +0.5초)
 *   [우클릭] 차지평타 : 0.5초 동안 제자리에서 (이동 · 점프 · 대시 X, 공중이면 떠 있음) 검에 기를 모음 → 오른쪽에서 왼쪽으로 크게 벰 (앞쪽 180도), 80%. 맞히면 불꽃 +10 · 다음 평타 3타부터
 *       열 120 이면 전부 쓰고 강화 : 바라보는 쪽으로 3m + 마법 20당 1m 도약 (94번 Q 와 같은 방식, 직접 움직이기 X) →
 *       땅에 닿는 순간 내려치며 주변 바닥에서 사슬들이 솟아 모두에게 200% (사용자, 2026-12-28 : 사슬은 열이 꽉 찼을 때만)
 *   [공용 대시 뒤 0.3초 안 F] 체인소드 : 관통탄 4발 (25%, 불꽃 X), 한 발이라도 맞으면 열 +25. 5초 (cool_ps)
 *   [공용 대시 뒤 0.3초 안 좌클릭] 추격 : 107 과 같은 돌진, 100%. 맞히면 불꽃 +2 · 쿨타임 −4초. 평타 타수 초기화. 6초 (cool_ab)
 *   [Q] 담금질 : 12초, 주는 피해 +24%. 120초 (cool_ac, 켤 때부터), 피해를 줄 때마다 −6초 (1초에 한 번, 연소 X)
 *       담금질 동안 등 뒤에 검을 든 사슬 4개. 베면 하나가 내 검보다 먼저 · 멀리, 나머지 셋이 차례로 따라 벰 (모습만, 피해 그대로)
 *       평타 = 4타까지 (찌르기를 뺀 1 · 2 · 4 · 5타 동작), 맞히면 열 +15 · 15 · 30 · 60 / 우클릭을 누르면 (안 맞아도) 다음 평타 3타부터
 *       F = 뒤로 뛰어 난사 (불꽃 전부, 한 번이라도 맞으면 열 +15 — 시전마다 한 번) → 떨어지는 동안 피해 X (땅 · 물 · 용암에 닿거나 4초까지)
 *           그동안 좌클릭 = 차지사격 (열 +30), 그 뒤 2초 안 평타는 4타부터
 *       [Q 다시, 1초 뒤부터] 담금질을 끝내고 마차 : 오른쪽 위에서 떨어져 땅을 찍고, 나를 한 바퀴 드리프트한 뒤 앞으로 25m, 끝 (또는 벽) 에서 폭발. 폭 3m, 250% (대상마다 한 번)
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
    private static final Patch.Val SWORD_MS = Patch.ofInt(108, "left", "sword_ms", 230, "평타 간격 0.23초 (검 기준)");
    private static final Patch.Val LAST_REST_MS = Patch.ofInt(108, "left", "last_rest_ms", 500, "마지막 타 뒤 다음 평타 · 우클릭까지 0.5초 더 (검 기준)");
    private static final Patch.Val SWORD_REACH = Patch.of(108, "left", "sword_reach", 1.1, "내 사거리 × 1.1 — 임의로 정한 값");
    private static final Patch.Val SWORD_KEEP_MS = Patch.ofInt(108, "left", "sword_keep_ms", 1000, "이만큼 쉬면 1타부터 — 임의로 정한 값");
    private static final Patch.Val SWORD_FIRE = Patch.ofList(108, "left", "sword_fire", new double[]{2, 3, 5, 5, 5}, "1~5타 적중 = 불꽃");
    private static final Patch.Val FAN_HALF_DEG = Patch.of(108, "left", "fan_half_deg", 60, "부채꼴 120도 — 임의로 정한 값");
    private static final Patch.Val THRUST_REACH = Patch.of(108, "left", "thrust_reach", 1.3, "3타 찌르기 = 내 사거리 × 1.3 — 임의로 정한 값");
    private static final Patch.Val THRUST_HALF_DEG = Patch.of(108, "left", "thrust_half_deg", 30, "3타 찌르기 = 앞쪽 60도 — 임의로 정한 값");
    private static final Patch.Val HEAVY_RATIO = Patch.of(108, "right", "heavy_ratio", 0.80, "차지평타 80%");
    private static final Patch.Val HEAVY_HOT_RATIO = Patch.of(108, "right", "heavy_hot_ratio", 2.0, "강화 200%");
    private static final Patch.Val HEAVY_WIND_MS = Patch.ofInt(108, "right", "heavy_wind_ms", 500, "시전 0.5초 (검 기준)");
    private static final Patch.Val HEAVY_FIRE = Patch.of(108, "right", "heavy_fire", 10, "맞히면 불꽃 +10 (한 번에 한 번)");
    private static final Patch.Val LEAP_DIST = Patch.of(108, "right", "leap_dist", 3, "강화 = 3m 도약");
    private static final Patch.Val LEAP_AP = Patch.of(108, "right", "leap_ap", 20, "+ 마법 20당 1m");
    private static final Patch.Val LEAP_HEIGHT = Patch.of(108, "right", "leap_height", 2, "도약 높이 — 임의로 정한 값");
    private static final Patch.Val HEAVY_HALF_DEG = Patch.of(108, "right", "heavy_half_deg", 90, "강화가 아닐 때 = 앞쪽 180도 — 임의로 정한 값");
    private static final Patch.Val HEAVY_REACH = Patch.of(108, "right", "heavy_reach", 1.2, "내 사거리 × 1.2 — 임의로 정한 값");
    private static final Patch.Val HEAVY_UP = Patch.of(108, "right", "heavy_up", 1.0, "베는 면 (눈높이, 위를 보면 같이 기울어짐) 에서 위로 1m 까지만 맞음 — 임의로 정한 값");
    private static final Patch.Val HEAVY_HOT_UP = Patch.of(108, "right", "heavy_hot_up", 2.0, "강화 = 눈높이에서 위로 2m 까지 (사슬이 솟으니 조금 더) — 임의로 정한 값");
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
    private static final Patch.Val CART_RANGE = Patch.of(108, "Q Q", "cart_range", 25, "한 바퀴 돈 뒤 앞으로 25m");
    private static final Patch.Val CART_WIDTH = Patch.of(108, "Q Q", "cart_width", 3, "폭 3m");
    private static final Patch.Val CART_SPEED = Patch.of(108, "Q Q", "cart_speed", 1.2, "블록/틱 (초속 24m) — 임의로 정한 값");
    private static final Patch.Val CART_LAP_TICKS = Patch.ofInt(108, "Q Q", "cart_lap_ticks", 18, "한 바퀴 드리프트하는 시간 0.9초 — 임의로 정한 값");
    private static final Patch.Val CART_DROP_TICKS = Patch.ofInt(108, "Q Q", "cart_drop_ticks", 6, "하늘에서 땅까지 0.3초 — 임의로 정한 값");
    private static final Patch.Val CART_LAP_RADIUS = Patch.of(108, "Q Q", "cart_lap_radius", 3.5, "도는 반지름 — 임의로 정한 값");
    private static final Patch.Val CART_BLAST = Patch.of(108, "Q Q", "cart_blast", 4, "폭발 반지름 (마차에 안 맞은 대상만) — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final int REPEAT_TICKS = 2;               // F · Q 신호가 이 안에 이어서 오면 꾹 누르는 것
    private static final long FIRST_REPEAT_MS = 1100;        // 누른 뒤 첫 반복 신호까지 걸릴 수 있는 시간
    private static final long BUFFER_MS = 150;
    private static final int HOP_TICKS = 6;                  // 난사 전에 떠오르는 틱
    private static final float CART_SCALE = 2.2f;
    private static final double CART_HALF = 3, CART_HEIGHT = 8, CART_SLIP = 48;        // 마차 길이의 절반 · 나타나는 높이 · 드리프트로 안쪽을 보는 각도 (도)
    private static final Vector3f CART_PIVOT = new Vector3f(8, -2, 8);   // 바퀴 바닥 한가운데 (모델은 -X 가 앞)
    private static final NamespacedKey CART_MODEL = key("carriage");
    private static final String AIR = "rival_air", CHASE = "rival_chase", LOCK = "rival_shot";
    private static final TextColor EMBER = TextColor.color(0xFF8A3D), HOT = TextColor.color(0xFF4326), IDLE = TextColor.color(0xAAAAAA);
    private static final Particle.DustTransition SLASH = new Particle.DustTransition(Color.fromRGB(0xFFE2A8), Color.fromRGB(0xD8321A), 1.1f);
    private static final Particle.DustOptions BULLET = new Particle.DustOptions(Color.fromRGB(0xFF9A4A), 0.6f);
    private static final Particle.DustOptions BEAM = new Particle.DustOptions(Color.fromRGB(0xFF5A26), 1.4f);
    private static final SwordSwing.Motion[] MOTION = {SwordSwing.Motion.sweep(75, -75, -18), SwordSwing.Motion.sweep(-75, 75, 18), SwordSwing.Motion.thrust(),
            SwordSwing.Motion.sweep(-70, 85, 75),
            new SwordSwing.Motion(SwordSwing.Kind.GROUND, 90, -50, 45, 2, new SwordSwing.Motion(SwordSwing.Kind.GROUND, -90, 50, -45, 2, null))};
    private static final SwordSwing.Motion HEAVY = SwordSwing.Motion.sweep(100, -75, 90);          // 강화 우클릭 : 위 → 아래로 내려침
    private static final SwordSwing.Motion HEAVY_CUT = new SwordSwing.Motion(SwordSwing.Kind.SWEEP, 105, -125, 8, 5, null);     // 열이 꽉 차지 않은 우클릭 : 오른쪽 → 왼쪽으로 크게
    private static final int[] TEMPER_MOTION = {1, 2, 4, 5};             // 담금질 4타 = 찌르기를 뺀 동작
    private static final int THRUST = 3;
    private static final int ERUPT_TICKS = 22;               // 강화 우클릭의 사슬이 나왔다 들어갈 때까지 (전 : 0.5초) — 임의로 정한 값
    private static final long LAND_WAIT_MS = 600;            // 도약 뒤 땅에 닿기를 기다리는 시간 (넘으면 공중에서 침)
    private static final long KICK_MS = 250;                 // 쏜 뒤 이만큼 총열이 더 돎
    private static final int OFF_SLOT = 40;
    private static final NamespacedKey GUN_MODEL = new NamespacedKey("helios", "aurora");
    private static final NamespacedKey SWORD_MODEL = key("vesper"), HOT_MODEL = key("sol"), NO_MODEL = key("none"), TETHER = key("tether"), CHAIN = key("chain");
    private static final NamespacedKey[] CUT = {key("ember_cut_01"), key("ember_cut_03"), key("ember_cut_04"), key("ember_cut_06"), key("ember_cut_07"), key("ember_cut_09")};
    // 등 뒤 사슬 4개 (오른쪽 · 위). 0번이 앞장섬
    private static final double[][] BACK = {{1, 0.75}, {-1, 0.75}, {1, -0.15}, {-1, -0.15}};
    private static final Vector3f CHAIN_PIVOT = new Vector3f(-5.5f, 9.6f, 8), CHAIN_GRIP = new Vector3f(-10.5f, 8, 8), TETHER_PIVOT = new Vector3f(-11, 10, 8);
    private static final double CHAIN_PX = 20.6, TETHER_PX = 35;
    private static final float CHAIN_BLADE = 0.6f;
    private static final double LEAD_FAR = 2.2, FOLLOW_FAR = 1.45;     // 벨 때 사슬 끝까지 (앞장선 것 · 나머지)

    private static NamespacedKey key(String name) {
        return new NamespacedKey("eclipse", name);
    }

    private enum Mode {
        NONE,
        FLURRY,                              // 난사 (재용련 · 담금질 F)
        HANG,                                // 담금질 난사 뒤 떨어지는 중
        SHOT,                                // 차지사격 선딜
        HEAVY,                               // 차지평타 선딜
        CHAIN,                               // 체인소드 4발
        CHASE
    }

    /** 등 뒤 사슬 하나 (끝에 검). tip · dir = 지금 사슬 끝 자리와 검 방향 (눈 조금 아래에서) */
    private static final class Chain {
        ItemDisplay link, blade;
        Vector tip, dir;

        void removeBlade() {
            PackModel.remove(blade);
            blade = null;
        }

        void remove() {
            PackModel.remove(link);
            link = null;
            removeBlade();
        }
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
        Vector leapFrom, leapDir;            // 강화 우클릭 도약 (null = 안 함 · 막힘)
        double leapDist;
        long windMs = 500;                   // 우클릭 시전 시간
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
        long restUntil;                      // 마지막 타 뒤 : 평타 · 우클릭만 X
        int startAt;                         // 다음 평타가 시작할 타 (0 = 없음)
        long startUntil;
        long dashAt;
        // Q
        long temperAt, temperUntil, cutAt;
        int lastQTick = -1000, dropTick = -1000;
        // 모습
        long kickAt;
        final SwordSwing swing = new SwordSwing(new Vector3f(-6.5f, 8, 8), 0.85f, 0.85);
        boolean aiming;                      // 왼손 개틀링을 겨눈 자세로 들고 있음
        NamespacedKey shown, gunLook;        // 오른손 · 왼손에 보이는 모델
        boolean heavySwing;                  // 지금 휘두르는 것이 강화 우클릭 (사슬은 땅속으로)
        final Chain[] chains = new Chain[BACK.length];

        boolean tempered() {
            return temperUntil != 0;
        }

        boolean safe() {
            return mode == Mode.FLURRY || mode == Mode.HANG || mode == Mode.SHOT;
        }
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final Weapon sword, gatling, gatlingAim;
    private final OffhandStash offhand;
    private final List<Weapon> weapons;

    public Ability108_Rival(MinecraftCookieAbility plugin) {
        super(plugin, "rival");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        sword = new Weapon(0, "체인소드", EMBER, Material.STICK, false, null, new Vector3f(), 1f, new Quaternionf(), 0.5, 0.36, 0.5, false, 0, 0);
        gatling = new Weapon(OFF_SLOT, "개틀링", EMBER, Material.IRON_NUGGET, false, null, new Vector3f(), 1f, new Quaternionf(), 0.5, -0.25, 0.42, false, 0, 0);
        gatlingAim = new Weapon(OFF_SLOT, "개틀링", EMBER, Material.CROSSBOW, true, null, new Vector3f(), 1f, new Quaternionf(), 0.5, -0.25, 0.42, false, 0, 0);
        offhand = new OffhandStash(plugin, "rival", this::isWeaponItem);
        weapons = List.of(sword);
        SoftBurn.init(plugin);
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
    protected NamespacedKey itemModel(Weapon w) {
        return w.slot() == OFF_SLOT ? GUN_MODEL : SWORD_MODEL;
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
        x.shown = null;
        if (inStance(p)) {
            offhand.take(p, gunItem(false));
            x.aiming = false;
            x.gunLook = GUN_MODEL;
        }
        x.lastSignalTick = Bukkit.getCurrentTick();                                  // 무장할 때 누른 F 를 꾹 누르고 있어도 안 나가게
        x.signalAt = now;
        return true;
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extra(p);
        x.exitAt = System.currentTimeMillis();
        stop(p, x);
        hideModels(x);
        offhand.give(p);
        x.temperUntil = 0;
        x.count = 0;
        x.startAt = 0;
        x.fourAt = x.queueF = x.queueSword = x.deferAt = 0;
    }

    /** 왼손 개틀링. aim = 장전된 석궁 (팔을 들고 겨누는 자세가 나옴), 평소 = 총구를 아래로 늘어뜨림 */
    private ItemStack gunItem(boolean aim) {
        ItemStack it = weaponItem(aim ? gatlingAim : gatling);
        org.bukkit.inventory.meta.ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("개틀링", EMBER).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        if (aim) meta.setHideTooltip(true);                                           // 화살이 적힌 설명 X
        it.setItemMeta(meta);
        return it;
    }

    /** 서버가 갑자기 꺼졌던 경우 */
    @EventHandler
    public void onJoinOffhand(PlayerJoinEvent event) {
        offhand.onJoin(event.getPlayer());
    }

    /** 죽을 때 : 개틀링 대신 보관한 왼손 아이템 (CombatStance 의 정리보다 먼저) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeathOffhand(PlayerDeathEvent event) {
        offhand.onDeath(event);
    }

    /** 창을 연 채 F 로 개틀링을 옮기는 것 막기 */
    @EventHandler(ignoreCancelled = true)
    public void onOffhandClick(InventoryClickEvent event) {
        if (event.getClick() == ClickType.SWAP_OFFHAND && event.getWhoClicked() instanceof Player p && inStance(p)) event.setCancelled(true);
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
        Location at = muzzle(p, gatling, 0.9);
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
        w.spawnParticle(Particle.FLAME, muzzle(p, gatling, 0.9), 14, 0.08, 0.08, 0.08, 0.05);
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
        Vector from = muzzle(p, gatling, 0.9).toVector(), seg = b.clone().subtract(from);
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
        double atk = atk(p);
        SoftBurn.apply(p, e, "rival", () -> atk * BURN_RATIO.d() * bonus(extra(p)), BURN_MS.l());
    }

    /** 피해를 줄 때마다 담금질 쿨타임 −6초 (1초에 한 번, 연소 X) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealt(EntityDamageByEntityEvent event) {
        if (SoftBurn.ticking() || !(event.getDamageSource().getCausingEntity() instanceof Player p) || event.getEntity() == p) return;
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
        if (slot != 0 || Root.isDisarmed(p) || Bukkit.getCurrentTick() - x.dropTick <= 1) return;           // Q 를 누를 때 같이 오는 팔 휘두름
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
        long ready = Math.max(x.nextSword, x.restUntil);
        if (now < ready) {
            if (ready - now <= BUFFER_MS) x.queueSword = at;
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
        if (n == max) x.restUntil = now + AbilityUtil.attackInterval(p, SWORD_MS.l() + LAST_REST_MS.l());
        x.fourAt = n == 4 ? now : 0;
        int move = x.tempered() ? TEMPER_MOTION[n - 1] : n;
        double r = x.reach * (move == THRUST ? THRUST_REACH : SWORD_REACH).d();
        boolean hit = cut(p, x, r, move == THRUST ? THRUST_HALF_DEG.d() : FAN_HALF_DEG.d(), SWORD_RATIO.d(), 0);
        swing(p, x, MOTION[move - 1], r);
        if (move == THRUST) p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.5f, 1.6f);
        if (move == MOTION.length) p.getWorld().playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 0.6f, 1.3f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.1f + n * 0.1f);
        if (!hit) return;
        addFire(p, x, SWORD_FIRE.d(n - 1));
        if (x.tempered()) addHeat(p, x, TEMPER_HEAT.d(n - 1));
    }

    /** 앞쪽 부채꼴의 모두를 벰. 하나라도 맞으면 true */
    private boolean cut(Player p, Extra x, double reach, double halfDeg, double ratio, double knock) {
        return cut(p, x, reach, halfDeg, ratio, knock, Double.MAX_VALUE);
    }

    /** maxUp = 베는 면보다 위로 이만큼 (몸에서 가장 가까운 곳) 까지만. 아래쪽은 제한 X */
    private boolean cut(Player p, Extra x, double reach, double halfDeg, double ratio, double knock, double maxUp) {
        Location eye = p.getEyeLocation();
        Vector ev = eye.toVector(), look = eye.getDirection();
        double cos = Math.cos(Math.toRadians(halfDeg));
        boolean hit = false;
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(eye, reach + 3)) {
            if (e == p || !AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(ev, e) > reach) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(ev);
            boolean close = e.getBoundingBox().expand(0.4).overlaps(p.getBoundingBox());
            if (!close && to.lengthSquared() > 1e-6 && to.normalize().dot(look) < cos) continue;
            if (above(p, ev, halfDeg >= 180 ? 0 : Math.max(0, look.getY()), e) > maxUp) continue;
            if (!p.hasLineOfSight(e)) continue;
            hit = true;
            damage(p, x, e, ratio, AbilityUtil.Kind.ATTACK, knock);
        }
        return hit;
    }

    /** 베는 면에서 위로 떨어진 거리. 면은 눈을 지나고, rise (시선의 위쪽 기울기) 만큼 기울어짐. 아래를 볼 때 · 둘레 전체를 칠 때 = 수평 */
    private static double above(Player p, Vector eye, double rise, LivingEntity e) {
        double flat = Math.sqrt(1 - Math.min(1, rise * rise));
        Vector n = AbilityUtil.horizontalForward(p).normalize().multiply(-rise).setY(flat);
        BoundingBox b = e.getBoundingBox();
        double half = Math.abs(n.getX()) * b.getWidthX() / 2 + n.getY() * b.getHeight() / 2 + Math.abs(n.getZ()) * b.getWidthZ() / 2;
        return b.getCenter().subtract(eye).dot(n) - half;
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
        boolean hit = cut(p, x, r, FAN_HALF_DEG.d(), CHASE_RATIO.d(), 0.5);
        swing(p, x, MOTION[1], r);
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
        if (!weaponSlot(p) || !m.isFreshRightClick(p) || x.mode != Mode.NONE || SprintDash.isGhost(p) || Root.isDisarmed(p)) return true;
        long now = System.currentTimeMillis();
        if (now < Math.max(x.nextSword, x.restUntil)) return true;
        markAction(data(p));
        begin(x, Mode.HEAVY);
        x.hotHeavy = x.heat >= HEAT_MAX.d();
        if (x.hotHeavy) x.heat = 0;
        x.count = 0;
        x.startAt = 0;
        x.fourAt = 0;
        x.windMs = Math.max(1, AbilityUtil.attackInterval(p, HEAVY_WIND_MS.l()));
        x.until = now + x.windMs;
        SprintDash.hold(p, AIR);                                                       // 시전하는 동안 제자리 (stop 에서 풀림)
        PlayerSpeed.lock(p, LOCK);
        p.setVelocity(new Vector(0, ((Entity) p).isOnGround() ? p.getVelocity().getY() : 0, 0));
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GRINDSTONE_USE, 0.7f, x.hotHeavy ? 0.8f : 1.4f);
        x.leapDir = null;
        if (x.hotHeavy) {
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BLAZE_SHOOT, 1f, 0.6f);
            if (!Root.isRooted(p) && !p.isInsideVehicle()) startLeap(p, x);
        }
        return true;
    }

    private void tickHeavy(Player p, Extra x, long now) {
        if (x.leapDir != null) tickLeap(p, x, now);
        else if (now < x.until && !((Entity) p).isOnGround() && !p.isInsideVehicle()) p.setVelocity(new Vector());         // 공중에서도 그 자리
        if (x.hotHeavy) p.getWorld().spawnParticle(Particle.FLAME, muzzle(p, sword, 0.5), 8, 0.2, 0.3, 0.2, 0.03);
        else gather(p, x, now);
        if (now < x.until) return;
        if (x.hotHeavy && !((Entity) p).isOnGround() && !p.isInWater() && !p.isInsideVehicle() && !Root.isRooted(p) && now < x.until + LAND_WAIT_MS) {
            p.setFallDistance(0);
            p.setVelocity(new Vector(0, -1.2, 0));                                    // 땅에 닿는 순간 침
            return;
        }
        boolean hot = x.hotHeavy;
        stop(p, x);
        double r = x.reach * HEAVY_REACH.d();
        boolean hit = cut(p, x, r, hot ? 180 : HEAVY_HALF_DEG.d(), hot ? HEAVY_HOT_RATIO.d() : HEAVY_RATIO.d(), 0.5, hot ? HEAVY_HOT_UP.d() : HEAVY_UP.d());
        if (hit) addFire(p, x, HEAVY_FIRE.d());
        swing(p, x, hot ? HEAVY : HEAVY_CUT, r);
        if (hot) {
            x.heavySwing = true;
            erupt(p, r);
        }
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

    /** 94번 Q 와 같은 도약 : 바라보는 쪽 (땅에서 아래를 보면 수평) 으로 정해진 거리만큼 */
    private void startLeap(Player p, Extra x) {
        x.leapFrom = p.getLocation().toVector();
        x.leapDir = p.getEyeLocation().getDirection().normalize();
        if (((Entity) p).isOnGround() && x.leapDir.getY() < 0) x.leapDir = AbilityUtil.horizontalForward(p).normalize();
        x.leapDist = LEAP_DIST.d() + Math.floor(Math.max(0, StatBridge.getMagic(p)) / LEAP_AP.d());
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 0.7f);
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 15, 0.4, 0.1, 0.4, 0.05);
        w.spawnParticle(Particle.FLAME, p.getLocation().add(0, 0.2, 0), 20, 0.4, 0.1, 0.4, 0.08);
    }

    /** 시전 시간에 걸쳐 포물선으로. 벽에 막히면 그 자리에서 떨어짐 */
    private void tickLeap(Player p, Extra x, long now) {
        p.setFallDistance(0);
        double k = Math.min(1, 1 - (x.until - now) / (double) x.windMs);
        Vector want = x.leapFrom.clone().add(x.leapDir.clone().multiply(x.leapDist * k)).add(new Vector(0, 4 * LEAP_HEIGHT.d() * k * (1 - k), 0));
        Vector step = want.subtract(p.getLocation().toVector());
        if (step.lengthSquared() > 9) step.normalize().multiply(3);
        boolean blocked = Root.isRooted(p) || p.isInsideVehicle()
                || !AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), step.clone().setY(Math.max(0, step.getY())));
        if (blocked || k >= 1) x.leapDir = null;
        p.setVelocity(blocked ? new Vector(0, Math.min(0, p.getVelocity().getY()), 0) : step);
        if (blocked) x.until = now;
        p.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, p.getLocation().add(0, 1, 0), 6, 0.25, 0.4, 0.25, 0, SLASH);
    }

    /** 기를 모으는 검 방향 : 오른쪽 앞에 비스듬히 세웠다가 끝에 뒤로 당김 → HEAVY_CUT 의 시작 자리 */
    private static Vector windDir(Player p, Extra x, long now) {
        double k = Math.max(0, Math.min(1, 1 - (x.until - now) / (double) x.windMs)), pull = k * k * k;
        Vector ready = p.getEyeLocation().getDirection().multiply(0.8).add(AbilityUtil.horizontalRight(p).multiply(0.45)).add(new Vector(0, 0.45, 0)).normalize();
        Vector dir = ready.multiply(1 - pull).add(SwordSwing.first(p, HEAVY_CUT).multiply(pull));
        return dir.lengthSquared() < 1e-4 ? SwordSwing.first(p, HEAVY_CUT) : dir.normalize();
    }

    private static Vector windOffset(Player p, Vector dir) {
        return AbilityUtil.horizontalRight(p).multiply(0.45).add(dir.clone().multiply(0.35));
    }

    /** 불꽃이 사방에서 검날로 빨려 들어감 */
    private static void gather(Player p, Extra x, long now) {
        World w = p.getWorld();
        Vector dir = windDir(p, x, now);
        Location grip = p.getEyeLocation().subtract(0, 0.35, 0).add(windOffset(p, dir));
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 4; i++) {
            Location to = grip.clone().add(dir.clone().multiply(r.nextDouble(0.3, 1.5)));
            Vector out = new Vector(r.nextDouble(-1, 1), r.nextDouble(-1, 1), r.nextDouble(-1, 1)).multiply(0.7);
            w.spawnParticle(Particle.SMALL_FLAME, to.getX() + out.getX(), to.getY() + out.getY(), to.getZ() + out.getZ(), 0, -out.getX(), -out.getY(), -out.getZ(), 0.12);
        }
        Location tip = grip.add(dir.multiply(r.nextDouble(0.3, 1.5)));
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, tip, 1, 0.03, 0.03, 0.03, 0, SLASH);
        if (now >= x.until) w.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.6f, 1.4f);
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

    /** 마차 : 오른쪽 위에서 떨어져 땅을 찍고, 나를 한 바퀴 드리프트한 뒤 (벽 무시, 땅 높이를 따라감), 처음 바라본 쪽으로 달림. 1.25m 까지 오르고, 끝까지 가거나 벽에 막히면 폭발 */
    private void launchCart(Player p, double total) {
        World w = p.getWorld();
        Vector dir = AbilityUtil.horizontalForward(p).normalize(), right = AbilityUtil.horizontalRight(p).normalize();
        double radius = CART_LAP_RADIUS.d();
        int lap = Math.max(1, CART_LAP_TICKS.i());
        int fall = Math.max(1, CART_DROP_TICKS.i());
        Location land = p.getLocation().add(right.clone().multiply(radius));
        land.setY(floor(land, p.getLocation().getY()));
        Vector sky = right.clone().multiply(4).subtract(dir.clone().multiply(5)).setY(CART_HEIGHT);     // 오른쪽 뒤 하늘에서 비스듬히
        Location at = land.clone().add(sky);
        ItemDisplay model = PackModel.spawn(at, CART_MODEL, cartRot(sky.clone().multiply(-1), 0, right), new Vector(), CART_PIVOT, CART_SCALE, false);
        w.playSound(at, Sound.ENTITY_HORSE_ANGRY, 1f, 0.8f);
        w.playSound(at, Sound.BLOCK_BELL_USE, 1f, 1.2f);
        w.spawnParticle(Particle.FLAME, at.getX(), at.getY() + 1.5, at.getZ(), 40, 1, 0.8, 1, 0.05);
        Set<UUID> struck = new HashSet<>();
        new BukkitRunnable() {
            Location from;                   // 앞으로 달리기 시작한 내 자리 (null = 도는 중)
            double gone, side;
            int t;

            @Override
            public void run() {
                t++;
                if (!p.isOnline() || p.getWorld() != w) {
                    stop();
                    return;
                }
                boolean end = t <= fall ? drop() : from == null ? lap() : forward();
                if (t > fall && t % 3 == 1) w.playSound(at, Sound.ENTITY_HORSE_GALLOP, 1f, 1f);
                w.spawnParticle(Particle.FLAME, at.getX(), at.getY() + 0.2, at.getZ(), 6, 0.8, 0.1, 0.8, 0.02);
                if (!end) return;
                blast();
                stop();
            }

            private boolean drop() {
                double k = t / (double) fall;
                Vector to = land.toVector().add(sky.clone().multiply(1 - k * k));     // 갈수록 빠르게
                Vector face = sky.clone().multiply(-1).setY(-CART_HEIGHT * (1 - k));     // 땅에 닿을 때 수평으로
                go(to, cartRot(slip(face.setY(0).normalize(), right.clone().multiply(-1), k * CART_SLIP).setY(-0.9 * (1 - k)), 0, right), dir);
                w.spawnParticle(Particle.FLAME, at.getX(), at.getY() + 1.5, at.getZ(), 25, 0.8, 0.8, 0.8, 0.05);
                w.spawnParticle(Particle.LARGE_SMOKE, at.getX(), at.getY() + 1.5, at.getZ(), 8, 0.8, 0.8, 0.8, 0.02);
                if (t >= fall) impact();
                return false;
            }

            /** 땅을 찍음 : 폭발 · 퍼지는 불 고리 · 튀는 흙 */
            private void impact() {
                w.spawnParticle(Particle.EXPLOSION_EMITTER, at.getX(), at.getY() + 0.5, at.getZ(), 1);
                w.spawnParticle(Particle.LAVA, at.getX(), at.getY() + 0.3, at.getZ(), 20, 1.2, 0.1, 1.2, 0);
                dust(at, 90, 1.6);
                for (int i = 0; i < 48; i++) {
                    double a = 2 * Math.PI * i / 48;
                    w.spawnParticle(Particle.FLAME, at.getX() + Math.cos(a), at.getY() + 0.15, at.getZ() + Math.sin(a), 0, Math.cos(a), 0.05, Math.sin(a), 0.38);
                    if (i % 2 == 0) w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, at.getX() + Math.cos(a), at.getY() + 0.2, at.getZ() + Math.sin(a), 0, Math.cos(a), 0.1, Math.sin(a), 0.12);
                }
                w.playSound(at, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.5f, 0.7f);
                w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.7f);
                w.playSound(at, Sound.BLOCK_ANVIL_LAND, 0.6f, 0.6f);
                w.playSound(at, Sound.ENTITY_HORSE_ANGRY, 1.2f, 0.7f);
            }

            private void dust(Location c, int n, double wide) {
                org.bukkit.block.Block under = c.clone().subtract(0, 0.1, 0).getBlock();
                if (!under.isPassable()) w.spawnParticle(Particle.BLOCK, c.getX(), c.getY() + 0.15, c.getZ(), n, wide, 0.1, wide, 0.2, under.getBlockData());
            }

            /** way 에서 in 쪽으로 deg 도 돌린 방향 */
            private Vector slip(Vector way, Vector in, double deg) {
                double a = Math.toRadians(deg);
                return way.clone().multiply(Math.cos(a)).add(in.clone().multiply(Math.sin(a)));
            }

            /** 오른쪽 → 앞 → 왼쪽 → 뒤 → 오른쪽. 말 머리는 안쪽을 보고 뒷바퀴가 바깥으로 미끄러짐 */
            private boolean lap() {
                double k = Math.min(1, (t - fall) / (double) lap), a = 2 * Math.PI * k;
                Location me = p.getLocation();
                Vector out = right.clone().multiply(Math.cos(a)).add(dir.clone().multiply(Math.sin(a)));
                Location to = me.clone().add(out.clone().multiply(radius));
                double y = floor(to, me.getY());
                to.setY(at.getY() + Math.max(-0.9, Math.min(0.9, y - at.getY())));
                Vector way = right.clone().multiply(-Math.sin(a)).add(dir.clone().multiply(Math.cos(a)));
                Vector face = slip(way, out.clone().multiply(-1), CART_SLIP * Math.min(1, (1 - k) * 4));      // 마지막 1/4 바퀴에서 바로 폄
                go(to.toVector(), cartRot(face, 9 * Math.min(1, (1 - k) * 4), out), face);
                Location tail = at.clone().subtract(face.clone().multiply(2.2));
                dust(tail, 14, 0.5);
                w.spawnParticle(Particle.FLAME, tail.getX(), tail.getY() + 0.15, tail.getZ(), 0, out.getX(), 0.15, out.getZ(), 0.25);
                w.spawnParticle(Particle.CAMPFIRE_COSY_SMOKE, tail.getX(), tail.getY() + 0.2, tail.getZ(), 0, out.getX(), 0.15, out.getZ(), 0.08);
                w.spawnParticle(Particle.LAVA, tail, 1);
                if ((t - fall) % 5 == 1) w.playSound(at, Sound.BLOCK_GRINDSTONE_USE, 0.9f, 0.6f + 0.3f * (float) k);
                if (k >= 1) {
                    from = me;
                    RayTraceResult wall = w.rayTraceBlocks(me.clone().add(0, 1.3, 0), right, radius + 1, FluidCollisionMode.NEVER, true);
                    side = wall == null ? radius : Math.max(0, wall.getHitPosition().distance(me.toVector().setY(me.getY() + 1.3)) - 1);
                    Vector in = me.toVector().add(right.clone().multiply(side));
                    at.setX(in.getX());
                    at.setZ(in.getZ());
                    w.playSound(at, Sound.ENTITY_BREEZE_WIND_BURST, 1f, 0.7f);
                    w.playSound(at, Sound.ITEM_FIRECHARGE_USE, 1f, 0.7f);
                }
                return false;
            }

            /** 앞으로 8m 가는 동안 오른쪽에서 한가운데로 들어옴 */
            private boolean forward() {
                double step = Math.min(CART_SPEED.d(), CART_RANGE.d() - gone);
                if (step <= 1e-6) return true;
                double s = Math.min(1, (gone + step) / 8), off = side * (1 - s * s * (3 - 2 * s));
                Vector to = from.toVector().add(dir.clone().multiply(gone + step)).add(right.clone().multiply(off)).setY(at.getY());
                Vector way = to.clone().subtract(at.toVector());
                double len = way.length();
                way.normalize();
                if (w.rayTraceBlocks(at.clone().add(0, 1.3, 0), way, len + 1, FluidCollisionMode.NEVER, true) != null) return true;
                RayTraceResult floor = w.rayTraceBlocks(to.toLocation(w).add(0, 1.3, 0), new Vector(0, -1, 0), 2.3, FluidCollisionMode.NEVER, true);
                to.setY(floor != null ? floor.getHitPosition().getY() : at.getY() - 0.6);         // 바닥이 없으면 천천히 떨어짐
                gone += step;
                go(to, cartRot(way, 0, right), way.clone().setY(0).normalize());
                return false;
            }

            private void go(Vector to, Quaternionf rot, Vector way) {
                at.setX(to.getX());
                at.setY(to.getY());
                at.setZ(to.getZ());
                PackModel.move(model, at, rot, new Vector(), CART_PIVOT, CART_SCALE);
                run(at, way);
            }

            private void stop() {
                PackModel.remove(model);
                cancel();
            }

            private void hit(LivingEntity e, double knock) {
                struck.add(e.getUniqueId());
                damage(p, e, total, AbilityUtil.Kind.EXTRA, knock);
            }

            private void blast() {
                Location c = at.clone().add(0, 1.2, 0);
                w.spawnParticle(Particle.EXPLOSION_EMITTER, c, 1);
                w.spawnParticle(Particle.FLAME, c, 80, 1.2, 0.8, 1.2, 0.15);
                w.spawnParticle(Particle.LAVA, c, 15, 1, 0.6, 1, 0);
                w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.9f);
                w.playSound(c, Sound.ITEM_FIRECHARGE_USE, 1f, 0.6f);
                double r = CART_BLAST.d();
                for (LivingEntity e : w.getNearbyLivingEntities(c, r + 2)) {
                    if (e == p || struck.contains(e.getUniqueId()) || !AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(c.toVector(), e) > r) continue;
                    Vector to = e.getBoundingBox().getCenter().subtract(c.toVector());
                    double far = to.length();
                    if (far > 0.1 && w.rayTraceBlocks(c, to.normalize(), far, FluidCollisionMode.NEVER, true) != null) continue;
                    hit(e, 1);
                }
            }

            private void run(Location c, Vector way) {
                double half = CART_WIDTH.d() / 2;
                for (LivingEntity e : w.getNearbyLivingEntities(c, half + 5)) {
                    if (e == p || struck.contains(e.getUniqueId()) || !AbilityUtil.canHit(p, e)) continue;
                    BoundingBox b = e.getBoundingBox();
                    if (b.getMaxY() < c.getY() - 0.5 || b.getMinY() > c.getY() + 3.5) continue;
                    Vector to = b.getCenter().subtract(c.toVector()).setY(0);
                    double along = Math.abs(to.dot(way)), side = Math.abs(to.getX() * way.getZ() - to.getZ() * way.getX()), body = e.getWidth() / 2;
                    if (side > half + body || along > CART_HALF + body) continue;
                    hit(e, 1.5);
                    w.playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1f, 0.6f);
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 말 머리 (모델 -X) 가 face 쪽, out 쪽으로 lean 도 기울어짐 */
    private static Quaternionf cartRot(Vector face, double lean, Vector out) {
        return PackModel.basis(face.clone().multiply(-1), new Vector(0, 1, 0).add(out.clone().multiply(Math.tan(Math.toRadians(lean)))));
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
        x.swing.tick(p);                                                              // 이번 틱에 새로 베면 다음 틱부터 움직임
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
        tickModels(p, x, now);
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

    /** 검 휘두르기 + 참격 */
    private void swing(Player p, Extra x, SwordSwing.Motion m, double reach) {
        x.heavySwing = false;
        x.shown = NO_MODEL;
        setWeaponModel(p, 0, NO_MODEL);
        x.swing.start(p, x.tempered() ? HOT_MODEL : SWORD_MODEL, m);
        SwordSwing.effect(plugin, p, m, reach, CUT, SLASH);
    }

    /** 평소 = 손에 듦. 베는 중 · 힘을 모으는 중 = 손의 검을 숨기고 디스플레이 검 */
    private void tickModels(Player p, Extra x, long now) {
        NamespacedKey model = x.tempered() ? HOT_MODEL : SWORD_MODEL;
        boolean out = weaponSlot(p);
        if (out && !x.swing.running()) {
            if (x.mode == Mode.HEAVY) {
                Vector dir = x.hotHeavy ? SwordSwing.first(p, HEAVY) : windDir(p, x, now);
                if (!x.hotHeavy) x.swing.show(p, model, dir, AbilityUtil.horizontalRight(p).multiply(-1), windOffset(p, dir));
                else x.swing.show(p, model, dir, p.getEyeLocation().getDirection(), AbilityUtil.horizontalRight(p).multiply(0.45).add(dir.clone().multiply(0.2)));
            } else out = false;
        }
        if (!out) x.swing.stop();
        NamespacedKey hand = out ? NO_MODEL : model;
        if (!hand.equals(x.shown)) {
            x.shown = hand;
            setWeaponModel(p, 0, hand);
        }
        boolean firing = x.mode == Mode.FLURRY && x.t > HOP_TICKS || x.mode == Mode.SHOT || x.mode == Mode.CHAIN || now - x.kickAt < KICK_MS;
        NamespacedKey gun = firing ? new NamespacedKey("helios", "spin_" + Bukkit.getCurrentTick() % 6) : GUN_MODEL;
        if (offhand.holding(p) && !gun.equals(x.gunLook)) {
            if (firing != x.aiming && isWeaponItem(p.getInventory().getItemInOffHand())) {
                x.aiming = firing;
                p.getInventory().setItemInOffHand(gunItem(firing));
            }
            x.gunLook = gun;
            setWeaponModel(p, OFF_SLOT, gun);
        }
        if (x.tempered()) tickChains(p, x);
        else removeChains(x);
    }

    /**
     * 담금질 동안 등 뒤에 떠 있는 사슬 (끝에 검).
     * 벨 때 : 0번이 내 검보다 한 틱 먼저 · 더 멀리, 나머지는 한 틱씩 늦게 같은 길을 따라감. 강화 우클릭 : 검을 놓고 땅속으로
     */
    private void tickChains(Player p, Extra x) {
        Location at = p.getEyeLocation().subtract(0, 0.35, 0);
        Vector right = AbilityUtil.horizontalRight(p), fwd = AbilityUtil.horizontalForward(p), up = new Vector(0, 1, 0);
        boolean heavy = x.mode == Mode.HEAVY && x.hotHeavy || x.heavySwing && x.swing.running();
        for (int i = 0; i < BACK.length; i++) {
            Chain c = x.chains[i] == null ? x.chains[i] = new Chain() : x.chains[i];
            double r = BACK[i][0], u = BACK[i][1], sway = 0.07 * Math.sin(Bukkit.getCurrentTick() * 0.13 + i * 1.7);
            Vector from = right.clone().multiply(r * 0.15).add(up.clone().multiply(u > 0 ? 0.05 : -0.25)).subtract(fwd.clone().multiply(0.3));
            Vector a = heavy ? null : x.swing.direction(i == 0 ? 1 : -i), tip, dir;
            double quick;
            if (a != null) {
                dir = a;
                tip = a.clone().multiply(i == 0 ? LEAD_FAR : FOLLOW_FAR);
                if (i > 0) tip.add(right.clone().multiply(r * 0.25)).add(up.clone().multiply((u - 0.3) * 0.5));
                quick = 0.8;
            } else if (heavy) {
                tip = right.clone().multiply(r * 1.1).add(up.clone().multiply(-2.6)).subtract(fwd.clone().multiply(0.6));
                dir = new Vector(0, -1, 0);
                quick = 0.4;
            } else {
                tip = right.clone().multiply(r * 1.05).add(up.clone().multiply(u + sway)).subtract(fwd.clone().multiply(0.8));
                dir = right.clone().multiply(r * 0.7).add(up.clone().multiply(u > 0 ? 1 : -0.45)).subtract(fwd.clone().multiply(0.25)).normalize();
                quick = 0.35;
            }
            if (c.tip == null) {                                                      // 등에서 뻗어 나옴
                c.tip = from.clone().add(up.clone().multiply(0.1));
                c.dir = dir.clone();
            }
            c.tip.add(tip.subtract(c.tip).multiply(quick));
            c.dir.add(dir.clone().subtract(c.dir).multiply(quick));
            if (c.dir.lengthSquared() < 1e-3) c.dir = dir.clone();
            Vector way = c.tip.clone().subtract(from);
            if (way.lengthSquared() < 1e-4) way = up.clone().multiply(0.01);
            Vector3f scale = new Vector3f((float) (way.length() * 16 / CHAIN_PX), 1.2f, 1.2f);
            if (c.link != null && (!c.link.isValid() || c.link.getWorld() != p.getWorld())) c.remove();
            Quaternionf rot = PackModel.basis(way, up);
            if (c.link == null) c.link = PackModel.spawn(at, CHAIN, rot, from, CHAIN_PIVOT, scale, false);
            else PackModel.move(c.link, at, rot, from, CHAIN_PIVOT, scale);
            if (heavy) {
                c.removeBlade();
                continue;
            }
            Quaternionf hold = PackModel.basis(c.dir, a != null ? up : fwd);
            if (c.blade == null || !c.blade.isValid()) c.blade = PackModel.spawn(at, SWORD_MODEL, hold, c.tip, CHAIN_GRIP, CHAIN_BLADE, false);
            else PackModel.move(c.blade, at, hold, c.tip, CHAIN_GRIP, CHAIN_BLADE);
        }
    }

    private static void removeChains(Extra x) {
        for (int i = 0; i < x.chains.length; i++) {
            if (x.chains[i] != null) x.chains[i].remove();
            x.chains[i] = null;
        }
    }

    /** 강화 우클릭에서 솟는 사슬 하나 */
    private static final class Spike {
        Location at;
        Vector way, side;
        float size;
        int delay;
        double spin;
        ItemDisplay view;
    }

    /** 솟아오른 땅 조각 하나 */
    private static final class Rock {
        BlockDisplay view;
        Quaternionf rot;
        float size;
        int delay;
    }

    /** 강화 우클릭 : 안쪽 → 바깥쪽 차례로 굵은 사슬이 비틀리며 솟고, 땅이 깨져 들리고, 불길이 퍼짐 (모습만, 약 1.1초) */
    private void erupt(Player p, double reach) {
        World w = p.getWorld();
        Location me = p.getLocation();
        double turn = Math.toRadians(me.getYaw());
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        List<Spike> spikes = new ArrayList<>();
        List<Rock> rocks = new ArrayList<>();
        for (int ring = 0; ring < 2; ring++) {
            int n = ring == 0 ? 6 : 10;
            for (int i = 0; i < n; i++) {
                double a = turn + 2 * Math.PI * (i + ring * 0.5) / n;
                Vector out = new Vector(Math.cos(a), 0, Math.sin(a));
                Spike c = new Spike();
                c.at = me.clone().add(out.clone().multiply(reach * (ring == 0 ? 0.5 : 0.95)));
                c.at.setY(floor(c.at, me.getY()));
                c.side = new Vector(-out.getZ(), 0, out.getX());
                c.way = out.clone().multiply(ring == 0 ? 0.25 : 0.45).add(c.side.clone().multiply(i % 2 == 0 ? 0.18 : -0.18)).setY(1).normalize();
                c.size = (float) ((ring == 0 ? 1.4 : 2.0) * rnd.nextDouble(0.9, 1.15));
                c.delay = ring * 2;
                c.spin = i % 2 == 0 ? 14 : -14;
                spikes.add(c);
                org.bukkit.block.Block under = c.at.clone().subtract(0, 0.1, 0).getBlock();
                if (under.isPassable()) continue;
                w.spawnParticle(Particle.BLOCK, c.at.getX(), c.at.getY() + 0.2, c.at.getZ(), 25, 0.35, 0.25, 0.35, 0.2, under.getBlockData());
                if (ring == 0 || !under.getType().isOccluding()) continue;
                Rock r = new Rock();
                r.size = (float) rnd.nextDouble(0.7, 1.1);
                r.delay = c.delay;
                r.rot = new Quaternionf().rotateAxis((float) Math.toRadians(rnd.nextDouble(25, 45)), c.side.clone().multiply(-1).toVector3f()).rotateY((float) rnd.nextDouble(Math.PI));
                r.view = w.spawn(flat(c.at.clone().add(0, 0.6, 0)), BlockDisplay.class, b -> {
                    b.setPersistent(false);
                    b.setBlock(under.getBlockData());
                    b.setTransformation(rockPose(r, 0));
                });
                rocks.add(r);
            }
        }
        w.playSound(me, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.4f, 0.7f);
        w.playSound(me, Sound.BLOCK_CHAIN_BREAK, 1.4f, 0.5f);
        w.playSound(me, Sound.ENTITY_EVOKER_FANGS_ATTACK, 1f, 0.6f);
        w.spawnParticle(Particle.EXPLOSION, me.clone().add(0, 0.4, 0), 3, 0.8, 0.1, 0.8, 0);
        w.spawnParticle(Particle.LAVA, me.clone().add(0, 0.3, 0), 20, reach * 0.4, 0.1, reach * 0.4, 0);
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                if (t > ERUPT_TICKS + 2) {
                    for (Spike c : spikes) PackModel.remove(c.view);
                    for (Rock r : rocks) r.view.remove();
                    cancel();
                    return;
                }
                if (t < 5) {                                                          // 바닥을 따라 퍼지는 불길
                    double rad = reach * (t + 1) / 5;
                    for (int i = 0; i < 28; i++) {
                        double a = 2 * Math.PI * i / 28;
                        w.spawnParticle(Particle.FLAME, me.getX() + Math.cos(a) * rad, me.getY() + 0.15, me.getZ() + Math.sin(a) * rad, 0, Math.cos(a) * 0.5, 0.6, Math.sin(a) * 0.5, 0.12);
                    }
                }
                for (Spike c : spikes) {
                    int age = t - c.delay;
                    if (age < 0) continue;
                    double out = height(age), thick = c.size * 1.7;
                    if (age < 6) for (int i = 0; i < 3; i++)                          // 솟는 자리마다 불기둥
                        w.spawnParticle(Particle.FLAME, c.at.getX(), c.at.getY() + 0.2, c.at.getZ(), 0, c.way.getX(), c.way.getY(), c.way.getZ(), 0.18 + 0.08 * i);
                    // 디스플레이는 땅 위 1m, 모델은 땅속에서 비틀리며 올라옴
                    double spin = Math.toRadians(c.spin * Math.min(age, 8));
                    Location l = c.at.clone().add(0, 1, 0);
                    Vector off = c.way.clone().multiply(TETHER_PX * c.size / 16 * (out - 1)).add(new Vector(0, -1.1, 0));
                    Quaternionf rot = PackModel.basis(c.way, c.side.clone().rotateAroundAxis(c.way, spin));
                    Vector3f scale = new Vector3f(c.size, (float) thick, (float) thick);
                    if (c.view == null) c.view = PackModel.spawn(l, TETHER, rot, off, TETHER_PIVOT, scale, true);
                    else PackModel.move(c.view, l, rot, off, TETHER_PIVOT, scale);
                }
                for (Rock r : rocks) {
                    if (t < r.delay || !r.view.isValid()) continue;
                    r.view.setInterpolationDelay(0);
                    r.view.setInterpolationDuration(1);
                    r.view.setTransformation(rockPose(r, height(t - r.delay)));
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 0 → 1 (빠르게 솟았다가 조금 내려앉음) → 버팀 → 0 */
    private static double height(int age) {
        if (age <= 3) return 1.12 * (1 - Math.pow(1 - age / 3.0, 2));
        if (age <= 5) return 1.12 - 0.06 * (age - 3);
        if (age <= ERUPT_TICKS - 6) return 1;
        return Math.max(0, (ERUPT_TICKS - age) / 6.0);
    }

    /** 땅 조각 : 가운데를 축으로 기울어짐, up = 0 (땅속) ~ 1 */
    private static Transformation rockPose(Rock r, double up) {
        Vector3f mid = r.rot.transform(new Vector3f(r.size / -2));
        return new Transformation(mid.add(0, (float) (-0.6 - r.size * 0.8 + r.size * up), 0), new Quaternionf(r.rot), new Vector3f(r.size), new Quaternionf());
    }

    private static Location flat(Location at) {
        at.setYaw(0);
        at.setPitch(0);
        return at;
    }

    /** at 아래 땅 높이. 막힌 곳이거나 땅이 없으면 base */
    private static double floor(Location at, double base) {
        Location top = at.clone();
        top.setY(base + 1.4);
        if (!top.getBlock().isPassable()) return base;
        RayTraceResult r = at.getWorld().rayTraceBlocks(top, new Vector(0, -1, 0), 4.5, FluidCollisionMode.NEVER, true);
        return r == null ? base : r.getHitPosition().getY();
    }

    private static void hideModels(Extra x) {
        x.swing.stop();
        removeChains(x);
        x.shown = null;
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
        Extra x = extras.remove(uuid);
        if (x != null) hideModels(x);
        SoftBurn.clear(uuid, "rival");
    }
}
