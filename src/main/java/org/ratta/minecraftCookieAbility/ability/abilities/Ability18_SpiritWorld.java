package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 18번 - 고유능력 : 영적세계   [우클릭을 0.5초 꾹 누르기]
 *   - 영적세계에 있는 동안 기본 이동속도 +30%
 *   제자리에 내 모습 그대로의 분신(마네킹)을 남기고 완전히 투명해짐 (다른 플레이어에게 안 보임).
 *   - 영혼 세계에 들어간 동안 반경 20m 안의 모든 엔티티(몹·플레이어)가 내 화면에서 사라지고,
 *     숨겨진 대상은 나를 때리거나 노릴 수 없음 (20m 밖으로 나가면 다시 보임)
 *   - 최대 지속 5초 + 마법 2당 0.1초
 *   - 지속 중 3칸 높이까지 걸어서 오르내릴 수 있음
 *   - 우클릭을 한 번 더 누르거나 공격하면 즉시 해제. 해제하면 신속 2초
 *   - 사용한 시간만큼만 쿨타임: 쿨타임 = 20초 × (사용 시간 / 최대 지속)  (cool_ab, 최소 1초)
 *   - 발광 상태에서는 사용 불가
 *
 * 패시브 : 신속이 있을 때 때리면 피해 +50%, 대신 신속 시간이 2초 줄어듦
 */
