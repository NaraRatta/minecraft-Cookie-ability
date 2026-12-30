package org.ratta.minecraftCookieAbility.ability.abilities;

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
import org.bukkit.GameMode;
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
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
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
 * 79번 - 보급관
 *   사용자 모델 : 벨트급탄 기관총 (Simplified_Beltfed_MG) · 곰덫 (Vanilla_BearTrap, 열림/닫힘) · 장갑 트럭 (Armored_Troop_Truck)
 *     → tools/display_to_cubes.py 로 resources/models/odin_*.txt 로 바꿈 (블록 디스플레이)
 *   [앉기 + F] 무장 (CombatStance 공통) / 무장 중 F = 끝 (9번 칸 취소도 됨). Q = 오딘 재장전
 *
 *   1 오딘 : 좌클릭 = 연사 시작, 좌클릭 한 번 더 또는 우클릭 = 멈춤. 0.05초마다 1발, 발당 공격력 13%, 초속 160m 투사체.
 *        40m 넘으면 1m 당 1% 감소 (140m 에서 0% = 최대 사거리). 200발 + 마법 1당 1발, 재장전 16초, 50초 동안 재장전 안 하면 자동 (UI X).
 *        탄퍼짐 기본 10%, 웅크리지 않고 움직이면 +10%, 공중이면 +15% (둘 다면 둘 다). 들고 2초 뒤부터 쏠 수 있음. 쏘는 동안 이동 속도 -20%
 *   2 곰덫 : 좌클릭 = 2초 동안 못 움직이고 그 자리에 덫 설치. 60초마다 1개 충전 (기술가속 X), 최대 4개 보유, 맵에 최대 8개.
 *        덫에 들어온 생물 (나 포함) : 설치자 공격력 50% + 5초 속박 + 5초 발광, 풀리기 2초 전부터 작은 쇠 소리 (남은 시간이 줄수록 높아짐). 보이는 크기 0.5배, 철 부분은 바닥 블록 모양
 *        풀려나면 1분 뒤 다시 열림. 3번 걸리면 사라짐. 30분 지나면 사라짐. 근접 8대 또는 설치자 최대 체력 50% 만큼 맞으면 부서짐
 *   3 트럭 : 트럭이 없으면 좌클릭 = 내 앞에 소환 (자리가 없으면 X). 있으면 좌클릭 = 10m 안이면 운전석 탑승, 우클릭 = 회수.
 *        W/S 앞뒤, A/D 커브, 최대 초당 30m (10m/s 까지 빠르게, 그 뒤로 천천히), 3칸 턱까지 그냥 오름.
 *        탄 채로 : 점프 (스페이스) 키를 누르는 동안 포탑 오딘 연사 (1번과 같은 성능 · 탄약 공용, 직접 쏘면 미가동 모드로), 달리기 키 = 모드 변경.
 *        앉기 = 운전석 쪽으로 내림, 트럭은 그 자리에 남음. 나뭇잎은 뚫고 지나감 (위에 올라가 있으면 밟음). 운전 중 전조등 (가짜 빛 블록)
 *        누구나 (나 포함) 멈춘 트럭을 우클릭하면 짐칸 빈자리에 순서대로 앉음 (최대 4명, 조종 X, 앉기로 내림)
 *   4 모드 변경 : 좌클릭 = 미가동 → 엄호 사격 → 적대 사격. 트럭 포탑이 5초마다 3초 동안 9발 자동 사격 (탄약 X, 발당 10%, 초속 120m, 30m)
 *        엄호 = 내가 마지막으로 때린 대상, 적대 = 나를 때린 대상 (10초 안) 우선 · 없으면 가장 가까운 적대 몹. 보이는 대상만
 */
public class Ability79_Gunner extends CombatStance {

    // ===== 오딘 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val ODIN_BASE = Patch.ofInt(79, "1 odin", "odin_base", 200, "ODIN_BASE");
    private static final Patch.Val ODIN_PER_AP = Patch.of(79, "1 odin", "odin_per_ap", 1, "ODIN_PER_AP");
    private static final Patch.Val ODIN_PER_VOLLEY = Patch.ofInt(79, "1 odin", "odin_per_volley", 1, "ODIN_PER_VOLLEY");
    private static final Patch.Val ODIN_GAP_MS = Patch.ofInt(79, "1 odin", "odin_gap_ms", 50, "ODIN_GAP_MS");
    private static final Patch.Val ODIN_DMG = Patch.of(79, "1 odin", "odin_dmg", 0.13, "ODIN_DMG");
    private static final Patch.Val ODIN_SPEED = Patch.of(79, "1 odin", "odin_speed", 8.0, "블록/틱 = 초속 160m");
    private static final Patch.Val ODIN_FALL_START = Patch.of(79, "1 odin", "odin_fall_start", 40, "ODIN_FALL_START");
    private static final Patch.Val ODIN_FALL_PER_M = Patch.of(79, "1 odin", "odin_fall_per_m", 0.01, "ODIN_FALL_PER_M");
    private static final Patch.Val ODIN_RELOAD_MS = Patch.ofInt(79, "1 odin", "odin_reload_ms", 16000, "ODIN_RELOAD_MS");
    private static final Patch.Val ODIN_AUTO_MS = Patch.ofInt(79, "1 odin", "odin_auto_ms", 50000, "ODIN_AUTO_MS");
    private static final Patch.Val ODIN_DRAW_MS = Patch.ofInt(79, "1 odin", "odin_draw_ms", 2000, "ODIN_DRAW_MS");
    private static final Patch.Val SPREAD_BASE = Patch.of(79, "1 odin", "spread_base", 0.10, "거리 대비 퍼짐 반지름");
    private static final Patch.Val SPREAD_MOVE = Patch.of(79, "1 odin", "spread_move", 0.10, "거리 대비 퍼짐 반지름");
    private static final Patch.Val SPREAD_AIR = Patch.of(79, "1 odin", "spread_air", 0.15, "거리 대비 퍼짐 반지름");
    private static final Patch.Val FIRE_SLOW = Patch.of(79, "1 odin", "fire_slow", 0.8, "쏘는 동안 이동 속도 80%");
    private static final Patch.Val TRAP_SETUP_MS = Patch.ofInt(79, "2 trap", "trap_setup_ms", 2000, "TRAP_SETUP_MS");
    private static final Patch.Val TRAP_CHARGE_MS = Patch.ofInt(79, "2 trap", "trap_charge_ms", 60000, "TRAP_CHARGE_MS");
    private static final Patch.Val TRAP_MAX_CHARGES = Patch.ofInt(79, "2 trap", "trap_max_charges", 4, "TRAP_MAX_CHARGES");
    private static final Patch.Val TRAP_MAX_PLACED = Patch.ofInt(79, "2 trap", "trap_max_placed", 8, "TRAP_MAX_PLACED");
    private static final Patch.Val TRAP_MAX_TRIGGERS = Patch.ofInt(79, "2 trap", "trap_max_triggers", 3, "TRAP_MAX_TRIGGERS");
    private static final Patch.Val TRAP_BREAK_HITS = Patch.ofInt(79, "2 trap", "trap_break_hits", 8, "TRAP_BREAK_HITS");
    private static final Patch.Val TRAP_DMG = Patch.of(79, "2 trap", "trap_dmg", 0.5, "TRAP_DMG");
    private static final Patch.Val TRAP_BREAK_HP = Patch.of(79, "2 trap", "trap_break_hp", 0.5, "TRAP_BREAK_HP");
    private static final Patch.Val TRAP_HOLD_MS = Patch.ofInt(79, "2 trap", "trap_hold_ms", 5000, "TRAP_HOLD_MS");
    private static final Patch.Val TRAP_REARM_MS = Patch.ofInt(79, "2 trap", "trap_rearm_ms", 60000, "TRAP_REARM_MS");
    private static final Patch.Val TRAP_LIFE_MS = Patch.ofInt(79, "2 trap", "trap_life_ms", 30 * 60 * 1000L, "TRAP_LIFE_MS");
    private static final Patch.Val TRAP_HALF = Patch.of(79, "2 trap", "trap_half", 0.7, "밟는 판정 반폭 (블록)");
    private static final Patch.Val TRUCK_MAX = Patch.of(79, "3 truck", "truck_max", 30, "TRUCK_MAX");
    private static final Patch.Val TRUCK_FAST_UNTIL = Patch.of(79, "3 truck", "truck_fast_until", 10, "TRUCK_FAST_UNTIL");
    private static final Patch.Val TRUCK_ACCEL_LOW = Patch.of(79, "3 truck", "truck_accel_low", 10, "0 → 10 m/s : 1초 — 임의로 정한 값");
    private static final Patch.Val TRUCK_ACCEL_HIGH = Patch.of(79, "3 truck", "truck_accel_high", 2.5, "10 m/s 에서 2.5 → 30 m/s 근처 0.8 m/s² — 임의로 정한 값");
    private static final Patch.Val TRUCK_ACCEL_TOP = Patch.of(79, "3 truck", "truck_accel_top", 0.8, "10 m/s 에서 2.5 → 30 m/s 근처 0.8 m/s² — 임의로 정한 값");
    private static final Patch.Val TRUCK_BRAKE = Patch.of(79, "3 truck", "truck_brake", 20, "TRUCK_BRAKE");
    private static final Patch.Val TRUCK_COAST = Patch.of(79, "3 truck", "truck_coast", 3, "TRUCK_COAST");
    private static final Patch.Val TRUCK_REVERSE_MAX = Patch.of(79, "3 truck", "truck_reverse_max", 8, "TRUCK_REVERSE_MAX");
    private static final Patch.Val TRUCK_REVERSE_ACCEL = Patch.of(79, "3 truck", "truck_reverse_accel", 5, "TRUCK_REVERSE_ACCEL");
    private static final Patch.Val TRUCK_TURN = Patch.of(79, "3 truck", "truck_turn", 4.5, "틱당 최대 회전 (도) — 임의로 정한 값 (3.5 → 4.5)");
    private static final Patch.Val TRUCK_STEP = Patch.of(79, "3 truck", "truck_step", 3.0, "TRUCK_STEP");
    private static final Patch.Val TRUCK_BOARD_RANGE = Patch.of(79, "3 truck", "truck_board_range", 10, "TRUCK_BOARD_RANGE");
    private static final Patch.Val TRUCK_HP_MULT = Patch.of(79, "3 truck", "truck_hp_mult", 10, "트럭 내구도 = 주인 최대 체력 1000%");
    private static final Patch.Val TRUCK_BROKEN_CD = Patch.of(79, "3 truck", "truck_broken_cd", 60, "부서지면 소환 쿨타임 (초) — 임의로 정한 값");
    private static final Patch.Val SUMMON_SEC_PER_M = Patch.of(79, "3 truck", "summon_sec_per_m", 1.0, "회수할 때 트럭과 나 사이 1m 당 쿨타임 1초");
    private static final Patch.Val SUMMON_OTHER_WORLD = Patch.of(79, "3 truck", "summon_other_world", 60, "다른 월드에서 부르면 — 임의로 정한 값");
    private static final Patch.Val STORAGE_RANGE = Patch.of(79, "3 truck", "storage_range", 3, "트럭에서 3m 안이면 짐칸 상자를 열 수 있음");
    private static final Patch.Val ROADKILL_SPEED = Patch.of(79, "3 truck roadkill", "roadkill_speed", 10, "초속 10m 이상이면 부딪힌 대상에 피해 (2026-12-01)");
    private static final Patch.Val ROADKILL_MIN = Patch.of(79, "3 truck roadkill", "roadkill_min", 0.85, "10m/s = 85% → 최대 속도 30m/s = 300% (속도에 비례)");
    private static final Patch.Val ROADKILL_MAX = Patch.of(79, "3 truck roadkill", "roadkill_max", 3.0, "10m/s = 85% → 최대 속도 30m/s = 300% (속도에 비례)");
    private static final Patch.Val ROADKILL_KNOCK = Patch.of(79, "3 truck roadkill", "roadkill_knock", 0.5, "넉백 = 속도의 50% (10m/s → 5m/s)");
    private static final Patch.Val ROADKILL_GAP_MS = Patch.ofInt(79, "3 truck roadkill", "roadkill_gap_ms", 5000, "같은 대상은 5초에 한 번");
    private static final Patch.Val AUTO_PERIOD_MS = Patch.ofInt(79, "4 mode", "auto_period_ms", 5000, "AUTO_PERIOD_MS");
    private static final Patch.Val AUTO_SPAN_MS = Patch.ofInt(79, "4 mode", "auto_span_ms", 3000, "AUTO_SPAN_MS");
    private static final Patch.Val AUTO_ATTACKER_MS = Patch.ofInt(79, "4 mode", "auto_attacker_ms", 10000, "AUTO_ATTACKER_MS");
    private static final Patch.Val AUTO_SHOTS = Patch.ofInt(79, "4 mode", "auto_shots", 9, "AUTO_SHOTS");
    private static final Patch.Val AUTO_DMG = Patch.of(79, "4 mode", "auto_dmg", 0.10, "초속 120m");
    private static final Patch.Val AUTO_SPEED = Patch.of(79, "4 mode", "auto_speed", 6.0, "초속 120m");
    private static final Patch.Val AUTO_RANGE = Patch.of(79, "4 mode", "auto_range", 30, "초속 120m");
    private static final Patch.Val COVER_GAP_MS = Patch.ofInt(79, "4 mode", "cover_gap_ms", 100, "자동 사격 (엄호 · 적대) : 발 사이 0.1초");
    private static final Patch.Val COVER_DMG = Patch.of(79, "4 mode", "cover_dmg", 0.13, "자동 사격 발당 13% (오딘과 같게)");
    // ===== 여기까지 =====
    /** 140m — /rk-patch 값으로 매번 계산 */
    private static double odinRange() {
        return ODIN_FALL_START.d() + 1 / ODIN_FALL_PER_M.d();
    }
    private static final double MOVE_EPS = 0.03;                  // 한 틱에 이만큼 넘게 움직이면 '이동 중'
    private static final double ODIN_MUZZLE = 1.71;               // 손잡이 → 총구 (블록) = 91.4px × 0.3 / 16
    private static final float ODIN_SCALE = 0.3f;                 // 원래 길이 8블록 → 약 2.4블록 — 임의로 정한 값

