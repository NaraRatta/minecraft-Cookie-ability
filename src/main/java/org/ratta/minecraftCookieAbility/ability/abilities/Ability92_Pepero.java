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
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.Patch;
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
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 92번 - 빼빼로 (Claude, 2026-12-03)
 *   [앉기 + F] 무장 (CombatStance, 9번 칸 = 끝). 피해 = 무장 직전 무기 공격력. 무장을 풀면 분신 · 강화도 바로 끝
 *   패시브 : 능력으로 플레이어를 맞히면 그 대상의 배고픔 −1 (대상마다 1초에 한 번)
 *            배고픔 + 포화 15 기준 : 1 많을 때마다 순수 공격력 (무기 제외) +5%, 1 적을 때마다 −4%
 *   1 일반 빼빼로 : 좌클릭 = 근접 (떨어지는 중이면 치명타 150%). 우클릭 = 길이 3단계 (0.6초 딜레이)
 *       사거리 100 · 120 · 140%, 공격속도 100 · 85 · 70%, 피해 100 · 110 · 120%, 이동 속도 100 · 80 · 60% (점프로 못 피함)
 *       F = 1초 뒤 분신 5명 20초 (체력 50%, 배고픔 −1), 피해 25%, 때릴 때마다 분신 체력 3% 소모. 생기는 순간 든 칸이 분신의 무기
 *         일반 = 일반 빼빼로로 때린 대상을 쫓음 (길이 단계의 이동 속도도 따름) / 아몬드 = 근접 + 4m 안 초콜릿 자동 흡수 / 초코필드 = 차지 뒤 다트, 한 명당 F 한 번
 *         쿨타임 70초 (쓴 때부터), 분신이 죽을 때마다 +5초
 *   2 아몬드 빼빼로 : 30m 안 다른 엔티티가 피해를 입으면 초콜릿 3개 (10초, 언제나). 우클릭 = 15m 안 초콜릿 끌어오기. 3개마다 배고픔 +1, 30개 = F 해금
 *       F = 40초 강화 : 크기 +20% (2초에 걸쳐), 이동 +10%, 점프력 +50%, 1칸 오르기
 *       강화 중 우클릭 (토글) = 선딜 2초 뒤 돌진 (속도 100 → 400%, 초당 60도), 다시 누르면 1초에 걸쳐 멈춤. 구조물에 부딪히면 끝 + 0.3초 경직. 돌진 10초마다 배고픔 −1
 *       돌진 중 땅에서 좌클릭 = 내려찍기 : 사거리 × 3 안 275%, 강화 시간 −6초, 돌진 끝
 *   3 초코필드 빼빼로 : 우클릭 꾹 2.1초 차지 + 좌클릭 = 다트 (안 보이는 화살, 초속 25m, 40m, 40%, 맞힐 때마다 초콜릿 +1, 간격 = 공격속도 간격 × 1.3)
 *   모습 : 평소 = 손에 든 리소스팩 아이템 (pepero:*), 돌진 준비 · 돌진 · 내려찍기 · 다트 차지 · 사격 중에만 ItemDisplay (손 아이템은 숨김). 분신 = 손에 든 아이템
 *       F = 1.2초 뒤 히트스캔 60m (피해 X) : 맞은 대상 발광 5초, 나는 이동 속도 +40% (신속 II) 5초. 쿨타임 60초
 */
public class Ability92_Pepero extends CombatStance {

    private static final int S_PLAIN = 0, S_ALMOND = 1, S_FILLED = 2;
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HUNGER_BASE = Patch.of(92, "passive", "hunger_base", 15, "HUNGER_BASE");
    private static final Patch.Val HUNGER_UP = Patch.of(92, "passive", "hunger_up", 0.05, "HUNGER_UP");
    private static final Patch.Val HUNGER_DOWN = Patch.of(92, "passive", "hunger_down", 0.04, "HUNGER_DOWN");
    private static final Patch.Val HUNGER_HIT_MS = Patch.ofInt(92, "passive", "hunger_hit_ms", 1000, "HUNGER_HIT_MS");
    private static final Patch.Val SWORD_MS = Patch.ofInt(92, "1 plain", "sword_ms", 625, "검 (1.6) 기준 공격 간격");
    private static final Patch.Val CRIT = Patch.of(92, "1 plain", "crit", 1.5, "CRIT");
    private static final Patch.Val LENGTH_MS = Patch.ofInt(92, "1 plain", "length_ms", 600, "LENGTH_MS");
    private static final Patch.Val LEN_REACH = Patch.ofList(92, "1 plain", "len_reach", new double[]{1.0, 1.2, 1.4}, "LEN_REACH");
    private static final Patch.Val LEN_SPEED = Patch.ofList(92, "1 plain", "len_speed", new double[]{1.0, 0.85, 0.70}, "LEN_SPEED");
    private static final Patch.Val LEN_DMG = Patch.ofList(92, "1 plain", "len_dmg", new double[]{1.0, 1.1, 1.2}, "LEN_DMG");
    private static final Patch.Val LEN_WALK = Patch.ofList(92, "1 plain", "len_walk", new double[]{1.0, 0.8, 0.6}, "LEN_WALK");
    private static final Patch.Val CLONE_COOLDOWN = Patch.of(92, "1 F clones", "clone_cooldown", 70, "CLONE_COOLDOWN");
    private static final Patch.Val CLONES = Patch.ofInt(92, "1 F clones", "clones", 5, "CLONES");
    private static final Patch.Val CLONE_TICKS = Patch.ofInt(92, "1 F clones", "clone_ticks", 400, "CLONE_TICKS");
    private static final Patch.Val CLONE_DEATH = Patch.of(92, "1 F clones", "clone_death", 5, "CLONE_DEATH");
    private static final Patch.Val CLONE_HP = Patch.of(92, "1 F clones", "clone_hp", 0.5, "CLONE_HP");
    private static final Patch.Val CLONE_DMG = Patch.of(92, "1 F clones", "clone_dmg", 0.25, "CLONE_DMG");
    private static final Patch.Val CLONE_COST = Patch.of(92, "1 F clones", "clone_cost", 0.03, "CLONE_COST");
    private static final Patch.Val CLONE_DELAY = Patch.ofInt(92, "1 F clones", "clone_delay", 20, "CLONE_DELAY");
    private static final Patch.Val CHOCO_RANGE = Patch.of(92, "2 almond choco", "choco_range", 30, "CHOCO_RANGE");
    private static final Patch.Val CHOCO_DROP = Patch.ofInt(92, "2 almond choco", "choco_drop", 3, "CHOCO_DROP");
    private static final Patch.Val CHOCO_MAX = Patch.ofInt(92, "2 almond choco", "choco_max", 30, "CHOCO_MAX");
    private static final Patch.Val CHOCO_TICKS = Patch.ofInt(92, "2 almond choco", "choco_ticks", 200, "CHOCO_TICKS");
    private static final Patch.Val CHOCO_FEED = Patch.ofInt(92, "2 almond choco", "choco_feed", 3, "CHOCO_FEED");
    private static final Patch.Val BUFF_TICKS = Patch.ofInt(92, "2 F buff", "buff_ticks", 800, "BUFF_TICKS");
    private static final Patch.Val BUFF_SCALE = Patch.of(92, "2 F buff", "buff_scale", 0.2, "BUFF_SCALE");
    private static final Patch.Val BUFF_WALK = Patch.of(92, "2 F buff", "buff_walk", 1.1, "BUFF_WALK");
    private static final Patch.Val BUFF_JUMP = Patch.of(92, "2 F buff", "buff_jump", 0.5, "BUFF_JUMP");
    private static final Patch.Val BUFF_STEP = Patch.of(92, "2 F buff", "buff_step", 0.5, "BUFF_STEP");
    private static final Patch.Val WIND_TICKS = Patch.of(92, "2 buff right charge", "wind_ticks", 40, "최고 속도까지 3초 — 임의로 정한 값");
    private static final Patch.Val RAMP_TICKS = Patch.of(92, "2 buff right charge", "ramp_ticks", 60, "최고 속도까지 3초 — 임의로 정한 값");
    private static final Patch.Val CHARGE_GAIN = Patch.of(92, "2 buff right charge", "charge_gain", 3, "최고 400%");
    private static final Patch.Val TURN_PER_TICK = Patch.of(92, "2 buff right charge", "turn_per_tick", 3.0, "걷기 초속 4.3m, 초당 60도");
    private static final Patch.Val SLAM_RATIO = Patch.of(92, "2 buff right charge", "slam_ratio", 2.75, "SLAM_RATIO");
    private static final Patch.Val SLAM_REACH = Patch.of(92, "2 buff right charge", "slam_reach", 3, "SLAM_REACH");
    private static final Patch.Val SLAM_COST = Patch.ofInt(92, "2 buff right charge", "slam_cost", 120, "SLAM_COST");
    private static final Patch.Val DART_TICKS = Patch.of(92, "3 filled dart", "dart_ticks", 42, "DART_TICKS");
    private static final Patch.Val DART_GAP = Patch.of(92, "3 filled dart", "dart_gap", 1.3, "DART_GAP");
    private static final Patch.Val DART_SPEED = Patch.of(92, "3 filled dart", "dart_speed", 1.25, "DART_SPEED");
    private static final Patch.Val DART_RATIO = Patch.of(92, "3 filled dart", "dart_ratio", 0.40, "DART_RATIO");
    private static final Patch.Val DART_RANGE = Patch.of(92, "3 filled dart", "dart_range", 40, "40m 에서 5m (8블록당 1m) 내려감");
    private static final Patch.Val DART_DROP = Patch.of(92, "3 filled dart", "dart_drop", 5, "40m 에서 5m (8블록당 1m) 내려감");
    private static final Patch.Val SNIPE_COOLDOWN = Patch.of(92, "3 F snipe", "snipe_cooldown", 60, "SNIPE_COOLDOWN");
    private static final Patch.Val SNIPE_TICKS = Patch.of(92, "3 F snipe", "snipe_ticks", 24, "SNIPE_TICKS");
    private static final Patch.Val SNIPE_RANGE = Patch.of(92, "3 F snipe", "snipe_range", 60, "SNIPE_RANGE");
    private static final Patch.Val SNIPE_SPEED = Patch.of(92, "3 F snipe", "snipe_speed", 1.4, "SNIPE_SPEED");
    private static final Patch.Val SNIPE_EFFECT = Patch.ofInt(92, "3 F snipe", "snipe_effect", 100, "SNIPE_EFFECT");
    // ===== 여기까지 =====
    // 배고픔
    // 1 일반
    private static final double CLONE_CHOCO = 4, CLONE_NEAREST = 6, CLONE_FARTHEST = 16;      // 흡수 범위 · 다트 분신의 거리 — 임의로 정한 값
    private static final double CLONE_FOLLOW = 8, CLONE_NEAR = 3.5;       // 8m 넘으면 따라와 3.5m 에서 멈춤
    private static final double CLONE_RUN = 0.27, CLONE_WALK = 0.22;      // 블록/틱 — 임의로 정한 값
    private static final double CLONE_LOSE = 40;                          // 대상을 놓치는 거리 — 임의로 정한 값
    private static final String CLONE_TAG = "pepero_clone";
    // 2 아몬드
    private static final double CHOCO_NEAR = 4, CHOCO_PULL = 15, CHOCO_SPEED = 0.6;
    private static final int CHOCO_UNLOCK = 30;
    private static final long CHOCO_GAP_MS = 1000;
    private static final int GROW_TICKS = 40;
    private static final int FADE_TICKS = 20, STUN_TICKS = 6, CHARGE_HUNGER = 200;
    private static final double WALK_BPT = 0.2159;   // 걷기 초속 4.3m, 초당 60도
    private static final int AFTER_TICKS = 20;                             // 강화 후딜 1초 · 이동 50% — 임의로 정한 값
    private static final double AFTER_WALK = 0.5;
    // 3 초코필드
    /** dartGravity() — /rk-patch 값으로 매번 계산 */
    private static double dartGravity() {
        return 2 * DART_DROP.d() / Math.pow(DART_RANGE.d() / DART_SPEED.d(), 2);
    }

