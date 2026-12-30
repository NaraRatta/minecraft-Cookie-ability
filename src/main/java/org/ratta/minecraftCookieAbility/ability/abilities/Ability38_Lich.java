package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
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
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 38번 - 리치
 *   [검을 들고 우클릭 + F] 선택한 주문 시전   [앉기 + F] 주문 전환 (비행 → 해골 → 발광 → 마법사의 손 → ...)
 *   주문마다 쿨타임 40초 (기술가속 적용). 액션바는 선택한 주문이 쿨타임일 때, 또는 전환한 뒤 1초 동안만 표시.
 *
 *   1. 비행의 주문 : 바닥(물·용암 포함)에서 3m 높이를 유지하며 바라보는 방향으로 점점 빨라지며 수평 이동.
 *                   3m 보다 높으면 비행을 끄고 떨어지다가 3m 가 되면 다시 비행, 낮으면 위로 올림.
 *                   최대 5초 + 마법 10당 0.1초, 우클릭을 한 번 더 누르면 종료
 *   2. 해골 마법   : 해골 머리 3개가 부채꼴로 날아감 (최대 15m). 맞은 적에게 3 + 마법 50% 피해
 *   3. 발광 마법   : 커다란 빛의 구체가 일직선으로 날아가며 닿은 모든 엔티티에게 발광 + 실명 2.5초
 *   4. 마법사의 손 : 2초 + 마법 10당 0.1초 동안 블록·엔티티 상호작용 거리 +5m (+ 마법 15당 1m).
 *                   시전할 때 검을 들고 있었다면 조준한 바닥에 큰 검을 내려쳐 반경 2m 에 그 검의 피해(무기 공격력 + 인챈트 + 내 공격력)
 */
