package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import io.papermc.paper.entity.TeleportFlag;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Predicate;

/**
 * 히트스캔 총 공용 (Claude, 2026-11-30 80번에서 꺼냄)
 *   리볼버 (73번 탐정) · 샷건 (70번 로켓병) 이 같이 씀
 */
public final class Hitscan {
    private Hitscan() {
    }

    public static Predicate<Entity> targets(Player p) {
        return e -> AbilityUtil.canHit(p, e);
    }

    /** dir 주변으로 amount 만큼 무작위로 퍼짐 */
    public static Vector spread(Vector dir, double amount) {
        if (amount <= 0) return dir.clone();
        Vector a = Math.abs(dir.getY()) > 0.95 ? new Vector(1, 0, 0) : new Vector(0, 1, 0);
        Vector u = dir.getCrossProduct(a).normalize();
        Vector v = dir.getCrossProduct(u).normalize();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double rad = amount * Math.sqrt(r.nextDouble()), th = r.nextDouble() * Math.PI * 2;
        return dir.clone().add(u.multiply(rad * Math.cos(th))).add(v.multiply(rad * Math.sin(th))).normalize();
    }

    /**
     * 한 발 : 눈에서 판정, from (총구) → 맞은 곳 궤적. 거리 감소 = fallStart 넘으면 1m 당 fallPer.
     * sum 이 있으면 피해를 바로 주지 않고 대상별로 더해 둠
     */
    public static void shot(Player p, double atk, Location from, Vector dir, double range, double fallStart, double fallPer, double ratio,
                            Particle.DustOptions dust, double step, Map<LivingEntity, Double> sum) {
        AbilityUtil.useWear(p, null);                          // 쏠 때 내구도 (2026-12-19)
        Location eye = p.getEyeLocation();
        World w = p.getWorld();
        range = WaterShot.clip(w, eye.toVector(), dir, range);   // 물을 지나면 사거리 줄어듦
        RayTraceResult hit = w.rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, 0.1, targets(p));
        Vector end = hit != null ? hit.getHitPosition() : eye.toVector().add(dir.clone().multiply(range));
        Vector seg = end.clone().subtract(from.toVector());
        double len = seg.length();
        for (double t = 0.3; t < len; t += step) {
            Vector pt = from.toVector().add(seg.clone().multiply(t / len));
            w.spawnParticle(Particle.DUST, pt.getX(), pt.getY(), pt.getZ(), 1, 0, 0, 0, 0, dust);
        }
        if (hit == null) return;
        if (hit.getHitEntity() instanceof LivingEntity le) {
            double dist = end.distance(eye.toVector());
            double mult = Math.max(0, 1 - Math.max(0, dist - fallStart) * fallPer);
            double dmg = atk * ratio * mult;
            if (sum != null) {
                if (dmg > 0) sum.merge(le, dmg, Double::sum);
            } else if (dmg > 0) {
                le.setNoDamageTicks(0);
                AbilityUtil.abilityDamage(le, dmg, p, AbilityUtil.Kind.HITSCAN);
            }
            w.spawnParticle(Particle.CRIT, end.getX(), end.getY(), end.getZ(), 4, 0.1, 0.1, 0.1, 0.1);
        } else if (hit.getHitBlock() != null) {
            w.spawnParticle(Particle.BLOCK, end.getX(), end.getY(), end.getZ(), 3, 0.05, 0.05, 0.05, 0, hit.getHitBlock().getBlockData());
        }
    }

    // ===== 샷건 (80번 → 70번 로켓병 2번 칸) =====
    public static final int SG_PELLETS = 10;
    private static final double SG_KNOCK = 0.4;                 // 맞은 대상 넉백 −60%
    public static final long SG_GAP_MS = 5000;
    public static final double SG_SPREAD = 0.05, SG_DMG = 0.20;
    public static final double SG_FALL_START = 10, SG_FALL_PER_M = 0.01, SG_RANGE = 60;
    private static final Particle.DustOptions SG_DUST = new Particle.DustOptions(org.bukkit.Color.fromRGB(230, 200, 150), 0.5f);

    /** 10알 (알당 20%, 한 대상에 맞은 알은 합쳐서 한 번에) */
    public static void shotgun(Player p, double atk, Location from, double spreadAmt) {
        AbilityUtil.useWear(p, null);                          // 쏠 때 내구도 (2026-12-19)
        Vector look = p.getEyeLocation().getDirection().normalize();
        Map<LivingEntity, Double> sum = new HashMap<>();
        int pellets = SG_PELLETS + (AbilityUtil.multishot(p) ? 2 : 0);   // 다중 발사 : 산탄 +2
        for (int i = 0; i < pellets; i++) {
            shot(p, atk, from, spread(look, spreadAmt), SG_RANGE, SG_FALL_START, SG_FALL_PER_M, SG_DMG, SG_DUST, 0.8, sum);
        }
        for (Map.Entry<LivingEntity, Double> en : sum.entrySet()) {
            LivingEntity le = en.getKey();
            if (le.isDead()) continue;
            le.setNoDamageTicks(0);
            AbilityUtil.withKnockback(SG_KNOCK, () -> AbilityUtil.abilityDamage(le, en.getValue(), p, AbilityUtil.Kind.HITSCAN));
        }
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 10, 0.08, 0.08, 0.08, 0.04);
        w.spawnParticle(Particle.FLAME, from, 3, 0.04, 0.04, 0.04, 0.01);
        w.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.9f, 1.5f);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2f, 0.6f);
    }

    // ===== 리볼버 소리 · 반동 =====

    public static void revolverSound(Player p, Location from, float vol) {
        World w = p.getWorld();
        w.spawnParticle(Particle.SMOKE, from, 4, 0.04, 0.04, 0.04, 0.02);
        w.playSound(from, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, vol, 1.1f);
        w.playSound(from, Sound.ENTITY_GENERIC_EXPLODE, 0.35f * vol, 1.9f);
    }

    /** 카메라를 deg 만큼 위로 (위치는 그대로 = 상대 텔레포트) */
    public static void kickCamera(Player p, double deg) {
        Location l = p.getLocation();
        l.setPitch((float) Math.max(-90, l.getPitch() - deg));
        p.teleport(l, PlayerTeleportEvent.TeleportCause.PLUGIN,
                TeleportFlag.Relative.VELOCITY_X, TeleportFlag.Relative.VELOCITY_Y, TeleportFlag.Relative.VELOCITY_Z,
                TeleportFlag.Relative.X, TeleportFlag.Relative.Y, TeleportFlag.Relative.Z, TeleportFlag.Relative.YAW);
    }
}
