package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 100번 - 스톰 테더 (Claude, 2026-12-06, 테스트 판)   [유틸: 앉기 + F]
 *   모델 : GPT Storm Tether (리소스팩 storm_tether:grip · link · head, 팩 v60)
 *   [앉기 + F] 켜기 / 끄기 (지속시간 · 쿨타임 없음 — 테스트). 켜면 갈고리를 땅에 떨구고 손에서 사슬이 이어짐
 *     내려둔 상태 : 사슬은 중력으로 바닥에 누움. 사슬 길이보다 멀어지면 갈고리가 천천히 끌려옴 (그동안 벽 · 바닥 무시)
 *   [좌클릭] 휘두르기 켬 / 끔 (2026-12-06 사용자 : 물리 법칙대로)
 *     시선이 "겨냥 방향" 에서 30도 넘게 벗어나면 겨냥이 시선을 쫓아가고 (틱당 최대 20도), 쫓는 동안만 마디를 "손 + 겨냥 × i 칸" 쪽으로 끌어 속도를 줌
 *     중력은 항상 그대로 → 휘두르지 않으면 떨어지고, 위 · 아래로 휘두르면 정면보다 짧게 닿음. 손 쪽이 먼저, 갈고리는 사슬에 끌려 뒤늦게
 *   [F] (켜져 있을 때) 갈고리를 빠르게 손으로 회수 → 바라보는 쪽으로 곧게 다시 날림 (그 뒤 기세 + 중력)
 *   피해 : 갈고리 끝 (마지막 마디) 으로만. 갈고리가 빠르게 움직일 때 닿은 대상에게 공격력 100%, 같은 대상 0.5초에 한 번
 *   갈고리 방향 : 움직이는 쪽으로 날을 세우고, 멈추면 바닥에 눕힘 (부드럽게 돌아감)
 */
public class Ability100_StormTether implements Ability, Listener {

    private static final int LINKS = 14;                        // 사슬 고리 수 — 임의로 정한 값
    private static final float SCALE = 2f;                      // 모델 크기 2배 — 임의로 정한 값
    private static final double SEG = 5.2 / 16 * SCALE;          // 고리 사이 = 모델 5.2 칸 (GPT 안내) → 0.65m, 전체 약 9.1m
    private static final double GRAVITY = 0.04;                 // 블록/틱² (항상)
    private static final double AIR_DAMP = 0.985;               // 공기 저항
    private static final double GROUND_FRICTION = 0.55;         // 바닥에 닿은 마디의 수평 속도 유지 비율
    private static final double SLEEP_SPEED = 0.015;            // 바닥에서 이보다 느리면 멈춤 (떨림 방지)
    private static final int ITER = 10;                         // 길이 맞추기 반복
    // 휘두르기 — 임의로 정한 값
    private static final double DEADZONE = Math.toRadians(30);  // 30도 넘게 돌려야 움직임 (사용자)
    private static final double SETTLE = Math.toRadians(3);     // 겨냥이 시선 3도 안에 오면 멈춤
    private static final double TURN_MAX = Math.toRadians(20);  // 겨냥이 쫓아가는 속도 (틱당 최대 20도)
    private static final double PULL_NEAR = 0.35, PULL_FAR = 0.08;  // 휘두르는 힘 = 겨냥 자리로 끄는 비율 (손 쪽 빠르게 → 갈고리 쪽 느리게)
    private static final double MAX_NODE_SPEED = 1.4;           // 마디 속도 상한 (틱당 1.4블록 = 초속 28m, 폭주 방지)
    // 내려둔 상태 : 멀어지면 천천히 따라옴 (사용자) — 임의로 정한 값
    private static final double FOLLOW_SPEED = 0.18;            // 틱당 0.18블록 (초속 3.6m)
    private static final int RETRACT_TICKS = 5, THROW_TICKS = 4;    // F : 회수 0.25초 → 던지기 0.2초 — 임의로 정한 값
    private static final double THROW_KEEP = 0.9;               // 던진 뒤 남는 기세 (틱당 블록)
    private static final double HIT_RADIUS = 0.9;               // 갈고리 판정 (몸까지 거리) — 임의로 정한 값
    private static final double HIT_MIN_SPEED = 0.3;            // 틱당 0.3블록 (초속 6m) 넘게 움직일 때만 — 임의로 정한 값
    private static final long HIT_GAP_MS = 500;                 // 같은 대상 0.5초에 한 번 — 임의로 정한 값
    private static final double RATIO = 1.0;                    // 공격력 100% (사용자)
    private static final double HEAD_RING = 0.9 / 16 * SCALE;   // 닻 모델 고리 중심 = 원점에서 +X 0.9 칸
    private static final float HEAD_TURN = 0.3f;                // 갈고리 방향이 따라 도는 비율 (틱당)
    private static final NamespacedKey M_LINK = new NamespacedKey("storm_tether", "link");
    private static final NamespacedKey M_HEAD = new NamespacedKey("storm_tether", "head");
    private static final NamespacedKey M_GRIP = new NamespacedKey("storm_tether", "grip");
    // 아이템 디스플레이는 모델을 Y 축으로 180도 돌려 그림 → 미리 되돌려서 모델 +X 가 계산한 방향을 보게 (2026-12-06 : 닻이 거꾸로 따라옴)
    private static final Quaternionf FLIP = new Quaternionf().rotationY((float) Math.PI);
    private static final TextColor VIOLET = TextColor.color(0xB48CFF);