    // ===== 곰덫 =====
    private static final float TRAP_SCALE = 0.5f;                 // 보이는 크기 (원래 지름 약 1.4 → 0.7)
    private static final long TRAP_TICK_FROM_MS = 2000;           // 풀리기 2초 전부터 째깍 소리

    // ===== 트럭 =====
    private static final double TRUCK_STOPPED = 0.3;              // 이보다 느리면 '멈춤' (짐칸 탑승 가능)
    private static final double GRAVITY = 0.08, CLIMB_MIN = 0.3, GROUND_SNAP = 0.4;
    private static final double PITCH_MAX = 45, PITCH_RATE = 3, ROLL_MAX = 30;
    private static final double WHEEL_DROP = 6;      // 바퀴 밑 바닥을 이만큼 더 아래까지 찾음 (블록)
    private static final double CLEARANCE = 0.7;     // 차체 배 높이 (가운데 바닥이 이보다 높으면 차체를 올림)   // 앞뒤 기울기 최대 · 틱당 변화 (도) — 임의로 정한 값
    private static final double CAMERA_EXTRA = 10.0;               // 탑승 중 F5 카메라 거리 + (임의로 정한 값)
    private static final float TRUCK_SCALE = 1.5f;                // 모델 1.5배 (길이 약 8블록) — 임의로 정한 값
    // 모델 좌표 (px, 앞 = -X, 위 = +Y, 오른쪽 = -Z)
    private static final double FRONT = 40.0 / 16 * TRUCK_SCALE, REAR = 38.0 / 16 * TRUCK_SCALE, HALF_W = 12.0 / 16 * TRUCK_SCALE;   // 벽 충돌 판정 (모델보다 조금 작게 — 앞 44 · 뒤 42 · 폭 16 에서 줄임)
    private static final double WHEEL_FRONT = 24.8 / 16 * TRUCK_SCALE, WHEEL_REAR = 31.0 / 16 * TRUCK_SCALE, WHEEL_SIDE = 14.0 / 16 * TRUCK_SCALE;
    private static final Vector3f DRIVER_SEAT = new Vector3f(-19f, 15.0f, 0f);       // 가운데 운전석, 의자 (16.2) 보다 조금 아래
    private static final Vector3f DRIVER_DOOR = new Vector3f(-19f, 0f, -32f);
    private static final Vector3f[] CARGO_SEATS = {new Vector3f(10f, 20.3f, 8.4f), new Vector3f(25f, 20.3f, 8.4f),
            new Vector3f(10f, 20.3f, -8.4f), new Vector3f(25f, 20.3f, -8.4f)};
    private static final Vector3f CARGO_EXIT = new Vector3f(52f, 0f, 0f);
    private static final Vector3f TURRET = new Vector3f(5.5f, 38f, 0f);     // 포탑 손잡이 자리 (탄통이 지붕에 안 박히게 조금 위)
    private static final float[] HITBOX_X = {-36f, -18f, 0f, 18f, 36f};      // 탑승용 판정 (트럭 길이 따라 5개)
    private static final float HITBOX_W = 2.2f, HITBOX_H = 3.2f;            // 판정 하나 크기 (블록) — 트럭 폭보다 조금 좁게
    private static final double TRACER_GAP = 2.5;                          // 궤적 입자 간격 (블록)
    private static final float TURRET_SCALE = 0.4f;                         // 포탑 오딘 크기 (손에 드는 것 0.3)
    private static final double TURRET_MUZZLE = 91.4 * TURRET_SCALE / 16;   // 손잡이 → 총구 (블록)
    private static final double[] HEADLIGHT_AHEAD = {3, 11, 20};   // 앞 범퍼에서 이만큼 앞에 빛 (블록) — 임의로 정한 값 (2026-12-28 최적화 : 5곳 → 3곳)
    private static final int LIGHT_DARK = 11;                              // 트럭 자리 밝기가 이 이하일 때만 전조등 (밝으면 티도 안 나는데 조명 계산만 함)
    private static final int STORAGE_FIRST_SLOT = 4, STORAGE_COUNT = 3;     // 5 · 6 · 7번 칸

    // ===== 4 모드 (트럭 포탑 자동 사격) =====
    private enum Mode {
        OFF("미가동", NamedTextColor.GRAY), COVER("엄호 사격", NamedTextColor.AQUA), HOSTILE("적대 사격", NamedTextColor.RED);
        final String label;
        final NamedTextColor color;

        Mode(String label, NamedTextColor color) {
            this.label = label;
            this.color = color;
        }
    }

    // ===== 모델 =====
    private final CubeModel odinModel, turretModel, trapOpen, trapClosed, truckModel;
    private final List<Weapon> weapons;
    private final NamespacedKey cameraKey;

    private static final class Bullet {
        WaterShot water;
        UUID owner;
        World world;
        Vector pos, dir;
        double traveled, atk;
        double speed = ODIN_SPEED.d(), range = odinRange(), fallStart = ODIN_FALL_START.d(), fallPer = ODIN_FALL_PER_M.d(), ratio = ODIN_DMG.d();
        boolean tracer;
        Particle.DustOptions dust = ODIN_DUST;
        Set<UUID> ignore;
        AbilityUtil.Pierce pc;      // 관통 인챈트 (처음 움직일 때 만듦)
    }

    private static final Particle.DustOptions ODIN_DUST = new Particle.DustOptions(Color.fromRGB(255, 210, 120), 0.7f);
    private static final Particle.DustOptions AUTO_DUST = new Particle.DustOptions(Color.fromRGB(255, 90, 60), 0.8f);

    private enum TrapState { ARMED, HOLDING, REARMING }

    private static final class Trap {
        UUID owner;
        World world;
        Location at;
        CubeModel.Instance model;
        boolean closedModel;
        Interaction hitbox;
        TrapState state = TrapState.ARMED;
        UUID victim;
        long holdUntil, rearmAt, expireAt;
        int triggers, hits;
        double damage, breakHp, atk;
        org.bukkit.block.data.BlockData floor;
        final Set<UUID> inside = new HashSet<>();
    }

    private static final class Truck {
        UUID owner;
        World world;
        Vector pos;
        double yaw, speed, vy;
        double pitch;                           // 앞뒤 기울기 (도, + = 앞이 위로)
        double roll;                            // 좌우 기울기 (도, + = 왼쪽이 위로)
        boolean airborne;
        double hp, maxHp;                       // 내구도 = 주인 최대 체력 × 10
        CubeModel.Instance body;
        CubeModel.Instance turret;
        ItemDisplay driverSeat;
        final ItemDisplay[] cargo = new ItemDisplay[4];
        final List<Interaction> hitboxes = new ArrayList<>();
        boolean ending;
        float aimYaw, aimPitch;                 // 자동 사격 때 포탑 방향
        int lightKey = -1;                      // 지금 입힌 밝기 (블록 빛 × 16 + 하늘 빛)
        Vector litPos;                          // 전조등을 마지막으로 옮긴 자리 · 방향 · 틱
        double litYaw;
        int litTick;
        final List<Location> lights = new ArrayList<>();    // 보여 준 가짜 빛 블록
        double wheelF = Double.NaN, wheelR = Double.NaN;    // 앞 · 뒷바퀴가 딛는 바닥 높이 (지난 틱)
        final Map<UUID, Long> roadkill = new HashMap<>();   // 로드킬 마지막 시각
    }

    private static final class Extra {
        // 오딘
        int ammo = -1, shots;
        final AbilityUtil.Infinity infinity = new AbilityUtil.Infinity();   // 무한 인챈트
        long reloadUntil, lastShot, nextFire, drawnAt;
        boolean firing;
        int lastSlot = -1;
        Location movePos;
        boolean moving;
        // 곰덫
        int charges = TRAP_MAX_CHARGES.i();
        long chargeAt;
        boolean placing;
        // 트럭
        Truck truck;
        boolean driving;
        Location lastTruckPos;      // 마지막 트럭 자리 (회수한 곳) — 소환 쿨타임 거리 기준
        // 모드 (자동 포탑)
        Mode mode = Mode.OFF;
        UUID coverTarget, attacker;
        long attackedAt, lastBurst, burstStart;
        int burstShots;
        boolean sprintPrev;         // 탑승 중 달리기 키 (지난 틱) — 모드 변경
        boolean jumpPrev;           // 탑승 중 점프 키 (지난 틱) — 포탑 사격
    }

    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Bullet> bullets = new ArrayList<>();
    private final List<Trap> traps = new ArrayList<>();

