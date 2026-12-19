package org.ratta.minecraftCookieAbility.ability.abilities;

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
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Cow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Slow;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.WaterShot;
import org.ratta.minecraftCookieAbility.auric.AuricGear;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 91번 - 아이작 뉴턴
 *   [앉기 + F] 지점 선택 (10m) : 좌클릭 = 심기, 우클릭 · F = 취소 (F 는 0.5초 뒤부터). 들어갈 수 있는 가장 큰 나무가 미리 보임 (5종, 나만)
 *     - 5초에 걸쳐 줄기 → 잎 순서로 자람. 뼛가루를 던지면 바로 다 자람
 *     - 체력 = 내 최대 체력 400%, 최대 1분 (표시 X). 한 번 더 [앉기 + F] = 부수기. 나무가 사라지면 쿨타임 20초 (cool_ab)
 *     - 심을 때 들고 있던 무기를 잃으면 바로 사라짐
 *     - 무기로 보는 것 = 근접류 (활 · 석궁 X). 나무가 사라지면 사과 (가진 것 · 떨어진 것) 는 6초 뒤 사라짐
 *   사과 : 매초 반올림 (단계 × 0.2 × 마법의 5%) + 1 개, 열린 자리에서 4m 안에 떨어짐 (나무 속으로는 X). 단계 = 작은 나무 1 ~ 큰 나무 5
 *     - 내가 맞거나 주우면 배고픔 +2 와 던질 수 있는 사과 1개. [사과를 들고 Q] = 던지기
 *     - 적이 맞으면 8m 떠올라 2초 머문 뒤 (조금 움직일 수 있음) 살짝 더 올라갔다 내려찍힘 → 심을 때 공격력 25% (심을 때 무기의 효과, 낙하 피해 X). 찍힌 뒤 2초는 안 걸림
 *     - 띄워진 동안 이동 속도 −75% (공용 Slow)
 *   패시브 : 공중에 있는 대상에게 주는 피해 +25%
 *   나무 범위 안에서 점프를 누르고 있으면 서서히 빨라지며 떠오름 (원래 움직임은 그대로)
 */
