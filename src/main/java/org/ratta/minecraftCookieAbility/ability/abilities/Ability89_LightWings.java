package org.ratta.minecraftCookieAbility.ability.abilities;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WingFlight;
import org.ratta.minecraftCookieAbility.ability.Wings;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 89번 - 빛의 날개 (Claude, 2026-12-02)
 *   [앉기 + F] 빛의 날개 꺼내기 · 넣기, 비행 · 활공 · 배고픔 = 공통 규칙 (WingFlight)
 *   [날개를 꺼낸 채 무기 들고 우클릭] 돌진 : 삼지창 급류처럼 돌며 바라보는 방향으로 10m + 마법 4당 1m. 배고픔 카운트 +7초, 사용 간격 2초 (표시 X)
 *     엔티티 · 벽 · 바닥에 부딪히면 온 거리의 1.2배만큼 뒤로 튕겨 나오고 그 자리에 빛기둥 (55번 심판 모양, 움직이지 않음) : 0.65초 선딜 (검보다 느린 무기는 더 느림)
 *     빛기둥 = 반지름 1.5m 원, 높이 전체, 공격력 200% (대상당 한 번) + 발광 10초. 아무것도 안 부딪히면 빛기둥 X
 */
public class Ability89_LightWings extends WingFlight {

    private static final double DASH = 10, AP_PER_METER = 4;
    private static final double DASH_SPEED = 1.2;                // 블록/틱 — 임의로 정한 값
    private static final double HUNGER_SECONDS = 7;
    private static final long DELAY_MS = 2000;
    private static final double BOUNCE = 1.2;                    // 부딪힐 때까지 간 거리의 1.2배만큼 되튕김
    private static final double BOUNCE_MIN = 1, BOUNCE_SPEED = 0.7;     // 최소 1m, 평균 초속 14m — 임의로 정한 값
    private static final int WATCH_TICKS = 8;                    // 다 간 뒤 늦게 도착하는 움직임을 보는 시간
    private static final int PILLAR_DELAY = 13;                  // 0.65초
    private static final int PILLAR_TICKS = 14, FADE = 6;        // 빛기둥 유지 — 임의로 정한 값
    private static final int SOUND_LEAD = 6;                     // 심판과 같이 소리 0.3초 뒤 기둥
    private static final double RADIUS = 1.5, RATIO = 2.0, HEIGHT = 256;
    private static final int GLOW_TICKS = 200;
    private static final Particle.DustOptions GOLD = new Particle.DustOptions(Color.fromRGB(0xFFD84A), 1.2f);

    private static final class Dash {
        Vector dir;
        double left;                 // 아직 속도를 안 준 거리
        double total;
        Vector start;
        int watch;
        Vector bounce;               // 튕겨 나오는 방향 (null = 돌진 중)
        double bounceDist;
        int bounceTicks, tick;
        ItemStack weapon;            // 쓸 때 들고 있던 무기 (시리즈 효과)
    }

    private static final class Pillar {
        UUID owner;
        World world;
        Vector base;
        double damage;
        ItemStack weapon;
        int wait, age;
        Ability55_Judge.BeamFx fx;
        final Set<UUID> hit = new HashSet<>();
    }

    private final Map<UUID, Dash> dashes = new HashMap<>();
    private final Map<UUID, Long> nextDash = new HashMap<>();
    private final List<Pillar> pillars = new ArrayList<>();

