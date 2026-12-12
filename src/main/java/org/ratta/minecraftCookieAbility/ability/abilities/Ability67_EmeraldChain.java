package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.scheduler.BukkitRunnable;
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
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 67번 - 에메랄드 사슬 (이름은 임의로 정함)
 *   사용자 모델 emerald_grapple (사슬 고리 1개 = emerald_chain_link 12큐브를 길이만큼 반복, 갈고리 = emerald_hook 94큐브)
 *
 *   패시브 고철박기 : 세 번째 공격마다 공격력 100% 추가 피해. 공격 카운트는 0.4초에 한 번만 오름, 3초 동안 피해를 못 주면 0. UI 없음
 *   [우클릭 + F] 갈고리 그랩 : 바라보는 방향으로 던짐 (내 왼쪽에서 나감). 사거리 12m + 마법 2당 0.5m, 속도 초당 12m + 마법 8당 1m.
 *                엔티티에 맞으면 공격력 10% + 패시브 카운트 1 (0.4초 제한 무시) + 나에게 끌려옴 → 8초 동안 연결 (이동 속도 -50%)
 *                연결 중 : 대상은 나에게서 멀어질 수 없음 (나는 멀어져도 됨). 우클릭 = 크게 한 번 당기기 (3번, 다 쓰면 바로 끝). 쿨타임 7초 (cool_ab, 던질 때)
 *   [앉기 + F] 사슬 그랩 : 같은 스펙, 끝에 갈고리 없음. 지형에 박히면 그 위치로 계속 끌어당겨 매달림 (최대 8초)
 *                매달린 중 좌클릭 = 바라보는 방향으로 크게 날아감 (7m + 마법 1당 0.1m) / F = 놓기. 쿨타임 7초 (cool_ac, 끝난 뒤)
 */
public class Ability67_EmeraldChain implements Ability, Listener {

    // ===== 패시브 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val STACK_BONUS = Patch.of(67, "passive", "stack_bonus", 1.0, "공격력 100%");
    private static final Patch.Val STACK_MAX = Patch.ofInt(67, "passive", "stack_max", 3, "STACK_MAX");
    private static final Patch.Val STACK_GAP_MS = Patch.ofInt(67, "passive", "stack_gap_ms", 400, "STACK_GAP_MS");
    private static final Patch.Val STACK_RESET_MS = Patch.ofInt(67, "passive", "stack_reset_ms", 3000, "STACK_RESET_MS");
    private static final Patch.Val COOLDOWN = Patch.of(67, "right F · sit F", "cooldown", 7.0, "COOLDOWN");
    private static final Patch.Val RANGE_BASE = Patch.of(67, "right F · sit F", "range_base", 12.0, "RANGE_BASE");
    private static final Patch.Val RANGE_PER_2AP = Patch.of(67, "right F · sit F", "range_per_2ap", 0.5, "RANGE_PER_2AP");
    private static final Patch.Val SPEED_BASE = Patch.of(67, "right F · sit F", "speed_base", 12.0, "m/s");
    private static final Patch.Val SPEED_PER_8AP = Patch.of(67, "right F · sit F", "speed_per_8ap", 1.0, "SPEED_PER_8AP");
    private static final Patch.Val HIT_DAMAGE = Patch.of(67, "right F · sit F", "hit_damage", 0.10, "HIT_DAMAGE");
    private static final Patch.Val RETRACT_SPEED = Patch.of(67, "right F · sit F", "retract_speed", 24.0, "돌아오는 속도 m/s — 임의로 정한 값");
    private static final Patch.Val HIT_RADIUS = Patch.of(67, "right F · sit F", "hit_radius", 0.5, "사슬 끝 판정 반지름 — 임의로 정한 값");
    private static final Patch.Val TETHER_TICKS = Patch.ofInt(67, "right F hook", "tether_ticks", 20 * 8, "TETHER_TICKS");
    private static final Patch.Val TETHER_PULLS = Patch.ofInt(67, "right F hook", "tether_pulls", 3, "TETHER_PULLS");
    private static final Patch.Val TETHER_SLOW = Patch.of(67, "right F hook", "tether_slow", 0.5, "이동 속도 -50%");
    private static final Patch.Val TETHER_BREAK = Patch.of(67, "right F hook", "tether_break", 40.0, "이만큼 멀어지면 끊어짐 — 임의로 정한 값");
    private static final Patch.Val HIT_PULL_STOP = Patch.of(67, "right F hook", "hit_pull_stop", 2.5, "맞혔을 때 끌어오기 : 나에게서 이만큼 앞까지 — 임의로 정한 값");
    private static final Patch.Val PULL_STOP = Patch.of(67, "right F hook", "pull_stop", 1.5, "우클릭 당기기 : 나에게서 이만큼 앞까지 — 임의로 정한 값");
    private static final Patch.Val PULL_LIFT = Patch.of(67, "right F hook", "pull_lift", 0.35, "PULL_LIFT");
    private static final Patch.Val HANG_MAX_TICKS = Patch.ofInt(67, "sit F chain", "hang_max_ticks", 20 * 8, "HANG_MAX_TICKS");
    private static final Patch.Val PULL_MAX = Patch.of(67, "sit F chain", "pull_max", 1.1, "끌어당기는 최대 속도 (블록/틱) — 임의로 정한 값");
    private static final Patch.Val LAUNCH_BASE = Patch.of(67, "sit F chain", "launch_base", 7.0, "LAUNCH_BASE");
    private static final Patch.Val LAUNCH_PER_AP = Patch.of(67, "sit F chain", "launch_per_ap", 0.1, "LAUNCH_PER_AP");
    // ===== 여기까지 =====

