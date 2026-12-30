package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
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
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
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
import org.ratta.minecraftCookieAbility.ability.PackModel;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.ShotTouch;
import org.ratta.minecraftCookieAbility.ability.SoftBurn;
import org.ratta.minecraftCookieAbility.ability.SprintDash;
import org.ratta.minecraftCookieAbility.ability.SwordSwing;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 109번 - 49호 (2026-12-26, 사용자 기획)
 *   [앉기 + F] 무장 (CombatStance, 활 · 석궁을 들고 있을 때만, 피해 = 그 활의 공격력, 9번 칸 = 끝, 풀고 0.5초 F X). 1번 칸 = 초보자용 산탄총
 *   [예비탄약] 6개까지. 평타를 맞히면 1개 (한 번 휘두를 때, 몇 명이 맞아도). 평타 · 스킬 (F · 우클릭 · 추격 · Q) 을 2초 동안 안 쓰면 초당 0.2개씩 참 (빠른 장전이면 더 빨리)
 *   [전용탄약] 6개까지. 예비탄약을 1개 쓸 때마다 (어디에 쓰든) 1개, Q 를 쓰면 바로 6개
 *       6개일 때 평타 = 휘두르는 대신 서툰 일격 (산탄총, 220% 관통 + 연소, 뒤로 밀림), 전용탄약 모두 씀. 3초 가만히 있으면 오발 (모습만)
 *   [좌클릭] 산탄총을 휘둘러 3타 : 45% 광역 (내 사거리, 앞쪽 120도, 위로는 바라보는 높이에서 1m), 0.3초 간격, 앞 타 뒤 0.6초 안에 눌러야 다음 타. 쏘는 것은 스킬만 (사용자 2026-12-29)
 *       3타 = 내려치며 예비탄약 1개를 터뜨림 (피해는 같음). 없으면 대신 박치기 (우클릭과 같은 조건 · 쿨타임. 대상이 없으면 안내만, 쿨타임이면 1타) (원작대로, 사용자 2026-12-29)
 *   (2026-12-30 우클릭 ↔ F 를 서로 바꿈, 사용자)
 *   [F] 0.6초 준비 → 회전 돌진 8m. 처음 닿은 대상에게 예비탄약을 모두 써서 1개당 40% + 나는 위로 도약.
 *       예비탄약이 없으면 지나가며 50%, 도약 X, 예비탄약 3개. 3초 (cool_ps)
 *       돌진하는 동안 둘레 1.5m 의 문 · 다락문 · 버튼 · 레버를 한 번씩 작동 (ShotTouch, 열려 있던 문은 지나간 뒤 닫음, 철문 X)
 *   회전할 때마다 배고픔 −1
 *   [공용 대시 뒤 0.3초 안 좌클릭] 추격 : 107 과 같은 돌진, 75%, 맞히면 예비탄약 1개. 8초 (cool_ab)
 *   [우클릭 꾹] 땅에서만. 12m (+ 마법 10당 1m) 슬라이드. 놓으면 그 자리에서 (끝까지 가면 저절로) = 산탄총 125% + 그 자리에 고정 + 대시 쿨타임 초기화 (사격 자세)
 *       미끄러지는 동안 몸 · 시선이 낮아지고 (크기 60%) 액션바에 남은 시간
 *       사격 자세 : 총을 화면 가운데로 + 석궁 겨누는 자세. 우클릭 (꾹 눌러도 됨) · 좌클릭 = 35% 씩 (0.35초 간격). 1발에 예비탄약 1개, 관통 + 연소 (SoftBurn, 4초, 1초마다 25%)
 *       예비탄약을 다 쓰거나 3초 동안 안 쏘면 풀림, 대시하면 바로 풀림. 다 쓰고 1초 안 좌클릭 = 박치기 (전용탄약 6개면 서툰 일격이 먼저, 못 쓰면 평타)
 *       슬라이드 중에는 1.5블록 턱까지 걸어 오름
 *       예비탄약이 없을 때 우클릭 = 박치기 : 조준점 6m 안에 대상이 있어야 회전 돌진 (6m, 50% 광역), 맞으면 예비탄약 3개. 내부 쿨타임 2초 (표시 X)
 *   회전 돌진 · 서툰 일격 뒤 1초 안의 1타 = 앞으로 1.5m 이동
 *   [Q] 화염방사기 : 3초 동안 24번, 10% 씩. 이동만 가능. 경직 · 무장해제 · 침묵이면 끊김. 쓰는 순간 전용탄약 6개.
 *       120초 (cool_ac), 피해를 줄 때마다 −3초 (1초에 한 번, 연소 X)
 */
