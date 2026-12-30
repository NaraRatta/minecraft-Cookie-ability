package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerToggleSprintEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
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
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.auric.AuricGear;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 73번 - 탐정
 *   [우클릭 + F] 추리 : 15m + 마법 1당 1m 안의 엔티티에게 3초 발광. 3초 동안 나는 달리기 X.
 *                3초가 끝날 때 (발광이 남아 있고 + 계속 범위 안에 있던) 대상마다 "과거의 모습" 을 만듦.
 *                과거의 모습 = 같은 종류의 엔티티 (플레이어는 같은 스킨의 마네킹), 이름 "과거의 모습", 대상의 2초 전 위치·방향을 따라감.
 *                  블록 · 중력 · 물 · 용암 · 불 · 상태 효과의 영향 X, 공격하지 않음. 받은 피해의 50% 를 본체에게 옮김
 *                  (옮기는 피해 합계는 본체 최대 체력의 50% 까지). 10초가 지나거나 받은 피해 합계가 본체 최대 체력 50% 를 넘으면 사라짐.
 *                  죽지 않고 그냥 사라짐 → 드롭 · 경험치 · 흔적 X. 쿨타임 30초 (cool_ab, 시전할 때)
 *   [앉기 + F] 추적 : 지금 자리에 분신 (내 모습 마네킹) 을 남기고 바라보는 방향으로 7m + 마법 2당 0.5m 날아감.
 *                그 뒤 2초 동안 이동 속도 +40%. 끝나면 분신이 사라지고, 분신과 나의 중간 지점에서 둘을 잇는 방향으로 길이 3m · 폭 1m 안의
 *                대상에게 발광 5초 + 속박 3초 (공용 Root). 쿨타임 11초 (cool_ac, 끝난 뒤)
 *   공통 : 기술을 쓰거나 쿨타임에 들어가면 1초 동안 모습을 감춤 (다른 플레이어에게 숨김 + 투명화, 몹이 노리지 않음)
 *   리볼버 (2026-11-30) : 추리 · 추적 모두, 은신이 풀리면 즉시 6발 장전된 리볼버 (들고 있던 칸). 6발을 다 쓰거나 15초가 지나면 사라짐 — 아래 "리볼버" 부분
 */
