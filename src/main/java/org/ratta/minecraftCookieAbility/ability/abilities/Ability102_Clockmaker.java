package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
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
import org.ratta.minecraftCookieAbility.ability.HealBan;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 102번 - 시계공 (Claude, 2026-12-06. 사용자 : "AI 추천 능력" 자리 — Claude 가 정한 기획)   [유틸: 앉기 + F] [공격: 우클릭 + F]
 *   [패시브] 시간 기록 : 최근 3초 동안의 내 위치 · 체력을 0.1초마다 기억
 *   [패시브] 여유 : 좌 · 우클릭을 3초 동안 안 누르면 이동 속도 +20%. 누르면 사라지고 다시 셈 (2026-12-07 사용자)
 *   [앉기 + F] 되감기 : 0.5초 동안 지나온 길을 거꾸로 따라가 3초 전 자리로 돌아감 (그동안 피해 X).
 *     도착하면 체력이 3초 전보다 낮을 때 잃은 만큼의 50% + 마법 1당 1% (최대 100%) 를 되돌림 (치유 금지면 X). 쿨타임 20초
 *   [우클릭 + F] 태엽 낙인 : 시계를 던짐 (투사체, 초속 40m · 15m, 빗나갈 수 있음 — 2026-12-06 사용자). 맞은 대상에 시계가 붙고 3초 뒤 "째깍"
 *     — 대상이 낙인 찍힌 자리로 되돌아가고 (CC 면역이면 X) 공격력 50% + 그 3초 동안 대상이 받은 피해의 100% 만큼 피해. 쿨타임 14초 (던질 때부터)
 */
public class Ability102_Clockmaker implements Ability, Listener {

    private static final TextColor COLOR = TextColor.color(0xE8C170);
    private static final Color BRASS = Color.fromRGB(0xE8C170), TEAL = Color.fromRGB(0x6FD6C8);