    // ===== 그랩 =====

    // ===== 모델 =====
    private static final float CHAIN_SCALE = 1.0f;
    private static final float HOOK_SCALE = 1.0f;
    private static final double LINK_PITCH = 6.7693 / 16.0;  // 고리 간격 (블록, 원본 모델 기준)
    private static final double HOOK_LEN = 38.95 / 16.0;     // 갈고리 길이 (블록)


    private enum Phase { OUT, BACK, ANCHORED, TETHER }

    private final class Grapple {
        WaterShot water, returnWater;
        UUID owner;
        boolean hook;                // true = 갈고리 (우클릭+F), false = 사슬 (앉기+F)
        World world;
        Vector tip;                  // 끝 위치
        Vector dir;                  // 날아가는 방향
        double traveled;
        double range;
        double step;                 // 블록/틱
        Phase phase = Phase.OUT;
        Vector anchor, normal;
        int hangTicks;
        ItemDisplay chainRoot, hookRoot;
        final List<BlockDisplay> links = new ArrayList<>();     // 고리 × 12큐브
        final List<BlockDisplay> hookParts = new ArrayList<>();
        int shownLinks = -1;
        // 연결 (갈고리가 맞힌 대상)
        LivingEntity target;
        Vector prevTarget;
        int tetherTicks;
        int pullsLeft;
        BukkitRunnable task;
    }

    private static final class State {
        int stacks;
        long lastCount;
        long lastDamage;
        Grapple hook, chain;
    }

    private final MinecraftCookieAbility plugin;
    private final List<CubeModel.Cube> linkModel, hookModel;
    private final NamespacedKey slowKey;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability67_EmeraldChain(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        linkModel = loadModel("models/emerald_chain_link.txt");
        hookModel = loadModel("models/emerald_hook.txt");
        slowKey = new NamespacedKey(plugin, "emerald_slow");   // 몹 속성 키
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 67;
    }

    @Override
    public String name() {
        return "에메랄드 사슬";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 모델
    // =========================================================================

    /** 모델 읽기 — 공용 CubeModel */
    private List<CubeModel.Cube> loadModel(String path) {
        return CubeModel.load(plugin, path).cubes;
    }

    /** 큐브 변환 — 공용 CubeModel.transform */
    private static Transformation cubeTf(CubeModel.Cube c, Quaternionf base, float scale, Vector3f offset) {
        return CubeModel.transform(c, base, scale, new Vector3f(), offset);
    }

    private static final Transformation HIDDEN = new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(), new Quaternionf());

    private static BlockDisplay spawnPart(Location at, CubeModel.Cube c) {
        return at.getWorld().spawn(at, BlockDisplay.class, d -> {
            BlockData data = c.mat().createBlockData();
            d.setBlock(data);
            d.setPersistent(false);
            if (c.glow()) d.setBrightness(new Display.Brightness(15, 15));
            d.setTransformation(HIDDEN);
        });
    }

