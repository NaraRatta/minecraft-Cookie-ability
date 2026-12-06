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
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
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
 *   [좌클릭] 휘두르기 켬 / 끔 : 사슬이 바라보는 쪽으로 뻗으려 하고, 화면을 돌리면 손 쪽 사슬이 먼저 · 갈고리가 나중에 따라옴
 *     사슬 마디는 지형에 막힘 (갈고리가 벽에 부딪히면 멈춤)
 *   [F] (켜져 있을 때) 갈고리를 빠르게 손으로 회수 → 바라보는 쪽으로 곧게 다시 날림
 *   피해 : 갈고리 끝 (마지막 마디) 으로만. 갈고리가 빠르게 움직일 때 닿은 대상에게 공격력 100%, 같은 대상 0.5초에 한 번
 */
public class Ability100_StormTether implements Ability, Listener {

    private static final int LINKS = 14;                        // 사슬 고리 수 — 임의로 정한 값
    private static final float SCALE = 2f;                      // 모델 크기 2배 — 임의로 정한 값
    private static final double SEG = 5.2 / 16 * SCALE;          // 고리 사이 = 모델 5.2 칸 (GPT 안내) → 0.65m, 전체 약 9.1m
    private static final double GRAVITY = 0.04;                 // 블록/틱²
    private static final double DAMP_IDLE = 0.96, DAMP_SWING = 0.86;
    private static final int ITER = 8;                          // 길이 맞추기 반복
    // 휘두르기 : 마디 i 가 "손 + 시선 × i 칸" 자리로 끌려가는 비율 — 손 쪽 빠르게, 갈고리 쪽 느리게 (나중에 따라옴) — 임의로 정한 값
    private static final double PULL_NEAR = 0.45, PULL_FAR = 0.10;
    private static final double SWING_GRAVITY = 0.012;
    private static final int RETRACT_TICKS = 5, THROW_TICKS = 4;    // F : 회수 0.25초 → 던지기 0.2초 — 임의로 정한 값
    private static final double HIT_RADIUS = 0.9;               // 갈고리 판정 (몸까지 거리) — 임의로 정한 값
    private static final double HIT_MIN_SPEED = 0.3;            // 틱당 0.3블록 (초속 6m) 넘게 움직일 때만 — 임의로 정한 값
    private static final long HIT_GAP_MS = 500;                 // 같은 대상 0.5초에 한 번 — 임의로 정한 값
    private static final double RATIO = 1.0;                    // 공격력 100% (사용자)
    private static final double HEAD_RING = 0.9 / 16 * SCALE;   // 닻 모델 고리 중심 = 원점에서 +X 0.9 칸
    private static final NamespacedKey M_LINK = new NamespacedKey("storm_tether", "link");
    private static final NamespacedKey M_HEAD = new NamespacedKey("storm_tether", "head");
    private static final NamespacedKey M_GRIP = new NamespacedKey("storm_tether", "grip");
    private static final TextColor VIOLET = TextColor.color(0xB48CFF);

    private enum Mode { FREE, RETRACT, THROW }

