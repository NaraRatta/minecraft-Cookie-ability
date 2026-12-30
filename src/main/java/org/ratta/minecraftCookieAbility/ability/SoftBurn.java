package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;

/**
 * 연소 공용 (2026-12-26, 108번부터) — 불이 붙지 않는 지속 피해. 바닐라 불은 화면을 가려서 (사용자 : "시야상으로 너무 테러") 작은 불꽃만 튐
 *   SoftBurn.init(plugin)                                    // 능력 생성자에서 한 번
 *   SoftBurn.apply(시전자, 대상, "출처", () -> 1초당 피해, 4000)   // 다시 부르면 시간 갱신 (1초 박자는 그대로)
 *   SoftBurn.clear(시전자 uuid, "출처")
 *   SoftBurn.ticking()                                       // 지금 들어가는 피해가 연소인지 ("피해를 줄 때마다" 효과에서 빼기)
 * 피해 = Kind.EXTRA (내구도 X), 넉백 X, 무적시간을 새로 주지 않음. 맞은 본인에게는 불꽃이 발밑에만 보임
 */
public final class SoftBurn {

    private static final class Burn {
        final UUID owner;
        final String source;
        final LivingEntity e;
        DoubleSupplier damage;
        long until, next;
        Particle.DustTransition dust;        // null = 불꽃, 아니면 이 색 가루 (109 핑크)

        Burn(UUID owner, String source, LivingEntity e, long next) {
            this.owner = owner;
            this.source = source;
            this.e = e;
            this.next = next;
        }
    }

    private static final Map<String, Burn> burns = new HashMap<>();
    private static boolean started, ticking;

    private SoftBurn() {
    }

    public static void init(JavaPlugin plugin) {
        if (started) return;
        started = true;
        Bukkit.getScheduler().runTaskTimer(plugin, SoftBurn::tick, 1L, 1L);
    }

    public static void apply(Player owner, LivingEntity e, String source, DoubleSupplier perSecond, long ms) {
        apply(owner, e, source, perSecond, ms, null);
    }

    public static void apply(Player owner, LivingEntity e, String source, DoubleSupplier perSecond, long ms, Particle.DustTransition dust) {
        if (e.isDead()) return;
        long now = System.currentTimeMillis();
        Burn b = burns.computeIfAbsent(owner.getUniqueId() + "/" + source + "/" + e.getUniqueId(), k -> new Burn(owner.getUniqueId(), source, e, now + 1000));
        b.damage = perSecond;
        b.until = now + ms;
        b.dust = dust;
    }

    public static void clear(UUID owner, String source) {
        burns.values().removeIf(b -> b.owner.equals(owner) && b.source.equals(source));
    }

    public static boolean ticking() {
        return ticking;
    }

    private static void tick() {
        if (burns.isEmpty()) return;
        long now = System.currentTimeMillis();
        boolean fx = Bukkit.getCurrentTick() % 5 == 0;
        for (Map.Entry<String, Burn> en : List.copyOf(burns.entrySet())) {            // 피해를 주는 동안 목록이 바뀔 수 있음
            Burn b = en.getValue();
            Player p = Bukkit.getPlayer(b.owner);
            if (p == null || !b.e.isValid() || b.e.isDead() || b.e.getWorld() != p.getWorld() || !AbilityUtil.canHit(p, b.e)) {
                burns.remove(en.getKey());
                continue;
            }
            if (now >= b.next) {
                b.next += 1000;
                double total = b.damage.getAsDouble();
                int was = b.e.getNoDamageTicks();
                ticking = true;
                try {
                    b.e.setNoDamageTicks(0);
                    try (var look = DamageLook.minor(p)) {
                        AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(b.e, total, p, AbilityUtil.Kind.EXTRA));
                    }
                    b.e.setNoDamageTicks(was);
                } finally {
                    ticking = false;
                }
            }
            if (now >= b.until && b.next > b.until) burns.remove(en.getKey());
            else if (fx) flames(b.e, b.dust);
        }
    }

    private static void flames(LivingEntity e, Particle.DustTransition dust) {
        Location at = e.getLocation(), mid = at.clone().add(0, e.getHeight() / 2, 0);
        for (Player v : e.getWorld().getPlayers()) {
            if (v.getLocation().distanceSquared(at) > 48 * 48) continue;
            if (dust != null) {
                if (v == e) v.spawnParticle(Particle.DUST_COLOR_TRANSITION, at, 1, 0.3, 0.05, 0.3, 0, dust);
                else v.spawnParticle(Particle.DUST_COLOR_TRANSITION, mid, 3, e.getWidth() / 3, e.getHeight() / 4, e.getWidth() / 3, 0, dust);
            } else if (v == e) v.spawnParticle(Particle.SMALL_FLAME, at, 1, 0.3, 0.05, 0.3, 0.01);
            else v.spawnParticle(Particle.FLAME, mid, 3, e.getWidth() / 3, e.getHeight() / 4, e.getWidth() / 3, 0.02);
        }
    }
}
