package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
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
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.ActionSpeed;
import org.ratta.minecraftCookieAbility.ability.AfterImage;
import org.ratta.minecraftCookieAbility.ability.ClientGlow;
import org.ratta.minecraftCookieAbility.ability.CombatStance;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.SprintDash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 107번 - 의심돼 (2026-12-26, 사용자 기획)
 *   [앉기 + F] 무장 (CombatStance, 9번 칸 = 끝, 풀고 0.5초 동안 F X). 근접 무기를 들고 있을 때만, 피해 = 그 무기 공격력.
 *       왼손 = 리볼버 (원래 왼손 아이템은 보관), 1번 칸 = 검, 2번 칸 = 관찰 (망원경).
 *   [F] 리볼버 : 즉시 명중 40m, 1 · 2 · 3타 75 · 95 · 115%. 앞 발을 쏜 뒤 0.5초 안에 다시 쏴야 다음 타 (느린 무기는 1타만 — 의도).
 *       간격 = 공격 간격의 절반 (검 0.31초). 쏘는 동안 (0.2초) 못 움직이고 살짝 뒤로 밀림. 6발, 1분 안 쓰면 저절로 참 (표시 X).
 *   [좌클릭] 총검술 : 5타 (60% × 4, 5타 125%), 0.15초 간격, 앞쪽 120도 · 내 사거리 × 1.1. 3타 · 5타를 맞히면 탄환 +1 · +2.
 *       검 간격 동안 F X, F 간격 동안 검 X. 5타 뒤 0.75초 안 F = 바로 3타째 (115%). 검을 쓰면 F 는 1타부터.
 *   [추격] F 2타 뒤 · 공용 대시 뒤 0.3초 안에 좌클릭 : 바라보는 방향으로 8m + 마법 5당 1m (초속 30m, 저지불가, 이속 무시) →
 *       가는 길 1.2m 안에 대상이 있으면 거기서 멈춰 벰, 없으면 끝에서. 사거리 × 1.2 · 125%, 후딜 0.35초.
 *       검 5타로 침 (탄환 +2, F 3타째, 다음 검은 1타부터). 쿨타임 5.5초 (cool_ab), F 2타 이상 쏠 때마다 −1초, 5타 (추격 포함) 가 맞을 때마다 −2.5초.
 *       지나온 길에 잔상 (AfterImage, 거리마다, 0.2초)
 *   [공용 대시] 검 · F 모두 1타부터.
 *   [F 꾹 0.6초] 정밀 사격 (F 를 맞힐 때마다 +10%, 100% 일 때. 10초 충전이 없으면 0.2초마다 −1%) :
 *       0.35초 동안 피해를 안 받고 준비 → 즉시 명중 60m 200% (탄환 X). 모든 타수 0.
 *   [2번 칸, 우클릭 꾹] 관찰 : 망원경으로 한 대상을 끊기지 않고 0.3초 볼 때마다 채팅에 문구 하나 (Suspicion, 대상마다 6개, 나만 봄). 보는 동안 나만 보이는 발광.
 *       6개가 다 나온 대상에게는 이 능력의 피해 +5% × 빨간 문구 수. 때리거나 관찰한 지 1분이 지나면 초기화.
 *       6개가 다 나온 뒤 5초 안 F = 공격하기 : 그 대상에게 150% (탄환 X) + 1번 칸으로. 초기화될 때까지 대상마다 한 번. 그 밖의 좌클릭 · F 는 X
 *   [1번 칸, Q] 나만 보이는 원 (반지름 3m, 최대 9m, 시선을 따라감) → 한 번 더 Q = 그곳으로 도약, 150% 광역 + 영역 (6초).
 *       영역 안의 모든 대상 (나 빼고) 은 안에 있는 동안만 행동속도 −30% 고정 (이동 · 점프력 · 공격속도 · 쿨타임, ActionSpeed).
 *       쿨타임 120초 (cool_ac), 피해를 줄 때마다 −5초 (1초에 한 번), 리볼버가 저절로 장전되면 초기화. 다른 칸 = 취소
 *   [3번 칸, 좌클릭] 추격만 따로 : 같은 거리 · 속도로 돌진, 공격 X, 대상에게 안 멈춤 (지나감), 쿨타임 9초 (같은 cool_ab), 끝나면 1번 칸으로. F 는 X
 *   (관찰) 능력 설명에는 일부러 자세히 안 적음 (사용자 : "뭔지 모르게 하기 위함")
 *
 * F 꾹 = 서버에는 누름 · 뗌이 안 오고 키 반복 때문에 F 신호가 이어서 옴 → 2틱 안에 이어지는 신호 = 꾹 누르는 중 (사격 X)
 */
