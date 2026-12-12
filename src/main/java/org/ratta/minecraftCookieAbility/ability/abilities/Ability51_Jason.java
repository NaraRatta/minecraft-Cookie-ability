package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 51번 - 제이슨
 *   [검 + 우클릭 꾹] 투척 준비 : 1초를 채우면 주변 30m 에 소리가 한 번 들림. 준비 중에는 달릴 수 없음.
 *       [준비 1초 이상 + 좌클릭] 검 재료에 맞는 창을 던짐 (나무검 → 나무창 … 네더라이트검 → 다이아몬드창).
 *           초당 40m, 30m 에 1블록 떨어질 정도의 약한 곡사. 지나간 자리에 흰 별 이펙트, 바람 소리.
 *           맞은 엔티티 : 공격력 200% + 14m 넉백, 창이 꽂혀서 따라다님.
 *       우클릭을 놓거나 던지면 후딜 2.5초. 창이 회수되기 전까지 투척 불가 (창은 손으로 돌아오지 않음, 검은 그대로).
 *       회수 : 30초 지남 / 창이 꽂힌 엔티티를 공격 / 지형에 박힌 창에 2m 안으로 다가감.
 *   [앉기 + F] 깜짝폴짝 (쿨타임 120초, 끝난 뒤, cool_ac)
 *       내 자리에 내 갑옷·아이템을 그대로 입은 마네킹을 두고, 나는 투명 + 다른 엔티티가 전부 안 보임 (내 마네킹 제외).
 *       그동안 이동속도 총 200%, 3칸까지는 걸어서 올라감.
 *       마네킹에서 100m 경계에 파티클 벽 (안개 대신). 그동안 나는 다른 대상을 때릴 수 없음 (다른 사람은 나를 때릴 수 있음).
 *       마네킹이 맞으면 그 피해가 나에게.
 *       [좌클릭] 조준점의 문·다락문·철문·철 다락문(100m 안, 벽에 가려지지 않은 것)으로 순간이동하며 끝 →
 *           12m 원 이펙트 + 웅크리지 않은 모든 엔티티 발광 5초.
 *       100m 를 벗어나거나 30초가 지나면 마네킹 자리로 돌아오며 끝. 죽으면 바로 끝.
 */
public class Ability51_Jason implements Ability, Listener {

    // ===== 투척 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val CHARGE_TICKS = Patch.ofInt(51, "right hold · left throw", "charge_ticks", 20, "1초");
    private static final Patch.Val AFTER_MS = Patch.ofInt(51, "right hold · left throw", "after_ms", 2500, "놓거나 던지면 후딜 2.5초");
    private static final Patch.Val SPEAR_RATIO = Patch.of(51, "right hold · left throw", "spear_ratio", 2.0, "SPEAR_RATIO");
    private static final Patch.Val SPEAR_KNOCKBACK = Patch.of(51, "right hold · left throw", "spear_knockback", 14.0, "SPEAR_KNOCKBACK");
    private static final Patch.Val SPEAR_SPEED = Patch.of(51, "right hold · left throw", "spear_speed", 40.0 / 20.0, "블록/틱");
    private static final Patch.Val SPEAR_GRAVITY = Patch.of(51, "right hold · left throw", "spear_gravity", 2.0 / (15.0 * 15.0), "30m(15틱)에 1블록 떨어지도록");
    private static final Patch.Val SPEAR_LIFE_MS = Patch.ofInt(51, "right hold · left throw", "spear_life_ms", 30_000, "SPEAR_LIFE_MS");
    private static final Patch.Val PICKUP_RANGE = Patch.of(51, "right hold · left throw", "pickup_range", 2.0, "PICKUP_RANGE");
    private static final Patch.Val HOP_COOLDOWN = Patch.of(51, "sit F", "hop_cooldown", 120, "HOP_COOLDOWN");
    private static final Patch.Val HOP_MAX_TICKS = Patch.ofInt(51, "sit F", "hop_max_ticks", 600, "30초");
    private static final Patch.Val HOP_RANGE = Patch.of(51, "sit F", "hop_range", 100, "HOP_RANGE");
    private static final Patch.Val HOP_RING = Patch.of(51, "sit F", "hop_ring", 12, "HOP_RING");
    private static final Patch.Val HOP_GLOW_TICKS = Patch.ofInt(51, "sit F", "hop_glow_ticks", 100, "5초");
    private static final Patch.Val HOP_SPEED_BONUS = Patch.of(51, "sit F", "hop_speed_bonus", 1.0, "이동속도 총 200% (+100%)");
    private static final Patch.Val HOP_STEP_HEIGHT = Patch.of(51, "sit F", "hop_step_height", 3.0, "3칸까지는 그냥 걸어서 올라감        // 경계까지 이만큼 가까워지면 파티클 벽이 보임");
    // ===== 여기까지 =====
    private static final float WARN_VOLUME = 2.0f;          // 약 30m 까지 들림
    private static final float SPEAR_SCALE = 1.0f;          // 실제 아이템 크기 그대로
    private static final float SPEAR_TILT_X = -90f;          // 창끝이 뒤를 보면 -90 으로
    // ===== 깜짝폴짝 =====
    private static final double WALL_SHOW_DIST = 20;