    // 수치 — 모두 임의로 정한 값 (Claude 기획)
    private static final int HISTORY = 30;                      // 0.1초 × 30 = 3초
    private static final int REWIND_TICKS = 10;                 // 0.5초 동안 되감음
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val IDLE_MS = Patch.ofInt(102, "passive", "idle_ms", 3000, "여유 : 3초 (사용자)");
    private static final Patch.Val IDLE_SPEED = Patch.of(102, "passive", "idle_speed", 1.2, "이동 속도 +20% (사용자)");
    private static final Patch.Val REWIND_COOLDOWN = Patch.of(102, "sit F rewind", "rewind_cooldown", 20, "REWIND_COOLDOWN");
    private static final Patch.Val HEAL_BASE = Patch.of(102, "sit F rewind", "heal_base", 0.5, "HEAL_BASE");
    private static final Patch.Val HEAL_PER_AP = Patch.of(102, "sit F rewind", "heal_per_ap", 0.01, "HEAL_PER_AP");
    private static final Patch.Val MARK_RANGE = Patch.of(102, "right F mark", "mark_range", 15, "MARK_RANGE");
    private static final Patch.Val MARK_COOLDOWN = Patch.of(102, "right F mark", "mark_cooldown", 14, "MARK_COOLDOWN");
    private static final Patch.Val MARK_TICKS = Patch.ofInt(102, "right F mark", "mark_ticks", 60, "3초");
    private static final Patch.Val MARK_RATIO = Patch.of(102, "right F mark", "mark_ratio", 0.5, "2026-12-06 사용자 : 120% + 30% → 50% + 받은 피해 100%");
    private static final Patch.Val ECHO_RATIO = Patch.of(102, "right F mark", "echo_ratio", 1.0, "2026-12-06 사용자 : 120% + 30% → 50% + 받은 피해 100%");
    private static final Patch.Val BOLT_SPEED = Patch.of(102, "right F mark", "bolt_speed", 2.0, "시계 투사체 틱당 2m (초속 40m) — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final double BOLT_HIT = 0.4;                 // 맞는 여유 — 임의로 정한 값

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, ArrayDeque<Snap>> history = new HashMap<>();
    private final Map<UUID, Rewind> rewinds = new HashMap<>();
    private final List<Mark> marks = new ArrayList<>();
    private final Map<UUID, Long> lastClick = new HashMap<>();
    private static final String SPEED_SRC = "clockmaker_idle";
    private final List<Bolt> bolts = new ArrayList<>();

    private record Snap(Location loc, double hp) {}

    private static final class Rewind {
        List<Snap> path;            // 지금 → 3초 전 순서
        int tick;
        double startHp;
    }

    private static final int BOLT_MAX_TICKS = 200;       // 안전장치 : 10초 넘게 날면 끝 — 임의로 정한 값

    private static final class Bolt {
        final WaterShot water = new WaterShot(MARK_RANGE.d());
        UUID owner;
        World world;
        Vector pos, dir;
        double atk, travelled;
        int ticks;
        ItemStack weapon;
        ItemDisplay clock;
        final java.util.Set<UUID> dodged = new java.util.HashSet<>();
    }

    private static final class Mark {
        UUID owner;
        LivingEntity target;
        Location at;
        double atk, taken, damageMult;
        ItemStack weapon;
        int left = MARK_TICKS.i();
        ItemDisplay clock;
    }

    public Ability102_Clockmaker(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        PlayerSpeed.init(plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickFast, 1L, 1L);
    }

    // ----- 여유 : 3초 동안 좌 · 우클릭 X → 이동 속도 +20% -----

    private void clicked(Player p) {
        lastClick.put(p.getUniqueId(), System.currentTimeMillis());
        if (PlayerSpeed.has(p, SPEED_SRC)) PlayerSpeed.clear(p, SPEED_SRC);
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        clicked(player);
        return false;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        clicked(player);
        return false;
    }

    private void tickIdle(Player p) {
        long last = lastClick.computeIfAbsent(p.getUniqueId(), k -> System.currentTimeMillis());
        boolean idle = System.currentTimeMillis() - last >= IDLE_MS.l();
        boolean on = PlayerSpeed.has(p, SPEED_SRC);
        if (idle && !on) {
            PlayerSpeed.set(p, SPEED_SRC, IDLE_SPEED.d(), 1, false);
            p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 0.2, 0), 6, 0.3, 0.05, 0.3, 0, new Particle.DustOptions(TEAL, 0.8f));
        } else if (!idle && on) {
            PlayerSpeed.clear(p, SPEED_SRC);
        }
    }

    @Override
    public int id() {
        return 102;
    }

    @Override
    public String name() {
        return "시계공";
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 시간 기록
    // =========================================================================

    @Override
    public void onTick(Player p, AbilityManager m) {
        tickIdle(p);
        if (rewinds.containsKey(p.getUniqueId())) return;
        ArrayDeque<Snap> h = history.computeIfAbsent(p.getUniqueId(), k -> new ArrayDeque<>());
        Location loc = p.getLocation();
        if (!h.isEmpty() && h.peekLast().loc().getWorld() != loc.getWorld()) h.clear();
        h.addLast(new Snap(loc, p.getHealth()));
        while (h.size() > HISTORY) h.removeFirst();
        if (!m.isReady(p, Cool.AB) || h.size() < 2) return;
        // 3초 전 자리에 옅은 잔상 (나에게만)
        Location ghost = h.peekFirst().loc();
        p.spawnParticle(Particle.DUST, ghost.clone().add(0, 1, 0), 2, 0.15, 0.4, 0.15, 0, new Particle.DustOptions(TEAL, 0.8f));
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) {
            rewind(p, m);
            return true;
        }
        if (AbilityUtil.isAttackCombo(m, p)) {
            mark(p, m);
            return true;
        }
        return false;
    }

    // ----- 되감기 -----

    private void rewind(Player p, AbilityManager m) {
        if (rewinds.containsKey(p.getUniqueId())) return;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return;
        }
        ArrayDeque<Snap> h = history.get(p.getUniqueId());
        if (h == null || h.size() < 2) {
            m.flashError(p, "아직 기록된 시간이 없습니다");
            return;
        }
        if (Root.isRooted(p) || p.isInsideVehicle()) {
            m.flashError(p, "지금은 되감을 수 없습니다");
            return;
        }
        m.setCooldown(p, Cool.AB, REWIND_COOLDOWN.d());
        Rewind r = new Rewind();
        r.path = new ArrayList<>(h);
        java.util.Collections.reverse(r.path);
        r.startHp = p.getHealth();
        rewinds.put(p.getUniqueId(), r);
        h.clear();
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 1f, 1.8f);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RETURN, 1f, 0.6f);
        m.showActionBar(p);
    }

    private void tickRewind(Player p, Rewind r) {
        r.tick++;
        int idx = Math.min(r.path.size() - 1, (int) Math.round((double) r.tick / REWIND_TICKS * (r.path.size() - 1)));
        Snap s = r.path.get(idx);
        Location from = p.getLocation();
        Location to = s.loc().clone();
        if (to.getWorld() != from.getWorld()) {
            rewinds.remove(p.getUniqueId());
            return;
        }
        to.setYaw(from.getYaw());           // 시야는 그대로
        to.setPitch(from.getPitch());
        // 지나간 길에 태엽 잔상
        World w = p.getWorld();
        Vector a = from.toVector().add(new Vector(0, 1, 0)), b = to.toVector().add(new Vector(0, 1, 0));
        double len = a.distance(b);
        for (double t = 0; t <= len; t += 0.4) {
            Vector v = a.clone().add(b.clone().subtract(a).multiply(len < 1e-6 ? 0 : t / len));
            w.spawnParticle(Particle.DUST, v.toLocation(w), 1, 0.15, 0.3, 0.15, 0, new Particle.DustOptions(TEAL, 1f));
        }
        w.spawnParticle(Particle.ENCHANT, to.clone().add(0, 1, 0), 6, 0.3, 0.5, 0.3, 0.5);
        p.teleport(to);
        p.setVelocity(new Vector());
        p.setFallDistance(0);
        if (r.tick < REWIND_TICKS) return;
        rewinds.remove(p.getUniqueId());
        double past = r.path.get(r.path.size() - 1).hp();
        double lost = past - p.getHealth();
        if (lost > 0 && !HealBan.isBanned(p)) {
            double frac = Math.min(1, HEAL_BASE.d() + StatBridge.getMagic(p) * HEAL_PER_AP.d());
            double max = p.getAttribute(Attribute.MAX_HEALTH).getValue();
            p.setHealth(Math.min(max, p.getHealth() + lost * frac));
        }
        w.playSound(p.getLocation(), Sound.BLOCK_BELL_RESONATE, 0.8f, 1.6f);
        w.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 1, 0), 15, 0.4, 0.6, 0.4, 0.05);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 되감는 0.5초 동안 피해 X */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRewindDamage(EntityDamageEvent event) {
        if (!rewinds.containsKey(event.getEntity().getUniqueId())) return;
        if (event.getCause() == EntityDamageEvent.DamageCause.KILL || event.getCause() == EntityDamageEvent.DamageCause.VOID) return;
        event.setCancelled(true);
    }

    // ----- 태엽 낙인 -----

    private void mark(Player p, AbilityManager m) {
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);
            return;
        }
        m.setCooldown(p, Cool.AC, MARK_COOLDOWN.d());
        Bolt b = new Bolt();
        b.owner = p.getUniqueId();
        b.world = p.getWorld();
        b.dir = p.getEyeLocation().getDirection().normalize();
        b.pos = p.getEyeLocation().toVector().add(b.dir.clone().multiply(0.5));
        b.atk = StatBridge.getAttackDamage(p);
        b.weapon = AbilityUtil.mainHand(p).clone();
        b.clock = b.world.spawn(b.pos.toLocation(b.world), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.CLOCK));
            d.setPersistent(false);
            d.setBillboard(Display.Billboard.CENTER);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(0.6f), new Quaternionf()));
        });
        bolts.add(b);
        b.world.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.8f);
        b.world.playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 0.8f, 0.8f);
        p.swingMainHand();
    }

    /** 날아가는 시계 (투사체). 다 됐으면 true (맞으면 시계는 낙인으로 넘어감) */
    private boolean tickBolt(Bolt b) {
        Player p = Bukkit.getPlayer(b.owner);
        if (p == null) {
            b.clock.remove();
            return true;
        }
        // 2026-12-13 : 남은 거리가 아주 작으면 (소수점 오차) 좌표가 안 바뀌어 travelled 가 안 늘고 영원히 날아가는 상태가 됨
        //   → 시계 디스플레이가 사거리 끝에서 가끔 안 사라지던 원인. 남은 거리 5cm 아래 · 안전 시간이 지나면 끝
        double step = Math.min(BOLT_SPEED.d() * b.water.speed(), MARK_RANGE.d() - b.travelled);
        if (step <= 0.05 || ++b.ticks > BOLT_MAX_TICKS) {
            miss(b);
            return true;
        }
        boolean wallHit = false;
        RayTraceResult wall = b.world.rayTraceBlocks(b.pos.toLocation(b.world), b.dir, step, FluidCollisionMode.NEVER, true);
        if (wall != null) {
            step = wall.getHitPosition().distance(b.pos);
            wallHit = true;
        }
        Vector a = b.pos.clone(), end = b.pos.clone().add(b.dir.clone().multiply(step));
        if (!b.water.advance(b.world, a, end) && (b.water.range() < MARK_RANGE.d() || b.water.speed() < WaterShot.MIN_SPEED)) {
            b.pos = end;
            miss(b);
            return true;
        }
        LivingEntity best = null;
        double bestD = Double.MAX_VALUE;
        for (Entity en : b.world.getNearbyEntities(org.bukkit.util.BoundingBox.of(a, end).expand(BOLT_HIT + 1))) {
            if (!(en instanceof LivingEntity le) || !AbilityUtil.canHit(p, le) || b.dodged.contains(le.getUniqueId())) continue;
            if (AbilityUtil.distanceToSegment(a, end, le) > BOLT_HIT) continue;
            double d = le.getLocation().toVector().distanceSquared(a);
            if (d < bestD) {
                bestD = d;
                best = le;
            }
        }
        if (best != null) {
            AbilityUtil.ProjectileResult res = AbilityUtil.projectileHit(best, a, p);
            if (res == AbilityUtil.ProjectileResult.DODGED) {
                b.dodged.add(best.getUniqueId());
            } else if (res == AbilityUtil.ProjectileResult.BLOCKED) {
                miss(b);
                return true;
            } else {
                attach(p, b, best);
                return true;
            }
        }
        double seg = end.distance(a);
        for (double s = 0; s < seg; s += 0.5) b.world.spawnParticle(Particle.DUST, a.clone().add(b.dir.clone().multiply(s)).toLocation(b.world), 1, 0, 0, 0, 0, new Particle.DustOptions(BRASS, 0.8f));
        b.pos = end;
        b.travelled += seg;
        if (b.clock.isValid()) b.clock.teleport(b.pos.toLocation(b.world));
        if (wallHit) {
            miss(b);
            return true;
        }
        return false;
    }

    /** 빗나감 : 시계가 작은 소리와 함께 사라짐 */
    private static void miss(Bolt b) {
        b.world.playSound(b.pos.toLocation(b.world), Sound.BLOCK_NOTE_BLOCK_HAT, 0.6f, 0.9f);
        b.world.spawnParticle(Particle.DUST, b.pos.toLocation(b.world), 6, 0.15, 0.15, 0.15, 0, new Particle.DustOptions(BRASS, 0.8f));
        b.clock.remove();
    }

    /** 맞음 : 대상에게 낙인 (이미 내 낙인이 있으면 새로 시작) */
    private void attach(Player p, Bolt b, LivingEntity le) {
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark old = it.next();
            if (old.target == le && old.owner.equals(b.owner)) {
                old.clock.remove();
                it.remove();
            }
        }
        Mark k = new Mark();
        k.owner = b.owner;
        k.target = le;
        k.at = le.getLocation();
        k.atk = b.atk;
        k.damageMult = b.water.damage();
        k.weapon = b.weapon;
        k.clock = b.clock;
        if (k.clock.isValid()) k.clock.teleport(clockSpot(le));
        marks.add(k);
        le.getWorld().playSound(le.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1.8f);
        le.getWorld().playSound(le.getLocation(), Sound.ITEM_LODESTONE_COMPASS_LOCK, 0.8f, 1.6f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private static Location clockSpot(LivingEntity e) {
        return e.getLocation().add(0, e.getHeight() + 0.5, 0);
    }

    /** 낙인 찍힌 동안 대상이 받은 피해를 모음 */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMarkedDamage(EntityDamageEvent event) {
        for (Mark k : marks) if (k.target == event.getEntity()) k.taken += event.getFinalDamage();
    }

    /** 다 됐으면 true */
    private boolean tickMark(Mark k) {
        LivingEntity t = k.target;
        Player p = Bukkit.getPlayer(k.owner);
        if (p == null || !t.isValid() || t.isDead() || t.getWorld() != k.at.getWorld()) return true;
        k.left--;
        if (k.clock.isValid()) k.clock.teleport(clockSpot(t));
        if (k.left % 20 == 0 && k.left > 0) t.getWorld().playSound(t.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.4f + (60 - k.left) / 100f);
        if (k.left % 4 == 0) AbilityUtil.ring(k.at.clone().add(0, 0.1, 0), 0.6, new Particle.DustOptions(BRASS, 0.8f), 12);
        if (k.left > 0) return false;
        // 째깍 — 되돌리고 피해
        World w = t.getWorld();
        Location from = t.getLocation();
        if (!AbilityUtil.isCcImmune(t) && !Cc.blocked(t, Cc.Type.TELEPORT)) {
            Location to = k.at.clone();
            to.setYaw(from.getYaw());
            to.setPitch(from.getPitch());
            Vector a = from.toVector().add(new Vector(0, 1, 0)), b = to.toVector().add(new Vector(0, 1, 0));
            double len = a.distance(b);
            for (double s = 0; s <= len; s += 0.4) w.spawnParticle(Particle.DUST, a.clone().add(b.clone().subtract(a).multiply(len < 1e-6 ? 0 : s / len)).toLocation(w), 1, 0.1, 0.2, 0.1, 0, new Particle.DustOptions(BRASS, 1f));
            t.teleport(to);
            t.setVelocity(new Vector());
        }
        t.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(t, (k.atk * MARK_RATIO.d() + k.taken * ECHO_RATIO.d()) * k.damageMult, p, k.weapon);
        w.playSound(t.getLocation(), Sound.BLOCK_BELL_USE, 1f, 1.4f);
        w.playSound(t.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.4f, 2f);
        w.spawnParticle(Particle.END_ROD, t.getLocation().add(0, t.getHeight() / 2, 0), 12, 0.3, 0.5, 0.3, 0.08);
        return true;
    }

    // =========================================================================
    // 시간
    // =========================================================================

    private void tickFast() {
        for (UUID id : new ArrayList<>(rewinds.keySet())) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !owns(p) || p.isDead()) {
                rewinds.remove(id);
                continue;
            }
            tickRewind(p, rewinds.get(id));
        }
        bolts.removeIf(this::tickBolt);
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark k = it.next();
            if (tickMark(k)) {
                k.clock.remove();
                it.remove();
            }
        }
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        List<Component> parts = new ArrayList<>();
        if (rewinds.containsKey(p.getUniqueId())) parts.add(Component.text("되감는 중", COLOR));
        for (Mark k : marks) {
            if (k.owner.equals(p.getUniqueId())) {
                parts.add(Component.text(String.format("낙인 %.1fs", k.left / 20.0), COLOR));
                break;
            }
        }
        double ab = m.get(p, Cool.AB), ac = m.get(p, Cool.AC);
        if (ab > 0) parts.add(Component.text("되감기 " + Cool.format(ab) + "s", NamedTextColor.GRAY));
        if (ac > 0) parts.add(Component.text("낙인 쿨 " + Cool.format(ac) + "s", NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component bar = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) bar = bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            bar = bar.append(parts.get(i));
        }
        return bar;
    }

    @Override
    public void clear(UUID uuid) {
        onQuit(uuid);
        history.remove(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        rewinds.remove(uuid);
        lastClick.remove(uuid);
        Player gone = Bukkit.getPlayer(uuid);
        if (gone != null) PlayerSpeed.clear(gone, SPEED_SRC);
        history.remove(uuid);
        bolts.removeIf(b -> {
            if (!b.owner.equals(uuid)) return false;
            b.clock.remove();
            return true;
        });                                   // 다시 들어왔을 때 나가기 전 자리로 되감지 않게
        for (Iterator<Mark> it = marks.iterator(); it.hasNext(); ) {
            Mark k = it.next();
            if (k.owner.equals(uuid)) {
                k.clock.remove();
                it.remove();
            }
        }
    }
}