public class Ability107_Suspicious extends CombatStance {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val REARM_MS = Patch.ofInt(107, "sit F", "rearm_ms", 500, "무장을 풀고 이 동안 F X");
    private static final Patch.Val GUN_RATIO = Patch.ofList(107, "F gun", "gun_ratio", new double[]{0.75, 0.95, 1.15}, "1 · 2 · 3타");
    private static final Patch.Val GUN_SWORD_MS = Patch.ofInt(107, "F gun", "gun_sword_ms", 625, "검 (1.6) 공격 간격 — 이것의 절반이 사격 간격");
    private static final Patch.Val GUN_CHAIN_MS = Patch.ofInt(107, "F gun", "gun_chain_ms", 500, "앞 발을 쏜 뒤 0.5초 안에 다시 = 다음 타");
    private static final Patch.Val GUN_RANGE = Patch.of(107, "F gun", "gun_range", 40, "사거리 — 임의로 정한 값");
    private static final Patch.Val GUN_AMMO = Patch.ofInt(107, "F gun", "gun_ammo", 6, "6발");
    private static final Patch.Val GUN_RELOAD_MS = Patch.ofInt(107, "F gun", "gun_reload_ms", 60_000, "1분 안 쓰면 꽉 참 (표시 X)");
    private static final Patch.Val GUN_LOCK_MS = Patch.ofInt(107, "F gun", "gun_lock_ms", 200, "쏜 뒤 0.2초 이동 X");
    private static final Patch.Val GUN_KICK = Patch.of(107, "F gun", "gun_kick", 0.12, "뒤로 밀리는 속도 — 임의로 정한 값");
    private static final Patch.Val SWORD_RATIO = Patch.ofList(107, "1 sword", "sword_ratio", new double[]{0.6, 0.6, 0.6, 0.6, 1.25}, "1~5타");
    private static final Patch.Val SWORD_MS = Patch.ofInt(107, "1 sword", "sword_ms", 150, "공격 간격 0.15초 (검 기준)");
    private static final Patch.Val SWORD_REACH = Patch.of(107, "1 sword", "sword_reach", 1.1, "내 사거리 × 1.1");
    private static final Patch.Val SWORD_KEEP_MS = Patch.ofInt(107, "1 sword", "sword_keep_ms", 1000, "이만큼 쉬면 1타부터 — 임의로 정한 값");
    private static final Patch.Val FAN_HALF_DEG = Patch.of(107, "1 sword", "fan_half_deg", 60, "부채꼴 120도 — 임의로 정한 값");
    private static final Patch.Val AMMO_3 = Patch.ofInt(107, "1 sword", "ammo_3", 1, "3타 적중 = 탄환 +1");
    private static final Patch.Val AMMO_5 = Patch.ofInt(107, "1 sword", "ammo_5", 2, "5타 (추격 포함) 적중 = 탄환 +2");
    private static final Patch.Val FINISH_MS = Patch.ofInt(107, "1 sword", "finish_ms", 750, "5타 뒤 0.75초 안 F = 3타째");
    private static final Patch.Val CHASE_WINDOW_MS = Patch.ofInt(107, "1 chase", "chase_window_ms", 300, "F 2타 · 대시 뒤 0.3초 안 좌클릭");
    private static final Patch.Val CHASE_COOLDOWN = Patch.of(107, "1 chase", "chase_cooldown", 5.5, "추격 쿨타임 (cool_ab)");
    private static final Patch.Val CHASE_CUT_GUN = Patch.of(107, "1 chase", "chase_cut_gun", 1, "F 2타 이상 = −1초");
    private static final Patch.Val CHASE_CUT_HIT = Patch.of(107, "1 chase", "chase_cut_hit", 2.5, "5타 (추격 포함) 적중 = −2.5초");
    private static final Patch.Val CHASE_BASE = Patch.of(107, "1 chase", "chase_base", 8, "8m");
    private static final Patch.Val CHASE_AP = Patch.of(107, "1 chase", "chase_ap", 5, "+ 마법 5당 1m");
    private static final Patch.Val CHASE_SPEED = Patch.of(107, "1 chase", "chase_speed", 1.5, "블록/틱 (초속 30m)");
    private static final Patch.Val CHASE_DETECT = Patch.of(107, "1 chase", "chase_detect", 1.2, "이 안에 대상이 있으면 멈춰서 벰");
    private static final Patch.Val CHASE_RATIO = Patch.of(107, "1 chase", "chase_ratio", 1.25, "공격력 125%");
    private static final Patch.Val CHASE_REACH = Patch.of(107, "1 chase", "chase_reach", 1.2, "내 사거리 × 1.2");
    private static final Patch.Val CHASE_AFTER_MS = Patch.ofInt(107, "1 chase", "chase_after_ms", 350, "후딜 0.35초 (검 기준)");
    private static final Patch.Val MANUAL_COOLDOWN = Patch.of(107, "3 chase", "manual_cooldown", 9, "3번 칸으로 쓴 추격의 쿨타임 (cool_ab)");
    private static final Patch.Val LEAP_RANGE = Patch.of(107, "1 Q", "leap_range", 9, "영역을 만들 수 있는 최대 거리");
    private static final Patch.Val LEAP_RADIUS = Patch.of(107, "1 Q", "leap_radius", 3, "반지름 3m");
    private static final Patch.Val LEAP_RATIO = Patch.of(107, "1 Q", "leap_ratio", 1.5, "공격력 150%");
    private static final Patch.Val LEAP_COOLDOWN = Patch.of(107, "1 Q", "leap_cooldown", 120, "쿨타임 (cool_ac)");
    private static final Patch.Val LEAP_CUT = Patch.of(107, "1 Q", "leap_cut", 5, "피해를 줄 때마다 −5초");
    private static final Patch.Val LEAP_CUT_MS = Patch.ofInt(107, "1 Q", "leap_cut_ms", 1000, "감소는 1초에 한 번");
    private static final Patch.Val ZONE_MS = Patch.ofInt(107, "1 Q", "zone_ms", 6000, "영역이 남는 시간 — 임의로 정한 값");
    private static final Patch.Val ZONE_SPEED = Patch.of(107, "1 Q", "zone_speed", 0.7, "영역 안 행동속도 (0.7 = −30%)");
    private static final Patch.Val IMAGE_GAP = Patch.of(107, "1 chase", "image_gap", 1.5, "잔상 간격 (m) — 임의로 정한 값");
    private static final Patch.Val IMAGE_TICKS = Patch.ofInt(107, "1 chase", "image_ticks", 4, "잔상 0.2초");
    private static final Patch.Val SNIPE_GAIN = Patch.of(107, "F hold", "snipe_gain", 10, "F 적중 = +10%");
    private static final Patch.Val SNIPE_KEEP_MS = Patch.ofInt(107, "F hold", "snipe_keep_ms", 10_000, "10초 충전이 없으면 줄기 시작");
    private static final Patch.Val SNIPE_DECAY_MS = Patch.ofInt(107, "F hold", "snipe_decay_ms", 200, "0.2초마다 1% 감소");
    private static final Patch.Val SNIPE_HOLD_MS = Patch.ofInt(107, "F hold", "snipe_hold_ms", 600, "0.6초 꾹");
    private static final Patch.Val SNIPE_WIND_MS = Patch.ofInt(107, "F hold", "snipe_wind_ms", 350, "선딜 0.35초 (그동안 피해 X)");
    private static final Patch.Val SNIPE_RATIO = Patch.of(107, "F hold", "snipe_ratio", 2.0, "공격력 200%");
    private static final Patch.Val SNIPE_RANGE = Patch.of(107, "F hold", "snipe_range", 60, "사거리 — 임의로 정한 값");
    private static final Patch.Val WATCH_TICKS = Patch.ofInt(107, "2 watch", "watch_ticks", 6, "0.3초 볼 때마다 문구 하나");
    private static final Patch.Val WATCH_LINES = Patch.ofInt(107, "2 watch", "watch_lines", 6, "대상마다 6개");
    private static final Patch.Val WATCH_RANGE = Patch.of(107, "2 watch", "watch_range", 60, "관찰 거리 — 임의로 정한 값");
    private static final Patch.Val WATCH_BONUS = Patch.of(107, "2 watch", "watch_bonus", 0.05, "빨간 문구 하나당 피해 +5%");
    private static final Patch.Val WATCH_KEEP_MS = Patch.ofInt(107, "2 watch", "watch_keep_ms", 60_000, "때리거나 관찰한 지 1분 = 초기화");
    private static final Patch.Val WATCH_AGAIN_MS = Patch.ofInt(107, "2 watch", "watch_again_ms", 1000, "이만큼 안 보다가 다시 보면 채팅에 정리 — 임의로 정한 값");
    private static final Patch.Val WATCH_NEAR = Patch.of(107, "2 watch", "watch_near", 10, "단독행동 · 화목함 을 보는 거리 — 임의로 정한 값");
    private static final Patch.Val STRIKE_MS = Patch.ofInt(107, "2 F", "strike_ms", 5000, "6개가 나온 뒤 5초 안 F");
    private static final Patch.Val STRIKE_RATIO = Patch.of(107, "2 F", "strike_ratio", 1.5, "공격력 150%");
    // ===== 여기까지 =====
    private static final int REPEAT_TICKS = 2;               // F 신호가 이 안에 이어서 오면 꾹 누르는 것
    private static final int REPEAT_MIN = 3;                 // 이만큼 이어져야 꾹으로 인정
    private static final long FIRST_REPEAT_MS = 1100;        // 누른 뒤 첫 반복 신호까지 걸릴 수 있는 시간 (윈도우 최대 1초)
    private static final long BUFFER_MS = 150;               // 간격이 끝나기 직전 입력은 기억했다가 나감 — 임의로 정한 값
    private static final long FLASH_MS = 800;                // 추격 쿨타임이 줄었을 때 보라색 → 원래 색
    private static final double GUN_SCALE = 0.75;
    private static final int OFF_SLOT = 40, WATCH_SLOT = 1, CHASE_SLOT = 2;
    private static final String LOCK = "suspicious_gun", CHASE = "suspicious_chase", LEAP = "suspicious_leap";
    private static final TextColor VIOLET = TextColor.color(0xA98BFF), DEEP = TextColor.color(0x8A1CFF), IDLE = TextColor.color(0xAAAAAA);
    private static final Particle.DustTransition SLASH = new Particle.DustTransition(Color.fromRGB(0xF1E9FF), Color.fromRGB(0x6A35E0), 1.1f);
    private static final Particle.DustOptions BULLET = new Particle.DustOptions(Color.fromRGB(0xB79BFF), 0.6f);
    private static final Particle.DustOptions BEAM = new Particle.DustOptions(Color.fromRGB(0x8A4DFF), 1.3f);
    private static final double[] ROLL = {-25, 25, 0, 155, -40};      // 타마다 베는 기울기 (도) — 임의로 정한 값

    private static final class Chase {
        Vector dir;
        double left;
        boolean manual;                  // 3번 칸 : 공격 X, 대상에게 안 멈춤
        int wait = -1;                   // 다 간 뒤 내 위치가 서버에 도착하길 기다리는 틱 (핑)
        AfterImage trail;
    }

    /** 대상 하나를 관찰한 기록 */
    private static final class Mark {
        final List<Suspicion.Line> lines = new ArrayList<>();
        final boolean loot, creative;    // creative = 노란 문구만
        long last;                       // 마지막으로 관찰하거나 때린 시각
        long looked;                     // 마지막으로 바라본 시각
        long strikeUntil;                // 공격하기를 쓸 수 있는 시각까지 (0 = 없음 · 씀)

        Mark(boolean loot, boolean creative) {
            this.loot = loot;
            this.creative = creative;
        }

        int reds() {
            int n = 0;
            for (Suspicion.Line l : lines) if (l.red()) n++;
            return n;
        }
    }

    /** Q 로 도약하는 중 */
    private static final class Leap {
        Location to;
        Vector from, way;
        double height;
        int t, ticks, wait;

        Vector at(int i) {
            double s = i / (double) ticks;
            return from.clone().add(way.clone().multiply(s)).setY(from.getY() + way.getY() * s + height * 4 * s * (1 - s));
        }
    }

