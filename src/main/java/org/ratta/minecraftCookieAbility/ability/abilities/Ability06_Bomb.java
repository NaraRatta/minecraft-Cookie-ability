package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Tokens;

/**
 * 6번 - 고유능력 : 폭탄이다!
 *
 * [검·도끼 + 우클릭 + F] (우클릭을 누른 채로 F, 또는 우클릭 직후 0.3초 안에 F)
 *   TNT 모양의 작은 폭탄을 바라보는 방향으로 던짐. 곡선을 그리며 날아가고, 지나간 경로가 주황색으로 표시됨.
 *   어딘가에 맞으면 터지며 범위 안의 엔티티(나 제외)에게
 *     - 공격력의 120% 피해
 *     - 화상(불붙음) 3초
 *     - 폭발 중심에서 바깥으로 넉백
 *   지형은 부수지 않음.
 *
 * 범위 안에 나도 있으면: 피해 없이 나만 넉백 (수직 1m + 마법 1당 0.005m, 수평 마법 1당 0.05m)
 * 범위(반지름) = 1.5m + 마법 1당 0.3m   (1.5m = 가운데 칸 포함 3×3 칸을 덮는 크기)
 * 쿨타임: cool_ab 8초
 */
public class Ability06_Bomb implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(6, "right F", "cooldown", 8.0, "토큰 1개 충전 시간 (cool_ab)");
    private static final Patch.Val TOKENS = Patch.ofInt(6, "right F", "tokens", 2, "토큰 2개 (2026-12-04 메모)");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(6, "right F", "damage_ratio", 1.2, "피해 = 공격력 × 120%");
    private static final Patch.Val BURN_TICKS = Patch.ofInt(6, "right F", "burn_ticks", 3 * 20, "화상 지속 (3초)");
    private static final Patch.Val BASE_RADIUS = Patch.of(6, "right F", "base_radius", 1.5, "기본 폭발 반지름 (m)");
    private static final Patch.Val RADIUS_PER_MAGIC = Patch.of(6, "right F", "radius_per_magic", 0.3, "마법 1당 반지름 +0.3m");
    private static final Patch.Val THROW_SPEED = Patch.of(6, "right F", "throw_speed", 1.1, "던지는 속도 (느릴수록 곡선이 커짐)");
    private static final Patch.Val KNOCKBACK = Patch.of(6, "right F", "knockback", 0.6, "수평 넉백 세기");
    private static final Patch.Val KNOCKBACK_UP = Patch.of(6, "right F", "knockback_up", 0.35, "위로 띄우는 세기");
    private static final Patch.Val SELF_UP_BASE = Patch.of(6, "self knockback", "self_up_base", 1.0, "자가 수직 넉백 높이 (m)");
    private static final Patch.Val SELF_UP_PER_AP = Patch.of(6, "self knockback", "self_up_per_ap", 0.005, "마법 1당 수직 넉백 +0.005m");
    private static final Patch.Val SELF_SIDE_PER_AP = Patch.of(6, "self knockback", "self_side_per_ap", 0.05, "마법 1당 수평 넉백 +0.05m (마법 0 이면 수평으로는 안 밀림)");
    // ===== 여기까지 =====
    private static final long DETONATE_AFTER_MS = 150;     // 던진 뒤 이 시간부터 우클릭 · F 로 터뜨림 (던질 때 누른 우클릭과 구분) — 임의로 정한 값
    private static final long COMBO_WINDOW_MS = 300;       // 우클릭 후 이 시간 안에 F 를 누르면 "우클릭 + F" 로 인정
    // 범위 안에 "나"도 있으면 나만 따로 넉백 (피해·화상 없음)
    private static final Particle.DustOptions TRAIL =
            new Particle.DustOptions(Color.fromRGB(0xFF8C00), 1.2f); // 주황색 경로

    private final MinecraftCookieAbility plugin;

    public Ability06_Bomb(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    private final Tokens tokens = new Tokens(TOKENS, COOLDOWN, Cool.AB);
    private final java.util.Map<java.util.UUID, Snowball> flying = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, Long> thrownAt = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, Long> detonatedAt = new java.util.HashMap<>();

    /** 날아가는 폭탄을 지금 자리에서 터뜨림 (없으면 false) */
    private boolean detonate(Player player) {
        java.util.UUID id = player.getUniqueId();
        Snowball bomb = flying.get(id);
        if (bomb == null || !bomb.isValid()) return false;
        if (System.currentTimeMillis() - thrownAt.getOrDefault(id, 0L) < DETONATE_AFTER_MS) return true;
        flying.remove(id);
        detonatedAt.put(id, System.currentTimeMillis());
        explode(player, bomb.getLocation(), bomb);
        return true;
    }

    /** 날아가는 중 우클릭 : 즉시 폭발 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!flying.containsKey(player.getUniqueId())) return false;
        if (!manager.isFreshRightClick(player)) return false;
        return detonate(player);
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
    public void clear(java.util.UUID uuid) {
        tokens.clear(uuid);
        flying.remove(uuid);
    }

    /** 나갈 때 : 토큰은 남김 (충전 시간은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(java.util.UUID uuid) {
        flying.remove(uuid);
    }

    @Override
    public int id() {
        return 6;
    }

    @Override
    public String name() {
        return "폭탄이다!";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        var item = AbilityUtil.mainHand(player);
        if (!AbilityUtil.isSword(item) && !AbilityUtil.isAxe(item)) return false;
        if (detonate(player)) return true;                                       // 날아가는 중 F = 즉시 폭발
        Long det = detonatedAt.get(player.getUniqueId());
        if (det != null && System.currentTimeMillis() - det < COMBO_WINDOW_MS) return true; // 방금 우클릭으로 터뜨린 F 는 무시
        if (!manager.rightClickedWithin(player, COMBO_WINDOW_MS)) return false; // 그냥 F 는 원래대로
        if (!tokens.use(player, manager)) return true;                           // 토큰 없음: 손 바꾸기만 막음

        throwBomb(player, manager);
        return true;
    }

    private void throwBomb(Player player, AbilityManager manager) {
        Snowball bomb = player.launchProjectile(Snowball.class);
        bomb.setItem(new ItemStack(Material.TNT)); // TNT 모양
        bomb.setVelocity(player.getLocation().getDirection().multiply(THROW_SPEED.d()));
        manager.tagProjectile(bomb, this);
        flying.put(player.getUniqueId(), bomb);
        thrownAt.put(player.getUniqueId(), System.currentTimeMillis());

        player.playSound(player.getLocation(), Sound.ENTITY_TNT_PRIMED, 0.8f, 1.4f);

        // 날아가는 동안 매 틱 주황색 경로 표시
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!bomb.isValid()) {
                    cancel();
                    return;
                }
                bomb.getWorld().spawnParticle(Particle.DUST, bomb.getLocation(), 3, 0.05, 0.05, 0.05, 0, TRAIL);
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =========================================================================
    // 폭발
    // =========================================================================

    @Override
    public void onProjectileHit(Player shooter, ProjectileHitEvent event, AbilityManager manager) {
        Projectile bomb = event.getEntity();
        if (flying.get(shooter.getUniqueId()) == bomb) flying.remove(shooter.getUniqueId());
        Location center = event.getHitEntity() != null
                ? event.getHitEntity().getLocation().add(0, event.getHitEntity().getHeight() / 2, 0)
                : bomb.getLocation();
        explode(shooter, center, bomb);
    }

    private void explode(Player shooter, Location center, Projectile bomb) {
        World world = center.getWorld();

        double ap = StatBridge.getMagic(shooter);
        double radius = BASE_RADIUS.d() + ap * RADIUS_PER_MAGIC.d();
        double damage = StatBridge.getAttackDamage(shooter) * DAMAGE_RATIO.d();
        Vector c = center.toVector();

        // 나도 범위 안이면 자가 넉백 (폭발 중심 반대 방향 + 위로)
        if (shooter.getWorld().equals(world) && AbilityUtil.distanceToBody(c, shooter) <= radius) {
            Vector away = shooter.getLocation().toVector().subtract(c);
            double up = AbilityUtil.upwardSpeedForHeight(SELF_UP_BASE.d() + ap * SELF_UP_PER_AP.d());
            Vector push = AbilityUtil.knockback(away, ap * SELF_SIDE_PER_AP.d(), up);
            shooter.setVelocity(shooter.getVelocity().setY(0).add(push));
        }

        for (LivingEntity target : world.getNearbyLivingEntities(center, radius + 2)) {
            if (!AbilityUtil.canHit(shooter, target)) continue;
            if (AbilityUtil.distanceToBody(c, target) > radius) continue;

            AbilityUtil.abilityDamage(target, damage, shooter, AbilityUtil.Kind.ATTACK, c);   // 방패 = 폭발 중심을 봐야 막음 (2026-12-09)
            target.setFireTicks(Math.max(target.getFireTicks(), BURN_TICKS.i()));

            Vector push = target.getLocation().toVector().subtract(c).setY(0);
            if (push.lengthSquared() < 1e-4) push = new Vector(Math.random() - 0.5, 0, Math.random() - 0.5);
            push.normalize().multiply(KNOCKBACK.d()).setY(KNOCKBACK_UP.d());
            Cc.push(target, Cc.Type.KNOCKBACK, target.getVelocity().add(push));
        }

        // 지형을 부수지 않는 연출용 폭발
        world.spawnParticle(Particle.EXPLOSION, center, 1);
        world.spawnParticle(Particle.FLAME, center, 25, radius * 0.4, 0.3, radius * 0.4, 0.02);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.3f);
        bomb.remove();
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        String bar = tokens.bar(player, manager, "폭탄");
        return bar == null ? null : Component.text(bar, NamedTextColor.GRAY);
    }
}