    private static final String LEN_SOURCE = "pepero_len", BUFF_SOURCE = "pepero_buff", CHARGE_SOURCE = "pepero_charge", AFTER_SOURCE = "pepero_after", STUN_SOURCE = "pepero_stun", SNIPE_SOURCE = "pepero_snipe";
    private static final Particle.DustOptions CHOCO = new Particle.DustOptions(Color.fromRGB(0x5A3218), 1.1f);
    private static final Particle.DustOptions CREAM = new Particle.DustOptions(Color.fromRGB(0xE8C88A), 0.8f);
    private static final Particle.DustOptions PINK = new Particle.DustOptions(Color.fromRGB(0xE58AA8), 1.1f);
    private static final TextColor BISCUIT = TextColor.color(0xE8C88A), BROWN = TextColor.color(0xB07850);

    private static final class Extra {
        double reach = 3, pure = 1;
        long nextAttack;
        int swing, swingMax;             // 휘두르는 모습 (남은 틱)
        ItemDisplay prop;                // 기술 쓰는 동안의 빼빼로
        final String[] shown = new String[3];       // 손 아이템 모양
        boolean slam;
        // 1
        int length;
        long nextLength;
        double walk = 1;                 // 지금 적용된 길이 이동 속도
        final List<Clone> clones = new ArrayList<>();
        int cloneLeft;
        LivingEntity cloneTarget;
        int cloneDelay, cloneKind;       // 생기기까지 남은 틱 · 분신의 무기 칸
        // 2
        int choco, feed;
        int buffLeft, buffAge, after;    // after = 강화가 끝난 뒤 후딜
        double wind, ramp;
        boolean charging;
        boolean rush;                    // 돌진 켜짐 (우클릭 토글, 2026-12-04)
        int fade, stun, chargeTicks;
        float chargeYaw, stunYaw, stunPitch;
        double vy;
        // 3
        double dart;
        long nextDart;
        double snipeLeft;
        int speedLeft;
    }

    private static final class Clone {
        Mannequin body;
        int style;                       // 0 점프 · 1 와리가리 · 2 카이팅 · 3 들이대기 · 4 치명타
        long nextAttack;
        int age;
        boolean following, sniped;
        double charge, snipeLeft;        // 초코필드 분신
        int fast;
    }

    private static final class Choco {
        CubeModel.Instance inst;
        Location pos;
        int age;
        UUID puller;
        Mannequin to;                    // 아몬드 분신이 끌어감
    }

    private static final class Dart {
        Arrow arrow;
        UUID owner;
        Vector vel;
        double damage, gone;
        Clone clone;
        int age;
    }

    private final NamespacedKey hungerKey, scaleKey, jumpKey, stepKey;
    private final CubeModel ballModel;
    private final List<Weapon> weapons;
    private final Map<UUID, Extra> extras = new HashMap<>();
    private final List<Choco> chocos = new ArrayList<>();
    private final Map<UUID, Long> chocoFrom = new HashMap<>();
    private final Map<UUID, Long> hungerHit = new HashMap<>();
    private final Map<UUID, Dart> darts = new HashMap<>();
    private final Map<UUID, Taunt> taunts = new HashMap<>();        // 분신에게 맞은 몹 → 그 분신

    private record Taunt(UUID owner, Mannequin body) {}

