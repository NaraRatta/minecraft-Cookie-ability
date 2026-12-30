package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 84번 - 테리파이어   [유틸: 앉기 + F] [달리기 + F]
 *
 * 패시브 : 발광 상태 대상에게 주는 피해 +50% (평타 등은 ×1.5, 이 능력의 기술은 배율에 +50% 합연산 = 150% → 200%)
 *
 * [앉기 + F] 검은 봉투 : 눈앞에 봉투 + 무작위 아이템 2개 → 좌클릭 = 왼쪽 아이템 / 우클릭 = 오른쪽 아이템 (스스로 취소 X, 그동안 공격 X)
 *   고르는 순간 쿨타임 8초 (cool_ab, 사용과 무관). 왼손에 듦 (왼손에 다른 아이템이 있으면 X)
 *   아이템은 우클릭을 누르고 있어 차지 → 다 차면 우클릭을 누른 채 좌클릭으로 사용 (5가지 모두, 우클릭을 떼면 취소 → 다시 차지) → 뒤로 곡사로 던져 버림 (3초 뒤 사라짐) + 후딜 0.75초 (그동안 못 꺼냄)
 *   차지 중 (다 차기 전) 우클릭을 떼면 취소 + 후딜 0.3초. 들고 있는 중에도 다시 꺼낼 수 있음 (기존 아이템은 던져 버림)
 *   총 : 차지 0.85초, 이동 -65%, 석궁 자세. 즉시 명중 100m, 150%
 *   채찍 : 차지 0.4초, 이동 -10%, 차지 중 머리 위로 돌림. 앞으로 길이 7m · 폭 3m 를 내리침, 150%. 아래쪽 대상 = 내 발보다 1m 낮을 때마다 앞 사거리 1m 감소
 *   병 : 차지 0.5초, 이동 -20%. 곡사 (초속 25m), 엔티티나 땅에 닿으면 2m 범위 150% (유리 깨지는 효과)
 *        → 액체가 그 아래 땅으로 떨어져 1.5초 웅덩이 (반지름 1.5m) 150%. 폭발로 이미 맞은 대상은 X (대상마다 1번)
 *   화염방사기 : 차지 0.75초, 이동 -40%. 1초 동안 불꽃 발사, 맞은 대상 150% (발사 한 번에 대상마다 1번)
 *               불꽃은 곡사로 떨어지며 낙하 포함 50m 이동하면 사라짐
 *               불꽃이 땅 · 벽 · 천장에 닿으면 6초 남는 불 → 닿은 대상도 150% (발사 한 번의 불 전체에서 대상마다 1번 — 해석)
 *   경적 : 차지 0.2초, 이동 감소 X. 바라보는 쪽 30m · 폭 3m (벽 통과) 안의 모든 대상 발광 10초. 0.5초 뒤 이동 속도 +100% 3초
 *
 * 연속 피해 : 기술로 맞힌 대상을 30초 안에 기술로 또 맞히면 피해 ×1.5 (맞힐 때마다 30초 갱신)
 *
 * [달리기 + F] 세발자전거 : 타고 이동 (내 이동 속도 165%), 커브 빠름. 8초 지나면 부서짐 (거리 제한 X), 3블록 이상 떨어지면 바로 부서짐,
 *   내리면 바로 부서짐. 쿨타임 50초 (cool_ac, 부서진 뒤)
 */
