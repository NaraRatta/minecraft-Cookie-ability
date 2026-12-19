package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Tokens;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.UUID;

/**
 * 23번 - 고유능력 : 대장장이의 모루   [공격: 우클릭 + F]
 *   바라보는 방향으로 모루를 던짐 → 목표 지점 위로 날아가서 그대로 떨어짐.
 *   - 거리 = 기본 8m + 순수 공격력 1당 1m (아티팩트로 오른 공격력은 포함, 무기 공격력은 제외), 최대 40m
 *     (2026-11-28 : 기본 거리가 없어서 맨손 공격력 1 = 1m → 자기 앞에만 떨어지던 버그. 8m · 40m 는 임의로 정한 값)
 *   - 피해 = 공격력(무기 포함) 80% + 떨어진 높이 1m당 2, 착지 지점 반경 1.5m
 *   - 쿨타임 cool_ab 9초
 *
 * 보조능력 : 대장장이의 TNT 대포!   [유틸: 앉기 + F]
 *   나와 주변 1.5m 안의 엔티티를 바라보는 방향으로 한꺼번에 날려 보냄 (넉백).
 *   - 거리 = 10m + 마법 1당 1m
 *   - 땅에 서 있을 때만 사용 가능. 처음 발사할 때만 TNT 폭발 이펙트
 *   - 쿨타임 cool_ac 180초
 */