    public Ability79_Gunner(MinecraftCookieAbility plugin) {
        super(plugin, "odin");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        cameraKey = new NamespacedKey(plugin, "odin_truck_camera");
        odinModel = CubeModel.load(plugin, "models/odin_mg.txt");
        turretModel = CubeModel.load(plugin, "models/odin_turret.txt");      // 오딘 + 방패 · 탄통 · 조준경 (tools/turret_gen.py)
        trapOpen = CubeModel.load(plugin, "models/odin_trap_open.txt");
        trapClosed = CubeModel.load(plugin, "models/odin_trap_closed.txt");
        truckModel = CubeModel.load(plugin, "models/odin_truck.txt");
        weapons = List.of(
                new Weapon(0, "오딘", NamedTextColor.GOLD, Material.CROSSBOW, true, odinModel, new Vector3f(-72f, -6f, 0f), ODIN_SCALE,
                        CubeModel.NEG_X_TO_Z, 0.35, 0.24, 0.32, false, 0, 0),
                new Weapon(1, "곰덫", NamedTextColor.GRAY, Material.IRON_BARS, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(2, "트럭", NamedTextColor.DARK_GREEN, Material.MINECART, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(3, "모드 변경", NamedTextColor.AQUA, Material.COMPARATOR, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(4, "짐칸 1", NamedTextColor.YELLOW, Material.CHEST, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(5, "짐칸 2", NamedTextColor.YELLOW, Material.CHEST, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0),
                new Weapon(6, "짐칸 3", NamedTextColor.YELLOW, Material.CHEST, false, null, new Vector3f(), 1f,
                        new Quaternionf(), 0.4, 0.3, 0.4, true, 0, 0));
        new BukkitRunnable() {
            @Override
            public void run() {
                tickBullets();
                tickTraps();
                tickTrucks();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 79;
    }

    @Override
    public String name() {
        return "보급관";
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

    /**
     * 피해 기준 공격력 = 순수 공격력 + 핫바 (무장 전 핫바) 아이템 중 무기 공격력이 가장 높은 것.
     * (CombatStance 기본은 "무장 직전 들고 있던 무기" — 79번은 사용자 요청으로 핫바 최고값)
     */
    @Override
    protected double atk(Player p) {
        Data d = data.get(p.getUniqueId());
        org.bukkit.inventory.ItemStack[] bar = d != null && d.active && d.saved != null ? d.saved : null;
        double best = 0;
        for (int i = 0; i < 9; i++) {
            org.bukkit.inventory.ItemStack it = bar != null ? (i < bar.length ? bar[i] : null) : p.getInventory().getItem(i);
            if (it == null || it.getType().isAir() || isWeaponItem(it)) continue;
            best = Math.max(best, itemAttack(it));
        }
        double pure = d != null && d.active ? StatBridge.getAttackDamage(p) - heldWeaponAttack(p) : StatBridge.getPureAttack(p);
        return Math.max(0, pure) + best;
    }

    /** 무기 효과도 피해 기준과 같은 무기 = 무장 전 핫바에서 공격력이 가장 높은 것 */
    @Override
    protected org.bukkit.inventory.ItemStack stanceWeapon(Player p, Data d) {
        if (d.saved == null) return null;
        org.bukkit.inventory.ItemStack best = null;
        double bestAtk = 0;
        for (int i = 0; i < 9 && i < d.saved.length; i++) {
            org.bukkit.inventory.ItemStack it = d.saved[i];
            if (it == null || it.getType().isAir() || isWeaponItem(it)) continue;
            double a = itemAttack(it);
            if (best == null || a > bestAtk) {
                best = it;
                bestAtk = a;
            }
        }
        return best;
    }

    /** 지금 손에 든 아이템이 더하는 공격력 (무장 중엔 무기 아이템 = 보통 0) */
    private static double heldWeaponAttack(Player p) {
        return StatBridge.getWeaponAttack(p);
    }

    /** 아이템이 주 손에서 더하는 공격력 (덧셈 보정만, 아이템에 직접 붙은 게 있으면 그것, 없으면 바닐라 기본) */
    @SuppressWarnings("deprecation")
    private static double itemAttack(org.bukkit.inventory.ItemStack it) {
        java.util.Collection<AttributeModifier> mods = null;
        org.bukkit.inventory.meta.ItemMeta meta = it.getItemMeta();
        if (meta != null && meta.hasAttributeModifiers()) mods = meta.getAttributeModifiers(Attribute.ATTACK_DAMAGE);
        if (mods == null) mods = it.getType().getDefaultAttributeModifiers(org.bukkit.inventory.EquipmentSlot.HAND).get(Attribute.ATTACK_DAMAGE);
        double sum = 0;
        if (mods != null) {
            for (AttributeModifier m : mods) {
                if (m.getOperation() != AttributeModifier.Operation.ADD_NUMBER) continue;
                org.bukkit.inventory.EquipmentSlotGroup g = m.getSlotGroup();
                if (g != org.bukkit.inventory.EquipmentSlotGroup.ANY && g != org.bukkit.inventory.EquipmentSlotGroup.HAND
                        && g != org.bukkit.inventory.EquipmentSlotGroup.MAINHAND) continue;
                sum += m.getAmount();
            }
        }
        return sum;
    }

    private Extra extra(Player p) {
        Extra x = extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
        refill(p, x);
        refreshCharges(x);
        return x;
    }

    // =========================================================================
    // 오딘 탄약
    // =========================================================================

    private static double haste(Player p) {
        return Math.max(0, Math.min(90, StatBridge.getSkillHaste(p))) / 100.0;
    }

    private static int odinMax(Player p) {
        return ODIN_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) * ODIN_PER_AP.d());
    }

    private void refill(Player p, Extra x) {
        long now = System.currentTimeMillis();
        int max = odinMax(p);
        if (x.ammo < 0) {
            x.ammo = max;
            x.infinity.start(p);
        }
        if (x.reloadUntil != 0 && now >= x.reloadUntil) {
            x.reloadUntil = 0;
            x.ammo = max;
            x.infinity.start(p);
            p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 0.8f);
        }
        if (x.reloadUntil == 0 && x.ammo < max && !x.firing && now - x.lastShot >= (long) (ODIN_AUTO_MS.l() * (1 - haste(p)) * AbilityUtil.quickCharge(p))) x.ammo = max;   // 빠른 장전
        x.ammo = Math.min(x.ammo, max);
    }

    @Override
    protected void startReload(Player p, Data d) {
        Extra x = extra(p);
        if (x.reloadUntil != 0 || x.ammo >= odinMax(p)) return;
        stopFiring(p, x);
        x.infinity.rearm(p);                                   // 무한 : 직접 재장전하면 다시 켜짐
        x.reloadUntil = System.currentTimeMillis() + (long) (ODIN_RELOAD_MS.l() * (1 - haste(p)) * AbilityUtil.quickCharge(p));   // 빠른 장전
        markAction(d);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 1.0f, 0.7f);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    /** 무장 중 F = 끝 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onSwapHand(player, manager);
        Data d = data.get(player.getUniqueId());
        if (d != null) exit(player, d);
        return true;
    }

    /** 트럭 운전 중 : 1번 칸 좌클릭 = 포탑 오딘 연사 토글 (직접 쏘면 미가동 모드로), 4번 칸 = 모드 변경, 나머지 칸 = 아무것도 안 함 */
    @Override
    protected boolean leftClickOverride(Player p, Data d) {
        Extra x = extra(p);
        if (!onTruck(p, x)) return false;
        int slot = p.getInventory().getHeldItemSlot();
        if (slot == 3) {                        // 1번 칸 사격은 점프 키, 모드 변경은 달리기 키로도 (tickStance)
            cycleMode(p, x);
        } else if (slot >= STORAGE_FIRST_SLOT && slot < STORAGE_FIRST_SLOT + STORAGE_COUNT) {
            openStorage(p, x, slot - STORAGE_FIRST_SLOT);
        }
        return true;
    }

    private void cycleMode(Player p, Extra x) {
        Mode[] all = Mode.values();
        setMode(p, x, all[(x.mode.ordinal() + 1) % all.length]);
    }

    private void setMode(Player p, Extra x, Mode m) {
        x.mode = m;
        x.burstStart = 0;
        p.playSound(p.getLocation(), Sound.BLOCK_COMPARATOR_CLICK, 1.0f, m == Mode.OFF ? 0.6f : 1.2f);
        p.sendActionBar(Component.text("모드 : " + m.label, m.color));
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        switch (slot) {
            case 0 -> toggleFire(p, x, d);
            case 1 -> startTrap(p, d, x);
            case 2 -> truckLeftClick(p, d, x);
            case 3 -> cycleMode(p, x);
            case 4, 5, 6 -> openStorage(p, x, slot - STORAGE_FIRST_SLOT);
            default -> { }
        }
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!inStance(player)) return super.onRightClick(player, manager);
        Extra x = extra(player);
        if (x.firing) {
            stopFiring(player, x);
            return true;
        }
        if (x.driving || !manager.isFreshRightClick(player)) return true;
        if (player.getInventory().getHeldItemSlot() == 2) {
            if (x.truck != null) {
                double cost = recallCost(player, x.truck);
                recallTruck(player, x, true);
                if (cost >= 1) manager.setCooldown(player, Cool.AB, Math.max(manager.get(player, Cool.AB), Math.floor(cost)));
            }
            return true;
        }
        // 다른 칸 : 바라보는 트럭 (4.5m 안) 짐칸에 탐 (무장 중엔 상호작용 거리가 0 이라 직접 찾음)
        Location eye = player.getEyeLocation();
        RayTraceResult hit = player.getWorld().rayTraceEntities(eye, eye.getDirection(), 4.5, 0.0, e -> truckOfHitbox(e) != null);
        if (hit != null && hit.getHitEntity() != null) boardCargo(player, truckOfHitbox(hit.getHitEntity()), hit.getHitPosition());
        return true;
    }

    private void toggleFire(Player p, Extra x, Data d) {
        if (x.firing) {
            stopFiring(p, x);
            return;
        }
        AbilityManager m = plugin.getAbilityManager();
        if (x.reloadUntil != 0) return;
        if (x.ammo == 0) x.ammo = x.infinity.refund(p, odinMax(p));   // 무한
        if (x.ammo <= 0) {
            m.flashError(p, "탄약 없음 - Q 재장전");
            return;
        }
        long wait = x.drawnAt + ODIN_DRAW_MS.l() - System.currentTimeMillis();
        if (wait > 0) {
            readyMsg(p, wait);
            return;
        }
        x.firing = true;
        markAction(d);
        if (!onTruck(p, x)) PlayerSpeed.set(p, "odin_fire", FIRE_SLOW.d(), 1.0, false);
    }

    /** 탑승 중 달리기 키 사격 시작 (안내는 키를 막 눌렀을 때만) */
    private void startTurretFire(Player p, Extra x, Data d, boolean pressed) {
        AbilityManager m = plugin.getAbilityManager();
        if (x.reloadUntil != 0) return;
        if (x.ammo == 0) x.ammo = x.infinity.refund(p, odinMax(p));   // 무한
        if (x.ammo <= 0) {
            if (pressed) m.flashError(p, "탄약 없음 - Q 재장전");
            return;
        }
        long wait = x.drawnAt + ODIN_DRAW_MS.l() - System.currentTimeMillis();
        if (wait > 0) {
            if (pressed) readyMsg(p, wait);
            return;
        }
        x.firing = true;
        markAction(d);
        if (x.mode != Mode.OFF) setMode(p, x, Mode.OFF);
    }

    /** 준비 중 안내 = 채팅 (화면 가운데 글씨가 타이틀을 가려서) */
    private static void readyMsg(Player p, long waitMs) {
        p.playSound(p.getLocation(), org.bukkit.Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.6f);      // 쿨타임 = 소리만 (규칙 14)
    }

    private void stopFiring(Player p, Extra x) {
        x.firing = false;
        if (p != null) PlayerSpeed.clear(p, "odin_fire");
    }

    // =========================================================================
    // 매 틱 (무장 중)
    // =========================================================================

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        int slot = p.getInventory().getHeldItemSlot();
        // 오딘을 새로 들면 (또는 트럭에 타면) 2초 준비
        int holding = onTruck(p, x) ? 100 : slot;
        if (holding != x.lastSlot) {
            x.lastSlot = holding;
            if (holding == 0 || holding == 100) x.drawnAt = now;
            if (x.firing) stopFiring(p, x);
        }
        Location here = p.getLocation();
        x.moving = x.movePos != null && x.movePos.getWorld() == here.getWorld() && x.movePos.distanceSquared(here) > MOVE_EPS * MOVE_EPS;
        x.movePos = here;
        // 트럭에 탄 동안 : 점프 (스페이스) 키를 누르고 있는 동안 포탑 오딘 사격 (직접 쏘면 미가동 모드로), 달리기 키 = 모드 변경
        if (onTruck(p, x)) {
            org.bukkit.Input in = p.getCurrentInput();
            boolean jump = in.isJump();
            boolean pressed = jump && !x.jumpPrev;
            x.jumpPrev = jump;
            if (jump && !x.firing) startTurretFire(p, x, d, pressed);
            else if (!jump && x.firing) stopFiring(p, x);
            boolean sprint = in.isSprint();
            if (sprint && !x.sprintPrev) cycleMode(p, x);
            x.sprintPrev = sprint;
        } else {
            x.sprintPrev = false;
            x.jumpPrev = false;
        }
        if (x.firing) {
            if ((!onTruck(p, x) && (slot != 0 || p.isSprinting())) || x.reloadUntil != 0) {
                stopFiring(p, x);
            } else if (x.ammo <= 0) {
                stopFiring(p, x);
                plugin.getAbilityManager().flashError(p, "탄약 없음 - Q 재장전");
            } else if (now + 25 >= x.nextFire) {
                volley(p, x, now);
            }
        }
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        stopFiring(p, x);
        x.lastSlot = -1;
        if (x.driving && x.truck != null) leaveDriver(p, x, x.truck);
    }

    @Override
    protected boolean hideHeld(Player p, Data d, Weapon w) {
        Extra x = extras.get(p.getUniqueId());
        return x != null && onTruck(p, x);
    }

    /** 내 트럭에 타 있음 (운전석 또는 짐칸) — 이때 1번 칸 = 포탑 오딘 */
    private static boolean onTruck(Player p, Extra x) {
        Truck t = x.truck;
        if (t == null) return false;
        if (x.driving) return true;
        Entity v = p.getVehicle();
        if (v == null) return false;
        for (ItemDisplay s : t.cargo) if (s == v) return true;
        return false;
    }

    // =========================================================================
    // 1 오딘 : 사격
    // =========================================================================

    private void volley(Player p, Extra x, long now) {
        x.nextFire = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, ODIN_GAP_MS.l());   // 공격속도 (2026-12-01, 1틱보다 빨라지지는 않음)
        x.lastShot = now;
        AbilityUtil.useWear(p, null);
        Location from;
        Vector look = p.getEyeLocation().getDirection().normalize();
        double spread = SPREAD_BASE.d();
        Set<UUID> ignore = new HashSet<>();
        ignore.add(p.getUniqueId());
        boolean turret = onTruck(p, x);
        if (turret) {
            Truck t = x.truck;
            for (ItemDisplay s : t.cargo) if (s != null) for (Entity e : s.getPassengers()) ignore.add(e.getUniqueId());
            // 포탑은 내 조준선 (눈 → 시선 레이캐스트) 이 닿은 지점을 향해 쏨
            look = turretAimDir(t, p, ignore);
            from = turretBase(t).add(look.clone().multiply(TURRET_MUZZLE)).toLocation(t.world);
            spread = 0;                                 // 포탑 사격은 탄퍼짐 없음
        } else {
            from = muzzle(p, weaponAt(0), ODIN_MUZZLE);
            if (x.moving && !p.isSneaking()) spread += SPREAD_MOVE.d();
            if (!p.isOnGround()) spread += SPREAD_AIR.d();
        }
        Location eye = p.getEyeLocation();
        double atk = atk(p);
        int n = Math.min(ODIN_PER_VOLLEY.i(), x.ammo);
        x.ammo -= n;
        for (int i = 0; i < n; i++) {
            Bullet b = new Bullet();
            b.owner = p.getUniqueId();
            b.world = p.getWorld();
            // 걸어서 쏘면 눈에서 판정 (조준점 그대로), 트럭에서는 포탑 총구에서
            b.pos = (turret ? from : eye).toVector();
            b.dir = spreadDir(look, spread);
            b.atk = atk;
            b.tracer = i == 0 && ++x.shots % 2 == 0;         // 궤적은 2발에 하나 (프레임 드랍)
            b.ignore = ignore;
            b.water = new WaterShot(b.range);
            bullets.add(b);
        }
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 2, 0.04, 0.04, 0.04, 0.02);
        w.spawnParticle(Particle.FLAME, from, 1, 0.02, 0.02, 0.02, 0.005);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.7f, 1.6f);
        w.playSound(from, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.5f, 0.6f);
    }

    /** 원뿔 (반지름 = 거리 × spread) 안 고르게 무작위 */
    private static Vector spreadDir(Vector dir, double spread) {
        Vector a = Math.abs(dir.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector u = dir.getCrossProduct(a).normalize();
        Vector v = dir.getCrossProduct(u).normalize();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double rad = spread * Math.sqrt(r.nextDouble()), th = r.nextDouble() * Math.PI * 2;
        return dir.clone().add(u.multiply(rad * Math.cos(th))).add(v.multiply(rad * Math.sin(th))).normalize();
    }

    private static Predicate<Entity> targets(UUID owner, Set<UUID> ignore) {
        return e -> !ignore.contains(e.getUniqueId()) && AbilityUtil.canHit(owner, e);
    }

    private void tickBullets() {
        for (Iterator<Bullet> it = bullets.iterator(); it.hasNext(); ) {
            Bullet b = it.next();
            double step = Math.min(b.speed * b.water.speed(), b.range - b.traveled);
            Location pos = b.pos.toLocation(b.world);
            if (step <= 1e-6 || !pos.isChunkLoaded()) {
                it.remove();
                continue;
            }
            if (b.pc == null) {
                Player o = Bukkit.getPlayer(b.owner);
                if (o != null) b.pc = new AbilityUtil.Pierce(o);
            }
            AbilityUtil.Pierce pc = b.pc;
            RayTraceResult hit = b.world.rayTrace(pos, b.dir, step, FluidCollisionMode.NEVER, true, 0.1,
                    targets(b.owner, b.ignore).and(e -> pc == null || pc.fresh(e)));
            Vector end = hit != null ? hit.getHitPosition() : b.pos.clone().add(b.dir.clone().multiply(step));
            if (!b.water.advance(b.world, b.pos, end) && (b.water.range() < b.range || b.water.speed() < WaterShot.MIN_SPEED)) {
                it.remove();
                continue;
            }
            double moved = end.distance(b.pos);
            if (b.tracer) {
                for (double t = 0; t < moved; t += TRACER_GAP) {
                    Vector pt = b.pos.clone().add(b.dir.clone().multiply(t));
                    b.world.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, b.dust);
                }
            }
            b.traveled += moved;
            b.pos = end;
            if (hit != null) {
                if (hit.getHitEntity() instanceof LivingEntity le) {
                    double mult = Math.max(0, 1 - Math.max(0, b.traveled - b.fallStart) * b.fallPer);
                    double dmg = b.atk * b.ratio * mult * b.water.damage() * (pc == null ? 1 : pc.mult());
                    if (dmg > 0) {
                        le.setNoDamageTicks(0);
                        Player owner = Bukkit.getPlayer(b.owner);
                        if (owner != null) AbilityUtil.abilityDamage(le, dmg, owner, AbilityUtil.Kind.PROJECTILE);
                        else le.damage(dmg);
                    }
                    b.world.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 2, 0.1, 0.1, 0.1, 0.1);
                    if (pc != null && pc.after(le) && b.traveled < b.range - 1e-6) continue;   // 관통 : 계속 날아감
                } else if (hit.getHitBlock() != null) {
                    b.world.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 2, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
                }
                it.remove();
                continue;
            }
            if (b.traveled >= b.range - 1e-6) it.remove();
        }
    }

    // =========================================================================
    // 2 곰덫
    // =========================================================================

    /** 60초마다 1개 (기술가속 X), 최대 4개 */
    private static void refreshCharges(Extra x) {
        long now = System.currentTimeMillis();
        while (x.charges < TRAP_MAX_CHARGES.i() && x.chargeAt != 0 && now >= x.chargeAt) {
            x.charges++;
            x.chargeAt = x.charges < TRAP_MAX_CHARGES.i() ? x.chargeAt + TRAP_CHARGE_MS.l() : 0;
        }
        if (x.charges < TRAP_MAX_CHARGES.i() && x.chargeAt == 0) x.chargeAt = now + TRAP_CHARGE_MS.l();
        if (x.charges >= TRAP_MAX_CHARGES.i()) x.chargeAt = 0;
    }

    private int placedBy(UUID owner) {
        int n = 0;
        for (Trap t : traps) if (t.owner.equals(owner)) n++;
        return n;
    }

    private void startTrap(Player p, Data d, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (x.placing) return;
        if (x.charges <= 0) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        if (placedBy(p.getUniqueId()) >= TRAP_MAX_PLACED.i()) {
            m.flashError(p, "곰덫은 최대 " + TRAP_MAX_PLACED.i() + "개까지 설치할 수 있습니다");
            return;
        }
        if (!p.isOnGround()) {
            m.flashError(p, "땅 위에서만 설치할 수 있습니다");
            return;
        }
        if (trapOpen.isEmpty()) {
            m.flashError(p, "곰덫 모델을 불러오지 못했습니다");
            return;
        }
        markAction(d);
        boolean wasFull = x.charges >= TRAP_MAX_CHARGES.i();
        x.charges--;
        if (wasFull) x.chargeAt = System.currentTimeMillis() + TRAP_CHARGE_MS.l();
        x.placing = true;
        Location at = p.getLocation().clone();
        at.setPitch(0);
        Root.hold(p, "odin_trap");
        World w = p.getWorld();
        w.playSound(at, Sound.BLOCK_CHAIN_PLACE, 1.0f, 0.8f);
        UUID id = p.getUniqueId();
        BukkitRunnable r = new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                Player q = Bukkit.getPlayer(id);
                if (q == null || q.isDead() || !owns(q)) {
                    x.placing = false;
                    x.charges = Math.min(TRAP_MAX_CHARGES.i(), x.charges + 1);       // 못 놓았으면 돌려줌
                    if (q != null) Root.release(q, "odin_trap");
                    cancel();
                    untrackTask(this);
                    return;
                }
                t++;
                if (t % 8 == 0) w.playSound(at, Sound.BLOCK_ANVIL_USE, 0.3f, 1.6f + t / 80f);
                if (t * 50L >= TRAP_SETUP_MS.l()) {
                    x.placing = false;
                    Root.release(q, "odin_trap");
                    placeTrap(q, at);
                    cancel();
                    untrackTask(this);
                }
            }
        };
        trackTask(r);
        r.runTaskTimer(plugin, 1L, 1L);
    }

    private void placeTrap(Player p, Location at) {
        Trap t = new Trap();
        t.owner = p.getUniqueId();
        t.world = at.getWorld();
        t.at = at.clone();
        t.expireAt = System.currentTimeMillis() + TRAP_LIFE_MS.l();
        AttributeInstance maxHp = p.getAttribute(Attribute.MAX_HEALTH);
        t.breakHp = (maxHp == null ? 20 : maxHp.getValue()) * TRAP_BREAK_HP.d();
        t.atk = atk(p);
        t.floor = floorOf(at);
        setTrapModel(t, false);
        t.hitbox = t.world.spawn(at, Interaction.class, e -> {
            e.setInteractionWidth(0.8f);                  // 때리는 판정 = 보이는 크기 (밟는 판정은 TRAP_HALF.d() 그대로)
            e.setInteractionHeight(0.25f);
            e.setPersistent(false);
            e.setResponsive(true);
        });
        // 설치할 때 이미 올라와 있는 생물 (나 포함) 은 한 번 내려갔다 다시 올라와야 걸림
        for (LivingEntity le : onTrap(t)) t.inside.add(le.getUniqueId());
        traps.add(t);
        t.world.playSound(at, Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1.0f, 0.6f);
    }

    private void setTrapModel(Trap t, boolean closed) {
        if (t.model != null && t.closedModel == closed && t.model.isValid()) return;
        if (t.model != null) t.model.remove();
        CubeModel m = closed ? trapClosed : trapOpen;
        t.model = m.spawn(t.at, CubeModel.look(t.at.getYaw(), 0), TRAP_SCALE, new Vector3f(), 1.5f);
        t.closedModel = closed;
        // 철 블록 (턱 고리) = 설치된 바닥 블록 모양으로 (위장)
        if (t.floor != null) {
            for (int i = 0; i < t.model.parts.size() && i < m.loose.size(); i++) {
                if (m.loose.get(i).mat() == Material.IRON_BLOCK) t.model.parts.get(i).setBlock(t.floor);
            }
        }
    }

    /** 덫 아래 바닥 블록 (공기 · 액체 · 모양이 없는 블록이면 null = 철 그대로) */
    private static org.bukkit.block.data.BlockData floorOf(Location at) {
        org.bukkit.block.Block b = at.clone().subtract(0, 0.05, 0).getBlock();
        Material t = b.getType();
        if (t.isAir() || b.isLiquid() || !t.isSolid() && t != Material.SNOW) return null;
        return b.getBlockData();
    }

    private List<LivingEntity> onTrap(Trap t) {
        List<LivingEntity> out = new ArrayList<>();
        BoundingBox box = new BoundingBox(t.at.getX() - TRAP_HALF.d(), t.at.getY() - 0.2, t.at.getZ() - TRAP_HALF.d(),
                t.at.getX() + TRAP_HALF.d(), t.at.getY() + 0.4, t.at.getZ() + TRAP_HALF.d());
        for (Entity e : t.world.getNearbyEntities(box)) {
            if (!(e instanceof LivingEntity le) || le.isDead() || e instanceof ArmorStand) continue;
            if (e instanceof Player pp && (pp.getGameMode() == GameMode.SPECTATOR || pp.getGameMode() == GameMode.CREATIVE)) continue;
            out.add(le);
        }
        return out;
    }

    private void tickTraps() {
        long now = System.currentTimeMillis();
        for (Iterator<Trap> it = traps.iterator(); it.hasNext(); ) {
            Trap t = it.next();
            if (now >= t.expireAt || !t.world.isChunkLoaded(t.at.getBlockX() >> 4, t.at.getBlockZ() >> 4) && now >= t.expireAt) {
                destroyTrap(t, true);
                it.remove();
                continue;
            }
            switch (t.state) {
                case ARMED -> {
                    List<LivingEntity> on = onTrap(t);
                    Set<UUID> now0 = new HashSet<>();
                    LivingEntity entered = null;
                    for (LivingEntity le : on) {
                        now0.add(le.getUniqueId());
                        if (entered == null && !t.inside.contains(le.getUniqueId())) entered = le;
                    }
                    t.inside.clear();
                    t.inside.addAll(now0);
                    if (entered != null) trigger(t, entered, now);
                }
                case HOLDING -> {
                    Entity v = t.victim == null ? null : Bukkit.getEntity(t.victim);
                    long left = t.holdUntil - now;
                    if (left <= 0 || v == null || v.isDead() || !v.isValid()) {
                        release(t, now);
                        if (t.triggers >= TRAP_MAX_TRIGGERS.i()) {
                            destroyTrap(t, true);
                            it.remove();
                        }
                        continue;
                    }
                    // 풀리기 2초 전부터 작은 쇠 소리, 남은 시간이 줄수록 높아짐 (0.2초마다)
                    if (left <= TRAP_TICK_FROM_MS && (now / 50) % 4 == 0) {
                        float pitch = (float) (0.7 + 1.3 * (1 - left / (double) TRAP_TICK_FROM_MS));
                        t.world.playSound(t.at, Sound.BLOCK_NOTE_BLOCK_IRON_XYLOPHONE, 0.35f, pitch);
                        t.world.playSound(t.at, Sound.BLOCK_CHAIN_STEP, 0.25f, 0.8f + pitch * 0.4f);
                    }
                }
                case REARMING -> {
                    if (now >= t.rearmAt) {
                        t.state = TrapState.ARMED;
                        setTrapModel(t, false);
                        t.inside.clear();
                        for (LivingEntity le : onTrap(t)) t.inside.add(le.getUniqueId());
                        t.world.playSound(t.at, Sound.BLOCK_IRON_TRAPDOOR_OPEN, 1.0f, 0.6f);
                    }
                }
            }
        }
    }

    private void trigger(Trap t, LivingEntity victim, long now) {
        t.state = TrapState.HOLDING;
        t.victim = victim.getUniqueId();
        t.holdUntil = now + TRAP_HOLD_MS.l();
        t.triggers++;
        setTrapModel(t, true);
        Player owner = Bukkit.getPlayer(t.owner);
        double dmg = (owner != null ? atk(owner) : t.atk) * TRAP_DMG.d();
        victim.setNoDamageTicks(0);
        try (var look = DamageLook.special(owner)) {
            if (owner != null && owner != victim) AbilityUtil.abilityDamage(victim, dmg, owner);
            else victim.damage(dmg);
        }
        Root.apply(victim, TRAP_HOLD_MS.l(), Particle.CRIT, false);
        victim.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, (int) (TRAP_HOLD_MS.l() / 50), 0, false, false, true));
        t.world.playSound(t.at, Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 1.2f, 0.5f);
        t.world.playSound(t.at, Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.6f);
        t.world.spawnParticle(Particle.CRIT, t.at.clone().add(0, 0.3, 0), 12, 0.3, 0.2, 0.3, 0.1);
    }

    /** 풀려남 → 1분 뒤 다시 열림 */
    private void release(Trap t, long now) {
        t.state = TrapState.REARMING;
        t.rearmAt = now + TRAP_REARM_MS.l();
        t.victim = null;
    }

    private void destroyTrap(Trap t, boolean effect) {
        if (effect && t.world.isChunkLoaded(t.at.getBlockX() >> 4, t.at.getBlockZ() >> 4)) {
            t.world.spawnParticle(Particle.BLOCK, t.at.clone().add(0, 0.2, 0), 20, 0.4, 0.1, 0.4, 0, Material.IRON_BLOCK.createBlockData());
            t.world.playSound(t.at, Sound.ENTITY_ITEM_BREAK, 1.0f, 0.7f);
        }
        if (t.model != null) t.model.remove();
        if (t.hitbox != null) t.hitbox.remove();
    }

    /** 덫 근접 공격 : 8대 또는 설치자 최대 체력 50% 만큼 맞으면 부서짐 */
    @EventHandler(ignoreCancelled = true)
    public void onHitTrap(PrePlayerAttackEntityEvent event) {
        if (!(event.getAttacked() instanceof Interaction it)) return;
        for (Iterator<Trap> iter = traps.iterator(); iter.hasNext(); ) {
            Trap t = iter.next();
            if (t.hitbox != it) continue;
            event.setCancelled(true);
            Player a = event.getPlayer();
            t.hits++;
            t.damage += StatBridge.getAttackDamage(a);
            t.world.playSound(t.at, Sound.BLOCK_ANVIL_LAND, 0.4f, 1.8f);
            t.world.spawnParticle(Particle.CRIT, t.at.clone().add(0, 0.2, 0), 4, 0.2, 0.1, 0.2, 0.05);
            if (t.hits >= TRAP_BREAK_HITS.i() || t.damage >= t.breakHp) {
                if (t.victim != null) {
                    Entity v = Bukkit.getEntity(t.victim);
                    if (v != null) Root.clear(v);
                }
                destroyTrap(t, true);
                iter.remove();
            }
            return;
        }
    }

    // =========================================================================
    // 3 트럭
    // =========================================================================

    private void truckLeftClick(Player p, Data d, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        markAction(d);
        Truck t = x.truck;
        if (t == null) {
            summonTruck(p, x);
            return;
        }
        if (t.world != p.getWorld() || t.pos.distance(p.getLocation().toVector()) > TRUCK_BOARD_RANGE.d()) {
            summonTruck(p, x);                  // 멀리 있으면 내 앞으로 불러옴 (1m 당 쿨타임 1초)
            return;
        }
        boardDriver(p, x, t);
    }

    private static Quaternionf truckRot(Truck t) {
        // look 좌표계 : +Z 앞, +Y 위, +X 왼쪽 → rotateZ(+) = 왼쪽이 올라감
        return CubeModel.look((float) t.yaw, (float) -t.pitch).rotateZ((float) Math.toRadians(t.roll)).mul(CubeModel.NEG_X_TO_Z);
    }

    /** 방향 + 앞뒤 기울기 (+ = 앞이 위로). look 의 pitch 는 + 가 아래라서 반대로 */
    private static Quaternionf truckRot(double yaw, double pitch) {
        return CubeModel.look((float) yaw, (float) -pitch).mul(CubeModel.NEG_X_TO_Z);
    }

    private static Quaternionf truckRot(double yaw) {
        return CubeModel.look((float) yaw, 0).mul(CubeModel.NEG_X_TO_Z);
    }

    /** 트럭 모델 좌표 (px) → 월드 위치 */
    private static Vector local(Truck t, Vector3f px) {
        Vector3f f = truckRot(t).transform(new Vector3f(px).mul(TRUCK_SCALE / 16f));
        return t.pos.clone().add(new Vector(f.x, f.y, f.z));
    }

    private void summonTruck(Player p, Extra x) {
        AbilityManager m = plugin.getAbilityManager();
        if (truckModel.isEmpty()) {
            m.flashError(p, "트럭 모델을 불러오지 못했습니다");
            return;
        }
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        World w = p.getWorld();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location eye = p.getLocation();
        Vector center = eye.toVector().add(fwd.clone().multiply(FRONT + 1.5));
        RayTraceResult ground = w.rayTraceBlocks(new Location(w, center.getX(), eye.getY() + 2.5, center.getZ()), new Vector(0, -1, 0), 6,
                FluidCollisionMode.ALWAYS, true);
        // 땅이 없으면 (공중) 내 발 높이에 놓고 떨어지게 함
        center.setY(ground != null ? ground.getHitPosition().getY() : eye.getY());
        Truck t = new Truck();
        t.owner = p.getUniqueId();
        t.world = w;
        t.pos = center;
        t.yaw = eye.getYaw();
        if (!roomFor(t)) {
            m.flashError(p, "트럭을 놓을 공간이 없습니다");
            return;
        }
        // 이미 있는 트럭 (멀리) 은 회수 → 회수 쿨타임 (나와의 거리 1m 당 1초) 은 새 트럭을 놓은 뒤 적용
        double cost = 0;
        if (x.truck != null) {
            cost = recallCost(p, x.truck);
            recallTruck(p, x, true);
        }
        t.body = truckModel.spawn(t.pos.toLocation(w), truckRot(t.yaw), TRUCK_SCALE, new Vector3f(), 3f);
        t.aimYaw = (float) t.yaw;
        if (!turretModel.isEmpty()) {
            Weapon odin = weaponAt(0);
            t.turret = turretModel.spawn(local(t, TURRET).toLocation(w), turretRot(t.yaw, 0), TURRET_SCALE, odin.pivotPx(), 2.5f);
        }
        t.driverSeat = spawnSeat(t, DRIVER_SEAT);
        for (int i = 0; i < CARGO_SEATS.length; i++) t.cargo[i] = spawnSeat(t, CARGO_SEATS[i]);
        for (float hx : HITBOX_X) {
            Interaction box = w.spawn(local(t, new Vector3f(hx, 0, 0)).toLocation(w), Interaction.class, e -> {
                e.setInteractionWidth(HITBOX_W);
                e.setInteractionHeight(HITBOX_H);
                e.setPersistent(false);
                e.setResponsive(true);
            });
            t.hitboxes.add(box);
        }
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        t.maxHp = (mh == null ? 20 : mh.getValue()) * TRUCK_HP_MULT.d();
        t.hp = t.maxHp;
        x.truck = t;
        if (cost >= 1) m.setCooldown(p, Cool.AB, Math.max(m.get(p, Cool.AB), Math.floor(cost)));
        w.playSound(t.pos.toLocation(w), Sound.BLOCK_PISTON_EXTEND, 1.0f, 0.5f);
        w.playSound(t.pos.toLocation(w), Sound.ENTITY_IRON_GOLEM_REPAIR, 1.0f, 0.6f);
        w.spawnParticle(Particle.CLOUD, t.pos.toLocation(w).add(0, 1, 0), 30, 1.5, 0.6, 1.0, 0.02);
    }

    /** 트럭이 들어갈 자리가 비었는지 (길이 · 폭을 몇 군데 나눠 확인) */
    private boolean roomFor(Truck t) {
        for (float lx = -38; lx <= 38; lx += 12.6f) {
            for (float lz : new float[]{-11, 0, 11}) {
                Vector c = local(t, new Vector3f(lx, 0, lz));
                BoundingBox b = new BoundingBox(c.getX() - 0.3, c.getY() + 0.3, c.getZ() - 0.3, c.getX() + 0.3, c.getY() + 2.1 * TRUCK_SCALE, c.getZ() + 0.3);
                if (t.world.hasCollisionsIn(b)) return false;
            }
        }
        return true;
    }

    private ItemDisplay spawnSeat(Truck t, Vector3f px) {
        Location l = local(t, px).toLocation(t.world);
        l.setYaw((float) t.yaw);
        return t.world.spawn(l, ItemDisplay.class, e -> {
            e.setPersistent(false);
            e.setTeleportDuration(1);
        });
    }

    private void boardDriver(Player p, Extra x, Truck t) {
        if (t.driverSeat == null || !t.driverSeat.isValid()) return;
        Location seat = t.driverSeat.getLocation();
        seat.setYaw(p.getLocation().getYaw());
        seat.setPitch(p.getLocation().getPitch());
        p.teleport(seat);
        t.driverSeat.addPassenger(p);
        x.driving = true;
        stopFiring(p, x);
        AttributeInstance cam = p.getAttribute(Attribute.CAMERA_DISTANCE);
        if (cam != null) {
            cam.removeModifier(cameraKey);
            cam.addModifier(new AttributeModifier(cameraKey, CAMERA_EXTRA, AttributeModifier.Operation.ADD_NUMBER));
        }
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 1.0f, 1.0f);
    }

    /** 운전석에서 내림 (운전석 문 쪽) — 트럭은 그 자리에 멈춤 */
    private void leaveDriver(Player p, Extra x, Truck t) {
        x.driving = false;
        t.speed = 0;
        if (p != null) {
            stopFiring(p, x);
            AttributeInstance cam = p.getAttribute(Attribute.CAMERA_DISTANCE);
            if (cam != null) cam.removeModifier(cameraKey);
        }
        if (t.driverSeat != null && t.driverSeat.isValid()) {
            t.ending = true;
            t.driverSeat.eject();
            t.ending = false;
        }
        clearLights(t);
        if (p == null || !p.isOnline() || p.isDead()) return;
        placeOutside(p, t, DRIVER_DOOR);
        p.setFallDistance(0);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, 1.0f, 1.0f);
    }

    private void placeOutside(Player p, Truck t, Vector3f px) {
        Location out = local(t, px).toLocation(t.world).add(0, 1.0, 0);
        Location ground = AbilityUtil.groundBelow(out.clone().add(0, 2, 0), 6);
        Location dest = ground != null ? ground : out;
        dest.setYaw(p.getLocation().getYaw());
        dest.setPitch(p.getLocation().getPitch());
        p.teleport(dest);
    }

    /** 회수 쿨타임 = 트럭과 나 사이 거리 1m 당 1초 (다른 월드면 SUMMON_OTHER_WORLD.d()) */
    private static double recallCost(Player p, Truck t) {
        if (p.getWorld() != t.world) return SUMMON_OTHER_WORLD.d();
        return p.getLocation().toVector().distance(t.pos) * SUMMON_SEC_PER_M.d();
    }

    private void recallTruck(Player p, Extra x, boolean effect) {
        Truck t = x.truck;
        if (t == null) return;
        if (x.driving && p != null) leaveDriver(p, x, t);
        x.lastTruckPos = t.pos.toLocation(t.world);
        x.truck = null;
        x.driving = false;
        destroyTruck(t, effect);
    }

    private void destroyTruck(Truck t, boolean effect) {
        t.ending = true;
        for (ItemDisplay s : t.cargo) {
            if (s == null || !s.isValid()) continue;
            List<Entity> riders = new ArrayList<>(s.getPassengers());
            s.eject();
            for (Entity e : riders) if (e instanceof Player q && q.isOnline()) placeOutside(q, t, CARGO_EXIT);
            s.remove();
        }
        if (t.driverSeat != null && t.driverSeat.isValid()) {
            t.driverSeat.eject();
            t.driverSeat.remove();
        }
        for (Interaction b : t.hitboxes) b.remove();
        t.hitboxes.clear();
        clearLights(t);
        if (effect && t.world.isChunkLoaded(t.pos.getBlockX() >> 4, t.pos.getBlockZ() >> 4)) {
            Location at = t.pos.toLocation(t.world).add(0, 1, 0);
            t.world.spawnParticle(Particle.CLOUD, at, 30, 1.5, 0.6, 1.0, 0.02);
            t.world.playSound(at, Sound.BLOCK_PISTON_CONTRACT, 1.0f, 0.5f);
        }
        if (t.body != null) t.body.remove();
        if (t.turret != null) t.turret.remove();
    }

    // ----- 매 틱 : 운전 -----

    private void tickTrucks() {
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            Truck t = x.truck;
            if (t == null) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (!t.body.isValid()) {
                recallTruck(p, x, false);
                continue;
            }
            if (x.driving) {
                if (p == null || p.isDead() || !inStance(p) || t.driverSeat == null || !t.driverSeat.isValid()) {
                    leaveDriver(p, x, t);
                } else {
                    if (p.getVehicle() != t.driverSeat) t.driverSeat.addPassenger(p);
                    drive(p, t);
                    p.setFallDistance(0);
                    updateLights(t);
                    if (Math.abs(t.speed) >= ROADKILL_SPEED.d()) roadkill(p, t);
                }
            } else {
                // 운전자가 없어도 중력 (멈춘 채로 떨어지기 · 땅에 붙기)
                t.speed = 0;
                if (t.world.isChunkLoaded(t.pos.getBlockX() >> 4, t.pos.getBlockZ() >> 4)) move(t);
            }
            if (p != null) autoTurret(p, x, t, System.currentTimeMillis());
            render(t, p != null && onTruck(p, x) ? p : null);
        }
    }

    private void drive(Player p, Truck t) {
        Input in = p.getCurrentInput();
        boolean fwd = in.isForward(), back = in.isBackward();
        double dt = 1.0 / 20.0;
        if (fwd && !back) {
            if (t.speed < 0) t.speed = Math.min(0, t.speed + TRUCK_BRAKE.d() * dt);
            else {
                double a = t.speed < TRUCK_FAST_UNTIL.d() ? TRUCK_ACCEL_LOW.d()
                        : TRUCK_ACCEL_HIGH.d() + (TRUCK_ACCEL_TOP.d() - TRUCK_ACCEL_HIGH.d()) * ((t.speed - TRUCK_FAST_UNTIL.d()) / (TRUCK_MAX.d() - TRUCK_FAST_UNTIL.d()));
                t.speed = Math.min(TRUCK_MAX.d(), t.speed + a * dt);
            }
        } else if (back && !fwd) {
            if (t.speed > 0) t.speed = Math.max(0, t.speed - TRUCK_BRAKE.d() * dt);
            else t.speed = Math.max(-TRUCK_REVERSE_MAX.d(), t.speed - TRUCK_REVERSE_ACCEL.d() * dt);
        } else {
            if (t.speed > 0) t.speed = Math.max(0, t.speed - TRUCK_COAST.d() * dt);
            else if (t.speed < 0) t.speed = Math.min(0, t.speed + TRUCK_COAST.d() * dt);
        }
        // A/D : 커브 (느리면 덜 돌고, 아주 빠르면 조금 덜 돔), 후진은 반대로
        int steer = (in.isRight() ? 1 : 0) - (in.isLeft() ? 1 : 0);
        if (steer != 0 && Math.abs(t.speed) > 0.05) {
            double k = Math.min(1, Math.abs(t.speed) / 6.0) * (1 - 0.45 * Math.abs(t.speed) / TRUCK_MAX.d());
            t.yaw = wrap(t.yaw + steer * TRUCK_TURN.d() * k * Math.signum(t.speed));
        }
        move(t);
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

    /** 수평 이동 (3칸 턱까지 오름, 더 높은 벽은 멈춤) + 중력 — 63번 바이크와 같은 방식 */
    private void move(Truck t) {
        World w = t.world;
        Vector h = heading(t.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        Vector dir = t.speed < 0 ? h.clone().multiply(-1) : h.clone();
        double front = t.speed >= 0 ? FRONT : REAR;
        double left = Math.abs(t.speed / 20.0);
        double y = t.pos.getY();
        // 앞 · 뒤 끝의 기준 높이 = 그쪽 바퀴가 딛는 높이 (비탈 · 계단에서 차체 가운데보다 높음)
        double baseF = Double.isNaN(t.wheelF) ? y : Math.max(y, t.wheelF);
        double baseR = Double.isNaN(t.wheelR) ? y : Math.max(y, t.wheelR);
        double baseMove = t.speed >= 0 ? baseF : baseR;
        while (left > 1e-6) {
            double s = Math.min(0.25, left);
            Vector next = t.pos.clone().add(dir.clone().multiply(s));
            boolean blocked = false;
            for (double side : new double[]{-HALF_W, 0, HALF_W}) {
                Vector probe = next.clone().add(dir.clone().multiply(front)).add(right.clone().multiply(side));
                if (tooHigh(w, probe, baseMove)) {
                    blocked = true;
                    break;
                }
            }
            if (blocked) {
                if (Math.abs(t.speed) > 6) w.playSound(t.pos.toLocation(w), Sound.ENTITY_IRON_GOLEM_DAMAGE, 0.8f, 0.6f);
                t.speed = 0;
                break;
            }
            t.pos = next;
            left -= s;
        }
        // 높이 : 바퀴 4개를 따로 찾음 (아래로 깊게 — 2칸 넘게 내려간 바퀴도 찾음, 끝내 없으면 아주 아래로 봄)
        //   차체 높이 = 앞 (좌우 중 높은 쪽) · 뒤의 가운데, 단 차체 가운데 아래 바닥에 배가 닿지 않게 (CLEARANCE)
        //   앞뒤 차이 = 앞뒤 기울기, 좌우 차이 = 좌우 기울기
        double fall = Math.max(0, -t.vy);
        double gC = Double.NaN;
        double[] wheel = new double[5];
        boolean anyWheel = false;
        double[][] probes = {{0, 0}, {WHEEL_FRONT, WHEEL_SIDE}, {WHEEL_FRONT, -WHEEL_SIDE}, {-WHEEL_REAR, WHEEL_SIDE}, {-WHEEL_REAR, -WHEEL_SIDE}};
        for (int i = 0; i < probes.length; i++) {
            double[] o = probes[i];
            Vector at = t.pos.clone().add(h.clone().multiply(o[0])).add(right.clone().multiply(o[1]));
            double base = i == 0 ? y : (i <= 2 ? baseF : baseR);
            double fromY = base + TRUCK_STEP.d() + 0.05;
            double one = Double.NaN;
            if (!collides(w, at, fromY - 0.02, fromY + 0.02)) {
                double depth = TRUCK_STEP.d() + 2.0 + fall + (base - y) + (i == 0 ? 0 : WHEEL_DROP);
                one = groundAt(w, at.getX(), at.getZ(), fromY, depth, base);
            }
            if (i == 0) {
                gC = one;
            } else if (Double.isNaN(one)) {
                wheel[i] = base - WHEEL_DROP - 2;           // 바닥이 없음 = 낭떠러지
            } else {
                wheel[i] = one;
                anyWheel = true;
            }
        }
        double gF = Math.max(wheel[1], wheel[2]), gR = Math.max(wheel[3], wheel[4]);
        double gRight = Math.max(wheel[1], wheel[3]), gLeft = Math.max(wheel[2], wheel[4]);   // o[1] > 0 = 오른쪽
        double gy = Double.NEGATIVE_INFINITY;
        double pitchTarget = 0, rollTarget = 0;
        if (anyWheel) {
            t.wheelF = gF;
            t.wheelR = gR;
            gy = (gF + gR) / 2;
            pitchTarget = Math.toDegrees(Math.atan2(gF - gR, WHEEL_FRONT + WHEEL_REAR));
            rollTarget = Math.toDegrees(Math.atan2(gLeft - gRight, WHEEL_SIDE * 2));
        }
        if (!Double.isNaN(gC)) gy = Math.max(gy, gC - CLEARANCE);
        boolean hit = gy > Double.NEGATIVE_INFINITY;
        if (t.vy <= 0 && hit && gy >= t.pos.getY() - GROUND_SNAP - fall) {
            if (gy > t.pos.getY()) t.pos.setY(Math.min(gy, t.pos.getY() + Math.max(CLIMB_MIN, Math.abs(t.speed) / 20.0 * 0.8)));
            else t.pos.setY(gy);
            t.vy = 0;
            t.airborne = false;
        } else {
            pitchTarget = 0;
            rollTarget = 0;
            t.vy = Math.max(-3.0, t.vy - GRAVITY);
            double ny = t.pos.getY() + t.vy;
            if (hit && ny <= gy) {
                ny = gy;
                t.vy = 0;
                t.airborne = false;
            } else {
                t.airborne = true;
            }
            t.pos.setY(ny);
        }
        // 기울기는 서서히 (틱당 최대 PITCH_RATE 도), 최대 ±PITCH_MAX 도
        pitchTarget = Math.max(-PITCH_MAX, Math.min(PITCH_MAX, pitchTarget));
        t.pitch += Math.max(-PITCH_RATE, Math.min(PITCH_RATE, pitchTarget - t.pitch));
        rollTarget = Math.max(-ROLL_MAX, Math.min(ROLL_MAX, rollTarget));
        t.roll += Math.max(-PITCH_RATE, Math.min(PITCH_RATE, rollTarget - t.roll));
    }

    /** 이 자리 (0.3 × 0.3) 의 y0 ~ y1 에 실제 충돌 모양이 있는지 — 나뭇잎은 무시 (뚫고 지나감) */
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

    /**
     * (x, z) 에서 fromY 부터 아래로 depth 만큼 내려가며 처음 딛는 면의 높이 (없으면 NaN).
     * 나뭇잎은 지금 높이 (curY) 보다 0.6 넘게 위면 뚫고 지나가고, 그 아래면 밟음
     */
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

    private static boolean tooHigh(World w, Vector at, double y) {
        return collides(w, at, y + TRUCK_STEP.d() + 0.02, y + TRUCK_STEP.d() + 0.3);
    }

    /** 오딘 포탑 회전 : 시선 방향 (모델 앞 -X → +Z) */
    private Quaternionf turretRot(double yaw, double pitch) {
        return CubeModel.look((float) yaw, (float) pitch).mul(weaponAt(0).modelFix());
    }

    private Vector turretBase(Truck t) {
        return local(t, TURRET).add(new Vector(0, 0.15, 0));
    }

    /** 내 눈에서 시선으로 레이캐스트 (블록 · 생물, 탄 사람 제외) 한 지점 → 포탑에서 그 지점으로 가는 방향 */
    private Vector turretAimDir(Truck t, Player p, Set<UUID> ignore) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        RayTraceResult hit = p.getWorld().rayTrace(eye, look, odinRange(), FluidCollisionMode.NEVER, true, 0.1, targets(p.getUniqueId(), ignore));
        Vector aim = hit != null ? hit.getHitPosition() : eye.toVector().add(look.clone().multiply(odinRange()));
        Vector d = aim.subtract(turretBase(t));
        return d.lengthSquared() < 1e-6 ? look : d.normalize();
    }

    private Set<UUID> riders(Truck t) {
        Set<UUID> out = new HashSet<>();
        out.add(t.owner);
        if (t.driverSeat != null) for (Entity e : t.driverSeat.getPassengers()) out.add(e.getUniqueId());
        for (ItemDisplay s : t.cargo) if (s != null) for (Entity e : s.getPassengers()) out.add(e.getUniqueId());
        return out;
    }

    // ----- 4 모드 : 트럭 포탑 자동 사격 (5초마다 3초 동안 9발, 탄약 X) -----

    private void autoTurret(Player p, Extra x, Truck t, long now) {
        if (x.mode == Mode.OFF || (x.firing && onTruck(p, x)) || t.turret == null) return;
        Location base = local(t, TURRET).add(new Vector(0, 0.15, 0)).toLocation(t.world);
        if (x.burstStart != 0) {
            if (x.burstShots >= AUTO_SHOTS.i()) {
                x.burstStart = 0;
                return;
            }
            long gap = COVER_GAP_MS.l();                    // 엄호 · 적대 모두 0.1초 간격
            if (now < x.burstStart + x.burstShots * gap) {
                LivingEntity keep = findTarget(x, t, base, now);
                if (keep != null) aimAt(t, base, keep);
                return;
            }
            LivingEntity target = findTarget(x, t, base, now);
            if (target == null) {
                x.burstStart = 0;
                return;
            }
            autoShot(p, x, t, base, target);
            x.burstShots++;
            return;
        }
        if (now - x.lastBurst < AUTO_PERIOD_MS.l()) return;
        LivingEntity target = findTarget(x, t, base, now);
        if (target == null) return;
        x.lastBurst = now;
        x.burstStart = now;
        x.burstShots = 1;
        autoShot(p, x, t, base, target);
    }

    /** 엄호 : 내가 마지막으로 때린 대상 / 적대 : 나를 때린 대상 (10초 안) 우선, 없으면 가장 가까운 적대 몹. 30m · 보이는 대상만 */
    private LivingEntity findTarget(Extra x, Truck t, Location base, long now) {
        if (x.mode == Mode.COVER) return usable(x.coverTarget, t, base);
        if (x.attacker != null && now - x.attackedAt <= AUTO_ATTACKER_MS.l()) {
            LivingEntity a = usable(x.attacker, t, base);
            if (a != null) return a;
        }
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (LivingEntity le : base.getWorld().getNearbyLivingEntities(base, AUTO_RANGE.d())) {
            if (!(le instanceof org.bukkit.entity.Enemy) || le.isDead()) continue;
            double dd = le.getLocation().distanceSquared(base);
            if (dd < bestD && visible(base, le)) {
                best = le;
                bestD = dd;
            }
        }
        return best;
    }

    private LivingEntity usable(UUID id, Truck t, Location base) {
        if (id == null || id.equals(t.owner)) return null;
        if (!(Bukkit.getEntity(id) instanceof LivingEntity le) || le.isDead() || le.getWorld() != base.getWorld()) return null;
        if (le instanceof Player pp && (pp.getGameMode() == GameMode.SPECTATOR || pp.getGameMode() == GameMode.CREATIVE)) return null;
        if (le.getLocation().distance(base) > AUTO_RANGE.d() || !visible(base, le)) return null;
        return le;
    }

    private static boolean visible(Location from, LivingEntity le) {
        Vector to = le.getBoundingBox().getCenter();
        Vector d = to.clone().subtract(from.toVector());
        double len = d.length();
        if (len < 1e-6) return true;
        return from.getWorld().rayTraceBlocks(from, d.multiply(1 / len), len, FluidCollisionMode.NEVER, true) == null;
    }

    private static void aimAt(Truck t, Location base, LivingEntity le) {
        Vector d = le.getBoundingBox().getCenter().subtract(base.toVector());
        Location l = base.clone();
        l.setDirection(d);
        t.aimYaw = l.getYaw();
        t.aimPitch = l.getPitch();
    }

    private void autoShot(Player p, Extra x, Truck t, Location base, LivingEntity target) {
        AbilityUtil.useWear(p, null);
        aimAt(t, base, target);
        Vector dir = target.getBoundingBox().getCenter().subtract(base.toVector()).normalize();
        Location from = base.clone().add(dir.clone().multiply(TURRET_MUZZLE));
        Bullet b = new Bullet();
        b.owner = p.getUniqueId();
        b.world = t.world;
        b.pos = from.toVector();
        b.dir = dir;
        b.atk = atk(p);
        b.speed = AUTO_SPEED.d();
        b.range = AUTO_RANGE.d() + 6;
        b.fallPer = 0;
        b.ratio = COVER_DMG.d();                        // 엄호 · 적대 모두 13%
        b.tracer = true;
        b.dust = AUTO_DUST;
        b.ignore = new HashSet<>();
        b.ignore.add(p.getUniqueId());
        for (ItemDisplay s : t.cargo) if (s != null) for (Entity e : s.getPassengers()) b.ignore.add(e.getUniqueId());
        b.water = new WaterShot(b.range);
        bullets.add(b);
        t.world.spawnParticle(Particle.SMOKE, from, 2, 0.04, 0.04, 0.04, 0.02);
        t.world.spawnParticle(Particle.FLAME, from, 1, 0.02, 0.02, 0.02, 0.005);
        t.world.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 0.9f, 1.3f);
        t.world.playSound(from, Sound.BLOCK_NOTE_BLOCK_SNARE, 0.6f, 0.5f);
    }

    /** 엄호 대상 (내가 때린 대상) · 나를 때린 대상 기록 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamageTrack(org.bukkit.event.entity.EntityDamageByEntityEvent event) {
        Entity src = event.getDamager();
        if (src instanceof org.bukkit.entity.Projectile proj && proj.getShooter() instanceof Entity sh) src = sh;
        Entity victim = event.getEntity();
        if (src == victim) return;
        if (src instanceof Player p && victim instanceof LivingEntity) {
            Extra x = extras.get(p.getUniqueId());
            if (x != null) x.coverTarget = victim.getUniqueId();
        }
        if (victim instanceof Player v && src instanceof LivingEntity) {
            Extra x = extras.get(v.getUniqueId());
            if (x != null) {
                x.attacker = src.getUniqueId();
                x.attackedAt = System.currentTimeMillis();
            }
        }
    }

    // ----- 전조등 : 트럭 앞 바닥을 밝힘 (빈 칸에 보이지 않는 빛 블록을 근처 플레이어에게만 보여 줌, 월드는 안 바뀜) -----

    private static final org.bukkit.block.data.BlockData LIGHT_15 = Material.LIGHT.createBlockData(bd -> ((org.bukkit.block.data.Levelled) bd).setLevel(15));

    /** 빛 블록이 하나 옮겨질 때마다 화면이 둘레 청크를 다시 그림 (프레임 드랍) → 3블록 움직이거나 15도 돌 때만, 0.25초에 한 번까지 */
    private void updateLights(Truck t) {
        int tick = Bukkit.getCurrentTick();
        if (tick - t.litTick < 5) return;
        boolean moved = t.litPos == null || t.litPos.distanceSquared(t.pos) > 0.04 || Math.abs(wrap(t.yaw - t.litYaw)) > 2;
        boolean far = t.litPos == null || t.litPos.distanceSquared(t.pos) >= 9 || Math.abs(wrap(t.yaw - t.litYaw)) >= 15;
        if (!far && !(moved && tick - t.litTick >= 20)) return;
        t.litTick = tick;
        t.litPos = t.pos.clone();
        t.litYaw = t.yaw;
        if (t.pos.clone().add(new Vector(0, 2, 0)).toLocation(t.world).getBlock().getLightLevel() > LIGHT_DARK) {
            clearLights(t);
            return;
        }
        Vector h = heading(t.yaw);
        List<Location> want = new ArrayList<>();
        for (double d : HEADLIGHT_AHEAD) {
            Location l = t.pos.clone().add(h.clone().multiply(FRONT + d)).toLocation(t.world);
            // 트럭 높이 위 3칸 ~ 아래 4칸에서 바닥 바로 위 빈 칸
            Location found = null;
            for (int dy = 3; dy >= -4; dy--) {
                Location c0 = l.clone().add(0, dy, 0);
                if (c0.getBlock().getType().isAir() && !c0.clone().add(0, -1, 0).getBlock().isPassable()) {
                    found = c0.clone().add(0, 0, 0);
                    break;
                }
            }
            if (found == null) continue;
            Location bl = found.getBlock().getLocation();
            if (!want.contains(bl)) want.add(bl);
        }
        if (want.equals(t.lights)) return;
        List<Player> viewers = new ArrayList<>();
        Location c = t.pos.toLocation(t.world);
        for (Player v : t.world.getPlayers()) if (v.getLocation().distanceSquared(c) < 64 * 64) viewers.add(v);
        for (Location old : t.lights) {
            if (want.contains(old)) continue;
            for (Player v : viewers) v.sendBlockChange(old, old.getBlock().getBlockData());
        }
        for (Location nl : want) {
            if (t.lights.contains(nl)) continue;
            for (Player v : viewers) v.sendBlockChange(nl, LIGHT_15);
        }
        t.lights.clear();
        t.lights.addAll(want);
    }

    // ----- 로드킬 : 초속 20m 이상으로 부딪힌 생물에 공격력 100% (같은 대상 5초에 한 번) -----

    private void roadkill(Player p, Truck t) {
        long now = System.currentTimeMillis();
        Vector h = heading(t.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        Set<UUID> riders = new HashSet<>();
        riders.add(p.getUniqueId());
        for (ItemDisplay s : t.cargo) if (s != null) for (Entity e : s.getPassengers()) riders.add(e.getUniqueId());
        double halfW = 17.8 / 16 * TRUCK_SCALE, height = 3.6;
        Location mid = t.pos.toLocation(t.world).add(0, height / 2, 0);
        double reach = Math.max(FRONT, REAR) + 1;
        for (LivingEntity le : t.world.getNearbyLivingEntities(mid, reach, height, reach)) {
            if (!AbilityUtil.canHit(p, le) || riders.contains(le.getUniqueId())) continue;
            Long last = t.roadkill.get(le.getUniqueId());
            if (last != null && now - last < ROADKILL_GAP_MS.l()) continue;
            BoundingBox box = le.getBoundingBox();
            Vector rel = box.getCenter().subtract(t.pos);
            double along = rel.dot(h), side = Math.abs(rel.dot(right)), half = box.getWidthX() / 2;
            if (along < -REAR - half || along > FRONT + half || side > halfW + half) continue;
            if (box.getMaxY() < t.pos.getY() - 0.5 || box.getMinY() > t.pos.getY() + height) continue;
            t.roadkill.put(le.getUniqueId(), now);
            le.setNoDamageTicks(0);
            double sp = Math.abs(t.speed);
            double k = Math.max(0, Math.min(1, (sp - ROADKILL_SPEED.d()) / (TRUCK_MAX.d() - ROADKILL_SPEED.d())));
            try (var look = DamageLook.special(p)) {
                AbilityUtil.abilityDamage(le, atk(p) * (ROADKILL_MIN.d() + (ROADKILL_MAX.d() - ROADKILL_MIN.d()) * k), p);
            }
            Vector push = h.clone().multiply(Math.signum(t.speed) * sp * ROADKILL_KNOCK.d() / 20.0).setY(0.35);
            Cc.push(le, Cc.Type.KNOCKBACK, le.getVelocity().add(push));
            t.world.playSound(le.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 1.0f, 0.6f);
            t.world.playSound(le.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.7f);
        }
        if (t.roadkill.size() > 64) t.roadkill.values().removeIf(v -> now - v >= ROADKILL_GAP_MS.l());
    }

    private void clearLights(Truck t) {
        t.litPos = null;
        if (t.lights.isEmpty()) return;
        for (Player v : t.world.getPlayers()) {
            for (Location old : t.lights) v.sendBlockChange(old, old.getBlock().getBlockData());
        }
        t.lights.clear();
    }

    /**
     * 블록 디스플레이는 자기 위치 (트럭 바닥 가운데) 의 빛으로 그려져서, 비탈에서 그 점이 땅에 묻히면 순간 새까매짐.
     * → 트럭 위 빈 공간의 빛을 재서 모든 큐브에 그 밝기를 직접 입힘 (발광 큐브는 그대로 15)
     */
    private void applyLight(Truck t) {
        Location top = local(t, new Vector3f(0, 30, 0)).toLocation(t.world);
        org.bukkit.block.Block b = top.getBlock();
        for (int i = 0; i < 3 && b.getType().isOccluding(); i++) b = b.getRelative(org.bukkit.block.BlockFace.UP);
        int block = b.getLightFromBlocks(), sky = b.getLightFromSky();
        int key = block * 16 + sky;
        if (key == t.lightKey) return;
        t.lightKey = key;
        org.bukkit.entity.Display.Brightness br = new org.bukkit.entity.Display.Brightness(block, sky);
        for (CubeModel.Instance inst : new CubeModel.Instance[]{t.body, t.turret}) {
            if (inst != null) inst.brightness(br);
        }
    }

    private void render(Truck t, Player driver) {
        Location at = t.pos.toLocation(t.world);
        t.body.moveTo(at);
        t.body.pose(truckRot(t), TRUCK_SCALE, 1);
        applyLight(t);
        if (t.turret != null && t.turret.isValid()) {
            // 운전자가 미가동 모드면 시선, 아니면 자동 사격 방향
            Extra ox = extras.get(t.owner);
            boolean manual = driver != null && (ox == null || ox.mode == Mode.OFF);
            float yaw = t.aimYaw, pitch = t.aimPitch;
            if (manual) {
                Location dl = turretBase(t).toLocation(t.world);
                dl.setDirection(turretAimDir(t, driver, riders(t)));     // 내 조준점을 향함
                yaw = dl.getYaw();
                pitch = dl.getPitch();
            }
            t.turret.moveTo(local(t, TURRET).toLocation(t.world));
            t.turret.pose(turretRot(yaw, pitch), TURRET_SCALE, 1);
        }
        seatTo(t.driverSeat, local(t, DRIVER_SEAT), t);
        for (int i = 0; i < t.cargo.length; i++) seatTo(t.cargo[i], local(t, CARGO_SEATS[i]), t);
        for (int i = 0; i < t.hitboxes.size(); i++) {
            Interaction b = t.hitboxes.get(i);
            if (b.isValid()) b.teleport(local(t, new Vector3f(HITBOX_X[i], 0, 0)).toLocation(t.world));
        }
    }

    private static void seatTo(ItemDisplay seat, Vector pos, Truck t) {
        if (seat == null || !seat.isValid()) return;
        Location l = pos.toLocation(t.world);
        l.setYaw((float) t.yaw);
        seat.teleport(l, TeleportFlag.EntityState.RETAIN_PASSENGERS);
    }

    private Truck truckOfHitbox(Entity e) {
        for (Extra x : extras.values()) {
            if (x.truck == null) continue;
            for (Interaction b : x.truck.hitboxes) if (b == e) return x.truck;
        }
        return null;
    }

    /**
     * 트럭 판정 (Interaction) 을 좌클릭 = 허공 좌클릭과 같게 능력으로 넘김.
     * 운전석 · 짐칸은 판정 상자 안이라, 이게 없으면 탄 채로 좌클릭이 트럭을 때린 걸로 처리되어 사격이 안 됨
     */
    @EventHandler(ignoreCancelled = true)
    public void onHitTruck(PrePlayerAttackEntityEvent event) {
        Truck t = truckOfHitbox(event.getAttacked());
        if (t == null) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        boolean rider = p.getUniqueId().equals(t.owner) || p.getVehicle() == t.driverSeat;
        for (ItemDisplay s : t.cargo) if (p.getVehicle() == s) rider = true;
        if (rider) {
            org.ratta.minecraftCookieAbility.ability.Ability ab = plugin.getAbilityManager().getAbility(p);
            if (ab != null) ab.onLeftClick(p, plugin.getAbilityManager());
            return;
        }
        // 다른 사람의 근접 공격 = 트럭 내구도 감소 (때린 사람 공격력만큼)
        damageTruck(t, StatBridge.getAttackDamage(p));
        Location at = event.getAttacked().getLocation().add(0, 1.2, 0);
        t.world.playSound(at, Sound.ENTITY_IRON_GOLEM_HURT, 0.8f, 1.4f);
        t.world.spawnParticle(Particle.CRIT, at, 6, 0.4, 0.4, 0.4, 0.1);
    }

    private void damageTruck(Truck t, double dmg) {
        if (t.ending || dmg <= 0) return;
        t.hp -= dmg;
        if (t.hp > 0) return;
        Extra x = extras.get(t.owner);
        Player owner = Bukkit.getPlayer(t.owner);
        Location at = t.pos.toLocation(t.world).add(0, 1.5, 0);
        t.world.spawnParticle(Particle.EXPLOSION, at, 3, 1.5, 0.6, 1.0, 0);
        t.world.spawnParticle(Particle.LARGE_SMOKE, at, 40, 2.0, 0.8, 1.2, 0.03);
        t.world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.8f);
        if (x != null && x.truck == t) recallTruck(owner, x, false);
        else destroyTruck(t, false);
        if (owner != null) {
            AbilityManager m = plugin.getAbilityManager();
            m.setCooldown(owner, Cool.AB, Math.max(m.get(owner, Cool.AB), TRUCK_BROKEN_CD.d()));
            m.flashError(owner, "트럭이 부서졌습니다");
        }
    }

    /** 트럭 우클릭 (누구나, 나 포함) = 짐칸 */
    @EventHandler(ignoreCancelled = true)
    public void onClickTruck(PlayerInteractEntityEvent event) {
        Truck t = truckOfHitbox(event.getRightClicked());
        if (t == null) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        if (p.getVehicle() != null) {
            // 탄 사람의 우클릭이 트럭 판정에 걸림 → 능력 우클릭으로 (연사 멈춤 등)
            org.ratta.minecraftCookieAbility.ability.Ability ab = plugin.getAbilityManager().getAbility(p);
            if (ab != null) ab.onRightClick(p, plugin.getAbilityManager());
            plugin.getAbilityManager().markRightClick(p);
            return;
        }
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.getWorld().rayTraceEntities(eye, eye.getDirection(), 6, 0.0, e -> e == event.getRightClicked());
        boardCargo(p, t, hit != null ? hit.getHitPosition() : event.getRightClicked().getLocation().toVector());
    }

    /** 짐칸 : 누른 자리에서 가장 가까운 좌석, 거기 사람이 있으면 빈자리 중 무작위 (트럭이 멈췄을 때만, 나도 가능 — 조종은 X) */
    private void boardCargo(Player p, Truck t, Vector clicked) {
        if (t == null || p.getVehicle() != null) return;
        AbilityManager m = plugin.getAbilityManager();
        if (Math.abs(t.speed) > TRUCK_STOPPED) {
            m.flashError(p, "트럭이 멈췄을 때만 탈 수 있습니다");
            return;
        }
        ItemDisplay nearest = null;
        double best = Double.MAX_VALUE;
        List<ItemDisplay> free = new ArrayList<>();
        for (ItemDisplay s : t.cargo) {
            if (s == null || !s.isValid()) continue;
            boolean empty = s.getPassengers().isEmpty();
            if (empty) free.add(s);
            double dd = s.getLocation().toVector().distanceSquared(clicked);
            if (dd < best) {
                best = dd;
                nearest = s;
            }
        }
        if (free.isEmpty()) {
            m.flashError(p, "짐칸이 꽉 찼습니다");
            return;
        }
        ItemDisplay seat = nearest != null && nearest.getPassengers().isEmpty() ? nearest : free.get(ThreadLocalRandom.current().nextInt(free.size()));
        p.teleport(seat.getLocation());
        seat.addPassenger(p);
        p.playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.8f, 1.2f);
    }

    /** 앉기로 내리기 : 운전자는 운전석 문 쪽, 짐칸은 트럭 뒤 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            Truck t = x.truck;
            if (t == null || t.ending) continue;
            if (event.getDismounted() == t.driverSeat) {
                event.setCancelled(true);
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (x.truck == t && x.driving) leaveDriver(p, x, t);
                });
                return;
            }
            for (ItemDisplay s : t.cargo) {
                if (event.getDismounted() != s) continue;
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (p.isOnline() && p.getVehicle() == null) placeOutside(p, t, CARGO_EXIT);
                });
                return;
            }
        }
    }

    /** 트럭에 탄 사람 (운전자 · 짐칸) 낙하 피해 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        Entity v = p.getVehicle();
        if (v == null) return;
        for (Extra x : extras.values()) {
            Truck t = x.truck;
            if (t == null) continue;
            if (v == t.driverSeat) event.setCancelled(true);
            for (ItemDisplay s : t.cargo) if (v == s) event.setCancelled(true);
        }
    }

    @EventHandler
    public void onJoinCamera(PlayerJoinEvent event) {
        AttributeInstance cam = event.getPlayer().getAttribute(Attribute.CAMERA_DISTANCE);
        if (cam != null) cam.removeModifier(cameraKey);
        PlayerSpeed.clear(event.getPlayer(), "odin_fire");
    }

    @EventHandler
    public void onDisableGunner(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            if (en.getValue().truck != null) recallTruck(Bukkit.getPlayer(en.getKey()), en.getValue(), false);
        }
        for (Trap t : traps) destroyTrap(t, false);
        traps.clear();
        for (UUID owner : storages.keySet()) saveStorage(owner);
        bullets.clear();
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        if (!inStance(player)) return idleBar(player);
        Extra x = extra(player);
        long now = System.currentTimeMillis();
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        int slot = player.getInventory().getHeldItemSlot();
        if (x.driving && x.truck != null) {
            return Component.text("트럭 " + Math.round(Math.abs(x.truck.speed)) + " m/s" + (x.truck.speed < -0.05 ? " (후진)" : ""), NamedTextColor.WHITE)
                    .append(sep).append(odinBar(player, x, now)).append(sep).append(Component.text(x.mode.label, x.mode.color))
                    .append(sep).append(hpBar(x.truck))
                    .append(sep).append(Component.text("달리기 = 사격 · 앉기 = 내리기", NamedTextColor.GRAY));
        }
        return switch (slot) {
            case 0 -> odinBar(player, x, now).append(sep).append(Component.text("재장전 Q", NamedTextColor.GRAY));
            case 1 -> {
                Component c = Component.text("곰덫 " + x.charges + "/" + TRAP_MAX_CHARGES.i(), x.charges > 0 ? NamedTextColor.WHITE : NamedTextColor.RED);
                if (x.chargeAt != 0) c = c.append(Component.text(" (" + Cool.format(Math.max(0, x.chargeAt - now) / 1000.0) + "s)", NamedTextColor.GRAY));
                yield c.append(sep).append(Component.text("설치 " + placedBy(player.getUniqueId()) + "/" + TRAP_MAX_PLACED.i(), NamedTextColor.GRAY));
            }
            case 2 -> {
                Truck t = x.truck;
                double cd = manager.get(player, Cool.AB);
                Component cdc = cd > 0 ? sep.append(Component.text("소환 " + Cool.format(cd) + "s", NamedTextColor.RED)) : Component.empty();
                if (t == null) yield Component.text("트럭 : 좌클릭 = 소환", NamedTextColor.WHITE).append(cdc);
                double dist = t.world == player.getWorld() ? t.pos.distance(player.getLocation().toVector()) : Double.MAX_VALUE;
                boolean near = dist <= TRUCK_BOARD_RANGE.d();
                yield Component.text("트럭 " + (dist > 999 ? "?" : Math.round(dist) + "m"), near ? NamedTextColor.WHITE : NamedTextColor.GRAY)
                        .append(sep).append(hpBar(t))
                        .append(sep).append(Component.text(near ? "좌클릭 = 탑승 · 우클릭 = 회수" : "좌클릭 = 불러오기 · 우클릭 = 회수", NamedTextColor.GRAY)).append(cdc);
            }
            case 3 -> Component.text("모드 : " + x.mode.label, x.mode.color).append(sep)
                    .append(Component.text("좌클릭 = 바꾸기 (미가동 → 엄호 → 적대)", NamedTextColor.GRAY));
            case 4, 5, 6 -> {
                Truck t = x.truck;
                boolean near = t != null && distToTruck(t, player.getLocation()) <= STORAGE_RANGE.d();
                yield Component.text("짐칸 " + (slot - STORAGE_FIRST_SLOT + 1), NamedTextColor.YELLOW).append(sep)
                        .append(Component.text(t == null ? "트럭이 없습니다" : near ? "좌클릭 = 열기" : "트럭 3m 안에서 열 수 있음",
                                near ? NamedTextColor.WHITE : NamedTextColor.GRAY));
            }
            default -> null;
        };
    }

    // =========================================================================
    // 짐칸 상자 (5 · 6 · 7번 칸) — plugins/<플러그인>/odin_storage/<UUID>.yml 에 저장 (서버가 꺼져도 남음)
    // =========================================================================

    private static final class StorageHolder implements org.bukkit.inventory.InventoryHolder {
        final UUID owner;
        final int index;
        org.bukkit.inventory.Inventory inv;

        StorageHolder(UUID owner, int index) {
            this.owner = owner;
            this.index = index;
        }

        @Override
        public org.bukkit.inventory.Inventory getInventory() {
            return inv;
        }
    }

    private final Map<UUID, org.bukkit.inventory.Inventory[]> storages = new HashMap<>();

    private java.io.File storageFile(UUID owner) {
        return new java.io.File(new java.io.File(plugin.getDataFolder(), "odin_storage"), owner + ".yml");
    }

    private org.bukkit.inventory.Inventory[] storagesOf(UUID owner) {
        org.bukkit.inventory.Inventory[] arr = storages.get(owner);
        if (arr != null) return arr;
        arr = new org.bukkit.inventory.Inventory[STORAGE_COUNT];
        org.bukkit.configuration.file.YamlConfiguration cfg = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(storageFile(owner));
        for (int i = 0; i < STORAGE_COUNT; i++) {
            StorageHolder h = new StorageHolder(owner, i);
            h.inv = Bukkit.createInventory(h, 54, Component.text("트럭 짐칸 " + (i + 1)));
            org.bukkit.configuration.ConfigurationSection sec = cfg.getConfigurationSection("box" + i);
            if (sec != null) {
                for (String k : sec.getKeys(false)) {
                    try {
                        int slot = Integer.parseInt(k);
                        org.bukkit.inventory.ItemStack it = sec.getItemStack(k);
                        if (it != null && slot >= 0 && slot < 54) h.inv.setItem(slot, it);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            arr[i] = h.inv;
        }
        storages.put(owner, arr);
        return arr;
    }

    private void saveStorage(UUID owner) {
        org.bukkit.inventory.Inventory[] arr = storages.get(owner);
        if (arr == null) return;
        org.bukkit.configuration.file.YamlConfiguration cfg = new org.bukkit.configuration.file.YamlConfiguration();
        for (int i = 0; i < arr.length; i++) {
            for (int slot = 0; slot < arr[i].getSize(); slot++) {
                org.bukkit.inventory.ItemStack it = arr[i].getItem(slot);
                if (it != null && !it.getType().isAir()) cfg.set("box" + i + "." + slot, it);
            }
        }
        java.io.File f = storageFile(owner);
        try {
            f.getParentFile().mkdirs();
            cfg.save(f);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("79번 짐칸 저장 실패 (" + owner + "): " + e.getMessage());
        }
    }

    /** 트럭 몸체 (길이 · 폭 상자) 에서 떨어진 수평 거리 (높이 차가 4 넘으면 매우 큼) */
    private static double distToTruck(Truck t, Location at) {
        if (at.getWorld() != t.world || Math.abs(at.getY() - t.pos.getY()) > 4.5) return Double.MAX_VALUE;
        Vector h = heading(t.yaw);
        Vector right = new Vector(-h.getZ(), 0, h.getX());
        Vector rel = at.toVector().subtract(t.pos);
        double along = rel.dot(h), side = rel.dot(right), halfW = 17.8 / 16 * TRUCK_SCALE;
        double da = along > FRONT ? along - FRONT : (along < -REAR ? -REAR - along : 0);
        double ds = Math.max(0, Math.abs(side) - halfW);
        return Math.hypot(da, ds);
    }

    private void openStorage(Player p, Extra x, int index) {
        AbilityManager m = plugin.getAbilityManager();
        if (x.truck == null) {
            m.flashError(p, "트럭이 있어야 짐칸을 열 수 있습니다");
            return;
        }
        if (!x.driving && distToTruck(x.truck, p.getLocation()) > STORAGE_RANGE.d()) {
            m.flashError(p, "트럭 " + (int) STORAGE_RANGE.d() + "m 안에서만 열 수 있습니다");
            return;
        }
        p.openInventory(storagesOf(p.getUniqueId())[index]);
        p.playSound(p.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.8f, 0.9f);
    }

    @EventHandler
    public void onStorageClose(org.bukkit.event.inventory.InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof StorageHolder h)) return;
        saveStorage(h.owner);
        if (event.getPlayer() instanceof Player p) p.playSound(p.getLocation(), Sound.BLOCK_CHEST_CLOSE, 0.8f, 0.9f);
    }

    private static Component hpBar(Truck t) {
        double r = t.maxHp <= 0 ? 1 : t.hp / t.maxHp;
        return Component.text("내구도 " + Math.round(Math.max(0, r) * 100) + "%", r > 0.5 ? NamedTextColor.GREEN : r > 0.2 ? NamedTextColor.YELLOW : NamedTextColor.RED);
    }

    private Component odinBar(Player p, Extra x, long now) {
        if (x.reloadUntil != 0) {
            return Component.text("오딘 : 재장전 중 " + Cool.format(Math.max(0, (x.reloadUntil - now) / 1000.0)) + "s", NamedTextColor.YELLOW);
        }
        Component c = Component.text("오딘 " + x.ammo + "/" + odinMax(p), x.ammo > 0 ? NamedTextColor.WHITE : NamedTextColor.RED);
        long wait = x.drawnAt + ODIN_DRAW_MS.l() - now;
        if (wait > 0 && !x.firing) c = c.append(Component.text(" 준비 " + Cool.format(wait / 1000.0) + "s", NamedTextColor.GRAY));
        if (x.firing) c = c.append(Component.text(" 연사 중", NamedTextColor.GOLD));
        return c;
    }

    // =========================================================================

    /** 능력이 바뀌면 : 트럭 · 덫 모두 없앰 */
    @Override
    public void clear(UUID uuid) {
        Extra x = extras.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (x != null && x.truck != null) recallTruck(p, x, false);
        for (Iterator<Trap> it = traps.iterator(); it.hasNext(); ) {
            Trap t = it.next();
            if (!t.owner.equals(uuid)) continue;
            destroyTrap(t, false);
            it.remove();
        }
        if (p != null) PlayerSpeed.clear(p, "odin_fire");
        super.clear(uuid);
        extras.remove(uuid);
    }

    /** 나가면 : 무장 끝, 트럭 회수, 재장전 취소 (덫은 남음 — 30분 뒤 사라짐) */
    @Override
    public void onQuit(UUID uuid) {
        Extra x = extras.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (x != null) {
            if (x.truck != null) recallTruck(p, x, false);
            x.firing = false;
            x.reloadUntil = 0;
            x.placing = false;
        }
        super.onQuit(uuid);
    }

    @Override
    public void onRejoin(Player player, long offlineMs) {
        Extra x = extras.get(player.getUniqueId());
        if (x == null) return;
        x.lastShot += offlineMs;                  // 나가 있는 동안 자동 재장전 X (작업 규칙 12)
        if (x.chargeAt != 0) x.chargeAt += offlineMs;
    }
}