    private static final class Extra {
        double reach = 3;                // 무장 직전 엔티티 사거리
        boolean offSaved;
        ItemStack off;                   // 보관한 왼손
        CubeModel.Instance gunModel;
        long exitAt;
        // F
        int gunCount;                    // 마지막으로 쏜 타 (0 = 없음)
        long lastGun, nextGun, gun2At, finishUntil, lockUntil, kickAt;
        long queueGun;                   // 기억해 둔 입력 시각 (0 = 없음)
        int lastSignalTick = -1000;
        long signalAt, prevSignalAt;     // 마지막 · 그 앞 F 신호
        int repeats;
        long holdStart;
        boolean holdDone;
        boolean fresh;                   // 막 무장함 (그 F 를 꾹 누르고 있을 수 있음)
        long deferAt;                    // 꾹인지 볼 동안 미룬 사격 (0 = 없음)
        int deferTick;
        final AbilityUtil.Infinity infinity = new AbilityUtil.Infinity();
        // 검
        int swordCount;
        long lastSword, nextSword, queueSword;
        // 추격
        Chase chase;
        long dashAt;
        boolean wasDash;
        long flashAt;
        // 정밀 사격
        double charge;
        long lastCharge;
        long snipeAt;                    // 0 = 안 쓰는 중, 쏠 시각
        // Q
        boolean aiming;
        Location aimAt;                  // null = 도약할 수 없는 곳
        Leap leap;
        int dropTick = -1000, lastQTick = -1000;
        long lastQAt, leapCutAt;
        int leapWaitTick;                // 두 번째 Q 가 꾹 누른 것인지 볼 동안 (0 = 없음)
        // 관찰
        final Map<UUID, Mark> marks = new HashMap<>();
        LivingEntity watch;              // 지금 바라보는 대상
        int watchTicks;                  // 끊기지 않고 본 틱 (문구가 나오면 0)
        Location watchFrom;              // 이번 0.3초를 시작할 때 대상 위치
        boolean sawAttack;
        UUID strikeTarget;
    }

    private final NamespacedKey offKey, offMark;
    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Weapon> weapons;
    private final Weapon gun;

    public Ability107_Suspicious(MinecraftCookieAbility plugin) {
        super(plugin, "suspicious");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        offKey = new NamespacedKey(plugin, "suspicious_offhand");
        offMark = new NamespacedKey(plugin, "suspicious_offhand_saved");
        // 막대기 + 검 모양 : 진짜 검이면 공격속도가 손에 든 것 때문에 두 번 계산됨 (92 와 같은 방식)
        weapons = List.of(new Weapon(0, "총검술", VIOLET, Material.STICK, false, null, new Vector3f(), 1f, new Quaternionf(), 0.55, 0.4, 0.45, false, 0, 0),
                new Weapon(WATCH_SLOT, "관찰", VIOLET, Material.SPYGLASS, false, null, new Vector3f(), 1f, new Quaternionf(), 0.55, 0.4, 0.45, false, 0, 0),
                new Weapon(CHASE_SLOT, "추격", VIOLET, Material.STICK, false, null, new Vector3f(), 1f, new Quaternionf(), 0.55, 0.4, 0.45, false, 0, 0));
        gun = new Weapon(OFF_SLOT, "리볼버", VIOLET, Material.IRON_NUGGET, false, CubeModel.load(plugin, "models/violet_revolver.txt"),
                new Vector3f(3.5f, 0, 0), (float) GUN_SCALE, CubeModel.X_TO_Z, 0.5, -0.38, 0.34, false, 0, 0);
    }

    @Override
    public int id() {
        return 107;
    }

    @Override
    public String name() {
        return "의심돼";
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return GUN_AMMO.i();
    }

    @Override
    protected NamespacedKey itemModel(Weapon w) {
        if (w.slot() == 0) return NamespacedKey.minecraft("netherite_sword");
        if (w.slot() == CHASE_SLOT) return NamespacedKey.minecraft("wind_charge");
        return w.slot() == WATCH_SLOT ? NamespacedKey.minecraft("spyglass") : null;
    }

    /** 2번 칸 = 진짜 망원경 */
    @Override
    protected boolean vanillaUse(Weapon w) {
        return w.slot() == WATCH_SLOT;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        if (inStance(p) && watchSlot(p)) return false;                               // 취소하지 않음 = 망원경을 실제로 씀
        return super.onRightClick(p, m);
    }

    private static boolean chaseSlot(Player p) {
        return p.getInventory().getHeldItemSlot() == CHASE_SLOT;
    }

    private static boolean watchSlot(Player p) {
        return p.getInventory().getHeldItemSlot() == WATCH_SLOT;
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    @Override
    protected boolean hideSwing(Player p) {
        return false;
    }

    /** Q 재장전 없음 (1분 안 쓰면 저절로) */
    @Override
    protected void startReload(Player p, Data d) {
    }

    private Extra extra(Player p) {
        return extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
    }

    private AbilityManager m() {
        return plugin.getAbilityManager();
    }

    private static boolean melee(ItemStack it) {
        if (it == null) return false;
        if (AbilityUtil.isMeleeWeapon(it)) return true;
        Material t = it.getType();
        return t == Material.MACE || t == Material.TRIDENT || t.name().endsWith("_SPEAR");
    }

    // =========================================================================
    // 무장 · 왼손 보관
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        Extra x = extra(p);
        if (inStance(p)) {
            signal(p, data(p), x);
            return true;
        }
        if (System.currentTimeMillis() - x.exitAt < REARM_MS.l()) return true;      // 막 풀었을 때 실수로 누른 F (손 바꾸기도 X)
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (!melee(p.getInventory().getItemInMainHand())) {
            m.flashError(p, "근접 무기를 들고 쓸 수 있습니다");
            return true;
        }
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        x.reach = reach == null ? 3 : reach.getValue();                              // 무장하면 0 이 되므로 먼저
        super.onSwapHand(p, m);
        if (!inStance(p)) return true;
        takeOffhand(p, x);
        resetCounts(x);
        x.lastSignalTick = Bukkit.getCurrentTick();                                  // 무장할 때 누른 F 를 꾹 누르고 있어도 안 쏘게
        x.signalAt = x.prevSignalAt = System.currentTimeMillis();
        x.repeats = 0;
        x.holdDone = true;
        x.fresh = true;
        if (data(p).ammo >= maxAmmo(p)) x.infinity.start(p);
        return true;
    }

    private void takeOffhand(Player p, Extra x) {
        PlayerInventory inv = p.getInventory();
        ItemStack off = inv.getItemInOffHand();
        PersistentDataContainer pdc = p.getPersistentDataContainer();                // 서버가 갑자기 꺼져도 돌려받게
        x.off = off.getType().isAir() ? null : off.clone();
        x.offSaved = true;
        if (x.off != null) pdc.set(offKey, PersistentDataType.BYTE_ARRAY, x.off.serializeAsBytes());
        else pdc.remove(offKey);
        pdc.set(offMark, PersistentDataType.BYTE, (byte) 1);
        ItemStack it = weaponItem(gun);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("리볼버", VIOLET).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        it.setItemMeta(meta);
        inv.setItemInOffHand(it);
    }

    private void giveOffhand(Player p, Extra x) {
        if (!x.offSaved) return;
        x.offSaved = false;
        PlayerInventory inv = p.getInventory();
        if (isWeaponItem(inv.getItemInOffHand())) inv.setItemInOffHand(null);
        if (x.off != null) {
            if (inv.getItemInOffHand().getType().isAir()) inv.setItemInOffHand(x.off);
            else HotbarStash.giveOrDrop(p, x.off);
        }
        x.off = null;
        clearOffPdc(p);
    }

    private void clearOffPdc(Player p) {
        p.getPersistentDataContainer().remove(offKey);
        p.getPersistentDataContainer().remove(offMark);
    }