    private enum Mode { FREE, RETRACT, THROW }

    private static final class State {
        World world;
        final Vector[] pos = new Vector[LINKS + 1];             // 0 = 손, LINKS = 갈고리
        final Vector[] prev = new Vector[LINKS + 1];
        final boolean[] grounded = new boolean[LINKS + 1];
        final Quaternionf[] linkRot = new Quaternionf[LINKS];
        final Quaternionf headRot = new Quaternionf();
        Vector headX = new Vector(1, 0, 0);
        final List<ItemDisplay> links = new ArrayList<>();
        ItemDisplay head, grip;
        boolean swing;
        Vector aim;                                             // 휘두르기 겨냥 방향
        boolean chasing;
        double seg = SEG;                                       // 지금 고리 사이 (끌려올 때 잠깐 늘어남)
        boolean following;
        Mode mode = Mode.FREE;
        int modeTick;
        Vector[] from;                                          // 회수 시작 자리
        Vector throwDir;
        final Map<UUID, Long> hitAt = new HashMap<>();
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability100_StormTether(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 100;
    }

    @Override
    public String name() {
        return "스톰 테더";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager() != null && plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (p.isSneaking()) {
            if (s == null) start(p);
            else stop(p.getUniqueId());
            return true;
        }
        if (s == null) return false;
        if (s.mode == Mode.FREE) {                              // 회수 → 던지기
            s.mode = Mode.RETRACT;
            s.modeTick = 0;
            s.from = new Vector[LINKS + 1];
            for (int i = 0; i <= LINKS; i++) s.from[i] = s.pos[i].clone();
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_BREAK, 0.8f, 1.6f);
        }
        return true;
    }

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return false;
        s.swing = !s.swing;
        s.aim = p.getEyeLocation().getDirection();
        s.chasing = false;
        p.getWorld().playSound(p.getLocation(), s.swing ? Sound.ITEM_TRIDENT_RIPTIDE_1 : Sound.BLOCK_CHAIN_PLACE, 0.6f, 1.4f);
        m.showActionBar(p);
        return true;
    }

    // =========================================================================
    // 켜기 · 끄기
    // =========================================================================

    private void start(Player p) {
        State s = new State();
        s.world = p.getWorld();
        Vector hand = hand(p);
        Vector fwd = flatLook(p);
        for (int i = 0; i <= LINKS; i++) {                     // 손에서 앞 아래로 떨군 모양 → 중력으로 바닥에 내려앉음
            double t = (double) i / LINKS;
            Vector v = hand.clone().add(fwd.clone().multiply(t * 1.5)).add(new Vector(0, -t * 1.2, 0));
            if (solid(s.world, v)) v = hand.clone();
            s.pos[i] = v;
            s.prev[i] = v.clone();
        }
        for (int i = 0; i < LINKS; i++) s.linkRot[i] = new Quaternionf();
        spawnDisplays(s);
        states.put(p.getUniqueId(), s);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_FALL, 1f, 0.8f);
    }

    private void spawnDisplays(State s) {
        Location at = s.pos[0].toLocation(s.world);
        for (int i = 0; i < LINKS; i++) s.links.add(display(at, M_LINK));
        s.head = display(at, M_HEAD);
        s.grip = display(at, M_GRIP);
        render(s);
    }

    private ItemDisplay display(Location at, NamespacedKey model) {
        ItemStack it = new ItemStack(org.bukkit.Material.IRON_NUGGET);
        ItemMeta meta = it.getItemMeta();
        meta.setItemModel(model);
        it.setItemMeta(meta);
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(it);
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setBillboard(Display.Billboard.FIXED);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setViewRange(2f);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(SCALE), new Quaternionf()));
        });
    }

    private void stop(UUID id) {
        State s = states.remove(id);
        if (s == null) return;
        for (ItemDisplay d : s.links) d.remove();
        if (s.head != null) s.head.remove();
        if (s.grip != null) s.grip.remove();
        Player p = Bukkit.getPlayer(id);
        if (p != null) p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_HIT, 0.8f, 1.2f);
    }

    @Override
    public void clear(UUID uuid) {
        stop(uuid);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        stop(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(states.keySet())) stop(id);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        for (UUID id : new ArrayList<>(states.keySet())) {
            Player p = Bukkit.getPlayer(id);
            State s = states.get(id);
            if (p == null || !p.isOnline() || p.isDead() || !owns(p)) { stop(id); continue; }
            if (p.getWorld() != s.world) { stop(id); start(p); continue; }
            step(p, s);
            render(s);
            hits(p, s);
        }
    }

    private void step(Player p, State s) {
        Vector hand = hand(p);
        Vector look = p.getEyeLocation().getDirection();
        s.pos[0] = hand.clone();
        s.prev[0] = hand.clone();

        if (s.mode == Mode.RETRACT) {                           // 모든 마디를 손으로 빨아들임 (벽 무시)
            double t = Math.min(1, (double) ++s.modeTick / RETRACT_TICKS);
            double e = t * t;
            for (int i = 1; i <= LINKS; i++) {
                s.prev[i] = s.pos[i].clone();
                s.pos[i] = s.from[i].clone().multiply(1 - e).add(hand.clone().multiply(e));
            }
            if (t >= 1) {
                s.mode = Mode.THROW;
                s.modeTick = 0;
                s.throwDir = look.clone();
                s.seg = SEG;
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
            }
            return;
        }
        if (s.mode == Mode.THROW) {                             // 곧게 뻗어 나감 (갈고리가 맨 앞, 벽에 닿은 마디는 멈춤)
            double t = Math.min(1, (double) ++s.modeTick / THROW_TICKS);
            for (int i = 1; i <= LINKS; i++) {
                Vector want = hand.clone().add(s.throwDir.clone().multiply(i * SEG * t));
                s.prev[i] = s.pos[i].clone();
                if (!solid(s.world, want)) s.pos[i] = want;
            }
            if (t >= 1) {
                s.mode = Mode.FREE;
                for (int i = 1; i <= LINKS; i++)                // 던진 기세는 남기고 그 뒤로는 중력
                    s.prev[i] = s.pos[i].clone().subtract(s.throwDir.clone().multiply(THROW_KEEP * i / LINKS));
                s.aim = look.clone();
                s.chasing = false;
            }
            return;
        }

        // ---- 휘두르기 : 30도 데드존 → 겨냥이 시선을 쫓으며 그 회전만큼 힘 ----
        Vector omega = null;                                    // 이번 틱 회전 (축 × 각도)
        if (s.swing) {
            if (s.aim == null) s.aim = look.clone();
            double ang = s.aim.angle(look);
            if (!s.chasing && ang > DEADZONE) s.chasing = true;
            if (s.chasing) {
                double turn = Math.min(ang, TURN_MAX);
                Vector axis = s.aim.getCrossProduct(look);
                if (axis.lengthSquared() > 1e-9 && turn > 1e-6) {
                    axis.normalize();
                    s.aim = rotate(s.aim, axis, turn);
                    omega = axis.multiply(turn);
                }
                if (s.aim.angle(look) < SETTLE) s.chasing = false;
            }
        }

        // ---- 내려둔 상태 : 사슬 길이보다 멀어지면 갈고리가 천천히 끌려옴 (벽 무시) ----
        double dist = s.pos[LINKS].distance(hand);
        s.following = !s.swing && dist > LINKS * SEG + 0.05;
        if (s.following) {
            Vector toHand = hand.clone().subtract(s.pos[LINKS]).normalize();
            Vector hook = s.pos[LINKS].clone().add(toHand.multiply(FOLLOW_SPEED));
            s.prev[LINKS] = hook.clone();
            s.pos[LINKS] = hook;
            s.seg = Math.max(SEG, hook.distance(hand) / LINKS);    // 그만큼 사슬이 잠깐 늘어남 (팽팽하게)
        } else {
            s.seg = Math.max(SEG, s.seg - 0.03);
        }

        // ---- 적분 (중력 · 공기 저항 · 바닥 마찰 · 휘두르는 힘) ----
        int last = s.following ? LINKS - 1 : LINKS;
        for (int i = 1; i <= last; i++) {
            Vector cur = s.pos[i];
            Vector vel = cur.clone().subtract(s.prev[i]).multiply(AIR_DAMP);
            if (s.grounded[i]) {
                vel.setX(vel.getX() * GROUND_FRICTION);
                vel.setZ(vel.getZ() * GROUND_FRICTION);
                if (vel.lengthSquared() < SLEEP_SPEED * SLEEP_SPEED) vel.zero();
            }
            if (omega != null) {                                // 겨냥을 쫓는 동안만 "손 + 겨냥 × i 칸" 쪽으로 끌어 속도를 줌 → 멈추면 기세 + 중력
                double f = (double) i / LINKS;
                double k = PULL_NEAR + (PULL_FAR - PULL_NEAR) * f;
                Vector target = hand.clone().add(s.aim.clone().multiply(i * SEG * 0.98));
                vel.add(target.subtract(cur.clone().add(vel)).multiply(k));
            }
            vel.setY(vel.getY() - GRAVITY);
            if (vel.lengthSquared() > MAX_NODE_SPEED * MAX_NODE_SPEED) vel.normalize().multiply(MAX_NODE_SPEED);
            s.prev[i] = cur.clone();
            s.pos[i] = cur.clone().add(vel);
        }

        // ---- 길이 맞추기 (손 고정, 끌려오는 중이면 갈고리도 고정) + 지형 ----
        boolean ghost = s.following;                            // 끌려오는 동안은 벽 · 바닥 무시
        for (int it = 0; it < ITER; it++) {
            for (int i = 0; i < LINKS; i++) {
                Vector a = s.pos[i], b = s.pos[i + 1];
                Vector d = b.clone().subtract(a);
                double len = d.length();
                if (len < 1e-6 || len <= s.seg) continue;       // 사슬 = 늘어나지만 않게 (구부러짐 · 겹침 허용)
                Vector corr = d.multiply((len - s.seg) / len);
                boolean pinA = i == 0, pinB = i + 1 == LINKS && s.following;
                if (pinA && pinB) continue;
                if (pinA) s.pos[i + 1] = b.clone().subtract(corr);
                else if (pinB) s.pos[i] = a.clone().add(corr);
                else {
                    s.pos[i] = a.clone().add(corr.clone().multiply(0.5));
                    s.pos[i + 1] = b.clone().subtract(corr.clone().multiply(0.5));
                }
            }
            if (!ghost) for (int i = 1; i <= LINKS; i++) s.pos[i] = pushOut(s.world, s.prev[i], s.pos[i]);
        }
        for (int i = 1; i <= LINKS; i++) {                     // 사슬 길이 상한 확실히 (손에서 i 칸 넘게 못 감)
            Vector d = s.pos[i].clone().subtract(hand);
            double max = i * s.seg;
            if (d.lengthSquared() > max * max) s.pos[i] = hand.clone().add(d.multiply(max / d.length()));
        }
        for (int i = 1; i <= LINKS; i++) s.grounded[i] = !ghost && solid(s.world, s.pos[i].clone().add(new Vector(0, -0.08, 0)));

        // 너무 멀어지면 (순간이동 등) 손으로 다시
        if (s.pos[LINKS].distanceSquared(hand) > Math.pow(LINKS * SEG + 30, 2)) {
            for (int i = 1; i <= LINKS; i++) { s.pos[i] = hand.clone(); s.prev[i] = hand.clone(); }
        }
    }

    /** 블록 안이면 밖으로 : 얕게 박혔으면 블록 윗면 위로, 아니면 이전 자리 (벽) */
    private static Vector pushOut(World w, Vector prev, Vector v) {
        Block b = w.getBlockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
        if (b.isPassable()) return v;
        for (BoundingBox box : b.getCollisionShape().getBoundingBoxes()) {
            box = box.shift(b.getX(), b.getY(), b.getZ());
            if (!box.contains(v)) continue;
            double top = box.getMaxY() + 0.02;
            Vector up = new Vector(v.getX(), top, v.getZ());
            if (top - v.getY() < 0.6 && prev.getY() >= box.getMaxY() - 0.6 && !solid(w, up)) return up;
            Vector flat = new Vector(v.getX(), prev.getY(), v.getZ());      // 옆으로만 막힘 → 높이 그대로
            if (!solid(w, flat)) return flat;
            return solid(w, prev) ? up : prev.clone();
        }
        return v;
    }

    private static boolean solid(World w, Vector v) {
        Block b = w.getBlockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
        if (b.isPassable()) return false;
        for (BoundingBox box : b.getCollisionShape().getBoundingBoxes()) {
            if (box.shift(b.getX(), b.getY(), b.getZ()).contains(v)) return true;
        }
        return false;
    }

    /** v 를 축 (단위) 둘레로 각도만큼 회전 (로드리게스) */
    private static Vector rotate(Vector v, Vector axis, double angle) {
        double c = Math.cos(angle), sn = Math.sin(angle);
        Vector k = axis;
        return v.clone().multiply(c).add(k.getCrossProduct(v).multiply(sn)).add(k.clone().multiply(k.dot(v) * (1 - c)));
    }

    // =========================================================================
    // 그리기
    // =========================================================================

    private static void render(State s) {
        for (int i = 0; i < LINKS; i++) {
            Vector a = s.pos[i], b = s.pos[i + 1];
            Vector dir = b.clone().subtract(a);
            if (dir.lengthSquared() > 0.0025) {                 // 마디가 겹치면 방향을 그대로 (뒤집혀 떨리지 않게)
                Quaternionf q = along(dir);
                if (i % 2 == 1) q.rotateX((float) Math.PI / 2);     // 고리 번갈아 90도
                s.linkRot[i] = q;
            }
            place(s.links.get(i), a.clone().add(b).multiply(0.5), s.linkRot[i], new Vector3f());
        }
        // 갈고리 : X = 사슬에서 바깥쪽, 움직이면 날 (Y) 을 움직이는 쪽으로, 멈추면 바닥에 눕힘 (Z = 위)
        Vector hook = s.pos[LINKS];
        Vector x = hook.clone().subtract(s.pos[LINKS - 1]);
        if (x.lengthSquared() > 0.0025) s.headX = x.normalize();
        x = s.headX.clone();
        Vector vel = hook.clone().subtract(s.prev[LINKS]);
        Vector side = vel.clone().subtract(x.clone().multiply(vel.dot(x)));
        Vector y, z;
        if (side.lengthSquared() > 0.0016) {                    // 움직이는 중 (틱당 0.04 넘게 옆으로)
            y = side.normalize();
            z = x.getCrossProduct(y);
        } else {                                                // 멈춤 → 눕힘
            Vector upPerp = new Vector(0, 1, 0).subtract(x.clone().multiply(x.getY()));
            if (upPerp.lengthSquared() < 1e-4) upPerp = new Vector(1, 0, 0).subtract(x.clone().multiply(x.getX()));
            z = upPerp.normalize();
            y = z.getCrossProduct(x);
        }
        Matrix3f m = new Matrix3f(
                (float) x.getX(), (float) x.getY(), (float) x.getZ(),
                (float) y.getX(), (float) y.getY(), (float) y.getZ(),
                (float) z.getX(), (float) z.getY(), (float) z.getZ());
        Quaternionf target = new Quaternionf().setFromNormalized(m);
        if (s.headRot.dot(target) < 0) target.mul(-1f);
        s.headRot.slerp(target, HEAD_TURN).normalize();
        Vector3f off = new Quaternionf(s.headRot).transform(new Vector3f((float) -HEAD_RING, 0, 0));
        place(s.head, hook, s.headRot, off);
        Vector g = s.pos[1].clone().subtract(s.pos[0]);
        place(s.grip, s.pos[0], g.lengthSquared() > 0.0025 ? along(g) : s.linkRot[0], new Vector3f());
    }

    private static void place(ItemDisplay d, Vector at, Quaternionf q, Vector3f translation) {
        if (d == null || d.isDead()) return;
        Location l = at.toLocation(d.getWorld());
        l.setYaw(0);
        l.setPitch(0);
        d.teleport(l);
        d.setInterpolationDelay(0);
        d.setTransformation(new Transformation(translation, new Quaternionf(q), new Vector3f(SCALE), new Quaternionf(FLIP)));
    }

    /** 모델 +X 를 dir 쪽으로 */
    private static Quaternionf along(Vector dir) {
        Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (d.lengthSquared() < 1e-8) return new Quaternionf();
        d.normalize();
        return new Quaternionf().rotationTo(new Vector3f(1, 0, 0), d);
    }

    // =========================================================================
    // 피해 (갈고리 끝만)
    // =========================================================================

    private void hits(Player p, State s) {
        if (s.following) return;                                // 끌려오는 중엔 X
        Vector hook = s.pos[LINKS];
        double speed = hook.distance(s.prev[LINKS]);
        if (speed < HIT_MIN_SPEED) return;
        long now = System.currentTimeMillis();
        Location at = hook.toLocation(s.world);
        for (Entity e : s.world.getNearbyEntities(at, 3, 3, 3)) {
            if (!(e instanceof LivingEntity t) || !AbilityUtil.canHit(p, e)) continue;
            if (AbilityUtil.distanceToBody(hook, t) > HIT_RADIUS) continue;
            Long last = s.hitAt.get(t.getUniqueId());
            if (last != null && now - last < HIT_GAP_MS) continue;
            s.hitAt.put(t.getUniqueId(), now);
            t.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(t, StatBridge.getAttackDamage(p) * RATIO, p);
            s.world.spawnParticle(Particle.ELECTRIC_SPARK, at, 12, 0.2, 0.2, 0.2, 0.2);
            s.world.playSound(at, Sound.BLOCK_ANVIL_LAND, 0.4f, 1.8f);
        }
    }

    // =========================================================================
    // 위치 계산
    // =========================================================================

    /** 오른손 위치 (눈 기준 오른쪽 0.35 · 아래 0.55 · 앞 0.3) — 임의로 정한 값 */
    private static Vector hand(Player p) {
        Location eye = p.getEyeLocation();
        double yaw = Math.toRadians(eye.getYaw());
        Vector right = new Vector(-Math.cos(yaw), 0, -Math.sin(yaw));
        return eye.toVector().add(right.multiply(0.35)).add(new Vector(0, -0.55, 0)).add(flatLook(p).multiply(0.3));
    }

    private static Vector flatLook(Player p) {
        double yaw = Math.toRadians(p.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        return Component.text(s.swing ? "휘두르는 중" : "사슬 내려둠", VIOLET)
                .append(sep).append(Component.text("좌클릭 - 휘두르기 " + (s.swing ? "끔" : "켬"), NamedTextColor.WHITE))
                .append(sep).append(Component.text("F - 회수 후 던지기", s.mode == Mode.FREE ? NamedTextColor.WHITE : NamedTextColor.GRAY))
                .append(sep).append(Component.text("앉기 + F - 끄기", NamedTextColor.GRAY));
    }
}
