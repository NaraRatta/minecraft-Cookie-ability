package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.AbstractSkeleton;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntitySnapshot;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffectType;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 15번 - 고유능력 : 사령술   [공격: 우클릭 + F]
 *   스켈레톤 3마리를 소환 (지속 15초 + 마법 1당 0.1초). 나를 따라다니며 내가 때리거나 나를 때린 대상을 공격.
 *   근처(20m)에서 최근 30초 안에 죽은 엔티티가 있으면, 스켈레톤 대신 그 엔티티를 장비까지 그대로 되살려서 소환.
 *   - 슬라임·마그마큐브·엔더드래곤·위더·워든·플레이어는 소환·조종 불가
 *   - 소환수 추가 공격력 = 내 공격력 20% + 마법 20%,  체력 + 마법 3당 0.5칸(1)
 *   - 소환수가 죽어도 아이템·경험치를 떨구지 않고, 되살릴 수 있는 "죽은 엔티티"로도 남지 않음
 *   - 주인이 나가거나 서버가 재시작되면 모두 사라짐
 *   - 쿨타임 cool_ab 40초 (소환할 때부터)
 *
 * 보조능력 : 수확   [유틸: 앉기 + F]
 *   최근 5초 안에 30m 안에서 죽은 엔티티 자리로 순간이동. 재생 효과가 있는 동안에는 사용 불가.
 *   - 쿨타임 cool_ac 10초
 */