public class Ability109_No49 extends CombatStance {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val REARM_MS = Patch.ofInt(109, "sit F", "rearm_ms", 500, "무장을 풀고 이 동안 F X");
    private static final Patch.Val SPARE_MAX = Patch.ofInt(109, "ammo", "spare_max", 6, "예비탄약 6개");
    private static final Patch.Val REGEN_WAIT_MS = Patch.ofInt(109, "ammo", "regen_wait_ms", 2000, "평타 · 스킬을 2초 동안 안 쓰면");
    private static final Patch.Val REGEN = Patch.of(109, "ammo", "regen", 0.2, "예비탄약이 초당 0.2개씩 참");
    private static final Patch.Val SPECIAL_MAX = Patch.ofInt(109, "ammo", "special_max", 6, "전용탄약 6개");
    private static final Patch.Val SPARE_GAIN = Patch.ofInt(109, "ammo", "spare_gain", 3, "예비탄약 없이 회전 = +3개 (3타 · 박치기는 누군가 맞아야)");
    private static final Patch.Val GUN_RATIO = Patch.of(109, "left", "gun_ratio", 0.45, "45%");
    private static final Patch.Val SWING_REACH = Patch.of(109, "left", "swing_reach", 1.0, "휘두르기 = 내 사거리 × 1.0");
    private static final Patch.Val SWING_HALF_DEG = Patch.of(109, "left", "swing_half_deg", 60, "앞쪽 120도 — 임의로 정한 값");
    private static final Patch.Val GUN_RANGE = Patch.of(109, "left", "gun_range", 6, "화염 산탄 · 서툰 일격 6m");
    private static final Patch.Val GUN_MS = Patch.ofInt(109, "left", "gun_ms", 300, "평타 간격 0.3초");
    private static final Patch.Val LAST_REST_MS = Patch.ofInt(109, "left", "last_rest_ms", 500, "마지막 타 뒤 다음 평타까지 0.5초 더 (검 기준)");
    private static final Patch.Val GUN_CHAIN_MS = Patch.ofInt(109, "left", "gun_chain_ms", 600, "0.6초 안에 다시 = 다음 타");
    private static final Patch.Val GUN_COST = Patch.ofInt(109, "left", "gun_cost", 1, "3타 = 예비탄약 1개 사용 (없으면 회전 돌진)");
    private static final Patch.Val HIT_GAIN = Patch.ofInt(109, "left", "hit_gain", 1, "평타를 맞히면 예비탄약 1개 — 임의로 정한 값");
    private static final Patch.Val STEP_MS = Patch.ofInt(109, "left", "step_ms", 1000, "회전 돌진 · 서툰 일격 뒤 1초 안 1타 = 앞으로 이동 — 임의로 정한 값");
    private static final Patch.Val STEP_SPEED = Patch.of(109, "left", "step_speed", 0.7, "그 이동 (약 1.5m) — 임의로 정한 값");
    private static final Patch.Val SPREAD_DEG = Patch.of(109, "left", "spread_deg", 9, "산탄이 퍼지는 각도 — 임의로 정한 값");
    private static final Patch.Val SPIN_RATIO = Patch.of(109, "spin", "spin_ratio", 0.5, "회전 돌진 50%");
    private static final Patch.Val SPIN_RANGE = Patch.of(109, "spin", "spin_range", 6, "박치기 6m — 임의로 정한 값");
    private static final Patch.Val SPIN_SPEED = Patch.of(109, "spin", "spin_speed", 1.2, "블록/틱 (초속 24m) — 임의로 정한 값");
    private static final Patch.Val SPIN_FOOD = Patch.ofInt(109, "spin", "spin_food", 1, "배고픔 −1");
    private static final Patch.Val RUSH_WIND_MS = Patch.ofInt(109, "F", "rush_wind_ms", 600, "준비 0.6초");
    private static final Patch.Val RUSH_RANGE = Patch.of(109, "F", "rush_range", 8, "F 회전 8m — 임의로 정한 값");
    private static final Patch.Val RUSH_PER = Patch.of(109, "F", "rush_per", 0.4, "예비탄약 1개당 40%");
    private static final Patch.Val RUSH_LEAP = Patch.of(109, "F", "rush_leap", 0.85, "위로 도약하는 속도 (약 4m) — 임의로 정한 값");
    private static final Patch.Val RUSH_COOLDOWN = Patch.of(109, "F", "rush_cooldown", 3, "3초마다 한 번 (cool_ps)");
    private static final Patch.Val DASH_WINDOW_MS = Patch.ofInt(109, "dash left", "dash_window_ms", 300, "대시 뒤 0.3초 안 좌클릭");
    private static final Patch.Val CHASE_RATIO = Patch.of(109, "dash left", "chase_ratio", 0.75, "75%");
    private static final Patch.Val CHASE_COOLDOWN = Patch.of(109, "dash left", "chase_cooldown", 8, "추격 쿨타임 (cool_ab)");
    private static final Patch.Val CHASE_BASE = Patch.of(109, "dash left", "chase_base", 8, "8m");
    private static final Patch.Val CHASE_AP = Patch.of(109, "dash left", "chase_ap", 5, "+ 마법 5당 1m");
    private static final Patch.Val CHASE_SPEED = Patch.of(109, "dash left", "chase_speed", 1.5, "블록/틱 (초속 30m)");
    private static final Patch.Val CHASE_DETECT = Patch.of(109, "dash left", "chase_detect", 1.2, "이 안에 대상이 있으면 멈춤");
    private static final Patch.Val CHASE_REACH = Patch.of(109, "dash left", "chase_reach", 1.0, "내 사거리 × 1.0, 앞쪽 120도");
    private static final Patch.Val MELEE_UP = Patch.of(109, "left", "melee_up", 1.0, "평타 · 추격 : 눈높이 (위를 보면 같이 기울어짐) 에서 위로 1m 까지만 — 임의로 정한 값");
    private static final Patch.Val CHASE_GAIN = Patch.ofInt(109, "dash left", "chase_gain", 1, "맞히면 예비탄약 1개");
    private static final Patch.Val STRIKE_RATIO = Patch.of(109, "left", "strike_ratio", 2.2, "전용탄약 6개 평타 = 서툰 일격 220%");
    private static final Patch.Val MISFIRE_MS = Patch.ofInt(109, "left", "misfire_ms", 3000, "3초 가만히 있으면 오발 (모습만) — 임의로 정한 값");
    private static final Patch.Val FIRST_RATIO = Patch.of(109, "right", "first_ratio", 1.25, "슬라이드 중 첫 사격 125%");
    private static final Patch.Val SHOT_RATIO = Patch.of(109, "right", "shot_ratio", 0.35, "그 뒤 사격 35%");
    private static final Patch.Val FIRE_COST = Patch.ofInt(109, "right", "fire_cost", 1, "1발 = 예비탄약 1개");
    private static final Patch.Val SHOT_MS = Patch.ofInt(109, "right", "shot_ms", 350, "사격 간격 0.35초");
    private static final Patch.Val ANCHOR_MS = Patch.ofInt(109, "right", "anchor_ms", 3000, "3초 동안 안 쏘면 풀림");
    private static final Patch.Val SLIDE_BASE = Patch.of(109, "right", "slide_base", 12, "12m 슬라이드");
    private static final Patch.Val SLIDE_AP = Patch.of(109, "right", "slide_ap", 10, "+ 마법 10당 1m");
    private static final Patch.Val SLIDE_SPEED = Patch.of(109, "right", "slide_speed", 1.0, "블록/틱 (초속 20m) — 임의로 정한 값");
    private static final Patch.Val SPIN_AFTER_MS = Patch.ofInt(109, "right", "spin_after_ms", 1000, "다 쏘고 1초 안 좌클릭 = 박치기 — 임의로 정한 값");
    private static final Patch.Val HEAD_MS = Patch.ofInt(109, "right", "head_ms", 2000, "박치기 내부 쿨타임 2초 (표시 X)");
    private static final Patch.Val HEAD_AIM = Patch.of(109, "right", "head_aim", 6, "조준점 6m 안에 대상이 있어야 — 임의로 정한 값");
    private static final Patch.Val SLIDE_STEP = Patch.of(109, "right", "slide_step", 1.5, "슬라이드 중 걸어 오르는 높이 (블록)");
    private static final Patch.Val BURN_RATIO = Patch.of(109, "right", "burn_ratio", 0.25, "연소 1초마다 25% — 임의로 정한 값 (108 과 같음)");
    private static final Patch.Val BURN_MS = Patch.ofInt(109, "right", "burn_ms", 4000, "연소 4초 — 임의로 정한 값 (108 과 같음)");
    private static final Patch.Val FLAME_RATIO = Patch.of(109, "Q", "flame_ratio", 0.10, "10%");
    private static final Patch.Val FLAME_HITS = Patch.ofInt(109, "Q", "flame_hits", 24, "24번");
    private static final Patch.Val FLAME_TICKS = Patch.ofInt(109, "Q", "flame_ticks", 60, "3초");
    private static final Patch.Val FLAME_RANGE = Patch.of(109, "Q", "flame_range", 7, "7m — 임의로 정한 값");
    private static final Patch.Val FLAME_HALF_DEG = Patch.of(109, "Q", "flame_half_deg", 20, "앞쪽 40도 — 임의로 정한 값");
    private static final Patch.Val FLAME_COOLDOWN = Patch.of(109, "Q", "flame_cooldown", 120, "쿨타임 (cool_ac)");
    private static final Patch.Val FLAME_CUT = Patch.of(109, "Q", "flame_cut", 3, "피해를 줄 때마다 −3초 (1초에 한 번)");
    // ===== 여기까지 =====
    private static final int REPEAT_TICKS = 2;
    private static final long BUFFER_MS = 150;
    private static final double SPIN_SIZE = 0.8;             // 회전 돌진에 닿는 폭 (몸에서) — 임의로 정한 값
    // 산탄총 (리소스팩 rosette, tools/rosette_rp.py) : 총구 +X, 손잡이를 손 자리에
    private static final Vector3f GUN_GRIP = new Vector3f(-2.2f, 7.2f, 8);
    private static final float GUN_SIZE = 0.55f;             // 약 1.6m — 임의로 정한 값
    private static final double MUZZLE = 1.12;               // 손잡이 → 총구
    private static final NamespacedKey GUN_MODEL = new NamespacedKey("rosette", "briar");
    private static final NamespacedKey[] PUMP = {new NamespacedKey("rosette", "pump_03"), new NamespacedKey("rosette", "pump_05"),
            new NamespacedKey("rosette", "pump_07"), new NamespacedKey("rosette", "pump_09"), new NamespacedKey("rosette", "pump_11")};
    // 평타 : 오른쪽 → 왼쪽, 왼쪽 → 오른쪽, 위 → 아래로 내려침 — 임의로 정한 값
    private static final SwordSwing.Motion[] SWING = {SwordSwing.Motion.sweep(75, -75, -12), SwordSwing.Motion.sweep(-75, 75, 12), SwordSwing.Motion.sweep(95, -60, 90)};
    // 이펙트는 모두 핑크색 (사용자 2026-12-30). 참격 · Q 불길 그림 = 리소스팩 v69 (tools/no49_pink_rp.py)
    private static final NamespacedKey[] CUT = {new NamespacedKey("no49", "cut_01"), new NamespacedKey("no49", "cut_03"), new NamespacedKey("no49", "cut_04"),
            new NamespacedKey("no49", "cut_06"), new NamespacedKey("no49", "cut_07"), new NamespacedKey("no49", "cut_09")};
    private static final Particle.DustTransition TRAIL = new Particle.DustTransition(Color.fromRGB(0xFFD0E6), Color.fromRGB(0xFF4F9A), 1f);
    private static final Particle.DustTransition SPARK = new Particle.DustTransition(Color.fromRGB(0xFFB3D6), Color.fromRGB(0xFF3D8E), 1f);      // 불꽃 · 불똥
    private static final Particle.DustTransition BLOOM = new Particle.DustTransition(Color.fromRGB(0xFFF0F7), Color.fromRGB(0xFF6FB0), 2.4f);    // 폭발
    private static final Particle.DustTransition HAZE = new Particle.DustTransition(Color.fromRGB(0xFFE1EE), Color.fromRGB(0xE8A9C6), 1.2f);     // 연기
    // Q 화염방사기 = 홍련 (리소스팩 cinder, 사용자 제공, tools/cinder_rp.py) : 총구 +X. 불길은 따로 그려서 길이를 늘림
    private static final NamespacedKey FLAMER_MODEL = new NamespacedKey("cinder", "solstice"), JET_MODEL = new NamespacedKey("cinder", "flame");
    private static final Vector3f FLAMER_GRIP = new Vector3f(9, 10, 8), JET_ROOT = new Vector3f(-12, 8, 8);
    private static final float FLAMER_SIZE = 0.6f;           // 약 1.5m — 임의로 정한 값
    private static final Vector3f FLAMER_TIP = new Vector3f(21, 2.6f, 0).mul(FLAMER_SIZE / 16);   // 손잡이 → 총구
    private static final float JET_LENGTH = 2.5f, JET_WIDE = 2f;       // 불길 모델의 원래 길이 (m) / 굵기 배율 — 임의로 정한 값
    private static final int JET_GROW = 5;                   // 불길이 다 뻗을 때까지 (틱) — 임의로 정한 값
    private static final double AIM_SIZE = 0.3;             // 조준 여유 — 임의로 정한 값
    private static final NamespacedKey STEP_KEY = new NamespacedKey("no49", "slide_step");
    private static final double LOW = -0.4;                  // 슬라이드 중 몸 크기 −40% (시선이 약 0.65m 내려감) — 임의로 정한 값
    private static final double AIM_DOWN = 0.22;             // 사격 자세 : 총을 화면 가운데로, 눈 아래 — 임의로 정한 값
    private static final NamespacedKey LOW_KEY = new NamespacedKey("no49", "slide_low");
    private static final int SLIDE_CELLS = 10;
    private static final double TOUCH_SIZE = 1.5;            // F 돌진 중 문 · 버튼이 작동하는 둘레 — 임의로 정한 값
    private static final String MOVE = "no49_move", LOCK = "no49_anchor", CHASE = "no49_chase";
    private static final TextColor SHELL = TextColor.color(0xFFA6CF), HOT = TextColor.color(0xFF4F9A), IDLE = TextColor.color(0xAAAAAA);
    private static final Particle.DustOptions PELLET = new Particle.DustOptions(Color.fromRGB(0xFFB3D6), 0.6f);
    private static final Particle.DustOptions EMBER = new Particle.DustOptions(Color.fromRGB(0xFF5FA5), 0.8f);

