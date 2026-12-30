package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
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
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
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
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 71번 - 루나리
 *   [앉기 + F] 무기 장착 상태 (UI 표시 X). 1초 뒤부터 F = 스스로 끝내기.
 *   다섯 무기 (만월 · 절단 · 중력 · 화염 · 반월) 중 두 개를 들고 (주무기 / 보조무기), 나머지 셋은 대기열.
 *   - 좌클릭 = 주무기 평타, 우클릭 = 위상변환 (주·보조 교체, 0.75초 동안 공격 X), Q = 주무기의 무기 스킬 (쿨타임 15초, cool_ab)
 *   - 무기마다 탄환 50 (따로). 주무기 탄환을 다 쓰면 대기열 맨 앞 무기로 바뀌고, 다 쓴 무기는 탄환을 채워 대기열 맨 뒤로
 *   - 무기를 쓰면 (평타·스킬) 2초 동안 달릴 수 없음
 *   - 보조무기 특성 : 일부 무기 스킬이 맞은 대상에게 "보조무기 특성" 을 적용 (아래 무기별)
 *   UI : "만월(총) 50발 | 무기스킬 : 0.0s | 보조무기 : 절단(검)"
 *
 *   만월 (총) : 0.6초, 초당 100m 투사체 (150m), 60%.  스킬 = 0.5초 선딜 (평타 X) → 탄환 10, 초당 200m 투사체 60% + 보조무기 특성
 *            보조 특성 = [표식] : 표식이 있는 대상을 주무기 평타로 맞히면 만월이 바로 1회 100% (탄환 X, 이 피해는 보조 특성 X)
 *   절단 (검) : 0.5초, 투사체 X (30m 안 바라보는 대상 바로 맞음), 60%, 3초마다 1번 체력 1칸 회복.
 *            스킬 = 1.75초 동안 0.15초마다 가장 가까운 대상 (30m) 에 절단 + 보조무기 평타, 절단 피해 25% 회복, 간격당 탄환 2, 이동 속도 +30%
 *            보조 특성 = 절단 1회 25% + 내 체력 10% 회복
 *   중력 (총) : 1초, 초당 40m 투사체, 80% + 구속 I 3초.  스킬 = 보조 X, 나 0.3초 정지, 최근 6초 안에 중력으로 맞힌 대상 2초 속박 + 100%, 탄환 10
 *            보조 특성 = 중력포 1회 (100% + 구속 I 3초)
 *   화염 (총) : 0.75초, 관통 120%, 대상에 맞거나 15m 가면 부채꼴로 퍼짐.  스킬 = 10m 부채꼴, 맞은 대상에 보조무기 특성
 *            보조 특성 = 불태움 + 30% 1회, 그 대상 뒤로 부채꼴 피해 1회
 *   반월 (검) : 최대 50m, 나갈 때 초당 35m · 돌아올 때 초당 20m (공격속도에 비례), 돌아와야 다음 공격. 200% 에서 1m 당 3% 감소.
 *            스킬 = 포탑 (1×1) : 6m 안에 엔티티가 있으면 보조무기 평타, 없으면 4초 세고 사라짐
 *            보조 특성 = 벽을 뚫고 따라가는 반월검 5개
 *
 *   무기 모양 = 블록 디스플레이 (리소스팩 X) : Claude 가 디자인한 오리지널 무기 (tools/lunari_weapon_gen.py → resources/models/lunari_*.txt, 무기당 큐브 50~80개).
 *     손에 든 아이템은 모양을 숨기고 (item_model minecraft:air) 손 앞에 블록 모델을 그림. 총 (만월·중력·화염) 은 장전된 석궁으로 석궁 자세, 검 (절단·반월) 은 보통 자세
 *     날아가는 반월검 · 추적 반월검 = 가벼운 모델 (lunari_half_lite), 포탑 머리 = 원래 모델
 *   피해 기준 공격력 = 무기 장착 상태에 들어가기 직전 들고 있던 무기 (69·70번과 같음)
 */
public class Ability71_Lunari implements Ability, Listener {

