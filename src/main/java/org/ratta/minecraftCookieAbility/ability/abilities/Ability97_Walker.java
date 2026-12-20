package org.ratta.minecraftCookieAbility.ability.abilities;

import io.papermc.paper.entity.TeleportFlag;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.SlimeSplitEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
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
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 97번 - 워커 (Claude, 2026-12-04)   [유틸: 앉기 + F]
 *   [앉기 + F] 무장 : 든 칸을 권총 (리소스팩 nightmark:sidearm) 으로. 다시 앉기 + F 또는 칸을 바꾸면 해제 (원래 아이템이 돌아옴) — 앉기 + F 해제는 임의로 정한 값
 *     탄약 8 + 마법 10당 1. 다시 무장해도 탄약은 그대로. Q = 재장전 8초 (기술가속 적용, 그동안 사격 X)
 *     우클릭 = 조준 토글. 1초 동안 총을 화면 가운데로 올림 (석궁 드는 자세, 손 아이템 = 모양 숨긴 장전 석궁 + 총은 ItemDisplay) → 좌클릭 사격 (끌 때까지 계속)
 *       끄면 1초 동안 내림. 조준 중 (올리고 내리는 동안 포함) 이동 -30%, 점프 X. 탄약을 다 쓰거나 Q 재장전 = 조준 풀림. 쏠 때 총이 들렸다 내려옴
 *     한 발 = 무장 직전 공격력 75%, 히트스캔 40m — 임의로 정한 값. 간격 = 무장 직전 무기 공격 간격 × 1.2
 *   [F] (무장하고 5초 뒤) 헬리콥터 (리소스팩 nightlift:helicopter) : 9m 앞에 하늘에서 내려와 착지 — 착지 지점 둘레가 하늘로 뚫려 있어야 함
 *     우클릭 = 탑승 (주인 = 조종석, 다른 사람 = 남은 3석), 앉기 = 내림. 조종 : 점프 = 상승, 달리기 = 하강, W · S = 앞뒤, A · D = 기체 회전
 *     체력 = 내 최대 체력 500%. 부서지면 헬기 쿨타임 10분. 내린 상태에서 F = 치움 (쿨타임 3분)
 *     연료 : 헬기가 있는 동안 초당 1%, 없을 때 초당 0.5% 회복. 연료 0 = 천천히 내려앉은 뒤 사라짐 (쿨타임 3분 — 임의로 정한 값)
 */
public class Ability97_Walker implements Ability, Listener {

    // ----- 권총 -----
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val AMMO_BASE = Patch.ofInt(97, "sit F gun", "ammo_base", 8, "AMMO_BASE");
    private static final Patch.Val AMMO_PER_AP = Patch.of(97, "sit F gun", "ammo_per_ap", 10, "AMMO_PER_AP");
    private static final Patch.Val SHOT_RATIO = Patch.of(97, "sit F gun", "shot_ratio", 0.75, "SHOT_RATIO");
    private static final Patch.Val INTERVAL_MULT = Patch.of(97, "sit F gun", "interval_mult", 1.2, "INTERVAL_MULT");
    private static final Patch.Val RELOAD_SEC = Patch.of(97, "sit F gun", "reload_sec", 8, "RELOAD_SEC");
    private static final Patch.Val RANGE = Patch.of(97, "sit F gun", "range", 40, "— 임의로 정한 값");
    private static final Patch.Val AIM_MS = Patch.ofInt(97, "sit F gun", "aim_ms", 1000, "AIM_MS");
    private static final Patch.Val AIM_WALK = Patch.of(97, "sit F gun", "aim_walk", 0.7, "AIM_WALK");
    private static final Patch.Val HELI_ARM_MS = Patch.ofInt(97, "F heli", "heli_arm_ms", 5000, "HELI_ARM_MS");
    private static final Patch.Val HELI_HP_MULT = Patch.of(97, "F heli", "heli_hp_mult", 5.0, "HELI_HP_MULT");
    private static final Patch.Val DESTROYED_COOLDOWN = Patch.of(97, "F heli", "destroyed_cooldown", 600, "치우기 · 연료 0 뒤 다시 부르기 10초 (사용자 2026-12-05), 부서지면 10분 그대로");
    private static final Patch.Val DISMISS_COOLDOWN = Patch.of(97, "F heli", "dismiss_cooldown", 10, "치우기 · 연료 0 뒤 다시 부르기 10초 (사용자 2026-12-05), 부서지면 10분 그대로");
    private static final Patch.Val SPEED_OF_PLAYER = Patch.of(97, "F heli", "speed_of_player", 1.6 * 1.3, "기본 속도 +30% (사용자 2026-12-05 \"너무 느리다\")");
    private static final Patch.Val FUEL_DRAIN = Patch.of(97, "fuel", "fuel_drain", 0.5, "초당 %");
    private static final Patch.Val FUEL_REGEN = Patch.of(97, "fuel", "fuel_regen", 0.5, "초당 %");
    private static final Patch.Val FUEL_IDLE_SEC = Patch.ofInt(97, "fuel", "fuel_idle_sec", 30, "FUEL_IDLE_SEC");
    // ===== 여기까지 =====
    private static final double RAY = 0.15;
    private static final NamespacedKey PISTOL_MODEL = new NamespacedKey("nightmark", "sidearm");
    private static final TextColor RED = TextColor.color(0xB0202A);
    private static final Particle.DustOptions TRACER = new Particle.DustOptions(Color.fromRGB(0xC0202A), 0.6f);
    private static final String SRC_AIM = "walker_aim";
    private static final int AIM_TICKS = 20;                     // 조준 · 풀기 각각 1초
    private static final float GUN_SCALE = 0.28f;                // 조준 중 총 (ItemDisplay) 크기 — 임의로 정한 값
    private static final double HIP_RIGHT = 0.32, HIP_DOWN = 0.42, HIP_FWD = 0.5;      // 조준 시작 자리 (오른쪽 아래)
    private static final double AIM_DOWN = 0.2, AIM_FWD = 0.6;                          // 조준 끝 자리 (화면 가운데, 눈 아래 0.2)
    private static final double RECOIL_DEG = 14, RECOIL_UP = 0.05, RECOIL_DECAY = 0.55; // 쏠 때 총이 들렸다 내려옴

