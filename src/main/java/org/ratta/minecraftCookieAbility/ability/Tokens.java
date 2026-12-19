package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.DoubleSupplier;
import java.util.function.IntSupplier;

/**
 * 토큰 (충전식 사용 횟수) 공통 도구 — 2026-12-04 메모 반영 (6 · 8 · 23번)
 * 토큰이 가득 차 있다가 1개 쓰면 그때부터 충전 시작, 충전 시간은 cool 칸 (기술가속 적용).
 * 능력은 ticksPassively = true 로 하고 onTick 에서 tick() 을, clear 에서 clear() 를 부를 것.
 */
public final class Tokens {

    private final IntSupplier maxOf;
    private final DoubleSupplier rechargeOf;
    private final Cool cool;
    private final Map<UUID, Integer> count = new HashMap<>();

    public Tokens(int max, double recharge, Cool cool) {
        this(() -> max, () -> recharge, cool);
    }

    /** /rk-patch 값 (Patch.Val) — 쓸 때마다 읽음 */
    public Tokens(Patch.Val max, Patch.Val recharge, Cool cool) {
        this(max::i, recharge::d, cool);
    }

    public Tokens(int max, Patch.Val recharge, Cool cool) {
        this(() -> max, recharge::d, cool);
    }

    public Tokens(IntSupplier max, DoubleSupplier recharge, Cool cool) {
        this.maxOf = max;
        this.rechargeOf = recharge;
        this.cool = cool;
    }

    public int max() {
        return maxOf.getAsInt();
    }

    public int get(Player p) {
        int max = max();
        return Math.min(max, count.getOrDefault(p.getUniqueId(), max));
    }

    /** 1개 사용 (없으면 false) */
    public boolean use(Player p, AbilityManager m) {
        int c = get(p);
        if (c <= 0) return false;
        if (c >= max()) m.setCooldown(p, cool, rechargeOf.getAsDouble() * AbilityUtil.quickCharge(p));   // 빠른 장전 (2026-12-19)
        count.put(p.getUniqueId(), c - 1);
        return true;
    }

    /** 0.1초마다 : 충전 */
    public void tick(Player p, AbilityManager m) {
        int c = get(p);
        int max = max();
        if (c >= max || !m.isReady(p, cool)) return;
        c++;
        count.put(p.getUniqueId(), c);
        if (c < max) m.setCooldown(p, cool, rechargeOf.getAsDouble() * AbilityUtil.quickCharge(p));   // 빠른 장전 (2026-12-19)
    }

    public boolean full(Player p) {
        return get(p) >= max();
    }

    /** "이름 1/2 (충전 3.2s)" — 가득 차 있으면 null */
    public String bar(Player p, AbilityManager m, String name) {
        int c = get(p);
        int max = max();
        if (c >= max) return null;
        return name + " " + c + "/" + max + "  (충전 " + Cool.format(m.get(p, cool)) + "s)";
    }

    public void clear(UUID id) {
        count.remove(id);
    }
}
