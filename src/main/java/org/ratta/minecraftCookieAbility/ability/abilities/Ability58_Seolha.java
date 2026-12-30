package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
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
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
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
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.HotbarWheel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/**
 * 58번 - 설하 (얼음 구조물)
 *
 * [앉기 + F] 또는 [우클릭 + F] 선택창 : 핫바가 기술 버튼으로 바뀜 (끝나면 원래대로)
 *   숫자키 1~9 로 기술 칸을 들고 좌클릭 = 그 기술로 결정 → 조준 단계 / F = 닫기
 *   지속 중인 기술 칸에서 우클릭 = 바로 끝냄 (끝나야 쿨타임이 돔)
 * 조준 단계 : 기준점 = 바라보는 방향으로 레이캐스트 (블록에 막힘). 휠로 거리 1m ~ 12m + 마법 5당 1m.
 *   블록 윗면에 닿으면 그 자리, 아니면 그 지점에서 눈높이만큼 아래 (= 내 발 높이 기준). 공중도 가능.
 *   좌클릭 = 시전 / 우클릭·F = 기술 고르기로 돌아감
 * 쿨타임 : 기술마다 따로 60초 (기술가속 적용). 지속시간이 끝난 뒤부터 돔.
 *
 * 1 얼음 벽 충돌 : 기준점에서 앞으로 10m, 좌우 4m 떨어진 곳에 두께 1 · 높이 5 벽 2개 (대각선 방향 가능, 위아래 기울기 X).
 *   아래 줄부터 유리판 → 유리 → 얼음 (유리 종류·순서 랜덤). 통과 불가·밟기 불가 (디스플레이 + 자체 충돌).
 *   다 서면 천천히 → 확 가속하며 가운데로 모여 충돌, 깨지며 파편. 움직이는 벽에 맞으면 125% (같이 밀려감),
 *   충돌 순간 가운데 1m 안 220%. 벽이 움직이는 동안 영역 안 엔티티는 가운데로 넉백 (블록에 막힐 수 있음)
 * 2 얼음 방벽 : 기준점에 가로 5 · 높이 3 벽 + 그 뒤 (내 쪽) 한 줄, 양옆 한 칸 더 바깥에 가로 2 · 높이 3 날개 (방향은 45도 단위).
 *   아래 가운데부터 바깥으로 한 칸씩 생김. 실제 블록 (유리판 → 유리 → 꽁꽁 언 얼음). 10초 지나면 그냥 사라짐.
 *   지속 중에 선택창에서 2번 칸 우클릭 = 벽이 앞으로 순식간에 날아가 맞은 대상 공격력 150% (대상당 한 번) / 좌클릭 = 없애기
 * 3 얼음 길 : 기준점 (블록 윗면에 붙지 않음 = 휠로 정한 거리 그대로, 2026-12-10) 에서 폭 3 · 길이 19 + 마법 10당 1 · 두께 1. 방향은 45도 단위, 위아래는 0 · 약 27(2칸에 1칸) · 45도.
 *   기준점에서 끝까지 서서히 생성. 파란 얼음 → 20초 꽁꽁 언 얼음 → 32초 얼음 → 40초 사라짐.
 *   그 위에 서 있는 동안 나만 한 칸 높이를 걸어서 오름. 선택창에서 우클릭으로 끝내면 길이 깨지며 길 위 대상 공격력 75%
 * 4 빙주 폭발 (2026-12-10 : 8번 → 4번, 치유의 얼음기둥 없앰) : 내 앞 폭 7 · 길이 14m (위에서 본 바닥 범위) 에 1×5×1 얼음 기둥이 무작위로 아래서부터 솟음. 나에게 가까운 것부터 끝까지 차례대로.
 *   얼음 종류 무작위, 기둥끼리 1칸 안 (대각선 포함) 에는 같이 안 생김. 다 솟고 1.5초 뒤 폭발 → 3×3 · 위로 2칸 안 공격력 35% (겹치면 여러 번)
 * 5 거대 눈덩이 : 내 앞에 반지름 3m 눈덩이 (아래부터 빠르게 생성) → 기준점으로 초당 12m 굴러감 (경사를 따라감).
 *   앞이 3블록 이상 높으면 부서짐. 기준점을 지난 뒤에도 그 방향으로 4초 더 굴러감. 누가 닿거나 4초가 지나면 터짐 → 주변 2.5초 이동불가. 피해 X
 * 6 눈바람 : 내 뒤 4m 부터 앞으로 17m, 반지름 3m 원통 (위아래 포함) 안 모두를 바라본 방향으로 넉백.
 *   땅 = 약 9블록 + 마법 1당 0.1, 공중 = 2배. 점프를 누른 채 시전하면 나만 그 방향으로 계속 밀림 (최대 5초 + 마법 1당 0.1초, 점프를 떼면 끝, 낙하 피해 X)
 * 7 떨어지는 눈보라 : 기준점 바닥에서 반지름 5m · 높이 30m 원통. 눈이 위에서 아래로 1초 동안 내려오며, 눈이 몸에 닿는 순간 공격력 40%.
 *   한 번 + 1초마다 두 번 더 (모두 3번). 공중에 있는 것은 떨어뜨림 (낙하 피해 O), 맞으면 3초간 이동속도 -70% (시야 효과 없게)
 * 8 얼음 덩이 분출 (2026-12-10) : 기준점 반지름 15m 안 바닥 (기준점 눈높이에서 보이는 곳만) 에서 얼음 덩이 150개가 1.5초 동안 솟았다 떨어짐.
 *   떨어지는 얼음 덩이가 몸에 닿으면 공격력 50%, 대상당 한 번
 * 9 고드름 세례 (2026-12-10) : 시선 방향으로 고드름 3개 (좌우 8도) 를 1초마다 3번 + 마법 10당 1번. 초속 30m, 32m.
 *   맞은 대상 공격력 20%, 맞은 자리 (대상 · 블록 앞) 에 얼음 (디스플레이, 충돌 X) → 10초 뒤 폭발 반지름 2.5m 공격력 20% (얼음마다)
 *   지속 중 선택창 9번 칸 우클릭 = 얼음을 지금 모두 터뜨림
 */
public class Ability58_Seolha implements Ability, Listener {
    // ===== 패시브 빙결 (2026-12-09, 26.4 FREEZING 효과) =====
    /** 얼음 기술에 맞을 때마다 빙결 +7초 (피해 X 인 5 · 6 포함) */
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(58, "common", "cooldown", 60.0, "COOLDOWN");
    private static final Patch.Val AIM_MIN = Patch.of(58, "common", "aim_min", 1.0, "AIM_MIN");
    private static final Patch.Val AIM_BASE_MAX = Patch.of(58, "common", "aim_base_max", 12.0, "AIM_BASE_MAX");
    private static final Patch.Val MAGIC_PER_METER = Patch.of(58, "common", "magic_per_meter", 5.0, "MAGIC_PER_METER");
    private static final Patch.Val MAX_SKILL_HASTE = Patch.of(58, "common", "max_skill_haste", 90.0, "MAX_SKILL_HASTE");
    private static final Patch.Val WALL_LEN = Patch.ofInt(58, "1 wall", "wall_len", 10, "WALL_LEN");
    private static final Patch.Val WALL_H = Patch.ofInt(58, "1 wall", "wall_h", 5, "WALL_H");
    private static final Patch.Val WALL_GAP = Patch.of(58, "1 wall", "wall_gap", 4.0, "가운데에서 벽 중심까지");
    private static final Patch.Val WALL_SLOW_TICKS = Patch.ofInt(58, "1 wall", "wall_slow_ticks", 12, "다 지어진 뒤 처음 천천히 움직이는 시간 (선딜)");
    private static final Patch.Val WALL_SLOW_SPEED = Patch.of(58, "1 wall", "wall_slow_speed", 0.035, "블록/틱");
    private static final Patch.Val WALL_ACCEL = Patch.of(58, "1 wall", "wall_accel", 1.45, "그 뒤 매 틱 속도 × 이만큼");
    private static final Patch.Val WALL_MAX_SPEED = Patch.of(58, "1 wall", "wall_max_speed", 1.6, "WALL_MAX_SPEED");
    private static final Patch.Val WALL_HIT = Patch.of(58, "1 wall", "wall_hit", 1.25, "WALL_HIT");
    private static final Patch.Val WALL_CRUSH = Patch.of(58, "1 wall", "wall_crush", 2.20, "WALL_CRUSH");
    private static final Patch.Val WALL_CRUSH_RADIUS = Patch.of(58, "1 wall", "wall_crush_radius", 1.0, "WALL_CRUSH_RADIUS");
    private static final Patch.Val IGLOO_TICKS = Patch.ofInt(58, "2 igloo", "igloo_ticks", 600, "30초 (2026-11-20 : 10초 → 3배)");
    private static final Patch.Val LAUNCH_DIST = Patch.of(58, "2 igloo", "launch_dist", 8.0, "날아가는 거리 — 임의로 정한 값");
    private static final Patch.Val LAUNCH_HIT = Patch.of(58, "2 igloo", "launch_hit", 1.50, "LAUNCH_HIT");
    private static final Patch.Val LAUNCH_KNOCK = Patch.of(58, "2 igloo", "launch_knock", 1.0, "맞은 대상 앞으로 넉백 (속도) — 임의로 정한 값");
    private static final Patch.Val FLOOR_LEN = Patch.ofInt(58, "3 floor", "floor_len", 19, "기본 15 + 4");
    private static final Patch.Val FLOOR_MAGIC_PER_M = Patch.of(58, "3 floor", "floor_magic_per_m", 10.0, "마법 10당 1m");
    private static final Patch.Val FLOOR_PACKED_AT = Patch.ofInt(58, "3 floor", "floor_packed_at", 400, "20초");
    private static final Patch.Val FLOOR_ICE_AT = Patch.ofInt(58, "3 floor", "floor_ice_at", 640, "32초");
    private static final Patch.Val FLOOR_TICKS = Patch.ofInt(58, "3 floor", "floor_ticks", 800, "40초");
    private static final Patch.Val FLOOR_SHATTER = Patch.of(58, "3 floor", "floor_shatter", 0.75, "우클릭으로 끝낼 때 길 위 대상 피해");
    private static final Patch.Val FLOOR_STEP_BONUS = Patch.of(58, "3 floor", "floor_step_bonus", 0.6, "기본 0.6 → 1.2 (한 칸 걸어서 오름)");
    private static final Patch.Val SPIKE_WIDTH = Patch.of(58, "4 spike", "spike_width", 7.0, "2026-11-20 : 5 → 7 (양옆 1칸씩)");
    private static final Patch.Val SPIKE_LEN = Patch.of(58, "4 spike", "spike_len", 14.0, "SPIKE_LEN");
    private static final Patch.Val SPIKE_FUSE_TICKS = Patch.ofInt(58, "4 spike", "spike_fuse_ticks", 30, "다 솟은 뒤 1.5초에 폭발");
    private static final Patch.Val SPIKE_DAMAGE = Patch.of(58, "4 spike", "spike_damage", 0.35, "SPIKE_DAMAGE");
    private static final Patch.Val BALL_R = Patch.of(58, "5 ball", "ball_r", 3.0, "BALL_R");
    private static final Patch.Val BALL_SPEED = Patch.of(58, "5 ball", "ball_speed", 0.6, "초당 12m (2026-11-19 : 6m → 2배)");
    private static final Patch.Val BALL_ROLL_TICKS = Patch.ofInt(58, "5 ball", "ball_roll_ticks", 80, "기준점을 지난 뒤 4초 더");
    private static final Patch.Val BALL_MAX_RISE = Patch.of(58, "5 ball", "ball_max_rise", 3.0, "BALL_MAX_RISE");
    private static final Patch.Val ROOT_TICKS = Patch.ofInt(58, "5 ball", "root_ticks", 50, "2.5초");
    private static final Patch.Val WIND_BACK = Patch.of(58, "6 wind", "wind_back", 4.0, "WIND_BACK");
    private static final Patch.Val WIND_LEN = Patch.of(58, "6 wind", "wind_len", 17.0, "WIND_LEN");
    private static final Patch.Val WIND_R = Patch.of(58, "6 wind", "wind_r", 3.0, "WIND_R");
    private static final Patch.Val WIND_GROUND_BLOCKS = Patch.of(58, "6 wind", "wind_ground_blocks", 9.0, "+ 마법 1당 0.1");
    private static final Patch.Val WIND_SELF_TICKS = Patch.ofInt(58, "6 wind", "wind_self_ticks", 100, "5초 + 마법 1당 0.1초");
    private static final Patch.Val WIND_SELF_SPEED = Patch.of(58, "6 wind", "wind_self_speed", 0.8, "WIND_SELF_SPEED");
    private static final Patch.Val STORM_R = Patch.of(58, "7 storm", "storm_r", 5.0, "STORM_R");
    private static final Patch.Val STORM_H = Patch.of(58, "7 storm", "storm_h", 30.0, "STORM_H");
    private static final Patch.Val STORM_DAMAGE = Patch.of(58, "7 storm", "storm_damage", 0.40, "물결마다 (2026-11-20 : 20% → 40%)");
    private static final Patch.Val STORM_WAVES = Patch.ofInt(58, "7 storm", "storm_waves", 3, "한 번 + 1초마다 두 번 더");
    private static final Patch.Val STORM_WAVE_GAP = Patch.ofInt(58, "7 storm", "storm_wave_gap", 20, "물결 시작 간격 1초");
    private static final Patch.Val SLOW_TICKS = Patch.ofInt(58, "7 storm", "slow_ticks", 60, "SLOW_TICKS");
    private static final Patch.Val SLOW_FACTOR = Patch.of(58, "7 storm", "slow_factor", 0.3, "이동속도 -70%");
    private static final Patch.Val BURST_R = Patch.of(58, "8 burst", "burst_r", 15.0, "사용자");
    private static final Patch.Val BURST_DAMAGE = Patch.of(58, "8 burst", "burst_damage", 0.50, "사용자");
    private static final Patch.Val BURST_BALLS = Patch.ofInt(58, "8 burst", "burst_balls", 150, "얼음 덩이 수 — 임의로 정한 값");
    private static final Patch.Val BURST_SPREAD_TICKS = Patch.ofInt(58, "8 burst", "burst_spread_ticks", 30, "1.5초 동안 솟음 — 임의로 정한 값");
    private static final Patch.Val BURST_HIT = Patch.of(58, "8 burst", "burst_hit", 0.35, "몸 판정 여유 — 임의로 정한 값");
    private static final Patch.Val ICICLE_DAMAGE = Patch.of(58, "9 icicle", "icicle_damage", 0.20, "사용자");
    private static final Patch.Val ICE_BLAST_DAMAGE = Patch.of(58, "9 icicle", "ice_blast_damage", 0.20, "사용자");
    private static final Patch.Val ICICLE_VOLLEYS = Patch.ofInt(58, "9 icicle", "icicle_volleys", 3, "사용자 (+ 마법 10당 1)");
    private static final Patch.Val ICICLE_VOLLEY_PER_AP = Patch.of(58, "9 icicle", "icicle_volley_per_ap", 10.0, "ICICLE_VOLLEY_PER_AP");
    private static final Patch.Val ICICLE_GAP = Patch.ofInt(58, "9 icicle", "icicle_gap", 20, "1초 (사용자)");
    private static final Patch.Val ICE_FUSE = Patch.ofInt(58, "9 icicle", "ice_fuse", 200, "10초 (사용자)");
    private static final Patch.Val ICICLE_SPREAD_DEG = Patch.of(58, "9 icicle", "icicle_spread_deg", 8.0, "3개 사이 각도 — 임의로 정한 값");
    private static final Patch.Val ICICLE_SPEED = Patch.of(58, "9 icicle", "icicle_speed", 1.5, "블록/틱 (초속 30m) — 임의로 정한 값");
    private static final Patch.Val ICICLE_RANGE = Patch.of(58, "9 icicle", "icicle_range", 32.0, "최대 거리 — 임의로 정한 값");
    private static final Patch.Val ICE_BLAST_R = Patch.of(58, "9 icicle", "ice_blast_r", 2.5, "얼음 폭발 반지름 — 임의로 정한 값");
    private static final Patch.Val FREEZE_ADD_TICKS = Patch.ofInt(58, "passive", "freeze_add_ticks", 140, "FREEZE_ADD_TICKS");
    private static final Patch.Val FREEZE_MAX_TICKS = Patch.ofInt(58, "passive", "freeze_max_ticks", 1200, "FREEZE_MAX_TICKS");
    // ===== 여기까지 =====
    /** 빙결 최대 지속 (임의로 정한 값 : 60초) */

