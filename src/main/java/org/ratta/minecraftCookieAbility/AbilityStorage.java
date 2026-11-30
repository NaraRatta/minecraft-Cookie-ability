package org.ratta.minecraftCookieAbility;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.UUID;
import java.util.logging.Level;

/**
 * 플레이어별 능력 번호 저장소
 *
 * 저장 위치: plugins/minecraft-Cookie-ability/abilities.yml
 * 형식:
 *   players:
 *     <플레이어 UUID>:
 *       name: Steve      ← 사람이 파일을 볼 때 알아보기 위한 마지막 닉네임
 *       ability: 3       ← 능력 번호
 *
 * 능력이 바뀔 때마다 즉시 파일에 저장하므로 서버가 꺼졌다 켜져도(갑자기 꺼져도) 유지됩니다.
 */
public class AbilityStorage {

    /** 능력 없음 */
    public static final int NONE = 0;

    private final MinecraftCookieAbility plugin;
    private final File file;
    private YamlConfiguration data;

    public AbilityStorage(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "abilities.yml");
        load();
    }

    /** 파일에서 전체 데이터를 읽어옵니다. (서버 켜질 때) */
    public void load() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        this.data = YamlConfiguration.loadConfiguration(file);
    }

    /** 현재 데이터를 파일에 씁니다. */
    public void save() {
        try {
            data.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "능력 데이터(abilities.yml)를 저장하지 못했습니다.", e);
        }
    }

    private String path(UUID uuid) {
        return "players." + uuid;
    }

    /** 플레이어의 능력 번호 (없으면 0) */
    public int getAbility(UUID uuid) {
        return data.getInt(path(uuid) + ".ability", NONE);
    }

    /** 능력을 부여하고 바로 파일에 저장합니다. 0 을 넣으면 능력을 해제합니다. */
    public void setAbility(Player player, int ability) {
        String path = path(player.getUniqueId());
        if (ability == NONE) {
            data.set(path, null);
        } else {
            data.set(path + ".name", player.getName());
            data.set(path + ".ability", ability);
        }
        save();
    }
}