    private enum Mode {NONE, WIND, SPIN, CHASE, FLAME, SLIDE, ANCHOR}

    private static final class Extra {
        double reach = 3;
        long exitAt;
        double spare = -1;                   // −1 = 아직 안 정함 (꽉 채움)
        long skillAt, regenAt, headAt;       // 마지막으로 평타 · 스킬을 쓴 시각 / 예비탄약을 채운 시각 / 박치기한 시각
        int special;                         // 전용탄약
        int lastFTick = -1000, pendF;        // F 를 새로 눌렀는지
        boolean drawn;                       // 슬라이드 중 우클릭을 꾹 누르는 것이 (아이템 사용) 서버에 잡힘
        long lastFAt;
        long firedAt;                        // 사격 자세에서 마지막으로 쏜 시각
        int brake;                           // 사격 자세 : 미끄러지던 힘을 없애는 남은 틱
        long stepUntil, misfireAt;
        Mode mode = Mode.NONE;
        int count;                           // 마지막으로 친 타
        long lastShot, nextShot, queueLeft, kickAt;
        long restUntil;                      // 3타 뒤 : 평타만 X (F · 우클릭 · 추격은 됨)
        long spinUntil;                      // 이때까지 좌클릭 = 회전 돌진 (사격 자세에서 다 쏜 뒤)
        long until;                          // 준비가 끝나는 시각
        Vector dir;
        double left, total;                  // 남은 거리 / 슬라이드 전체 거리
        boolean posed;                       // 손에 장전된 석궁 (겨누는 자세)
        int wait;
        boolean needHit;                     // 맞혀야 예비탄약 3개 (3타 · 박치기)
        boolean rush;                        // F 회전 + 예비탄약 있음 = 처음 닿은 대상에게 터뜨림
        final Set<UUID> struck = new HashSet<>();
        final Set<org.bukkit.block.Block> touched = new HashSet<>(), closeLater = new HashSet<>();     // F 돌진 중 건드린 문 · 버튼
        AfterImage trail;
        ItemDisplay view;                    // 손에 든 산탄총
        NamespacedKey look;
        ItemDisplay jet;                     // Q 의 불길
        final SwordSwing swing = new SwordSwing(GUN_GRIP, GUN_SIZE, 0.7);       // 평타로 휘두르는 동안의 총
        long dashAt, cutAt;
        int lastQTick = -1000, dropTick = -1000;
        int flameTick;
        double flameAcc;
        int airSafe;                         // 도약한 뒤 땅에 닿을 때까지 낙하 피해 X (틱, 0 = 아님)
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final Weapon gun, aimed;
    private final List<Weapon> weapons;

    public Ability109_No49(MinecraftCookieAbility plugin) {
        super(plugin, "no49");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        SoftBurn.init(plugin);
        gun = new Weapon(0, "초보자용 산탄총", SHELL, Material.STICK, false, null,
                new Vector3f(), 1f, CubeModel.X_TO_Z, 0.55, 0.36, 0.36, false, 0, 0);
        aimed = new Weapon(0, "초보자용 산탄총", SHELL, Material.CROSSBOW, true, null,
                new Vector3f(), 1f, CubeModel.X_TO_Z, 0.55, 0, AIM_DOWN, false, 0, 0);
        weapons = List.of(gun);
    }

    @Override
    public int id() {
        return 109;
    }

    @Override
    public String name() {
        return "49호";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 1;                            // 탄약 대신 예비탄약
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    /** 산탄총 = 활처럼 우클릭을 꾹 누르는 아이템 (놓은 순간을 바로 알려고). 실제로 당겨지는 것은 슬라이드 중에만 */
    @Override
    protected boolean drawable(Weapon w) {
        return w == gun;
    }

    @Override
    protected boolean allowItemUse(Player p, int slot) {
        Extra x = extras.get(p.getUniqueId());
        return slot == 0 && x != null && x.mode == Mode.SLIDE;
    }

    @Override
    protected double stanceAttack(Player p) {
        return StatBridge.getBowAttack(p);
    }

    private Extra extra(Player p) {
        Extra x = extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
        if (x.spare < 0) x.spare = SPARE_MAX.i();
        return x;
    }

    private static void pink(World w, Location at, int n, double dx, double dy, double dz, Particle.DustTransition color) {
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, n, dx, dy, dz, 0, color);
    }

    private AbilityManager m() {
        return plugin.getAbilityManager();
    }

    private static int spare(Extra x) {
        return (int) Math.floor(x.spare + 1e-6);
    }

    private static void load(Extra x, int n) {
        x.spare = Math.min(SPARE_MAX.i(), x.spare + n);
    }

    /** 예비탄약을 씀 → 쓴 만큼 전용탄약 */
    private static void spend(Extra x, int n) {
        x.spare -= n;
        x.special = Math.min(SPECIAL_MAX.i(), x.special + n);
    }

    private static void gain(Player p, Extra x, int n) {
        load(x, n);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.9f, 1.3f);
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
        if (inStance(p)) {
            keyF(p, data(p), x);
            return true;
        }
        long now = System.currentTimeMillis();
        if (now - x.exitAt < REARM_MS.l()) return true;
        if (!AbilityUtil.isUtilCombo(p)) return false;
        Material t = p.getInventory().getItemInMainHand().getType();
        if (t != Material.BOW && t != Material.CROSSBOW) {
            m.flashError(p, "활이나 석궁을 들고 쓸 수 있습니다");
            return true;
        }
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        x.reach = reach == null ? 3 : reach.getValue();                              // 무장하면 0 이 되므로 먼저
        super.onSwapHand(p, m);
        x.lastFAt = now;                                                              // 무장할 때 누른 F 를 꾹 누르고 있어도 F 가 안 나가게
        x.lastFTick = Bukkit.getCurrentTick();
        x.pendF = 0;
        x.count = 0;
        return true;
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extra(p);
        x.exitAt = System.currentTimeMillis();
        stop(p, x);
        x.count = 0;
        x.queueLeft = 0;
        x.spinUntil = 0;
        x.pendF = 0;
        x.misfireAt = 0;
        x.airSafe = 0;
        hideGun(x);
        x.swing.stop();
        x.posed = false;                                                              // 아이템은 핫바를 되돌릴 때 사라짐
    }

