package org.ratta.minecraftCookieAbility;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.event.HoverEvent;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 능력 설명 — src/main/resources/ability-descriptions.yml 에서 읽어 옴.
 * 설명을 고치려면 그 파일만 고치고 다시 빌드하면 됩니다.
 *
 * 색 표시 (2026-12-05 사용자 지정) : {종류:보이는 글자|마우스 설명 1줄|2줄 …}
 *   ad = 공격력 (주황) · ap = 마법 (하늘) · cd = 쿨타임 (연보라) · cdx = 기술가속 안 받는 쿨타임 (진보라)
 *   cc = CC기 (빨강) · ok = 특수 (부활 · 체력 1 아래로 안 떨어짐 · CC 면역 등, 연두) · g = 부가 설명 (회색) · w = 흰색
 *   d = [상세] 칸 (회색, 글자 전부가 마우스 설명) · r = [범위] 칸 (노랑, 판정 범위)
 *   | 뒤는 마우스를 올리면 뜨는 네모 칸 (2026-12-06). 그 안에서도 {종류:글자} 색 표시 가능
 *   줄 맨 앞 [키] = 굵은 흰색 + 기술 사이 경계선, "※" 로 시작하는 줄 = 전부 회색, 나머지 = 흰색
 */
public class AbilityDescriptions {

    private static final Pattern KEY = Pattern.compile("^(\\s*)(\\[[^\\]]*])");
    private static final Map<String, TextColor> COLORS = Map.of(
            "ad", TextColor.color(0xFFA040),
            "ap", TextColor.color(0x6FD6FF),
            "cd", TextColor.color(0xD2B4FF),
            "cdx", TextColor.color(0x9A5CE6),
            "cc", TextColor.color(0xFF5555),
            "ok", TextColor.color(0xA6E85A),
            "g", NamedTextColor.GRAY,
            "w", NamedTextColor.WHITE,
            "d", NamedTextColor.GRAY,
            "r", TextColor.color(0xF0D060));
    private static final Component LINE = Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY);
    private static final Component SPLIT = Component.text("┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄┄", NamedTextColor.DARK_GRAY);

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

    /** 능력 이름 (없으면 빈 글자) */
    public String name(int id) {
        ConfigurationSection sec = yaml.getConfigurationSection(String.valueOf(id));
        return sec == null ? "" : sec.getString("name", "");
    }

    /** 능력 설명을 채팅으로 보여 줌. 설명이 없으면 false */
    public boolean show(Player player, int id) {
        ConfigurationSection sec = yaml.getConfigurationSection(String.valueOf(id));
        if (sec == null) return false;
        List<String> lines = sec.getStringList("lines");

        player.sendMessage(LINE);
        player.sendMessage(Component.text(id + "번 - " + sec.getString("name", ""), NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        player.sendMessage(Component.text("밑줄 · [상세] · [범위] 에 마우스를 올리면 자세히 (채팅창을 연 채로)", NamedTextColor.DARK_GRAY));
        boolean first = true;
        for (String line : lines) {
            if (line.startsWith("[")) {          // 들여쓰기 없는 [키] = 새 기술
                player.sendMessage(first ? Component.empty() : SPLIT);
                first = false;
            }
            player.sendMessage(render(line));
        }
        player.sendMessage(LINE);
        return true;
    }

    /** 한 줄 → 색 입힌 글 */
    static Component render(String line) {
        if (line.stripLeading().startsWith("※")) return inline(line, NamedTextColor.GRAY);
        TextComponent.Builder out = Component.text().color(NamedTextColor.WHITE);
        Matcher km = KEY.matcher(line);
        if (km.find()) {
            out.append(Component.text(km.group(1)));
            out.append(Component.text(km.group(2), NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
            line = line.substring(km.end());
        }
        out.append(inline(line, NamedTextColor.WHITE));
        return out.build();
    }

    /** 표시가 섞인 글 → 글자 조각들 */
    private static Component inline(String s, TextColor base) {
        TextComponent.Builder out = Component.text().color(base);
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            Tag t = s.charAt(i) == '{' ? tagAt(s, i) : null;
            if (t == null) { plain.append(s.charAt(i++)); continue; }
            if (!plain.isEmpty()) { out.append(Component.text(plain.toString())); plain.setLength(0); }
            out.append(tag(t));
            i = t.end;
        }
        if (!plain.isEmpty()) out.append(Component.text(plain.toString()));
        return out.build();
    }

    private static Component tag(Tag t) {
        TextColor color = COLORS.get(t.kind);
        boolean chip = t.kind.equals("d") || t.kind.equals("r");
        List<String> tips = chip ? t.parts : t.parts.subList(1, t.parts.size());
        String shown = chip ? (t.kind.equals("d") ? "[상세]" : "[범위]") : t.parts.get(0);
        Component c = inline(shown, color);
        if (tips.isEmpty()) return c;
        TextComponent.Builder hover = Component.text().color(NamedTextColor.WHITE);
        for (int k = 0; k < tips.size(); k++) {
            if (k > 0) hover.append(Component.newline());
            String tip = tips.get(k);
            hover.append(inline(tip, tip.startsWith("※") ? NamedTextColor.GRAY : NamedTextColor.WHITE));
        }
        if (!chip) c = c.decorate(TextDecoration.UNDERLINED);
        return c.hoverEvent(HoverEvent.showText(hover.build()));
    }

    private record Tag(String kind, List<String> parts, int end) {}

    /** s[i] = '{' 에서 {종류:…|…} 하나를 읽음 (안쪽 { } 짝 맞춤). 표시가 아니면 null */
    private static Tag tagAt(String s, int i) {
        int colon = s.indexOf(':', i);
        if (colon < 0 || colon - i > 4) return null;
        String kind = s.substring(i + 1, colon);
        if (!COLORS.containsKey(kind)) return null;
        List<String> parts = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int depth = 0;
        for (int j = colon + 1; j < s.length(); j++) {
            char ch = s.charAt(j);
            if (ch == '{') depth++;
            if (ch == '}') {
                if (depth == 0) { parts.add(cur.toString()); return new Tag(kind, parts, j + 1); }
                depth--;
            }
            if (ch == '|' && depth == 0) { parts.add(cur.toString()); cur.setLength(0); continue; }
            cur.append(ch);
        }
        return null;
    }
}
