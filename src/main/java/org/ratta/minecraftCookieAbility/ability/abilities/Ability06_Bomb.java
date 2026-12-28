package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AddOn;
import org.ratta.minecraftCookieAbility.ability.AddOns;
import org.ratta.minecraftCookieAbility.ability.FallGuard;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.Tokens;

import java.util.List;

/**
 * 6번 - 고유능력 : 폭탄이다!
 *
 * [검·도끼 + 우클릭 + F] (우클릭을 누른 채로 F, 또는 우클릭 직후 0.3초 안에 F)
 *   TNT 모양의 작은 폭탄을 바라보는 방향으로 던짐. 곡선을 그리며 날아가고, 지나간 경로가 주황색으로 표시됨.
 *   어딘가에 맞으면 터지며 범위 안의 엔티티(나 제외)에게
 *     - 공격력의 120% 피해
 *     - 화상(불붙음) 3초
 *     - 폭발 중심에서 바깥으로 넉백
 *   지형은 부수지 않음.
 *
 * 범위 안에 나도 있으면: 피해 없이 나만 넉백 (수직 1m + 마법 1당 0.005m, 수평 마법 1당 0.05m)
 * 범위(반지름) = 1.5m + 마법 1당 0.3m   (1.5m = 가운데 칸 포함 3×3 칸을 덮는 크기)
 * 쿨타임: cool_ab 8초
 */
public class Ability06_Bomb implements Ability {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(6, "right F", "cooldown", 8.0, "토큰 1개 충전 시간 (cool_ab)");
    private static final Patch.Val TOKENS = Patch.ofInt(6, "right F", "tokens", 2, "토큰 2개 (2026-12-04 메모)");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(6, "right F", "damage_ratio", 1.2, "피해 = 공격력 × 120%");
    private static final Patch.Val BURN_TICKS = Patch.ofInt(6, "right F", "burn_ticks", 3 * 20, "화상 지속 (3초)");
    private static final Patch.Val BASE_RADIUS = Patch.of(6, "right F", "base_radius", 1.5, "기본 폭발 반지름 (m)");
    private static final Patch.Val RADIUS_PER_MAGIC = Patch.of(6, "right F", "radius_per_magic", 0.3, "마법 1당 반지름 +0.3m");
    private static final Patch.Val THROW_SPEED = Patch.of(6, "right F", "throw_speed", 1.1, "던지는 속도 (느릴수록 곡선이 커짐)");
    private static final Patch.Val KNOCKBACK = Patch.of(6, "right F", "knockback", 0.6, "수평 넉백 세기");
    private static final Patch.Val KNOCKBACK_UP = Patch.of(6, "right F", "knockback_up", 0.35, "위로 띄우는 세기");
    private static final Patch.Val SELF_UP_BASE = Patch.of(6, "self knockback", "self_up_base", 1.0, "자가 수직 넉백 높이 (m)");
    private static final Patch.Val SELF_UP_PER_AP = Patch.of(6, "self knockback", "self_up_per_ap", 0.005, "마법 1당 수직 넉백 +0.005m");
    private static final Patch.Val SELF_SIDE_PER_AP = Patch.of(6, "self knockback", "self_side_per_ap", 0.05, "마법 1당 수평 넉백 +0.05m (마법 0 이면 수평으로는 안 밀림)");
    // ===== 여기까지 =====
    // 애드온 (구상안에서 사용자가 고름, 2026-12-29)
    private static final Patch.Val STICKY_TICKS = Patch.ofInt(6, "addon", "sticky_ticks", 20, "끈끈이 심지 : 붙은 뒤 터지기까지 1초");
    private static final Patch.Val JUMP_MULT = Patch.of(6, "addon", "jump_mult", 1.5, "로켓 점프 : 내가 밀려나는 거리 배율");
    private static final Patch.Val JUMP_SAFE = Patch.of(6, "addon", "jump_safe", 3.0, "로켓 점프 : 낙하 피해를 받지 않는 시간 (초)");
    private static final Patch.Val WATER_SLOW = Patch.ofInt(6, "addon", "water_slow", 40, "물풍선 : 구속 II 2초");
    private static final Patch.Val WRAP_DAMAGE = Patch.of(6, "addon", "wrap_damage", 0.8, "묵직한 포장 : 피해 배율");
    private static final Patch.Val WRAP_PUSH = Patch.of(6, "addon", "wrap_push", 1.5, "묵직한 포장 : 넉백 배율");
    private static final Patch.Val DUD_TICKS = Patch.ofInt(6, "addon", "dud_ticks", 100, "불발탄 : 땅에 남아 있는 시간 5초");
    private static final Patch.Val DUD_RANGE = Patch.of(6, "addon", "dud_range", 1.0, "불발탄 : 적이 이만큼 가까우면 터짐 (m)");
    // 애드온 순서 (ADD_ONS 와 같게)
    private static final int STICKY = 0, JUMP = 1, WATER = 2, WRAP = 3, DUD = 4, WHISTLE = 5;
    private static final List<AddOn> ADD_ONS = List.of(
            AddOn.of("끈끈이 심지", Material.SLIME_BALL, "폭탄이 처음 닿은 곳에 붙어 1초 뒤 터진다.", "그 전에 직접 터뜨릴 수도 있다."),
            AddOn.of("로켓 점프", Material.FIREWORK_ROCKET, "내 폭탄에 밀려나는 거리가 50% 늘어난다.", "밀려난 뒤 3초 동안 낙하 피해를 받지 않는다."),
            AddOn.of("물풍선", Material.WATER_BUCKET, "화상 대신 구속 II 를 2초 건다.", "범위 안의 불도 끈다."),
            AddOn.of("묵직한 포장", Material.LEATHER, "폭발 피해가 20% 줄고", "넉백이 50% 늘어난다."),
            AddOn.of("불발탄", Material.TRIPWIRE_HOOK, "직접 터뜨리지 않으면 땅에 5초 동안 남는다.", "적이 1m 안에 오면 터진다. (한 번에 하나)"),
            AddOn.of("휘파람 심지", Material.STRING, "폭탄이 터질 범위가", "나에게만 원으로 보인다."));
    private static final int MAX_DOUSE = 8;                // 물풍선이 불을 끄는 최대 반지름 (m)
    private static final Particle.DustOptions RING = new Particle.DustOptions(Color.fromRGB(0xFF5A36), 1.0f);
    private static final long DETONATE_AFTER_MS = 150;     // 던진 뒤 이 시간부터 우클릭 · F 로 터뜨림 (던질 때 누른 우클릭과 구분) — 임의로 정한 값
    private static final long COMBO_WINDOW_MS = 300;       // 우클릭 후 이 시간 안에 F 를 누르면 "우클릭 + F" 로 인정
    // 범위 안에 "나"도 있으면 나만 따로 넉백 (피해·화상 없음)
    private static final Particle.DustOptions TRAIL =
            new Particle.DustOptions(Color.fromRGB(0xFF8C00), 1.2f); // 주황색 경로

