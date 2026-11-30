package org.ratta.minecraftCookieAbility;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 능력 설명 — src/main/resources/ability-descriptions.yml 에서 읽어 옴.
 * 설명을 고치려면 그 파일만 고치고 다시 빌드하면 됩니다.
 */
public class AbilityDescriptions {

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
        for (String line : lines) {
            NamedTextColor color;
            String trimmed = line.stripLeading();
            if (trimmed.startsWith("[")) color = NamedTextColor.AQUA;
            else if (trimmed.startsWith("패시브")) color = NamedTextColor.LIGHT_PURPLE;
            else if (trimmed.startsWith("※")) color = NamedTextColor.GRAY;
            else color = NamedTextColor.WHITE;
            player.sendMessage(Component.text(line, color));
        }
        player.sendMessage(Component.text("━━━━━━━━━━━━━━━━━━━━", NamedTextColor.DARK_GRAY));
        return true;
    }
}
