package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleFlightEvent;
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
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 20번 - 고유능력 : 투기검   [유틸: 앉기 + F 로 시작]
 *   핫바(1~9번 칸)에 있는 검을 종류별로 하나씩 모두 띄움 (같은 종류가 여러 칸에 있으면 가장 앞 칸 것만). 최대 20초.
 *   - 좌클릭 : 검 한 자루를 바라보는 방향으로 던짐 → 지나가며 피해, 벽에 꽂힘
 *              최대 거리 = 20m + 마법 2당 1m, 최대 거리에 닿으면 곡선을 그리며 떨어지고 3초 넘게 떨어지면 사라짐
 *   - 우클릭 : 던진 검을 전부 회수 (능력은 끝나지 않음). 돌아온 검은 사라짐 → 다시 던질 수는 없음.
 *              돌아오는 검도 각각 피해를 주고, 무적시간을 무시함. 돌아올 경로가 미리 이펙트로 보임
 *   - 날아가는·돌아오는 검 주변에 검 색깔의 작은 별빛 이펙트가 불규칙하게 생김
 *   - 검 피해 = 그 검의 무기 공격력 + 인챈트(날카로움·강타·살충) + 플레이어 공격력(손에 든 무기 제외), 발화·밀치기 적용
 *   - 검을 모두 던지면(마지막 검이 꽂히거나 사라지는 순간) 바로 끝남. 20초가 지나도 끝남 → 쿨타임 cool_ab 18초
 *
 * 검 타기 : 시작하고 2초가 지난 뒤 다시 앉기 + F (검을 던진 직후 1초 동안은 불가)
 *   바라보는 방향에 가장 가까운 검 하나를 발밑에 띄우고, 나머지 검은 즉시 회수해서 없앰 → 그 검을 타고 하늘을 날아다님.
 *   - W(앞) 를 누르면 바라보는 방향으로 빠르게 날아감. 좌우로는 못 움직이므로 화면을 돌려서 방향을 바꿈
 *   - 최대 7초 + 마법 20당 1초, 끝나면 느린 낙하 + 비행 해제, 쿨타임 cool_ab 18초
 *   - 게임을 나가면 즉시 취소되고 쿨타임이 들어감
 */
