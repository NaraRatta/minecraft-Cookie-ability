package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.EntityEffect;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionEffectTypeCategory;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 93번 - 문도 (Claude, 2026-12-03)
 *   패시브 1 : 5초마다 한 번, 주는 피해 + (최대 체력 + 흡수) 20%. 활 · 석궁 · 투사체 X
 *   패시브 2 : 15초마다 한 번, 들어오는 해로운 효과를 막음 (포션 + 속박 · 경직 · 무장해제 · 해킹 · 감속 등. 0.25초 안에 같이 들어온 것 포함)
 *   패시브 3 : 죽을 피해를 받으면 불사의 토템처럼 부활 (10분마다), 20초 동안 이동 속도 +20% · 3초마다 즉시 회복 I (4)
 *   [무기 들고 Q] 무기 던지기 : 곡사, 공격력 100%, 준 피해의 100% 회복. 쿨타임 15초 (cool_ab)
 *   [앉기 + F] 3초 동안 받은 피해를 쌓음 (최대 체력까지, 체력은 1 밑으로 안 내려감), 이동 속도 +30%. F 또는 3초 뒤
 *        4m 폭발 : 공격력 25%. 플레이어를 맞히면 쌓은 피해 100%, 다른 엔티티만 맞히면 50% 회복. 폭발한 뒤 쿨타임 30초 (cool_ac)
 */
