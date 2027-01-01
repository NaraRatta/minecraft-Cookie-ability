package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.persistence.PersistentDataType;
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
import org.ratta.minecraftCookieAbility.ability.PackModel;
import org.ratta.minecraftCookieAbility.ability.Patch;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 110번 - 곤충 무리 (2027-01-01 사용자, 첫 단계 : 꽃 · 이동 · 회수만. 이름은 임시)
 *
 * [우클릭 + F] 바라보는 바닥에 꽃 (최대 12개, 바닥 윗면만)
 *   - 곤충이 없으면 내 발밑에서 나와 꽃으로 감. 꽃을 만든 차례대로 이동, 도착한 꽃은 부서지고 다음 꽃으로, 마지막이면 그 자리에서 대기
 *   - 날지 않고 바닥으로 길을 찾아 감 (A*). 갈 수 없는 곳은 꽃을 못 만듦. 물 · 용암 속 X, 물 · 용암 · 가루눈 위 O
 *   - 이동 중 길의 블록이 바뀌면 다시 길을 찾고, 못 가면 남은 꽃이 모두 부서짐
 *   - 꽃 체력 = 내 최대 체력 50%, 한 번에 25% 까지만 (누구나, 나도, 능력으로도). 몸 = 보이지 않는 돼지
 * [앉기 + Q] 회수 : 곤충 · 꽃 모두 사라짐. 쿨타임 7초 (cool_ab). 나가면 사라지고 들어올 때 15초
 *
 * 모습 : 리소스팩 cookie_swarm:swarm_a · b · c (tools/swarm_rp.py) 를 겹쳐 조금씩 흔듦 + 파티클 조금. 2 × 1.2 × 2m
 */
