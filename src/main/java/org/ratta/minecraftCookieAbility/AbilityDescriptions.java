package org.ratta.minecraftCookieAbility;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 능력 설명 — src/main/resources/ability-descriptions.yml 에서 읽어 옴.
 * 설명을 고치려면 그 파일만 고치고 다시 빌드하면 됩니다.
 *
 * 색 표시 (2026-12-05 사용자 지정) : {종류:글자}
 *   ad = 공격력 (주황) · ap = 마법 (하늘) · cd = 쿨타임 (연보라) · cdx = 기술가속 안 받는 쿨타임 (진보라)
 *   cc = CC기 (빨강) · ok = 특수 (부활 · 체력 1 아래로 안 떨어짐 · CC 면역 등, 연두) · g = 부가 설명 (회색)
 *   줄 맨 앞 [키] = 굵은 흰색, "※" 로 시작하는 줄 = 전부 회색, 나머지 = 흰색
 */
public class AbilityDescriptions {

    private static final Pattern TAG = Pattern.compile("\\{(ad|ap|cdx|cd|cc|ok|g):([^}]*)}");
    private static final Pattern KEY = Pattern.compile("^(\\s*)(\\[[^\\]]*])");
    private static final Map<String, TextColor> COLORS = Map.of(
            "ad", TextColor.color(0xFFA040),
            "ap", TextColor.color(0x6FD6FF),
            "cd", TextColor.color(0xD2B4FF),
            "cdx", TextColor.color(0x9A5CE6),
            "cc", TextColor.color(0xFF5555),
            "ok", TextColor.color(0xA6E85A),
            "g", NamedTextColor.GRAY);

    private final YamlConfiguration yaml;

    public AbilityDescriptions(JavaPlugin plugin) {
        YamlConfiguration loaded = new YamlConfiguration();
        try (InputStream in = plugin.getResource("ability-descriptions.yml")) {
            if (in != null) loaded = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
            else plugin.getLogger().warning("ability-descriptions.yml 을 찾을 수 없습니다.");
        } catch (Exception e) {
            plugin.getLogger().warning("ability-descriptions.yml 을 읽지 못했습니다: " + e.getMessage());
        }
        this.yaml = loaded;
    }

    /** 능력 설명을 채팅으로 보여 줌. 설명이 없으면 false */
    public boolean show(Player player, int id) {
        ConfigurationSection sec = yaml.getConfigurationSection(String.valueOf(id));
        if (sec == null) return false;
        String name = sec.getString("name", "");
        List<String> lines = sec.getStringList("lines");

        player.sendMessage(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY));
        player.sendMessage(Component.text(id + "번 - " + name, NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        for (String line : lines) player.sendMessage(render(line));
        player.sendMessage(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY));
        return true;
    }

    /** 한 줄 → 색 입힌 글 */
    static Component render(String line) {
        if (line.stripLeading().startsWith("※")) return Component.text(TAG.matcher(line).replaceAll("$2"), NamedTextColor.GRAY);
        TextComponent.Builder out = Component.text().color(NamedTextColor.WHITE);
        Matcher km = KEY.matcher(line);
        int pos = 0;
        if (km.find()) {
            out.append(Component.text(km.group(1)));
            out.append(Component.text(km.group(2), NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
            pos = km.end();
        }
        Matcher m = TAG.matcher(line);
        while (m.find(pos)) {
            if (m.start() > pos) out.append(Component.text(line.substring(pos, m.start())));
            out.append(Component.text(m.group(2), COLORS.get(m.group(1))));
            pos = m.end();
        }
        if (pos < line.length()) out.append(Component.text(line.substring(pos)));
        return out.build();
    }
}