    /** 설하 기술 피해 + 빙결 +7초 (방패로 막았거나 죽었으면 X) */
    private static void iceHit(LivingEntity le, double damage, Player p) {
        try (var look = DamageLook.special(p)) {
            AbilityUtil.abilityDamage(le, damage, p);
        }
        if (AbilityUtil.shieldBlockedNow(le)) return;
        freeze(le, p);
    }

    /** 빙결 +7초 (5 눈덩이 · 6 눈바람처럼 피해 없는 기술도) */
    private static void freeze(LivingEntity le, Player p) {
        if (le == p || le.isDead() || !le.isValid()) return;
        PotionEffect cur = le.getPotionEffect(PotionEffectType.FREEZING);
        if (cur != null && cur.isInfinite()) return;
        int left = cur == null ? 0 : cur.getDuration();
        le.addPotionEffect(new PotionEffect(PotionEffectType.FREEZING, Math.min(FREEZE_MAX_TICKS.i(), left + FREEZE_ADD_TICKS.i()), 0, false, true, true));
    }

    /** 26.4 : ITEM_SNOWBALL 파티클이 없어져서 ITEM 파티클 + 눈덩이로 */
    private static final org.bukkit.inventory.ItemStack SNOWBALL_ITEM = new org.bukkit.inventory.ItemStack(org.bukkit.Material.SNOWBALL);


    // ===== 수치 설정 =====

    // 1 얼음 벽 충돌
    private static final int STAGE_TICKS = 4;              // 유리판 → 유리 → 얼음 간격 (2·3·4번 실제 블록)
    private static final int WALL_STAGE_TICKS = 2;         // 1번 벽은 더 빠르게
    private static final int ROW_TICKS = 2;                // 1번 벽 한 줄씩 올라가는 간격

    // 2 얼음 방벽
    private static final int IGLOO_H = 4;                  // 높이 (2026-11-20 : 3 → 4)
    private static final int IGLOO_FRONT_C = 3;            // 앞 벽 반폭 : 옆 -3 ~ 3 = 가로 7 (직각 방향)
    private static final int IGLOO_WING_C = 3;             // 날개 가로 3 (직각 방향)
    private static final int IGLOO_FRONT_D = 2;            // 대각선 : 앞 5칸 (≈ 7m) — 임의로 정한 값
    private static final int IGLOO_WING_D = 2;             // 대각선 : 날개 2칸 (≈ 2.8m) — 임의로 정한 값
    private static final int IGLOO_BUILD_GAP = 1;          // 한 칸씩 생기는 간격 (틱) — 임의로 정한 값
    private static final int LAUNCH_TICKS = 4;             // 날아가는 시간 (0.2초) — 임의로 정한 값

    // 3 얼음 길

    // 5 눈덩이
    private static final int BALL_GROW_TICKS = 8;
    private static final int BALL_MAX_TICKS = 400;         // 안전장치 (20초)

    // 6 눈바람

    // 7 눈보라 기둥
    private static final int STORM_TICKS = 20;

    private static final int SKILLS = 9;

    // 4 빙주 폭발 (2026-12-10 : 8번 → 4번)
    private static final int SPIKE_H = 5;                  // 1×5×1, 아래서부터 한 칸씩 (1틱)
    private static final int SPIKE_SPREAD_TICKS = 10;      // 나 → 끝까지 차례대로 생기는 시간 0.5초 — 임의로 정한 값
    private static final int SPIKE_BLAST_UP = 2;           // 폭발 판정 : 3×3 · 바닥에서 위로 2칸

    private static final float DEFAULT_WALK = 0.2f;

    // 2026-12-10 : 4 = 빙주 폭발 (치유의 얼음기둥 없앰, 아이콘 그대로), 8 = 얼음 덩이 분출, 9 = 고드름 세례 (우주 가르기 없앰)
    private static final String[] NAMES = {"얼음 벽 충돌", "얼음 방벽", "얼음 길", "빙주 폭발",
            "거대 눈덩이", "눈바람", "떨어지는 눈보라", "얼음 덩이 분출", "고드름 세례"};
    private static final Material[] ICONS = {Material.ICE, Material.SNOW_BLOCK, Material.BLUE_ICE, Material.PACKED_ICE,
            Material.SNOWBALL, Material.FEATHER, Material.POWDER_SNOW_BUCKET, Material.ICE_BALL, Material.ICICLE};
    private static final Material[] PANES = {Material.GLASS_PANE, Material.WHITE_STAINED_GLASS_PANE, Material.LIGHT_BLUE_STAINED_GLASS_PANE};
    private static final Material[] GLASSES = {Material.GLASS, Material.WHITE_STAINED_GLASS, Material.LIGHT_BLUE_STAINED_GLASS};
    private static final Particle.DustOptions AIM_DUST = new Particle.DustOptions(Color.fromRGB(150, 220, 255), 0.8f);
    private static final Particle.DustOptions AIM_DUST2 = new Particle.DustOptions(Color.fromRGB(255, 255, 255), 0.7f);

    private enum Menu { NONE, MENU, AIM }

    private static final class State {
        Menu menu = Menu.NONE;
        int skill = -1;
        double dist = AIM_BASE_MAX.d();
        ItemStack[] saved;
        int savedHeld;
        boolean buttonsOn;
        boolean restoreOnRespawn;
        final long[] cdUntil = new long[SKILLS];
        final Fx[] fx = new Fx[SKILLS];
        boolean noFall;
        boolean stepOn;
        String buttonSig;
    }

    /** 둔화 (내가 건 것만, 이동불가는 공용 Root) */
    private static final class Status {
        int slowUntil;
        double applied = 1.0;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey buttonKey, stepKey, slowKey, jumpKey, buffKey, walkKey;
    private HotbarStash hotbar;                             // 핫바 보관 (공용)
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Status> statuses = new HashMap<>();
    /** 지금 얼음 구조물이 차지한 블록 → 그 구조물 (부수기·폭발·녹기 막기, 끝나면 원래대로) */
    private final Map<Block, IceBlocks> placed = new HashMap<>();
    private final Random random = new Random();
    private int serverTick;

    public Ability58_Seolha(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.buttonKey = new NamespacedKey(plugin, "seolha_button");
        this.hotbar = new HotbarStash(plugin, "seolha_saved_", "seolha_saved_held", this::isButton);
        this.stepKey = new NamespacedKey(plugin, "seolha_step");
        this.slowKey = new NamespacedKey(plugin, "seolha_slow");
        this.jumpKey = new NamespacedKey(plugin, "seolha_root_jump");
        this.buffKey = new NamespacedKey(plugin, "seolha_buff");
        this.walkKey = new NamespacedKey(plugin, "seolha_walk");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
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
        return 58;
    }