    private final MinecraftCookieAbility plugin;

    public Ability06_Bomb(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
    }

    private final Tokens tokens = new Tokens(TOKENS, COOLDOWN, Cool.AB);
    private final java.util.Map<java.util.UUID, Snowball> flying = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, Long> thrownAt = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, Long> detonatedAt = new java.util.HashMap<>();

    /** 붙어 있거나 (끈끈이 심지) 땅에 남은 (불발탄) 폭탄 */
    private static final class Planted {
        World world;
        Vector pos;
        LivingEntity body;          // 붙은 대상
        Vector offset;
        ItemDisplay display;
        int left;
        boolean mine;
        org.bukkit.scheduler.BukkitTask task;
    }

    private final java.util.Map<java.util.UUID, Planted> stuck = new java.util.HashMap<>();
    private final java.util.Map<java.util.UUID, Planted> mines = new java.util.HashMap<>();

    @Override
    public List<AddOn> addOns() {
        return ADD_ONS;
    }

    private boolean on(Player p, int addOn) {
        return plugin.getAbilityManager().getAbility(p) == this && AddOns.on(p, 6, addOn);
    }

    @Override
    public boolean inUse(Player player) {
        java.util.UUID id = player.getUniqueId();
        return flying.containsKey(id) || stuck.containsKey(id) || mines.containsKey(id);
    }

    private static void drop(java.util.Map<java.util.UUID, Planted> map, java.util.UUID id) {
        Planted b = map.remove(id);
        if (b == null) return;
        if (b.task != null) b.task.cancel();
        b.display.remove();
    }

