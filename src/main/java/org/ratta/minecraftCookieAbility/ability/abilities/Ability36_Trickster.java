package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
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
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 36번 - 사기꾼   (주무기: 곡괭이)
 *   패시브 : 곡괭이로 때리면 같은 등급의 검 공격력으로 들어감
 *   [곡괭이 + 우클릭 꾹] 차징 0 ~ 5초 (최소 1초, 5초에 "띵!"). 차징 중 좌클릭 → 곡괭이를 던짐 (손도끼와 같은 방식).
 *       차징할수록 더 빠르게 날아감. 엔티티에는 부딪히지 않고 블록에만 꽂힘 (벽·바닥·천장 모두).
 *       벽에 꽂히면 → 이어진 벽(꺾여 들어가는 벽 포함)이 가로 40m(±20m)·위아래 3m 범위로 터지며
 *                (꽂힌 곳에서부터 벽 전체로 퍼져 나가는 돌 파편 이펙트). 바닥(땅)에 꽂히면 터지지 않음.
 *                그 블록들에서 3m 안의 엔티티에게 피해: 꽂힐 때 공격력 50%, 회수할 때 130%
 *       꽂힌 채 최대 6초. 꽂힌 뒤 1초 동안은 회수 불가. 우클릭으로 회수하면 꽂힌 자리에서 같은 폭발이 한 번 더 일어나고 회전하며 돌아옴.
 *   [곡괭이가 나가 있을 때 F] 곡괭이 쪽으로 계속 끌려감. 곡괭이에 닿거나, 1초 동안 막혀 있거나, 3.5초가 지나면 멈추고 회수.
 *       (날아가는 중에도 회수·F 가능)
 *   회수가 끝나면 쿨타임 cool_ab 6초
 */