    /** 하던 동작 끝 */
    private static void stop(Player p, Extra x) {
        if (x.mode == Mode.SPIN && p.isRiptiding()) p.startRiptideAttack(1, 0f, new ItemStack(Material.TRIDENT));   // 회전을 바로 끝냄
        if (x.mode == Mode.CHASE) {
            SprintDash.release(p, CHASE);
            Unstoppable.release(p, CHASE);
            p.setVelocity(new Vector());
        }
        if (x.mode == Mode.ANCHOR) {
            SprintDash.unanchor(p);
            PlayerSpeed.clear(p, LOCK);
        }
        if (x.mode == Mode.SLIDE) crouch(p, false);
        x.closeLater.forEach(ShotTouch::touch);                                       // 열려 있던 문은 지나간 뒤에
        x.closeLater.clear();
        x.touched.clear();
        SprintDash.release(p, MOVE);
        p.setFallDistance(0);
        x.mode = Mode.NONE;
        x.trail = null;
    }

    private static void begin(Extra x, Mode mode) {
        x.mode = mode;
        x.queueLeft = 0;
        x.misfireAt = 0;
        x.swing.stop();
    }

    // =========================================================================
    // 좌클릭 : 휘두르기 3타 · 추격
    // =========================================================================

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        boolean ok = slot == 0 && !Root.isDisarmed(p) && Bukkit.getCurrentTick() - x.dropTick > 1;    // Q 를 누를 때 같이 오는 팔 휘두름 X
        if (ok && x.mode == Mode.SLIDE) startAnchor(p, d, x);
        else if (ok && x.mode == Mode.ANCHOR) shoot(p, d, x);
        if (!ok || x.mode != Mode.NONE) return;
        press(p, d, x, System.currentTimeMillis());
    }

    /** at = 누른 시각 */
    private void press(Player p, Data d, Extra x, long at) {
        x.queueLeft = 0;
        long now = System.currentTimeMillis();
        if (at - x.dashAt <= DASH_WINDOW_MS.l() && m().isReady(p, Cool.AB) && !Root.isRooted(p) && !Root.isStaggered(p)) {
            if (SprintDash.isGhost(p)) x.queueLeft = at;                              // 대시가 끝난 바로 뒤에
            else startChase(p, d, x);
            return;
        }
        boolean strike = x.special >= SPECIAL_MAX.i();                                 // 전용탄약 6개 = 평타 대신 산탄총
        if (!strike && at <= x.spinUntil) {                                                       // 사격 자세에서 다 쏜 뒤 (후딜과 상관없이)
            if (!Root.isRooted(p) && !SprintDash.isGhost(p) && headReady(x, now) && aimed(p)) {   // 못 쓰면 평타
                headbutt(p, d, x, now);
                return;
            }
        }
        long ready = Math.max(x.restUntil, x.lastShot + AbilityUtil.attackInterval(p, GUN_MS.l()));
        if (now < ready) {
            if (ready - now <= BUFFER_MS) x.queueLeft = at;
            return;
        }
        int n = x.count > 0 && x.count < 3 && at - x.lastShot < GUN_CHAIN_MS.l() ? x.count + 1 : 1;
        if (!strike && n == 3 && spare(x) < GUN_COST.i()) {                            // 예비탄약 없음 : 3타 대신 박치기 (조건은 우클릭과 같음)
            if (Root.isRooted(p) || SprintDash.isGhost(p)) return;
            if (!headReady(x, now)) n = 1;                                            // 내부 쿨타임 : 알리지 않고 1타부터
            else if (aimed(p)) {
                headbutt(p, d, x, now);
                return;
            } else {
                x.count = 0;                                                          // 다음 클릭은 1타부터
                m().flashError(p, "알프! 누구한테 박아야 할지 모르겠어요!");
                return;
            }
        }
        x.skillAt = now;                                                              // 평타를 쳐도 2초 동안 예비탄약이 안 참
        if (strike) {
            strike(p, d, x, now);
            return;
        }
        markAction(d);
        x.misfireAt = 0;
        x.count = n;
        x.lastShot = now;
        if (n == 3) {
            spend(x, GUN_COST.i());
            x.restUntil = now + AbilityUtil.attackInterval(p, GUN_MS.l() + LAST_REST_MS.l());
        }
        smash(p, x, n);
        if (n == 1 && at <= x.stepUntil && !Root.isRooted(p) && !SprintDash.isGhost(p) && !p.isInsideVehicle())
            p.setVelocity(AbilityUtil.horizontalForward(p).normalize().multiply(STEP_SPEED.d()).setY(p.getVelocity().getY()));
        x.stepUntil = 0;
    }

    /** 산탄총을 휘둘러 앞쪽 모두를 침. 3타는 내려치는 곳에서 예비탄약이 터지는 모습 */
    private void smash(Player p, Extra x, int n) {
        double r = x.reach * SWING_REACH.d();
        List<LivingEntity> hits = fan(p, r, SWING_HALF_DEG.d(), MELEE_UP.d());
        World w = p.getWorld();
        for (LivingEntity e : hits) {
            damage(p, e, GUN_RATIO.d(), AbilityUtil.Kind.ATTACK, 0.3);
            pink(w, e.getLocation().add(0, e.getHeight() / 2, 0), 8, 0.25, 0.35, 0.25, SPARK);      // 불꽃은 모습만 (연소는 사격만)
        }
        if (!hits.isEmpty()) load(x, HIT_GAIN.i());                                   // 맞혔을 때만 예비탄약
        AbilityUtil.useWear(p, null);
        hideGun(x);
        x.swing.start(p, GUN_MODEL, SWING[n - 1]);
        SwordSwing.effect(plugin, p, SWING[n - 1], r, CUT, TRAIL);
        w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, n == 3 ? 0.6f : 0.8f);
        if (!hits.isEmpty()) w.playSound(p.getLocation(), Sound.ITEM_MACE_SMASH_AIR, 0.7f, n == 3 ? 0.8f : 1.1f);
        if (n < 3) return;
        Location at = hits.isEmpty() ? p.getEyeLocation().subtract(0, 0.5, 0).add(p.getEyeLocation().getDirection().multiply(r * 0.6))
                : hits.get(0).getLocation().add(0, hits.get(0).getHeight() / 2, 0);
        pink(w, at, 14, 0.35, 0.35, 0.35, BLOOM);
        pink(w, at, 20, 0.3, 0.3, 0.3, SPARK);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.6f, 1.4f);
    }

    private static boolean headReady(Extra x, long now) {
        return now - x.headAt >= HEAD_MS.l();
    }

    /** 조준점에 박치기할 대상이 있는지 (벽 뒤 X) */
    private static boolean aimed(Player p) {
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.getWorld().rayTrace(eye, eye.getDirection(), HEAD_AIM.d(), FluidCollisionMode.NEVER, true, AIM_SIZE,
                e -> e != p && e instanceof LivingEntity le && AbilityUtil.canHit(p, le));
        return hit != null && hit.getHitEntity() != null;
    }

    /** 박치기 = 예비탄약이 없을 때 3타 · F, 사격 자세에서 다 쏜 뒤 좌클릭 */
    private void headbutt(Player p, Data d, Extra x, long now) {
        x.headAt = x.skillAt = now;
        m().clearFlash(p);
        comboSpin(p, d, x, now);
    }

    /** 박치기의 회전 돌진 */
    private void comboSpin(Player p, Data d, Extra x, long now) {
        x.spinUntil = 0;
        x.count = 0;
        x.lastShot = now;
        x.restUntil = 0;                                                              // 끝나면 바로 1타 (앞으로 이동)
        startSpin(p, d, x, SPIN_RANGE.d(), false);
        x.needHit = true;
    }

    /** 화염 산탄 (사격 자세 · 서툰 일격) : 알마다 관통하지만 한 대상에게는 한 번만 (몇 알을 맞아도 같은 피해) + 연소 */
    private void blast(Player p, Extra x, double ratio) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector a = eye.toVector(), look = eye.getDirection().normalize();
        Vector side = AbilityUtil.horizontalRight(p), up = side.clone().crossProduct(look).normalize();
        int pellets = AbilityUtil.multishot(p) ? 11 : 9;                              // 다중 발사 : 산탄 +2
        Set<LivingEntity> hits = new HashSet<>();
        Vector from = muzzle(p, gun, MUZZLE).toVector();
        for (int i = 0; i < pellets; i++) {
            double r = i == 0 ? 0 : Math.tan(Math.toRadians(i % 2 == 0 ? SPREAD_DEG.d() : SPREAD_DEG.d() / 2)), t = Math.PI * 2 * i / (pellets - 1);
            Vector dir = look.clone().add(side.clone().multiply(Math.cos(t) * r)).add(up.clone().multiply(Math.sin(t) * r)).normalize();
            RayTraceResult block = w.rayTraceBlocks(eye, dir, GUN_RANGE.d(), FluidCollisionMode.NEVER, true);
            Vector b = block != null ? block.getHitPosition() : a.clone().add(dir.multiply(GUN_RANGE.d()));
            for (LivingEntity e : near(p, a, b, 0.2)) hits.add(e);
            Vector seg = b.clone().subtract(from);
            for (double k = 0.15; k < 1; k += 0.17) {
                Vector q = from.clone().add(seg.clone().multiply(k));
                pink(w, new Location(w, q.getX(), q.getY(), q.getZ()), 1, 0.03, 0.03, 0.03, SPARK);
            }
        }
        pink(w, new Location(w, from.getX(), from.getY(), from.getZ()), 8, 0.05, 0.05, 0.05, HAZE);
        x.kickAt = System.currentTimeMillis();
        AbilityUtil.useWear(p, null);
        List<LivingEntity> order = new ArrayList<>(hits);
        order.sort(Comparator.comparingDouble(e -> AbilityUtil.distanceToBody(a, e)));
        int n = 0;
        for (LivingEntity e : order) {
            try (var kind = DamageLook.special(p)) {
                damage(p, e, ratio * AbilityUtil.pierceStack(p, n++), AbilityUtil.Kind.HITSCAN, 0.3);     // 관통 인챈트 : 뚫을 때마다 +10%
            }
            pink(w, e.getLocation().add(0, e.getHeight() / 2, 0), 6, 0.2, 0.3, 0.2, SPARK);
            double atk = atk(p);
            SoftBurn.apply(p, e, "no49", () -> atk * BURN_RATIO.d(), BURN_MS.l(), SPARK);
        }
    }

    private static List<LivingEntity> near(Player p, Vector a, Vector b, double size) {
        List<LivingEntity> out = new ArrayList<>();
        for (Entity o : p.getWorld().getNearbyEntities(BoundingBox.of(a, b).expand(size + 2))) {
            if (o != p && o instanceof LivingEntity e && AbilityUtil.canHit(p, e) && AbilityUtil.distanceToSegment(a, b, e) <= size) out.add(e);
        }
        return out;
    }

    private void damage(Player p, LivingEntity e, double ratio, AbilityUtil.Kind kind, double knock) {
        double total = atk(p) * ratio;
        e.setNoDamageTicks(0);
        AbilityUtil.noRangedCount(() -> AbilityUtil.withKnockback(knock, () -> AbilityUtil.abilityDamage(e, total, p, kind)));
    }

    // =========================================================================
    // 우클릭 꾹 : 슬라이드 → 놓으면 사격 자세
    // =========================================================================

    /** F = 회전 돌진. 꾹 누르면 신호가 1~2틱마다 이어짐 (첫 반복은 0.25~1초 뒤) → 앞 F 뒤 1.1초 안의 새 신호는 0.15초쯤 기다려 새로 누른 것인지 확인 */
    private void keyF(Player p, Data d, Extra x) {
        long now = System.currentTimeMillis();
        int tick = Bukkit.getCurrentTick();
        boolean held = tick - x.lastFTick <= REPEAT_TICKS, soon = now - x.lastFAt < 1100;
        x.lastFTick = tick;
        x.lastFAt = now;
        x.pendF = 0;
        if (held || x.mode != Mode.NONE) return;
        if (soon) x.pendF = tick + REPEAT_TICKS + 1;
        else startWind(p, d, x);
    }

    /** 우클릭 = 슬라이드 (사격 자세에서는 사격, 꾹 눌러도 됨) */
    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        if (!inStance(p)) return false;
        Extra x = extra(p);
        Data d = data(p);
        if (x.mode == Mode.ANCHOR) {
            if (weaponSlot(p) && !Root.isDisarmed(p)) shoot(p, d, x);
        } else if (m.isFreshRightClick(p)) tapSlide(p, d, x);
        return true;
    }

    private void tapSlide(Player p, Data d, Extra x) {
        if (!weaponSlot(p) || x.mode != Mode.NONE || SprintDash.isGhost(p)) return;
        long now = System.currentTimeMillis();
        if (now < x.lastShot + AbilityUtil.attackInterval(p, GUN_MS.l())) return;
        if (AbilityUtil.isSilenced(p) || Root.isDisarmed(p) || Root.isStaggered(p) || Root.isRooted(p) || p.isInsideVehicle()) return;
        if (!((Entity) p).isOnGround()) {
            m().flashError(p, "땅에서만 쓸 수 있습니다");
            return;
        }
        if (spare(x) >= FIRE_COST.i()) startSlide(p, d, x);
        else if (!headReady(x, now)) return;                                          // 내부 쿨타임은 알리지 않음
        else if (aimed(p)) headbutt(p, d, x, now);
        else m().flashError(p, "알프! 머리박치기해서 기절시킬 사람이 없어요!");
    }

    private void startSlide(Player p, Data d, Extra x) {
        markAction(d);
        begin(x, Mode.SLIDE);
        x.drawn = false;
        m().clearFlash(p);                                                            // "알프! ..." 가 남은 시간을 가리지 않게
        x.count = 0;
        x.spinUntil = 0;
        x.dir = AbilityUtil.horizontalForward(p).normalize();
        x.left = x.total = SLIDE_BASE.d() + Math.floor(StatBridge.getMagic(p) / SLIDE_AP.d());
        SprintDash.hold(p, MOVE);
        crouch(p, true);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_SLIDE, 0.8f, 1.3f);
    }

    /** 슬라이드 중 : 1.5블록 턱까지 걸어 오름 (이미 더 높으면 그대로) + 몸을 낮춤 */
    private static void crouch(Player p, boolean on) {
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT), size = p.getAttribute(Attribute.SCALE);
        if (step != null) {
            step.removeModifier(STEP_KEY);
            double add = SLIDE_STEP.d() - step.getValue();
            if (on && add > 0) step.addTransientModifier(new AttributeModifier(STEP_KEY, add, AttributeModifier.Operation.ADD_NUMBER));
        }
        if (size != null) {
            size.removeModifier(LOW_KEY);
            if (on) size.addTransientModifier(new AttributeModifier(LOW_KEY, LOW, AttributeModifier.Operation.ADD_SCALAR));
        }
    }

    /** 사격 자세 동안만 장전된 석궁을 들려서 겨누는 자세로 (이름이 화면에 뜨지 않게 빈 이름) */
    private void pose(Player p, Extra x) {
        boolean on = x.mode == Mode.ANCHOR;
        if (on == x.posed) return;
        x.posed = on;
        if (!on) {
            setWeaponItem(p, gun);
            return;
        }
        ItemStack it = weaponItem(aimed);
        org.bukkit.inventory.meta.ItemMeta meta = it.getItemMeta();
        meta.customName(Component.empty());
        meta.setHideTooltip(true);                                                    // 화살이 적힌 설명 X
        it.setItemMeta(meta);
        p.getInventory().setItem(0, it);
    }

    /** 사격 자세 = 총을 화면 가운데로 */
    @Override
    protected Location heldLocation(Player p, Weapon w, Data d, boolean forOwner) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.mode != Mode.ANCHOR) return super.heldLocation(p, w, d, forOwner);
        return super.heldLocation(p, new Weapon(w.slot(), w.name(), w.color(), w.icon(), false, w.model(), w.pivotPx(), w.scale(), w.modelFix(),
                w.forward(), 0, AIM_DOWN, false, 0, 0), d, forOwner);
    }

    private boolean broken(Player p) {
        return !weaponSlot(p) || AbilityUtil.isSilenced(p) || Root.isDisarmed(p) || Root.isStaggered(p);
    }

    private void tickSlide(Player p, Data d, Extra x) {
        if (broken(p) || Root.isRooted(p) || p.isInsideVehicle()) {
            stop(p, x);
            p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));     // 더 밀려나지 않게
            return;
        }
        // 끝까지 가거나 우클릭을 놓으면 그 자리에서 첫 사격. 산탄총이 활처럼 '사용 중' 이라 놓은 것을 바로 앎 (사용이 안 잡혔으면 우클릭 신호로)
        boolean using = p.hasActiveItem();
        if (using) x.drawn = true;
        if (x.left <= 1e-6 || !using && (x.drawn || !m().isHoldingRightClick(p))) {
            startAnchor(p, d, x);
            return;
        }
        double step = Math.min(SLIDE_SPEED.d(), x.left);
        x.left -= step;
        p.setVelocity(x.dir.clone().multiply(step).setY(Math.min(-0.1, p.getVelocity().getY())));   // 바닥에 붙어서 (떠 있으면 턱을 못 오름)
        World w = p.getWorld();
        Location at = p.getLocation().add(0, 0.1, 0);
        pink(w, at, 3, 0.2, 0.05, 0.2, HAZE);
        var ground = p.getLocation().subtract(0, 0.3, 0).getBlock();
        if (!ground.isEmpty() && !ground.isLiquid()) w.spawnParticle(Particle.BLOCK, at, 8, 0.25, 0.05, 0.25, 0, ground.getBlockData());   // 바닥이 긁힘
        pink(w, at, 2, 0.2, 0.02, 0.2, SPARK);
    }

    /** 슬라이드 중 좌클릭 · 끝까지 감 : 첫 사격 + 그 자리에 고정 + 대시 쿨타임 초기화 */
    private void startAnchor(Player p, Data d, Extra x) {
        crouch(p, false);
        begin(x, Mode.ANCHOR);
        SprintDash.release(p, MOVE);
        PlayerSpeed.lock(p, LOCK);
        SprintDash.anchor(p, () -> stop(p, x));                                       // 대시하면 바로 풀림
        SprintDash.resetCooldown(p);
        x.brake = 3;
        shell(p, d, x, FIRST_RATIO.d());
    }

    /** 사격 자세에서 우클릭 · 좌클릭 */
    private void shoot(Player p, Data d, Extra x) {
        long now = System.currentTimeMillis();
        if (now + 25 >= x.nextShot) shell(p, d, x, SHOT_RATIO.d());                   // 틱 (0.05초) 단위로 반올림
        else if (x.nextShot - now <= BUFFER_MS) x.queueLeft = now;
    }

    private void tickAnchor(Player p, Data d, Extra x, long now) {
        if (broken(p) || p.isInsideVehicle() || now - x.firedAt >= ANCHOR_MS.l()) {
            stop(p, x);
            return;
        }
        if (x.brake > 0) {
            x.brake--;
            p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        }
        if (x.queueLeft > 0 && now + 25 >= x.nextShot) shell(p, d, x, SHOT_RATIO.d());
    }

    private void shell(Player p, Data d, Extra x, double ratio) {
        long now = System.currentTimeMillis();
        markAction(d);
        x.queueLeft = 0;
        spend(x, FIRE_COST.i());
        x.firedAt = x.lastShot = now;
        x.nextShot = now + AbilityUtil.attackInterval(p, SHOT_MS.l());
        blast(p, x, ratio);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 0.7f, 1.1f);
        w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.9f, 0.6f);
        if (spare(x) >= FIRE_COST.i()) return;
        stop(p, x);                                                                   // 예비탄약을 다 씀
        x.spinUntil = now + SPIN_AFTER_MS.l();
    }

    /** 서툰 일격 : 전용탄약 6개일 때의 평타 */
    private void strike(Player p, Data d, Extra x, long now) {
        markAction(d);
        x.special = 0;
        x.count = 0;
        x.spinUntil = 0;
        blast(p, x, STRIKE_RATIO.d());
        x.lastShot = now;
        x.stepUntil = now + STEP_MS.l();
        x.misfireAt = now + MISFIRE_MS.l();
        World w = p.getWorld();
        if (!Root.isRooted(p)) p.setVelocity(AbilityUtil.horizontalForward(p).normalize().multiply(-0.5).setY(0.2));     // 서툴러서 뒤로 밀림
        pink(w, muzzle(p, gun, MUZZLE), 14, 0.35, 0.35, 0.35, BLOOM);
        w.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.9f);
        w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.5f);
    }

    /** 서툰 일격 뒤 가만히 있으면 총이 오발 (모습만, 피해 X) */
    private void misfire(Player p, Extra x) {
        x.misfireAt = 0;
        x.kickAt = System.currentTimeMillis();
        World w = p.getWorld();
        pink(w, muzzle(p, gun, MUZZLE), 15, 0.1, 0.1, 0.1, HAZE);
        w.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.8f, 1.4f);
    }

    // =========================================================================
    // F · 박치기 : 삼지창 회전 돌진
    // =========================================================================

    private void startWind(Player p, Data d, Extra x) {
        AbilityManager m = m();
        if (!weaponSlot(p) || x.mode != Mode.NONE || SprintDash.isGhost(p) || Root.isDisarmed(p) || AbilityUtil.isSilenced(p)) return;
        if (!m.isReady(p, Cool.PS)) {
            m.coolSound(p);
            return;
        }
        if (Root.isRooted(p) || Root.isStaggered(p)) return;
        markAction(d);
        begin(x, Mode.WIND);
        x.count = 0;
        x.until = System.currentTimeMillis() + AbilityUtil.attackInterval(p, RUSH_WIND_MS.l());
        m.setCooldown(p, Cool.PS, RUSH_COOLDOWN.d());
        SprintDash.hold(p, MOVE);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 1f, 0.8f);
    }

    private void tickWind(Player p, Data d, Extra x, long now) {
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.9, 0), 3, 0.5, 0.5, 0.5, 0, EMBER);
        if (now < x.until) return;
        stop(p, x);
        if (Root.isRooted(p) || Root.isStaggered(p)) return;
        x.skillAt = now;
        startSpin(p, d, x, RUSH_RANGE.d(), spare(x) > 0);
    }

    private void startSpin(Player p, Data d, Extra x, double range, boolean rush) {
        markAction(d);
        begin(x, Mode.SPIN);
        x.rush = rush;
        x.needHit = false;
        x.struck.clear();
        x.dir = p.getEyeLocation().getDirection().normalize();
        if (x.dir.getY() < 0 && ((Entity) p).isOnGround()) {                          // 땅에서 아래를 보면 바닥을 따라
            Vector flat = AbilityUtil.horizontalForward(p);
            x.dir = flat.normalize();
        }
        x.left = range;
        SprintDash.hold(p, MOVE);
        if (p.getFoodLevel() > 0) p.setFoodLevel(Math.max(0, p.getFoodLevel() - SPIN_FOOD.i()));
        spinPose(p, x);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 0.9f, 1.2f);
    }

    /** 회전 모습만 (피해 0) */
    private static void spinPose(Player p, Extra x) {
        p.startRiptideAttack((int) Math.ceil(x.left / SPIN_SPEED.d()) + 1, 0f, new ItemStack(Material.TRIDENT));
    }

    private void tickSpin(Player p, Extra x) {
        World w = p.getWorld();
        p.setFallDistance(0);
        double step = Math.min(SPIN_SPEED.d(), x.left);
        boolean opening = !x.needHit && ShotTouch.around(w, p.getBoundingBox().union(p.getBoundingBox().shift(x.dir.clone().multiply(step))).expand(TOUCH_SIZE), x.touched, x.closeLater);
        boolean end = x.left <= 0.01 || Root.isRooted(p) || p.isInsideVehicle()
                || !opening && !AbilityUtil.canFit(w, p.getBoundingBox(), x.dir.clone().multiply(Math.min(step, 0.4)));
        BoundingBox body = p.getBoundingBox();
        BoundingBox box = body.clone().union(body.clone().shift(x.dir.clone().multiply(end ? 0 : step))).expand(SPIN_SIZE);
        List<LivingEntity> hits = new ArrayList<>();
        for (Entity o : w.getNearbyEntities(box)) if (o != p && o instanceof LivingEntity e && AbilityUtil.canHit(p, e) && p.hasLineOfSight(e)) hits.add(e);
        Vector mid = body.getCenter();
        if (x.rush && !hits.isEmpty()) {
            hits.sort(Comparator.comparingDouble(e -> AbilityUtil.distanceToBody(mid, e)));
            burst(p, x, hits.get(0));
            return;
        }
        if (!x.rush) {
            for (LivingEntity e : hits) {
                if (!x.struck.add(e.getUniqueId())) continue;
                damage(p, e, SPIN_RATIO.d(), AbilityUtil.Kind.ATTACK, 0.3);
                pink(w, e.getLocation().add(0, e.getHeight() / 2, 0), 8, 0.3, 0.4, 0.3, SPARK);
            }
        }
        if (end) {
            boolean refill = !x.rush && (!x.needHit || !x.struck.isEmpty());
            stop(p, x);
            if (!Root.isRooted(p)) p.setVelocity(x.dir.clone().multiply(0.3));
            x.stepUntil = System.currentTimeMillis() + STEP_MS.l();
            if (refill) gain(p, x, SPARE_GAIN.i());
            return;
        }
        if (!p.isRiptiding()) spinPose(p, x);                                         // 엔티티에 닿으면 회전이 풀림
        x.left -= step;
        p.setVelocity(x.dir.clone().multiply(step));
        pink(w, new Location(w, mid.getX(), mid.getY(), mid.getZ()), 5, 0.35, 0.35, 0.35, SPARK);
        pink(w, new Location(w, mid.getX(), mid.getY(), mid.getZ()), 3, 0.3, 0.3, 0.3, HAZE);
        w.spawnParticle(Particle.DUST, mid.getX(), mid.getY(), mid.getZ(), 5, 0.4, 0.4, 0.4, 0, EMBER);
    }

    /** 닿은 대상에게 예비탄약을 모두 쏟고 위로 도약 */
    private void burst(Player p, Extra x, LivingEntity e) {
        int n = spare(x);
        spend(x, n);
        stop(p, x);
        damage(p, e, RUSH_PER.d() * n, AbilityUtil.Kind.ATTACK, 0.3);
        AbilityUtil.useWear(p, null);
        x.kickAt = System.currentTimeMillis();
        x.airSafe = 1;
        p.setVelocity(x.dir.clone().setY(0).multiply(-0.15).setY(RUSH_LEAP.d()));
        World w = p.getWorld();
        Location at = e.getLocation().add(0, e.getHeight() / 2, 0);
        pink(w, at, 14, 0.35, 0.35, 0.35, BLOOM);
        pink(w, at, 8 + n * 4, 0.3, 0.4, 0.3, SPARK);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.2f);
        w.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.6f);
    }

    // =========================================================================
    // 추격 (107 과 같은 돌진)
    // =========================================================================

    private void startChase(Player p, Data d, Extra x) {
        markAction(d);
        begin(x, Mode.CHASE);
        x.dashAt = 0;
        x.dir = p.getEyeLocation().getDirection().normalize();
        x.left = CHASE_BASE.d() + Math.floor(StatBridge.getMagic(p) / CHASE_AP.d());
        x.wait = -1;
        x.trail = new AfterImage(plugin, p, 1.5, 4);
        m().setCooldown(p, Cool.AB, CHASE_COOLDOWN.d());
        SprintDash.hold(p, CHASE);
        Unstoppable.apply(p, CHASE, Math.round(x.left / CHASE_SPEED.d() * 50) + 1000);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.4f);
    }

    private void tickChase(Player p, Extra x) {
        p.setFallDistance(0);
        x.trail.step();
        Vector mid = p.getBoundingBox().getCenter();
        double ahead = Math.min(CHASE_SPEED.d(), Math.max(0, x.left));
        boolean found = false;
        for (LivingEntity e : near(p, mid, mid.clone().add(x.dir.clone().multiply(ahead)), CHASE_DETECT.d())) found |= p.hasLineOfSight(e);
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
        double r = x.reach * CHASE_REACH.d();
        List<LivingEntity> hits = fan(p, r, 60, MELEE_UP.d());
        for (LivingEntity e : hits) damage(p, e, CHASE_RATIO.d(), AbilityUtil.Kind.ATTACK, 0.5);
        if (!hits.isEmpty()) gain(p, x, CHASE_GAIN.i());
        x.kickAt = System.currentTimeMillis();
        World w = p.getWorld();
        Location at = p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(r * 0.6));
        w.spawnParticle(Particle.DUST, at, 30, 0.8, 0.5, 0.8, 0, PELLET);
        pink(w, at, 12, 0.4, 0.3, 0.4, HAZE);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.5f);
        w.playSound(at, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.8f);
    }

    /** 앞쪽 부채꼴 안의 모두 (벽 뒤 X) */
    private static List<LivingEntity> fan(Player p, double reach, double halfDeg, double maxUp) {
        Location eye = p.getEyeLocation();
        Vector ev = eye.toVector(), look = eye.getDirection();
        double cos = Math.cos(Math.toRadians(halfDeg));
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(eye, reach + 3)) {
            if (e == p || !AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(ev, e) > reach) continue;
            if (AbilityUtil.above(p, ev, Math.max(0, look.getY()), e) > maxUp) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(ev);
            boolean close = e.getBoundingBox().expand(0.4).overlaps(p.getBoundingBox());
            if (!close && to.lengthSquared() > 1e-6 && to.normalize().dot(look) < cos) continue;
            if (p.hasLineOfSight(e)) out.add(e);
        }
        return out;
    }

    // =========================================================================
    // Q : 화염방사기
    // =========================================================================

    @Override
    protected void onDropKey(Player p, Data d) {
        Extra x = extra(p);
        int tick = Bukkit.getCurrentTick();
        boolean repeat = tick - x.lastQTick <= REPEAT_TICKS;
        x.dropTick = x.lastQTick = tick;
        if (repeat || !weaponSlot(p) || x.mode != Mode.NONE || AbilityUtil.isSilenced(p) || Root.isDisarmed(p) || Root.isStaggered(p)) return;
        if (!m().isReady(p, Cool.AC)) {
            m().coolSound(p);
            return;
        }
        markAction(d);
        begin(x, Mode.FLAME);
        x.count = 0;
        x.flameTick = 0;
        x.flameAcc = 0;
        x.special = SPECIAL_MAX.i();                                                  // 쓰는 순간 전용탄약 6개
        m().setCooldown(p, Cool.AC, FLAME_COOLDOWN.d());
        SprintDash.hold(p, MOVE);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_FLINTANDSTEEL_USE, 1f, 0.7f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1f, 0.6f);
    }

    private void tickFlame(Player p, Extra x) {
        World w = p.getWorld();
        if (!weaponSlot(p) || AbilityUtil.isSilenced(p) || Root.isDisarmed(p) || Root.isStaggered(p)) {   // 끊김
            stop(p, x);
            w.playSound(p.getLocation(), Sound.BLOCK_FIRE_EXTINGUISH, 0.8f, 1f);
            return;
        }
        x.flameTick++;
        x.flameAcc += FLAME_HITS.d() / Math.max(1, FLAME_TICKS.i());
        while (x.flameAcc >= 1 - 1e-6) {
            x.flameAcc -= 1;
            for (LivingEntity e : fan(p, FLAME_RANGE.d(), FLAME_HALF_DEG.d(), Double.MAX_VALUE)) damage(p, e, FLAME_RATIO.d(), AbilityUtil.Kind.HITSCAN, 0);
        }
        Location at = heldLocation(p, gun, data(p), true).add(tip(p, data(p)));
        Vector look = p.getEyeLocation().getDirection();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < 5; i++) {                                                 // 불길 둘레로 튀는 불똥 (불길은 showGun)
            Vector v = look.clone().add(new Vector(r.nextDouble(-0.2, 0.2), r.nextDouble(-0.17, 0.17), r.nextDouble(-0.2, 0.2))).normalize().multiply(r.nextDouble(0.5, FLAME_RANGE.d() - 1.5));
            pink(w, at.clone().add(v), 1, 0.05, 0.05, 0.05, SPARK);
        }
        if (x.flameTick % 5 == 1) {
            w.playSound(at, Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.6f);
            AbilityUtil.useWear(p, null);
        }
        if (x.flameTick < FLAME_TICKS.i()) return;
        stop(p, x);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.9f, 1f);
    }

    /** 피해를 줄 때마다 Q 쿨타임 −3초 (1초에 한 번, 연소 X) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealt(EntityDamageByEntityEvent event) {
        if (SoftBurn.ticking() || !(event.getDamageSource().getCausingEntity() instanceof Player p) || event.getEntity() == p) return;
        if (!(event.getEntity() instanceof LivingEntity) || event.getEntity() instanceof ArmorStand || event.getFinalDamage() <= 0 || !owns(p)) return;
        double left = m().get(p, Cool.AC);
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (left <= 0 || now - x.cutAt < 1000) return;
        x.cutAt = now;
        m().set(p, Cool.AC, Math.max(0, left - FLAME_CUT.d()));
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        boolean dash = SprintDash.isGhost(p);
        if (dash) x.dashAt = now;
        if (x.airSafe > 0) {
            p.setFallDistance(0);
            if (++x.airSafe > 5 && (((Entity) p).isOnGround() || p.isInWater())) x.airSafe = 0;
        }
        if (x.pendF > 0 && Bukkit.getCurrentTick() >= x.pendF) {
            x.pendF = 0;
            startWind(p, d, x);
        }
        if (x.misfireAt > 0 && now >= x.misfireAt) misfire(p, x);
        if (x.swing.running() && weaponSlot(p)) x.swing.tick(p);                      // 이번 틱에 새로 치면 다음 틱부터 움직임
        act(p, d, x, now, dash);
        if (!d.active) return;
        pose(p, x);
        showGun(p, d, x, now);
    }

    private void act(Player p, Data d, Extra x, long now, boolean dash) {
        switch (x.mode) {
            case WIND -> tickWind(p, d, x, now);
            case SPIN -> tickSpin(p, x);
            case CHASE -> tickChase(p, x);
            case FLAME -> tickFlame(p, x);
            case SLIDE -> tickSlide(p, d, x);
            case ANCHOR -> tickAnchor(p, d, x, now);
            case NONE -> {
                if (x.queueLeft == 0 || dash) return;
                if (!weaponSlot(p) || AbilityUtil.isSilenced(p) || Root.isDisarmed(p)) x.queueLeft = 0;
                else if (now >= x.lastShot + AbilityUtil.attackInterval(p, GUN_MS.l()) || now - x.dashAt <= DASH_WINDOW_MS.l()) press(p, d, x, x.queueLeft);
            }
        }
    }

    /** 평타 · 스킬을 2초 동안 안 쓰면 예비탄약이 천천히 참 (0.1초마다, 무장과 상관없이) */
    @Override
    public void onTick(Player p, AbilityManager m) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (x.mode != Mode.NONE && x.mode != Mode.SPIN) x.skillAt = now;               // 회전은 3타일 수도 있어서 쓰는 순간에
        long from = Math.max(x.regenAt, x.skillAt + REGEN_WAIT_MS.l());
        if (now > from && x.regenAt > 0 && x.spare < SPARE_MAX.i())
            x.spare = Math.min(SPARE_MAX.i(), x.spare + (now - from) / (double) AbilityUtil.quick(p, 1000L) * REGEN.d());
        x.regenAt = now;
        super.onTick(p, m);
    }

    /** 손에 든 산탄총 (쏜 뒤 앞손잡이를 뒤로 당겼다가 밀어 넣음). Q 중에는 홍련 + 불길 */
    private void showGun(Player p, Data d, Extra x, long now) {
        if (!weaponSlot(p)) {
            hideGun(x);
            x.swing.stop();
            return;
        }
        if (x.swing.running()) {                                                      // 평타로 휘두르는 중
            hideGun(x);
            return;
        }
        x.swing.stop();
        boolean flame = x.mode == Mode.FLAME;
        long frame = (now - x.kickAt) / 50 - 1;
        NamespacedKey look = flame ? FLAMER_MODEL : frame >= 0 && frame < PUMP.length ? PUMP[(int) frame] : GUN_MODEL;
        Vector3f grip = flame ? FLAMER_GRIP : GUN_GRIP;
        float size = flame ? FLAMER_SIZE : GUN_SIZE;
        Location at = p.getEyeLocation();                                             // 벽에 묻혀도 어두워지지 않게 눈 자리 + 떨어진 만큼
        Vector off = heldLocation(p, gun, d, true).toVector().subtract(at.toVector());
        Quaternionf rot = heldRotation(p, gun, d);
        if (x.view != null && (!x.view.isValid() || x.view.getWorld() != p.getWorld() || flame != FLAMER_MODEL.equals(x.look))) hideGun(x);
        if (x.view == null) x.view = PackModel.spawn(at, look, rot, off, grip, size, false);
        else {
            if (!look.equals(x.look)) x.view.setItemStack(PackModel.item(look));
            PackModel.move(x.view, at, rot, off, grip, size);
        }
        x.look = look;
        if (flame) showJet(p, x, at, off.clone().add(tip(p, d)), rot);
    }

    /** 홍련의 손잡이 → 총구 */
    private Vector tip(Player p, Data d) {
        return Vector.fromJOML(heldRotation(p, gun, d).transform(new Vector3f(FLAMER_TIP)));
    }

    /** 총구에서 뻗는 불길 (모습만) : 판정 거리 (눈에서 7m) 까지, 벽이 있으면 벽까지 */
    private void showJet(Player p, Extra x, Location eye, Vector tip, Quaternionf rot) {
        Vector look = eye.getDirection();
        double far = Math.max(0.3, FLAME_RANGE.d() - tip.dot(look));
        RayTraceResult wall = eye.getWorld().rayTraceBlocks(eye.clone().add(tip), look, far, FluidCollisionMode.NEVER, true);
        if (wall != null) far = Math.max(0.3, wall.getHitPosition().distance(eye.toVector().add(tip)));
        double grow = Math.min(1, (x.flameTick + 1) / (double) JET_GROW);
        float wide = (float) (JET_WIDE * Math.min(grow, 0.3 + far / 3));
        Vector3f scale = new Vector3f((float) (far * grow / JET_LENGTH), wide, wide);
        if (x.jet == null || !x.jet.isValid()) x.jet = PackModel.spawn(eye, JET_MODEL, rot, tip, JET_ROOT, scale, true);
        else PackModel.move(x.jet, eye, rot, tip, JET_ROOT, scale);
    }

    private static void hideGun(Extra x) {
        PackModel.remove(x.view);
        PackModel.remove(x.jet);
        x.view = null;
        x.jet = null;
        x.look = null;
    }

    /** 쏠 때 위로 튐 (사격 자세에서는 조금만) */
    @Override
    protected Quaternionf heldRotation(Player p, Weapon w, Data d) {
        Extra x = extras.get(p.getUniqueId());
        double k = x == null ? 0 : Math.max(0, 1 - (System.currentTimeMillis() - x.kickAt) / 220.0);
        Location eye = p.getEyeLocation();
        return CubeModel.look(eye.getYaw(), (float) (eye.getPitch() - (x != null && x.mode == Mode.ANCHOR ? 8 : 25) * k)).mul(w.modelFix());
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
        if (x.mode == Mode.FLAME) return Component.text("화염탄 " + Cool.format(Math.max(0, FLAME_TICKS.i() - x.flameTick) / 20.0) + "s", HOT);
        if (x.mode == Mode.SLIDE) {
            int on = (int) Math.ceil(SLIDE_CELLS * x.left / Math.max(1e-6, x.total) - 1e-6);
            return Component.text("슬라이드  ", NamedTextColor.WHITE).append(Component.text("■".repeat(on), SHELL))
                    .append(Component.text("■".repeat(SLIDE_CELLS - on), NamedTextColor.DARK_GRAY))
                    .append(Component.text("  " + Cool.format(x.left / SLIDE_SPEED.d() / 20) + "s", NamedTextColor.WHITE));
        }
        int n = Math.max(0, spare(x)), max = SPARE_MAX.i();
        return Component.text("●".repeat(Math.min(n, max)), SHELL).append(Component.text("○".repeat(Math.max(0, max - n)), NamedTextColor.DARK_GRAY))
                .append(Component.text("  " + "◆".repeat(x.special), HOT)).append(Component.text("◇".repeat(Math.max(0, SPECIAL_MAX.i() - x.special)), NamedTextColor.DARK_GRAY))
                .append(sep()).append(cool(p, Cool.PS, "F"))
                .append(sep()).append(cool(p, Cool.AB, "추격"))
                .append(sep()).append(cool(p, Cool.AC, "Q 화염탄"));
    }

    @Override
    protected Component idleBar(Player p) {
        Component out = null;
        for (Cool c : new Cool[]{Cool.AB, Cool.AC}) {
            if (m().get(p, c) <= 0) continue;
            Component one = cool(p, c, c == Cool.AB ? "추격" : "화염탄");
            out = out == null ? one : out.append(sep()).append(one);
        }
        return out;
    }

    @Override
    public boolean inUse(Player p) {
        return inStance(p);
    }

    /** 능력을 새로 받을 때 : 예비탄약 꽉 채움 */
    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        Extra x = extras.remove(uuid);
        if (x != null) {
            hideGun(x);
            x.swing.stop();
        }
        SoftBurn.clear(uuid, "no49");
    }
}