    // ----- 헬리콥터 -----
    // 연료 (사용자 2026-12-05) : 공중에 떠 있을 때만 2초당 1%. 안 쓴 (공중에 안 뜬) 시간이 30초 쌓이면 초당 0.5% 충전 시작
    private static final double LAND_AHEAD = 7;                  // 착지 지점 = 앞 7m — 임의로 정한 값
    private static final int ARRIVE_TICKS = 60;                  // 하늘 (40m 위) 에서 3초 동안 내려옴 — 임의로 정한 값
    private static final double ARRIVE_HEIGHT = 40;
    // 관성 (2026-12-04) : 누르면 속도가 붙고, 떼면 서서히 멈춤. 최고 속도 = 가속 ÷ (1 − 감쇠) — 임의로 정한 값
    // 수평 (사용자 2026-12-05) : 기본 속도 (100%) = 조종사 이동 속도의 160%. W 를 누르는 동안 출력이 0 → 50% 는 빠르게 (0.5초), 50 → 150% 는 서서히 (4초)
    //   실제 속도는 출력을 천천히 따라감 (관성) → S 를 눌러도 한동안 앞으로 미끄러짐. 손을 떼면 출력이 서서히 줄어듦
    private static final double THROTTLE_MAX = 1.5, THROTTLE_MIN = -0.3;   // 기본 속도 +30% (사용자 2026-12-05 "너무 느리다")
    private static final double THROTTLE_FAST = 0.05, THROTTLE_SLOW = 0.0125;   // 틱당 : 0~50% 10틱, 50~150% 80틱 — 임의로 정한 값
    private static final double THROTTLE_BRAKE = 0.03, THROTTLE_IDLE = 0.985;   // S = 틱당 -3%, 손 뗌 = 틱당 ×0.985 — 임의로 정한 값
    private static final double MOMENTUM = 0.07;                                 // 실제 속도가 목표를 따라가는 비율 (틱당) — 임의로 정한 값
    // 오르내림 : 예전 최고 약 0.21 블록/틱 → 30% 빠르게 0.28, 누르는 동안 1초에 걸쳐 점점 빨라짐
    private static final double CLIMB_MAX = 0.28, CLIMB_RAMP = 0.05, CLIMB_RELEASE = 0.08;
    // 공중에서 옆 · 위로 지형에 부딪히면 추락 (빨간 이펙트 · 빙글빙글 · 땅에 닿으면 파괴)
    private static final double CRASH_SPEED = 0.1;                               // 이보다 느리게 닿으면 그냥 멈춤 (2m/s) — 임의로 정한 값
    private static final double AIR_GAP = 1.5;                                   // 바닥에서 이만큼 떠 있어야 "공중"
    private static final Particle.DustOptions CRASH_RED = new Particle.DustOptions(Color.fromRGB(0xFF2A1A), 2.2f);
    private static final double TURN_ACCEL = 0.35, TURN_DRAG = 0.9;        // 회전 : 최고 3.5도/틱 (예전 2.8), 감쇠를 줄여 관성 (떼도 0.5초쯤 더 돎) — 임의로 정한 값
    private static final int ROTOR_TICKS = 4;                               // 로터 모습은 4틱마다 보내고 4틱 동안 보간 (최적화)
    private static final double SINK_SPEED = 0.15;
    private static final float SCALE = 6f;                       // 데이터팩 원래 8배 → 6배 (사용자 : 크기 줄이기)
    private static final double K = SCALE / 8.0;                 // 좌석 · 충돌 점도 같은 비율로
    private static final double CAMERA_PLUS = 6;                 // 헬기 탄 동안 3인칭 카메라 거리 +6 (기본 4 → 10) — 임의로 정한 값
    private static final NamespacedKey HELI_MODEL = new NamespacedKey("nightlift", "helicopter_body");     // 팩 v52 : 로터를 뺀 몸 (tools/nightlift_split.py)
    private static final NamespacedKey ROTOR_UP = new NamespacedKey("nightlift", "rotor_upper"), ROTOR_LOW = new NamespacedKey("nightlift", "rotor_lower");
    private static final float SPIN_DEG = 36f;                   // 로터 한 틱 회전 (위 · 아래 반대) — 임의로 정한 값
    private static final String HELI_TAG = "walker_heli";
    /** 좌석 (앞 + , 오른쪽 + , 위) — 데이터팩 seats.mcfunction 값 */
    private static final double[][] SEATS = {{1.5 * K, -0.74 * K, 1.51 * K}, {1.5 * K, 0.74 * K, 1.51 * K}, {-1.04 * K, -0.74 * K, 1.51 * K}, {-1.04 * K, 0.74 * K, 1.51 * K}};

    private static final class Heli {
        ItemDisplay body, rotorUp, rotorLow;
        Slime hit;
        float spin;
        Location placedAt;            // 마지막으로 옮긴 자리 (안 움직이면 다시 안 보냄 — 깜빡임 방지)
        float placedYaw = Float.NaN;
        final ItemDisplay[] seats = new ItemDisplay[4];   // 좌석 = 빈 디스플레이 (매 틱 위치 갱신 → 아머스탠드 (3틱마다) 보다 부드러움)
        Vector vel = new Vector();
        double yawVel;
        double throttle, climb;       // 앞뒤 출력 (-0.3 ~ 1.5), 오르내림 (-1 ~ 1)
        boolean crashing;
        final java.util.Set<UUID> cam = new java.util.HashSet<>();   // 카메라 거리를 늘려 준 사람
        Location pos;                 // 기체 중앙 바닥
        float yaw;
        double hp, maxHp;
        int arrive;                   // 남은 내려오는 틱 (0 = 착지함)
        Vector from, to;
        boolean landed;
        int tick;
    }

    private static final class State {
        boolean on;
        int slot;
        ItemStack main;
        double atk;
        long equippedAt;
        int ammo = -1;
        long reloadUntil;             // 0 = 재장전 X
        final AbilityUtil.Infinity infinity = new AbilityUtil.Infinity();   // 무한 인챈트
        boolean aim;                  // 조준 켬 (목표)
        double aimU;                  // 0 = 내림 · 1 = 조준 끝 (초당 1 씩)
        boolean bowItem;              // 손 아이템 = 장전된 석궁 (모양 숨김) → 석궁 드는 자세
        ItemDisplay gun;
        double recoil;
        long aimAt, nextShot;
        boolean restoreOnRespawn;
        double fuel = 100;
        int idleSec;                  // 공중에 안 뜬 채 지난 초 (30 이 되면 충전)
        Heli heli;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final NamespacedKey itemKey, savedMain, savedSlot, camKey;

    public Ability97_Walker(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        itemKey = new NamespacedKey(plugin, "walker_item");
        savedMain = new NamespacedKey(plugin, "walker_saved_main");
        savedSlot = new NamespacedKey(plugin, "walker_saved_slot");
        camKey = new NamespacedKey(plugin, "walker_camera");
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 97;
    }

    @Override
    public String name() {
        return "워커";
    }

    private State state(UUID id) {
        return states.computeIfAbsent(id, k -> new State());
    }

    private boolean ours(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.STRING);
    }

    private static int maxAmmo(Player p) {
        return AMMO_BASE.i() + (int) Math.floor(StatBridge.getMagic(p) / AMMO_PER_AP.d());
    }