public class Ability18_SpiritWorld implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HOLD_MS = Patch.ofInt(18, "right hold", "hold_ms", 500, "우클릭을 이만큼 누르고 있으면 시작 (선딜)");
    private static final Patch.Val FULL_COOLDOWN = Patch.of(18, "right hold", "full_cooldown", 20.0, "최대 지속을 다 썼을 때 쿨타임");
    private static final Patch.Val MIN_COOLDOWN = Patch.of(18, "right hold", "min_cooldown", 1.0, "최소 쿨타임");
    private static final Patch.Val BASE_DURATION = Patch.of(18, "right hold", "base_duration", 5.0, "최대 지속");
    private static final Patch.Val DURATION_PER_2AP = Patch.of(18, "right hold", "duration_per_2ap", 0.1, "마법 2당 +0.1초");
    private static final Patch.Val SPEED_BONUS = Patch.of(18, "right hold", "speed_bonus", 0.3, "이동속도 +30%");
    private static final Patch.Val STEP_BONUS = Patch.of(18, "right hold", "step_bonus", 2.4, "오르내림 높이 0.6 → 3칸");
    private static final Patch.Val HIDE_RADIUS = Patch.of(18, "right hold", "hide_radius", 20.0, "내 화면에서 숨기는 반경");
    private static final Patch.Val END_SPEED_TICKS = Patch.ofInt(18, "right hold", "end_speed_ticks", 40, "해제 시 신속 2초");
    private static final Patch.Val PASSIVE_BONUS = Patch.of(18, "passive", "passive_bonus", 0.5, "패시브 피해 +50%");
    private static final Patch.Val PASSIVE_SPEED_COST = Patch.ofInt(18, "passive", "passive_speed_cost", 40, "패시브: 신속 -2초");
    // ===== 여기까지 =====

    private static final class Walk {
        long start;
        long maxMs;
        Mannequin clone;
        /** 내 화면에서 숨긴 엔티티 */
        final java.util.Set<UUID> hidden = new java.util.HashSet<>();
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey stepKey;
    private final Map<UUID, Walk> walks = new HashMap<>();
    /** 우클릭을 누르기 시작한 시각 */
    private final Map<UUID, Long> holdStart = new HashMap<>();
    /** 우클릭으로 나온 뒤 2초 (피해 숫자 모양만, DamageLook) */
    private static final long LOOK_MS = 2000;
    private final Map<UUID, Long> lookUntil = new HashMap<>();

    public Ability18_SpiritWorld(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.stepKey = new NamespacedKey(plugin, "ability18_step");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        DamageLook.window(p -> lookUntil.getOrDefault(p.getUniqueId(), 0L) >= System.currentTimeMillis());
    }

    @Override
    public int id() {
        return 18;
    }

    @Override
    public String name() {
        return "영적세계";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        boolean fresh = manager.isFreshRightClick(player);
        if (walks.containsKey(uuid)) {
            // 시작할 때 누르고 있던 우클릭은 무시, 새로 누르면 해제
            if (fresh) {
                end(player, manager);
                lookUntil.put(uuid, System.currentTimeMillis() + LOOK_MS);
            }
            return true;
        }
        if (fresh) holdStart.put(uuid, System.currentTimeMillis());
        return false;
    }

    /** 공격하면 해제 (해제와 동시에 받는 신속으로 패시브 +50% 가 이 공격에 바로 붙음) */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (walks.containsKey(player.getUniqueId())) end(player, manager);
        return false;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        Walk walk = walks.get(uuid);
        if (walk != null) {
            if (System.currentTimeMillis() - walk.start >= walk.maxMs) {
                end(player, manager);
                return;
            }
            updateHidden(player, walk);
            if (Math.random() < 0.3) {
                player.spawnParticle(Particle.SOUL, player.getLocation().add(0, 0.2, 0), 1, 0.2, 0, 0.2, 0);
            }
            manager.showActionBar(player);
            return;
        }

        Long started = holdStart.get(uuid);
        if (started == null) return;
        if (!manager.isHoldingRightClick(player)) {
            holdStart.remove(uuid);
            return;
        }
        if (System.currentTimeMillis() - started < HOLD_MS.l()) return;
        holdStart.remove(uuid);
        if (!manager.isReady(player, Cool.AB)) return;
        if (player.isGlowing() || player.hasPotionEffect(PotionEffectType.GLOWING)) {
            manager.flashError(player, "발광 상태에서는 사용할 수 없습니다");
            return;
        }
        start(player, manager);
    }

    // =========================================================================
    // 시작 / 해제
    // =========================================================================

    private void start(Player player, AbilityManager manager) {
        Walk walk = new Walk();
        walk.start = System.currentTimeMillis();
        walk.maxMs = (long) ((BASE_DURATION.d() + Math.floor(StatBridge.getMagic(player) / 2) * DURATION_PER_2AP.d()) * 1000);
        walk.clone = AbilityUtil.spawnClone(player);
        walks.put(player.getUniqueId(), walk);
        updateHidden(player, walk);

        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (other != player) other.hidePlayer(plugin, player);
        }
        player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, (int) (walk.maxMs / 50) + 20, 0, false, false));
        AttributeInstance step = player.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) {
            removeStep(step);
            step.addModifier(new AttributeModifier(stepKey, STEP_BONUS.d(), AttributeModifier.Operation.ADD_NUMBER));
        }
        AttributeInstance move = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null) {
            removeStep(move);
            move.addModifier(new AttributeModifier(stepKey, SPEED_BONUS.d(), AttributeModifier.Operation.ADD_SCALAR));
        }
        player.getWorld().playSound(player.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 2.0f, 0.6f);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.6f, 1.8f);
        manager.showActionBar(player);
    }

    private void end(Player player, AbilityManager manager) {
        Walk walk = walks.remove(player.getUniqueId());
        if (walk == null) return;
        restore(player, walk);

        player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, END_SPEED_TICKS.i(), 0));
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.2f);

        double used = Math.min(1.0, (System.currentTimeMillis() - walk.start) / (double) walk.maxMs);
        manager.setCooldown(player, Cool.AB, Math.max(MIN_COOLDOWN.d(), FULL_COOLDOWN.d() * used));
    }

    /** 반경 20m 안의 엔티티는 숨기고, 밖으로 나간 엔티티는 다시 보이게 */
    private void updateHidden(Player player, Walk walk) {
        java.util.Set<UUID> inRange = new java.util.HashSet<>();
        for (Entity e : player.getWorld().getNearbyEntities(player.getLocation(), HIDE_RADIUS.d(), HIDE_RADIUS.d(), HIDE_RADIUS.d())) {
            if (e == player || e == walk.clone || !(e instanceof LivingEntity)) continue;
            if (e.getLocation().distanceSquared(player.getLocation()) > HIDE_RADIUS.d() * HIDE_RADIUS.d()) continue;
            inRange.add(e.getUniqueId());
            if (walk.hidden.add(e.getUniqueId())) {
                player.hideEntity(plugin, e);
                if (e instanceof Mob mob && mob.getTarget() == player) mob.setTarget(null);
            }
        }
        java.util.Iterator<UUID> it = walk.hidden.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            if (inRange.contains(id)) continue;
            Entity e = plugin.getServer().getEntity(id);
            if (e != null) player.showEntity(plugin, e);
            it.remove();
        }
    }

    private boolean isHiddenFrom(Player walker, Entity entity) {
        Walk walk = walks.get(walker.getUniqueId());
        return walk != null && walk.hidden.contains(entity.getUniqueId());
    }

    /** 숨겨진 대상은 나를 때릴 수 없음 (투사체 포함) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onHiddenAttack(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player walker) || !walks.containsKey(walker.getUniqueId())) return;
        Entity damager = event.getDamager();
        if (damager instanceof Projectile p && p.getShooter() instanceof Entity shooter) damager = shooter;
        if (isHiddenFrom(walker, damager)) event.setCancelled(true);
    }

    /** 숨겨진 몹은 나를 노릴 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onHiddenTarget(EntityTargetEvent event) {
        if (event.getTarget() instanceof Player walker && isHiddenFrom(walker, event.getEntity())) event.setCancelled(true);
    }

    private void restore(Player player, Walk walk) {
        for (UUID id : walk.hidden) {
            Entity e = plugin.getServer().getEntity(id);
            if (e != null) player.showEntity(plugin, e);
        }
        walk.hidden.clear();
        if (walk.clone != null && walk.clone.isValid()) {
            walk.clone.getWorld().spawnParticle(Particle.SOUL, walk.clone.getLocation().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.02);
            walk.clone.remove();
        }
        player.removePotionEffect(PotionEffectType.INVISIBILITY);
        for (Player other : plugin.getServer().getOnlinePlayers()) other.showPlayer(plugin, player);
        AttributeInstance step = player.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) removeStep(step);
        AttributeInstance move = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null) removeStep(move);
    }

    private void removeStep(AttributeInstance step) {
        for (AttributeModifier mod : new ArrayList<>(step.getModifiers())) {
            if (mod.getKey().equals(stepKey)) step.removeModifier(mod);
        }
    }

    // =========================================================================
    // 패시브
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player)) return;
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || AbilityUtil.isDealingAbilityDamage()) return;
        if (plugin.getAbilityManager().getAbility(player) != this) return;
        PotionEffect speed = player.getPotionEffect(PotionEffectType.SPEED);
        if (speed == null) return;

        event.setDamage(event.getDamage() * (1 + PASSIVE_BONUS.d()));
        player.removePotionEffect(PotionEffectType.SPEED);
        int left = speed.getDuration() - PASSIVE_SPEED_COST.i();
        if (left > 0 || speed.isInfinite()) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, speed.isInfinite() ? -1 : left,
                    speed.getAmplifier(), speed.isAmbient(), speed.hasParticles(), speed.hasIcon()));
        }
        player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, event.getEntity().getLocation().add(0, 1, 0), 8, 0.3, 0.4, 0.3, 0.02);
    }

    /** 나중에 들어온 사람에게도 안 보이게 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        for (UUID uuid : walks.keySet()) {
            Player hidden = plugin.getServer().getPlayer(uuid);
            if (hidden != null) event.getPlayer().hidePlayer(plugin, hidden);
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Walk walk = walks.get(player.getUniqueId());
        if (walk != null) {
            double left = Math.max(0, (walk.maxMs - (System.currentTimeMillis() - walk.start)) / 1000.0);
            return Component.text("영적세계 : " + Cool.format(left) + "s", NamedTextColor.AQUA);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("영적세계 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        lookUntil.remove(uuid);
        holdStart.remove(uuid);
        Walk walk = walks.remove(uuid);
        Player player = plugin.getServer().getPlayer(uuid);
        if (walk != null && player != null) restore(player, walk);
        else if (walk != null && walk.clone != null) walk.clone.remove();
    }
}
