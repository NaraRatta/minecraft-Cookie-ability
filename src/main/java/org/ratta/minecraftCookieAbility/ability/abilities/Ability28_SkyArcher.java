package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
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
 * 28번 - 고유능력 : 공중 포격   [유틸: 앉기 + F]
 *   공중으로 7m 도약한 뒤 그 자리에 고정 (최대 15초). 떠 있는 동안 발광.
 *   - 좌클릭 : 내 주위에 화살이 생기고 1초 뒤 바라보는 방향으로 날아감 (최대 5발, 쏜 뒤 1초 동안은 다시 못 쏨)
 *              화살 피해 = 공격력 110%, 거리에 따른 피해 감소 없음 (중력 없이 일직선)
 *   - 우클릭 : 바라보는 방향으로 크게(약 8m) 튕겨 나가며 공중 고정 해제
 *   - 5발을 다 쏘면 마지막 화살이 날아간 뒤 끝남. 끝나면 느린 낙하 3초
 *   - 쿨타임 cool_ab 14초 (끝난 뒤)
 */
public class Ability28_SkyArcher implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(28, "sit F", "cooldown", 14.0, "쿨타임 (cool_ab)");
    private static final Patch.Val LEAP_HEIGHT = Patch.of(28, "sit F", "leap_height", 7.0, "도약 높이");
    private static final Patch.Val DURATION_MS = Patch.ofInt(28, "sit F", "duration_ms", 15_000, "공중 고정 최대 시간");
    private static final Patch.Val MAX_ARROWS = Patch.ofInt(28, "left arrow", "max_arrows", 5, "최대 화살 수");
    private static final Patch.Val ARROW_DAMAGE_RATIO = Patch.of(28, "left arrow", "arrow_damage_ratio", 1.1, "화살 피해 = 공격력 110%");
    private static final Patch.Val ARROW_SPEED = Patch.of(28, "left arrow", "arrow_speed", 3.5, "화살 속도");
    private static final Patch.Val SHOT_LOCK_MS = Patch.ofInt(28, "left arrow", "shot_lock_ms", 1000, "쏜 뒤 다시 쏠 수 없는 시간");
    private static final Patch.Val ARROW_DELAY_TICKS = Patch.ofInt(28, "left arrow", "arrow_delay_ticks", 20, "화살이 생기고 날아가기까지 1초");
    private static final Patch.Val DASH_DISTANCE = Patch.of(28, "right", "dash_distance", 8.0, "우클릭 넉백 거리");
    // ===== 여기까지 =====
    private static final int LEAP_TICKS = 14;               // 도약 후 고정까지 걸리는 틱 (대략 꼭대기)
    private static final int ARROW_LIFETIME = 5 * 20;       // 화살은 5초 뒤 제거

    private static final class Hover {
        Location anchor;
        long until;
        int shots;
        long lastShot;
        boolean flightGranted;
        float oldFlySpeed;
        boolean fixed;          // 도약이 끝나고 고정된 상태인지
        BukkitRunnable task;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey arrowKey;
    private final Map<UUID, Hover> hovers = new HashMap<>();

    public Ability28_SkyArcher(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.arrowKey = new NamespacedKey(plugin, "ability28_arrow");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 28;
    }

    @Override
    public String name() {
        return "공중 포격";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (hovers.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
        start(player);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Hover h = hovers.get(player.getUniqueId());
        if (h == null) return false;
        long now = System.currentTimeMillis();
        if (h.shots >= MAX_ARROWS.i() || now - h.lastShot < org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, SHOT_LOCK_MS.l())) return true;   // 공격속도 (2026-12-01)
        h.shots++;
        h.lastShot = now;
        prepareArrow(player, h);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Hover h = hovers.get(player.getUniqueId());
        if (h == null) return false;
        if (!manager.isFreshRightClick(player)) return true;
        Vector look = player.getEyeLocation().getDirection();
        end(player.getUniqueId(), true, false);
        double lift = Math.max(0.2, Math.min(1.5, look.getY() * DASH_DISTANCE.d() / 8 + 0.2));
        player.setVelocity(AbilityUtil.knockback(look, DASH_DISTANCE.d(), lift));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_WIND_BURST, 1.0f, 1.0f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 15, 0.3, 0.3, 0.3, 0.05);
        return true;
    }

    // =========================================================================
    // 도약 · 고정
    // =========================================================================

    private void start(Player player) {
        UUID uuid = player.getUniqueId();
        Hover h = new Hover();
        h.until = System.currentTimeMillis() + DURATION_MS.l();
        hovers.put(uuid, h);
        Vector v = player.getVelocity();
        v.setY(AbilityUtil.upwardSpeedForHeight(LEAP_HEIGHT.d()));
        player.setVelocity(v);
        player.setGlowing(true);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_BREEZE_JUMP, 1.0f, 0.8f);
        player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 20, 0.4, 0.1, 0.4, 0.05);

        h.task = new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || p.isDead()) {
                    end(uuid, true, true);
                    return;
                }
                t++;
                if (!h.fixed && (t >= LEAP_TICKS || p.getVelocity().getY() <= 0 && t > 4)) fix(p, h);
                if (h.fixed) {
                    // 넉백 등으로 밀려도 제자리로
                    if (p.getLocation().distanceSquared(h.anchor) > 0.09) {
                        Location back = h.anchor.clone();
                        back.setYaw(p.getLocation().getYaw());
                        back.setPitch(p.getLocation().getPitch());
                        p.teleport(back);
                    }
                    if (!p.isFlying()) p.setFlying(true);
                    if (t % 4 == 0) {
                        p.getWorld().spawnParticle(Particle.END_ROD, p.getLocation(), 1, 0.3, 0.05, 0.3, 0.01);
                    }
                }
                boolean doneShooting = h.shots >= MAX_ARROWS.i()
                        && System.currentTimeMillis() - h.lastShot > ARROW_DELAY_TICKS.i() * 50L + 500;
                if (System.currentTimeMillis() >= h.until || doneShooting) {
                    end(uuid, true, true);
                    return;
                }
                plugin.getAbilityManager().showActionBar(p);
            }
        };
        h.task.runTaskTimer(plugin, 1L, 1L);
    }

    private void fix(Player p, Hover h) {
        h.fixed = true;
        h.anchor = p.getLocation();
        h.oldFlySpeed = p.getFlySpeed();
        if (!p.getAllowFlight()) {
            p.setAllowFlight(true);
            h.flightGranted = true;
        }
        p.setFlying(true);
        p.setFlySpeed(0f);   // 제자리 고정 (이동키로 움직일 수 없음)
        p.setVelocity(new Vector());
    }

    private void end(UUID uuid, boolean cooldown, boolean slowFall) {
        Hover h = hovers.remove(uuid);
        if (h == null) return;
        if (h.task != null) h.task.cancel();
        Player p = plugin.getServer().getPlayer(uuid);
        if (p == null) return;
        p.setGlowing(false);
        if (h.fixed) {
            p.setFlySpeed(h.oldFlySpeed > 0 ? h.oldFlySpeed : 0.1f);
            p.setFlying(false);
            GameMode mode = p.getGameMode();
            if (h.flightGranted || (mode != GameMode.CREATIVE && mode != GameMode.SPECTATOR)) p.setAllowFlight(false);
        }
        p.setFallDistance(0);
        if (slowFall) p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, false, true));
        if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Hover h = hovers.get(event.getPlayer().getUniqueId());
        if (h != null && h.fixed && !event.isFlying()) event.setCancelled(true);
    }

    // =========================================================================
    // 화살
    // =========================================================================

    private void prepareArrow(Player owner, Hover h) {
        UUID uuid = owner.getUniqueId();
        World world = owner.getWorld();
        // 내 주위(머리 위쪽 반원)에 화살 생성
        double a = Math.PI * (0.2 + 0.6 * (h.shots - 1) / (double) (MAX_ARROWS.i() - 1));
        Vector right = AbilityUtil.horizontalRight(owner);
        Vector offset = right.clone().multiply(Math.cos(a) * 1.4).add(new Vector(0, 0.6 + Math.sin(a) * 0.9, 0));
        Location at = owner.getEyeLocation().add(offset);
        at.setDirection(owner.getEyeLocation().getDirection());
        ItemDisplay display = world.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.ARROW));
            d.setPersistent(false);
            d.setTeleportDuration(1);
        });
        world.playSound(at, Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 1.0f, 1.4f);

        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !display.isValid()) {
                    display.remove();
                    cancel();
                    return;
                }
                // 나를 따라다니며 조준 방향을 바라봄
                Vector right = AbilityUtil.horizontalRight(p);
                Vector off = right.clone().multiply(Math.cos(a) * 1.4).add(new Vector(0, 0.6 + Math.sin(a) * 0.9, 0));
                Location pos = p.getEyeLocation().add(off);
                pos.setDirection(p.getEyeLocation().getDirection());
                display.teleport(pos);
                if (t % 3 == 0) p.getWorld().spawnParticle(Particle.CRIT, pos, 1, 0.05, 0.05, 0.05, 0);
                if (++t < ARROW_DELAY_TICKS.i()) return;
                cancel();
                display.remove();
                launch(p, pos);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void launch(Player owner, Location from) {
        Vector dir = owner.getEyeLocation().getDirection();
        Arrow arrow = owner.getWorld().spawnArrow(from, dir, (float) ARROW_SPEED.d(), 0f);
        arrow.setShooter(owner);
        arrow.setGravity(false);           // 일직선 (거리별 피해 감소 없음)
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setPersistent(false);
        arrow.setCritical(true);
        arrow.getPersistentDataContainer().set(arrowKey, PersistentDataType.DOUBLE,
                StatBridge.getBowAttack(owner) * ARROW_DAMAGE_RATIO.d());
        owner.getWorld().playSound(from, Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.2f);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            arrow.remove();
        }, ARROW_LIFETIME);
    }

    /** 화살 피해 = 쏠 때 공격력 110% (속도와 상관없이 고정) */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onArrowHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) return;
        Double damage = arrow.getPersistentDataContainer().get(arrowKey, PersistentDataType.DOUBLE);
        if (damage == null) return;
        if (arrow.getShooter() == event.getEntity()) {
            event.setCancelled(true);
            return;
        }
        event.setDamage(damage);
        if (arrow.getShooter() instanceof Player owner) AbilityUtil.wear(owner, null);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Hover h = hovers.get(player.getUniqueId());
        if (h != null) {
            double left = Math.max(0, (h.until - System.currentTimeMillis()) / 1000.0);
            return Component.text("공중 포격 " + Cool.format(left) + "s  화살 " + (MAX_ARROWS.i() - h.shots) + "/" + MAX_ARROWS.i()
                    + "  좌클릭: 사격  우클릭: 이탈", NamedTextColor.AQUA);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("공중 포격 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        end(uuid, true, false);
    }
}
