package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.ClientGlow;
import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import io.papermc.paper.entity.TeleportFlag;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.PluginDisableEvent;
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
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.Grapple;
import org.ratta.minecraftCookieAbility.ability.Hitscan;
import org.ratta.minecraftCookieAbility.ability.RopeLine;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * 80번 - 김바상 클래식 (전 납치범 카우보이, 2026-11-30 리볼버 → 73번 탐정 · 샷건 → 70번 로켓병, 1~4 = 활)
 *   사용자 모델 : Cowboy_Whip (손잡이) · Vintage_ModelT → tools/cowboy_gen.py 로 resources/models/cowboy_*.txt
 *     활 4종 = 리소스팩 hunter_bows:rapid · spread · pierce · heavy (Monster_Hunter_4_Bows, auric_rp v34 에 합침). 아이템은 consumable (활 자세) 이라 우클릭으로 당김
 *   [앉기 + F] 무장 (CombatStance 공통, 피해는 무장 직전 들고 있던 무기 공격력) / 무장 중 F = 끝 (9번 칸 취소도 됨)
 *
 *   화살 (활 4개 공용) : 최대 60 + 마법 2당 1발. 한 발 쏠 때마다 1개. 5초 동안 안 쓰면 0.1초당 1발씩 충전
 *   (2026-12-01 개편) 차지율 → 단계 0~3 (연사 · 확산 · 관통) : 좌클릭마다 +1, 3단계에선 좌클릭마다 카운트 +1 → 4가 되면 1단계 · 카운트 0.
 *        우클릭으로 '쏘면' (통상 · 관통 우클릭) 도 +1, 당기기만으로는 단계 유지 X. 다른 칸으로 바꾸거나 2초 동안 안 쏘면 0단계.
 *   우클릭 (당겨서 놓기) : 연사 · 확산 = 끝까지 (1초) 당겼으면 통상 1발 125% (사거리 40m) / 관통 = 100% + 당긴 % (0 부터), 관통, 2초마다 /
 *        중사 = 끝까지 당겼으면 발사. 덜 당기면 (관통 빼고) 취소
 *   강사 = F (연사 · 확산 · 관통) : 같은 활로 좌클릭한 뒤 2초 안에만 (UI X), 쓰면 다시 좌클릭해야 함. 쿨타임 X. 단계 0 · 1 · 2 · 3 → 산탄 3 · 4 · 5 · 6알 (탄퍼짐 16%),
 *        쏠 때 0.4초 동안 그 칸이 '장전된 석궁' (가로 모델) 이 되어 손을 들고 겨눔 (좌클릭하면 바로 풀리고 평타).
 *        알당 연사 25% · 확산 30% (탄퍼짐 36%, 2m 당 5% 감소) · 관통 40%. 맞은 알은 대상마다 합계 한 번 (관통은 합계를 0.2초 간격 3번) + 남은 알 수만큼 무기 스택만 소모 (피해 숫자 X).
 *        3단계 카운트 3 일 때만 −1. 당기던 건 강제 취소, 활을 가로로 눕혀 (리소스팩 *_side) 잠깐 듦. 무장 중 F 로 끝내기 X (9번 칸)
 *   대시 (활 4개) : 당기는 중 방향키 + 점프 = 그 방향 수평 6m (당길 때마다 1번, 당기는 중 점프 X). 최대 6 + 마법 10당 1, 공격 · 대시 · 당기기 · 강사 없이 5초 → 3초마다 1
 *   1 연사활 : 좌클릭 = 단계 0 · 1 · 2 · 3 → 1 · 2 · 3 · 3발 (0.05초 간격, 모여서 날아감). 발당 40%, 0.65초마다, 초속 90m, 사거리 20m. 강사 사거리 10m (다 맞은 뒤 합계)
 *   2 확산활 : 좌클릭 = 연사와 같은 수를 가로로, 발당 50% (연사 +25%), 사거리 10m. 한 번 쏜 화살 · 강사 산탄은 다 끝난 뒤 대상마다 합계 피해 한 번
 *   3 관통활 : 좌클릭 = (75% + 단계 × 10%) × 0.75, 1초마다, 단계 +1. 초속 180m, 사거리 200m, 엔티티 관통.
 *        강사 산탄 수 = 단계 (연사와 같음). 산탄도 관통, 맞으면 피해를 0.2초 간격 3번에 나눠 (겹침 허용)
 *   4 중사활 : 우클릭으로 끝까지 당겨 (1초) 놓으면 발사 (덜 당기면 취소). 곡사 343.75% + 속박 · 무장해제 2.5초, 초속 60m, 8초마다
 *   궤적 : 화살마다 지나온 길에 색 입자. 액션바 = 화살 | 활 | 단계 (관통 차지율 · 중사 상태) | (화살 없음) | 대시 횟수
 *   5 채찍 : 꺼내고 1초 준비 (준비 중 좌클릭 = 소리만). 준비되면 1초당 1m + 마법 5당 1m 씩 차지 (최대 15m + 마법 4당 1m). 손에서 놓으면 0m 부터
 *        좌클릭 = 납치 채찍 (초속 120m, 사거리 = 차지한 m, 피해 X) : 맞은 대상을 내 뒤로 끌고 다님 (5초 + 마법 10당 1초, 벽이면 옆 · 머리 위). 납치된 대상은 나를 못 때리고 능력도 못 씀.
 *        납치된 대상의 카메라 (보는 방향) 는 건드리지 않음. 납치 중 좌클릭 = 던짐 + 내 최대 체력 5% 회복. 차지한 m 의 50% (반올림) 소모.
 *        쿨타임 4초 = 던지거나 풀린 뒤부터 (빗나가면 그때부터)
 *        우클릭 = 그랩 (공용 Grapple — 70번 로켓병 샷건 우클릭과 같은 기술, cool_ac 25초)
 *   6 클래식 차량 : 좌클릭 = 소환 (5분 쿨타임, 소환 때부터, cool_ab) / 이미 있으면 운전석에 탐. 우클릭 = 자폭 (공격력 200%).
 *        체력 = 내 최대 체력 200%. 과열 : 달리는 동안 초당 1% ↑, 서 있으면 2초당 1% ↓, 100% 면 폭발 (탑승자에게 공격력 400%).
 *        가속 초당 2m/s, 최대 40m/s, 후진 최대 4m/s. 6m/s 이상이면 운전자 말고는 못 내림. 운전석 말고 3자리 (다른 사람은 차를 우클릭해서 탐)
 *        10m/s 이상으로 부딪힌 생물 = 공격력 85% → 최대 속도 40m/s 에서 300% (속도 비례) + 속도의 50% 넉백. 2칸 턱까지 오름, 밤에 운전하면 전조등. 탄 사람이 엔티티에게 받은 피해 25% → 차 체력. 차에 납치된 대상은 탄 사람을 못 때림
 *        운전 중 (점프 키 = 사격, 좌클릭도 같음) : 1 연사 · 2 확산 · 4 중사 = 그 활 좌클릭 (우클릭 강사 X) / 3 관통 = 못 씀 /
 *        5 채찍 = 납치만 (최대 사거리, 맞은 대상을 차 빈자리에 태움, 쿨타임 6초)
 *        차에 납치 (2026-12-01) : 플레이어 = 5초 동안 못 내림 / 엔티티 = 10초 지나거나 태운 뒤 최대 체력 50% 만큼 맞으면 내려짐.
 *   7 덫 (2027-01-01) : 좌클릭 = 2초 동안 못 움직이고 설치. 최대 6개 · 서로 5m, 1시간 (나가도 남음) → CowboyTraps
 *        채찍 (납치 · 차 납치 모두) 은 차에 타고 있는 대상을 무시하고 지나감
 */
public class Ability80_Cowboy extends CombatStance {

    // ===== 칸 =====
    private static final int S_RAPID = 0, S_SPREAD = 1, S_PIERCE = 2, S_HEAVY = 3, S_WHIP = 4, S_CAR = 5, S_TRAP = 6;
    private static final Patch.Val TRAP_SETUP_MS = Patch.ofInt(80, "7 trap", "trap_setup_ms", 2000, "설치 시간 — 임의로 정한 값 (79번 곰덫과 같음)");

    // ===== 활 공통 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val ARROW_BASE = Patch.ofInt(80, "arrow", "arrow_base", 60, "ARROW_BASE");
    private static final Patch.Val ARROW_PER_AP = Patch.of(80, "arrow", "arrow_per_ap", 2, "마법 2당 1발");
    private static final Patch.Val ARROW_IDLE_MS = Patch.ofInt(80, "arrow", "arrow_idle_ms", 13000, "2026-12-04 메모 : 자동 충전 대기 5 → 13초");
    private static final Patch.Val ARROW_REGEN_MS = Patch.ofInt(80, "arrow", "arrow_regen_ms", 100, "2026-12-04 메모 : 자동 충전 대기 5 → 13초");
    private static final Patch.Val BOW_DAMAGE_MULT = Patch.of(80, "arrow", "bow_damage_mult", 0.9, "활 (연사 · 확산 · 관통 · 중사) 피해 합계 −10% (2026-12-04 메모)");
    private static final Patch.Val STAGE_KEEP_MS = Patch.ofInt(80, "arrow", "stage_keep_ms", 2000, "2초 안 쏘면 단계 · 관통 차지율 0");
    private static final Patch.Val DRAW_PER_TICK = Patch.of(80, "arrow", "draw_per_tick", 5, "바닐라 활 = 20틱에 다 당김 → 틱당 5% (중사활만)");
    private static final Patch.Val VOLLEY_GAP_MS = Patch.ofInt(80, "arrow", "volley_gap_ms", 650, "공격 속도 0.65초");
    private static final Patch.Val ARROW_SPEED = Patch.of(80, "arrow", "arrow_speed", 4.5, "블록/틱 = 초속 90m (2026-12-01 : 120m × 0.75)");
    private static final Patch.Val NORMAL_DMG = Patch.of(80, "arrow", "normal_dmg", 1.25, "사거리 — 임의로 정한 값");
    private static final Patch.Val NORMAL_RANGE = Patch.of(80, "arrow", "normal_range", 40, "사거리 — 임의로 정한 값");
    private static final Patch.Val POWER_WINDOW_MS = Patch.ofInt(80, "F power", "power_window_ms", 2000, "POWER_WINDOW_MS");
    private static final Patch.Val POWER_DELAY_MS = Patch.ofInt(80, "F power", "power_delay_ms", 150, "좌클릭 뒤 이 시간 안에는 강사 X (공격속도 영향 X)");
    private static final Patch.Val POWER_RANGE = Patch.of(80, "F power", "power_range", 10, "강사 탄퍼짐 6% → 16% (2026-12-01 +10%)");
    private static final Patch.Val POWER_SOUND_MS = Patch.of(80, "F", "hit_sound_gap", 1000, "강사로 맞힌 소리는 1초에 한 번만 (여럿을 맞혀도)");
    private static final Patch.Val POWER_SPREAD = Patch.of(80, "F power", "power_spread", 0.16, "강사 탄퍼짐 6% → 16% (2026-12-01 +10%)");
    private static final Patch.Val POWER_DMG_RAPID = Patch.of(80, "F power", "power_dmg_rapid", 0.25, "POWER_DMG_RAPID");
    private static final Patch.Val POWER_DMG_SPREAD = Patch.of(80, "F power", "power_dmg_spread", 0.30, "POWER_DMG_SPREAD");
    private static final Patch.Val POWER_DMG_PIERCE = Patch.of(80, "F power", "power_dmg_pierce", 0.40, "POWER_DMG_PIERCE");
    private static final Patch.Val POWER_PELLETS = Patch.ofIntList(80, "F power", "power_pellets", new int[]{3, 4, 5, 6}, "POWER_PELLETS");
    private static final Patch.Val SPREAD_POWER_FALL_PER_2M = Patch.of(80, "F power", "spread_power_fall_per_2m", 0.05, "SPREAD_POWER_FALL_PER_2M");
    private static final Patch.Val PIERCE_DOT_HITS = Patch.ofInt(80, "F power", "pierce_dot_hits", 3, "관통 강사 : 맞으면 0.2초 간격 3번에 나눠 (겹침 허용)");
    private static final Patch.Val PIERCE_DOT_GAP = Patch.ofInt(80, "F power", "pierce_dot_gap", 4, "관통 강사 : 맞으면 0.2초 간격 3번에 나눠 (겹침 허용)");
    private static final Patch.Val LEFT_ARROWS = Patch.ofIntList(80, "1 rapid", "left_arrows", new int[]{1, 2, 3, 3}, "LEFT_ARROWS");
    private static final Patch.Val RAPID_DMG = Patch.of(80, "1 rapid", "rapid_dmg", 0.40, "최대 3발 × 40% = 예전 6발 × 20%");
    private static final Patch.Val RAPID_RANGE = Patch.of(80, "1 rapid", "rapid_range", 20, "최대 3발 × 40% = 예전 6발 × 20%");
    private static final Patch.Val RAPID_CONVERGE = Patch.of(80, "1 rapid", "rapid_converge", 10, "10m 앞에서 모임 · 출발점 반지름 — 임의로 정한 값");
    private static final Patch.Val SPREAD_RANGE = Patch.of(80, "2 spread", "spread_range", 10, "화살 사이 각도 — 임의로 정한 값");
    private static final Patch.Val SPREAD_DEG = Patch.of(80, "2 spread", "spread_deg", 5, "화살 사이 각도 — 임의로 정한 값");
    private static final Patch.Val PIERCE_GAP_MS = Patch.ofInt(80, "3 pierce", "pierce_gap_ms", 1000, "PIERCE_GAP_MS");
    private static final Patch.Val PIERCE_BASE = Patch.of(80, "3 pierce", "pierce_base", 0.75, "좌클릭 = (75% + 단계 × 10%) × 0.75 (예전 차지율 20% 당 10%)");
    private static final Patch.Val PIERCE_PER_STAGE = Patch.of(80, "3 pierce", "pierce_per_stage", 0.10, "좌클릭 = (75% + 단계 × 10%) × 0.75 (예전 차지율 20% 당 10%)");
    private static final Patch.Val PIERCE_LEFT_MULT = Patch.of(80, "3 pierce", "pierce_left_mult", 0.75, "좌클릭 = (75% + 단계 × 10%) × 0.75 (예전 차지율 20% 당 10%)");
    private static final Patch.Val PIERCE_SPEED = Patch.of(80, "3 pierce", "pierce_speed", 9.0, "PIERCE_SPEED");
    private static final Patch.Val PIERCE_RANGE = Patch.of(80, "3 pierce", "pierce_range", 200, "PIERCE_RANGE");
    private static final Patch.Val PIERCE_POWER = Patch.of(80, "3 pierce", "pierce_power", 1.0, "관통 우클릭 (당겨서 놓기) = 100% + 당긴 % (0 부터, 1초에 100%)");
    private static final Patch.Val PIERCE_SHOT_GAP_MS = Patch.ofInt(80, "3 pierce", "pierce_shot_gap_ms", 2000, "PIERCE_SHOT_GAP_MS");
    private static final Patch.Val PIERCE_WALK = Patch.of(80, "3 pierce", "pierce_walk", 0.5, "관통활 든 동안 이동속도");
    private static final Patch.Val HEAVY_GAP_MS = Patch.ofInt(80, "4 heavy", "heavy_gap_ms", 8000, "HEAVY_GAP_MS");
    private static final Patch.Val HEAVY_ROOT_MS = Patch.ofInt(80, "4 heavy", "heavy_root_ms", 2500, "HEAVY_ROOT_MS");
    private static final Patch.Val HEAVY_DMG = Patch.of(80, "4 heavy", "heavy_dmg", 2.75 * 1.25, "2026-12-01 : 피해 +25%, 속도 ×0.75 (초속 60m). 중력 · 최대 거리 — 임의로 정한 값");
    private static final Patch.Val HEAVY_SPEED = Patch.of(80, "4 heavy", "heavy_speed", 3.0, "2026-12-01 : 피해 +25%, 속도 ×0.75 (초속 60m). 중력 · 최대 거리 — 임의로 정한 값");
    private static final Patch.Val HEAVY_GRAVITY = Patch.of(80, "4 heavy", "heavy_gravity", 0.1, "2026-12-01 : 피해 +25%, 속도 ×0.75 (초속 60m). 중력 · 최대 거리 — 임의로 정한 값");
    private static final Patch.Val HEAVY_RANGE = Patch.of(80, "4 heavy", "heavy_range", 150, "2026-12-01 : 피해 +25%, 속도 ×0.75 (초속 60m). 중력 · 최대 거리 — 임의로 정한 값");
    private static final Patch.Val DASH_BASE = Patch.ofInt(80, "dash", "dash_base", 6, "DASH_BASE");
    private static final Patch.Val DASH_PER_AP = Patch.of(80, "dash", "dash_per_ap", 10, "DASH_PER_AP");
    private static final Patch.Val DASH_DIST = Patch.of(80, "dash", "dash_dist", 6, "DASH_DIST");
    private static final Patch.Val DASH_TICKS = Patch.ofInt(80, "dash", "dash_ticks", 4, "DASH_TICKS");
    private static final Patch.Val DASH_IDLE_MS = Patch.ofInt(80, "dash", "dash_idle_ms", 5000, "DASH_IDLE_MS");
    private static final Patch.Val DASH_REGEN_MS = Patch.ofInt(80, "dash", "dash_regen_ms", 3000, "DASH_REGEN_MS");
    private static final Patch.Val WHIP_READY_MS = Patch.ofInt(80, "5 whip", "whip_ready_ms", 1000, "WHIP_READY_MS");
    private static final Patch.Val WHIP_GROW_BASE = Patch.of(80, "5 whip", "whip_grow_base", 1, "WHIP_GROW_BASE");
    private static final Patch.Val WHIP_GROW_AP = Patch.of(80, "5 whip", "whip_grow_ap", 5, "WHIP_GROW_AP");
    private static final Patch.Val WHIP_MAX_BASE = Patch.of(80, "5 whip", "whip_max_base", 15, "WHIP_MAX_BASE");
    private static final Patch.Val WHIP_MAX_AP = Patch.of(80, "5 whip", "whip_max_ap", 4, "WHIP_MAX_AP");
    private static final Patch.Val WHIP_SPEED = Patch.of(80, "5 whip", "whip_speed", 6.0, "블록/틱 = 초속 120m");
    private static final Patch.Val KIDNAP_BASE_MS = Patch.ofInt(80, "5 whip", "kidnap_base_ms", 5000, "KIDNAP_BASE_MS");
    private static final Patch.Val KIDNAP_CD_MS = Patch.ofInt(80, "5 whip", "kidnap_cd_ms", 4000, "KIDNAP_CD_MS");
    private static final Patch.Val KIDNAP_CAR_CD_MS = Patch.ofInt(80, "5 whip", "kidnap_car_cd_ms", 6000, "KIDNAP_CAR_CD_MS");
    private static final Patch.Val KIDNAP_AP_PER_S = Patch.of(80, "5 whip", "kidnap_ap_per_s", 10, "KIDNAP_AP_PER_S");
    private static final Patch.Val KIDNAP_COST = Patch.of(80, "5 whip", "kidnap_cost", 0.5, "KIDNAP_COST");
    private static final Patch.Val KIDNAP_HEAL = Patch.of(80, "5 whip", "kidnap_heal", 0.05, "KIDNAP_HEAL");
    private static final Patch.Val KIDNAP_BEHIND = Patch.of(80, "5 whip", "kidnap_behind", 1.6, "내 뒤 거리 — 임의로 정한 값");
    private static final Patch.Val THROW_SPEED = Patch.of(80, "5 whip", "throw_speed", 2.4, "THROW_SPEED");
    private static final Patch.Val THROW_LIFT = Patch.of(80, "5 whip", "throw_lift", 0.5, "THROW_LIFT");
    private static final Patch.Val CAR_COOLDOWN = Patch.of(80, "6 car", "car_cooldown", 300, "CAR_COOLDOWN");
    private static final Patch.Val CAR_SHARE = Patch.of(80, "6 car", "car_share", 0.25, "CAR_SHARE");
    private static final Patch.Val CAR_CAPTIVE_PLAYER_MS = Patch.ofInt(80, "6 car", "car_captive_player_ms", 5000, "차에 납치 : 플레이어 5초 못 내림 / 엔티티 10초");
    private static final Patch.Val CAR_CAPTIVE_MOB_MS = Patch.ofInt(80, "6 car", "car_captive_mob_ms", 10000, "차에 납치 : 플레이어 5초 못 내림 / 엔티티 10초");
    private static final Patch.Val CAR_CAPTIVE_MOB_HP = Patch.of(80, "6 car", "car_captive_mob_hp", 0.5, "엔티티 : 최대 체력 50% 맞으면 내림                 // 탄 사람이 엔티티에게 받은 피해의 25% → 차 체력");
    private static final Patch.Val CAR_HP_MULT = Patch.of(80, "6 car", "car_hp_mult", 2, "CAR_HP_MULT");
    private static final Patch.Val CAR_ACCEL = Patch.of(80, "6 car", "car_accel", 2, "CAR_ACCEL");
    private static final Patch.Val CAR_MAX = Patch.of(80, "6 car", "car_max", 40, "CAR_MAX");
    private static final Patch.Val CAR_REV_MAX = Patch.of(80, "6 car", "car_rev_max", 4, "CAR_REV_MAX");
    private static final Patch.Val CAR_REV_ACCEL = Patch.of(80, "6 car", "car_rev_accel", 2, "후진 가속 · 브레이크 · 그냥 둘 때 감속 (m/s²) — 임의로 정한 값");
    private static final Patch.Val CAR_BRAKE = Patch.of(80, "6 car", "car_brake", 8, "후진 가속 · 브레이크 · 그냥 둘 때 감속 (m/s²) — 임의로 정한 값");
    private static final Patch.Val CAR_COAST = Patch.of(80, "6 car", "car_coast", 1.5, "후진 가속 · 브레이크 · 그냥 둘 때 감속 (m/s²) — 임의로 정한 값");
    private static final Patch.Val CAR_TURN = Patch.of(80, "6 car", "car_turn", 4.0, "틱당 최대 회전 (도) — 임의로 정한 값");
    private static final Patch.Val CAR_STEP = Patch.of(80, "6 car", "car_step", 2.0, "CAR_STEP");
    private static final Patch.Val CAR_LOCK_SPEED = Patch.of(80, "6 car", "car_lock_speed", 6, "CAR_LOCK_SPEED");
    private static final Patch.Val CAR_BOARD_RANGE = Patch.of(80, "6 car", "car_board_range", 8, "운전석에 탈 수 있는 거리 — 임의로 정한 값");
    private static final Patch.Val ROADKILL_SPEED = Patch.of(80, "6 car roadkill", "roadkill_speed", 10, "ROADKILL_SPEED");
    private static final Patch.Val ROADKILL_MIN = Patch.of(80, "6 car roadkill", "roadkill_min", 0.85, "10m/s = 85% → 40m/s = 300%, 넉백 = 속도의 50% (2026-12-01)");
    private static final Patch.Val ROADKILL_MAX = Patch.of(80, "6 car roadkill", "roadkill_max", 3.0, "10m/s = 85% → 40m/s = 300%, 넉백 = 속도의 50% (2026-12-01)");
    private static final Patch.Val ROADKILL_KNOCK = Patch.of(80, "6 car roadkill", "roadkill_knock", 0.5, "10m/s = 85% → 40m/s = 300%, 넉백 = 속도의 50% (2026-12-01)");
    private static final Patch.Val ROADKILL_GAP_MS = Patch.ofInt(80, "6 car roadkill", "roadkill_gap_ms", 1000, "같은 대상은 1초에 한 번 — 임의로 정한 값");
    private static final Patch.Val HEAT_UP = Patch.of(80, "6 car heat", "heat_up", 1.0, "%/초");
    private static final Patch.Val HEAT_DOWN = Patch.of(80, "6 car heat", "heat_down", 0.5, "%/초");
    private static final Patch.Val HEAT_BOOM_DMG = Patch.of(80, "6 car heat", "heat_boom_dmg", 4.0, "자폭 범위 4.5m — 임의로 정한 값");
    private static final Patch.Val SELF_DESTRUCT_DMG = Patch.of(80, "6 car heat", "self_destruct_dmg", 2.0, "자폭 범위 4.5m — 임의로 정한 값");
    private static final Patch.Val BOOM_RADIUS = Patch.of(80, "6 car heat", "boom_radius", 4.5, "자폭 범위 4.5m — 임의로 정한 값");
    private static final Patch.Val STRING_MULT = Patch.of(80, "addon", "string_mult", 1.5, "금은보화로 이루어진 현 : 강사 산탄 수 배율 (반올림, 늘어난 화살은 소모 X)");
    private static final Patch.Val RIDE_RANGE = Patch.of(80, "addon", "ride_range", 12, "일단 타! : 차가 나와 이 거리 안이면 납치한 대상을 차에 태움");
    private static final Patch.Val INSTINCT_MS = Patch.ofInt(80, "addon", "instinct_ms", 2000, "헌터의 직감 : 화살을 쓰지 않는 시간");
    private static final Patch.Val INSTINCT_CD_MS = Patch.ofInt(80, "addon", "instinct_cd_ms", 16000, "헌터의 직감 : 발동 간격");
    private static final Patch.Val HEAVY_POWER_CD = Patch.of(80, "addon", "heavy_power_cooldown", 240, "강약중강강 : 중사활 강사 쿨타임 (cool_ps)");
    private static final Patch.Val MARK_MS = Patch.ofInt(80, "addon", "mark_ms", 15000, "지시자의 채찍 : 표식 시간");
    private static final Patch.Val MARK_CD_MS = Patch.ofInt(80, "addon", "mark_cd_ms", 30000, "지시자의 채찍 : 다시 표식을 남기기까지");
    private static final Patch.Val MARK_HOMING = Patch.of(80, "addon", "mark_homing", 0.5, "지시자의 채찍 : 틱마다 표식 쪽으로 꺾는 비율 (남은 각도의 50%)");
    private static final Patch.Val QUICK_IDLE_MS = Patch.ofInt(80, "addon", "quick_idle_ms", 3000, "빠른 재정비 : 자동 충전 대기 감소");
    private static final Patch.Val SOFT_SPEED = Patch.of(80, "addon", "soft_speed", 5, "부드러운 화살촉 : 화살 속도 + (m/s)");
    private static final Patch.Val BOUNCE_MAX = Patch.ofInt(80, "addon", "bounce_max", 2, "도탄 마법 : 튕기는 횟수");
    private static final Patch.Val BOUNCE_RANGE = Patch.of(80, "addon", "bounce_range", 10, "도탄 마법 : 튕길 때마다 사거리 +");
    private static final Patch.Val BOUNCE_LOSS = Patch.of(80, "addon", "bounce_loss", 0.25, "도탄 마법 : 튕길 때마다 줄어드는 피해 (처음 피해 기준, 75% → 50%)");
    private static final Patch.Val AMMO_MULT = Patch.of(80, "addon", "ammo_mult", 2, "여분 탄약 : 최대 화살 배율");
    // ===== 여기까지 =====

