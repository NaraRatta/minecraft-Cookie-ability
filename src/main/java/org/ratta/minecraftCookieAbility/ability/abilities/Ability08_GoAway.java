package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.FallGuard;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Tokens;

import java.util.ArrayList;
import java.util.List;

/**
 * 8번 - 고유능력 : 저리가!
 *
 * [앉기 + F] 전방 3m 안의 엔티티를 밀쳐냄
 *   - 넉백 거리 = 3m + 마법 1당 0.1m
 *   - 밀려나던 엔티티가 벽에 부딪히면 공격력의 130% 피해
 *   - 내 앞 2m 안에 지형(벽)이 있으면 나도 반대 방향으로 밀려남: 4m + 마법 1당 0.05m
 *   - 2026-12-07 사용자 : 밀친 대상마다 공격력 50% 피해 + 구속 II 2초, 범위 3m + 마법 30당 1m
 * 쿨타임: cool_ab 6초
 */
public class Ability08_GoAway implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(8, "sit F", "cooldown", 6.0, "토큰 1개 충전 시간 (cool_ab)");
    private static final Patch.Val TOKENS = Patch.ofInt(8, "sit F", "tokens", 2, "토큰 2개 (2026-12-04 메모)");
    private static final Patch.Val RANGE = Patch.of(8, "sit F", "range", 3.0, "전방 감지 거리 (m)");
    private static final Patch.Val RANGE_AP_PER_M = Patch.of(8, "sit F", "range_ap_per_m", 30, "마법 30당 범위 +1m (사용자)");
    private static final Patch.Val PUSH_BASE = Patch.of(8, "sit F", "push_base", 9.0, "넉백 거리 (m) (2026-12-04 메모 : 3 → 9m)");
    private static final Patch.Val PUSH_PER_AP = Patch.of(8, "sit F", "push_per_ap", 0.1, "마법 1당 넉백 +0.1m");
    private static final Patch.Val HIT_RATIO = Patch.of(8, "sit F", "hit_ratio", 0.5, "밀칠 때 피해 50% (사용자)");
    private static final Patch.Val SLOW_TICKS = Patch.ofInt(8, "sit F", "slow_ticks", 40, "구속 II 2초 (사용자)");
    private static final Patch.Val SLOW_AMP = Patch.ofInt(8, "sit F", "slow_amp", 1, "구속 II 2초 (사용자)");
    private static final Patch.Val WALL_DAMAGE_RATIO = Patch.of(8, "sit F", "wall_damage_ratio", 1.3, "벽 충돌 피해 = 공격력 × 130%");
    private static final Patch.Val SELF_WALL_RANGE = Patch.of(8, "self push", "self_wall_range", 2.0, "내 앞 이 거리 안에 벽이 있으면 나도 밀려남");
    private static final Patch.Val SELF_PUSH_BASE = Patch.of(8, "self push", "self_push_base", 4.0, "자가 넉백 거리 (m)");
    private static final Patch.Val SELF_PUSH_PER_AP = Patch.of(8, "self push", "self_push_per_ap", 0.05, "마법 1당 자가 넉백 +0.05m");
    // ===== 여기까지 =====
    // 애드온 (구상안에서 사용자가 고름, 2026-12-29)
    private static final Patch.Val GLOVE_PUSH = Patch.of(8, "addon", "glove_push", -3, "두꺼운 장갑 : 밀어내는 거리 (m)");
    private static final Patch.Val GLOVE_SLOW = Patch.ofInt(8, "addon", "glove_slow", 60, "두꺼운 장갑 : 구속 3초");
    private static final Patch.Val WALL_MULT = Patch.of(8, "addon", "wall_mult", 2.0, "벽 짚고 뛰기 : 내가 밀려나는 거리 배율");
    private static final Patch.Val WALL_SAFE = Patch.of(8, "addon", "wall_safe", 5.0, "벽 짚고 뛰기 : 낙하 피해를 받지 않는 시간 (초)");
    private static final Patch.Val PULL_DIST = Patch.of(8, "addon", "pull_dist", 5.0, "이리와! : 당기는 거리 (m)");
    private static final Patch.Val PARRY_RANGE = Patch.of(8, "addon", "parry_range", 3.0, "화살도 저리가! : 튕겨 내는 거리 (m)");
    private static final Patch.Val PARRY_TICKS = Patch.ofInt(8, "addon", "parry_ticks", 5, "화살도 저리가! : 밀친 뒤 이만큼 (0.25초) 튕겨 냄");
    private static final Patch.Val LOW_DASH = Patch.of(8, "addon", "low_dash", 3.0, "낮은 자세 : 앞으로 다가가는 거리 (m)");
    private static final Patch.Val LOW_PUSH = Patch.of(8, "addon", "low_push", -3, "낮은 자세 : 밀어내는 거리 (m)");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int GLOVE = 0, WALL = 1, PULL = 2, PARRY = 3, SPRING = 4, LOW = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("두꺼운 장갑", Material.LEATHER, "밀어내는 거리가 3m 줄어든다.", "구속이 2초에서 3초로 늘어난다."),
            AddOn.of("벽 짚고 뛰기", Material.BRICKS, "벽을 밀고 뒤로 밀려나는 거리가 2배가 되고", "5초 동안 낙하 피해를 받지 않는다."),
            AddOn.of("이리와!", Material.FISHING_ROD, "밀치는 대신 앞의 적을 5m 당긴다.", "벽 충돌 피해는 없다."),
            AddOn.of("화살도 저리가!", Material.ARROW, "밀치는 순간 앞 3m 안으로 날아오는", "투사체를 튕겨 낸다."),
            AddOn.of("스프링 글러브", Material.RED_WOOL, "밀칠 때 커다란 스프링 주먹이 튀어나온다."),
            AddOn.of("낮은 자세", Material.LEATHER_BOOTS, "앉지 않고 달리면서 F 를 누르면", "앞으로 3m 다가간 뒤 밀친다.", "이때는 밀어내는 거리가 3m 줄어든다."));
    private static final int LOW_TICKS = 4;
    private static final double CONE_COS = Math.cos(Math.toRadians(60)); // 전방 판정 각도 (좌우 60도)
    private static final double PUSH_LIFT = 0.3;             // 밀 때 살짝 띄우는 세기
    private static final int WALL_CHECK_TICKS = 20;          // 밀린 뒤 벽 충돌을 확인하는 시간 (1초)

    private final MinecraftCookieAbility plugin;

    public Ability08_GoAway(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 8, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        return dashing.contains(player.getUniqueId());
    }

    private final java.util.Set<java.util.UUID> dashing = new java.util.HashSet<>();
    private final Tokens tokens = new Tokens(TOKENS, COOLDOWN, Cool.AB);

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        tokens.tick(player, manager);
    }

    @Override
    public void clear(java.util.UUID uuid) {
        tokens.clear(uuid);
        dashing.remove(uuid);
    }

    /** 나갈 때 : 토큰은 남김 (충전 시간은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(java.util.UUID uuid) {
        dashing.remove(uuid);
    }

    @Override
    public int id() {
        return 8;
    }

    @Override
    public String name() {
        return "저리가!";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (dashing.contains(player.getUniqueId())) return true;
        boolean low = !player.isSneaking() && player.isSprinting() && on(player, LOW);   // 낮은 자세
        if (!player.isSneaking() && !low) return false;       // 그냥 F 는 원래대로
        if (!tokens.use(player, manager)) return true;        // 토큰 없음: 손 바꾸기만 막음
        if (low) approach(player);
        else shove(player, 0);
        return true;
    }

    /** 낮은 자세 : 앞으로 3m 다가간 뒤 밀침 (벽에 막히면 거기서) */
    private void approach(Player player) {
        java.util.UUID id = player.getUniqueId();
        dashing.add(id);
        Vector forward = AbilityUtil.horizontalForward(player);
        double step = LOW_DASH.d() / LOW_TICKS;
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.6f);
        new BukkitRunnable() {
            private int ticks;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !dashing.contains(id)) {
                    dashing.remove(id);
                    cancel();
                    return;
                }
                Vector up = new Vector(0, 0.6, 0);                  // 반 칸 턱은 막힘이 아님
                boolean blocked = !AbilityUtil.canFit(player.getWorld(), player.getBoundingBox(), forward.clone().multiply(step).add(up));
                if (ticks++ >= LOW_TICKS || blocked) {
                    dashing.remove(id);
                    cancel();
                    player.setVelocity(new Vector(0, Math.min(0, player.getVelocity().getY()), 0));
                    shove(player, LOW_PUSH.d());
                    return;
                }
                player.setVelocity(forward.clone().multiply(step).setY(Math.min(0, player.getVelocity().getY())));
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 앞을 밀침. more = 밀어내는 거리에 더하는 값 (m) */
    private void shove(Player player, double more) {
        boolean glove = on(player, GLOVE), pull = on(player, PULL);
        double ap = StatBridge.getMagic(player);
        double attack = StatBridge.getAttackDamage(player);
        Vector forward = AbilityUtil.horizontalForward(player);
        Location origin = player.getLocation();
        World world = player.getWorld();

        // 1) 전방 엔티티 밀쳐내기
        double range = RANGE.d() + Math.floor(ap / RANGE_AP_PER_M.d());
        for (LivingEntity target : world.getNearbyLivingEntities(origin, range + 1.5)) {
            if (!AbilityUtil.canHit(player, target)) continue;
            Vector to = target.getLocation().toVector().subtract(origin.toVector()).setY(0);
            if (AbilityUtil.distanceToBody(origin.toVector().add(new Vector(0, 1, 0)), target) > range) continue;
            if (to.lengthSquared() > 1e-4 && to.clone().normalize().dot(forward) < CONE_COS) continue; // 앞쪽만

            Vector pushDir = to.lengthSquared() > 1e-4 ? to.normalize() : forward.clone();
            target.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(target, attack * HIT_RATIO.d(), player));   // 넉백은 아래 밀치기로
            if (!AbilityUtil.isCcImmune(target)) target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, glove ? GLOVE_SLOW.i() : SLOW_TICKS.i(), SLOW_AMP.i()));
            if (pull) {                                              // 이리와! : 내 앞 1m 까지만
                double gap = Math.max(0, target.getLocation().toVector().subtract(origin.toVector()).setY(0).length() - 1);
                Cc.push(target, Cc.Type.PULL, AbilityUtil.knockback(pushDir.clone().multiply(-1), Math.min(PULL_DIST.d(), gap), PUSH_LIFT));
                continue;
            }
            double far = Math.max(1, PUSH_BASE.d() + ap * PUSH_PER_AP.d() + more + (glove ? GLOVE_PUSH.d() : 0));
            Cc.push(target, Cc.Type.KNOCKBACK, AbilityUtil.knockback(pushDir, far, PUSH_LIFT));
            watchWallHit(player, target, pushDir, attack * WALL_DAMAGE_RATIO.d());
        }

        // 2) 내 앞 2m 안에 벽이 있으면 나도 반대로
        Location chest = origin.clone().add(0, 1.0, 0);
        boolean wallAhead = world.rayTraceBlocks(chest, forward, SELF_WALL_RANGE.d(), FluidCollisionMode.NEVER, true) != null
                || world.rayTraceBlocks(origin.clone().add(0, 0.3, 0), forward, SELF_WALL_RANGE.d(), FluidCollisionMode.NEVER, true) != null;
        if (wallAhead) {
            player.setVelocity(AbilityUtil.knockback(forward.clone().multiply(-1), (SELF_PUSH_BASE.d() + ap * SELF_PUSH_PER_AP.d()) * (on(player, WALL) ? WALL_MULT.d() : 1), PUSH_LIFT));
            if (on(player, WALL)) FallGuard.give(player, WALL_SAFE.d());
        }

        // 연출
        world.spawnParticle(Particle.SWEEP_ATTACK, chest.clone().add(forward.clone().multiply(1.5)), 3, 0.6, 0.2, 0.6, 0);
        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.8f);
        if (on(player, SPRING)) springFist(origin.clone().add(0, 1.1, 0), forward);
        if (on(player, PARRY)) parry(player, forward);
    }

    /** 화살도 저리가! : 앞 3m 로 날아오는 투사체를 바라보는 쪽으로 튕겨 냄 (피해는 그대로) */
    private void parry(Player player, Vector forward) {
        java.util.Set<java.util.UUID> done = new java.util.HashSet<>();
        double r = PARRY_RANGE.d();
        new BukkitRunnable() {
            private int ticks;

            @Override
            public void run() {
                if (ticks++ >= PARRY_TICKS.i() || !player.isOnline()) {
                    cancel();
                    return;
                }
                Vector me = player.getLocation().add(0, 1, 0).toVector();
                for (var e : player.getWorld().getNearbyEntities(me.toLocation(player.getWorld()), r + 4, r + 4, r + 4)) {
                    if (!(e instanceof org.bukkit.entity.Projectile shot) || shot.getShooter() == player || done.contains(e.getUniqueId())) continue;
                    if (shot instanceof org.bukkit.entity.AbstractArrow arrow && arrow.isInBlock()) continue;
                    Vector v = shot.getVelocity(), to = shot.getLocation().toVector().subtract(me);
                    double speed = v.length();
                    if (speed < 0.05 || to.dot(v) >= 0 || to.length() - speed > r) continue;      // 날아오는 것만 (이번 틱에 3m 안으로 들어올 것까지)
                    if (to.lengthSquared() > 0.25 && to.clone().normalize().dot(forward) < CONE_COS) continue;
                    done.add(e.getUniqueId());
                    if (plugin.getAbilityManager().getProjectileAbility(shot) == null) shot.setShooter(player);   // 능력 투사체는 주인을 그대로 (그 능력이 나에게 계산되지 않게)
                    shot.setVelocity(player.getLocation().getDirection().multiply(speed));
                    shot.getWorld().playSound(shot.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.0f, 1.5f);
                    shot.getWorld().spawnParticle(Particle.CRIT, shot.getLocation(), 8, 0.1, 0.1, 0.1, 0.2);
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private record Part(BlockDisplay display, float x, float y, float z, float w, float h, float l, float tilt) {
        /** 늘어난 정도 e (0 = 가슴 앞, 1 = 다 뻗음) */
        void pose(org.joml.Quaternionf face, float e, int ticks) {
            org.joml.Quaternionf q = new org.joml.Quaternionf(face).rotateX(tilt);
            org.joml.Vector3f at = face.transform(new org.joml.Vector3f(x, y, z * e + 0.3f));
            at.sub(q.transform(new org.joml.Vector3f(w / 2, h / 2, l / 2)));
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(ticks);
            display.setTransformation(new org.bukkit.util.Transformation(at, q, new org.joml.Vector3f(w, h, l), new org.joml.Quaternionf()));
        }
    }

    /** 스프링 글러브 (모습만) : 0.15초에 튀어나왔다가 돌아감 */
    private void springFist(Location at, Vector forward) {
        at.setYaw(0);
        at.setPitch(0);
        org.joml.Quaternionf face = new org.joml.Quaternionf().rotateY((float) Math.atan2(forward.getX(), forward.getZ()));
        List<Part> parts = new ArrayList<>();
        float reach = 2.6f;
        parts.add(part(at, Material.RED_CONCRETE, 0, 0, reach, 1.0f, 0.9f, 0.85f, 0));             // 주먹
        parts.add(part(at, Material.RED_CONCRETE, 0.55f, 0.05f, reach - 0.1f, 0.3f, 0.35f, 0.6f, 0));  // 엄지
        parts.add(part(at, Material.WHITE_CONCRETE, 0, 0, reach - 0.55f, 0.7f, 0.65f, 0.25f, 0));  // 손목
        for (int i = 0; i < 8; i++) {                                                               // 스프링
            parts.add(part(at, Material.LIGHT_GRAY_CONCRETE, 0, 0, (reach - 0.7f) * (i + 0.5f) / 8, 0.45f, 0.5f, 0.06f, i % 2 == 0 ? 0.5f : -0.5f));
        }
        for (Part p : parts) p.pose(face, 0.05f, 0);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> parts.forEach(p -> p.pose(face, 1, 3)), 1L);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> parts.forEach(p -> p.pose(face, 0.05f, 4)), 9L);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> parts.forEach(p -> p.display().remove()), 14L);
    }

    private static Part part(Location at, Material m, float x, float y, float z, float w, float h, float l, float tilt) {
        BlockDisplay d = at.getWorld().spawn(at, BlockDisplay.class, e -> {
            e.setBlock(m.createBlockData());
            e.setPersistent(false);
        });
        return new Part(d, x, y, z, w, h, l, tilt);
    }

    /** 밀려난 엔티티가 1초 안에 벽에 부딪히면 피해 (한 번만) */
    private void watchWallHit(Player player, LivingEntity target, Vector pushDir, double damage) {
        new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                if (++ticks > WALL_CHECK_TICKS || !target.isValid() || !player.isOnline()) {
                    cancel();
                    return;
                }
                if (ticks < 2) return; // 밀리기 시작한 직후는 건너뜀

                // 밀리는 방향으로 0.3m 앞에 단단한 블록이 있으면 = 벽에 부딪힘
                if (!AbilityUtil.canFit(target.getWorld(), target.getBoundingBox(), pushDir.clone().multiply(0.3))) {
                    AbilityUtil.abilityDamage(target, damage, player);
                    target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 0.7f);
                    target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.2);
                    cancel();
                    return;
                }

                // 거의 멈췄으면 더 볼 필요 없음
                Vector v = target.getVelocity();
                if (ticks > 6 && v.getX() * v.getX() + v.getZ() * v.getZ() < 0.0025) cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        String bar = tokens.bar(player, manager, "저리가");
        return bar == null ? null : Component.text(bar, NamedTextColor.GRAY);
    }
}