public class Ability110_Swarm implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_FLOWERS = Patch.ofInt(110, "right F flower", "max_flowers", 12, "꽃 최대 개수");
    private static final Patch.Val RANGE = Patch.of(110, "right F flower", "range", 40, "꽃을 만들 수 있는 거리 — 임의로 정한 값");
    private static final Patch.Val FLOWER_HP = Patch.of(110, "right F flower", "flower_hp", 0.5, "꽃 체력 = 시전자 최대 체력 비율");
    private static final Patch.Val FLOWER_CAP = Patch.of(110, "right F flower", "flower_cap", 0.25, "한 번에 받는 피해 한도 = 시전자 최대 체력 비율");
    private static final Patch.Val SPEED = Patch.of(110, "swarm", "speed", 6.0, "이동 속도 (초당 m) — 임의로 정한 값");
    private static final Patch.Val MAX_DROP = Patch.of(110, "swarm", "max_drop", 3.0, "한 번에 내려가는 높이 — 임의로 정한 값");
    private static final Patch.Val MAX_NODES = Patch.ofInt(110, "swarm", "max_nodes", 4000, "길찾기 한 번에 살펴보는 칸 수 (서버 부담)");
    private static final Patch.Val RECALL_COOLDOWN = Patch.of(110, "sit Q recall", "recall_cooldown", 7, "회수 뒤 다시 만들기까지");
    private static final Patch.Val QUIT_COOLDOWN = Patch.of(110, "sit Q recall", "quit_cooldown", 15, "곤충이 있을 때 나갔다 들어오면");
    // ===== 여기까지 =====
    private static final double CLIMB = 1.05;                // 한 칸까지 오름
    private static final double BODY_HALF = 0.3, BODY_HEIGHT = 1.2;   // 길찾기 몸 크기 : 폭 1칸 · 높이 2칸 틈까지 지나감
    private static final int CHECK_TICKS = 5;                // 길이 그대로인지 보는 간격
    private static final long GUI_DROP_MS = 100, AFTER_RECALL_MS = 500;
    private static final String TAG = "cookie_swarm_flower";
    private static final NamespacedKey[] MODELS = {
            new NamespacedKey("cookie_swarm", "swarm_a"), new NamespacedKey("cookie_swarm", "swarm_b"), new NamespacedKey("cookie_swarm", "swarm_c")};
    private static final Vector3f CENTER = new Vector3f(8, 8, 8);
    private static final Particle.DustOptions BLUE = new Particle.DustOptions(Color.fromRGB(96, 150, 245), 0.55f);
    private static final Particle.DustOptions PALE = new Particle.DustOptions(Color.fromRGB(205, 228, 255), 0.4f);

    /** 서 있을 수 있는 자리 : 칸 + 실제 발 높이 */
    private record Node(int x, int y, int z, double h) {
        Vector point() {
            return new Vector(x + 0.5, h, z + 0.5);
        }

        boolean sameCell(Node o) {
            return o != null && x == o.x && y == o.y && z == o.z;
        }
    }

    private static final class Flower {
        Node node;
        Location at;
        Pig body;
        BlockDisplay look;
        double cap;
        boolean gone;
    }

    private static final class Swarm {
        World world;
        Vector pos;                                     // 바닥 가운데
        final List<Flower> flowers = new ArrayList<>();
        List<Node> path = new ArrayList<>();            // 앞으로 지날 자리
        Flower target;                                  // path 가 향하는 꽃
        final ItemDisplay[] look = new ItemDisplay[MODELS.length];
        final Vector[] sway = new Vector[MODELS.length];
        final Vector[] swayTo = new Vector[MODELS.length];
        int tick;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey ownerKey;
    private final Map<UUID, Swarm> swarms = new HashMap<>();
    private final Map<UUID, Flower> bodies = new HashMap<>();       // 꽃의 몸 → 꽃
    private final Map<UUID, Long> recalledAt = new HashMap<>();
    private final Map<UUID, Long> invClick = new HashMap<>();
    private final Set<UUID> quitWith = new HashSet<>();             // 곤충이 있을 때 나감

    public Ability110_Swarm(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.ownerKey = new NamespacedKey(plugin, "swarm_flower_owner");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 110;
    }

    @Override
    public String name() {
        return "곤충 무리";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private static double maxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    // =========================================================================
    // 우클릭 + F : 꽃
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (!AbilityUtil.isAttackCombo(m, p)) return false;
        plant(p, m);
        return true;
    }

    private void plant(Player p, AbilityManager m) {
        Swarm s = swarms.get(p.getUniqueId());
        if (s == null && !m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        if (s != null && s.flowers.size() >= MAX_FLOWERS.i()) {
            m.flashError(p, "꽃은 " + MAX_FLOWERS.i() + "개까지 만들 수 있습니다");
            return;
        }
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        RayTraceResult hit = w.rayTraceBlocks(eye, eye.getDirection(), RANGE.d(), FluidCollisionMode.ALWAYS, true);
        if (hit == null || hit.getHitBlock() == null || hit.getHitBlockFace() != BlockFace.UP || hit.getHitBlock().isLiquid()) {
            m.flashError(p, "바닥에만 만들 수 있습니다");
            return;
        }
        Vector at = hit.getHitPosition();
        Node goal = nodeNear(w, at.getBlockX(), (int) Math.floor(at.getY() + 0.01), at.getBlockZ(), 0, 1);
        if (goal == null) {
            m.flashError(p, "곤충이 갈 수 없는 곳입니다");
            return;
        }
        Node from;
        if (s == null) {
            Location g = AbilityUtil.groundBelow(p.getLocation(), 10);
            from = g == null ? nodeUnder(w, p.getLocation().toVector(), 10) : nodeUnder(w, g.toVector().add(new Vector(0, 0.01, 0)), 2);
            if (from == null) from = nodeUnder(w, p.getLocation().toVector(), 10);      // 물 · 용암 위
        } else if (!s.flowers.isEmpty()) {
            from = s.flowers.getLast().node;
            for (Flower f : s.flowers) {
                if (!f.node.sameCell(goal)) continue;
                m.flashError(p, "이미 꽃이 있습니다");
                return;
            }
        } else {
            from = nodeUnder(w, s.pos, 3);
        }
        if (from == null || findPath(w, from, goal) == null) {
            m.flashError(p, "곤충이 갈 수 없는 곳입니다");
            return;
        }
        if (s == null) {
            s = spawn(p, from);
            swarms.put(p.getUniqueId(), s);
        }
        s.flowers.add(flower(p, w, goal));
        m.showActionBar(p);
    }

    private Flower flower(Player p, World w, Node n) {
        Flower f = new Flower();
        f.node = n;
        f.at = n.point().toLocation(w);
        double hp = Math.max(1, maxHealth(p) * FLOWER_HP.d());
        f.cap = Math.max(0.5, maxHealth(p) * FLOWER_CAP.d());
        f.body = w.spawn(f.at, Pig.class, b -> {
            b.addScoreboardTag(TAG);
            b.getPersistentDataContainer().set(ownerKey, PersistentDataType.STRING, p.getUniqueId().toString());
            b.setPersistent(false);
            b.setRemoveWhenFarAway(false);
            b.setAdult();
            b.setAgeLock(true);
            b.setAI(false);
            b.setGravity(false);
            b.setSilent(true);
            b.setInvisible(true);
            b.setCollidable(false);
            AttributeInstance a = b.getAttribute(Attribute.MAX_HEALTH);
            if (a != null) a.setBaseValue(hp);
            b.setHealth(hp);
        });
        float k = 1.1f;
        f.look = w.spawn(f.at, BlockDisplay.class, d -> {
            d.setPersistent(false);
            d.setBlock(Material.BLUE_ORCHID.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(new Transformation(new Vector3f(-k / 2, 0, -k / 2), new Quaternionf(), new Vector3f(k), new Quaternionf()));
        });
        bodies.put(f.body.getUniqueId(), f);
        w.playSound(f.at, Sound.BLOCK_AZALEA_LEAVES_PLACE, 1f, 1.3f);
        w.playSound(f.at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.5f);
        w.spawnParticle(Particle.DUST, f.at.clone().add(0, 0.5, 0), 14, 0.3, 0.3, 0.3, 0, BLUE);
        return f;
    }

    /** 꽃 없애기 (목록에서는 부른 쪽이 뺌) */
    private void breakFlower(Flower f, boolean effect) {
        if (f.gone) return;
        f.gone = true;
        bodies.remove(f.body.getUniqueId());
        if (!f.body.isDead()) f.body.remove();
        f.look.remove();
        if (!effect) return;
        World w = f.at.getWorld();
        w.playSound(f.at, Sound.BLOCK_AZALEA_LEAVES_BREAK, 1f, 1.1f);
        w.spawnParticle(Particle.BLOCK, f.at.clone().add(0, 0.5, 0), 16, 0.25, 0.3, 0.25, 0, Material.BLUE_ORCHID.createBlockData());
    }

    private void breakAll(Swarm s, boolean effect) {
        for (Flower f : s.flowers) breakFlower(f, effect);
        s.flowers.clear();
        s.target = null;
        s.path = new ArrayList<>();
    }

    // =========================================================================
    // 꽃이 맞음
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onFlowerHurt(EntityDamageEvent event) {
        Flower f = bodies.get(event.getEntity().getUniqueId());
        if (f == null) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c == EntityDamageEvent.DamageCause.KILL || c == EntityDamageEvent.DamageCause.VOID) return;
        if (event.getDamageSource().getCausingEntity() == null) {       // 불 · 낙하 · 질식 등은 X
            event.setCancelled(true);
            return;
        }
        double fin = event.getFinalDamage();
        if (fin > f.cap) event.setDamage(event.getDamage() * f.cap / fin);
        World w = f.at.getWorld();
        w.playSound(f.at, Sound.BLOCK_GRASS_BREAK, 1f, 1.3f);
        w.spawnParticle(Particle.BLOCK, f.at.clone().add(0, 0.5, 0), 6, 0.2, 0.25, 0.2, 0, Material.BLUE_ORCHID.createBlockData());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onFlowerDeath(EntityDeathEvent event) {
        Flower f = bodies.get(event.getEntity().getUniqueId());
        if (f == null) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        for (Swarm s : swarms.values()) s.flowers.remove(f);
        breakFlower(f, true);
        Bukkit.getScheduler().runTask(plugin, () -> event.getEntity().remove());      // 쓰러지는 연기 X
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (event.getTarget() != null && event.getTarget().getScoreboardTags().contains(TAG)) event.setCancelled(true);
    }

    /** 당근 · 끈 · 안장 등 X */
    @EventHandler(ignoreCancelled = true)
    public void onClickFlower(PlayerInteractEntityEvent event) {
        if (event.getRightClicked().getScoreboardTags().contains(TAG)) event.setCancelled(true);
    }

    // =========================================================================
    // 앉기 + Q : 회수
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p && owns(p)) invClick.put(p.getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!p.isSneaking() || !owns(p)) return;
        long now = System.currentTimeMillis();
        if (now - invClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_MS) return;       // 인벤토리 창에서 버린 것
        if (now - recalledAt.getOrDefault(p.getUniqueId(), 0L) <= AFTER_RECALL_MS) {       // 연달아 눌러서 무기를 버리지 않게
            event.setCancelled(true);
            return;
        }
        if (!swarms.containsKey(p.getUniqueId())) return;
        event.setCancelled(true);
        recalledAt.put(p.getUniqueId(), now);
        recall(p);
    }

    /** 사라지고 쿨타임 */
    private void recall(Player p) {
        Swarm s = swarms.remove(p.getUniqueId());
        if (s == null) return;
        vanish(s, true);
        AbilityManager m = plugin.getAbilityManager();
        m.setCooldown(p, Cool.AB, RECALL_COOLDOWN.d());
        m.showActionBar(p);
    }

    private void vanish(Swarm s, boolean effect) {
        breakAll(s, effect);
        for (ItemDisplay d : s.look) PackModel.remove(d);
        if (!effect) return;
        Location at = s.pos.toLocation(s.world).add(0, 0.6, 0);
        s.world.playSound(at, Sound.ENTITY_BEE_POLLINATE, 1f, 1.4f);
        s.world.spawnParticle(Particle.DUST, at, 50, 0.6, 0.35, 0.6, 0, BLUE);
    }

    // =========================================================================
    // 곤충 : 생성 · 매 틱
    // =========================================================================

    private Swarm spawn(Player p, Node from) {
        Swarm s = new Swarm();
        s.world = p.getWorld();
        s.pos = from.point();
        for (int i = 0; i < MODELS.length; i++) {
            s.sway[i] = new Vector();
            s.swayTo[i] = new Vector();
            s.look[i] = PackModel.spawn(center(s), MODELS[i], new Quaternionf(), new Vector(), CENTER, 1f, true);
        }
        Location at = center(s);
        s.world.playSound(at, Sound.ENTITY_BEE_LOOP_AGGRESSIVE, 1f, 1.5f);
        s.world.spawnParticle(Particle.DUST, at, 40, 0.6, 0.35, 0.6, 0, PALE);
        return s;
    }

    private static Location center(Swarm s) {
        return s.pos.toLocation(s.world).add(0, 0.62, 0);
    }

    private void tickAll() {
        if (swarms.isEmpty()) return;
        for (Map.Entry<UUID, Swarm> en : new ArrayList<>(swarms.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            Swarm s = en.getValue();
            if (p == null) continue;
            if (p.getWorld() != s.world || !loaded(s.world, s.pos.getBlockX(), s.pos.getBlockZ()) || !s.look[0].isValid()) {
                recall(p);                                       // 다른 세계로 감 · 너무 멀어서 지형이 내려감
                continue;
            }
            s.tick++;
            tickFlowers(s);
            tickMove(p, s);
            if (swarms.get(en.getKey()) == s) draw(s);
        }
    }

    private void tickFlowers(Swarm s) {
        boolean check = s.tick % CHECK_TICKS == 0;
        for (Flower f : new ArrayList<>(s.flowers)) {
            boolean floor = !check || !loaded(s.world, f.node.x, f.node.z) || same(f.node, node(s.world, f.node.x, f.node.y, f.node.z));
            if (!f.body.isValid() || !floor) {                   // 바닥이 사라졌거나 막힘
                s.flowers.remove(f);
                breakFlower(f, true);
                continue;
            }
            if (f.body.getLocation().distanceSquared(f.at) > 0.01) f.body.teleport(f.at);      // 당기기 · 넉백 X
        }
    }

    private void tickMove(Player p, Swarm s) {
        Node here = nodeUnder(s.world, s.pos, 0.6);
        if (here == null) {                                      // 발밑이 사라짐 → 떨어짐
            s.pos.setY(s.pos.getY() - 0.5);
            s.target = null;
            s.path = new ArrayList<>();
            if (s.pos.getY() < s.world.getMinHeight()) recall(p);
            return;
        }
        if (s.flowers.isEmpty()) {
            s.target = null;
            if (!s.path.isEmpty()) s.path = new ArrayList<>();
            s.pos.setY(s.pos.getY() + (here.h - s.pos.getY()) * 0.4);
            return;
        }
        Flower next = s.flowers.getFirst();
        boolean again = s.target != next;
        if (!again && s.tick % CHECK_TICKS == 0) {               // 길의 블록이 바뀌었는지
            for (Node n : s.path) {
                if (same(n, node(s.world, n.x, n.y, n.z))) continue;
                again = true;
                break;
            }
        }
        if (again) {
            List<Node> path = findPath(s.world, here, next.node);
            if (path == null) {                                  // 못 감 → 남은 꽃이 모두 부서짐
                breakAll(s, true);
                plugin.getAbilityManager().flashError(p, "곤충이 갈 길이 막혔습니다");
                return;
            }
            s.target = next;
            s.path = path;
        }
        double left = SPEED.d() / 20;
        while (left > 1e-6 && !s.path.isEmpty()) {
            Vector to = s.path.getFirst().point(), d = to.clone().subtract(s.pos);
            double len = d.length();
            if (len <= left) {
                s.pos = to;
                s.path.removeFirst();
                left -= len;
            } else {
                s.pos.add(d.multiply(left / len));
                left = 0;
            }
        }
        if (s.path.isEmpty()) {                                  // 도착
            s.flowers.remove(next);
            breakFlower(next, true);
            s.target = null;
            s.world.playSound(center(s), Sound.ENTITY_BEE_POLLINATE, 0.9f, 1.2f);
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    /** 모델 3장을 따로 흔들기 + 파티클 조금 */
    private void draw(Swarm s) {
        Location at = center(s);
        ThreadLocalRandom r = ThreadLocalRandom.current();
        for (int i = 0; i < s.look.length; i++) {
            if ((s.tick + i * 3) % 9 == 0) s.swayTo[i] = new Vector(r.nextDouble(-0.09, 0.09), r.nextDouble(-0.06, 0.06), r.nextDouble(-0.09, 0.09));
            s.sway[i].add(s.swayTo[i].clone().subtract(s.sway[i]).multiply(0.18));
            PackModel.move(s.look[i], at, new Quaternionf().rotateY((float) (Math.PI / 2 * i)), s.sway[i], CENTER, 1f);
        }
        if (s.tick % 2 == 0) {
            for (int i = 0; i < 3; i++) {
                Location pt = at.clone().add(r.nextDouble(-1, 1), r.nextDouble(-0.6, 0.6), r.nextDouble(-1, 1));
                s.world.spawnParticle(Particle.DUST, pt, 1, 0, 0, 0, 0, i == 0 ? PALE : BLUE);
            }
        }
        if (s.tick % 40 == 1) s.world.playSound(at, Sound.ENTITY_BEE_LOOP, 0.35f, 1.7f);
    }

    // =========================================================================
    // 길찾기 (바닥)
    // =========================================================================

    private static boolean loaded(World w, int x, int z) {
        return w.isChunkLoaded(x >> 4, z >> 4);
    }

    private static boolean same(Node a, Node b) {
        return b != null && Math.abs(a.h - b.h) < 0.01;
    }

    private static boolean wet(Block b) {
        return b.isLiquid() || b.getType() == Material.BUBBLE_COLUMN || b.getBlockData() instanceof Waterlogged wl && wl.isWaterlogged();
    }

    /** 이 블록이 막는 높이 (0 = 안 막음, 울타리 1.5) */
    private static double top(Block b) {
        if (b.isEmpty()) return 0;
        double t = 0;
        for (BoundingBox bb : b.getCollisionShape().getBoundingBoxes()) t = Math.max(t, bb.getMaxY());
        return t;
    }

    private static boolean free(World w, double x, double y, double z) {
        return !w.hasCollisionsIn(new BoundingBox(x - BODY_HALF, y + 0.02, z - BODY_HALF, x + BODY_HALF, y + BODY_HEIGHT, z + BODY_HALF));
    }

    /** 그 칸에 서 있을 수 있으면 자리, 아니면 null. 물 · 용암 · 가루눈 속 X, 그 위는 O */
    private static Node node(World w, int x, int y, int z) {
        if (y <= w.getMinHeight() || y >= w.getMaxHeight() - 1 || !loaded(w, x, z)) return null;
        Block b = w.getBlockAt(x, y, z);
        if (wet(b) || b.getType() == Material.POWDER_SNOW) return null;
        double t = top(b);
        if (t >= 0.999) return null;                             // 꽉 찬 블록 · 울타리
        if (t <= 0) {
            Block under = b.getRelative(BlockFace.DOWN);
            boolean surface = under.isLiquid() || under.getType() == Material.BUBBLE_COLUMN || under.getType() == Material.POWDER_SNOW;
            double ut = top(under);
            if (!surface && (ut < 0.999 || ut > 1.001)) return null;
        }
        return free(w, x + 0.5, y + t, z + 0.5) ? new Node(x, y, z, y + t) : null;
    }

    /** y 에서 up 칸 위 ~ down 칸 아래까지 처음 나오는 자리 */
    private static Node nodeNear(World w, int x, int y, int z, int up, int down) {
        for (int yy = y + up; yy >= y - down; yy--) {
            Node n = node(w, x, yy, z);
            if (n != null) return n;
        }
        return null;
    }

    /** 지금 위치 아래 depth 안의 자리. 몸이 걸친 옆 칸도 봄 */
    private static Node nodeUnder(World w, Vector at, double depth) {
        Node best = null;
        double near = Double.MAX_VALUE;
        int bx = at.getBlockX(), bz = at.getBlockZ(), by = (int) Math.floor(at.getY() + 1.1);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                double ox = Math.abs(bx + dx + 0.5 - at.getX()), oz = Math.abs(bz + dz + 0.5 - at.getZ());
                if (ox > 0.85 || oz > 0.85) continue;
                for (int y = by; y >= at.getY() - depth - 1; y--) {
                    Node n = node(w, bx + dx, y, bz + dz);
                    if (n == null || n.h > at.getY() + CLIMB || n.h < at.getY() - depth) continue;
                    double d = ox * ox + oz * oz + Math.abs(n.h - at.getY()) * 0.5;
                    if (d < near) {
                        near = d;
                        best = n;
                    }
                    break;
                }
            }
        }
        return best;
    }

    private static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | (y & 0xFFFL);
    }

    private static final class Step {
        final Node n;
        Step from;
        double g;
        boolean done;

        Step(Node n) {
            this.n = n;
        }
    }

    private record Open(Step s, double f) {}

    private static double guess(Node a, Node b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** from → goal 로 지날 자리 (from 포함 X). 못 가면 null, 이미 거기면 빈 목록 */
    private static List<Node> findPath(World w, Node from, Node goal) {
        List<Node> out = new ArrayList<>();
        if (from.sameCell(goal)) {
            out.add(goal);
            return out;
        }
        Map<Long, Node> cells = new HashMap<>();                 // 이번 길찾기 동안 본 칸 (null = 못 섬)
        Map<Long, Step> steps = new HashMap<>();
        PriorityQueue<Open> open = new PriorityQueue<>((a, b) -> Double.compare(a.f, b.f));
        Step first = new Step(from);
        steps.put(key(from.x, from.y, from.z), first);
        open.add(new Open(first, guess(from, goal)));
        int drop = (int) Math.ceil(MAX_DROP.d()), seen = 0;
        while (!open.isEmpty() && seen < MAX_NODES.i()) {
            Step s = open.poll().s;
            if (s.done) continue;
            s.done = true;
            seen++;
            if (s.n.sameCell(goal)) {
                for (Step k = s; k.from != null; k = k.from) out.addFirst(k.n);
                return out;
            }
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dz == 0) continue;
                    for (int y = s.n.y + 1; y >= s.n.y - drop; y--) {
                        int x = s.n.x + dx, z = s.n.z + dz;
                        long k = key(x, y, z);
                        Node n = cells.get(k);
                        if (n == null && !cells.containsKey(k)) cells.put(k, n = node(w, x, y, z));
                        if (n == null) continue;
                        double rise = n.h - s.n.h;
                        if (rise > CLIMB) continue;
                        if (rise < -MAX_DROP.d()) break;
                        if (!canStep(w, s.n, n, dx, dz)) break;
                        Step to = steps.computeIfAbsent(k, q -> new Step(cells.get(q)));
                        double g = s.g + Math.sqrt(dx * dx + dz * dz) + Math.abs(rise) * 0.4;
                        if (!to.done && (to.from == null && to != first || g < to.g)) {
                            to.from = s;
                            to.g = g;
                            open.add(new Open(to, g + guess(n, goal)));
                        }
                        break;                                   // 가장 위의 자리 하나만
                    }
                }
            }
        }
        return null;
    }

    /** 이웃 칸으로 넘어갈 때 막히지 않는지 : 높은 쪽 높이로 몸이 지나가는지, 대각선은 양옆도 */
    private static boolean canStep(World w, Node a, Node b, int dx, int dz) {
        double h = Math.max(a.h, b.h);
        double ax = a.x + 0.5, az = a.z + 0.5;
        if (b.h > a.h && !free(w, ax, h, az)) return false;
        if (a.h > b.h && !free(w, ax + dx, h, az + dz)) return false;
        if (!free(w, ax + dx * 0.5, h, az + dz * 0.5)) return false;
        return dx == 0 || dz == 0 || free(w, ax + dx, h, az) && free(w, ax, h, az + dz);
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        if (swarms.containsKey(p.getUniqueId())) m.showActionBar(p);
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        Swarm s = swarms.get(p.getUniqueId());
        if (s != null) {
            return Component.text("꽃 " + s.flowers.size() + "/" + MAX_FLOWERS.i(), NamedTextColor.AQUA)
                    .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                    .append(Component.text(s.flowers.isEmpty() ? "곤충 대기 중" : "곤충 이동 중", NamedTextColor.WHITE))
                    .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                    .append(Component.text("앉기 + Q : 회수", NamedTextColor.GRAY));
        }
        if (m.isReady(p, Cool.AB)) return null;
        return Component.text("곤충 " + Cool.format(m.get(p, Cool.AB)) + "s", NamedTextColor.GRAY);
    }

    @Override
    public boolean inUse(Player p) {
        return swarms.containsKey(p.getUniqueId());
    }

    @Override
    public void clear(UUID uuid) {
        Swarm s = swarms.remove(uuid);
        if (s != null) vanish(s, false);
        quitWith.remove(uuid);
        recalledAt.remove(uuid);
        invClick.remove(uuid);
    }

    /** 나가면 사라짐 → 들어올 때 쿨타임 */
    @Override
    public void onQuit(UUID uuid) {
        Swarm s = swarms.remove(uuid);
        if (s != null) {
            vanish(s, true);
            quitWith.add(uuid);
        }
        recalledAt.remove(uuid);
        invClick.remove(uuid);
    }

    @Override
    public void onRejoin(Player p, long offlineMs) {
        if (owns(p) && quitWith.remove(p.getUniqueId())) plugin.getAbilityManager().setCooldown(p, Cool.AB, QUIT_COOLDOWN.d());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        recall(event.getEntity());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Swarm s : swarms.values()) vanish(s, false);
        swarms.clear();
    }
}
