package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.Sound;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.WingAbility;
import org.ratta.minecraftCookieAbility.ability.Wings;

/**
 * 89번 - 빛의 날개 [앉기 + F] 달기 · 떼기 (Claude, 2026-12-02, 시험용 · 기술 없음)
 *   거대한 입체 날개 (공용 Wings). 그림 = GPT 시안 C (사용자 선택)
 */
public class Ability89_WingModel extends WingAbility {

    public Ability89_WingModel(MinecraftCookieAbility plugin) {
        super(plugin, Wings.LIGHT, Sound.ITEM_ARMOR_EQUIP_ELYTRA);
    }

    @Override
    public int id() {
        return 89;
    }

    @Override
    public String name() {
        return "빛의 날개";
    }
}