    @Override
    public String name() {
        return "설하";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p);
        switch (s.menu) {
            case NONE -> {
                boolean attack = AbilityUtil.isAttackCombo(manager, p) && isWeapon(AbilityUtil.mainHand(p));
                if (!AbilityUtil.isUtilCombo(p) && !attack) return false;
                enterMenu(p, s);
                return true;
            }
            case MENU -> {
                exitMenu(p, s);
                return true;
            }
            case AIM -> {
                backToMenu(p, s);
                return true;
            }
        }
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return false;
        if (s.menu == Menu.MENU) {
            int slot = p.getInventory().getHeldItemSlot();
            if (slot == 1 && s.fx[slot] != null) {              // 2번 지속 중 좌클릭 = 없애기
                finishFx(p, s, slot, true);
                setButtons(p, s);
                p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.6f, 1.4f);
                return true;
            }
            if (s.fx[slot] != null) {
                manager.flashError(p, NAMES[slot] + " 지속 중 (우클릭 = 끝내기)");
                return true;
            }
            long left = s.cdUntil[slot] - System.currentTimeMillis();
            if (left > 0) {
                manager.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            s.skill = slot;
            s.menu = Menu.AIM;
            s.dist = maxDist(p);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.8f, 1.5f);
            manager.showActionBar(p);
            return true;
        }
        cast(p, s);                                             // 조준 단계 좌클릭 = 시전
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return false;
        if (!manager.isFreshRightClick(p)) return true;
        if (s.menu == Menu.AIM) {
            backToMenu(p, s);
            return true;
        }
        int slot = p.getInventory().getHeldItemSlot();
        if (slot == 1 && s.fx[1] instanceof IglooFx ig) {      // 2번 지속 중 우클릭 = 앞으로 날리기
            if (!ig.launched) {
                ig.launch();
                exitMenu(p, s);
            }
            return true;
        }
        if (slot == 8 && s.fx[8] instanceof IcicleFx ic) {      // 9번 지속 중 우클릭 = 얼음을 지금 모두 터뜨림
            ic.detonate();
            p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.6f, 1.4f);
            return true;
        }
        if (slot < SKILLS && s.fx[slot] != null) {                   // 지속 중인 기술 바로 끝내기
            if (s.fx[slot] instanceof FloorFx ff) ff.shatter();         // 3번 얼음 길 : 깨지며 75% 피해
            finishFx(p, s, slot, true);
            setButtons(p, s);
            p.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.6f, 1.4f);
        }
        return true;
    }

    private static boolean isWeapon(ItemStack it) {
        if (it == null) return false;
        Material m = it.getType();
        return AbilityUtil.isMeleeWeapon(it) || m.name().endsWith("_SPEAR") || m == Material.MACE || m == Material.TRIDENT;
    }

    private double maxDist(Player p) {
        return AIM_BASE_MAX.d() + StatBridge.getMagic(p) / MAGIC_PER_METER.d();
    }

    // =========================================================================
    // 선택창 (핫바 버튼)
    // =========================================================================

    private void enterMenu(Player p, State s) {
        if (s.buttonsOn) return;
        saveHotbar(p, s);
        s.menu = Menu.MENU;
        s.skill = -1;
        s.buttonSig = null;
        setButtons(p, s);
        p.getInventory().setHeldItemSlot(8);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void exitMenu(Player p, State s) {
        HotbarWheel.restore(p);
        restoreHotbar(p, s);
        s.menu = Menu.NONE;
        s.skill = -1;
        plugin.getAbilityManager().showActionBar(p);
    }

    private void backToMenu(Player p, State s) {
        HotbarWheel.restore(p);
        s.menu = Menu.MENU;
        s.skill = -1;
        p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.6f, 0.9f);
    }

    private void setButtons(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        long now = System.currentTimeMillis();
        StringBuilder sig = new StringBuilder();
        for (int i = 0; i < SKILLS; i++) {
            sig.append(s.fx[i] != null ? "A" : s.cdUntil[i] > now ? String.valueOf((int) Math.ceil((s.cdUntil[i] - now) / 1000.0)) : "R").append(',');
        }
        if (s.buttonsOn && sig.toString().equals(s.buttonSig) && isButton(inv.getItem(0))) return;   // 바뀐 게 없으면 그대로 (손 흔들림 방지)
        s.buttonSig = sig.toString();
        for (int i = 0; i < SKILLS; i++) {
            String name;
            NamedTextColor color;
            boolean glint = false;
            if (s.fx[i] != null) {
                name = (i + 1) + ". " + NAMES[i] + " (지속 중 · 우클릭 = 끝내기)";
                color = NamedTextColor.GREEN;
                glint = true;
            } else if (s.cdUntil[i] > now) {
                name = (i + 1) + ". " + NAMES[i] + " (" + (int) Math.ceil((s.cdUntil[i] - now) / 1000.0) + "초)";
                color = NamedTextColor.GRAY;
            } else {
                name = (i + 1) + ". " + NAMES[i];
                color = NamedTextColor.AQUA;
            }
            ItemStack b = button(ICONS[i], name, color, "s" + i);
            if (glint) {
                ItemMeta meta = b.getItemMeta();
                meta.setEnchantmentGlintOverride(true);
                b.setItemMeta(meta);
            }
            inv.setItem(i, b);
        }
        s.buttonsOn = true;
    }

    private ItemStack button(Material m, String name, NamedTextColor color, String id) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text(name, color).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(buttonKey, PersistentDataType.STRING, id);
        it.setItemMeta(meta);
        return it;
    }

    private boolean isButton(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(buttonKey, PersistentDataType.STRING);
    }

    // ----- 핫바 저장·복구 (플레이어 데이터에도 저장 → 서버가 꺼져도 다음 접속 때 복구) -----

    private void saveHotbar(Player p, State s) {
        s.saved = hotbar.save(p);                          // 공용 HotbarStash (PDC 에도 저장)
        s.savedHeld = p.getInventory().getHeldItemSlot();
    }

    private void restoreHotbar(Player p, State s) {
        if (!s.buttonsOn && s.saved == null) return;
        hotbar.restore(p, s.saved, s.savedHeld);          // 공용 HotbarStash
        s.saved = null;
        s.buttonsOn = false;
    }

    private void clearSavedPdc(Player p) {
        hotbar.clearPdc(p);
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        HotbarStash.giveOrDrop(p, it);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (pdc.has(walkKey, PersistentDataType.BYTE)) {           // 예전 방식 (자체 walkSpeed) 으로 묶인 채 나갔던 경우 정리
            p.setWalkSpeed(DEFAULT_WALK);
            pdc.remove(walkKey);
            removeMod(p, Attribute.JUMP_STRENGTH, jumpKey);
        }
        removeMod(p, Attribute.STEP_HEIGHT, stepKey);
        removeMod(p, Attribute.ENTITY_INTERACTION_RANGE, buffKey);
        removeMod(p, Attribute.BLOCK_INTERACTION_RANGE, buffKey);
        if (!hotbar.restoreOnJoin(p)) return;            // 공용 HotbarStash
    }

    // ----- 버튼 보호 -----

    private boolean inMenu(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.menu != Menu.NONE;
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (isButton(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && inMenu(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isButton(event.getCurrentItem()) || isButton(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        if (event.getHotbarButton() >= 0 && isButton(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!inMenu(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlaceButton(BlockPlaceEvent event) {
        if (isButton(event.getItemInHand()) || inMenu(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return;
        if (s.menu == Menu.AIM) {                              // 조준 중 휠 = 거리
            int steps = HotbarWheel.steps(event);
            double before = s.dist;
            s.dist = Math.max(AIM_MIN.d(), Math.min(maxDist(p), s.dist + steps));
            if (s.dist != before) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f);
        }
        plugin.getAbilityManager().showActionBar(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null || s.menu == Menu.NONE) return;
        HotbarWheel.forget(p.getUniqueId());
        if (s.buttonsOn) {
            event.getDrops().removeIf(this::isButton);
            if (event.getKeepInventory()) {
                s.restoreOnRespawn = true;
            } else {
                if (s.saved != null) for (ItemStack it : s.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
                for (int i = 0; i < 9; i++) if (isButton(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
                s.saved = null;
                s.buttonsOn = false;
                clearSavedPdc(p);
            }
        }
        s.menu = Menu.NONE;
        s.skill = -1;
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> restoreHotbar(p, s));
    }

    // =========================================================================
    // 기준점
    // =========================================================================

    /** 바라보는 방향 레이캐스트. 블록 윗면에 닿으면 그 자리, 아니면 눈높이만큼 아래 (= 발 높이 기준) */
    private Location aimPoint(Player p, double dist) {
        return aimPoint(p, dist, true);
    }

    /** snap = false : 블록 윗면에 붙지 않음 (3번 얼음 길 — 휠로 정한 거리가 그대로 시작점, 2026-12-10 사용자) */
    private Location aimPoint(Player p, double dist, boolean snap) {
        Location eye = p.getEyeLocation();
        Vector d = eye.getDirection().normalize();
        World w = p.getWorld();
        RayTraceResult r = w.rayTraceBlocks(eye, d, dist, FluidCollisionMode.NEVER, true);
        Vector at;
        if (r != null) {
            if (snap && r.getHitBlockFace() == BlockFace.UP) return r.getHitPosition().toLocation(w);
            at = r.getHitPosition().subtract(d.clone().multiply(0.3));
        } else {
            at = eye.toVector().add(d.clone().multiply(dist));
        }
        return at.subtract(new Vector(0, p.getEyeHeight(), 0)).toLocation(w);
    }

    // =========================================================================
    // 시전
    // =========================================================================

    private void cast(Player p, State s) {
        int slot = s.skill;
        if (slot < 0) return;
        if (s.fx[slot] != null || s.cdUntil[slot] > System.currentTimeMillis()) {
            backToMenu(p, s);
            return;
        }
        Location ref = aimPoint(p, s.dist, slot != 2);
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        Fx fx = switch (slot) {
            case 0 -> new WallFx(p, ref, f, r);
            case 1 -> new IglooFx(p, ref, f, r);
            case 2 -> new FloorFx(p, ref);
            case 3 -> new SpikeFx(p);
            case 4 -> new BallFx(p, ref, f);
            case 5 -> windStart(p, s);
            case 6 -> new StormFx(p, ref);
            case 7 -> new BurstFx(p, ref);
            case 8 -> new IcicleFx(p);
            default -> null;
        };
        exitMenu(p, s);
        if (fx == null) {                                       // 바로 끝나는 기술 (눈바람 일반)
            startCooldown(p, s, slot);
            return;
        }
        fx.slot = slot;
        s.fx[slot] = fx;
        plugin.getAbilityManager().showActionBar(p);
    }

    private void startCooldown(Player p, State s, int slot) {
        double haste = Math.max(0, Math.min(MAX_SKILL_HASTE.d(), StatBridge.getSkillHaste(p)));
        s.cdUntil[slot] = System.currentTimeMillis() + (long) (COOLDOWN.d() * (1 - haste / 100.0) * 1000);
    }

    /** 지속 기술 끝 (early = 우클릭·능력 변경 등으로 강제 종료) → 쿨타임 시작 */
    private void finishFx(Player p, State s, int slot, boolean early) {
        Fx fx = s.fx[slot];
        if (fx == null) return;
        s.fx[slot] = null;
        fx.stop(early);
        if (p != null) startCooldown(p, s, slot);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        serverTick++;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null) continue;
            boolean busy = s.menu != Menu.NONE;
            if (s.menu == Menu.AIM) {
                HotbarWheel.restoreIfIdle(p);
                if (serverTick % 3 == 0) drawAim(p, s);
            }
            if (s.menu != Menu.NONE && s.buttonsOn && serverTick % 10 == 0) setButtons(p, s);
            boolean onFloor = false;
            for (int i = 0; i < SKILLS; i++) {
                Fx fx = s.fx[i];
                if (fx == null) continue;
                busy = true;
                boolean alive;
                try {
                    alive = fx.tick();
                } catch (RuntimeException ex) {
                    plugin.getLogger().warning("[설하] " + NAMES[i] + " 오류: " + ex);
                    alive = false;
                }
                fx.t++;
                if (!alive) finishFx(p, s, i, false);
                else if (fx instanceof FloorFx ff && ff.standing(p)) onFloor = true;
            }
            setStep(p, s, onFloor);
            if (s.noFall && s.fx[5] == null && p.isOnGround()) s.noFall = false;
            long now = System.currentTimeMillis();
            for (long cd : s.cdUntil) if (cd > now) busy = true;
            if (busy) plugin.getAbilityManager().showActionBar(p);
        }
        tickStatuses();
    }

    private void setStep(Player p, State s, boolean on) {
        if (on == s.stepOn) return;
        s.stepOn = on;
        if (on) addMod(p, Attribute.STEP_HEIGHT, stepKey, FLOOR_STEP_BONUS.d(), AttributeModifier.Operation.ADD_NUMBER);
        else removeMod(p, Attribute.STEP_HEIGHT, stepKey);
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null) return null;
        if (s.menu == Menu.AIM) {
            Component c = Component.text("❄ " + NAMES[s.skill], NamedTextColor.AQUA);
            if (s.skill != 3 && s.skill != 5 && s.skill != 8) {
                c = c.append(Component.text("  거리 " + String.format("%.0f", s.dist) + "m / " + String.format("%.0f", maxDist(p)) + "m (휠)", NamedTextColor.WHITE));
            }
            if (s.skill == 5) c = c.append(Component.text("  (점프를 누른 채 시전 = 나만 밀림)", NamedTextColor.GRAY));
            return c.append(Component.text("  좌클릭 시전 · 우클릭/F 이전", NamedTextColor.GRAY));
        }
        if (s.menu == Menu.MENU) {
            return Component.text("❄ 숫자키로 기술 칸을 들고 좌클릭 · 지속 중인 기술 우클릭 = 끝내기 · F = 닫기", NamedTextColor.AQUA);
        }
        long now = System.currentTimeMillis();
        Component out = null;
        for (int i = 0; i < SKILLS; i++) {
            String part = null;
            NamedTextColor color = NamedTextColor.GRAY;
            if (s.fx[i] != null) {
                int left = s.fx[i].remaining();
                part = (i + 1) + " 지속" + (left > 0 ? " " + String.format("%.1f", left / 20.0) : "");
                color = NamedTextColor.GREEN;
            } else if (s.cdUntil[i] > now) {
                part = (i + 1) + " " + String.format("%.1f", (s.cdUntil[i] - now) / 1000.0);
            }
            if (part == null) continue;
            Component c = Component.text(part, color);
            out = out == null ? Component.text("❄ ", NamedTextColor.AQUA).append(c) : out.append(Component.text("  ")).append(c);
        }
        return out;
    }

    // =========================================================================
    // 조준 표시 (나에게만)
    // =========================================================================

    private void drawAim(Player p, State s) {
        Location ref = aimPoint(p, s.dist, s.skill != 2);
        Vector R = ref.toVector();
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        switch (s.skill) {
            case 0 -> {
                for (int side = -1; side <= 1; side += 2) {
                    Vector base = R.clone().add(r.clone().multiply(side * WALL_GAP.d()));
                    box(p, base, f, r, 0, WALL_LEN.i(), -0.5, 0.5, 0, WALL_H.i());
                }
                mark(p, R);
            }
            case 1 -> {
                for (int[] c : iglooCells(ref, f)) dust(p, new Vector(c[0] + 0.5, c[1] + 0.5, c[2] + 0.5), AIM_DUST);
                mark(p, R);
            }
            case 2 -> {
                Vector d = floorDir(p);
                Vector side = new Vector(-d.getZ(), 0, d.getX());
                if (side.lengthSquared() < 1e-6) side = r.clone();
                side.normalize();
                Vector top = R.clone();
                for (int k = -1; k <= 1; k += 2) {
                    Vector a = top.clone().add(side.clone().multiply(k * 1.5));
                    line(p, a, a.clone().add(d.clone().multiply(floorLen(p))), AIM_DUST);
                }
                Vector end = top.clone().add(d.clone().multiply(floorLen(p)));
                line(p, top.clone().add(side.clone().multiply(-1.5)), top.clone().add(side.clone().multiply(1.5)), AIM_DUST);
                line(p, end.clone().add(side.clone().multiply(-1.5)), end.clone().add(side.clone().multiply(1.5)), AIM_DUST);
            }
            case 3 -> spikeAim(p);
            case 4 -> {
                Vector start = ballStart(p);
                ringXZ(p, start.clone().add(new Vector(0, -BALL_R.d() + 0.1, 0)), BALL_R.d(), AIM_DUST);
                ringXZ(p, start, BALL_R.d(), AIM_DUST2);
                line(p, start.clone().add(new Vector(0, -BALL_R.d() + 0.1, 0)), R.clone().add(new Vector(0, 0.1, 0)), AIM_DUST);
                mark(p, R);
            }
            case 5 -> {
                Vector d = p.getEyeLocation().getDirection().normalize();
                Vector a = p.getEyeLocation().toVector().subtract(d.clone().multiply(WIND_BACK.d()));
                Vector b = a.clone().add(d.clone().multiply(WIND_LEN.d()));
                Vector[] uv = perp(d);
                ring3(p, a, uv, WIND_R.d());
                ring3(p, b, uv, WIND_R.d());
                for (int k = 0; k < 4; k++) {
                    double ang = k * Math.PI / 2;
                    Vector off = uv[0].clone().multiply(Math.cos(ang) * WIND_R.d()).add(uv[1].clone().multiply(Math.sin(ang) * WIND_R.d()));
                    line(p, a.clone().add(off), b.clone().add(off), AIM_DUST);
                }
            }
            case 6 -> {
                Vector base = stormBase(ref).toVector();
                ringXZ(p, base.clone().add(new Vector(0, 0.1, 0)), STORM_R.d(), AIM_DUST);
                ringXZ(p, base.clone().add(new Vector(0, STORM_H.d(), 0)), STORM_R.d(), AIM_DUST);
                for (int k = 0; k < 4; k++) {
                    double ang = k * Math.PI / 2;
                    Vector off = new Vector(Math.cos(ang) * STORM_R.d(), 0, Math.sin(ang) * STORM_R.d());
                    line(p, base.clone().add(off), base.clone().add(off).add(new Vector(0, STORM_H.d(), 0)), AIM_DUST2);
                }
            }
            case 7 -> burstAim(p, R);
            case 8 -> icicleAim(p);
            default -> {
            }
        }
    }

    private void dust(Player p, Vector at, Particle.DustOptions o) {
        p.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0, o);
    }

    private void line(Player p, Vector a, Vector b, Particle.DustOptions o) {
        Vector d = b.clone().subtract(a);
        double len = d.length();
        int n = Math.max(1, (int) Math.ceil(len / 0.5));
        for (int i = 0; i <= n; i++) dust(p, a.clone().add(d.clone().multiply(i / (double) n)), o);
    }

    private void mark(Player p, Vector at) {
        ringXZ(p, at.clone().add(new Vector(0, 0.1, 0)), 0.5, AIM_DUST2);
    }

    private void ringXZ(Player p, Vector c, double radius, Particle.DustOptions o) {
        int n = Math.max(12, (int) (radius * 8));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            dust(p, c.clone().add(new Vector(Math.cos(a) * radius, 0, Math.sin(a) * radius)), o);
        }
    }

    private void ring3(Player p, Vector c, Vector[] uv, double radius) {
        int n = Math.max(12, (int) (radius * 8));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            dust(p, c.clone().add(uv[0].clone().multiply(Math.cos(a) * radius)).add(uv[1].clone().multiply(Math.sin(a) * radius)), AIM_DUST);
        }
    }

    /** 방향에 수직인 두 단위벡터 */
    private static Vector[] perp(Vector d) {
        Vector helper = Math.abs(d.getY()) > 0.9 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector u = d.clone().crossProduct(helper).normalize();
        Vector v = d.clone().crossProduct(u).normalize();
        return new Vector[]{u, v};
    }

    /** base 에서 앞(f) fa~fb, 옆(r) la~lb, 위 ya~yb 상자 모서리 */
    private void box(Player p, Vector base, Vector f, Vector r, double fa, double fb, double la, double lb, double ya, double yb) {
        Vector[] c = new Vector[8];
        int i = 0;
        for (double ff : new double[]{fa, fb}) {
            for (double ll : new double[]{la, lb}) {
                for (double yy : new double[]{ya, yb}) {
                    c[i++] = base.clone().add(f.clone().multiply(ff)).add(r.clone().multiply(ll)).add(new Vector(0, yy, 0));
                }
            }
        }
        int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
        for (int[] e : edges) line(p, c[e[0]], c[e[1]], AIM_DUST);
    }

    private void aabb(Player p, Vector lo, Vector hi) {
        box(p, lo, new Vector(1, 0, 0), new Vector(0, 0, 1), 0, hi.getX() - lo.getX(), 0, hi.getZ() - lo.getZ(), 0, hi.getY() - lo.getY());
    }

    // =========================================================================
    // 공통 : 대상·피해
    // =========================================================================

    private static boolean targetable(Entity e, Player owner) {
        return e.isValid() && AbilityUtil.canHit(owner, e);
    }

    private static double attack(Player p) {
        return StatBridge.getAttackDamage(p);
    }

    private static Quaternionf yawQuat(Vector f) {
        return new Quaternionf().rotateY((float) Math.atan2(f.getX(), f.getZ()));
    }

    // =========================================================================
    // 이동불가 = 공용 Root / 둔화 (플레이어 = 공용 PlayerSpeed → 시야 효과 없음, 몹 = 속성)
    // =========================================================================

    private void root(LivingEntity e, int ticks) {
        Root.apply(e, ticks * 50L, Particle.SNOWFLAKE, false);
    }

    private void slow(LivingEntity e, int ticks) {
        Status st = statuses.computeIfAbsent(e.getUniqueId(), id -> new Status());
        st.slowUntil = Math.max(st.slowUntil, serverTick + ticks);
        applyStatus(e, st);
    }

    private void tickStatuses() {
        Iterator<Map.Entry<UUID, Status>> it = statuses.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Status> en = it.next();
            Status st = en.getValue();
            Entity e = Bukkit.getEntity(en.getKey());
            boolean expired = st.slowUntil <= serverTick;
            if (!(e instanceof LivingEntity le) || !le.isValid()) {
                if (expired || e == null) it.remove();
                continue;
            }
            applyStatus(le, st);
            if (expired) it.remove();
        }
    }

    private void applyStatus(LivingEntity e, Status st) {
        double factor = st.slowUntil > serverTick ? SLOW_FACTOR.d() : 1.0;
        if (factor == st.applied) return;
        st.applied = factor;
        if (e instanceof Player pl) {
            if (factor < 1.0) PlayerSpeed.set(pl, "seolha_slow", factor, 1, false);
            else PlayerSpeed.clear(pl, "seolha_slow");
        } else if (factor < 1.0) {
            addMod(e, Attribute.MOVEMENT_SPEED, slowKey, factor - 1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        } else {
            removeMod(e, Attribute.MOVEMENT_SPEED, slowKey);
        }
    }

    private static void addMod(LivingEntity e, Attribute attr, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        removeMod(e, attr, key);
        AttributeInstance inst = e.getAttribute(attr);
        if (inst != null) inst.addModifier(new AttributeModifier(key, amount, op));
    }

    private static void removeMod(LivingEntity e, Attribute attr, NamespacedKey key) {
        AttributeInstance inst = e.getAttribute(attr);
        if (inst == null) return;
        for (AttributeModifier mod : new ArrayList<>(inst.getModifiers())) {
            if (mod.getKey().equals(key)) inst.removeModifier(mod);
        }
    }

    // =========================================================================
    // 지속 기술 공통
    // =========================================================================

    private abstract static class Fx {
        final Player p;
        int slot;
        int t;

        Fx(Player p) {
            this.p = p;
        }

        /** @return false = 끝 */
        abstract boolean tick();

        /** 정리 (early = 강제 종료) */
        abstract void stop(boolean early);

        /** 남은 틱 (모르면 -1) */
        int remaining() {
            return -1;
        }
    }

    // =========================================================================
    // 실제 블록 구조물 (2·3·4번) : 유리판 → 유리 → 최종 블록, 끝나면 원래대로
    // =========================================================================

    private final class IceBlocks {
        final World w;
        final List<Block> blocks = new ArrayList<>();
        final Map<Block, BlockData> orig = new HashMap<>();
        final Map<Block, Integer> appear = new HashMap<>();
        final Map<Block, Material> fin = new HashMap<>();
        final Map<Block, Integer> kind = new HashMap<>();
        int lastAppear;

        IceBlocks(World w) {
            this.w = w;
        }

        /** 빈칸(공기·풀·물 등)에만 예약. 용암·이미 다른 구조물 칸은 X */
        boolean add(int x, int y, int z, int appearTick, Material finalMat) {
            if (y < w.getMinHeight() || y >= w.getMaxHeight()) return false;
            Block b = w.getBlockAt(x, y, z);
            if (placed.containsKey(b) || orig.containsKey(b)) return false;
            Material m = b.getType();
            if (m == Material.LAVA) return false;
            if (!m.isAir() && !b.isReplaceable()) return false;
            orig.put(b, b.getBlockData());
            appear.put(b, appearTick);
            fin.put(b, finalMat);
            kind.put(b, random.nextInt(3));
            blocks.add(b);
            placed.put(b, this);
            lastAppear = Math.max(lastAppear, appearTick);
            return true;
        }

        /** t 번째 틱 : 나타날 칸은 유리판, STAGE 뒤 유리, 2 STAGE 뒤 최종 */
        void tick(int t) {
            for (Block b : blocks) {
                int age = t - appear.get(b);
                if (age == 0) {
                    b.setType(PANES[kind.get(b)], false);
                    if (random.nextInt(3) == 0) w.playSound(b.getLocation(), Sound.BLOCK_GLASS_PLACE, 0.4f, 1.6f);
                } else if (age == STAGE_TICKS) {
                    b.setType(GLASSES[kind.get(b)], false);
                } else if (age == STAGE_TICKS * 2) {
                    b.setType(fin.get(b), false);
                    if (random.nextInt(4) == 0) {
                        w.spawnParticle(Particle.SNOWFLAKE, b.getLocation().add(0.5, 0.5, 0.5), 2, 0.3, 0.3, 0.3, 0.01);
                    }
                }
            }
        }

        boolean done(int t) {
            return t >= lastAppear + STAGE_TICKS * 2;
        }

        /** 다 생긴 칸을 다른 블록으로 (얼음 길 시간 경과) */
        void setAll(Material m) {
            for (Block b : blocks) if (placed.get(b) == this && b.getType() != Material.AIR) b.setType(m, false);
        }

        void restore() {
            for (Block b : blocks) {
                if (placed.get(b) != this) continue;
                placed.remove(b);
                if (b.getType() != Material.AIR && random.nextInt(3) == 0) {
                    w.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 4, 0.3, 0.3, 0.3, 0, b.getBlockData());
                }
                b.setBlockData(orig.get(b), false);
            }
            blocks.clear();
        }

        boolean contains(Block b) {
            return placed.get(b) == this;
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreakIce(BlockBreakEvent event) {
        if (placed.containsKey(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFade(BlockFadeEvent event) {
        if (placed.containsKey(event.getBlock())) event.setCancelled(true);   // 얼음이 녹지 않게
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(placed::containsKey);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(placed::containsKey);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            for (int i = 0; i < SKILLS; i++) if (s.fx[i] != null) finishFx(p, s, i, true);
            if (p != null) {
                if (s.menu != Menu.NONE) exitMenu(p, s);
                removeMod(p, Attribute.STEP_HEIGHT, stepKey);
            }
        }
        for (IceBlocks ib : new HashSet<>(placed.values())) ib.restore();
        for (Map.Entry<UUID, Status> en : statuses.entrySet()) {
            Entity se = Bukkit.getEntity(en.getKey());
            if (se instanceof Player pl) PlayerSpeed.clear(pl, "seolha_slow");
            else if (se instanceof LivingEntity sl) removeMod(sl, Attribute.MOVEMENT_SPEED, slowKey);
        }
    }

    // =========================================================================
    // 1번 얼음 벽 충돌 (디스플레이 + 자체 충돌)
    // =========================================================================

    private final class WallFx extends Fx {
        final World w;
        final Vector R, f, r;
        final Quaternionf q;
        final BlockDisplay[][] tiles = new BlockDisplay[2][WALL_LEN.i() * WALL_H.i()];
        final int[][] appear = new int[2][WALL_LEN.i() * WALL_H.i()];
        final int[][] stage = new int[2][WALL_LEN.i() * WALL_H.i()];
        final int[][] kind = new int[2][WALL_LEN.i() * WALL_H.i()];
        final int buildEnd;
        final Set<UUID> hit = new HashSet<>();
        double off = WALL_GAP.d();
        double speed;
        int moveT = -1;

        WallFx(Player p, Location ref, Vector f, Vector r) {
            super(p);
            this.w = ref.getWorld();
            this.R = ref.toVector();
            this.f = f.clone().normalize();
            this.r = r.clone().normalize();
            this.q = yawQuat(this.f);
            int last = 0;
            for (int side = 0; side < 2; side++) {
                for (int i = 0; i < WALL_LEN.i() * WALL_H.i(); i++) {
                    int yi = i / WALL_LEN.i();
                    appear[side][i] = yi * ROW_TICKS + random.nextInt(2);      // 아래 줄부터, 줄 안 순서는 랜덤
                    stage[side][i] = -1;
                    kind[side][i] = random.nextInt(3);
                    last = Math.max(last, appear[side][i]);
                }
            }
            buildEnd = last + WALL_STAGE_TICKS * 2 + 1;
            p.getWorld().playSound(ref, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 1.4f);
        }

        Location tileLoc(int side, int i) {
            int fi = i % WALL_LEN.i(), yi = i / WALL_LEN.i();
            double s = side == 0 ? -1 : 1;
            Vector c = R.clone().add(f.clone().multiply(fi + 0.5)).add(r.clone().multiply(s * off)).add(new Vector(0, yi + 0.5, 0));
            return c.toLocation(w);                               // yaw·pitch 0 (회전은 변환으로)
        }

        Transformation tileTf(float thick) {
            Vector3f tr = q.transform(new Vector3f(-thick / 2f, -0.5f, -0.5f));
            return new Transformation(tr, new Quaternionf(q), new Vector3f(thick, 1f, 1f), new Quaternionf());
        }

        @Override
        boolean tick() {
            // 생성 (유리판 → 유리 → 얼음)
            if (t <= buildEnd) {
                for (int side = 0; side < 2; side++) {
                    for (int i = 0; i < WALL_LEN.i() * WALL_H.i(); i++) {
                        int age = t - appear[side][i];
                        int want = age < 0 ? -1 : age < WALL_STAGE_TICKS ? 0 : age < WALL_STAGE_TICKS * 2 ? 1 : 2;
                        if (want == stage[side][i]) continue;
                        stage[side][i] = want;
                        BlockData data = (want == 0 ? PANES[kind[side][i]] : want == 1 ? GLASSES[kind[side][i]] : Material.ICE).createBlockData();
                        float thick = want == 0 ? 0.15f : 1f;
                        BlockDisplay d = tiles[side][i];
                        if (d == null || !d.isValid()) {
                            Location at = tileLoc(side, i);
                            Transformation tf = tileTf(thick);
                            d = w.spawn(at, BlockDisplay.class, e -> {
                                e.setBlock(data);
                                e.setPersistent(false);
                                e.setTeleportDuration(1);
                                e.setTransformation(tf);
                            });
                            tiles[side][i] = d;
                            if (random.nextInt(6) == 0) w.playSound(at, Sound.BLOCK_GLASS_PLACE, 0.5f, 1.5f);
                        } else {
                            d.setBlock(data);
                            d.setTransformation(tileTf(thick));
                        }
                    }
                }
            } else {
                // 이동 : 처음 천천히 → 확 가속
                moveT++;
                speed = moveT < WALL_SLOW_TICKS.i() ? WALL_SLOW_SPEED.d() : Math.min(WALL_MAX_SPEED.d(), Math.max(0.12, speed * WALL_ACCEL.d()));
                off -= speed;
                boolean crash = off <= 0.5;
                if (crash) off = 0.5;
                for (int side = 0; side < 2; side++) {
                    for (int i = 0; i < WALL_LEN.i() * WALL_H.i(); i++) {
                        BlockDisplay d = tiles[side][i];
                        if (d != null && d.isValid()) d.teleport(tileLoc(side, i));
                    }
                }
                if (moveT == WALL_SLOW_TICKS.i()) w.playSound(R.toLocation(w), Sound.BLOCK_PISTON_EXTEND, 1f, 0.6f);
                collide(true);
                pull();
                if (crash) {
                    shatter();
                    return false;
                }
                return true;
            }
            collide(false);
            return true;
        }

        /** 몸이 벽과 겹치면 밖으로 밀어냄 (움직이는 중이면 가운데 쪽으로 + 125%) */
        void collide(boolean moving) {
            double builtTop = moving ? WALL_H.i() : Math.min(WALL_H.i(), t / (double) ROW_TICKS + 1);
            Location center = R.clone().add(f.clone().multiply(WALL_LEN.i() / 2.0)).add(new Vector(0, WALL_H.i() / 2.0, 0)).toLocation(w);
            for (Entity e : w.getNearbyEntities(center, WALL_LEN.i(), WALL_H.i() + 4, WALL_LEN.i())) {
                if (!(e instanceof LivingEntity le) || le.isDead()) continue;
                if (le instanceof Player pl && pl.getGameMode() == GameMode.SPECTATOR) continue;
                Vector d = le.getLocation().toVector().subtract(R);
                double lf = d.dot(f), ll = d.dot(r), ly = d.getY();
                double hw = le.getBoundingBox().getWidthX() / 2, h = le.getHeight();
                if (lf <= -hw || lf >= WALL_LEN.i() + hw || ly >= builtTop || ly + h <= 0) continue;
                for (int s = -1; s <= 1; s += 2) {
                    double c = s * off;
                    if (Math.abs(ll - c) >= 0.5 + hw) continue;
                    double target = moving ? c - s * (0.5 + hw + 0.02) : (ll < c ? c - (0.5 + hw + 0.02) : c + (0.5 + hw + 0.02));
                    Vector shift = r.clone().multiply(target - ll);
                    if (AbilityUtil.canFit(w, le.getBoundingBox(), shift)) le.teleport(le.getLocation().add(shift));
                    Vector v = le.getVelocity();
                    double vr = v.dot(r);
                    if (moving) {
                        v.add(r.clone().multiply(-s * speed - vr));
                    } else if ((target < c && vr > 0) || (target > c && vr < 0)) {
                        v.subtract(r.clone().multiply(vr));
                    }
                    Cc.push(le, Cc.Type.KNOCKBACK, v);
                    if (moving && le != p && targetable(le, p) && hit.add(le.getUniqueId())) {
                        iceHit(le, attack(p) * WALL_HIT.d(), p);
                        w.playSound(le.getLocation(), Sound.ENTITY_PLAYER_HURT_FREEZE, 0.8f, 1f);
                    }
                    break;
                }
            }
        }

        /** 벽 사이 엔티티를 가운데로 넉백 (블록에 막힐 수 있음) */
        void pull() {
            Location center = R.clone().add(f.clone().multiply(WALL_LEN.i() / 2.0)).add(new Vector(0, WALL_H.i() / 2.0, 0)).toLocation(w);
            for (Entity e : w.getNearbyEntities(center, WALL_LEN.i(), WALL_H.i() + 2, WALL_LEN.i())) {
                if (!targetable(e, p)) continue;
                LivingEntity le = (LivingEntity) e;
                Vector d = le.getLocation().toVector().subtract(R);
                double lf = d.dot(f), ll = d.dot(r), ly = d.getY();
                if (lf < -0.5 || lf > WALL_LEN.i() + 0.5 || ly < -1.5 || ly > WALL_H.i() || Math.abs(ll) >= off - 0.5) continue;
                Vector v = le.getVelocity();
                double vr = v.dot(r);
                double want = -Math.signum(ll) * Math.min(0.8, 0.15 + Math.abs(ll) * 0.2);
                v.add(r.clone().multiply(want - vr));
                Cc.push(le, Cc.Type.KNOCKBACK, v);
            }
        }

        void shatter() {
            Location center = R.clone().add(f.clone().multiply(WALL_LEN.i() / 2.0)).add(new Vector(0, WALL_H.i() / 2.0, 0)).toLocation(w);
            for (Entity e : w.getNearbyEntities(center, WALL_LEN.i(), WALL_H.i() + 2, WALL_LEN.i())) {
                if (!targetable(e, p)) continue;
                LivingEntity le = (LivingEntity) e;
                Vector d = le.getLocation().toVector().subtract(R);
                double lf = d.dot(f), ll = d.dot(r), ly = d.getY();
                double hw = le.getBoundingBox().getWidthX() / 2;
                if (lf < -hw || lf > WALL_LEN.i() + hw || ly > WALL_H.i() || ly + le.getHeight() < 0) continue;
                if (Math.abs(ll) > WALL_CRUSH_RADIUS.d() + hw) continue;
                le.setNoDamageTicks(0);
                iceHit(le, attack(p) * WALL_CRUSH.d(), p);
            }
            w.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.5f, 0.6f);
            w.playSound(center, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.7f);
            w.playSound(center, Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.2f, 0.8f);
            BlockData ice = Material.ICE.createBlockData();
            for (int i = 0; i < 40; i++) {
                Vector at = R.clone().add(f.clone().multiply(random.nextDouble() * WALL_LEN.i())).add(new Vector(0, random.nextDouble() * WALL_H.i(), 0));
                w.spawnParticle(Particle.BLOCK, at.toLocation(w), 6, 0.3, 0.3, 0.3, 0.2, ice);
                if (i % 2 == 0) w.spawnParticle(Particle.SNOWFLAKE, at.toLocation(w), 3, 0.4, 0.4, 0.4, 0.15);
            }
            spawnShards(w, R, f, r);
            removeTiles();
        }

        void removeTiles() {
            for (BlockDisplay[] side : tiles) {
                for (int i = 0; i < side.length; i++) {
                    if (side[i] != null) side[i].remove();
                    side[i] = null;
                }
            }
        }

        @Override
        void stop(boolean early) {
            removeTiles();
        }
    }

    /** 깨질 때 튀는 얼음 파편 (작은 디스플레이가 바깥으로 날아가며 작아짐) */
    private void spawnShards(World w, Vector R, Vector f, Vector r) {
        List<BlockDisplay> shards = new ArrayList<>();
        for (int i = 0; i < 36; i++) {
            Vector at = R.clone().add(f.clone().multiply(random.nextDouble() * WALL_LEN.i())).add(new Vector(0, random.nextDouble() * WALL_H.i(), 0));
            Material m = random.nextInt(3) == 0 ? Material.LIGHT_BLUE_STAINED_GLASS : Material.ICE;
            float sc = 0.25f + random.nextFloat() * 0.3f;
            BlockDisplay d = w.spawn(at.toLocation(w), BlockDisplay.class, e -> {
                e.setBlock(m.createBlockData());
                e.setPersistent(false);
                e.setTransformation(new Transformation(new Vector3f(-sc / 2, -sc / 2, -sc / 2), new Quaternionf(),
                        new Vector3f(sc, sc, sc), new Quaternionf()));
            });
            shards.add(d);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (BlockDisplay d : shards) {
                if (!d.isValid()) continue;
                double side = random.nextBoolean() ? 1 : -1;
                Vector out = r.clone().multiply(side * (1.5 + random.nextDouble() * 3))
                        .add(f.clone().multiply(random.nextDouble() * 2 - 1))
                        .add(new Vector(0, random.nextDouble() * 2.5 - 0.5, 0));
                Quaternionf spin = new Quaternionf().rotateXYZ(random.nextFloat() * 6f, random.nextFloat() * 6f, random.nextFloat() * 6f);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(12);
                d.setTransformation(new Transformation(new Vector3f((float) out.getX(), (float) out.getY(), (float) out.getZ()),
                        spin, new Vector3f(0.05f, 0.05f, 0.05f), new Quaternionf()));
            }
        }, 1L);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (BlockDisplay d : shards) d.remove();
        }, 14L);
    }

    // =========================================================================
    // 2번 얼음 방벽 (실제 블록) — 우클릭 = 앞으로 날리기
    // =========================================================================

    /** f 를 45도 단위 정수 방향으로 (x, z) */
    private static int[] snap8(Vector f) {
        double a = Math.round(Math.atan2(f.getZ(), f.getX()) / (Math.PI / 4)) * (Math.PI / 4);
        return new int[]{(int) Math.round(Math.cos(a)), (int) Math.round(Math.sin(a))};
    }

    /** 바닥 높이 칸 (기준점 y 가 64.0 대신 63.9999 처럼 들어와 바닥 블록 칸이 되던 문제 → 아래 줄이 안 생겨 높이 2칸만 보였음) */
    private static int baseY(Location ref) {
        return (int) Math.floor(ref.getY() + 0.05);
    }

    /**
     * 칸 목록 {x, y, z} — 생기는 순서대로 (아래 가운데 → 바깥).
     * 직각 방향 : 앞 = 가로 7 (옆 -3 ~ 3) · 높이 4, 날개 = 한 줄 뒤 (내 쪽), 양옆 한 칸 더 바깥에 가로 3 · 높이 4
     * 대각선 : 한 칸이 1.41m 라서 앞 5칸 · 날개 2칸 (길이가 직각과 비슷), 모서리만 닿는 칸 사이를 한 칸씩 채워 빈틈 없게
     */
    private static List<int[]> iglooCells(Location ref, Vector f) {
        int[] fi = snap8(f);
        int[] ri = {-fi[1], fi[0]};                       // 오른쪽
        boolean diag = fi[0] != 0 && fi[1] != 0;
        int front = diag ? IGLOO_FRONT_D : IGLOO_FRONT_C;
        int wing = diag ? IGLOO_WING_D : IGLOO_WING_C;
        int bx = ref.getBlockX(), by = baseY(ref), bz = ref.getBlockZ();
        // 바닥 한 줄 (x, z, 순서 키)
        List<double[]> row = new ArrayList<>();
        java.util.Set<Long> seen = new HashSet<>();
        java.util.function.BiConsumer<int[], Double> put = (xz, key) -> {
            if (seen.add(((long) xz[0] << 32) ^ (xz[1] & 0xffffffffL))) row.add(new double[]{xz[0], xz[1], key});
        };
        int[] prev = null;
        for (int side = -1; side <= 1; side += 2) {
            prev = null;
            for (int a = 0; a <= front + wing; a++) {
                int lat = side * a;
                int back = a <= front ? 0 : 1;
                int[] c = {bx + lat * ri[0] - back * fi[0], bz + lat * ri[1] - back * fi[1]};
                if (prev != null) {
                    int dx = c[0] - prev[0], dz = c[1] - prev[1];
                    if (Math.abs(dx) == 1 && Math.abs(dz) == 1 && diag) {
                        put.accept(new int[]{prev[0] + dx, prev[1]}, Math.abs(lat) - 0.5);     // 모서리만 닿음 → 채움
                    } else if (Math.abs(dx) + Math.abs(dz) == 2 && (dx == 0 || dz == 0)) {
                        put.accept(new int[]{prev[0] + dx / 2, prev[1] + dz / 2}, Math.abs(lat) - 0.5);   // 한 칸 떨어짐 → 채움
                    }
                }
                put.accept(c, (double) Math.abs(lat));
                prev = c;
            }
        }
        List<double[]> raw = new ArrayList<>();            // {x, y, z, 순서}
        for (double[] c : row) {
            for (int dy = 0; dy < IGLOO_H; dy++) raw.add(new double[]{c[0], by + dy, c[1], Math.sqrt(c[2] * c[2] + dy * dy), dy});
        }
        raw.sort(Comparator.<double[]>comparingDouble(c -> c[3]).thenComparingDouble(c -> c[4]));
        List<int[]> out = new ArrayList<>();
        for (double[] c : raw) out.add(new int[]{(int) c[0], (int) c[1], (int) c[2]});
        return out;
    }

    private static double sq(double v) {
        return v * v;
    }

    private final class IglooFx extends Fx {
        final IceBlocks ice;
        final Location ref;
        final Vector dir;                                   // 45도 단위 앞 방향 (길이 1)
        final boolean diagonal;
        // 날리기
        boolean launched;
        WaterShot water;
        int launchTick;
        double offset;
        final List<BlockDisplay> parts = new ArrayList<>();
        final Set<UUID> hit = new HashSet<>();

        IglooFx(Player p, Location ref, Vector f, Vector r) {
            super(p);
            this.ref = new Location(ref.getWorld(), ref.getBlockX() + 0.5, baseY(ref), ref.getBlockZ() + 0.5);
            int[] fi = snap8(f);
            this.diagonal = fi[0] != 0 && fi[1] != 0;
            this.dir = new Vector(fi[0], 0, fi[1]).normalize();
            ice = new IceBlocks(ref.getWorld());
            int n = 0;
            for (int[] c : iglooCells(ref, f)) {
                if (ice.add(c[0], c[1], c[2], n * IGLOO_BUILD_GAP, Material.ICE)) n++;
            }
            ref.getWorld().playSound(ref, Sound.BLOCK_SNOW_PLACE, 1f, 0.8f);
        }

        /** 우클릭 : 지금 생긴 칸을 디스플레이로 바꿔 앞으로 날림 */
        void launch() {
            if (launched) return;
            launched = true;
            water = new WaterShot(LAUNCH_DIST.d());
            World w = ice.w;
            for (Block b : ice.blocks) {
                if (!ice.contains(b) || b.getType().isAir() || ice.appear.get(b) > t) continue;
                Location at = b.getLocation();
                parts.add(w.spawn(at, BlockDisplay.class, d -> {
                    d.setBlock(Material.ICE.createBlockData());
                    d.setPersistent(false);
                    d.setTeleportDuration(1);
                }));
            }
            ice.restore();
            w.playSound(ref, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
            w.playSound(ref, Sound.BLOCK_GLASS_BREAK, 0.8f, 0.7f);
            w.spawnParticle(Particle.SNOWFLAKE, ref.clone().add(0, 1.5, 0), 40, 2, 1, 2, 0.1);
        }

        @Override
        boolean tick() {
            if (!launched) {
                ice.tick(t);
                return t < IGLOO_TICKS.i();                      // 시간이 다 되면 그냥 사라짐
            }
            launchTick++;
            double step = LAUNCH_DIST.d() / LAUNCH_TICKS * water.speed();
            double prev = offset;
            Vector from = ref.toVector().add(new Vector(0, 1.2, 0)).add(dir.clone().multiply(prev));
            Vector move = dir.clone().multiply(step);
            if (!water.advance(ice.w, from, from.clone().add(move))
                    && (water.range() < LAUNCH_DIST.d() || water.speed() < WaterShot.MIN_SPEED)) return false;
            offset += step;
            for (BlockDisplay d : parts) if (d.isValid()) d.teleport(d.getLocation().add(move));
            World w = ice.w;
            Vector o = ref.toVector();
            double halfWidth = (diagonal ? (IGLOO_FRONT_D + IGLOO_WING_D + 0.5) * 1.42 : IGLOO_FRONT_C + IGLOO_WING_C + 0.5) + 0.4;
            for (Entity e : w.getNearbyEntities(ref.clone().add(dir.clone().multiply(offset)), 7, 4, 7)) {
                if (!targetable(e, p) || hit.contains(e.getUniqueId())) continue;
                LivingEntity le = (LivingEntity) e;
                Vector rel = le.getBoundingBox().getCenter().subtract(o);
                double fw = rel.getX() * dir.getX() + rel.getZ() * dir.getZ();
                double lat = Math.abs(rel.getX() * -dir.getZ() + rel.getZ() * dir.getX());
                double y = le.getLocation().getY() - ref.getY();
                if (fw < prev - 1.8 || fw > offset + 1.0 || lat > halfWidth || y < -1.5 || y > IGLOO_H + 0.2) continue;
                hit.add(le.getUniqueId());
                le.setNoDamageTicks(0);
                iceHit(le, attack(p) * LAUNCH_HIT.d() * water.damage(), p);
                Cc.push(le, Cc.Type.KNOCKBACK, dir.clone().multiply(LAUNCH_KNOCK.d()).setY(0.3));
                w.spawnParticle(Particle.BLOCK, le.getLocation().add(0, 1, 0), 15, 0.3, 0.4, 0.3, 0, Material.ICE.createBlockData());
                w.playSound(le.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.8f, 1.2f);
            }
            // 앞 가운데가 단단한 블록에 막히면 거기서 부서짐 — 임의로 정한 값
            Location front = ref.clone().add(dir.clone().multiply(offset + 0.8)).add(0, 1.2, 0);
            boolean blocked = !front.getBlock().isPassable();
            return launchTick < LAUNCH_TICKS && !blocked;
        }

        @Override
        void stop(boolean early) {
            ice.restore();
            if (!parts.isEmpty()) {
                World w = ice.w;
                for (BlockDisplay d : parts) {
                    if (!d.isValid()) continue;
                    if (random.nextInt(3) == 0) {
                        w.spawnParticle(Particle.BLOCK, d.getLocation().add(0.5, 0.5, 0.5), 6, 0.3, 0.3, 0.3, 0,
                                Material.ICE.createBlockData());
                    }
                    d.remove();
                }
                parts.clear();
                w.playSound(ref.clone().add(dir.clone().multiply(offset)), Sound.BLOCK_GLASS_BREAK, 1.0f, 0.9f);
            }
        }

        @Override
        int remaining() {
            return launched ? -1 : IGLOO_TICKS.i() - t;
        }
    }

    // =========================================================================
    // 3번 얼음 길 (실제 블록)
    // =========================================================================

    /** 방향 : 좌우 45도 단위, 위아래 0 · 약 27도 · 45도 */
    private static Vector floorDir(Player p) {
        double yaw = Math.round(p.getLocation().getYaw() / 45.0) * 45.0;
        double pitch = p.getLocation().getPitch();
        double ap = Math.abs(pitch);
        double slope = ap < 20 ? 0 : ap < 38 ? Math.toDegrees(Math.atan(0.5)) : 45;
        slope *= Math.signum(pitch);
        double yr = Math.toRadians(yaw), pr = Math.toRadians(slope);
        Vector h = new Vector(-Math.sin(yr), 0, Math.cos(yr));
        if (Math.abs(h.getX()) < 1e-9) h.setX(0);
        if (Math.abs(h.getZ()) < 1e-9) h.setZ(0);
        // 대각선 방향도 "앞으로 1칸 = 한 칸" 이 되게 수평은 그대로 두고 높이만 tan 으로
        return h.normalize().multiply(Math.cos(pr)).setY(-Math.sin(pr)).normalize();
    }

    private static double floorLen(Player p) {
        return FLOOR_LEN.i() + Math.floor(StatBridge.getMagic(p) / FLOOR_MAGIC_PER_M.d());
    }

    private final class FloorFx extends Fx {
        final IceBlocks ice;
        final Set<Block> cells = new HashSet<>();

        FloorFx(Player p, Location ref) {
            super(p);
            World w = ref.getWorld();
            ice = new IceBlocks(w);
            Vector d = floorDir(p);
            Vector side = new Vector(-d.getZ(), 0, d.getX());
            if (side.lengthSquared() < 1e-6) side = AbilityUtil.horizontalRight(p);
            side.normalize();
            Vector R = ref.toVector();
            LinkedHashSet<Long> seen = new LinkedHashSet<>();
            double len = floorLen(p);
            for (double t = 0; t <= len; t += 0.2) {
                for (double lat = -1.0; lat <= 1.0001; lat += 0.5) {
                    Vector at = R.clone().add(d.clone().multiply(t)).add(side.clone().multiply(lat));
                    int x = at.getBlockX(), y = (int) Math.floor(at.getY() - 0.5), z = at.getBlockZ();
                    long key = ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
                    if (!seen.add(key)) continue;
                    if (ice.add(x, y, z, (int) Math.round(t * 2), Material.BLUE_ICE)) cells.add(w.getBlockAt(x, y, z));
                }
            }
            w.playSound(ref, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
        }

        /** 우클릭으로 끝낼 때 : 길이 깨지며 길 위 (위로 2.5칸 안) 대상에게 공격력 75% (대상당 한 번) */
        void shatter() {
            World w = ice.w;
            List<org.bukkit.util.BoundingBox> boxes = new ArrayList<>();
            org.bukkit.util.BoundingBox all = null;
            for (Block b : cells) {
                if (!ice.contains(b) || b.getType().isAir()) continue;
                org.bukkit.util.BoundingBox bb = new org.bukkit.util.BoundingBox(b.getX(), b.getY(), b.getZ(), b.getX() + 1, b.getY() + 3.5, b.getZ() + 1);
                boxes.add(bb);
                all = all == null ? bb.clone() : all.union(bb);
                if (random.nextInt(2) == 0) {
                    w.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 1.1, 0.5), 6, 0.3, 0.2, 0.3, 0, b.getBlockData());
                }
                if (random.nextInt(4) == 0) w.spawnParticle(Particle.SNOWFLAKE, b.getLocation().add(0.5, 1.2, 0.5), 3, 0.3, 0.3, 0.3, 0.05);
            }
            if (all == null) return;
            w.playSound(all.getCenter().toLocation(w), Sound.BLOCK_GLASS_BREAK, 1.5f, 0.6f);
            w.playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 1.0f, 0.8f);
            for (Entity e : w.getNearbyEntities(all)) {
                if (!targetable(e, p)) continue;
                LivingEntity le = (LivingEntity) e;
                org.bukkit.util.BoundingBox body = le.getBoundingBox();
                boolean on = false;
                for (org.bukkit.util.BoundingBox bb : boxes) {
                    if (bb.overlaps(body)) {
                        on = true;
                        break;
                    }
                }
                if (!on) continue;
                le.setNoDamageTicks(0);
                iceHit(le, attack(p) * FLOOR_SHATTER.d(), p);
                w.spawnParticle(Particle.BLOCK, le.getLocation().add(0, 0.5, 0), 12, 0.3, 0.3, 0.3, 0, Material.BLUE_ICE.createBlockData());
            }
        }

        boolean standing(Player who) {
            Block under = who.getLocation().add(0, -0.2, 0).getBlock();
            return cells.contains(under) && ice.contains(under);
        }

        @Override
        boolean tick() {
            ice.tick(t);
            if (t == FLOOR_PACKED_AT.i()) ice.setAll(Material.PACKED_ICE);
            if (t == FLOOR_ICE_AT.i()) {
                ice.setAll(Material.ICE);
                p.getWorld().playSound(p.getLocation(), Sound.BLOCK_GLASS_BREAK, 0.4f, 1.8f);
            }
            return t < FLOOR_TICKS.i();
        }

        @Override
        void stop(boolean early) {
            ice.restore();
        }

        @Override
        int remaining() {
            return FLOOR_TICKS.i() - t;
        }
    }

    // =========================================================================
    // 5번 거대 눈덩이 (디스플레이로 만든 구 + 굴러가는 회전)
    // =========================================================================

    private static final List<Vector3f> BALL_CELLS = new ArrayList<>();

    static {
        for (int i = -3; i <= 3; i++) {
            for (int j = -3; j <= 3; j++) {
                for (int k = -3; k <= 3; k++) {
                    double d = Math.sqrt(i * i + j * j + k * k);
                    if (d >= 1.9 && d <= 3.05) BALL_CELLS.add(new Vector3f(i, j, k));
                }
            }
        }
        BALL_CELLS.sort(Comparator.comparingDouble(v -> v.y));    // 아래부터 생성
    }

    private Vector ballStart(Player p) {
        Location feet = p.getLocation();
        Vector f = AbilityUtil.horizontalForward(p);
        Location at = feet.clone().add(f.multiply(BALL_R.d() + 1.2));
        Location g = AbilityUtil.groundBelow(at.clone().add(0, 2, 0), 8);
        double gy = g != null ? g.getY() : feet.getY();
        return new Vector(at.getX(), gy + BALL_R.d(), at.getZ());
    }

    /** x, z 에서 fromY 부터 내려가며 처음 만나는 단단한 블록 윗면 (minY 까지). 없으면 NaN */
    private static double groundAt(World w, double x, double z, double fromY, double minY) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        for (int y = (int) Math.floor(fromY); y >= Math.max(w.getMinHeight(), (int) Math.floor(minY)); y--) {
            if (w.getBlockAt(bx, y, bz).getType().isSolid()) return y + 1;
        }
        return Double.NaN;
    }

    private final class BallFx extends Fx {
        final World w;
        final Vector target;
        final Vector c;
        final List<BlockDisplay> parts = new ArrayList<>();
        Quaternionf rot = new Quaternionf();
        int rolled;
        int after;                                          // 기준점을 지난 뒤 굴러간 틱
        Vector heading;                                     // 기준점을 지난 뒤 방향 (그대로 직진)
        final Vector startDir;
        boolean popped;

        BallFx(Player p, Location ref, Vector f) {
            super(p);
            w = p.getWorld();
            target = ref.toVector();
            c = ballStart(p);
            startDir = f.clone().setY(0).normalize();
            w.playSound(c.toLocation(w), Sound.BLOCK_SNOW_PLACE, 1.2f, 0.7f);
        }

        Transformation tf(Vector3f o) {
            float sc = 1.05f;
            Vector3f tr = rot.transform(new Vector3f(o).sub(sc / 2, sc / 2, sc / 2));
            return new Transformation(tr, new Quaternionf(rot), new Vector3f(sc, sc, sc), new Quaternionf());
        }

        @Override
        boolean tick() {
            if (t <= BALL_GROW_TICKS) {                          // 아래부터 빠르게 생성
                int upto = (int) Math.ceil(BALL_CELLS.size() * (t / (double) BALL_GROW_TICKS));
                Location at = c.toLocation(w);
                while (parts.size() < upto) {
                    Vector3f o = BALL_CELLS.get(parts.size());
                    Transformation tr = tf(o);
                    parts.add(w.spawn(at, BlockDisplay.class, e -> {
                        e.setBlock(Material.SNOW_BLOCK.createBlockData());
                        e.setPersistent(false);
                        e.setTeleportDuration(1);
                        e.setTransformation(tr);
                    }));
                }
                if (t % 2 == 0) w.playSound(at, Sound.BLOCK_SNOW_PLACE, 0.8f, 1.2f);
                return true;
            }
            rolled++;
            Vector step;
            if (heading == null) {                               // 기준점으로
                Vector to = target.clone().setY(0).subtract(c.clone().setY(0));
                double hd = to.length();
                if (hd <= BALL_SPEED.d()) {                          // 기준점 통과 → 그 방향으로 4초 더
                    heading = hd > 1e-3 ? to.clone().normalize() : startDir.clone();
                    step = heading.clone().multiply(BALL_SPEED.d());
                } else {
                    step = to.normalize().multiply(BALL_SPEED.d());
                }
            } else {
                step = heading.clone().multiply(BALL_SPEED.d());
                if (++after >= BALL_ROLL_TICKS.i()) {
                    pop(true);
                    return false;
                }
            }
            double curGround = c.getY() - BALL_R.d();
            double g = groundAt(w, c.getX() + step.getX(), c.getZ() + step.getZ(), curGround + BALL_MAX_RISE.d() + 0.9, curGround - 40);
            if (!Double.isNaN(g) && g - curGround >= BALL_MAX_RISE.d()) {   // 앞이 3블록 이상 높음 → 부서짐
                pop(true);
                return false;
            }
            c.add(step);
            double wantY = Double.isNaN(g) ? c.getY() - 0.8 : g + BALL_R.d();
            if (wantY > c.getY()) c.setY(wantY);
            else c.setY(Math.max(wantY, c.getY() - 0.8));
            // 굴러가는 회전 : 축 = 위 × 진행방향
            Vector m = step.clone().normalize();
            Vector3f axis = new Vector3f((float) m.getZ(), 0f, (float) -m.getX());
            rot = new Quaternionf().rotateAxis((float) (BALL_SPEED.d() / BALL_R.d()), axis).mul(rot).normalize();
            Location at = c.toLocation(w);
            for (int i = 0; i < parts.size(); i++) {
                BlockDisplay d = parts.get(i);
                if (!d.isValid()) continue;
                d.teleport(at);
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(1);
                d.setTransformation(tf(BALL_CELLS.get(i)));
            }
            if (rolled % 4 == 0) {
                w.playSound(at, Sound.BLOCK_SNOW_STEP, 1f, 0.6f);
                w.spawnParticle(Particle.BLOCK, at.clone().add(0, -BALL_R.d() + 0.2, 0), 6, 1.2, 0.1, 1.2, 0, Material.SNOW_BLOCK.createBlockData());
            }
            for (Entity e : w.getNearbyEntities(at, BALL_R.d() + 2, BALL_R.d() + 2, BALL_R.d() + 2)) {
                if (targetable(e, p) && AbilityUtil.distanceToBody(c, (LivingEntity) e) <= BALL_R.d()) {
                    pop(true);
                    return false;
                }
            }
            if (rolled >= BALL_MAX_TICKS) {
                pop(true);
                return false;
            }
            return true;
        }

        void pop(boolean effect) {
            if (popped) return;
            popped = true;
            for (BlockDisplay d : parts) d.remove();
            parts.clear();
            Location at = c.toLocation(w);
            w.spawnParticle(Particle.BLOCK, at, 80, BALL_R.d() * 0.6, BALL_R.d() * 0.6, BALL_R.d() * 0.6, 0.1, Material.SNOW_BLOCK.createBlockData());
            w.spawnParticle(Particle.SNOWFLAKE, at, 60, BALL_R.d() * 0.6, BALL_R.d() * 0.6, BALL_R.d() * 0.6, 0.2);
            w.playSound(at, Sound.BLOCK_SNOW_BREAK, 1.5f, 0.6f);
            w.playSound(at, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.2f, 0.8f);
            if (!effect) return;
            for (Entity e : w.getNearbyEntities(at, BALL_R.d() + 2, BALL_R.d() + 2, BALL_R.d() + 2)) {
                if (targetable(e, p) && AbilityUtil.distanceToBody(c, (LivingEntity) e) <= BALL_R.d() + 0.5) {
                    root((LivingEntity) e, ROOT_TICKS.i());
                    freeze((LivingEntity) e, p);
                }
            }
        }

        @Override
        void stop(boolean early) {
            pop(early);
        }

        @Override
        int remaining() {
            return heading == null ? -1 : BALL_ROLL_TICKS.i() - after;
        }
    }

    // =========================================================================
    // 6번 눈바람
    // =========================================================================

    /** 일반 = 바로 넉백 (null 돌려줌 → 바로 쿨타임) / 점프를 누른 채면 나만 계속 밀리는 Fx */
    private Fx windStart(Player p, State s) {
        Vector d = p.getEyeLocation().getDirection().normalize();
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 1.2f, 0.9f);
        if (p.getCurrentInput().isJump()) {
            s.noFall = true;
            return new WindSelfFx(p, d, s);
        }
        Vector a = p.getEyeLocation().toVector().subtract(d.clone().multiply(WIND_BACK.d()));
        Vector b = a.clone().add(d.clone().multiply(WIND_LEN.d()));
        Location mid = a.clone().add(b).multiply(0.5).toLocation(w);
        double reach = WIND_LEN.d() / 2 + WIND_R.d();
        for (Entity e : w.getNearbyEntities(mid, reach, reach, reach)) {
            if (!targetable(e, p)) continue;
            LivingEntity le = (LivingEntity) e;
            if (AbilityUtil.distanceToSegment(a, b, le) > WIND_R.d()) continue;
            boolean ground = le.isOnGround();
            double blocks = WIND_GROUND_BLOCKS.d() + StatBridge.getMagic(p) * 0.1;
            Vector v = d.clone().multiply(blocks / 8.0 * (ground ? 1 : 2));
            if (ground && v.getY() < 0.35) v.setY(Math.max(v.getY(), 0.35));   // 땅 마찰에 바로 멈추지 않게 살짝 띄움
            Cc.push(le, Cc.Type.KNOCKBACK, v);
            freeze(le, p);
        }
        for (double t = 0; t <= WIND_LEN.d(); t += 1.0) {
            Location at = a.clone().add(d.clone().multiply(t)).toLocation(w);
            w.spawnParticle(Particle.CLOUD, at, 4, WIND_R.d() * 0.5, WIND_R.d() * 0.5, WIND_R.d() * 0.5, 0.05);
            w.spawnParticle(Particle.SNOWFLAKE, at, 6, WIND_R.d() * 0.6, WIND_R.d() * 0.6, WIND_R.d() * 0.6, 0.1);
        }
        return null;
    }

    private final class WindSelfFx extends Fx {
        final Vector d;
        final State s;
        final int max;

        WindSelfFx(Player p, Vector d, State s) {
            super(p);
            this.d = d;
            this.s = s;
            this.max = WIND_SELF_TICKS.i() + (int) Math.round(StatBridge.getMagic(p) * 0.1 * 20);
        }

        @Override
        boolean tick() {
            if (t > max || !p.isOnline() || p.isDead() || !p.getCurrentInput().isJump()) return false;
            p.setVelocity(d.clone().multiply(WIND_SELF_SPEED.d()));
            p.setFallDistance(0);
            if (t % 2 == 0) {
                Location at = p.getLocation().add(0, 1, 0).subtract(d.clone().multiply(1.5));
                p.getWorld().spawnParticle(Particle.CLOUD, at, 3, 0.4, 0.4, 0.4, 0.02);
                p.getWorld().spawnParticle(Particle.SNOWFLAKE, at, 4, 0.5, 0.5, 0.5, 0.05);
            }
            return true;
        }

        @Override
        void stop(boolean early) {
            p.setFallDistance(0);
        }

        @Override
        int remaining() {
            return max - t;
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.FALL || !(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !s.noFall) return;
        event.setCancelled(true);
        s.noFall = false;
    }

    // =========================================================================
    // 7번 떨어지는 눈보라 — 1초마다 3번, 눈이 몸에 닿는 순간 피해
    // =========================================================================

    private static Location stormBase(Location ref) {
        Location g = AbilityUtil.groundBelow(ref.clone().add(0, 0.5, 0), 40);
        return g != null ? g : ref.clone();
    }

    private final class StormFx extends Fx {
        final World w;
        final Location base;
        final List<Set<UUID>> hitByWave = new ArrayList<>();

        StormFx(Player p, Location ref) {
            super(p);
            w = ref.getWorld();
            base = stormBase(ref);
            for (int k = 0; k < STORM_WAVES.i(); k++) hitByWave.add(new HashSet<>());
        }

        @Override
        boolean tick() {
            for (int k = 0; k < STORM_WAVES.i(); k++) {
                int local = t - k * STORM_WAVE_GAP.i();
                if (local < 0 || local > STORM_TICKS) continue;
                if (local == 0) {
                    w.playSound(base, Sound.BLOCK_POWDER_SNOW_STEP, 2f, 0.5f);
                    w.playSound(base, Sound.ENTITY_BREEZE_WIND_BURST, 1f, 0.6f);
                }
                double y = base.getY() + STORM_H.d() * (1 - local / (double) STORM_TICKS);   // 위에서 아래로
                drawWave(y);
                hitWave(y, hitByWave.get(k));
            }
            return t < (STORM_WAVES.i() - 1) * STORM_WAVE_GAP.i() + STORM_TICKS;
        }

        private void drawWave(double y) {
            int n = 40;
            for (int i = 0; i < n; i++) {
                double a = Math.PI * 2 * i / n;
                w.spawnParticle(Particle.SNOWFLAKE, base.getX() + Math.cos(a) * STORM_R.d(), y, base.getZ() + Math.sin(a) * STORM_R.d(), 1, 0, -0.5, 0, 0.1);
            }
            w.spawnParticle(Particle.SNOWFLAKE, base.getX(), y, base.getZ(), 30, STORM_R.d() * 0.6, 0.8, STORM_R.d() * 0.6, 0.05);
            w.spawnParticle(Particle.ITEM, base.getX(), y, base.getZ(), 10, STORM_R.d() * 0.6, 0.5, STORM_R.d() * 0.6, 0.05, SNOWBALL_ITEM);
        }

        /** 눈의 아랫면 (y) 이 몸 꼭대기까지 내려온 대상 = 이번 물결에 맞음 (물결마다 한 번) */
        private void hitWave(double y, Set<UUID> done) {
            for (Entity e : w.getNearbyEntities(base.clone().add(0, STORM_H.d() / 2, 0), STORM_R.d() + 1, STORM_H.d() / 2 + 1, STORM_R.d() + 1)) {
                if (!targetable(e, p) || done.contains(e.getUniqueId())) continue;
                LivingEntity le = (LivingEntity) e;
                Location l = le.getLocation();
                double dx = l.getX() - base.getX(), dz = l.getZ() - base.getZ();
                double hw = le.getBoundingBox().getWidthX() / 2;
                if (Math.sqrt(dx * dx + dz * dz) > STORM_R.d() + hw) continue;
                if (l.getY() + le.getHeight() < base.getY() || l.getY() > base.getY() + STORM_H.d()) continue;
                if (y > l.getY() + le.getHeight()) continue;       // 아직 눈이 안 닿음
                done.add(le.getUniqueId());
                le.setNoDamageTicks(0);
                iceHit(le, attack(p) * STORM_DAMAGE.d(), p);
                if (!le.isOnGround()) {                          // 공중 → 떨어뜨림 (낙하 피해 그대로)
                    if (le.isGliding()) le.setGliding(false);
                    Cc.push(le, Cc.Type.LAUNCH, new Vector(0, -3, 0));
                }
                slow(le, SLOW_TICKS.i());
                w.spawnParticle(Particle.SNOWFLAKE, le.getLocation().add(0, le.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0.05);
            }
        }

        @Override
        void stop(boolean early) {
        }

        @Override
        int remaining() {
            return (STORM_WAVES.i() - 1) * STORM_WAVE_GAP.i() + STORM_TICKS - t;
        }
    }

    // =========================================================================
    // 4번 빙주 폭발 (2026-12-10 : 8번 → 4번) — 앞 폭 7 · 길이 14m 에 1×5×1 얼음 기둥 (나 → 끝 순서), 1.5초 뒤 폭발
    // =========================================================================

    private static final Material[] SPIKE_MATS = {Material.ICE, Material.PACKED_ICE, Material.BLUE_ICE};

    /** 조준 표시 : 바닥 직사각형 */
    private void spikeAim(Player p) {
        Vector o = p.getLocation().toVector().add(new Vector(0, 0.1, 0));
        Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
        double hw = SPIKE_WIDTH.d() / 2.0;
        Vector a = o.clone().add(r.clone().multiply(-hw)), b = o.clone().add(r.clone().multiply(hw));
        Vector c = b.clone().add(f.clone().multiply(SPIKE_LEN.d())), d = a.clone().add(f.clone().multiply(SPIKE_LEN.d()));
        line(p, a, b, AIM_DUST);
        line(p, b, c, AIM_DUST);
        line(p, c, d, AIM_DUST);
        line(p, d, a, AIM_DUST);
    }

    private final class SpikeFx extends Fx {
        private final class Spike {
            int x, z, baseY;
            int start;                  // 솟기 시작하는 틱
            Material mat;
            final List<BlockDisplay> parts = new ArrayList<>();
            boolean exploded;
        }

        final World w;
        final List<Spike> spikes = new ArrayList<>();
        int endTick;

        SpikeFx(Player p) {
            super(p);
            w = p.getWorld();
            Location feet = p.getLocation();
            Vector o = feet.toVector();
            Vector f = AbilityUtil.horizontalForward(p), r = AbilityUtil.horizontalRight(p);
            // 범위 안의 바닥 칸 (위에서 본 x · z 만) — 나로부터의 거리와 함께
            Map<Long, double[]> cells = new HashMap<>();
            double hw = SPIKE_WIDTH.d() / 2.0;
            for (double fw = 0.5; fw <= SPIKE_LEN.d(); fw += 0.5) {
                for (double lat = -hw + 0.25; lat <= hw - 0.25; lat += 0.5) {
                    Vector v = o.clone().add(f.clone().multiply(fw)).add(r.clone().multiply(lat));
                    int bx = v.getBlockX(), bz = v.getBlockZ();
                    if (bx == feet.getBlockX() && bz == feet.getBlockZ()) continue;        // 내 발밑 X
                    long key = ((long) bx << 32) ^ (bz & 0xffffffffL);
                    cells.putIfAbsent(key, new double[]{bx, bz, fw});
                }
            }
            // 무작위 순서로 고르되 서로 1칸 안 (대각선 포함) 에는 X
            List<double[]> cand = new ArrayList<>(cells.values());
            java.util.Collections.shuffle(cand, random);
            List<double[]> picked = new ArrayList<>();
            for (double[] c : cand) {
                boolean ok = true;
                for (double[] q : picked) {
                    if (Math.abs(q[0] - c[0]) <= 1 && Math.abs(q[1] - c[1]) <= 1) {
                        ok = false;
                        break;
                    }
                }
                if (ok) picked.add(c);
            }
            int fy = feet.getBlockY();
            for (double[] c : picked) {
                Integer base = groundTop(w, (int) c[0], (int) c[1], fy);
                if (base == null) continue;
                Spike s = new Spike();
                s.x = (int) c[0];
                s.z = (int) c[1];
                s.baseY = base;
                s.start = (int) Math.round(c[2] / SPIKE_LEN.d() * SPIKE_SPREAD_TICKS);       // 나 → 끝 차례대로
                s.mat = SPIKE_MATS[random.nextInt(SPIKE_MATS.length)];
                spikes.add(s);
                endTick = Math.max(endTick, s.start + SPIKE_H + SPIKE_FUSE_TICKS.i());
            }
            w.playSound(feet, Sound.BLOCK_GLASS_PLACE, 1.2f, 0.6f);
            w.playSound(feet, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.0f, 0.8f);
        }

        /** 발 높이 근처 (위 2칸 ~ 아래 4칸) 에서 서 있을 수 있는 바닥 윗칸 */
        private Integer groundTop(World w, int x, int z, int fy) {
            for (int y = fy + 2; y >= fy - 4; y--) {
                if (y <= w.getMinHeight() || y >= w.getMaxHeight() - 1) continue;
                if (!w.getBlockAt(x, y - 1, z).isPassable() && w.getBlockAt(x, y, z).isPassable()) return y;
            }
            return null;
        }

        @Override
        boolean tick() {
            for (Spike s : spikes) {
                int age = t - s.start;
                if (age >= 0 && age < SPIKE_H) {                   // 아래서부터 한 칸씩
                    Location at = new Location(w, s.x, s.baseY + age, s.z);
                    Material m = s.mat;
                    s.parts.add(w.spawn(at, BlockDisplay.class, d -> {
                        d.setBlock(m.createBlockData());
                        d.setPersistent(false);
                    }));
                    if (age == 0) {
                        w.spawnParticle(Particle.BLOCK, at.clone().add(0.5, 0.2, 0.5), 8, 0.3, 0.1, 0.3, 0, m.createBlockData());
                        if (random.nextInt(2) == 0) w.playSound(at, Sound.BLOCK_GLASS_PLACE, 0.7f, 1.4f + random.nextFloat() * 0.4f);
                    }
                }
                if (!s.exploded && age == SPIKE_H + SPIKE_FUSE_TICKS.i()) explode(s);
            }
            return t < endTick;
        }

        /** 기둥 폭발 : 3×3 · 바닥에서 위로 2칸 안 → 공격력 35% (기둥마다 따로, 겹치면 여러 번) */
        private void explode(Spike s) {
            s.exploded = true;
            for (BlockDisplay d : s.parts) d.remove();
            s.parts.clear();
            Location c = new Location(w, s.x + 0.5, s.baseY + 1, s.z + 0.5);
            w.spawnParticle(Particle.BLOCK, c.clone().add(0, 1, 0), 40, 0.4, 1.4, 0.4, 0, s.mat.createBlockData());
            w.spawnParticle(Particle.SNOWFLAKE, c, 25, 1.0, 0.6, 1.0, 0.08);
            w.spawnParticle(Particle.ITEM, c, 10, 0.8, 0.4, 0.8, 0.05, SNOWBALL_ITEM);
            w.playSound(c, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.7f + random.nextFloat() * 0.3f);
            w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.35f, 1.6f);
            org.bukkit.util.BoundingBox box = new org.bukkit.util.BoundingBox(s.x - 1, s.baseY, s.z - 1, s.x + 2, s.baseY + SPIKE_BLAST_UP, s.z + 2);
            for (Entity e : w.getNearbyEntities(box)) {
                if (!targetable(e, p)) continue;
                LivingEntity le = (LivingEntity) e;
                le.setNoDamageTicks(0);                            // 겹친 폭발도 다 들어가게
                iceHit(le, attack(p) * SPIKE_DAMAGE.d(), p);
            }
        }

        @Override
        void stop(boolean early) {
            for (Spike s : spikes) {
                for (BlockDisplay d : s.parts) d.remove();
                s.parts.clear();
            }
        }

        @Override
        int remaining() {
            return endTick - t;
        }
    }

    // =========================================================================
    // 8번 얼음 덩이 분출 (2026-12-09) — 조준점 15m 안 바닥에서 얼음 덩이가 솟았다 떨어지며 50% (대상당 한 번)
    // =========================================================================

    private static final double BURST_GRAVITY = 0.05;
    private static final ItemStack ICE_BALL_ITEM = new ItemStack(Material.ICE_BALL);

    private void burstAim(Player p, Vector center) {
        ringXZ(p, center.clone().add(new Vector(0, 0.1, 0)), BURST_R.d(), AIM_DUST);
        ringXZ(p, center.clone().add(new Vector(0, 0.1, 0)), BURST_R.d() * 0.5, AIM_DUST2);
        mark(p, center);
    }

    private final class BurstFx extends Fx {
        private final class Ball {
            Vector pos, vel;
            org.bukkit.entity.ItemDisplay d;
        }

        final World w;
        final List<double[]> cells = new ArrayList<>();      // x, y(바닥 윗칸), z
        final List<Ball> balls = new ArrayList<>();
        final Set<UUID> hit = new HashSet<>();
        int spawned;

        BurstFx(Player p, Location ref) {
            super(p);
            w = ref.getWorld();
            int cx = ref.getBlockX(), cy = ref.getBlockY(), cz = ref.getBlockZ();
            Location eye = ref.clone().add(0, 1.6, 0);
            int r = (int) Math.ceil(BURST_R.d());
            for (int x = cx - r; x <= cx + r; x++) {
                for (int z = cz - r; z <= cz + r; z++) {
                    double dx = x + 0.5 - ref.getX(), dz = z + 0.5 - ref.getZ();
                    if (dx * dx + dz * dz > BURST_R.d() * BURST_R.d()) continue;
                    Integer top = groundTop(x, z, cy);
                    if (top == null) continue;
                    // 벽 뒤 바닥 X : 조준점 (눈높이) 에서 그 바닥이 보여야
                    Vector to = new Vector(x + 0.5, top + 0.3, z + 0.5).subtract(eye.toVector());
                    double len = to.length();
                    if (len > 0.5 && w.rayTraceBlocks(eye, to.normalize(), len - 0.4, FluidCollisionMode.NEVER, true) != null) continue;
                    cells.add(new double[]{x, top, z});
                }
            }
            w.playSound(ref, Sound.ENTITY_ICE_BALL_THROW, 1.5f, 0.6f);
            w.playSound(ref, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.5f);
        }

        private Integer groundTop(int x, int z, int cy) {
            for (int y = cy + 4; y >= cy - 6; y--) {
                if (y <= w.getMinHeight() || y >= w.getMaxHeight() - 1) continue;
                if (!w.getBlockAt(x, y - 1, z).isPassable() && w.getBlockAt(x, y, z).isPassable()) return y;
            }
            return null;
        }

        @Override
        boolean tick() {
            // 솟기 : 1.5초 동안 고르게
            if (!cells.isEmpty() && spawned < BURST_BALLS.i()) {
                int want = Math.min(BURST_BALLS.i(), (int) Math.ceil(BURST_BALLS.i() * (t + 1) / (double) BURST_SPREAD_TICKS.i()));
                while (spawned < want) {
                    spawned++;
                    double[] c = cells.get(random.nextInt(cells.size()));
                    Ball b = new Ball();
                    b.pos = new Vector(c[0] + 0.2 + random.nextDouble() * 0.6, c[1] + 0.1, c[2] + 0.2 + random.nextDouble() * 0.6);
                    b.vel = new Vector((random.nextDouble() - 0.5) * 0.08, 0.55 + random.nextDouble() * 0.35, (random.nextDouble() - 0.5) * 0.08);
                    float size = 0.7f + random.nextFloat() * 0.5f;
                    b.d = w.spawn(b.pos.toLocation(w), org.bukkit.entity.ItemDisplay.class, d -> {
                        d.setItemStack(ICE_BALL_ITEM);
                        d.setPersistent(false);
                        d.setTeleportDuration(1);
                        d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size), new Quaternionf()));
                    });
                    balls.add(b);
                    if (random.nextInt(4) == 0) {
                        Location at = b.pos.toLocation(w);
                        w.spawnParticle(Particle.BLOCK, at, 5, 0.25, 0.05, 0.25, 0, Material.PACKED_ICE.createBlockData());
                        w.playSound(at, Sound.BLOCK_ICICLE_BREAK, 0.5f, 1.4f + random.nextFloat() * 0.4f);
                    }
                }
            }
            // 날기 : 떨어지는 동안만 피해, 땅에 닿으면 깨짐
            Iterator<Ball> it = balls.iterator();
            while (it.hasNext()) {
                Ball b = it.next();
                b.vel.setY(b.vel.getY() - BURST_GRAVITY);
                Vector next = b.pos.clone().add(b.vel);
                boolean gone = false;
                if (b.vel.getY() < 0) {
                    for (Entity e : w.getNearbyEntities(next.toLocation(w), 1.5, 1.5, 1.5)) {
                        if (!targetable(e, p) || hit.contains(e.getUniqueId())) continue;
                        LivingEntity le = (LivingEntity) e;
                        if (!le.getBoundingBox().expand(BURST_HIT.d()).contains(next)) continue;
                        hit.add(le.getUniqueId());
                        le.setNoDamageTicks(0);
                        iceHit(le, attack(p) * BURST_DAMAGE.d(), p);
                        w.spawnParticle(Particle.ITEM, next.toLocation(w), 8, 0.2, 0.2, 0.2, 0.08, ICE_BALL_ITEM);
                        w.playSound(next.toLocation(w), Sound.BLOCK_ICICLE_HIT, 0.8f, 1.2f);
                        gone = true;
                        break;
                    }
                    if (!gone && !w.getBlockAt(next.getBlockX(), (int) Math.floor(next.getY()), next.getBlockZ()).isPassable()) {
                        Location at = next.toLocation(w);
                        w.spawnParticle(Particle.ITEM, at.clone().add(0, 0.3, 0), 4, 0.15, 0.1, 0.15, 0.06, ICE_BALL_ITEM);
                        if (random.nextInt(5) == 0) w.playSound(at, Sound.ENTITY_ICE_BALL_BREAK, 0.6f, 0.9f + random.nextFloat() * 0.4f);
                        gone = true;
                    }
                }
                if (gone || t > BURST_SPREAD_TICKS.i() + 100 || !b.d.isValid()) {
                    b.d.remove();
                    it.remove();
                    continue;
                }
                b.pos = next;
                b.d.teleport(next.toLocation(w));
            }
            return (spawned < BURST_BALLS.i() && !cells.isEmpty()) || !balls.isEmpty();
        }

        @Override
        void stop(boolean early) {
            for (Ball b : balls) b.d.remove();
            balls.clear();
        }
    }

    // =========================================================================
    // 9번 고드름 세례 (2026-12-09) — 고드름 3개씩 1초마다 3번 (+ 마법 10당 1번), 맞으면 20% + 그 자리에 얼음 → 10초 뒤 폭발 20%
    //   지속 중 선택창 9번 칸 우클릭 = 얼음을 지금 모두 터뜨림
    // =========================================================================

    private static final float ICICLE_SCALE = 0.8f;

    private static int icicleVolleys(Player p) {
        return ICICLE_VOLLEYS.i() + (int) Math.floor(StatBridge.getMagic(p) / ICICLE_VOLLEY_PER_AP.d());
    }

    /** 시선을 위축 기준으로 deg 만큼 돌린 방향 */
    private static Vector turnYaw(Vector d, double deg) {
        return d.clone().rotateAroundY(Math.toRadians(-deg)).normalize();
    }

    private void icicleAim(Player p) {
        Vector eye = p.getEyeLocation().toVector(), d = p.getEyeLocation().getDirection().normalize();
        for (int k = -1; k <= 1; k++) {
            Vector dir = turnYaw(d, k * ICICLE_SPREAD_DEG.d());
            line(p, eye.clone().add(dir.clone().multiply(1.5)), eye.clone().add(dir.clone().multiply(12)), k == 0 ? AIM_DUST2 : AIM_DUST);
        }
    }

    private static BlockData icicleData(org.bukkit.block.data.type.Speleothem.Thickness th) {
        BlockData bd = Material.ICICLE.createBlockData();
        if (bd instanceof org.bukkit.block.data.type.Speleothem sp) {
            sp.setVerticalDirection(BlockFace.DOWN);
            sp.setThickness(th);
        }
        return bd;
    }

    private final class IcicleFx extends Fx {
        private final class Shard {
            Vector pos, dir;
            double travelled;
            BlockDisplay tip, body;
        }

        private final class Ice {
            int x, y, z;
            int boomAt;
            BlockDisplay d;
        }

        final World w;
        int volleysLeft;
        int nextVolley;
        final List<Shard> shards = new ArrayList<>();
        final List<Ice> ices = new ArrayList<>();

        IcicleFx(Player p) {
            super(p);
            w = p.getWorld();
            volleysLeft = icicleVolleys(p);
        }

        private Transformation shardTf(Vector dir, double back) {
            Quaternionf q = new Quaternionf().rotationTo(new Vector3f(0, -1, 0), new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ()));
            Vector3f center = q.transform(new Vector3f(0.5f, 0.5f, 0.5f).mul(ICICLE_SCALE));
            Vector3f tr = center.negate().sub((float) (dir.getX() * back), (float) (dir.getY() * back), (float) (dir.getZ() * back));
            return new Transformation(tr, q, new Vector3f(ICICLE_SCALE), new Quaternionf());
        }

        private BlockDisplay spawnPart(Location at, BlockData data, Transformation tf) {
            return w.spawn(at, BlockDisplay.class, d -> {
                d.setBlock(data);
                d.setPersistent(false);
                d.setTeleportDuration(1);
                d.setTransformation(tf);
            });
        }

        private void throwVolley() {
            if (!p.isOnline() || p.isDead() || !p.getWorld().equals(w)) {
                volleysLeft = 0;
                return;
            }
            Location eye = p.getEyeLocation();
            Vector d = eye.getDirection().normalize();
            for (int k = -1; k <= 1; k++) {
                Shard s = new Shard();
                s.dir = turnYaw(d, k * ICICLE_SPREAD_DEG.d());
                s.pos = eye.toVector().add(s.dir.clone().multiply(0.8));
                Location at = s.pos.toLocation(w);
                at.setYaw(0);
                at.setPitch(0);
                s.tip = spawnPart(at, icicleData(org.bukkit.block.data.type.Speleothem.Thickness.TIP), shardTf(s.dir, 0));
                s.body = spawnPart(at, icicleData(org.bukkit.block.data.type.Speleothem.Thickness.FRUSTUM), shardTf(s.dir, ICICLE_SCALE));
                shards.add(s);
            }
            w.playSound(eye, Sound.ENTITY_ICE_BALL_THROW, 1.0f, 1.4f);
            w.playSound(eye, Sound.BLOCK_ICICLE_FALL, 0.8f, 1.6f);
            p.swingMainHand();
        }

        private void placeIce(int x, int y, int z) {
            Ice ice = new Ice();
            ice.x = x;
            ice.y = y;
            ice.z = z;
            ice.boomAt = t + ICE_FUSE.i();
            Location at = new Location(w, x, y, z);
            ice.d = w.spawn(at, BlockDisplay.class, d -> {
                d.setBlock(Material.ICE.createBlockData());
                d.setPersistent(false);
                d.setTransformation(new Transformation(new Vector3f(0.02f), new Quaternionf(), new Vector3f(0.96f), new Quaternionf()));
            });
            ices.add(ice);
            w.spawnParticle(Particle.BLOCK, at.clone().add(0.5, 0.5, 0.5), 10, 0.3, 0.3, 0.3, 0, Material.ICE.createBlockData());
            w.playSound(at, Sound.BLOCK_ICICLE_LAND, 0.9f, 1.2f);
        }

        private void end(Shard s) {
            s.tip.remove();
            s.body.remove();
        }

        /** 얼음 하나 폭발 : 반지름 2.5m 안 공격력 20% (얼음마다 따로) */
        private void boom(Ice ice) {
            ice.d.remove();
            Location c = new Location(w, ice.x + 0.5, ice.y + 0.5, ice.z + 0.5);
            w.spawnParticle(Particle.BLOCK, c, 40, 0.6, 0.6, 0.6, 0, Material.ICE.createBlockData());
            w.spawnParticle(Particle.SNOWFLAKE, c, 20, 1.0, 0.8, 1.0, 0.08);
            w.playSound(c, Sound.BLOCK_GLASS_BREAK, 1.0f, 0.7f + random.nextFloat() * 0.3f);
            w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.3f, 1.7f);
            if (!p.isOnline()) return;
            for (Entity e : w.getNearbyEntities(c, ICE_BLAST_R.d() + 1, ICE_BLAST_R.d() + 1, ICE_BLAST_R.d() + 1)) {
                if (!targetable(e, p)) continue;
                LivingEntity le = (LivingEntity) e;
                if (AbilityUtil.distanceToBody(c.toVector(), le) > ICE_BLAST_R.d()) continue;
                le.setNoDamageTicks(0);
                iceHit(le, attack(p) * ICE_BLAST_DAMAGE.d(), p);
            }
        }

        /** 9번 칸 우클릭 : 지금 있는 얼음을 모두 터뜨림 */
        void detonate() {
            for (Ice ice : ices) boom(ice);
            ices.clear();
        }

        @Override
        boolean tick() {
            if (volleysLeft > 0 && t >= nextVolley) {
                throwVolley();
                volleysLeft--;
                nextVolley = t + ICICLE_GAP.i();
            }
            Iterator<Shard> it = shards.iterator();
            while (it.hasNext()) {
                Shard s = it.next();
                double step = Math.min(ICICLE_SPEED.d(), ICICLE_RANGE.d() - s.travelled);
                Location from = s.pos.toLocation(w);
                RayTraceResult blockHit = w.rayTraceBlocks(from, s.dir, step, FluidCollisionMode.NEVER, true);
                RayTraceResult entHit = w.rayTraceEntities(from, s.dir, step, 0.3, e -> e != p && targetable(e, p));
                double bd = blockHit == null ? Double.MAX_VALUE : blockHit.getHitPosition().distance(s.pos);
                double ed = entHit == null ? Double.MAX_VALUE : entHit.getHitPosition().distance(s.pos);
                if (entHit != null && ed <= bd && entHit.getHitEntity() instanceof LivingEntity le) {
                    le.setNoDamageTicks(0);
                    iceHit(le, attack(p) * ICICLE_DAMAGE.d(), p);
                    Vector hp = entHit.getHitPosition();
                    w.playSound(le.getLocation(), Sound.BLOCK_ICICLE_HIT, 1f, 1.1f);
                    placeIce(hp.getBlockX(), (int) Math.floor(hp.getY()), hp.getBlockZ());
                    end(s);
                    it.remove();
                    continue;
                }
                if (blockHit != null && blockHit.getHitBlock() != null) {
                    Block b = blockHit.getHitBlock();
                    BlockFace face = blockHit.getHitBlockFace();
                    Block at = face == null ? b : b.getRelative(face);
                    placeIce(at.getX(), at.getY(), at.getZ());
                    end(s);
                    it.remove();
                    continue;
                }
                s.pos.add(s.dir.clone().multiply(step));
                s.travelled += step;
                if (s.travelled >= ICICLE_RANGE.d() - 1e-6) {
                    w.spawnParticle(Particle.BLOCK, s.pos.toLocation(w), 6, 0.1, 0.1, 0.1, 0, Material.ICE.createBlockData());
                    end(s);
                    it.remove();
                    continue;
                }
                Location to = s.pos.toLocation(w);
                s.tip.teleport(to);
                s.body.teleport(to);
                if (t % 2 == 0) w.spawnParticle(Particle.SNOWFLAKE, to, 1, 0.05, 0.05, 0.05, 0.01);
            }
            Iterator<Ice> ii = ices.iterator();
            while (ii.hasNext()) {
                Ice ice = ii.next();
                if (t >= ice.boomAt) {
                    boom(ice);
                    ii.remove();
                } else if (ice.boomAt - t <= 40 && (ice.boomAt - t) % 10 == 0) {      // 2초 전부터 깜빡이듯 소리
                    w.playSound(new Location(w, ice.x + 0.5, ice.y + 0.5, ice.z + 0.5), Sound.BLOCK_ICICLE_STEP, 0.7f, 1.8f);
                }
            }
            return volleysLeft > 0 || !shards.isEmpty() || !ices.isEmpty();
        }

        @Override
        void stop(boolean early) {
            for (Shard s : shards) end(s);
            shards.clear();
            volleysLeft = 0;
            detonate();
        }

        @Override
        int remaining() {
            int last = -1;
            for (Ice ice : ices) last = Math.max(last, ice.boomAt - t);
            if (volleysLeft > 0) last = Math.max(last, (nextVolley - t) + (volleysLeft - 1) * ICICLE_GAP.i() + ICE_FUSE.i());
            return last;
        }
    }

    // =========================================================================
    // 정리
    // =========================================================================

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        State s = states.get(uuid);
        if (s != null) java.util.Arrays.fill(s.cdUntil, 0L);   // 능력을 새로 받으면 기술 쿨타임도 모두 초기화
    }

    /** 다시 들어오면 나가 있던 시간만큼 기술 쿨타임을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long quit = System.currentTimeMillis() - offlineMs;
        for (int i = 0; i < s.cdUntil.length; i++) if (s.cdUntil[i] > quit) s.cdUntil[i] += offlineMs;
    }

    /** 나갈 때 : 진행 중인 기술·선택창만 정리하고 기술 쿨타임은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        for (int i = 0; i < SKILLS; i++) if (s.fx[i] != null) finishFx(p, s, i, true);
        if (p != null) {
            if (s.menu != Menu.NONE) exitMenu(p, s);
            removeMod(p, Attribute.STEP_HEIGHT, stepKey);
        }
        s.stepOn = false;
        s.noFall = false;
        s.menu = Menu.NONE;
        // 💡 쿨타임은 남겨 둠 (나갔다 들어와도 그대로)
    }
}