public class Ability20_FlyingSwords implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(20, "sit F", "cooldown", 18.0, "쿨타임 (cool_ab)");
    private static final Patch.Val DURATION_MS = Patch.ofInt(20, "sit F", "duration_ms", 20_000, "검을 띄워 두는 최대 시간");
    private static final Patch.Val SWORD_RATIO = Patch.of(20, "left throw", "sword_ratio", 0.7, "검 피해 = (검 공격력 + 내 공격력 + 인챈트) × 70% (2026-12-04 메모)");
    private static final Patch.Val BASE_RANGE = Patch.of(20, "left throw", "base_range", 20.0, "최대 거리");
    private static final Patch.Val RANGE_PER_2AP = Patch.of(20, "left throw", "range_per_2ap", 1.0, "마법 2당 +1m");
    private static final Patch.Val HIT_RADIUS = Patch.of(20, "left throw", "hit_radius", 0.6, "검 피해 판정 굵기");
    private static final Patch.Val FIRE_INTERVAL_MS = Patch.ofInt(20, "left throw", "fire_interval_ms", 150, "클릭 연타 시 최소 발사 간격");
    private static final Patch.Val MAX_FALL_TICKS = Patch.ofInt(20, "left throw", "max_fall_ticks", 60, "3초 넘게 떨어지면 파괴");
    private static final Patch.Val RIDE_UNLOCK_MS = Patch.ofInt(20, "sit F ride", "ride_unlock_ms", 2000, "시작 후 이 시간이 지나야 검 타기 가능");
    private static final Patch.Val RIDE_BASE = Patch.of(20, "sit F ride", "ride_base", 7.0, "검 타기 지속시간");
    private static final Patch.Val RIDE_PER_AP = Patch.ofInt(20, "sit F ride", "ride_per_ap", 20, "마법 20당 +1초");
    private static final Patch.Val RIDE_SPEED = Patch.of(20, "sit F ride", "ride_speed", 0.75, "검 타고 날아가는 속도 (블록/틱)");
    private static final Patch.Val RIDE_AFTER_THROW_MS = Patch.ofInt(20, "sit F ride", "ride_after_throw_ms", 1000, "검을 던진 뒤 이 시간 동안은 검 타기 불가");
    // ===== 여기까지 =====
    private static final double FLY_SPEED = 2.0;           // 날아가는 속도 (블록/틱)
    private static final double RETURN_SPEED = FLY_SPEED * 2; // 돌아오는 속도 (날아가는 속도의 2배)
    private static final float MODEL_FIX_DEG = -135f;      // 검 그림의 칼끝이 "앞(진행 방향)"을 향하도록 맞추는 보정 각도
    private static final double ORBIT_RADIUS = 1.7;        // 내 주위를 도는 반지름 (검 사이 간격)
    private static final double FALL_GRAVITY = 0.08;       // 최대 거리 이후 떨어지는 가속
    private static final Particle.DustOptions PATH = new Particle.DustOptions(org.bukkit.Color.fromRGB(0xBFEFFF), 0.6f);

    private enum SwordState { ORBIT, FLYING, FALLING, PLANTED, RETURNING, RIDING, GONE }

    private static final class Sword {
        WaterShot water;
        double launchRange, waterMult = 1;
        ItemDisplay display;
        ItemStack item;
        SwordState state = SwordState.ORBIT;
        boolean used;               // 한 번이라도 던졌는지
        Vector pos;
        Vector vel;
        double travelled;
        int fallTicks;
        final Set<UUID> hit = new HashSet<>();
    }

    private static final class Volley {
        final List<Sword> swords = new ArrayList<>();
        long startedAt;
        long until;
        long lastFire;
        int tick;
        BukkitRunnable task;
        // 검 타기
        Sword ride;
        long rideUntil;
        boolean flightGranted;
        float oldFlySpeed;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Volley> volleys = new HashMap<>();

    public Ability20_FlyingSwords(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 20;
    }

    @Override
    public String name() {
        return "투기검";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isUtilCombo(player)) return false;
        Volley v = volleys.get(player.getUniqueId());
        if (v == null) {
            if (manager.isReady(player, Cool.AB)) start(player, manager);
            return true;
        }
        if (v.ride != null) return true;
        if (System.currentTimeMillis() - v.startedAt < RIDE_UNLOCK_MS.l()) {
            manager.flashError(player, "2초 뒤에 탈 수 있습니다");
            return true;
        }
        if (System.currentTimeMillis() - v.lastFire < RIDE_AFTER_THROW_MS.l()) {
            manager.flashError(player, "검을 던진 직후에는 탈 수 없습니다");
            return true;
        }
        startRide(player, v);
        return true;
    }

    /** 좌클릭 → 한 자루 던지기 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Volley v = volleys.get(player.getUniqueId());
        if (v == null) return false;
        if (v.ride == null) tryFire(player, v);
        return true;
    }

    /** 우클릭 → 던진 검 전부 회수 (꾹 누르고 있는 반복 입력은 무시) */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Volley v = volleys.get(player.getUniqueId());
        if (v == null) return false;
        if (v.ride == null && manager.isFreshRightClick(player)) recall(player, v);
        return true;
    }

    // =========================================================================
    // 시작 · 던지기 · 회수
    // =========================================================================

    private void start(Player player, AbilityManager manager) {
        // 핫바 0~8번 칸에서 검 종류마다 처음 나온 칸의 검만 (인챈트·이름 등도 그 검 그대로)
        List<ItemStack> found = new ArrayList<>();
        Set<Material> kinds = new HashSet<>();
        for (int slot = 0; slot <= 8; slot++) {
            ItemStack item = player.getInventory().getItem(slot);
            if (item == null || !AbilityUtil.isSword(item) || !kinds.add(item.getType())) continue;
            ItemStack one = item.clone();
            one.setAmount(1);
            found.add(one);
        }
        if (found.isEmpty()) {
            manager.flashError(player, "핫바에 검이 없습니다");
            return;
        }

        Volley v = new Volley();
        v.startedAt = System.currentTimeMillis();
        v.until = v.startedAt + DURATION_MS.l();
        World world = player.getWorld();
        for (ItemStack item : found) {
            Sword s = new Sword();
            s.item = item;
            s.pos = player.getLocation().toVector().add(new Vector(0, 1.2, 0));
            s.display = world.spawn(player.getLocation().add(0, 1.2, 0), ItemDisplay.class, d -> {
                d.setItemStack(item);
                d.setPersistent(false);
                d.setTeleportDuration(1);
                d.setTransformation(swordTransform(false));
            });
            v.swords.add(s);
        }
        volleys.put(player.getUniqueId(), v);
        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RETURN, 1.0f, 1.4f);

        UUID uuid = player.getUniqueId();
        v.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null) {
                    finish(uuid, true);
                    return;
                }
                if (v.ride != null) {
                    tickRide(p, v);
                } else if (System.currentTimeMillis() >= v.until) {
                    finish(uuid, true);
                    return;
                } else {
                    tickVolley(p, v);
                }
                plugin.getAbilityManager().showActionBar(p);
            }
        };
        v.task.runTaskTimer(plugin, 1L, 1L);
        manager.showActionBar(player);
    }

    /**
     * 검 모양 회전. 칼끝이 디스플레이의 "앞"(엔티티가 바라보는 방향)을 향하게 맞춤.
     * flat = true 이면 칼날이 눕도록 앞 방향을 축으로 90도 더 돌림 (검 타기용)
     */
    private static Transformation swordTransform(boolean flat) {
        Quaternionf rot = new Quaternionf();
        if (flat) rot.rotateZ((float) Math.toRadians(90));
        rot.rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(MODEL_FIX_DEG));
        float scale = flat ? 1.4f : 0.8f;
        return new Transformation(new Vector3f(), rot, new Vector3f(scale, scale, scale), new Quaternionf());
    }

    private void tryFire(Player player, Volley v) {
        long now = System.currentTimeMillis();
        if (now - v.lastFire < org.ratta.minecraftCookieAbility.ability.AbilityUtil.attackInterval(player, FIRE_INTERVAL_MS.l())) return;   // 공격속도 (2026-12-01)
        for (Sword s : v.swords) {
            if (s.state != SwordState.ORBIT) continue;
            v.lastFire = now;
            s.state = SwordState.FLYING;
            s.launchRange = BASE_RANGE.d() + Math.floor(StatBridge.getMagic(player) / 2) * RANGE_PER_2AP.d();
            s.water = new WaterShot(s.launchRange);
            s.used = true;
            AbilityUtil.useWear(player, s.item);
            s.pos = player.getEyeLocation().toVector();
            s.vel = player.getEyeLocation().getDirection().multiply(FLY_SPEED);
            s.travelled = 0;
            s.fallTicks = 0;
            s.hit.clear();
            player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_THROW, 1.0f, 1.3f);
            return;
        }
    }

    /** 던진 검(날아가는 중·꽂힌 것·떨어지는 중)을 전부 돌려받음 */
    private void recall(Player owner, Volley v) {
        boolean any = false;
        for (Sword s : v.swords) {
            if (s.state == SwordState.PLANTED || s.state == SwordState.FLYING || s.state == SwordState.FALLING) {
                s.state = SwordState.RETURNING;
                s.waterMult *= s.water.damage();
                s.water = new WaterShot(s.launchRange + owner.getEyeLocation().toVector().distance(s.pos));
                s.hit.clear();
                any = true;
            }
        }
        if (any) owner.getWorld().playSound(owner.getLocation(), Sound.ITEM_TRIDENT_RETURN, 1.0f, 0.9f);
    }

    // =========================================================================
    // 매 틱: 검들
    // =========================================================================

    private void tickVolley(Player owner, Volley v) {
        v.tick++;
        World world = owner.getWorld();
        double range = BASE_RANGE.d() + Math.floor(StatBridge.getMagic(owner) / 2) * RANGE_PER_2AP.d();

        int orbitCount = 0;
        for (Sword s : v.swords) if (s.state == SwordState.ORBIT) orbitCount++;
        int orbitIndex = 0;

        for (Sword s : v.swords) {
            if (s.state == SwordState.GONE) continue;
            if (!s.display.isValid() || !s.display.getWorld().equals(world)) {
                s.state = SwordState.GONE;
                continue;
            }
            switch (s.state) {
                case ORBIT -> {
                    double a = v.tick * 0.12 + Math.PI * 2 * orbitIndex++ / Math.max(1, orbitCount);
                    Location c = owner.getLocation();
                    s.pos = new Vector(c.getX() + Math.cos(a) * ORBIT_RADIUS, c.getY() + 1.3, c.getZ() + Math.sin(a) * ORBIT_RADIUS);
                    Location at = s.pos.toLocation(world);
                    at.setYaw((float) Math.toDegrees(a));
                    at.setPitch(90); // 칼끝이 아래를 향함
                    s.display.teleport(at);
                }
                case FLYING, FALLING -> moveFlying(owner, s, world, range);
                case RETURNING -> {
                    Vector target = owner.getLocation().toVector().add(new Vector(0, 1.0, 0));
                    Vector to = target.clone().subtract(s.pos);
                    double speed = RETURN_SPEED * s.water.speed() * s.waterMult;
                    if (to.length() <= speed) {
                        s.display.remove();         // 돌아온 검은 사라짐 (다시 던질 수 없음)
                        s.state = SwordState.GONE;
                        continue;
                    }
                    sparkle(world, s, s.pos);
                    drawPath(world, s.pos, target); // 돌아올 경로 미리 표시
                    Vector step = to.normalize().multiply(speed);
                    Vector next = s.pos.clone().add(step);
                    if (!s.water.advance(world, s.pos, next) || s.water.speed() * s.waterMult < WaterShot.MIN_SPEED) {
                        s.display.remove();
                        s.state = SwordState.GONE;
                        continue;
                    }
                    damageAlong(owner, s, s.pos.clone(), next);
                    s.pos = next;
                    placeDisplay(s, step, world);
                }
                default -> { }
            }
        }

        // 끝나는 조건: 던질 검이 하나도 안 남았고, 날아가거나 돌아오는 중인 검도 없을 때 (꽂힌 검은 함께 사라짐)
        boolean busy = false;
        for (Sword s : v.swords) {
            if (s.state == SwordState.ORBIT || s.state == SwordState.FLYING
                    || s.state == SwordState.FALLING || s.state == SwordState.RETURNING) {
                busy = true;
                break;
            }
        }
        if (!busy) finish(owner.getUniqueId(), true);
    }

    private void moveFlying(Player owner, Sword s, World world, double range) {
        if (s.state == SwordState.FLYING && s.travelled >= range) {
            s.state = SwordState.FALLING;
            s.waterMult *= s.water.damage();
            s.water = new WaterShot(MAX_FALL_TICKS.i() * (FLY_SPEED + FALL_GRAVITY * MAX_FALL_TICKS.i() / 2));
        }
        if (s.state == SwordState.FALLING) {
            s.vel.multiply(0.98).add(new Vector(0, -FALL_GRAVITY, 0));
            if (++s.fallTicks > MAX_FALL_TICKS.i()) {
                world.spawnParticle(Particle.SMOKE, s.pos.toLocation(world), 10, 0.1, 0.1, 0.1, 0.02);
                s.display.remove();
                s.state = SwordState.GONE;
                return;
            }
        }
        Vector move = s.vel.clone().multiply(s.water.speed() * s.waterMult);
        double len = move.length();
        RayTraceResult wall = world.rayTraceBlocks(s.pos.toLocation(world), s.vel, len, FluidCollisionMode.NEVER, true);
        Vector next = wall != null ? wall.getHitPosition() : s.pos.clone().add(move);
        boolean active = s.water.advance(world, s.pos, next);
        if (s.water.speed() * s.waterMult < WaterShot.MIN_SPEED || !active && s.state == SwordState.FALLING) {
            world.spawnParticle(Particle.SMOKE, next.toLocation(world), 10, 0.1, 0.1, 0.1, 0.02);
            s.display.remove();
            s.state = SwordState.GONE;
            return;
        }
        if (!active && s.water.range() < s.launchRange) {
            s.state = SwordState.FALLING;
            s.waterMult *= s.water.damage();
            s.water = new WaterShot(MAX_FALL_TICKS.i() * (FLY_SPEED + FALL_GRAVITY * MAX_FALL_TICKS.i() / 2));
            s.pos = next;
            return;
        }
        damageAlong(owner, s, s.pos.clone(), next);
        sparkle(world, s, s.pos);
        s.travelled += next.distance(s.pos);
        s.pos = next;
        placeDisplay(s, s.vel, world);
        if (wall != null) {
            s.state = SwordState.PLANTED;
            world.playSound(next.toLocation(world), Sound.ITEM_TRIDENT_HIT_GROUND, 1.0f, 1.2f);
            world.spawnParticle(Particle.CRIT, next.toLocation(world), 8, 0.1, 0.1, 0.1, 0.1);
        }
    }

    /** 검이 지나간 구간의 엔티티에게 피해 (검마다·한 번 날아갈 때마다 엔티티당 1번, 무적시간 무시) */
    private void damageAlong(Player owner, Sword s, Vector from, Vector to) {
        World world = owner.getWorld();
        Vector mid = from.clone().add(to).multiply(0.5);
        double reach = from.distance(to) / 2 + HIT_RADIUS.d() + 1;
        for (LivingEntity e : world.getNearbyLivingEntities(mid.toLocation(world), reach)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > HIT_RADIUS.d()) continue;
            if (!s.hit.add(e.getUniqueId())) continue;
            e.setNoDamageTicks(0); // 무적시간 무시 → 여러 검이 연달아 맞아도 전부 들어감
            AbilityUtil.abilityDamage(e, swordDamage(owner, s.item, e) * SWORD_RATIO.d() * s.water.damage() * s.waterMult, owner, AbilityUtil.Kind.PROJECTILE, from);
            applyEnchantEffects(s.item, e, to.clone().subtract(from));
            world.spawnParticle(Particle.SWEEP_ATTACK, e.getLocation().add(0, 1, 0), 1);
        }
    }

    /** 검 피해 = 그 검의 무기 공격력 + 인챈트 추가 피해(날카로움·강타·살충) + 플레이어 공격력(손에 든 무기 제외) */
    private static double swordDamage(Player owner, ItemStack item, LivingEntity target) {
        double weapon = 0;
        if (item != null) {
            io.papermc.paper.datacomponent.item.ItemAttributeModifiers mods =
                    item.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
            if (mods != null) {
                for (io.papermc.paper.datacomponent.item.ItemAttributeModifiers.Entry en : mods.modifiers()) {
                    if (en.attribute() == org.bukkit.attribute.Attribute.ATTACK_DAMAGE
                            && en.modifier().getOperation() == org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) {
                        weapon += en.modifier().getAmount();
                    }
                }
            }
            int sharp = item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SHARPNESS);
            if (sharp > 0) weapon += 0.5 * sharp + 0.5;
            int smite = item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SMITE);
            if (smite > 0 && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(target.getType())) weapon += 2.5 * smite;
            int bane = item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BANE_OF_ARTHROPODS);
            if (bane > 0 && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(target.getType())) weapon += 2.5 * bane;
        }
        return Math.max(0, weapon) + StatBridge.getPureAttack(owner);
    }

    /** 발화·밀치기 인챈트 효과 */
    private static void applyEnchantEffects(ItemStack item, LivingEntity target, Vector direction) {
        if (item == null) return;
        int fire = item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_ASPECT);
        if (fire > 0) target.setFireTicks(Math.max(target.getFireTicks(), 80 * fire));
        int kb = item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.KNOCKBACK);
        if (kb > 0) Cc.push(target, Cc.Type.KNOCKBACK, AbilityUtil.knockback(direction, 3.0 * kb, 0.3));
    }

    private static void placeDisplay(Sword s, Vector facing, World world) {
        Location at = s.pos.toLocation(world);
        if (facing.lengthSquared() > 1e-6) at.setDirection(facing);
        s.display.teleport(at);
    }

    /** 검 색깔의 작은 별빛을 지나간 구간 주변에 불규칙하게 뿌림 */
    private static void sparkle(World world, Sword s, Vector at) {
        Particle.DustOptions dust = new Particle.DustOptions(swordColor(s.item), 0.55f);
        int count = 1 + (int) (Math.random() * 2);
        for (int i = 0; i < count; i++) {
            double ox = (Math.random() - 0.5) * 0.7, oy = (Math.random() - 0.5) * 0.7, oz = (Math.random() - 0.5) * 0.7;
            world.spawnParticle(Particle.DUST, at.getX() + ox, at.getY() + oy, at.getZ() + oz, 1, 0, 0, 0, 0, dust);
        }
        if (Math.random() < 0.12) { // 가끔 반짝
            world.spawnParticle(Particle.END_ROD, at.getX() + (Math.random() - 0.5) * 0.6, at.getY() + (Math.random() - 0.5) * 0.6,
                    at.getZ() + (Math.random() - 0.5) * 0.6, 1, 0, 0, 0, 0.005);
        }
    }

    private static org.bukkit.Color swordColor(ItemStack item) {
        if (item == null) return org.bukkit.Color.fromRGB(0xFFFFFF);
        return switch (item.getType().name()) {
            case "WOODEN_SWORD" -> org.bukkit.Color.fromRGB(0xA0763C);
            case "STONE_SWORD" -> org.bukkit.Color.fromRGB(0x9A9A9A);
            case "COPPER_SWORD" -> org.bukkit.Color.fromRGB(0xE07A4B);
            case "IRON_SWORD" -> org.bukkit.Color.fromRGB(0xE8E8F0);
            case "GOLDEN_SWORD" -> org.bukkit.Color.fromRGB(0xFFD83D);
            case "DIAMOND_SWORD" -> org.bukkit.Color.fromRGB(0x5CF0E4);
            case "NETHERITE_SWORD" -> org.bukkit.Color.fromRGB(0x6B4E5E);
            default -> org.bukkit.Color.fromRGB(0xFFFFFF);
        };
    }

    /** 검이 돌아올 경로를 점선으로 표시 */
    private static void drawPath(World world, Vector from, Vector to) {
        Vector d = to.clone().subtract(from);
        double len = d.length();
        if (len < 0.01) return;
        d.multiply(1 / len);
        for (double t = 0; t <= len; t += 0.5) {
            Vector p = from.clone().add(d.clone().multiply(t));
            world.spawnParticle(Particle.DUST, p.getX(), p.getY(), p.getZ(), 1, 0, 0, 0, 0, PATH);
        }
    }

    // =========================================================================
    // 검 타기
    // =========================================================================

    private void startRide(Player player, Volley v) {
        // 바라보는 방향에 가장 가까운 검
        Vector eye = player.getEyeLocation().toVector();
        Vector look = player.getEyeLocation().getDirection();
        Sword best = null;
        double bestAngle = Double.MAX_VALUE;
        for (Sword s : v.swords) {
            if (s.state == SwordState.GONE) continue;
            Vector to = s.pos.clone().subtract(eye);
            double angle = to.lengthSquared() < 1e-6 ? 0 : look.angle(to);
            if (angle < bestAngle) {
                bestAngle = angle;
                best = s;
            }
        }
        if (best == null) return;

        // 나머지 검은 즉시 회수해서 없앰
        for (Sword s : v.swords) {
            if (s == best || s.state == SwordState.GONE) continue;
            s.display.getWorld().spawnParticle(Particle.CRIT, s.display.getLocation(), 6, 0.1, 0.1, 0.1, 0.05);
            s.display.remove();
            s.state = SwordState.GONE;
        }
        best.state = SwordState.RIDING;
        best.display.setTransformation(swordTransform(true));
        v.ride = best;
        double seconds = RIDE_BASE.d() + Math.floor(StatBridge.getMagic(player) / RIDE_PER_AP.i());
        v.rideUntil = System.currentTimeMillis() + (long) (seconds * 1000);

        v.oldFlySpeed = player.getFlySpeed();
        if (!player.getAllowFlight()) {
            player.setAllowFlight(true);
            v.flightGranted = true;
        }
        player.setFlying(true);
        player.setFlySpeed(0f); // 좌우·앞뒤 키로는 못 움직임 (이동은 직접 조종)
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1.0f, 1.2f);
    }

    private void tickRide(Player p, Volley v) {
        if (System.currentTimeMillis() >= v.rideUntil || !v.ride.display.isValid()) {
            finish(p.getUniqueId(), true);
            return;
        }
        if (!p.isFlying()) p.setFlying(true);
        Vector look = p.getEyeLocation().getDirection();
        Vector velocity = p.getCurrentInput().isForward() ? look.clone().multiply(RIDE_SPEED.d()) : new Vector();
        p.setVelocity(velocity);
        p.setFallDistance(0);

        // 발밑의 검
        Location feet = p.getLocation();
        Location at = feet.clone().subtract(0, 0.15, 0);
        at.setYaw(feet.getYaw());
        at.setPitch(0);
        v.ride.pos = at.toVector();
        v.ride.display.teleport(at);
        if (velocity.lengthSquared() > 0) {
            p.getWorld().spawnParticle(Particle.CLOUD, at, 1, 0.2, 0.02, 0.2, 0);
        }
    }

    /** 검 타는 중에는 스스로 비행을 끌 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        Volley v = volleys.get(event.getPlayer().getUniqueId());
        if (v != null && v.ride != null && !event.isFlying()) event.setCancelled(true);
    }

    // =========================================================================
    // 종료
    // =========================================================================

    private void finish(UUID uuid, boolean cooldown) {
        Volley v = volleys.remove(uuid);
        if (v == null) return;
        if (v.task != null) v.task.cancel();
        for (Sword s : v.swords) if (s.display != null) s.display.remove();
        Player p = plugin.getServer().getPlayer(uuid);
        if (p == null) return;
        if (v.ride != null) {
            p.setFlySpeed(v.oldFlySpeed > 0 ? v.oldFlySpeed : 0.1f);
            p.setFlying(false); // 나는 상태 해제
            org.bukkit.GameMode mode = p.getGameMode();
            if (v.flightGranted || (mode != org.bukkit.GameMode.CREATIVE && mode != org.bukkit.GameMode.SPECTATOR)) {
                p.setAllowFlight(false);
            }
            p.setFallDistance(0);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SLOW_FALLING, 60, 0, false, true));
        }
        if (cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Volley v = volleys.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (v != null && v.ride != null) {
            double left = Math.max(0, (v.rideUntil - now) / 1000.0);
            return Component.text("검 타기 " + Cool.format(left) + "s  (W: 앞으로)", NamedTextColor.AQUA);
        }
        if (v != null) {
            double left = Math.max(0, (v.until - now) / 1000.0);
            int ready = 0, total = 0;
            for (Sword s : v.swords) {
                if (s.state == SwordState.GONE) continue;
                total++;
                if (s.state == SwordState.ORBIT) ready++;
            }
            String ride = now - v.startedAt >= RIDE_UNLOCK_MS.l() ? "  앉기+F: 검 타기" : "";
            return Component.text("투기검 " + Cool.format(left) + "s  남은 검 " + ready
                    + "  좌클릭: 던지기  우클릭: 회수" + ride, NamedTextColor.AQUA);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("투기검 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        finish(uuid, true); // 나가면 즉시 취소 + 쿨타임
    }
}
