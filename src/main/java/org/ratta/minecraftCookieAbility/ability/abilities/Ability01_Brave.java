package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Unstoppable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * 1번 - 고유능력 : 난 용감하다!
 *
 * [앉기 + F] 주변 15m(+마법 5당 1m) 내 엔티티를 도발하고 나약함 3초(+마법 10당 1초). 이후 8초 안에 한 번 돌진 가능.
 *            → cool_ab = 15초, cool_ac = 8초
 * [F (돌진 가능 시간 중)] 바라보는 수평 방향으로 돌진. 경로상의 엔티티에게 공격력 150% 피해,
 *            실제로 들어간 피해량의 30% 만큼 자가 회복 (소수 첫째 자리까지 반올림)
 *            돌진 거리 = 6m + 마법 1.5당 1m
 *            → cool_ac = 0, cool_ab = 15초 (다시 처음부터)
 *
 * 공통 조건: 주로 쓰는 손에 아이템을 들고 있어야 함
 */
public class Ability01_Brave implements Ability {

    // ===== 수치 설정 (여기만 바꾸면 밸런스 조절 가능) =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(1, "sit F", "cooldown", 15.0, "도발 쿨타임 (cool_ab)");
    private static final Patch.Val TAUNT_RADIUS = Patch.of(1, "sit F", "taunt_radius", 15.0, "도발 범위 (m) + 마법 5당 1m");
    private static final Patch.Val TAUNT_MAGIC_PER_M = Patch.of(1, "sit F", "taunt_magic_per_m", 5.0, "TAUNT_MAGIC_PER_M");
    private static final Patch.Val WEAKNESS_TICKS = Patch.ofInt(1, "sit F", "weakness_ticks", 3 * 20, "나약함 지속 (3초) + 마법 10당 1초");
    private static final Patch.Val WEAKNESS_MAGIC_PER_SEC = Patch.of(1, "sit F", "weakness_magic_per_sec", 10.0, "WEAKNESS_MAGIC_PER_SEC");
    private static final Patch.Val DASH_WINDOW = Patch.of(1, "sit F", "dash_window", 8.0, "돌진 재시전 가능 시간 (cool_ac)");
    private static final Patch.Val DASH_BASE = Patch.of(1, "F dash", "dash_base", 6.0, "기본 돌진 거리 (m)");
    private static final Patch.Val MAGIC_PER_METER = Patch.of(1, "F dash", "magic_per_meter", 1.5, "마법 1.5당 돌진 거리 +1m");
    private static final Patch.Val DASH_DAMAGE_RATIO = Patch.of(1, "F dash", "dash_damage_ratio", 1.5, "돌진 피해 = 공격력 × 150%");
    private static final Patch.Val HEAL_RATIO = Patch.of(1, "F dash", "heal_ratio", 0.30, "돌진으로 들어간 피해량의 30% 만큼 자가 회복");
    private static final Patch.Val CANDY_RATIO = Patch.of(1, "addon", "candy_ratio", 0.25, "막대사탕 : 대시로 지나간 한 명 피해 = 공격력 × 25%");
    private static final Patch.Val DALGONA_TICKS = Patch.ofInt(1, "addon", "dalgona_ticks", 5 * 20, "달고나 : 도발한 대상 발광 5초");
    private static final Patch.Val MATCHA_COUNT = Patch.ofInt(1, "addon", "matcha_count_ticks", 20, "말차 : 회복량을 세는 시간 1초");
    private static final Patch.Val MATCHA_RATIO = Patch.of(1, "addon", "matcha_ratio", 0.5, "말차 : 센 회복량의 50% 추가 회복");
    private static final Patch.Val MATCHA_COOL = Patch.of(1, "addon", "matcha_cooldown", 20.0, "말차 : 다시 발동하기까지 (초)");
    private static final Patch.Val SODA_HEIGHT = Patch.of(1, "addon", "soda_height", 9.0, "소다 : 돌진에 맞은 대상을 띄우는 높이 (m)");
    private static final Patch.Val HOTSAUCE_TICKS = Patch.ofInt(1, "addon", "hotsauce_ticks", 2 * 20, "핫소스 : 돌진에 맞은 대상 점화 2초");
    // ===== 여기까지 =====
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int CANDY = 0, DALGONA = 1, MATCHA = 2, COFFEE = 3, SODA = 4, HOTSAUCE = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("막대사탕", Material.PINK_DYE, "공용 대시로 지나간 길의 한 명에게", "공격력의 25% 피해를 준다."),
            AddOn.of("달고나", Material.HONEYCOMB, "도발에 걸린 대상이 5초 동안 발광한다."),
            AddOn.of("말차", Material.GREEN_DYE, "회복이 시작되면 1초 동안 회복량을 세고,", "그 50% 만큼 더 회복한다. (20초마다 한 번)"),
            AddOn.of("커피", Material.COCOA_BEANS, "돌진을 쓸 수 있게 되면", "쓰기 전까지 저지불가 상태가 된다.", "저지불가 : 모든 CC 기와 디버프를 무시"),
            AddOn.of("소다", Material.HEART_OF_THE_SEA, "돌진으로 피해를 준 대상을 위로 9m 띄운다."),
            AddOn.of("핫소스", Material.BLAZE_POWDER, "돌진으로 피해를 준 대상을 2초 점화시킨다."));
    private static final String COFFEE_SOURCE = "brave_coffee";
    private static final double RECAST_LOCK = 0.5;        // 도발 직후 이 시간 동안은 돌진 불가 (F 연타로 바로 나가는 것 방지)
    private static final int DASH_TICKS = 6;              // 돌진에 걸리는 시간 (6틱 = 0.3초)
    private static final double DASH_HIT_EXPAND = 0.4;    // 돌진 판정 여유 폭 (m)

    private final MinecraftCookieAbility plugin;

    public Ability01_Brave(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getScheduler().runTaskTimer(plugin, this::tickMatcha, 1L, 1L);
    }

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return AddOns.on(p, 1, addOn);
    }

    @Override
    public int id() {
        return 1;
    }

    @Override
    public String name() {
        return "난 용감하다!";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (player.getInventory().getItemInMainHand().getType().isAir()) return false;

        // 돌진 가능 시간 중이면 F 는 돌진 전용 (앉기 여부 상관없음)
        double ac = manager.get(player, Cool.AC);
        if (ac > 0) {
            if (ac <= DASH_WINDOW.d() - RECAST_LOCK) {
                Unstoppable.release(player, COFFEE_SOURCE);
                dash(player);
                manager.set(player, Cool.AC, 0);
                manager.setCooldown(player, Cool.AB, COOLDOWN.d());
            }
            return true;
        }

        // 그 외에는 앉은 상태 + F 일 때만 도발
        if (!player.isSneaking()) return false;      // 그냥 F → 원래대로 손 바꾸기
        if (!manager.isReady(player, Cool.AB)) return true; // 쿨타임 중: 손 바꾸기만 막음

        taunt(player);
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        manager.set(player, Cool.AC, DASH_WINDOW.d());
        if (on(player, COFFEE)) Unstoppable.apply(player, COFFEE_SOURCE, Math.round(DASH_WINDOW.d() * 1000));
        return true;
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        double ac = manager.get(player, Cool.AC);
        if (ac > 0) {
            return Component.text((Unstoppable.is(player) ? "저지불가 · " : "") + "돌진 " + (int) DASH_WINDOW.d() + "초내 시전 : " + Cool.format(ac) + "s", NamedTextColor.GOLD);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab > 0) {
            return Component.text("도발 쿨타임 : " + Cool.format(ab) + "s", NamedTextColor.GRAY);
        }
        return null; // 쿨타임이 다 돌면 아무것도 띄우지 않음
    }

    // =========================================================================
    // 도발
    // =========================================================================

    private void taunt(Player player) {
        Location center = player.getLocation();
        double magic = StatBridge.getMagic(player);
        double radius = (TAUNT_RADIUS.d() + Math.floor(magic / TAUNT_MAGIC_PER_M.d()))
                * Math.pow(AbilityUtil.ENCH_STEP, AbilityUtil.mainHand(player).getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BANE_OF_ARTHROPODS));   // 살충 단계마다 ×1.1 (2026-12-19)
        int weaknessTicks = WEAKNESS_TICKS.i() + (int) Math.floor(magic / WEAKNESS_MAGIC_PER_SEC.d()) * 20;
        double radiusSq = radius * radius;
        boolean glow = on(player, DALGONA);

        for (LivingEntity entity : player.getWorld().getNearbyLivingEntities(center, radius)) {
            if (!AbilityUtil.canHit(player, entity)) continue;
            if (entity.getLocation().distanceSquared(center) > radiusSq) continue; // 정사각형 범위 → 원형 범위

            entity.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, weaknessTicks, 0));
            if (entity instanceof Mob mob && !Cc.blocked(entity, Cc.Type.TAUNT)) {
                mob.setTarget(player); // 몹이 나를 노리게 함
            }
            if (glow) entity.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, DALGONA_TICKS.i(), 0));
        }

        player.getWorld().playSound(center, Sound.ENTITY_RAVAGER_ROAR, 1.0f, 1.2f);
    }

    // =========================================================================
    // 돌진
    // =========================================================================

    private void dash(Player player) {
        double distance = DASH_BASE.d() + StatBridge.getMagic(player) / MAGIC_PER_METER.d();
        double damage = StatBridge.getAttackDamage(player) * DASH_DAMAGE_RATIO.d();

        // 바라보는 방향의 수평 성분 (위·아래를 봐도 수평으로만 이동)
        double yaw = Math.toRadians(player.getLocation().getYaw());
        Vector direction = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        double stepPerTick = distance / DASH_TICKS;

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.0f, 0.8f);

        new BukkitRunnable() {
            private final Set<UUID> hit = new HashSet<>();
            private double moved = 0;
            private int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || ticks++ >= DASH_TICKS || moved >= distance) {
                    cancel();
                    return;
                }

                Location from = player.getLocation();
                BoundingBox body = player.getBoundingBox();
                Location to = from.clone();
                double want = Math.min(stepPerTick, distance - moved);
                double advanced = 0;
                boolean blocked = false;

                // 0.5m 씩 나눠서 벽에 막히는지 확인
                while (advanced < want - 1e-6) {
                    double step = Math.min(0.5, want - advanced);
                    Location next = to.clone().add(direction.clone().multiply(step));
                    Vector offset = next.toVector().subtract(from.toVector());
                    if (!canFit(from.getWorld(), body, offset)) {
                        blocked = true;
                        break;
                    }
                    to = next;
                    advanced += step;
                }

                if (advanced > 0) {
                    double dealt = hitAlongPath(player, from, to, damage, hit);
                    if (dealt > 0) heal(player, dealt * HEAL_RATIO.d());
                    to.setYaw(player.getLocation().getYaw());
                    to.setPitch(player.getLocation().getPitch());
                    player.teleport(to);
                    player.setFallDistance(0);
                    moved += advanced;
                }

                if (blocked) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** 몸 충돌 상자를 offset 만큼 옮겼을 때 블록에 끼지 않는지 (반 블록·카펫 위에서도 정확) */
    private boolean canFit(World world, BoundingBox body, Vector offset) {
        BoundingBox moved = body.clone().shift(offset).expand(-0.01); // 바닥에 닿아 있는 건 충돌로 치지 않도록 살짝 줄임
        return !world.hasCollisionsIn(moved);
    }

    /**
     * from → to 이동 경로에 걸친 엔티티에게 피해 (돌진 1회에 같은 대상은 한 번만)
     * @return 실제로 들어간 피해량 합계 (방어력·치명타 등이 반영된 체력 감소량)
     */
    private double hitAlongPath(Player player, Location from, Location to, double damage, Set<UUID> hit) {
        Vector delta = to.toVector().subtract(from.toVector());
        BoundingBox start = player.getBoundingBox();
        BoundingBox path = start.clone().union(start.clone().shift(delta)).expand(DASH_HIT_EXPAND);

        double dealt = 0;
        for (var entity : player.getWorld().getNearbyEntities(path)) {
            if (!(entity instanceof LivingEntity target) || !AbilityUtil.canHit(player, entity)) continue;
            if (!hit.add(target.getUniqueId())) continue;

            double before = target.getHealth() + target.getAbsorptionAmount();
            try (var look = DamageLook.special(player)) {
                target.damage(damage, player);
            }
            AbilityUtil.wear(player, null);
            double after = target.isDead() ? 0 : target.getHealth() + target.getAbsorptionAmount();
            dealt += Math.max(0, before - after);
            if (before - after > 0.001 && !target.isDead()) {
                if (on(player, HOTSAUCE)) target.setFireTicks(Math.max(target.getFireTicks(), HOTSAUCE_TICKS.i()));
                if (on(player, SODA)) Cc.push(target, Cc.Type.LAUNCH, new Vector(0, riseSpeed(target, SODA_HEIGHT.d()), 0));
            }

            player.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 1.0f, 1.0f);
        }
        return dealt;
    }

    // =========================================================================
    // 애드온
    // =========================================================================

    /** 막대사탕 : 공용 대시로 지나간 길의 처음 한 명 */
    @Override
    public Predicate<LivingEntity> dashPath(Player player) {
        if (!on(player, CANDY)) return null;
        return target -> {
            AbilityUtil.abilityDamage(target, StatBridge.getAttackDamage(player) * CANDY_RATIO.d(), player);
            player.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 1.5f);
            return true;
        };
    }

    /** 위로 height m 올라가는 처음 속도 (대상의 중력 · 공기 저항으로 계산) */
    private static double riseSpeed(LivingEntity e, double height) {
        AttributeInstance g = e.getAttribute(Attribute.GRAVITY);
        double gravity = Math.max(0.005, g == null ? 0.08 : g.getValue()), lo = 0, hi = 8;
        for (int i = 0; i < 40; i++) {
            double mid = (lo + hi) / 2, y = 0;
            for (double v = mid; v > 0; v = (v - gravity) * 0.98) y += v;
            if (y < height) lo = mid;
            else hi = mid;
        }
        return hi;
    }

    private static final class Matcha {
        double last = -1;           // 지난 틱 체력 (-1 = 아직 모름)
        double sum;
        int until = -1;             // 세는 중이면 끝나는 틱
        int readyTick;
    }

    private final Map<UUID, Matcha> matcha = new HashMap<>();

    /** 말차 : 어떤 방법으로든 체력이 늘면 회복으로 봄 (자연 회복 · 재생 · 돌진 흡혈 모두) */
    private void tickMatcha() {
        AbilityManager manager = plugin.getAbilityManager();
        int now = org.bukkit.Bukkit.getCurrentTick();
        for (Player p : org.bukkit.Bukkit.getOnlinePlayers()) {
            if (p.isDead() || manager.getAbility(p) != this || !on(p, MATCHA)) {
                Matcha m = matcha.get(p.getUniqueId());
                if (m != null) {                                 // 발동 간격은 껐다 켜도 그대로
                    m.last = -1;
                    m.until = -1;
                }
                continue;
            }
            Matcha m = matcha.computeIfAbsent(p.getUniqueId(), k -> new Matcha());
            double h = p.getHealth(), up = m.last < 0 ? 0 : h - m.last;
            if (up > 1e-3) {
                if (m.until < 0 && now >= m.readyTick) {
                    m.until = now + MATCHA_COUNT.i();
                    m.readyTick = now + (int) Math.round(MATCHA_COOL.d() * 20);
                    m.sum = 0;
                }
                if (m.until >= 0) m.sum += up;
            }
            if (m.until >= 0 && now >= m.until) {
                m.until = -1;
                p.heal(m.sum * MATCHA_RATIO.d(), EntityRegainHealthEvent.RegainReason.CUSTOM);
                p.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, p.getLocation().add(0, 1, 0), 8, 0.35, 0.5, 0.35, 0);
                p.playSound(p.getLocation(), Sound.ENTITY_GENERIC_DRINK, 0.6f, 1.4f);
            }
            m.last = p.getHealth();
        }
    }

    @Override
    public void clear(UUID uuid) {
        matcha.remove(uuid);
        Unstoppable.release(org.bukkit.Bukkit.getPlayer(uuid), COFFEE_SOURCE);
    }

    @Override
    public void onQuit(UUID uuid) {
        Matcha m = matcha.get(uuid);
        if (m != null) {
            m.last = -1;
            m.until = -1;
        }
        Unstoppable.release(org.bukkit.Bukkit.getPlayer(uuid), COFFEE_SOURCE);
    }

    /** 체력 회복 (소수 첫째 자리까지 반올림, 최대 체력 초과 불가) */
    private void heal(Player player, double amount) {
        double rounded = Math.round(amount * 10) / 10.0;
        if (rounded <= 0) return;
        AttributeInstance maxHealth = player.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth == null) return;
        player.setHealth(Math.min(maxHealth.getValue(), player.getHealth() + rounded));
    }
}