    private static ItemDisplay spawnRoot(Location at) {
        return at.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
    }

    /** +Y (모델 위쪽) 을 dir 쪽으로 */
    private static Quaternionf toward(Vector dir) {
        Vector3f d = new Vector3f((float) dir.getX(), (float) dir.getY(), (float) dir.getZ());
        if (d.lengthSquared() < 1e-8) return new Quaternionf();
        return new Quaternionf().rotationTo(new Vector3f(0, 1, 0), d.normalize());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.chain != null && s.chain.phase == Phase.ANCHORED) {   // 매달린 중 F = 놓기
            finish(player, s, s.chain);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {          // 우클릭 + F = 갈고리
            if (s.hook != null) return true;
            if (!manager.isReady(player, Cool.AB)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            if (hookModel.isEmpty() || linkModel.isEmpty()) {
                manager.flashError(player, "그랩 모델을 불러오지 못했습니다");
                return true;
            }
            manager.setCooldown(player, Cool.AB, COOLDOWN.d());
            s.hook = launch(player, true);
            return true;
        }
        if (AbilityUtil.isUtilCombo(player)) {                     // 앉기 + F = 사슬
            if (s.chain != null) return true;
            if (!manager.isReady(player, Cool.AC)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            if (linkModel.isEmpty()) {
                manager.flashError(player, "그랩 모델을 불러오지 못했습니다");
                return true;
            }
            s.chain = launch(player, false);
            return true;
        }
        return false;
    }

    /** 매달린 중 좌클릭 = 바라보는 방향으로 날아감 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.chain == null || s.chain.phase != Phase.ANCHORED) return false;
        finish(player, s, s.chain);
        double dist = LAUNCH_BASE.d() + StatBridge.getMagic(player) * LAUNCH_PER_AP.d();
        Vector look = player.getEyeLocation().getDirection().normalize();
        player.setVelocity(look.multiply(dist / 8.0).add(new Vector(0, 0.15, 0)));
        player.setFallDistance(0);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.0f, 1.2f);
        player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0);
        return true;
    }

    /** 연결 중 우클릭 = 크게 한 번 당기기 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.hook == null || s.hook.phase != Phase.TETHER) return false;
        if (!manager.isFreshRightClick(player)) return true;   // 꾹 누르는 동안 반복 X
        Grapple g = s.hook;
        if (g.target == null || !g.target.isValid()) return true;
        knockToward(g.target, player.getLocation().toVector(), PULL_STOP.d(), PULL_LIFT.d());
        g.pullsLeft--;
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_CHAIN_BREAK, 1.2f, 0.7f);
        player.getWorld().playSound(g.target.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.2f, 0.8f);
        if (g.pullsLeft <= 0) {
            finish(player, s, g);                              // 다 당기면 바로 끝 (이번 당김은 그대로 날아옴)
        } else {
            manager.showActionBar(player);
        }
        return true;
    }

    // =========================================================================
    // 그랩
    // =========================================================================

    /** 손 위치 : 눈 0.4 아래, 왼쪽 0.35 */
    private static Vector hand(Player p) {
        Vector left = AbilityUtil.horizontalRight(p).multiply(-0.35);
        return p.getEyeLocation().toVector().add(new Vector(0, -0.4, 0)).add(left);
    }

    /** 대상을 to 쪽으로 넉백 (to 에서 stop m 앞까지 가도록) */
    private static void knockToward(LivingEntity e, Vector to, double stop, double lift) {
        Vector diff = to.clone().subtract(e.getLocation().toVector());
        double dist = Math.max(0, Math.hypot(diff.getX(), diff.getZ()) - stop);
        Cc.push(e, Cc.Type.PULL, AbilityUtil.knockback(diff, dist, lift));
    }

    private Grapple launch(Player p, boolean hook) {
        Grapple g = new Grapple();
        g.owner = p.getUniqueId();
        g.hook = hook;
        g.world = p.getWorld();
        g.tip = hand(p);
        g.dir = p.getEyeLocation().getDirection().normalize();
        double ap = StatBridge.getMagic(p);
        g.range = RANGE_BASE.d() + Math.floor(ap / 2) * RANGE_PER_2AP.d();
        g.water = new WaterShot(g.range);
        g.step = (SPEED_BASE.d() + Math.floor(ap / 8) * SPEED_PER_8AP.d()) / 20.0;

        Location at = g.tip.toLocation(g.world);
        g.chainRoot = spawnRoot(at);
        int maxLinks = (int) Math.ceil((g.range + 4) / (LINK_PITCH * CHAIN_SCALE)) + 1;
        for (int i = 0; i < maxLinks; i++) {
            for (CubeModel.Cube c : linkModel) {
                BlockDisplay d = spawnPart(at, c);
                g.chainRoot.addPassenger(d);
                g.links.add(d);
            }
        }
        if (hook) {
            g.hookRoot = spawnRoot(at);
            for (CubeModel.Cube c : hookModel) {
                BlockDisplay d = spawnPart(at, c);
                g.hookRoot.addPassenger(d);
                g.hookParts.add(d);
            }
        }
        g.world.playSound(at, Sound.BLOCK_CHAIN_PLACE, 1.0f, 0.8f);
        g.world.playSound(at, Sound.ITEM_TRIDENT_THROW, 0.8f, 1.2f);

        g.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(g.owner);
                State s = states.get(g.owner);
                if (q == null || s == null || q.isDead() || q.getWorld() != g.world || !owns(q)) {
                    if (s != null) finish(q, s, g);
                    else cleanup(g);
                    return;
                }
                tick(q, s, g);
            }
        };
        g.task.runTaskTimer(plugin, 1L, 1L);
        return g;
    }

