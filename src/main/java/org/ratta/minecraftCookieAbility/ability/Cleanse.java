package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.stat.Disarm;
import org.ratta.minecraftCookieAbility.stat.StatEffects;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

/**
 * 정화 공용 (2026-12-24, 2번 공의부터) — 지금 걸린 해로운 효과를 모두 지움
 *   해로운 포션 · 불 · 얼음 · 속박 · 경직 · 무장해제 · 침묵(해킹) · 감속 · 스탯 감소 · 치유금지, 저지불가가 멈춰 둔 것까지 + 능력이 onCleanse 로 등록한 것 (90 감전)
 * 새 디버프 관리 도구를 만들면 여기에도 추가할 것
 * ⚠ 피해 이벤트 안 (독 피해 등) 에서는 바로 부르지 말고 다음 틱에 — 포션 목록을 도는 중일 수 있음
 */
public final class Cleanse {

    private static final List<Predicate<LivingEntity>> extra = new ArrayList<>();

    private Cleanse() {
    }

    /** 능력이 따로 관리하는 디버프 : 정화될 때 불림. 지운 것이 있으면 true 를 돌려줄 것 */
    public static void onCleanse(Predicate<LivingEntity> c) {
        extra.add(c);
    }

    /** @return 지운 것이 있으면 true */
    public static boolean all(LivingEntity e) {
        return all(e, Set.of());
    }

    /** keep = 지우지 않을 포션 효과 (스스로 건 것 — 10번 마리오네트) */
    public static boolean all(LivingEntity e, Set<PotionEffectType> keep) {
        boolean any = e.getFireTicks() > 0 || e.getFreezeTicks() > 0 || Root.isRooted(e) || Root.isStaggered(e) || Disarm.isDisarmed(e) || HealBan.isBanned(e) || HealBan.isBlocked(e)
                || e instanceof Player p && AbilityUtil.isSilenced(p);
        HealBan.clear(e);
        for (PotionEffect pe : new ArrayList<>(e.getActivePotionEffects())) {
            if (pe.getType().getEffectCategory() != PotionEffectType.Category.HARMFUL || keep.contains(pe.getType())) continue;
            e.removePotionEffect(pe.getType());
            any = true;
        }
        any |= Unstoppable.forget(e, keep);
        Root.clear(e);
        Disarm.clear(e);
        any |= Slow.clearAll(e);
        any |= StatEffects.clearHarmful(e);
        for (Predicate<LivingEntity> c : extra) any |= c.test(e);
        AbilityUtil.unsilence(e.getUniqueId());
        if (e.getFireTicks() > 0) e.setFireTicks(0);
        e.setFreezeTicks(0);
        return any;
    }
}