    private static final Particle.DustOptions WALL = new Particle.DustOptions(Color.fromRGB(0xD8DCE0), 1.6f);
    private static final Particle.DustOptions RING = new Particle.DustOptions(Color.fromRGB(0xFFFFFF), 1.2f);

    private static final class Spear {
        WaterShot water;
        UUID owner;
        World world;
        ItemDisplay display;
        Vector pos, vel;
        double damage;
        long thrownAt;
        boolean stuck;
        LivingEntity host;
        Vector hostOffset;
    }

    private static final class Hop {
        Mannequin body;
        Location origin;
        int ticks;
        PotionEffect prevInvis;
        final Set<UUID> hidden = new HashSet<>();
        BukkitRunnable task;
    }

    private static final class State {
        long chargeStart;           // 0 = 준비 안 함
        boolean warned;
        long lockUntil;
        Spear spear;
        Hop hop;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private boolean forwarding = false;
    private final NamespacedKey hopKey;

    public Ability51_Jason(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.hopKey = new NamespacedKey(plugin, "jason_hop");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickCharges();
                tickSpears();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 51;
    }

    @Override
    public String name() {
        return "제이슨";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 검 재료 → 창
    // =========================================================================

    /** 검 재료와 같은 창 (나무검 → 나무창 … 네더라이트검 → 네더라이트창) */
    private static ItemStack spearFor(ItemStack sword) {
        String name = sword.getType().name();
        String spear;
        if (name.startsWith("WOODEN")) spear = "WOODEN_SPEAR";
        else if (name.startsWith("STONE")) spear = "STONE_SPEAR";
        else if (name.startsWith("COPPER")) spear = "COPPER_SPEAR";
        else if (name.startsWith("IRON")) spear = "IRON_SPEAR";
        else if (name.startsWith("GOLDEN")) spear = "GOLDEN_SPEAR";
        else if (name.startsWith("DIAMOND")) spear = "DIAMOND_SPEAR";
        else if (name.startsWith("NETHERITE")) spear = "NETHERITE_SPEAR";
        else spear = "IRON_SPEAR";
        Material m = Material.matchMaterial(spear);
        return new ItemStack(m != null ? m : Material.TRIDENT);
    }

    // =========================================================================
    // 투척 : 준비 (매 틱)
    // =========================================================================

    private void tickCharges() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null || !owns(p) || p.isDead()) {
                s.chargeStart = 0;
                continue;
            }
            boolean can = s.hop == null && s.spear == null && now >= s.lockUntil
                    && AbilityUtil.isSword(AbilityUtil.mainHand(p));
            boolean holding = plugin.getAbilityManager().isHoldingRightClick(p);
            if (can && holding) {
                if (s.chargeStart == 0) {
                    s.chargeStart = now;
                    s.warned = false;
                }
                if (p.isSprinting()) p.setSprinting(false);  // 준비 중 달리기 불가
                if (!s.warned && now - s.chargeStart >= CHARGE_TICKS.i() * 50L) {
                    s.warned = true;
                    p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, WARN_VOLUME, 0.7f);
                }
                plugin.getAbilityManager().showActionBar(p);
            } else if (s.chargeStart != 0) {
                s.chargeStart = 0;                          // 놓았음 → 후딜 2.5초
                if (s.spear == null) s.lockUntil = now + AFTER_MS.l();
                plugin.getAbilityManager().showActionBar(p);
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        if (!event.isSprinting()) return;
        State s = states.get(event.getPlayer().getUniqueId());
        if (s != null && s.chargeStart != 0) event.setCancelled(true);
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return false;
        if (s.hop != null) {                                // 깜짝폴짝 중 좌클릭 = 문으로 순간이동
            hopToDoor(player, s);
            return true;
        }
        if (s.chargeStart == 0 || System.currentTimeMillis() - s.chargeStart < CHARGE_TICKS.i() * 50L) return false;
        throwSpear(player, s);
        return true;
    }

