package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 35번 - 조향사
 *   [검·도끼·괭이(낫)·곡괭이를 들고 Ctrl(앉기) + F] 내 모습(갑옷·무기 그대로)의 무적 마네킹을 남기고
 *       그 순간의 위치·바라보는 방향·체력·배고픔·버프/디버프를 기록. 지속 5초 + 마법 10당 0.3초.
 *       지속 중 우클릭 → 기록한 상태로 되돌아감 + 5초 동안 최대 체력 50% 만큼 흡수 보호막. 쿨타임 cool_ab 20초 (사용할 때부터)
 *   패시브 : 0.5초마다 위치·체력·배고픔을 기록 (5초가 지난 기록은 버림).
 *       죽으면 죽음을 취소하고 5초 전 상태로 되돌아감. 패시브 쿨타임 cool_ps 5분
 */
public class Ability35_Perfumer implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(35, "sit F", "cooldown", 20.0, "COOLDOWN");
    private static final Patch.Val DURATION_BASE = Patch.of(35, "sit F", "duration_base", 5.0, "DURATION_BASE");
    private static final Patch.Val DURATION_PER_10AP = Patch.of(35, "sit F", "duration_per_10ap", 0.3, "DURATION_PER_10AP");
    private static final Patch.Val SHIELD_RATIO = Patch.of(35, "right rewind", "shield_ratio", 0.5, "되돌아간 뒤 흡수 = 최대 체력 50%");
    private static final Patch.Val SHIELD_TICKS = Patch.ofInt(35, "right rewind", "shield_ticks", 100, "5초");
    private static final Patch.Val REWIND_COOLDOWN = Patch.of(35, "passive", "rewind_cooldown", 300.0, "패시브 되감기 쿨타임 (5분)");
    private static final Patch.Val HISTORY_MS = Patch.ofInt(35, "passive", "history_ms", 5000, "패시브: 5초 전까지 기록");
    // ===== 여기까지 =====
    private static final long RECORD_INTERVAL_MS = 500;     // 0.5초마다

    private record Snapshot(Location loc, double health, int food, float saturation, long time) {}

    private static final class Mark {
        Mannequin clone;
        Snapshot snap;
        List<PotionEffect> effects;
        long until;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Mark> marks = new HashMap<>();
    private final Map<UUID, Deque<Snapshot>> history = new HashMap<>();

    public Ability35_Perfumer(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 35;
    }

    @Override
    public String name() {
        return "조향사";
    }

    private static boolean isTool(ItemStack item) {
        if (item == null) return false;
        String n = item.getType().name();
        return AbilityUtil.isSword(item) || n.endsWith("_AXE") || n.endsWith("_HOE") || n.endsWith("_PICKAXE");
    }

    private static Snapshot snapshot(Player p) {
        return new Snapshot(p.getLocation(), p.getHealth(), p.getFoodLevel(), p.getSaturation(), System.currentTimeMillis());
    }

    private static void apply(Player p, Snapshot s) {
        p.teleport(s.loc);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        double maxHp = max == null ? 20 : max.getValue();
        p.setHealth(Math.max(1, Math.min(maxHp, s.health)));
        p.setFoodLevel(s.food);
        p.setSaturation(s.saturation);
        p.setFallDistance(0);
        p.setFireTicks(0);
    }

    // =========================================================================
    // 고유: 향기 기록
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isCtrl(player)) return false;
        if (!isTool(AbilityUtil.mainHand(player))) return false;
        if (marks.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;

        Mark m = new Mark();
        m.snap = snapshot(player);
        m.effects = new ArrayList<>(player.getActivePotionEffects());
        m.clone = AbilityUtil.spawnClone(player);
        m.until = System.currentTimeMillis()
                + (long) ((DURATION_BASE.d() + Math.floor(StatBridge.getMagic(player) / 10) * DURATION_PER_10AP.d()) * 1000);
        marks.put(player.getUniqueId(), m);
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BREWING_STAND_BREW, 1.0f, 1.4f);
        player.getWorld().spawnParticle(Particle.WITCH, player.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02);
        return true;
    }

    /** 지속 중 우클릭 → 기록한 상태로 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Mark m = marks.get(player.getUniqueId());
        if (m == null || !manager.isFreshRightClick(player)) return m != null;
        marks.remove(player.getUniqueId());
        player.getWorld().spawnParticle(Particle.WITCH, player.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0.02);
        apply(player, m.snap);
        Collection<PotionEffect> now = new ArrayList<>(player.getActivePotionEffects());
        for (PotionEffect e : now) player.removePotionEffect(e.getType());
        for (PotionEffect e : m.effects) player.addPotionEffect(e);
        giveShield(player);
        if (m.clone != null) m.clone.remove();
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.2f);
        player.getWorld().spawnParticle(Particle.WITCH, player.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.02);
        return true;
    }

    /** 5초 동안 최대 체력 50% 흡수 보호막 */
    private void giveShield(Player player) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        double amount = (max == null ? 20 : max.getValue()) * SHIELD_RATIO.d();
        AttributeInstance maxAbs = player.getAttribute(Attribute.MAX_ABSORPTION);
        org.bukkit.NamespacedKey key = new org.bukkit.NamespacedKey(plugin, "ability35_shield");
        if (maxAbs != null) {
            maxAbs.removeModifier(key);
            maxAbs.addModifier(new org.bukkit.attribute.AttributeModifier(key, amount,
                    org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
        }
        player.setAbsorptionAmount(player.getAbsorptionAmount() + amount);
        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p == null) return;
            p.setAbsorptionAmount(Math.max(0, p.getAbsorptionAmount() - amount));
            AttributeInstance a = p.getAttribute(Attribute.MAX_ABSORPTION);
            if (a != null) a.removeModifier(key);
        }, SHIELD_TICKS.i());
    }

    // =========================================================================
    // 패시브: 기록 · 되감기
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();

        Deque<Snapshot> h = history.computeIfAbsent(uuid, id -> new ArrayDeque<>());
        if (!player.isDead() && (h.isEmpty() || now - h.peekLast().time >= RECORD_INTERVAL_MS)) h.addLast(snapshot(player));
        while (!h.isEmpty() && now - h.peekFirst().time > HISTORY_MS.l()) h.removeFirst();

        Mark m = marks.get(uuid);
        if (m != null) {
            if (now >= m.until) {
                marks.remove(uuid);
                if (m.clone != null) m.clone.remove();
            } else {
                manager.showActionBar(player);
            }
        }
    }

    /** 죽으면 죽음을 취소하고 5초 전 상태로 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        if (plugin.getAbilityManager().getAbility(p) != this) return;
        AbilityManager manager = plugin.getAbilityManager();
        if (!manager.isReady(p, Cool.PS)) return;
        Deque<Snapshot> h = history.get(p.getUniqueId());
        if (h == null || h.isEmpty()) return;
        Snapshot oldest = h.peekFirst();

        event.setCancelled(true);
        event.setReviveHealth(Math.max(1, oldest.health));
        manager.setCooldown(p, Cool.PS, REWIND_COOLDOWN.d());
        h.clear();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            apply(p, oldest);
            p.getWorld().playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.8f, 1.4f);
            p.getWorld().spawnParticle(Particle.WITCH, p.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.05);
        });
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Mark m = marks.get(player.getUniqueId());
        StringBuilder text = new StringBuilder();
        if (m != null) text.append("기록 ").append(Cool.format(Math.max(0, (m.until - System.currentTimeMillis()) / 1000.0)))
                .append("s  우클릭: 되돌아가기");
        double ab = manager.get(player, Cool.AB), ps = manager.get(player, Cool.PS);
        if (ab > 0 && m == null) text.append("조향 ").append(Cool.format(ab)).append("s");
        if (ps > 0) text.append(text.isEmpty() ? "" : "  |  ").append("되감기 ").append(Cool.format(ps)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), NamedTextColor.LIGHT_PURPLE);
    }

    @Override
    public void clear(UUID uuid) {
        Mark m = marks.remove(uuid);
        if (m != null && m.clone != null) m.clone.remove();
        history.remove(uuid);
    }
}