public class Ability73_Detective implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val DEDUCE_COOLDOWN = Patch.of(73, "right F deduce", "deduce_cooldown", 30.0, "DEDUCE_COOLDOWN");
    private static final Patch.Val DEDUCE_RANGE = Patch.of(73, "right F deduce", "deduce_range", 15.0, "DEDUCE_RANGE");
    private static final Patch.Val DEDUCE_RANGE_PER_AP = Patch.of(73, "right F deduce", "deduce_range_per_ap", 1.0, "DEDUCE_RANGE_PER_AP");
    private static final Patch.Val DEDUCE_TICKS = Patch.ofInt(73, "right F deduce", "deduce_ticks", 60, "3초");
    private static final Patch.Val PAST_DELAY_TICKS = Patch.ofInt(73, "right F deduce", "past_delay_ticks", 40, "2초 전 모습");
    private static final Patch.Val PAST_LIFE_TICKS = Patch.ofInt(73, "right F deduce", "past_life_ticks", 200, "10초");
    private static final Patch.Val PAST_SHARE = Patch.of(73, "right F deduce", "past_share", 0.5, "받은 피해 중 본체로 옮기는 비율");
    private static final Patch.Val PAST_LIMIT = Patch.of(73, "right F deduce", "past_limit", 0.5, "본체 최대 체력 대비 (받은 피해 합계 · 옮긴 피해 합계 상한)");
    private static final Patch.Val CHASE_COOLDOWN = Patch.of(73, "sit F chase", "chase_cooldown", 11.0, "CHASE_COOLDOWN");
    private static final Patch.Val CHASE_DIST = Patch.of(73, "sit F chase", "chase_dist", 7.0, "CHASE_DIST");
    private static final Patch.Val CHASE_PER_2AP = Patch.of(73, "sit F chase", "chase_per_2ap", 0.5, "CHASE_PER_2AP");
    private static final Patch.Val CHASE_TICKS = Patch.ofInt(73, "sit F chase", "chase_ticks", 40, "2초");
    private static final Patch.Val CHASE_SPEED = Patch.of(73, "sit F chase", "chase_speed", 0.40, "CHASE_SPEED");
    private static final Patch.Val LINE_LENGTH = Patch.of(73, "sit F chase", "line_length", 3.0, "LINE_LENGTH");
    private static final Patch.Val LINE_WIDTH = Patch.of(73, "sit F chase", "line_width", 1.0, "LINE_WIDTH");
    private static final Patch.Val CHASE_GLOW_TICKS = Patch.ofInt(73, "sit F chase", "chase_glow_ticks", 100, "5초");
    private static final Patch.Val ROOT_MS = Patch.ofInt(73, "sit F chase", "root_ms", 3000, "ROOT_MS");
    private static final Patch.Val HIDE_MS = Patch.ofInt(73, "common", "hide_ms", 1000, "HIDE_MS");
    private static final Patch.Val REV_AMMO = Patch.ofInt(73, "revolver", "rev_ammo", 6, "REV_AMMO");
    private static final Patch.Val REV_LIFE_MS = Patch.ofInt(73, "revolver", "rev_life_ms", 15000, "REV_LIFE_MS");
    private static final Patch.Val REV_GAP_MS = Patch.ofInt(73, "revolver", "rev_gap_ms", 1250, "REV_GAP_MS");
    private static final Patch.Val FAN_GAP_MS = Patch.ofInt(73, "revolver", "fan_gap_ms", 100, "FAN_GAP_MS");
    private static final Patch.Val REV_DMG = Patch.of(73, "revolver", "rev_dmg", 1.25, "REV_DMG");
    private static final Patch.Val REV_FALL_START = Patch.of(73, "revolver", "rev_fall_start", 7, "REV_FALL_START");
    private static final Patch.Val REV_FALL_PER_M = Patch.of(73, "revolver", "rev_fall_per_m", 0.05, "REV_FALL_PER_M");
    private static final Patch.Val FAN_SPREAD = Patch.of(73, "revolver", "fan_spread", 0.05, "FAN_SPREAD");
    private static final Patch.Val FAN_DMG = Patch.of(73, "revolver", "fan_dmg", 0.75, "FAN_DMG");
    // ===== 여기까지 =====
    private static final String PAST_NAME = "과거의 모습";

    private static final double CHASE_LIFT = 0.2;               // 살짝 띄워서 땅 마찰 줄임 — 임의로 정한 값


    private static final class State {
        // 추리
        boolean deducing;
        int deduceTick;
        double range;
        final List<LivingEntity> suspects = new ArrayList<>();
        long noSprintUntil;
        // 추적
        boolean chasing;
        int chaseTick;
        Mannequin decoy;
        boolean speedApplied;
        // 은신
        long hideUntil;
        boolean hiddenApplied;
        boolean addedInvis;
        PotionEffect prevInvis;
        boolean revolverPending;        // 은신이 풀리면 리볼버 지급
    }

    /** 과거의 모습 하나 */
    private static final class Past {
        UUID owner;
        LivingEntity source;
        LivingEntity body;
        final ArrayDeque<Location> history;     // 본체의 매 틱 위치 (추리 시작부터)
        int age;
        double taken, moved;
        double limit;

        Past(ArrayDeque<Location> history) {
            this.history = history;
        }
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey pastKey;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, ArrayDeque<Location>> tracks = new HashMap<>();   // 추리 대상의 위치 기록
    private final List<Past> pasts = new ArrayList<>();

    public Ability73_Detective(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.pastKey = new NamespacedKey(plugin, "detective_past");
        PlayerSpeed.init(plugin);
        Root.init(plugin);
        initRevolver();
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickAll();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    @Override
    public int id() {
        return 73;
    }

    @Override
    public String name() {
        return "탐정";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), id -> new State());
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (AbilityUtil.isAttackCombo(manager, player)) {   // 우클릭 + F = 추리
            State s = state(player);
            if (s.deducing) return true;
            if (!manager.isReady(player, Cool.AB)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            startDeduce(player, s, manager);
            return true;
        }
        if (AbilityUtil.isUtilCombo(player)) {              // 앉기 + F = 추적
            State s = state(player);
            if (s.chasing) return true;
            if (!manager.isReady(player, Cool.AC)) {
                manager.coolSound(player);      // 쿨타임 = 소리만 (규칙 14)
                return true;
            }
            startChase(player, s);
            return true;
        }
        return false;
    }

    // =========================================================================
    // 우클릭 + F 추리
    // =========================================================================

    private boolean isPast(Entity e) {
        return e.getPersistentDataContainer().has(pastKey, PersistentDataType.BYTE);
    }

    private boolean canSuspect(Player p, LivingEntity e) {
        if (e == p || e.isDead() || !e.isValid() || isPast(e)) return false;
        if (e instanceof ArmorStand || e instanceof Mannequin) return false;     // 다른 능력의 분신 · 거치대 제외 — 임의로 정한 값
        if (e instanceof Player pl) {
            org.bukkit.GameMode gm = pl.getGameMode();
            return gm == org.bukkit.GameMode.SURVIVAL || gm == org.bukkit.GameMode.ADVENTURE;
        }
        return true;
    }

    private void startDeduce(Player p, State s, AbilityManager manager) {
        s.deducing = true;
        s.deduceTick = 0;
        s.range = DEDUCE_RANGE.d() + DEDUCE_RANGE_PER_AP.d() * StatBridge.getMagic(p);
        s.noSprintUntil = System.currentTimeMillis() + DEDUCE_TICKS.i() * 50L;
        if (p.isSprinting()) p.setSprinting(false);
        s.suspects.clear();
        Location c = p.getLocation();
        for (Entity e : p.getWorld().getNearbyEntities(c, s.range, s.range, s.range)) {
            if (!(e instanceof LivingEntity le) || !canSuspect(p, le)) continue;
            if (le.getLocation().distance(c) > s.range) continue;
            le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, DEDUCE_TICKS.i(), 0, false, false, true));
            s.suspects.add(le);
            tracks.computeIfAbsent(le.getUniqueId(), k -> new ArrayDeque<>());   // 이미 기록 중이면 그대로 (다른 과거의 모습이 쓰는 중)
        }
        manager.setCooldown(p, Cool.AB, DEDUCE_COOLDOWN.d());
        hide(p, s);
        p.getWorld().playSound(c, Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 0.8f);
        p.getWorld().playSound(c, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.8f, 1.4f);
        AbilityUtil.ring(c.clone().add(0, 0.1, 0), Math.min(s.range, 30), new Particle.DustOptions(org.bukkit.Color.fromRGB(230, 200, 90), 1.2f), 96);
        manager.showActionBar(p);
    }

    /** 추리 중 매 틱 : 범위 · 발광이 끊긴 대상은 빠짐, 3초가 되면 남은 대상마다 과거의 모습 */
    private void tickDeduce(Player p, State s) {
        s.deduceTick++;
        Location c = p.getLocation();
        Iterator<LivingEntity> it = s.suspects.iterator();
        while (it.hasNext()) {
            LivingEntity e = it.next();
            boolean ok = e.isValid() && !e.isDead() && e.getWorld() == c.getWorld()
                    && e.getLocation().distance(c) <= s.range && e.hasPotionEffect(PotionEffectType.GLOWING);
            if (!ok) {
                it.remove();
                if (!stillTracked(e.getUniqueId())) tracks.remove(e.getUniqueId());
            }
        }
        if (s.deduceTick < DEDUCE_TICKS.i()) return;
        s.deducing = false;
        int made = 0;
        for (LivingEntity e : s.suspects) {
            if (spawnPast(p, e)) made++;
        }
        s.suspects.clear();
        p.getWorld().playSound(c, made > 0 ? Sound.BLOCK_AMETHYST_BLOCK_CHIME : Sound.BLOCK_NOTE_BLOCK_BASS, 1.0f, made > 0 ? 0.7f : 0.6f);
        p.sendActionBar(Component.text(made > 0 ? "추리 성공 — 과거의 모습 " + made : "추리 실패 — 조건을 지킨 대상이 없습니다",
                made > 0 ? NamedTextColor.GOLD : NamedTextColor.GRAY));
    }

    private boolean stillTracked(UUID id) {
        for (State st : states.values()) for (LivingEntity e : st.suspects) if (e.getUniqueId().equals(id)) return true;
        for (Past ps : pasts) if (ps.source.getUniqueId().equals(id)) return true;
        return false;
    }

    // ===== 과거의 모습 =====

    private boolean spawnPast(Player owner, LivingEntity src) {
        ArrayDeque<Location> hist = tracks.get(src.getUniqueId());
        if (hist == null || hist.isEmpty()) return false;
        Location at = delayed(hist);
        LivingEntity body;
        try {
            if (src instanceof Player pl) {
                body = at.getWorld().spawn(at, Mannequin.class, m -> {
                    m.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile(pl.getPlayerProfile()));
                    m.setDescription(null);
                    m.setImmovable(true);
                    setupPast(m, src);
                });
            } else {
                Entity e = spawnAs(at, src.getType().getEntityClass(), ent -> {
                    if (ent instanceof LivingEntity le) setupPast(le, src);
                });
                if (!(e instanceof LivingEntity le)) {
                    if (e != null) e.remove();
                    return false;
                }
                body = le;
            }
        } catch (RuntimeException ex) {
            return false;            // 만들 수 없는 종류
        }
        Past ps = new Past(hist);
        ps.owner = owner.getUniqueId();
        ps.source = src;
        ps.body = body;
        AttributeInstance mh = src.getAttribute(Attribute.MAX_HEALTH);
        ps.limit = PAST_LIMIT.d() * (mh != null ? mh.getValue() : src.getHealth());
        pasts.add(ps);
        body.getWorld().spawnParticle(Particle.REVERSE_PORTAL, body.getLocation().add(0, body.getHeight() / 2, 0), 30,
                0.3, body.getHeight() / 3, 0.3, 0.02);
        return true;
    }

    @SuppressWarnings("unchecked")
    private static <T extends Entity> T spawnAs(Location at, Class<T> cls, Consumer<Entity> setup) {
        return at.getWorld().spawn(at, cls, setup::accept);
    }

    private void setupPast(LivingEntity le, LivingEntity src) {
        le.getPersistentDataContainer().set(pastKey, PersistentDataType.BYTE, (byte) 1);
        le.customName(Component.text(PAST_NAME, NamedTextColor.GOLD));
        le.setCustomNameVisible(true);
        le.setPersistent(false);
        le.setGravity(false);
        le.setSilent(true);
        le.setCollidable(false);
        le.setCanPickupItems(false);
        le.setRemoveWhenFarAway(false);
        if (le instanceof Mob mob) mob.setAI(false);
        if (le instanceof Ageable a && src instanceof Ageable sa) {
            if (sa.isAdult()) a.setAdult();
            else a.setBaby();
        }
        if (le instanceof Slime sl && src instanceof Slime ss) sl.setSize(ss.getSize());
        EntityEquipment from = src.getEquipment(), to = le.getEquipment();
        if (from != null && to != null) {
            for (EquipmentSlot slot : new EquipmentSlot[]{EquipmentSlot.HAND, EquipmentSlot.OFF_HAND, EquipmentSlot.HEAD,
                    EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
                ItemStack it = from.getItem(slot);
                to.setItem(slot, it == null ? null : it.clone());
                if (le instanceof Mob) to.setDropChance(slot, 0f);
            }
        }
        for (PotionEffect pe : le.getActivePotionEffects()) le.removePotionEffect(pe.getType());
    }

    /** 2초 전 위치 = 기록의 맨 앞 (기록은 2초 + 1틱만 보관, 짧으면 가장 오래된 것) */
    private static Location delayed(ArrayDeque<Location> hist) {
        return hist.peekFirst();
    }

    private void tickPasts() {
        Iterator<Past> it = pasts.iterator();
        while (it.hasNext()) {
            Past ps = it.next();
            ps.age++;
            boolean gone = ps.age >= PAST_LIFE_TICKS.i() || !ps.body.isValid() || ps.taken > ps.limit
                    || !ps.source.isValid() || ps.source.isDead();
            if (gone) {
                vanish(ps);
                it.remove();
                if (!stillTracked(ps.source.getUniqueId())) tracks.remove(ps.source.getUniqueId());
                continue;
            }
            Location to = delayed(ps.history);
            if (to != null) {
                if (to.getWorld() != ps.body.getWorld()) {
                    vanish(ps);
                    it.remove();
                    continue;
                }
                ps.body.teleport(to);
            }
            ps.body.setFireTicks(0);
            ps.body.setVelocity(new Vector());
        }
    }

    private void vanish(Past ps) {
        if (ps.body.isValid()) {
            ps.body.getWorld().spawnParticle(Particle.REVERSE_PORTAL, ps.body.getLocation().add(0, ps.body.getHeight() / 2, 0), 25,
                    0.3, ps.body.getHeight() / 3, 0.3, 0.05);
            ps.body.remove();                       // 죽이지 않고 지움 → 드롭 · 경험치 X
        }
    }

    private Past pastOf(Entity e) {
        for (Past ps : pasts) if (ps.body == e) return ps;
        return null;
    }

    /** 과거의 모습이 받는 피해 : 물 · 용암 · 불 · 질식 · 상태 효과 등은 무시, 때린 피해만 세고 50% 를 본체로 */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPastDamage(EntityDamageEvent event) {
        if (!isPast(event.getEntity())) return;
        event.setCancelled(true);
        if (!(event instanceof EntityDamageByEntityEvent be)) return;
        Past ps = pastOf(event.getEntity());
        if (ps == null) return;
        Entity attacker = be.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Entity sh ? sh : be.getDamager();
        if (attacker == ps.source) return;               // 본체가 자기 과거를 때리는 건 무시 — 임의로 정한 값
        double dmg = event.getDamage();
        ps.taken += dmg;
        ps.body.playHurtAnimation(0);
        double share = Math.min(dmg * PAST_SHARE.d(), ps.limit - ps.moved);
        if (share > 0 && ps.source.isValid() && !ps.source.isDead()) {
            ps.moved += share;
            // 원인 = 때린 사람, 직접 = 과거의 모습 (무기 효과가 두 번 들어가지 않게)
            DamageSource src = DamageSource.builder(DamageType.MAGIC).withCausingEntity(attacker).withDirectEntity(ps.body).build();
            ps.source.setNoDamageTicks(0);
            ps.source.damage(share, src);
            ps.source.getWorld().spawnParticle(Particle.ENCHANTED_HIT, ps.source.getLocation().add(0, ps.source.getHeight() / 2, 0),
                    8, 0.3, 0.4, 0.3, 0.1);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPastPotion(EntityPotionEffectEvent event) {
        if (isPast(event.getEntity()) && event.getNewEffect() != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPastCombust(EntityCombustEvent event) {
        if (isPast(event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPastInteract(PlayerInteractEntityEvent event) {
        if (isPast(event.getRightClicked())) event.setCancelled(true);     // 거래 · 타기 · 이름표 등 막기
    }

    @EventHandler(ignoreCancelled = true)
    public void onPastTarget(EntityTargetEvent event) {
        if (isPast(event.getEntity())) event.setCancelled(true);
    }

    /** 혹시 죽더라도 (명령어 등) 흔적 X */
    @EventHandler
    public void onPastDeath(EntityDeathEvent event) {
        if (!isPast(event.getEntity())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
    }

    // =========================================================================
    // 앉기 + F 추적
    // =========================================================================

    private void startChase(Player p, State s) {
        s.chasing = true;
        s.chaseTick = 0;
        s.decoy = AbilityUtil.spawnClone(p);
        double dist = CHASE_DIST.d() + CHASE_PER_2AP.d() * StatBridge.getMagic(p) / 2.0;
        Vector look = p.getLocation().getDirection();
        Vector v = AbilityUtil.knockback(look, dist, 0);
        double up = look.getY() * dist / 8.0;
        v.setY(Math.max(CHASE_LIFT, up + CHASE_LIFT));
        p.setFallDistance(0);
        p.setVelocity(v);
        PlayerSpeed.set(p, "detective_speed", 1 + CHASE_SPEED.d(), 1, false);
        s.speedApplied = true;
        hide(p, s);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_ILLUSIONER_MIRROR_MOVE, 1.0f, 1.2f);
        p.getWorld().spawnParticle(Particle.LARGE_SMOKE, p.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tickChase(Player p, State s) {
        s.chaseTick++;
        if (s.chaseTick % 4 == 0 && s.decoy != null && s.decoy.isValid()) {
            drawLine(s.decoy.getLocation().add(0, 1, 0), p.getLocation().add(0, 1, 0));
        }
        if (s.chaseTick < CHASE_TICKS.i()) return;
        endChase(p, s, true);
    }

    private void drawLine(Location a, Location b) {
        if (a.getWorld() != b.getWorld()) return;
        Vector d = b.toVector().subtract(a.toVector());
        int n = Math.max(2, (int) (d.length() * 2));
        Particle.DustOptions dust = new Particle.DustOptions(org.bukkit.Color.fromRGB(230, 200, 90), 0.8f);
        for (int i = 0; i <= n; i++) {
            Location at = a.clone().add(d.clone().multiply(i / (double) n));
            a.getWorld().spawnParticle(Particle.DUST, at, 1, 0, 0, 0, 0, dust);
        }
    }

    /** 끝 : 분신 제거 + 중간 지점의 길이 3m · 폭 1m 판정 (발광 5초 · 속박 3초) + 쿨타임 (apply = 정상 종료) */
    private void endChase(Player p, State s, boolean apply) {
        if (!s.chasing) return;
        s.chasing = false;
        Location decoyAt = s.decoy != null && s.decoy.isValid() ? s.decoy.getLocation() : null;
        if (s.decoy != null && s.decoy.isValid()) {
            s.decoy.getWorld().spawnParticle(Particle.LARGE_SMOKE, s.decoy.getLocation().add(0, 1, 0), 15, 0.3, 0.5, 0.3, 0.02);
            s.decoy.remove();
        }
        s.decoy = null;
        if (s.speedApplied) {
            PlayerSpeed.clear(p, "detective_speed");
            s.speedApplied = false;
        }
        if (!apply) return;
        if (decoyAt != null && decoyAt.getWorld() == p.getWorld()) {
            Vector a = decoyAt.toVector().add(new Vector(0, 1, 0));
            Vector b = p.getLocation().toVector().add(new Vector(0, 1, 0));
            Vector mid = a.clone().add(b).multiply(0.5);
            Vector dir = b.clone().subtract(a);
            if (dir.lengthSquared() < 1e-6) dir = p.getLocation().getDirection();
            dir.normalize().multiply(LINE_LENGTH.d() / 2);
            Vector s1 = mid.clone().subtract(dir), s2 = mid.clone().add(dir);
            drawLine(s1.toLocation(p.getWorld()), s2.toLocation(p.getWorld()));
            for (Entity e : p.getWorld().getNearbyEntities(mid.toLocation(p.getWorld()), 3, 3, 3)) {
                if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le) || isPast(le)) continue;
                if (AbilityUtil.distanceToSegment(s1, s2, le) > LINE_WIDTH.d() / 2) continue;
                le.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, CHASE_GLOW_TICKS.i(), 0, false, false, true));
                Root.apply(le, ROOT_MS.l());
                // 특수직접피해 0% + 증가 (합연산, 2026-12-30 사용자) : 달 무기면 0 + 125% = 공격력 125%.
                // 무기 효과가 특수직접피해에 (1 + 증가) 를 곱하므로 미리 나눠 둠
                double more = AuricGear.specialBonus(p);
                if (more <= 0) continue;
                try (var look = DamageLook.special(p)) {
                    AbilityUtil.abilityDamage(le, StatBridge.getAttackDamage(p) * more / (1 + more), p);
                }
            }
            p.getWorld().playSound(p.getLocation(), Sound.BLOCK_CHAIN_PLACE, 1.0f, 0.8f);
        }
        plugin.getAbilityManager().setCooldown(p, Cool.AC, CHASE_COOLDOWN.d());
        hide(p, s);                                    // 쿨타임에 들어갈 때 1초 은신
        plugin.getAbilityManager().showActionBar(p);
    }

    // =========================================================================
    // 1초 은신 (65번 광대와 같은 방식)
    // =========================================================================

    private void hide(Player p, State s) {
        s.hideUntil = Math.max(s.hideUntil, System.currentTimeMillis() + HIDE_MS.l());
        s.revolverPending = true;
        for (Entity e : p.getNearbyEntities(48, 48, 48)) {
            if (e instanceof Mob mob && mob.getTarget() == p) mob.setTarget(null);
        }
        refreshHide(p, s);
    }

    private void refreshHide(Player p, State s) {
        boolean want = System.currentTimeMillis() < s.hideUntil && !p.isDead();
        if (want == s.hiddenApplied) return;
        s.hiddenApplied = want;
        if (want) {
            for (Player other : plugin.getServer().getOnlinePlayers()) if (other != p) other.hidePlayer(plugin, p);
            s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
            p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, PotionEffect.INFINITE_DURATION, 0, false, false, true));
            s.addedInvis = true;
        } else {
            for (Player other : plugin.getServer().getOnlinePlayers()) other.showPlayer(plugin, p);
            if (s.addedInvis) {
                p.removePotionEffect(PotionEffectType.INVISIBILITY);
                if (s.prevInvis != null && !s.prevInvis.isInfinite()) p.addPotionEffect(s.prevInvis);
                s.addedInvis = false;
                s.prevInvis = null;
            }
            if (s.revolverPending) {
                s.revolverPending = false;
                giveRevolver(p);                       // 은신이 풀리고 나서 리볼버
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.hiddenApplied) event.setCancelled(true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player joined = event.getPlayer();
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            if (!en.getValue().hiddenApplied) continue;
            Player hidden = plugin.getServer().getPlayer(en.getKey());
            if (hidden != null && hidden != joined) joined.hidePlayer(plugin, hidden);
        }
        restoreRevolverOnJoin(joined);
    }

    /** 추리 중 3초 달리기 X (71번 루나리 방식) */
    @EventHandler(ignoreCancelled = true)
    public void onSprint(PlayerToggleSprintEvent event) {
        State s = states.get(event.getPlayer().getUniqueId());
        if (event.isSprinting() && s != null && System.currentTimeMillis() < s.noSprintUntil) event.setCancelled(true);
    }

    // =========================================================================
    // 리볼버 (2026-11-30, 80번 김바상 클래식에서 옮김) — 은신이 풀리면 지급
    //   들고 있던 칸의 아이템을 잠깐 리볼버로 바꿈 (원래 아이템은 보관 + PDC). 6발을 다 쓰거나 15초가 지나면 원래대로
    //   좌클릭 = 1발 (1.25초마다, 125%, 7m 넘으면 1m 당 5% 감소 → 27m 에서 0%, 카메라 7도 반동) / 우클릭 = 난사 (남은 탄 0.1초 간격, 탄퍼짐 5%, 발당 75%)
    //   재장전 X. 이미 있으면 6발 · 15초로 다시 채움
    // =========================================================================

    /** revRange() — /rk-patch 값으로 매번 계산 */
    private static double revRange() {
        return REV_FALL_START.d() + 1 / REV_FALL_PER_M.d();
    }
    private static final double REV_KICK = 7;
    private static final float REV_SCALE = 0.26f;
    private static final org.bukkit.Particle.DustOptions REV_DUST = new org.bukkit.Particle.DustOptions(org.bukkit.Color.fromRGB(255, 225, 160), 0.7f);
    private static final org.joml.Vector3f REV_PIVOT = new org.joml.Vector3f(8f, -10f, 0f);
    private static final double REV_FORWARD = 0.35, REV_RIGHT = 0.24, REV_DOWN = 0.3, REV_MUZZLE = 0.9;

    private static final class Revolver {
        int slot;
        ItemStack saved;
        int ammo;
        long until, nextFire;
        int fanLeft;
        long fanNext;
        double atk;
        org.ratta.minecraftCookieAbility.ability.CubeModel.Instance model;
    }

    private final Map<UUID, Revolver> revolvers = new HashMap<>();
    private org.ratta.minecraftCookieAbility.ability.CubeModel revolverModel;
    private NamespacedKey revKey, revSavedKey, revSlotKey;

    private void initRevolver() {
        revolverModel = org.ratta.minecraftCookieAbility.ability.CubeModel.load(plugin, "models/cowboy_revolver.txt");
        revKey = new NamespacedKey(plugin, "detective_revolver");
        revSavedKey = new NamespacedKey(plugin, "detective_rev_saved");
        revSlotKey = new NamespacedKey(plugin, "detective_rev_slot");
    }

    private boolean isRevolverItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(revKey, PersistentDataType.BYTE);
    }

    private ItemStack revolverItem() {
        ItemStack it = new ItemStack(org.bukkit.Material.CROSSBOW);
        org.bukkit.inventory.meta.CrossbowMeta cm = (org.bukkit.inventory.meta.CrossbowMeta) it.getItemMeta();
        cm.addChargedProjectile(new ItemStack(org.bukkit.Material.ARROW));
        cm.customName(Component.text("탐정의 리볼버", NamedTextColor.GOLD).decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false));
        cm.getPersistentDataContainer().set(revKey, PersistentDataType.BYTE, (byte) 1);
        cm.setItemModel(NamespacedKey.minecraft("air"));
        it.setItemMeta(cm);
        return it;
    }

    /** 은신이 풀릴 때 지급 (이미 있으면 다시 채움) */
    private void giveRevolver(Player p) {
        if (p.isDead() || !p.isOnline()) return;
        long now = System.currentTimeMillis();
        Revolver r = revolvers.get(p.getUniqueId());
        if (r != null) {
            r.ammo = REV_AMMO.i();
            r.until = now + REV_LIFE_MS.l();
            r.fanLeft = 0;
        } else {
            r = new Revolver();
            r.slot = p.getInventory().getHeldItemSlot();
            r.atk = StatBridge.getAttackDamage(p);           // 바꾸기 전에 들고 있던 무기 기준
            ItemStack cur = p.getInventory().getItem(r.slot);
            r.saved = cur == null || cur.getType().isAir() ? null : cur.clone();
            r.ammo = REV_AMMO.i();
            r.until = now + REV_LIFE_MS.l();
            org.bukkit.persistence.PersistentDataContainer pdc = p.getPersistentDataContainer();
            if (r.saved != null) pdc.set(revSavedKey, PersistentDataType.BYTE_ARRAY, r.saved.serializeAsBytes());
            else pdc.remove(revSavedKey);
            pdc.set(revSlotKey, PersistentDataType.INTEGER, r.slot);
            p.getInventory().setItem(r.slot, revolverItem());
            revolvers.put(p.getUniqueId(), r);
        }
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 1.1f);
        p.playSound(p.getLocation(), Sound.BLOCK_CHAIN_STEP, 0.8f, 1.4f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 리볼버 없애고 원래 아이템을 그 칸에 돌려놓음 */
    private void takeRevolver(Player p, UUID id) {
        Revolver r = revolvers.remove(id);
        if (r == null) return;
        if (r.model != null) r.model.remove();
        if (p == null) return;
        org.bukkit.inventory.PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (isRevolverItem(inv.getItem(i))) inv.setItem(i, null);
        if (isRevolverItem(p.getItemOnCursor())) p.setItemOnCursor(null);
        if (r.saved != null) {
            ItemStack at = inv.getItem(r.slot);
            if (at == null || at.getType().isAir()) inv.setItem(r.slot, r.saved);
            else org.ratta.minecraftCookieAbility.ability.HotbarStash.giveOrDrop(p, r.saved);
        }
        p.getPersistentDataContainer().remove(revSavedKey);
        p.getPersistentDataContainer().remove(revSlotKey);
    }

    private boolean holdingRevolver(Player p) {
        Revolver r = revolvers.get(p.getUniqueId());
        return r != null && p.getInventory().getHeldItemSlot() == r.slot && isRevolverItem(p.getInventory().getItemInMainHand());
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        if (!holdingRevolver(player)) return false;
        Revolver r = revolvers.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (r.fanLeft > 0 || now < r.nextFire || r.ammo <= 0) return true;
        r.ammo--;
        r.nextFire = now + REV_GAP_MS.l();
        Location from = revMuzzle(player);
        org.ratta.minecraftCookieAbility.ability.Hitscan.shot(player, r.atk, from, player.getEyeLocation().getDirection().normalize(), revRange(),
                REV_FALL_START.d(), REV_FALL_PER_M.d(), REV_DMG.d(), REV_DUST, 0.5, null);
        org.ratta.minecraftCookieAbility.ability.Hitscan.revolverSound(player, from, 1.0f);
        if (player.getVehicle() == null) org.ratta.minecraftCookieAbility.ability.Hitscan.kickCamera(player, REV_KICK);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!holdingRevolver(player)) return false;
        Revolver r = revolvers.get(player.getUniqueId());
        if (manager.isFreshRightClick(player) && r.fanLeft == 0 && r.ammo > 0) {
            r.fanLeft = r.ammo;
            r.fanNext = System.currentTimeMillis();
        }
        return true;                                // 장전된 석궁이 실제로 쏘지 않게 취소
    }

    private Location revMuzzle(Player p) {
        return revHeld(p, REV_FORWARD + REV_MUZZLE);
    }

    private Location revHeld(Player p, double forward) {
        Location eye = p.getEyeLocation();
        org.joml.Quaternionf q = org.ratta.minecraftCookieAbility.ability.CubeModel.look(eye.getYaw(), eye.getPitch());
        org.joml.Vector3f off = q.transform(new org.joml.Vector3f((float) -REV_RIGHT, (float) -REV_DOWN, (float) forward));
        return eye.clone().add(off.x, off.y, off.z);
    }

    private void tickRevolvers() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Revolver> en : new HashMap<>(revolvers).entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            Revolver r = en.getValue();
            if (p == null) continue;
            if (p.isDead() || now >= r.until || (r.ammo <= 0 && r.fanLeft <= 0) || !isRevolverItem(p.getInventory().getItem(r.slot))) {
                takeRevolver(p, en.getKey());
                continue;
            }
            // 난사
            if (r.fanLeft > 0 && now + 25 >= r.fanNext) {
                if (!holdingRevolver(p)) {
                    r.fanLeft = 0;
                } else {
                    r.ammo--;
                    r.fanLeft--;
                    r.fanNext = now + FAN_GAP_MS.l();
                    r.nextFire = now + REV_GAP_MS.l();
                    Location from = revMuzzle(p);
                    org.ratta.minecraftCookieAbility.ability.Hitscan.shot(p, r.atk, from,
                            org.ratta.minecraftCookieAbility.ability.Hitscan.spread(p.getEyeLocation().getDirection().normalize(), FAN_SPREAD.d()),
                            revRange(), REV_FALL_START.d(), REV_FALL_PER_M.d(), FAN_DMG.d(), REV_DUST, 0.5, null);
                    org.ratta.minecraftCookieAbility.ability.Hitscan.revolverSound(p, from, 0.8f);
                }
            }
            // 손 앞 모델 (들고 있을 때만)
            boolean show = holdingRevolver(p) && !revolverModel.isEmpty();
            if (!show) {
                if (r.model != null) {
                    r.model.remove();
                    r.model = null;
                }
                continue;
            }
            Location eye = p.getEyeLocation();
            org.joml.Quaternionf rot = org.ratta.minecraftCookieAbility.ability.CubeModel.look(eye.getYaw(), eye.getPitch())
                    .mul(org.ratta.minecraftCookieAbility.ability.CubeModel.X_TO_Z);
            Location at = revHeld(p, REV_FORWARD);
            if (r.model == null || !r.model.isValid() || r.model.location().getWorld() != p.getWorld()) {
                if (r.model != null) r.model.remove();
                r.model = revolverModel.spawn(at, rot, REV_SCALE, REV_PIVOT, 1.5f);
            } else {
                r.model.moveTo(at);
                r.model.pose(rot, REV_SCALE, 1);
            }
        }
    }

    private Component revolverBar(Player p) {
        Revolver r = revolvers.get(p.getUniqueId());
        if (r == null) return null;
        long left = Math.max(0, r.until - System.currentTimeMillis());
        Component c = Component.text("리볼버 " + r.ammo + "/" + REV_AMMO.i() + " · " + Cool.format(left / 1000.0) + "s",
                r.ammo > 0 ? NamedTextColor.GOLD : NamedTextColor.RED);
        if (r.fanLeft > 0) c = c.append(Component.text(" 난사!", NamedTextColor.RED));
        return c;
    }

    // ----- 리볼버 아이템 보호 -----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRevDrop(org.bukkit.event.player.PlayerDropItemEvent event) {
        if (isRevolverItem(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRevClick(org.bukkit.event.inventory.InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isRevolverItem(event.getCurrentItem()) || isRevolverItem(event.getCursor())) event.setCancelled(true);
        if (event.getHotbarButton() >= 0 && isRevolverItem(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRevSwap(org.bukkit.event.player.PlayerSwapHandItemsEvent event) {
        if (isRevolverItem(event.getMainHandItem()) || isRevolverItem(event.getOffHandItem())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRevShoot(org.bukkit.event.entity.EntityShootBowEvent event) {
        if (isRevolverItem(event.getBow())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRevInteract(org.bukkit.event.player.PlayerInteractEvent event) {
        if (isRevolverItem(event.getItem())) event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    /** 죽으면 : 리볼버는 떨어뜨리지 않고, 원래 아이템을 대신 (인벤토리 유지면 돌려놓음) */
    @EventHandler(priority = EventPriority.HIGH)
    public void onRevDeath(org.bukkit.event.entity.PlayerDeathEvent event) {
        Player p = event.getEntity();
        Revolver r = revolvers.get(p.getUniqueId());
        event.getDrops().removeIf(this::isRevolverItem);
        if (r == null) return;
        if (event.getKeepInventory()) {
            takeRevolver(p, p.getUniqueId());
            return;
        }
        revolvers.remove(p.getUniqueId());
        if (r.model != null) r.model.remove();
        if (r.saved != null) event.getDrops().add(r.saved);
        for (int i = 0; i < p.getInventory().getSize(); i++) if (isRevolverItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
        p.getPersistentDataContainer().remove(revSavedKey);
        p.getPersistentDataContainer().remove(revSlotKey);
    }

    /** 서버가 꺼졌다 켜지는 등으로 남은 리볼버 → 접속 때 원래 아이템으로 */
    private void restoreRevolverOnJoin(Player p) {
        org.bukkit.persistence.PersistentDataContainer pdc = p.getPersistentDataContainer();
        boolean had = pdc.has(revSlotKey, PersistentDataType.INTEGER);
        org.bukkit.inventory.PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) if (isRevolverItem(inv.getItem(i))) inv.setItem(i, null);
        if (!had) return;
        int slot = pdc.getOrDefault(revSlotKey, PersistentDataType.INTEGER, 0);
        byte[] bytes = pdc.get(revSavedKey, PersistentDataType.BYTE_ARRAY);
        pdc.remove(revSavedKey);
        pdc.remove(revSlotKey);
        if (bytes == null) return;
        ItemStack back = ItemStack.deserializeBytes(bytes);
        ItemStack at = inv.getItem(slot);
        if (at == null || at.getType().isAir()) inv.setItem(slot, back);
        else org.ratta.minecraftCookieAbility.ability.HotbarStash.giveOrDrop(p, back);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        // 추리 대상 · 과거의 모습 본체 위치 기록 (매 틱, 2초 + 여유만 보관)
        Iterator<Map.Entry<UUID, ArrayDeque<Location>>> ti = tracks.entrySet().iterator();
        while (ti.hasNext()) {
            Map.Entry<UUID, ArrayDeque<Location>> en = ti.next();
            Entity e = plugin.getServer().getEntity(en.getKey());
            if (e == null) {
                if (!stillTracked(en.getKey())) ti.remove();
                continue;
            }
            ArrayDeque<Location> h = en.getValue();
            h.addLast(e.getLocation());
            while (h.size() > PAST_DELAY_TICKS.i() + 1) h.pollFirst();
        }
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) {
            Player p = plugin.getServer().getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (s.deducing) tickDeduce(p, s);
            if (s.chasing) tickChase(p, s);
            if (System.currentTimeMillis() < s.noSprintUntil && p.isSprinting()) p.setSprinting(false);
            refreshHide(p, s);
        }
        tickPasts();
        tickRevolvers();
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        List<Component> parts = new ArrayList<>();
        if (s != null && s.deducing) {
            parts.add(Component.text("추리 " + Cool.format(Math.max(0, (DEDUCE_TICKS.i() - s.deduceTick) / 20.0)) + "s · 대상 " + s.suspects.size(),
                    NamedTextColor.GOLD));
        } else if (manager.get(player, Cool.AB) > 0) {
            parts.add(Component.text("추리 " + Cool.format(manager.get(player, Cool.AB)) + "s", NamedTextColor.GRAY));
        }
        if (s != null && s.chasing) {
            parts.add(Component.text("추적 " + Cool.format(Math.max(0, (CHASE_TICKS.i() - s.chaseTick) / 20.0)) + "s", NamedTextColor.GOLD));
        } else if (manager.get(player, Cool.AC) > 0) {
            parts.add(Component.text("추적 " + Cool.format(manager.get(player, Cool.AC)) + "s", NamedTextColor.GRAY));
        }
        int mine = 0;
        for (Past ps : pasts) if (ps.owner.equals(player.getUniqueId())) mine++;
        if (mine > 0) parts.add(Component.text("과거의 모습 " + mine, NamedTextColor.WHITE));
        Component rev = revolverBar(player);
        if (rev != null) parts.add(0, rev);
        if (parts.isEmpty()) return null;
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component bar = parts.get(0);
        for (int i = 1; i < parts.size(); i++) bar = bar.append(sep).append(parts.get(i));
        return bar;
    }

    // =========================================================================
    // 초기화 · 퇴장
    // =========================================================================

    /** 진행 중인 것 끝내기 (쿨타임은 남김) */
    private void stopActive(UUID uuid, State s) {
        Player p = plugin.getServer().getPlayer(uuid);
        s.deducing = false;
        s.suspects.clear();
        s.noSprintUntil = 0;
        if (p != null) endChase(p, s, false);
        else if (s.decoy != null) s.decoy.remove();
        s.chasing = false;
        s.decoy = null;
        s.hideUntil = 0;
        s.revolverPending = false;
        if (p != null) refreshHide(p, s);
        takeRevolver(p, uuid);
        Iterator<Past> it = pasts.iterator();
        while (it.hasNext()) {
            Past ps = it.next();
            if (!ps.owner.equals(uuid)) continue;
            vanish(ps);
            it.remove();
        }
        tracks.keySet().removeIf(id -> !stillTracked(id));
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s != null) stopActive(uuid, s);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s != null) stopActive(uuid, s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : new HashMap<>(states).entrySet()) stopActive(en.getKey(), en.getValue());
        for (Past ps : pasts) vanish(ps);
        pasts.clear();
        for (UUID id : new ArrayList<>(revolvers.keySet())) takeRevolver(plugin.getServer().getPlayer(id), id);
    }
}
