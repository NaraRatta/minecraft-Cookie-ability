package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 행동속도 감소 공용 (2026-12-26, 107번 Q 부터) — 이동 · 점프력 · 공격속도 · 능력 쿨타임이 한꺼번에 느려짐
 *   ActionSpeed.apply(대상, "출처", 0.7)   // 70% (= -30%)
 *   ActionSpeed.clear(대상, "출처")        // 거는 쪽이 꼭 풀 것 (시간제 X)
 * 고정 값 : 저지불가 · CC 감소 · 보스 배율을 받지 않음. 여러 출처가 겹치면 가장 강한 것 하나만
 * 쿨타임 = 공용 4칸 (cool_*) 이 천천히 줄어듦 (AbilityManager.tickCooldowns). 능력이 따로 재는 시간은 X
 * 몹 = 이동 · 점프만 (바닐라 몹은 공격 간격을 바꿀 수 없음)
 */
public final class ActionSpeed {

    private static final String KEY = "action_speed";
    private static final NamespacedKey MOD = new NamespacedKey("minecraftcookieability", KEY);
    private static final Attribute[] PLAYER = {Attribute.JUMP_STRENGTH, Attribute.ATTACK_SPEED};
    private static final Attribute[] MOB = {Attribute.JUMP_STRENGTH, Attribute.MOVEMENT_SPEED, Attribute.FLYING_SPEED};
    private static final Map<UUID, Map<String, Double>> sources = new HashMap<>();

    private ActionSpeed() {
    }

    public static void apply(LivingEntity e, String source, double mult) {
        sources.computeIfAbsent(e.getUniqueId(), k -> new HashMap<>()).put(source, mult);
        refresh(e);
    }

    public static void clear(LivingEntity e, String source) {
        Map<String, Double> m = sources.get(e.getUniqueId());
        if (m == null || m.remove(source) == null) return;
        if (m.isEmpty()) sources.remove(e.getUniqueId());
        refresh(e);
    }

    /** 지금 행동속도 배율 (1 = 그대로) */
    public static double of(UUID id) {
        Map<String, Double> m = sources.get(id);
        double min = 1;
        if (m != null) for (double v : m.values()) min = Math.min(min, v);
        return min;
    }

    private static void refresh(LivingEntity e) {
        double mult = of(e.getUniqueId());
        for (Attribute a : e instanceof Player ? PLAYER : MOB) {
            AttributeInstance inst = e.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(MOD);
            if (mult < 1) inst.addTransientModifier(new AttributeModifier(MOD, mult - 1, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        if (!(e instanceof Player p)) return;
        if (mult < 1) PlayerSpeed.slow(p, KEY, mult);        // 시야 변화 X
        else PlayerSpeed.clear(p, KEY);
    }
}