    private static final class State {
        World world;
        final Vector[] pos = new Vector[LINKS + 1];             // 0 = 손, LINKS = 갈고리
        final Vector[] prev = new Vector[LINKS + 1];
        final List<ItemDisplay> links = new ArrayList<>();
        ItemDisplay head, grip;
        boolean swing;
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
            s.pos[i] = v;
            s.prev[i] = v.clone();
        }
        spawnDisplays(p, s);
        states.put(p.getUniqueId(), s);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_FALL, 1f, 0.8f);
    }

    private void spawnDisplays(Player p, State s) {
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

        if (s.mode == Mode.RETRACT) {                           // 모든 마디를 손으로 빨아들임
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
                p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1f, 0.7f);
            }
            return;
        }
        if (s.mode == Mode.THROW) {                             // 곧게 뻗어 나감 (갈고리가 맨 앞)
            double t = Math.min(1, (double) ++s.modeTick / THROW_TICKS);
            for (int i = 1; i <= LINKS; i++) {
                Vector want = hand.clone().add(s.throwDir.clone().multiply(i * SEG * t));
                s.prev[i] = s.pos[i].clone();
                s.pos[i] = blocked(s.world, s.pos[i], want) ? s.pos[i] : want;
            }
            if (t >= 1) {
                s.mode = Mode.FREE;
                Vector push = s.throwDir.clone().multiply(0.5);   // 던진 기세는 남김
                for (int i = 1; i <= LINKS; i++) s.prev[i] = s.pos[i].clone().subtract(push.clone().multiply((double) i / LINKS));
            }
            return;
        }

        double damp = s.swing ? DAMP_SWING : DAMP_IDLE;
        double g = s.swing ? SWING_GRAVITY : GRAVITY;
        for (int i = 1; i <= LINKS; i++) {
            Vector cur = s.pos[i];
            Vector vel = cur.clone().subtract(s.prev[i]).multiply(damp);
            Vector next = cur.clone().add(vel).add(new Vector(0, -g, 0));
            if (s.swing) {
                double f = (double) i / LINKS;
                double k = PULL_NEAR + (PULL_FAR - PULL_NEAR) * f;
                Vector target = hand.clone().add(look.clone().multiply(i * SEG * 0.98));
                next.add(target.subtract(next).multiply(k));
            }
            s.prev[i] = cur.clone();
            s.pos[i] = collide(s.world, cur, next, s.prev, i);
        }
        for (int it = 0; it < ITER; it++) {                     // 고리 사이 길이 유지 (손은 고정)
            for (int i = 0; i < LINKS; i++) {
                Vector a = s.pos[i], b = s.pos[i + 1];
                Vector d = b.clone().subtract(a);
                double len = d.length();
                if (len < 1e-6 || len <= SEG) continue;         // 사슬 = 늘어나지만 않게 (구부러짐 · 겹침 허용)
                Vector corr = d.multiply((len - SEG) / len);
                if (i == 0) {
                    Vector nb = b.clone().subtract(corr);
                    if (!solid(s.world, nb)) s.pos[1] = nb;
                } else {
                    Vector na = a.clone().add(corr.clone().multiply(0.5)), nb = b.clone().subtract(corr.clone().multiply(0.5));
                    if (!solid(s.world, na)) s.pos[i] = na;
                    if (!solid(s.world, nb)) s.pos[i + 1] = nb;
                }
            }
        }
        // 너무 멀어지면 (순간이동 등) 손으로 다시
        if (s.pos[LINKS].distanceSquared(hand) > Math.pow(LINKS * SEG + 4, 2)) {
            for (int i = 1; i <= LINKS; i++) { s.pos[i] = hand.clone(); s.prev[i] = hand.clone(); }
        }
    }

    /** 지형 충돌 : 막히면 수평으로만 → 그래도 막히면 제자리 (바닥에 누우면 마찰) */
    private static Vector collide(World w, Vector cur, Vector next, Vector[] prev, int i) {
        if (!solid(w, next)) return next;
        Vector flat = new Vector(next.getX(), cur.getY(), next.getZ());
        if (!solid(w, flat)) {
            Vector v = flat.clone().subtract(cur).multiply(0.6);   // 바닥 마찰
            prev[i] = flat.clone().subtract(v);
            return flat;
        }
        prev[i] = cur.clone();
        return cur.clone();
    }

    private static boolean blocked(World w, Vector from, Vector to) {
        return solid(w, to);
    }

    private static boolean solid(World w, Vector v) {
        Block b = w.getBlockAt(v.getBlockX(), v.getBlockY(), v.getBlockZ());
        if (b.isPassable()) return false;
        for (var box : b.getCollisionShape().getBoundingBoxes()) {
            if (box.shift(b.getX(), b.getY(), b.getZ()).contains(v)) return true;
        }
        return false;
    }

    // =========================================================================
    // 그리기
    // =========================================================================

    private static void render(State s) {
        for (int i = 0; i < LINKS; i++) {
            Vector a = s.pos[i], b = s.pos[i + 1];
            Vector mid = a.clone().add(b).multiply(0.5);
            Vector dir = b.clone().subtract(a);
            Quaternionf q = along(dir);
            if (i % 2 == 1) q.rotateX((float) Math.PI / 2);     // 고리 번갈아 90도
            place(s.links.get(i), mid, q, new Vector3f());
        }
        Vector hook = s.pos[LINKS];
        Quaternionf hq = along(hook.clone().subtract(s.pos[LINKS - 1]));
        Vector3f off = hq.transform(new Vector3f((float) -HEAD_RING, 0, 0));
        place(s.head, hook, hq, off);
        Quaternionf gq = along(s.pos[1].clone().subtract(s.pos[0]));
        place(s.grip, s.pos[0], gq, new Vector3f());
    }

    private static void place(ItemDisplay d, Vector at, Quaternionf q, Vector3f translation) {
        if (d == null || d.isDead()) return;
        Location l = at.toLocation(d.getWorld());
        l.setYaw(0);
        l.setPitch(0);
        d.teleport(l);
        d.setInterpolationDelay(0);
        d.setTransformation(new Transformation(translation, q, new Vector3f(SCALE), new Quaternionf()));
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
