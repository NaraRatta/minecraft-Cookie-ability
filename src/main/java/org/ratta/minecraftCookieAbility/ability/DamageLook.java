package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/**
 * 피해 숫자의 종류 (2026-12-30, 사용자) — 피해량에는 영향 X, 숫자 모양만 다름.
 *   간섭 = 지속 피해 · 딸린 피해 (가늘고 작게) / 일반 = 그 밖 전부 (두껍게) / 특수직접 = 정해 둔 16개 능력 (다른 글씨체)
 *   특수직접은 플레이어에게 알리지 않음 (사용자) → 설명 · 도감 · 채팅에 쓰지 말 것.
 * 쓰는 법 : try (var look = DamageLook.special(p)) { AbilityUtil.abilityDamage(...); }
 * hptextbar 플러그인이 숫자를 띄울 때 of(event) 를 리플렉션으로 부름 → 클래스 · 메서드 이름과 번호를 바꾸면 그쪽도 같이.
 */
public final class DamageLook {

    public static final int NORMAL = 0, MINOR = 1, SPECIAL = 2;

    /** close() 하면 바깥 종류로 돌아감 (피해 안에서 또 피해를 줘도 안 섞임) */
    public static final class Scope implements AutoCloseable {
        private final int kind;
        private final Player source;
        private final Scope outer = current;

        private Scope(Player source, int kind) {
            this.source = source;
            this.kind = kind;
            current = this;
        }

        @Override
        public void close() {
            current = outer;
        }
    }

    private static Scope current;
    /** "지금 이 사람이 주는 피해는 특수직접" (몇 초 안에 주는 피해 등). 종류를 직접 정한 피해에는 안 물어봄 */
    private static final List<Predicate<Player>> windows = new ArrayList<>();

    private DamageLook() {}

    public static Scope minor(Player source) {
        return new Scope(source, MINOR);
    }

    public static Scope special(Player source) {
        return new Scope(source, SPECIAL);
    }

    /** 특수직접 아니면 일반으로 못 박음 (window 도 안 봄) */
    public static Scope special(Player source, boolean yes) {
        return new Scope(source, yes ? SPECIAL : NORMAL);
    }

    public static void window(Predicate<Player> special) {
        windows.add(special);
    }

    /** 피해 이벤트 하나에 한 번만 부를 것 (처음 한 번만 특수인 능력이 있음) */
    public static int of(EntityDamageByEntityEvent event) {
        Entity d = event.getDamager();
        if (d instanceof Projectile pr && pr.getShooter() instanceof Entity shooter) d = shooter;
        if (!(d instanceof Player p)) return NORMAL;
        if (current != null && current.source == p) return current.kind;     // 가시 등 맞은 쪽이 되돌려 준 피해는 아님
        for (Predicate<Player> w : windows) if (w.test(p)) return SPECIAL;
        return NORMAL;
    }
}
