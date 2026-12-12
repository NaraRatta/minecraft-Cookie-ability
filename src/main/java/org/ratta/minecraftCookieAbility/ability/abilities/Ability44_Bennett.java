package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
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
import java.util.Map;
import java.util.UUID;

/**
 * 44번 - 벹벹표베넷
 *   [검을 들고 우클릭 + F] 앞으로 검을 휘두르는 이펙트 → 앞 3m (좌우 60도씩) 안의 엔티티에 불을 붙임. 그게 끝. 쿨타임 cool_ab 2초
 *   [Q] (인벤토리 창 밖에서는 아이템을 버릴 수 없음) 발밑에 둥근 장판(반지름 8m, 6초) + 바닥에 큰 따봉 그림.
 *       장판 안에 있는 동안 내 체력이 70% 미만이면 초당 2 + 공격력 30% 회복.
 *       장판 안의 모두(나 포함)에게 불이 붙음. 쿨타임 cool_ac 35초
 */
public class Ability44_Bennett implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val SLASH_COOLDOWN = Patch.of(44, "right F", "slash_cooldown", 2.0, "cool_ab");
    private static final Patch.Val SLASH_RANGE = Patch.of(44, "right F", "slash_range", 3.0, "SLASH_RANGE");
    private static final Patch.Val SLASH_HALF_ANGLE = Patch.of(44, "right F", "slash_half_angle", 60.0, "좌우 60도씩 (총 120도)");
    private static final Patch.Val SLASH_FIRE_TICKS = Patch.ofInt(44, "right F", "slash_fire_ticks", 80, "불 4초");
    private static final Patch.Val FIELD_COOLDOWN = Patch.of(44, "Q field", "field_cooldown", 35.0, "cool_ac");
    private static final Patch.Val FIELD_RADIUS = Patch.of(44, "Q field", "field_radius", 8.0, "FIELD_RADIUS");
    private static final Patch.Val FIELD_TICKS = Patch.ofInt(44, "Q field", "field_ticks", 120, "장판 6초");
    private static final Patch.Val HEAL_PER_SECOND = Patch.of(44, "Q field", "heal_per_second", 2.0, "HEAL_PER_SECOND");
    private static final Patch.Val HEAL_ATTACK_RATIO = Patch.of(44, "Q field", "heal_attack_ratio", 0.30, "+ 공격력 30% (초당)");
    private static final Patch.Val HEAL_BELOW = Patch.of(44, "Q field", "heal_below", 0.7, "체력 70% 미만일 때만");
    private static final Patch.Val FIELD_FIRE_TICKS = Patch.ofInt(44, "Q field", "field_fire_ticks", 40, "장판 안에 있으면 계속 불 (2초씩 갱신)");
    // ===== 여기까지 =====
    private static final long GUI_DROP_WINDOW_MS = 100;
    // 따봉 그림 (O = 테두리, S = 손, B = 소매)
    private static final String[] THUMB = {
            ".....OO.....",
            "....OSSO....",
            "....OSSO....",
            "...OSSSO....",
            "..OSSSSOOOO.",
            "OOOSSSSSSSSO",
            "OBOSSSSOOOOO",
            "OBOSSSSSSSSO",
            "OBOSSSSOOOOO",
            "OBOSSSSSSSSO",
            "OBOSSSSSOOO.",
            "OOOOOOOOO...",
    };
    private static final double PIXEL = 0.5;                // 그림 한 칸 크기 (m) → 그림 전체 약 6m
    private static final int PIXEL_FILL = 2;                // 한 칸을 2×2 점으로 채움 (빈틈 없게)
    private static final double THUMB_FLOOR_Y = 0.15;       // 바닥에서 살짝 위
    private static final Particle.DustOptions OUTLINE = new Particle.DustOptions(Color.fromRGB(0x3A2A1A), 1.6f);
    private static final Particle.DustOptions SKIN = new Particle.DustOptions(Color.fromRGB(0xFFD27F), 1.6f);
    private static final Particle.DustOptions SLEEVE = new Particle.DustOptions(Color.fromRGB(0xE0482E), 1.6f);
    private static final Particle.DustOptions RING = new Particle.DustOptions(Color.fromRGB(0xFF7A2E), 1.2f);

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability44_Bennett(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 44;
    }

    @Override
    public String name() {
        return "벹벹표베넷";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 검 + 우클릭 + F : 휘둘러서 불붙이기
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isAttackCombo(manager, player) || !AbilityUtil.isSword(AbilityUtil.mainHand(player))) return false;
        if (!manager.isReady(player, Cool.AB)) return true;
        manager.setCooldown(player, Cool.AB, SLASH_COOLDOWN.d());

        World world = player.getWorld();
        Vector fwd = AbilityUtil.horizontalForward(player);
        Location center = player.getLocation().add(0, 1.0, 0);
        player.swingMainHand();
        // 휘두르는 이펙트 : 부채꼴 모양 칼바람 + 불꽃
        for (int i = -2; i <= 2; i++) {
            Vector d = fwd.clone().rotateAroundY(Math.toRadians(i * 25));
            Location at = center.clone().add(d.multiply(1.8));
            world.spawnParticle(Particle.SWEEP_ATTACK, at, 1, 0, 0, 0, 0);
            world.spawnParticle(Particle.FLAME, at, 4, 0.2, 0.15, 0.2, 0.02);
        }
        for (LivingEntity e : world.getNearbyLivingEntities(center, SLASH_RANGE.d() + 1)) {
            if (!AbilityUtil.canHit(player, e)) continue;
            if (AbilityUtil.distanceToBody(center.toVector(), e) > SLASH_RANGE.d()) continue;
            Vector to = e.getLocation().toVector().subtract(player.getLocation().toVector()).setY(0);
            if (to.lengthSquared() > 1e-4 && Math.toDegrees(to.angle(fwd)) > SLASH_HALF_ANGLE.d()) continue;
            e.setFireTicks(Math.max(e.getFireTicks(), SLASH_FIRE_TICKS.i()));
        }
        return true;
    }

    // =========================================================================
    // Q : 장판 (인벤토리 창에서 버린 것은 그대로 허용)
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);       // Q 로는 버릴 수 없음
        AbilityManager manager = plugin.getAbilityManager();
        if (!manager.isReady(p, Cool.AC)) return;
        manager.setCooldown(p, Cool.AC, FIELD_COOLDOWN.d());
        field(p);
    }

    private void field(Player owner) {
        Location center = owner.getLocation();
        World world = center.getWorld();
        UUID ownerId = owner.getUniqueId();
        Vector forward = AbilityUtil.horizontalForward(owner);     // 따봉 그림의 위쪽 = 쓸 때 바라보던 방향
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (t++ >= FIELD_TICKS.i()) {
                    cancel();
                    return;
                }
                // 장판 테두리 + 안쪽 불씨
                if (t % 2 == 0) AbilityUtil.ring(center.clone().add(0, 0.1, 0), FIELD_RADIUS.d(), RING, 96);
                if (t % 4 == 0) world.spawnParticle(Particle.FLAME, center.clone().add(0, 0.2, 0), 10,
                        FIELD_RADIUS.d() * 0.5, 0.05, FIELD_RADIUS.d() * 0.5, 0.01);
                if (t % 4 == 0) drawThumb(center.clone().add(0, THUMB_FLOOR_Y, 0), forward);

                if (t % 10 != 0) return;        // 0.5초마다 판정
                Player me = plugin.getServer().getPlayer(ownerId);
                for (LivingEntity e : world.getNearbyLivingEntities(center, FIELD_RADIUS.d() + 1, 3, FIELD_RADIUS.d() + 1)) {
                    if (e.isDead() || !inField(center, e)) continue;
                    e.setFireTicks(Math.max(e.getFireTicks(), FIELD_FIRE_TICKS.i()));
                }
                if (me != null && !me.isDead() && me.getWorld().equals(world) && inField(center, me)) {
                    AttributeInstance max = me.getAttribute(Attribute.MAX_HEALTH);
                    double maxHp = max == null ? 20 : max.getValue();
                    if (me.getHealth() < maxHp * HEAL_BELOW.d()) {
                        double perSec = HEAL_PER_SECOND.d() + StatBridge.getAttackDamage(me) * HEAL_ATTACK_RATIO.d();
                        me.setHealth(Math.min(maxHp, me.getHealth() + perSec / 2));
                        world.spawnParticle(Particle.HEART, me.getLocation().add(0, 2, 0), 1, 0.2, 0.1, 0.2, 0);
                    }
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static boolean inField(Location center, LivingEntity e) {
        Location l = e.getLocation();
        double dx = l.getX() - center.getX(), dz = l.getZ() - center.getZ();
        double dy = l.getY() - center.getY();
        return dx * dx + dz * dz <= FIELD_RADIUS.d() * FIELD_RADIUS.d() && dy > -1.5 && dy < 3;
    }

    /** 따봉 그림 — 바닥에 눕혀서 그림. 그림 위쪽이 forward 방향 */
    private static void drawThumb(Location center, Vector forward) {
        World w = center.getWorld();
        int rows = THUMB.length, cols = THUMB[0].length();
        Vector fwd = forward.clone().setY(0);
        if (fwd.lengthSquared() < 1e-4) fwd = new Vector(0, 0, 1);
        fwd.normalize();
        Vector right = new Vector(-fwd.getZ(), 0, fwd.getX());
        double sub = PIXEL / PIXEL_FILL;
        for (int r = 0; r < rows; r++) {
            String line = THUMB[r];
            for (int c = 0; c < cols; c++) {
                char ch = line.charAt(c);
                Particle.DustOptions dust = ch == 'O' ? OUTLINE : ch == 'S' ? SKIN : ch == 'B' ? SLEEVE : null;
                if (dust == null) continue;
                double x0 = (c - (cols - 1) / 2.0) * PIXEL;
                double y0 = ((rows - 1) / 2.0 - r) * PIXEL;
                for (int i = 0; i < PIXEL_FILL; i++) {
                    for (int k = 0; k < PIXEL_FILL; k++) {
                        double x = x0 + (i - (PIXEL_FILL - 1) / 2.0) * sub;
                        double y = y0 + (k - (PIXEL_FILL - 1) / 2.0) * sub;
                        Location at = center.clone().add(right.clone().multiply(x)).add(fwd.clone().multiply(y));
                        w.spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
                    }
                }
            }
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("휘두르기 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(text.isEmpty() ? "" : "  |  ").append("장판 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        lastInventoryClick.remove(uuid);
    }
}