public class Ability36_Trickster implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MIN_CHARGE = Patch.of(36, "right charge · left throw", "min_charge", 1.0, "MIN_CHARGE");
    private static final Patch.Val MAX_CHARGE = Patch.of(36, "right charge · left throw", "max_charge", 5.0, "MAX_CHARGE");
    private static final Patch.Val MIN_SPEED = Patch.of(36, "right charge · left throw", "min_speed", 1.0, "1초 차징 속도 (블록/틱)");
    private static final Patch.Val MAX_SPEED = Patch.of(36, "right charge · left throw", "max_speed", 3.5, "5초 차징 속도");
    private static final Patch.Val MAX_TRAVEL = Patch.of(36, "right charge · left throw", "max_travel", 150.0, "MAX_TRAVEL");
    private static final Patch.Val STUCK_MS = Patch.ofInt(36, "right charge · left throw", "stuck_ms", 6000, "꽂혀 있는 최대 시간");
    private static final Patch.Val STICK_RATIO = Patch.of(36, "wall blast", "stick_ratio", 0.5, "꽂힐 때 공격력 50%");
    private static final Patch.Val RECALL_RATIO = Patch.of(36, "wall blast", "recall_ratio", 1.3, "회수할 때 공격력 130%");
    private static final Patch.Val BLAST_REACH = Patch.of(36, "wall blast", "blast_reach", 3.0, "블록에서 3m 안");
    private static final Patch.Val BLAST_HALF_WIDTH = Patch.ofInt(36, "wall blast", "blast_half_width", 20, "가로 ±20m (40m)");
    private static final Patch.Val BLAST_HALF_HEIGHT = Patch.ofInt(36, "wall blast", "blast_half_height", 3, "위아래 3m");
    private static final Patch.Val COOLDOWN = Patch.of(36, "right recall", "cooldown", 6.0, "COOLDOWN");
    private static final Patch.Val STUCK_RECALL_LOCK_MS = Patch.ofInt(36, "right recall", "stuck_recall_lock_ms", 1000, "꽂힌 뒤 1초 동안은 회수 불가");
    private static final Patch.Val RETURN_SPEED = Patch.of(36, "right recall", "return_speed", 1.8, "RETURN_SPEED");
    private static final Patch.Val PULL_SPEED = Patch.of(36, "F pull", "pull_speed", 1.2, "PULL_SPEED");
    private static final Patch.Val PULL_MAX_MS = Patch.ofInt(36, "F pull", "pull_max_ms", 3500, "PULL_MAX_MS");
    private static final Patch.Val PULL_STUCK_MS = Patch.ofInt(36, "F pull", "pull_stuck_ms", 1000, "PULL_STUCK_MS");
    // ===== 여기까지 =====
    private static final double GRAVITY = 0.03;
    private static final int BLAST_MAX_BLOCKS = 2500;
    private static final long RECALL_LOCK_MS = 300;
    private static final float SPIN_PER_TICK = 0.7f;

    private enum Phase { FLYING, STUCK, RETURNING }

    private static final class Pick {
        final WaterShot water = new WaterShot(MAX_TRAVEL.d());
        WaterShot returnWater;
        ItemDisplay display;
        ItemStack look;
        World world;
        Vector pos;
        Vector vel;
        Phase phase = Phase.FLYING;
        double travelled;
        long thrownAt;
        long stuckAt;
        Block stuckBlock;
        BlockFace stuckFace;
        float yaw;
        float angle;
        BukkitTask task;
        // 끌려가기
        boolean pulling;
        long pullStart;
        Location pullLast;
        long pullStillSince;
    }

    private static final class State {
        long chargeStart;
        boolean dinged;
        Pick pick;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Set<UUID> noFall = new HashSet<>();

    public Ability36_Trickster(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 36;
    }

    @Override
    public String name() {
        return "사기꾼";
    }

    private static boolean isPickaxe(ItemStack item) {
        return item != null && item.getType().name().endsWith("_PICKAXE");
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static double charge(State s) {
        return Math.min(MAX_CHARGE.d(), (System.currentTimeMillis() - s.chargeStart) / 1000.0);
    }

    // =========================================================================
    // 패시브: 곡괭이 = 같은 등급 검 공격력
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || AbilityUtil.isDealingAbilityDamage()) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (plugin.getAbilityManager().getAbility(p) != this) return;
        ItemStack hand = AbilityUtil.mainHand(p);
        if (!isPickaxe(hand)) return;
        Material sword = Material.matchMaterial(hand.getType().name().replace("_PICKAXE", "_SWORD"));
        if (sword == null) return;
        double diff = weaponAttack(new ItemStack(sword)) - weaponAttack(new ItemStack(hand.getType()));
        event.setDamage(Math.max(0, event.getDamage() + diff));
    }

    private static double weaponAttack(ItemStack item) {
        double sum = 0;
        io.papermc.paper.datacomponent.item.ItemAttributeModifiers mods =
                item.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (mods == null) return 0;
        for (io.papermc.paper.datacomponent.item.ItemAttributeModifiers.Entry en : mods.modifiers()) {
            if (en.attribute() == org.bukkit.attribute.Attribute.ATTACK_DAMAGE
                    && en.modifier().getOperation() == org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) {
                sum += en.modifier().getAmount();
            }
        }
        return sum;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = state(player);
        boolean holding = isPickaxe(AbilityUtil.mainHand(player));
        if (s.pick != null) {
            if (manager.isFreshRightClick(player) && s.pick.phase != Phase.RETURNING
                    && System.currentTimeMillis() - s.pick.thrownAt > RECALL_LOCK_MS
                    && (s.pick.phase != Phase.STUCK || System.currentTimeMillis() - s.pick.stuckAt >= STUCK_RECALL_LOCK_MS.l())) {
                if (s.pick.phase == Phase.STUCK && s.pick.stuckBlock != null && s.pick.stuckFace != BlockFace.UP) {
                    blast(player, s.pick.stuckBlock, s.pick.pos, RECALL_RATIO.d() * s.pick.water.damage(), false); // 회수 시 한 번 더 폭발
                }
                startReturn(s.pick);
            }
            return holding;
        }
        if (!holding) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        if (s.chargeStart == 0 || manager.isFreshRightClick(player)) {
            s.chargeStart = System.currentTimeMillis();
            s.dinged = false;
        }
        manager.showActionBar(player);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.chargeStart == 0 || s.pick != null) return false;
        if (!isPickaxe(AbilityUtil.mainHand(player)) || !manager.isHoldingRightClick(player)) {
            s.chargeStart = 0;
            return false;
        }
        double c = charge(s);
        if (c < MIN_CHARGE.d()) return true;
        throwPick(player, s, c);
        s.chargeStart = 0;
        return true;
    }

    /** 곡괭이가 나가 있을 때 F → 곡괭이 쪽으로 끌려감 */
    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.pick == null) return false;
        Pick k = s.pick;
        if (k.phase != Phase.RETURNING && !k.pulling) {
            k.pulling = true;
            k.pullStart = System.currentTimeMillis();
            k.pullLast = player.getLocation();
            k.pullStillSince = k.pullStart;
            noFall.add(player.getUniqueId());
            player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FISHING_BOBBER_RETRIEVE, 1.0f, 0.7f);
        }
        return true;
    }

    // =========================================================================
    // 차징 감시
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        if (s.chargeStart > 0) {
            boolean still = s.pick == null && isPickaxe(AbilityUtil.mainHand(player)) && manager.isHoldingRightClick(player);
            if (!still) s.chargeStart = 0;
            else if (!s.dinged && charge(s) >= MAX_CHARGE.d()) {
                s.dinged = true;
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 1.0f, 2.0f);
            }
        }
        if (s.chargeStart > 0 || s.pick != null) manager.showActionBar(player);
    }

    // =========================================================================
    // 던지기 · 움직임
    // =========================================================================

    private void throwPick(Player player, State s, double charge) {
        Location eye = player.getEyeLocation();
        double ratio = (charge - MIN_CHARGE.d()) / (MAX_CHARGE.d() - MIN_CHARGE.d());
        double speed = MIN_SPEED.d() + (MAX_SPEED.d() - MIN_SPEED.d()) * ratio;
        Pick k = new Pick();
        k.world = eye.getWorld();
        k.pos = eye.toVector();
        double af = AbilityUtil.arcSlow(player);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(k, af);
        k.vel = eye.getDirection().multiply(speed / af);
        k.yaw = player.getLocation().getYaw() - 90f;
        k.thrownAt = System.currentTimeMillis();
        k.look = AbilityUtil.mainHand(player).clone();
        k.look.setAmount(1);
        k.display = k.world.spawn(eye, ItemDisplay.class, d -> {
            d.setItemStack(k.look);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setRotation(k.yaw, 0);
        });
        s.pick = k;
        UUID uuid = player.getUniqueId();
        k.task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tickPick(uuid, s, k), 1L, 1L);
        k.world.playSound(eye, Sound.ITEM_TRIDENT_THROW, 1.0f, 0.7f);
    }

    private void tickPick(UUID uuid, State s, Pick k) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player == null || !k.display.isValid()) {
            discard(s, k);
            return;
        }
        long now = System.currentTimeMillis();
        if (k.pulling) tickPull(player, s, k, now);
        if (s.pick != k) return;

        switch (k.phase) {
            case RETURNING -> {
                Vector target = player.getEyeLocation().toVector().subtract(new Vector(0, 0.4, 0));
                Vector to = target.subtract(k.pos);
                double dist = to.length();
                if (dist < 1.2 || !player.getWorld().equals(k.world)) {
                    discard(s, k);
                    player.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.0f, 1.2f);
                    plugin.getAbilityManager().setCooldown(player, Cool.AB, COOLDOWN.d());
                    return;
                }
                Vector next = k.pos.clone().add(to.normalize().multiply(Math.min(RETURN_SPEED.d() * k.water.speed() * k.returnWater.speed(), dist)));
                if (!k.returnWater.advance(k.world, k.pos, next) || k.water.speed() * k.returnWater.speed() < WaterShot.MIN_SPEED) {
                    discard(s, k);
                    plugin.getAbilityManager().setCooldown(player, Cool.AB, COOLDOWN.d());
                    return;
                }
                k.pos = next;
                render(k, true);
            }
            case STUCK -> {
                render(k, false);
                if (now - k.stuckAt > STUCK_MS.l() && !k.pulling) startReturn(k); // 6초 지나면 자동 회수
            }
            case FLYING -> {
                Vector move = k.vel.clone().multiply(k.water.speed());
                double len = move.length();
                RayTraceResult hit = len > 1e-4 ? k.world.rayTraceBlocks(k.pos.toLocation(k.world), k.vel, len,
                        FluidCollisionMode.NEVER, true) : null;
                Vector next = hit != null ? hit.getHitPosition() : k.pos.clone().add(move);
                if (!k.water.advance(k.world, k.pos, next)) {
                    if (k.water.speed() < WaterShot.MIN_SPEED) {
                        discard(s, k);
                        plugin.getAbilityManager().setCooldown(player, Cool.AB, COOLDOWN.d());
                        return;
                    }
                    if (k.water.range() < MAX_TRAVEL.d()) {
                        k.pos = next;
                        k.phase = Phase.STUCK;
                        k.stuckAt = now;
                        render(k, true);
                        return;
                    }
                }
                if (hit != null && hit.getHitBlock() != null) {
                    Vector dir = k.vel.clone().normalize();
                    k.pos = hit.getHitPosition().subtract(dir.multiply(0.15));
                    k.phase = Phase.STUCK;
                    k.stuckAt = now;
                    k.stuckBlock = hit.getHitBlock();
                    k.stuckFace = hit.getHitBlockFace();
                    k.world.playSound(k.pos.toLocation(k.world), Sound.ITEM_TRIDENT_HIT_GROUND, 1.0f, 0.8f);
                    render(k, false);
                    if (k.stuckFace != BlockFace.UP) blast(player, k.stuckBlock, k.pos, STICK_RATIO.d() * k.water.damage(), true); // 땅에 꽂히면 안 터짐
                    return;
                }
                k.pos = next;
                k.travelled += len;
                k.vel.multiply(0.99).setY(k.vel.getY() - GRAVITY * AbilityUtil.arcOf(k));
                k.world.spawnParticle(Particle.CRIT, k.pos.toLocation(k.world), 1, 0, 0, 0, 0);
                if (k.travelled >= MAX_TRAVEL.d() || k.pos.getY() < k.world.getMinHeight()) {
                    k.phase = Phase.STUCK; // 멀리 가면 그 자리에 멈춤
                    k.stuckAt = now;
                }
                render(k, true);
            }
        }
    }

    /** F: 곡괭이 쪽으로 끌려감 */
    private void tickPull(Player p, State s, Pick k, long now) {
        Vector to = k.pos.clone().subtract(p.getLocation().add(0, 0.9, 0).toVector());
        if (to.length() <= 1.5 || now - k.pullStart > PULL_MAX_MS.l() || !p.getWorld().equals(k.world)) {
            stopPull(p, k);
            return;
        }
        if (p.getLocation().distanceSquared(k.pullLast) > 0.04) {
            k.pullLast = p.getLocation();
            k.pullStillSince = now;
        } else if (now - k.pullStillSince > PULL_STUCK_MS.l()) {   // 1초 동안 막혀 있음
            stopPull(p, k);
            return;
        }
        p.setVelocity(to.normalize().multiply(PULL_SPEED.d()));
        p.setFallDistance(0);
    }

    private void stopPull(Player p, Pick k) {
        k.pulling = false;
        p.setVelocity(p.getVelocity().multiply(0.3));
        p.setFallDistance(0);
        startReturn(k);
    }

    private void startReturn(Pick k) {
        k.phase = Phase.RETURNING;
        k.returnWater = new WaterShot(2 * MAX_TRAVEL.d());
        k.pulling = false;
        k.world.playSound(k.pos.toLocation(k.world), Sound.ITEM_TRIDENT_RETURN, 1.0f, 1.0f);
    }

    private void discard(State s, Pick k) {
        if (k.task != null) k.task.cancel();
        if (k.display != null) k.display.remove();
        if (s.pick == k) s.pick = null;
    }

    private void render(Pick k, boolean spin) {
        if (spin) k.angle += SPIN_PER_TICK;
        Quaternionf rot = new Quaternionf().rotateZ((float) Math.toRadians(45) + k.angle);
        k.display.setInterpolationDelay(0);
        k.display.setInterpolationDuration(1);
        k.display.setTransformation(new Transformation(new Vector3f(), rot, new Vector3f(1, 1, 1), new Quaternionf()));
        Location loc = k.pos.toLocation(k.world);
        loc.setYaw(k.yaw);
        loc.setPitch(0);
        k.display.teleport(loc);
    }

    // =========================================================================
    // 폭발: 이어진 블록 표면 (가로 ±20m, 위아래 ±3m)
    // =========================================================================

    private void blast(Player owner, Block start, Vector at, double ratio, boolean firstStick) {
        if (start == null) return;
        World world = start.getWorld();
        Set<Long> visited = new HashSet<>();
        List<Block> surface = new ArrayList<>();
        Map<Block, Integer> depth = new HashMap<>();
        Deque<Block> queue = new ArrayDeque<>();
        queue.add(start);
        visited.add(key(start));
        depth.put(start, 0);
        int maxDepth = 0;
        while (!queue.isEmpty() && surface.size() < BLAST_MAX_BLOCKS) {
            Block b = queue.poll();
            // 벽 블록만: 옆(동서남북) 중 한 면이라도 비어 있어야 함 → 위만 비어 있는 땅은 제외
            if (!b.getType().isSolid() || !wallExposed(b)) continue;
            surface.add(b);
            int d = depth.get(b);
            maxDepth = Math.max(maxDepth, d);
            // 대각선까지 이어진 것으로 봄 → 안쪽으로 꺾인 벽 모서리도 이어서 퍼짐
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) continue;
                        Block n = b.getRelative(dx, dy, dz);
                        if (Math.abs(n.getX() - start.getX()) > BLAST_HALF_WIDTH.i() || Math.abs(n.getZ() - start.getZ()) > BLAST_HALF_WIDTH.i()
                                || Math.abs(n.getY() - start.getY()) > BLAST_HALF_HEIGHT.i()) continue;
                        if (visited.add(key(n))) {
                            depth.put(n, d + 1);
                            queue.add(n);
                        }
                    }
                }
            }
        }

        // 꽂힌 곳에서부터 벽 전체로 퍼져 나가는 파편 이펙트
        List<Block> ordered = new ArrayList<>(surface);
        int finalMax = maxDepth;
        new org.bukkit.scheduler.BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                int from = t * 3, to = from + 3;
                for (Block b : ordered) {
                    int d = depth.get(b);
                    if (d < from || d >= to) continue;
                    for (BlockFace f : new BlockFace[]{BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST}) {
                        if (!b.getRelative(f).isPassable()) continue;
                        double x = b.getX() + 0.5 + f.getModX() * 0.6, y = b.getY() + 0.5, z = b.getZ() + 0.5 + f.getModZ() * 0.6;
                        world.spawnParticle(Particle.BLOCK, x, y, z, 4, 0.25, 0.3, 0.25, 0.15, b.getBlockData());
                        if ((d + t) % 4 == 0) world.spawnParticle(Particle.CRIT, x, y, z, 2, 0.2, 0.2, 0.2, 0.1);
                        if (d % 5 == 0) world.spawnParticle(Particle.SMOKE, x, y, z, 1, 0.2, 0.2, 0.2, 0.01);
                    }
                }
                if (t % 3 == 0) world.playSound(start.getLocation(), Sound.BLOCK_STONE_BREAK, 0.8f, 0.6f + t * 0.03f);
                if (++t * 3 > finalMax) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
        Location center = at.toLocation(world);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.2f, 0.9f);
        world.playSound(center, Sound.BLOCK_STONE_BREAK, 1.5f, 0.6f);
        world.spawnParticle(Particle.EXPLOSION, center, 2, 0.5, 0.5, 0.5, 0);

        // 터진 블록들에서 3m 안의 엔티티
        Set<Long> keys = new HashSet<>();
        for (Block b : surface) keys.add(key(b));
        double damage = StatBridge.getAttackDamage(owner) * ratio;
        int r = (int) Math.ceil(BLAST_REACH.d());
        for (LivingEntity e : world.getNearbyLivingEntities(start.getLocation(), BLAST_HALF_WIDTH.i() + r, BLAST_HALF_HEIGHT.i() + r + 2,
                BLAST_HALF_WIDTH.i() + r)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            Location l = e.getLocation();
            boolean near = false;
            for (int dx = -r; dx <= r && !near; dx++) {
                for (int dy = -r; dy <= r + 1 && !near; dy++) {
                    for (int dz = -r; dz <= r && !near; dz++) {
                        if (dx * dx + dy * dy + dz * dz > (BLAST_REACH.d() + 1) * (BLAST_REACH.d() + 1)) continue;
                        if (keys.contains(key(l.getBlockX() + dx, l.getBlockY() + dy, l.getBlockZ() + dz))) near = true;
                    }
                }
            }
            if (!near) continue;
            e.setNoDamageTicks(0);
            try (var look = DamageLook.special(owner, firstStick)) {
                AbilityUtil.abilityDamage(e, damage, owner);
            }
        }
    }

    /** 동서남북 중 한 면이라도 비어 있는 블록 = 벽 표면 */
    private static boolean wallExposed(Block b) {
        return b.getRelative(BlockFace.NORTH).isPassable() || b.getRelative(BlockFace.SOUTH).isPassable()
                || b.getRelative(BlockFace.EAST).isPassable() || b.getRelative(BlockFace.WEST).isPassable();
    }

    private static long key(Block b) {
        return key(b.getX(), b.getY(), b.getZ());
    }

    private static long key(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && noFall.remove(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.pick != null) {
            if (s.pick.phase == Phase.RETURNING) return null;
            return Component.text("회수 - 우클릭 | 끌려가기 - F", NamedTextColor.AQUA);
        }
        if (s != null && s.chargeStart > 0) {
            double c = charge(s);
            if (c >= MAX_CHARGE.d()) return Component.text("차징 완료! 좌클릭으로 던지기", NamedTextColor.GOLD);
            return Component.text("차징 : " + Cool.format(c) + " / " + Cool.format(MAX_CHARGE.d()) + "s",
                    c >= MIN_CHARGE.d() ? NamedTextColor.YELLOW : NamedTextColor.GRAY);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("곡괭이 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null && s.pick != null) discard(s, s.pick);
        noFall.remove(uuid);
    }
}