    public Ability92_Pepero(MinecraftCookieAbility plugin) {
        super(plugin, "pepero");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        hungerKey = new NamespacedKey(plugin, "pepero_hunger");
        scaleKey = new NamespacedKey(plugin, "pepero_scale");
        jumpKey = new NamespacedKey(plugin, "pepero_jump");
        stepKey = new NamespacedKey(plugin, "pepero_step");
        ballModel = CubeModel.load(plugin, "models/pepero_choco.txt");
        weapons = List.of(weapon(S_PLAIN, "일반 빼빼로"), weapon(S_ALMOND, "아몬드 빼빼로"), weapon(S_FILLED, "초코필드 빼빼로"));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickWorld, 1L, 1L);
    }

    private static Weapon weapon(int slot, String name) {
        return new Weapon(slot, name, BISCUIT, Material.STICK, false, null, new Vector3f(), 1f, new Quaternionf(), 0.55, 0.4, 0.45, false, 0, 0);
    }

    @Override
    public int id() {
        return 92;
    }

    @Override
    public String name() {
        return "빼빼로";
    }

    private Extra extra(Player p) {
        return extras.computeIfAbsent(p.getUniqueId(), k -> new Extra());
    }

    @Override
    protected List<Weapon> weapons() {
        return weapons;
    }

    @Override
    protected int maxAmmo(Player p) {
        return 1;
    }

    @Override
    protected boolean zoomable(int slot) {
        return false;
    }

    // =========================================================================
    // 모습 : 손에 든 아이템 (평소) / ItemDisplay (기술)
    // =========================================================================

    private static final String[] MODELS = {"strawberry_pepero_staff", "almond_pepero_club", "nude_pepero"};
    private static final float PROP_SCALE = 0.73f, PROP_BIG = 1.15f;      // 강화 중 — 임의로 정한 값
    private static final float GRIP = -12f / 16;                          // 잡는 곳 (모델 가운데에서 아래로)

    @Override
    protected NamespacedKey itemModel(Weapon w) {
        return new NamespacedKey("pepero", MODELS[w.slot()]);
    }

    /** 손에 든 아이템이 보일 때만 휘두르는 모습도 보임 */
    @Override
    protected boolean hideSwing(Player p) {
        return extra(p).prop != null;
    }

    private void hand(Player p, Extra x, int slot, String model) {
        if (model.equals(x.shown[slot])) return;
        ItemStack it = p.getInventory().getItem(slot);
        if (!isWeaponItem(it)) return;
        x.shown[slot] = model;
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(NamespacedKey.fromString(model));
        it.setItemMeta(meta);
        p.getInventory().setItem(slot, it);
    }

    private void tickLook(Player p, Extra x, int slot) {
        boolean charge = slot == S_ALMOND && (x.wind > 0 || x.charging), slam = slot == S_ALMOND && x.slam && x.swing > 0;
        boolean dart = slot == S_FILLED && x.dart > 0, snipe = slot == S_FILLED && x.snipeLeft > 0;
        boolean prop = charge || slam || dart || snipe;
        hand(p, x, S_PLAIN, "pepero:" + MODELS[S_PLAIN] + (x.length == 0 ? "" : "_" + (x.length + 1)));
        hand(p, x, S_ALMOND, prop && slot == S_ALMOND ? "minecraft:air" : "pepero:" + MODELS[S_ALMOND] + (x.buffLeft > 0 ? "_big" : ""));
        hand(p, x, S_FILLED, prop && slot == S_FILLED ? "minecraft:air" : "pepero:" + MODELS[S_FILLED]);
        if (!prop) {
            removeProp(x);
            return;
        }
        // 손 위치 (오른쪽 · 아래 · 앞), 세우는 각도 (0 = 앞, 90 = 위, 180 = 뒤), 바깥으로 기울기
        double right, down, forward, raise, lean = 0;
        if (slam) {
            double t = 1 - x.swing / (double) x.swingMax;
            right = 0.35;
            down = 0.2 + 0.35 * t;
            forward = 0.4 + 0.3 * t;
            raise = 125 - 180 * t;
            lean = 25 * (1 - t);
        } else if (charge) {                                       // 오른쪽 어깨에 멤
            double t = Math.min(1, x.wind);
            right = 0.4 + 0.15 * t;
            down = 0.45 - 0.05 * t;
            forward = 0.55 - 0.2 * t;
            raise = 60 + 65 * t;
            lean = 25 * t;
        } else {                                                   // 창을 던지듯 머리 옆에서 앞을 겨눔
            double t = snipe ? 1 : Math.min(1, x.dart), push = x.swing > 0 ? Math.sin(Math.PI * x.swing / x.swingMax) * 0.5 : 0;
            right = 0.4 + 0.05 * t;
            down = 0.45 - 0.25 * t;
            forward = 0.55 - 0.35 * t + push;
            raise = 60 - 54 * t;
        }
        Location eye = p.getEyeLocation();
        Quaternionf look = CubeModel.look(eye.getYaw(), eye.getPitch());
        Vector3f off = look.transform(new Vector3f((float) -right, (float) -down, (float) forward));
        Location at = eye.clone().add(off.x, off.y, off.z);
        at.setYaw(0);
        at.setPitch(0);
        float scale = slot == S_ALMOND ? PROP_BIG : PROP_SCALE;
        Quaternionf rot = look.rotateZ((float) Math.toRadians(lean)).rotateX((float) Math.toRadians(90 - raise));      // 모델 +Y = 끝
        Transformation tr = new Transformation(rot.transform(new Vector3f(0, -GRIP * scale, 0)), rot, new Vector3f(scale), new Quaternionf());
        if (x.prop != null && (!x.prop.isValid() || x.prop.getWorld() != p.getWorld())) removeProp(x);
        if (x.prop == null) {
            ItemStack it = new ItemStack(Material.STICK);
            ItemMeta meta = it.getItemMeta();
            meta.setItemModel(new NamespacedKey("pepero", MODELS[slot]));
            it.setItemMeta(meta);
            x.prop = p.getWorld().spawn(at, ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(it);
                d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
                d.setTeleportDuration(1);
                d.setTransformation(tr);
            });
            return;
        }
        x.prop.teleport(at);
        x.prop.setInterpolationDelay(0);
        x.prop.setInterpolationDuration(1);
        x.prop.setTransformation(tr);
    }

    private static void removeProp(Extra x) {
        if (x.prop != null) x.prop.remove();
        x.prop = null;
    }

    private static void swing(Player p, Extra x, int ticks, boolean slam) {
        x.swing = x.swingMax = ticks;
        x.slam = slam;
    }

    private static boolean enemy(Player p, Extra x, Entity e) {
        return AbilityUtil.canHit(p, e);
    }

    // =========================================================================
    // 배고픔
    // =========================================================================

    private static boolean hungry(Player p) {
        return p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE;
    }

    private static void food(Player p, int change) {
        if (hungry(p)) p.setFoodLevel(Math.max(0, Math.min(20, p.getFoodLevel() + change)));
    }

    /** 순수 공격력 배율 (0 = 그대로) */
    private static double hungerBonus(Player p) {
        double over = p.getFoodLevel() + p.getSaturation() - HUNGER_BASE.d();
        return over * (over > 0 ? HUNGER_UP.d() : HUNGER_DOWN.d());
    }

    /** 무장하기 직전 : 배고픔 보정을 뺀 공격력 · 순수 공격력 · 사거리를 기록 */
    @Override
    protected double stanceAttack(Player p) {
        Extra x = extra(p);
        modifier(p, Attribute.ATTACK_DAMAGE, hungerKey, 0, AttributeModifier.Operation.ADD_NUMBER);
        x.pure = StatBridge.getPureAttack(p);
        java.util.Arrays.fill(x.shown, null);
        AttributeInstance r = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        x.reach = r == null ? 3 : Math.max(1, r.getValue());
        return StatBridge.getAttackDamage(p);
    }

    @Override
    protected double atk(Player p) {
        return Math.max(0, super.atk(p) + extra(p).pure * hungerBonus(p));
    }

    /** 무장하지 않았을 때의 공격력에도 배고픔 반영 */
    @Override
    public void onTick(Player p, AbilityManager manager) {
        modifier(p, Attribute.ATTACK_DAMAGE, hungerKey, 0, AttributeModifier.Operation.ADD_NUMBER);
        modifier(p, Attribute.ATTACK_DAMAGE, hungerKey, StatBridge.getPureAttack(p) * hungerBonus(p), AttributeModifier.Operation.ADD_NUMBER);
        super.onTick(p, manager);
    }

    private static void modifier(LivingEntity p, Attribute attr, NamespacedKey key, double amount, AttributeModifier.Operation op) {
        AttributeInstance a = p.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(key);
        if (amount != 0) a.addTransientModifier(new AttributeModifier(key, amount, op));
    }

    private void hurt(Player p, LivingEntity e, double dmg) {
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, dmg, p);
        starve(e);
    }

    /** 맞은 플레이어의 배고픔 −1 (1초에 한 번) */
    private void starve(LivingEntity e) {
        if (!(e instanceof Player t) || !hungry(t)) return;
        long now = System.currentTimeMillis();
        if (now < hungerHit.getOrDefault(t.getUniqueId(), 0L)) return;
        hungerHit.put(t.getUniqueId(), now + HUNGER_HIT_MS.l());
        food(t, -1);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        if (!inStance(p)) return super.onSwapHand(p, manager);
        Extra x = extra(p);
        if (x.stun > 0 || x.after > 0) return true;
        switch (p.getInventory().getHeldItemSlot()) {
            case S_PLAIN -> startClones(p, x, manager);
            case S_ALMOND -> startBuff(p, x, manager);
            case S_FILLED -> {
                if (x.snipeLeft > 0) return true;
                if (!manager.isReady(p, Cool.AC)) {
                    manager.coolSound(p);
                    return true;
                }
                manager.setCooldown(p, Cool.AC, SNIPE_COOLDOWN.d());
                x.snipeLeft = SNIPE_TICKS.d() * AbilityUtil.attackIntervalMult(p);
                x.dart = 0;
                p.getWorld().playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 1f, 0.8f);
            }
            default -> {
            }
        }
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        if (!inStance(p)) return false;
        Extra x = extra(p);
        if (x.after > 0) return true;
        long now = System.currentTimeMillis();
        int slot = p.getInventory().getHeldItemSlot();
        if (slot == S_PLAIN && now >= x.nextLength) {
            x.nextLength = now + LENGTH_MS.l();
            x.length = (x.length + 1) % 3;
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_PISTON_EXTEND, 0.7f, 1.6f - x.length * 0.25f);
        } else if (slot == S_ALMOND && x.buffLeft > 0) {           // 돌진 켜기 · 끄기 (꾹 눌러 반복된 신호는 세지 않음)
            if (x.stun <= 0 && manager.isFreshRightClick(p)) {
                x.rush = !x.rush;
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, x.rush ? 1.5f : 1f);
            }
        } else if (slot == S_ALMOND) {
            for (Choco c : chocos) {
                if (c.puller == null && c.pos.getWorld() == p.getWorld() && AbilityUtil.distanceToBody(c.pos.toVector(), p) <= CHOCO_PULL) c.puller = p.getUniqueId();
            }
        }
        return true;                                              // 꾹 누르기 (돌진 · 차지) 는 tickStance 에서
    }

    @Override
    protected void fire(Player p, Data d, int slot) {
        Extra x = extra(p);
        long now = System.currentTimeMillis();
        if (x.stun > 0 || x.after > 0 || Root.isDisarmed(p)) return;
        if (slot == S_ALMOND && x.charging) {
            slam(p, x, now);
            return;
        }
        if (slot == S_FILLED && x.dart > 0) {
            if (x.dart >= 1 && now >= x.nextDart) throwDart(p, x, now);
            return;
        }
        if (slot == S_FILLED && x.snipeLeft > 0 || now < x.nextAttack) return;
        int len = slot == S_PLAIN ? x.length : 0;
        x.nextAttack = now + Math.round(AbilityUtil.attackInterval(p, SWORD_MS.l()) / LEN_SPEED.d(len));
        swing(p, x, 5, false);
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        double reach = x.reach * LEN_REACH.d(len);
        RayTraceResult hit = w.rayTrace(eye, eye.getDirection(), reach, FluidCollisionMode.NEVER, true, 0.2, e -> enemy(p, x, e));
        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity le)) {
            w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_NODAMAGE, 0.8f, 1.1f - len * 0.1f);
            return;
        }
        boolean crit = p.getFallDistance() > 0 && !p.isOnGround() && !p.isSprinting() && !p.isInWater() && !p.isClimbing();
        hurt(p, le, atk(p) * LEN_DMG.d(len) * (crit ? CRIT.d() : 1));
        Location at = hit.getHitPosition().toLocation(w);
        w.spawnParticle(Particle.DUST, at, 8, 0.2, 0.2, 0.2, 0, slot == S_PLAIN ? PINK : CHOCO);
        if (crit) w.spawnParticle(Particle.CRIT, at, 12, 0.3, 0.3, 0.3, 0.3);
        w.playSound(at, crit ? Sound.ENTITY_PLAYER_ATTACK_CRIT : Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 1.1f);
        if (slot == S_PLAIN || x.cloneKind != S_PLAIN) x.cloneTarget = le;
    }

    @Override
    protected void tickStance(Player p, Data d) {
        Extra x = extra(p);
        if (x.swing > 0) x.swing--;
        int slot = p.getInventory().getHeldItemSlot();
        if (x.after > 0) {                                         // 강화가 끝난 뒤 : 원래 크기로 돌아옴
            x.after--;
            modifier(p, Attribute.SCALE, scaleKey, BUFF_SCALE.d() * x.after / AFTER_TICKS, AttributeModifier.Operation.ADD_SCALAR);
            if (x.after == 0) PlayerSpeed.clear(p, AFTER_SOURCE);
        }
        boolean hold = x.after <= 0 && plugin.getAbilityManager().isHoldingRightClick(p);
        double walk = slot == S_PLAIN ? LEN_WALK.d(x.length) : 1;
        if (walk != x.walk) {
            x.walk = walk;
            if (walk < 1) PlayerSpeed.slow(p, LEN_SOURCE, walk);
            else PlayerSpeed.clear(p, LEN_SOURCE);
        }
        tickClones(p, x);
        if (x.buffLeft > 0) tickBuff(p, x, slot == S_ALMOND);
        // 3번 차지
        if (x.snipeLeft > 0) {
            x.snipeLeft--;
            if (p.getTicksLived() % 2 == 0) p.getWorld().spawnParticle(Particle.DUST, muzzle(p, weapons.get(S_FILLED), 1.0), 2, 0.05, 0.05, 0.05, 0, CREAM);
            if (x.snipeLeft <= 0) {
                x.snipeLeft = 0;
                snipe(p, x);
            }
        } else if (slot == S_FILLED && hold) {
            boolean before = x.dart >= 1;
            x.dart = Math.min(1, x.dart + 1 / (DART_TICKS.d() * AbilityUtil.attackIntervalMult(p)));
            if (!before && x.dart >= 1) p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1f, 1.4f);
        } else x.dart = 0;
        tickLook(p, x, slot);
    }

    @Override
    protected void onStanceEnd(Player p, Data d) {
        Extra x = extra(p);
        PlayerSpeed.clear(p, LEN_SOURCE);
        x.walk = 1;
        removeClones(x);
        endBuff(p, x);
        x.dart = 0;
        x.snipeLeft = 0;
        x.swing = 0;
        x.cloneDelay = 0;
        x.after = 0;
        PlayerSpeed.clear(p, AFTER_SOURCE);
        removeProp(x);
    }

    // =========================================================================
    // 1 : 분신
    // =========================================================================

    private void startClones(Player p, Extra x, AbilityManager manager) {
        if (x.cloneDelay > 0) return;
        if (!manager.isReady(p, Cool.AB)) {
            manager.coolSound(p);
            return;
        }
        if (hungry(p) && p.getFoodLevel() < 1) {
            manager.flashError(p, "배고픔 부족");
            return;
        }
        x.cloneDelay = CLONE_DELAY.i();
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1f, 1.3f);
    }

    /** 1초 뒤 : 그때 든 빼빼로가 분신의 무기 (다른 칸이면 일반) */
    private void spawnClones(Player p, Extra x, int slot) {
        food(p, -1);
        plugin.getAbilityManager().setCooldown(p, Cool.AB, CLONE_COOLDOWN.d());
        x.cloneKind = slot <= S_FILLED ? slot : S_PLAIN;
        removeClones(x);
        x.cloneLeft = CLONE_TICKS.i();
        x.cloneTarget = null;
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double hp = Math.max(1, (max == null ? 20 : max.getValue()) * CLONE_HP.d());
        World w = p.getWorld();
        for (int i = 0; i < CLONES.i(); i++) {
            Clone c = new Clone();
            c.style = i;
            c.body = AbilityUtil.spawnClone(p);
            c.body.addScoreboardTag(CLONE_TAG);
            c.body.setImmovable(false);
            c.body.setInvulnerable(false);
            AttributeInstance step = c.body.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) step.setBaseValue(1.0);
            AttributeInstance mh = c.body.getAttribute(Attribute.MAX_HEALTH);
            if (mh != null) {
                for (AttributeModifier m : new ArrayList<>(mh.getModifiers())) mh.removeModifier(m);
                mh.setBaseValue(hp);
            }
            c.body.setHealth(Math.min(hp, mh == null ? 20 : mh.getValue()));
            double a = Math.PI * 2 * i / CLONES.i();
            Vector off = new Vector(Math.cos(a) * 1.6, 0, Math.sin(a) * 1.6);
            if (AbilityUtil.canFit(w, p.getBoundingBox(), off)) c.body.teleport(p.getLocation().add(off));
            c.body.getEquipment().setItemInMainHand(cloneItem(x));
            x.clones.add(c);
            w.spawnParticle(Particle.POOF, c.body.getLocation().add(0, 1, 0), 10, 0.3, 0.6, 0.3, 0.02);
        }
        w.playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1f, 1f);
    }

    private ItemStack cloneItem(Extra x) {
        ItemStack it = new ItemStack(Material.STICK);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new NamespacedKey("pepero", MODELS[x.cloneKind] + (x.cloneKind == S_PLAIN && x.length > 0 ? "_" + (x.length + 1) : "")));
        it.setItemMeta(meta);
        return it;
    }

    /** 때릴 때마다 분신 체력 소모 (0 이 되면 죽음) */
    private static void exhaust(Clone c) {
        AttributeInstance max = c.body.getAttribute(Attribute.MAX_HEALTH);
        if (max != null && c.body.getHealth() > 0) c.body.setHealth(Math.max(0, c.body.getHealth() - max.getValue() * CLONE_COST.d()));
    }

    private void tickClones(Player p, Extra x) {
        if (x.cloneDelay > 0) {
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 4, 0.8, 0.6, 0.8, 0, CREAM);
            if (--x.cloneDelay == 0) spawnClones(p, x, p.getInventory().getHeldItemSlot());
        }
        if (x.clones.isEmpty()) return;
        if (--x.cloneLeft <= 0) {
            removeClones(x);
            return;
        }
        LivingEntity t = x.cloneTarget;
        if (t != null && (!t.isValid() || !enemy(p, x, t) || t.getWorld() != p.getWorld() || t.getLocation().distance(p.getLocation()) > CLONE_LOSE)) t = x.cloneTarget = null;
        for (Iterator<Clone> it = x.clones.iterator(); it.hasNext(); ) {
            Clone c = it.next();
            if (c.body.isDead() || !c.body.isValid()) {
                if (c.body.getHealth() <= 0) {                            // 죽음 (시간이 다 된 것 X) = 쿨타임 +5초
                    AbilityManager m = plugin.getAbilityManager();
                    m.set(p, Cool.AB, m.get(p, Cool.AB) + CLONE_DEATH.d());
                } else c.body.remove();
                it.remove();
                continue;
            }
            if (x.cloneKind == S_ALMOND) {                         // 주변 초콜릿 자동 흡수
                for (Choco k : chocos) {
                    if (k.puller != null || k.pos.getWorld() != c.body.getWorld() || AbilityUtil.distanceToBody(k.pos.toVector(), c.body) > CLONE_CHOCO) continue;
                    k.puller = p.getUniqueId();
                    k.to = c.body;
                }
            }
            if (c.fast > 0) c.fast--;
            if (x.cloneKind == S_FILLED) shootClone(p, x, c, t);
            moveClone(p, x, c, t);
            if (++c.age % 20 == 0) {                              // 장비는 사용자를 그대로 따라감
                var from = p.getEquipment();
                var to = c.body.getEquipment();
                to.setHelmet(from.getHelmet());
                to.setChestplate(from.getChestplate());
                to.setLeggings(from.getLeggings());
                to.setBoots(from.getBoots());
                to.setItemInMainHand(cloneItem(x));
            }
        }
    }

    /** 초코필드 분신 : 먼저 F 사격 한 번 (1초씩 차례로), 그다음 차지하고 다트 */
    private void shootClone(Player p, Extra x, Clone c, LivingEntity t) {
        if (t == null || Root.isDisarmed(p)) {
            c.charge = c.snipeLeft = 0;
            return;
        }
        double mult = AbilityUtil.attackIntervalMult(p);
        Location eye = c.body.getEyeLocation();
        Vector aim = t.getBoundingBox().getCenter().subtract(eye.toVector());
        double dist = aim.length();
        if (dist < 0.1) return;
        if (!c.sniped) {
            if (c.snipeLeft <= 0) c.snipeLeft = SNIPE_TICKS.d() * mult + c.style * 20;
            if (--c.snipeLeft > 0) return;
            if (!c.body.hasLineOfSight(t)) {                       // 보일 때까지 아껴 둠
                c.snipeLeft = 1;
                return;
            }
            c.sniped = true;
            c.snipeLeft = 0;
            c.body.swingMainHand();
            if (snipe(p, x, eye, eye, aim.multiply(1 / dist)) != null) c.fast = SNIPE_EFFECT.i();
            return;
        }
        if (c.charge < 1) {
            c.charge += 1 / (DART_TICKS.d() * mult);
            if (c.age % 4 == 0) eye.getWorld().spawnParticle(Particle.DUST, eye, 1, 0.2, 0.1, 0.2, 0, CREAM);
            return;
        }
        long now = System.currentTimeMillis();
        if (now < c.nextAttack || dist > DART_RANGE.d() || !c.body.hasLineOfSight(t)) return;
        c.nextAttack = now + Math.round(AbilityUtil.attackInterval(p, SWORD_MS.l()) * DART_GAP.d());
        c.body.swingMainHand();
        double ticks = dist / DART_SPEED.d();
        aim.setY(aim.getY() + dartGravity() * ticks * ticks / 2);   // 떨어지는 만큼 위로
        throwDart(p, eye, aim.normalize(), atk(p) * DART_RATIO.d() * CLONE_DMG.d(), c);
    }

    private void moveClone(Player p, Extra x, Clone c, LivingEntity t) {
        Location at = c.body.getLocation();
        if (at.getWorld() != p.getWorld() || at.distance(p.getLocation()) > CLONE_LOSE) {
            c.body.teleport(p.getLocation());
            return;
        }
        if (c.body.getNoDamageTicks() > 14) return;                // 맞은 직후에는 넉백대로 밀림
        boolean ground = c.body.isOnGround();
        double vy = c.body.getVelocity().getY();
        Vector dir = new Vector();
        int len = x.cloneKind == S_PLAIN ? x.length : 0;
        double speed = CLONE_WALK;
        boolean jump = false;
        float yaw = p.getYaw(), pitch = p.getPitch();
        if (t != null) {
            long now = System.currentTimeMillis();
            Vector to = t.getLocation().toVector().subtract(at.toVector());
            double flat = Math.hypot(to.getX(), to.getZ());
            double reach = x.reach * LEN_REACH.d(len);
            yaw = (float) Math.toDegrees(Math.atan2(-to.getX(), to.getZ()));
            pitch = (float) -Math.toDegrees(Math.atan2(to.getY(), Math.max(0.1, flat)));
            boolean ready = now >= c.nextAttack, close = AbilityUtil.distanceToBody(c.body.getEyeLocation().toVector(), t) <= reach;
            speed = CLONE_RUN;
            if (flat > 1.6) dir = to.clone().setY(0).normalize();
            if (x.cloneKind == S_FILLED) {                         // 거리를 두고 옆으로 움직임
                ready = false;
                boolean see = c.body.hasLineOfSight(t);
                if (flat < 0.1) dir = new Vector();
                else {
                    dir = to.clone().setY(0).normalize();
                    if (flat < CLONE_NEAREST) dir.multiply(-1);
                    else if (see && flat < CLONE_FARTHEST) dir.rotateAroundY(Math.toRadians((c.age / 30 + c.style) % 2 == 0 ? 90 : -90));
                }
                jump = c.style == 0;
            } else switch (c.style) {
                case 0 -> jump = true;
                case 1 -> {
                    if (flat > 2.2) dir.rotateAroundY(Math.toRadians(c.age / 12 % 2 == 0 ? 50 : -50));
                }
                case 2 -> {
                    if (!ready && c.nextAttack - now > 200 && flat > 0.1 && flat < reach + 2.5) dir = to.clone().setY(0).normalize().multiply(-1);
                }
                case 4 -> {
                    jump = ready && flat < reach + 0.5;
                    if (ground || vy >= 0) ready = false;         // 떨어지면서만 때림
                }
                default -> {
                }
            }
            if (ready && close && c.body.hasLineOfSight(t) && !Root.isDisarmed(p)) {
                boolean crit = c.style == 4;
                c.nextAttack = now + Math.round(AbilityUtil.attackInterval(p, SWORD_MS.l()) / LEN_SPEED.d(len));
                c.body.swingMainHand();
                hurt(p, t, atk(p) * LEN_DMG.d(len) * CLONE_DMG.d() * (crit ? CRIT.d() : 1));
                taunt(p, c, t);
                exhaust(c);
                if (crit) t.getWorld().spawnParticle(Particle.CRIT, t.getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.2);
                t.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.6f, 1.3f);
            }
        } else {
            Vector to = p.getLocation().toVector().subtract(at.toVector()).setY(0);
            double flat = to.length();
            if (flat > CLONE_FOLLOW) c.following = true;
            else if (flat < CLONE_NEAR) c.following = false;
            if (c.following && flat > 0.1) {
                dir = to.multiply(1 / flat);
                speed = CLONE_RUN;
                jump = c.style == 0;
            }
        }
        speed *= LEN_WALK.d(len) * (c.fast > 0 ? SNIPE_SPEED.d() : 1);     // 길이 단계 · 사격 명중
        if (dir.lengthSquared() > 0.01) {
            // 앞이 막혔으면 뛰어오름 (1칸은 그냥 오름)
            if (!jump && ground && !AbilityUtil.canFit(at.getWorld(), c.body.getBoundingBox(), dir.clone().multiply(0.5).setY(1.0))) jump = true;
            c.body.setVelocity(dir.multiply(speed).setY(jump && ground ? 0.42 : vy));
        } else if (jump && ground) c.body.setVelocity(new Vector(0, 0.42, 0));
        c.body.setRotation(yaw, pitch);
        c.body.setBodyYaw(yaw);
    }

    private void removeClones(Extra x) {
        for (Clone c : x.clones) {
            if (c.body.isValid()) c.body.getWorld().spawnParticle(Particle.POOF, c.body.getLocation().add(0, 1, 0), 8, 0.3, 0.6, 0.3, 0.02);
            c.body.remove();
        }
        x.clones.clear();
        x.cloneTarget = null;
        taunts.values().removeIf(t -> !t.body().isValid());
    }

    /** 공격할 수 있는 몹은 자기를 때린 분신을 노림 (노리던 분신이 살아 있으면 그대로) */
    private void taunt(Player p, Clone c, LivingEntity e) {
        if (!(e instanceof Mob mob) || mob.isDead() || !(e instanceof Enemy) && e.getAttribute(Attribute.ATTACK_DAMAGE) == null) return;
        Taunt t = taunts.get(e.getUniqueId());
        if (t == null || !t.body().isValid()) taunts.put(e.getUniqueId(), t = new Taunt(p.getUniqueId(), c.body));
        if (mob.getTarget() != t.body()) mob.setTarget(t.body());
    }

    /** 분신의 피해는 내가 때린 것으로 쳐서 몹이 나를 보려 함 → 분신으로 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMobTarget(EntityTargetEvent event) {
        Taunt t = taunts.get(event.getEntity().getUniqueId());
        if (t == null || event.getTarget() == null || !event.getTarget().getUniqueId().equals(t.owner())) return;
        if (t.body().isValid()) event.setTarget(t.body());
        else taunts.remove(event.getEntity().getUniqueId());
    }

    /** 내 공격은 내 분신을 다치게 하지 않음 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onCloneHurt(EntityDamageByEntityEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(CLONE_TAG)) return;
        Entity src = event.getDamager();
        if (src instanceof org.bukkit.entity.Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        Extra x = extras.get(src.getUniqueId());
        if (x == null) return;
        for (Clone c : x.clones) if (c.body == event.getEntity()) event.setCancelled(true);
    }

    /** 분신은 복사한 장비를 떨어뜨리지 않음 */
    @EventHandler(priority = EventPriority.HIGH)
    public void onCloneDeath(EntityDeathEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(CLONE_TAG)) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // =========================================================================
    // 2 : 초콜릿
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onAnyDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof LivingEntity e) || e instanceof ArmorStand || event.getFinalDamage() <= 0 || chocos.size() >= CHOCO_MAX.i()) return;
        long now = System.currentTimeMillis();
        if (now < chocoFrom.getOrDefault(e.getUniqueId(), 0L)) return;
        boolean near = false;
        for (Player p : e.getWorld().getPlayers()) {
            if (p != e && !p.isDead() && owns(p) && p.getLocation().distanceSquared(e.getLocation()) <= CHOCO_RANGE.d() * CHOCO_RANGE.d()) {
                near = true;
                break;
            }
        }
        if (!near) return;
        for (Choco c : chocos) if (c.pos.getWorld() == e.getWorld() && c.pos.distanceSquared(e.getLocation()) <= CHOCO_NEAR * CHOCO_NEAR) return;
        if (chocoFrom.size() > 256) chocoFrom.values().removeIf(t -> t <= now);
        chocoFrom.put(e.getUniqueId(), now + CHOCO_GAP_MS);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < CHOCO_DROP.i() && chocos.size() < CHOCO_MAX.i(); i++) {
            Location from = e.getLocation().add(0, 0.5, 0);
            Vector off = new Vector(r.nextDouble(-1.2, 1.2), 0, r.nextDouble(-1.2, 1.2));
            RayTraceResult wall = from.getWorld().rayTraceBlocks(from, off.clone().normalize(), off.length() + 0.2, FluidCollisionMode.NEVER, true);
            if (wall == null) from.add(off);
            Location floor = AbilityUtil.groundBelow(from, 20);
            Choco c = new Choco();
            c.pos = (floor == null ? from : floor).clone().add(0, 0.25, 0);
            c.inst = ballModel.spawn(c.pos, new Quaternionf(), 1f, new Vector3f(), 1f);
            trackModel(c.inst);
            chocos.add(c);
        }
        e.getWorld().playSound(e.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 0.6f);
    }

    private void tickChocos() {
        for (Iterator<Choco> it = chocos.iterator(); it.hasNext(); ) {
            Choco c = it.next();
            Player p = c.puller == null ? null : Bukkit.getPlayer(c.puller);
            if (p != null && (p.isDead() || p.getWorld() != c.pos.getWorld())) p = null;
            boolean done = ++c.age > CHOCO_TICKS.i() && (p == null || c.age > CHOCO_TICKS.i() * 2) || !c.inst.isValid();
            if (!done && p != null) {
                Vector to = (c.to != null && c.to.isValid() ? c.to : p).getLocation().add(0, 0.9, 0).toVector().subtract(c.pos.toVector());
                if (to.length() <= CHOCO_SPEED + 0.3) {
                    collect(p);
                    done = true;
                } else {
                    c.pos.add(to.normalize().multiply(CHOCO_SPEED));
                    c.inst.moveTo(c.pos);
                }
            }
            if (done) {
                untrackModel(c.inst);
                it.remove();
            }
        }
    }

    private void collect(Player p) {
        Extra x = extra(p);
        if (++x.feed >= CHOCO_FEED.i()) {
            x.feed = 0;
            food(p, 1);
        }
        charge(p, x);
        p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.6f, 1.5f);
    }

    private static void charge(Player p, Extra x) {
        if (x.choco < CHOCO_UNLOCK && ++x.choco == CHOCO_UNLOCK) p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.3f);
    }

    // =========================================================================
    // 2 : 강화 · 돌진
    // =========================================================================

    private void startBuff(Player p, Extra x, AbilityManager manager) {
        if (x.buffLeft > 0 || x.choco < CHOCO_UNLOCK) {
            manager.coolSound(p);
            return;
        }
        x.choco = 0;
        x.buffLeft = BUFF_TICKS.i();
        x.buffAge = 0;
        resetCharge(p, x);
        PlayerSpeed.set(p, BUFF_SOURCE, BUFF_WALK.d(), 1, false);
        modifier(p, Attribute.JUMP_STRENGTH, jumpKey, BUFF_JUMP.d(), AttributeModifier.Operation.ADD_SCALAR);
        modifier(p, Attribute.STEP_HEIGHT, stepKey, BUFF_STEP.d(), AttributeModifier.Operation.ADD_NUMBER);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1f, 1.3f);
    }

    private void endBuff(Player p, Extra x) {
        resetCharge(p, x);
        x.buffLeft = 0;
        PlayerSpeed.clear(p, BUFF_SOURCE);
        modifier(p, Attribute.SCALE, scaleKey, 0, AttributeModifier.Operation.ADD_SCALAR);
        modifier(p, Attribute.JUMP_STRENGTH, jumpKey, 0, AttributeModifier.Operation.ADD_SCALAR);
        modifier(p, Attribute.STEP_HEIGHT, stepKey, 0, AttributeModifier.Operation.ADD_NUMBER);
    }

    private static boolean runSurface(org.bukkit.block.Block b) {
        return b.isLiquid() || b.getType() == Material.POWDER_SNOW;
    }

    private static void resetCharge(Player p, Extra x) {
        x.charging = x.rush = false;
        x.wind = x.ramp = 0;
        x.fade = 0;
        x.stun = 0;
        PlayerSpeed.clear(p, STUN_SOURCE);
        PlayerSpeed.clear(p, CHARGE_SOURCE);
    }

    private void tickBuff(Player p, Extra x, boolean onSlot) {
        if (x.buffAge < GROW_TICKS && ++x.buffAge % 2 == 0)
            modifier(p, Attribute.SCALE, scaleKey, BUFF_SCALE.d() * x.buffAge / GROW_TICKS, AttributeModifier.Operation.ADD_SCALAR);
        if (--x.buffLeft <= 0) {
            endBuff(p, x);
            x.after = AFTER_TICKS;
            modifier(p, Attribute.SCALE, scaleKey, BUFF_SCALE.d(), AttributeModifier.Operation.ADD_SCALAR);
            PlayerSpeed.slow(p, AFTER_SOURCE, AFTER_WALK);
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_BURP, 0.8f, 0.7f);
            return;
        }
        if (!onSlot) x.rush = false;                               // 다른 칸 = 끔
        boolean hold = x.rush;
        if (x.stun > 0) {                                          // 구조물에 부딪힘 : 이동 · 화면 전환 X
            p.setVelocity(new Vector(0, Math.min(0, x.vy), 0));
            p.setRotation(x.stunYaw, x.stunPitch);
            if (--x.stun == 0) PlayerSpeed.clear(p, STUN_SOURCE);
            return;
        }
        if (Root.isRooted(p) || p.isInsideVehicle()) {
            resetCharge(p, x);
            return;
        }
        if (!x.charging) {
            x.wind = hold ? x.wind + 1 / (WIND_TICKS.d() * AbilityUtil.attackIntervalMult(p)) : 0;
            if (x.wind < 1) return;
            x.wind = 1;
            x.charging = true;
            x.ramp = 0;
            x.vy = 0;
            x.chargeYaw = p.getYaw();
            PlayerSpeed.set(p, CHARGE_SOURCE, 0, 1, false);         // 속도는 돌진이 정함 (걷기가 더해지지 않게)
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_STEP, 1.2f, 0.7f);
        }
        if (hold) x.fade = FADE_TICKS;
        else if (--x.fade <= 0) {                                  // 끄면 1초에 걸쳐 멈춤
            resetCharge(p, x);
            return;
        }
        if (hold) x.ramp = Math.min(1, x.ramp + 1 / RAMP_TICKS.d());
        float turn = wrap(p.getYaw() - x.chargeYaw);
        x.chargeYaw = wrap(x.chargeYaw + (float) Math.max(-TURN_PER_TICK.d(), Math.min(TURN_PER_TICK.d(), turn)));
        double rad = Math.toRadians(x.chargeYaw);
        Vector dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        double speed = WALK_BPT * BUFF_WALK.d() * (1 + CHARGE_GAIN.d() * x.ramp) * x.fade / FADE_TICKS;
        World w = p.getWorld();
        BoundingBox body = p.getBoundingBox();
        Vector off = dir.clone().multiply(Math.max(0.15, Math.min(0.5, speed)));      // 빨라도 얇은 벽 · 계단을 잘못 보지 않게
        if (!AbilityUtil.canFit(w, body, off.clone().setY(0.05)) && !AbilityUtil.canFit(w, body, off.clone().setY(1.1))) {
            resetCharge(p, x);                                     // 부딪히면 돌진 끝
            x.stun = STUN_TICKS;
            x.stunYaw = p.getYaw();
            x.stunPitch = p.getPitch();
            PlayerSpeed.lock(p, STUN_SOURCE);
            p.setVelocity(new Vector());
            w.playSound(p.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_WOODEN_DOOR, 1f, 0.6f);
            w.spawnParticle(Particle.CRIT, p.getEyeLocation().add(dir.multiply(0.6)), 15, 0.4, 0.4, 0.4, 0.2);
            return;
        }
        x.vy = p.isOnGround() ? -0.08 : (x.vy - 0.08) * 0.98;
        // 2026-12-04 메모 : 돌진 중 물 · 용암 · 가루눈 위를 달림 + 화염 저항
        Location feet = p.getLocation();
        if (runSurface(feet.getBlock())) x.vy = 0.2;                                        // 빠졌으면 떠오름
        else if (runSurface(feet.clone().subtract(0, 0.2, 0).getBlock()) && feet.getY() - Math.floor(feet.getY()) < 0.3)
            x.vy = Math.max(0, x.vy);                                                       // 수면 위에 머묾
        if (p.getTicksLived() % 10 == 0)
            p.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.FIRE_RESISTANCE, 40, 0, false, false, false));
        if (x.vy > 0 && !AbilityUtil.canFit(w, body, new Vector(0, 0.1, 0))) x.vy = 0;
        p.setVelocity(dir.multiply(speed).setY(x.vy));
        if (p.getTicksLived() % 5 == 0 && p.isOnGround()) {
            w.playSound(p.getLocation(), Sound.ENTITY_RAVAGER_STEP, 0.7f, 1.1f);
            w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.1, 0), 6, 0.4, 0.05, 0.4, 0, CHOCO);
        }
        if (++x.chargeTicks >= CHARGE_HUNGER) {
            x.chargeTicks = 0;
            food(p, -1);
        }
    }

    /** 돌진 중 점프 : 세로 속도만 이어 감 */
    @EventHandler(ignoreCancelled = true)
    public void onJump(com.destroystokyo.paper.event.player.PlayerJumpEvent event) {
        Extra x = extras.get(event.getPlayer().getUniqueId());
        AttributeInstance j = event.getPlayer().getAttribute(Attribute.JUMP_STRENGTH);
        if (x != null && x.charging && x.stun <= 0 && j != null) x.vy = j.getValue();
    }

    private static float wrap(float deg) {
        deg %= 360;
        return deg > 180 ? deg - 360 : deg < -180 ? deg + 360 : deg;
    }

    private void slam(Player p, Extra x, long now) {
        if (!p.isOnGround() || now < x.nextAttack) return;
        x.nextAttack = now + AbilityUtil.attackInterval(p, SWORD_MS.l());
        swing(p, x, 8, true);
        resetCharge(p, x);                                         // 내려찍으면 돌진 끝
        x.buffLeft = Math.max(1, x.buffLeft - SLAM_COST.i());
        World w = p.getWorld();
        Location c = p.getLocation().add(0, 0.5, 0);
        double radius = x.reach * SLAM_REACH.d(), dmg = atk(p) * SLAM_RATIO.d();
        for (LivingEntity e : w.getNearbyLivingEntities(c, radius + 2)) {
            if (enemy(p, x, e) && AbilityUtil.distanceToBody(c.toVector(), e) <= radius) {
                hurt(p, e, dmg);
                if (x.cloneKind != S_PLAIN) x.cloneTarget = e;
            }
        }
        for (double r = 2; r <= radius; r += 2) AbilityUtil.ring(p.getLocation(), r, CHOCO, (int) (r * 7));
        w.spawnParticle(Particle.BLOCK, c, 80, radius * 0.4, 0.2, radius * 0.4, 0, p.getLocation().add(0, -0.5, 0).getBlock().getBlockData());
        w.playSound(c, Sound.ITEM_MACE_SMASH_GROUND_HEAVY, 1.4f, 0.9f);
    }

    // =========================================================================
    // 3 : 다트 · 히트스캔
    // =========================================================================

    private void throwDart(Player p, Extra x, long now) {
        x.nextDart = now + Math.round(AbilityUtil.attackInterval(p, SWORD_MS.l()) * DART_GAP.d());
        swing(p, x, 5, false);
        throwDart(p, p.getEyeLocation(), p.getEyeLocation().getDirection(), atk(p) * DART_RATIO.d(), null);
    }

    private void throwDart(Player p, Location eye, Vector dir, double damage, Clone clone) {
        Dart d = new Dart();
        d.owner = p.getUniqueId();
        d.damage = damage;
        d.clone = clone;
        d.vel = dir.clone().multiply(DART_SPEED.d());
        d.arrow = p.getWorld().spawn(eye.add(0, -0.1, 0), Arrow.class, a -> {
            a.setVisibleByDefault(false);                          // 화살은 안 보이고 궤적만
            a.setPersistent(false);
            a.setShooter(p);
            a.setGravity(false);
            a.setSilent(true);
            a.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            a.setVelocity(d.vel);
        });
        darts.put(d.arrow.getUniqueId(), d);
        eye.getWorld().playSound(eye, Sound.ENTITY_ARROW_SHOOT, 0.8f, 1.6f);
    }

    private void tickDarts() {
        for (Iterator<Dart> it = darts.values().iterator(); it.hasNext(); ) {
            Dart d = it.next();
            if (!d.arrow.isValid() || d.gone >= DART_RANGE.d() - 0.01) {
                d.arrow.remove();
                it.remove();
                continue;
            }
            Location at = d.arrow.getLocation();
            for (double t = 0; t < 1; t += 0.25)
                at.getWorld().spawnParticle(Particle.DUST, at.clone().subtract(d.vel.clone().multiply(t)), 1, 0, 0, 0, 0, t == 0 ? CREAM : CHOCO);
            if (++d.age > 1) d.vel.setY(d.vel.getY() - dartGravity());
            d.gone += d.vel.length();
            d.arrow.setVelocity(d.vel);
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onDartHit(ProjectileHitEvent event) {
        Dart d = darts.get(event.getEntity().getUniqueId());
        if (d == null) return;
        Entity hit = event.getHitEntity();
        if (hit != null) {
            Player p = Bukkit.getPlayer(d.owner);
            if (p == null || !enemy(p, extra(p), hit)) {
                event.setCancelled(true);
                return;
            }
            ((LivingEntity) hit).setNoDamageTicks(0);
        }
        Location at = event.getEntity().getLocation();
        at.getWorld().spawnParticle(Particle.DUST, at, 10, 0.15, 0.15, 0.15, 0, CHOCO);
        at.getWorld().playSound(at, Sound.ENTITY_ARROW_HIT, 0.7f, 1.5f);
        Bukkit.getScheduler().runTask(plugin, () -> {
            darts.remove(d.arrow.getUniqueId());
            d.arrow.remove();
        });
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDartDamage(EntityDamageByEntityEvent event) {
        Dart d = darts.get(event.getDamager().getUniqueId());
        if (d == null) return;
        event.setDamage(d.damage);
        if (event.getEntity() instanceof LivingEntity hit) starve(hit);
        Player p = Bukkit.getPlayer(d.owner);
        if (p == null || !(event.getEntity() instanceof LivingEntity le)) return;
        if (d.clone != null) {
            taunt(p, d.clone, le);
            exhaust(d.clone);
            return;
        }
        AbilityUtil.wear(p, null);
        Extra x = extra(p);
        charge(p, x);                                              // 맞힐 때마다 2번 초콜릿 +1 (분신 것은 X)
        if (x.cloneKind != S_PLAIN) x.cloneTarget = le;
    }

    private void snipe(Player p, Extra x) {
        LivingEntity le = snipe(p, x, p.getEyeLocation(), muzzle(p, weapons.get(S_FILLED), 1.0), p.getEyeLocation().getDirection());
        if (le == null) return;
        if (x.cloneKind != S_PLAIN) x.cloneTarget = le;
        x.speedLeft = SNIPE_EFFECT.i();
        PlayerSpeed.set(p, SNIPE_SOURCE, SNIPE_SPEED.d(), 1, false);   // 신속 II 와 같은 +40% (시야 변화 X, 작업 규칙 13)
        p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1f, 1f);
    }

    /** 맞은 대상 = 발광 (피해 X) */
    private LivingEntity snipe(Player p, Extra x, Location eye, Location from, Vector dir) {
        World w = eye.getWorld();
        double range = WaterShot.clip(w, eye.toVector(), dir, SNIPE_RANGE.d());
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.15, e -> enemy(p, x, e));
        Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        Vector seg = end.clone().subtract(from.toVector());
        double len = seg.length();
        for (double t = 0; t < len; t += 0.5) w.spawnParticle(Particle.DUST, from.clone().add(seg.clone().multiply(t / len)), 1, 0, 0, 0, 0, CREAM);
        w.playSound(from, Sound.ITEM_CROSSBOW_SHOOT, 1.2f, 0.7f);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_BLAST, 1f, 1.4f);
        if (hit == null || !(hit.getHitEntity() instanceof LivingEntity le)) return null;
        le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, SNIPE_EFFECT.i(), 0, false, false, true));
        return le;
    }

    // =========================================================================

    private void tickWorld() {
        tickChocos();
        tickDarts();
        for (Map.Entry<UUID, Extra> en : extras.entrySet()) {
            Extra x = en.getValue();
            if (x.speedLeft <= 0 || --x.speedLeft > 0) continue;
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) PlayerSpeed.clear(p, SNIPE_SOURCE);
        }
        if (hungerHit.size() > 64) hungerHit.values().removeIf(t -> t <= System.currentTimeMillis());
    }

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        Extra x = extras.get(p.getUniqueId());
        List<Component> parts = new ArrayList<>();
        double ab = manager.get(p, Cool.AB), ac = manager.get(p, Cool.AC);
        if (!inStance(p) || x == null) {
            if (ab > 0) parts.add(Component.text("분신 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
            if (ac > 0) parts.add(Component.text("사격 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        } else if (x.after > 0) {
            parts.add(Component.text("후딜 " + Cool.format(x.after / 20.0) + "s", NamedTextColor.GRAY));
        } else if (x.cloneDelay > 0) {                             // 이때 든 빼빼로가 분신의 무기
            int held = p.getInventory().getHeldItemSlot();
            parts.add(Component.text("분신 " + Cool.format(x.cloneDelay / 20.0) + "s", BROWN));
            parts.add(Component.text(weapons.get(held <= S_FILLED ? held : S_PLAIN).name(), NamedTextColor.WHITE));
        } else switch (p.getInventory().getHeldItemSlot()) {
            case S_PLAIN -> {
                parts.add(Component.text("우클릭 - 길이 " + (x.length + 1) + "/3", NamedTextColor.WHITE));
                if (!x.clones.isEmpty()) parts.add(Component.text("분신 " + x.clones.size() + " (" + Cool.format(x.cloneLeft / 20.0) + "s)", BROWN));
                parts.add(ab > 0 ? Component.text("분신 " + Cool.format(ab) + "s", NamedTextColor.GRAY) : Component.text("F - 분신", NamedTextColor.WHITE));
            }
            case S_ALMOND -> {
                if (x.buffLeft > 0) {
                    parts.add(Component.text("강화 " + Cool.format(x.buffLeft / 20.0) + "s", BROWN));
                    parts.add(x.charging ? Component.text("좌클릭 - 내려찍기", NamedTextColor.WHITE)
                            : x.wind > 0 ? Component.text("돌진 준비 " + (int) (x.wind * 100) + "%", NamedTextColor.YELLOW)
                            : Component.text("우클릭 - 돌진", NamedTextColor.WHITE));
                } else {
                    parts.add(Component.text("초콜릿 " + x.choco + "/" + CHOCO_UNLOCK, x.choco >= CHOCO_UNLOCK ? BROWN : NamedTextColor.WHITE));
                    parts.add(x.choco >= CHOCO_UNLOCK ? Component.text("F - 강화", NamedTextColor.WHITE) : Component.text("우클릭 - 끌어오기", NamedTextColor.GRAY));
                }
            }
            case S_FILLED -> {
                parts.add(x.snipeLeft > 0 ? Component.text("사격 준비", NamedTextColor.YELLOW)
                        : x.dart >= 1 ? Component.text("좌클릭 - 다트", NamedTextColor.WHITE)
                        : x.dart > 0 ? Component.text("차지 " + (int) (x.dart * 100) + "%", NamedTextColor.YELLOW)
                        : Component.text("우클릭 꾹 - 차지", NamedTextColor.WHITE));
                parts.add(ac > 0 ? Component.text("사격 " + Cool.format(ac) + "s", NamedTextColor.GRAY) : Component.text("F - 사격", NamedTextColor.WHITE));
            }
            default -> {
            }
        }
        if (parts.isEmpty()) return null;
        Component out = parts.get(0);
        for (int i = 1; i < parts.size(); i++) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(parts.get(i));
        return out;
    }

    private void unhook(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        Extra x = extras.get(uuid);
        if (p == null || x == null) return;
        modifier(p, Attribute.ATTACK_DAMAGE, hungerKey, 0, AttributeModifier.Operation.ADD_NUMBER);
        x.speedLeft = 0;
        PlayerSpeed.clear(p, SNIPE_SOURCE);
    }

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        unhook(uuid);
        extras.remove(uuid);
    }

    /** 나가면 무장 · 분신 · 강화만 끝 (모은 초콜릿 · 길이는 남김) */
    @Override
    public void onQuit(UUID uuid) {
        super.onQuit(uuid);
        unhook(uuid);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Extra x : extras.values()) for (Clone c : x.clones) c.body.remove();
        for (Choco c : chocos) c.inst.remove();
        for (Dart d : darts.values()) d.arrow.remove();
    }
}
