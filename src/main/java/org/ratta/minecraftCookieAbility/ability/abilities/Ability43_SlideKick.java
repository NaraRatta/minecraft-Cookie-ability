package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Pose;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 43번 - 슬라이드 싸커킥
 *   [Ctrl(앉기) + F] 내 체력·갑옷·무기를 그대로 한 마네킹이 누워서 바라보던 수평 방향으로 쭉 미끄러짐 (방향 고정).
 *       속도 = 내 기본 이동속도의 300%, 최대 3초. 그동안 나는 투명 + 마네킹 뒤에서 따라가는 3인칭 카메라.
 *       미끄러지다 닿은 적 : 공격력 200% 피해 + 미끄러지는 방향으로 45도로 날아감
 *                         (거리 = 마법 3당 1m + 공격력 1당 2m)
 *       [점프] 마네킹이 사라지고 그 자리에서 미끄러지던 방향으로 45도 점프 (내 점프 높이 1.2m 기준 5.6m 거리, 비례)
 *       점프하지 않고 끝나면 마네킹 자리로 돌아옴.
 *   마네킹이 맞으면 그 피해가 나에게 들어옴. 단, 미끄러질 때마다 확률(1% + 마법 10당 1%)로 마네킹이 아예 맞지 않음.
 *   미끄러지는 동안 낙하 피해는 받지 않음.
 *   충전 2회, 1회당 15초 충전 (기술가속 적용)
 */
