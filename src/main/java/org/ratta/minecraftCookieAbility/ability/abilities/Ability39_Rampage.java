package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Cleanse;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 39번 - 살육
 *   [도끼·검·낫·삽을 들고 Q] 살육 (버리기 취소) : 내 모습의 마네킹 분신 주위로 도끼 3개가 빠르게 회전.
 *       0.75초 선딜 동안은 마우스로 방향을 바꿀 수 있고, 그 뒤 그 방향으로 쭉 돌진 (기본 약 29m + 마법 5당 1m, 속도 1.6블록/틱).
 *       지나간 길 좌우 2m·위 2m (폭 총 5m) 안의 적에게 위더. 길에는 파란 전기가 잠깐 남음.
 *       그동안 나는 투명 + 분신 뒤에서 따라가는 카메라(3인칭). 끝나면 분신 자리로 돌아옴. 쿨타임 cool_ac 80초
 *   [도끼를 들고 우클릭 + F] 휘두르기 : 도끼가 내 뒤에 0.7초 있다가 화면 기준 오른쪽으로 270도 빠르게 휘둘러짐 (시선 위아래·좌우를 따라감).
 *       반경 4m 안의 적에게 공격력 130% 피해. 쿨타임 cool_ab 13초, 맞힌 적 하나당 2초 감소
 *   [검을 들고 우클릭 + F] 검 던지기 : 60% 작아진 검을 곡선으로 던짐. 맞은 적에게 공격력 60% 피해 + 그 적에게 꽂힘.
 *       던진 뒤 우클릭하면 회수. 15m(+마법 10당 1m) 를 날아가도 아무 데도 안 꽂히면 회수. 속도 1.3 + 마법 10당 0.05 (최대 3). 최대 4초 뒤 회수. 돌아오는 길에 공격력 10% 피해. 꽂힌 적은 회수할 때 살짝 떠오른 뒤 내 쪽으로 6m 끌려옴 (넉백). 쿨타임 cool_ps 10초
 *   패시브 : 모든 기술 피해(살육은 범위)에 위더 5초. 내가 건 위더가 있는 동안 0.5초마다 2 + 마법 20당 1 피해 (방어력 적용).
 *            이 패시브 피해로 실제 깎은 체력만큼 내 체력 회복.
 * 애드온 6개 (270, 사용자) : 숫돌 · 처형 · 광분 돌진 · 살육의 외침 · 포식자의 위치 · 선풍. 휘두르기 · 검 던지기 쿨타임은 skillCooldown() 으로 걸 것
 */
