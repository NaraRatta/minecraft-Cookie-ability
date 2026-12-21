package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.Material;

import java.util.List;

/** 애드온 하나 (메뉴 › 캐릭터 › 레벨 칸). 순서 = 열리는 순서, 효과는 능력 안에서 AddOns.on(p, 번호, 순서) 로 확인 */
public record AddOn(String name, Material icon, List<String> lore) {
    public static AddOn of(String name, Material icon, String... lore) {
        return new AddOn(name, icon, List.of(lore));
    }
}
