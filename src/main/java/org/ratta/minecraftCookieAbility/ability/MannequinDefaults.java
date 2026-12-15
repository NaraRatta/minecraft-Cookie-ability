package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.entity.Mannequin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

/**
 * 모든 마네킹 (분신 · 빌더 일꾼 · 복제 몸 등) 의 기본 효과 : 화염 저항 · 수중 호흡 (무한, 입자 · 아이콘 X).
 * 2026-12-08 사용자 요청. 소환 다음 틱에 붙임 (소환 중에는 효과를 붙이지 않음).
 */
public final class MannequinDefaults implements Listener {
    private static MannequinDefaults instance;
    private final JavaPlugin plugin;

    private MannequinDefaults(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public static void init(JavaPlugin plugin) {
        if (instance != null) return;
        instance = new MannequinDefaults(plugin);
        plugin.getServer().getPluginManager().registerEvents(instance, plugin);
    }

    /** 이 태그가 있는 마네킹은 기본 효과 X (26 환등사 : 물 · 용암 피해가 주인에게 가야 함) */
    public static final String RAW_TAG = "cookie_mannequin_raw";

    /** 마네킹에 기본 효과를 붙임 (이미 있으면 그대로) */
    public static void apply(Mannequin m) {
        if (!m.isValid() || m.getScoreboardTags().contains(RAW_TAG)) return;
        if (!m.hasPotionEffect(PotionEffectType.FIRE_RESISTANCE))
            m.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        if (!m.hasPotionEffect(PotionEffectType.WATER_BREATHING))
            m.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        m.setFireTicks(0);
        m.setRemainingAir(m.getMaximumAir());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSpawn(EntitySpawnEvent event) {
        if (event.getEntity() instanceof Mannequin m) plugin.getServer().getScheduler().runTask(plugin, () -> apply(m));
    }
}