public class Ability23_Anvil implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(23, "right F", "cooldown", 9.0, "모루 토큰 1개 충전 시간 (cool_ab)");
    private static final Patch.Val TOKENS = Patch.ofInt(23, "right F", "tokens", 3, "모루 토큰 3개 (2026-12-04 메모)");
    private static final Patch.Val BASE_DISTANCE = Patch.of(23, "right F", "base_distance", 8.0, "기본 거리 (임의로 정한 값)");
    private static final Patch.Val MAX_DISTANCE = Patch.of(23, "right F", "max_distance", 40.0, "최대 거리 (임의로 정한 값)");
    private static final Patch.Val ATTACK_RATIO = Patch.of(23, "right F", "attack_ratio", 0.8, "공격력 80%");
    private static final Patch.Val DAMAGE_PER_METER = Patch.of(23, "right F", "damage_per_meter", 2.0, "떨어진 높이 1m당 +2");
    private static final Patch.Val RADIUS = Patch.of(23, "right F", "radius", 1.5, "착지 범위");
    private static final Patch.Val CANNON_COOLDOWN = Patch.of(23, "sit F", "cannon_cooldown", 180.0, "TNT 대포 쿨타임 (cool_ac)");
    private static final Patch.Val CANNON_BASE = Patch.of(23, "sit F", "cannon_base", 10.0, "TNT 대포 거리");
    private static final Patch.Val CANNON_PER_AP = Patch.of(23, "sit F", "cannon_per_ap", 1.0, "마법 1당 +1m");
    private static final Patch.Val CANNON_RADIUS = Patch.of(23, "sit F", "cannon_radius", 1.5, "함께 날아가는 엔티티 범위");
    // ===== 여기까지 =====
    private static final double ARC_EXTRA = 2.0;            // 목표 지점보다 이만큼 + 거리×0.25 높이까지 올라감
    private static final double FALL_GRAVITY = 0.08;        // 떨어지는 가속 (블록/틱²)
    private final Tokens tokens = new Tokens(TOKENS, COOLDOWN, Cool.AB);

    private final MinecraftCookieAbility plugin;

    public Ability23_Anvil(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    @Override
    public int id() {
        return 23;
    }

    @Override
    public String name() {
        return "대장장이의 모루";
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {
            cannon(player, manager);
            return true;
        }
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (!tokens.use(player, manager)) return true;
        AbilityUtil.useWear(player, null);
        Vector forward = AbilityUtil.horizontalForward(player);
        throwAnvil(player, forward);
        if (AbilityUtil.multishot(player)) for (Vector d : AbilityUtil.multiDirs(forward)) throwAnvil(player, d);   // 다중 발사 : 모루 3개
        return true;
    }

    // =========================================================================
    // 고유: 모루
    // =========================================================================

    private void throwAnvil(Player owner, Vector forward) {
        double distance = Math.min(MAX_DISTANCE.d(), BASE_DISTANCE.d() + StatBridge.getPureAttack(owner));
        World world = owner.getWorld();
        Location start = owner.getEyeLocation();

        // 목표 지점의 바닥 (위에서 아래로 찾음)
        Location above = owner.getLocation().add(forward.clone().multiply(distance));
        above.setY(Math.max(start.getY(), above.getY()) + 30);
        Location ground = AbilityUtil.groundBelow(above, 120);
        double groundY = ground != null ? ground.getY() : owner.getLocation().getY();
        double apexY = Math.max(start.getY(), groundY) + ARC_EXTRA + distance * 0.25;
        Vector apex = new Vector(above.getX(), apexY, above.getZ());
        int arcTicks = (int) Math.max(6, Math.min(30, 6 + distance * 0.6));

        BlockDisplay anvil = world.spawn(start, BlockDisplay.class, d -> {
            d.setBlock(Material.ANVIL.createBlockData());
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(-0.5f, 0f, -0.5f), new Quaternionf(),
                    new Vector3f(1f, 1f, 1f), new Quaternionf()));
        });
        world.playSound(start, Sound.ENTITY_WITCH_THROW, 1.0f, 0.6f);

        Vector from = start.toVector();
        new BukkitRunnable() {
            private final double range = from.clone().setY(0).distance(apex.clone().setY(0)) + (apexY - from.getY()) + (apexY - groundY);
            private final WaterShot water = new WaterShot(range);
            private Vector pos = from.clone();
            private double t = 0;
            private double y = apexY;
            private double fallSpeed = 0;

            @Override
            public void run() {
                if (!anvil.isValid()) {
                    cancel();
                    return;
                }
                if (t < arcTicks) {
                    t = Math.min(arcTicks, t + water.speed());
                    // 포물선으로 목표 지점 위까지
                    double k = t / (double) arcTicks;
                    double x = from.getX() + (apex.getX() - from.getX()) * k;
                    double z = from.getZ() + (apex.getZ() - from.getZ()) * k;
                    double yy = from.getY() + (apexY - from.getY()) * (1 - (1 - k) * (1 - k));
                    move(new Vector(x, yy, z));
                    return;
                }
                // 수직 낙하
                fallSpeed += FALL_GRAVITY;
                y -= fallSpeed * water.speed();
                if (!move(new Vector(apex.getX(), Math.max(groundY, y), apex.getZ()))) return;
                if (y <= groundY) {
                    land(owner, pos.toLocation(world), apexY - groundY, water.damage());
                    anvil.remove();
                    cancel();
                    return;
                }
            }

            private boolean move(Vector next) {
                if (!water.advance(world, pos, next) && (water.range() < range || water.speed() < WaterShot.MIN_SPEED)) {
                    anvil.remove();
                    cancel();
                    return false;
                }
                pos = next;
                anvil.teleport(pos.toLocation(world));
                return true;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void land(Player owner, Location at, double fallHeight, double damageMult) {
        World world = at.getWorld();
        double damage = (StatBridge.getAttackDamage(owner) * ATTACK_RATIO.d() + Math.max(0, fallHeight) * DAMAGE_PER_METER.d()) * damageMult;
        if (owner.isOnline()) {
            for (LivingEntity e : world.getNearbyLivingEntities(at.clone().add(0, 1, 0), RADIUS.d() + 1, 1.5, RADIUS.d() + 1)) {
                if (!AbilityUtil.canHit(owner, e)) continue;
                if (AbilityUtil.distanceToBody(at.toVector().add(new Vector(0, 0.5, 0)), e) > RADIUS.d()) continue;
                AbilityUtil.abilityDamage(e, damage, owner);
            }
        }
        world.playSound(at, Sound.BLOCK_ANVIL_LAND, 1.2f, 0.8f);
        world.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.2, 0), 40, 0.8, 0.1, 0.8,
                Material.ANVIL.createBlockData());
        world.spawnParticle(Particle.CRIT, at.clone().add(0, 0.5, 0), 20, 0.8, 0.3, 0.8, 0.2);
    }

    // =========================================================================
    // 보조: TNT 대포
    // =========================================================================

    private void cannon(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AC)) return;
        if (!player.isOnGround()) {
            manager.flashError(player, "땅에 서 있을 때만 사용할 수 있습니다");
            return;
        }
        manager.setCooldown(player, Cool.AC, CANNON_COOLDOWN.d());

        double distance = CANNON_BASE.d() + StatBridge.getMagic(player) * CANNON_PER_AP.d();
        Vector look = player.getEyeLocation().getDirection();
        double lift = Math.max(0.35, Math.min(2.0, look.getY() * distance / 8.0 + 0.35));
        Vector velocity = AbilityUtil.knockback(look, distance, lift);

        Location at = player.getLocation();
        World world = player.getWorld();
        // TNT 이펙트는 발사할 때 한 번만
        world.spawnParticle(Particle.EXPLOSION_EMITTER, at, 1);
        world.playSound(at, Sound.ENTITY_TNT_PRIMED, 1.0f, 1.2f);
        world.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.0f);

        for (LivingEntity e : world.getNearbyLivingEntities(at, CANNON_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(player, e)) continue;
            if (AbilityUtil.distanceToBody(at.toVector().add(new Vector(0, 1, 0)), e) > CANNON_RADIUS.d()) continue;
            Cc.push(e, Cc.Type.KNOCKBACK, velocity);
        }
        player.setVelocity(velocity);
        UUID uuid = player.getUniqueId();
        // 착지할 때 낙하 피해 줄이기 (대포로 날아간 거리만큼 죽지 않게)
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p != null) p.setFallDistance(0);
        }, 10L);
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        tokens.tick(player, manager);
    }

    @Override
    public void clear(UUID uuid) {
        tokens.clear(uuid);
    }

    /** 나갈 때 : 토큰은 남김 (충전 시간은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(java.util.UUID uuid) {
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        String anvil = tokens.bar(player, manager, "모루");
        double ac = manager.get(player, Cool.AC);
        if (anvil == null && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (anvil != null) text.append(anvil);
        if (ac > 0) text.append(anvil != null ? "  |  " : "").append("TNT 대포 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }
}
