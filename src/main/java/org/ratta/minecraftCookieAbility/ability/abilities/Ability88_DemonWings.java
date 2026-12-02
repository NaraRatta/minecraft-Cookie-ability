package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.Sound;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.WingAbility;
import org.ratta.minecraftCookieAbility.ability.Wings;

/**
 * 88번 - 악마 날개 [앉기 + F] 달기 · 떼기 (Claude, 2026-12-02, 시험용 · 기술 없음)
 *   박쥐 모양 검은 입체 날개 (공용 Wings), 89번 빛의 날개보다 작음 (한쪽 약 2.9블록)
 */
public class Ability88_DemonWings extends WingAbility {

    public Ability88_DemonWings(MinecraftCookieAbility plugin) {
        super(plugin, Wings.DEMON, Sound.ENTITY_ENDER_DRAGON_FLAP);
    }

    @Override
    public int id() {
        return 88;
    }

    @Override
    public String name() {
        return "악마 날개";
    }
}