public class Ability38_Lich implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val SPELL_COOLDOWN = Patch.of(38, "right F", "spell_cooldown", 40.0, "주문마다 쿨타임");
    private static final Patch.Val FLY_HEIGHT = Patch.of(38, "1 fly", "fly_height", 3.0, "FLY_HEIGHT");
    private static final Patch.Val FLY_BASE = Patch.of(38, "1 fly", "fly_base", 5.0, "FLY_BASE");
    private static final Patch.Val FLY_PER_10AP = Patch.of(38, "1 fly", "fly_per_10ap", 0.1, "FLY_PER_10AP");
    private static final Patch.Val FLY_START_SPEED = Patch.of(38, "1 fly", "fly_start_speed", 0.25, "수평 속도 (블록/틱) — 점점 빨라짐");
    private static final Patch.Val FLY_MAX_SPEED = Patch.of(38, "1 fly", "fly_max_speed", 0.9, "FLY_MAX_SPEED");
    private static final Patch.Val FLY_ACCEL = Patch.of(38, "1 fly", "fly_accel", 0.03, "FLY_ACCEL");
    private static final Patch.Val SKULL_BASE_DAMAGE = Patch.of(38, "2 skull", "skull_base_damage", 3.0, "SKULL_BASE_DAMAGE");
    private static final Patch.Val SKULL_AP_RATIO = Patch.of(38, "2 skull", "skull_ap_ratio", 0.5, "SKULL_AP_RATIO");
    private static final Patch.Val SKULL_RANGE = Patch.of(38, "2 skull", "skull_range", 15.0, "SKULL_RANGE");
    private static final Patch.Val SKULL_SPEED = Patch.of(38, "2 skull", "skull_speed", 1.0, "SKULL_SPEED");
    private static final Patch.Val SKULL_SPREAD_DEG = Patch.of(38, "2 skull", "skull_spread_deg", 18.0, "부채꼴 간격");
    private static final Patch.Val ORB_RADIUS = Patch.of(38, "3 glow", "orb_radius", 2.5, "ORB_RADIUS");
    private static final Patch.Val ORB_RANGE = Patch.of(38, "3 glow", "orb_range", 30.0, "ORB_RANGE");
    private static final Patch.Val ORB_SPEED = Patch.of(38, "3 glow", "orb_speed", 0.8, "ORB_SPEED");
    private static final Patch.Val GLOW_TICKS = Patch.ofInt(38, "3 glow", "glow_ticks", 100, "발광 5초");
    private static final Patch.Val BLIND_TICKS = Patch.ofInt(38, "3 glow", "blind_ticks", 50, "실명 2.5초");
    private static final Patch.Val HAND_BASE = Patch.of(38, "4 hand", "hand_base", 2.0, "HAND_BASE");
    private static final Patch.Val HAND_PER_10AP = Patch.of(38, "4 hand", "hand_per_10ap", 0.1, "HAND_PER_10AP");
    private static final Patch.Val REACH_BASE = Patch.of(38, "4 hand", "reach_base", 5.0, "REACH_BASE");
    private static final Patch.Val REACH_PER_AP = Patch.ofInt(38, "4 hand", "reach_per_ap", 15, "REACH_PER_AP");
    private static final Patch.Val SLAM_RADIUS = Patch.of(38, "4 hand", "slam_radius", 2.0, "SLAM_RADIUS");
    // ===== 여기까지 =====
    private static final long SWITCH_SHOW_MS = 1000;        // 전환 후 액션바 표시 시간
    // 비행
    // 해골
    // 발광
    // 마법사의 손
    private static final float MODEL_FIX_DEG = -135f;       // 검 그림 보정 (20번과 같음)

    private enum Spell {
        FLIGHT("비행의 주문"), SKULL("해골 마법"), GLOW("발광 마법"), HAND("마법사의 손");
        final String label;

        Spell(String label) {
            this.label = label;
        }
    }

    private static final class State {
        Spell selected = Spell.FLIGHT;
        long switchedAt;
        final Map<Spell, Long> readyAt = new HashMap<>();
        // 비행
        long flyUntil;
        double flySpeed;
        boolean flightGranted;
        boolean flyingUp;
        BukkitRunnable flyTask;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey reachKey;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability38_Lich(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.reachKey = new NamespacedKey(plugin, "ability38_reach");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 38;
    }

    @Override
    public String name() {
        return "리치";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    private static double left(State s, Spell sp) {
        return Math.max(0, (s.readyAt.getOrDefault(sp, 0L) - System.currentTimeMillis()) / 1000.0);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);
        if (AbilityUtil.isUtilCombo(player)) {
            s.selected = Spell.values()[(s.selected.ordinal() + 1) % Spell.values().length];
            s.switchedAt = System.currentTimeMillis();
            player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.2f);
            manager.showActionBar(player);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player) || !AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (left(s, s.selected) > 0) {
            manager.showActionBar(player);
            return true;
        }
        double haste = Math.max(-50, Math.min(90, StatBridge.getSkillHaste(player)));
        s.readyAt.put(s.selected, System.currentTimeMillis() + (long) (SPELL_COOLDOWN.d() * (1 - haste / 100.0) * 1000));
        switch (s.selected) {
            case FLIGHT -> startFlight(player, s);
            case SKULL -> skulls(player);
            case GLOW -> glowOrb(player);
            case HAND -> mageHand(player);
        }
        manager.showActionBar(player);
        return true;
    }

    /** 비행 중 우클릭 → 종료 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.flyTask == null) return false;
        if (manager.isFreshRightClick(player)) stopFlight(player, s);
        return true;
    }

    // =========================================================================
    // 1. 비행의 주문
    // =========================================================================

    private void startFlight(Player p, State s) {
        s.flyUntil = System.currentTimeMillis() + (long) ((FLY_BASE.d() + Math.floor(StatBridge.getMagic(p) / 10) * FLY_PER_10AP.d()) * 1000);
        s.flySpeed = FLY_START_SPEED.d();
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PHANTOM_FLAP, 1.0f, 0.8f);
        UUID uuid = p.getUniqueId();
        s.flyTask = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || System.currentTimeMillis() >= s.flyUntil) {
                    if (q != null) stopFlight(q, s);
                    else cancel();
                    return;
                }
                double h = heightAboveGround(q);
                Vector look = AbilityUtil.horizontalForward(q);
                s.flySpeed = Math.min(FLY_MAX_SPEED.d(), s.flySpeed + FLY_ACCEL.d());
                Vector v = look.multiply(s.flySpeed);
                if (h > FLY_HEIGHT.d() + 0.3) {
                    // 3m 보다 높음 → 비행을 끄고 떨어짐
                    if (q.isFlying()) q.setFlying(false);
                    if (s.flightGranted) q.setAllowFlight(false);
                    v.setY(q.getVelocity().getY());
                } else {
                    if (!q.getAllowFlight()) {
                        q.setAllowFlight(true);
                        s.flightGranted = true;
                    }
                    if (!q.isFlying()) q.setFlying(true);
                    v.setY((FLY_HEIGHT.d() - h) * 0.35); // 낮으면 위로, 3m 근처면 유지
                }
                q.setVelocity(v);
                q.setFallDistance(0);
                q.getWorld().spawnParticle(Particle.SOUL, q.getLocation(), 1, 0.2, 0.05, 0.2, 0.01);
            }
        };
        s.flyTask.runTaskTimer(plugin, 0L, 1L);
    }

    private void stopFlight(Player p, State s) {
        if (s.flyTask != null) s.flyTask.cancel();
        s.flyTask = null;
        p.setFlying(false);
        GameMode mode = p.getGameMode();
        if (s.flightGranted || (mode != GameMode.CREATIVE && mode != GameMode.SPECTATOR)) p.setAllowFlight(false);
        s.flightGranted = false;
        p.setFallDistance(0);
        p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 40, 0, false, false));
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.flyTask != null && !event.isFlying()) event.setCancelled(true);
    }

    private static double heightAboveGround(Player p) {
        Location feet = p.getLocation();
        World w = feet.getWorld();
        for (int y = feet.getBlockY(); y >= Math.max(w.getMinHeight(), feet.getBlockY() - 40); y--) {
            Block b = w.getBlockAt(feet.getBlockX(), y, feet.getBlockZ());
            if (b.isLiquid()) return feet.getY() - (y + 1);
            if (!b.isPassable()) return feet.getY() - b.getBoundingBox().getMaxY();
        }
        return 99;
    }

    // =========================================================================
    // 2. 해골 마법
    // =========================================================================

    private void skulls(Player p) {
        AbilityUtil.useWear(p, null);
        World world = p.getWorld();
        Vector look = p.getEyeLocation().getDirection();
        double damage = SKULL_BASE_DAMAGE.d() + StatBridge.getMagic(p) * SKULL_AP_RATIO.d();
        world.playSound(p.getLocation(), Sound.ENTITY_WITHER_SHOOT, 0.8f, 1.4f);
        int side = AbilityUtil.multishot(p) ? 2 : 1;      // 다중 발사 : 해골 3 → 5
        for (int i = -side; i <= side; i++) {
            Vector dir = look.clone().rotateAroundY(Math.toRadians(SKULL_SPREAD_DEG.d() * i)).normalize();
            Location start = p.getEyeLocation().add(dir.clone().multiply(0.8));
            ItemDisplay skull = world.spawn(start, ItemDisplay.class, d -> {
                d.setItemStack(new ItemStack(Material.SKELETON_SKULL));
                d.setPersistent(false);
                d.setTeleportDuration(1);
            });
            UUID ownerId = p.getUniqueId();
            new BukkitRunnable() {
                private final Vector pos = start.toVector();
                private final WaterShot water = new WaterShot(SKULL_RANGE.d());
                private final AbilityUtil.Pierce pierce = new AbilityUtil.Pierce(p);
                private double travelled = 0;

                @Override
                public void run() {
                    Player owner = plugin.getServer().getPlayer(ownerId);
                    if (owner == null || !skull.isValid() || travelled > SKULL_RANGE.d()) {
                        finish();
                        return;
                    }
                    double step = SKULL_SPEED.d() * water.speed();
                    RayTraceResult hit = world.rayTrace(pos.toLocation(world), dir, step, FluidCollisionMode.NEVER, true, 0.4,
                            e -> AbilityUtil.canHit(owner, e) && pierce.fresh(e));
                    Vector next = hit != null ? hit.getHitPosition() : pos.clone().add(dir.clone().multiply(step));
                    if (!water.advance(world, pos, next) && (water.range() < SKULL_RANGE.d() || water.speed() < WaterShot.MIN_SPEED)) {
                        finish();
                        return;
                    }
                    if (hit != null) {
                        if (hit.getHitEntity() instanceof LivingEntity target) {
                            target.setNoDamageTicks(0);
                            AbilityUtil.abilityDamage(target, damage * water.damage() * pierce.mult(), owner, AbilityUtil.Kind.PROJECTILE, pos.clone());
                            world.playSound(target.getLocation(), Sound.ENTITY_SKELETON_HURT, 1.0f, 0.8f);
                            if (pierce.after(target)) {     // 관통 : 계속 날아감
                                travelled += pos.distance(next);
                                pos.copy(next);
                                return;
                            }
                        }
                        world.spawnParticle(Particle.SMOKE, hit.getHitPosition().toLocation(world), 10, 0.2, 0.2, 0.2, 0.02);
                        finish();
                        return;
                    }
                    pos.copy(next);
                    travelled += step;
                    Location at = pos.toLocation(world);
                    at.setDirection(dir);
                    skull.teleport(at);
                    world.spawnParticle(Particle.SOUL_FIRE_FLAME, at, 1, 0.05, 0.05, 0.05, 0.01);
                }

                private void finish() {
                    skull.remove();
                    cancel();
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
    }

    // =========================================================================
    // 3. 발광 마법
    // =========================================================================

    private void glowOrb(Player p) {
        World world = p.getWorld();
        Vector dir = p.getEyeLocation().getDirection();
        Vector start = p.getEyeLocation().toVector().add(dir.clone().multiply(ORB_RADIUS.d()));
        UUID ownerId = p.getUniqueId();
        Set<UUID> hit = new HashSet<>();
        Particle.DustOptions light = new Particle.DustOptions(Color.fromRGB(0xFFF6A8), 1.6f);
        world.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.6f);
        new BukkitRunnable() {
            private final Vector pos = start.clone();
            private final WaterShot water = new WaterShot(ORB_RANGE.d());
            private double travelled = 0;
            private int t = 0;

            @Override
            public void run() {
                Player owner = plugin.getServer().getPlayer(ownerId);
                if (owner == null || travelled > ORB_RANGE.d()) {
                    cancel();
                    return;
                }
                double step = ORB_SPEED.d() * water.speed();
                RayTraceResult wall = world.rayTraceBlocks(pos.toLocation(world), dir, step, FluidCollisionMode.NEVER, true);
                Vector next = pos.clone().add(dir.clone().multiply(step));
                if (!water.advance(world, pos, wall != null ? wall.getHitPosition() : next)
                        && (water.range() < ORB_RANGE.d() || water.speed() < WaterShot.MIN_SPEED)) {
                    cancel();
                    return;
                }
                pos.copy(next);
                travelled += step;
                t++;
                // 큰 구체 (표면 점 + 안쪽 빛)
                for (int i = 0; i < 26; i++) {
                    double u = Math.random() * 2 - 1, a = Math.random() * Math.PI * 2, r = Math.sqrt(1 - u * u);
                    world.spawnParticle(Particle.DUST, pos.getX() + r * Math.cos(a) * ORB_RADIUS.d(), pos.getY() + u * ORB_RADIUS.d(),
                            pos.getZ() + r * Math.sin(a) * ORB_RADIUS.d(), 1, 0, 0, 0, 0, light);
                }
                world.spawnParticle(Particle.END_ROD, pos.toLocation(world), 4, ORB_RADIUS.d() * 0.4, ORB_RADIUS.d() * 0.4, ORB_RADIUS.d() * 0.4, 0.01);
                for (LivingEntity e : world.getNearbyLivingEntities(pos.toLocation(world), ORB_RADIUS.d() + 1)) {
                    if (!AbilityUtil.canHit(owner, e) || !hit.add(e.getUniqueId())) continue;
                    if (AbilityUtil.distanceToBody(pos, e) > ORB_RADIUS.d()) {
                        hit.remove(e.getUniqueId());
                        continue;
                    }
                    e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, GLOW_TICKS.i(), 0));
                    e.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, BLIND_TICKS.i(), 0));
                }
                if (wall != null) {
                    world.spawnParticle(Particle.END_ROD, wall.getHitPosition().toLocation(world), 20, 0.3, 0.3, 0.3, 0.1);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 4. 마법사의 손
    // =========================================================================

    private void mageHand(Player p) {
        double ap = StatBridge.getMagic(p);
        double bonus = REACH_BASE.d() + Math.floor(ap / REACH_PER_AP.i());
        long ticks = Math.round((HAND_BASE.d() + Math.floor(ap / 10) * HAND_PER_10AP.d()) * 20);
        addReach(p, Attribute.BLOCK_INTERACTION_RANGE, bonus);
        addReach(p, Attribute.ENTITY_INTERACTION_RANGE, bonus);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, 1.0f, 1.4f);
        UUID uuid = p.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player q = plugin.getServer().getPlayer(uuid);
            if (q != null) removeReach(q);
        }, ticks);

        ItemStack hand = AbilityUtil.mainHand(p);
        if (!AbilityUtil.isSword(hand)) return;
        AttributeInstance range = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = range == null ? 3 + bonus : range.getValue();
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), reach,
                FluidCollisionMode.NEVER, true);
        Location target;
        if (r != null) target = r.getHitPosition().toLocation(p.getWorld());
        else {
            target = p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(reach));
            Location g = AbilityUtil.groundBelow(target, 20);
            if (g != null) target = g;
        }
        swordSlam(p, target, hand.clone());
    }

    private void addReach(Player p, Attribute attr, double amount) {
        AttributeInstance a = p.getAttribute(attr);
        if (a == null) return;
        a.removeModifier(reachKey);
        a.addModifier(new AttributeModifier(reachKey, amount, AttributeModifier.Operation.ADD_NUMBER));
    }

    private void removeReach(Player p) {
        for (Attribute attr : new Attribute[]{Attribute.BLOCK_INTERACTION_RANGE, Attribute.ENTITY_INTERACTION_RANGE}) {
            AttributeInstance a = p.getAttribute(attr);
            if (a == null) continue;
            for (AttributeModifier mod : new ArrayList<>(a.getModifiers())) {
                if (mod.getKey().equals(reachKey)) a.removeModifier(mod);
            }
        }
    }

    /** 조준한 바닥에 큰 검을 내려침 */
    private void swordSlam(Player p, Location ground, ItemStack sword) {
        World world = ground.getWorld();
        sword.setAmount(1);
        Location start = ground.clone().add(0, 4, 0);
        start.setYaw(p.getLocation().getYaw());
        start.setPitch(90);
        ItemDisplay d = world.spawn(start, ItemDisplay.class, x -> {
            x.setItemStack(sword);
            x.setPersistent(false);
            x.setTeleportDuration(1);
            x.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(MODEL_FIX_DEG)),
                    new Vector3f(2.5f, 2.5f, 2.5f), new Quaternionf()));
        });
        UUID uuid = p.getUniqueId();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player owner = plugin.getServer().getPlayer(uuid);
                if (owner == null || !d.isValid()) {
                    d.remove();
                    cancel();
                    return;
                }
                t++;
                if (t <= 4) {
                    Location l = start.clone().subtract(0, t * 0.75, 0);
                    d.teleport(l);
                    return;
                }
                cancel();
                for (LivingEntity e : world.getNearbyLivingEntities(ground, SLAM_RADIUS.d() + 1, 2.5, SLAM_RADIUS.d() + 1)) {
                    if (!AbilityUtil.canHit(owner, e)) continue;
                    if (AbilityUtil.distanceToBody(ground.toVector().add(new Vector(0, 0.5, 0)), e) > SLAM_RADIUS.d()) continue;
                    e.setNoDamageTicks(0);
                    try (var look = DamageLook.special(owner)) {
                        AbilityUtil.abilityDamage(e, swordDamage(owner, sword, e), owner);
                    }
                    int fire = sword.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_ASPECT);
                    if (fire > 0) e.setFireTicks(Math.max(e.getFireTicks(), 80 * fire));
                }
                Block below = ground.clone().subtract(0, 0.3, 0).getBlock();
                if (!below.getType().isAir()) {
                    world.spawnParticle(Particle.BLOCK, ground.clone().add(0, 0.2, 0), 40, 1.0, 0.2, 1.0, 0.3, below.getBlockData());
                }
                world.spawnParticle(Particle.SWEEP_ATTACK, ground.clone().add(0, 0.5, 0), 4, 1, 0.2, 1, 0);
                world.playSound(ground, Sound.BLOCK_ANVIL_LAND, 0.8f, 1.2f);
                plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                    d.remove();
                }, 10L);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static double swordDamage(Player owner, ItemStack item, LivingEntity target) {
        double weapon = 0;
        io.papermc.paper.datacomponent.item.ItemAttributeModifiers mods =
                item.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (mods != null) {
            for (io.papermc.paper.datacomponent.item.ItemAttributeModifiers.Entry en : mods.modifiers()) {
                if (en.attribute() == Attribute.ATTACK_DAMAGE && en.modifier().getOperation() == AttributeModifier.Operation.ADD_NUMBER) {
                    weapon += en.modifier().getAmount();
                }
            }
        }
        // 날카로움 · 강타 · 살충 = 공통 규칙 (AbilityUtil.enchantMult, 쓸 때 든 무기 ×1.1/단계, 2026-12-19)
        return Math.max(0, weapon) + StatBridge.getPureAttack(owner);
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        if (left(s, s.selected) > 0 || System.currentTimeMillis() - s.switchedAt < SWITCH_SHOW_MS) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        double cd = left(s, s.selected);
        boolean justSwitched = System.currentTimeMillis() - s.switchedAt < SWITCH_SHOW_MS;
        if (cd <= 0 && !justSwitched) return null;
        String text = "[" + (s.selected.ordinal() + 1) + "] " + s.selected.label + (cd > 0 ? "  " + String.format("%.1f", cd) + "s" : "");
        return Component.text(text, cd > 0 ? NamedTextColor.GRAY : NamedTextColor.DARK_AQUA);
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        states.remove(uuid);   // 능력을 새로 받으면 주문 쿨타임도 모두 초기화
    }

    /** 나갈 때 : 비행만 끝내고 주문별 쿨타임은 남김 */
    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (s != null && s.flyTask != null) {
            if (p != null) stopFlight(p, s);
            else s.flyTask.cancel();
        }
        if (p != null) removeReach(p);
    }

    /** 다시 들어오면 나가 있던 시간만큼 주문 쿨타임을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long now = System.currentTimeMillis() - offlineMs;   // 나간 시각
        s.readyAt.replaceAll((sp, at) -> at > now ? at + offlineMs : at);
    }
}