    // ===== 공통 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MULTI_RATIO = Patch.of(71, "basic", "multi_ratio", 0.75, "다중 발사 : 총 평타 두 발 다 75% (25% 감소)");
    private static final Patch.Val MULTI_DELAY_TICKS = Patch.ofInt(71, "basic", "multi_delay_ticks", 2, "다중 발사 : 0.1초 안에 한 번 더");
    private static final Patch.Val AMMO = Patch.ofInt(71, "sit F", "ammo", 50, "AMMO");
    private static final Patch.Val SWAP_MS = Patch.ofInt(71, "sit F", "swap_ms", 750, "SWAP_MS");
    private static final Patch.Val NO_SPRINT_MS = Patch.ofInt(71, "sit F", "no_sprint_ms", 2000, "NO_SPRINT_MS");
    private static final Patch.Val SKILL_COOLDOWN = Patch.of(71, "sit F", "skill_cooldown", 15.0, "SKILL_COOLDOWN");
    private static final Patch.Val SKILL_AMMO = Patch.ofInt(71, "sit F", "skill_ammo", 10, "화염·반월 스킬 탄환 — 임의로 정한 값 (만월·중력과 같게)");
    private static final Patch.Val MARK_MS = Patch.ofInt(71, "sit F", "mark_ms", 8000, "표식 유지 — 임의로 정한 값");
    private static final Patch.Val GRAV_MEMORY_MS = Patch.ofInt(71, "sit F", "grav_memory_ms", 6000, "GRAV_MEMORY_MS");
    private static final Patch.Val MOON_DMG = Patch.of(71, "full moon (gun)", "moon_dmg", 0.6, "MOON_DMG");
    private static final Patch.Val MOON_SPEED = Patch.of(71, "full moon (gun)", "moon_speed", 100.0 / 20, "MOON_SPEED");
    private static final Patch.Val MOON_RANGE = Patch.of(71, "full moon (gun)", "moon_range", 150, "MOON_RANGE");
    private static final Patch.Val MOON_SKILL_DMG = Patch.of(71, "full moon (gun)", "moon_skill_dmg", 0.6, "스킬 피해 — 임의로 정한 값");
    private static final Patch.Val MOON_SKILL_SPEED = Patch.of(71, "full moon (gun)", "moon_skill_speed", 200.0 / 20, "스킬 피해 — 임의로 정한 값");
    private static final Patch.Val MOON_SKILL_WINDUP = Patch.ofInt(71, "full moon (gun)", "moon_skill_windup", 10, "MOON_SKILL_WINDUP");
    private static final Patch.Val MARK_DMG = Patch.of(71, "full moon (gun)", "mark_dmg", 1.0, "MARK_DMG");
    private static final Patch.Val CUT_DMG = Patch.of(71, "cut (sword)", "cut_dmg", 0.6, "CUT_DMG");
    private static final Patch.Val CUT_RANGE = Patch.of(71, "cut (sword)", "cut_range", 30, "CUT_RANGE");
    private static final Patch.Val CUT_HEAL = Patch.of(71, "cut (sword)", "cut_heal", 2.0, "1칸");
    private static final Patch.Val CUT_HEAL_GAP_MS = Patch.ofInt(71, "cut (sword)", "cut_heal_gap_ms", 3000, "CUT_HEAL_GAP_MS");
    private static final Patch.Val CUT_SKILL_TICKS = Patch.ofInt(71, "cut (sword)", "cut_skill_ticks", 35, "1.75초, 0.15초");
    private static final Patch.Val CUT_SKILL_GAP = Patch.ofInt(71, "cut (sword)", "cut_skill_gap", 3, "1.75초, 0.15초");
    private static final Patch.Val CUT_SKILL_LIFESTEAL = Patch.of(71, "cut (sword)", "cut_skill_lifesteal", 0.25, "CUT_SKILL_LIFESTEAL");
    private static final Patch.Val CUT_SKILL_SPEED = Patch.of(71, "cut (sword)", "cut_skill_speed", 0.30, "CUT_SKILL_SPEED");
    private static final Patch.Val CUT_TRAIT_DMG = Patch.of(71, "cut (sword)", "cut_trait_dmg", 0.25, "CUT_TRAIT_DMG");
    private static final Patch.Val CUT_TRAIT_HEAL = Patch.of(71, "cut (sword)", "cut_trait_heal", 0.10, "CUT_TRAIT_HEAL");
    private static final Patch.Val GRAV_DMG = Patch.of(71, "gravity (gun)", "grav_dmg", 0.8, "사거리 — 임의로 정한 값");
    private static final Patch.Val GRAV_SPEED = Patch.of(71, "gravity (gun)", "grav_speed", 40.0 / 20, "사거리 — 임의로 정한 값");
    private static final Patch.Val GRAV_RANGE = Patch.of(71, "gravity (gun)", "grav_range", 60, "사거리 — 임의로 정한 값");
    private static final Patch.Val GRAV_SLOW = Patch.of(71, "gravity (gun)", "grav_slow", 0.15, "구속 I = 15% (플레이어는 시야 변화 없이)");
    private static final Patch.Val GRAV_SLOW_TICKS = Patch.ofInt(71, "gravity (gun)", "grav_slow_ticks", 60, "GRAV_SLOW_TICKS");
    private static final Patch.Val GRAV_SELF_STOP_TICKS = Patch.ofInt(71, "gravity (gun)", "grav_self_stop_ticks", 6, "GRAV_SELF_STOP_TICKS");
    private static final Patch.Val GRAV_ROOT_MS = Patch.ofInt(71, "gravity (gun)", "grav_root_ms", 2000, "GRAV_ROOT_MS");
    private static final Patch.Val GRAV_SKILL_DMG = Patch.of(71, "gravity (gun)", "grav_skill_dmg", 1.0, "GRAV_SKILL_DMG");
    private static final Patch.Val GRAV_TRAIT_DMG = Patch.of(71, "gravity (gun)", "grav_trait_dmg", 1.0, "GRAV_TRAIT_DMG");
    private static final Patch.Val FIRE_DMG = Patch.of(71, "fire (gun)", "fire_dmg", 1.2, "투사체 속도 — 임의로 정한 값");
    private static final Patch.Val FIRE_SPEED = Patch.of(71, "fire (gun)", "fire_speed", 30.0 / 20, "투사체 속도 — 임의로 정한 값");
    private static final Patch.Val FIRE_BURST_AT = Patch.of(71, "fire (gun)", "fire_burst_at", 15, "투사체 속도 — 임의로 정한 값");
    private static final Patch.Val FIRE_CONE_LEN = Patch.of(71, "fire (gun)", "fire_cone_len", 6, "퍼지는 부채꼴 — 임의로 정한 값");
    private static final Patch.Val FIRE_CONE_DEG = Patch.of(71, "fire (gun)", "fire_cone_deg", 60, "퍼지는 부채꼴 — 임의로 정한 값");
    private static final Patch.Val FIRE_SKILL_DMG = Patch.of(71, "fire (gun)", "fire_skill_dmg", 1.2, "각도·피해 — 임의로 정한 값");
    private static final Patch.Val FIRE_SKILL_LEN = Patch.of(71, "fire (gun)", "fire_skill_len", 10, "각도·피해 — 임의로 정한 값");
    private static final Patch.Val FIRE_SKILL_DEG = Patch.of(71, "fire (gun)", "fire_skill_deg", 70, "각도·피해 — 임의로 정한 값");
    private static final Patch.Val FIRE_TRAIT_DMG = Patch.of(71, "fire (gun)", "fire_trait_dmg", 0.3, "뒤 부채꼴 — 임의로 정한 값");
    private static final Patch.Val FIRE_TRAIT_CONE_DMG = Patch.of(71, "fire (gun)", "fire_trait_cone_dmg", 0.5, "뒤 부채꼴 — 임의로 정한 값");
    private static final Patch.Val FIRE_TRAIT_CONE_LEN = Patch.of(71, "fire (gun)", "fire_trait_cone_len", 5, "뒤 부채꼴 — 임의로 정한 값");
    private static final Patch.Val HALF_DMG = Patch.of(71, "half moon (sword)", "half_dmg", 2.0, "HALF_DMG");
    private static final Patch.Val HALF_FALLOFF = Patch.of(71, "half moon (sword)", "half_falloff", 0.03, "HALF_FALLOFF");
    private static final Patch.Val HALF_RANGE = Patch.of(71, "half moon (sword)", "half_range", 50, "기획 35 · 20 → 더 빠르게 (사용자 요청, 값은 임의)");
    private static final Patch.Val HALF_OUT = Patch.of(71, "half moon (sword)", "half_out", 50.0 / 20, "기획 35 · 20 → 더 빠르게 (사용자 요청, 값은 임의)");
    private static final Patch.Val HALF_BACK = Patch.of(71, "half moon (sword)", "half_back", 30.0 / 20, "기획 35 · 20 → 더 빠르게 (사용자 요청, 값은 임의)");
    private static final Patch.Val HALF_RETHROW_MS = Patch.ofInt(71, "half moon (sword)", "half_rethrow_ms", 1500, "이만큼 지나도 안 돌아오면 하나 더 던질 수 있음");
    private static final Patch.Val TURRET_RADIUS = Patch.of(71, "half moon (sword)", "turret_radius", 6, "TURRET_RADIUS");
    private static final Patch.Val TURRET_IDLE_MS = Patch.ofInt(71, "half moon (sword)", "turret_idle_ms", 4000, "TURRET_IDLE_MS");
    private static final Patch.Val TURRET_MAX_MS = Patch.ofInt(71, "half moon (sword)", "turret_max_ms", 30000, "최대 유지 — 임의로 정한 값");
    private static final Patch.Val HALF_TRAIT_COUNT = Patch.ofInt(71, "half moon (sword)", "half_trait_count", 5, "HALF_TRAIT_COUNT");
    private static final Patch.Val HALF_TRAIT_DMG = Patch.of(71, "half moon (sword)", "half_trait_dmg", 0.4, "추적 반월검 1개 피해 — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final long EXIT_DELAY_MS = 1000;

    // ===== 손에 든 블록 모델 (눈 기준 앞 · 오른쪽 · 아래, 블록) — 임의로 정한 값 =====
    // 모델 원점 = 손잡이 (tools/lunari_weapon_gen.py) → 손 위치에 손잡이가 오게
    private static final double GUN_FWD = 0.32, GUN_RIGHT = 0.22, GUN_DOWN = 0.28;
    private static final double SWORD_FWD = 0.3, SWORD_RIGHT = 0.4, SWORD_DOWN = 0.5, SWORD_TILT = -25;   // 검은 앞쪽 위로 25도
    private static final Quaternionf DISC_FLAT = new Quaternionf().rotateZ((float) Math.toRadians(90));      // 반월 모델 면을 바닥과 나란히

    // ===== 무기 =====
    private enum W {
        MOON("만월", "총", "moonlit:01_moonlit_sniper", 600),
        CUT("절단", "검", "moonlit:02_crimson_scythe", 500),
        GRAV("중력", "총", "moonlit:03_void_cannon", 1000),
        FIRE("화염", "총", "moonlit:04_azure_flame", 750),
        HALF("반월", "검", "moonlit:05_lunar_chakram", 0);   // 반월은 돌아와야 다음 공격

        final String name, kind, model;
        final long interval;

        W(String name, String kind, String model, long interval) {
            this.name = name;
            this.kind = kind;
            this.model = model;
            this.interval = interval;
        }

        String label() {
            return name + "(" + kind + ")";
        }

        boolean gun() {
            return kind.equals("총");
        }
    }

    // 만월
    // 절단
    // 중력
    // 화염
    private static final double CONE_VERT_DEG = 20;           // 부채꼴 위아래 폭 (±) — 임의로 정한 값
    // 반월

    private static final class State {
        boolean active;
        long enteredAt;
        W main = W.MOON, off = W.CUT;
        final Deque<W> queue = new ArrayDeque<>(List.of(W.GRAV, W.FIRE, W.HALF));
        final EnumMap<W, Integer> ammo = new EnumMap<>(W.class);
        final EnumMap<W, Long> skillReady = new EnumMap<>(W.class);   // 무기별 무기스킬 쿨타임 (이 시각부터 사용 가능)
        long swapUntil;
        long nextAttack;
        long busyUntil;              // 만월 스킬 선딜 등 (평타 X)
        long noSprintUntil;
        long lastCutHeal;
        int halfOut;                 // 아직 안 돌아온 반월 수
        long halfThrownAt;           // 마지막으로 던진 시각
        double atk = -1;
        ItemStack[] saved;
        int savedHeld;
        boolean restoreOnRespawn;
        BukkitRunnable task;
        CubeModel.Instance held;     // 손 앞 블록 모델
        W heldW;

        State() {
            for (W w : W.values()) ammo.put(w, AMMO.i());
        }
    }

    private static final class Turret {
        UUID owner;
        Location at;
        BlockDisplay base;
        CubeModel.Instance head;
        long born, lastSeen, nextShot;
        W weapon;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey itemKey, reachKey;
    private final HotbarStash hotbar;
    private final Map<UUID, State> states = new HashMap<>();
    private record MoonMark(long until, double damageMult) {}

    private final Map<UUID, Map<UUID, MoonMark>> marks = new HashMap<>();       // 주인 → (대상 → 표식 끝 시각)
    private final Map<UUID, Map<UUID, Long>> gravHits = new HashMap<>();    // 주인 → (대상 → 중력으로 맞힌 시각)
    private final Map<UUID, Long> slowUntil = new HashMap<>();              // 구속 (플레이어, PlayerSpeed)
    private final List<Turret> turrets = new ArrayList<>();
    private final Set<Entity> liveEntities = new HashSet<>();
    private final Set<CubeModel.Instance> liveModels = new HashSet<>();
    private final EnumMap<W, CubeModel> models = new EnumMap<>(W.class);
    private final CubeModel halfLite;
    private final Set<BukkitRunnable> liveTasks = new HashSet<>();

    public Ability71_Lunari(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "lunari_weapon");
        this.reachKey = new NamespacedKey(plugin, "lunari_reach");
        this.hotbar = new HotbarStash(plugin, "lunari_saved", "lunari_held", this::isOurItem);
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        models.put(W.MOON, CubeModel.load(plugin, "models/lunari_moon.txt"));
        models.put(W.CUT, CubeModel.load(plugin, "models/lunari_cut.txt"));
        models.put(W.GRAV, CubeModel.load(plugin, "models/lunari_grav.txt"));
        models.put(W.FIRE, CubeModel.load(plugin, "models/lunari_fire.txt"));
        models.put(W.HALF, CubeModel.load(plugin, "models/lunari_half.txt"));
        halfLite = CubeModel.load(plugin, "models/lunari_half_lite.txt");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickWorld();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 71;
    }

    @Override
    public String name() {
        return "루나리";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean active(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.active;
    }

    private double atk(Player p) {
        State s = states.get(p.getUniqueId());
        return s != null && s.atk >= 0 ? s.atk : StatBridge.getAttackDamage(p);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.active) {
            if (System.currentTimeMillis() - s.enteredAt >= EXIT_DELAY_MS) exit(player, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(player)) return false;
        enter(player, s);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.active) return false;
        basicAttack(player, s);
        return true;
    }

    /** 우클릭 = 위상변환 (주·보조 교체) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.active) return false;
        if (!manager.isFreshRightClick(player)) return true;
        long now = System.currentTimeMillis();
        if (now < s.swapUntil) return true;
        s.swapUntil = now + SWAP_MS.l();
        player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.4f);
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player q = Bukkit.getPlayer(uuid);
            if (q == null || !s.active) return;
            W t = s.main;
            s.main = s.off;
            s.off = t;
            refreshItem(q, s);
            q.playSound(q.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 0.8f, 1.3f);
        }, SWAP_MS.l() / 50);
        return true;
    }

    /** Q = 무기 스킬 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!isOurItem(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
        State s = states.get(p.getUniqueId());
        if (s != null && s.active) skill(p, s);
    }

    // =========================================================================
    // 무기 장착 상태
    // =========================================================================

    private void enter(Player p, State s) {
        s.atk = StatBridge.getAttackDamage(p);
        s.saved = hotbar.save(p);
        s.savedHeld = p.getInventory().getHeldItemSlot();
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, null);
        p.getInventory().setHeldItemSlot(0);
        s.active = true;
        s.enteredAt = System.currentTimeMillis();
        s.halfOut = 0;
        refreshItem(p, s);
        setReach(p, false);
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.6f);
        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.03);
        UUID uuid = p.getUniqueId();
        s.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = Bukkit.getPlayer(uuid);
                if (q == null || !s.active) {
                    cancel();
                    return;
                }
                if (plugin.getAbilityManager().getAbility(q) != Ability71_Lunari.this || q.isDead()) {
                    exit(q, s);
                    return;
                }
                if (System.currentTimeMillis() < s.noSprintUntil && q.isSprinting()) q.setSprinting(false);
                if (q.getInventory().getHeldItemSlot() != 0) q.getInventory().setHeldItemSlot(0);
                updateHeld(q, s);
                plugin.getAbilityManager().showActionBar(q);
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void exit(Player p, State s) {
        if (!s.active) return;
        s.active = false;
        if (s.task != null) s.task.cancel();
        s.task = null;
        setReach(p, true);
        removeHeld(s);
        PlayerSpeed.clear(p, "lunari_cut");
        Root.release(p, "lunari_stop");
        hotbar.restore(p, s.saved, s.savedHeld);
        s.saved = null;
        p.playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.6f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 손에 든 무기 아이템 = 지금 주무기 */
    private void refreshItem(Player p, State s) {
        p.getInventory().setItem(0, weaponItem(s.main));
    }

    /** 손 앞 블록 모델 : 주무기가 바뀌면 다시 만들고, 매 틱 시선을 따라감. 반월을 던진 동안은 손에 없음 */
    private void updateHeld(Player p, State s) {
        W want = (s.main == W.HALF && s.halfOut > 0) ? null : s.main;
        if (want != s.heldW || (s.held != null && s.held.location().getWorld() != p.getWorld())) {
            removeHeld(s);
            s.heldW = want;
            CubeModel m = want == null ? null : models.get(want);
            if (m != null && !m.isEmpty()) {
                s.held = m.spawn(heldLoc(p, want), heldRot(p, want), 1f, new Vector3f(), 1.5f);
                liveModels.add(s.held);
            }
        }
        if (s.held == null || want == null) return;
        s.held.moveTo(heldLoc(p, want));
        s.held.pose(heldRot(p, want), 1f, 1);
    }

    private void removeHeld(State s) {
        if (s.held != null) {
            s.held.remove();
            liveModels.remove(s.held);
        }
        s.held = null;
        s.heldW = null;
    }

    private static Location heldLoc(Player p, W w) {
        Location eye = p.getEyeLocation();
        boolean gun = w.gun();
        Quaternionf q = CubeModel.look(eye.getYaw(), gun ? eye.getPitch() : 0);
        Vector3f local = gun ? new Vector3f((float) -GUN_RIGHT, (float) -GUN_DOWN, (float) GUN_FWD)
                : new Vector3f((float) -SWORD_RIGHT, (float) -SWORD_DOWN, (float) SWORD_FWD);
        Vector3f off = q.transform(local);
        return eye.clone().add(off.x, off.y, off.z);
    }

    /** 모델 앞 = +Z (변환기에서 맞춤) → 총은 시선 방향, 검은 좌우만 따라가고 앞쪽 위로 기울임 */
    private static Quaternionf heldRot(Player p, W w) {
        Location eye = p.getEyeLocation();
        if (w.gun()) return CubeModel.look(eye.getYaw(), eye.getPitch());
        return CubeModel.look(eye.getYaw(), (float) SWORD_TILT);
    }

    /** 무기 아이템 : 모양은 숨김 (블록 모델을 따로 그림). 총은 장전된 석궁 (팔을 앞으로 드는 자세) */
    private ItemStack weaponItem(W w) {
        ItemStack it;
        if (w.gun()) {
            it = new ItemStack(Material.CROSSBOW);
            CrossbowMeta cm = (CrossbowMeta) it.getItemMeta();
            cm.addChargedProjectile(new ItemStack(Material.ARROW));
            it.setItemMeta(cm);
        } else {
            it = new ItemStack(Material.NETHERITE_SWORD);
        }
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text(w.label(), NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        meta.setItemModel(NamespacedKey.minecraft("air"));
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, w.name());
        it.setItemMeta(meta);
        return it;
    }

    private boolean isOurItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.STRING);
    }

    /** 상호작용 거리 0 (블록을 보고 좌클릭해도 평타) */
    private void setReach(Player p, boolean normal) {
        for (Attribute a : new Attribute[]{Attribute.BLOCK_INTERACTION_RANGE, Attribute.ENTITY_INTERACTION_RANGE}) {
            AttributeInstance inst = p.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(reachKey);
            if (!normal) inst.addModifier(new AttributeModifier(reachKey, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    // ===== 탄환 · 무기 순환 =====

    /** n 발 쓰기. 다 쓰면 대기열 맨 앞 무기로 교체 (다 쓴 무기는 채워서 맨 뒤로) */
    private void useAmmo(Player p, State s, int n) {
        int left = Math.max(0, s.ammo.get(s.main) - n);
        s.ammo.put(s.main, left);
        if (left > 0) return;
        W spent = s.main;
        s.ammo.put(spent, AMMO.i());
        s.queue.addLast(spent);
        s.main = s.queue.pollFirst();
        if (spent == W.HALF) s.halfOut = 0;
        refreshItem(p, s);
        p.playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.8f, 1.4f);
        plugin.getAbilityManager().flash(p, Component.text("주무기 → " + s.main.label(), NamedTextColor.AQUA), 1.5);
    }

    private void usedWeapon(State s) {
        s.noSprintUntil = System.currentTimeMillis() + NO_SPRINT_MS.l();
    }

    @EventHandler(ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (event.isSprinting() && s != null && s.active && System.currentTimeMillis() < s.noSprintUntil) event.setCancelled(true);
    }

    // =========================================================================
    // 평타
    // =========================================================================

    private void basicAttack(Player p, State s) {
        long now = System.currentTimeMillis();
        if (now < s.swapUntil || now < s.busyUntil || now < s.nextAttack) return;
        W w = s.main;
        // 반월 : 돌아와야 다음 공격. 단 던진 지 1.5초가 지나도 안 돌아왔으면 하나 더 던질 수 있음
        if (w == W.HALF && s.halfOut > 0 && now - s.halfThrownAt < HALF_RETHROW_MS.l()) return;
        s.nextAttack = now + org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(p, w.interval);   // 공격속도 (2026-12-01)
        if (w != W.FIRE) AbilityUtil.useWear(p, null);   // 원거리 평타 = 쓸 때 내구도
        usedWeapon(s);
        boolean gun = w == W.MOON || w == W.GRAV || w == W.FIRE;
        boolean multi = gun && AbilityUtil.multishot(p) && s.ammo.get(w) >= 2;   // 다중 발사 : 한 발 더 써서 0.1초 뒤 한 번 더, 두 발 다 75%
        double m = multi ? MULTI_RATIO.d() : 1;
        switch (w) {
            case CUT -> cutBasic(p, s);
            case HALF -> halfBasic(p, s);
            default -> gunBasic(p, s, w, m);
        }
        playShot(p, w);
        useAmmo(p, s, 1);
        if (multi) {
            UUID id = p.getUniqueId();
            BukkitRunnable r = new BukkitRunnable() {
                @Override
                public void run() {
                    liveTasks.remove(this);
                    Player q = Bukkit.getPlayer(id);
                    State st = states.get(id);
                    if (q == null || q.isDead() || st != s || !s.active || s.main != w) return;
                    gunBasic(q, s, w, m);
                    playShot(q, w);
                    useAmmo(q, s, 1);
                }
            };
            liveTasks.add(r);
            r.runTaskLater(plugin, MULTI_DELAY_TICKS.i());
        }
    }

    /** 총 평타 (만월 · 중력 · 화염), m = 피해 배율 */
    private void gunBasic(Player p, State s, W w, double m) {
        switch (w) {
            case MOON -> shoot(p, MOON_SPEED.d(), MOON_RANGE.d(), 0.3, false, Color.fromRGB(180, 220, 255),
                    (t, at, damageMult) -> hitBasic(p, s, t, MOON_DMG.d() * damageMult * m, w));
            case GRAV -> shoot(p, GRAV_SPEED.d(), GRAV_RANGE.d(), 0.4, false, Color.fromRGB(120, 60, 200),
                    (t, at, damageMult) -> {
                        hitBasic(p, s, t, GRAV_DMG.d() * damageMult * m, w);
                        gravEffect(p, t);
                    });
            case FIRE -> fireBasic(p, s, m);
            default -> { }
        }
    }

    private static void playShot(Player p, W w) {
        World wd = p.getWorld();
        Location l = p.getEyeLocation();
        switch (w) {
            case MOON -> {
                wd.playSound(l, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0f, 0.7f);
                wd.playSound(l, Sound.BLOCK_AMETHYST_BLOCK_HIT, 0.8f, 1.6f);
            }
            case CUT -> wd.playSound(l, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 1.3f);
            case GRAV -> wd.playSound(l, Sound.ENTITY_ENDERMAN_TELEPORT, 0.6f, 0.5f);
            case FIRE -> wd.playSound(l, Sound.ENTITY_BLAZE_SHOOT, 0.8f, 1.2f);
            case HALF -> wd.playSound(l, Sound.ITEM_TRIDENT_THROW, 0.9f, 1.4f);
        }
    }

    /** 평타가 맞음 : 피해 + 표식이 있으면 만월 1회 */
    private void hitBasic(Player p, State s, LivingEntity t, double ratio, W w) {
        damage(p, t, atk(p) * ratio, switch (w) {
            case MOON, GRAV, HALF -> AbilityUtil.Kind.PROJECTILE;
            case CUT -> AbilityUtil.Kind.HITSCAN;
            default -> AbilityUtil.Kind.ATTACK;
        });
        consumeMark(p, t);
    }

    private void consumeMark(Player p, LivingEntity t) {
        Map<UUID, MoonMark> m = marks.get(p.getUniqueId());
        if (m == null) return;
        MoonMark mark = m.remove(t.getUniqueId());
        if (mark == null || mark.until() < System.currentTimeMillis()) return;
        try (var look = DamageLook.special(p)) {
            damage(p, t, atk(p) * MARK_DMG.d() * mark.damageMult());
        }
        t.getWorld().spawnParticle(Particle.END_ROD, t.getLocation().add(0, t.getHeight() / 2, 0), 15, 0.3, 0.4, 0.3, 0.1);
        t.getWorld().playSound(t.getLocation(), Sound.BLOCK_AMETHYST_CLUSTER_BREAK, 1.0f, 1.6f);
    }

    private void damage(Player p, LivingEntity t, double amount) {
        damage(p, t, amount, AbilityUtil.Kind.ATTACK);
    }

    private void damage(Player p, LivingEntity t, double amount, AbilityUtil.Kind kind) {
        if (amount <= 0 || t.isDead()) return;
        t.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(t, amount, p, kind);
    }

    // ----- 절단 : 30m 안 바라보는 대상 바로 -----

    /** 절단 평타 = 히트스캔 : 바라보는 대상 (30m) 에 바로 피해 + 대상 위에서 아래로 빨간 베기 */
    private void cutBasic(Player p, State s) {
        LivingEntity t = lookTarget(p, CUT_RANGE.d());
        if (t == null) return;
        hitBasic(p, s, t, CUT_DMG.d(), W.CUT);
        cutHeal(p, s);
        cutSlash(t, p.getEyeLocation().toVector());
    }

    /**
     * 빨간 베기 연출 : 대상 몸 앞 (보는 쪽) 에서 위 → 아래로 휘어지는 선이 3틱 동안 그어짐 (오른쪽 위 → 왼쪽 아래, 살짝 휨).
     * from = 공격한 쪽 위치 (그쪽을 향한 면에 그려짐)
     */
    private void cutSlash(LivingEntity t, Vector from) {
        World w = t.getWorld();
        Vector c = t.getLocation().add(0, t.getHeight() * 0.55, 0).toVector();
        Vector view = c.clone().subtract(from).setY(0);
        if (view.lengthSquared() < 1e-4) view = new Vector(0, 0, 1);
        view.normalize();
        Vector side = new Vector(-view.getZ(), 0, view.getX());            // 보는 사람 기준 오른쪽
        Vector front = view.clone().multiply(-(t.getWidth() / 2 + 0.15));  // 몸 앞쪽 (보는 쪽)
        double h = t.getHeight() * 0.6 + 0.45, wd = Math.max(0.5, t.getWidth() * 0.9);
        Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(230, 20, 40), 1.3f);
        Particle.DustOptions dark = new Particle.DustOptions(Color.fromRGB(120, 0, 20), 1.0f);
        Particle.DustOptions hot = new Particle.DustOptions(Color.fromRGB(255, 140, 150), 0.8f);
        final int steps = 3;
        BukkitRunnable r = new BukkitRunnable() {
            int k;

            @Override
            public void run() {
                if (k >= steps + 2) {
                    cancel();
                    liveTasks.remove(this);
                    return;
                }
                // 이번 틱에 새로 그어지는 구간 + 지난 구간은 어둡게 남음
                for (double sp = 0; sp <= Math.min(1, (k + 1) / (double) steps); sp += 0.035) {
                    boolean fresh = sp >= k / (double) steps;
                    double y = h * (0.5 - sp);                                   // 위 → 아래
                    double x = wd * (0.45 - sp * 0.9) + Math.sin(Math.PI * sp) * 0.18;   // 오른쪽 위 → 왼쪽 아래, 살짝 휨
                    Vector pt = c.clone().add(front).add(side.clone().multiply(x)).add(new Vector(0, y, 0));
                    Particle.DustOptions d = k >= steps ? dark : (fresh ? red : dark);
                    w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0.01, 0.01, 0.01, 0, d);
                    if (fresh && k < steps) {
                        w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0.03, 0.03, 0.03, 0, hot);
                    }
                }
                if (k == steps - 1) {
                    Vector mid = c.clone().add(front);
                    w.spawnParticle(Particle.DAMAGE_INDICATOR, mid.getX(), mid.getY(), mid.getZ(), 4, 0.15, 0.25, 0.15, 0.1);
                }
                k++;
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 0L, 1L);
        w.playSound(t.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.9f, 0.8f);
    }

    private void cutHeal(Player p, State s) {
        long now = System.currentTimeMillis();
        if (now - s.lastCutHeal < CUT_HEAL_GAP_MS.l()) return;
        s.lastCutHeal = now;
        heal(p, CUT_HEAL.d());
    }

    private static void heal(Player p, double amount) {
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double cap = max != null ? max.getValue() : 20;
        p.setHealth(Math.min(cap, p.getHealth() + amount));
        p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 1, 0.2, 0.1, 0.2, 0);
    }

    // ----- 화염 : 관통, 맞거나 15m 가면 부채꼴 -----

    private void fireBasic(Player p, State s, double m) {
        Location start = p.getEyeLocation().add(0, -0.2, 0);
        Vector dir = start.getDirection().normalize();
        Set<UUID> hit = new HashSet<>();
        UUID owner = p.getUniqueId();
        BukkitRunnable r = new BukkitRunnable() {
            final Location pos = start.clone();
            final WaterShot water = new WaterShot(FIRE_BURST_AT.d());
            double traveled;

            @Override
            public void run() {
                Player o = Bukkit.getPlayer(owner);
                World w = pos.getWorld();
                double step = Math.min(FIRE_SPEED.d() * water.speed(), FIRE_BURST_AT.d() - traveled);
                RayTraceResult block = w.rayTraceBlocks(pos, dir, step, FluidCollisionMode.NEVER, true);
                double go = block != null ? block.getHitPosition().distance(pos.toVector()) : step;
                Vector next = pos.toVector().add(dir.clone().multiply(go));
                boolean active = water.advance(w, pos.toVector(), next);
                if (water.speed() < WaterShot.MIN_SPEED) {
                    cancel();
                    liveTasks.remove(this);
                    return;
                }
                boolean shortened = !active && water.range() < FIRE_BURST_AT.d();
                boolean burst = block != null || shortened;
                if (!shortened) {
                    for (Entity e : w.getNearbyEntities(pos.clone().add(dir.clone().multiply(go / 2)), go / 2 + 1.5, go / 2 + 1.5, go / 2 + 1.5)) {
                        if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(o, le) || hit.contains(e.getUniqueId())) continue;
                        if (AbilityUtil.distanceToSegment(pos.toVector(), next, le) > 0.6) continue;
                        hit.add(e.getUniqueId());
                        if (o != null) hitBasic(o, states.get(owner), le, FIRE_DMG.d() * water.damage() * m * AbilityUtil.pierceStack(o, hit.size() - 1), W.FIRE);   // 관통 인챈트 = 뚫을 때마다 +10%
                        burst = true;                          // 처음 맞은 대상에서 퍼짐 (관통 : 같은 칸 안의 대상은 다 맞음)
                    }
                }
                pos.add(dir.clone().multiply(go));
                traveled += go;
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, pos, 4, 0.1, 0.1, 0.1, 0.01);
                if (burst || traveled >= FIRE_BURST_AT.d() - 1e-6) {
                    cancel();
                    liveTasks.remove(this);
                    if (o != null) cone(o, pos, dir, FIRE_CONE_LEN.d(), FIRE_CONE_DEG.d(), FIRE_DMG.d() * water.damage() * m, hit, Particle.SOUL_FIRE_FLAME, false);
                }
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 0L, 1L);
    }

    /**
     * 부채꼴 피해 : from 에서 dir 방향, 길이 len, 전체 각도 deg. skip 에 있는 대상은 제외 (그리고 추가).
     * trait = 맞은 대상에 보조무기 특성 적용
     */
    private void cone(Player p, Location from, Vector dir, double len, double deg, double ratio, Set<UUID> skip, Particle fx, boolean trait) {
        // 입체 부채꼴 : 좌우 deg, 위아래 ±CONE_VERT_DEG, 방향은 dir (위아래 기울기 포함)
        Vector d = dir.clone().setY(0);
        if (d.lengthSquared() < 1e-6) d = AbilityUtil.horizontalForward(p);
        d.normalize();
        double elev = Math.atan2(dir.getY(), Math.hypot(dir.getX(), dir.getZ()));
        double half = Math.toRadians(deg / 2), vert = Math.toRadians(CONE_VERT_DEG);
        World w = from.getWorld();
        // 연출 : 반지름마다 좌우 × 위아래 격자 (먼 곳일수록 촘촘), 바깥 껍질은 조금 더 진하게
        for (double r = 0.7; r <= len + 1e-6; r += 0.7) {
            double stepA = Math.max(Math.toRadians(5), 0.55 / r);
            for (double a = -half; a <= half + 1e-6; a += stepA) {
                for (double b = -vert; b <= vert + 1e-6; b += stepA) {
                    double e = elev + b;
                    double hx = d.getX() * Math.cos(a) - d.getZ() * Math.sin(a);
                    double hz = d.getX() * Math.sin(a) + d.getZ() * Math.cos(a);
                    double x = hx * Math.cos(e) * r, y = Math.sin(e) * r, z = hz * Math.cos(e) * r;
                    if (Math.random() < 0.55) {
                        w.spawnParticle(fx, from.getX() + x, from.getY() + y, from.getZ() + z, 1, 0.04, 0.04, 0.04, 0.004);
                    }
                }
            }
        }
        w.spawnParticle(Particle.FLAME, from, 12, 0.15, 0.15, 0.15, 0.06);
        w.playSound(from, Sound.ITEM_FIRECHARGE_USE, 1.0f, 1.0f);
        State s = states.get(p.getUniqueId());
        double cosH = Math.cos(half);
        for (Entity e : w.getNearbyEntities(from, len + 1, len + 1, len + 1)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            if (skip != null && skip.contains(e.getUniqueId())) continue;
            Vector c = le.getLocation().add(0, le.getHeight() / 2, 0).toVector().subtract(from.toVector());
            Vector flat = c.clone().setY(0);
            double dist = flat.length();
            if (c.length() > len + le.getWidth() / 2 + le.getHeight() / 2) continue;
            if (dist > 0.6 && flat.normalize().dot(d) < cosH) continue;
            // 위아래 : 그 거리에서 부채꼴 높이 범위 (+ 몸 높이 절반) 안
            double centerY = Math.tan(elev) * dist;
            double spread = Math.tan(vert) * dist + le.getHeight() / 2 + 0.6;
            if (Math.abs(c.getY() - centerY) > spread) continue;
            if (skip != null) skip.add(e.getUniqueId());
            damage(p, le, atk(p) * ratio);
            if (trait && s != null) applyTrait(p, s, s.off, le, from, 1);
        }
    }

    // ----- 반월 : 부메랑 -----

    private double halfSpeedMul(Player p) {
        // 공통 기준 (2026-12-01) : 검 (1.6) = 1배, 무장 직전 무기 공격속도에 비례 (빠른 쪽 2배까지, 느린 쪽 한계 X — 0.1 바닥만)
        return Math.max(0.1, AbilityUtil.weaponAttackSpeed(p) / AbilityUtil.SWORD_ATTACK_SPEED);
    }

    private void halfBasic(Player p, State s) {
        s.halfOut++;
        s.halfThrownAt = System.currentTimeMillis();
        double mul = halfSpeedMul(p);
        Location start = p.getEyeLocation().add(0, -0.3, 0);
        Vector dir = start.getDirection().normalize();
        CubeModel.Instance disc = spawnSpinner(start, false, 1.0f);
        UUID owner = p.getUniqueId();
        BukkitRunnable r = new BukkitRunnable() {
            final Location pos = start.clone();
            final WaterShot water = new WaterShot(HALF_RANGE.d());
            final WaterShot returnWater = new WaterShot(HALF_RANGE.d() + 20 * 15 * HALF_BACK.d() * mul);
            double traveled;
            boolean back;
            int t;

            @Override
            public void run() {
                t++;
                Player o = Bukkit.getPlayer(owner);
                State st = states.get(owner);
                if (o == null || o.getWorld() != pos.getWorld() || t > 20 * 15) {
                    finish(st);
                    return;
                }
                World w = pos.getWorld();
                Vector from = pos.toVector();
                if (!back) {
                    double step = Math.min(HALF_OUT.d() * mul * water.speed(), HALF_RANGE.d() - traveled);
                    RayTraceResult block = w.rayTraceBlocks(pos, dir, Math.max(0.01, step), FluidCollisionMode.NEVER, true);
                    double go = block != null ? block.getHitPosition().distance(from) : step;
                    pos.add(dir.clone().multiply(go));
                    traveled += go;
                    boolean active = water.advance(w, from, pos.toVector());
                    if (water.speed() < WaterShot.MIN_SPEED) {
                        finish(st);
                        return;
                    }
                    if (!active || block != null || traveled >= HALF_RANGE.d() - 1e-6) back = true;
                } else {
                    Vector home = o.getEyeLocation().add(0, -0.3, 0).toVector().subtract(from);
                    double d = home.length();
                    double speed = HALF_BACK.d() * mul * water.speed() * returnWater.speed();
                    if (d <= speed + 0.5) {
                        finish(st);
                        o.playSound(o.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.8f, 1.4f);
                        return;
                    }
                    pos.add(home.multiply(speed / d));        // 돌아올 때는 벽을 뚫고 나에게
                    if (!returnWater.advance(w, from, pos.toVector()) || water.speed() * returnWater.speed() < WaterShot.MIN_SPEED) {
                        finish(st);
                        return;
                    }
                }
                // 관통 X : 나가는 중 처음 맞은 대상 하나만 맞히고 바로 돌아옴 (돌아올 때는 안 맞힘)
                if (!back) {
                    for (Entity e : w.getNearbyEntities(pos, 1.2, 1.2, 1.2)) {
                        if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(o, le)) continue;
                        if (AbilityUtil.distanceToBody(pos.toVector(), le) > 0.7) continue;
                        double dist = le.getLocation().distance(o.getLocation());
                        double ratio = Math.max(0, HALF_DMG.d() - dist * HALF_FALLOFF.d());
                        if (st != null) hitBasic(o, st, le, ratio * water.damage(), W.HALF);
                        back = true;
                        break;
                    }
                }
                spin(disc, pos, t);
            }

            void finish(State st) {
                cancel();
                liveTasks.remove(this);
                removeModel(disc);
                if (st != null) st.halfOut = Math.max(0, st.halfOut - 1);
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 1L, 1L);
    }

    /** 반월 블록 모델 (full = 원래 모델, 아니면 가벼운 모델). 면이 바닥과 나란하게 돌아감 */
    private CubeModel.Instance spawnSpinner(Location at, boolean full, float scale) {
        CubeModel m = full ? models.get(W.HALF) : halfLite;
        CubeModel.Instance inst = m.spawn(at, DISC_FLAT, scale, new Vector3f(), 2.0f);
        liveModels.add(inst);
        return inst;
    }

    private static void spin(CubeModel.Instance d, Location pos, int t) {
        if (d == null || !d.isValid()) return;
        d.moveTo(pos);
        d.pose(new Quaternionf().rotateY(t * 0.8f).mul(DISC_FLAT), d.scale, 1);
    }

    private void removeModel(CubeModel.Instance m) {
        if (m == null) return;
        m.remove();
        liveModels.remove(m);
    }

    private void removeEntity(Entity e) {
        if (e != null) e.remove();
        liveEntities.remove(e);
    }

    // =========================================================================
    // 공용 투사체 (만월 · 중력 · 만월 스킬)
    // =========================================================================

    private interface OnHit {
        void hit(LivingEntity target, Location at, double damageMult);
    }

    /** 바라보는 방향 직선 투사체. 첫 대상에 맞으면 onHit */
    private void shoot(Player p, double speed, double range, double radius, boolean bright, Color color, OnHit onHit) {
        Location start = p.getEyeLocation().add(0, -0.15, 0);
        Vector dir = p.getEyeLocation().getDirection().normalize();
        Particle.DustOptions dust = new Particle.DustOptions(color, bright ? 1.4f : 0.9f);
        UUID owner = p.getUniqueId();
        BukkitRunnable r = new BukkitRunnable() {
            final Location pos = start.clone();
            final WaterShot water = new WaterShot(range);
            final AbilityUtil.Pierce pc = new AbilityUtil.Pierce(p);   // 관통 인챈트
            double traveled;

            @Override
            public void run() {
                Player o = Bukkit.getPlayer(owner);
                World w = pos.getWorld();
                double step = Math.min(speed * water.speed(), range - traveled);
                RayTraceResult hit = w.rayTrace(pos, dir, Math.max(0.01, step), FluidCollisionMode.NEVER, true, radius,
                        e -> AbilityUtil.canHit(o, e) && pc.fresh(e));
                Vector next = hit != null ? hit.getHitPosition() : pos.toVector().add(dir.clone().multiply(step));
                if (!water.advance(w, pos.toVector(), next) && (water.range() < range || water.speed() < WaterShot.MIN_SPEED)) {
                    cancel();
                    liveTasks.remove(this);
                    return;
                }
                line(w, pos.toVector(), next, color, bright ? 1.0 : 0.6, dust);
                traveled += pos.toVector().distance(next);
                pos.setX(next.getX());
                pos.setY(next.getY());
                pos.setZ(next.getZ());
                boolean end = hit != null || traveled >= range - 1e-6;
                if (hit != null && hit.getHitEntity() instanceof LivingEntity le && o != null) {
                    onHit.hit(le, pos.clone(), water.damage() * pc.mult());
                    if (pc.after(le) && traveled < range - 1e-6) end = false;   // 관통 : 계속 날아감
                }
                if (end) {
                    cancel();
                    liveTasks.remove(this);
                }
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 0L, 1L);
    }

    private static void line(World w, Vector a, Vector b, Color c, double gap) {
        line(w, a, b, c, gap, new Particle.DustOptions(c, 0.8f));
    }

    private static void line(World w, Vector a, Vector b, Color c, double gap, Particle.DustOptions dust) {
        Vector seg = b.clone().subtract(a);
        double len = seg.length();
        if (len < 1e-4) return;
        for (double t = 0; t <= len; t += gap) {
            Vector pt = a.clone().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
        }
    }

    /** 바라보는 곳의 대상 (range 안, 블록에 막힘) */
    private LivingEntity lookTarget(Player p, double range) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection();
        range = WaterShot.clip(p.getWorld(), eye.toVector(), dir, range);
        RayTraceResult r = p.getWorld().rayTrace(eye, dir, range,
                FluidCollisionMode.NEVER, true, 0.5, e -> AbilityUtil.canHit(p, e));
        return r != null && r.getHitEntity() instanceof LivingEntity le ? le : null;
    }

    // =========================================================================
    // 중력 효과 · 속박
    // =========================================================================

    /** 구속 I 3초 + 최근 중력 피해 기록 */
    private void gravEffect(Player p, LivingEntity t) {
        gravHits.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).put(t.getUniqueId(), System.currentTimeMillis());
        if (t instanceof Player tp) {
            PlayerSpeed.set(tp, "lunari_grav", 1 - GRAV_SLOW.d(), 1, false);      // 시야 변화 없이 (규칙 13)
            slowUntil.put(tp.getUniqueId(), System.currentTimeMillis() + GRAV_SLOW_TICKS.i() * 50L);
        } else {
            t.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, GRAV_SLOW_TICKS.i(), 0));
        }
        t.getWorld().spawnParticle(Particle.REVERSE_PORTAL, t.getLocation().add(0, t.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0.02);
    }

    /** 매 틱 : 구속 시간, 포탑 (속박은 공용 Root) */
    private void tickWorld() {
        long now = System.currentTimeMillis();
        Iterator<Map.Entry<UUID, Long>> sl = slowUntil.entrySet().iterator();
        while (sl.hasNext()) {
            Map.Entry<UUID, Long> en = sl.next();
            if (now < en.getValue()) continue;
            Player pl = Bukkit.getPlayer(en.getKey());
            if (pl != null) PlayerSpeed.clear(pl, "lunari_grav");
            sl.remove();
        }
        tickTurrets(now);
    }

    // =========================================================================
    // 보조무기 특성 · 보조무기 평타
    // =========================================================================

    /** 보조무기 특성을 대상에게 (from = 공격이 온 곳) */
    private void applyTrait(Player p, State s, W off, LivingEntity t, Location from, double damageMult) {
        if (t.isDead()) return;
        double atk = atk(p);
        switch (off) {
            case MOON -> {
                marks.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>()).put(t.getUniqueId(), new MoonMark(System.currentTimeMillis() + MARK_MS.l(), damageMult));
                t.getWorld().spawnParticle(Particle.END_ROD, t.getLocation().add(0, t.getHeight() + 0.3, 0), 8, 0.2, 0.1, 0.2, 0.01);
                t.getWorld().playSound(t.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.8f);
            }
            case CUT -> {
                damage(p, t, atk * CUT_TRAIT_DMG.d() * damageMult);
                AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
                heal(p, (max != null ? max.getValue() : 20) * CUT_TRAIT_HEAL.d());
                cutSlash(t, from.toVector());
            }
            case GRAV -> {
                damage(p, t, atk * GRAV_TRAIT_DMG.d() * damageMult);
                gravEffect(p, t);
            }
            case FIRE -> {
                t.setFireTicks(Math.max(t.getFireTicks(), 60));
                damage(p, t, atk * FIRE_TRAIT_DMG.d() * damageMult);
                Vector behind = t.getLocation().toVector().subtract(from.toVector());
                if (behind.lengthSquared() < 1e-4) behind = AbilityUtil.horizontalForward(p);
                Set<UUID> skip = new HashSet<>();
                skip.add(t.getUniqueId());
                cone(p, t.getLocation().add(0, t.getHeight() / 2, 0), behind, FIRE_TRAIT_CONE_LEN.d(), FIRE_CONE_DEG.d(), FIRE_TRAIT_CONE_DMG.d() * damageMult, skip, Particle.SOUL_FIRE_FLAME, false);
            }
            case HALF -> {
                for (int i = 0; i < HALF_TRAIT_COUNT.i(); i++) homingDisc(p, from.clone().add(0, 0.5, 0), t, i, damageMult);
            }
        }
    }

    /** 벽을 뚫고 대상을 따라가는 반월검 1개 */
    private void homingDisc(Player p, Location from, LivingEntity target, int index, double damageMult) {
        CubeModel.Instance disc = spawnSpinner(from, false, 0.6f);
        UUID owner = p.getUniqueId();
        double angle = Math.PI * 2 * index / HALF_TRAIT_COUNT.i();
        BukkitRunnable r = new BukkitRunnable() {
            final Location pos = from.clone().add(Math.cos(angle) * 0.8, 0.3 * index / HALF_TRAIT_COUNT.i(), Math.sin(angle) * 0.8);
            final WaterShot water = new WaterShot(1.4 * 100);
            int t;

            @Override
            public void run() {
                t++;
                Player o = Bukkit.getPlayer(owner);
                if (o == null || target.isDead() || !target.isValid() || target.getWorld() != pos.getWorld() || t > 100) {
                    end();
                    return;
                }
                Vector to = target.getLocation().add(0, target.getHeight() / 2, 0).toVector().subtract(pos.toVector());
                double d = to.length();
                double speed = 1.4 * water.speed();
                boolean arrived = d <= speed + 0.4;
                Vector next = pos.toVector().add(arrived ? to : to.multiply(speed / d));
                if (!water.advance(pos.getWorld(), pos.toVector(), next) && (water.range() < 1.4 * 100 || water.speed() < WaterShot.MIN_SPEED)) {
                    end();
                    return;
                }
                if (arrived) {
                    try (var look = DamageLook.special(o)) {
                        if (!target.isDead()) { target.setNoDamageTicks(0); AbilityUtil.abilityDamage(target, atk(o) * HALF_TRAIT_DMG.d() * damageMult * water.damage(), o, AbilityUtil.Kind.PROJECTILE, pos.toVector()); }   // (따라가는 탄 = 탄 위치 기준 방패)
                    }
                    target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, target.getHeight() / 2, 0), 5, 0.2, 0.2, 0.2, 0.1);
                    end();
                    return;
                }
                pos.set(next.getX(), next.getY(), next.getZ());
                spin(disc, pos, t + index * 7);
            }

            void end() {
                cancel();
                liveTasks.remove(this);
                removeModel(disc);
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 1L + index * 2L, 1L);
    }

    /** 보조무기 평타를 대상에게 바로 (절단 스킬 · 포탑) */
    private void offBasic(Player p, State s, W w, Location from, LivingEntity t, double range) {
        double atk = atk(p);
        Vector a = from.toVector(), b = t.getLocation().add(0, t.getHeight() / 2, 0).toVector();
        Vector dir = b.clone().subtract(a);
        double len = dir.length();
        if (len > 1e-6) {
            World world = from.getWorld();
            double clipped = WaterShot.clip(world, a, dir, range);
            if (clipped < range && len > clipped) {
                Vector end = a.clone().add(dir.multiply(clipped / len));
                switch (w) {
                    case MOON -> line(world, a, end, Color.fromRGB(180, 220, 255), 0.6);
                    case GRAV -> line(world, a, end, Color.fromRGB(120, 60, 200), 0.6);
                    case HALF -> line(world, a, end, Color.fromRGB(200, 230, 255), 0.4);
                    default -> { }
                }
                return;
            }
        }
        switch (w) {
            case MOON -> {
                line(t.getWorld(), a, b, Color.fromRGB(180, 220, 255), 0.6);
                damage(p, t, atk * MOON_DMG.d());
            }
            case CUT -> {
                damage(p, t, atk * CUT_DMG.d());
                if (s != null) cutHeal(p, s);
                cutSlash(t, a);
            }
            case GRAV -> {
                line(t.getWorld(), a, b, Color.fromRGB(120, 60, 200), 0.6);
                damage(p, t, atk * GRAV_DMG.d());
                gravEffect(p, t);
            }
            case FIRE -> {
                Set<UUID> skip = new HashSet<>();
                skip.add(t.getUniqueId());
                damage(p, t, atk * FIRE_DMG.d());
                cone(p, t.getLocation().add(0, t.getHeight() / 2, 0), b.clone().subtract(a), FIRE_CONE_LEN.d(), FIRE_CONE_DEG.d(), FIRE_DMG.d(), skip, Particle.SOUL_FIRE_FLAME, false);
            }
            case HALF -> {
                line(t.getWorld(), a, b, Color.fromRGB(200, 230, 255), 0.4);
                double dist = t.getLocation().distance(from);
                damage(p, t, atk * Math.max(0, HALF_DMG.d() - dist * HALF_FALLOFF.d()));
            }
        }
    }

    // =========================================================================
    // 무기 스킬 (Q)
    // =========================================================================

    private void skill(Player p, State s) {
        AbilityManager m = plugin.getAbilityManager();
        long now = System.currentTimeMillis();
        if (now < s.swapUntil || now < s.busyUntil) return;
        W w = s.main;
        double left = skillLeft(s, w);
        if (left > 0) {
            m.coolSound(p);      // 쿨타임 = 소리만 (규칙 14)
            return;
        }
        // 무기별 쿨타임 (기술가속 적용, 최대 90%)
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        s.skillReady.put(w, now + (long) (SKILL_COOLDOWN.d() * 1000 * (1 - haste / 100.0)));
        usedWeapon(s);
        switch (w) {
            case MOON -> moonSkill(p, s);
            case CUT -> cutSkill(p, s);
            case GRAV -> gravSkill(p, s);
            case FIRE -> fireSkill(p, s);
            case HALF -> halfSkill(p, s);
        }
    }

    /** 만월 : 0.5초 선딜 (평타 X) → 탄환 10, 초당 200m 투사체 → 보조무기 특성 */
    private void moonSkill(Player p, State s) {
        AbilityUtil.useWear(p, null);
        long windup = Math.max(1, Math.round(MOON_SKILL_WINDUP.i() * org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackIntervalMult(p)));   // 선딜 = 공격속도 비례 (2026-12-01)
        s.busyUntil = System.currentTimeMillis() + windup * 50L;
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.8f);
        UUID uuid = p.getUniqueId();
        W off = s.off;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player q = Bukkit.getPlayer(uuid);
            if (q == null || !s.active) return;
            Location from = q.getEyeLocation();
            shoot(q, MOON_SKILL_SPEED.d(), MOON_RANGE.d(), 0.5, true, Color.fromRGB(230, 245, 255), (t, at, damageMult) -> {
                try (var look = DamageLook.special(q)) {
                    damage(q, t, atk(q) * MOON_SKILL_DMG.d() * damageMult, AbilityUtil.Kind.PROJECTILE);
                    applyTrait(q, s, off, t, from, damageMult);
                }
            });
            q.getWorld().playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1.2f, 1.6f);
            q.getWorld().playSound(from, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0f, 0.5f);
            if (s.main == W.MOON) useAmmo(q, s, SKILL_AMMO.i());
        }, windup);
    }

    /** 절단 : 1.75초 동안 0.15초마다 가장 가까운 대상에 절단 + 보조무기 평타, 피해 25% 회복, 간격당 탄환 2, 이동 +30% */
    private void cutSkill(Player p, State s) {
        PlayerSpeed.set(p, "lunari_cut", 1 + CUT_SKILL_SPEED.d(), 1, false);
        UUID uuid = p.getUniqueId();
        W off = s.off;
        BukkitRunnable r = new BukkitRunnable() {
            int t;

            @Override
            public void run() {
                Player q = Bukkit.getPlayer(uuid);
                if (q == null || !s.active || t >= CUT_SKILL_TICKS.i() || s.main != W.CUT) {
                    end(q);
                    return;
                }
                if (t % CUT_SKILL_GAP.i() == 0) {
                    LivingEntity target = nearest(q, CUT_RANGE.d());
                    if (target != null) {
                        double before = target.getHealth();
                        double dmg = atk(q) * CUT_DMG.d();
                        try (var look = DamageLook.special(q)) {
                            damage(q, target, dmg);
                        }
                        cutSlash(target, q.getEyeLocation().toVector());
                        heal(q, Math.max(0, before - target.getHealth()) * CUT_SKILL_LIFESTEAL.d());
                        try (var look = DamageLook.special(q)) {
                            if (!target.isDead()) offBasic(q, s, off, q.getEyeLocation(), target, CUT_RANGE.d());
                        }
                        q.getWorld().playSound(q.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.6f);
                    }
                    usedWeapon(s);
                    useAmmo(q, s, 2);
                }
                t++;
            }

            void end(Player q) {
                cancel();
                liveTasks.remove(this);
                if (q != null) PlayerSpeed.clear(q, "lunari_cut");
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 0L, 1L);
    }

    private LivingEntity nearest(Player p, double range) {
        LivingEntity best = null;
        double bd = Double.MAX_VALUE;
        for (Entity e : p.getNearbyEntities(range, range, range)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le)) continue;
            double d = e.getLocation().distanceSquared(p.getLocation());
            if (d > range * range || d >= bd) continue;
            if (!p.hasLineOfSight(e)) continue;
            bd = d;
            best = le;
        }
        return best;
    }

    /** 중력 : 나 0.3초 정지, 최근 6초 안에 중력으로 맞힌 대상 2초 속박 + 100%, 탄환 10 */
    private void gravSkill(Player p, State s) {
        Root.hold(p, "lunari_stop");
        p.setVelocity(new Vector(0, Math.min(0, p.getVelocity().getY()), 0));
        UUID uuid = p.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player q = Bukkit.getPlayer(uuid);
            if (q != null) Root.release(q, "lunari_stop");
        }, GRAV_SELF_STOP_TICKS.i());
        Map<UUID, Long> hits = gravHits.getOrDefault(uuid, Map.of());
        long now = System.currentTimeMillis();
        int n = 0;
        for (Map.Entry<UUID, Long> en : new ArrayList<>(hits.entrySet())) {
            if (now - en.getValue() > GRAV_MEMORY_MS.l()) continue;
            if (!(Bukkit.getEntity(en.getKey()) instanceof LivingEntity t) || t.isDead() || t.getWorld() != p.getWorld()) continue;
            Root.apply(t, GRAV_ROOT_MS.l(), Particle.REVERSE_PORTAL, false);
            try (var look = DamageLook.special(p)) {
                damage(p, t, atk(p) * GRAV_SKILL_DMG.d());
            }
            line(p.getWorld(), p.getEyeLocation().toVector(), t.getLocation().add(0, t.getHeight() / 2, 0).toVector(), Color.fromRGB(120, 60, 200), 0.5);
            n++;
        }
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, 1.0f, 0.6f);
        if (n == 0) plugin.getAbilityManager().flash(p, Component.text("최근 6초 안에 중력포로 맞힌 대상이 없습니다", NamedTextColor.GRAY), 1.5);
        useAmmo(p, s, SKILL_AMMO.i());
    }

    /** 화염 : 10m 부채꼴, 맞은 대상에 보조무기 특성 */
    private void fireSkill(Player p, State s) {
        Location from = p.getEyeLocation().add(0, -0.35, 0);
        try (var look = DamageLook.special(p)) {
            cone(p, from, p.getEyeLocation().getDirection(), FIRE_SKILL_LEN.d(), FIRE_SKILL_DEG.d(), FIRE_SKILL_DMG.d(), new HashSet<>(), Particle.SOUL_FIRE_FLAME, true);
        }
        p.getWorld().playSound(from, Sound.ENTITY_BLAZE_SHOOT, 1.2f, 0.7f);
        useAmmo(p, s, SKILL_AMMO.i());
    }

    /** 반월 : 포탑 (1×1) — 6m 안 엔티티에 보조무기 평타, 없으면 4초 세고 사라짐 */
    private void halfSkill(Player p, State s) {
        Location at = AbilityUtil.floorAhead(p, 1.5, 3, 4, 1);
        if (at == null) at = p.getLocation();
        at.setX(Math.floor(at.getX()) + 0.5);
        at.setZ(Math.floor(at.getZ()) + 0.5);
        at.setYaw(0);
        at.setPitch(0);
        Turret t = new Turret();
        t.owner = p.getUniqueId();
        t.at = at.clone();
        t.weapon = s.off;
        long now = System.currentTimeMillis();
        t.born = now;
        t.lastSeen = now;
        t.base = at.getWorld().spawn(at, BlockDisplay.class, d -> {
            d.setBlock(Material.POLISHED_DEEPSLATE_SLAB.createBlockData());
            d.setPersistent(false);
            d.setTransformation(new Transformation(new Vector3f(-0.5f, 0, -0.5f), new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
        });
        t.head = spawnSpinner(at.clone().add(0, 1.0, 0), true, 1.0f);
        liveEntities.add(t.base);
        turrets.add(t);
        at.getWorld().playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.6f, 1.6f);
        useAmmo(p, s, SKILL_AMMO.i());
    }

    private void tickTurrets(long now) {
        Iterator<Turret> it = turrets.iterator();
        while (it.hasNext()) {
            Turret t = it.next();
            Player o = Bukkit.getPlayer(t.owner);
            State s = states.get(t.owner);
            boolean dead = o == null || s == null || !s.active || now - t.born > TURRET_MAX_MS.l() || now - t.lastSeen > TURRET_IDLE_MS.l();
            if (dead) {
                removeEntity(t.base);
                removeModel(t.head);
                t.at.getWorld().spawnParticle(Particle.CLOUD, t.at.clone().add(0, 0.8, 0), 10, 0.3, 0.3, 0.3, 0.02);
                it.remove();
                continue;
            }
            Location eye = t.at.clone().add(0, 1.0, 0);
            if ((now / 50) % 3 == 0) spin(t.head, eye, (int) ((now / 50) % 1000));   // 큐브가 많아 3틱마다
            LivingEntity target = null;
            double bd = Double.MAX_VALUE;
            for (Entity e : eye.getWorld().getNearbyEntities(eye, TURRET_RADIUS.d(), TURRET_RADIUS.d(), TURRET_RADIUS.d())) {
                if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(o, le)) continue;
                double d = e.getLocation().distanceSquared(eye);
                if (d > TURRET_RADIUS.d() * TURRET_RADIUS.d() || d >= bd) continue;
                bd = d;
                target = le;
            }
            if (target == null) {
                if (now % 1000 < 50) eye.getWorld().spawnParticle(Particle.SMOKE, eye, 2, 0.1, 0.1, 0.1, 0.01);
                continue;
            }
            t.lastSeen = now;
            if (now < t.nextShot) continue;
            long gap = t.weapon.interval > 0 ? t.weapon.interval : 1000;      // 반월 보조는 1초마다 — 임의로 정한 값
            t.nextShot = now + gap;
            try (var look = DamageLook.special(o)) {
                offBasic(o, s, t.weapon, eye, target, TURRET_RADIUS.d());
            }
        }
    }

    // =========================================================================
    // 보호 · 정리
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!active(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setUseItemInHand(Event.Result.DENY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player p && active(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (active(event.getPlayer()) || isOurItem(event.getItemInHand())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isOurItem(event.getCurrentItem()) || isOurItem(event.getCursor())) event.setCancelled(true);
        if (event.getHotbarButton() >= 0 && isOurItem(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        if (active(event.getPlayer())) event.setCancelled(true);              // 손은 항상 1번 칸
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.active) return;
        s.active = false;
        if (s.task != null) s.task.cancel();
        s.task = null;
        setReach(p, true);
        event.getDrops().removeIf(this::isOurItem);
        if (event.getKeepInventory()) {
            s.restoreOnRespawn = true;
        } else {
            if (s.saved != null) for (ItemStack it : s.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
            for (int i = 0; i < 9; i++) if (isOurItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
            s.saved = null;
            hotbar.clearPdc(p);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !s.restoreOnRespawn) return;
        s.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> {
            hotbar.restore(p, s.saved, s.savedHeld);
            s.saved = null;
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        setReach(p, true);
        hotbar.restoreOnJoin(p);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) exit(p, en.getValue());
        }
        for (BukkitRunnable r : new ArrayList<>(liveTasks)) r.cancel();
        liveTasks.clear();
        for (Entity e : new ArrayList<>(liveEntities)) e.remove();
        liveEntities.clear();
        for (CubeModel.Instance m : new ArrayList<>(liveModels)) m.remove();
        liveModels.clear();
        for (UUID id : slowUntil.keySet()) if (Bukkit.getPlayer(id) instanceof Player pl) PlayerSpeed.clear(pl, "lunari_grav");
    }

    // =========================================================================
    // 액션바 · 초기화
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || !s.active) return null;
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        long now = System.currentTimeMillis();
        Component main = Component.text(s.main.label() + " " + s.ammo.get(s.main) + "발", NamedTextColor.AQUA);
        if (now < s.swapUntil) main = main.append(Component.text(" (교체 중)", NamedTextColor.GRAY));
        double ab = skillLeft(s, s.main);                  // 지금 주무기의 무기스킬 쿨타임
        return main.append(sep)
                .append(Component.text("무기스킬 : " + Cool.format(Math.max(0, ab)) + "s", ab > 0 ? NamedTextColor.GRAY : NamedTextColor.WHITE))
                .append(sep)
                .append(Component.text("보조무기 : " + s.off.label(), NamedTextColor.WHITE));
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (actionBar(player, manager) != null) manager.showActionBar(player);
    }

    /** 능력을 새로 받을 때 : 무기 순서·탄환 처음으로 */
    @Override
    public void clear(UUID uuid) {
        State s = states.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (s != null && s.active && p != null) exit(p, s);
        states.remove(uuid);
        marks.remove(uuid);
        gravHits.remove(uuid);
    }

    /** 나갈 때 : 장착 상태만 끝내고 무기 순서·탄환·무기스킬 쿨타임은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (s != null && s.active && p != null) exit(p, s);
        if (s != null) s.halfOut = 0;
    }

    /** 다시 들어오면 무기스킬 쿨타임을 나가 있던 시간만큼 미룸 (나가 있는 동안 쿨타임 X, 작업 규칙 12) */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long now = System.currentTimeMillis();
        for (W w : W.values()) {
            Long t = s.skillReady.get(w);
            if (t != null && t > now - offlineMs) s.skillReady.put(w, t + offlineMs);
        }
    }

    /** 그 무기의 무기스킬 남은 쿨타임 (초) */
    private static double skillLeft(State s, W w) {
        Long t = s.skillReady.get(w);
        return t == null ? 0 : Math.max(0, (t - System.currentTimeMillis()) / 1000.0);
    }
}