public class Ability39_Rampage implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(39, "Q rampage", "cooldown", 80.0, "살육 (cool_ac)");
    private static final Patch.Val WINDUP_TICKS = Patch.ofInt(39, "Q rampage", "windup_ticks", 15, "선딜 0.75초 (방향 바꾸기 가능)");
    private static final Patch.Val DASH_TICKS = Patch.ofInt(39, "Q rampage", "dash_ticks", 18, "기본 돌진 0.9초");
    private static final Patch.Val DASH_SPEED = Patch.of(39, "Q rampage", "dash_speed", 1.6, "블록/틱 (기본 거리 = 0.9초 × 1.6 = 28.8m)");
    private static final Patch.Val DASH_PER_AP = Patch.ofInt(39, "Q rampage", "dash_per_ap", 5, "마법 5당 돌진 거리 +1m");
    private static final Patch.Val DASH_HALF_WIDTH = Patch.of(39, "Q rampage", "dash_half_width", 2.5, "좌우 2m + 몸 → 폭 총 5m");
    private static final Patch.Val SWING_COOLDOWN = Patch.of(39, "right F axe", "swing_cooldown", 13.0, "cool_ab");
    private static final Patch.Val SWING_RATIO = Patch.of(39, "right F axe", "swing_ratio", 1.3, "SWING_RATIO");
    private static final Patch.Val SWING_RANGE = Patch.of(39, "right F axe", "swing_range", 4.0, "SWING_RANGE");
    private static final Patch.Val SWING_REDUCE_PER_HIT = Patch.of(39, "right F axe", "swing_reduce_per_hit", 2.0, "SWING_REDUCE_PER_HIT");
    private static final Patch.Val SWING_HOLD_TICKS = Patch.ofInt(39, "right F axe", "swing_hold_ticks", 14, "뒤에서 0.7초");
    private static final Patch.Val THROW_COOLDOWN = Patch.of(39, "right F sword", "throw_cooldown", 10.0, "cool_ps");
    private static final Patch.Val THROW_RATIO = Patch.of(39, "right F sword", "throw_ratio", 0.6, "THROW_RATIO");
    private static final Patch.Val RETURN_RATIO = Patch.of(39, "right F sword", "return_ratio", 0.1, "RETURN_RATIO");
    private static final Patch.Val THROW_SPEED = Patch.of(39, "right F sword", "throw_speed", 1.3, "기본 속도 (블록/틱)");
    private static final Patch.Val THROW_SPEED_PER_10AP = Patch.of(39, "right F sword", "throw_speed_per_10ap", 0.05, "마법 10당 속도 +0.05");
    private static final Patch.Val THROW_MAX_SPEED = Patch.of(39, "right F sword", "throw_max_speed", 3.0, "속도 상한");
    private static final Patch.Val THROW_MAX_TRAVEL = Patch.of(39, "right F sword", "throw_max_travel", 15.0, "기본 사거리 (m)");
    private static final Patch.Val THROW_RANGE_PER_AP = Patch.ofInt(39, "right F sword", "throw_range_per_ap", 10, "마법 10당 사거리 +1m");
    private static final Patch.Val THROW_LIFE_MS = Patch.ofInt(39, "right F sword", "throw_life_ms", 4000, "THROW_LIFE_MS");
    private static final Patch.Val PULL_DISTANCE = Patch.of(39, "right F sword", "pull_distance", 6.0, "꽂힌 적을 회수할 때 끌어오는 거리");
    private static final Patch.Val WITHER_TICKS = Patch.ofInt(39, "passive", "wither_ticks", 100, "5초");
    private static final Patch.Val WITHER_BASE_DAMAGE = Patch.of(39, "passive", "wither_base_damage", 2.0, "0.5초마다 기본 피해");
    private static final Patch.Val WITHER_BONUS_PER_AP = Patch.ofInt(39, "passive", "wither_bonus_per_ap", 20, "마법 20당 피해 +1");
    private static final Patch.Val WITHER_BONUS_INTERVAL = Patch.ofInt(39, "passive", "wither_bonus_interval", 10, "패시브 피해 간격 0.5초 (틱)");
    private static final Patch.Val STONE_SIZE = Patch.of(39, "addon", "stone_size", 0.2, "숫돌 : 검 판정 증가 (m)");
    private static final Patch.Val STONE_SPEED = Patch.of(39, "addon", "stone_speed", 4, "숫돌 : 검 속도 증가 (m/s)");
    private static final Patch.Val STONE_DAMAGE = Patch.of(39, "addon", "stone_damage", 0.10, "숫돌 : 검 피해 증가");
    private static final Patch.Val EXECUTE_HP = Patch.of(39, "addon", "execute_hp", 0.5, "처형 : 체력이 이 비율 미만이면");
    private static final Patch.Val EXECUTE_BONUS = Patch.of(39, "addon", "execute_bonus", 1.0, "처형 : 휘두르기 추가 피해");
    private static final Patch.Val FRENZY_MS = Patch.ofInt(39, "addon", "frenzy_ms", 12000, "광분 돌진 : 쿨타임 가속 지속");
    private static final Patch.Val FRENZY_HASTE = Patch.of(39, "addon", "frenzy_haste", 30, "광분 돌진 : Q 말고 다른 기술의 쿨타임 가속 (%)");
    private static final Patch.Val FRENZY_WITHER_TICKS = Patch.ofInt(39, "addon", "frenzy_wither_ticks", 50, "광분 돌진 : Q 위더가 길어지는 시간");
    private static final Patch.Val SHOUT_SPEED = Patch.of(39, "addon", "shout_speed", 0.20, "살육의 외침 : 이동 속도 증가");
    private static final Patch.Val SHOUT_SHIELD = Patch.of(39, "addon", "shout_shield", 0.30, "살육의 외침 : 최대 체력 중 흡수로 얻는 비율");
    private static final Patch.Val SHOUT_MS = Patch.ofInt(39, "addon", "shout_ms", 5000, "살육의 외침 : 지속");
    private static final Patch.Val SHOUT_EVERY_MS = Patch.ofInt(39, "addon", "shout_every_ms", 25000, "살육의 외침 : 간격");
    private static final Patch.Val PREY_TICKS = Patch.ofInt(39, "addon", "prey_ticks", 20, "포식자의 위치 : 쓴 뒤 초기화까지");
    private static final Patch.Val PREY_EVERY_MS = Patch.ofInt(39, "addon", "prey_every_ms", 30000, "포식자의 위치 : 간격");
    private static final Patch.Val GALE_AFTER_MS = Patch.ofInt(39, "addon", "gale_after_ms", 1000, "선풍 : 검을 던진 뒤 쓸 수 있게 되기까지");
    private static final Patch.Val GALE_MS = Patch.ofInt(39, "addon", "gale_ms", 2000, "선풍 : 끌려가는 시간");
    private static final Patch.Val GALE_SPEED = Patch.of(39, "addon", "gale_speed", 20, "선풍 : 끌려가는 속도 (m/s) — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final int STONE = 0, EXECUTE = 1, FRENZY = 2, SHOUT = 3, PREY = 4, GALE = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("숫돌", Material.GRINDSTONE, "던진 검의 판정이 0.2m 커지고", "속도가 4m/s 빨라지며", "피해가 10% 늘어난다."),
            AddOn.of("처형", Material.NETHERITE_AXE, "휘두르기가 체력이 50% 미만인 대상에게", "피해를 100% 더 준다.", "위더에 걸린 대상이 죽으면 남은 위더 피해만큼 회복한다.", "그 대상의 최대 체력까지만 회복한다."),
            AddOn.of("광분 돌진", Material.BLAZE_POWDER, "무기 + Q 를 쓰면 정화되고 나머지 기술의 쿨타임이 초기화된다.", "12초 동안 나머지 기술의 쿨타임 가속이 30% 늘어난다.", "돌진하는 동안 저지불가가 되고", "돌진으로 건 위더가 2.5초 길어진다."),
            AddOn.of("살육의 외침", Material.GOAT_HORN, "피해를 받으면 5초 동안 이동 속도가 20% 빨라지고", "최대 체력의 30% 만큼 흡수를 얻는다.", "25초마다 한 번 발동된다."),
            AddOn.of("포식자의 위치", Material.WOLF_ARMOR, "휘두르기나 검 던지기를 쓰면", "1초 뒤 그 기술의 쿨타임이 초기화된다.", "30초마다 한 번 발동된다."),
            AddOn.of("선풍", Material.WIND_CHARGE, "검을 던지고 1초 뒤부터 그 검을 들고 F 를 누르면", "2초 동안 던진 검 쪽으로 끌려간다.", "검에 닿거나 시간이 끝나면 검을 회수한다."));
    private static final String SHOUT_SOURCE = "rampage_shout", RUN_SOURCE = "rampage_run";
    private static final double GALE_REACH = 1.6;           // 몸 중심이 검에 이만큼 가까우면 도착
    private static final double DASH_UP = 2.0 + 1.8;        // 몸 위로 2m
    private static final int TRAIL_TICKS = 20;              // 지나간 길 전기 이펙트 유지 시간
    // 휘두르기
    private static final int SWING_TICKS = 7;               // 270도 휘두르는 시간 0.35초
    private static final float SWING_RADIUS = 2.6f;         // 몸 중심 → 도끼 날 중심
    private static final float SWING_SCALE = 1.8f;
    private static final double SWING_HEIGHT = 1.3;         // 발 기준 회전 중심 높이 (어깨쯤)
    private static final double SWING_DEGREES = 270.0;
    // 검 던지기
    private static final double THROW_GRAVITY = 0.05;
    private static final double THROW_DRAG = 0.99;
    private static final double RETURN_SPEED = 1.6;
    private static final double RETURN_HIT_RADIUS = 0.8;
    private static final double PULL_LIFT = 0.45;          // 끌어오기 전 살짝 띄우는 힘
    private static final long PULL_DELAY_TICKS = 3;         // 띄운 뒤 끌어오기까지 0.15초
    private static final long RECALL_LOCK_MS = 300;         // 던진 직후 우클릭 회수가 안 되는 시간
    private static final float SWORD_SCALE = 0.4f;          // 60% 작게
    private static final float SWORD_SPIN = 0.7f;           // 라디안/틱
    // 위더
    private static final long GUI_DROP_WINDOW_MS = 100;
    // 회전 도끼
    private static final float SPIN_DEG_PER_TICK = 50f;
    private static final float AXE_RADIUS = 1.9f;           // 중심 → 도끼 날 중심
    private static final float AXE_SCALE = 1.3f;
    private static final float STICK_THICK = 0.09f;
    private static final int ARM_BLEND_TICKS = 4;           // 돌진 시작 때 회전 중심이 앞으로 옮겨가는 시간
    /**
     * 회전 중심 방향 = 회전축 (분신 기준: 왼쪽, 위, 앞). 어깨에서 이 방향으로 ARM_LEN_* 만큼 떨어진 곳이 회전 중심.
     *   선딜 : 위 + 약간 뒤 + 약간 왼쪽 / 돌진 : 앞쪽인데 위로 기울어짐 (회전면이 하늘 쪽으로 누움)
     */
    private static final Vector ARM_WINDUP = new Vector(0.35, 0.87, -0.35).normalize();
    private static final Vector ARM_DASH = new Vector(0.15, 0.55, 0.82).normalize();
    private static final double ARM_LEN_WINDUP = 0.9, ARM_LEN_DASH = 1.6;   // 몸에서 회전 중심까지 거리
    /** 왼쪽 어깨 위치 (발 기준, 블록) */
    private static final double SHOULDER_LEFT = 0.33, SHOULDER_UP = 1.38;
    private static final Particle.DustOptions BOLT = new Particle.DustOptions(Color.fromRGB(0x5BC8FF), 0.7f);
    private static final Particle.DustOptions BOLT_CORE = new Particle.DustOptions(Color.fromRGB(0xDDF6FF), 0.5f);
    private static final float MODEL_FIX_DEG = -135f;       // 칼/도끼 그림 보정 (20번과 같음)
    private static final Material[] AXES = {Material.NETHERITE_AXE, Material.DIAMOND_AXE, Material.IRON_AXE};
    // 카메라
    private static final double CAM_DIST = 8.5;
    private static final double CAM_PIVOT_Y = 1.5;

    private static final class Run {
        Mannequin body;
        ItemDisplay camera;
        final ItemDisplay[] heads = new ItemDisplay[3];
        final BlockDisplay[] sticks = new BlockDisplay[3];
        BukkitRunnable task;
        Vector dashDir;
        float angle;
        double eyeOffset = 1.6;
        int dashTicks = DASH_TICKS.i();
        double dashSpeed = DASH_SPEED.d();
        Vector arm = ARM_WINDUP.clone();
        double armLen = ARM_LEN_WINDUP;
        final List<Vector> path = new ArrayList<>();
        final List<Integer> pathTick = new ArrayList<>();
        final Set<UUID> withered = new HashSet<>();
        PotionEffect prevInvis;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Run> runs = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    private final Set<UUID> swinging = new HashSet<>();
    private final Map<UUID, Thrown> swords = new HashMap<>();
    /** 내가 건 위더 : 대상 → (주인, 끝나는 시각) */
    private final Map<UUID, WitherMark> withers = new HashMap<>();

    private static final class State {
        long hasteUntil, shoutUntil;
        double shield;                                      // 살육의 외침 : 남은 흡수
    }

    private final Map<UUID, State> states = new HashMap<>();
    /** 다음에 발동되는 시각 — 나갔다 들어와도 그대로 */
    private final Map<UUID, Long> shoutAt = new HashMap<>(), preyAt = new HashMap<>();
    private final NamespacedKey shieldKey;

    private record WitherMark(UUID owner, long until, double damageMult) {}

    private static final class Thrown {
        WaterShot water, returnWater;
        ItemDisplay display;
        World world;
        Vector pos;
        Vector vel;
        float yaw;
        float angle;
        double travelled;
        double maxTravel;
        long thrownAt;
        boolean stuck;
        Material type;
        boolean stone;          // 숫돌
        long galeUntil;         // 선풍 : 끌려가는 중 (0 = 아님)
        LivingEntity stuckEntity;
        Vector stuckOffset;
        boolean returning;
        AbilityUtil.Pierce pierce;   // 관통 인챈트
        boolean extra;          // 다중 발사 추가 검 = 회수 없이 사라짐
        long recallLockUntil;
        final Set<UUID> returnHits = new HashSet<>();
        BukkitRunnable task;
    }

    public Ability39_Rampage(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.shieldKey = new NamespacedKey(plugin, "ability39_shout");
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickShout, 1L, 1L);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::witherBonusTick, WITHER_BONUS_INTERVAL.l(), WITHER_BONUS_INTERVAL.l());
    }

    @Override
    public int id() {
        return 39;
    }

    @Override
    public String name() {
        return "살육";
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private static boolean has(Player p, int addOn) {
        return AddOns.on(p, 39, addOn);
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // Q 감지 (인벤토리 창에서 버린 것은 제외)
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (runs.containsKey(p.getUniqueId())) {
            event.setCancelled(true);
            return;
        }
        ItemStack item = event.getItemDrop().getItemStack();
        if (!isWeapon(item)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        AbilityManager manager = plugin.getAbilityManager();
        if (swinging.contains(p.getUniqueId()) || !manager.isReady(p, Cool.AC)) return;
        manager.setCooldown(p, Cool.AC, COOLDOWN.d());
        if (has(p, FRENZY)) {
            Cleanse.all(p);
            manager.set(p, Cool.AB, 0);
            manager.set(p, Cool.PS, 0);
            state(p).hasteUntil = System.currentTimeMillis() + FRENZY_MS.l();
        }
        start(p, item.clone());
    }

    // =========================================================================
    // 애드온 : 쿨타임 (광분 돌진 · 포식자의 위치)
    // =========================================================================

    /** 휘두르기 · 검 던지기 쿨타임 */
    private void skillCooldown(Player p, AbilityManager m, Cool cool, double seconds) {
        long now = System.currentTimeMillis();
        State s = states.get(p.getUniqueId());
        if (s != null && now < s.hasteUntil && has(p, FRENZY)) {
            double haste = Math.max(-50, Math.min(90, StatBridge.getSkillHaste(p) + FRENZY_HASTE.d()));
            m.set(p, cool, seconds * (1 - haste / 100));
        } else m.setCooldown(p, cool, seconds);
        if (!has(p, PREY) || now < preyAt.getOrDefault(p.getUniqueId(), 0L)) return;
        preyAt.put(p.getUniqueId(), now + PREY_EVERY_MS.l());
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || !owns(p)) return;
            m.set(p, cool, 0);
            p.playSound(p.getLocation(), Sound.ENTITY_WOLF_GROWL, 0.6f, 1.3f);
        }, PREY_TICKS.l());
    }

    // =========================================================================
    // 애드온 : 살육의 외침
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        double lost = event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION) ? Math.max(0, -event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION)) : 0;
        State s = states.get(p.getUniqueId());
        if (s != null && s.shield > 0 && lost > 0) {             // 다른 데서 얻은 흡수가 먼저 깎임
            s.shield = Math.max(0, Math.min(s.shield, p.getAbsorptionAmount() - lost));
        }
        long now = System.currentTimeMillis();
        if (event.getFinalDamage() + lost <= 0 || !has(p, SHOUT) || now < shoutAt.getOrDefault(p.getUniqueId(), 0L)) return;
        shoutAt.put(p.getUniqueId(), now + SHOUT_EVERY_MS.l());
        plugin.getServer().getScheduler().runTask(plugin, () -> {          // 이 피해가 들어간 뒤
            if (p.isOnline() && !p.isDead() && owns(p)) shout(p);
        });
    }

    private void shout(Player p) {
        State s = state(p);
        endShout(p, s);
        AttributeInstance hp = p.getAttribute(Attribute.MAX_HEALTH), max = p.getAttribute(Attribute.MAX_ABSORPTION);
        double had = p.getAbsorptionAmount();
        s.shield = (hp == null ? 20 : hp.getValue()) * SHOUT_SHIELD.d();
        s.shoutUntil = System.currentTimeMillis() + SHOUT_MS.l();
        if (max != null) {
            max.removeModifier(shieldKey);
            max.addTransientModifier(new AttributeModifier(shieldKey, s.shield, AttributeModifier.Operation.ADD_NUMBER));
        }
        p.setAbsorptionAmount(had + s.shield);
        PlayerSpeed.set(p, SHOUT_SOURCE, 1 + SHOUT_SPEED.d(), 1, false);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 0.6f, 1.3f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void endShout(Player p, State s) {
        if (s.shoutUntil <= 0) return;
        s.shoutUntil = 0;
        double left = Math.max(0, p.getAbsorptionAmount() - s.shield);
        s.shield = 0;
        AttributeInstance max = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (max != null) max.removeModifier(shieldKey);
        p.setAbsorptionAmount(left);
        PlayerSpeed.clear(p, SHOUT_SOURCE);
    }

    private void tickShout() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (en.getValue().shoutUntil <= 0 || now < en.getValue().shoutUntil) continue;
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p != null) endShout(p, en.getValue());
        }
    }

    // =========================================================================
    // 애드온 : 처형 — 위더에 걸린 대상이 죽으면 남은 위더 피해만큼 회복
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onKill(EntityDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e instanceof Player dead && states.get(dead.getUniqueId()) instanceof State s) endShout(dead, s);
        WitherMark m = withers.remove(e.getUniqueId());
        if (m == null) return;
        long left = m.until() - System.currentTimeMillis();
        Player owner = plugin.getServer().getPlayer(m.owner());
        if (left <= 0 || owner == null || owner == e || owner.isDead() || !owns(owner) || !has(owner, EXECUTE)) return;
        AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
        double heal = left / (WITHER_BONUS_INTERVAL.i() * 50.0) * witherDamage(owner) * m.damageMult();
        owner.heal(Math.min(heal, max == null ? 20 : max.getValue()));
        owner.getWorld().spawnParticle(Particle.HEART, owner.getLocation().add(0, 1.6, 0), 4, 0.4, 0.3, 0.4, 0);
    }

    private static double witherDamage(Player owner) {
        return WITHER_BASE_DAMAGE.d() + Math.floor(StatBridge.getMagic(owner) / WITHER_BONUS_PER_AP.i());
    }

    // =========================================================================
    // 애드온 : 선풍
    // =========================================================================

    /** @return 이 F 를 썼으면 true */
    private boolean gale(Player p, AbilityManager m) {
        Thrown t = swords.get(p.getUniqueId());
        if (t == null || t.returning || !has(p, GALE) || runs.containsKey(p.getUniqueId()) || AbilityUtil.mainHand(p).getType() != t.type) return false;
        long now = System.currentTimeMillis();
        if (t.galeUntil > 0 || now - t.thrownAt < GALE_AFTER_MS.l() || Root.isRooted(p) || Root.isStaggered(p)) return true;
        t.galeUntil = now + GALE_MS.l();
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.9f, 1.1f);
        m.showActionBar(p);
        return true;
    }

    /** 끌려가는 중. 끝나면 회수 */
    private void tickGale(Player p, Thrown t, long now) {
        Vector to = t.pos.clone().subtract(p.getLocation().toVector().add(new Vector(0, p.getHeight() / 2, 0)));
        double dist = to.length();
        boolean stop = now >= t.galeUntil || dist <= GALE_REACH || p.isDead() || p.getWorld() != t.world || runs.containsKey(p.getUniqueId())
                || Root.isRooted(p) || Root.isStaggered(p);
        p.setFallDistance(0);
        if (stop) {
            if (!p.isDead() && p.getWorld() == t.world && !runs.containsKey(p.getUniqueId())) p.setVelocity(p.getVelocity().multiply(0.3));
            startReturn(p, t);
            return;
        }
        p.setVelocity(to.multiply(Math.min(GALE_SPEED.d() / 20, dist) / dist));
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.9, 0), 2, 0.2, 0.3, 0.2, 0.01);
    }

    /** 도끼·검·낫·삽 */
    private static boolean isWeapon(ItemStack item) {
        return AbilityUtil.isAxe(item) || AbilityUtil.isSword(item) || AbilityUtil.isHoe(item)
                || (item != null && item.getType().name().endsWith("_SHOVEL"));
    }

    // =========================================================================
    // 시작
    // =========================================================================

    private void start(Player p, ItemStack weapon) {
        World world = p.getWorld();
        Location loc = p.getLocation();
        loc.setPitch(0);
        Run r = new Run();
        UUID uuid = p.getUniqueId();
        runs.put(uuid, r);

        // 분신 (마네킹) — 오른손에 무기, 왼손은 비움
        weapon.setAmount(1);
        r.body = AbilityUtil.spawnClone(p);
        r.body.setImmovable(false);
        r.body.setRotation(loc.getYaw(), 0);
        r.body.setBodyYaw(loc.getYaw());
        EntityEquipment eq = r.body.getEquipment();
        eq.setItemInMainHand(weapon);
        eq.setItemInOffHand(null);
        AttributeInstance step = r.body.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) step.setBaseValue(1.0);

        // 회전 도끼 3개 (분신에 태워서 같이 움직임)
        Location spinLoc = loc.clone();
        spinLoc.setYaw(0);
        spinLoc.setPitch(0);
        for (int i = 0; i < 3; i++) {
            Material axe = AXES[i];
            r.heads[i] = world.spawn(spinLoc, ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(axe));
                d.setPersistent(false);
            });
            r.sticks[i] = world.spawn(spinLoc, BlockDisplay.class, d -> {
                d.setBlock(Material.STRIPPED_DARK_OAK_WOOD.createBlockData());
                d.setPersistent(false);
            });
            r.body.addPassenger(r.heads[i]);
            r.body.addPassenger(r.sticks[i]);
        }
        updateSpin(r, false);

        // 카메라 (보이지 않는 디스플레이에 태움)
        r.camera = world.spawn(p.getEyeLocation().subtract(0, r.eyeOffset, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        r.camera.addPassenger(p);

        // 내 몸 숨기기
        r.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        // 돌진 거리 = 기본 + 마법 5당 1m → 속도는 그대로 두고 시간을 늘림
        double distance = DASH_TICKS.i() * DASH_SPEED.d() + Math.floor(StatBridge.getMagic(p) / DASH_PER_AP.i());
        r.dashTicks = (int) Math.ceil(distance / DASH_SPEED.d());
        r.dashSpeed = distance / r.dashTicks;
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, WINDUP_TICKS.i() + r.dashTicks + 20, 0, false, false, false));
        hideEquipment(p);
        if (has(p, FRENZY)) {
            long ms = (WINDUP_TICKS.i() + r.dashTicks + 20) * 50L;     // 끝나면 finish 에서 바로 풂
            Unstoppable.apply(p, RUN_SOURCE, ms);
            Unstoppable.apply(r.body, RUN_SOURCE, ms);
        }

        r.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !r.body.isValid() || !r.camera.isValid()) {
                    finish(uuid);
                    return;
                }
                t++;
                if (q.getVehicle() != r.camera) r.camera.addPassenger(q);

                r.angle += SPIN_DEG_PER_TICK;
                updateSpin(r, true);

                if (t <= WINDUP_TICKS.i()) {
                    // 선딜: 바라보는 방향으로 몸을 돌림
                    float yaw = q.getLocation().getYaw();
                    r.body.setRotation(yaw, 0);
                    r.body.setBodyYaw(yaw);
                    if (t == WINDUP_TICKS.i()) {
                        double rad = Math.toRadians(yaw);
                        r.dashDir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
                    }
                } else {
                    // 돌진: 회전 중심이 몸 앞쪽(위로 기울어짐)으로 옮겨감
                    double k = Math.min(1.0, (t - WINDUP_TICKS.i()) / (double) ARM_BLEND_TICKS);
                    r.arm = ARM_WINDUP.clone().multiply(1 - k).add(ARM_DASH.clone().multiply(k)).normalize();
                    r.armLen = ARM_LEN_WINDUP + (ARM_LEN_DASH - ARM_LEN_WINDUP) * k;
                    // 방향 고정, 위아래는 중력·지형 그대로
                    Vector v = r.dashDir.clone().multiply(r.dashSpeed);
                    v.setY(r.body.getVelocity().getY());
                    r.body.setVelocity(v);
                    r.path.add(r.body.getLocation().toVector().add(new Vector(0, 0.9, 0)));
                    r.pathTick.add(t);
                    dashWither(q, r);
                }
                trail(r, t);

                updateCamera(q, r);
                if (t % 5 == 0) hideEquipment(q);
                if (t >= WINDUP_TICKS.i() + r.dashTicks) {
                    finish(uuid);
                    afterTrail(r, t);
                }
            }
        };
        r.task.runTaskTimer(plugin, 1L, 1L);
    }

    // =========================================================================
    // 지나간 길 : 파란 전기
    // =========================================================================

    /** 지나간 지점들 중 TRAIL_TICKS 이내인 곳에 전기가 튐 */
    private static void trail(Run r, int now) {
        if (r.body == null || r.path.isEmpty()) return;
        World w = r.body.getWorld();
        for (int i = 0; i < r.path.size(); i++) {
            if (now - r.pathTick.get(i) > TRAIL_TICKS) continue;
            Vector c = r.path.get(i);
            w.spawnParticle(Particle.ELECTRIC_SPARK, c.getX(), c.getY(), c.getZ(), 4, 1.6, 0.8, 1.6, 0.05);
            if (Math.random() < 0.5) bolt(w, c);
        }
    }

    /** 짧은 지그재그 번개 */
    private static void bolt(World w, Vector center) {
        Vector p = center.clone().add(new Vector(Math.random() * 4.4 - 2.2, Math.random() * 2.6 - 0.8, Math.random() * 4.4 - 2.2));
        Vector dir = new Vector(Math.random() - 0.5, Math.random() * 0.6 - 0.1, Math.random() - 0.5).normalize();
        for (int seg = 0; seg < 4; seg++) {
            Vector next = p.clone().add(dir.clone().multiply(0.35))
                    .add(new Vector(Math.random() * 0.3 - 0.15, Math.random() * 0.3 - 0.15, Math.random() * 0.3 - 0.15));
            Vector d = next.clone().subtract(p);
            for (double s = 0; s <= 1.0; s += 0.25) {
                Vector q = p.clone().add(d.clone().multiply(s));
                w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, BOLT);
                w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, BOLT_CORE);
            }
            p = next;
        }
    }

    /** 돌진이 끝난 뒤에도 길에 남은 전기를 잠깐 더 보여줌 */
    private void afterTrail(Run r, int endTick) {
        if (r.path.isEmpty() || r.body == null) return;
        new BukkitRunnable() {
            private int t = endTick;

            @Override
            public void run() {
                if (++t > endTick + TRAIL_TICKS) {
                    cancel();
                    return;
                }
                trail(r, t);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 돌진 경로 폭 5m · 위 2m 안의 적에게 위더 (한 번씩) */
    private void dashWither(Player owner, Run r) {
        Location at = r.body.getLocation();
        for (LivingEntity e : at.getWorld().getNearbyLivingEntities(at, DASH_HALF_WIDTH.d() + 1, DASH_UP + 1, DASH_HALF_WIDTH.d() + 1)) {
            if (!isTarget(owner, e) || e == r.body || r.withered.contains(e.getUniqueId())) continue;
            double dx = e.getLocation().getX() - at.getX(), dz = e.getLocation().getZ() - at.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > DASH_HALF_WIDTH.d() + e.getWidth() / 2) continue;
            double dy = e.getLocation().getY() - at.getY();
            if (dy > DASH_UP || dy + e.getHeight() < -0.5) continue;
            r.withered.add(e.getUniqueId());
            applyWither(owner, e, 1, WITHER_TICKS.i() + (has(owner, FRENZY) ? FRENZY_WITHER_TICKS.i() : 0));
        }
    }

    // =========================================================================
    // 우클릭 + F : 도끼 휘두르기 / 검 던지기
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (gale(player, manager)) return true;
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        ItemStack hand = AbilityUtil.mainHand(player);
        UUID uuid = player.getUniqueId();
        if (AbilityUtil.isAxe(hand)) {
            if (runs.containsKey(uuid) || swinging.contains(uuid) || !manager.isReady(player, Cool.AB)) return true;
            skillCooldown(player, manager, Cool.AB, SWING_COOLDOWN.d());
            swing(player, hand.clone());
            return true;
        }
        if (AbilityUtil.isSword(hand)) {
            if (runs.containsKey(uuid) || swords.containsKey(uuid) || !manager.isReady(player, Cool.PS)) return true;
            skillCooldown(player, manager, Cool.PS, THROW_COOLDOWN.d());
            throwSword(player, hand.clone());
            return true;
        }
        return false;
    }

    // ----- 도끼 휘두르기 -----

    private void swing(Player p, ItemStack axe) {
        UUID uuid = p.getUniqueId();
        swinging.add(uuid);
        World world = p.getWorld();
        axe.setAmount(1);
        Location spawn = p.getLocation();
        spawn.setYaw(0);
        spawn.setPitch(0);
        ItemDisplay head = world.spawn(spawn, ItemDisplay.class, d -> {
            d.setItemStack(axe);
            d.setPersistent(false);
        });
        BlockDisplay stick = world.spawn(spawn, BlockDisplay.class, d -> {
            d.setBlock(Material.STRIPPED_DARK_OAK_WOOD.createBlockData());
            d.setPersistent(false);
        });
        p.addPassenger(head);
        p.addPassenger(stick);
        placeSwing(p, head, stick, 0, false);

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !head.isValid() || !stick.isValid()) {
                    end();
                    return;
                }
                t++;
                if (t <= SWING_HOLD_TICKS.i()) {
                    placeSwing(q, head, stick, 0, true);                  // 뒤에서 대기
                    return;
                }
                int k = t - SWING_HOLD_TICKS.i();
                if (k <= SWING_TICKS) {
                    placeSwing(q, head, stick, SWING_DEGREES * k / SWING_TICKS, true); // 오른쪽으로 270도
                    if (k == SWING_TICKS) swingHit(q);
                    return;
                }
                if (k >= SWING_TICKS + 4) end();
            }

            private void end() {
                cancel();
                swinging.remove(uuid);
                head.remove();
                stick.remove();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /**
     * sweepDeg 0 = 내 뒤, 90 = 오른쪽, 180 = 앞, 270 = 왼쪽.
     * 화면 기준 — 시선(좌우·위아래)을 돌리면 휘두르는 면도 같이 돌아감. 날은 휘두르는 면에 납작하게.
     */
    private static void placeSwing(Player p, ItemDisplay head, BlockDisplay stick, double sweepDeg, boolean interpolate) {
        Location pl = p.getLocation();
        Vector fwd = p.getEyeLocation().getDirection().normalize();
        Vector right = fwd.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() < 1e-6) {                 // 바로 위·아래를 볼 때
            double yaw = Math.toRadians(pl.getYaw());
            right = new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
        }
        right.normalize();
        Vector camUp = right.clone().crossProduct(fwd).normalize();
        double a = Math.toRadians(sweepDeg);
        Vector rad = fwd.clone().multiply(-Math.cos(a)).add(right.clone().multiply(Math.sin(a)));
        Vector ride = head.getLocation().toVector().subtract(pl.toVector());
        Vector center = new Vector(0, SWING_HEIGHT, 0).subtract(ride);
        placeBlade(head, stick, center, camUp, rad, SWING_RADIUS, SWING_SCALE, interpolate);
    }

    private void swingHit(Player p) {
        double damage = StatBridge.getAttackDamage(p) * SWING_RATIO.d();
        Location c = p.getLocation();
        int hits = 0;
        for (LivingEntity e : p.getWorld().getNearbyLivingEntities(c, SWING_RANGE.d() + 1, 2.5, SWING_RANGE.d() + 1)) {
            if (!isTarget(p, e)) continue;
            double dx = e.getLocation().getX() - c.getX(), dz = e.getLocation().getZ() - c.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > SWING_RANGE.d() + e.getWidth() / 2) continue;
            e.setNoDamageTicks(0);
            AttributeInstance max = e.getAttribute(Attribute.MAX_HEALTH);
            boolean execute = has(p, EXECUTE) && e.getHealth() < (max == null ? 20 : max.getValue()) * EXECUTE_HP.d();
            if (execute) e.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, e.getLocation().add(0, e.getHeight() * 0.7, 0), 8, 0.3, 0.3, 0.3, 0.1);
            try (var look = DamageLook.special(p)) {
                AbilityUtil.abilityDamage(e, damage * (execute ? 1 + EXECUTE_BONUS.d() : 1), p);
            }
            applyWither(p, e);
            hits++;
        }
        p.getWorld().spawnParticle(Particle.SWEEP_ATTACK, c.clone().add(0, SWING_HEIGHT, 0), 6, 2, 0.2, 2, 0);
        if (hits > 0) {
            AbilityManager m = plugin.getAbilityManager();
            m.set(p, Cool.AB, Math.max(0, m.get(p, Cool.AB) - SWING_REDUCE_PER_HIT.d() * hits));
        }
    }

    // ----- 검 던지기 -----

    /** 던진 검이 있을 때 우클릭 → 회수 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Thrown t = swords.get(player.getUniqueId());
        if (t == null) return false;
        if (!t.returning && System.currentTimeMillis() >= t.recallLockUntil && manager.isFreshRightClick(player)) startReturn(player, t);
        return true;
    }

    private void throwSword(Player p, ItemStack sword) {
        AbilityUtil.useWear(p, sword);
        sword.setAmount(1);
        Vector aim = p.getEyeLocation().getDirection();
        throwSword(p, sword, aim, false);
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(aim)) throwSword(p, sword, d, true);   // 다중 발사 : 검 3개 (추가 2개 회수 X)
    }

    private void throwSword(Player p, ItemStack sword, Vector aim, boolean extra) {
        Location eye = p.getEyeLocation().setDirection(aim);
        Thrown t = new Thrown();
        t.world = eye.getWorld();
        t.pos = eye.toVector();
        double ap = StatBridge.getMagic(p);
        double speed = Math.min(THROW_MAX_SPEED.d(), THROW_SPEED.d() + Math.floor(ap / 10) * THROW_SPEED_PER_10AP.d());
        t.stone = has(p, STONE);
        t.type = sword.getType();
        if (t.stone) speed += STONE_SPEED.d() / 20;
        double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(t, af);
        t.vel = eye.getDirection().multiply(speed / af);
        t.maxTravel = THROW_MAX_TRAVEL.d() + Math.floor(ap / THROW_RANGE_PER_AP.i());
        t.water = new WaterShot(t.maxTravel);
        t.yaw = eye.getYaw() - 90f;
        t.extra = extra;
        t.pierce = new AbilityUtil.Pierce(p);
        t.thrownAt = System.currentTimeMillis();
        t.recallLockUntil = t.thrownAt + RECALL_LOCK_MS;
        t.display = t.world.spawn(eye, ItemDisplay.class, d -> {
            d.setItemStack(sword);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setRotation(t.yaw, 0);
        });
        UUID uuid = p.getUniqueId();
        if (!extra) swords.put(uuid, t);
        t.task = new BukkitRunnable() {
            @Override
            public void run() {
                tickSword(uuid, t);
            }
        };
        t.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void tickSword(UUID uuid, Thrown t) {
        Player owner = plugin.getServer().getPlayer(uuid);
        if (owner == null || !t.display.isValid()) {
            discardSword(uuid, t);
            return;
        }
        long now = System.currentTimeMillis();

        // ----- 돌아오는 중 -----
        if (t.returning) {
            Vector to = owner.getEyeLocation().toVector().subtract(new Vector(0, 0.4, 0)).subtract(t.pos);
            double dist = to.length();
            if (dist < 1.2 || !owner.getWorld().equals(t.world)) {
                discardSword(uuid, t);
                return;
            }
            Vector from = t.pos.clone();
            Vector next = from.clone().add(to.normalize().multiply(Math.min((RETURN_SPEED + (t.stone ? STONE_SPEED.d() / 20 : 0)) * t.water.speed() * t.returnWater.speed(), dist)));
            if (!t.returnWater.advance(t.world, from, next) || t.water.speed() * t.returnWater.speed() < WaterShot.MIN_SPEED) {
                discardSword(uuid, t);
                return;
            }
            t.pos = next;
            returnHits(owner, t, from, t.pos);
            renderSword(t, true);
            return;
        }

        if (t.galeUntil > 0) {
            tickGale(owner, t, now);
            if (t.returning) return;
        } else if (now - t.thrownAt >= THROW_LIFE_MS.l()) {   // 최대 4초
            startReturn(owner, t);
            return;
        }

        // ----- 꽂혀 있는 중 -----
        if (t.stuck) {
            if (t.stuckEntity != null) {
                if (t.stuckEntity.isValid() && !t.stuckEntity.isDead()) {
                    t.pos = t.stuckEntity.getLocation().toVector().add(t.stuckOffset);
                } else {
                    t.stuckEntity = null;
                }
            }
            renderSword(t, false);
            return;
        }

        // ----- 날아가는 중 -----
        Vector move = t.vel.clone().multiply(t.water.speed());
        double len = move.length();
        Vector dir = t.vel.clone().normalize();
        RayTraceResult hit = t.world.rayTrace(t.pos.toLocation(t.world), dir, len, FluidCollisionMode.NEVER, true, 0.3 + (t.stone ? STONE_SIZE.d() : 0),
                e -> e instanceof LivingEntity le && isTarget(owner, le) && t.pierce.fresh(e));
        Vector next = hit != null ? hit.getHitPosition() : t.pos.clone().add(move);
        if (!t.water.advance(t.world, t.pos, next)) {
            if (t.water.speed() < WaterShot.MIN_SPEED) {
                discardSword(uuid, t);
                return;
            }
            if (t.water.range() < t.maxTravel) {
                t.pos = next;
                startReturn(owner, t);
                return;
            }
        }
        if (hit != null) {
            Vector at = next;
            if (hit.getHitEntity() instanceof LivingEntity victim) {
                victim.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(victim, StatBridge.getAttackDamage(owner) * THROW_RATIO.d() * stone(t) * t.water.damage() * t.pierce.mult(), owner, AbilityUtil.Kind.PROJECTILE, t.pos.clone());
                applyWither(owner, victim, t.water.damage());
                if (t.pierce.after(victim)) {           // 관통 : 꽂히지 않고 계속 날아감
                    t.travelled += t.pos.distance(at);
                    t.pos = at;
                    renderSword(t, true);
                    return;
                }
                t.stuckEntity = victim;
                t.stuckOffset = at.clone().subtract(victim.getLocation().toVector());
                t.pos = at;
            } else {
                t.pos = at.subtract(dir.multiply(0.1));
            }
            t.stuck = true;
            renderSword(t, false);
            return;
        }
        t.pos = next;
        t.travelled += len;
        t.vel.multiply(THROW_DRAG).setY(t.vel.getY() - THROW_GRAVITY * AbilityUtil.arcOf(t));
        t.world.spawnParticle(Particle.CRIT, t.pos.toLocation(t.world), 1, 0, 0, 0, 0);
        if (t.travelled >= t.maxTravel) {           // 사거리만큼 날아가도 안 꽂힘 → 회수
            startReturn(owner, t);
            return;
        }
        renderSword(t, true);
    }

    /** 회수 시작. 검이 적에게 꽂혀 있었다면 그 적을 살짝 띄운 뒤 내 쪽으로 끌어옴 */
    private void startReturn(Player owner, Thrown t) {
        if (t.extra) {                              // 추가 검 = 돌아오지 않고 사라짐
            discardSword(owner.getUniqueId(), t);
            return;
        }
        LivingEntity victim = t.stuckEntity;
        t.returning = true;
        t.returnWater = new WaterShot(t.maxTravel + owner.getEyeLocation().toVector().distance(t.pos));
        t.stuck = false;
        t.stuckEntity = null;
        t.returnHits.clear();
        if (victim == null || !victim.isValid() || victim.isDead() || !victim.getWorld().equals(owner.getWorld())) return;
        Cc.push(victim, Cc.Type.PULL, new Vector(0, PULL_LIFT, 0));                    // 1) 살짝 위로
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {      // 2) 내 쪽으로
            if (!victim.isValid() || victim.isDead() || !owner.isOnline() || !victim.getWorld().equals(owner.getWorld())) return;
            Vector toMe = owner.getLocation().toVector().subtract(victim.getLocation().toVector());
            double dist = Math.min(PULL_DISTANCE.d(), Math.max(0, toMe.clone().setY(0).length() - 1.5)); // 내 앞을 지나치지 않게
            Cc.push(victim, Cc.Type.PULL, AbilityUtil.knockback(toMe, dist, 0.25));
        }, PULL_DELAY_TICKS);
    }

    private void returnHits(Player owner, Thrown t, Vector from, Vector to) {
        double damage = StatBridge.getAttackDamage(owner) * RETURN_RATIO.d() * stone(t);
        double radius = RETURN_HIT_RADIUS + (t.stone ? STONE_SIZE.d() : 0);
        Vector mid = from.clone().add(to).multiply(0.5);
        for (LivingEntity e : t.world.getNearbyLivingEntities(mid.toLocation(t.world), from.distance(to) / 2 + radius + 1)) {
            if (!isTarget(owner, e)) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > radius) continue;
            if (!t.returnHits.add(e.getUniqueId())) continue;
            e.setNoDamageTicks(0);
            double damageMult = t.water.damage() * t.returnWater.damage();
            AbilityUtil.abilityDamage(e, damage * damageMult, owner, AbilityUtil.Kind.PROJECTILE, from);
            applyWither(owner, e, damageMult);
        }
    }

    private static double stone(Thrown t) {
        return t.stone ? 1 + STONE_DAMAGE.d() : 1;
    }

    private static void renderSword(Thrown t, boolean spin) {
        if (spin) t.angle += SWORD_SPIN;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.toRadians(45) + t.angle);
        t.display.setInterpolationDelay(0);
        t.display.setInterpolationDuration(1);
        t.display.setTransformation(new Transformation(new Vector3f(), rot, new Vector3f(SWORD_SCALE), new Quaternionf()));
        Location loc = t.pos.toLocation(t.world);
        loc.setYaw(t.yaw);
        loc.setPitch(0);
        t.display.teleport(loc);
    }

    private void discardSword(UUID uuid, Thrown t) {
        if (t.task != null) t.task.cancel();
        if (t.display != null) t.display.remove();
        if (swords.get(uuid) == t) swords.remove(uuid);
    }

    // =========================================================================
    // 위더 · 패시브 회복
    // =========================================================================

    private static boolean isTarget(Player owner, LivingEntity e) {
        return AbilityUtil.canHit(owner, e);
    }

    private void applyWither(Player owner, LivingEntity e) {
        applyWither(owner, e, 1);
    }

    private void applyWither(Player owner, LivingEntity e, double damageMult) {
        applyWither(owner, e, damageMult, WITHER_TICKS.i());
    }

    private void applyWither(Player owner, LivingEntity e, double damageMult, int ticks) {
        e.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, ticks, 0));
        long until = System.currentTimeMillis() + ticks * 50L;
        WitherMark old = withers.get(e.getUniqueId());
        if (old != null && old.owner().equals(owner.getUniqueId())) until = Math.max(until, old.until());      // 길게 건 것을 짧게 덮지 않음
        withers.put(e.getUniqueId(), new WitherMark(owner.getUniqueId(), until, damageMult));
    }

    /**
     * 패시브 : 내가 건 위더가 있는 동안 0.5초마다 2 + 마법 20당 1 피해 (일반 피해라 방어력 적용, 밀려나지 않음).
     * 이 피해로 실제 깎은 체력(흡수 포함)만큼 내 체력 회복. 우유 등으로 위더가 풀리면 멈춤.
     */
    private void witherBonusTick() {
        if (withers.isEmpty()) return;
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, WitherMark> en : List.copyOf(withers.entrySet())) {        // 피해로 죽으면 onKill 이 목록을 바꿈
            WitherMark m = en.getValue();
            if (now > m.until()
                    || !(plugin.getServer().getEntity(en.getKey()) instanceof LivingEntity victim)
                    || !victim.isValid() || victim.isDead() || !victim.hasPotionEffect(PotionEffectType.WITHER)) {
                withers.remove(en.getKey());
                continue;
            }
            Player owner = plugin.getServer().getPlayer(m.owner());
            if (owner == null || owner.isDead() || !owns(owner)) continue;
            double damage = witherDamage(owner);
            double before = victim.getHealth() + victim.getAbsorptionAmount();
            Vector vel = victim.getVelocity();
            victim.setNoDamageTicks(0);
            try (var look = DamageLook.minor(owner)) {
                AbilityUtil.abilityDamage(victim, damage * m.damageMult(), owner, AbilityUtil.Kind.EXTRA);
            }
            victim.setVelocity(vel);                         // 밀려나지 않게
            double after = victim.isDead() ? 0 : victim.getHealth() + victim.getAbsorptionAmount();
            double dealt = Math.max(0, before - after);
            if (dealt > 0) {
                AttributeInstance max = owner.getAttribute(Attribute.MAX_HEALTH);
                double maxHp = max == null ? 20 : max.getValue();
                owner.setHealth(Math.min(maxHp, owner.getHealth() + dealt));
            }
        }
    }

    // =========================================================================
    // 회전 도끼
    // =========================================================================

    /**
     * 왼쪽 어깨에서 뻗은 지점을 중심으로 도끼 3개가 돎. 회전축 = 그 방향, 자루는 중심에서 바깥쪽으로 뻗음.
     * 디스플레이는 분신에 타 있으므로, 디스플레이 위치 기준으로 손 위치를 계산해서 옮겨 그림.
     */
    private static void updateSpin(Run r, boolean interpolate) {
        if (r.body == null || r.heads[0] == null) return;
        Location bl = r.body.getLocation();
        double yaw = Math.toRadians(bl.getYaw());
        Vector fwd = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        Vector left = new Vector(Math.cos(yaw), 0, Math.sin(yaw));
        Vector up = new Vector(0, 1, 0);

        Vector axis = toWorld(r.arm, fwd, left, up).normalize();
        Vector shoulder = left.clone().multiply(SHOULDER_LEFT).add(new Vector(0, SHOULDER_UP, 0));
        Vector hand = shoulder.add(axis.clone().multiply(r.armLen));             // 발 기준 회전 중심
        Vector ride = r.heads[0].getLocation().toVector().subtract(bl.toVector()); // 발 → 디스플레이(탑승 지점)
        Vector handRel = hand.subtract(ride);                                      // 디스플레이 기준 손 위치

        // 회전면의 기준 방향 두 개
        Vector ref = Math.abs(axis.getY()) < 0.9 ? up : fwd;
        Vector e1 = ref.clone().subtract(axis.clone().multiply(axis.dot(ref))).normalize();
        Vector e2 = axis.clone().crossProduct(e1);

        for (int i = 0; i < 3; i++) {
            double th = Math.toRadians(r.angle + 120.0 * i);
            Vector rad = e1.clone().multiply(Math.cos(th)).add(e2.clone().multiply(Math.sin(th)));
            placeBlade(r.heads[i], r.sticks[i], handRel, axis, rad, AXE_RADIUS, AXE_SCALE, interpolate);
        }
    }

    /**
     * 도끼(날) + 긴 자루 배치. center = 디스플레이 위치 기준 회전 중심, axis = 회전축(날 면의 수직 방향),
     * rad = 중심 → 바깥 방향, radius = 중심 → 도끼 그림 중심 거리
     */
    private static void placeBlade(ItemDisplay head, BlockDisplay stick, Vector center, Vector axis, Vector rad,
                                   float radius, float scale, boolean interpolate) {
        Vector3f a = new Vector3f((float) axis.getX(), (float) axis.getY(), (float) axis.getZ()).normalize();
        Vector3f h = new Vector3f((float) center.getX(), (float) center.getY(), (float) center.getZ());
        Vector3f rd = new Vector3f((float) rad.getX(), (float) rad.getY(), (float) rad.getZ()).normalize();
        Vector3f side = new Vector3f(rd).cross(a);                    // 회전 방향
        // X → 회전축, Y → 회전 방향, Z → 바깥쪽
        Quaternionf frame = new Quaternionf().setFromNormalized(new Matrix3f(a, side, rd));
        Quaternionf modelFix = new Quaternionf()
                .rotateY((float) Math.toRadians(-90))
                .rotateZ((float) Math.toRadians(MODEL_FIX_DEG));   // 도끼 날 끝 → +Z, 그림 면 → X

        Vector3f headPos = new Vector3f(rd).mul(radius).add(h);
        apply(head, new Transformation(headPos, new Quaternionf(frame).mul(modelFix), new Vector3f(scale), new Quaternionf()), interpolate);

        float len = radius - 0.35f * scale;
        Vector3f stickPos = new Vector3f(h)
                .sub(new Vector3f(a).mul(STICK_THICK / 2))
                .sub(new Vector3f(side).mul(STICK_THICK / 2));
        apply(stick, new Transformation(stickPos, new Quaternionf(frame),
                new Vector3f(STICK_THICK, STICK_THICK, len), new Quaternionf()), interpolate);
    }

    /** 분신 기준 (왼쪽, 위, 앞) → 월드 방향 */
    private static Vector toWorld(Vector local, Vector fwd, Vector left, Vector up) {
        return left.clone().multiply(local.getX()).add(up.clone().multiply(local.getY())).add(fwd.clone().multiply(local.getZ()));
    }

    private static void apply(org.bukkit.entity.Display d, Transformation tf, boolean interpolate) {
        if (d == null || !d.isValid()) return;
        d.setInterpolationDelay(0);
        d.setInterpolationDuration(interpolate ? 1 : 0);
        d.setTransformation(tf);
    }

    // =========================================================================
    // 3인칭 카메라 (분신 뒤에서 내 시선 방향으로 따라감)
    // =========================================================================

    private static void updateCamera(Player q, Run r) {
        World world = r.body.getWorld();
        Location pivot = r.body.getLocation().add(0, CAM_PIVOT_Y, 0);
        Vector back = q.getEyeLocation().getDirection().multiply(-1);
        double dist = CAM_DIST;
        RayTraceResult hit = world.rayTraceBlocks(pivot, back, CAM_DIST, FluidCollisionMode.NEVER, true);
        if (hit != null) dist = Math.max(0.6, hit.getHitPosition().distance(pivot.toVector()) - 0.3);
        Vector eye = pivot.toVector().add(back.multiply(dist));

        // 탑승 시 눈 높이 차이 측정
        double off = q.getEyeLocation().getY() - r.camera.getLocation().getY();
        if (off > 0.1 && off < 3) r.eyeOffset = off;

        Location camLoc = eye.toLocation(world).subtract(0, r.eyeOffset, 0);
        camLoc.setYaw(0);
        camLoc.setPitch(0);
        r.camera.teleport(camLoc);   // 지금 버전은 탄 사람을 태운 채로 이동함 (예전 RETAIN_PASSENGERS 불필요)
    }

    // =========================================================================
    // 장비 숨기기 · 복구
    // =========================================================================

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private void hideEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot s : SLOTS) air.put(s, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
        // 1인칭 손에 든 아이템도 안 보이게 (끝나면 updateInventory 로 복구)
        p.sendEquipmentChange(p, EquipmentSlot.HAND, new ItemStack(Material.AIR));
    }

    private void showEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot s : SLOTS) {
            ItemStack it = eq.getItem(s);
            real.put(s, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
        p.updateInventory();
    }

    // =========================================================================
    // 끝
    // =========================================================================

    private void finish(UUID uuid) {
        Run r = runs.remove(uuid); // 먼저 지워야 내리기 취소에 안 걸림
        if (r == null) return;
        if (r.task != null) r.task.cancel();
        Location end = r.body != null && r.body.isValid() ? r.body.getLocation() : null;
        Player p = plugin.getServer().getPlayer(uuid);
        Unstoppable.release(r.body, RUN_SOURCE);
        if (p != null) {
            Unstoppable.release(p, RUN_SOURCE);
            p.leaveVehicle();
            if (end != null) {
                end.setYaw(p.getLocation().getYaw());
                end.setPitch(p.getLocation().getPitch());
                p.teleport(end);
            }
            p.setFallDistance(0);
            p.removePotionEffect(PotionEffectType.INVISIBILITY);
            if (r.prevInvis != null) p.addPotionEffect(r.prevInvis);
            showEquipment(p);
        }
        for (int i = 0; i < 3; i++) {
            if (r.heads[i] != null) r.heads[i].remove();
            if (r.sticks[i] != null) r.sticks[i].remove();
        }
        if (r.body != null) r.body.remove();
        if (r.camera != null) r.camera.remove();
    }

    /** 돌진 중에는 카메라에서 내릴 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player p && runs.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    /** 돌진 중에는 본체(투명한 나)가 피해를 받지 않음 */
    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player p && runs.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ps = manager.get(player, Cool.PS), ac = manager.get(player, Cool.AC);
        Thrown t = swords.get(player.getUniqueId());
        State s = states.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        boolean gale = t != null && !t.returning && has(player, GALE), frenzy = s != null && now < s.hasteUntil && has(player, FRENZY),
                shout = s != null && now < s.shoutUntil;
        if (ab <= 0 && ps <= 0 && ac <= 0 && !gale && !frenzy && !shout) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("휘두르기 ").append(Cool.format(ab)).append("s");
        if (ps > 0) text.append(text.isEmpty() ? "" : "  |  ").append("검 던지기 ").append(Cool.format(ps)).append("s");
        if (ac > 0) text.append(text.isEmpty() ? "" : "  |  ").append("살육 ").append(Cool.format(ac)).append("s");
        if (frenzy) text.append(text.isEmpty() ? "" : "  |  ").append("광분 ").append(Cool.format((s.hasteUntil - now) / 1000.0)).append("s");
        if (shout) text.append(text.isEmpty() ? "" : "  |  ").append("외침 ").append(Cool.format((s.shoutUntil - now) / 1000.0)).append("s");
        if (gale && t.galeUntil <= 0 && now - t.thrownAt >= GALE_AFTER_MS.l()) text.append(text.isEmpty() ? "" : "  |  ").append("선풍 F");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        finish(uuid);
        Thrown t = swords.get(uuid);
        if (t != null) discardSword(uuid, t);
        lastInventoryClick.remove(uuid);
        State s = states.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s != null && p != null) endShout(p, s);
    }
}