    private void tick(Player p, State s, Grapple g) {
        Vector hand = hand(p);
        switch (g.phase) {
            case OUT -> {
                double step = Math.min(g.step * g.water.speed(), g.range - g.traveled);
                // 블록
                RayTraceResult blockHit = g.world.rayTraceBlocks(g.tip.toLocation(g.world), g.dir, Math.max(0.01, step),
                        FluidCollisionMode.NEVER, true);
                Vector next = blockHit != null ? blockHit.getHitPosition() : g.tip.clone().add(g.dir.clone().multiply(step));
                boolean active = g.water.advance(g.world, g.tip, next);
                if (g.water.speed() < WaterShot.MIN_SPEED) {
                    finish(p, s, g);
                    return;
                }
                if (!active && g.water.range() < g.range) {
                    g.tip = next;
                    g.phase = Phase.BACK;
                    render(p, g, hand);
                    return;
                }
                // 엔티티
                LivingEntity target = null;
                double best = Double.MAX_VALUE;
                Location mid = g.tip.clone().midpoint(next).toLocation(g.world);
                for (Entity e : g.world.getNearbyEntities(mid, step / 2 + 2, step / 2 + 2, step / 2 + 2)) {
                    if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, e)) continue;
                    if (AbilityUtil.distanceToSegment(g.tip, next, le) > HIT_RADIUS.d()) continue;
                    double d = le.getLocation().toVector().distanceSquared(g.tip);
                    if (d < best) {
                        best = d;
                        target = le;
                    }
                }
                g.traveled += g.tip.distance(next);
                g.tip = next;
                if (target != null) {
                    hitEntity(p, s, target, g.water.damage());
                    if (g.hook && !target.isDead()) startTether(p, g, target);
                    else g.phase = Phase.BACK;
                } else if (blockHit != null) {
                    g.world.playSound(g.tip.toLocation(g.world), Sound.BLOCK_CHAIN_HIT, 1.0f, 0.8f);
                    g.world.spawnParticle(Particle.BLOCK, g.tip.toLocation(g.world), 10, 0.1, 0.1, 0.1, 0,
                            blockHit.getHitBlock() != null ? blockHit.getHitBlock().getBlockData() : Material.STONE.createBlockData());
                    if (g.hook) {
                        g.phase = Phase.BACK;
                    } else {
                        g.phase = Phase.ANCHORED;
                        g.anchor = g.tip.clone();
                        g.normal = blockHit.getHitBlockFace() != null ? blockHit.getHitBlockFace().getDirection() : g.dir.clone().multiply(-1);
                        g.world.playSound(g.tip.toLocation(g.world), Sound.BLOCK_CHAIN_PLACE, 1.2f, 0.6f);
                    }
                } else if (g.traveled >= g.range - 1e-6) {
                    g.phase = Phase.BACK;
                }
            }
            case BACK -> {
                Vector back = hand.clone().subtract(g.tip);
                double d = back.length();
                if (g.returnWater == null) g.returnWater = new WaterShot(g.range + d);
                double step = RETRACT_SPEED.d() / 20.0 * g.water.speed() * g.returnWater.speed();
                if (d <= step + 0.3) {
                    finish(p, s, g);
                    return;
                }
                Vector next = g.tip.clone().add(back.multiply(step / d));
                if (!g.returnWater.advance(g.world, g.tip, next) || g.water.speed() * g.returnWater.speed() < WaterShot.MIN_SPEED) {
                    finish(p, s, g);
                    return;
                }
                g.tip = next;
            }
            case TETHER -> {
                if (!tickTether(p, s, g)) return;
            }
            case ANCHORED -> {
                g.hangTicks++;
                if (g.hangTicks > HANG_MAX_TICKS.i()) {
                    finish(p, s, g);
                    return;
                }
                pull(p, g);
            }
        }
        render(p, g, hand);
    }

    // ===== 연결 =====

    private void startTether(Player p, Grapple g, LivingEntity target) {
        g.phase = Phase.TETHER;
        g.target = target;
        g.tetherTicks = 0;
        g.pullsLeft = TETHER_PULLS.i();
        knockToward(target, p.getLocation().toVector(), HIT_PULL_STOP.d(), PULL_LIFT.d());
        g.prevTarget = target.getLocation().toVector();
        slow(target, true);
        g.tip = target.getLocation().toVector().add(new Vector(0, target.getHeight() / 2, 0));
        p.getWorld().playSound(target.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.2f, 1.0f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 연결 한 틱. false = 끝남 */
    private boolean tickTether(Player p, State s, Grapple g) {
        LivingEntity t = g.target;
        g.tetherTicks++;
        if (t == null || !t.isValid() || t.isDead() || t.getWorld() != g.world || g.tetherTicks > TETHER_TICKS.i()
                || t.getLocation().distance(p.getLocation()) > TETHER_BREAK.d()) {
            finish(p, s, g);
            return false;
        }
        // 대상은 나에게서 멀어질 수 없음 : 지금 내 위치에서 대상의 지난 위치까지 (수평) 거리를 넘으면 되돌림
        Vector me = p.getLocation().toVector();
        Location cur = t.getLocation();
        double allowed = Math.hypot(g.prevTarget.getX() - me.getX(), g.prevTarget.getZ() - me.getZ());
        double dx = cur.getX() - me.getX(), dz = cur.getZ() - me.getZ();
        double now = Math.hypot(dx, dz);
        if (now > allowed + 0.02 && now > 1e-4) {
            Location fixed = cur.clone();
            fixed.setX(me.getX() + dx / now * allowed);
            fixed.setZ(me.getZ() + dz / now * allowed);
            Vector v = t.getVelocity();
            t.teleport(fixed);
            double out = (v.getX() * dx + v.getZ() * dz) / now;      // 바깥쪽 속도는 없앰
            if (out > 0) v.subtract(new Vector(dx / now * out, 0, dz / now * out));
            Cc.push(t, Cc.Type.HOLD, v);
            cur = fixed;
        }
        g.prevTarget = cur.toVector();
        g.tip = cur.toVector().add(new Vector(0, t.getHeight() / 2, 0));
        return true;
    }

    /** 연결된 대상 이동 속도 -50% (플레이어는 공용 PlayerSpeed 로 시야 변화 X, 나머지는 속성) */
    private void slow(LivingEntity e, boolean on) {
        if (e instanceof Player pl) {
            if (on) PlayerSpeed.set(pl, "emerald_slow", 1 - TETHER_SLOW.d(), 1, false);
            else PlayerSpeed.clear(pl, "emerald_slow");
            return;
        }
        AttributeInstance move = e.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move == null) return;
        move.removeModifier(slowKey);
        if (on) move.addModifier(new AttributeModifier(slowKey, -TETHER_SLOW.d(), AttributeModifier.Operation.ADD_SCALAR));
    }

    /** 박힌 곳으로 계속 끌어당겨 매달림 */
    private static void pull(Player p, Grapple g) {
        Vector target;
        if (g.normal.getY() > 0.5) {
            target = g.anchor.clone().add(new Vector(0, 0.05, 0));                    // 바닥에 박힘 → 그 위로
        } else {
            target = g.anchor.clone().add(g.normal.clone().multiply(0.5)).add(new Vector(0, -1.9, 0));   // 벽·천장 → 아래에 매달림
        }
        Vector feet = p.getLocation().toVector();
        Vector diff = target.subtract(feet);
        double d = diff.length();
        Vector v;
        if (d > 0.8) {
            v = diff.normalize().multiply(Math.min(PULL_MAX.d(), 0.3 + d * 0.12));
        } else {
            v = diff.multiply(0.25);
            v.setY(v.getY() + 0.08);                       // 중력 상쇄 (매달린 채 멈춤)
        }
        p.setVelocity(v);
        p.setFallDistance(0);
    }

    private void hitEntity(Player p, State s, LivingEntity target, double damageMult) {
        double atk = StatBridge.getAttackDamage(p);
        double damage = atk * HIT_DAMAGE.d();
        // 패시브 카운트 1 (0.4초 제한 무시), 세 번째면 추가 피해
        if (addStack(s, System.currentTimeMillis(), true)) damage += atk * STACK_BONUS.d();
        AbilityUtil.abilityDamage(target, damage * damageMult, p);
        hitFx(target);
    }

    private static void hitFx(LivingEntity target) {
        target.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, target.getLocation().add(0, target.getHeight() / 2, 0), 12, 0.3, 0.4, 0.3, 0);
        target.getWorld().playSound(target.getLocation(), Sound.BLOCK_CHAIN_HIT, 1.2f, 1.3f);
    }

    /** 사슬 (손 → 끝, 갈고리가 있으면 갈고리 뿌리까지) 과 갈고리 그리기 */
    private void render(Player p, Grapple g, Vector hand) {
        Vector toTip = g.tip.clone().subtract(hand);
        double len = toTip.length();
        Vector dir = len > 1e-4 ? toTip.clone().multiply(1 / len) : g.dir.clone();
        Quaternionf base = toward(dir);

        double hookLen = g.hook ? HOOK_LEN * HOOK_SCALE : 0;
        double chainLen = Math.max(0, len - hookLen);
        double pitch = LINK_PITCH * CHAIN_SCALE;
        int linkCount = linkModel.size();
        int maxLinks = g.links.size() / Math.max(1, linkCount);
        int n = Math.min(maxLinks, (int) Math.floor(chainLen / pitch));

        Location root = hand.toLocation(g.world);
        if (g.chainRoot.isValid()) g.chainRoot.teleport(root);
        Quaternionf twist = new Quaternionf().rotateY((float) Math.toRadians(90));
        for (int i = 0; i < maxLinks; i++) {
            if (i >= n && i >= g.shownLinks) continue;      // 이미 숨겨진 고리
            Quaternionf q = (i % 2 == 0) ? new Quaternionf(base) : new Quaternionf(base).mul(twist);
            Vector3f off = base.transform(new Vector3f(0, (float) (i * pitch), 0));
            for (int k = 0; k < linkCount; k++) {
                BlockDisplay d = g.links.get(i * linkCount + k);
                if (!d.isValid()) continue;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(i < n ? 1 : 0);
                d.setTransformation(i < n ? cubeTf(linkModel.get(k), q, CHAIN_SCALE, off) : HIDDEN);
            }
        }
        g.shownLinks = n;

        if (g.hook && g.hookRoot != null && g.hookRoot.isValid()) {
            // 갈고리 끝 (모델 +Y 맨 위) 이 tip 에 오도록 뿌리를 hookLen 만큼 뒤에
            Vector hookBase = g.tip.clone().subtract(dir.clone().multiply(hookLen));
            g.hookRoot.teleport(hookBase.toLocation(g.world));
            for (int k = 0; k < g.hookParts.size(); k++) {
                BlockDisplay d = g.hookParts.get(k);
                if (!d.isValid()) continue;
                d.setInterpolationDelay(0);
                d.setInterpolationDuration(1);
                d.setTransformation(cubeTf(hookModel.get(k), base, HOOK_SCALE, new Vector3f()));
            }
        }
    }

    /** 그랩 끝 (돌아옴 · 놓음 · 시간 끝) */
    private void finish(Player p, State s, Grapple g) {
        cleanup(g);
        if (s.hook == g) s.hook = null;
        if (s.chain == g) {
            s.chain = null;
            if (p != null) plugin.getAbilityManager().setCooldown(p, Cool.AC, COOLDOWN.d());   // 사슬은 끝난 뒤 쿨타임
        }
        if (p != null) plugin.getAbilityManager().showActionBar(p);
    }

    private void cleanup(Grapple g) {
        if (g.target != null) {
            slow(g.target, false);
            g.target = null;
        }
        if (g.task != null) g.task.cancel();
        g.task = null;
        for (BlockDisplay d : g.links) d.remove();
        g.links.clear();
        for (BlockDisplay d : g.hookParts) d.remove();
        g.hookParts.clear();
        if (g.chainRoot != null) g.chainRoot.remove();
        if (g.hookRoot != null) g.hookRoot.remove();
    }

    // =========================================================================
    // 패시브 고철박기
    // =========================================================================

    /** 카운트 +1. 세 번째면 true 를 돌려주고 0 으로 */
    private static boolean addStack(State s, long now, boolean ignoreGap) {
        if (now - s.lastDamage > STACK_RESET_MS.l()) s.stacks = 0;
        s.lastDamage = now;
        if (!ignoreGap && now - s.lastCount < STACK_GAP_MS.l()) return false;
        s.lastCount = now;
        s.stacks++;
        if (s.stacks >= STACK_MAX.i()) {
            s.stacks = 0;
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || !owns(p)) return;
        if (!(event.getEntity() instanceof LivingEntity target) || target == p) return;
        State s = state(p);
        long now = System.currentTimeMillis();
        if (AbilityUtil.isDealingAbilityDamage() || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) {
            // 다른 피해도 "피해를 줌" 으로는 셈 (3초 초기화 막기)
            if (now - s.lastDamage > STACK_RESET_MS.l()) s.stacks = 0;
            s.lastDamage = now;
            return;
        }
        if (addStack(s, now, false)) {
            event.setDamage(event.getDamage() + StatBridge.getAttackDamage(p) * STACK_BONUS.d());
            target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, target.getHeight() * 0.6, 0), 15, 0.3, 0.3, 0.3, 0.3);
            target.getWorld().playSound(target.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.5f, 1.6f);
        }
    }

    // =========================================================================

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s == null) return;
        if (s.hook != null) finish(event.getPlayer(), s, s.hook);
        if (s.chain != null) finish(event.getPlayer(), s, s.chain);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (State s : states.values()) {
            if (s.hook != null) cleanup(s.hook);
            if (s.chain != null) cleanup(s.chain);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = null;
        if (s != null && s.chain != null && s.chain.phase == Phase.ANCHORED) {
            double left = Math.max(0, (HANG_MAX_TICKS.i() - s.chain.hangTicks) / 20.0);
            bar = Component.text("매달림 " + Cool.format(left) + "s · 좌클릭 날아가기 · F 놓기", NamedTextColor.GREEN);
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        List<Component> parts = new ArrayList<>();
        if (bar != null) parts.add(bar);
        if (s != null && s.hook != null && s.hook.phase == Phase.TETHER) {
            double left = Math.max(0, (TETHER_TICKS.i() - s.hook.tetherTicks) / 20.0);
            parts.add(Component.text("연결 " + Cool.format(left) + "s · 우클릭 당기기 " + s.hook.pullsLeft + "번", NamedTextColor.GREEN));
        }
        if (ab > 0) parts.add(Component.text("갈고리 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        if (ac > 0) parts.add(Component.text("사슬 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component out = parts.get(0);
        for (int i = 1; i < parts.size(); i++) out = out.append(sep).append(parts.get(i));
        return out;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (actionBar(player, manager) != null) manager.showActionBar(player);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        if (s.hook != null) cleanup(s.hook);
        if (s.chain != null) cleanup(s.chain);
    }

    @Override
    public void onQuit(UUID uuid) {
        clear(uuid);
    }
}