    /** 폭탄을 그 자리에 둠 : body = 붙은 대상 (없으면 블록), mine = 적이 가까이 오면 터짐 */
    private void plant(Player owner, World world, Vector at, LivingEntity body, boolean mine) {
        java.util.UUID id = owner.getUniqueId();
        java.util.Map<java.util.UUID, Planted> map = mine ? mines : stuck;
        drop(map, id);
        Planted b = new Planted();
        b.world = world;
        b.pos = at;
        b.body = body;
        b.offset = body == null ? null : at.clone().subtract(body.getLocation().toVector());
        b.mine = mine;
        b.left = mine ? DUD_TICKS.i() : STICKY_TICKS.i();
        b.display = world.spawn(at.toLocation(world), ItemDisplay.class, d -> {
            d.setItemStack(new ItemStack(Material.TNT));
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(),
                    new org.joml.Vector3f(0.45f), new org.joml.Quaternionf()));
        });
        map.put(id, b);
        world.playSound(b.display.getLocation(), mine ? Sound.BLOCK_TRIPWIRE_CLICK_ON : Sound.BLOCK_SLIME_BLOCK_PLACE, 1.0f, 1.2f);
        b.task = plugin.getServer().getScheduler().runTaskTimer(plugin, () -> tickPlanted(id, map, b), 1L, 1L);
    }

    private void tickPlanted(java.util.UUID id, java.util.Map<java.util.UUID, Planted> map, Planted b) {
        Player p = plugin.getServer().getPlayer(id);
        if (map.get(id) != b || p == null) {
            b.task.cancel();
            b.display.remove();
            map.remove(id, b);
            return;
        }
        if (b.body != null) {
            if (b.body.isValid() && b.body.getWorld().equals(b.world)) b.pos = b.body.getLocation().toVector().add(b.offset);
            else b.body = null;
            b.display.teleport(b.pos.toLocation(b.world));
        }
        b.left--;
        if (b.left % 4 == 0) {
            b.world.spawnParticle(Particle.SMOKE, b.pos.toLocation(b.world).add(0, 0.3, 0), 1, 0, 0, 0, 0.01);
            if (on(p, WHISTLE)) ring(p, b.world, b.pos, radius(p));
        }
        boolean near = false;
        if (b.mine) for (LivingEntity e : b.world.getNearbyLivingEntities(b.pos.toLocation(b.world), DUD_RANGE.d() + 2)) {
            near |= AbilityUtil.canHit(p, e) && AbilityUtil.distanceToBody(b.pos, e) <= DUD_RANGE.d();
        }
        if (!near && b.left > 0) return;
        drop(map, id);
        if (near || !b.mine) explode(p, b.pos.toLocation(b.world), null);
        else {                                                  // 불발탄 : 시간이 지나면 그냥 사라짐
            b.world.spawnParticle(Particle.LARGE_SMOKE, b.pos.toLocation(b.world), 6, 0.1, 0.1, 0.1, 0.01);
            b.world.playSound(b.pos.toLocation(b.world), Sound.BLOCK_FIRE_EXTINGUISH, 0.6f, 1.4f);
        }
    }

    private static double radius(Player p) {
        return BASE_RADIUS.d() + StatBridge.getMagic(p) * RADIUS_PER_MAGIC.d();
    }

    /** 터질 범위 (나에게만) */
    private static void ring(Player p, World world, Vector c, double r) {
        if (!p.getWorld().equals(world)) return;
        int n = (int) Math.max(12, Math.min(60, r * 8));
        for (int i = 0; i < n; i++) {
            double a = Math.PI * 2 * i / n;
            p.spawnParticle(Particle.DUST, c.getX() + Math.cos(a) * r, c.getY() + 0.15, c.getZ() + Math.sin(a) * r, 1, 0, 0, 0, 0, RING, true);
        }
    }

    /** 이대로 날아가면 닿을 곳 (못 찾으면 null) */
    private static Vector landing(Snowball bomb) {
        World w = bomb.getWorld();
        Vector pos = bomb.getLocation().toVector(), v = bomb.getVelocity();
        for (int i = 0; i < 100 && pos.getY() > w.getMinHeight(); i++) {
            double len = v.length();
            if (len < 1e-4 || !w.isChunkLoaded(pos.getBlockX() >> 4, pos.getBlockZ() >> 4)) return null;
            var hit = w.rayTraceBlocks(pos.toLocation(w), v, len, org.bukkit.FluidCollisionMode.NEVER, true);
            if (hit != null) return hit.getHitPosition();
            pos.add(v);
            v.multiply(0.99).setY(v.getY() - 0.03);
        }
        return null;
    }

    /** 날아가는 폭탄을 지금 자리에서 터뜨림 (없으면 false) */
    private boolean detonate(Player player) {
        java.util.UUID id = player.getUniqueId();
        Planted held = stuck.get(id);
        if (held != null) {                                       // 끈끈이 심지로 붙은 폭탄
            drop(stuck, id);
            detonatedAt.put(id, System.currentTimeMillis());
            explode(player, held.pos.toLocation(held.world), null);
            return true;
        }
        Snowball bomb = flying.get(id);
        if (bomb == null || !bomb.isValid()) return false;
        if (System.currentTimeMillis() - thrownAt.getOrDefault(id, 0L) < DETONATE_AFTER_MS) return true;
        flying.remove(id);
        detonatedAt.put(id, System.currentTimeMillis());
        explode(player, bomb.getLocation(), bomb);
        return true;
    }

    /** 날아가는 중 우클릭 : 즉시 폭발 */
    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        if (!flying.containsKey(player.getUniqueId()) && !stuck.containsKey(player.getUniqueId())) return false;
        if (!manager.isFreshRightClick(player)) return false;
        return detonate(player);
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        tokens.tick(player, manager);
    }

    @Override
    public void clear(java.util.UUID uuid) {
        tokens.clear(uuid);
        flying.remove(uuid);
        drop(stuck, uuid);
        drop(mines, uuid);
    }

    /** 나갈 때 : 토큰은 남김 (충전 시간은 쿨타임 칸이라 나가 있는 동안 멈춤) */
    @Override
    public void onQuit(java.util.UUID uuid) {
        flying.remove(uuid);
        drop(stuck, uuid);
        drop(mines, uuid);
    }

    @Override
    public int id() {
        return 6;
    }

    @Override
    public String name() {
        return "폭탄이다!";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        var item = AbilityUtil.mainHand(player);
        if (!AbilityUtil.isSword(item) && !AbilityUtil.isAxe(item)) return false;
        if (detonate(player)) return true;                                       // 날아가는 중 F = 즉시 폭발
        Long det = detonatedAt.get(player.getUniqueId());
        if (det != null && System.currentTimeMillis() - det < COMBO_WINDOW_MS) return true; // 방금 우클릭으로 터뜨린 F 는 무시
        if (!manager.rightClickedWithin(player, COMBO_WINDOW_MS)) return false; // 그냥 F 는 원래대로
        if (!tokens.use(player, manager)) return true;                           // 토큰 없음: 손 바꾸기만 막음

        throwBomb(player, manager);
        return true;
    }

    private void throwBomb(Player player, AbilityManager manager) {
        Snowball bomb = player.launchProjectile(Snowball.class);
        bomb.setItem(new ItemStack(Material.TNT)); // TNT 모양
        bomb.setVelocity(player.getLocation().getDirection().multiply(THROW_SPEED.d()));
        manager.tagProjectile(bomb, this);
        flying.put(player.getUniqueId(), bomb);
        thrownAt.put(player.getUniqueId(), System.currentTimeMillis());

        player.playSound(player.getLocation(), Sound.ENTITY_TNT_PRIMED, 0.8f, 1.4f);

        // 날아가는 동안 매 틱 주황색 경로 표시
        boolean whistle = on(player, WHISTLE);
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!bomb.isValid()) {
                    cancel();
                    return;
                }
                bomb.getWorld().spawnParticle(Particle.DUST, bomb.getLocation(), 3, 0.05, 0.05, 0.05, 0, TRAIL);
                if (whistle && player.isOnline() && bomb.getTicksLived() % 2 == 0) {
                    Vector to = landing(bomb);
                    if (to != null) ring(player, bomb.getWorld(), to, radius(player));
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    // =========================================================================
    // 폭발
    // =========================================================================

    @Override
    public void onProjectileHit(Player shooter, ProjectileHitEvent event, AbilityManager manager) {
        Projectile bomb = event.getEntity();
        if (flying.get(shooter.getUniqueId()) == bomb) flying.remove(shooter.getUniqueId());
        Location center = event.getHitEntity() != null
                ? event.getHitEntity().getLocation().add(0, event.getHitEntity().getHeight() / 2, 0)
                : bomb.getLocation();
        boolean body = event.getHitEntity() instanceof LivingEntity;
        if (on(shooter, DUD) && !body || on(shooter, STICKY)) {
            boolean mine = on(shooter, DUD) && !body;             // 둘 다 켜면 : 적에게는 붙고, 땅에는 남음
            World w = bomb.getWorld();
            Vector at = bomb.getLocation().toVector(), v = bomb.getVelocity();
            if (body) at = center.toVector();
            else if (v.lengthSquared() > 1e-6) {
                var hit = w.rayTraceBlocks(bomb.getLocation(), v, v.length() + 1, org.bukkit.FluidCollisionMode.NEVER, true);
                if (hit != null) at = hit.getHitPosition().add(hit.getHitBlockFace() == null ? new Vector() : hit.getHitBlockFace().getDirection().multiply(0.2));
            }
            if (mine) {                                           // 벽에 맞았으면 바닥으로 떨어짐
                var floor = w.rayTraceBlocks(at.toLocation(w), new Vector(0, -1, 0), 40, org.bukkit.FluidCollisionMode.NEVER, true);
                if (floor != null) at = floor.getHitPosition().add(new Vector(0, 0.2, 0));
            }
            bomb.remove();
            plant(shooter, w, at, body ? (LivingEntity) event.getHitEntity() : null, mine);
            return;
        }
        explode(shooter, center, bomb);
    }

    private void explode(Player shooter, Location center, Projectile bomb) {
        World world = center.getWorld();

        double ap = StatBridge.getMagic(shooter);
        double radius = radius(shooter);
        boolean water = on(shooter, WATER), wrap = on(shooter, WRAP);
        double damage = StatBridge.getAttackDamage(shooter) * DAMAGE_RATIO.d() * (wrap ? WRAP_DAMAGE.d() : 1);
        Vector c = center.toVector();

        // 나도 범위 안이면 자가 넉백 (폭발 중심 반대 방향 + 위로)
        if (shooter.getWorld().equals(world) && AbilityUtil.distanceToBody(c, shooter) <= radius) {
            Vector away = shooter.getLocation().toVector().subtract(c);
            double far = on(shooter, JUMP) ? JUMP_MULT.d() : 1;     // 로켓 점프
            double up = AbilityUtil.upwardSpeedForHeight((SELF_UP_BASE.d() + ap * SELF_UP_PER_AP.d()) * far);
            Vector push = AbilityUtil.knockback(away, ap * SELF_SIDE_PER_AP.d() * far, up);
            if (far > 1) FallGuard.give(shooter, JUMP_SAFE.d());
            shooter.setVelocity(shooter.getVelocity().setY(0).add(push));
        }

        for (LivingEntity target : world.getNearbyLivingEntities(center, radius + 2)) {
            if (!AbilityUtil.canHit(shooter, target)) continue;
            if (AbilityUtil.distanceToBody(c, target) > radius) continue;

            AbilityUtil.abilityDamage(target, damage, shooter, AbilityUtil.Kind.ATTACK, c);   // 방패 = 폭발 중심을 봐야 막음 (2026-12-09)
            if (water) {
                target.setFireTicks(0);
                if (!AbilityUtil.isCcImmune(target)) target.addPotionEffect(new org.bukkit.potion.PotionEffect(org.bukkit.potion.PotionEffectType.SLOWNESS, WATER_SLOW.i(), 1));
            } else target.setFireTicks(Math.max(target.getFireTicks(), BURN_TICKS.i()));

            Vector push = target.getLocation().toVector().subtract(c).setY(0);
            if (push.lengthSquared() < 1e-4) push = new Vector(Math.random() - 0.5, 0, Math.random() - 0.5);
            push.normalize().multiply(KNOCKBACK.d() * (wrap ? WRAP_PUSH.d() : 1)).setY(KNOCKBACK_UP.d());
            Cc.push(target, Cc.Type.KNOCKBACK, target.getVelocity().add(push));
        }

        // 지형을 부수지 않는 연출용 폭발
        world.spawnParticle(Particle.EXPLOSION, center, 1);
        if (water) {
            douse(world, c, Math.min(MAX_DOUSE, radius));
            if (shooter.getWorld().equals(world) && AbilityUtil.distanceToBody(c, shooter) <= radius) shooter.setFireTicks(0);
            world.spawnParticle(Particle.SPLASH, center, 80, radius * 0.4, 0.4, radius * 0.4, 0.2);
            world.playSound(center, Sound.ENTITY_GENERIC_SPLASH, 1.0f, 1.2f);
        } else world.spawnParticle(Particle.FLAME, center, 25, radius * 0.4, 0.3, radius * 0.4, 0.02);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 1.3f);
        if (bomb != null) bomb.remove();
    }

    /** 물풍선 : 반지름 안의 불을 끔 */
    private static void douse(World world, Vector c, double r) {
        int n = (int) Math.ceil(r);
        for (int x = -n; x <= n; x++) for (int y = -n; y <= n; y++) for (int z = -n; z <= n; z++) {
            if (x * x + y * y + z * z > r * r + 1) continue;
            var b = world.getBlockAt(c.getBlockX() + x, c.getBlockY() + y, c.getBlockZ() + z);
            if (b.getType() == Material.FIRE || b.getType() == Material.SOUL_FIRE) b.setType(Material.AIR);
        }
    }

    // =========================================================================
    // 액션바
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        String bar = tokens.bar(player, manager, "폭탄");
        return bar == null ? null : Component.text(bar, NamedTextColor.GRAY);
    }
}