    // =========================================================================
    // 창 던지기 · 날아가기 · 회수
    // =========================================================================

    private void throwSpear(Player p, State s) {
        s.chargeStart = 0;
        s.lockUntil = System.currentTimeMillis() + AFTER_MS.l();
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Spear sp = new Spear();
        sp.owner = p.getUniqueId();
        sp.world = w;
        sp.pos = eye.toVector().add(dir.clone().multiply(0.6));
        double af = AbilityUtil.arcSlow(p);   // 곡사 = 공격속도 (2026-12-01)
        AbilityUtil.setArc(sp, af);
        sp.vel = dir.clone().multiply(SPEAR_SPEED.d() / af);
        double lifeTicks = SPEAR_LIFE_MS.l() / 50.0;
        sp.water = new WaterShot(lifeTicks * (sp.vel.length() + SPEAR_GRAVITY.d() * af * lifeTicks / 2));
        sp.damage = StatBridge.getAttackDamage(p) * SPEAR_RATIO.d();
        sp.thrownAt = System.currentTimeMillis();
        ItemStack item = spearFor(AbilityUtil.mainHand(p));
        Location at = sp.pos.toLocation(w);
        at.setDirection(sp.vel);
        sp.display = w.spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(item);
            // 💡 실제로 들었을 때와 같은 3D 창 모델(NONE)을 씀.
            //    칼 회전값(T)을 그대로 쓰면 창이 위(+Y)로 섰음 → 그 앞에 X 축 90도를 더해 위(+Y)를 앞(+Z)으로 눕힘
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            // 날 끝이 앞(+Z)으로 (검증된 칼 회전값) → 날아가는 방향(위아래 포함)을 바라봄
            d.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateX((float) Math.toRadians(SPEAR_TILT_X))
                            .rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135)),
                    new Vector3f(SPEAR_SCALE, SPEAR_SCALE, SPEAR_SCALE), new Quaternionf()));
        });
        s.spear = sp;
        p.swingMainHand();
        w.playSound(eye, Sound.ITEM_TRIDENT_THROW, 1.0f, 0.8f);
        w.playSound(eye, Sound.ENTITY_BREEZE_WIND_BURST, 0.8f, 1.4f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tickSpears() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            State s = en.getValue();
            Spear sp = s.spear;
            if (sp == null) continue;
            Player owner = plugin.getServer().getPlayer(sp.owner);
            if (sp.display == null || !sp.display.isValid() || now - sp.thrownAt >= SPEAR_LIFE_MS.l()) {
                recover(s, owner);
                continue;
            }
            if (!sp.stuck) {
                Vector move = sp.vel.clone().multiply(sp.water.speed());
                double step = move.length();
                RayTraceResult hit = sp.world.rayTrace(sp.pos.toLocation(sp.world), sp.vel.clone().normalize(), step,
                        FluidCollisionMode.NEVER, true, 0.3,
                        e -> AbilityUtil.canHit(sp.owner, e));
                Vector next = hit != null ? hit.getHitPosition() : sp.pos.clone().add(move);
                if (!sp.water.advance(sp.world, sp.pos, next)) {
                    recover(s, owner);
                    continue;
                }
                if (hit != null) {
                    sp.pos = next;
                    sp.stuck = true;
                    if (hit.getHitEntity() instanceof LivingEntity le) {
                        sp.host = le;
                        sp.hostOffset = sp.pos.clone().subtract(le.getLocation().toVector());
                        if (owner != null) {
                            le.setNoDamageTicks(0);
                            AbilityUtil.abilityDamage(le, sp.damage * sp.water.damage(), owner, AbilityUtil.Kind.PROJECTILE, next.clone().subtract(move));
                            Vector kb = AbilityUtil.knockback(sp.vel, SPEAR_KNOCKBACK.d(), 0.45);
                            plugin.getServer().getScheduler().runTask(plugin, () -> {
                                if (le.isValid() && !le.isDead()) Cc.push(le, Cc.Type.KNOCKBACK, kb);
                            });
                        }
                        sp.world.playSound(sp.pos.toLocation(sp.world), Sound.ITEM_TRIDENT_HIT, 1.0f, 0.9f);
                    } else {
                        sp.world.playSound(sp.pos.toLocation(sp.world), Sound.ITEM_TRIDENT_HIT_GROUND, 1.0f, 0.9f);
                    }
                } else {
                    sp.pos = next;
                    sp.vel.setY(sp.vel.getY() - SPEAR_GRAVITY.d() * AbilityUtil.arcOf(sp));
                    // 지나간 자리에 흰 별 + 바람 소리
                    sp.world.spawnParticle(Particle.END_ROD, sp.pos.getX(), sp.pos.getY(), sp.pos.getZ(), 1, 0, 0, 0, 0);
                    sp.world.spawnParticle(Particle.FIREWORK, sp.pos.getX(), sp.pos.getY(), sp.pos.getZ(), 1, 0.05, 0.05, 0.05, 0);
                    if ((now - sp.thrownAt) / 50 % 4 == 0) {
                        sp.world.playSound(sp.pos.toLocation(sp.world), Sound.ENTITY_BREEZE_IDLE_AIR, 0.8f, 1.6f);
                    }
                }
            }
            if (sp.stuck && sp.host != null) {
                if (sp.host.isValid() && !sp.host.isDead()) sp.pos = sp.host.getLocation().toVector().add(sp.hostOffset);
                else sp.host = null;                         // 꽂힌 대상이 죽으면 그 자리에 떨어진 창 (2m 다가가면 회수)
            }
            Location at = sp.pos.toLocation(sp.world);
            at.setDirection(sp.vel);
            sp.display.teleport(at);

            // 지형에 박힌 창 : 2m 안으로 다가가면 회수
            if (sp.stuck && sp.host == null && owner != null && owner.getWorld().equals(sp.world)
                    && AbilityUtil.distanceToBody(sp.pos, owner) <= PICKUP_RANGE.d()) {
                recover(s, owner);
            }
        }
    }

    private void recover(State s, Player owner) {
        Spear sp = s.spear;
        s.spear = null;
        if (sp == null) return;
        if (sp.display != null && sp.display.isValid()) {
            sp.world.spawnParticle(Particle.END_ROD, sp.display.getLocation(), 6, 0.2, 0.2, 0.2, 0.02);
            sp.display.remove();
        }
        if (owner != null) {
            owner.playSound(owner.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.8f, 1.2f);
            plugin.getAbilityManager().showActionBar(owner);
        }
    }

    /** 창이 꽂힌 엔티티를 내가 공격하면 회수 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitHost(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || s.spear == null || s.spear.host == null) return;
        if (event.getEntity() == s.spear.host && !AbilityUtil.isDealingAbilityDamage()) recover(s, p);
    }

    // =========================================================================
    // 앉기 + F : 깜짝폴짝
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        State s = state(player);
        if (s.hop != null) return true;
        if (!manager.isReady(player, Cool.AC)) return true;
        startHop(player, s);
        return true;
    }

    private void startHop(Player p, State s) {
        Hop h = new Hop();
        h.origin = p.getLocation();
        h.body = AbilityUtil.spawnClone(p);                  // 갑옷·아이템 그대로
        h.body.setInvulnerable(false);                       // 맞아야 피해를 나에게 넘길 수 있음 (실제 피해는 취소)
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH);
        AttributeInstance mMax = h.body.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            h.body.setHealth(Math.min(pMax.getValue(), p.getHealth()));
        }
        h.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        hideArmor(p);
        addMod(p, Attribute.MOVEMENT_SPEED, HOP_SPEED_BONUS.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1);
        AttributeInstance step = p.getAttribute(Attribute.STEP_HEIGHT);
        if (step != null) addMod(p, Attribute.STEP_HEIGHT, HOP_STEP_HEIGHT.d() - step.getBaseValue(), AttributeModifier.Operation.ADD_NUMBER);
        s.hop = h;
        s.chargeStart = 0;
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.2f);
        hideOthers(p, h);
        UUID uuid = p.getUniqueId();
        h.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || q.isDead() || s.hop != h) {
                    cancel();
                    if (q != null && s.hop == h) endHop(q, s, null, false);
                    return;
                }
                h.ticks++;
                boolean outside = !q.getWorld().equals(h.origin.getWorld())
                        || q.getLocation().distance(h.origin) > HOP_RANGE.d();
                if (outside || h.ticks >= HOP_MAX_TICKS.i()) {   // 100m 이탈·30초 → 마네킹 자리로
                    cancel();
                    endHop(q, s, h.origin.clone(), false);
                    return;
                }
                if (h.ticks % 10 == 0) hideOthers(q, h);
                if (h.ticks % 5 == 0) hideArmor(q);
                if (h.ticks % 4 == 0) drawWall(q, h);
                plugin.getAbilityManager().showActionBar(q);
            }
        };
        h.task.runTaskTimer(plugin, 1L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 내 마네킹을 뺀 주변 엔티티를 나에게서 숨김 */
    private void hideOthers(Player p, Hop h) {
        for (Entity e : p.getWorld().getNearbyEntities(p.getLocation(), 128, 128, 128)) {
            if (e == p || e == h.body || h.hidden.contains(e.getUniqueId())) continue;
            p.hideEntity(plugin, e);
            h.hidden.add(e.getUniqueId());
        }
    }

    /** 마네킹에서 100m 경계 : 가까워지면 내 앞쪽 경계에 파티클 벽 (나에게만) */
    private static void drawWall(Player p, Hop h) {
        Location c = h.origin;
        Location me = p.getLocation();
        double dx = me.getX() - c.getX(), dz = me.getZ() - c.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist < HOP_RANGE.d() - WALL_SHOW_DIST) return;
        double base = Math.atan2(dz, dx);
        double span = 18.0 / HOP_RANGE.d();                      // 내 앞뒤 약 18m 폭
        for (double a = base - span; a <= base + span; a += 0.8 / HOP_RANGE.d()) {
            double x = c.getX() + Math.cos(a) * HOP_RANGE.d(), z = c.getZ() + Math.sin(a) * HOP_RANGE.d();
            for (double y = me.getY() - 1; y <= me.getY() + 4; y += 1.2) {
                p.spawnParticle(Particle.DUST, x, y, z, 1, 0.2, 0.2, 0.2, 0, WALL);
            }
        }
    }

    /** 좌클릭 : 조준점의 문·다락문·철문·철 다락문으로 순간이동하며 끝 */
    private void hopToDoor(Player p, State s) {
        Hop h = s.hop;
        Location eye = p.getEyeLocation();
        RayTraceResult hit = p.getWorld().rayTraceBlocks(eye, eye.getDirection(), HOP_RANGE.d() * 2, FluidCollisionMode.NEVER, false);
        if (hit == null || hit.getHitBlock() == null) {
            plugin.getAbilityManager().flashError(p, "조준점에 문이 없습니다");
            return;
        }
        Block b = hit.getHitBlock();
        Material type = b.getType();
        if (!Tag.DOORS.isTagged(type) && !Tag.TRAPDOORS.isTagged(type)) {
            plugin.getAbilityManager().flashError(p, "조준점에 문이 없습니다");
            return;
        }
        if (b.getLocation().add(0.5, 0.5, 0.5).distance(h.origin) > HOP_RANGE.d()) {
            plugin.getAbilityManager().flashError(p, "100m 밖의 문입니다");
            return;
        }
        // 문 앞(내 쪽 면)에서 몸이 들어가는 자리
        Vector face = hit.getHitBlockFace() != null ? hit.getHitBlockFace().getDirection() : new Vector(0, 0, 0);
        Location spot = fitSpot(p, b.getLocation().add(0.5, 0, 0.5).add(face.multiply(0.8)));
        if (spot == null) {
            plugin.getAbilityManager().flashError(p, "문 앞에 설 자리가 없습니다");
            return;
        }
        if (h.task != null) h.task.cancel();
        endHop(p, s, spot, true);
    }

    private static Location fitSpot(Player p, Location at) {
        World w = at.getWorld();
        Vector feet = p.getLocation().toVector();
        Location ground = AbilityUtil.groundBelow(at.clone().add(0, 0.5, 0), 3);
        Location base = ground != null ? ground : at;
        double[] ups = {0, 0.5, 1.0, -0.5};
        for (double up : ups) {
            Vector c = base.toVector().add(new Vector(0, up, 0));
            if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(w);
        }
        for (double dx = -1; dx <= 1; dx += 0.5) {
            for (double dz = -1; dz <= 1; dz += 0.5) {
                for (double up : ups) {
                    Vector c = base.toVector().add(new Vector(dx, up, dz));
                    if (AbilityUtil.canFit(w, p.getBoundingBox(), c.clone().subtract(feet))) return c.toLocation(w);
                }
            }
        }
        return null;
    }

    /** 끝 : to 가 있으면 그 자리로 (pulse = 문 순간이동 → 12m 원 + 발광) */
    private void endHop(Player p, State s, Location to, boolean pulse) {
        Hop h = s.hop;
        if (h == null) return;
        s.hop = null;
        if (h.task != null) h.task.cancel();
        for (UUID id : h.hidden) {
            Entity e = plugin.getServer().getEntity(id);
            if (e != null) p.showEntity(plugin, e);
        }
        h.hidden.clear();
        if (h.body != null) h.body.remove();
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (h.prevInvis != null) p.addPotionEffect(h.prevInvis);
        showArmor(p);
        removeMod(p, Attribute.MOVEMENT_SPEED);
        removeMod(p, Attribute.STEP_HEIGHT);
        if (to != null && !p.isDead()) {
            to.setYaw(p.getLocation().getYaw());
            to.setPitch(p.getLocation().getPitch());
            p.teleport(to);
            p.setFallDistance(0);
        }
        if (pulse) pulse(p);
        plugin.getAbilityManager().setCooldown(p, Cool.AC, HOP_COOLDOWN.d());
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 12m 원 이펙트 + 웅크리지 않은 모든 엔티티 발광 5초 */
    private void pulse(Player p) {
        World w = p.getWorld();
        Location c = p.getLocation();
        w.playSound(c, Sound.ENTITY_EVOKER_CAST_SPELL, 1.0f, 1.4f);
        w.playSound(c, Sound.BLOCK_BELL_USE, 0.8f, 1.6f);
        for (LivingEntity e : w.getNearbyLivingEntities(c, HOP_RING.d())) {
            if (e == p || e.isDead()) continue;
            if (e.getLocation().distanceSquared(c) > HOP_RING.d() * HOP_RING.d()) continue;
            if (e instanceof Player pl && pl.isSneaking()) continue;
            if (e.getPose() == org.bukkit.entity.Pose.SNEAKING) continue;
            e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, HOP_GLOW_TICKS.i(), 0, false, false, true));
        }
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                if (t++ >= 8) {
                    cancel();
                    return;
                }
                double r = HOP_RING.d() * t / 8.0;
                AbilityUtil.ring(c, r, RING, (int) (16 + r * 8));
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // =========================================================================
    // 깜짝폴짝 중 : 내가 때릴 수 없음 · 마네킹이 맞으면 나에게 · 죽으면 끝
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity damager = event.getDamager();
        if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) damager = shooter;
        if (damager instanceof Player p) {
            State s = states.get(p.getUniqueId());
            if (s != null && s.hop != null && !forwarding) event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBodyDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Mannequin m)) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Hop h = en.getValue().hop;
            if (h == null || h.body != m) continue;
            event.setCancelled(true);
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL
                    || event.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION) return;
            Player owner = plugin.getServer().getPlayer(en.getKey());
            if (owner == null) return;
            Entity source = null;
            if (event instanceof EntityDamageByEntityEvent by) {
                source = by.getDamager();
                if (source instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) source = shooter;
            }
            forwarding = true;
            try {
                owner.setNoDamageTicks(0);
                if (source != null && source != owner) owner.damage(event.getDamage(), source);
                else owner.damage(event.getDamage());
            } finally {
                forwarding = false;
            }
            m.playHurtAnimation(0);
            return;
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s != null && s.hop != null) endHop(p, s, null, false);
    }

    private void addMod(Player p, Attribute attribute, double amount, AttributeModifier.Operation op) {
        removeMod(p, attribute);
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst != null) inst.addModifier(new AttributeModifier(hopKey, amount, op));
    }

    private void removeMod(Player p, Attribute attribute) {
        AttributeInstance inst = p.getAttribute(attribute);
        if (inst == null) return;
        for (AttributeModifier mod : new ArrayList<>(inst.getModifiers())) {
            if (mod.getKey().equals(hopKey)) inst.removeModifier(mod);
        }
    }

    // =========================================================================
    // 갑옷 숨기기 (투명한 동안 다른 사람에게)
    // =========================================================================

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static void hideArmor(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showArmor(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack it = eq.getItem(slot);
            real.put(slot, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = state(player);
        if (s.hop != null || s.spear != null || s.chargeStart != 0 || s.lockUntil > System.currentTimeMillis()
                || manager.get(player, Cool.AC) > 0) {
            manager.showActionBar(player);
        }
    }

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return null;
        long now = System.currentTimeMillis();
        List<String> parts = new ArrayList<>();
        NamedTextColor color = NamedTextColor.GRAY;
        if (s.hop != null) {
            parts.add("깜짝폴짝 " + String.format("%.1f", (HOP_MAX_TICKS.i() - s.hop.ticks) / 20.0) + "s  |  좌클릭: 조준한 문으로 이동");
            color = NamedTextColor.WHITE;
        } else if (s.chargeStart != 0) {
            double held = (now - s.chargeStart) / 1000.0;
            parts.add(held >= CHARGE_TICKS.i() / 20.0 ? "투척 준비 완료  |  좌클릭: 던지기" : "투척 준비 " + String.format("%.1f", held) + "s");
            color = NamedTextColor.WHITE;
        }
        if (s.spear != null) {
            double left = Math.max(0, (SPEAR_LIFE_MS.l() - (now - s.spear.thrownAt)) / 1000.0);
            parts.add("창 회수 " + String.format("%.0f", left) + "s");
        } else if (s.lockUntil > now && s.chargeStart == 0) {
            parts.add("투척 " + String.format("%.1f", (s.lockUntil - now) / 1000.0) + "s");
        }
        double ac = manager.get(player, Cool.AC);
        if (ac > 0 && s.hop == null) parts.add("깜짝폴짝 " + Cool.format(ac) + "s");
        if (parts.isEmpty()) return null;
        return Component.text(String.join("  |  ", parts), color);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        Player p = plugin.getServer().getPlayer(uuid);
        if (s.hop != null) {
            if (p != null) endHop(p, s, s.hop.origin.clone(), false);
            else {
                if (s.hop.task != null) s.hop.task.cancel();
                if (s.hop.body != null) s.hop.body.remove();
            }
        }
        if (s.spear != null && s.spear.display != null) s.spear.display.remove();
    }

    /** 나갈 때 : 진행 중인 것만 정리하고 투척 후딜 (lockUntil) 은 남김. 날아간 창이 있었으면 그 남은 시간만큼 후딜로 */
    @Override
    public void onQuit(UUID uuid) {
        State old = states.get(uuid);
        long now = System.currentTimeMillis();
        long lock = old == null ? 0 : old.lockUntil;
        if (old != null && old.spear != null) lock = Math.max(lock, old.spear.thrownAt + SPEAR_LIFE_MS.l());
        clear(uuid);
        if (lock > now) {
            State keep = new State();
            keep.lockUntil = lock;
            states.put(uuid, keep);
        }
    }

    /** 다시 들어오면 나가 있던 시간만큼 후딜을 미룸 */
    @Override
    public void onRejoin(Player player, long offlineMs) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.lockUntil > 0) s.lockUntil += offlineMs;
    }
}