public class Ability43_SlideKick implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val MAX_CHARGES = Patch.ofInt(43, "sit F", "max_charges", 2, "MAX_CHARGES");
    private static final Patch.Val CHARGE_SECONDS = Patch.of(43, "sit F", "charge_seconds", 15.0, "CHARGE_SECONDS");
    private static final Patch.Val SPEED_MULT = Patch.of(43, "sit F", "speed_mult", 3.0, "기본 이동속도의 300%");
    private static final Patch.Val MAX_TICKS = Patch.ofInt(43, "sit F", "max_ticks", 60, "최대 3초");
    private static final Patch.Val HIT_RATIO = Patch.of(43, "sit F", "hit_ratio", 2.0, "공격력 200%");
    private static final Patch.Val HIT_RADIUS = Patch.of(43, "sit F", "hit_radius", 1.1, "미끄러지는 몸에 닿는 판정");
    private static final Patch.Val LAUNCH_PER_AP = Patch.ofInt(43, "sit F", "launch_per_ap", 3, "마법 3당 +1m");
    private static final Patch.Val LAUNCH_PER_ATTACK = Patch.of(43, "sit F", "launch_per_attack", 2.0, "공격력 1당 +2m");
    private static final Patch.Val MAX_LAUNCH_SPEED = Patch.of(43, "sit F", "max_launch_speed", 3.5, "날아가는 속도 상한 (블록/틱)");
    private static final Patch.Val JUMP_DISTANCE_PER_HEIGHT = Patch.of(43, "sit F", "jump_distance_per_height", 5.6 / 1.2, "JUMP_DISTANCE_PER_HEIGHT");
    private static final Patch.Val EVADE_BASE = Patch.of(43, "sit F", "evade_base", 1.0, "회피 확률 1%");
    private static final Patch.Val EVADE_PER_AP = Patch.ofInt(43, "sit F", "evade_per_ap", 10, "마법 10당 +1%");
    // ===== 여기까지 =====
    private static final double SPEED_PER_ATTRIBUTE = 2.16;   // 이동속도 속성 0.1 ≈ 0.216 블록/틱
    /**
     * 누운 마네킹 방향 보정. 누운 자세는 마인크래프트가 몸 방향을 좌우 반대로 그려서,
     * "발이 앞" 이 되려면 몸 방향 = -(진행 방향) - 90 이어야 함 (침대 방향 계산과 같음).
     * 180 일 때 머리가 앞으로 가는 것을 게임에서 확인함 → 0 으로. 혹시 옆이면 90 / -90 으로.
     */
    private static final float LIE_YAW_OFFSET = 0f;
    /** 누운 마네킹 고개 숙임 (양수 = 턱을 가슴 쪽으로) */
    private static final float HEAD_PITCH = 30f;
    private static final int SWING_INTERVAL = 4;              // 팔 휘두르는 동안은 몸이 이동 방향이 아니라 지정한 방향을 따름
    // 카메라
    private static final double CAM_DIST = 7.0;
    private static final double CAM_PIVOT_Y = 0.8;

    private static final class Slide {
        Mannequin body;
        ItemDisplay camera;
        Vector dir;
        double speed;
        boolean evade;
        int stuckTicks;
        double eyeOffset = 1.6;
        PotionEffect prevInvis;
        final Set<UUID> hit = new HashSet<>();
        BukkitRunnable task;
    }

    private static final class Charges {
        int count = MAX_CHARGES.i();
        long nextAt;            // 다음 1회 충전 시각 (count < MAX 일 때)
        boolean jump;           // 점프 키 이전 상태
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Slide> slides = new HashMap<>();
    private final Map<UUID, Charges> charges = new HashMap<>();
    private boolean forwarding = false;

    public Ability43_SlideKick(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 43;
    }

    @Override
    public String name() {
        return "슬라이드 싸커킥";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private Charges charges(Player p) {
        return charges.computeIfAbsent(p.getUniqueId(), id -> new Charges());
    }

    private static double chargeMs(Player p) {
        double haste = Math.max(-50, Math.min(90, StatBridge.getSkillHaste(p)));
        return CHARGE_SECONDS.d() * (1 - haste / 100.0) * 1000;
    }

    /** 충전 시간 처리 */
    private void tickCharges(Player p, Charges c) {
        long now = System.currentTimeMillis();
        while (c.count < MAX_CHARGES.i() && c.nextAt > 0 && now >= c.nextAt) {
            c.count++;
            c.nextAt = c.count < MAX_CHARGES.i() ? c.nextAt + (long) chargeMs(p) : 0;
        }
    }

    // =========================================================================
    // Ctrl + F : 슬라이드
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isCtrl(player)) return false;
        if (slides.containsKey(player.getUniqueId()) || player.isInsideVehicle()) return true;
        Charges c = charges(player);
        tickCharges(player, c);
        if (c.count <= 0) {
            manager.showActionBar(player);
            return true;
        }
        if (c.count == MAX_CHARGES.i()) c.nextAt = System.currentTimeMillis() + (long) chargeMs(player);
        c.count--;
        start(player);
        manager.showActionBar(player);
        return true;
    }

    private void start(Player p) {
        World world = p.getWorld();
        UUID uuid = p.getUniqueId();
        Slide s = new Slide();
        float yaw = p.getLocation().getYaw();
        double rad = Math.toRadians(yaw);
        s.dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
        AttributeInstance move = p.getAttribute(Attribute.MOVEMENT_SPEED);
        s.speed = (move == null ? 0.1 : move.getValue()) * SPEED_PER_ATTRIBUTE * SPEED_MULT.d();
        double evadeChance = (EVADE_BASE.d() + Math.floor(StatBridge.getMagic(p) / EVADE_PER_AP.i())) / 100.0;
        s.evade = ThreadLocalRandom.current().nextDouble() < evadeChance;

        // 마네킹 : 체력·갑옷·무기 그대로, 누운 자세
        s.body = AbilityUtil.spawnClone(p);
        s.body.setImmovable(false);
        s.body.setInvulnerable(s.evade);           // 회피 당첨 → 아예 맞지 않음
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance mMax = s.body.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            s.body.setHealth(Math.min(pMax.getValue(), p.getHealth()));
        }
        AttributeInstance step = s.body.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) step.setBaseValue(1.0);
        s.body.setPose(Pose.SLEEPING, true);
        float lieYaw = lieYaw(yaw);
        s.body.setRotation(lieYaw, HEAD_PITCH);
        s.body.setBodyYaw(lieYaw);

        // 카메라
        s.camera = world.spawn(p.getEyeLocation().subtract(0, s.eyeOffset, 0), ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        s.camera.addPassenger(p);

        s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, MAX_TICKS.i() + 20, 0, false, false, false));
        hideEquipment(p);
        slides.put(uuid, s);
        if (s.evade) world.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 0.5, 0), 10, 0.3, 0.2, 0.3, 0.02);

        s.task = new BukkitRunnable() {
            private int t = 0;
            private Location last = s.body.getLocation();

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || !s.body.isValid() || !s.camera.isValid()) {
                    finish(uuid, false);
                    return;
                }
                t++;
                if (q.getVehicle() != s.camera) s.camera.addPassenger(q);

                // 한 방향으로만 쭉
                Vector v = s.dir.clone().multiply(s.speed);
                v.setY(s.body.getVelocity().getY());
                s.body.setVelocity(v);
                float ly = lieYaw(yaw);
                s.body.setRotation(ly, HEAD_PITCH);
                s.body.setBodyYaw(ly);
                // 움직이는 엔티티는 화면에서 몸이 이동 방향으로 돌아가 버림 → 팔을 휘두르는 동안은 지정 방향 유지
                if (t % SWING_INTERVAL == 1) s.body.swingMainHand();

                Location at = s.body.getLocation();
                Block below = at.clone().subtract(0, 0.2, 0).getBlock();
                if (!below.getType().isAir()) {
                    q.getWorld().spawnParticle(Particle.BLOCK, at.clone().add(0, 0.1, 0), 4, 0.3, 0.05, 0.3, 0.1, below.getBlockData());
                }
                hitTargets(q, s);

                // 벽에 막혀 3틱 이상 거의 못 움직이면 끝
                double moved = at.toVector().setY(0).distance(last.toVector().setY(0));
                s.stuckTicks = moved < s.speed * 0.2 ? s.stuckTicks + 1 : 0;
                last = at;

                updateCamera(q, s);
                if (t % 5 == 0) hideEquipment(q);
                if (t >= MAX_TICKS.i() || (t > 3 && s.stuckTicks >= 3)) finish(uuid, false);
            }
        };
        s.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 미끄러지는 몸에 닿은 적 : 200% 피해 + 45도로 날림 */
    private void hitTargets(Player owner, Slide s) {
        Location at = s.body.getLocation();
        double attack = StatBridge.getAttackDamage(owner);
        double distance = Math.floor(StatBridge.getMagic(owner) / LAUNCH_PER_AP.i()) + attack * LAUNCH_PER_ATTACK.d();
        double launch = Math.min(MAX_LAUNCH_SPEED.d(), launchSpeedFor(distance));
        for (LivingEntity e : at.getWorld().getNearbyLivingEntities(at, HIT_RADIUS.d() + 1, 1.5, HIT_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(owner, e) || e == s.body || s.hit.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToBody(at.toVector().add(new Vector(0, 0.3, 0)), e) > HIT_RADIUS.d()) continue;
            s.hit.add(e.getUniqueId());
            e.setNoDamageTicks(0);
            try (var look = DamageLook.special(owner)) {
                AbilityUtil.abilityDamage(e, attack * HIT_RATIO.d(), owner);
            }
            Vector v = s.dir.clone().multiply(launch).setY(launch);
            plugin.getServer().getScheduler().runTask(plugin, () -> {
                if (e.isValid() && !e.isDead()) Cc.push(e, Cc.Type.LAUNCH, v);
            });
            e.getWorld().spawnParticle(Particle.SWEEP_ATTACK, e.getLocation().add(0, 0.6, 0), 1);
        }
    }

    // =========================================================================
    // 점프 : 45도 점프
    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        Charges c = charges.get(p.getUniqueId());
        boolean jump = event.getInput().isJump();
        boolean pressed = jump && (c == null || !c.jump);
        if (c != null) c.jump = jump;
        if (!pressed || !slides.containsKey(p.getUniqueId())) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> finish(p.getUniqueId(), true));
    }

    /** 진행 방향(yaw) → 발이 앞으로 가도록 누운 마네킹 몸 방향 */
    private static float lieYaw(float moveYaw) {
        return -moveYaw - 90f + LIE_YAW_OFFSET;
    }

    /** 끝 : jump = true 면 마네킹 자리에서 45도 점프 */
    private void finish(UUID uuid, boolean jump) {
        Slide s = slides.remove(uuid);
        if (s == null) return;
        if (s.task != null) s.task.cancel();
        Location end = s.body != null && s.body.isValid() ? s.body.getLocation() : null;
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null) {
            p.leaveVehicle();
            if (end != null) {
                end.setYaw(p.getLocation().getYaw());
                end.setPitch(p.getLocation().getPitch());
                p.teleport(end);
            }
            p.setFallDistance(0);
            p.removePotionEffect(PotionEffectType.INVISIBILITY);
            if (s.prevInvis != null) p.addPotionEffect(s.prevInvis);
            showEquipment(p);
            if (jump && end != null) {
                double v = launchSpeedFor(jumpHeight(p) * JUMP_DISTANCE_PER_HEIGHT.d());
                Vector vel = s.dir.clone().multiply(v).setY(v);
                plugin.getServer().getScheduler().runTask(plugin, () -> {
                    if (p.isOnline() && !p.isDead()) p.setVelocity(vel);
                });
            }
        }
        if (s.body != null) s.body.remove();
        if (s.camera != null) s.camera.remove();
    }

    /** 내 점프 높이 (점프력 속성 + 점프 강화 포함) */
    private static double jumpHeight(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.JUMP_STRENGTH);
        double vy = a == null ? 0.42 : a.getValue();
        PotionEffect boost = p.getPotionEffect(PotionEffectType.JUMP_BOOST);
        if (boost != null) vy += 0.1 * (boost.getAmplifier() + 1);
        double y = 0, max = 0;
        for (int i = 0; i < 100 && vy > 0; i++) {
            y += vy;
            max = Math.max(max, y);
            vy = (vy - 0.08) * 0.98;
        }
        return max;
    }

    /** 45도로 던졌을 때 distance 만큼 가는 속도 (마인크래프트 중력·공기저항으로 계산) */
    private static double launchSpeedFor(double distance) {
        if (distance <= 0) return 0;
        double lo = 0, hi = 6;
        for (int k = 0; k < 30; k++) {
            double mid = (lo + hi) / 2;
            if (simulateDistance(mid) < distance) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    private static double simulateDistance(double v) {
        double x = 0, y = 0, vx = v, vy = v;
        for (int i = 0; i < 400; i++) {
            x += vx;
            y += vy;
            vy = (vy - 0.08) * 0.98;
            vx *= 0.91;
            if (y <= 0 && i > 0) break;
        }
        return x;
    }

    // =========================================================================
    // 마네킹이 맞으면 → 본체에 피해 / 본체는 직접 맞지 않음
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        if (victim instanceof Player p && slides.containsKey(p.getUniqueId()) && !forwarding) {
            event.setCancelled(true);       // 카메라에 탄 투명한 본체는 맞지 않음
            return;
        }
        if (!(victim instanceof Mannequin m)) return;
        for (Map.Entry<UUID, Slide> en : slides.entrySet()) {
            Slide s = en.getValue();
            if (s.body != m) continue;
            event.setCancelled(true);
            if (s.evade) return;
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL) return;   // 슬라이드 중 낙하 피해 무시
            Player owner = plugin.getServer().getPlayer(en.getKey());
            if (owner == null) return;
            Entity source = null;
            if (event instanceof EntityDamageByEntityEvent by) {
                source = by.getDamager();
                if (source instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) source = shooter;
            }
            double amount = event.getDamage();
            forwarding = true;
            try {
                owner.setNoDamageTicks(0);
                if (source != null && source != owner) owner.damage(amount, source);
                else owner.damage(amount);
            } finally {
                forwarding = false;
            }
            m.playHurtAnimation(0);
            return;
        }
    }

    /** 슬라이드 중에는 카메라에서 내릴 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onDismount(EntityDismountEvent event) {
        if (event.getEntity() instanceof Player p && slides.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    // =========================================================================
    // 3인칭 카메라 · 장비 숨기기 (39번 살육과 같은 방식)
    // =========================================================================

    private static void updateCamera(Player q, Slide s) {
        World world = s.body.getWorld();
        Location pivot = s.body.getLocation().add(0, CAM_PIVOT_Y, 0);
        Vector back = q.getEyeLocation().getDirection().multiply(-1);
        double dist = CAM_DIST;
        RayTraceResult hit = world.rayTraceBlocks(pivot, back, CAM_DIST, FluidCollisionMode.NEVER, true);
        if (hit != null) dist = Math.max(0.6, hit.getHitPosition().distance(pivot.toVector()) - 0.3);
        Vector eye = pivot.toVector().add(back.multiply(dist));
        double off = q.getEyeLocation().getY() - s.camera.getLocation().getY();
        if (off > 0.1 && off < 3) s.eyeOffset = off;
        Location camLoc = eye.toLocation(world).subtract(0, s.eyeOffset, 0);
        camLoc.setYaw(0);
        camLoc.setPitch(0);
        s.camera.teleport(camLoc);
    }

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
        p.sendEquipmentChange(p, EquipmentSlot.HAND, new ItemStack(Material.AIR));
    }

    private static void showEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack it = eq.getItem(slot);
            real.put(slot, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
        p.updateInventory();
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Charges c = charges.get(player.getUniqueId());
        if (c == null) return;
        tickCharges(player, c);
        if (c.count < MAX_CHARGES.i()) manager.showActionBar(player);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Charges c = charges.get(player.getUniqueId());
        if (c == null || c.count >= MAX_CHARGES.i()) return null;
        String dots = "●".repeat(c.count) + "○".repeat(MAX_CHARGES.i() - c.count);
        double left = Math.max(0, (c.nextAt - System.currentTimeMillis()) / 1000.0);
        return Component.text("슬라이드 " + dots + "  " + String.format("%.1f", left) + "s",
                c.count > 0 ? NamedTextColor.YELLOW : NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        finish(uuid, false);
        charges.remove(uuid);
    }

    /** 나갈 때 : 슬라이드만 끝내고 충전 횟수는 남김 */
    @Override
    public void onQuit(UUID uuid) {
        finish(uuid, false);
    }

    /** 다시 들어오면 나가 있던 시간만큼 다음 충전을 미룸 (나가 있는 동안 충전 X) */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        Charges c = charges.get(player.getUniqueId());
        if (c != null && c.nextAt > 0) c.nextAt += offlineMs;
    }
}
