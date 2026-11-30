package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 14번 - 고유능력 : 염화   [앉기 + F]  (요이미야 참고)
 *   6초 동안 활을 들고 좌클릭하면 공격 쿨타임이 다 찰 때마다 화살을 바로 쏨.
 *   지속 중 공격력 +35%, 화살을 소모하지 않음, 모든 화살이 불화살 (활을 당겨 쏘는 화살 포함).
 *   끝난 뒤 쿨타임 cool_ab 12초
 *   좌클릭 화살 : 마법 3당 속도 +1m/s, 떨어지는 속도(중력) -0.1m/s² (= 덜 휘어짐)
 *
 * 보조능력 : 폭죽   [활을 들고 Q]
 *   위로 뛰어오른 뒤 꼭대기에서 1초 동안 느린 낙하, 그 자리에서 폭죽이 터지며 주변에 공격력 50% 피해.
 *   - 쿨타임 cool_ac 30초
 */
public class Ability14_Yoimiya implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final long DURATION_MS = 6000;           // 염화 지속시간
    private static final double ATTACK_BONUS = 0.35;        // 공격력 +35%
    private static final double COOLDOWN = 12.0;            // 염화 쿨타임 (끝난 뒤, cool_ab)
    private static final double ARROW_SPEED = 3.0;          // 좌클릭 화살 속도 (풀차징 활과 같음)
    private static final int FIRE_TICKS = 100;              // 불화살 불 지속 (5초)
    private static final double JUMP_HEIGHT = 3.5;          // 폭죽 점프 높이
    private static final int APEX_TICKS = 8;                // 꼭대기까지 걸리는 틱
    private static final int SLOW_FALL_TICKS = 20;          // 느린 낙하 1초
    private static final double BURST_RATIO = 0.5;          // 폭죽 피해 = 공격력 50%
    private static final double BURST_RADIUS = 3.5;         // 폭죽 범위
    private static final double FIREWORK_COOLDOWN = 30.0;   // 폭죽 쿨타임 (cool_ac)
    private static final double MAGIC_PER_STEP = 3.0;       // 마법 3당 1단계
    private static final double SPEED_PER_STEP = 1.0 / 20.0;        // 화살 속도 +1m/s (블록/틱)
    private static final double GRAVITY_CUT_PER_STEP = 0.1 / 400.0; // 중력 -0.1m/s² (블록/틱²)
    private static final double ARROW_GRAVITY = 0.05;       // 바닐라 화살 중력 (블록/틱²)
    private static final long GUI_DROP_WINDOW_MS = 100;     // 인벤토리에서 버리는 건 Q 로 안 봄

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey modKey;
    private final NamespacedKey arrowKey;
    /** 염화 끝나는 시각 */
    private final Map<UUID, Long> activeUntil = new HashMap<>();
    /** 마지막으로 좌클릭 화살을 쏜 시각 */
    private final Map<UUID, Long> lastShot = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();

    public Ability14_Yoimiya(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.modKey = new NamespacedKey(plugin, "ability14_attack");
        this.arrowKey = new NamespacedKey(plugin, "ability14_arrow");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 14;
    }

    @Override
    public String name() {
        return "염화";
    }

    private boolean isActive(Player player) {
        Long until = activeUntil.get(player.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {             // 앉기 + F : 염화
            if (activeUntil.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
            activeUntil.put(player.getUniqueId(), System.currentTimeMillis() + DURATION_MS);
            AttributeInstance attack = player.getAttribute(Attribute.ATTACK_DAMAGE);
            if (attack != null) {
                attack.removeModifier(modKey);
                attack.addModifier(new AttributeModifier(modKey, ATTACK_BONUS, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
            }
            player.getWorld().playSound(player.getLocation(), Sound.ITEM_FIRECHARGE_USE, 1.0f, 1.3f);
            manager.showActionBar(player);
            return true;
        }
        return false;
    }

    /** 염화 중 활을 들고 좌클릭 → 공격 쿨타임이 찼으면 화살 발사 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (!isActive(player)) return false;
        ItemStack hand = AbilityUtil.mainHand(player);
        if (hand.getType() != org.bukkit.Material.BOW && hand.getType() != org.bukkit.Material.CROSSBOW) return false;

        long now = System.currentTimeMillis();
        AttributeInstance speedAttr = player.getAttribute(Attribute.ATTACK_SPEED);
        double attackSpeed = speedAttr == null ? 4.0 : Math.max(0.1, speedAttr.getValue());
        long interval = (long) (1000 / attackSpeed);
        if (now - lastShot.getOrDefault(player.getUniqueId(), 0L) < interval) return true;
        lastShot.put(player.getUniqueId(), now);

        double steps = Math.floor(StatBridge.getMagic(player) / MAGIC_PER_STEP);
        double speed = ARROW_SPEED + steps * SPEED_PER_STEP;
        Arrow arrow = player.launchProjectile(Arrow.class, player.getEyeLocation().getDirection().multiply(speed));
        double lift = Math.min(ARROW_GRAVITY, steps * GRAVITY_CUT_PER_STEP);   // 매 틱 위로 보정 = 중력이 그만큼 약함
        if (lift > 0) {
            new org.bukkit.scheduler.BukkitRunnable() {
                @Override
                public void run() {
                    if (!arrow.isValid() || arrow.isOnGround() || arrow.isInBlock()) {
                        cancel();
                        return;
                    }
                    arrow.setVelocity(arrow.getVelocity().add(new Vector(0, lift, 0)));
                }
            }.runTaskTimer(plugin, 1L, 1L);
        }
        arrow.setFireTicks(FIRE_TICKS);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setCritical(true);
        arrow.getPersistentDataContainer().set(arrowKey, PersistentDataType.DOUBLE, StatBridge.getAttackDamage(player));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 1.2f);
        return true;
    }

    /** 염화 중 활을 당겨 쏘는 화살: 소모 없음 + 불화살 */
    @EventHandler(ignoreCancelled = true)
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isActive(player)) return;
        event.setConsumeItem(false);
        if (event.getProjectile() instanceof AbstractArrow arrow) {
            arrow.setFireTicks(FIRE_TICKS);
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        }
        player.updateInventory();
    }

    /** 좌클릭 화살의 피해 = 쏠 때의 공격력 (속도에 따라 달라지지 않게 고정) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onArrowHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Arrow arrow)) return;
        Double damage = arrow.getPersistentDataContainer().get(arrowKey, PersistentDataType.DOUBLE);
        if (damage != null) event.setDamage(damage);
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        Long until = activeUntil.get(player.getUniqueId());
        if (until == null) return;
        if (until <= System.currentTimeMillis()) {
            end(player);
            manager.setCooldown(player, Cool.AB, COOLDOWN);
            return;
        }
        if (Math.random() < 0.5) {
            player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 2, 0.3, 0.5, 0.3, 0.01);
        }
        manager.showActionBar(player);
    }

    private void end(Player player) {
        activeUntil.remove(player.getUniqueId());
        AttributeInstance attack = player.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attack != null) {
            for (AttributeModifier mod : new ArrayList<>(attack.getModifiers())) {
                if (mod.getKey().equals(modKey)) attack.removeModifier(mod);
            }
        }
    }

    // =========================================================================
    // 보조: 폭죽 (활을 들고 Q)
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
        Player player = event.getPlayer();
        if (plugin.getAbilityManager().getAbility(player) != this) return;
        if (event.getItemDrop().getItemStack().getType() != org.bukkit.Material.BOW) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(player.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);                           // 활은 버리지 않고 폭죽
        firework(player, plugin.getAbilityManager());
    }

    private void firework(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AC)) return;
        manager.setCooldown(player, Cool.AC, FIREWORK_COOLDOWN);

        Vector v = player.getVelocity();
        v.setY(AbilityUtil.upwardSpeedForHeight(JUMP_HEIGHT));
        player.setVelocity(v);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 1.0f, 1.0f);

        UUID uuid = player.getUniqueId();
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Player p = plugin.getServer().getPlayer(uuid);
            if (p == null || p.isDead()) return;
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, SLOW_FALL_TICKS, 0, false, false));
            burst(p);
        }, APEX_TICKS);
    }

    private void burst(Player player) {
        Location at = player.getLocation().add(0, 1, 0);
        World world = at.getWorld();
        double damage = StatBridge.getAttackDamage(player) * BURST_RATIO;
        for (LivingEntity e : world.getNearbyLivingEntities(at, BURST_RADIUS)) {
            if (e == player || AbilityUtil.distanceToBody(at.toVector(), e) > BURST_RADIUS) continue;
            AbilityUtil.abilityDamage(e, damage, player);
            e.setFireTicks(Math.max(e.getFireTicks(), 40));
        }
        int[] colors = {0xFF5050, 0xFFB000, 0xFFE14D, 0xFF7AC8};
        for (int c : colors) {
            world.spawnParticle(Particle.DUST, at, 25, 1.4, 1.0, 1.4, 0, new Particle.DustOptions(Color.fromRGB(c), 1.5f));
        }
        world.spawnParticle(Particle.FIREWORK, at, 60, 0.3, 0.3, 0.3, 0.25);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2f, 1.0f);
        world.playSound(at, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.0f, 1.0f);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Long until = activeUntil.get(player.getUniqueId());
        if (until != null) {
            double left = Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
            return Component.text("염화 : " + Cool.format(left) + "s", NamedTextColor.GOLD);
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("염화 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("폭죽 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        Player player = plugin.getServer().getPlayer(uuid);
        if (player != null && activeUntil.containsKey(uuid)) end(player);
        activeUntil.remove(uuid);
        lastShot.remove(uuid);
        lastInventoryClick.remove(uuid);
    }
}