    /** 서버가 갑자기 꺼졌던 경우 */
    @EventHandler
    public void onJoinOffhand(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(offMark, PersistentDataType.BYTE)) return;
        Extra x = extra(p);
        byte[] bytes = pdc.get(offKey, PersistentDataType.BYTE_ARRAY);
        x.off = bytes == null ? null : ItemStack.deserializeBytes(bytes);
        x.offSaved = true;
        giveOffhand(p, x);
    }

    /** 죽을 때 : 리볼버 대신 보관한 왼손 아이템 (CombatStance 의 정리보다 먼저) */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDeathOffhand(PlayerDeathEvent event) {
        Player p = event.getEntity();
        Extra x = extras.get(p.getUniqueId());
        if (x == null || !x.offSaved) return;
        if (event.getKeepInventory()) {
            giveOffhand(p, x);
            return;
        }
        x.offSaved = false;
        event.getDrops().removeIf(this::isWeaponItem);
        p.getInventory().setItemInOffHand(null);
        if (x.off != null) event.getDrops().add(x.off);
        x.off = null;
        clearOffPdc(p);
    }

    /** 창을 연 채 F 로 리볼버를 옮기는 것 막기 */
    @EventHandler(ignoreCancelled = true)
    public void onOffhandClick(InventoryClickEvent event) {
        if (event.getClick() == ClickType.SWAP_OFFHAND && event.getWhoClicked() instanceof Player p && inStance(p)) event.setCancelled(true);
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extra(p);
        x.exitAt = System.currentTimeMillis();
        endChase(p, x);
        endLeap(p, x);
        x.aiming = false;
        x.leapWaitTick = 0;
        stopWatch(p, x);
        x.strikeTarget = null;
        x.snipeAt = 0;
        x.lockUntil = 0;
        PlayerSpeed.clear(p, LOCK);
        resetCounts(x);
        removeGun(x);
        giveOffhand(p, x);
    }

    private static void resetCounts(Extra x) {
        x.gunCount = 0;
        x.swordCount = 0;
        x.gun2At = 0;
        x.finishUntil = 0;
        x.queueGun = 0;
        x.queueSword = 0;
        x.deferAt = 0;
    }

    // =========================================================================
    // F 신호 : 톡 = 사격, 꾹 = 정밀 사격
    // =========================================================================

    private void signal(Player p, Data d, Extra x) {
        long now = System.currentTimeMillis();
        int tick = Bukkit.getCurrentTick();
        long gap = now - x.signalAt;
        boolean repeat = tick - x.lastSignalTick <= REPEAT_TICKS;
        long before = x.prevSignalAt;
        x.lastSignalTick = tick;
        x.prevSignalAt = x.signalAt;
        x.signalAt = now;
        if (watchSlot(p) || chaseSlot(p)) {                                           // 2번 칸 : 공격하기만, 3번 칸 : X. 꾹 누른 채 1번 칸으로 가도 안 쏘게
            x.repeats = 0;
            x.holdDone = true;
            x.fresh = true;
            if (!repeat && watchSlot(p)) strike(p, d, x, now);
            return;
        }
        if (repeat) {
            if (x.repeats++ == 0) {
                // 누름 → (0.25~1초) → 첫 반복 → 지금. 누른 때 = 첫 반복의 앞 신호
                long first = x.prevSignalAt;
                x.holdStart = first - before <= FIRST_REPEAT_MS ? before : first;
            }
            x.deferAt = 0;                                                            // 미룬 것은 누름이 아니라 첫 반복이었음
            if (!x.holdDone && x.repeats >= REPEAT_MIN && now - x.holdStart >= SNIPE_HOLD_MS.l() && charge(x, now) >= 100 && x.chase == null && x.leap == null && x.snipeAt == 0) {
                x.holdDone = true;
                startSnipe(p, d, x, now);
            }
            return;
        }
        x.repeats = 0;
        boolean fresh = x.fresh;
        x.fresh = false;
        if ((fresh || charge(x, now) >= 100) && gap <= FIRST_REPEAT_MS) {             // 막 무장했거나 정밀 사격을 쓸 수 있을 때만 : 꾹의 첫 반복일 수 있어 0.1초 확인
            x.deferAt = now;
            x.deferTick = tick;
            return;
        }
        x.holdDone = false;
        pressGun(p, d, x, now);
    }

    private void pressGun(Player p, Data d, Extra x, long at) {
        long now = System.currentTimeMillis();
        if (x.snipeAt != 0 || x.leap != null) return;
        long ready = Math.max(x.nextGun, x.nextSword);
        if (x.chase != null || now < ready) {
            if (x.chase == null && ready - now <= BUFFER_MS) x.queueGun = at;
            return;
        }
        shoot(p, d, x, at);
    }

    // =========================================================================
    // 리볼버
    // =========================================================================

    private void shoot(Player p, Data d, Extra x, long at) {
        x.queueGun = 0;
        long now = System.currentTimeMillis();
        if (d.ammo <= 0) {
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.7f, 1.7f);
            return;
        }
        markAction(d);
        int stage;
        if (now <= x.finishUntil) stage = 3;                                          // 검 5타 · 추격 뒤
        else stage = x.gunCount > 0 && x.gunCount < 3 && at - x.lastGun < GUN_CHAIN_MS.l() ? x.gunCount + 1 : 1;
        x.finishUntil = 0;
        x.gunCount = stage;
        x.gun2At = stage == 2 ? now : 0;
        d.ammo--;
        x.lastGun = now;
        x.nextGun = now + AbilityUtil.attackInterval(p, GUN_SWORD_MS.l()) / 2;
        AbilityUtil.useWear(p, null);
        if (stage >= 2) cutChase(p, x, CHASE_CUT_GUN.d());

        boolean hit = ray(p, GUN_RATIO.d(stage - 1), GUN_RANGE.d(), BULLET, 0.7);
        if (hit) {
            x.charge = Math.min(100, charge(x, now) + SNIPE_GAIN.d());
            x.lastCharge = now;
            if (x.charge >= 100) p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.6f);
        }
        if (d.ammo == 0) d.ammo += x.infinity.refund(p, maxAmmo(p));                  // 무한 : 저절로 꽉 찰 때까지 한 번

        Location at0 = muzzle(p, gun, 0.6);
        World w = p.getWorld();
        w.playSound(at0, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 0.9f, 1.1f + 0.15f * stage);
        w.playSound(at0, Sound.ENTITY_GENERIC_EXPLODE, 0.35f, 1.9f);
        w.spawnParticle(Particle.SMOKE, at0, 4, 0.03, 0.03, 0.03, 0.02);
        x.kickAt = now;
        freeze(p, x, now + GUN_LOCK_MS.l());
        Vector back = AbilityUtil.horizontalForward(p).multiply(-GUN_KICK.d());
        p.setVelocity(back.setY(Math.min(0, p.getVelocity().getY())));
    }

    /** 이동 X (until 까지) */
    private static void freeze(Player p, Extra x, long until) {
        x.lockUntil = Math.max(x.lockUntil, until);
        if (!PlayerSpeed.has(p, LOCK)) PlayerSpeed.lock(p, LOCK);
    }

    /** 즉시 명중. 맞힌 대상이 있으면 true */
    private boolean ray(Player p, double ratio, double range, Particle.DustOptions dust, double step) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        double far = WaterShot.clip(w, eye.toVector(), dir, range);
        RayTraceResult r = w.rayTrace(eye, dir, far, FluidCollisionMode.NEVER, true, 0.15, e -> AbilityUtil.canHit(p, e));
        Vector end = r != null ? r.getHitPosition() : eye.toVector().add(dir.clone().multiply(far));
        boolean hit = false;
        double dmg = atk(p) * ratio;
        if (r != null && r.getHitEntity() instanceof LivingEntity le) {
            hit = true;
            damage(p, le, dmg);
            AbilityUtil.hitscanPierce(p, eye, dir, far, 0.15, le, (e, dist, mult) -> {
                damage(p, e, dmg * mult);
                w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 6, 0.2, 0.2, 0.2, 0.15);
            });
            w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 10, 0.15, 0.15, 0.15, 0.2);
        } else if (r != null && r.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 6, 0.05, 0.05, 0.05, 0, r.getHitBlock().getBlockData());
        }
        Vector from = muzzle(p, gun, 0.6).toVector(), seg = end.clone().subtract(from);
        double len = seg.length();
        for (double t = 0.3; t < len; t += step) {
            Vector q = from.clone().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, dust);
        }
        return hit;
    }

    private void damage(Player p, LivingEntity e, double amount) {
        double total = amount * watched(p, e);
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, total, p, AbilityUtil.Kind.HITSCAN);
    }

    // =========================================================================
    // 총검술 · 추격
    // =========================================================================

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        if (x.chase != null || x.leap != null || x.snipeAt != 0 || Root.isDisarmed(p)) return;
        if (Bukkit.getCurrentTick() - x.dropTick <= 1) return;                       // Q 를 누를 때 같이 오는 팔 휘두름
        if (slot == CHASE_SLOT) {
            manualChase(p, d, x);
            return;
        }
        if (slot != 0) return;
        press(p, d, x, System.currentTimeMillis());
    }

    /** 좌클릭 (at = 누른 시각) */
    private void press(Player p, Data d, Extra x, long at) {
        long now = System.currentTimeMillis();
        x.queueSword = 0;
        boolean chance = at - x.gun2At <= CHASE_WINDOW_MS.l() || at - x.dashAt <= CHASE_WINDOW_MS.l();
        if (chance && m().isReady(p, Cool.AB) && now >= x.nextSword && !Root.isRooted(p) && !Root.isStaggered(p)) {
            if (SprintDash.isGhost(p)) {                                              // 대시가 끝난 바로 뒤에 이어서 (서로 밀지 않게)
                x.queueSword = at;
                return;
            }
            startChase(p, d, x, false);
            return;
        }
        long ready = Math.max(x.nextSword, x.nextGun);
        if (now < ready) {
            if (ready - now <= BUFFER_MS) x.queueSword = at;
            return;
        }
        slash(p, d, x, now);
    }

    private void slash(Player p, Data d, Extra x, long now) {
        markAction(d);
        int n = now - x.lastSword > SWORD_KEEP_MS.l() + SWORD_MS.l() ? 1 : x.swordCount % 5 + 1;
        x.swordCount = n;
        x.lastSword = now;
        x.nextSword = now + AbilityUtil.attackInterval(p, SWORD_MS.l());
        x.gunCount = 0;                                                               // 다른 공격 = F 는 1타부터
        x.gun2At = 0;
        double r = x.reach * SWORD_REACH.d();
        boolean hit = cut(p, r, SWORD_RATIO.d(n - 1), n == 5 ? 0.5 : 0);
        arc(p, r, ROLL[n - 1], n == 5);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, n == 5 ? 0.9f : 1.3f + n * 0.08f);
        if (hit && n == 3) gain(p, d, AMMO_3.i());
        if (n == 5) {
            if (hit) {
                gain(p, d, AMMO_5.i());
                cutChase(p, x, CHASE_CUT_HIT.d());
            }
            x.swordCount = 0;
            x.finishUntil = now + FINISH_MS.l();
        }
    }

    private void gain(Player p, Data d, int n) {
        int was = d.ammo;
        d.ammo = Math.min(maxAmmo(p), d.ammo + n);
        if (d.ammo > was) p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 0.7f, 1.8f);
    }

    /** 앞쪽 부채꼴의 모두를 벰. 하나라도 맞으면 true */
    private boolean cut(Player p, double reach, double ratio, double knock) {
        Location eye = p.getEyeLocation();
        Vector ev = eye.toVector(), look = eye.getDirection();
        double cos = Math.cos(Math.toRadians(FAN_HALF_DEG.d())), dmg = atk(p) * ratio;
        boolean hit = false;
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(eye, reach + 3)) {
            if (e == p || !AbilityUtil.canHit(p, e) || AbilityUtil.distanceToBody(ev, e) > reach) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(ev);
            boolean close = e.getBoundingBox().expand(0.4).overlaps(p.getBoundingBox());   // 몸이 붙어 있으면 각도와 상관없이
            if (!close && to.lengthSquared() > 1e-6 && to.normalize().dot(look) < cos) continue;
            if (!p.hasLineOfSight(e)) continue;
            hit = true;
            double total = dmg * watched(p, e);
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(knock, () -> AbilityUtil.abilityDamage(e, total, p));
        }
        return hit;
    }

    /** 초승달 궤적 (3틱 동안 오른쪽 → 왼쪽, 끝으로 갈수록 가늘게) */
    private void arc(Player p, double reach, double rollDeg, boolean big) {
        Location eye = p.getEyeLocation().subtract(0, 0.35, 0);
        Vector look = eye.getDirection(), right = AbilityUtil.horizontalRight(p), up = right.clone().crossProduct(look).normalize();
        double roll = Math.toRadians(rollDeg);
        Vector side = right.clone().multiply(Math.cos(roll)).add(up.multiply(Math.sin(roll)));
        World w = p.getWorld();
        int points = big ? 45 : 27, rows = big ? 4 : 2;
        double half = big ? 80 : 60;
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                for (int i = t * points / 3; i < (t + 1) * points / 3; i++) {
                    double k = i / (double) (points - 1), a = Math.toRadians(half - 2 * half * k);
                    Vector d = look.clone().multiply(Math.cos(a)).add(side.clone().multiply(Math.sin(a)));
                    double thick = Math.sin(Math.PI * Math.min(1, k * 1.15)) * (big ? 0.7 : 0.35);
                    for (int j = 0; j < rows; j++) {
                        Vector q = d.clone().multiply(reach - thick * j / rows);
                        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, eye.getX() + q.getX(), eye.getY() + q.getY(), eye.getZ() + q.getZ(), 1, 0, 0, 0, 0, SLASH);
                    }
                    if (big && i % 6 == 0) {
                        Vector q = d.clone().multiply(reach);
                        w.spawnParticle(Particle.END_ROD, eye.getX() + q.getX(), eye.getY() + q.getY(), eye.getZ() + q.getZ(), 1, 0, 0, 0, 0.02);
                    }
                }
                if (++t >= 3) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 3번 칸 좌클릭 */
    private void manualChase(Player p, Data d, Extra x) {
        x.queueSword = 0;
        if (!m().isReady(p, Cool.AB)) {
            m().coolSound(p);
            return;
        }
        if (Root.isRooted(p) || Root.isStaggered(p)) return;
        if (SprintDash.isGhost(p)) {                                                  // 대시가 끝난 바로 뒤에
            x.queueSword = System.currentTimeMillis();
            return;
        }
        startChase(p, d, x, true);
    }

    private void startChase(Player p, Data d, Extra x, boolean manual) {
        markAction(d);
        x.queueGun = 0;
        x.gun2At = 0;
        x.dashAt = 0;
        x.deferAt = 0;
        x.lockUntil = 0;
        PlayerSpeed.clear(p, LOCK);
        Chase c = new Chase();
        c.manual = manual;
        c.dir = p.getEyeLocation().getDirection().normalize();
        c.left = CHASE_BASE.d() + Math.floor(StatBridge.getMagic(p) / CHASE_AP.d());
        c.trail = new AfterImage(plugin, p, IMAGE_GAP.d(), IMAGE_TICKS.i());
        x.chase = c;
        m().setCooldown(p, Cool.AB, manual ? MANUAL_COOLDOWN.d() : CHASE_COOLDOWN.d());
        SprintDash.hold(p, CHASE);
        Unstoppable.apply(p, CHASE, Math.round(c.left / CHASE_SPEED.d() * 50) + 1000);  // 끝나면 바로 풂
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.5f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.6f, 1.7f);
        tickChase(p, d, x, c);
    }

    private void tickChase(Player p, Data d, Extra x, Chase c) {
        p.setFallDistance(0);
        c.trail.step();
        Vector mid = p.getBoundingBox().getCenter();
        p.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, mid.getX(), mid.getY(), mid.getZ(), 5, 0.25, 0.45, 0.25, 0, SLASH);
        double ahead = Math.min(CHASE_SPEED.d(), Math.max(0, c.left));
        if (!c.manual && found(p, mid, mid.clone().add(c.dir.clone().multiply(ahead)))) {
            finishChase(p, d, x);
            return;
        }
        if (c.left > 1e-6) {
            p.setVelocity(c.dir.clone().multiply(ahead));                             // 이속과 상관없이 초속 30m
            c.left -= ahead;
            if (c.left <= 1e-6) c.wait = 1 + Math.min(4, p.getPing() / 50);
            return;
        }
        p.setVelocity(new Vector());
        if (--c.wait <= 0) finishChase(p, d, x);
    }

    /** 이번에 지나갈 길 1.2m 안에 벨 대상이 있는지 */
    private static boolean found(Player p, Vector a, Vector b) {
        double r = CHASE_DETECT.d();
        Location at = a.clone().midpoint(b).toLocation(p.getWorld());
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(at, a.distance(b) / 2 + r + 2)) {
            if (e != p && AbilityUtil.canHit(p, e) && AbilityUtil.distanceToSegment(a, b, e) <= r && p.hasLineOfSight(e)) return true;
        }
        return false;
    }

    private void finishChase(Player p, Data d, Extra x) {
        boolean manual = x.chase.manual;
        endChase(p, x);
        if (manual) {                                                                 // 베지 않고 1번 칸으로
            p.getInventory().setHeldItemSlot(0);
            return;
        }
        long now = System.currentTimeMillis();
        double r = x.reach * CHASE_REACH.d();
        boolean hit = cut(p, r, CHASE_RATIO.d(), 0.5);
        arc(p, r, ROLL[4], true);
        p.swingMainHand();
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
        w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.8f, 1.4f);
        x.lastSword = now;
        x.nextSword = now + AbilityUtil.attackInterval(p, CHASE_AFTER_MS.l());
        x.swordCount = 0;                                                             // 추격 = 5타 → 다음은 1타부터
        x.gunCount = 0;
        x.finishUntil = now + FINISH_MS.l();
        if (hit) {
            gain(p, d, AMMO_5.i());
            cutChase(p, x, CHASE_CUT_HIT.d());
        }
    }

    private static void endChase(Player p, Extra x) {
        if (x.chase == null) return;
        x.chase = null;
        SprintDash.release(p, CHASE);
        Unstoppable.release(p, CHASE);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
    }

    /** 추격 쿨타임 줄이기 + 글자가 잠깐 진한 보라색 */
    private void cutChase(Player p, Extra x, double sec) {
        double left = m().get(p, Cool.AB);
        if (left <= 0) return;
        m().set(p, Cool.AB, Math.max(0, left - sec));
        x.flashAt = System.currentTimeMillis();
    }

    // =========================================================================
    // Q : 영역 지정 → 도약
    // =========================================================================

    private record Zone(UUID owner, Location at, Map<UUID, LivingEntity> in, String source) {
        void end() {
            for (LivingEntity e : in.values()) ActionSpeed.clear(e, source);
            in.clear();
        }
    }

    private final Set<Zone> zones = new HashSet<>();

    @Override
    protected void onDropKey(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        int tick = Bukkit.getCurrentTick();
        boolean repeat = tick - x.lastQTick <= REPEAT_TICKS;
        long gap = now - x.lastQAt;
        x.dropTick = x.lastQTick = tick;
        x.lastQAt = now;
        if (repeat) {
            x.leapWaitTick = 0;                                                       // 꾹 누르는 중 = 두 번째 누름이 아님
            return;
        }
        if (p.getInventory().getHeldItemSlot() != 0 || x.chase != null || x.leap != null || x.snipeAt != 0) return;
        if (AbilityUtil.isSilenced(p) || Root.isDisarmed(p)) return;
        if (x.aiming) {
            if (gap <= FIRST_REPEAT_MS) x.leapWaitTick = tick;                         // 0.1초 확인 (꾹 누르면 서버에는 여러 번 누른 것처럼 옴)
            else startLeap(p, d, x);
            return;
        }
        if (!m().isReady(p, Cool.AC)) {
            m().coolSound(p);
            return;
        }
        x.aiming = true;
        x.aimAt = aimPoint(p);
        p.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 0.8f);
    }

    private void tickAim(Player p, Extra x, int tick) {
        if (!x.aiming) return;
        if (p.getInventory().getHeldItemSlot() != 0) {
            x.aiming = false;
            x.leapWaitTick = 0;
            return;
        }
        x.aimAt = aimPoint(p);
        if (x.leapWaitTick != 0 && tick - x.leapWaitTick > REPEAT_TICKS) {
            x.leapWaitTick = 0;
            startLeap(p, data(p), x);
            return;
        }
        if (x.aimAt == null || tick % 2 != 0) return;
        for (int i = 0; i < 40; i++) {                                                // 나만 보임
            double a = Math.PI * 2 * i / 40;
            p.spawnParticle(Particle.DUST, x.aimAt.getX() + Math.cos(a) * LEAP_RADIUS.d(), x.aimAt.getY() + 0.12,
                    x.aimAt.getZ() + Math.sin(a) * LEAP_RADIUS.d(), 1, 0, 0, 0, 0, BEAM);
        }
    }

    /** 바라보는 곳 (최대 9m) 아래 바닥. 내 몸이 못 들어가면 null */
    private static Location aimPoint(Player p) {
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        RayTraceResult r = w.rayTraceBlocks(eye, dir, LEAP_RANGE.d(), FluidCollisionMode.NEVER, true);
        Vector at = r == null ? eye.toVector().add(dir.multiply(LEAP_RANGE.d())) : r.getHitPosition();
        if (r != null && r.getHitBlockFace() != null) at.add(r.getHitBlockFace().getDirection().multiply(r.getHitBlockFace() == BlockFace.UP ? 0.1 : 0.4));
        RayTraceResult floor = w.rayTraceBlocks(at.toLocation(w), new Vector(0, -1, 0), 12, FluidCollisionMode.NEVER, true);
        if (floor == null) return null;
        Location to = floor.getHitPosition().toLocation(w);
        Vector move = to.toVector().subtract(p.getLocation().toVector()).add(new Vector(0, 0.05, 0));
        return AbilityUtil.canFit(w, p.getBoundingBox(), move) ? to : null;
    }

    private void startLeap(Player p, Data d, Extra x) {
        if (x.chase != null || x.leap != null || x.snipeAt != 0) return;
        if (x.aimAt == null || Root.isRooted(p) || Root.isStaggered(p) || SprintDash.isGhost(p)) {
            m().flashError(p, "지금은 도약할 수 없습니다");
            return;
        }
        markAction(d);
        x.aiming = false;
        x.queueGun = x.queueSword = x.deferAt = 0;
        x.lockUntil = 0;
        PlayerSpeed.clear(p, LOCK);
        Leap l = new Leap();
        l.to = x.aimAt;
        l.from = p.getLocation().toVector();
        l.way = l.to.toVector().subtract(l.from);
        double dist = l.way.length();
        l.ticks = (int) Math.max(6, Math.min(14, Math.round(dist * 1.2)));
        l.height = 1.2 + dist * 0.15;
        x.leap = l;
        m().setCooldown(p, Cool.AC, LEAP_COOLDOWN.d());
        SprintDash.hold(p, LEAP);
        Unstoppable.apply(p, LEAP, 2000);                                             // 내리면 바로 풂
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1f, 0.9f);              // 움직임은 tickStance 에서
    }

    private void tickLeap(Player p, Extra x, Leap l) {
        p.setFallDistance(0);
        if (l.t < l.ticks) {
            p.setVelocity(l.at(l.t + 1).subtract(l.at(l.t)));
            if (++l.t == l.ticks) l.wait = 1 + Math.min(4, p.getPing() / 50);
            Vector mid = p.getBoundingBox().getCenter();
            p.getWorld().spawnParticle(Particle.DUST_COLOR_TRANSITION, mid.getX(), mid.getY(), mid.getZ(), 5, 0.25, 0.45, 0.25, 0, SLASH);
            return;
        }
        p.setVelocity(new Vector());
        if (--l.wait <= 0) land(p, x, l);
    }

    private void land(Player p, Extra x, Leap l) {
        endLeap(p, x);
        World w = p.getWorld();
        // 벽에 걸려 못 갔으면 멈춘 자리
        Location c = l.to.getWorld() == w && l.to.distance(p.getLocation()) <= LEAP_RADIUS.d() ? l.to : p.getLocation();
        double dmg = atk(p) * LEAP_RATIO.d();
        for (LivingEntity e : w.getNearbyLivingEntities(c, LEAP_RADIUS.d() + 3, 6)) {
            if (e == p || !AbilityUtil.canHit(p, e) || !inside(c, e)) continue;
            double total = dmg * watched(p, e);
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, total, p));
        }
        AbilityUtil.useWear(p, null);
        w.playSound(c, Sound.ITEM_MACE_SMASH_GROUND, 1f, 0.9f);
        w.playSound(c, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.6f);
        w.spawnParticle(Particle.DUST_COLOR_TRANSITION, c.getX(), c.getY() + 0.3, c.getZ(), 120, LEAP_RADIUS.d() / 2, 0.2, LEAP_RADIUS.d() / 2, 0, SLASH);
        openZone(p, c.clone());
    }

    private static void endLeap(Player p, Extra x) {
        if (x.leap == null) return;
        x.leap = null;
        SprintDash.release(p, LEAP);
        Unstoppable.release(p, LEAP);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
    }

    /** 영역 (원기둥 : 바닥 아래 1m ~ 위 4m) 에 몸이 닿는지 */
    private static boolean inside(Location c, LivingEntity e) {
        BoundingBox b = e.getBoundingBox();
        double x = Math.max(b.getMinX(), Math.min(c.getX(), b.getMaxX())) - c.getX();
        double z = Math.max(b.getMinZ(), Math.min(c.getZ(), b.getMaxZ())) - c.getZ();
        double r = LEAP_RADIUS.d();
        return x * x + z * z <= r * r && b.getMaxY() >= c.getY() - 1 && b.getMinY() <= c.getY() + 4;
    }

    private void openZone(Player owner, Location at) {
        Zone zone = new Zone(owner.getUniqueId(), at, new HashMap<>(), "suspicious_zone_" + UUID.randomUUID());
        zones.add(zone);
        long until = System.currentTimeMillis() + ZONE_MS.l();
        World w = at.getWorld();
        new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                Player p = Bukkit.getPlayer(zone.owner());
                if (p == null || !owns(p) || System.currentTimeMillis() >= until || !zones.contains(zone)) {
                    zone.end();
                    zones.remove(zone);
                    cancel();
                    return;
                }
                zone.in().values().removeIf(e -> {
                    boolean stay = e.isValid() && e.getWorld() == w && AbilityUtil.canHit(p, e) && inside(at, e);
                    if (!stay) ActionSpeed.clear(e, zone.source());
                    return !stay;
                });
                for (LivingEntity e : w.getNearbyLivingEntities(at, LEAP_RADIUS.d() + 3, 6)) {
                    if (e == p || zone.in().containsKey(e.getUniqueId()) || !AbilityUtil.canHit(p, e) || !inside(at, e)) continue;
                    zone.in().put(e.getUniqueId(), e);
                    ActionSpeed.apply(e, zone.source(), ZONE_SPEED.d());
                }
                if (t++ % 4 != 0) return;
                for (int i = 0; i < 40; i++) {
                    double a = Math.PI * 2 * i / 40;
                    w.spawnParticle(Particle.DUST, at.getX() + Math.cos(a) * LEAP_RADIUS.d(), at.getY() + 0.12, at.getZ() + Math.sin(a) * LEAP_RADIUS.d(), 1, 0, 0, 0, 0, BEAM);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 피해를 줄 때마다 Q 쿨타임 −5초 (1초에 한 번) */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDealt(EntityDamageByEntityEvent event) {
        if (!(event.getDamageSource().getCausingEntity() instanceof Player p) || event.getEntity() == p) return;
        if (!(event.getEntity() instanceof LivingEntity) || event.getEntity() instanceof ArmorStand || event.getFinalDamage() <= 0 || !owns(p)) return;
        double left = m().get(p, Cool.AC);
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (left <= 0 || now - x.leapCutAt < LEAP_CUT_MS.l()) return;
        x.leapCutAt = now;
        m().set(p, Cool.AC, Math.max(0, left - LEAP_CUT.d()));
    }

    // =========================================================================
    // 정밀 사격
    // =========================================================================

    /** 지금 충전 (10초 뒤부터 0.2초마다 1% 줄어듦) */
    private static double charge(Extra x, long now) {
        long over = now - x.lastCharge - SNIPE_KEEP_MS.l();
        return over <= 0 ? x.charge : Math.max(0, x.charge - over / SNIPE_DECAY_MS.l());
    }

    private void startSnipe(Player p, Data d, Extra x, long now) {
        markAction(d);
        x.charge = 0;
        resetCounts(x);
        x.snipeAt = now + SNIPE_WIND_MS.l();
        freeze(p, x, x.snipeAt);
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 2f);
        w.playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 1f, 0.8f);
    }

    private void tickSnipe(Player p, Extra x, long now) {
        World w = p.getWorld();
        Location at = muzzle(p, gun, 0.6);
        w.spawnParticle(Particle.DUST, at, 4, 0.12, 0.12, 0.12, 0, BEAM);
        if (now < x.snipeAt) return;
        x.snipeAt = 0;
        AbilityUtil.useWear(p, null);
        ray(p, SNIPE_RATIO.d(), SNIPE_RANGE.d(), BEAM, 0.25);
        w.spawnParticle(Particle.END_ROD, at, 10, 0.05, 0.05, 0.05, 0.08);
        w.playSound(at, Sound.ENTITY_WARDEN_SONIC_BOOM, 0.5f, 1.8f);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.6f);
        x.kickAt = now;
        x.nextGun = Math.max(x.nextGun, now + AbilityUtil.attackInterval(p, GUN_SWORD_MS.l()) / 2);
        freeze(p, x, now + GUN_LOCK_MS.l());
        p.setVelocity(AbilityUtil.horizontalForward(p).multiply(-GUN_KICK.d() * 2).setY(Math.min(0, p.getVelocity().getY())));
    }

    /** 준비하는 0.35초 동안 피해 X (공허 · /kill 은 그대로) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        Extra x = extras.get(p.getUniqueId());
        if (x == null || x.snipeAt == 0) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c != EntityDamageEvent.DamageCause.VOID && c != EntityDamageEvent.DamageCause.KILL) event.setCancelled(true);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        int tick = Bukkit.getCurrentTick();
        if (d.ammo < maxAmmo(p) && now - x.lastGun >= AbilityUtil.quick(p, GUN_RELOAD_MS.l())) {     // 조용히
            d.ammo = maxAmmo(p);
            x.infinity.rearm(p);
            m().set(p, Cool.AC, 0);                                                   // 저절로 장전되면 Q 도 초기화
        }
        tickAim(p, x, tick);
        // 공용 대시 : 타수 처음부터, 끝난 뒤 0.3초까지 추격
        boolean dash = SprintDash.isGhost(p);
        if (dash) {
            if (!x.wasDash) {
                x.gunCount = x.swordCount = 0;
                x.finishUntil = 0;
            }
            x.dashAt = now;
        }
        x.wasDash = dash;
        if (x.lockUntil != 0 && now >= x.lockUntil) {
            x.lockUntil = 0;
            PlayerSpeed.clear(p, LOCK);
        }
        if (watchSlot(p)) x.queueSword = 0;
        if (watchSlot(p) || chaseSlot(p)) x.deferAt = x.queueGun = 0;
        if (x.deferAt != 0 && tick - x.deferTick > REPEAT_TICKS) {                    // 이어지는 신호가 없음 = 새로 누른 것
            long at = x.deferAt;
            x.deferAt = 0;
            x.holdDone = false;
            pressGun(p, d, x, at);
        }
        if (x.chase != null) tickChase(p, d, x, x.chase);
        else if (x.leap != null) tickLeap(p, x, x.leap);
        else if (x.snipeAt != 0) tickSnipe(p, x, now);
        else {
            long ready = Math.max(x.nextGun, x.nextSword);
            boolean blocked = AbilityUtil.isSilenced(p) || Root.isDisarmed(p);
            if (x.queueGun != 0 && now >= ready) {
                if (blocked) x.queueGun = 0;
                else shoot(p, d, x, x.queueGun);
            } else if (x.queueSword != 0 && !dash && (now >= ready || now - x.dashAt <= CHASE_WINDOW_MS.l())) {
                if (!blocked && chaseSlot(p)) manualChase(p, d, x);
                else if (blocked || p.getInventory().getHeldItemSlot() != 0) x.queueSword = 0;
                else press(p, d, x, x.queueSword);
            }
        }
        boolean scoping = watchSlot(p) && p.hasActiveItem() && p.getActiveItem().getType() == Material.SPYGLASS;
        if (scoping) {
            removeGun(x);                                                             // 망원경 화면을 가리지 않게
            tickWatch(p, x, now, tick);
        } else {
            stopWatch(p, x);
            drawGun(p, d, x, now);
        }
    }

    // =========================================================================
    // 2번 칸 : 관찰 · 공격하기
    // =========================================================================

    /** 1분이 안 지난 기록 (없으면 null) */
    private static Mark mark(Extra x, UUID id, long now) {
        Mark k = x.marks.get(id);
        if (k != null && now - k.last > WATCH_KEEP_MS.l()) {
            x.marks.remove(id);
            return null;
        }
        return k;
    }

    /** 때린 대상의 피해 배율 (6개가 다 나온 대상만) + 1분 다시 셈 */
    private double watched(Player p, LivingEntity e) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        Mark k = mark(x, e.getUniqueId(), now);
        if (k == null) return 1;
        k.last = now;
        return k.lines.size() >= WATCH_LINES.i() ? 1 + WATCH_BONUS.d() * k.reds() : 1;
    }

    private void tickWatch(Player p, Extra x, long now, int tick) {
        Location eye = p.getEyeLocation();
        RayTraceResult r = p.getWorld().rayTrace(eye, eye.getDirection(), WATCH_RANGE.d(), FluidCollisionMode.NEVER, true, 0.3,
                e -> (AbilityUtil.canHit(p, e) || e != p && creative(e) && !e.isDead() && !e.getScoreboardTags().contains(AbilityUtil.GHOST_TAG)) && p.canSee(e));
        LivingEntity e = r != null && r.getHitEntity() instanceof LivingEntity le ? le : null;
        if (e == null) {
            stopWatch(p, x);
            return;
        }
        if (x.watch != e) {
            stopWatch(p, x);
            x.watch = e;
            x.watchFrom = e.getLocation();
        }
        if (tick % 2 == 0) ClientGlow.show(p, e);
        Mark k = mark(x, e.getUniqueId(), now);
        if (k != null && k.creative != creative(e)) {                                 // 게임 모드가 바뀜 → 처음부터
            x.marks.remove(e.getUniqueId());
            k = null;
        }
        if (k != null) k.last = now;
        if (++x.watchTicks < WATCH_TICKS.i()) return;

        // 끊기지 않고 0.3초 봄
        boolean moving = Suspicion.moved(x.watchFrom, e.getLocation());
        x.watchTicks = 0;
        x.watchFrom = e.getLocation();
        boolean first = k == null;
        if (first) {
            x.marks.values().removeIf(o -> now - o.last > WATCH_KEEP_MS.l());
            k = new Mark(Suspicion.dropsLoot(p, e), creative(e));
            k.last = now;
            x.marks.put(e.getUniqueId(), k);
            p.sendMessage(header(e, ""));
        } else if (now - k.looked > WATCH_AGAIN_MS.l() + WATCH_TICKS.i() * 50L) {     // 다시 봄 → 지금까지 나온 것 정리
            p.sendMessage(header(e, " 다시 관찰 (" + k.lines.size() + "/" + WATCH_LINES.i() + ")"));
            for (Suspicion.Line l : k.lines) p.sendMessage(line(k, l));
        }
        k.looked = now;
        if (k.lines.size() >= WATCH_LINES.i()) return;
        if (k.creative) {
            if (k.lines.size() >= Suspicion.CREATIVE.size()) return;
            Suspicion.Line l = Suspicion.CREATIVE.get(k.lines.size());
            k.lines.add(l);
            p.sendMessage(line(k, l));
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 1f);
            return;
        }
        Suspicion.Line l = Suspicion.pick(k.lines, new Suspicion.Seen(p, e, moving, x.sawAttack, k.loot, WATCH_NEAR.d()));
        if (l == null) return;
        k.lines.add(l);
        p.sendMessage(line(k, l));
        p.playSound(p.getLocation(), l.red() ? Sound.BLOCK_NOTE_BLOCK_BASS : Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, l.red() ? 0.8f : 1.4f);
        if (k.lines.size() < WATCH_LINES.i()) return;
        k.strikeUntil = now + STRIKE_MS.l();
        x.strikeTarget = e.getUniqueId();
        p.sendMessage(Component.text("▶ [공격하기(F)]", DEEP));
        p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 0.8f, 0.7f);
    }

    private static Component header(LivingEntity e, String more) {
        return Component.text("[관찰] ", VIOLET).append(e.name().colorIfAbsent(NamedTextColor.GRAY)).append(Component.text(more, NamedTextColor.GRAY));
    }

    private static boolean creative(Entity e) {
        return e instanceof Player q && q.getGameMode() == GameMode.CREATIVE;
    }

    private static Component line(Mark k, Suspicion.Line l) {
        return Component.text("• " + l.text(), k.creative ? NamedTextColor.YELLOW : l.red() ? NamedTextColor.RED : NamedTextColor.WHITE);
    }

    private static void stopWatch(Player p, Extra x) {
        if (x.watch != null) ClientGlow.hide(p, x.watch);
        x.watch = null;
        x.watchTicks = 0;
        x.watchFrom = null;
        x.sawAttack = false;
    }

    /** 공격하기까지 남은 시간 (ms, 0 = 못 씀) */
    private static long strikeLeft(Extra x, long now) {
        Mark k = x.strikeTarget == null ? null : x.marks.get(x.strikeTarget);
        return k == null ? 0 : Math.max(0, k.strikeUntil - now);
    }

    private void strike(Player p, Data d, Extra x, long now) {
        if (strikeLeft(x, now) <= 0 || x.chase != null || x.leap != null || x.snipeAt != 0) return;
        World w = p.getWorld();
        if (!(Bukkit.getEntity(x.strikeTarget) instanceof LivingEntity e) || e.getWorld() != w || !AbilityUtil.canHit(p, e)
                || e.getLocation().distance(p.getLocation()) > WATCH_RANGE.d() || !p.hasLineOfSight(e)) {
            m().flashError(p, "대상이 보이지 않습니다");
            return;
        }
        markAction(d);
        x.marks.get(x.strikeTarget).strikeUntil = 0;
        x.strikeTarget = null;
        stopWatch(p, x);
        p.clearActiveItem();
        p.getInventory().setHeldItemSlot(0);
        x.nextGun = Math.max(x.nextGun, now + AbilityUtil.attackInterval(p, GUN_SWORD_MS.l()) / 2);
        x.kickAt = now;
        AbilityUtil.useWear(p, null);
        Location from = muzzle(p, gun, 0.6);
        Vector to = e.getBoundingBox().getCenter(), seg = to.clone().subtract(from.toVector());
        double len = seg.length();
        for (double t = 0.3; t < len; t += 0.3) {
            Vector q = from.toVector().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, BEAM);
        }
        w.spawnParticle(Particle.CRIT, to.getX(), to.getY(), to.getZ(), 20, 0.2, 0.3, 0.2, 0.3);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1f, 0.8f);
        w.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.5f, 1.7f);
        AbilityUtil.noRangedCount(() -> damage(p, e, atk(p) * STRIKE_RATIO.d()));     // 탄환을 안 쓰므로 무한 인챈트에도 안 셈
    }

    /** 관찰 중인 대상이 공격하는 것을 봄 */
    private void sawAttack(Entity e) {
        for (Extra x : extras.values()) if (x.watch != null && x.watch == e) x.sawAttack = true;
    }

    @EventHandler
    public void onWatchedSwing(PlayerAnimationEvent event) {
        sawAttack(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWatchedHit(EntityDamageByEntityEvent event) {
        sawAttack(event.getDamager());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWatchedShoot(ProjectileLaunchEvent event) {
        if (event.getEntity().getShooter() instanceof Entity e) sawAttack(e);
    }

    /** 왼손 리볼버 (쏘면 위로 튐) */
    private void drawGun(Player p, Data d, Extra x, long now) {
        if (gun.model().isEmpty()) return;
        Location at = heldLocation(p, gun, d, true);
        double k = Math.max(0, 1 - (now - x.kickAt) / 220.0);
        Location eye = p.getEyeLocation();
        Quaternionf rot = CubeModel.look(eye.getYaw(), (float) (eye.getPitch() - 28 * k)).mul(gun.modelFix());
        if (x.gunModel != null && (!x.gunModel.isValid() || x.gunModel.location().getWorld() != p.getWorld())) removeGun(x);
        if (x.gunModel == null) {
            x.gunModel = gun.model().spawn(at, rot, gun.scale(), gun.pivotPx(), 1.5f);
            trackModel(x.gunModel);
            return;
        }
        x.gunModel.moveTo(at);
        x.gunModel.pose(rot, gun.scale(), 1);
    }

    private void removeGun(Extra x) {
        if (x.gunModel == null) return;
        x.gunModel.remove();
        untrackModel(x.gunModel);
        x.gunModel = null;
    }

    @EventHandler
    public void onDisableImages(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        AfterImage.removeAll();
        zones.forEach(Zone::end);
        zones.clear();
    }

    // =========================================================================
    // 액션바 · 초기화
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        Data d = data.get(p.getUniqueId());
        Extra x = extras.get(p.getUniqueId());
        if (d == null || !d.active || x == null) return idleBar(p);
        long now = System.currentTimeMillis();
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (watchSlot(p)) {
            long left = strikeLeft(x, now);
            if (left > 0) return Component.text("공격하기 F " + Cool.format(left / 1000.0) + "s", DEEP);
            Mark k = x.watch == null ? null : x.marks.get(x.watch.getUniqueId());
            return Component.text(k == null ? "우클릭 관찰" : "관찰 " + k.lines.size() + "/" + WATCH_LINES.i(), VIOLET);
        }
        int max = maxAmmo(p), ammo = Math.max(0, d.ammo);
        Component out = Component.text("●".repeat(Math.min(max, ammo)), VIOLET)
                .append(Component.text("○".repeat(Math.max(0, max - ammo)), NamedTextColor.DARK_GRAY));
        double cd = m.get(p, Cool.AB);
        double k = Math.max(0, 1 - (now - x.flashAt) / (double) FLASH_MS);
        TextColor color = TextColor.lerp((float) k, cd > 0 ? IDLE : NamedTextColor.WHITE, DEEP);
        out = out.append(sep).append(Component.text(cd > 0 ? "추격 " + Cool.format(cd) + "s" : "추격", color));
        double q = m.get(p, Cool.AC);
        out = out.append(sep).append(x.aiming ? Component.text(x.aimAt == null ? "Q 도약 불가" : "Q 도약", x.aimAt == null ? NamedTextColor.RED : VIOLET)
                : Component.text(q > 0 ? "Q " + Cool.format(q) + "s" : "Q", q > 0 ? IDLE : NamedTextColor.WHITE));
        int c = (int) charge(x, now);
        if (x.snipeAt != 0) out = out.append(sep).append(Component.text("정밀 사격", DEEP));
        else if (c >= 100) out = out.append(sep).append(Component.text("정밀 100% · F 꾹", VIOLET));
        else if (c > 0) out = out.append(sep).append(Component.text("정밀 " + c + "%", NamedTextColor.GRAY));
        return out;
    }

    @Override
    protected Component idleBar(Player p) {
        double cd = m().get(p, Cool.AB);
        double q = m().get(p, Cool.AC);
        Component a = cd > 0 ? Component.text("추격 " + Cool.format(cd) + "s", NamedTextColor.GRAY) : null;
        Component b = q > 0 ? Component.text("Q " + Cool.format(q) + "s", NamedTextColor.GRAY) : null;
        if (a == null || b == null) return a == null ? b : a;
        return a.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(b);
    }

    @Override
    public boolean inUse(Player p) {
        return inStance(p);
    }

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        extras.remove(uuid);
    }

    /** 나가 있는 동안은 충전 · 감소 X */
    @Override
    public void onRejoin(Player p, long offlineMs) {
        Extra x = extras.get(p.getUniqueId());
        if (x == null) return;
        if (x.lastGun != 0) x.lastGun += offlineMs;
        if (x.lastCharge != 0) x.lastCharge += offlineMs;
        for (Mark k : x.marks.values()) k.last += offlineMs;
    }
}
