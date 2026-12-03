package org.ratta.minecraftCookieAbility.ability;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * 로딩되지 않은 청크로 날아간 디스플레이 정리 (2026-12-03)
 *   그런 곳에 들어간 엔티티는 isValid() 가 거짓이 되어 능력이 잊어버리지만, 메모리에는 남아 청크가 다시 로딩되면 그 자리에 박힌 채 나타남
 *   → 저장하지 않는 (setPersistent(false)) 디스플레이가 세계에서 빠지면 바로 완전히 지움
 *   💡 디스플레이를 지울 때 isValid() 를 확인하지 말 것 (remove() 는 이미 지워진 것에 불러도 됨)
 */
public final class DisplayGuard implements Listener {

    private final JavaPlugin plugin;

    public DisplayGuard(JavaPlugin plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler
    public void onLeave(EntityRemoveFromWorldEvent event) {
        Entity e = event.getEntity();
        if (!(e instanceof Display || e instanceof Interaction) || e.isPersistent() || e.isDead() || !plugin.isEnabled()) return;
        plugin.getServer().getScheduler().runTask(plugin, () -> {      // 다음 틱 : 다른 세계로 옮기는 중이면 다시 유효해짐
            if (!e.isDead() && !e.isValid()) e.remove();
        });
    }
}
