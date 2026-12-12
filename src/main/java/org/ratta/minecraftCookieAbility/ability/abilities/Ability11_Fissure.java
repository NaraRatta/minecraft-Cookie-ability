package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EvokerFangs;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 11번 - 고유능력 : 절개   [공격: 우클릭 + F]
 *   바라보는 수평 방향으로 바닥에서 소환사(Evoker)의 송곳니를 차례로 솟아오르게 함.
 *   - 거리 = 5m + 마법 3당 0.5m
 *   - 피해 = 4 + 마법 2당 0.5 (고정 수치. 송곳니 자체의 기본 피해 6 은 없애고 이 피해만 줌)
 *   - 지형을 따라 오르내림: 1.5칸 높이차까지 넘어감 (2칸이면 막힘), 마법 5당 1칸씩 더 넘을 수 있음 (내려가는 것도 동일)
 *   - 쿨타임 cool_ab 8초
 *
 * 보조능력 : 순간이동   [유틸: 앉기 + F]
 *   가장 최근에 생긴 절개 끝 위치로 순간이동. 절개가 남아 있어야 함 (생긴 뒤 6초 동안).
 *   - 쿨타임 cool_ac 20초
 */
public class Ability11_Fissure implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(11, "right F", "cooldown", 8.0, "절개 쿨타임 (cool_ab)");
    private static final Patch.Val BASE_RANGE = Patch.of(11, "right F", "base_range", 10.0, "기본 거리 (m) (2026-12-04 메모 : 5 → 10m)");
    private static final Patch.Val RANGE_PER_3AP = Patch.of(11, "right F", "range_per_3ap", 0.5, "마법 3당 +0.5m");
    private static final Patch.Val BASE_DAMAGE = Patch.of(11, "right F", "base_damage", 4.0, "기본 피해 (고정)");
    private static final Patch.Val DAMAGE_PER_2AP = Patch.of(11, "right F", "damage_per_2ap", 0.5, "마법 2당 +0.5");
    private static final Patch.Val BASE_CLIMB = Patch.of(11, "right F", "base_climb", 1.5, "넘을 수 있는 높이차 (1.5칸 OK, 2칸 X)");
    private static final Patch.Val CLIMB_PER_AP = Patch.ofInt(11, "right F", "climb_per_ap", 5, "마법 5당 +1칸");
    private static final Patch.Val HIT_RADIUS = Patch.of(11, "right F", "hit_radius", 1.0, "송곳니 피해 범위 (m)");
    private static final Patch.Val FISSURE_LIFETIME_MS = Patch.ofInt(11, "right F", "fissure_lifetime_ms", 6000, "절개가 남아 있는(순간이동 가능한) 시간");
    private static final Patch.Val TELEPORT_COOLDOWN = Patch.of(11, "sit F", "teleport_cooldown", 20.0, "순간이동 쿨타임 (cool_ac)");
    // ===== 여기까지 =====
    private static final double STEP = 1.0;                 // 송곳니 간격 (m)

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey fangKey;
    /** 플레이어별 가장 최근 절개 끝 위치와 생긴 시각 */
    private final Map<UUID, Location> lastFissure = new HashMap<>();
    private final Map<UUID, Long> lastFissureAt = new HashMap<>();

    public Ability11_Fissure(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.fangKey = new NamespacedKey(plugin, "ability11_fang");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 11;
    }

    @Override
    public String name() {
        return "절개";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        // 보조: 앉기 + F → 순간이동
        if (AbilityUtil.isUtilCombo(player)) {
            if (!manager.isReady(player, Cool.AC)) return true;
            Location target = lastFissure.get(player.getUniqueId());
            long at = lastFissureAt.getOrDefault(player.getUniqueId(), 0L);
            if (target == null || System.currentTimeMillis() - at > FISSURE_LIFETIME_MS.l()
                    || !target.getWorld().equals(player.getWorld())) {
                manager.flashError(player, "절개가 없습니다");
                return true;
            }
            Location to = target.clone();
            to.setYaw(player.getLocation().getYaw());
            to.setPitch(player.getLocation().getPitch());
            player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 30, 0.3, 0.6, 0.3, 0.2);
            player.teleport(to);
            player.getWorld().playSound(to, Sound.ENTITY_EVOKER_CAST_SPELL, 1.0f, 1.4f);
            manager.setCooldown(player, Cool.AC, TELEPORT_COOLDOWN.d());
            return true;
        }

        // 고유: 우클릭 + F → 절개
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        castFissure(player);
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        return true;
    }

    // =========================================================================
    // 절개
    // =========================================================================

    private void castFissure(Player player) {
        double ap = StatBridge.getMagic(player);
        double range = BASE_RANGE.d() + Math.floor(ap / 3) * RANGE_PER_3AP.d();
        double damage = BASE_DAMAGE.d() + Math.floor(ap / 2) * DAMAGE_PER_2AP.d();
        double climb = BASE_CLIMB.d() + Math.floor(ap / CLIMB_PER_AP.i());
        int count = (int) Math.ceil(range / STEP);

        Vector dir = AbilityUtil.horizontalForward(player);
        Location start = player.getLocation();
        World world = start.getWorld();
        UUID owner = player.getUniqueId();
        Set<UUID> hit = new HashSet<>();

        world.playSound(start, Sound.ENTITY_EVOKER_PREPARE_ATTACK, 1.0f, 1.2f);

        new BukkitRunnable() {
            private int i = 1;
            private double surfaceY = start.getY();

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(owner);
                if (i > count || p == null) {
                    cancel();
                    return;
                }
                double x = start.getX() + dir.getX() * STEP * i;
                double z = start.getZ() + dir.getZ() * STEP * i;
                Double y = findSurface(world, x, z, surfaceY, climb);
                if (y == null) { // 높은 벽·깊은 낭떠러지에 막힘
                    cancel();
                    return;
                }
                surfaceY = y;
                Location at = new Location(world, x, y, z);

                world.spawn(at, EvokerFangs.class, f -> {
                    f.setOwner(p);
                    f.getPersistentDataContainer().set(fangKey, PersistentDataType.BYTE, (byte) 1);
                });
                for (LivingEntity target : world.getNearbyLivingEntities(at, HIT_RADIUS.d(), 2.0, HIT_RADIUS.d())) {
                    if (!AbilityUtil.canHit(p, target) || !hit.add(target.getUniqueId())) continue;
                    AbilityUtil.abilityDamage(target, damage, p);
                }

                lastFissure.put(owner, at);
                lastFissureAt.put(owner, System.currentTimeMillis());
                i++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /**
     * (x, z) 에서 이전 높이 기준으로 climb 만큼 위·아래 안의 "설 수 있는 바닥" 높이를 찾음.
     * 가장 높은 후보를 고르고, 없으면 null (막힘)
     */
    private static Double findSurface(World world, double x, double z, double fromY, double climb) {
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int top = (int) Math.floor(fromY + climb);
        int bottom = (int) Math.floor(fromY - climb) - 1;
        for (int by = top; by >= bottom; by--) {
            Block block = world.getBlockAt(bx, by, bz);
            if (block.isPassable()) continue;
            if (!block.getRelative(0, 1, 0).isPassable()) continue; // 위가 막혀 있으면 송곳니가 솟을 자리가 없음
            double surface = block.getBoundingBox().getMaxY();
            if (surface - fromY <= climb + 1e-6 && fromY - surface <= climb + 1e-6) return surface;
        }
        return null;
    }

    /** 송곳니 자체의 기본 피해(6)는 없앰 — 피해는 위에서 직접 줌 */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFangDamage(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof EvokerFangs fangs
                && fangs.getPersistentDataContainer().has(fangKey, PersistentDataType.BYTE)) {
            event.setCancelled(true);
        }
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("절개 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("순간이동 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        lastFissure.remove(uuid);
        lastFissureAt.remove(uuid);
    }
}
