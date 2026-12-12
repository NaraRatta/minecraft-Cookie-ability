package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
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
    private static final double CONE_COS = Math.cos(Math.toRadians(60)); // 전방 판정 각도 (좌우 60도)
    private static final double PUSH_LIFT = 0.3;             // 밀 때 살짝 띄우는 세기
    private static final int WALL_CHECK_TICKS = 20;          // 밀린 뒤 벽 충돌을 확인하는 시간 (1초)

    private final MinecraftCookieAbility plugin;

    public Ability08_GoAway(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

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
    }

    /** 나갈 때 : 토큰은 남김 (충전 시간은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(java.util.UUID uuid) {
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
        if (!player.isSneaking()) return false;               // 그냥 F 는 원래대로
        if (!tokens.use(player, manager)) return true;        // 토큰 없음: 손 바꾸기만 막음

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
            if (!AbilityUtil.isCcImmune(target)) target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, SLOW_TICKS.i(), SLOW_AMP.i()));
            Cc.push(target, Cc.Type.KNOCKBACK, AbilityUtil.knockback(pushDir, PUSH_BASE.d() + ap * PUSH_PER_AP.d(), PUSH_LIFT));
            watchWallHit(player, target, pushDir, attack * WALL_DAMAGE_RATIO.d());
        }

        // 2) 내 앞 2m 안에 벽이 있으면 나도 반대로
        Location chest = origin.clone().add(0, 1.0, 0);
        boolean wallAhead = world.rayTraceBlocks(chest, forward, SELF_WALL_RANGE.d(), FluidCollisionMode.NEVER, true) != null
                || world.rayTraceBlocks(origin.clone().add(0, 0.3, 0), forward, SELF_WALL_RANGE.d(), FluidCollisionMode.NEVER, true) != null;
        if (wallAhead) {
            player.setVelocity(AbilityUtil.knockback(forward.clone().multiply(-1), SELF_PUSH_BASE.d() + ap * SELF_PUSH_PER_AP.d(), PUSH_LIFT));
        }

        // 연출
        world.spawnParticle(Particle.SWEEP_ATTACK, chest.clone().add(forward.clone().multiply(1.5)), 3, 0.6, 0.2, 0.6, 0);
        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 0.8f);

        return true;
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
