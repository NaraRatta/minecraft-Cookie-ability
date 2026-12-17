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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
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
 *   줄 맨 앞 [키] = 굵은 흰색 + 기술 사이 경계선, "※" · "•" 로 시작하는 줄 = 전부 회색, 나머지 = 흰색
 *   작은따옴표로 감싼 용어 (2026-12-06) = 그 능력 terms 의 이름이면 밑줄 + 마우스 설명
 *     (채팅은 마우스 설명이 겹쳐 뜨지 않으므로 설명 안의 용어는 색만 + 같은 칸 아래에 그 설명)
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

    /** 설명 본문을 꾸밈 없는 글자로 (고급 뽑기 창의 아이템 설명, 2026-12-18) — 색 표시는 보이는 글자만, 따옴표 X */
    public List<String> plain(int id) {
        ConfigurationSection sec = yaml.getConfigurationSection(String.valueOf(id));
        List<String> out = new ArrayList<>();
        if (sec == null) return out;
        for (String line : sec.getStringList("lines")) {
            String t = line.replaceAll("\\{[a-z]+:([^|}]*)[^}]*}", "$1").replace(String.valueOf(QUOTE), "");
            out.add(t);
        }
        return out;
    }

    /** 능력 설명을 채팅으로 보여 줌. 설명이 없으면 false */
    public boolean show(Player player, int id) {
        ConfigurationSection sec = yaml.getConfigurationSection(String.valueOf(id));
        if (sec == null) return false;
        List<String> lines = sec.getStringList("lines");
        Map<String, Term> terms = terms(sec);

        player.sendMessage(LINE);
        player.sendMessage(Component.text(id + "번 - " + sec.getString("name", ""), NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        player.sendMessage(Component.text("밑줄 친 글자에 마우스를 올리면 자세히 (채팅창을 연 채로)", NamedTextColor.DARK_GRAY));
        boolean first = true;
        for (String line : lines) {
            if (line.startsWith("[")) {          // 들여쓰기 없는 [키] = 새 기술
                player.sendMessage(first ? Component.empty() : SPLIT);
                first = false;
            }
            player.sendMessage(render(expand(line, terms)));
        }
        player.sendMessage(LINE);
        return true;
    }

    private static final char QUOTE = 39;   // 작은따옴표 — 용어 표시

    /** 용어 하나 : 글자 색 종류 + 마우스 설명 줄 (2026-12-06) */
    private record Term(String kind, List<String> lines) {}

    private static Map<String, Term> terms(ConfigurationSection sec) {
        Map<String, Term> out = new HashMap<>();
        for (Map<?, ?> e : sec.getMapList("terms")) {
            Object k = e.get("k");
            if (k == null) continue;
            Object c = e.get("c");
            List<String> lines = new ArrayList<>();
            if (e.get("lines") instanceof List<?> l) for (Object o : l) lines.add(String.valueOf(o));
            String kind = c == null ? "w" : String.valueOf(c);
            out.put(String.valueOf(k), new Term(COLORS.containsKey(kind) ? kind : "w", lines));
        }
        return out;
    }

    /** 본문의 따옴표 용어 → {종류:용어|설명…} */
    private static String expand(String line, Map<String, Term> terms) {
        if (terms.isEmpty()) return line;
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < line.length()) {
            char ch = line.charAt(i);
            int j = ch == QUOTE ? line.indexOf(QUOTE, i + 1) : -1;
            Term t = j > i ? terms.get(line.substring(i + 1, j)) : null;
            if (t == null) { out.append(ch); i++; continue; }
            String key = line.substring(i + 1, j);
            out.append('{').append(t.kind).append(':').append(key);
            for (String tip : tips(key, terms)) out.append('|').append(tip);
            out.append('}');
            i = j + 1;
        }
        return out.toString();
    }

    /** 용어 마우스 설명 줄 : 자기 설명 + 그 안에 나온 용어 설명 (3단까지, 같은 용어는 한 번) */
    private static List<String> tips(String key, Map<String, Term> terms) {
        List<String> out = new ArrayList<>();
        Set<String> seen = new HashSet<>(Set.of(key));
        List<String> subs = new ArrayList<>();
        for (String l : terms.get(key).lines) out.add(colorOnly(l, terms, subs));
        for (int depth = 1; depth < 3 && !subs.isEmpty(); depth++) {
            List<String> next = new ArrayList<>();
            for (String sub : subs) {
                if (!seen.add(sub)) continue;
                Term st = terms.get(sub);
                for (int n = 0; n < st.lines.size(); n++) {
                    String l = colorOnly(st.lines.get(n), terms, next);
                    out.add(n == 0 ? "{" + st.kind + ":" + sub + "} : " + l : "   " + l);
                }
            }
            subs = next;
        }
        return out;
    }

    /** 설명 줄 안의 따옴표 용어 → {종류:용어} (색만), 찾은 용어는 subs 에 */
    private static String colorOnly(String line, Map<String, Term> terms, List<String> subs) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < line.length()) {
            char ch = line.charAt(i);
            int j = ch == QUOTE ? line.indexOf(QUOTE, i + 1) : -1;
            Term t = j > i ? terms.get(line.substring(i + 1, j)) : null;
            if (t == null) { out.append(ch); i++; continue; }
            String key = line.substring(i + 1, j);
            out.append('{').append(t.kind).append(':').append(key).append('}');
            if (!subs.contains(key)) subs.add(key);
            i = j + 1;
        }
        return out.toString();
    }

    /** 한 줄 → 색 입힌 글 */
    static Component render(String line) {
        String head = line.stripLeading();
        if (head.startsWith("※") || head.startsWith("•")) return inline(line, NamedTextColor.GRAY, false);
        TextComponent.Builder out = Component.text().color(NamedTextColor.WHITE);
        Matcher km = KEY.matcher(line);
        if (km.find()) {
            out.append(Component.text(km.group(1)));
            out.append(Component.text(km.group(2), NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
            line = line.substring(km.end());
        }
        out.append(inline(line, NamedTextColor.WHITE, false));
        return out.build();
    }

    /** 표시가 섞인 글 → 글자 조각들. inHover = 마우스 설명 안 (겹친 마우스 설명은 안 뜨므로 괄호로 풀어 씀) */
    private static Component inline(String s, TextColor base, boolean inHover) {
        TextComponent.Builder out = Component.text().color(base);
        StringBuilder plain = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            Tag t = s.charAt(i) == '{' ? tagAt(s, i) : null;
            if (t == null) { plain.append(s.charAt(i++)); continue; }
            if (!plain.isEmpty()) { out.append(Component.text(plain.toString())); plain.setLength(0); }
            out.append(tag(t, inHover));
            i = t.end;
        }
        if (!plain.isEmpty()) out.append(Component.text(plain.toString()));
        return out.build();
    }

    private static Component tag(Tag t, boolean inHover) {
        TextColor color = COLORS.get(t.kind);
        boolean chip = t.kind.equals("d") || t.kind.equals("r");
        List<String> tips = chip ? t.parts : t.parts.subList(1, t.parts.size());
        String shown = chip ? (t.kind.equals("d") ? "[상세]" : "[범위]") : t.parts.get(0);
        Component c = inline(shown, color, inHover);
        if (tips.isEmpty()) return c;
        if (inHover) {
            TextComponent.Builder b = Component.text().append(c).append(Component.text(" (", NamedTextColor.GRAY));
            for (int k = 0; k < tips.size(); k++) {
                if (k > 0) b.append(Component.text(" · ", NamedTextColor.GRAY));
                b.append(inline(tips.get(k), NamedTextColor.GRAY, true));
            }
            return b.append(Component.text(")", NamedTextColor.GRAY)).build();
        }
        TextComponent.Builder hover = Component.text().color(NamedTextColor.WHITE);
        boolean firstLine = true;
        for (String tip : tips) {
            String th = tip.stripLeading();
            TextColor col = th.startsWith("※") || th.startsWith("•") ? NamedTextColor.GRAY : NamedTextColor.WHITE;
            for (String line : wrap(tip)) {                     // 2026-12-06 : 옆으로 넘치지 않게 자동 줄바꿈
                if (!firstLine) hover.append(Component.newline());
                firstLine = false;
                hover.append(inline(line, col, true));
            }
        }
        if (!chip) c = c.decorate(TextDecoration.UNDERLINED);
        return c.hoverEvent(HoverEvent.showText(hover.build()));
    }

    // ===== 마우스 설명 줄바꿈 (2026-12-06 사용자 : 화면이 좁은 사람은 설명이 옆으로 넘침) =====
    // 채팅 마우스 설명은 줄을 안 바꿔서, 글자 폭으로 재서 WRAP_PX 넘으면 띄어쓰기에서 다음 줄로 (표시 {..} 는 안 자름)
    private static final int WRAP_PX = 180;
    private static final String WRAP_INDENT = "   ";

    static List<String> wrap(String line) {
        int lead = 0;
        while (lead < line.length() && line.charAt(lead) == ' ') lead++;
        String indent = line.substring(0, lead);
        List<String> words = new ArrayList<>();
        StringBuilder w = new StringBuilder();
        int i = lead;
        while (i < line.length()) {
            char ch = line.charAt(i);
            Tag t = ch == '{' ? tagAt(line, i) : null;
            if (t != null) { w.append(line, i, t.end); i = t.end; continue; }
            if (ch == ' ') {
                words.add(w.toString());
                w.setLength(0);
            } else w.append(ch);
            i++;
        }
        words.add(w.toString());
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder(indent);
        int width = px(indent);
        boolean empty = true;                                  // 이 줄에 아직 낱말 없음
        for (String word : words) {
            if (word.isEmpty()) continue;
            int ww = px(visible(word));
            if (!empty && width + 4 + ww > WRAP_PX) {
                out.add(cur.toString());
                cur.setLength(0);
                cur.append(indent).append(WRAP_INDENT);
                width = px(cur.toString());
                empty = true;
            }
            if (!empty) { cur.append(' '); width += 4; }
            cur.append(word);
            width += ww;
            empty = false;
        }
        out.add(cur.toString());
        return out;
    }

    /** 표시를 마우스 설명 안에서 보이는 글자로 ("글 (설명 · 설명)") */
    private static String visible(String s) {
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < s.length()) {
            Tag t = s.charAt(i) == '{' ? tagAt(s, i) : null;
            if (t == null) { out.append(s.charAt(i++)); continue; }
            boolean chip = t.kind.equals("d") || t.kind.equals("r");
            out.append(chip ? "[상세]" : visible(t.parts.get(0)));
            List<String> tips = chip ? t.parts : t.parts.subList(1, t.parts.size());
            if (!tips.isEmpty()) {
                out.append(" (");
                for (int k = 0; k < tips.size(); k++) out.append(k > 0 ? " · " : "").append(visible(tips.get(k)));
                out.append(")");
            }
            i = t.end;
        }
        return out.toString();
    }

    /** 마인크래프트 글꼴 대략 폭 (한글 · 한자 9, 띄어쓰기 4, 나머지 6) */
    private static int px(String s) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            w += c == ' ' ? 4 : (c >= 0x1100 && c <= 0x11FF) || (c >= 0x3130 && c <= 0x318F) || (c >= 0xAC00 && c <= 0xD7A3) || (c >= 0x4E00 && c <= 0x9FFF) ? 9 : 6;
        }
        return w;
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