public class Ability15_Necromancer implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(15, "right F", "cooldown", 40.0, "사령술 쿨타임 (cool_ab)");
    private static final Patch.Val SUMMON_COUNT = Patch.ofInt(15, "right F", "summon_count", 3, "소환 수");
    private static final Patch.Val BASE_DURATION = Patch.of(15, "right F", "base_duration", 15.0, "지속시간");
    private static final Patch.Val DURATION_PER_AP = Patch.of(15, "right F", "duration_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val ATTACK_RATIO = Patch.of(15, "right F", "attack_ratio", 0.2, "추가 공격력: 내 공격력 × 20%");
    private static final Patch.Val AP_RATIO = Patch.of(15, "right F", "ap_ratio", 0.2, "추가 공격력: 마법 × 20%");
    private static final Patch.Val HEALTH_PER_3AP = Patch.of(15, "right F", "health_per_3ap", 1.0, "마법 3당 체력 +0.5칸 (= 1)");
    private static final Patch.Val REVIVE_WINDOW_MS = Patch.ofInt(15, "right F", "revive_window_ms", 30_000, "되살릴 수 있는 시체: 최근 30초");
    private static final Patch.Val REVIVE_RANGE = Patch.of(15, "right F", "revive_range", 20.0, "되살릴 수 있는 시체: 20m 안");
    private static final Patch.Val AIM_RANGE = Patch.of(15, "left", "aim_range", 9.0, "좌클릭 자동 지정 : 조준점 9m (2026-12-04 메모)");
    private static final Patch.Val HARVEST_COOLDOWN = Patch.of(15, "sit F", "harvest_cooldown", 10.0, "수확 쿨타임 (cool_ac)");
    private static final Patch.Val HARVEST_WINDOW_MS = Patch.ofInt(15, "sit F", "harvest_window_ms", 5000, "수확: 최근 5초");
    private static final Patch.Val HARVEST_RANGE = Patch.of(15, "sit F", "harvest_range", 30.0, "수확: 30m 안");
    // ===== 여기까지 =====
    private static final double FOLLOW_DISTANCE = 5.0;      // 이보다 멀어지면 따라옴
    private static final double TELEPORT_DISTANCE = 24.0;   // 이보다 멀어지면 주인 옆으로 순간이동
    private static final double AIM_COS = Math.cos(Math.toRadians(10));   // 조준점 10도 안

    private static final Set<EntityType> FORBIDDEN = EnumSet.of(EntityType.SLIME, EntityType.MAGMA_CUBE,
            EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.WARDEN, EntityType.PLAYER);

    private record Corpse(EntitySnapshot snapshot, EntityEquipmentCopy equipment, Location location, long time) {}

    private record EntityEquipmentCopy(Map<EquipmentSlot, org.bukkit.inventory.ItemStack> items) {}

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey summonKey;   // 값 = 주인 UUID
    private final NamespacedKey healthKey;
    /** 최근에 죽은 엔티티 (오래된 것부터) */
    private final Deque<Corpse> corpses = new ArrayDeque<>();
    /** 주인 → 소환수 */
    private final Map<UUID, List<Mob>> summons = new HashMap<>();
    private final Map<UUID, Long> summonUntil = new HashMap<>();
    /** 주인 → 지금 공격할 대상 */
    private final Map<UUID, LivingEntity> targets = new HashMap<>();

    public Ability15_Necromancer(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.summonKey = new NamespacedKey(plugin, "ability15_owner");
        this.healthKey = new NamespacedKey(plugin, "ability15_health");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 15;
    }

    @Override
    public String name() {
        return "사령술";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isUtilCombo(player)) {
            harvest(player, manager);
            return true;
        }
        if (AbilityUtil.isAttackCombo(manager, player)) {
            if (!manager.isReady(player, Cool.AB)) return true;
            summon(player);
            manager.setCooldown(player, Cool.AB, COOLDOWN.d());
            return true;
        }
        return false;
    }

    // =========================================================================
    // 소환
    // =========================================================================

    private void summon(Player owner) {
        dismiss(owner.getUniqueId()); // 이전 소환수는 사라짐
        double ap = StatBridge.getMagic(owner);
        List<Mob> list = new ArrayList<>();
        Location base = owner.getLocation();
        World world = base.getWorld();
        pruneCorpses();

        // 1) 근처 시체부터 되살림 (최근 것부터)
        Iterator<Corpse> it = corpses.descendingIterator();
        while (it.hasNext() && list.size() < SUMMON_COUNT.i()) {
            Corpse c = it.next();
            if (!c.location.getWorld().equals(world) || c.location.distance(base) > REVIVE_RANGE.d()) continue;
            Entity revived;
            try {
                revived = c.snapshot.createEntity(c.location);
            } catch (Exception e) {
                continue;
            }
            it.remove();
            if (!(revived instanceof Mob mob)) {
                revived.remove();
                continue;
            }
            EntityEquipment eq = mob.getEquipment();
            if (eq != null) c.equipment.items.forEach((slot, item) -> eq.setItem(slot, item == null ? null : item.clone()));
            list.add(setup(mob, owner, ap));
        }

        // 2) 모자란 만큼 스켈레톤
        for (int i = list.size(); i < SUMMON_COUNT.i(); i++) {
            double a = Math.PI * 2 * i / SUMMON_COUNT.i();
            Location at = base.clone().add(Math.cos(a) * 1.5, 0, Math.sin(a) * 1.5);
            Skeleton skeleton = world.spawn(at, Skeleton.class);
            list.add(setup(skeleton, owner, ap));
        }

        for (Mob mob : list) {
            world.spawnParticle(Particle.SOUL, mob.getLocation().add(0, 1, 0), 15, 0.3, 0.6, 0.3, 0.02);
        }
        world.playSound(base, Sound.ENTITY_WITHER_SKELETON_AMBIENT, 1.0f, 0.7f);
        summons.put(owner.getUniqueId(), list);
        summonUntil.put(owner.getUniqueId(),
                System.currentTimeMillis() + (long) ((BASE_DURATION.d() + ap * DURATION_PER_AP.d()) * 1000));
    }

    private Mob setup(Mob mob, Player owner, double ap) {
        AbilityUtil.own(mob, owner);
        mob.getPersistentDataContainer().set(summonKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        mob.setPersistent(false);   // 서버 재시작 시 사라짐
        mob.setRemoveWhenFarAway(false);
        mob.setCanPickupItems(false);
        mob.setTarget(null);
        if (mob instanceof AbstractSkeleton s) s.setShouldBurnInDay(false);
        if (mob instanceof Zombie z) z.setShouldBurnInDay(false);
        if (mob.getEquipment() != null) {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                try {
                    mob.getEquipment().setDropChance(slot, 0f);
                } catch (IllegalArgumentException ignored) {
                    // 몸통·안장 등 드롭 확률이 없는 칸
                }
            }
        }
        AttributeInstance maxHealth = mob.getAttribute(Attribute.MAX_HEALTH);
        double bonus = Math.floor(ap / 3) * HEALTH_PER_3AP.d();
        if (maxHealth != null) {
            maxHealth.removeModifier(healthKey);
            if (bonus > 0) maxHealth.addModifier(new AttributeModifier(healthKey, bonus, AttributeModifier.Operation.ADD_NUMBER));
            mob.setHealth(maxHealth.getValue());
        }
        mob.setFireTicks(0);
        return mob;
    }

    private UUID ownerOf(Entity entity) {
        String raw = entity.getPersistentDataContainer().get(summonKey, PersistentDataType.STRING);
        if (raw == null) return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private void dismiss(UUID owner) {
        List<Mob> list = summons.remove(owner);
        summonUntil.remove(owner);
        targets.remove(owner);
        if (list == null) return;
        for (Mob mob : list) {
            if (!mob.isValid()) continue;
            mob.getWorld().spawnParticle(Particle.SMOKE, mob.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
            mob.remove();
        }
    }

    // =========================================================================
    // 소환수 조종 (0.1초마다)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player owner, AbilityManager manager) {
        UUID uuid = owner.getUniqueId();
        List<Mob> list = summons.get(uuid);
        if (list == null) return;
        if (System.currentTimeMillis() >= summonUntil.getOrDefault(uuid, 0L)) {
            dismiss(uuid);
            return;
        }
        list.removeIf(m -> !m.isValid() || m.isDead());
        if (list.isEmpty()) {
            dismiss(uuid);
            return;
        }

        LivingEntity target = targets.get(uuid);
        if (target != null && (!target.isValid() || target.isDead() || !target.getWorld().equals(owner.getWorld())
                || target.getLocation().distance(owner.getLocation()) > TELEPORT_DISTANCE)) {
            targets.remove(uuid);
            target = null;
        }

        for (Mob mob : list) {
            if (!mob.getWorld().equals(owner.getWorld())
                    || mob.getLocation().distance(owner.getLocation()) > TELEPORT_DISTANCE) {
                mob.teleport(owner.getLocation());
                continue;
            }
            if (target != null) {
                if (mob.getTarget() != target) mob.setTarget(target);
            } else {
                if (mob.getTarget() != null) mob.setTarget(null);
                if (mob.getLocation().distance(owner.getLocation()) > FOLLOW_DISTANCE) {
                    mob.getPathfinder().moveTo(owner.getLocation(), 1.2);
                }
            }
        }
        manager.showActionBar(owner);
    }

    /** 소환수는 주인·같은 주인의 소환수를 노리지 않고, 시키지 않은 대상도 노리지 않음 */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        UUID owner = ownerOf(event.getEntity());
        if (owner == null) return;
        Entity target = event.getTarget();
        if (target == null) return;
        if (target.getUniqueId().equals(owner) || owner.equals(ownerOf(target)) || target != targets.get(owner)) {
            event.setCancelled(true);
        }
    }

    /** 공격 대상 정하기 + 소환수 추가 공격력 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile p && p.getShooter() instanceof Entity shooter) damager = shooter;
        if (!(event.getEntity() instanceof LivingEntity victim)) return;

        // 주인이 때린 대상 → 공격
        if (damager instanceof Player owner && summons.containsKey(owner.getUniqueId())
                && !owner.getUniqueId().equals(ownerOf(victim))) {
            targets.put(owner.getUniqueId(), victim);
        }
        // 주인을 때린 대상 → 공격
        if (victim instanceof Player owner && summons.containsKey(owner.getUniqueId())
                && damager instanceof LivingEntity attacker && attacker != owner
                && !owner.getUniqueId().equals(ownerOf(attacker))) {
            targets.put(owner.getUniqueId(), attacker);
        }

        // 소환수의 공격
        UUID ownerId = ownerOf(damager);
        if (ownerId != null) {
            if (ownerId.equals(victim.getUniqueId()) || ownerId.equals(ownerOf(victim))) {
                event.setCancelled(true); // 주인·아군은 안 때림
                return;
            }
            Player owner = plugin.getServer().getPlayer(ownerId);
            if (owner != null) {
                event.setDamage(event.getDamage()
                        + StatBridge.getAttackDamage(owner) * ATTACK_RATIO.d() + StatBridge.getMagic(owner) * AP_RATIO.d());
            }
        }
    }

    /** 좌클릭 (빗나가도) : 조준점 9m · 10도 안에서 가장 조준점에 가까운 대상을 소환수가 공격 */
    @Override
    public boolean onLeftClick(Player owner, AbilityManager manager) {
        if (!summons.containsKey(owner.getUniqueId())) return false;
        org.bukkit.util.Vector eye = owner.getEyeLocation().toVector();
        org.bukkit.util.Vector dir = owner.getEyeLocation().getDirection();
        LivingEntity best = null;
        double bestCos = AIM_COS;
        for (LivingEntity e : owner.getWorld().getNearbyLivingEntities(owner.getEyeLocation(), AIM_RANGE.d() + 2)) {
            if (!AbilityUtil.canHit(owner, e) || owner.getUniqueId().equals(ownerOf(e))) continue;
            org.bukkit.util.Vector to = e.getBoundingBox().getCenter().subtract(eye);
            double dist = to.length();
            if (dist < 1e-3 || AbilityUtil.distanceToBody(eye, e) > AIM_RANGE.d()) continue;
            double cos = to.multiply(1 / dist).dot(dir);
            if (cos < bestCos) continue;
            if (!owner.hasLineOfSight(e)) continue;
            best = e;
            bestCos = cos;
        }
        if (best != null) targets.put(owner.getUniqueId(), best);
        return false;
    }

    /** 소환수가 해에 타지 않게 (되살린 좀비 계열 등) */
    @EventHandler(ignoreCancelled = true)
    public void onCombust(EntityCombustEvent event) {
        if (ownerOf(event.getEntity()) != null && !(event instanceof org.bukkit.event.entity.EntityCombustByEntityEvent)
                && !(event instanceof org.bukkit.event.entity.EntityCombustByBlockEvent)) {
            event.setCancelled(true);
        }
    }

    /** 죽은 엔티티 기록 (소환수는 드롭 없음 + 기록 안 함) */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(EntityDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (ownerOf(dead) != null) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            return;
        }
        Location at = dead.getLocation();
        EntitySnapshot snapshot = null;
        Map<EquipmentSlot, org.bukkit.inventory.ItemStack> items = new HashMap<>();
        if (dead instanceof Mob && !FORBIDDEN.contains(dead.getType())) {
            try {
                snapshot = dead.createSnapshot();
            } catch (Exception ignored) {
                // 복사할 수 없는 엔티티
            }
            EntityEquipment eq = dead.getEquipment();
            if (eq != null) {
                for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND,
                        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                    org.bukkit.inventory.ItemStack item = eq.getItem(slot);
                    items.put(slot, item.getType().isAir() ? null : item.clone());
                }
            }
        }
        corpses.addLast(new Corpse(snapshot, new EntityEquipmentCopy(items), at, System.currentTimeMillis()));
        pruneCorpses();
    }

    private void pruneCorpses() {
        long now = System.currentTimeMillis();
        while (!corpses.isEmpty() && now - corpses.peekFirst().time > REVIVE_WINDOW_MS.l()) corpses.removeFirst();
        while (corpses.size() > 200) corpses.removeFirst();
    }

    // =========================================================================
    // 보조: 수확
    // =========================================================================

    private void harvest(Player player, AbilityManager manager) {
        if (!manager.isReady(player, Cool.AC)) return;
        if (player.hasPotionEffect(PotionEffectType.REGENERATION)) {
            manager.flashError(player, "재생 효과 중에는 사용할 수 없습니다");
            return;
        }
        pruneCorpses();
        long now = System.currentTimeMillis();
        Location here = player.getLocation();
        Corpse found = null;
        Iterator<Corpse> it = corpses.descendingIterator();
        while (it.hasNext()) {
            Corpse c = it.next();
            if (now - c.time > HARVEST_WINDOW_MS.l()) break;
            if (c.location.getWorld().equals(here.getWorld()) && c.location.distance(here) <= HARVEST_RANGE.d()) {
                found = c;
                break;
            }
        }
        if (found == null) {
            manager.flashError(player, "최근에 죽은 엔티티가 없습니다");
            return;
        }
        Location to = found.location.clone();
        to.setYaw(here.getYaw());
        to.setPitch(here.getPitch());
        here.getWorld().spawnParticle(Particle.SOUL, here.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
        player.teleport(to);
        player.getWorld().playSound(to, Sound.PARTICLE_SOUL_ESCAPE, 1.5f, 0.8f);
        player.getWorld().spawnParticle(Particle.SOUL, to.clone().add(0, 1, 0), 20, 0.3, 0.6, 0.3, 0.02);
        manager.setCooldown(player, Cool.AC, HARVEST_COOLDOWN.d());
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        StringBuilder text = new StringBuilder();
        Long until = summonUntil.get(player.getUniqueId());
        if (until != null) {
            double left = Math.max(0, (until - System.currentTimeMillis()) / 1000.0);
            text.append("소환수 ").append(summons.getOrDefault(player.getUniqueId(), List.of()).size())
                    .append("마리 ").append(Cool.format(left)).append("s");
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab > 0) text.append(text.isEmpty() ? "" : "  |  ").append("사령술 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(text.isEmpty() ? "" : "  |  ").append("수확 ").append(Cool.format(ac)).append("s");
        if (text.isEmpty()) return null;
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        dismiss(uuid);
    }
}
