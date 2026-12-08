package org.ratta.minecraftCookieAbility.ability;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;

/**
 * 아이템 · 블록 한글 이름 (서버에는 한국어 언어 파일이 없어서 resources/lang/ko_kr_names.json 을 씀).
 * 파일 = 마인크래프트 ko_kr.json 에서 item.minecraft.* · block.minecraft.* 만 뽑은 것 (2026-12-08, 26.3 기준).
 * 새 버전 아이템이 없으면 영문 id 로 대신함. 채팅에 띄울 땐 Component.translatable 도 가능 (클라이언트 언어로 보임).
 */
public final class KoreanNames {
    private static Map<String, String> names;

    private KoreanNames() {
    }

    private static Map<String, String> names() {
        if (names == null) {
            try (InputStream in = KoreanNames.class.getResourceAsStream("/lang/ko_kr_names.json")) {
                names = in == null ? Map.of() : new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8),
                        new TypeToken<Map<String, String>>() { }.getType());
            } catch (Exception e) {
                names = Map.of();
            }
        }
        return names;
    }

    /** 한글 이름 (없으면 영문 id 를 보기 좋게) */
    public static String of(Material m) {
        String key = m.getKey().getKey();
        Map<String, String> n = names();
        String v = n.get((m.isBlock() ? "block.minecraft." : "item.minecraft.") + key);
        if (v == null) v = n.get((m.isBlock() ? "item.minecraft." : "block.minecraft.") + key);
        return v != null ? v : key.replace('_', ' ');
    }

    public static String of(ItemStack item) {
        return of(item.getType());
    }
}