    public Ability89_LightWings(MinecraftCookieAbility plugin) {
        super(plugin, Wings.LIGHT, Sound.ITEM_ARMOR_EQUIP_ELYTRA, 0xFFE48A, "돌진");
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : new ArrayList<>(dashes.keySet())) {
                Player p = Bukkit.getPlayer(id);
                if (p == null || p.isDead() || !worn(id)) dashes.remove(id);
                else tickDash(p, dashes.get(id));
            }
            tickPillars();
        }, 1L, 1L);
    }

    @Override
    public int id() {
        return 89;
    }

    @Override
    public String name() {
        return "빛의 날개";
    }

    @Override
    protected boolean moving(Player p) {
        return dashes.containsKey(p.getUniqueId());
    }

    // ----- 돌진 -----

    @Override
    public boolean onRightClick(Player p, AbilityManager manager) {
        if (!worn(p.getUniqueId()) || !weapon(AbilityUtil.mainHand(p))) return false;
        long now = System.currentTimeMillis();
        if (now < nextDash.getOrDefault(p.getUniqueId(), 0L) || Root.isDisarmed(p) || Root.isRooted(p) || !airborne(p) || p.isInsideVehicle()) return true;
        nextDash.put(p.getUniqueId(), now + DELAY_MS);
        stopBoost(p);
        addHunger(p, HUNGER_SECONDS);
        Dash d = new Dash();
        d.dir = p.getEyeLocation().getDirection().normalize();
        d.left = DASH + Math.floor(StatBridge.getMagic(p) / AP_PER_METER);
        d.total = d.left;
        d.start = p.getLocation().toVector();
        d.weapon = AbilityUtil.mainHand(p).clone();
        dashes.put(p.getUniqueId(), d);
        // 회전 모습만 씀 (피해 0). 거리 · 충돌은 tickDash
        p.startRiptideAttack((int) Math.ceil(d.left / DASH_SPEED) + 1, 0f, new ItemStack(Material.TRIDENT));
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 0.9f, 1.3f);
        return true;
    }

    private void tickDash(Player p, Dash d) {
        if (Root.isRooted(p) || p.isInsideVehicle()) {
            end(p);
            return;
        }
        if (d.bounce != null) {
            tickBounce(p, d);
            return;
        }
        // 실제로 간 거리 (서버가 보는 위치는 핑만큼 늦음 → 남은 거리는 명령한 거리가 아니라 이걸로)
        double gone = p.getLocation().toVector().subtract(d.start).dot(d.dir), rest = d.total - gone;
        double step = Math.min(DASH_SPEED, rest);
        World w = p.getWorld();
        BoundingBox body = p.getBoundingBox();
        for (double t = 0.15; t < step + 0.15; t += 0.15) {        // 앞으로 갈 길. 비스듬히 부딪혀 미끄러지는 중에도 걸림
            double at = Math.min(t, step);
            Vector off = d.dir.clone().multiply(at);
            LivingEntity target = touched(p, body.clone().shift(off).expand(0.2));
            if (target != null) {
                crash(p, d, target.getLocation().toVector(), gone + at);
                return;
            }
            if (!AbilityUtil.canFit(w, body, off)) {
                crash(p, d, wallPoint(w, body, off, d.dir), gone + at);
                return;
            }
        }
        if (d.left > 0.01) {
            double v = Math.min(DASH_SPEED, d.left);
            d.left -= v;
            p.setVelocity(d.dir.clone().multiply(v));
            w.spawnParticle(Particle.DUST, p.getLocation().add(0, 0.5, 0), 8, 0.4, 0.4, 0.4, 0, GOLD);
            w.spawnParticle(Particle.END_ROD, p.getLocation().add(0, 0.5, 0), 2, 0.3, 0.3, 0.3, 0.01);
            return;
        }
        if (d.watch++ == 0) {                                      // 다 감 : 멈추고, 늦게 오는 움직임을 조금 더 봄
            stopSpin(p);
            p.setVelocity(d.dir.clone().multiply(0.15));
        }
        if (rest < 0.2 || d.watch > WATCH_TICKS) end(p);
    }

    /** 온 길로 되튕김 : 처음이 빠르고 점점 느려짐. 뒤가 막히면 끝 */
    private void tickBounce(Player p, Dash d) {
        int n = d.bounceTicks;
        if (d.tick >= n) {
            end(p);
            p.setVelocity(d.bounce.clone().multiply(0.05));
            return;
        }
        Vector v = d.bounce.clone().multiply(d.bounceDist * 2 * (n - d.tick - 0.5) / ((double) n * n));
        d.tick++;
        if (d.tick > 3 && !AbilityUtil.canFit(p.getWorld(), p.getBoundingBox(), v)) {
            end(p);
            p.setVelocity(new Vector());
            return;
        }
        p.setVelocity(v);
    }

    private static LivingEntity touched(Player p, BoundingBox box) {
        for (var e : p.getWorld().getNearbyEntities(box)) {
            if (!(e instanceof LivingEntity le) || le == p || le.isDead() || le instanceof ArmorStand || le instanceof Mannequin) continue;
            if (le instanceof Player o && (o.getGameMode() == GameMode.SPECTATOR || o.getGameMode() == GameMode.CREATIVE)) continue;
            return le;
        }
        return null;
    }

    /** 부딪힌 블록 면에서 조금 앞. 비스듬해서 시선 앞에 면이 없으면 부딪힌 순간의 몸 자리 */
    private static Vector wallPoint(World w, BoundingBox body, Vector off, Vector dir) {
        Vector center = body.getCenter();
        RayTraceResult r = w.rayTraceBlocks(center.toLocation(w), dir, off.length() + 0.6, FluidCollisionMode.NEVER, true);
        if (r == null || r.getHitBlockFace() == null) return center.add(off).subtract(dir.clone().multiply(0.15));
        return r.getHitPosition().add(r.getHitBlockFace().getDirection().multiply(0.1));
    }

    private static void stopSpin(Player p) {
        if (p.isRiptiding()) p.startRiptideAttack(1, 0f, new ItemStack(Material.TRIDENT));      // 회전을 바로 끝냄
    }

    private void end(Player p) {
        dashes.remove(p.getUniqueId());
        stopSpin(p);
    }

    /** gone = 부딪힐 때까지 간 거리 */
    private void crash(Player p, Dash d, Vector at, double gone) {
        stopSpin(p);
        d.bounce = d.dir.clone().multiply(-1);
        d.bounceDist = Math.max(BOUNCE_MIN, Math.min(gone, d.total) * BOUNCE);
        d.bounceTicks = Math.max(6, (int) Math.ceil(d.bounceDist / BOUNCE_SPEED));
        tickBounce(p, d);
        World w = p.getWorld();
        w.playSound(at.toLocation(w), Sound.ITEM_TRIDENT_HIT_GROUND, 1f, 0.8f);
        w.spawnParticle(Particle.END_ROD, at.toLocation(w), 20, 0.2, 0.2, 0.2, 0.12);

        Pillar b = new Pillar();
        b.owner = p.getUniqueId();
        b.world = w;
        double floor = Ability55_Judge.surfaceBelow(w, at.getX(), at.getY() + 0.05, at.getZ());
        b.base = at.clone();
        if (!Double.isNaN(floor)) b.base.setY(Math.min(floor, at.getY() + 1));
        b.weapon = d.weapon;
        b.damage = StatBridge.getAttackDamage(p) * RATIO;
        b.wait = (int) Math.round(PILLAR_DELAY * Math.max(1, AbilityUtil.attackIntervalMult(p)));
        pillars.add(b);
    }

    // ----- 빛기둥 -----

    private void tickPillars() {
        for (Iterator<Pillar> it = pillars.iterator(); it.hasNext(); ) {
            Pillar b = it.next();
            Location base = b.base.toLocation(b.world);
            if (b.wait > 0) {
                if (b.wait == SOUND_LEAD) b.world.playSound(base, Ability55_Judge.SND_USE, SoundCategory.PLAYERS, 1.25f, 1.0f);
                if (b.wait % 2 == 0) {                             // 선딜 : 범위 원 + 가는 빛줄기
                    AbilityUtil.ring(base.clone().add(0, 0.15, 0), RADIUS, GOLD, 24);
                    for (double y = 0; y < 12; y += 0.5) b.world.spawnParticle(Particle.DUST, base.getX(), base.getY() + y, base.getZ(), 1, 0, 0, 0, 0, GOLD, true);
                }
                if (--b.wait == 0) b.fx = new Ability55_Judge.BeamFx(b.world, b.base, RADIUS, false);
                continue;
            }
            b.age++;
            if (b.age == 1) b.fx.grow();
            if (b.age <= PILLAR_TICKS) {
                Ability55_Judge.drawBeam(b.world, b.base, RADIUS, false);
                damage(b);
            }
            if (b.age == PILLAR_TICKS) b.fx.fade();
            if (b.age > PILLAR_TICKS + FADE) {
                b.fx.remove();
                it.remove();
            }
        }
    }

    private static void damage(Pillar b) {
        Player src = Bukkit.getPlayer(b.owner);
        if (src == null) return;
        Location c = b.base.toLocation(b.world).add(0, HEIGHT / 2 - 1, 0);
        for (LivingEntity e : b.world.getNearbyLivingEntities(c, RADIUS + 2, HEIGHT / 2, RADIUS + 2)) {
            if (e == src || e.isDead() || e instanceof Mannequin || e instanceof ArmorStand || b.hit.contains(e.getUniqueId())) continue;
            if (Ability55_Judge.horizontalDistance(b.base, b.base, e.getBoundingBox()) > RADIUS) continue;
            b.hit.add(e.getUniqueId());
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, b.damage, src, b.weapon);
            e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, GLOW_TICKS, 0, false, false, true));
            b.world.spawnParticle(Particle.END_ROD, e.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.05);
            src.playSound(src, Sound.ENTITY_ARROW_HIT_PLAYER, SoundCategory.PLAYERS, 1.0f, 1.0f);
        }
    }

    // ----- 정리 -----

    @Override
    public void onQuit(UUID uuid) {
        dashes.remove(uuid);
        super.onQuit(uuid);
    }

    @Override
    public void clear(UUID uuid) {
        super.clear(uuid);
        nextDash.remove(uuid);
    }

    @Override
    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Pillar b : pillars) if (b.fx != null) b.fx.remove();
        pillars.clear();
        super.onDisable(event);
    }
}