public class Ability91_Newton implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(91, "sit F tree", "cooldown", 20.0, "COOLDOWN");
    private static final Patch.Val AIM_RANGE = Patch.of(91, "sit F tree", "aim_range", 10.0, "AIM_RANGE");
    private static final Patch.Val GROW_TICKS = Patch.ofInt(91, "sit F tree", "grow_ticks", 100, "GROW_TICKS");
    private static final Patch.Val LIFE_TICKS = Patch.ofInt(91, "sit F tree", "life_ticks", 20 * 60, "LIFE_TICKS");
    private static final Patch.Val HP_RATIO = Patch.of(91, "sit F tree", "hp_ratio", 4.0, "HP_RATIO");
    private static final Patch.Val APPLE_RADIUS = Patch.of(91, "apple", "apple_radius", 5.0, "APPLE_RADIUS");
    private static final Patch.Val APPLE_EVERY = Patch.ofInt(91, "apple", "apple_every", 20, "APPLE_EVERY");
    private static final Patch.Val APPLE_PER_STAGE = Patch.of(91, "apple", "apple_per_stage", 0.2, "APPLE_PER_STAGE");
    private static final Patch.Val APPLE_PER_AP = Patch.of(91, "apple", "apple_per_ap", 0.05, "APPLE_PER_AP");
    private static final Patch.Val APPLE_SPREAD = Patch.of(91, "apple", "apple_spread", 4.0, "APPLE_SPREAD");
    private static final Patch.Val APPLE_EXPIRE_MS = Patch.ofInt(91, "apple", "apple_expire_ms", 6000, "APPLE_EXPIRE_MS");
    private static final Patch.Val FEED = Patch.ofInt(91, "apple", "feed", 2, "FEED");
    private static final Patch.Val THROW_SPEED = Patch.of(91, "Q apple throw", "throw_speed", 1.2, "던진 사과 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val LIFT_HEIGHT = Patch.of(91, "Q apple throw", "lift_height", 8.0, "LIFT_HEIGHT");
    private static final Patch.Val LIFT_MAX = Patch.ofInt(91, "Q apple throw", "lift_max", 30, "LIFT_MAX");
    private static final Patch.Val HOLD_TICKS = Patch.ofInt(91, "Q apple throw", "hold_ticks", 40, "HOLD_TICKS");
    private static final Patch.Val HOLD_DRIFT = Patch.of(91, "Q apple throw", "hold_drift", 1.5, "떠 있는 동안 움직일 수 있는 거리 — 임의로 정한 값");
    private static final Patch.Val SLAM_SPEED = Patch.of(91, "Q apple throw", "slam_speed", 2.5, "내려찍히는 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val SLAM_RATIO = Patch.of(91, "Q apple throw", "slam_ratio", 0.25, "SLAM_RATIO");
    private static final Patch.Val LIFT_SLOW = Patch.of(91, "Q apple throw", "lift_slow", 0.25, "LIFT_SLOW");
    private static final Patch.Val IMMUNE_MS = Patch.ofInt(91, "Q apple throw", "immune_ms", 2000, "IMMUNE_MS");
    private static final Patch.Val AIR_BONUS = Patch.of(91, "passive", "air_bonus", 1.25, "AIR_BONUS");
    private static final Patch.Val AXE_TREE_MULT = Patch.of(91, "passive", "axe_tree_mult", 2.3, "나무를 도끼로 = 피해 230% (130% 추가) — 2026-12-09 사용자");
    private static final Patch.Val RISE_AMP = Patch.ofInt(91, "passive", "rise_amp", 5, "점프 상승 (공중 부양 6 = 초속 약 6m 까지 서서히) — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final long CANCEL_F_MS = 500;
    private static final int APPLE_GROW = 30;                // 사과가 자라는 시간 1.5초 — 임의로 정한 값
    private static final int APPLE_GROUND = 200;             // 떨어진 사과가 남는 시간 10초 — 임의로 정한 값
    private static final double APPLE_GRAVITY = 0.04;
    private static final int WIND_TICKS = 6, SLAM_MAX = 60;
    private static final String TREE_TAG = "newton_tree", SLOW_SOURCE = "newton_lift";

    /** 나무 종류 : 줄기 · 잎 블록, 줄기 굵기 · 높이, 잎 반지름, 범위 배율 (모양 · 배율은 임의로 정함) */
    private record Kind(String name, Material log, Material leaf, int width, int height, int radius, double scale, List<int[]> logs, List<int[]> leaves,
                        List<int[]> under) {}

    private static final List<Kind> KINDS = List.of(          // 큰 것부터
            kind("거대한 짙은 참나무", Material.DARK_OAK_LOG, Material.DARK_OAK_LEAVES, 2, 13, 5, 2.0),
            kind("큰 참나무", Material.OAK_LOG, Material.OAK_LEAVES, 1, 9, 4, 1.6),
            kind("벚나무", Material.CHERRY_LOG, Material.CHERRY_LEAVES, 1, 7, 3, 1.3),
            kind("자작나무", Material.BIRCH_LOG, Material.BIRCH_LEAVES, 1, 5, 2, 1.15),
            kind("어린 참나무", Material.OAK_LOG, Material.OAK_LEAVES, 1, 3, 1, 1.0));

    /** 줄기 + 줄기 꼭대기를 감싸는 납작한 공 모양 잎 (결정된 모양 : 미리보기와 같음) */
    private static Kind kind(String name, Material log, Material leaf, int width, int height, int radius, double scale) {
        List<int[]> logs = new ArrayList<>(), leaves = new ArrayList<>();
        Set<Long> used = new HashSet<>();
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++)
                for (int z = 0; z < width; z++) {
                    logs.add(new int[]{x, y, z});
                    used.add(key(x, y, z));
                }
        double c = (width - 1) / 2.0;
        double cy = height - Math.max(1, radius * 0.35);
        double ry = Math.max(1.2, radius * 0.75);
        for (int y = 1; y <= height + radius; y++)
            for (int x = -radius; x < width + radius; x++)
                for (int z = -radius; z < width + radius; z++) {
                    double dx = (x - c) / (radius + c + 0.3), dy = (y - cy) / ry, dz = (z - c) / (radius + c + 0.3);
                    double d = dx * dx + dy * dy + dz * dz;
                    if (d > 1 || d > 0.82 && (x * 7 + y * 13 + z * 5 & 3) == 0) continue;      // 가장자리는 들쭉날쭉
                    if (used.add(key(x, y, z))) leaves.add(new int[]{x, y, z});
                }
        leaves.sort(Comparator.comparingInt(a -> a[1]));
        List<int[]> under = new ArrayList<>();             // 아래로 나무 블록이 없는 잎 = 사과가 열리는 자리
        for (int[] o : leaves) {
            boolean free = true;
            for (int y = 0; y < o[1] && free; y++) free = !used.contains(key(o[0], y, o[2]));
            if (free) under.add(o);
        }
        return new Kind(name, log, leaf, width, height, radius, scale, logs, leaves, under);
    }

    private static long key(int x, int y, int z) {
        return (x + 64L) << 16 | (y + 64L) << 8 | (z + 64L);
    }

    private static final class Tree {
        UUID owner;
        Kind kind;
        World world;
        int x, y, z;
        Cow core;                       // 체력 (안 보이는 몸). 무기 · 능력 피해를 그대로 받음
        Location coreAt;
        double atk;
        ItemStack weapon;               // null = 무기 없이 심음 (잃을 무기 없음)
        final Map<Block, BlockData> placed = new LinkedHashMap<>();
        int grown;                      // 자란 블록 수
        double progress;
        int age, appleClock;

        Location center() {
            return new Location(world, x + kind.width() / 2.0, y, z + kind.width() / 2.0);
        }

        boolean done() {
            return grown >= kind.logs().size() + kind.leaves().size();
        }

        double range() {
            return APPLE_RADIUS.d() * kind.scale();
        }
    }

    private static final class Apple {
        WaterShot water;
        UUID owner;
        Location pos;
        Vector vel;
        ItemDisplay display;
        double atk;
        ItemStack weapon;
        boolean thrown, landed;
        int age, ground;
    }

    private static final class Lift {
        LivingEntity target;
        UUID owner;
        Location anchor;
        double topY, atk;
        ItemStack weapon;
        int phase, tick;                // 0 오름 · 1 머묾 · 2 살짝 더 오름 · 3 찍힘
    }

    private static final class State {
        boolean aiming;
        long aimStart;
        Kind kind;                      // 지금 자리에 들어가는 가장 큰 나무
        Block at;
        Kind shown;
        final List<BlockDisplay> preview = new ArrayList<>();
        Tree tree;
        double atk;                     // 마지막 나무를 심을 때의 공격력 · 무기 (던진 사과)
        ItemStack weapon;
        boolean rising;
        long expireAt;                  // 나무가 사라진 뒤 사과가 없어지는 시각 (0 = 없음)
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey appleKey, liftKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<Block, Tree> reserved = new HashMap<>();
    private final List<Apple> apples = new ArrayList<>();
    private final Map<UUID, Lift> lifts = new HashMap<>();
    private final Map<UUID, Long> immune = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability91_Newton(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.appleKey = new NamespacedKey(plugin, "newton_apple");
        this.liftKey = new NamespacedKey(plugin, "newton_lift");
        Slow.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 91;
    }

    @Override
    public String name() {
        return "아이작 뉴턴";
    }

    private State state(UUID id) {
        return states.computeIfAbsent(id, k -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p.getUniqueId());
        if (s.aiming) {
            if (System.currentTimeMillis() - s.aimStart >= CANCEL_F_MS) endAim(s);
            manager.showActionBar(p);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (s.tree != null) {
            endTree(s.tree);
            return true;
        }
        if (!manager.isReady(p, Cool.AB)) {
            manager.coolSound(p);
            return true;
        }
        s.aiming = true;
        s.aimStart = System.currentTimeMillis();
        manager.showActionBar(p);
        return true;
    }

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.aiming) return false;
        endAim(s);
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.aiming) return false;
        aim(p, s);                                          // 누른 순간 자리로 다시 확인
        if (s.kind == null) {
            manager.flashError(p, "설치실패!");
            return true;
        }
        Kind kind = s.kind;
        Block at = s.at;
        endAim(s);
        plant(p, s, kind, at);
        manager.showActionBar(p);
        return true;
    }

    // =========================================================================
    // 지점 선택
    // =========================================================================

    private void aim(Player p, State s) {
        s.at = spot(p);
        s.kind = null;
        if (s.at == null) return;
        for (Kind k : KINDS) {
            if (fits(s.at, k)) {
                s.kind = k;
                return;
            }
        }
    }

    /** 바라보는 곳 (10m) 의 바닥 바로 윗칸 */
    private static Block spot(Player p) {
        Location eye = p.getEyeLocation();
        RayTraceResult hit = eye.getWorld().rayTraceBlocks(eye, eye.getDirection(), AIM_RANGE.d(), FluidCollisionMode.NEVER, true);
        Location from;
        if (hit == null) from = eye.clone().add(eye.getDirection().multiply(AIM_RANGE.d()));
        else {
            BlockFace f = hit.getHitBlockFace() == null ? BlockFace.UP : hit.getHitBlockFace();
            from = hit.getHitPosition().toLocation(eye.getWorld()).add(f.getDirection().multiply(0.1));
        }
        Location ground = AbilityUtil.groundBelow(from, AIM_RANGE.d());
        if (ground == null) return null;
        return ground.getWorld().getBlockAt(ground.getBlockX(), (int) Math.ceil(ground.getY() - 1e-3), ground.getBlockZ());
    }

    private boolean fits(Block at, Kind k) {
        World w = at.getWorld();
        if (at.getY() < w.getMinHeight() + 1 || at.getY() + k.height() + k.radius() >= w.getMaxHeight()) return false;
        for (int[] o : k.logs()) {
            if (!free(at.getRelative(o[0], o[1], o[2]))) return false;
            if (o[1] == 0 && at.getRelative(o[0], -1, o[2]).isPassable()) return false;      // 줄기 아래는 바닥
        }
        for (int[] o : k.leaves()) if (!free(at.getRelative(o[0], o[1], o[2]))) return false;
        return true;
    }

    private boolean free(Block b) {
        return !reserved.containsKey(b) && (b.isEmpty() || b.isReplaceable() && !b.isLiquid());
    }

    private void tickAim(Player p, State s) {
        aim(p, s);
        if (s.kind == null) {
            clearPreview(s);
        } else {
            Location base = s.at.getLocation();
            if (s.shown != s.kind || s.preview.isEmpty() || s.preview.get(0).getWorld() != base.getWorld()) {
                clearPreview(s);
                s.shown = s.kind;
                rows(s.kind.logs(), base, s.kind.log().createBlockData(), p, s.preview);
                rows(s.kind.leaves(), base, Material.LIME_STAINED_GLASS.createBlockData(), p, s.preview);
            } else if (!s.preview.get(0).getLocation().toVector().equals(base.toVector())) {
                for (BlockDisplay d : s.preview) d.teleport(base);
            }
        }
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 미리보기 : x 방향으로 이어진 칸은 디스플레이 하나로 늘려서 (개수 줄이기) */
    private void rows(List<int[]> cells, Location base, BlockData data, Player viewer, List<BlockDisplay> out) {
        Set<Long> set = new HashSet<>();
        for (int[] c : cells) set.add(key(c[0], c[1], c[2]));
        for (int[] c : cells) {
            if (set.contains(key(c[0] - 1, c[1], c[2]))) continue;
            int n = 1;
            while (set.contains(key(c[0] + n, c[1], c[2]))) n++;
            int len = n;
            BlockDisplay d = base.getWorld().spawn(base, BlockDisplay.class, b -> {
                b.setVisibleByDefault(false);
                b.setPersistent(false);
                b.setBlock(data);
                b.setTeleportDuration(1);
                b.setTransformation(new Transformation(new Vector3f(c[0] + 0.03f, c[1] + 0.03f, c[2] + 0.03f), new Quaternionf(),
                        new Vector3f(len - 0.06f, 0.94f, 0.94f), new Quaternionf()));
            });
            viewer.showEntity(plugin, d);
            out.add(d);
        }
    }

    private static void clearPreview(State s) {
        for (BlockDisplay d : s.preview) d.remove();
        s.preview.clear();
        s.shown = null;
    }

    private static void endAim(State s) {
        s.aiming = false;
        clearPreview(s);
    }

    // =========================================================================
    // 나무
    // =========================================================================

    private void plant(Player p, State s, Kind kind, Block at) {
        Tree t = new Tree();
        t.owner = p.getUniqueId();
        t.kind = kind;
        t.world = at.getWorld();
        t.x = at.getX();
        t.y = at.getY();
        t.z = at.getZ();
        t.atk = StatBridge.getAttackDamage(p);
        ItemStack hand = AbilityUtil.mainHand(p);
        t.weapon = melee(hand) ? hand.clone() : null;      // 근접류만 (뼛가루 · 음식 · 활 X)
        s.atk = t.atk;
        s.weapon = t.weapon;
        s.tree = t;
        s.expireAt = 0;
        for (int[] o : kind.logs()) reserved.put(at.getRelative(o[0], o[1], o[2]), t);
        for (int[] o : kind.leaves()) reserved.put(at.getRelative(o[0], o[1], o[2]), t);

        AttributeInstance mh = p.getAttribute(Attribute.MAX_HEALTH);
        double hp = Math.min(1024, (mh == null ? 20 : mh.getValue()) * HP_RATIO.d());
        t.coreAt = t.center();
        double size = (kind.width() + 0.12) / 0.9;          // 줄기보다 아주 조금 굵게 → 줄기를 때리면 맞음
        t.core = t.world.spawn(t.coreAt, Cow.class, c -> {
            c.setPersistent(false);
            c.setRemoveWhenFarAway(false);
            c.setAdult();
            c.setAI(false);
            c.setGravity(false);
            c.setSilent(true);
            c.setInvisible(true);
            c.setCollidable(false);
            c.addScoreboardTag(TREE_TAG);
            c.customName(Component.text("뉴턴의 나무"));
            set(c, Attribute.SCALE, size);
            set(c, Attribute.MAX_HEALTH, hp);
            c.setHealth(Math.min(hp, c.getAttribute(Attribute.MAX_HEALTH).getValue()));
        });
        t.world.playSound(t.coreAt, Sound.BLOCK_GRASS_PLACE, 1.5f, 0.7f);
    }

    private static boolean melee(ItemStack it) {
        return it != null && it.getType() != Material.BOW && it.getType() != Material.CROSSBOW
                && (WingFlight.weapon(it) || AuricGear.isSeriesWeapon(it));
    }

    private static void set(LivingEntity e, Attribute a, double v) {
        AttributeInstance i = e.getAttribute(a);
        if (i != null) i.setBaseValue(v);
    }

    private void tickTree(Player p, State s, Tree t) {
        t.age++;
        if (t.age > LIFE_TICKS.i() || !t.core.isValid() || t.core.isDead() || !hasWeapon(p, t.weapon)) {
            endTree(t);
            return;
        }
        Location cl = t.core.getLocation();
        if (cl.getWorld() != t.world || cl.distanceSquared(t.coreAt) > 0.0025) t.core.teleport(t.coreAt);

        if (!t.done()) {
            int total = t.kind.logs().size() + t.kind.leaves().size();
            t.progress += total / (double) GROW_TICKS.i();
            if (boneMeal(t)) t.progress = total;
            while (t.grown < total && t.grown < t.progress) growOne(t);
            if (t.done()) {
                t.world.playSound(t.coreAt, Sound.BLOCK_AZALEA_LEAVES_PLACE, 1.5f, 0.8f);
            }
        } else if (++t.appleClock >= APPLE_EVERY.i()) {
            t.appleClock = 0;
            int stage = KINDS.size() - KINDS.indexOf(t.kind);
            long n = Math.round(stage * APPLE_PER_STAGE.d() * StatBridge.getMagic(p) * APPLE_PER_AP.d()) + 1;
            for (int i = 0; i < n; i++) growApple(t);
        }
        rise(p, s, t);
    }

    private void growOne(Tree t) {
        int i = t.grown++;
        boolean log = i < t.kind.logs().size();
        int[] o = log ? t.kind.logs().get(i) : t.kind.leaves().get(i - t.kind.logs().size());
        Block b = t.world.getBlockAt(t.x + o[0], t.y + o[1], t.z + o[2]);
        if (!b.isEmpty() && (!b.isReplaceable() || b.isLiquid())) return;      // 자라는 사이 누가 놓은 블록은 그대로
        t.placed.put(b, b.getBlockData());
        BlockData data = (log ? t.kind.log() : t.kind.leaf()).createBlockData();
        if (data instanceof Leaves l) {
            l.setPersistent(true);
            l.setDistance(1);
        }
        b.setBlockData(data, false);
        if (log) {                                          // 줄기에 끼지 않게 밀어냄
            Location c = t.center();
            for (Entity e : t.world.getNearbyEntities(BoundingBox.of(b))) {
                if (!(e instanceof LivingEntity) || e == t.core) continue;
                Vector out = e.getLocation().toVector().subtract(c.toVector()).setY(0);
                if (out.lengthSquared() < 1e-4) out = new Vector(1, 0, 0);
                Location to = e.getLocation();
                out.normalize().multiply(t.kind.width() * 0.75 + e.getWidth() / 2 + 0.1);
                to.setX(c.getX() + out.getX());
                to.setZ(c.getZ() + out.getZ());
                e.teleport(to);
            }
        }
        if (i % 4 == 0) {
            t.world.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 4, 0.3, 0.3, 0.3, 0, data);
            t.world.playSound(b.getLocation(), log ? Sound.BLOCK_WOOD_PLACE : Sound.BLOCK_GRASS_PLACE, 0.5f, 1.0f);
        }
    }

    /** 나무 둘레에 던져진 뼛가루 하나 쓰기 */
    private boolean boneMeal(Tree t) {
        Location c = t.center().add(0, 1, 0);
        double r = t.kind.width() / 2.0 + 1.5;
        for (Entity e : t.world.getNearbyEntities(c, r, 2.5, r)) {
            if (!(e instanceof Item it) || it.getItemStack().getType() != Material.BONE_MEAL) continue;
            ItemStack st = it.getItemStack();
            if (st.getAmount() <= 1) it.remove();
            else {
                st.setAmount(st.getAmount() - 1);
                it.setItemStack(st);
            }
            t.world.spawnParticle(Particle.HAPPY_VILLAGER, c, 40, 1.5, 2, 1.5, 0);
            t.world.playSound(c, Sound.ITEM_BONE_MEAL_USE, 1.5f, 1.0f);
            return true;
        }
        return false;
    }

    /** 심을 때의 무기를 아직 가지고 있는지 (내구도 · 스택 숫자 · 장전 변화는 무시) */
    private static boolean hasWeapon(Player p, ItemStack weapon) {
        if (weapon == null) return true;
        if (p.isDead()) return false;
        if (same(p.getItemOnCursor(), weapon)) return true;
        ItemStack stance = AbilityUtil.stanceWeapon(p);
        if (same(stance, weapon)) return true;
        for (ItemStack it : p.getInventory().getContents()) if (same(it, weapon)) return true;
        return false;
    }

    private static boolean same(ItemStack a, ItemStack b) {
        return a != null && a.getType() == b.getType() && plain(a).isSimilar(plain(b));
    }

    private static ItemStack plain(ItemStack it) {
        ItemStack c = it.clone();
        c.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.DAMAGE);
        c.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.CUSTOM_MODEL_DATA);
        c.unsetData(io.papermc.paper.datacomponent.DataComponentTypes.CHARGED_PROJECTILES);
        return c;
    }

    /** 나무 없애기 + 쿨타임 */
    private void endTree(Tree t) {
        Player p = plugin.getServer().getPlayer(t.owner);
        removeTree(t);
        if (p != null) {
            plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    private void removeTree(Tree t) {
        State s = states.get(t.owner);
        if (s != null && s.tree == t) {
            s.tree = null;
            s.expireAt = System.currentTimeMillis() + APPLE_EXPIRE_MS.l();
        }
        if (t.core != null) t.core.remove();
        int n = 0;
        for (Map.Entry<Block, BlockData> en : t.placed.entrySet()) {
            Block b = en.getKey();
            Material m = b.getType();
            if (m != t.kind.log() && m != t.kind.leaf()) continue;
            if (n++ % 6 == 0) t.world.spawnParticle(Particle.BLOCK, b.getLocation().add(0.5, 0.5, 0.5), 5, 0.3, 0.3, 0.3, 0, b.getBlockData());
            b.setBlockData(en.getValue(), false);
        }
        t.placed.clear();
        reserved.values().removeIf(x -> x == t);
        t.world.playSound(t.coreAt, Sound.BLOCK_WOOD_BREAK, 2.0f, 0.6f);
        t.world.playSound(t.coreAt, Sound.BLOCK_GRASS_BREAK, 2.0f, 0.7f);
    }

    /** 범위 안에서 점프 꾹 : 공중 부양 효과로 (위 속도가 서서히 붙고 떼면 서서히 줄어듦, 옆 속도는 그대로) */
    private void rise(Player p, State s, Tree t) {
        Location c = t.center(), l = p.getLocation();
        boolean in = l.getWorld() == t.world && l.getY() > t.y - 3 && l.getY() < t.y + t.kind.height() + t.kind.radius() + 5
                && Math.hypot(l.getX() - c.getX(), l.getZ() - c.getZ()) <= t.range();
        if (in && p.getCurrentInput().isJump() && !p.isFlying()) {
            PotionEffect now = p.getPotionEffect(PotionEffectType.LEVITATION);
            if (now == null || now.getDuration() < 6) p.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 10, RISE_AMP.i(), false, false, false));
            p.setFallDistance(0);
            s.rising = true;
        } else stopRise(p, s);
    }

    private static void stopRise(Player p, State s) {
        if (!s.rising) return;
        s.rising = false;
        PotionEffect e = p.getPotionEffect(PotionEffectType.LEVITATION);
        if (e != null && e.getAmplifier() == RISE_AMP.i() && e.getDuration() <= 10) p.removePotionEffect(PotionEffectType.LEVITATION);
    }

    // =========================================================================
    // 사과
    // =========================================================================

    private ItemDisplay appleDisplay(Location at, float size) {
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(new ItemStack(Material.APPLE));
            d.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(size), new Quaternionf()));
        });
    }

    /** 사과의 유통기한 : 가진 것 · 떨어진 것 모두 없앰 */
    private void expireApples(Player p) {
        boolean any = false;
        for (ItemStack it : p.getInventory().getContents()) {
            if (!isApple(it)) continue;
            it.setAmount(0);
            any = true;
        }
        if (isApple(p.getItemOnCursor())) p.setItemOnCursor(null);
        for (Apple ap : new ArrayList<>(apples)) if (!ap.thrown && ap.owner.equals(p.getUniqueId())) dropApple(ap);
        if (any) p.playSound(p.getLocation(), Sound.BLOCK_COMPOSTER_FILL, 0.8f, 0.7f);
    }

    /** 나갔다 온 사이 · 서버가 꺼진 사이에 나무가 사라진 사과 */
    @EventHandler
    public void onJoin(org.bukkit.event.player.PlayerJoinEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s == null || s.tree == null) expireApples(event.getPlayer());
    }

    /** 떨어지는 길에 나무 블록이 없는지 */
    private boolean clearPath(Location from, Vector vel) {
        Vector at = from.toVector(), v = vel.clone();
        for (int i = 0; i < 60; i++) {
            for (double k = 0; k < 1; k += 0.5) {
                Vector m = at.clone().add(v.clone().multiply(k));
                if (reserved.containsKey(from.getWorld().getBlockAt(m.getBlockX(), m.getBlockY(), m.getBlockZ()))) return false;
            }
            at.add(v);
            v.setY(v.getY() - APPLE_GRAVITY);
        }
        return true;
    }

    /** 잎 아래에 사과 하나 → 다 자라면 그 아래 4m 안으로 떨어짐 (나무 속으로는 X) */
    private void growApple(Tree t) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Location from = null;
        for (int i = 0; i < 40 && from == null; i++) {
            int[] o = t.kind.under().get(r.nextInt(t.kind.under().size()));
            Block b = t.world.getBlockAt(t.x + o[0], t.y + o[1], t.z + o[2]);
            if (b.getType() == t.kind.leaf() && b.getRelative(BlockFace.DOWN).isPassable()) from = b.getLocation().add(0.5, -0.3, 0.5);
        }
        if (from == null) return;
        Apple ap = new Apple();
        ap.owner = t.owner;
        ap.pos = from;
        ap.atk = t.atk;
        ap.weapon = t.weapon;
        double fall = Math.sqrt(2 * Math.max(0.5, from.getY() - t.y) / APPLE_GRAVITY);      // 바닥까지 걸리는 틱
        ap.vel = new Vector();
        for (int i = 0; i < 12; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = Math.sqrt(r.nextDouble()) * APPLE_SPREAD.d();
            Vector v = new Vector(Math.cos(a) * d / fall, 0, Math.sin(a) * d / fall);
            if (!clearPath(from, v)) continue;
            ap.vel = v;
            break;                                          // 못 찾으면 바로 아래로
        }
        ap.water = new WaterShot(from.getY() - t.world.getMinHeight() + APPLE_SPREAD.d() + 12);
        ap.age = -APPLE_GROW;
        ap.display = appleDisplay(from, 0.05f);
        apples.add(ap);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!ap.display.isValid()) return;
            ap.display.setInterpolationDelay(0);
            ap.display.setInterpolationDuration(APPLE_GROW - 4);
            ap.display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.6f), new Quaternionf()));
        }, 2L);
    }

    private void tickApple(Apple ap) {
        Player owner = plugin.getServer().getPlayer(ap.owner);
        if (owner == null) {
            dropApple(ap);
            return;
        }
        World w = ap.pos.getWorld();
        if (++ap.age <= 0) return;                          // 매달려 자라는 중
        if (ap.landed) {
            if (++ap.ground > APPLE_GROUND) dropApple(ap);
            else if (owner.getWorld() == w && !owner.isDead() && AbilityUtil.distanceToBody(ap.pos.toVector(), owner) < 0.8) eat(owner, ap);
            return;
        }
        Vector move = ap.vel.clone().multiply(ap.water.speed());
        double len = move.length();
        if (len > 1e-6) {
            Vector dir = ap.vel.clone().normalize();
            RayTraceResult block = w.rayTraceBlocks(ap.pos, dir, len, FluidCollisionMode.NEVER, true);
            double reach = block == null ? len : block.getHitPosition().distance(ap.pos.toVector());
            RayTraceResult hit = w.rayTraceEntities(ap.pos, dir, Math.max(reach, 0.01), 0.3,
                    e -> e == owner ? !ap.thrown && !owner.isDead() && owner.getGameMode() != GameMode.SPECTATOR : enemy(owner, e));
            Vector next = hit != null ? hit.getHitPosition() : block != null ? block.getHitPosition() : ap.pos.toVector().add(move);
            if (!ap.water.advance(w, ap.pos.toVector(), next)) {
                dropApple(ap);
                return;
            }
            if (hit != null && hit.getHitEntity() instanceof LivingEntity le) {
                if (le == owner) eat(owner, ap);
                else {
                    lift(le, ap);
                    dropApple(ap);
                }
                return;
            }
            if (block != null) {
                if (ap.thrown) {
                    dropApple(ap);
                    return;
                }
                ap.pos = block.getHitPosition().toLocation(w);
                if (block.getHitBlockFace() == BlockFace.UP) {
                    ap.pos.add(0, 0.25, 0);
                    ap.landed = true;
                    w.playSound(ap.pos, Sound.BLOCK_WOOD_HIT, 0.6f, 1.6f);
                } else {                                    // 벽에 부딪힘 → 그 자리에서 아래로
                    if (block.getHitBlockFace() != null) ap.pos.add(block.getHitBlockFace().getDirection().multiply(0.1));
                    ap.vel = new Vector(0, Math.min(0, ap.vel.getY()), 0);
                }
                ap.display.teleport(ap.pos);
                return;
            }
        }
        ap.pos.add(move);
        ap.vel.setY(ap.vel.getY() - APPLE_GRAVITY);
        ap.display.teleport(ap.pos);
        if (ap.age > 200 || ap.pos.getY() < w.getMinHeight()) dropApple(ap);
    }

    private void dropApple(Apple ap) {
        apples.remove(ap);
        ap.display.remove();
        ap.pos.getWorld().spawnParticle(Particle.ITEM, ap.pos, 8, 0.1, 0.1, 0.1, 0.05, new ItemStack(Material.APPLE));
    }

    /** 내가 맞거나 주움 : 배고픔 +2 와 던질 수 있는 사과 */
    private void eat(Player p, Apple ap) {
        dropApple(ap);
        p.setFoodLevel(Math.min(20, p.getFoodLevel() + FEED.i()));
        ItemStack it = new ItemStack(Material.APPLE);
        it.editMeta(m -> {
            m.itemName(Component.text("뉴턴의 사과", NamedTextColor.RED));
            m.lore(List.of(Component.text("Q - 던지기", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false)));
            m.getPersistentDataContainer().set(appleKey, PersistentDataType.BYTE, (byte) 1);
        });
        for (ItemStack rest : p.getInventory().addItem(it).values()) fresh(p.getWorld().dropItem(p.getLocation(), rest));
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EAT, 0.8f, 1.2f);
    }

    /** 바닥에 떨어진 사과 아이템은 6초 뒤 사라짐 */
    private static void fresh(Item it) {
        it.setTicksLived(6000 - (int) (APPLE_EXPIRE_MS.l() / 50));
    }

    private boolean isApple(ItemStack it) {
        return it != null && it.getType() == Material.APPLE && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(appleKey, PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    /** 사과를 들고 Q = 던지기 (인벤토리 창에서 버리는 건 그대로) */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (plugin.getAbilityManager().getAbility(p) != this || !isApple(event.getItemDrop().getItemStack())) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= 100) {
            fresh(event.getItemDrop());
            return;
        }
        event.setCancelled(true);                           // 아이템은 손으로 돌아옴 → 다음 틱에 하나만 씀
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!p.isOnline() || p.isDead() || AbilityUtil.isSilenced(p)) return;
            ItemStack hand = p.getInventory().getItemInMainHand();
            if (!isApple(hand)) {
                for (ItemStack it : p.getInventory().getStorageContents()) if (isApple(it)) hand = it;
                if (!isApple(hand)) return;
            }
            hand.setAmount(hand.getAmount() - 1);
            State s = state(p.getUniqueId());
            Location eye = p.getEyeLocation().add(0, -0.1, 0);
            Vector aim = eye.getDirection();
            throwApple(p, s, eye, aim);
            // 다중 발사 (나무를 심을 때 든 무기 기준) : 양옆으로 2개 더
            if (s.weapon != null && s.weapon.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.MULTISHOT) > 0)
                for (Vector d : AbilityUtil.multiDirs(aim)) throwApple(p, s, eye, d);
            p.swingMainHand();
            p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.8f, 0.9f);
        });
    }

    private void throwApple(Player p, State s, Location eye, Vector aim) {
        {
            Apple ap = new Apple();
            ap.owner = p.getUniqueId();
            ap.thrown = true;
            ap.pos = eye.clone();
            ap.vel = aim.clone().multiply(THROW_SPEED.d());
            ap.water = new WaterShot(200 * (THROW_SPEED.d() + APPLE_GRAVITY * 100));
            ap.pos.setYaw(0);
            ap.pos.setPitch(0);
            ap.weapon = s.weapon;
            ap.atk = s.atk > 0 ? s.atk : StatBridge.getAttackDamage(p);
            ap.display = appleDisplay(ap.pos, 0.6f);
            apples.add(ap);
        }
    }

    // =========================================================================
    // 띄우기 → 내려찍기
    // =========================================================================

    private static boolean enemy(Player owner, Entity e) {
        return AbilityUtil.canHit(owner, e) && !e.getScoreboardTags().contains(TREE_TAG);
    }

    private void lift(LivingEntity e, Apple ap) {
        World w = e.getWorld();
        w.playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 1.4f);
        if (lifts.containsKey(e.getUniqueId()) || immune.getOrDefault(e.getUniqueId(), 0L) > System.currentTimeMillis()
                || AbilityUtil.isCcImmune(e) || Cc.blocked(e, Cc.Type.LAUNCH)) return;
        Lift l = new Lift();
        l.target = e;
        l.owner = ap.owner;
        l.anchor = e.getLocation();
        l.topY = l.anchor.getY() + LIFT_HEIGHT.d();
        l.atk = ap.atk * ap.water.damage();
        l.weapon = ap.weapon;
        e.leaveVehicle();
        AttributeInstance g = e.getAttribute(Attribute.GRAVITY);
        if (g != null) {
            g.removeModifier(liftKey);
            g.addTransientModifier(new AttributeModifier(liftKey, -1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        lifts.put(e.getUniqueId(), l);
        Slow.apply(e, SLOW_SOURCE, LIFT_SLOW.d(), 10_000);
        w.spawnParticle(Particle.DUST, e.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0, new Particle.DustOptions(Color.fromRGB(0xE03030), 1.4f));
    }

    private void unlift(LivingEntity e) {
        AttributeInstance g = e.getAttribute(Attribute.GRAVITY);
        if (g != null) g.removeModifier(liftKey);
        Slow.clear(e, SLOW_SOURCE);
    }

    private void tickLift(Lift l) {
        LivingEntity e = l.target;
        if (!e.isValid() || e.isDead() || e.getWorld() != l.anchor.getWorld()) {
            lifts.remove(e.getUniqueId());
            unlift(e);
            return;
        }
        l.tick++;
        e.setFallDistance(0);
        double y = e.getLocation().getY(), gap = l.topY - y;
        Vector v = e.getVelocity();
        switch (l.phase) {
            case 0 -> {                                     // 8m 까지 (막히면 그 높이에서)
                if (gap < 0.4 || l.tick >= LIFT_MAX.i()) {
                    l.topY = Math.min(l.topY, y);
                    next(l, 1);
                    e.setVelocity(new Vector(0, 0, 0));
                } else e.setVelocity(new Vector(0, Math.min(0.9, gap * 0.25 + 0.05), 0));
            }
            case 1 -> {                                     // 2초 머묾 : 높이만 고정, 옆으로는 조금
                double dx = l.anchor.getX() - e.getLocation().getX(), dz = l.anchor.getZ() - e.getLocation().getZ();
                boolean far = Math.hypot(dx, dz) > HOLD_DRIFT.d();
                if (far || Math.abs(gap) > 0.25)
                    e.setVelocity(new Vector(far ? dx * 0.1 : v.getX(), Math.max(-0.3, Math.min(0.3, gap * 0.3)), far ? dz * 0.1 : v.getZ()));
                if (l.tick % 4 == 0) e.getWorld().spawnParticle(Particle.END_ROD, e.getLocation(), 1, 0.3, 0.1, 0.3, 0.01);
                if (l.tick >= HOLD_TICKS.i()) next(l, 2);
            }
            case 2 -> {                                     // 살짝 더
                e.setVelocity(new Vector(0, 0.25, 0));
                if (l.tick >= WIND_TICKS) {
                    next(l, 3);
                    unlift(e);
                    e.getWorld().playSound(e.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.6f);
                }
            }
            default -> {
                boolean ground = l.tick > 2 && (e.isOnGround() || e.getWorld().hasCollisionsIn(e.getBoundingBox().shift(0, -0.3, 0).expand(-0.05, 0, -0.05)));
                if (ground || e.isInWater() || l.tick >= SLAM_MAX) slam(l, ground);
                else e.setVelocity(new Vector(0, -SLAM_SPEED.d(), 0));
            }
        }
    }

    private static void next(Lift l, int phase) {
        l.phase = phase;
        l.tick = 0;
    }

    private void slam(Lift l, boolean ground) {
        LivingEntity e = l.target;
        lifts.remove(e.getUniqueId());
        immune.put(e.getUniqueId(), System.currentTimeMillis() + IMMUNE_MS.l());
        Player owner = plugin.getServer().getPlayer(l.owner);
        World w = e.getWorld();
        if (ground) {
            w.spawnParticle(Particle.BLOCK, e.getLocation().add(0, 0.1, 0), 40, 0.8, 0.1, 0.8, 0,
                    e.getLocation().add(0, -0.5, 0).getBlock().getBlockData());
            w.playSound(e.getLocation(), Sound.ITEM_MACE_SMASH_GROUND, 1.2f, 1.0f);
        }
        if (owner == null) return;
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, l.atk * SLAM_RATIO.d(), owner, l.weapon);
    }

    /** 패시브 : 공중에 있는 대상에게 주는 피해 +25% (무기 · 투사체 · 기술) */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onHitAir(EntityDamageByEntityEvent event) {
        Entity src = event.getDamager();
        if (src instanceof Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        if (!(src instanceof Player p) || !(event.getEntity() instanceof LivingEntity le) || le == p) return;
        if (plugin.getAbilityManager().getAbility(p) != this || !AbilityUtil.isAirborne(le)) return;
        event.setDamage(event.getDamage() * AIR_BONUS.d());
    }

    /** 떠 있는 동안 · 찍힌 직후의 바닐라 낙하 피해 X, 나무 몸은 다른 사람의 공격만 받음 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity e = event.getEntity();
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                && (lifts.containsKey(e.getUniqueId()) || immune.getOrDefault(e.getUniqueId(), 0L) > System.currentTimeMillis())) {
            event.setCancelled(true);
            return;
        }
        if (!e.getScoreboardTags().contains(TREE_TAG)) return;
        Tree t = treeOf(e);
        Entity src = event instanceof EntityDamageByEntityEvent be ? be.getDamager() : null;
        if (src instanceof Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        if (t == null || src == null || src.getUniqueId().equals(t.owner)) {
            event.setCancelled(true);
            return;
        }
        // 도끼로 때리면 (도끼를 든 채 쓴 능력 포함) 피해 230% (2026-12-09)
        ItemStack axe = AbilityUtil.isDealingAbilityDamage() ? AbilityUtil.dealingWeapon()
                : src instanceof Player hp ? hp.getInventory().getItemInMainHand() : null;
        if (AbilityUtil.isAxe(axe)) event.setDamage(event.getDamage() * AXE_TREE_MULT.d());
        Location at = t.coreAt.clone().add(0, 1, 0);
        t.world.spawnParticle(Particle.BLOCK, at, 15, t.kind.width() * 0.6, 0.6, t.kind.width() * 0.6, 0, t.kind.log().createBlockData());
        t.world.playSound(at, Sound.BLOCK_WOOD_HIT, 1.2f, 0.7f);
        Player p = plugin.getServer().getPlayer(t.owner);
        if (p != null) plugin.getAbilityManager().showActionBar(p);
    }

    private Tree treeOf(Entity core) {
        for (State s : states.values()) if (s.tree != null && s.tree.core == core) return s.tree;
        return null;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCoreDeath(EntityDeathEvent event) {
        if (!event.getEntity().getScoreboardTags().contains(TREE_TAG)) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        Tree t = treeOf(event.getEntity());
        if (t != null) plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (treeOf(t.core) == t) endTree(t);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onCorePotion(EntityPotionEffectEvent event) {
        if (event.getEntity().getScoreboardTags().contains(TREE_TAG)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onCoreClick(PlayerInteractEntityEvent event) {
        if (event.getRightClicked().getScoreboardTags().contains(TREE_TAG)) event.setCancelled(true);
    }

    // =========================================================================
    // 나무 블록 보호
    // =========================================================================

    private boolean ours(Block b) {
        Tree t = reserved.get(b);
        return t != null && t.placed.containsKey(b);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (ours(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(this::ours);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(this::ours);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent event) {
        if (ours(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDecay(LeavesDecayEvent event) {
        if (ours(event.getBlock())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onChange(EntityChangeBlockEvent event) {
        if (ours(event.getBlock())) event.setCancelled(true);      // 도끼로 껍질 벗기기 등
    }

    @EventHandler(ignoreCancelled = true)
    public void onExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(this::ours)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(this::ours)) event.setCancelled(true);
    }

    // =========================================================================

    private void tickAll() {
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            State s = en.getValue();
            if (!s.aiming && s.tree == null && s.expireAt == 0) continue;
            Player p = plugin.getServer().getPlayer(en.getKey());
            if (p == null) continue;
            if (s.expireAt != 0 && System.currentTimeMillis() >= s.expireAt) {
                s.expireAt = 0;
                expireApples(p);
            }
            if (s.aiming) {
                if (p.isDead()) endAim(s);
                else tickAim(p, s);
            }
            if (s.tree != null) tickTree(p, s, s.tree);
            if (s.tree == null) stopRise(p, s);
        }
        for (Apple ap : new ArrayList<>(apples)) tickApple(ap);
        for (Lift l : new ArrayList<>(lifts.values())) tickLift(l);
        if (immune.size() > 64) immune.values().removeIf(x -> x <= System.currentTimeMillis());
    }

    /** 떠 있는 채로 나가면 중력을 되돌림 */
    @EventHandler
    public void onAnyQuit(PlayerQuitEvent event) {
        if (lifts.remove(event.getPlayer().getUniqueId()) != null) unlift(event.getPlayer());
        lastInventoryClick.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (State s : states.values()) {
            endAim(s);
            if (s.tree != null) removeTree(s.tree);
        }
        for (Apple ap : apples) ap.display.remove();
        for (Lift l : lifts.values()) unlift(l.target);
        apples.clear();
        lifts.clear();
    }

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        if (s != null && s.aiming) {
            Component what = s.kind == null ? Component.text("설치 불가", NamedTextColor.RED) : Component.text(s.kind.name(), NamedTextColor.GREEN);
            return what.append(sep).append(Component.text("좌클릭 - 설치", NamedTextColor.WHITE, TextDecoration.BOLD))
                    .append(sep).append(Component.text("우클릭 · F - 취소", NamedTextColor.GRAY));
        }
        if (s != null && s.tree != null) {                  // 남은 시간은 표시하지 않음 (사용자 지정)
            return Component.text("나무 " + (int) Math.ceil(s.tree.core.getHealth()), NamedTextColor.GREEN)
                    .append(sep).append(Component.text("앉기+F - 부수기", NamedTextColor.GRAY));
        }
        double ab = manager.get(p, Cool.AB);
        return ab > 0 ? Component.text("나무 " + Cool.format(ab) + "s", NamedTextColor.GRAY) : null;
    }

    private void stop(UUID uuid, boolean cooldown) {
        State s = states.get(uuid);
        if (s == null) return;
        endAim(s);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) stopRise(p, s);
        if (s.tree != null) {
            if (cooldown) endTree(s.tree);
            else removeTree(s.tree);
        }
    }

    @Override
    public void clear(UUID uuid) {
        stop(uuid, false);
        states.remove(uuid);
        for (Apple ap : new ArrayList<>(apples)) if (ap.owner.equals(uuid)) dropApple(ap);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) expireApples(p);
    }

    /** 나가면 나무가 사라지고 쿨타임 */
    @Override
    public void onQuit(UUID uuid) {
        stop(uuid, true);
    }

    /** 경직 : 지점 선택만 끊김 (나무는 그대로) */
    @Override
    public void interrupt(Player player) {
        State s = states.get(player.getUniqueId());
        if (s != null) endAim(s);
    }
}