    private static double hasteMult(Player p) {
        return 1 - Math.max(0, Math.min(90, StatBridge.getSkillHaste(p))) / 100.0;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = state(p.getUniqueId());
        if (AbilityUtil.isUtilCombo(p) && !p.isInsideVehicle()) {
            if (s.on) unequip(p, s);
            else equip(p, s);
            return true;
        }
        if (s.heli != null) {                                       // 내린 상태 F = 헬기 치움
            if (riding(p, s.heli)) return true;
            dismiss(p, s, DISMISS_COOLDOWN.d(), true);
            return true;
        }
        if (!s.on) return false;
        long armed = System.currentTimeMillis() - s.equippedAt;
        if (armed < HELI_ARM_MS.l()) {
            m.flashError(p, String.format("권총을 %.1f초 더 들어야 헬리콥터를 부를 수 있습니다", (HELI_ARM_MS.l() - armed) / 1000.0));
            return true;
        }
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return true;
        }
        if (s.fuel <= 0) {
            m.flashError(p, "연료가 없습니다");
            return true;
        }
        summon(p, s, m);
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return false;
        if (m.isFreshRightClick(p)) setAim(p, s, !s.aim);
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return false;
        shoot(p, s, m);
        return true;
    }

    /** 조준 켜기 / 끄기 : 켜면 1초 동안 총이 화면 가운데로 올라옴, 끄면 1초 동안 내려간 뒤 원래대로 (updateAim) */
    private void setAim(Player p, State s, boolean on) {
        if (s.aim == on) return;
        s.aim = on;
        if (on) {
            s.aimAt = System.currentTimeMillis();
            PlayerSpeed.set(p, SRC_AIM, AIM_WALK.d(), 1, true);
            setBowItem(p, s, true);
            p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 0.7f, 1.4f);
        } else {
            p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.5f, 1.6f);
        }
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 조준을 바로 끝냄 (해제 · 죽음 · 퇴장) */
    private void resetAim(Player p, State s) {
        s.aim = false;
        s.aimU = 0;
        s.recoil = 0;
        s.bowItem = false;
        removeGun(s);
        if (p != null) PlayerSpeed.clear(p, SRC_AIM);
    }

    private static void removeGun(State s) {
        if (s.gun != null) s.gun.remove();
        s.gun = null;
    }

    /** 무장 칸 아이템을 석궁 (조준 자세) / 막대기 (평소 권총 모양) 로 */
    private void setBowItem(Player p, State s, boolean bow) {
        if (s.bowItem == bow) return;
        s.bowItem = bow;
        ItemStack cur = p.getInventory().getItem(s.slot);
        if (ours(cur)) p.getInventory().setItem(s.slot, pistolItem(bow));
    }

    private static double smooth(double u) {
        return u * u * (3 - 2 * u);
    }

    /** 매 틱 : 조준 진행 + 총 그리기 */
    private void updateAim(Player p, State s) {
        double before = s.aimU;
        if (s.aim) s.aimU = Math.min(1, s.aimU + 1.0 / AIM_TICKS);
        else if (s.aimU > 0) s.aimU = Math.max(0, s.aimU - 1.0 / AIM_TICKS);
        if (s.aim && before < 1 && s.aimU >= 1) p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.5f, 1.9f);   // 조준 끝
        if (!s.aim && s.aimU <= 0) {
            if (s.bowItem || s.gun != null) {
                setBowItem(p, s, false);
                removeGun(s);
                PlayerSpeed.clear(p, SRC_AIM);
            }
            return;
        }
        s.recoil *= RECOIL_DECAY;
        double u = smooth(s.aimU);
        Location eye = p.getEyeLocation();
        Quaternionf look = CubeModel.look(eye.getYaw(), eye.getPitch());
        double right = HIP_RIGHT * (1 - u), down = HIP_DOWN + (AIM_DOWN - HIP_DOWN) * u - RECOIL_UP * s.recoil, fwd = HIP_FWD + (AIM_FWD - HIP_FWD) * u;
        Vector3f off = look.transform(new Vector3f((float) -right, (float) -down, (float) fwd));
        // 총은 내 몸에 태움 (탑승 = 내 움직임을 클라이언트가 그대로 따라감 → 떨림 X). 탑승 자리 = 발 + 키 → 거기서 눈 앞 자리까지를 이동값으로
        Location ride = p.getLocation().add(0, p.getHeight(), 0);
        Vector3f tl = new Vector3f((float) (eye.getX() + off.x - ride.getX()), (float) (eye.getY() + off.y - ride.getY()), (float) (eye.getZ() + off.z - ride.getZ()));
        Location at = ride.clone();
        at.setYaw(0);
        at.setPitch(0);
        Quaternionf rot = CubeModel.look(eye.getYaw(), (float) (eye.getPitch() - RECOIL_DEG * s.recoil));
        Transformation tr = new Transformation(tl, rot, new Vector3f(GUN_SCALE, GUN_SCALE, GUN_SCALE), new Quaternionf());
        if (s.gun != null && (!s.gun.isValid() || s.gun.getWorld() != p.getWorld() || s.gun.getVehicle() != p)) removeGun(s);
        if (s.gun == null) {
            ItemStack it = new ItemStack(Material.STICK);
            ItemMeta meta = it.getItemMeta();
            meta.setItemModel(PISTOL_MODEL);
            it.setItemMeta(meta);
            s.gun = p.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(it);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(tr);
            });
            p.addPassenger(s.gun);
            return;
        }
        s.gun.setInterpolationDelay(0);
        s.gun.setInterpolationDuration(1);
        s.gun.setTransformation(tr);
    }

    /** 조준 중 다른 사람에게 보이는 팔 휘두르기 취소 (석궁 자세 유지) */
    @EventHandler(ignoreCancelled = true)
    public void onSwing(org.bukkit.event.player.PlayerAnimationEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.on && (s.aim || s.aimU > 0)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShootBow(org.bukkit.event.entity.EntityShootBowEvent event) {
        if (ours(event.getBow())) event.setCancelled(true);
    }

    // =========================================================================
    // 무장 · 해제
    // =========================================================================

    private void equip(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        s.slot = inv.getHeldItemSlot();
        ItemStack cur = inv.getItem(s.slot);
        s.main = cur == null || cur.getType().isAir() ? null : cur.clone();
        s.atk = StatBridge.getAttackDamage(p);
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (s.main != null) pdc.set(savedMain, PersistentDataType.BYTE_ARRAY, s.main.serializeAsBytes());
        pdc.set(savedSlot, PersistentDataType.INTEGER, s.slot);
        inv.setItem(s.slot, pistolItem(false));
        s.bowItem = false;
        AbilityUtil.setStanceWeapon(p.getUniqueId(), s.main);
        AbilityUtil.setStashed(p.getUniqueId(), true);
        if (s.ammo < 0) {
            s.ammo = maxAmmo(p);
            s.infinity.start(p);
        }
        s.on = true;
        s.aim = false;
        s.equippedAt = System.currentTimeMillis();
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1.3f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_IRON_TRAPDOOR_CLOSE, 0.5f, 1.8f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void unequip(Player p, State s) {
        if (!s.on) return;
        s.on = false;
        resetAim(p, s);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        if (s.main != null) {
            ItemStack cur = inv.getItem(s.slot);
            if (cur == null || cur.getType().isAir()) inv.setItem(s.slot, s.main);
            else giveOrDrop(p, s.main);
        }
        s.main = null;
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 0.7f, 1.2f);
    }

    private static void giveOrDrop(Player p, ItemStack it) {
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    private void clearSaved(Player p) {
        p.getPersistentDataContainer().remove(savedMain);
        p.getPersistentDataContainer().remove(savedSlot);
    }

    /** bow = 장전된 석궁 (모양 숨김, 조준 자세) */
    private ItemStack pistolItem(boolean bow) {
        ItemStack it = new ItemStack(bow ? Material.CROSSBOW : Material.STICK);
        if (bow && it.getItemMeta() instanceof org.bukkit.inventory.meta.CrossbowMeta cm) {
            cm.addChargedProjectile(new ItemStack(Material.ARROW));
            it.setItemMeta(cm);
        }
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("나이트마크", RED).decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(bow ? NamespacedKey.minecraft("air") : PISTOL_MODEL);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, "pistol");
        it.setItemMeta(meta);
        return it;
    }

    // =========================================================================
    // 사격 · 재장전
    // =========================================================================

    private void shoot(Player p, State s, AbilityManager m) {
        long now = System.currentTimeMillis();
        if (s.reloadUntil > 0) return;
        if (!s.aim) {
            m.flashError(p, "우클릭으로 조준해야 쏠 수 있습니다");
            return;
        }
        if (s.aimU < 1 || now < s.nextShot) return;
        if (s.ammo <= 0) {
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.8f, 1.6f);
            m.flashError(p, "탄약이 없습니다 (Q = 재장전)");
            return;
        }
        AbilityUtil.useWear(p, s.main);                             // 실제로 쏠 때만 (빈 총 X, (188))
        s.ammo--;
        s.recoil = 1;
        s.nextShot = now + Math.round(1000.0 / Math.max(0.1, AbilityUtil.weaponAttackSpeed(p)) * INTERVAL_MULT.d());
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        double range = WaterShot.clip(w, eye.toVector(), dir, RANGE.d());
        RayTraceResult rt = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, RAY,
                e -> e instanceof LivingEntity le && e != p && AbilityUtil.canHit(p, le) || isHeliPart(e) && !mine(p, e));
        Vector end = rt != null ? rt.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        Vector muzzle = eye.toVector().add(dir.clone().multiply(AIM_FWD + 0.25)).add(new Vector(0, -AIM_DOWN + 0.05, 0));
        double len = muzzle.distance(end);
        Vector step = end.clone().subtract(muzzle).normalize().multiply(0.5);
        Vector at = muzzle.clone();
        for (double d = 0; d < len; d += 0.5, at.add(step)) w.spawnParticle(Particle.DUST, at.getX(), at.getY(), at.getZ(), 1, 0, 0, 0, 0, TRACER);
        w.spawnParticle(Particle.SMOKE, muzzle.getX(), muzzle.getY(), muzzle.getZ(), 3, 0.03, 0.03, 0.03, 0.01);
        w.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.5f);
        w.playSound(eye, Sound.ITEM_CROSSBOW_SHOOT, 0.6f, 1.8f);
        if (rt != null && rt.getHitEntity() instanceof LivingEntity le) {
            AbilityUtil.abilityDamage(le, s.atk * SHOT_RATIO.d(), p, s.main, AbilityUtil.Kind.HITSCAN);
            AbilityUtil.hitscanPierce(p, eye, dir, range, RAY, le, (t, d2, pm) -> AbilityUtil.abilityDamage(t, s.atk * SHOT_RATIO.d() * pm, p, s.main, AbilityUtil.Kind.HITSCAN));   // 관통 인챈트
            w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 6, 0.1, 0.1, 0.1, 0.2);
        } else if (rt != null && rt.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 5, 0.05, 0.05, 0.05, 0, rt.getHitBlock().getBlockData());
        }
        if (s.ammo == 0) s.ammo = s.infinity.refund(p, maxAmmo(p));   // 무한 : 다 쓴 탄창으로 맞힌 만큼
        if (s.ammo == 0) {                                          // 탄약을 다 쓰면 조준이 풀림
            p.playSound(p.getLocation(), Sound.BLOCK_DISPENSER_FAIL, 0.6f, 1.4f);
            setAim(p, s, false);
        }
    }

    /** Q = 재장전 (무장 중) */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent event) {
        if (!ours(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on || s.reloadUntil > 0) return;
        if (s.ammo >= maxAmmo(p)) return;
        s.infinity.rearm(p);                                        // 무한 : 직접 재장전하면 다시 켜짐
        s.reloadUntil = System.currentTimeMillis() + Math.round(RELOAD_SEC.d() * 1000 * hasteMult(p) * AbilityUtil.quickCharge(p));   // 빠른 장전
        setAim(p, s, false);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 0.8f, 0.9f);
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 헬리콥터
    // =========================================================================

    private void summon(Player p, State s, AbilityManager m) {
        World w = p.getWorld();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Location land = p.getLocation().add(fwd.clone().multiply(LAND_AHEAD));
        int gy = groundY(w, land.getBlockX(), land.getBlockZ(), (int) Math.floor(p.getLocation().getY()) + 6);
        if (gy == Integer.MIN_VALUE) {
            m.flashError(p, "헬리콥터가 내려앉을 땅이 없습니다");
            return;
        }
        land.setY(gy);
        if (!skyOpen(w, land, fwd)) {
            m.flashError(p, "위가 막혀 있어 헬리콥터를 부를 수 없습니다");
            return;
        }
        Heli h = new Heli();
        h.yaw = p.getLocation().getYaw();
        h.to = land.toVector();
        h.from = h.to.clone().add(new Vector(0, ARRIVE_HEIGHT, 0)).subtract(fwd.clone().multiply(30));
        h.arrive = ARRIVE_TICKS;
        h.pos = h.from.toLocation(w);
        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        h.maxHp = h.hp = (mh == null ? 20 : mh.getValue()) * HELI_HP_MULT.d();
        Location at = h.pos.clone();
        at.setYaw(0);
        at.setPitch(0);
        h.body = heliPart(w, at, HELI_MODEL, h.yaw);
        h.rotorUp = heliPart(w, at, ROTOR_UP, h.yaw);
        h.rotorLow = heliPart(w, at, ROTOR_LOW, h.yaw);
        h.hit = w.spawn(at, Slime.class, sl -> {
            sl.setSize(5);
            sl.setAI(false);
            sl.setGravity(false);
            sl.setSilent(true);
            sl.setInvisible(true);
            sl.setCollidable(false);
            sl.setPersistent(false);
            sl.setRemoveWhenFarAway(false);
            sl.addScoreboardTag(HELI_TAG);
            AbilityUtil.own(sl, p);
        });
        for (int i = 0; i < 4; i++) {
            h.seats[i] = w.spawn(at, ItemDisplay.class, a -> {
                a.setPersistent(false);
                a.setTeleportDuration(1);
                a.addScoreboardTag(HELI_TAG);
            });
        }
        s.heli = h;
        place(h);
        w.playSound(land, Sound.ENTITY_PHANTOM_FLAP, 2f, 0.5f);
        p.sendActionBar(Component.text("헬리콥터가 오고 있습니다", NamedTextColor.AQUA));
        m.showActionBar(p);
    }

    private static ItemDisplay heliPart(World w, Location at, NamespacedKey model, float yaw) {
        return w.spawn(at, ItemDisplay.class, d -> {
            ItemStack it = new ItemStack(Material.STICK);
            ItemMeta meta = it.getItemMeta();
            meta.setItemModel(model);
            it.setItemMeta(meta);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setPersistent(false);
            d.setViewRange(4f);
            d.setShadowRadius(0f);
            d.setTeleportDuration(1);
            d.setTransformation(heliTf(yaw));
            d.addScoreboardTag(HELI_TAG);
        });
    }

    private static Transformation heliTf(float yaw) {
        return new Transformation(new Vector3f(), CubeModel.look(yaw, 0), new Vector3f(SCALE, SCALE, SCALE), new Quaternionf());
    }

    /** x, z 에서 fromY 아래로 처음 만나는 단단한 블록 위 (없으면 MIN) */
    private static int groundY(World w, int x, int z, int fromY) {
        for (int y = fromY; y > w.getMinHeight(); y--) {
            if (!w.getBlockAt(x, y, z).isPassable()) return y + 1;
        }
        return Integer.MIN_VALUE;
    }

    /** 착지 지점 + 로터 끝 4곳 (6m) 위가 하늘로 뚫림 */
    private static boolean skyOpen(World w, Location c, Vector fwd) {
        Vector right = new Vector(-fwd.getZ(), 0, fwd.getX());
        Vector[] offs = {new Vector(), fwd.clone().multiply(6), fwd.clone().multiply(-6), right.clone().multiply(6), right.clone().multiply(-6)};
        for (Vector o : offs) {
            Location q = c.clone().add(o);
            if (w.getHighestBlockYAt(q) >= c.getY() + 3) return false;
        }
        return w.getEnvironment() != World.Environment.NETHER;
    }

    private static Vector heading(float yaw) {
        double r = Math.toRadians(yaw);
        return new Vector(-Math.sin(r), 0, Math.cos(r));
    }

    /** 몸 · 판정 · 좌석을 pos · yaw 에 맞춤 (바뀐 것만 보냄) + 로터 회전 */
    private static void place(Heli h) {
        Location base = h.pos.clone();
        base.setYaw(0);
        base.setPitch(0);
        h.spin = (h.spin + SPIN_DEG) % 360f;
        if (h.tick % ROTOR_TICKS == 0) {                           // 4틱 (144도) 마다 한 번 보내고 클라이언트가 그 사이를 보간 → 로터 패킷 1/4
            float ahead = SPIN_DEG * ROTOR_TICKS;
            for (ItemDisplay r : new ItemDisplay[]{h.rotorUp, h.rotorLow}) {
                r.setInterpolationDelay(0);
                r.setInterpolationDuration(ROTOR_TICKS);
                r.setTransformation(heliTf(h.yaw + (r == h.rotorUp ? h.spin + ahead : -h.spin - ahead)));
            }
        }
        boolean moved = h.placedAt == null || h.placedAt.distanceSquared(base) > 1e-6;
        boolean turned = h.placedYaw != h.yaw;
        if (!moved && !turned) return;
        if (turned) {
            h.placedYaw = h.yaw;
            h.body.setInterpolationDelay(0);
            h.body.setInterpolationDuration(1);
            h.body.setTransformation(heliTf(h.yaw));
        }
        if (moved) {
            h.placedAt = base.clone();
            h.body.teleport(base);
            h.rotorUp.teleport(base);
            h.rotorLow.teleport(base);
        }
        h.hit.teleport(base.clone().add(0, 0.6, 0));
        Vector f = heading(h.yaw), r = new Vector(-f.getZ(), 0, f.getX());
        for (int i = 0; i < 4; i++) {
            Location at = h.pos.clone().add(f.clone().multiply(SEATS[i][0])).add(r.clone().multiply(SEATS[i][1])).add(0, SEATS[i][2], 0);
            at.setYaw(h.yaw);
            at.setPitch(0);
            h.seats[i].teleport(at, TeleportFlag.EntityState.RETAIN_PASSENGERS);
        }
    }

    private static boolean riding(Player p, Heli h) {
        Entity v = p.getVehicle();
        if (v == null) return false;
        for (ItemDisplay a : h.seats) if (a == v) return true;
        return false;
    }

    private static Player pilot(Heli h) {
        for (Entity e : h.seats[0].getPassengers()) if (e instanceof Player pl) return pl;
        return null;
    }

    private boolean isHeliPart(Entity e) {
        return e.getScoreboardTags().contains(HELI_TAG) && e instanceof Slime;
    }

    private static boolean mine(Player p, Entity e) {
        return e.getScoreboardTags().contains("cookie_own_" + p.getUniqueId());
    }

    /** 블록에 안 끼는 자리인지 (몸통 · 코 · 꼬리 · 옆) */
    private static boolean free(World w, Location c, float yaw) {
        Vector f = heading(yaw), r = new Vector(-f.getZ(), 0, f.getX());
        double[][] pts = {{0, 0, 0.3}, {0, 0, 1.8}, {0, 0, 3.3}, {4, 0, 1.2}, {-4, 0, 1.6}, {-6.5, 0, 2.2}, {0, 1.6, 1.0}, {0, -1.6, 1.0}};
        for (double[] q : pts) {
            Location at = c.clone().add(f.clone().multiply(q[0] * K)).add(r.clone().multiply(q[1] * K)).add(0, q[2] * K, 0);
            if (!at.getBlock().isPassable()) return false;
        }
        return true;
    }

    private void tickHeli(Player owner, State s, Heli h) {
        World w = h.pos.getWorld();
        if (!h.body.isValid() || !h.hit.isValid() || !h.rotorUp.isValid() || !h.rotorLow.isValid()) {
            dismiss(owner, s, DISMISS_COOLDOWN.d(), false);
            return;
        }
        h.tick++;
        if (h.arrive > 0) {                                        // 하늘에서 내려옴
            h.arrive--;
            double k = 1 - (double) h.arrive / ARRIVE_TICKS;
            double e = 1 - (1 - k) * (1 - k);                      // 끝으로 갈수록 천천히
            h.pos = h.from.clone().add(h.to.clone().subtract(h.from).multiply(e)).toLocation(w);
            if (h.arrive == 0) {
                h.landed = true;
                w.spawnParticle(Particle.CLOUD, h.pos, 40, 4, 0.2, 4, 0.05);
            }
        } else if (h.crashing) {                                   // 추락 : 조종 X, 빙글빙글 돌며 떨어짐 → 땅에 닿으면 파괴
            h.yawVel = Math.min(28, h.yawVel + 1.2);
            h.yaw = (float) (h.yaw + h.yawVel);
            h.vel.setY(Math.max(-1.2, h.vel.getY() - 0.04));
            h.vel.setX(h.vel.getX() * 0.9);
            h.vel.setZ(h.vel.getZ() * 0.9);
            Location tryXZ = h.pos.clone().add(h.vel.getX(), 0, h.vel.getZ());
            if (free(w, tryXZ, h.yaw)) h.pos = tryXZ;
            else {
                h.vel.setX(0);
                h.vel.setZ(0);
            }
            Location tryY = h.pos.clone().add(0, h.vel.getY(), 0);
            if (free(w, tryY, h.yaw) && tryY.clone().add(0, -0.05, 0).getBlock().isPassable()) h.pos = tryY;
            else {
                place(h);
                destroy(owner, s);
                return;
            }
            Location c = h.pos.clone().add(0, 1.2 * K, 0);
            w.spawnParticle(Particle.DUST, c, 14, 2.2 * K, 0.8, 2.2 * K, 0, CRASH_RED);
            w.spawnParticle(Particle.LARGE_SMOKE, c, 4, 1, 0.5, 1, 0.02);
            if (h.tick % 5 == 0) w.playSound(c, Sound.ENTITY_IRON_GOLEM_HURT, 1.4f, 0.6f);
        } else {
            Player pl = pilot(h);
            boolean noFuel = s.fuel <= 0;
            double base = baseSpeed(owner);
            Vector f = heading(h.yaw);
            if (pl != null && pl.equals(owner) && !noFuel) {
                Input in = pl.getCurrentInput();
                if (in.isLeft()) h.yawVel -= TURN_ACCEL;
                if (in.isRight()) h.yawVel += TURN_ACCEL;
                if (in.isForward() && !in.isBackward()) h.throttle = Math.min(THROTTLE_MAX, h.throttle + (h.throttle < 0.5 ? THROTTLE_FAST : THROTTLE_SLOW));
                else if (in.isBackward() && !in.isForward()) h.throttle = Math.max(THROTTLE_MIN, h.throttle - THROTTLE_BRAKE);
                else h.throttle *= THROTTLE_IDLE;
                int up = (in.isJump() ? 1 : 0) - (in.isSprint() ? 1 : 0);
                if (up != 0) h.climb = Math.max(-1, Math.min(1, h.climb + up * CLIMB_RAMP));
                else h.climb = Math.abs(h.climb) <= CLIMB_RELEASE ? 0 : h.climb - Math.signum(h.climb) * CLIMB_RELEASE;
                h.vel.setY(h.vel.getY() + (h.climb * CLIMB_MAX - h.vel.getY()) * 0.3);
            } else {
                h.throttle *= THROTTLE_IDLE;
                h.climb = 0;
                h.vel.setY(h.vel.getY() + (-SINK_SPEED - h.vel.getY()) * 0.1);   // 조종사가 없거나 연료가 없으면 천천히 내려앉음
            }
            // 수평 관성 : 실제 속도가 (기수 방향 × 출력 × 기본 속도) 를 천천히 따라감
            Vector want = f.clone().multiply(h.throttle * base);
            h.vel.setX(h.vel.getX() + (want.getX() - h.vel.getX()) * MOMENTUM);
            h.vel.setZ(h.vel.getZ() + (want.getZ() - h.vel.getZ()) * MOMENTUM);
            h.yawVel *= TURN_DRAG;
            // 최적화 : 아주 작은 속도는 0 으로 (계속 미세하게 움직여 매 틱 부품 8개를 옮기지 않게)
            if (Math.abs(h.throttle) < 0.01) h.throttle = 0;
            if (Math.abs(h.yawVel) < 0.05) h.yawVel = 0;
            if (Math.abs(h.vel.getX()) < 0.003) h.vel.setX(0);
            if (Math.abs(h.vel.getZ()) < 0.003) h.vel.setZ(0);
            if (Math.abs(h.vel.getY()) < 0.003) h.vel.setY(0);
            Location next = h.pos.clone().add(h.vel);
            float yaw = (float) (h.yaw + h.yawVel);
            if (next.getY() > w.getMaxHeight() - 4) next.setY(w.getMaxHeight() - 4);
            if (Math.abs(h.yawVel) > 1e-3) {
                if (free(w, h.pos, yaw)) h.yaw = yaw;
                else h.yawVel = 0;
            }
            boolean airborne = airborne(h.pos);
            double hSpeed = Math.hypot(h.vel.getX(), h.vel.getZ());
            boolean crash = false;
            // 축마다 막히면 그 축만 멈춤 (공중에서 빠르게 옆 · 위로 부딪히면 추락)
            Location tryXZ = h.pos.clone();
            tryXZ.setX(next.getX());
            tryXZ.setZ(next.getZ());
            if (free(w, tryXZ, h.yaw)) h.pos = tryXZ;
            else {
                if (airborne && hSpeed >= CRASH_SPEED) crash = true;
                h.vel.setX(0);
                h.vel.setZ(0);
                h.throttle = 0;
            }
            Location tryY = h.pos.clone();
            tryY.setY(next.getY());
            boolean grounded = !tryY.clone().add(0, -0.05, 0).getBlock().isPassable() && next.getY() < h.pos.getY();
            if (!grounded && free(w, tryY, h.yaw)) h.pos = tryY;
            else {
                if (airborne && h.vel.getY() >= CRASH_SPEED * 0.5) crash = true;   // 위로 부딪힘
                h.vel.setY(0);
                h.climb = 0;
            }
            if (crash) {
                startCrash(h);
                place(h);
                updateCamera(h);
                return;
            }
            boolean onGround = !h.pos.clone().add(0, -0.1, 0).getBlock().isPassable();
            if (noFuel && onGround) {
                dismiss(owner, s, DISMISS_COOLDOWN.d(), true);
                return;
            }
        }
        place(h);
        if (h.tick % 10 == 0) updateCamera(h);                     // 최적화 : 탄 사람 확인은 0.5초마다
        if (h.tick % 4 == 0) w.playSound(h.pos, Sound.ENTITY_PHANTOM_FLAP, 1.6f, 0.45f);
        if (h.tick % 10 == 0) w.spawnParticle(Particle.CLOUD, h.pos.clone().add(0, 0.2, 0), 6, 3, 0.1, 3, 0.02);
    }

    /** 헬기 기본 속도 (블록/틱) = 조종사 이동 속도의 160% (이동 속도 속성 0.1 = 걷기 4.317m/s = 0.2158 블록/틱) */
    private static double baseSpeed(Player owner) {
        AttributeInstance a = owner.getAttribute(Attribute.MOVEMENT_SPEED);
        double attr = a == null ? 0.1 : Math.max(0.05, Math.min(0.3, a.getValue()));
        return attr * 2.1585 * SPEED_OF_PLAYER.d();
    }

    /** 바닥에서 AIR_GAP 이상 떠 있는지 (기체 바닥 아래 몇 칸이 비어 있는지) */
    private static boolean airborne(Location pos) {
        for (double d = 0.1; d <= AIR_GAP; d += 0.5) if (!pos.clone().add(0, -d, 0).getBlock().isPassable()) return false;
        return true;
    }

    private static void startCrash(Heli h) {
        h.crashing = true;
        h.throttle = 0;
        h.climb = 0;
        h.yawVel = 6;
        h.vel.setY(Math.min(h.vel.getY(), 0));
        World w = h.pos.getWorld();
        Location c = h.pos.clone().add(0, 1.2 * K, 0);
        w.spawnParticle(Particle.DUST, c, 60, 2.5 * K, 1, 2.5 * K, 0, CRASH_RED);
        w.spawnParticle(Particle.EXPLOSION, c, 3, 1, 0.5, 1, 0);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 1.4f);
        w.playSound(c, Sound.BLOCK_ANVIL_LAND, 1f, 0.6f);
    }

    /** 헬기에 탄 사람 = 3인칭 카메라 거리 +CAMERA_PLUS (내리면 원래대로) */
    private void updateCamera(Heli h) {
        java.util.Set<UUID> now = new java.util.HashSet<>();
        for (ItemDisplay seat : h.seats) for (Entity e : seat.getPassengers()) if (e instanceof Player pl) {
            now.add(pl.getUniqueId());
            if (h.cam.add(pl.getUniqueId())) setCamera(pl, true);
        }
        for (java.util.Iterator<UUID> it = h.cam.iterator(); it.hasNext(); ) {
            UUID id = it.next();
            if (now.contains(id)) continue;
            it.remove();
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) setCamera(pl, false);
        }
    }

    private void setCamera(Player p, boolean on) {
        AttributeInstance a = p.getAttribute(Attribute.CAMERA_DISTANCE);
        if (a == null) return;
        a.removeModifier(camKey);
        if (on) a.addModifier(new org.bukkit.attribute.AttributeModifier(camKey, CAMERA_PLUS, org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
    }

    /** 헬기 치움 (cooldown 초, normal = 정상적으로 떠남 연출) */
    private void dismiss(Player owner, State s, double cooldown, boolean normal) {
        Heli h = s.heli;
        if (h == null) return;
        s.heli = null;
        for (ItemDisplay a : h.seats) if (a != null) {
            for (Entity e : new ArrayList<>(a.getPassengers())) a.removePassenger(e);
            a.remove();
        }
        for (UUID id : h.cam) {
            Player pl = Bukkit.getPlayer(id);
            if (pl != null) setCamera(pl, false);
        }
        h.cam.clear();
        if (h.hit != null) h.hit.remove();
        if (h.body != null) h.body.remove();
        if (h.rotorUp != null) h.rotorUp.remove();
        if (h.rotorLow != null) h.rotorLow.remove();
        if (normal && h.pos != null) {
            h.pos.getWorld().spawnParticle(Particle.CLOUD, h.pos.clone().add(0, 1, 0), 30, 3, 1, 3, 0.05);
            h.pos.getWorld().playSound(h.pos, Sound.ENTITY_PHANTOM_FLAP, 1.5f, 0.7f);
        }
        if (owner != null && owner.isOnline() && cooldown > 0) plugin.getAbilityManager().setCooldown(owner, Cool.AB, cooldown);
    }

    private void destroy(Player owner, State s) {
        Heli h = s.heli;
        if (h == null) return;
        Location at = h.pos.clone().add(0, 1.5, 0);
        dismiss(owner, s, DESTROYED_COOLDOWN.d(), false);
        World w = at.getWorld();
        w.spawnParticle(Particle.EXPLOSION_EMITTER, at, 2, 1.5, 0.5, 1.5, 0);
        w.spawnParticle(Particle.FLAME, at, 80, 3, 1, 3, 0.08);
        w.spawnParticle(Particle.LARGE_SMOKE, at, 50, 3, 1.5, 3, 0.05);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 2f, 0.7f);
    }

    /** 헬기 판정 몸 : 맞은 피해 = 헬기 체력. 주인 · 불 · 낙하 등은 X */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onHeliDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Slime sl) || !sl.getScoreboardTags().contains(HELI_TAG)) return;
        event.setCancelled(true);
        switch (event.getCause()) {
            case FIRE, FIRE_TICK, LAVA, FALL, SUFFOCATION, DROWNING, CRAMMING, CONTACT, HOT_FLOOR, CAMPFIRE, FREEZE, WORLD_BORDER -> {
                return;
            }
            default -> {
            }
        }
        Map.Entry<UUID, State> own = ownerOf(sl);
        if (own == null) return;
        Entity src = event instanceof EntityDamageByEntityEvent ed ? ed.getDamager() : null;
        if (src instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        if (src != null && src.getUniqueId().equals(own.getKey())) {           // 내 헬기는 내가 못 때림 (안에서 조준점이 판정 몸에 걸려도 사격은 됨)
            if (src instanceof Player op && event.getCause() == EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
                State os = own.getValue();
                if (os.on) shoot(op, os, plugin.getAbilityManager());
            }
            return;
        }
        Heli h = own.getValue().heli;
        h.hp -= event.getDamage();
        h.pos.getWorld().spawnParticle(Particle.SMOKE, sl.getLocation().add(0, 1.5, 0), 6, 1, 0.5, 1, 0.02);
        h.pos.getWorld().playSound(sl.getLocation(), Sound.ENTITY_IRON_GOLEM_HURT, 0.8f, 0.6f);
        if (h.hp <= 0) destroy(Bukkit.getPlayer(own.getKey()), own.getValue());
    }

    private Map.Entry<UUID, State> ownerOf(Entity e) {
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Heli h = en.getValue().heli;
            if (h != null && (h.hit == e || h.body == e)) return en;
        }
        return null;
    }

    @EventHandler(ignoreCancelled = true)
    public void onSplit(SlimeSplitEvent event) {
        if (event.getEntity().getScoreboardTags().contains(HELI_TAG)) event.setCancelled(true);
    }

    @EventHandler
    public void onHeliDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Slime sl) || !sl.getScoreboardTags().contains(HELI_TAG)) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        Map.Entry<UUID, State> own = ownerOf(sl);
        if (own != null) destroy(Bukkit.getPlayer(own.getKey()), own.getValue());
    }

    /** 우클릭 = 탑승 (주인 = 조종석, 다른 사람 = 빈 자리) */
    @EventHandler(priority = EventPriority.HIGH)
    public void onBoard(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Entity e = event.getRightClicked();
        if (!e.getScoreboardTags().contains(HELI_TAG)) return;
        event.setCancelled(true);
        Map.Entry<UUID, State> own = ownerOf(e);
        if (own == null) return;
        Heli h = own.getValue().heli;
        Player p = event.getPlayer();
        if (!h.landed || p.isInsideVehicle()) return;
        boolean isOwner = p.getUniqueId().equals(own.getKey());
        for (int i = isOwner ? 0 : 1; i < (isOwner ? 1 : 4); i++) {
            if (h.seats[i].getPassengers().isEmpty()) {
                h.seats[i].addPassenger(p);
                p.playSound(p.getLocation(), Sound.BLOCK_IRON_DOOR_CLOSE, 0.7f, 1.3f);
                return;
            }
        }
    }

    // =========================================================================
    // 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            State s = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (s.reloadUntil > 0 && now >= s.reloadUntil) {
                s.reloadUntil = 0;
                if (p != null) {
                    s.ammo = maxAmmo(p);
                    s.infinity.start(p);
                    p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 0.9f, 1.3f);
                }
            }
            if (p == null) continue;
            if (Bukkit.getCurrentTick() % 20 == 0) {
                boolean flying = s.heli != null && s.heli.arrive == 0 && airborne(s.heli.pos);
                if (flying) {
                    s.fuel = Math.max(0, s.fuel - FUEL_DRAIN.d());
                    s.idleSec = 0;
                } else if (++s.idleSec >= FUEL_IDLE_SEC.i()) {
                    s.idleSec = FUEL_IDLE_SEC.i();
                    s.fuel = Math.min(100, s.fuel + FUEL_REGEN.d());
                }
            }
            if (s.heli != null) {
                if (!p.getWorld().equals(s.heli.pos.getWorld())) dismiss(p, s, DISMISS_COOLDOWN.d(), false);
                else tickHeli(p, s, s.heli);
            }
            if (s.on) updateAim(p, s);
        }
    }

    // =========================================================================
    // 아이템 보호 · 죽음 · 접속
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) unequip(p, s);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (ours(event.getCurrentItem()) || ours(event.getCursor())) event.setCancelled(true);
        else if (event.getHotbarButton() >= 0 && ours(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
        else if (event.getClick() == ClickType.SWAP_OFFHAND && ours(p.getInventory().getItemInMainHand())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (ours(event.getOldCursor())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        event.getDrops().removeIf(this::ours);
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.heli != null) dismiss(p, s, DISMISS_COOLDOWN.d(), false);
        if (!s.on) return;
        if (event.getKeepInventory()) {
            s.restoreOnRespawn = true;
            return;
        }
        s.on = false;
        resetAim(p, s);
        if (s.main != null) event.getDrops().add(s.main);
        s.main = null;
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        clearSaved(p);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        AbilityUtil.setStashed(p.getUniqueId(), false);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> unequip(p, s));
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onQuitEvent(PlayerQuitEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        if (s.on) unequip(p, s);
        if (s.heli != null) dismiss(p, s, 0, false);
        PlayerSpeed.clear(p, SRC_AIM);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        setCamera(p, false);
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (ours(inv.getItem(i))) inv.setItem(i, null);
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        if (!pdc.has(savedSlot, PersistentDataType.INTEGER)) return;
        int slot = pdc.getOrDefault(savedSlot, PersistentDataType.INTEGER, 0);
        byte[] main = pdc.get(savedMain, PersistentDataType.BYTE_ARRAY);
        if (main != null) {
            ItemStack it = ItemStack.deserializeBytes(main);
            ItemStack cur = inv.getItem(slot);
            if (cur == null || cur.getType().isAir()) inv.setItem(slot, it);
            else giveOrDrop(p, it);
        }
        clearSaved(p);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null && en.getValue().on) unequip(p, en.getValue());
            dismiss(p, en.getValue(), 0, false);
        }
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return null;
        long now = System.currentTimeMillis();
        List<Component> parts = new ArrayList<>();
        if (s.on) {
            if (s.reloadUntil > 0) parts.add(Component.text(String.format("재장전 %.1fs", (s.reloadUntil - now) / 1000.0), NamedTextColor.GRAY));
            else parts.add(Component.text(s.ammo + "/" + maxAmmo(p), s.ammo > 0 ? NamedTextColor.WHITE : NamedTextColor.RED)
                    .append(Component.text(s.ammo > 0 ? "" : " | 재장전 Q", NamedTextColor.GRAY)));
            if (s.aim) parts.add(s.aimU < 1 ? Component.text(String.format("조준 %.1fs", (1 - s.aimU) * AIM_TICKS / 20.0), NamedTextColor.GRAY) : Component.text("조준", RED));
            else if (s.aimU > 0) parts.add(Component.text(String.format("내리는 중 %.1fs", s.aimU * AIM_TICKS / 20.0), NamedTextColor.GRAY));
        } else if (s.reloadUntil > 0) {
            parts.add(Component.text(String.format("재장전 %.1fs", (s.reloadUntil - now) / 1000.0), NamedTextColor.GRAY));
        }
        if (s.heli != null) {
            parts.add(Component.text(String.format("헬기 %d%%", Math.max(0, Math.round(s.heli.hp / s.heli.maxHp * 100))), NamedTextColor.AQUA));
            parts.add(Component.text(String.format("연료 %d%%", Math.round(s.fuel)), s.fuel > 20 ? NamedTextColor.WHITE : NamedTextColor.RED));
        } else {
            double cd = m.get(p, Cool.AB);
            if (cd > 0) parts.add(Component.text("헬기 " + Cool.format(cd) + "s", NamedTextColor.GRAY));
            else if (s.on && now - s.equippedAt >= HELI_ARM_MS.l()) parts.add(Component.text("F - 헬기", NamedTextColor.WHITE));
            if (s.on && s.fuel < 100) parts.add(Component.text(String.format("연료 %d%%", Math.round(s.fuel))
                    + (s.idleSec < FUEL_IDLE_SEC.i() ? String.format(" (충전까지 %d초)", FUEL_IDLE_SEC.i() - s.idleSec) : " 충전 중"), NamedTextColor.GRAY));
        }
        if (parts.isEmpty()) return null;
        Component out = parts.get(0);
        for (int i = 1; i < parts.size(); i++) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(parts.get(i));
        return out;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            if (s.on) unequip(p, s);
            PlayerSpeed.clear(p, SRC_AIM);
        }
        dismiss(p, s, 0, false);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && s.on) unequip(p, s);
        dismiss(p, s, 0, false);
    }

    @Override
    public void interrupt(Player p) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) setAim(p, s, false);
    }
}