    // 애드온 순서 (ADD_ONS 와 같게)
    static final int FOIL = 0, STONE = 1, LEMON = 2;
    private static final int STRING = 3, RIDE = 4, INSTINCT = 5, HEAVY_POWER = 6, MARK = 7, QUICK = 8, SOFT = 9, BOUNCE = 10, AMMO = 11;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("핏빛 호일", Material.REDSTONE, "해체된 덫이 30초 뒤 다시 작동한다.", "다시 작동하는 횟수가 1회 늘어나고", "덫을 2개 더 설치할 수 있다."),
            AddOn.of("연마석", Material.GRINDSTONE, "덫에 걸린 대상을 15초 더 속박한다.", "더 속박되는 동안 피해를 입으면 탈출한다."),
            AddOn.of("레몬즙", Material.YELLOW_DYE, "덫이 50% 투명해진다."),
            AddOn.of("금은보화로 이루어진 현", Material.GOLD_INGOT, "강사로 쏘는 화살이 50% 늘어난다.", "늘어난 화살은 소모하지 않는다."),
            AddOn.of("설명할 시간 없어! 일단 타!", Material.MINECART, "차량이 나와 12m 안에 있을 때", "대상을 납치하면 차량에 태운다."),
            AddOn.of("헌터의 직감", Material.SPYGLASS, "화살이 가득 찬 상태에서 쏘기 시작하면", "2초 동안 화살을 소모하지 않는다.", "16초마다 한 번 발동된다."),
            AddOn.of("강약중강강", Material.CROSSBOW, "중사활을 들고 F 를 누르면", "끝까지 당긴 화살을 바로 쏜다.", "쿨타임 240초"),
            AddOn.of("지시자의 채찍", Material.LEAD, "납치한 대상에게 15초 동안 표식을 남긴다.", "화살이 표식이 있는 대상 쪽으로 50% 휘어진다.", "표식은 하나만, 30초마다 한 번 남길 수 있다."),
            AddOn.of("빠른 재정비", Material.CLOCK, "화살이 다시 충전되기까지 걸리는 시간이", "3초 줄어든다."),
            AddOn.of("부드러운 화살촉", Material.FLINT, "화살의 속도가 5m/s 빨라진다."),
            AddOn.of("도탄 마법", Material.SLIME_BALL, "화살이 벽에 2번까지 튕기고", "튕길 때마다 사거리가 10m 늘어난다.", "튕긴 화살은 이미 맞은 대상도 다시 맞히며", "튕길 때마다 피해가 25% 줄어든다."),
            AddOn.of("여분 탄약", Material.ARROW, "화살의 최대 개수가 100% 늘어난다."));

    static boolean has(Player p, int addOn) {
        return AddOns.on(p, 80, addOn);
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static final double BOW_MUZZLE = 0.5;
    // 단계 (연사 · 확산 공용, 2026-12-01) : 좌클릭마다 +1, 3단계에서 좌클릭 = 카운트 +1 → 4가 되면 1단계 · 카운트 0
    // 강사 (F) : 같은 활로 좌클릭한 뒤 2초 안에만 (쓰면 다시 좌클릭 필요). 쿨타임 X. 알당 피해 = 그 활 좌클릭 발당 피해
    // 강사 알당 피해 (2026-12-01 3차) : 연사 25% · 확산 30% (거리 2m 당 5% 감소, 탄퍼짐 +20%) · 관통 40%
    /** spreadPowerSpread() — /rk-patch 값으로 매번 계산 */
    private static double spreadPowerSpread() {
        return POWER_SPREAD.d() + 0.20;
    }
    // 산탄 합계 한 번 뒤, 남은 알 수만큼 무기 스택만 소모 (AuricGear.consumeHits — 피해 X, 2026-12-01)
    private static final int SIDE_TICKS = 8;                      // 강사 때 활을 가로로 눕혀 들고 있는 시간 0.4초 (좌클릭하면 바로 풂)
    // 1 연사활
    private static final double RAPID_RING = 0.35;   // 10m 앞에서 모임 · 출발점 반지름 — 임의로 정한 값
    private static final int RAISE_TICKS = 6;                      // 쏠 때 손 들기 (사격 + 여유) — 임의로 정한 값
    // 2 확산활
    /** 연사 +25% — /rk-patch 값으로 매번 계산 */
    private static double spreadDmg() {
        return RAPID_DMG.d() * 1.25;
    }
    // 3 관통활 (차지율 % 그대로)
    // 통상 (연사 · 확산 우클릭 끝까지 당겨서 놓기) : 1발 125%
    // 4 중사활
    private static final long NO_ARROW_SHOW_MS = 1500;
    // 대시 (활 4개 공용) : 당기는 중 방향키 + 점프 = 그 방향 수평 6m. 당길 때마다 1번, 최대 6 + 마법 10당 1, 5초 안 쓰면 3초마다 1 회복
    private static final String PIERCE_SLOW = "cowboy_pierce";

    // ===== 5 채찍 · 납치 =====
    private static final double WHIP_TILT = 45;                   // 손잡이를 세우는 각도 — 임의로 정한 값
    private static final long THROW_GUARD_MS = 250;   // 던지기 (약 15m) — 임의로 정한 값

    // ===== 4 클래식 차량 =====
    private static final double CAR_MOVING = 0.3;                 // 이보다 빠르면 '달리는 중' (과열)
    private static final double CAMERA_EXTRA = 4.0;               // 운전 중 F5 카메라 거리 + — 임의로 정한 값
    private static final double GRAVITY = 0.08, CLIMB_MIN = 0.3, GROUND_SNAP = 0.4;
    private static final double PITCH_MAX = 40, PITCH_RATE = 3, ROLL_MAX = 25, WHEEL_DROP = 5, CLEARANCE = 0.45;
    // 모델 좌표 (px, 1배, 앞 = +X, 위 = +Y, 오른쪽 = +Z)
    private static final double FRONT = 2.6, REAR = 2.5, HALF_W = 1.0;
    private static final double WHEEL_FRONT = 1.64, WHEEL_REAR = 1.68, WHEEL_SIDE = 1.12;
    private static final Vector3f DRIVER_SEAT = new Vector3f(-13.4f, 23.2f, -6.4f);
    private static final Vector3f[] SEATS = {new Vector3f(-13.4f, 23.2f, 6.4f), new Vector3f(-30f, 23.2f, -6.4f), new Vector3f(-30f, 23.2f, 6.4f)};
    private static final float[] HITBOX_X = {-26f, 0f, 26f};
    private static final float HITBOX_W = 2.0f, HITBOX_H = 2.5f;

    // ===== 모델 =====
    private static final float WHIP_SCALE = 0.6f;   // — 임의로 정한 값
    private static final String[] BOW_MODEL = {"rapid", "spread", "pierce", "heavy"};
    private static final String[] BOW_NAME = {"연사활", "확산활", "관통활", "중사활"};

    private final CubeModel carModel;
    private final List<Weapon> weapons;
    private final CowboyTraps traps;
    private final NamespacedKey cameraKey;

    private static final class Whip {
        UUID owner;
        World world;
        Vector pos, dir;
        double range, traveled;
        boolean kidnap, toCar;
        double atk;
        RopeLine rope;
        int retract = -1;           // 줄 감기 남은 틱 (-1 = 날아가는 중)
    }

    /** 강사 한 번 (산탄 알끼리 대상별 합계 상한) */
    private static final class Volley {
        double cap = Double.MAX_VALUE;
        final Map<UUID, Double> dealt = new HashMap<>();
        boolean sumAtEnd;                               // 확산 : 다 끝난 뒤 대상마다 합계로 한 번 (피해 숫자 = 총합)
        int alive;
        boolean dot;                                    // 관통 강사 : 합계를 0.2초 간격 3번에 나눠
        final Map<LivingEntity, Double> sum = new HashMap<>();
        final Map<LivingEntity, Integer> hits = new HashMap<>();
        final List<Arrow> members = new ArrayList<>();
        UUID owner;
        boolean power;                                  // F (강사) : 여럿을 맞혀도 소리는 한 번씩만 (2026-12-28)
        boolean heardHit, heardBlock;                   // 이미 난 소리 (맞은 소리 · 블록에 박히는 소리)
    }

    /** 날아가는 화살 하나 */
    private static final class Arrow {
        WaterShot water;
        double range;
        UUID owner;
        World world;
        Vector pos, vel;
        double gravity, left, dmg;
        boolean pierce, dot;         // dot = (예전) 관통 강사 한 알씩 나눠 — 지금은 Volley.dot
        long rootMs;
        Vector origin;               // 쏜 자리 (거리 감소용)
        double fallPer2m;            // 2m 당 피해 감소 비율
        Volley volley;
        org.bukkit.entity.Arrow view;
        Particle.DustOptions trail;
        final Set<UUID> hit = new HashSet<>();
        AbilityUtil.Pierce pc;       // 관통 인챈트 (원래 관통 X 화살)

        double traveled;
        boolean done;
        int bounces;                 // 도탄 마법 : 튕긴 횟수 (1 이상 = 묶음에서 빠져 따로 피해)

        Arrow volley(Volley v) {
            volley = v;
            v.alive++;
            v.members.add(this);
            v.owner = owner;
            return this;
        }
    }

    private static final class Car {
        UUID owner;
        World world;
        Vector pos;
        double yaw, speed, vy, pitch, roll;
        double hp, maxHp, heat, atk;
        CubeModel.Instance body;
        ItemDisplay driverSeat;
        final ItemDisplay[] seats = new ItemDisplay[3];
        final List<Interaction> hitboxes = new ArrayList<>();
        final Set<UUID> captives = new HashSet<>();      // 납치해서 태운 대상
        final Map<UUID, Long> captiveAt = new HashMap<>();      // 태운 시각
        final Map<UUID, Double> captiveDmg = new HashMap<>();   // 태운 뒤 받은 피해 (엔티티)
        final Map<UUID, Long> roadkill = new HashMap<>();
        final List<Location> lights = new ArrayList<>();
        double wheelF = Double.NaN, wheelR = Double.NaN;
        int lightKey = -1;
        boolean ending;
    }

    private static final class Extra {
        // 활
        int arrows = -1;
        long lastArrowUse, nextRegen;
        final AbilityUtil.Infinity inf = new AbilityUtil.Infinity();   // 무한 : 꽉 찬 뒤 맞힌 횟수 → 0발이면 돌려줌
        int stage, count;           // 연사 · 확산 단계 0~3, 3단계 카운트
        double charge;              // 관통활 차지율 (%)
        long lastAttack, lastActive;
        int chargeSlot = -1;        // 단계 · 차지율을 쌓은 칸 (바꾸면 0)
        long powerFrom;             // 강사는 좌클릭으로 쏜 뒤 0.15초부터 (2026-12-03)
        long powerUntil;            // 강사 가능 (좌클릭 뒤 2초, 쓰면 0)
        boolean drawing;            // 우클릭으로 당기는 중
        double draw;                // 중사활 당긴 정도 (%)
        long nextVolley, nextPierce, nextHeavy, nextPierceShot, lastPierceShot;
        int volleyLeft, volleyIndex, volleyTotal, raiseLeft;
        boolean raised;             // 쏠 때 손 들기 (우리가 시작한 것)
        int sideLeft, sideSlot;     // 강사 : 가로로 눕힌 활
        long noArrowUntil, noPierceUntil;   // "화살이 없습니다" · "탑승 중 관통 X" (액션바 오른쪽)
        int dashes = -1, dashLeft;
        long nextDashRegen;
        boolean dashedThisDraw, jumpPrev;
        Vector dashVel;
        // 채찍
        boolean holdingWhip;
        long drawnAt;
        double whipCharge;
        long kidnapReady;
        UUID captive;
        long captiveUntil, thrownAt;
        // 차
        Car car;
        boolean driving, keyPrev;
        // 덫
        BukkitRunnable placing;
        // 애드온
        long instinctUntil, instinctReady;  // 헌터의 직감
        boolean volleyFree;                 // 연사 중인 화살이 직감으로 공짜였음 (못 쏜 화살을 돌려주지 않게)
        UUID mark;                          // 지시자의 채찍 : 표식 대상
        long markUntil, markReady;
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Whip> whips = new ArrayList<>();
    private final List<Arrow> arrows = new ArrayList<>();

    public Ability80_Cowboy(MinecraftCookieAbility plugin) {
        super(plugin, "cowboy");
        PlayerSpeed.init(plugin);
        Grapple.init(plugin);
        Root.init(plugin);
        cameraKey = new NamespacedKey(plugin, "cowboy_car_camera");
        CubeModel whip = CubeModel.load(plugin, "models/cowboy_whip.txt");
        carModel = CubeModel.load(plugin, "models/cowboy_car.txt");
        // 활 = 리소스팩 아이템 모양 (모델 X). 채찍 손잡이를 원점으로 (pivot = -손잡이 위치 px), 줄 쪽 +Z
        NamedTextColor[] bowColor = {NamedTextColor.GRAY, NamedTextColor.GOLD, NamedTextColor.GREEN, NamedTextColor.LIGHT_PURPLE};
        List<Weapon> ws = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            ws.add(new Weapon(i, BOW_NAME[i], bowColor[i], Material.STICK, false, null, new Vector3f(), 1f,
                    new Quaternionf(), 0.45, 0.25, 0.25, false, 0, 0));
        }
        ws.add(new Weapon(S_WHIP, "채찍", NamedTextColor.DARK_RED, Material.LEAD, false, whip, new Vector3f(0f, 0f, 12f), WHIP_SCALE,
                new Quaternionf(), 0.35, 0.32, 0.5, false, 0, 0));
        ws.add(new Weapon(S_CAR, "클래식 차량", NamedTextColor.DARK_GRAY, Material.MINECART, false, null, new Vector3f(), 1f,
                new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0));
        ws.add(new Weapon(S_TRAP, "덫", NamedTextColor.GRAY, Material.IRON_BARS, false, null, new Vector3f(), 1f,
                new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0));
        weapons = List.copyOf(ws);
        traps = new CowboyTraps(plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 80;
    }

    @Override
    public String name() {
        return "김바상 클래식";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 0;
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    @Override
    protected boolean busy(Player p, Data d) {
        return true;
    }

    @Override
    protected NamespacedKey itemModel(Weapon w) {
        return w.slot() <= S_HEAVY ? new NamespacedKey("hunter_bows", BOW_MODEL[w.slot()]) : null;
    }

    @Override
    protected boolean drawable(Weapon w) {
        return w.slot() <= S_HEAVY;
    }

    /** 연사 · 확산 · 관통만 당김 (운전 중 X, 중사 X) */
    @Override
    protected boolean allowItemUse(Player p, int slot) {
        Extra x = extras.get(p.getUniqueId());
        return slot <= S_HEAVY && (x == null || (!x.driving && x.sideLeft <= 0));   // 강사 자세 (장전된 석궁) 중엔 사용 X
    }

    private Extra extra(Player p) {
        Extra x = extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
        if (x.arrows < 0) {
            x.arrows = maxArrows(p);
            x.inf.start(p);
        }
        return x;
    }

    private static int maxArrows(Player p) {
        int n = ARROW_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / ARROW_PER_AP.d());
        return has(p, AMMO) ? (int) Math.round(n * AMMO_MULT.d()) : n;
    }

    /** Q = 없음 (리볼버가 빠짐) */
    @Override
    protected void startReload(Player p, Data d) {
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** 무장 중 F = 강사 (연사 · 확산 · 관통 칸), 다른 칸은 아무것도 X. 무장 끝 = 9번 칸 (2026-12-01) */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onSwapHand(player, manager);
        int slot = player.getInventory().getHeldItemSlot();
        if (slot <= S_PIERCE) power(player, extra(player), slot);
        else if (slot == S_HEAVY && has(player, HEAVY_POWER)) heavyPower(player, extra(player), manager);
        return true;
    }

    /** 강약중강강 : 중사활 F = 끝까지 당긴 화살을 바로 (우클릭 중사 8초와 따로) */
    private void heavyPower(Player p, Extra x, AbilityManager manager) {
        if (!manager.isReady(p, Cool.PS)) {
            manager.coolSound(p);
            return;
        }
        long now = System.currentTimeMillis();
        if (!shootHeavy(p, x, now)) return;
        manager.setCooldown(p, Cool.PS, HEAVY_POWER_CD.d());
        if (x.drawing || p.hasActiveItem()) {
            x.drawing = false;
            p.clearActiveItem();
        }
        Data d = data.get(p.getUniqueId());
        if (d != null) markAction(d);
        if (x.sideLeft > 0) endSide(p, x);
        setSide(p, S_HEAVY, true);
        x.sideSlot = S_HEAVY;
        x.sideLeft = SIDE_TICKS;
    }

    /** 납치 중 좌클릭 = 던지기 / 운전 중 좌클릭 = 점프 키와 같은 사격 */
    @Override
    protected boolean leftClickOverride(Player p, Data d) {
        Extra x = extra(p);
        if (x.captive != null) {
            throwCaptive(p, x);
            return true;
        }
        if (System.currentTimeMillis() - x.thrownAt < THROW_GUARD_MS) return true;     // 던진 그 클릭이 새 납치가 되지 않게
        if (x.driving) {
            carShot(p, d, x, true);
            return true;
        }
        return false;
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        switch (slot) {
            case S_RAPID, S_SPREAD, S_PIERCE, S_HEAVY -> bowLeft(p, d, x, slot, true);
            case S_WHIP -> whipLeft(p, d, x);
            case S_CAR -> carLeft(p, d, x);
            case S_TRAP -> startTrap(p, d, x);
            default -> { }
        }
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onRightClick(player, manager);
        Extra x = extra(player);
        Data d = data.get(player.getUniqueId());
        int slot = player.getInventory().getHeldItemSlot();
        if (x.driving) return true;
        if (slot <= S_HEAVY && x.sideLeft > 0) return true;     // 강사 자세 (장전된 석궁) 중 우클릭 X
        if (slot <= S_HEAVY) {
            startDraw(player, x, slot);
            return false;                       // 취소하지 않음 = 활을 실제로 당김 (consumable)
        }
        if (!manager.isFreshRightClick(player)) return true;
        switch (slot) {
            case S_WHIP -> {
                if (d != null) markAction(d);
                Grapple.use(player, manager);
            }
            case S_CAR -> selfDestruct(player, x);
            default -> { }
        }
        return true;
    }

    // =========================================================================
    // 공통 사격
    // =========================================================================

    private static Predicate<Entity> targets(Player p) {
        return Hitscan.targets(p);
    }

    /** 운전 중이면 활 위치 = 눈 앞 (손 위치가 의자 기준이라) */
    private Location muzzleOf(Player p, int slot, double len) {
        Extra x = extras.get(p.getUniqueId());
        if (x != null && x.driving) return p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(0.6)).add(0, -0.2, 0);
        return muzzle(p, weaponAt(slot), len);
    }

    // =========================================================================
    // 1~4 활
    // =========================================================================

    /** 화살 n 개 쓰기 (모자라면 있는 만큼). 쓴 개수 */
    private int takeArrows(Player p, Extra x, int n) {
        // 돌려받는 수 = 최대 화살의 25 · 50 · 75% 까지 (꽉 차기 전에 조금씩 충전한 화살 · 다중 발사 덤 알로 맞힌 수가 더 쌓여도)
        if (x.arrows <= 0) x.arrows += Math.min(x.inf.refund(p, maxArrows(p)), AbilityUtil.infinityShare(p, maxArrows(p)));   // 무한 : 0발에서 쏘려 하면 (날아가던 화살까지 센 뒤) 한 번, 자동 충전으로 꽉 차야 다시
        long now = System.currentTimeMillis();
        if (has(p, INSTINCT) && now >= x.instinctReady && x.arrows >= maxArrows(p)) {      // 헌터의 직감
            x.instinctUntil = now + INSTINCT_MS.l();
            x.instinctReady = now + INSTINCT_CD_MS.l();
            p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
        }
        if (now < x.instinctUntil) {
            x.lastArrowUse = now;
            return n;
        }
        int got = Math.min(n, x.arrows);
        if (got <= 0) {
            x.noArrowUntil = System.currentTimeMillis() + NO_ARROW_SHOW_MS;      // 액션바를 바꾸지 않고 맨 오른쪽에
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.4f);
            return 0;
        }
        x.arrows -= got;
        x.lastArrowUse = System.currentTimeMillis();
        return got;
    }

    private static int maxDashes(Player p) {
        return DASH_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / DASH_PER_AP.d());
    }

    /** 단계 · 차지율 유지 (칸 바꿈 · 2초) · 화살 충전 · 중사 당기기 · 대시 · 손 내리기 */
    private void tickBow(Player p, Extra x, long now) {
        int slot = p.getInventory().getHeldItemSlot();
        // 관통활을 들고 있는 동안 이동속도 50% (setWalkSpeed → 시야 변화 X, 작업 규칙 13)
        boolean slow = slot == S_PIERCE && !x.driving && inStance(p);
        if (slow != PlayerSpeed.has(p, PIERCE_SLOW)) {
            if (slow) PlayerSpeed.slow(p, PIERCE_SLOW, PIERCE_WALK.d());      // 점프로도 못 피함 (2026-12-03)
            else PlayerSpeed.clear(p, PIERCE_SLOW);
        }
        if (x.chargeSlot != slot) {
            x.stage = 0;
            x.count = 0;
            x.charge = 0;
            x.powerUntil = 0;
            x.chargeSlot = slot;
            x.drawing = false;
        }
        if (x.drawing) {
            if (!inStance(p) || !p.isHandRaised() || x.driving) {
                x.drawing = false;                          // 칸을 바꾸는 등으로 끊김
            } else {
                x.draw = Math.min(100, x.draw + DRAW_PER_TICK.d() / AbilityUtil.attackIntervalMult(p));   // 당기기 = 공격속도 비례 (2026-12-01)
                x.lastActive = now;                            // 대시 회복만 멈춤 (단계는 당기기만으로 유지 X)
                tickDashInput(p, x, now);
            }
        }
        x.jumpPrev = p.getCurrentInput().isJump();
        if (now - x.lastAttack >= STAGE_KEEP_MS.l()) {
            x.stage = 0;
            x.count = 0;
            x.charge = 0;
        }
        // 화살 충전 : 5초 안 쓰면 0.1초당 1발
        int max = maxArrows(p);
        if (x.arrows > max) x.arrows = max;
        if (x.arrows < max && now - x.lastArrowUse >= AbilityUtil.quick(p, ARROW_IDLE_MS.l() - (has(p, QUICK) ? QUICK_IDLE_MS.l() : 0)) && now >= x.nextRegen) {
            x.arrows++;
            x.nextRegen = now + AbilityUtil.quick(p, ARROW_REGEN_MS.l());   // 빠른 장전
            if (x.arrows >= max) x.inf.rearm(p);                  // 자동 충전으로 꽉 참 → 무한 다시 셈
        }
        // 대시 회복 : 공격 · 대시 · 당기기 · 강사 없이 5초 → 3초마다 1
        int dmax = maxDashes(p);
        if (x.dashes < 0 || x.dashes > dmax) x.dashes = Math.min(dmax, Math.max(0, x.dashes < 0 ? dmax : x.dashes));
        if (x.dashes < dmax && now - x.lastActive >= DASH_IDLE_MS.l()) {
            if (x.nextDashRegen < x.lastActive + DASH_IDLE_MS.l()) x.nextDashRegen = x.lastActive + DASH_IDLE_MS.l() + DASH_REGEN_MS.l();
            if (now >= x.nextDashRegen) {
                x.dashes++;
                x.nextDashRegen = now + DASH_REGEN_MS.l();
            }
        }
        // 대시 이동 (수평)
        if (x.dashLeft > 0) {
            x.dashLeft--;
            p.setVelocity(x.dashVel.clone());
            p.setFallDistance(0);
        }
        // 쏠 때 든 손 내리기
        if (x.raised && --x.raiseLeft <= 0) {
            x.raised = false;
            if (!x.drawing && p.hasActiveItem()) p.clearActiveItem();
        }
        // 강사 때 눕힌 활 되돌리기
        if (x.sideLeft > 0 && --x.sideLeft == 0) setSide(p, x.sideSlot, false);
    }

    /** 당기는 중 방향키 + 점프 = 그 방향으로 수평 대시 (당길 때마다 1번) */
    private void tickDashInput(Player p, Extra x, long now) {
        Input in = p.getCurrentInput();
        if (!in.isJump() || x.jumpPrev || x.dashedThisDraw) return;
        int fwd = (in.isForward() ? 1 : 0) - (in.isBackward() ? 1 : 0);
        int side = (in.isRight() ? 1 : 0) - (in.isLeft() ? 1 : 0);
        if (fwd == 0 && side == 0) return;
        if (x.dashes <= 0) {
            plugin.getAbilityManager().coolSound(p);
            return;
        }
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        Vector dir = f.multiply(fwd).add(r.multiply(side));
        if (dir.lengthSquared() < 1e-6) return;
        // 관통활 = 대시 50%, 공중 = 50%, 관통활 + 공중 = 25% (2026-12-01)
        boolean pierce = p.getInventory().getHeldItemSlot() == S_PIERCE, air = !p.isOnGround();
        double mult = pierce && air ? 0.25 : pierce || air ? 0.5 : 1.0;
        x.dashVel = dir.normalize().multiply(DASH_DIST.d() * mult / DASH_TICKS.i());
        x.dashLeft = DASH_TICKS.i();
        x.dashes--;
        x.dashedThisDraw = true;
        x.lastActive = now;
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.4f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.2, 0), 8, 0.3, 0.05, 0.3, 0.03);
    }

    /** 당기는 중엔 점프 X (점프 키 = 대시) */
    @EventHandler(ignoreCancelled = true)
    public void onBowJump(com.destroystokyo.paper.event.player.PlayerJumpEvent event) {
        Extra x = extras.get(event.getPlayer().getUniqueId());
        if (x != null && x.drawing && inStance(event.getPlayer())) event.setCancelled(true);
    }

    /** 우클릭 = 당기는 모습만 (중사활은 끝까지 당겨 놓으면 발사) */
    private void startDraw(Player p, Extra x, int slot) {
        if (x.drawing) return;
        long now = System.currentTimeMillis();
        x.drawing = true;
        x.raised = false;
        x.volleyLeft = 0;
        // 관통 = 저장된 차지율부터 (우클릭 사격 뒤 5초 안이면 0%), 나머지 = 0 부터
        x.draw = 0;                                          // 단계에서 시작하는 % 없음 (관통도 0 부터)
        x.dashedThisDraw = false;
        x.lastActive = now;
        Data d = data.get(p.getUniqueId());
        if (d != null) markAction(d);
    }

    /**
     * 놓기 (2026-12-01 2차) : 연사 · 확산 = 끝까지 당겼으면 통상 1발 125% / 관통 = 예전 우클릭 (100% + 당긴 차지율 %, 관통, 2초마다) / 중사 = 끝까지 당겼으면 발사.
     * 덜 당기면 (관통 빼고) 취소
     */
    @EventHandler
    public void onReleaseBow(io.papermc.paper.event.player.PlayerStopUsingItemEvent event) {
        Player p = event.getPlayer();
        Extra x = extras.get(p.getUniqueId());
        if (x == null || !x.drawing || !inStance(p)) return;
        x.drawing = false;
        int slot = p.getInventory().getHeldItemSlot();
        if (slot > S_HEAVY || !isWeaponItem(event.getItem())) return;
        long now = System.currentTimeMillis();
        AbilityManager m = plugin.getAbilityManager();
        Data d = data.get(p.getUniqueId());
        if (slot == S_PIERCE) {
            if (now < x.nextPierceShot) {
                m.coolSound(p);
                return;
            }
            if (takeArrows(p, x, 1) == 0) return;
            if (d != null) markAction(d);
            double charge = x.draw;
            x.nextPierceShot = now + AbilityUtil.attackInterval(p, PIERCE_SHOT_GAP_MS.l());
            x.lastPierceShot = now;
            x.lastAttack = now;
            x.lastActive = now;
            x.chargeSlot = slot;
            advanceStage(x);                                     // 우클릭으로 '쏘면' 단계 +1
            Arrow a = arrow(p, muzzleOf(p, slot, BOW_MUZZLE), p.getEyeLocation().getDirection().normalize().multiply(PIERCE_SPEED.d()),
                    PIERCE_RANGE.d(), atk(p) * (PIERCE_POWER.d() + charge / 100.0));
            a.pierce = true;
            bowSound(p, 0.6f, 1.6f);
            p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.6f);
            return;
        }
        if (x.draw < 100) {
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.6f);
            return;
        }
        if (slot == S_HEAVY) {
            if (now < x.nextHeavy) {
                m.coolSound(p);
                return;
            }
            if (d != null) markAction(d);
            fireHeavy(p, x, now);
            return;
        }
        // 연사 · 확산 통상
        if (takeArrows(p, x, 1) == 0) return;
        if (d != null) markAction(d);
        x.lastAttack = now;
        x.lastActive = now;
        x.chargeSlot = slot;
        advanceStage(x);                                         // 우클릭으로 '쏘면' 단계 +1
        arrow(p, muzzleOf(p, slot, BOW_MUZZLE), p.getEyeLocation().getDirection().normalize().multiply(ARROW_SPEED.d()), NORMAL_RANGE.d(),
                atk(p) * NORMAL_DMG.d());
        bowSound(p, 1.0f, 1.0f);
    }

    /** 좌클릭 뒤 단계 올리기 : 0→1→2→3, 3단계에선 카운트 +1 → 4가 되면 1단계 · 카운트 0 */
    private static void advanceStage(Extra x) {
        if (x.stage < 3) {
            x.stage++;
            x.count = 0;
        } else if (++x.count >= 4) {
            x.stage = 1;
            x.count = 0;
        }
    }

    /** 활 · 석궁을 들고 무장하면 화살당 피해 기준, 다른 무기면 그 무기 공격력 (2026-12-03) */
    @Override
    protected double stanceAttack(Player p) {
        return StatBridge.getBowAttack(p);
    }

    /** 좌클릭 (notify = 새로 누름, 운전 중 점프 키 포함) */
    private void bowLeft(Player p, Data d, Extra x, int slot, boolean notify) {
        long now = System.currentTimeMillis();
        if (x.drawing) return;
        if (x.sideLeft > 0) endSide(p, x);                   // 강사 자세 중 좌클릭 = 자세 풀고 평타
        switch (slot) {
            case S_RAPID, S_SPREAD -> {
                if (now < x.nextVolley || x.volleyLeft > 0) return;
                int got = takeArrows(p, x, LEFT_ARROWS.i(x.stage));
                if (got == 0) return;
                markAction(d);
                x.nextVolley = now + AbilityUtil.attackInterval(p, VOLLEY_GAP_MS.l());   // 공격속도 (2026-12-01)
                x.lastAttack = now;
                x.lastActive = now;
                x.chargeSlot = slot;
                x.powerUntil = now + POWER_WINDOW_MS.l();
                x.powerFrom = now + POWER_DELAY_MS.l();
                advanceStage(x);
                raiseHand(p, x, slot == S_RAPID ? got + RAISE_TICKS : RAISE_TICKS);
                if (slot == S_RAPID) {
                    x.volleyLeft = got;
                    x.volleyFree = now < x.instinctUntil;
                    x.volleyTotal = got;
                    x.volleyIndex = 0;
                    tickVolley(p, x);                          // 첫 발은 바로
                } else {
                    fan(p, got);
                }
            }
            case S_PIERCE -> {
                if (x.driving) {
                    if (notify) x.noPierceUntil = now + NO_ARROW_SHOW_MS;
                    return;
                }
                if (now < x.nextPierce) return;
                if (takeArrows(p, x, 1) == 0) return;
                markAction(d);
                double dmg = pierceLeftDmg(p, x);
                x.nextPierce = now + AbilityUtil.attackInterval(p, PIERCE_GAP_MS.l());
                x.lastAttack = now;
                x.lastActive = now;
                x.chargeSlot = slot;
                x.powerUntil = now + POWER_WINDOW_MS.l();
                x.powerFrom = now + POWER_DELAY_MS.l();
                advanceStage(x);                                 // 관통도 단계 (2026-12-01)
                raiseHand(p, x, RAISE_TICKS);
                Arrow a = arrow(p, muzzleOf(p, slot, BOW_MUZZLE), p.getEyeLocation().getDirection().normalize().multiply(PIERCE_SPEED.d()),
                        PIERCE_RANGE.d(), dmg);
                a.pierce = true;
                bowSound(p, 0.8f, 1.4f);
            }
            case S_HEAVY -> {
                if (!x.driving) return;                         // 중사활 = 우클릭으로 당겨서만 (운전 중엔 점프 키로)
                if (now < x.nextHeavy) {
                    if (notify) plugin.getAbilityManager().coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
                    return;
                }
                markAction(d);
                fireHeavy(p, x, now);
            }
            default -> { }
        }
    }

    /** 관통 좌클릭 발당 피해 = (75% + 차지율 절반 %) × 0.75 */
    private double pierceLeftDmg(Player p, Extra x) {
        return atk(p) * (PIERCE_BASE.d() + x.stage * PIERCE_PER_STAGE.d()) * PIERCE_LEFT_MULT.d();
    }

    private static int stageOf(Extra x, int slot) {
        return x.stage;
    }

    /** F = 강사 (연사 · 확산 · 관통). 같은 활 좌클릭 뒤 2초 안에만, 쓰면 다시 좌클릭 필요. 당기던 건 취소 */
    private void power(Player p, Extra x, int slot) {
        long now = System.currentTimeMillis();
        if (x.chargeSlot == slot && now < x.powerFrom) return;      // 좌클릭 직후 0.15초
        if (x.chargeSlot != slot || now > x.powerUntil) {
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 0.6f);
            return;
        }
        int st = stageOf(x, slot);
        int got = takeArrows(p, x, POWER_PELLETS.i(st));
        if (got == 0) return;
        if (has(p, STRING)) got = (int) Math.round(got * STRING_MULT.d());   // 금은보화로 이루어진 현 : 3 · 4 · 5 · 6 → 5 · 6 · 8 · 9
        int pellets = got + (AbilityUtil.multishot(p) ? 2 : 0);   // 다중 발사 : 강사 산탄 +2 (화살 소모 X)
        if (x.drawing || p.hasActiveItem()) {
            x.drawing = false;
            p.clearActiveItem();                               // 당기던 것 강제 취소
        }
        Data d = data.get(p.getUniqueId());
        if (d != null) markAction(d);
        x.powerUntil = 0;
        x.lastAttack = now;
        x.lastActive = now;
        if (x.stage == 3 && x.count == 3) x.count--;          // 3단계 카운트 3 일 때만 −1
        // 활을 가로로 눕혀 잠깐 들기
        if (x.sideLeft > 0) endSide(p, x);
        setSide(p, slot, true);
        x.sideSlot = slot;
        x.sideLeft = SIDE_TICKS;
        Location from = muzzleOf(p, slot, BOW_MUZZLE);
        Vector look = p.getEyeLocation().getDirection().normalize();
        Volley v = new Volley();
        v.sumAtEnd = true;
        v.power = true;
        v.owner = p.getUniqueId();
        if (slot == S_PIERCE) {
            v.dot = true;
            double dmg = atk(p) * POWER_DMG_PIERCE.d();
            for (int i = 0; i < pellets; i++) {
                Arrow a = arrow(p, from, Hitscan.spread(look, POWER_SPREAD.d()).multiply(PIERCE_SPEED.d()), PIERCE_RANGE.d(), dmg).volley(v);
                a.pierce = true;
                a.origin = from.toVector();
            }
            p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.6f);
        } else {
            boolean spr = slot == S_SPREAD;
            double dmg = atk(p) * (spr ? POWER_DMG_SPREAD.d() : POWER_DMG_RAPID.d());
            for (int i = 0; i < pellets; i++) {
                Arrow a = arrow(p, from, Hitscan.spread(look, spr ? spreadPowerSpread() : POWER_SPREAD.d()).multiply(ARROW_SPEED.d()), POWER_RANGE.d(), dmg).volley(v);
                a.origin = from.toVector();
                if (spr) a.fallPer2m = SPREAD_POWER_FALL_PER_2M.d();
            }
        }
        bowSound(p, 1.0f, 0.7f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 0.6f, 1.4f);
    }

    /**
     * 강사 자세 (2026-12-01) : 그 칸 아이템을 잠깐 '장전된 석궁' (모양 = hunter_bows:<이름>_side) 으로 바꿈 → 손을 들어 겨누는 자세가
     * 서버가 바꿀 때까지 유지됨 (사용 중 강제는 클라이언트가 바로 놓아 버려서 1틱만 보였음). 되돌릴 땐 원래 활 아이템으로
     */
    private void setSide(Player p, int slot, boolean side) {
        if (slot < 0 || slot > S_HEAVY || !inStance(p)) return;
        Weapon w = weaponAt(slot);
        if (w == null || !isWeaponItem(p.getInventory().getItem(slot))) return;
        if (!side) {
            setWeaponItem(p, w);
            return;
        }
        org.bukkit.inventory.ItemStack cb = weaponItem(w).withType(Material.CROSSBOW);
        cb.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.CONSUMABLE);
        org.bukkit.inventory.meta.CrossbowMeta cm = (org.bukkit.inventory.meta.CrossbowMeta) cb.getItemMeta();
        cm.addChargedProjectile(new org.bukkit.inventory.ItemStack(Material.ARROW));
        cm.setItemModel(new NamespacedKey("hunter_bows", BOW_MODEL[slot] + "_side"));
        cb.setItemMeta(cm);
        p.getInventory().setItem(slot, cb);
    }

    /** 강사 자세 풀기 (시간 끝 · 좌클릭 · 칸 바꿈) */
    private void endSide(Player p, Extra x) {
        if (x.sideLeft <= 0) return;
        x.sideLeft = 0;
        setSide(p, x.sideSlot, false);
    }

    private void fireHeavy(Player p, Extra x, long now) {
        if (shootHeavy(p, x, now)) x.nextHeavy = now + AbilityUtil.attackInterval(p, HEAVY_GAP_MS.l());
    }

    private boolean shootHeavy(Player p, Extra x, long now) {
        if (takeArrows(p, x, 1) == 0) return false;
        x.lastActive = now;
        Arrow a = arrow(p, muzzleOf(p, S_HEAVY, BOW_MUZZLE), p.getEyeLocation().getDirection().normalize().multiply(HEAVY_SPEED.d()),
                HEAVY_RANGE.d(), atk(p) * HEAVY_DMG.d());
        a.gravity = HEAVY_GRAVITY.d();
        a.rootMs = HEAVY_ROOT_MS.l();
        bowSound(p, 1.2f, 0.6f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, 1.0f, 0.5f);
        return true;
    }

    /** 쏘는 동안 손 (활) 을 들어 올림 — 서버에서 '사용 중' 으로 만들었다가 내림 */
    private void raiseHand(Player p, Extra x, int ticks) {
        if (x.driving || p.getVehicle() != null) return;
        if (!p.hasActiveItem()) {
            try {
                p.startUsingItem(org.bukkit.inventory.EquipmentSlot.HAND);
            } catch (Throwable ignored) {
                return;
            }
        }
        x.raised = true;
        x.raiseLeft = Math.max(x.raiseLeft, ticks);
    }

    /** 연사 : 0.05초 (1틱) 간격, 원 위의 조금씩 다른 곳에서 출발해 10m 앞 한 점으로 모임 */
    private void tickVolley(Player p, Extra x) {
        if (x.volleyLeft <= 0) return;
        if (!inStance(p) || p.getInventory().getHeldItemSlot() != S_RAPID && !x.driving) {
            if (!x.volleyFree) x.arrows += x.volleyLeft;       // 못 쏜 화살은 돌려줌
            x.volleyLeft = 0;
            return;
        }
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        Location base = muzzleOf(p, S_RAPID, BOW_MUZZLE);
        Vector target = eye.toVector().add(look.clone().multiply(RAPID_CONVERGE.d()));
        Vector start = base.toVector();
        if (x.volleyTotal > 1) {
            Vector a = Math.abs(look.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
            Vector u = look.getCrossProduct(a).normalize(), w = look.getCrossProduct(u).normalize();
            double th = x.volleyIndex * 2 * Math.PI / x.volleyTotal + Math.PI / 2;
            start.add(u.multiply(Math.cos(th) * RAPID_RING)).add(w.multiply(Math.sin(th) * RAPID_RING));
        }
        Vector dir = target.clone().subtract(start).normalize();
        arrow(p, start.toLocation(p.getWorld()), dir.multiply(ARROW_SPEED.d()), RAPID_RANGE.d(), atk(p) * RAPID_DMG.d());
        bowSound(p, 0.5f, 1.5f + 0.05f * x.volleyIndex);
        x.volleyIndex++;
        x.volleyLeft--;
    }

    /** 확산 : 가로로 n 발 (가운데 + 좌우) */
    private void fan(Player p, int n) {
        Location eye = p.getEyeLocation();
        Location from = muzzleOf(p, S_SPREAD, BOW_MUZZLE);
        Volley v = new Volley();
        v.sumAtEnd = true;
        for (int i = 0; i < n; i++) {
            int k = (i + 1) / 2 * (i % 2 == 0 ? 1 : -1);      // 0, -1, +1, -2, +2 ...
            Location l = eye.clone();
            l.setYaw((float) (eye.getYaw() + k * SPREAD_DEG.d()));
            arrow(p, from, l.getDirection().normalize().multiply(ARROW_SPEED.d()), SPREAD_RANGE.d(), atk(p) * spreadDmg()).volley(v).origin = from.toVector();
        }
        bowSound(p, 0.9f, 1.1f);
    }

    private static void bowSound(Player p, float vol, float pitch) {
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ARROW_SHOOT, vol, pitch);
    }

    private Arrow arrow(Player p, Location from, Vector vel, double range, double dmg) {
        AbilityUtil.useWear(p, null);
        if (has(p, SOFT)) vel = vel.clone().multiply(1 + SOFT_SPEED.d() / 20.0 / vel.length());    // 부드러운 화살촉
        Arrow a = new Arrow();
        a.pc = new AbilityUtil.Pierce(p);
        a.owner = p.getUniqueId();
        a.world = p.getWorld();
        a.pos = from.toVector();
        a.vel = vel;
        a.left = range;
        a.range = range;
        a.water = new WaterShot(range);
        a.dmg = dmg;
        a.trail = TRAIL[Math.max(0, Math.min(3, p.getInventory().getHeldItemSlot()))];
        a.view = spawnArrow(p, from, vel);
        arrows.add(a);
        return a;
    }

    /** 날아가는 궤적 색 (연사 은색 · 확산 갈색 · 관통 초록 · 중사 보라) — 임의로 정한 값 */
    private static final Particle.DustOptions[] TRAIL = {
            new Particle.DustOptions(Color.fromRGB(215, 225, 240), 0.9f), new Particle.DustOptions(Color.fromRGB(240, 200, 130), 0.9f),
            new Particle.DustOptions(Color.fromRGB(120, 240, 150), 1.0f), new Particle.DustOptions(Color.fromRGB(200, 100, 255), 1.3f)};
    private static final double TRAIL_STEP = 0.35;

    /** 화살 하나 끝 (맞음 · 사거리 · 주인 없음). 확산 묶음이면 다 끝났을 때 대상마다 합계 피해 */
    private void finish(Arrow a, Map<UUID, Map<LivingEntity, Double>> pending) {
        a.view.remove();
        a.done = true;
        Volley v = a.volley;
        if (v == null || !v.sumAtEnd) return;
        if (--v.alive > 0) return;
        for (LivingEntity le : new ArrayList<>(v.hits.keySet())) settle(v, le, pending);
        v.sum.clear();
        v.hits.clear();
    }

    /**
     * 방법 2 (2026-12-01) : 묶음 화살 중 아직 날아가는 것이 모두 그 대상보다 멀리 지나갔으면 (더 맞힐 수 없음) 그 대상의 합계를 바로 넣음.
     * 거리 = 화살이 날아온 길이 vs 쏜 자리 ~ 대상 몸 (+ 여유 1.5m)
     */
    private void settleReady(Map<UUID, Map<LivingEntity, Double>> pending) {
        java.util.Set<Volley> vs = new HashSet<>();
        for (Arrow a : arrows) if (a.volley != null && a.volley.sumAtEnd && !a.volley.hits.isEmpty()) vs.add(a.volley);
        for (Volley v : vs) {
            for (LivingEntity le : new ArrayList<>(v.hits.keySet())) {
                if (le.getWorld() != v.members.get(0).world) {
                    settle(v, le, pending);
                    continue;
                }
                Arrow first = v.members.get(0);
                Vector origin = first.origin != null ? first.origin : null;
                double dist = origin == null ? 0 : le.getBoundingBox().getCenter().distance(origin) + le.getBoundingBox().getWidthX() + 1.5;
                boolean ready = true;
                for (Arrow m : v.members) {
                    if (m.done || m.hit.contains(le.getUniqueId())) continue;
                    if (origin == null || m.traveled < dist) {
                        ready = false;
                        break;
                    }
                }
                if (ready) settle(v, le, pending);
            }
        }
    }

    /** 한 대상의 묶음 합계 넣기 : 합계 한 번 (관통 = 3번 나눠) + 남은 알 수만큼 0.1 */
    private void settle(Volley v, LivingEntity le, Map<UUID, Map<LivingEntity, Double>> pending) {
        Integer n = v.hits.remove(le);
        Double total = v.sum.remove(le);
        if (n == null) return;
        double t = total == null ? 0 : total;
        int extra = n - 1;                                                     // 남은 알 = 0.1 피해 (무기 스택 소모)
        if (v.dot) {                                                           // 관통 : 합계를 3번에 나눈 뒤 0.1 피해들
            Dot dt = new Dot(v.owner, le, t / PIERCE_DOT_HITS.i());
            dt.tail = Math.max(0, extra);
            dt.volley = v;
            dots.add(dt);
            return;
        }
        if (t > 0 && v.power) powerHits.put(le, v);
        if (t > 0) pending.computeIfAbsent(v.owner, k -> new HashMap<>()).merge(le, t, Double::sum);
        if (extra > 0) stackTicks.merge(le, new Object[]{v.owner, extra}, (o, nn) -> new Object[]{o[0], (int) o[1] + (int) nn[1]});
    }

    /** 산탄 합계 피해 뒤에 넣는 0.1 피해들 (대상 → {주인, 횟수}) */
    private final Map<LivingEntity, Object[]> stackTicks = new HashMap<>();

    private void applyStackTicks() {
        if (stackTicks.isEmpty()) return;
        for (Map.Entry<LivingEntity, Object[]> en : stackTicks.entrySet()) {
            LivingEntity le = en.getKey();
            Player p = Bukkit.getPlayer((UUID) en.getValue()[0]);
            if (p == null) continue;
            if (!le.isDead()) org.ratta.minecraftCookieAbility.auric.AuricGear.consumeHits(p, le, (int) en.getValue()[1]);   // 피해 없이 스택만 (숫자 안 뜸)
        }
        stackTicks.clear();
    }

    /** 날아가는 화살 = 안 보이는 진짜 화살 (2026-12-04, 궤적 입자만 보임). 맞는 판정은 tickArrows 가 직접, 줍기 X */
    private static org.bukkit.entity.Arrow spawnArrow(Player p, Location at, Vector vel) {
        return at.getWorld().spawn(at, org.bukkit.entity.Arrow.class, e -> {
            e.setVisibleByDefault(false);
            e.setPersistent(false);
            e.setSilent(true);
            e.setGravity(false);
            e.setNoPhysics(true);
            e.setShooter(p);
            e.setDamage(0);
            e.setPickupStatus(org.bukkit.entity.AbstractArrow.PickupStatus.DISALLOWED);
            e.setVelocity(vel);
        });
    }

    /** 관통 강사 지속 피해 한 갈래 (0.2초 간격 3번) */
    private static final class Dot {
        final UUID owner;
        final LivingEntity target;
        final double each;
        int left = PIERCE_DOT_HITS.i(), wait = 0, tail;
        Volley volley;

        Dot(UUID owner, LivingEntity target, double each) {
            this.owner = owner;
            this.target = target;
            this.each = each;
        }
    }

    private final List<Dot> dots = new ArrayList<>();

    /** 이번 틱에 강사 (F) 로 맞은 대상 → 그 묶음 (소리를 한 번만 내려고) */
    private final Map<LivingEntity, Volley> powerHits = new HashMap<>();

    /** 강사 (F) 로 맞은 소리가 마지막으로 난 시각 (쏜 사람마다) */
    private final Map<UUID, Long> loudAt = new HashMap<>();

    /**
     * 강사 피해 : 묶음에서 처음 맞은 대상만, 그것도 1초에 한 번만 소리가 남 (나머지는 맞는 소리 없이 피해만).
     * 플레이어의 맞는 소리는 setSilent 를 무시함 (Player.playSound) → 무적 시간 중 '더 센 피해' 로 넣으면 (앞 피해 0) 피해는 그대로, 소리 · 빨간 표시만 안 남.
     * 빨간 표시는 따로, 맞은 사람 본인에게는 소리도 들려줌
     */
    private void hitOnceLoud(Volley v, LivingEntity le, Runnable damage) {
        boolean mute = v != null && v.power && (v.heardHit || System.currentTimeMillis() - loudAt.getOrDefault(v.owner, 0L) < POWER_SOUND_MS.l()), was = le.isSilent();
        if (v != null) v.heardHit = true;
        if (!mute) {
            if (v != null && v.power) loudAt.put(v.owner, System.currentTimeMillis());
            damage.run();
            return;
        }
        Player hurt = le instanceof Player q ? q : null;
        double before = le.getHealth() + le.getAbsorptionAmount();
        if (hurt != null) {
            hurt.setNoDamageTicks(hurt.getMaximumNoDamageTicks());
            hurt.setLastDamage(0);
        } else le.setSilent(true);
        try {
            damage.run();
        } finally {
            if (hurt == null) le.setSilent(was);
        }
        if (hurt != null && !hurt.isDead() && hurt.getHealth() + hurt.getAbsorptionAmount() < before) {
            hurt.playHurtAnimation(0);
            hurt.playSound(hurt.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 1f);
        }
    }

    private void tickDots() {
        for (Iterator<Dot> it = dots.iterator(); it.hasNext(); ) {
            Dot d = it.next();
            Player p = Bukkit.getPlayer(d.owner);
            if (p == null || d.target.isDead() || !d.target.isValid()) {
                it.remove();
                continue;
            }
            if (d.wait-- > 0) continue;
            d.target.setNoDamageTicks(0);
            try (var look = d.volley != null && d.volley.power ? DamageLook.special(p) : DamageLook.minor(p)) {    // 관통 강사 (F) 도 특수직접 (사용자)
                hitOnceLoud(d.volley, d.target, () -> AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(d.target, d.each * BOW_DAMAGE_MULT.d(), p, AbilityUtil.Kind.PROJECTILE_EXTRA)));
            }
            d.target.getWorld().spawnParticle(Particle.CRIT, d.target.getLocation().add(0, d.target.getHeight() * 0.6, 0), 3, 0.2, 0.2, 0.2, 0.05);
            d.wait = PIERCE_DOT_GAP.i() - 1;
            if (--d.left <= 0) {
                if (!d.target.isDead()) org.ratta.minecraftCookieAbility.auric.AuricGear.consumeHits(p, d.target, d.tail);
                it.remove();
            }
        }
    }

    /** 지시자의 채찍 : 표식 대상 쪽으로 틱마다 남은 각도의 50% 꺾음. 앞쪽에 있고 남은 사거리 안일 때만, 이미 맞혔으면 X */
    private void homing(Arrow a) {
        Extra x = extras.get(a.owner);
        if (x == null || x.mark == null || System.currentTimeMillis() >= x.markUntil || a.hit.contains(x.mark)) return;
        if (!(Bukkit.getEntity(x.mark) instanceof LivingEntity le) || le.isDead() || le.getWorld() != a.world) return;
        Vector to = le.getBoundingBox().getCenter().subtract(a.pos);
        double dist = to.length();
        if (dist < 0.1 || dist > a.left + 1 || a.vel.dot(to) <= 0) return;
        Vector axis = a.vel.getCrossProduct(to);
        if (axis.lengthSquared() < 1e-9) return;
        a.vel.rotateAroundNonUnitAxis(axis.normalize(), a.vel.angle(to) * MARK_HOMING.d());
    }

    /** 도탄 마법 : 벽에 맞은 자리에서 튕겨 나가는 새 화살 (묶음에서 빠짐, 맞힌 기록은 새로). 못 튕기면 null */
    private Arrow bounce(Player p, Arrow a, RayTraceResult wall, double len) {
        if (a.bounces >= BOUNCE_MAX.i() || wall.getHitBlockFace() == null || !has(p, BOUNCE)) return null;
        Vector n = wall.getHitBlockFace().getDirection();
        double into = a.vel.dot(n);
        if (into >= 0) return null;
        Arrow b = new Arrow();
        b.bounces = a.bounces + 1;
        b.owner = a.owner;
        b.world = a.world;
        b.pos = wall.getHitPosition().clone().add(n.clone().multiply(0.05));
        b.vel = a.vel.clone().subtract(n.clone().multiply(2 * into)).multiply(a.water.speed());
        b.gravity = a.gravity;
        b.left = Math.max(0, Math.min(a.left - len, a.water.range() - a.traveled - len)) + BOUNCE_RANGE.d();
        b.range = b.left;
        b.water = new WaterShot(b.left);
        b.dmg = a.dmg * a.water.damage() * Math.max(0, 1 - BOUNCE_LOSS.d() * b.bounces) / (1 - BOUNCE_LOSS.d() * a.bounces);
        if (a.fallPer2m > 0 && a.origin != null) {                  // 거리 감소는 튕긴 뒤에도 이어짐
            b.dmg *= Math.max(0, 1 - a.pos.distance(a.origin) / 2.0 * a.fallPer2m);
            b.fallPer2m = a.fallPer2m;
            b.origin = b.pos.clone();
        }
        b.pierce = a.pierce;
        b.pc = a.pc;
        b.rootMs = a.rootMs;
        b.trail = a.trail;
        b.view = spawnArrow(p, b.pos.toLocation(b.world), b.vel);
        b.world.playSound(b.pos.toLocation(b.world), Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.5f, 1.6f);
        return b;
    }

    /** 튕긴 화살이 맞힌 것 (합치지 않고 하나씩) */
    private record Ricochet(Player p, LivingEntity target, double dmg) {}

    /** 화살 이동 · 맞히기. 같은 틱에 맞은 피해는 대상별로 모아 한 번에 */
    private void tickArrows() {
        Map<UUID, Map<LivingEntity, Double>> pending = new HashMap<>();
        Map<LivingEntity, Long> roots = new HashMap<>();
        List<Arrow> bounced = new ArrayList<>();
        List<Ricochet> ricochets = new ArrayList<>();
        for (Iterator<Arrow> it = arrows.iterator(); it.hasNext(); ) {
            Arrow a = it.next();
            Player p = Bukkit.getPlayer(a.owner);
            if (p == null || p.getWorld() != a.world || a.left <= 0
                    || a.view.isDead() && a.world.isChunkLoaded(a.pos.getBlockX() >> 4, a.pos.getBlockZ() >> 4)) {      // 화살이 부서짐 (34번 등)
                finish(a, pending);
                it.remove();
                continue;
            }
            a.vel.setY(a.vel.getY() - a.gravity);
            homing(a);
            double step = Math.min(a.vel.length() * a.water.speed(), a.left);
            Vector dir = a.vel.clone().normalize();
            Location from = a.pos.toLocation(a.world);
            RayTraceResult blockHit = a.world.rayTraceBlocks(from, dir, step, FluidCollisionMode.NEVER, true);
            double len = blockHit != null ? blockHit.getHitPosition().distance(a.pos) : step;
            boolean stop = blockHit != null, entityStop = false;
            // 엔티티 (관통이면 지나가며 모두)
            Predicate<Entity> filter = targets(p).and(e -> !a.hit.contains(e.getUniqueId()));
            boolean pass = a.pierce || a.pc.canPass();
            RayTraceResult first = pass || len <= 1e-6 ? null : a.world.rayTraceEntities(from, dir, len, 0.1, filter);
            Vector next = first != null ? first.getHitPosition() : a.pos.clone().add(dir.clone().multiply(len));
            if (!a.water.advance(a.world, a.pos, next) && (a.water.range() < a.range || a.water.speed() < WaterShot.MIN_SPEED)) {
                finish(a, pending);
                it.remove();
                continue;
            }
            Vector cur = a.pos.clone();
            double rest = len;
            while (rest > 1e-6) {
                RayTraceResult eh = pass ? a.world.rayTraceEntities(cur.toLocation(a.world), dir, rest, 0.1, filter) : first;
                if (eh == null || !(eh.getHitEntity() instanceof LivingEntity le)) break;
                a.hit.add(le.getUniqueId());
                if (a.hit.size() == 1 && a.bounces == 0) AbilityUtil.addRangedHits(p, 1);   // 무한 : 화살 · 산탄 알마다 1 (여럿을 뚫어도 1, 피해는 대상별로 합쳐 한 번이라 따로 셈)
                double dmg = a.dmg * (a.pierce ? AbilityUtil.pierceStack(p, a.hit.size() - 1) : a.pc.mult());   // 관통 인챈트
                if (a.fallPer2m > 0 && a.origin != null) {
                    double dist = eh.getHitPosition().distance(a.origin);
                    dmg *= Math.max(0, 1 - dist / 2.0 * a.fallPer2m);
                }
                if (a.volley != null) a.volley.hits.merge(le, 1, Integer::sum);
                if (a.volley != null) {
                    double done = a.volley.dealt.getOrDefault(le.getUniqueId(), 0.0);
                    dmg = Math.max(0, Math.min(dmg, a.volley.cap - done));
                    a.volley.dealt.put(le.getUniqueId(), done + dmg);
                }
                dmg *= a.water.damage();
                if (a.bounces > 0) {
                    if (dmg > 0) ricochets.add(new Ricochet(p, le, dmg));
                } else if (dmg > 0 && a.dot) {
                    dots.add(new Dot(a.owner, le, dmg / PIERCE_DOT_HITS.i()));          // 관통 강사 = 0.2초 간격 3번 (겹침 허용)
                } else if (dmg > 0) {
                    if (a.volley != null && a.volley.sumAtEnd) a.volley.sum.merge(le, dmg, Double::sum);   // 확산 · 강사 = 다 맞은 뒤 합계로
                    else pending.computeIfAbsent(a.owner, k -> new HashMap<>()).merge(le, dmg, Double::sum);
                }
                if (a.rootMs > 0) roots.merge(le, a.rootMs, Math::max);
                Vector hp = eh.getHitPosition();
                a.world.spawnParticle(Particle.CRIT, hp.getX(), hp.getY(), hp.getZ(), 4, 0.1, 0.1, 0.1, 0.1);
                if (!a.pierce && !a.pc.after(le)) {
                    len = hp.distance(a.pos);
                    stop = true;
                    entityStop = true;
                    break;
                }
                rest -= hp.distance(cur) + 0.05;
                cur = hp.clone().add(dir.clone().multiply(0.05));
            }
            Vector end = a.pos.clone().add(dir.clone().multiply(len));
            // 궤적 : 지나온 길에 촘촘하게 색 입자 (멀리서도 보이게 force)
            for (double t = 0; t < len; t += TRAIL_STEP) {
                Vector pt = a.pos.clone().add(dir.clone().multiply(t));
                a.world.spawnParticle(Particle.DUST, pt.toLocation(a.world), 1, 0, 0, 0, 0, a.trail, true);
            }
            a.world.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 1, 0, 0, 0, 0);
            a.pos = end;
            a.left -= len;
            a.traveled += len;
            if (!entityStop && blockHit != null && blockHit.getHitBlock() != null) {
                a.world.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 3, 0.05, 0.05, 0.05, 0, blockHit.getHitBlock().getBlockData());
                boolean power = a.volley != null && a.volley.power;
                if (!power || !a.volley.heardBlock) a.world.playSound(end.toLocation(a.world), Sound.ENTITY_ARROW_HIT, 0.5f, 1.2f);
                if (power) a.volley.heardBlock = true;
                Arrow b = bounce(p, a, blockHit, 0);                // 위에서 이미 이동한 거리를 뺐음
                if (b != null) bounced.add(b);
            }
            if (stop || a.left <= 1e-6) {
                finish(a, pending);
                it.remove();
                continue;
            }
            if (a.view.isValid()) {
                a.view.teleport(end.toLocation(a.world));
                a.view.setVelocity(a.vel.clone().multiply(a.water.speed()));
            }
        }
        arrows.addAll(bounced);
        settleReady(pending);                                  // 더 맞을 알이 없는 대상은 바로
        for (Map.Entry<UUID, Map<LivingEntity, Double>> en : pending.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            for (Map.Entry<LivingEntity, Double> h : en.getValue().entrySet()) {
                LivingEntity le = h.getKey();
                if (le.isDead()) continue;
                le.setNoDamageTicks(0);
                Volley pv = powerHits.get(le);
                try (var look = DamageLook.special(p, pv != null)) {
                    hitOnceLoud(pv, le, () -> AbilityUtil.noRangedCount(() -> AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(le, h.getValue() * BOW_DAMAGE_MULT.d(), p, AbilityUtil.Kind.PROJECTILE))));   // 맞은 알 합계 × 0.9 (무한은 위에서 알마다 셈)
                }
                if (pv == null) p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.4f, 1.2f);   // 강사 (F) 는 띵 소리 X (사용자 2026-12-30)
            }
        }
        powerHits.clear();
        for (Ricochet r : ricochets) {
            if (r.target().isDead()) continue;
            r.target().setNoDamageTicks(0);
            try (var look = DamageLook.minor(r.p())) {
                AbilityUtil.noRangedCount(() -> AbilityUtil.withKnockback(0, () ->
                        AbilityUtil.abilityDamage(r.target(), r.dmg() * BOW_DAMAGE_MULT.d(), r.p(), AbilityUtil.Kind.PROJECTILE_EXTRA)));
            }
        }
        for (Map.Entry<LivingEntity, Long> en : roots.entrySet()) {
            if (en.getKey().isDead()) continue;
            Root.apply(en.getKey(), en.getValue());
            Root.disarm(en.getKey(), en.getValue());          // 중사활 : 속박 + 무장해제 (2026-12-01)
        }
        applyStackTicks();                                     // 합계 피해 (위) 뒤에
        tickDots();
    }

    // =========================================================================
    // 5 채찍 · 납치
    // =========================================================================

    private static double whipMax(Player p) {
        return WHIP_MAX_BASE.d() + Math.floor(StatBridge.getMagic(p) / WHIP_MAX_AP.d());
    }

    private static boolean whipReady(Extra x, long now) {
        return x.holdingWhip && now - x.drawnAt >= WHIP_READY_MS.l();
    }

    /** 채찍 칸을 들고 있으면 1초 준비 뒤 m 차지, 놓으면 0m */
    private void tickWhipCharge(Player p, Extra x, long now) {
        boolean holding = inStance(p) && !x.driving && p.getInventory().getHeldItemSlot() == S_WHIP;
        if (!holding) {
            x.holdingWhip = false;
            x.whipCharge = 0;
            return;
        }
        if (!x.holdingWhip) {
            x.holdingWhip = true;
            x.drawnAt = now;
            x.whipCharge = 0;
        }
        if (whipReady(x, now)) {
            double grow = WHIP_GROW_BASE.d() + Math.floor(StatBridge.getMagic(p) / WHIP_GROW_AP.d());
            x.whipCharge = Math.min(whipMax(p), x.whipCharge + grow / 20.0);
        }
    }

    private void notReady(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 0.6f);
    }

    /** 좌클릭 = 납치 채찍 (사거리 = 차지한 m, 차지의 50% 소모). 쿨타임 4초 = 빗나가면 지금부터, 잡으면 던지거나 풀린 뒤부터. 채찍 피해는 없음 */
    private void whipLeft(Player p, Data d, Extra x) {
        long now = System.currentTimeMillis();
        if (!whipReady(x, now)) {
            notReady(p);
            return;
        }
        if (x.captive != null) return;
        if (now < x.kidnapReady) {
            plugin.getAbilityManager().coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        markAction(d);
        double range = Math.max(1, x.whipCharge);
        x.whipCharge = Math.max(0, x.whipCharge - Math.round(x.whipCharge * KIDNAP_COST.d()));
        x.kidnapReady = now + KIDNAP_CD_MS.l();
        throwWhip(p, range, true, false);
    }

    private void throwWhip(Player p, double range, boolean kidnap, boolean toCar) {
        Whip wh = new Whip();
        wh.owner = p.getUniqueId();
        wh.world = p.getWorld();
        wh.pos = p.getEyeLocation().toVector();
        wh.dir = p.getEyeLocation().getDirection().normalize();
        wh.range = range;
        wh.kidnap = kidnap;
        wh.toCar = toCar;
        wh.atk = atk(p);
        wh.rope = new RopeLine(p.getEyeLocation(), Material.BROWN_CONCRETE, 0.07f);
        whips.add(wh);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_FISHING_BOBBER_THROW, 1.0f, kidnap ? 0.7f : 1.2f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.6f, 1.6f);
    }

    /** 채찍 손잡이 끝 (줄이 나오는 곳) */
    private Location whipHand(Player p) {
        Extra x = extras.get(p.getUniqueId());
        if (x != null && x.driving) return p.getEyeLocation().add(0, -0.3, 0);
        Weapon w = weaponAt(S_WHIP);
        Data d = data.get(p.getUniqueId());
        Vector3f tip = heldRotation(p, w, d).transform(new Vector3f(0, 0, (w.pivotPx().z + 0.3f) * w.scale() / 16f));
        return heldLocation(p, w, d, true).add(tip.x, tip.y, tip.z);
    }

    private void tickWhips() {
        for (Iterator<Whip> it = whips.iterator(); it.hasNext(); ) {
            Whip wh = it.next();
            Player p = Bukkit.getPlayer(wh.owner);
            if (p == null || p.getWorld() != wh.world) {
                wh.rope.remove();
                it.remove();
                continue;
            }
            Location hand = whipHand(p);
            if (wh.retract >= 0) {
                // 줄 감기 : 끝을 손 쪽으로 당기며 사라짐
                Vector tip = wh.pos.clone().subtract(hand.toVector()).multiply(wh.retract / 4.0).add(hand.toVector());
                wh.rope.draw(hand, tip.toLocation(wh.world));
                if (--wh.retract < 0) {
                    wh.rope.remove();
                    it.remove();
                }
                continue;
            }
            double step = Math.min(WHIP_SPEED.d(), wh.range - wh.traveled);
            RayTraceResult hit = step > 1e-6 ? wh.world.rayTrace(wh.pos.toLocation(wh.world), wh.dir, step, FluidCollisionMode.NEVER, true, 0.25,
                    targets(p).and(e -> !ridesAnyCar(e))) : null;                // 차에 탄 대상은 무시하고 지나감
            Vector end = hit != null ? hit.getHitPosition() : wh.pos.clone().add(wh.dir.clone().multiply(step));
            wh.traveled += end.distance(wh.pos);
            wh.pos = end;
            wh.rope.draw(hand, end.toLocation(wh.world));
            if (hit != null) {
                if (hit.getHitEntity() instanceof LivingEntity le) whipHit(p, wh, le);
                else wh.world.playSound(end.toLocation(wh.world), Sound.ITEM_LEAD_TIED, 0.8f, 1.4f);
                wh.retract = 4;
            } else if (wh.traveled >= wh.range - 1e-6) {
                wh.world.playSound(end.toLocation(wh.world), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.8f);    // 허공 '탁'
                wh.retract = 4;
            }
        }
    }

    private void whipHit(Player p, Whip wh, LivingEntity le) {
        Location at = le.getLocation().add(0, le.getHeight() / 2, 0);
        wh.world.playSound(at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 1.3f);
        wh.world.playSound(at, Sound.ITEM_LEAD_TIED, 1.0f, 0.8f);
        wh.world.spawnParticle(Particle.CRIT, at, 8, 0.2, 0.3, 0.2, 0.15);
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        if (isCaptive(le.getUniqueId())) return;
        if (AbilityUtil.isCcImmune(le) || Cc.blocked(le, Cc.Type.KIDNAP)) return;   // 86번 돼지 탑승 등 납치 면역 · CC 중앙 관리
        if (wh.toCar) {
            if (x.car == null || !seatCaptive(x.car, le)) plugin.getAbilityManager().flashError(p, "차에 빈자리가 없습니다");
            else mark(p, x, le);
            return;
        }
        if (x.captive != null || x.driving) return;
        mark(p, x, le);
        // 일단 타! : 차가 12m 안이면 바로 차에 (빈자리가 없으면 평소처럼 끌고 다님)
        if (has(p, RIDE) && x.car != null && !x.car.ending && x.car.world == p.getWorld()
                && x.car.pos.distance(p.getLocation().toVector()) <= RIDE_RANGE.d() && seatCaptive(x.car, le)) return;
        if (le.getVehicle() != null) le.leaveVehicle();
        x.captive = le.getUniqueId();
        x.kidnapReady = Long.MAX_VALUE;            // 쿨타임은 던지거나 풀린 뒤부터
        x.captiveUntil = System.currentTimeMillis() + Cc.ms(le, Cc.Type.KIDNAP, KIDNAP_BASE_MS.l() + (long) (Math.floor(StatBridge.getMagic(p) / KIDNAP_AP_PER_S.d()) * 1000));
        if (le instanceof Player v) {
            AbilityUtil.silence(v.getUniqueId(), x.captiveUntil);
            v.sendActionBar(Component.text("납치당했습니다!", NamedTextColor.RED));
        }
    }

    /** 지시자의 채찍 : 납치한 대상에게 표식 (30초마다 한 번) */
    private void mark(Player p, Extra x, LivingEntity le) {
        long now = System.currentTimeMillis();
        if (!has(p, MARK) || now < x.markReady) return;
        endMark(p, x);
        x.mark = le.getUniqueId();
        x.markUntil = now + MARK_MS.l();
        x.markReady = now + MARK_CD_MS.l();
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.8f, 0.8f);
    }

    private static void endMark(Player p, Extra x) {
        if (x.mark == null) return;
        Entity e = Bukkit.getEntity(x.mark);
        if (p != null && e != null) ClientGlow.hide(p, e);
        x.mark = null;
        x.markUntil = 0;
    }

    /** 표식은 쏜 사람에게만 발광으로 보임 */
    private static void tickMark(Player p, Extra x, long now) {
        if (x.mark == null) return;
        Entity e = Bukkit.getEntity(x.mark);
        if (now >= x.markUntil || e != null && e.isDead()) endMark(p, x);
        else if (e != null && e.getWorld() == p.getWorld() && Bukkit.getCurrentTick() % 2 == 0) ClientGlow.show(p, e);
    }

    private boolean isCaptive(UUID id) {
        for (Extra x : extras.values()) {
            if (id.equals(x.captive)) return true;
            if (x.car != null && x.car.captives.contains(id)) return true;
        }
        return false;
    }

    /** 납치한 대상을 내 뒤에 붙여 둠 */
    private void tickCaptive(Player p, Extra x, long now) {
        if (x.captive == null) return;
        Entity e = Bukkit.getEntity(x.captive);
        if (!(e instanceof LivingEntity le) || le.isDead() || le.getWorld() != p.getWorld() || now >= x.captiveUntil || p.isDead() || x.driving) {
            releaseCaptive(x);
            return;
        }
        if (le.getVehicle() != null) le.leaveVehicle();
        // 뒤 → 왼뒤 · 오른뒤 → 왼쪽 · 오른쪽 → 머리 위 순서로 빈 곳 (벽이 있어도 나와 겹치지 않게)
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        Vector[] tries = {f.clone().multiply(-KIDNAP_BEHIND.d()), f.clone().multiply(-1.2).add(r.clone().multiply(-1.0)),
                f.clone().multiply(-1.2).add(r.clone().multiply(1.0)), r.clone().multiply(-1.4), r.clone().multiply(1.4),
                new Vector(0, p.getHeight() + 0.1, 0)};
        Location dest = null;
        for (Vector off : tries) {
            Location c = p.getLocation().add(off);
            BoundingBox box = le.getBoundingBox().shift(c.toVector().subtract(le.getLocation().toVector()));
            if (!p.getWorld().hasCollisionsIn(box) && !box.overlaps(p.getBoundingBox())) {
                dest = c;
                break;
            }
        }
        if (dest == null) dest = p.getLocation().add(f.clone().multiply(-KIDNAP_BEHIND.d()));
        keepLookTeleport(le, dest);
        le.setFallDistance(0);
        Cc.push(le, Cc.Type.KIDNAP, new Vector());
        if (le instanceof Player v) AbilityUtil.silence(v.getUniqueId(), x.captiveUntil);
        if (now % 500 < 50) p.getWorld().spawnParticle(Particle.DUST, le.getLocation().add(0, le.getHeight() + 0.3, 0), 3, 0.2, 0.1, 0.2, 0,
                new Particle.DustOptions(Color.fromRGB(120, 70, 30), 1.0f));
    }

    /** 위치만 옮김 — 플레이어는 보는 방향 (카메라) 을 건드리지 않음 (회전 = 상대 0) */
    private static void keepLookTeleport(LivingEntity le, Location dest) {
        if (le instanceof Player) {
            Location l = dest.clone();
            l.setYaw(0);
            l.setPitch(0);
            le.teleport(l, PlayerTeleportEvent.TeleportCause.PLUGIN, TeleportFlag.Relative.YAW, TeleportFlag.Relative.PITCH);
        } else {
            Location l = dest.clone();
            l.setYaw(le.getLocation().getYaw());
            l.setPitch(le.getLocation().getPitch());
            le.teleport(l);
        }
    }

    /** 납치 끝 (던지기 · 시간 끝 · 운전석 등) = 납치 쿨타임 4초 시작 */
    private void releaseCaptive(Extra x) {
        if (x.captive == null) return;
        AbilityUtil.unsilence(x.captive);
        x.captive = null;
        x.kidnapReady = System.currentTimeMillis() + KIDNAP_CD_MS.l();
    }

    /** 납치 중 좌클릭 = 바라보는 쪽으로 던짐 + 내 최대 체력 5% 회복 */
    private void throwCaptive(Player p, Extra x) {
        Entity e = Bukkit.getEntity(x.captive);
        releaseCaptive(x);
        x.thrownAt = System.currentTimeMillis();
        if (!(e instanceof LivingEntity le) || le.isDead()) return;
        // 겹쳐 있던 경우 : 내 앞쪽으로 빼고 던짐
        if (le.getBoundingBox().overlaps(p.getBoundingBox())) {
            Location front = p.getLocation().add(AbilityUtil.horizontalForward(p).multiply(0.8));
            if (!p.getWorld().hasCollisionsIn(le.getBoundingBox().shift(front.toVector().subtract(le.getLocation().toVector())))) {
                keepLookTeleport(le, front);
            }
        }
        Vector v = p.getEyeLocation().getDirection().normalize().multiply(THROW_SPEED.d());
        v.setY(Math.max(v.getY(), 0) + THROW_LIFT.d());
        Cc.push(le, Cc.Type.KIDNAP, v);
        AttributeInstance maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        double max = maxHp == null ? 20 : maxHp.getValue();
        p.setHealth(Math.min(max, p.getHealth() + max * KIDNAP_HEAL.d()));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST, 0.8f, 1.2f);
        p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 2, 0.3, 0.1, 0.3, 0);
    }

    /** 납치된 대상은 납치한 사람을 못 때림 (근접 · 투사체 · 능력 피해 모두) */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCaptiveHit(EntityDamageByEntityEvent event) {
        Entity src = event.getDamager();
        if (src instanceof Projectile proj && proj.getShooter() instanceof Entity sh) src = sh;
        UUID id = src.getUniqueId();
        Extra x = extras.get(event.getEntity().getUniqueId());
        if (x != null && (id.equals(x.captive) || (x.car != null && x.car.captives.contains(id)))) {
            event.setCancelled(true);
            return;
        }
        // 차에 납치된 대상은 그 차에 탄 사람 (누구든) 을 못 때림
        for (Extra o : extras.values()) {
            if (o.car != null && o.car.captives.contains(id) && ridesCar(o.car, event.getEntity())) {
                event.setCancelled(true);
                return;
            }
        }
    }

    /** 차에 납치된 엔티티가 받은 피해 누적 (50% 넘으면 내림) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCaptiveDamaged(EntityDamageEvent event) {
        UUID id = event.getEntity().getUniqueId();
        for (Extra o : extras.values()) {
            if (o.car != null && o.car.captiveDmg.containsKey(id)) o.car.captiveDmg.merge(id, event.getFinalDamage(), Double::sum);
        }
    }

    /** 차에 타고 있는지 (아무 차든) */
    private boolean ridesAnyCar(Entity e) {
        for (Extra o : extras.values()) if (o.car != null && ridesCar(o.car, e)) return true;
        return false;
    }

    /** 엔티티가 차에 탄 사람에게 준 피해의 25% 는 차 체력에서도 깎임 (차 주인 · 같은 차에 탄 사람이 준 피해는 X) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRiderHurt(EntityDamageByEntityEvent event) {
        Entity src = event.getDamager();
        if (src instanceof Projectile proj && proj.getShooter() instanceof Entity sh) src = sh;
        for (Extra o : extras.values()) {
            Car c = o.car;
            if (c == null || c.ending || !ridesCar(c, event.getEntity())) continue;
            if (src.getUniqueId().equals(c.owner) || ridesCar(c, src)) return;
            damageCar(c, event.getFinalDamage() * CAR_SHARE.d());
            return;
        }
    }

    /**
     * 납치한 대상이 나와 겹치면 좌클릭이 그 대상을 겨눈 것으로 처리되어 (상호작용 거리 0) 서버에 클릭이 안 옴.
     * → 팔 휘두르기 신호로도 던짐 (우클릭 직후 휘두르기는 제외)
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onSwingThrow(org.bukkit.event.player.PlayerAnimationEvent event) {
        Player p = event.getPlayer();
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.captive == null || !inStance(p)) return;
        if (event.getAnimationType() != org.bukkit.event.player.PlayerAnimationType.ARM_SWING) return;
        if (plugin.getAbilityManager().rightClickedWithin(p, 200)) return;
        Data d = data.get(p.getUniqueId());
        if (d != null) markAction(d);
        throwCaptive(p, x);
    }

    // =========================================================================
    // 4 클래식 차량
    // =========================================================================

    // ===== 7 덫 =====

    /** 2초 동안 못 움직이고 발밑에 설치. 무장이 끝나거나 죽으면 취소 */
    private void startTrap(Player p, Data d, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (x.placing != null) return;
        String why = !p.isOnGround() ? "땅 위에서만 설치할 수 있습니다" : traps.blocked(p, p.getLocation());
        if (why != null) {
            m.flashError(p, why);
            return;
        }
        markAction(d);
        Location at = p.getLocation().clone();
        at.setPitch(0);
        Root.hold(p, TRAP_HOLD);
        p.getWorld().playSound(at, Sound.BLOCK_CHAIN_PLACE, 1f, 0.8f);
        UUID id = p.getUniqueId();
        x.placing = new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                Player q = Bukkit.getPlayer(id);
                if (q == null || q.isDead() || !owns(q) || !inStance(q) || q.getWorld() != at.getWorld() || q.getLocation().distanceSquared(at) > 4) {
                    stopTrap(q, x);                          // 나감 · 죽음 · 무장 끝 · 끌려감
                    return;
                }
                if (++t % 8 == 0) q.getWorld().playSound(at, Sound.BLOCK_ANVIL_USE, 0.3f, 1.6f + t / 80f);
                if (t * 50L < TRAP_SETUP_MS.l()) return;
                stopTrap(q, x);
                String no = traps.blocked(q, at);
                if (no != null) m.flashError(q, no);
                else traps.place(q, at, atk(q));
                m.showActionBar(q);
            }
        };
        x.placing.runTaskTimer(plugin, 1L, 1L);
    }

    private static final String TRAP_HOLD = "cowboy_trap";

    private void stopTrap(Player p, Extra x) {
        if (x.placing == null) return;
        x.placing.cancel();
        x.placing = null;
        if (p != null) Root.release(p, TRAP_HOLD);
    }

    private void carLeft(Player p, Data d, Extra x) {
        markAction(d);
        Car c = x.car;
        if (c == null) {
            summonCar(p, x);
            return;
        }
        if (c.world != p.getWorld() || c.pos.distance(p.getLocation().toVector()) > CAR_BOARD_RANGE.d()) {
            plugin.getAbilityManager().flashError(p, "차가 너무 멉니다 (" + (int) CAR_BOARD_RANGE.d() + "m 안)");
            return;
        }
        boardDriver(p, x, c);
    }

    private static Quaternionf carRot(Car c) {
        return CubeModel.look((float) c.yaw, (float) -c.pitch).rotateZ((float) Math.toRadians(c.roll)).mul(CubeModel.X_TO_Z);
    }

    private static Vector local(Car c, Vector3f px) {
        Vector3f f = carRot(c).transform(new Vector3f(px).mul(1f / 16f));
        return c.pos.clone().add(new Vector(f.x, f.y, f.z));
    }

    private void summonCar(Player p, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (carModel.isEmpty()) {
            m.flashError(p, "차 모델을 불러오지 못했습니다");
            return;
        }
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        World w = p.getWorld();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location feet = p.getLocation();
        Vector center = feet.toVector().add(fwd.clone().multiply(FRONT + 1.5));
        RayTraceResult ground = w.rayTraceBlocks(new Location(w, center.getX(), feet.getY() + 2.5, center.getZ()), new Vector(0, -1, 0), 6,
                FluidCollisionMode.ALWAYS, true);
        center.setY(ground != null ? ground.getHitPosition().getY() : feet.getY());
        Car c = new Car();
        c.owner = p.getUniqueId();
        c.world = w;
        c.pos = center;
        c.yaw = feet.getYaw();
        if (!roomFor(c)) {
            m.flashError(p, "차를 놓을 공간이 없습니다");
            return;
        }
        c.atk = atk(p);                         // 소환할 때 공격력 (무장 직전 무기 기준)
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        c.maxHp = (mh == null ? 20 : mh.getValue()) * CAR_HP_MULT.d();
        c.hp = c.maxHp;
        c.body = carModel.spawn(c.pos.toLocation(w), carRot(c), 1f, new Vector3f(), 3f);
        c.driverSeat = spawnSeat(c, DRIVER_SEAT);
        for (int i = 0; i < SEATS.length; i++) c.seats[i] = spawnSeat(c, SEATS[i]);
        for (float hx : HITBOX_X) {
            c.hitboxes.add(w.spawn(local(c, new Vector3f(hx, 0, 0)).toLocation(w), Interaction.class, e -> {
                e.setInteractionWidth(HITBOX_W);
                e.setInteractionHeight(HITBOX_H);
                e.setPersistent(false);
                e.setResponsive(true);
            }));
        }
        x.car = c;
        m.setCooldown(p, Cool.AB, CAR_COOLDOWN.d());
        Location at = c.pos.toLocation(w);
        w.playSound(at, Sound.BLOCK_PISTON_EXTEND, 1.0f, 0.7f);
        w.playSound(at, Sound.ENTITY_MINECART_RIDING, 0.6f, 0.6f);
        w.spawnParticle(Particle.CLOUD, at.clone().add(0, 1, 0), 25, 1.2, 0.5, 0.8, 0.02);
    }

    private boolean roomFor(Car c) {
        for (float lx = -38; lx <= 40; lx += 13f) {
            for (float lz : new float[]{-14, 0, 14}) {
                Vector v = local(c, new Vector3f(lx, 0, lz));
                BoundingBox b = new BoundingBox(v.getX() - 0.3, v.getY() + 0.3, v.getZ() - 0.3, v.getX() + 0.3, v.getY() + 2.2, v.getZ() + 0.3);
                if (c.world.hasCollisionsIn(b)) return false;
            }
        }
        return true;
    }

    private ItemDisplay spawnSeat(Car c, Vector3f px) {
        Location l = local(c, px).toLocation(c.world);
        l.setYaw((float) c.yaw);
        return c.world.spawn(l, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setTeleportDuration(1);
        });
    }

    private void boardDriver(Player p, Extra x, Car c) {
        if (c.driverSeat == null || !c.driverSeat.isValid()) return;
        if (p.getVehicle() != null) p.leaveVehicle();
        releaseCaptive(x);
        Grapple.cancel(p.getUniqueId());
        x.drawing = false;
        x.volleyLeft = 0;
        Location seat = c.driverSeat.getLocation();
        seat.setYaw(p.getLocation().getYaw());
        seat.setPitch(p.getLocation().getPitch());
        p.teleport(seat);
        c.driverSeat.addPassenger(p);
        x.driving = true;
        x.keyPrev = true;                       // 타자마자 쏘지 않게
        AttributeInstance cam = p.getAttribute(Attribute.CAMERA_DISTANCE);
        if (cam != null) {
            cam.removeModifier(cameraKey);
            cam.addModifier(new AttributeModifier(cameraKey, CAMERA_EXTRA, AttributeModifier.Operation.ADD_NUMBER));
        }
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 1.0f, 0.8f);
    }

    private void leaveDriver(Player p, Extra x, Car c) {
        x.driving = false;
        if (p != null) {
            AttributeInstance cam = p.getAttribute(Attribute.CAMERA_DISTANCE);
            if (cam != null) cam.removeModifier(cameraKey);
        }
        if (c.driverSeat != null && c.driverSeat.isValid()) {
            c.ending = true;
            c.driverSeat.eject();
            c.ending = false;
        }
        clearLights(c);
        if (p == null || !p.isOnline() || p.isDead()) return;
        placeOutside(p, c, new Vector3f(DRIVER_SEAT.x, 0, -30f));
        p.setFallDistance(0);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_WOODEN_DOOR_OPEN, 1.0f, 0.8f);
    }

    private void placeOutside(Player p, Car c, Vector3f px) {
        Location out = local(c, px).toLocation(c.world).add(0, 1.0, 0);
        Location ground = AbilityUtil.groundBelow(out.clone().add(0, 2, 0), 6);
        Location dest = ground != null ? ground : out;
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.teleport(dest);
    }

    /** 차를 우클릭 (다른 사람) = 빈자리에 탐 (6m/s 미만일 때) — 납치한 대상은 seatCaptive */
    private boolean seatIn(Car c, LivingEntity le, Vector clicked) {
        ItemDisplay best = null;
        double bd = Double.MAX_VALUE;
        for (ItemDisplay s : c.seats) {
            if (s == null || !s.isValid() || !s.getPassengers().isEmpty()) continue;
            double dd = clicked == null ? 0 : s.getLocation().toVector().distanceSquared(clicked);
            if (dd < bd) {
                bd = dd;
                best = s;
            }
        }
        if (best == null) return false;
        if (le.getVehicle() != null) le.leaveVehicle();
        le.teleport(best.getLocation());
        best.addPassenger(le);
        return true;
    }

    private boolean seatCaptive(Car c, LivingEntity le) {
        if (!seatIn(c, le, null)) return false;
        c.captives.add(le.getUniqueId());
        c.captiveAt.put(le.getUniqueId(), System.currentTimeMillis());
        c.captiveDmg.put(le.getUniqueId(), 0.0);
        c.world.playSound(le.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 1.0f, 1.2f);
        if (le instanceof Player v) v.sendActionBar(Component.text("납치당했습니다!", NamedTextColor.RED));
        return true;
    }

    private boolean ridesCar(Car c, Entity e) {
        Entity v = e.getVehicle();
        if (v == null) return false;
        if (v == c.driverSeat) return true;
        for (ItemDisplay s : c.seats) if (s == v) return true;
        return false;
    }

    private List<LivingEntity> riders(Car c) {
        List<LivingEntity> out = new ArrayList<>();
        if (c.driverSeat != null) for (Entity e : c.driverSeat.getPassengers()) if (e instanceof LivingEntity le) out.add(le);
        for (ItemDisplay s : c.seats) if (s != null) for (Entity e : s.getPassengers()) if (e instanceof LivingEntity le) out.add(le);
        return out;
    }

    /** 우클릭 = 자폭 (공격력 200%, 나는 피해 X · 넉백) */
    private void selfDestruct(Player p, Extra x) {
        Car c = x.car;
        if (c == null) return;
        explode(p, x, c, SELF_DESTRUCT_DMG.d(), false);
    }

    /** 폭발 : riderOnly = 과열 (탑승자만 400%), 아니면 자폭 (범위 안 모두 200%). 나는 피해 X (내 폭발 규칙) */
    private void explode(Player owner, Extra x, Car c, double ratio, boolean riderOnly) {
        Location at = c.pos.toLocation(c.world).add(0, 1.2, 0);
        List<LivingEntity> riding = riders(c);
        double dmgAtk = c.atk;
        removeCar(owner, x, false);
        boom(at, BOOM_RADIUS.d());
        if (owner == null) return;
        if (riderOnly) {
            for (LivingEntity le : riding) {
                if (le == owner || le.isDead()) continue;
                le.setNoDamageTicks(0);
                AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(le, dmgAtk * ratio, owner));
            }
            selfBlast(owner, at, BOOM_RADIUS.d());
        } else {
            try (var look = DamageLook.special(owner)) {
                AbilityUtil.withKnockback(0, () -> damageArea(owner, at, BOOM_RADIUS.d(), (le, dist) -> dmgAtk * ratio));
            }
        }
    }

    /** 차 없애기 (탄 사람은 내려놓음). 쿨타임은 그대로 (소환 때부터 5분) */
    private void removeCar(Player owner, Extra x, boolean effect) {
        Car c = x.car;
        if (c == null) return;
        if (x.driving) leaveDriver(owner, x, c);
        x.car = null;
        x.driving = false;
        c.ending = true;
        for (UUID id : c.captives) AbilityUtil.unsilence(id);
        c.captives.clear();
        for (ItemDisplay s : c.seats) {
            if (s == null || !s.isValid()) continue;
            List<Entity> rs = new ArrayList<>(s.getPassengers());
            s.eject();
            for (Entity e : rs) if (e instanceof Player q && q.isOnline()) placeOutside(q, c, new Vector3f(-20f, 0, 34f));
            s.remove();
        }
        if (c.driverSeat != null && c.driverSeat.isValid()) {
            c.driverSeat.eject();
            c.driverSeat.remove();
        }
        for (Interaction b : c.hitboxes) b.remove();
        c.hitboxes.clear();
        clearLights(c);
        if (effect && c.world.isChunkLoaded(c.pos.getBlockX() >> 4, c.pos.getBlockZ() >> 4)) {
            Location at = c.pos.toLocation(c.world).add(0, 1, 0);
            c.world.spawnParticle(Particle.CLOUD, at, 25, 1.2, 0.5, 0.8, 0.02);
            c.world.playSound(at, Sound.BLOCK_PISTON_CONTRACT, 1.0f, 0.6f);
        }
        if (c.body != null) c.body.remove();
    }

    // ----- 운전 중 사격 : 점프 키 (좌클릭도 같음) -----

    private void carShot(Player p, Data d, Extra x, boolean pressed) {
        long now = System.currentTimeMillis();
        switch (p.getInventory().getHeldItemSlot()) {
            case S_RAPID, S_SPREAD, S_PIERCE, S_HEAVY -> bowLeft(p, d, x, p.getInventory().getHeldItemSlot(), pressed);
            case S_WHIP -> {
                if (now < x.kidnapReady || x.car == null) return;
                x.kidnapReady = now + KIDNAP_CAR_CD_MS.l();
                markAction(d);
                throwWhip(p, whipMax(p), true, true);
            }
            default -> { }
        }
    }

    // ----- 매 틱 -----

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) {
                if (x.arrows < 0) {
                    x.arrows = maxArrows(p);
                    x.inf.start(p);
                }
                tickBow(p, x, now);
                if (x.volleyLeft > 0) tickVolley(p, x);
                tickWhipCharge(p, x, now);
                tickCaptive(p, x, now);
                tickMark(p, x, now);
            } else {
                releaseCaptive(x);
            }
            if (x.car != null) tickCar(p, x, now);
        }
        tickWhips();
        tickArrows();
    }

    private void tickCar(Player p, Extra x, long now) {
        Car c = x.car;
        if (p == null || !c.body.isValid()) {
            removeCar(p, x, false);
            return;
        }
        if (x.driving) {
            if (p.isDead() || !inStance(p) || c.driverSeat == null || !c.driverSeat.isValid()) {
                leaveDriver(p, x, c);
            } else {
                if (p.getVehicle() != c.driverSeat) c.driverSeat.addPassenger(p);
                drive(p, c);
                p.setFallDistance(0);
                if (night(c)) updateLights(c);
                else clearLights(c);
                if (Math.abs(c.speed) >= ROADKILL_SPEED.d()) roadkill(p, c, now);
                Input in = p.getCurrentInput();
                boolean key = in.isJump();
                Data d = data.get(p.getUniqueId());
                if (key && d != null) carShot(p, d, x, !x.keyPrev);
                x.keyPrev = key;
            }
        } else {
            c.speed = 0;
            if (c.world.isChunkLoaded(c.pos.getBlockX() >> 4, c.pos.getBlockZ() >> 4)) move(c);
        }
        // 납치해서 태운 대상 : 자리에 있는 동안 능력 X
        for (Iterator<UUID> it = c.captives.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            Entity e = Bukkit.getEntity(id);
            if (e == null || e.isDead() || !ridesCar(c, e)) {
                AbilityUtil.unsilence(id);
                it.remove();
                c.captiveAt.remove(id);
                c.captiveDmg.remove(id);
            } else if (e instanceof Player v) {
                AbilityUtil.silence(v.getUniqueId(), now + 500);
            } else if (e instanceof LivingEntity le) {
                // 엔티티 : 10초가 지나거나 태운 뒤 자기 최대 체력 50% 만큼 맞으면 내림
                long at = c.captiveAt.getOrDefault(id, now);
                AttributeInstance mh = le.getAttribute(Attribute.MAX_HEALTH);
                double max = mh == null ? 20 : mh.getValue();
                if (now - at >= CAR_CAPTIVE_MOB_MS.l() || c.captiveDmg.getOrDefault(id, 0.0) >= max * CAR_CAPTIVE_MOB_HP.d()) {
                    it.remove();
                    c.captiveAt.remove(id);
                    c.captiveDmg.remove(id);
                    Location seat = le.getLocation();
                    c.ending = true;
                    le.leaveVehicle();
                    c.ending = false;
                    Vector side = local(c, new Vector3f(0, 0, 0)).subtract(seat.toVector()).setY(0);
                    Location out = seat.clone().add(side.lengthSquared() > 1e-4 ? side.normalize().multiply(-1.6) : new Vector(1.6, 0, 0));
                    Location ground = AbilityUtil.groundBelow(out.clone().add(0, 2, 0), 6);
                    le.teleport(ground != null ? ground : out);
                    c.world.playSound(le.getLocation(), Sound.BLOCK_WOODEN_DOOR_OPEN, 0.8f, 1.2f);
                }
            }
        }
        // 과열 : 달리는 중 초당 1% ↑, 서 있으면 2초당 1% ↓
        if (Math.abs(c.speed) > CAR_MOVING) c.heat += HEAT_UP.d() / 20.0;
        else c.heat = Math.max(0, c.heat - HEAT_DOWN.d() / 20.0);
        if (c.heat >= 100) {
            explode(p, x, c, HEAT_BOOM_DMG.d(), true);
            p.sendMessage(Component.text("[클래식 차량] 과열로 폭발했습니다", NamedTextColor.RED));
            return;
        }
        if (c.heat >= 85 && now % 1000 < 50) c.world.spawnParticle(Particle.LARGE_SMOKE, local(c, new Vector3f(36f, 22f, 0f)).toLocation(c.world), 3, 0.2, 0.1, 0.2, 0.02);
        render(c);
    }

    private static boolean night(Car c) {
        if (c.world.getEnvironment() != World.Environment.NORMAL) return true;
        long t = c.world.getTime();
        if (t >= 12500 && t <= 23500) return true;
        return c.pos.toLocation(c.world).add(0, 1.5, 0).getBlock().getLightFromSky() < 8;      // 굴 · 지하
    }

    private void drive(Player p, Car c) {
        Input in = p.getCurrentInput();
        boolean fwd = in.isForward(), back = in.isBackward();
        double dt = 1.0 / 20.0;
        if (fwd && !back) {
            if (c.speed < 0) c.speed = Math.min(0, c.speed + CAR_BRAKE.d() * dt);
            else c.speed = Math.min(CAR_MAX.d(), c.speed + CAR_ACCEL.d() * dt);
        } else if (back && !fwd) {
            if (c.speed > 0) c.speed = Math.max(0, c.speed - CAR_BRAKE.d() * dt);
            else c.speed = Math.max(-CAR_REV_MAX.d(), c.speed - CAR_REV_ACCEL.d() * dt);
        } else {
            if (c.speed > 0) c.speed = Math.max(0, c.speed - CAR_COAST.d() * dt);
            else if (c.speed < 0) c.speed = Math.min(0, c.speed + CAR_COAST.d() * dt);
        }
        int steer = (in.isRight() ? 1 : 0) - (in.isLeft() ? 1 : 0);
        if (steer != 0 && Math.abs(c.speed) > 0.05) {
            double k = Math.min(1, Math.abs(c.speed) / 5.0) * (1 - 0.5 * Math.abs(c.speed) / CAR_MAX.d());
            c.yaw = wrap(c.yaw + steer * CAR_TURN.d() * k * Math.signum(c.speed));
        }
        move(c);
    }

    private static double wrap(double deg) {
        deg %= 360;
        if (deg >= 180) deg -= 360;
        if (deg < -180) deg += 360;
        return deg;
    }

    private static Vector heading(double yaw) {
        double rad = Math.toRadians(yaw);
        return new Vector(-Math.sin(rad), 0, Math.cos(rad));
    }

    /** 79번 트럭과 같은 방식 : 수평 이동 (2칸 턱까지) + 바퀴 4개 바닥 높이로 기울기 + 중력 */
    private void move(Car c) {
        World w = c.world;
        Vector h = heading(c.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        Vector dir = c.speed < 0 ? h.clone().multiply(-1) : h.clone();
        double front = c.speed >= 0 ? FRONT : REAR;
        double left = Math.abs(c.speed / 20.0);
        double y = c.pos.getY();
        double baseF = Double.isNaN(c.wheelF) ? y : Math.max(y, c.wheelF);
        double baseR = Double.isNaN(c.wheelR) ? y : Math.max(y, c.wheelR);
        double baseMove = c.speed >= 0 ? baseF : baseR;
        while (left > 1e-6) {
            double s = Math.min(0.25, left);
            Vector next = c.pos.clone().add(dir.clone().multiply(s));
            boolean blocked = false;
            for (double side : new double[]{-HALF_W, 0, HALF_W}) {
                Vector probe = next.clone().add(dir.clone().multiply(front)).add(right.clone().multiply(side));
                if (collides(w, probe, baseMove + CAR_STEP.d() + 0.02, baseMove + CAR_STEP.d() + 0.3)) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) {
                if (Math.abs(c.speed) > 6) w.playSound(c.pos.toLocation(w), Sound.ENTITY_IRON_GOLEM_DAMAGE, 0.8f, 0.8f);
                c.speed = 0;
                break;
            }
            c.pos = next;
            left -= s;
        }
        double fall = Math.max(0, -c.vy);
        double gC = Double.NaN;
        double[] wheel = new double[5];
        boolean anyWheel = false;
        double[][] probes = {{0, 0}, {WHEEL_FRONT, WHEEL_SIDE}, {WHEEL_FRONT, -WHEEL_SIDE}, {-WHEEL_REAR, WHEEL_SIDE}, {-WHEEL_REAR, -WHEEL_SIDE}};
        for (int i = 0; i < probes.length; i++) {
            double[] o = probes[i];
            Vector at = c.pos.clone().add(h.clone().multiply(o[0])).add(right.clone().multiply(o[1]));
            double base = i == 0 ? y : (i <= 2 ? baseF : baseR);
            double fromY = base + CAR_STEP.d() + 0.05;
            double one = Double.NaN;
            if (!collides(w, at, fromY - 0.02, fromY + 0.02)) {
                double depth = CAR_STEP.d() + 2.0 + fall + (base - y) + (i == 0 ? 0 : WHEEL_DROP);
                one = groundAt(w, at.getX(), at.getZ(), fromY, depth, base);
            }
            if (i == 0) gC = one;
            else if (Double.isNaN(one)) wheel[i] = base - WHEEL_DROP - 2;
            else {
                wheel[i] = one;
                anyWheel = true;
            }
        }
        double gF = Math.max(wheel[1], wheel[2]), gR = Math.max(wheel[3], wheel[4]);
        double gRight = Math.max(wheel[1], wheel[3]), gLeft = Math.max(wheel[2], wheel[4]);
        double gy = Double.NEGATIVE_INFINITY;
        double pitchTarget = 0, rollTarget = 0;
        if (anyWheel) {
            c.wheelF = gF;
            c.wheelR = gR;
            gy = (gF + gR) / 2;
            pitchTarget = Math.toDegrees(Math.atan2(gF - gR, WHEEL_FRONT + WHEEL_REAR));
            rollTarget = Math.toDegrees(Math.atan2(gLeft - gRight, WHEEL_SIDE * 2));
        }
        if (!Double.isNaN(gC)) gy = Math.max(gy, gC - CLEARANCE);
        boolean hit = gy > Double.NEGATIVE_INFINITY;
        if (c.vy <= 0 && hit && gy >= c.pos.getY() - GROUND_SNAP - fall) {
            if (gy > c.pos.getY()) c.pos.setY(Math.min(gy, c.pos.getY() + Math.max(CLIMB_MIN, Math.abs(c.speed) / 20.0 * 0.8)));
            else c.pos.setY(gy);
            c.vy = 0;
        } else {
            pitchTarget = 0;
            rollTarget = 0;
            c.vy = Math.max(-3.0, c.vy - GRAVITY);
            double ny = c.pos.getY() + c.vy;
            if (hit && ny <= gy) {
                ny = gy;
                c.vy = 0;
            }
            c.pos.setY(ny);
        }
        pitchTarget = Math.max(-PITCH_MAX, Math.min(PITCH_MAX, pitchTarget));
        c.pitch += Math.max(-PITCH_RATE, Math.min(PITCH_RATE, pitchTarget - c.pitch));
        rollTarget = Math.max(-ROLL_MAX, Math.min(ROLL_MAX, rollTarget));
        c.roll += Math.max(-PITCH_RATE, Math.min(PITCH_RATE, rollTarget - c.roll));
    }

    /** 이 자리 (0.3 × 0.3) 의 y0 ~ y1 에 실제 충돌 모양이 있는지 — 나뭇잎은 무시 */
    private static boolean collides(World w, Vector at, double y0, double y1) {
        BoundingBox box = new BoundingBox(at.getX() - 0.15, y0, at.getZ() - 0.15, at.getX() + 0.15, y1, at.getZ() + 0.15);
        for (int bx = (int) Math.floor(box.getMinX()); bx <= (int) Math.floor(box.getMaxX()); bx++) {
            for (int by = (int) Math.floor(box.getMinY()); by <= (int) Math.floor(box.getMaxY()); by++) {
                for (int bz = (int) Math.floor(box.getMinZ()); bz <= (int) Math.floor(box.getMaxZ()); bz++) {
                    org.bukkit.block.Block b = w.getBlockAt(bx, by, bz);
                    if (b.isPassable() || org.bukkit.Tag.LEAVES.isTagged(b.getType())) continue;
                    for (BoundingBox bb : b.getCollisionShape().getBoundingBoxes()) {
                        if (bb.shift(bx, by, bz).overlaps(box)) return true;
                    }
                }
            }
        }
        return false;
    }

    private static double groundAt(World w, double x, double z, double fromY, double depth, double curY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        double fx = x - bx, fz = z - bz;
        for (int by = (int) Math.floor(fromY); by >= (int) Math.floor(fromY - depth); by--) {
            org.bukkit.block.Block b = w.getBlockAt(bx, by, bz);
            if (b.isPassable()) continue;
            double top = Double.NaN;
            for (BoundingBox bb : b.getCollisionShape().getBoundingBoxes()) {
                if (fx < bb.getMinX() - 0.15 || fx > bb.getMaxX() + 0.15 || fz < bb.getMinZ() - 0.15 || fz > bb.getMaxZ() + 0.15) continue;
                double t = by + bb.getMaxY();
                if (t <= fromY + 1e-6 && (Double.isNaN(top) || t > top)) top = t;
            }
            if (Double.isNaN(top)) continue;
            if (org.bukkit.Tag.LEAVES.isTagged(b.getType()) && top > curY + 0.6) continue;
            return top;
        }
        return Double.NaN;
    }

    /** 7m/s 이상으로 부딪힌 생물 = 공격력 100% (같은 대상 1초에 한 번) */
    private void roadkill(Player p, Car c, long now) {
        Vector h = heading(c.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        double halfW = 1.3, height = 2.4;
        Location mid = c.pos.toLocation(c.world).add(0, height / 2, 0);
        double reach = Math.max(FRONT, REAR) + 1;
        for (LivingEntity le : c.world.getNearbyLivingEntities(mid, reach, height, reach)) {
            if (!AbilityUtil.canHit(p, le) || ridesCar(c, le)) continue;
            Long last = c.roadkill.get(le.getUniqueId());
            if (last != null && now - last < ROADKILL_GAP_MS.l()) continue;
            BoundingBox box = le.getBoundingBox();
            Vector rel = box.getCenter().subtract(c.pos);
            double along = rel.dot(h), side = Math.abs(rel.dot(right)), half = box.getWidthX() / 2;
            if (along < -REAR - half || along > FRONT + half || side > halfW + half) continue;
            if (box.getMaxY() < c.pos.getY() - 0.5 || box.getMinY() > c.pos.getY() + height) continue;
            c.roadkill.put(le.getUniqueId(), now);
            le.setNoDamageTicks(0);
            double sp = Math.abs(c.speed);
            double k = Math.max(0, Math.min(1, (sp - ROADKILL_SPEED.d()) / (CAR_MAX.d() - ROADKILL_SPEED.d())));
            try (var look = DamageLook.special(p)) {
                AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(le, c.atk * (ROADKILL_MIN.d() + (ROADKILL_MAX.d() - ROADKILL_MIN.d()) * k), p));
            }
            Cc.push(le, Cc.Type.KNOCKBACK, le.getVelocity().add(h.clone().multiply(Math.signum(c.speed) * sp * ROADKILL_KNOCK.d() / 20.0).setY(0.35)));
            c.world.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
            c.world.playSound(le.getLocation(), Sound.BLOCK_WOOD_BREAK, 1.0f, 0.6f);
        }
        if (c.roadkill.size() > 64) c.roadkill.values().removeIf(v -> now - v >= ROADKILL_GAP_MS.l());
    }

    // ----- 전조등 (밤) : 앞 바닥에 보이지 않는 빛 블록을 근처 사람에게만 보여 줌 -----

    private static final org.bukkit.block.data.BlockData LIGHT_15 = Material.LIGHT.createBlockData(bd -> ((org.bukkit.block.data.Levelled) bd).setLevel(15));
    private static final double[] HEADLIGHT_AHEAD = {2, 7, 12, 17};     // — 임의로 정한 값

    private void updateLights(Car c) {
        Vector h = heading(c.yaw);
        List<Location> want = new ArrayList<>();
        for (double dd : HEADLIGHT_AHEAD) {
            Location l = c.pos.clone().add(h.clone().multiply(FRONT + dd)).toLocation(c.world);
            for (int dy = 3; dy >= -4; dy--) {
                Location c0 = l.clone().add(0, dy, 0);
                if (c0.getBlock().getType().isAir() && !c0.clone().add(0, -1, 0).getBlock().isPassable()) {
                    Location bl = c0.getBlock().getLocation();
                    if (!want.contains(bl)) want.add(bl);
                    break;
                }
            }
        }
        if (want.equals(c.lights)) return;
        List<Player> viewers = new ArrayList<>();
        Location center = c.pos.toLocation(c.world);
        for (Player v : c.world.getPlayers()) if (v.getLocation().distanceSquared(center) < 64 * 64) viewers.add(v);
        for (Location old : c.lights) {
            if (want.contains(old)) continue;
            for (Player v : viewers) v.sendBlockChange(old, old.getBlock().getBlockData());
        }
        for (Location nl : want) {
            if (c.lights.contains(nl)) continue;
            for (Player v : viewers) v.sendBlockChange(nl, LIGHT_15);
        }
        c.lights.clear();
        c.lights.addAll(want);
    }

    private void clearLights(Car c) {
        if (c.lights.isEmpty()) return;
        for (Player v : c.world.getPlayers()) for (Location old : c.lights) v.sendBlockChange(old, old.getBlock().getBlockData());
        c.lights.clear();
    }

    /** 차 위 빈 공간의 빛으로 모든 큐브 밝기 (비탈에서 새까매지지 않게, 79번과 같음) */
    private void applyLight(Car c) {
        org.bukkit.block.Block b = local(c, new Vector3f(0, 30, 0)).toLocation(c.world).getBlock();
        for (int i = 0; i < 3 && b.getType().isOccluding(); i++) b = b.getRelative(BlockFace.UP);
        int block = b.getLightFromBlocks(), sky = b.getLightFromSky();
        int key = block * 16 + sky;
        if (key == c.lightKey) return;
        c.lightKey = key;
        org.bukkit.entity.Display.Brightness br = new org.bukkit.entity.Display.Brightness(block, sky);
        CubeModel.Instance inst = c.body;
        for (int i = 0; i < inst.parts.size() && i < inst.model.cubes.size(); i++) {
            if (inst.model.cubes.get(i).glow()) continue;
            inst.parts.get(i).setBrightness(br);
        }
    }

    private void render(Car c) {
        c.body.moveTo(c.pos.toLocation(c.world));
        c.body.pose(carRot(c), 1f, 1);
        applyLight(c);
        seatTo(c.driverSeat, local(c, DRIVER_SEAT), c);
        for (int i = 0; i < c.seats.length; i++) seatTo(c.seats[i], local(c, SEATS[i]), c);
        for (int i = 0; i < c.hitboxes.size(); i++) {
            Interaction b = c.hitboxes.get(i);
            if (b.isValid()) b.teleport(local(c, new Vector3f(HITBOX_X[i], 0, 0)).toLocation(c.world));
        }
    }

    private static void seatTo(ItemDisplay seat, Vector pos, Car c) {
        if (seat == null || !seat.isValid()) return;
        Location l = pos.toLocation(c.world);
        l.setYaw((float) c.yaw);
        seat.teleport(l, TeleportFlag.EntityState.RETAIN_PASSENGERS);
    }

    private Car carOfHitbox(Entity e) {
        for (Extra x : extras.values()) {
            if (x.car == null) continue;
            for (Interaction b : x.car.hitboxes) if (b == e) return x.car;
        }
        return null;
    }

    /** 차 판정 좌클릭 : 탄 사람 = 능력 좌클릭으로 넘김, 다른 사람 = 차 체력 감소 (때린 사람 공격력만큼) */
    @EventHandler(ignoreCancelled = true)
    public void onHitCar(PrePlayerAttackEntityEvent event) {
        Car c = carOfHitbox(event.getAttacked());
        if (c == null) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (p.getUniqueId().equals(c.owner) || ridesCar(c, p)) {
            if (p.getUniqueId().equals(c.owner)) {
                org.ratta.minecraftCookieAbility.ability.Ability ab = plugin.getAbilityManager().getAbility(p);
                if (ab != null) ab.onLeftClick(p, plugin.getAbilityManager());
            }
            return;
        }
        damageCar(c, StatBridge.getAttackDamage(p));
        Location at = event.getAttacked().getLocation().add(0, 1.2, 0);
        c.world.playSound(at, Sound.BLOCK_WOOD_HIT, 1.0f, 0.8f);
        c.world.spawnParticle(Particle.CRIT, at, 6, 0.4, 0.4, 0.4, 0.1);
    }

    private void damageCar(Car c, double dmg) {
        if (c.ending || dmg <= 0) return;
        c.hp -= dmg;
        if (c.hp > 0) return;
        Extra x = extras.get(c.owner);
        Player owner = Bukkit.getPlayer(c.owner);
        Location at = c.pos.toLocation(c.world).add(0, 1.2, 0);
        c.world.spawnParticle(Particle.EXPLOSION, at, 3, 1.2, 0.5, 0.8, 0);
        c.world.spawnParticle(Particle.LARGE_SMOKE, at, 30, 1.5, 0.6, 1.0, 0.03);
        c.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);
        if (x != null && x.car == c) removeCar(owner, x, false);
        if (owner != null) plugin.getAbilityManager().flashError(owner, "차가 부서졌습니다");
    }

    /** 다른 사람이 차를 우클릭 = 빈자리에 탐 (6m/s 미만일 때) */
    @EventHandler(ignoreCancelled = true)
    public void onClickCar(PlayerInteractEntityEvent event) {
        Car c = carOfHitbox(event.getRightClicked());
        if (c == null) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (p.getVehicle() != null) {
            if (p.getUniqueId().equals(c.owner)) {
                org.ratta.minecraftCookieAbility.ability.Ability ab = plugin.getAbilityManager().getAbility(p);
                if (ab != null) ab.onRightClick(p, plugin.getAbilityManager());
                plugin.getAbilityManager().markRightClick(p);
            }
            return;
        }
        if (p.getUniqueId().equals(c.owner)) return;            // 시전자는 4번 칸 좌클릭으로 운전석
        AbilityManager m = plugin.getAbilityManager();
        if (Math.abs(c.speed) >= CAR_LOCK_SPEED.d()) {
            m.flashError(p, "차가 너무 빠릅니다");
            return;
        }
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.getWorld().rayTraceEntities(eye, eye.getDirection(), 6, 0.0, e -> e == event.getRightClicked());
        if (!seatIn(c, p, hit != null ? hit.getHitPosition() : event.getRightClicked().getLocation().toVector())) {
            m.flashError(p, "자리가 없습니다");
            return;
        }
        p.playSound(p.getLocation(), Sound.BLOCK_WOODEN_DOOR_CLOSE, 0.8f, 1.2f);
    }

    /** 내리기 : 운전자 = 언제나 (운전석 문 쪽), 다른 자리 = 6m/s 미만일 때만 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            Car c = x.car;
            if (c == null || c.ending) continue;
            if (event.getDismounted() == c.driverSeat && event.getEntity() instanceof Player p) {
                event.setCancelled(true);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (x.car == c && x.driving) leaveDriver(p, x, c);
                });
                return;
            }
            for (int i = 0; i < c.seats.length; i++) {
                if (event.getDismounted() != c.seats[i]) continue;
                Long at = c.captiveAt.get(event.getEntity().getUniqueId());
                if (event.getEntity() instanceof Player && at != null && System.currentTimeMillis() - at < CAR_CAPTIVE_PLAYER_MS.l()) {
                    event.setCancelled(true);                    // 납치된 플레이어 = 5초 동안 못 내림
                    return;
                }
                if (!(event.getEntity() instanceof Player) && at != null) {
                    event.setCancelled(true);                    // 납치된 엔티티 = 10초 · 체력 50% 될 때까지 (내릴 땐 c.ending)
                    return;
                }
                if (Math.abs(c.speed) >= CAR_LOCK_SPEED.d()) {
                    event.setCancelled(true);
                    return;
                }
                if (event.getEntity() instanceof Player p) {
                    Vector3f out = new Vector3f(SEATS[i].x, 0, Math.signum(SEATS[i].z) * 30f);
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (p.isOnline() && p.getVehicle() == null) placeOutside(p, c, out);
                    });
                }
                return;
            }
        }
    }

    /** 낙하 피해 : 차에 탄 사람 X (그랩 낙하 보호는 공용 Grapple) */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        for (Extra x : extras.values()) if (x.car != null && ridesCar(x.car, p)) event.setCancelled(true);
    }

    @EventHandler
    public void onJoinCowboy(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        AttributeInstance cam = p.getAttribute(Attribute.CAMERA_DISTANCE);
        if (cam != null) cam.removeModifier(cameraKey);
        PlayerSpeed.clear(p, "cowboy_reload");          // 예전 리볼버 재장전 둔화가 남아 있을 수 있음
        AbilityUtil.unsilence(p.getUniqueId());
    }

    @EventHandler
    public void onDisableCowboy(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            releaseCaptive(x);
            if (x.car != null) removeCar(Bukkit.getPlayer(en.getKey()), x, false);
        }
        traps.disable();
        for (Whip wh : whips) wh.rope.remove();
        whips.clear();
        for (Arrow a : arrows) a.view.remove();
        arrows.clear();
        dots.clear();
    }

    // =========================================================================
    // 무장 끝 · 액션바
    // =========================================================================

    /** 채찍 : 손잡이를 위로 세워 쥠 (줄은 모델에서 아래로 늘어짐). 위아래 시선은 절반만 따라감 */
    @Override
    protected Quaternionf heldRotation(Player p, Weapon w, Data d) {
        if (w.slot() != S_WHIP) return super.heldRotation(p, w, d);
        Location eye = p.getEyeLocation();
        float pitch = (float) Math.max(-45, Math.min(45, eye.getPitch() * 0.5));
        return CubeModel.look(eye.getYaw(), pitch).rotateX((float) Math.toRadians(-WHIP_TILT)).mul(w.modelFix());
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        x.drawing = false;
        x.volleyLeft = 0;
        x.raised = false;
        x.dashLeft = 0;
        x.sideLeft = 0;
        stopTrap(p, x);
        PlayerSpeed.clear(p, PIERCE_SLOW);
        Grapple.cancel(p.getUniqueId());
        releaseCaptive(x);
        if (x.driving && x.car != null) leaveDriver(p, x, x.car);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        if (!inStance(player)) return idleBar(player);
        Extra x = extra(player);
        long now = System.currentTimeMillis();
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        int slot = player.getInventory().getHeldItemSlot();
        if (x.captive != null) {
            return Component.text("납치 중 " + Cool.format(Math.max(0, (x.captiveUntil - now) / 1000.0)) + "s", NamedTextColor.RED)
                    .append(sep).append(Component.text("좌클릭 - 던지기", NamedTextColor.WHITE));
        }
        Component slotPart = switch (slot) {
            case S_RAPID, S_SPREAD, S_PIERCE, S_HEAVY -> bowBar(player, x, slot, now);
            case S_WHIP -> x.driving ? kidnapCarBar(x, now) : whipBar(player, x, now);
            case S_CAR -> carBar(player, x, manager);
            case S_TRAP -> trapBar(player, x, sep);
            default -> null;
        };
        if (x.driving && x.car != null) {
            Component head = Component.text("차 " + Math.round(Math.abs(x.car.speed)) + " m/s", NamedTextColor.WHITE)
                    .append(sep).append(heatBar(x.car)).append(sep).append(hpBar(x.car));
            return slotPart == null || slot == S_CAR ? head : head.append(sep).append(slotPart);
        }
        return slotPart;
    }

    /** 60 | 연사활 | 2단계 | 6 (3단계 = "3단계 (카운트)", 관통 = 차지율 %, 중사 = 쿨타임 · 당기기). 오른쪽 끝 = 대시 횟수 */
    private Component bowBar(Player p, Extra x, int slot, long now) {
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        Component out = Component.text(String.valueOf(x.arrows), now < x.instinctUntil ? NamedTextColor.GOLD : x.arrows > 0 ? NamedTextColor.WHITE : NamedTextColor.RED)
                .append(sep).append(Component.text(BOW_NAME[slot], NamedTextColor.GOLD));
        if (slot == S_HEAVY) {
            if (now < x.nextHeavy) out = out.append(sep).append(Component.text(Cool.format((x.nextHeavy - now) / 1000.0) + "s", NamedTextColor.GRAY));
            else if (x.drawing) out = out.append(sep).append(Component.text("당기기 " + (int) Math.floor(x.draw) + "%",
                    x.draw >= 100 ? NamedTextColor.GREEN : NamedTextColor.AQUA));
            else out = out.append(sep).append(Component.text("우클릭 - 당겨서 쏘기", NamedTextColor.GREEN));
            if (has(p, HEAVY_POWER)) {
                double cd = plugin.getAbilityManager().get(p, Cool.PS);
                out = out.append(sep).append(cd > 0 ? Component.text("F " + Cool.format(cd) + "s", NamedTextColor.GRAY) : Component.text("F - 강사", NamedTextColor.GREEN));
            }
        } else if (slot == S_PIERCE) {
            String st = x.stage == 3 ? "3단계 (" + x.count + ")" : x.stage + "단계";
            out = out.append(sep).append(Component.text(st, NamedTextColor.YELLOW));
            if (x.drawing) out = out.append(sep).append(Component.text("당기기 " + (int) Math.floor(x.draw) + "%", x.draw >= 100 ? NamedTextColor.GREEN : NamedTextColor.AQUA));
            if (now < x.nextPierceShot) out = out.append(Component.text("  " + Cool.format((x.nextPierceShot - now) / 1000.0) + "s", NamedTextColor.GRAY));
            if (now < x.noPierceUntil || x.driving) out = out.append(sep).append(Component.text("탑승 중 사용 불가", NamedTextColor.RED));
        } else {
            String st = x.stage == 3 ? "3단계 (" + x.count + ")" : x.stage + "단계";
            out = out.append(sep).append(Component.text(st, NamedTextColor.YELLOW));
            if (x.drawing) out = out.append(sep).append(Component.text("당기기 " + (int) Math.floor(x.draw) + "%", x.draw >= 100 ? NamedTextColor.GREEN : NamedTextColor.AQUA));
        }
        if (now < x.markUntil) out = out.append(sep).append(Component.text("표식 " + Cool.format((x.markUntil - now) / 1000.0) + "s", NamedTextColor.LIGHT_PURPLE));
        if (now < x.noArrowUntil) out = out.append(sep).append(Component.text("화살이 없습니다", NamedTextColor.RED));
        return out.append(sep).append(Component.text(String.valueOf(Math.max(0, x.dashes)), x.dashes > 0 ? NamedTextColor.AQUA : NamedTextColor.GRAY));
    }

    private Component whipBar(Player p, Extra x, long now) {
        if (!whipReady(x, now)) {
            return Component.text("준비중...    " + Cool.format(Math.max(0, (x.drawnAt + WHIP_READY_MS.l() - now) / 1000.0)) + "s", NamedTextColor.GRAY);
        }
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        Component kid = now < x.kidnapReady ? Component.text("좌클릭 - 납치! " + Cool.format(Math.min(99, (x.kidnapReady - now) / 1000.0)) + "s", NamedTextColor.GRAY)
                : Component.text("좌클릭 - 납치!", NamedTextColor.RED);
        Component out = Component.text(String.format("%.1fm", x.whipCharge), NamedTextColor.GOLD).append(sep).append(kid);
        String g = switch (Grapple.stage(p)) {
            case 1 -> "그랩 : 우클릭 - 당기기";
            case 2 -> "그랩 : 우클릭 - 날기";
            default -> null;
        };
        if (g != null) return out.append(sep).append(Component.text(g, NamedTextColor.AQUA));
        double cd = plugin.getAbilityManager().get(p, Cool.AC);
        return out.append(sep).append(cd > 0 ? Component.text("그랩 " + Cool.format(cd) + "s", NamedTextColor.GRAY)
                : Component.text("우클릭 - 그랩", NamedTextColor.WHITE));
    }

    private Component kidnapCarBar(Extra x, long now) {
        return now < x.kidnapReady ? Component.text("납치 " + Cool.format((x.kidnapReady - now) / 1000.0) + "s", NamedTextColor.GRAY)
                : Component.text("납치 (점프 · 달리기)", NamedTextColor.RED);
    }

    private Component carBar(Player p, Extra x, AbilityManager m) {
        if (x.car == null) {
            double cd = m.get(p, Cool.AB);
            return cd > 0 ? Component.text("차량 소환 " + Cool.format(cd) + "s", NamedTextColor.GRAY)
                    : Component.text("차량 : 좌클릭 - 소환", NamedTextColor.WHITE);
        }
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        return hpBar(x.car).append(sep).append(heatBar(x.car)).append(sep)
                .append(Component.text("좌클릭 - 탑승 | 우클릭 - 자폭", NamedTextColor.WHITE));
    }

    private Component trapBar(Player p, Extra x, Component sep) {
        int n = traps.count(p.getUniqueId()), on = traps.armed(p.getUniqueId());
        int max = CowboyTraps.max(p);
        Component out = Component.text("덫 " + n + "/" + max, n < max ? NamedTextColor.WHITE : NamedTextColor.GRAY);
        if (on < n) out = out.append(sep).append(Component.text("해체 " + (n - on), NamedTextColor.RED));
        return out.append(sep).append(x.placing != null ? Component.text("설치 중...", NamedTextColor.YELLOW) : Component.text("좌클릭 - 설치", NamedTextColor.WHITE));
    }

    private static Component hpBar(Car c) {
        return Component.text("차 체력 " + (int) Math.ceil(Math.max(0, c.hp)) + "/" + (int) Math.ceil(c.maxHp), NamedTextColor.GREEN);
    }

    private static Component heatBar(Car c) {
        NamedTextColor col = c.heat >= 85 ? NamedTextColor.RED : c.heat >= 60 ? NamedTextColor.GOLD : NamedTextColor.YELLOW;
        return Component.text("과열 " + (int) Math.floor(c.heat) + "%", col);
    }

    @Override
    protected Component idleBar(Player p) {
        double cd = plugin.getAbilityManager().get(p, Cool.AB);
        return cd > 0 ? Component.text("차량 소환 " + Cool.format(cd) + "s", NamedTextColor.GRAY) : null;
    }

    // =========================================================================

    @Override
    public void clear(UUID uuid) {
        Extra x = extras.get(uuid);
        if (x != null) {
            releaseCaptive(x);
            if (x.car != null) removeCar(Bukkit.getPlayer(uuid), x, false);
        }
        Player cp = Bukkit.getPlayer(uuid);
        if (cp != null) PlayerSpeed.clear(cp, PIERCE_SLOW);
        Grapple.cancel(uuid);
        if (x != null) {
            stopTrap(cp, x);
            endMark(cp, x);
        }
        traps.removeAll(uuid);
        super.clear(uuid);
        extras.remove(uuid);
    }

    /** 나가면 : 무장 끝, 차 · 납치 · 그랩 끝 (화살은 남김) */
    @Override
    public void onQuit(UUID uuid) {
        Extra x = extras.get(uuid);
        if (x != null) {
            releaseCaptive(x);
            if (x.car != null) removeCar(Bukkit.getPlayer(uuid), x, false);
            x.drawing = false;
            x.volleyLeft = 0;
        }
        Player qp = Bukkit.getPlayer(uuid);
        if (qp != null) PlayerSpeed.clear(qp, PIERCE_SLOW);
        Grapple.cancel(uuid);
        if (x != null) endMark(qp, x);
        if (x != null) stopTrap(qp, x);                  // 놓은 덫은 그대로 남음 (1시간)
        super.onQuit(uuid);
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        Extra x = extras.get(player.getUniqueId());
        if (x == null) return;
        x.lastArrowUse += offlineMs;                     // 나가 있는 동안 화살 충전 X (작업 규칙 12)
        x.instinctReady += offlineMs;
        x.markReady += offlineMs;
    }
}