public class Ability93_Mundo implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HP_BONUS = Patch.of(93, "passive 1", "hp_bonus", 0.20, "HP_BONUS");
    private static final Patch.Val HP_BONUS_MS = Patch.ofInt(93, "passive 1", "hp_bonus_ms", 5000, "HP_BONUS_MS");
    private static final Patch.Val CLEANSE_COOLDOWN = Patch.of(93, "passive 2", "cleanse_cooldown", 15, "CLEANSE_COOLDOWN");
    private static final Patch.Val REVIVE_COOLDOWN = Patch.of(93, "passive 3", "revive_cooldown", 600, "REVIVE_COOLDOWN");
    private static final Patch.Val REVIVE_HEAL = Patch.of(93, "passive 3", "revive_heal", 4, "REVIVE_HEAL");
    private static final Patch.Val REVIVE_TICKS = Patch.ofInt(93, "passive 3", "revive_ticks", 400, "REVIVE_TICKS");
    private static final Patch.Val REVIVE_HEAL_TICKS = Patch.ofInt(93, "passive 3", "revive_heal_ticks", 60, "REVIVE_HEAL_TICKS");
    private static final Patch.Val THROW_COOLDOWN = Patch.of(93, "Q throw", "throw_cooldown", 15, "속도 · 중력 · 크기 — 임의로 정한 값");
    private static final Patch.Val THROW_SPEED = Patch.of(93, "Q throw", "throw_speed", 1.3, "속도 · 중력 · 크기 — 임의로 정한 값");
    private static final Patch.Val THROW_GRAVITY = Patch.of(93, "Q throw", "throw_gravity", 0.04, "속도 · 중력 · 크기 — 임의로 정한 값");
    private static final Patch.Val THROW_RADIUS = Patch.of(93, "Q throw", "throw_radius", 0.45, "속도 · 중력 · 크기 — 임의로 정한 값");
    private static final Patch.Val HEART_COOLDOWN = Patch.of(93, "sit F", "heart_cooldown", 30, "HEART_COOLDOWN");
    private static final Patch.Val HEART_RADIUS = Patch.of(93, "sit F", "heart_radius", 4, "HEART_RADIUS");
    private static final Patch.Val HEART_RATIO = Patch.of(93, "sit F", "heart_ratio", 0.25, "HEART_RATIO");
    private static final Patch.Val HEART_MS = Patch.ofInt(93, "sit F", "heart_ms", 3000, "HEART_MS");
    // ===== 여기까지 =====
    private static final long CLEANSE_WINDOW_MS = 250;           // 한 번에 같이 들어온 것 — 임의로 정한 값
    private static final int THROW_MAX_TICKS = 60;               // — 임의로 정한 값
    private static final String HEART_SPEED = "mundo_heart", REVIVE_SPEED = "mundo_revive";
    private static final TextColor PURPLE = TextColor.color(0xB070E0);
    private static final Particle.DustOptions GOO = new Particle.DustOptions(Color.fromRGB(0x9BD13C), 1.4f);

    private static final class State {
        long nextBonus, cleanseUntil;
        int reviveLeft;                  // 남은 부활 쿨타임 (0.1초), 접속 중에만 줄어듦
        int buffLeft;                    // 부활 뒤 버프 틱
        long heartUntil;                 // 0 = 쌓는 중 아님
        double stored;
        Thrown thrown;
    }

    private static final class Thrown {
        WaterShot water;
        Location pos;
        Vector vel;
        ItemStack weapon;
        ItemDisplay display;
        double atk;
        int age;
        float spin;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    private LivingEntity measured;       // 던진 무기가 준 실제 피해 재기
    private double dealt;

    public Ability93_Mundo(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        AbilityUtil.addCcImmunity(e -> e instanceof Player p && owns(p) && cleanse(p));
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 93;
    }

    @Override
    public String name() {
        return "문도";
    }

    private State state(UUID id) {
        return states.computeIfAbsent(id, k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager() != null && plugin.getAbilityManager().getAbility(p) == this;
    }

    private static double maxHealth(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    private static boolean target(Player p, Entity e) {
        return AbilityUtil.canHit(p, e);
    }

    // =========================================================================
    // 패시브
    // =========================================================================

    /** 1 : 최대 체력 비례 추가 피해 */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player p) || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!target(p, event.getEntity()) || !owns(p)) return;
        ItemStack stance = AbilityUtil.stanceWeapon(p), w = stance != null ? stance : AbilityUtil.mainHand(p);
        if (w.getType() == Material.BOW || w.getType() == Material.CROSSBOW) return;
        State s = state(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (now < s.nextBonus) return;
        s.nextBonus = now + HP_BONUS_MS.l();
        event.setDamage(event.getDamage() + (maxHealth(p) + p.getAbsorptionAmount()) * HP_BONUS.d());
        Location at = event.getEntity().getLocation().add(0, event.getEntity().getHeight() / 2, 0);
        p.getWorld().spawnParticle(Particle.DUST, at, 15, 0.3, 0.4, 0.3, 0, GOO);
        p.getWorld().playSound(at, Sound.ENTITY_PLAYER_ATTACK_STRONG, 1f, 0.6f);
    }

    /** 2 : 지금 들어오는 해로운 효과를 막을 수 있으면 true (쿨타임 시작) */
    private boolean cleanse(Player p) {
        State s = state(p.getUniqueId());
        long now = System.currentTimeMillis();
        if (now < s.cleanseUntil) return true;
        AbilityManager m = plugin.getAbilityManager();
        if (p.isDead() || !m.isReady(p, Cool.PS)) return false;
        s.cleanseUntil = now + CLEANSE_WINDOW_MS;
        m.setCooldown(p, Cool.PS, CLEANSE_COOLDOWN.d());
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 25, 0.4, 0.6, 0.4, 0, GOO);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_HONEY_BOTTLE_DRINK, 1f, 0.8f);
        return true;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPotion(EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getNewEffect() == null) return;
        if (event.getAction() != EntityPotionEffectEvent.Action.ADDED && event.getAction() != EntityPotionEffectEvent.Action.CHANGED) return;
        if (event.getCause() == EntityPotionEffectEvent.Cause.EXPIRATION) return;      // 겹쳐 있던 약한 효과로 돌아감
        if (event.getNewEffect().getType().getCategory() != PotionEffectTypeCategory.HARMFUL || !owns(p)) return;
        if (cleanse(p)) event.setCancelled(true);
    }

    /** 앉기 + F 로 쌓기 · 3 : 부활 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !owns(p)) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.KILL || event.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        State s = state(p.getUniqueId());
        double dmg = event.getFinalDamage();
        if (dmg <= 0) return;
        if (s.heartUntil != 0) {
            s.stored = Math.min(maxHealth(p), s.stored + dmg);
            if (dmg > p.getHealth() - 1) {                         // 체력 1 은 남김
                event.setDamage(0);
                p.setAbsorptionAmount(0);
                if (p.getHealth() > 1) p.setHealth(1);
            }
            return;
        }
        if (dmg < p.getHealth() || s.reviveLeft > 0 || hasTotem(p)) return;
        event.setCancelled(true);
        revive(p, s);
    }

    private static boolean hasTotem(Player p) {
        return p.getInventory().getItemInMainHand().getType() == Material.TOTEM_OF_UNDYING
                || p.getInventory().getItemInOffHand().getType() == Material.TOTEM_OF_UNDYING;
    }

    private void revive(Player p, State s) {
        double haste = Math.max(0, Math.min(90, StatBridge.getSkillHaste(p)));
        s.reviveLeft = (int) Math.round(REVIVE_COOLDOWN.d() * 10 * (1 - haste / 100));
        s.buffLeft = REVIVE_TICKS.i();
        for (PotionEffect e : new ArrayList<>(p.getActivePotionEffects())) p.removePotionEffect(e.getType());      // 토템과 같음
        p.setHealth(1);
        p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 900, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 100, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, 800, 0));
        p.playEffect(EntityEffect.PROTECTED_FROM_DEATH);
        p.setNoDamageTicks(20);
        PlayerSpeed.set(p, REVIVE_SPEED, 1.2, 1, false);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_RAVAGER_ROAR, 1.2f, 0.8f);
    }

    private void endRevive(Player p, State s) {
        s.buffLeft = 0;
        PlayerSpeed.clear(p, REVIVE_SPEED);
    }

    // =========================================================================
    // Q : 무기 던지기
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        ItemStack it = event.getItemDrop().getItemStack();
        if (!owns(p) || !WingFlight.weapon(it)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= 100) return;
        event.setCancelled(true);                                  // 무기는 손에 그대로
        AbilityManager m = plugin.getAbilityManager();
        State s = state(p.getUniqueId());
        if (p.isDead() || s.thrown != null || AbilityUtil.isSilenced(p) || Root.isDisarmed(p)) return;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        ItemStack weapon = it.clone();
        // 버린 순간에는 손이 비어 있음 → 공격력은 무기가 돌아온 다음 틱에
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && !p.isDead() && s.thrown == null && m.isReady(p, Cool.AB)) launch(p, s, weapon);
        });
    }

    private void launch(Player p, State s, ItemStack weapon) {
        AbilityUtil.useWear(p, weapon);
        Thrown t = new Thrown();
        t.weapon = weapon;
        t.atk = StatBridge.getAttackDamage(p);
        t.pos = p.getEyeLocation().subtract(0, 0.2, 0);
        double f = AbilityUtil.arcSlow(p);                         // 곡사 = 공격속도 (느릴 때만)
        AbilityUtil.setArc(t, f);
        t.vel = t.pos.getDirection().multiply(THROW_SPEED.d() / f);
        t.water = new WaterShot(THROW_MAX_TICKS * (t.vel.length() + THROW_GRAVITY.d() * f * THROW_MAX_TICKS / 2));
        t.pos.setYaw(0);
        t.pos.setPitch(0);
        t.display = p.getWorld().spawn(t.pos, ItemDisplay.class, d -> {
            d.setItemStack(weapon);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(tumble(t));
        });
        s.thrown = t;
        plugin.getAbilityManager().setCooldown(p, Cool.AB, THROW_COOLDOWN.d());
        plugin.getAbilityManager().showActionBar(p);
        p.swingMainHand();
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 1f, 0.7f);
    }

    private static Transformation tumble(Thrown t) {
        Quaternionf q = CubeModel.lookAlong(t.vel).rotateX(t.spin).rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(-135));
        return new Transformation(new Vector3f(), q, new Vector3f(1.1f), new Quaternionf());
    }

    private void tickThrown(Player p, State s) {
        Thrown t = s.thrown;
        World w = t.pos.getWorld();
        if (p.getWorld() != w || ++t.age > THROW_MAX_TICKS) {
            back(p, s);
            return;
        }
        Vector move = t.vel.clone().multiply(t.water.speed());
        double len = move.length();
        RayTraceResult hit = w.rayTrace(t.pos, t.vel.clone().normalize(), len, FluidCollisionMode.NEVER, true, THROW_RADIUS.d(), e -> target(p, e));
        Vector next = hit != null ? hit.getHitPosition() : t.pos.toVector().add(move);
        if (!t.water.advance(w, t.pos.toVector(), next)) {
            back(p, s);
            return;
        }
        if (hit != null) {
            Location at = hit.getHitPosition().toLocation(w);
            if (hit.getHitEntity() instanceof LivingEntity le) {
                measured = le;
                dealt = 0;
                le.setNoDamageTicks(0);
                try {
                    AbilityUtil.throwDamage(le, t.atk * t.water.damage(), p, t.weapon, t.pos.toVector());
                } finally {
                    measured = null;
                }
                if (dealt > 0 && !p.isDead()) {
                    p.heal(dealt, EntityRegainHealthEvent.RegainReason.CUSTOM);
                    p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 1.5, 0), 4, 0.4, 0.3, 0.4, 0);
                }
                w.playSound(at, Sound.ITEM_TRIDENT_HIT, 1f, 0.7f);
            } else w.playSound(at, Sound.ITEM_TRIDENT_HIT_GROUND, 1f, 0.7f);
            w.spawnParticle(Particle.CRIT, at, 15, 0.2, 0.2, 0.2, 0.2);
            back(p, s);
            return;
        }
        t.pos.add(move);
        t.vel.setY(t.vel.getY() - THROW_GRAVITY.d() * AbilityUtil.arcOf(t));
        t.spin += 0.7f;
        t.display.teleport(t.pos);
        t.display.setInterpolationDelay(0);
        t.display.setInterpolationDuration(1);
        t.display.setTransformation(tumble(t));
    }

    private static void back(Player p, State s) {
        s.thrown.display.remove();
        s.thrown = null;
        p.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RETURN, 0.8f, 1.2f);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMeasure(EntityDamageEvent event) {
        if (measured != null && event.getEntity() == measured) dealt += event.getFinalDamage();
    }

    /** 무기가 날아가는 동안 좌클릭 공격 X */
    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        return s != null && s.thrown != null;
    }

    // =========================================================================
    // 앉기 + F : 피해 쌓기 → 폭발
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        State s = state(p.getUniqueId());
        if (s.heartUntil != 0) {
            burst(p, s);
            return true;
        }
        if (!AbilityUtil.isUtilCombo(p)) return false;
        if (!manager.isReady(p, Cool.AC)) {
            manager.coolSound(p);
            return true;
        }
        s.heartUntil = System.currentTimeMillis() + HEART_MS.l();
        s.stored = 0;
        PlayerSpeed.set(p, HEART_SPEED, 1.3, 1, false);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_WARDEN_HEARTBEAT, 1.5f, 1.2f);
        manager.showActionBar(p);
        return true;
    }

    private void endHeart(Player p, State s) {
        s.heartUntil = 0;
        s.stored = 0;
        PlayerSpeed.clear(p, HEART_SPEED);
    }

    private void burst(Player p, State s) {
        double stored = s.stored, atk = StatBridge.getAttackDamage(p);
        endHeart(p, s);
        World w = p.getWorld();
        Location c = p.getLocation().add(0, 1, 0);
        boolean player = false, any = false;
        for (LivingEntity e : w.getNearbyLivingEntities(c, HEART_RADIUS.d() + 2)) {
            if (!target(p, e) || AbilityUtil.distanceToBody(c.toVector(), e) > HEART_RADIUS.d()) continue;
            any = true;
            player |= e instanceof Player;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, atk * HEART_RATIO.d(), p);
        }
        if (any && stored > 0 && !p.isDead()) p.heal(stored * (player ? 1 : 0.5), EntityRegainHealthEvent.RegainReason.CUSTOM);
        w.spawnParticle(Particle.EXPLOSION, c, 4, 1.2, 0.5, 1.2, 0);
        w.spawnParticle(Particle.DUST, c, 80, HEART_RADIUS.d() * 0.4, 0.6, HEART_RADIUS.d() * 0.4, 0, GOO);
        AbilityUtil.ring(p.getLocation(), HEART_RADIUS.d(), GOO, 40);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1f, 1.3f);
        w.playSound(c, Sound.ENTITY_SLIME_SQUISH, 1.5f, 0.6f);
        plugin.getAbilityManager().setCooldown(p, Cool.AC, HEART_COOLDOWN.d());
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================

    private void tickAll() {
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (s.thrown != null) tickThrown(p, s);
            if (s.heartUntil != 0) {
                if (p.isDead()) {
                    endHeart(p, s);
                    plugin.getAbilityManager().setCooldown(p, Cool.AC, HEART_COOLDOWN.d());
                } else if (System.currentTimeMillis() >= s.heartUntil) burst(p, s);
                else if (p.getTicksLived() % 4 == 0) AbilityUtil.ring(p.getLocation(), HEART_RADIUS.d(), GOO, 16);
            }
            if (s.buffLeft > 0) {
                s.buffLeft--;
                if (p.isDead() || s.buffLeft == 0) endRevive(p, s);
                else if ((REVIVE_TICKS.i() - s.buffLeft) % REVIVE_HEAL_TICKS.i() == 0) {
                    p.heal(REVIVE_HEAL.d(), EntityRegainHealthEvent.RegainReason.MAGIC);
                    p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 1.2, 0), 3, 0.4, 0.4, 0.4, 0);
                }
            }
        }
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager manager) {
        State s = state(p.getUniqueId());
        if (s.reviveLeft > 0) s.reviveLeft--;
    }

    /** 패시브 (정화 · 부활) 의 쿨타임은 다른 기술이 쿨타임일 때만 같이 보임 */
    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        State s = states.get(p.getUniqueId());
        List<Component> parts = new ArrayList<>();
        if (s != null && s.heartUntil != 0) {
            double left = Math.max(0, (s.heartUntil - System.currentTimeMillis()) / 1000.0);
            parts.add(Component.text("쌓은 피해 " + Math.round(s.stored) + " (" + Cool.format(left) + "s)", PURPLE));
            parts.add(Component.text("F - 폭발", NamedTextColor.WHITE));
        }
        double ab = manager.get(p, Cool.AB), ac = manager.get(p, Cool.AC), ps = manager.get(p, Cool.PS);
        if (ab > 0) parts.add(Component.text("던지기 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        if (ac > 0) parts.add(Component.text("폭발 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        if (ps > 0) parts.add(Component.text("정화 " + Cool.format(ps) + "s", NamedTextColor.GRAY));
        if (s != null && s.reviveLeft > 0) parts.add(Component.text("부활 " + Cool.format(s.reviveLeft / 10.0) + "s", NamedTextColor.GRAY));
        Component out = parts.get(0);
        for (int i = 1; i < parts.size(); i++) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(parts.get(i));
        return out;
    }

    private void stop(UUID uuid, boolean cooldown) {
        State s = states.get(uuid);
        if (s == null) return;
        if (s.thrown != null) s.thrown.display.remove();
        s.thrown = null;
        Player p = Bukkit.getPlayer(uuid);
        if (p == null) return;
        if (s.heartUntil != 0) {
            endHeart(p, s);
            if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AC, HEART_COOLDOWN.d());
        }
        if (s.buffLeft > 0) endRevive(p, s);
    }

    @Override
    public void clear(UUID uuid) {
        stop(uuid, false);
        states.remove(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        stop(uuid, true);
        lastInventoryClick.remove(uuid);
    }

    /** 경직 = 쌓기만 끊김 (부활 버프는 그대로) */
    @Override
    public void interrupt(Player p) {
        State s = states.get(p.getUniqueId());
        if (s == null || s.heartUntil == 0) return;
        endHeart(p, s);
        plugin.getAbilityManager().setCooldown(p, Cool.AC, HEART_COOLDOWN.d());
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (State s : states.values()) if (s.thrown != null) s.thrown.display.remove();
        states.clear();
    }
}