public class Ability84_Terrifier implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val GLOW_BONUS = Patch.of(84, "passive", "glow_bonus", 0.5, "GLOW_BONUS");
    private static final Patch.Val REHIT_MS = Patch.ofInt(84, "passive", "rehit_ms", 30_000, "기술로 맞힌 대상을 30초 안에 또 맞히면");
    private static final Patch.Val REHIT_MULT = Patch.of(84, "passive", "rehit_mult", 1.5, "피해 ×1.5 (30초 갱신)");
    private static final Patch.Val SWAP_MS = Patch.ofInt(84, "passive", "swap_ms", 15_000, "같은 대상을 15초 안에 다른 아이템으로 맞히면 (2026-12-04 메모, UI X)");
    private static final Patch.Val SWAP_MULT = Patch.of(84, "passive", "swap_mult", 1.3, "피해 +30%");
    private static final Patch.Val BAG_COOLDOWN = Patch.of(84, "sit F bag", "bag_cooldown", 8, "BAG_COOLDOWN");
    private static final Patch.Val USE_LOCK_MS = Patch.ofInt(84, "sit F bag", "use_lock_ms", 750, "USE_LOCK_MS");
    private static final Patch.Val CANCEL_LOCK_MS = Patch.ofInt(84, "sit F bag", "cancel_lock_ms", 300, "CANCEL_LOCK_MS");
    private static final Patch.Val JUNK_MS = Patch.ofInt(84, "sit F bag", "junk_ms", 3000, "JUNK_MS");
    private static final Patch.Val GUN_DMG = Patch.of(84, "gun", "gun_dmg", 1.35, "GUN_DMG");
    private static final Patch.Val GUN_RANGE = Patch.of(84, "gun", "gun_range", 100, "GUN_RANGE");
    private static final Patch.Val WHIP_DMG = Patch.of(84, "whip", "whip_dmg", 1.35, "길이 7m · 폭 3m");
    private static final Patch.Val WHIP_LEN = Patch.of(84, "whip", "whip_len", 7, "길이 7m · 폭 3m");
    private static final Patch.Val WHIP_HALF = Patch.of(84, "whip", "whip_half", 1.5, "길이 7m · 폭 3m");
    private static final Patch.Val BOTTLE_DMG = Patch.of(84, "bottle", "bottle_dmg", 1.35, "중력 — 임의로 정한 값");
    private static final Patch.Val BOTTLE_SPEED = Patch.of(84, "bottle", "bottle_speed", 25.0 / 20, "중력 — 임의로 정한 값");
    private static final Patch.Val BOTTLE_R = Patch.of(84, "bottle", "bottle_r", 2, "중력 — 임의로 정한 값");
    private static final Patch.Val PUDDLE_MS = Patch.ofInt(84, "bottle", "puddle_ms", 1500, "병 액체 : 땅에 닿은 뒤 1.5초");
    private static final Patch.Val PUDDLE_R = Patch.of(84, "bottle", "puddle_r", 1.5, "— 임의로 정한 값");
    private static final Patch.Val FLAME_DMG = Patch.of(84, "flamethrower", "flame_dmg", 1.35, "— 임의로 정한 값");
    private static final Patch.Val FLAME_SPEED = Patch.of(84, "flamethrower", "flame_speed", 0.9, "— 임의로 정한 값");
    private static final Patch.Val FLAME_SPREAD = Patch.of(84, "flamethrower", "flame_spread", 0.08, "— 임의로 정한 값");
    private static final Patch.Val FLAME_MAX = Patch.of(84, "flamethrower", "flame_max", 50, "곡사 (중력 — 임의로 정한 값), 낙하 포함 50m 이동하면 사라짐");
    private static final Patch.Val FLAME_TICKS = Patch.ofInt(84, "flamethrower", "flame_ticks", 20, "FLAME_TICKS");
    private static final Patch.Val FLAME_PER_TICK = Patch.ofInt(84, "flamethrower", "flame_per_tick", 3, "FLAME_PER_TICK");
    private static final Patch.Val PATCH_MS = Patch.ofInt(84, "flamethrower", "patch_ms", 6000, "PATCH_MS");
    private static final Patch.Val PATCH_R = Patch.of(84, "flamethrower", "patch_r", 1.0, "— 임의로 정한 값");
    private static final Patch.Val HORN_RANGE = Patch.of(84, "horn", "horn_range", 30, "HORN_RANGE");
    private static final Patch.Val HORN_HALF = Patch.of(84, "horn", "horn_half", 1.5, "HORN_HALF");
    private static final Patch.Val HORN_GLOW_TICKS = Patch.ofInt(84, "horn", "horn_glow_ticks", 200, "HORN_GLOW_TICKS");
    private static final Patch.Val HORN_SPEED_DELAY = Patch.ofInt(84, "horn", "horn_speed_delay", 500, "HORN_SPEED_DELAY");
    private static final Patch.Val HORN_SPEED_MS = Patch.ofInt(84, "horn", "horn_speed_ms", 3000, "HORN_SPEED_MS");
    private static final Patch.Val HORN_SPEED = Patch.of(84, "horn", "horn_speed", 2.0, "HORN_SPEED");
    private static final Patch.Val TRIKE_COOLDOWN = Patch.of(84, "sprint F trike", "trike_cooldown", 50, "속도 150% → 165%");
    private static final Patch.Val TRIKE_SPEED = Patch.of(84, "sprint F trike", "trike_speed", 1.65, "속도 150% → 165%");
    private static final Patch.Val TRIKE_MS = Patch.ofInt(84, "sprint F trike", "trike_ms", 8000, "8초 타면 부서짐 (거리 제한 X)");
    private static final Patch.Val TRIKE_FALL_BREAK = Patch.of(84, "sprint F trike", "trike_fall_break", 3, "속도 150% → 165%");
    // ===== 여기까지 =====
    private static final long HOLD_GAP_MS = 300;                 // 이 안에 우클릭 신호가 오면 누르고 있는 것 (신호 0.2초 간격)
    private static final long BAG_GUARD_MS = 250;                // 봉투를 연 직후 클릭은 무시 — 임의로 정한 값

    private static final double BOTTLE_GRAVITY = 0.05;   // 중력 — 임의로 정한 값
    private static final double FLAME_GRAVITY = 0.03;   // 곡사 (중력 — 임의로 정한 값), 낙하 포함 50m 이동하면 사라짐
    private static final int FLAME_LIFE = 200;
    private static final double DRIP_GRAVITY = 0.06;   // — 임의로 정한 값
    private static final int W_GUN = 1, W_WHIP = 2, W_BOTTLE = 3, W_FLAME = 4;

    private static final float TRIKE_TURN = 0.85f;               // 방향 따라가는 비율 (틱마다) — 임의로 정한 값
    private static final float TRIKE_SCALE = 0.6f;               // — 임의로 정한 값

    /** 아이템 종류 : 이름 · 차지 초 · 이동 감소율 · 모델 · 크기 · 손잡이 (pivot px) */
    private enum Kind {
        GUN("총", 0.85, 0.65, "terrifier_pistol", 0.25f, new Vector3f(5.5f, -10f, 0)),
        WHIP("채찍", 0.40, 0.10, "terrifier_whip", 0.3f, new Vector3f(17f, -14f, 0)),
        BOTTLE("병", 0.50, 0.20, "terrifier_bottle", 0.25f, new Vector3f(0, -10f, 0)),
        FLAMER("화염방사기", 0.75, 0.40, "terrifier_flamer", 0.3f, new Vector3f(1f, -10f, 0)),
        HORN("경적", 0.20, 0.0, "terrifier_horn", 0.25f, new Vector3f(3f, -12f, 0));

        final String label;
        final double charge, slow;
        final String model;
        final float scale;
        final Vector3f pivot;

        Kind(String label, double charge, double slow, String model, float scale, Vector3f pivot) {
            this.label = label;
            this.charge = charge;
            this.slow = slow;
            this.model = model;
            this.scale = scale;
            this.pivot = pivot;
        }
    }

    private static final class Bag {
        Kind left, right;
        long openedAt;
        CubeModel.Instance bag, mLeft, mRight;
        TextDisplay tLeft, tRight;
        float spin;
    }

    private static final class Junk {
        CubeModel.Instance model;
        Location pos;
        Vector vel;
        long until;
        float spin;
        float yaw;
        float scale;
        boolean landed;
    }

    private static final class Bottle {
        WaterShot water;
        CubeModel.Instance model;
        Location pos;
        Vector vel;
        int life;
        float spin;
    }

    private static final class Flame {
        final WaterShot water = new WaterShot(FLAME_MAX.d());
        Location pos;
        Vector vel;
        int life;
        double dist;
        Spray spray;
    }

    private static final class Spray {
        int ticks;
        final Set<UUID> hit = new HashSet<>();
        final Set<UUID> patchHit = new HashSet<>();
    }

    /** 병이 깨진 뒤 아래로 떨어지는 액체 → 땅에 닿으면 1.5초 웅덩이 */
    private static final class Drip {
        double damageMult;
        Location pos;
        double vy;
        int life;
        long until;                     // 0 = 아직 떨어지는 중
        final Set<UUID> hit = new HashSet<>();      // 폭발로 이미 맞은 대상 + 웅덩이로 맞은 대상
    }

    private static final class Puddle {
        double damageMult;
        Location at;
        long until;
        Spray spray;
    }

    private static final class Trike {
        Pig seat;
        CubeModel.Instance model;
        long until;
        double peakY;
        float yaw;
    }

    private static final class State {
        Bag bag;
        Kind held;
        CubeModel.Instance heldModel;
        int chargeTicks;
        boolean ready;                  // 화염방사기 : 다 차서 좌클릭 대기
        long lockUntil;
        long lastRight;
        Spray spraying;
        float whipSpin;
        long hornSpeedAt, hornSpeedUntil;
        Trike trike;
        final List<Junk> junk = new ArrayList<>();
        final List<Bottle> bottles = new ArrayList<>();
        final List<Flame> flames = new ArrayList<>();
        final List<Puddle> patches = new ArrayList<>();
        final List<Drip> drips = new ArrayList<>();
        final Map<UUID, Long> recent = new HashMap<>();     // 기술로 맞힌 대상 → 마지막 시각
        final Map<UUID, long[]> lastWeapon = new HashMap<>(); // 기술로 맞힌 대상 → {시각, 아이템 번호}
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey itemKey, seatKey;
    private final Map<Kind, CubeModel> models = new HashMap<>();
    private final CubeModel bagModel, trikeModel;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability84_Terrifier(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "terrifier_item");
        this.seatKey = new NamespacedKey(plugin, "terrifier_seat");
        for (Kind k : Kind.values()) models.put(k, CubeModel.load(plugin, "models/" + k.model + ".txt"));
        this.bagModel = CubeModel.load(plugin, "models/terrifier_bag.txt");
        this.trikeModel = CubeModel.load(plugin, "models/terrifier_tricycle.txt");
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 84;
    }

    @Override
    public String name() {
        return "테리파이어";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private static double atk(Player p) {
        return StatBridge.getAttackDamage(p);
    }

    private static boolean glowing(LivingEntity e) {
        return e.isGlowing() || e.hasPotionEffect(PotionEffectType.GLOWING);
    }

    /** 기술 피해 : 발광이면 배율 +50% (합연산), 30초 안에 기술로 또 맞히면 ×1.5 (맞힐 때마다 30초 갱신) */
    private void skillDamage(Player p, LivingEntity e, double ratio, int weapon) {
        skillDamage(p, e, ratio, AbilityUtil.Kind.ATTACK, weapon);
    }

    private void skillDamage(Player p, LivingEntity e, double ratio, AbilityUtil.Kind kind, int weapon) {
        skillDamage(p, e, ratio, kind, weapon, 1);
    }

    private void skillDamage(Player p, LivingEntity e, double ratio, AbilityUtil.Kind kind, int weapon, double damageMult) {
        double r = ratio + (glowing(e) ? GLOW_BONUS.d() : 0);
        long now = System.currentTimeMillis();
        Map<UUID, Long> recent = state(p).recent;
        recent.values().removeIf(t -> now - t > REHIT_MS.l());
        boolean again = recent.containsKey(e.getUniqueId());       // 연속 피해
        if (again) r *= REHIT_MULT.d();
        recent.put(e.getUniqueId(), now);
        Map<UUID, long[]> lw = state(p).lastWeapon;
        long[] last = lw.get(e.getUniqueId());
        if (last != null && now - last[0] <= SWAP_MS.l() && last[1] != weapon) r *= SWAP_MULT.d();   // 다른 아이템으로 15초 안 = +30%
        lw.values().removeIf(v -> now - v[0] > SWAP_MS.l());
        lw.put(e.getUniqueId(), new long[]{now, weapon});
        e.setNoDamageTicks(0);
        try (var look = DamageLook.special(p, again)) {
            AbilityUtil.abilityDamage(e, atk(p) * r * damageMult, p, kind);
        }
    }

    private boolean valid(Player p, Entity e) {
        return AbilityUtil.canHit(p, e) && !e.getPersistentDataContainer().has(seatKey);
    }

    // =========================================================================
    // 아이템 (왼손)
    // =========================================================================

    private ItemStack makeItem(Kind k, boolean charged) {
        ItemStack it;
        if (k == Kind.GUN) {
            it = new ItemStack(Material.CROSSBOW);
            if (charged) {
                CrossbowMeta cm = (CrossbowMeta) it.getItemMeta();
                cm.addChargedProjectile(new ItemStack(Material.ARROW));
                it.setItemMeta(cm);
            }
        } else {
            it = new ItemStack(k == null ? Material.BLACK_DYE : Material.STICK);
        }
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text(k == null ? "검은 봉투" : k.label, NamedTextColor.DARK_RED).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, k == null ? "bag" : k.name());
        meta.setItemModel(NamespacedKey.minecraft("air"));
        it.setItemMeta(meta);
        return it;
    }

    private boolean isOurs(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(itemKey, PersistentDataType.STRING);
    }

    private void setOffhand(Player p, ItemStack it) {
        p.getInventory().setItemInOffHand(it);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = state(p);
        boolean sprint = p.isSprinting() || p.getCurrentInput().isSprint();
        if (AbilityUtil.isUtilCombo(p)) {
            openBag(p, s, m);
            return true;
        }
        if (sprint) {
            startTrike(p, s, m);
            return true;
        }
        // 봉투 · 아이템이 왼손에 있으면 손 바꾸기 막기
        return s.bag != null || s.held != null || isOurs(p.getInventory().getItemInOffHand());
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.bag == null && s.held != null && s.ready && s.spraying == null) {
            Kind k = s.held;
            stopCharge(p, s);                                   // 풀차지 → 좌클릭 = 발사 (5가지 모두, 2026-11-30)
            use(p, s, k);
            return true;
        }
        if (s == null || s.bag == null) return false;
        if (System.currentTimeMillis() - s.bag.openedAt >= BAG_GUARD_MS) choose(p, s, s.bag.left);
        return true;                                            // 봉투 중 공격 X
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return false;
        return rightClick(p, s);
    }

    /** 왼손 아이템의 우클릭은 공용 리스너에 안 들어와서 (주 손만 받음) 직접 받음 */
    @EventHandler(priority = EventPriority.LOW)
    public void onInteract(PlayerInteractEvent event) {
        Action a = event.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !owns(p)) return;
        ItemStack it = event.getItem();
        if (isOurs(it)) {
            event.setUseItemInHand(Event.Result.DENY);           // 석궁 쏘기 · 장전 막기
            event.setUseInteractedBlock(Event.Result.DENY);
        }
        if (event.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) return;   // 주 손은 onRightClick 으로
        if (rightClick(p, s)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s == null || !owns(p)) return;
        if (rightClick(p, s)) event.setCancelled(true);
    }

    private boolean rightClick(Player p, State s) {
        long now = System.currentTimeMillis();
        if (s.bag != null) {
            if (now - s.bag.openedAt >= BAG_GUARD_MS) choose(p, s, s.bag.right);
            return true;
        }
        if (s.held != null) {
            s.lastRight = now;
            return true;
        }
        return false;
    }

    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player p && isOurs(event.getBow())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isOurs(event.getCurrentItem()) || isOurs(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        if (event.getClick() == ClickType.SWAP_OFFHAND && isOurs(p.getInventory().getItemInOffHand())) event.setCancelled(true);
        if (event.getClick() == ClickType.NUMBER_KEY && isOurs(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    // =========================================================================
    // 봉투
    // =========================================================================

    private void openBag(Player p, State s, AbilityManager m) {
        if (s.bag != null) return;                              // 스스로 취소 X
        long now = System.currentTimeMillis();
        if (!m.isReady(p, Cool.AB) || now < s.lockUntil) {
            m.coolSound(p);
            return;
        }
        ItemStack off = p.getInventory().getItemInOffHand();
        if (!off.getType().isAir() && !isOurs(off)) {
            m.flash(p, Component.text("왼손에 아이템이 있어 발동되지 않습니다", NamedTextColor.RED), 1.5);
            return;
        }
        if (s.held != null) discard(p, s);                       // 들고 있던 것은 던져 버림
        Kind[] all = Kind.values();
        int a = ThreadLocalRandom.current().nextInt(all.length);
        int b = ThreadLocalRandom.current().nextInt(all.length - 1);
        if (b >= a) b++;
        Bag bag = new Bag();
        bag.left = all[a];
        bag.right = all[b];
        bag.openedAt = now;
        Location at = bagSpot(p);
        bag.bag = bagModel.spawn(at, CubeModel.look(p.getLocation().getYaw() + 180, 0), 0.7f, new Vector3f(), 1.0f);
        bag.mLeft = models.get(bag.left).spawn(at, new Quaternionf(), 0.35f, centerPivot(bag.left), 1.0f);
        bag.mRight = models.get(bag.right).spawn(at, new Quaternionf(), 0.35f, centerPivot(bag.right), 1.0f);
        bag.tLeft = label(at, "좌클릭 · " + bag.left.label);
        bag.tRight = label(at, "우클릭 · " + bag.right.label);
        s.bag = bag;
        setOffhand(p, makeItem(null, false));                    // 빈손이면 허공 우클릭 신호가 안 와서 봉투 아이템을 쥐어 줌
        positionBag(p, bag);
        World w = p.getWorld();
        w.playSound(at, Sound.ITEM_BUNDLE_DROP_CONTENTS, 1.0f, 0.6f);
        w.playSound(at, Sound.ENTITY_ZOMBIE_VILLAGER_AMBIENT, 0.5f, 0.6f);
        m.showActionBar(p);
    }

    /** 모델 가운데를 원점으로 (봉투 위에 띄울 때) */
    private static Vector3f centerPivot(Kind k) {
        return switch (k) {
            case GUN -> new Vector3f(-8f, -9f, 0);
            case WHIP -> new Vector3f(-6f, -13f, 0);
            case BOTTLE -> new Vector3f(0, -17f, 0);
            case FLAMER -> new Vector3f(-15f, -13f, 0);
            case HORN -> new Vector3f(-3f, -15f, 0);
        };
    }

    private static Location bagSpot(Player p) {
        Location at = p.getLocation().add(AbilityUtil.horizontalForward(p).multiply(1.8)).add(0, 1.0, 0);
        Location g = AbilityUtil.groundBelow(at, 3);
        return g != null ? g : p.getLocation().add(AbilityUtil.horizontalForward(p).multiply(1.8));
    }

    private TextDisplay label(Location at, String text) {
        return at.getWorld().spawn(at, TextDisplay.class, t -> {
            t.setPersistent(false);
            t.text(Component.text(text, NamedTextColor.WHITE));
            t.setBillboard(Display.Billboard.CENTER);
            t.setBackgroundColor(Color.fromARGB(120, 0, 0, 0));
            t.setTeleportDuration(1);
        });
    }

    private void positionBag(Player p, Bag bag) {
        Location at = bagSpot(p);
        float yaw = p.getLocation().getYaw();
        Vector right = AbilityUtil.horizontalRight(p);
        bag.spin += 4;
        bag.bag.moveTo(at);
        bag.bag.pose(CubeModel.look(yaw + 180, 0), 0.7f, 1);
        // 내 화면 기준 왼쪽 = 좌클릭 아이템
        Location l = at.clone().add(right.clone().multiply(-0.9)).add(0, 1.9, 0);
        Location r = at.clone().add(right.clone().multiply(0.9)).add(0, 1.9, 0);
        Quaternionf rot = new Quaternionf().rotateY((float) Math.toRadians(bag.spin));
        bag.mLeft.moveTo(l);
        bag.mLeft.pose(rot, 0.35f, 1);
        bag.mRight.moveTo(r);
        bag.mRight.pose(rot, 0.35f, 1);
        Location lt = l.clone().add(0, 0.55, 0), rt = r.clone().add(0, 0.55, 0);
        lt.setYaw(0);
        rt.setYaw(0);
        if (bag.tLeft.isValid()) bag.tLeft.teleport(lt);
        if (bag.tRight.isValid()) bag.tRight.teleport(rt);
    }

    private void closeBag(State s) {
        Bag b = s.bag;
        if (b == null) return;
        s.bag = null;
        for (CubeModel.Instance i : new CubeModel.Instance[]{b.bag, b.mLeft, b.mRight}) if (i != null) i.remove();
        if (b.tLeft != null) b.tLeft.remove();
        if (b.tRight != null) b.tRight.remove();
    }

    private void choose(Player p, State s, Kind k) {
        Location at = s.bag.bag.location();
        closeBag(s);
        s.held = k;
        s.chargeTicks = 0;
        s.lastRight = 0;
        s.lockUntil = System.currentTimeMillis() + BAG_GUARD_MS;     // 고른 클릭이 바로 차지로 이어지지 않게
        setOffhand(p, makeItem(k, false));
        plugin.getAbilityManager().setCooldown(p, Cool.AB, BAG_COOLDOWN.d());     // 꺼내면 바로 쿨타임
        World w = p.getWorld();
        w.playSound(at, Sound.ITEM_BUNDLE_REMOVE_ONE, 1.0f, 0.7f);
        w.spawnParticle(Particle.SMOKE, at.clone().add(0, 1.2, 0), 15, 0.3, 0.4, 0.3, 0.02);
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 차지 · 사용
    // =========================================================================

    private void tickHeld(Player p, State s, long now) {
        // 왼손에서 빠졌으면 (죽음 등) 정리
        if (!isOurs(p.getInventory().getItemInOffHand())) {
            if (s.held != null) {
                stopCharge(p, s);
                s.held = null;
            }
            removeHeldModel(s);
            return;
        }
        Kind k = s.held;
        if (k == null) {
            removeHeldModel(s);
            return;
        }
        boolean holding = now - s.lastRight <= HOLD_GAP_MS || p.isHandRaised();
        if (s.ready) {                                          // 풀차지 : 우클릭을 누른 채 좌클릭 = 사용. 우클릭을 떼면 취소 (다시 차지, 2026-11-30)
            if (!holding) {
                stopCharge(p, s);
                s.lockUntil = now + CANCEL_LOCK_MS.l();
                p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.6f);
                plugin.getAbilityManager().showActionBar(p);
            }
            drawHeld(p, s, k);
            return;
        }
        boolean canCharge = now >= s.lockUntil && s.spraying == null;
        if (holding && canCharge) {
            if (s.chargeTicks == 0) {
                if (k.slow > 0) PlayerSpeed.set(p, "terrifier_charge", 1 - k.slow, 1.0, false);
                if (k == Kind.GUN) setOffhand(p, makeItem(k, true));     // 석궁 자세
                p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 0.6f, 1.4f);
            }
            s.chargeTicks++;
            if (s.chargeTicks >= chargeTicksOf(p, k)) {                // 차지 = 공격속도 비례 (2026-12-01)
                s.ready = true;                                 // 다 차면 좌클릭으로 사용 (5가지 모두)
                p.playSound(p.getLocation(), k == Kind.FLAMER ? Sound.ITEM_FLINTANDSTEEL_USE : Sound.ITEM_CROSSBOW_LOADING_END, 0.8f, 0.7f);
                plugin.getAbilityManager().showActionBar(p);
                drawHeld(p, s, k);
                return;
            }
        } else if (s.chargeTicks > 0) {                          // 차지 취소
            stopCharge(p, s);
            s.lockUntil = now + CANCEL_LOCK_MS.l();
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.5f, 0.6f);
        }
        drawHeld(p, s, k);
    }

    /** 차지 시간 (틱) = 검 기준 × (1.6 ÷ 내 공격속도) */
    private static int chargeTicksOf(Player p, Kind k) {
        return (int) Math.max(1, Math.round(k.charge * 20 * org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackIntervalMult(p)));
    }

    private void stopCharge(Player p, State s) {
        boolean was = s.chargeTicks > 0;
        s.chargeTicks = 0;
        s.ready = false;
        PlayerSpeed.clear(p, "terrifier_charge");
        if (was && s.held == Kind.GUN && isOurs(p.getInventory().getItemInOffHand())) setOffhand(p, makeItem(Kind.GUN, false));
    }

    /** 왼손 앞에 모델 (총 차지 중 = 가운데로 겨눔, 채찍 차지 중 = 머리 위에서 돌림) */
    private void drawHeld(Player p, State s, Kind k) {
        Location eye = p.getEyeLocation();
        float yaw = eye.getYaw(), pitch = eye.getPitch();
        double left = 0.32, down = 0.35, fwd = 0.45;
        Quaternionf rot = CubeModel.look(yaw, pitch).mul(CubeModel.X_TO_Z);
        if (k == Kind.GUN && s.chargeTicks > 0) {
            left = 0.05;
            down = 0.22;
            fwd = 0.55;
        } else if (k == Kind.WHIP && s.chargeTicks > 0) {
            s.whipSpin += 45;
            left = 0.1;
            down = -0.45;
            fwd = 0.1;
            rot = new Quaternionf().rotateY((float) Math.toRadians(-yaw - s.whipSpin)).rotateZ((float) Math.toRadians(-15)).mul(CubeModel.X_TO_Z);
        } else if (k == Kind.BOTTLE) {
            rot = CubeModel.look(yaw, 0);
        }
        Vector3f off = CubeModel.look(yaw, pitch).transform(new Vector3f((float) left, (float) -down, (float) fwd));
        Location at = eye.clone().add(off.x, off.y, off.z);
        if (s.heldModel == null || !s.heldModel.isValid() || s.heldModel.model != models.get(k)
                || !s.heldModel.location().getWorld().equals(p.getWorld())) {
            removeHeldModel(s);
            s.heldModel = models.get(k).spawn(at, rot, k.scale, k.pivot, 1.5f);
        }
        s.heldModel.moveTo(at);
        s.heldModel.pose(rot, k.scale, 1);
    }

    private static void removeHeldModel(State s) {
        if (s.heldModel != null) s.heldModel.remove();
        s.heldModel = null;
    }

    private void use(Player p, State s, Kind k) {
        long now = System.currentTimeMillis();
        switch (k) {
            case GUN -> fireGun(p);
            case WHIP -> whip(p);
            case BOTTLE -> throwBottle(p, s);
            case FLAMER -> {
                s.spraying = new Spray();
                p.getWorld().playSound(p.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.0f, 0.7f);
                return;                                          // 1초 뿜은 뒤 버림
            }
            case HORN -> horn(p, s, now);
        }
        afterUse(p, s);
    }

    private void afterUse(Player p, State s) {
        discard(p, s);
        s.lockUntil = System.currentTimeMillis() + USE_LOCK_MS.l();
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 들고 있던 아이템을 뒤로 곡사로 던져 버림 (3초 뒤 사라짐) */
    private void discard(Player p, State s) {
        Kind k = s.held;
        stopCharge(p, s);
        s.held = null;
        s.spraying = null;
        removeHeldModel(s);
        if (isOurs(p.getInventory().getItemInOffHand())) setOffhand(p, null);
        if (k == null) return;
        Junk j = new Junk();
        Location eye = p.getEyeLocation();
        j.pos = eye.clone().add(AbilityUtil.horizontalRight(p).multiply(-0.3)).subtract(0, 0.3, 0);
        j.vel = AbilityUtil.horizontalForward(p).multiply(-0.32).setY(0.42);
        j.yaw = eye.getYaw();
        j.scale = k.scale;
        j.until = System.currentTimeMillis() + JUNK_MS.l();
        j.model = models.get(k).spawn(j.pos, CubeModel.look(j.yaw, 0).mul(CubeModel.X_TO_Z), k.scale, centerPivot(k), 1.0f);
        s.junk.add(j);
        p.getWorld().playSound(eye, Sound.ENTITY_ITEM_PICKUP, 0.6f, 0.5f);
    }

    private void tickJunk(State s, long now) {
        for (Iterator<Junk> it = s.junk.iterator(); it.hasNext(); ) {
            Junk j = it.next();
            if (now >= j.until || !j.model.isValid()) {
                j.model.remove();
                it.remove();
                continue;
            }
            if (j.landed) continue;
            World w = j.pos.getWorld();
            Vector step = j.vel.clone();
            RayTraceResult hit = w.rayTraceBlocks(j.pos, step.clone().normalize(), step.length() + 0.05, FluidCollisionMode.NEVER, true);
            if (hit != null) {
                j.pos = hit.getHitPosition().toLocation(w).add(0, 0.05, 0);
                j.landed = true;
                w.playSound(j.pos, Sound.BLOCK_CHAIN_FALL, 0.5f, 1.2f);
            } else {
                j.pos.add(step);
                j.vel.setY(j.vel.getY() - 0.06);
                j.spin += 25;
            }
            j.model.moveTo(j.pos);
            j.model.pose(CubeModel.look(j.yaw, 0).rotateX((float) Math.toRadians(j.spin)).mul(CubeModel.X_TO_Z), j.scale, 1);
        }
    }

    // ----- 총 -----

    private void fireGun(Player p) {
        AbilityUtil.useWear(p, null);
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        double range = WaterShot.clip(w, eye.toVector(), dir, GUN_RANGE.d());
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1, e -> valid(p, e));
        Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        Vector from = eye.toVector().add(dir.clone().multiply(0.8)).add(new Vector(0, -0.2, 0));
        Vector seg = end.clone().subtract(from);
        double len = seg.length();
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 220, 150), 0.7f);
        for (double t = 0.3; t < len; t += 0.6) {
            Vector pt = from.clone().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
        }
        if (hit != null && hit.getHitEntity() instanceof LivingEntity le) {
            skillDamage(p, le, GUN_DMG.d(), AbilityUtil.Kind.HITSCAN, W_GUN);
            w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 10, 0.15, 0.15, 0.15, 0.2);
        } else if (hit != null && hit.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 5, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
        }
        w.playSound(eye, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.0f, 1.0f);
        w.playSound(eye, Sound.ENTITY_GENERIC_EXPLODE, 0.4f, 1.8f);
    }

    // ----- 채찍 -----

    private void whip(Player p) {
        double len = WHIP_LEN.d();
        Vector fwd = AbilityUtil.horizontalForward(p);
        Vector right = AbilityUtil.horizontalRight(p);
        Location base = p.getLocation();
        World w = p.getWorld();
        for (LivingEntity e : w.getNearbyLivingEntities(base, len + 2)) {
            if (!valid(p, e)) continue;
            Vector c = e.getBoundingBox().getCenter().subtract(base.toVector());
            double t = c.dot(fwd), side = Math.abs(c.dot(right)), up = c.getY();
            double half = e.getBoundingBox().getWidthX() / 2;
            // 아래 허용 : 내 발보다 1m 낮을 때마다 앞 사거리 1m 감소 (2026-11-30)
            double drop = Math.max(0, base.getY() - e.getBoundingBox().getMaxY());
            double reach = len - drop;
            if (reach <= 0 || t < -half || t > reach + half || side > WHIP_HALF.d() + half || up > 3) continue;
            skillDamage(p, e, WHIP_DMG.d(), W_WHIP);
            w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() * 0.5, 0), 8, 0.2, 0.2, 0.2, 0.2);
        }
        // 이펙트 : 머리 위에서 앞 7m 바닥까지 내려치는 채찍 줄 + 폭 3m 휩쓸기 + 판정 테두리 + 바닥 먼지
        Particle.DustOptions rope = new Particle.DustOptions(Color.fromRGB(70, 45, 30), 1.6f);
        Particle.DustOptions edge = new Particle.DustOptions(Color.fromRGB(200, 40, 40), 1.0f);
        for (double t = 0.4; t <= len; t += 0.2) {
            double k = t / len;
            double y = 2.2 * (1 - k) * (1 - k) + 0.15;                      // 위에서 아래로 휘어 내려옴
            Location pt = base.clone().add(fwd.clone().multiply(t)).add(0, y, 0);
            w.spawnParticle(Particle.DUST, pt, 2, 0.03, 0.03, 0.03, 0, rope);
        }
        for (double t = 1; t <= len; t += 1) {
            for (double sd = -WHIP_HALF.d(); sd <= WHIP_HALF.d() + 1e-6; sd += WHIP_HALF.d()) {
                Location pt = base.clone().add(fwd.clone().multiply(t)).add(right.clone().multiply(sd)).add(0, 0.4, 0);
                w.spawnParticle(Particle.SWEEP_ATTACK, pt, 1, 0, 0, 0, 0);
            }
            for (int sg = -1; sg <= 1; sg += 2) {
                Location pt = base.clone().add(fwd.clone().multiply(t)).add(right.clone().multiply(sg * WHIP_HALF.d())).add(0, 0.1, 0);
                w.spawnParticle(Particle.DUST, pt, 3, 0.3, 0.02, 0.05, 0, edge);
            }
            Location g = base.clone().add(fwd.clone().multiply(t)).add(0, 0.1, 0);
            w.spawnParticle(Particle.CLOUD, g, 2, 0.6, 0.05, 0.3, 0.01);
        }
        Location tip = base.clone().add(fwd.clone().multiply(len)).add(0, 0.2, 0);
        w.spawnParticle(Particle.CRIT, tip, 25, 0.6, 0.2, 0.6, 0.3);
        w.playSound(base, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.6f);
        w.playSound(base, Sound.BLOCK_CHAIN_BREAK, 1.0f, 0.8f);
    }

    // ----- 병 -----

    private void throwBottle(Player p, State s) {
        AbilityUtil.useWear(p, null);
        Vector aim = p.getEyeLocation().getDirection().normalize();
        throwBottle(p, s, aim);
        if (AbilityUtil.multishot(p)) for (Vector d : AbilityUtil.multiDirs(aim)) throwBottle(p, s, d);   // 다중 발사 : 병 3개
    }

    private void throwBottle(Player p, State s, Vector aim) {
        Bottle b = new Bottle();
        Location eye = p.getEyeLocation().setDirection(aim);
        double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(b, af);
        b.vel = aim.clone().multiply(BOTTLE_SPEED.d() / af);
        b.water = new WaterShot(120 * (b.vel.length() + BOTTLE_GRAVITY * af * 120 / 2));
        b.pos = eye.clone().add(eye.getDirection().multiply(0.6));
        b.model = models.get(Kind.BOTTLE).spawn(b.pos, new Quaternionf(), Kind.BOTTLE.scale, centerPivot(Kind.BOTTLE), 1.0f);
        s.bottles.add(b);
        p.getWorld().playSound(eye, Sound.ENTITY_SPLASH_POTION_THROW, 1.0f, 0.7f);
    }

    private void tickBottles(Player p, State s) {
        for (Iterator<Bottle> it = s.bottles.iterator(); it.hasNext(); ) {
            Bottle b = it.next();
            World w = b.pos.getWorld();
            if (++b.life > 120 || !b.model.isValid()) {
                b.model.remove();
                it.remove();
                continue;
            }
            Vector dir = b.vel.clone().normalize();
            Vector move = b.vel.clone().multiply(b.water.speed());
            double step = move.length();
            RayTraceResult blk = w.rayTraceBlocks(b.pos, dir, step, FluidCollisionMode.NEVER, true);
            RayTraceResult ent = w.rayTraceEntities(b.pos, dir, step, 0.3, e -> valid(p, e));
            double bd = blk == null ? Double.MAX_VALUE : blk.getHitPosition().distance(b.pos.toVector());
            double ed = ent == null ? Double.MAX_VALUE : ent.getHitPosition().distance(b.pos.toVector());
            RayTraceResult first = bd <= ed ? blk : ent;
            Vector next = first != null ? first.getHitPosition() : b.pos.toVector().add(move);
            if (!b.water.advance(w, b.pos.toVector(), next)) {
                b.model.remove();
                it.remove();
                continue;
            }
            if (first != null) {
                burst(p, s, next.toLocation(w), b.water.damage());
                b.model.remove();
                it.remove();
                continue;
            }
            b.pos.add(move);
            b.vel.setY(b.vel.getY() - BOTTLE_GRAVITY * AbilityUtil.arcOf(b));
            b.spin += 30;
            b.model.moveTo(b.pos);
            b.model.pose(new Quaternionf().rotateY((float) Math.toRadians(b.spin)).rotateZ((float) Math.toRadians(b.spin * 1.3)), Kind.BOTTLE.scale, 1);
        }
    }

    private void burst(Player p, State s, Location at, double damageMult) {
        World w = at.getWorld();
        Drip d = new Drip();
        d.damageMult = damageMult;
        for (LivingEntity e : w.getNearbyLivingEntities(at, BOTTLE_R.d() + 2)) {
            if (!valid(p, e) || AbilityUtil.distanceToBody(at.toVector(), e) > BOTTLE_R.d()) continue;
            skillDamage(p, e, BOTTLE_DMG.d(), AbilityUtil.Kind.ATTACK, W_BOTTLE, d.damageMult);
            d.hit.add(e.getUniqueId());                          // 폭발로 맞은 대상은 웅덩이에 다시 안 맞음
        }
        d.pos = at.clone().add(0, 0.1, 0);
        s.drips.add(d);
        // 유리 깨지는 효과 (폭발 X, 2026-11-30)
        w.playSound(at, Sound.BLOCK_GLASS_BREAK, 1.3f, 0.9f);
        w.playSound(at, Sound.BLOCK_GLASS_BREAK, 0.9f, 1.3f);
        w.playSound(at, Sound.ENTITY_SPLASH_POTION_BREAK, 1.0f, 0.9f);
        w.spawnParticle(Particle.BLOCK, at, 35, 0.4, 0.25, 0.4, 0, Material.GLASS.createBlockData());
        w.spawnParticle(Particle.BLOCK, at, 15, 0.4, 0.25, 0.4, 0, Material.LIGHT_BLUE_STAINED_GLASS.createBlockData());
        w.spawnParticle(Particle.ITEM, at, 12, 0.15, 0.15, 0.15, 0.18, new ItemStack(Material.GLASS_BOTTLE));
        w.spawnParticle(Particle.SPLASH, at, 30, 0.6, 0.2, 0.6, 0.1);
    }

    private void tickDrips(Player p, State s, long now, int tick) {
        Particle.DustOptions liquid = new Particle.DustOptions(Color.fromRGB(120, 200, 255), 1.2f);
        for (Iterator<Drip> it = s.drips.iterator(); it.hasNext(); ) {
            Drip d = it.next();
            World w = d.pos.getWorld();
            if (d.until == 0) {                                  // 떨어지는 중
                if (++d.life > 100) {
                    it.remove();
                    continue;
                }
                d.vy = Math.min(1.5, d.vy + DRIP_GRAVITY);
                RayTraceResult hit = w.rayTraceBlocks(d.pos, new Vector(0, -1, 0), d.vy + 0.15, FluidCollisionMode.ALWAYS, true);
                if (hit != null) {
                    d.pos = hit.getHitPosition().toLocation(w).add(0, 0.05, 0);
                    d.until = now + PUDDLE_MS.l();
                    w.playSound(d.pos, Sound.ENTITY_GENERIC_SPLASH, 0.6f, 1.4f);
                    w.spawnParticle(Particle.SPLASH, d.pos, 20, 0.6, 0.05, 0.6, 0.1);
                } else {
                    d.pos.subtract(0, d.vy, 0);
                    w.spawnParticle(Particle.DUST, d.pos, 4, 0.25, 0.1, 0.25, 0, liquid);
                    w.spawnParticle(Particle.FALLING_WATER, d.pos, 3, 0.3, 0.1, 0.3, 0);
                }
                continue;
            }
            if (now >= d.until) {
                it.remove();
                continue;
            }
            if (tick % 2 == 0) {
                w.spawnParticle(Particle.DUST, d.pos, 6, PUDDLE_R.d() * 0.6, 0.02, PUDDLE_R.d() * 0.6, 0, liquid);
                w.spawnParticle(Particle.DRIPPING_WATER, d.pos.clone().add(0, 0.2, 0), 2, PUDDLE_R.d() * 0.5, 0.05, PUDDLE_R.d() * 0.5, 0);
            }
            for (LivingEntity e : w.getNearbyLivingEntities(d.pos, PUDDLE_R.d() + 1.5)) {
                if (!valid(p, e) || d.hit.contains(e.getUniqueId())) continue;
                if (AbilityUtil.distanceToBody(d.pos.toVector(), e) > PUDDLE_R.d()) continue;
                d.hit.add(e.getUniqueId());
                skillDamage(p, e, BOTTLE_DMG.d(), AbilityUtil.Kind.ATTACK, W_BOTTLE, d.damageMult);
            }
        }
    }

    // ----- 화염방사기 -----

    private void tickSpray(Player p, State s) {
        Spray sp = s.spraying;
        if (sp == null) return;
        if (++sp.ticks > FLAME_TICKS.i()) {
            s.spraying = null;
            afterUse(p, s);
            return;
        }
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < FLAME_PER_TICK.i(); i++) {
            Flame f = new Flame();
            f.pos = eye.clone().add(look.clone().multiply(0.8)).add(AbilityUtil.horizontalRight(p).multiply(-0.25)).subtract(0, 0.3, 0);
            double faf = AbilityUtil.arcSlow(p);                   // 곡사 = 공격속도 (2026-12-01)
            AbilityUtil.setArc(f, faf);
            f.vel = look.clone().add(new Vector(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).multiply(FLAME_SPREAD.d())).normalize().multiply(FLAME_SPEED.d() / faf);
            f.spray = sp;
            s.flames.add(f);
        }
        if (sp.ticks % 4 == 1) p.getWorld().playSound(eye, Sound.ENTITY_BLAZE_SHOOT, 0.6f, 0.8f);
    }

    private void tickFlames(Player p, State s, long now) {
        for (Iterator<Flame> it = s.flames.iterator(); it.hasNext(); ) {
            Flame f = it.next();
            World w = f.pos.getWorld();
            if (++f.life > FLAME_LIFE) {
                it.remove();
                continue;
            }
            if (f.dist >= FLAME_MAX.d()) {                           // 낙하 포함 50m
                it.remove();
                continue;
            }
            Vector dir = f.vel.clone().normalize();
            if (isWater(f.pos.getBlock())) {                     // 물에 닿으면 사라짐 (2026-12-05)
                w.spawnParticle(Particle.SMOKE, f.pos, 2, 0.05, 0.05, 0.05, 0.01);
                it.remove();
                continue;
            }
            Vector move = f.vel.clone().multiply(f.water.speed());
            RayTraceResult blk = w.rayTraceBlocks(f.pos, dir, move.length(), FluidCollisionMode.ALWAYS, true);
            boolean water = blk != null && blk.getHitBlock() != null && isWater(blk.getHitBlock());
            Vector a = f.pos.toVector();
            Vector b = blk != null ? blk.getHitPosition() : a.clone().add(move);
            if (!f.water.advance(w, a, b) && (f.water.range() < FLAME_MAX.d() || f.water.speed() < WaterShot.MIN_SPEED)) {
                it.remove();
                continue;
            }
            for (LivingEntity e : w.getNearbyLivingEntities(f.pos, 2.5)) {
                if (!valid(p, e) || f.spray.hit.contains(e.getUniqueId())) continue;
                if (AbilityUtil.distanceToSegment(a, b, e) > 0.5) continue;
                f.spray.hit.add(e.getUniqueId());
                skillDamage(p, e, FLAME_DMG.d(), AbilityUtil.Kind.ATTACK, W_FLAME, f.water.damage());
                e.setFireTicks(Math.max(e.getFireTicks(), 40));
            }
            if (water) {
                w.spawnParticle(Particle.SMOKE, b.getX(), b.getY(), b.getZ(), 2, 0.08, 0.08, 0.08, 0.01);
                it.remove();
                continue;
            }
            w.spawnParticle(Particle.FLAME, b.getX(), b.getY(), b.getZ(), 2, 0.08, 0.08, 0.08, 0.01);
            if (blk != null) {
                Location at = blk.getHitPosition().toLocation(w);
                boolean near = false;
                for (Puddle pt : s.patches) if (pt.at.getWorld().equals(w) && pt.at.distanceSquared(at) < 0.8 * 0.8) near = true;
                if (!near) {
                    Puddle pt = new Puddle();
                    pt.at = at;
                    pt.until = now + PATCH_MS.l();
                    pt.spray = f.spray;
                    pt.damageMult = f.water.damage();
                    s.patches.add(pt);
                }
                it.remove();
                continue;
            }
            f.pos.add(move);
            f.dist += move.length();
            f.vel.setY(f.vel.getY() - FLAME_GRAVITY * AbilityUtil.arcOf(f));
        }
    }

    private static boolean isWater(org.bukkit.block.Block b) {
        Material m = b.getType();
        if (m == Material.WATER || m == Material.BUBBLE_COLUMN) return true;
        return b.getBlockData() instanceof org.bukkit.block.data.Waterlogged wl && wl.isWaterlogged();
    }

    private void tickPatches(Player p, State s, long now, int tick) {
        for (Iterator<Puddle> it = s.patches.iterator(); it.hasNext(); ) {
            Puddle pt = it.next();
            if (now >= pt.until) {
                it.remove();
                continue;
            }
            World w = pt.at.getWorld();
            if (tick % 4 == 0) w.spawnParticle(Particle.FLAME, pt.at, 2, 0.35, 0.1, 0.35, 0.005);
            if (tick % 10 == 0) w.spawnParticle(Particle.SMOKE, pt.at, 1, 0.3, 0.1, 0.3, 0.01);
            for (LivingEntity e : w.getNearbyLivingEntities(pt.at, PATCH_R.d() + 1.5)) {
                if (!valid(p, e) || pt.spray.patchHit.contains(e.getUniqueId())) continue;
                if (AbilityUtil.distanceToBody(pt.at.toVector(), e) > PATCH_R.d()) continue;
                pt.spray.patchHit.add(e.getUniqueId());
                skillDamage(p, e, FLAME_DMG.d(), AbilityUtil.Kind.ATTACK, W_FLAME, pt.damageMult);
                e.setFireTicks(Math.max(e.getFireTicks(), 40));
            }
        }
    }

    // ----- 경적 -----

    private void horn(Player p, State s, long now) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World w = p.getWorld();
        for (LivingEntity e : w.getNearbyLivingEntities(eye, HORN_RANGE.d() + 2)) {
            if (!valid(p, e)) continue;
            Vector c = e.getBoundingBox().getCenter().subtract(eye.toVector());
            double t = c.dot(dir);
            if (t < 0 || t > HORN_RANGE.d()) continue;
            double perp = c.clone().subtract(dir.clone().multiply(t)).length();
            if (perp > HORN_HALF.d() + e.getBoundingBox().getWidthX() / 2) continue;
            e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, HORN_GLOW_TICKS.i(), 0, false, false, true));
        }
        for (double t = 1; t <= HORN_RANGE.d(); t += 1.5) {
            Location pt = eye.clone().add(dir.clone().multiply(t));
            w.spawnParticle(Particle.NOTE, pt, 1, 0.3, 0.3, 0.3, 0);
        }
        w.playSound(eye, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 2.0f, 1.4f);
        w.playSound(eye, Sound.BLOCK_NOTE_BLOCK_BIT, 2.0f, 1.0f);
        s.hornSpeedAt = now + HORN_SPEED_DELAY.l();
        s.hornSpeedUntil = s.hornSpeedAt + HORN_SPEED_MS.l();
    }

    private void tickHornSpeed(Player p, State s, long now) {
        if (s.hornSpeedUntil == 0) return;
        if (now >= s.hornSpeedUntil) {
            s.hornSpeedUntil = 0;
            PlayerSpeed.clear(p, "terrifier_horn");
        } else if (now >= s.hornSpeedAt && !PlayerSpeed.has(p, "terrifier_horn")) {
            PlayerSpeed.set(p, "terrifier_horn", HORN_SPEED.d(), 1.0, false);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 1.8f);
        }
    }

    // =========================================================================
    // 패시브 : 발광 대상 피해 +50%
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeal(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return;           // 기술은 skillDamage 에서 합연산
        Entity d = event.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Player sh) d = sh;
        if (!(d instanceof Player p) || !owns(p)) return;
        if (event.getEntity() instanceof LivingEntity le && le != p && glowing(le)) event.setDamage(event.getDamage() * (1 + GLOW_BONUS.d()));
    }

    // =========================================================================
    // 세발자전거
    // =========================================================================

    private void startTrike(Player p, State s, AbilityManager m) {
        if (s.trike != null) return;
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);
            return;
        }
        if (p.isInsideVehicle()) return;
        Location at = p.getLocation();
        Trike t = new Trike();
        t.yaw = at.getYaw();
        t.seat = p.getWorld().spawn(at, Pig.class, pig -> {
            AbilityUtil.own(pig, p);
            pig.setPersistent(false);
            pig.setInvisible(true);
            pig.setSilent(true);
            pig.setAware(false);
            pig.setInvulnerable(true);
            pig.setAdult();
            pig.setAgeLock(true);
            pig.setRemoveWhenFarAway(false);
            AttributeInstance step = pig.getAttribute(Attribute.STEP_HEIGHT);
            if (step != null) step.setBaseValue(1.0);
            pig.getPersistentDataContainer().set(seatKey, PersistentDataType.BYTE, (byte) 1);
        });
        t.model = trikeModel.spawn(at, CubeModel.look(t.yaw, 0).mul(CubeModel.X_TO_Z), TRIKE_SCALE, new Vector3f(3.4f, 0, 0), 1.0f);
        t.until = System.currentTimeMillis() + TRIKE_MS.l();
        t.peakY = at.getY();
        s.trike = t;
        t.seat.addPassenger(p);
        p.getWorld().playSound(at, Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 1.6f);
        m.showActionBar(p);
    }

    private void tickTrike(Player p, State s) {
        Trike t = s.trike;
        if (t == null) return;
        if (!t.seat.isValid() || !t.seat.getPassengers().contains(p)) {
            breakTrike(p, s);
            return;
        }
        Input in = p.getCurrentInput();
        Vector fwd = AbilityUtil.horizontalForward(p), right = AbilityUtil.horizontalRight(p);
        Vector move = new Vector();
        if (in.isForward()) move.add(fwd);
        if (in.isBackward()) move.subtract(fwd);
        if (in.isRight()) move.add(right);
        if (in.isLeft()) move.subtract(right);
        AttributeInstance ms = p.getAttribute(Attribute.MOVEMENT_SPEED);
        double speed = (ms == null ? 0.1 : ms.getValue()) / 0.1 * 4.317 / 20 * TRIKE_SPEED.d();
        if (move.lengthSquared() > 0) {
            move.normalize().multiply(speed);
            float want = (float) Math.toDegrees(Math.atan2(-move.getX(), move.getZ()));
            float diff = ((want - t.yaw) % 360 + 540) % 360 - 180;
            t.yaw += diff * TRIKE_TURN;
        }
        t.seat.setRotation(t.yaw, 0);
        t.seat.setVelocity(new Vector(move.getX(), t.seat.getVelocity().getY(), move.getZ()));
        t.seat.setFallDistance(0);
        Location cur = t.seat.getLocation();
        t.model.moveTo(cur);
        t.model.pose(CubeModel.look(t.yaw, 0).mul(CubeModel.X_TO_Z), TRIKE_SCALE, 1);
        // 3블록 이상 떨어져 땅에 닿으면 바로 부서짐
        if (t.seat.isOnGround()) {
            boolean fell = t.peakY - cur.getY() >= TRIKE_FALL_BREAK.d();
            t.peakY = cur.getY();
            if (fell) {
                breakTrike(p, s);
                return;
            }
        } else {
            t.peakY = Math.max(t.peakY, cur.getY());
        }
        if (System.currentTimeMillis() >= t.until) breakTrike(p, s);
    }

    private void breakTrike(Player p, State s) {
        Trike t = s.trike;
        if (t == null) return;
        s.trike = null;
        Location at = t.seat.isValid() ? t.seat.getLocation() : t.model.location();
        if (t.seat.isValid()) {
            t.seat.eject();
            t.seat.remove();
        }
        t.model.remove();
        World w = at.getWorld();
        if (w != null) {
            w.playSound(at, Sound.ENTITY_ITEM_BREAK, 1.0f, 0.7f);
            w.playSound(at, Sound.BLOCK_ANVIL_LAND, 0.5f, 1.6f);
            w.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.5, 0), 30, 0.6, 0.4, 0.6, 0, Material.RED_CONCRETE.createBlockData());
        }
        if (p != null) plugin.getAbilityManager().setCooldown(p, Cool.AC, TRIKE_COOLDOWN.d());
    }

    @EventHandler
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.trike == null || event.getDismounted() != s.trike.seat) return;
        Bukkit.getScheduler().runTask(plugin, () -> breakTrike(p, s));     // 내리는 순간 부서짐
    }

    @EventHandler(ignoreCancelled = true)
    public void onSeatHurt(EntityDamageEvent event) {
        if (event.getEntity() instanceof Pig pig && pig.getPersistentDataContainer().has(seatKey)) event.setCancelled(true);
    }

    // =========================================================================
    // 틱 · 액션바 · 정리
    // =========================================================================

    private int tickNo;

    private void tickAll() {
        if (states.isEmpty()) return;
        long now = System.currentTimeMillis();
        tickNo++;
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !p.isOnline()) continue;
            if (s.bag != null) positionBag(p, s.bag);
            tickHeld(p, s, now);
            tickSpray(p, s);
            tickFlames(p, s, now);
            tickPatches(p, s, now, tickNo);
            tickBottles(p, s);
            tickDrips(p, s, now, tickNo);
            tickJunk(s, now);
            tickHornSpeed(p, s, now);
            tickTrike(p, s);
        }
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) s = state(p);
        if (s.bag != null || s.held != null || s.trike != null || s.hornSpeedUntil != 0 || !m.isReady(p, Cool.AB) || !m.isReady(p, Cool.AC)) {
            m.showActionBar(p);
        }
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s != null && s.bag != null) {
            return Component.text("좌클릭 · " + s.bag.left.label, NamedTextColor.GOLD).decorate(TextDecoration.BOLD).append(sep)
                    .append(Component.text("우클릭 · " + s.bag.right.label, NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        }
        List<Component> parts = new ArrayList<>();
        if (s != null && s.held != null) {
            if (s.ready) {
                parts.add(Component.text(s.held.label + " · 좌클릭 발사", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
            } else if (s.spraying != null) {
                parts.add(Component.text(s.held.label + " 발사 중", NamedTextColor.RED));
            } else if (s.chargeTicks > 0) {
                int total = chargeTicksOf(p, s.held);
                int filled = Math.min(10, s.chargeTicks * 10 / Math.max(1, total));
                parts.add(Component.text(s.held.label + " ", NamedTextColor.RED)
                        .append(Component.text("■".repeat(filled), NamedTextColor.RED))
                        .append(Component.text("■".repeat(10 - filled), NamedTextColor.DARK_GRAY)));
            } else {
                parts.add(Component.text(s.held.label + " · 우클릭 꾹 " + Cool.format(chargeTicksOf(p, s.held) / 20.0) + "s", NamedTextColor.WHITE));
            }
        }
        if (!m.isReady(p, Cool.AB)) parts.add(Component.text("봉투 " + Cool.format(m.get(p, Cool.AB)) + "s", NamedTextColor.GRAY));
        else if (s != null && now < s.lockUntil) parts.add(Component.text("봉투 " + Cool.format((s.lockUntil - now) / 1000.0) + "s", NamedTextColor.GRAY));
        if (s != null && s.hornSpeedUntil != 0 && now >= s.hornSpeedAt) {
            parts.add(Component.text("질주 " + Cool.format((s.hornSpeedUntil - now) / 1000.0) + "s", NamedTextColor.YELLOW));
        }
        if (s != null && s.trike != null) {
            parts.add(Component.text("세발자전거 " + Cool.format(Math.max(0, s.trike.until - now) / 1000.0) + "s", NamedTextColor.WHITE));
        } else if (!m.isReady(p, Cool.AC)) {
            parts.add(Component.text("세발자전거 " + Cool.format(m.get(p, Cool.AC)) + "s", NamedTextColor.GRAY));
        }
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(sep);
            out = out.append(parts.get(i));
        }
        return out;
    }

    private void cleanup(UUID uuid, State s) {
        Player p = Bukkit.getPlayer(uuid);
        closeBag(s);
        removeHeldModel(s);
        s.held = null;
        s.spraying = null;
        for (Junk j : s.junk) j.model.remove();
        s.junk.clear();
        for (Bottle b : s.bottles) b.model.remove();
        s.bottles.clear();
        s.flames.clear();
        s.patches.clear();
        s.drips.clear();
        if (p != null) {
            PlayerSpeed.clear(p, "terrifier_charge");
            PlayerSpeed.clear(p, "terrifier_horn");
            PlayerInventory inv = p.getInventory();
            if (isOurs(inv.getItemInOffHand())) inv.setItemInOffHand(null);
            for (int i = 0; i < inv.getSize(); i++) if (isOurs(inv.getItem(i))) inv.setItem(i, null);
        }
        s.hornSpeedUntil = 0;
        if (s.trike != null) {
            Trike t = s.trike;
            s.trike = null;
            if (t.seat.isValid()) {
                t.seat.eject();
                t.seat.remove();
            }
            t.model.remove();
        }
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) cleanup(uuid, s);
        else {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && isOurs(p.getInventory().getItemInOffHand())) p.getInventory().setItemInOffHand(null);
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isOurs);
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s == null) return;
        closeBag(s);
        removeHeldModel(s);
        s.held = null;
        s.spraying = null;
        s.chargeTicks = 0;
        PlayerSpeed.clear(p, "terrifier_charge");
        PlayerSpeed.clear(p, "terrifier_horn");
        s.hornSpeedUntil = 0;
        if (s.trike != null) breakTrike(p, s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) cleanup(en.getKey(), en.getValue());
        states.clear();
    }
}
