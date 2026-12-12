package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 27번 - 고유능력 : 대검 낙하   [검을 들고 우클릭 + F]
 *   칼끝이 바닥을 향한 큰 검(손에 든 검의 4배 크기)이 바닥에서 10m 위에 나타나 조준점(바라보는 바닥 지점)을 따라감.
 *   따라가는 속도는 초당 3m 의 1.5배에서 시작해 1초에 0.7배씩 빨라지며 최대 5배까지.
 *   검 높이는 조준한 바닥 기준이며, 위에 천장·나뭇잎이 있으면 그 아래로 내려옴.
 *   좌클릭 → 검이 한 바퀴 돈 뒤(0.55초) 0.15초 멈췄다가 땅에 닿을 때까지 아주 빠르게 내리꽂힘.
 *   - 내려가는 길(반경 1.5m)에 닿은 엔티티 + 땅에 꽂힐 때 반경 2.5m 안의 엔티티에게 피해 (엔티티당 1번)
 *   - 꽂힐 때 바닥 블록의 파편이 튀고(잔디·흙·양털 색·돌 등 블록 그대로) 그 블록이 부서지는 소리
 *   - 피해 = 그 검의 무기 공격력 + 인챈트(날카로움·강타·살충) + 플레이어 공격력(손에 든 무기 제외) × 100%, 발화·밀치기 적용
 *   - 10초 동안 좌클릭하지 않으면 자동으로 떨어짐
 *   - 쿨타임 cool_ab 4초 (검이 꽂힌 뒤)
 *
 * 패시브 : 22번(영적세계 점멸)처럼 항상 날아다니지만 지면에서 2칸 높이까지만. 이동속도도 똑같이 느림 (달려도 빨라지지 않음)
 */
public class Ability27_GiantSword implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final float SWORD_SCALE = 4f;            // 큰 검 크기 (기본 검의 4배)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(27, "right F", "cooldown", 4.0, "쿨타임 (cool_ab)");
    private static final Patch.Val HOVER_HEIGHT = Patch.of(27, "right F", "hover_height", 10.0, "큰 검 중심이 바닥에서 떠 있는 높이");
    private static final Patch.Val FOLLOW_SPEED = Patch.of(27, "right F", "follow_speed", 3.0 / 20, "기준 속도 (초당 3m)");
    private static final Patch.Val FOLLOW_MULT_START = Patch.of(27, "right F", "follow_mult_start", 1.5, "처음엔 기준의 1.5배");
    private static final Patch.Val FOLLOW_MULT_PER_SEC = Patch.of(27, "right F", "follow_mult_per_sec", 0.7, "1초마다 +0.7배");
    private static final Patch.Val FOLLOW_MULT_MAX = Patch.of(27, "right F", "follow_mult_max", 5.0, "최대 5배");
    private static final Patch.Val AUTO_DROP_MS = Patch.ofInt(27, "right F", "auto_drop_ms", 10_000, "이 시간 동안 안 떨어뜨리면 자동으로 떨어짐");
    private static final Patch.Val DAMAGE_RATIO = Patch.of(27, "left drop", "damage_ratio", 1.0, "피해 100%");
    private static final Patch.Val PATH_RADIUS = Patch.of(27, "left drop", "path_radius", 1.5, "내려가는 길 피해 범위 (수평)");
    private static final Patch.Val IMPACT_RADIUS = Patch.of(27, "left drop", "impact_radius", 2.5, "꽂힐 때 피해 범위");
    private static final Patch.Val SPIN_TICKS = Patch.ofInt(27, "left drop", "spin_ticks", 11, "한 바퀴 도는 시간 (0.55초)");
    private static final Patch.Val PAUSE_TICKS = Patch.ofInt(27, "left drop", "pause_ticks", 3, "돌고 나서 떨어지기 전 멈춤 (0.15초)");
    private static final Patch.Val MAX_HOVER = Patch.of(27, "passive", "max_hover", 2.0, "지면에서 날 수 있는 최대 높이");
    private static final Patch.Val WALK_SPEED = Patch.of(27, "passive", "walk_speed", 0.061, "22번과 같은 느린 걷기 속도");
    private static final Patch.Val FLY_SPEED = Patch.of(27, "passive", "fly_speed", 0.0725, "22번과 같은 느린 비행 속도");
    // ===== 여기까지 =====
    private static final double TIP_OFFSET = 1.9;           // 검 중심에서 칼끝까지 거리 (4배 크기 기준, 대략)
    private static final double AIM_RANGE = 40.0;           // 조준점 찾는 최대 거리
    private static final double DROP_START_SPEED = 3.2;     // 내리꽂히는 처음 속도 (블록/틱) — 예전의 8배
    private static final double DROP_ACCEL = 1.2;           // 내리꽂히는 가속 — 예전의 8배
    private static final float MODEL_FIX_DEG = -135f;       // 검 그림의 칼끝을 "앞"으로 맞추는 보정 (20번과 같음)
    // 패시브
    private static final float DEFAULT_WALK = 0.2f;
    private static final float DEFAULT_FLY = 0.1f;

    private enum Phase { FOLLOW, SPIN, PAUSE, DROP }

    private static final class Blade {
        WaterShot water;
        double dropRange;
        ItemDisplay display;
        ItemStack item;
        Phase phase = Phase.FOLLOW;
        Vector pos;          // 검 중심
        long createdAt;
        int phaseTicks;
        double dropSpeed;
        double refY;         // 조준한 바닥 높이 (바닥을 찾을 때 기준 — 천장·나뭇잎 위로 올라가지 않게)
        float yaw;
        final Set<UUID> hit = new HashSet<>();
        BukkitRunnable task;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, Blade> blades = new HashMap<>();
    private final Set<UUID> flightGranted = new HashSet<>();
    private final Set<UUID> tooHigh = new HashSet<>();
    private final Set<UUID> slowed = new HashSet<>();

    public Ability27_GiantSword(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 27;
    }

    @Override
    public String name() {
        return "대검 낙하";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        if (!AbilityUtil.isAttackCombo(manager, player)) return false;
        if (blades.containsKey(player.getUniqueId()) || !manager.isReady(player, Cool.AB)) return true;
        ItemStack hand = AbilityUtil.mainHand(player);
        if (!AbilityUtil.isSword(hand)) {
            manager.flashError(player, "검을 들고 있어야 합니다");
            return true;
        }
        summon(player, hand);
        return true;
    }

    /** 좌클릭 → 한 바퀴 돌고 내리꽂기 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Blade b = blades.get(player.getUniqueId());
        if (b == null) return false;
        if (b.phase == Phase.FOLLOW) startSpin(b);
        return true;
    }

    // =========================================================================
    // 큰 검
    // =========================================================================

    private void summon(Player player, ItemStack hand) {
        UUID uuid = player.getUniqueId();
        Blade b = new Blade();
        b.item = hand.clone();
        b.item.setAmount(1);
        b.createdAt = System.currentTimeMillis();
        b.yaw = player.getLocation().getYaw();

        b.refY = player.getLocation().getY();
        Location start = player.getLocation().add(AbilityUtil.horizontalForward(player).multiply(2));
        double ground0 = groundY(start.getWorld(), start.getX(), start.getZ(), b.refY);
        start.setY(hoverY(start.getWorld(), start.getX(), start.getZ(), ground0));
        b.pos = start.toVector();

        Location at = start.clone();
        at.setYaw(b.yaw);
        at.setPitch(90); // 칼끝이 아래
        b.display = player.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setItemStack(b.item);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(MODEL_FIX_DEG)),
                    new Vector3f(SWORD_SCALE, SWORD_SCALE, SWORD_SCALE), new Quaternionf()));
        });
        blades.put(uuid, b);
        player.getWorld().playSound(at, Sound.ITEM_TRIDENT_RETURN, 1.2f, 0.6f);
        player.getWorld().playSound(at, Sound.BLOCK_ANVIL_PLACE, 0.5f, 1.6f);

        b.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !b.display.isValid() || !b.display.getWorld().equals(p.getWorld())) {
                    remove(uuid, p != null);
                    return;
                }
                tick(p, b);
                plugin.getAbilityManager().showActionBar(p);
            }
        };
        b.task.runTaskTimer(plugin, 1L, 1L);
    }

    /** 조준점의 바닥 지점 (없으면 null) */
    private static Location aimPoint(Player p) {
        RayTraceResult r = p.getWorld().rayTraceBlocks(p.getEyeLocation(), p.getEyeLocation().getDirection(), AIM_RANGE,
                FluidCollisionMode.NEVER, true);
        if (r != null) return r.getHitPosition().toLocation(p.getWorld());
        return p.getEyeLocation().add(p.getEyeLocation().getDirection().multiply(AIM_RANGE));
    }

    /** (x, z) 의 바닥 높이 — 조준한 바닥 높이(refY) 조금 위에서부터 아래로 찾음 (천장·나뭇잎 위가 아니라 그 아래 바닥) */
    private static double groundY(World world, double x, double z, double refY) {
        Location g = AbilityUtil.groundBelow(new Location(world, x, refY + 1.5, z), 80);
        return g != null ? g.getY() : refY;
    }

    /** 검 중심 높이: 바닥 + 10m, 단 위에 천장이 있으면 그 아래로 */
    private static double hoverY(World world, double x, double z, double ground) {
        double want = ground + HOVER_HEIGHT.d();
        RayTraceResult ceiling = world.rayTraceBlocks(new Location(world, x, ground + 0.3, z), new Vector(0, 1, 0),
                HOVER_HEIGHT.d() + TIP_OFFSET + 0.5, FluidCollisionMode.NEVER, true);
        if (ceiling != null) want = Math.min(want, ceiling.getHitPosition().getY() - TIP_OFFSET - 0.3);
        return Math.max(ground + TIP_OFFSET + 0.3, want);
    }

    private double groundUnder(Blade b, World world) {
        return groundY(world, b.pos.getX(), b.pos.getZ(), b.refY);
    }

    private void tick(Player owner, Blade b) {
        World world = owner.getWorld();
        b.phaseTicks++;
        switch (b.phase) {
            case FOLLOW -> {
                if (System.currentTimeMillis() - b.createdAt >= AUTO_DROP_MS.l()) {
                    startSpin(b);
                    return;
                }
                Location aim = aimPoint(owner);
                b.refY = aim.getY();
                Vector to = new Vector(aim.getX() - b.pos.getX(), 0, aim.getZ() - b.pos.getZ());
                double mult = Math.min(FOLLOW_MULT_MAX.d(), FOLLOW_MULT_START.d() + FOLLOW_MULT_PER_SEC.d() * b.phaseTicks / 20.0);
                double speed = FOLLOW_SPEED.d() * mult;
                if (to.length() > speed) to.normalize().multiply(speed);
                b.pos.add(to);
                double wantY = hoverY(world, b.pos.getX(), b.pos.getZ(), groundUnder(b, world));
                b.pos.setY(b.pos.getY() + (wantY - b.pos.getY()) * 0.2);
                place(b, world, 90);
                if (b.phaseTicks % 4 == 0) {
                    Location tip = b.pos.toLocation(world).subtract(0, TIP_OFFSET, 0);
                    world.spawnParticle(Particle.END_ROD, tip, 1, 0.1, 0.1, 0.1, 0.005);
                    // 떨어질 자리 표시
                    Location ground = b.pos.toLocation(world);
                    ground.setY(groundUnder(b, world));
                    AbilityUtil.ring(ground, IMPACT_RADIUS.d(), new Particle.DustOptions(org.bukkit.Color.fromRGB(0xD0E8FF), 0.8f), 18);
                }
            }
            case SPIN -> {
                b.yaw += 360f / SPIN_TICKS.i();
                place(b, world, 90);
                world.spawnParticle(Particle.SWEEP_ATTACK, b.pos.toLocation(world), 1, 0.5, 0.5, 0.5, 0);
                if (b.phaseTicks >= SPIN_TICKS.i()) {
                    b.phase = Phase.PAUSE;
                    b.phaseTicks = 0;
                }
            }
            case PAUSE -> {
                if (b.phaseTicks >= PAUSE_TICKS.i()) {
                    b.phase = Phase.DROP;
                    b.phaseTicks = 0;
                    b.dropSpeed = DROP_START_SPEED;
                    b.dropRange = Math.max(0, b.pos.getY() - TIP_OFFSET - groundUnder(b, world));
                    b.water = new WaterShot(b.dropRange);
                    world.playSound(b.pos.toLocation(world), Sound.ITEM_TRIDENT_RIPTIDE_3, 1.0f, 0.8f);
                }
            }
            case DROP -> {
                double tipY = b.pos.getY() - TIP_OFFSET;
                double ground = groundUnder(b, world);
                double step = Math.min(b.dropSpeed * b.water.speed(), Math.max(0, tipY - ground));
                double fromTip = tipY, toTip = tipY - step;
                Vector from = b.pos.clone().setY(fromTip), to = b.pos.clone().setY(toTip);
                if (!b.water.advance(world, from, to) && (b.water.range() < b.dropRange || b.water.speed() < WaterShot.MIN_SPEED)) {
                    remove(owner.getUniqueId(), true);
                    return;
                }
                b.pos.setY(b.pos.getY() - step);
                b.dropSpeed += DROP_ACCEL;
                place(b, world, 90);
                damageColumn(owner, b, toTip, fromTip + TIP_OFFSET * 2);
                if (toTip <= ground + 0.01) impact(owner, b, ground);
            }
        }
    }

    private static void place(Blade b, World world, float pitch) {
        Location at = b.pos.toLocation(world);
        at.setYaw(b.yaw);
        at.setPitch(pitch);
        b.display.teleport(at);
    }

    private void startSpin(Blade b) {
        b.phase = Phase.SPIN;
        b.phaseTicks = 0;
        b.display.getWorld().playSound(b.display.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.2f, 0.5f);
    }

    /** 내려가는 검이 지나가는 기둥 안의 엔티티 */
    private void damageColumn(Player owner, Blade b, double bottom, double top) {
        World world = owner.getWorld();
        Location c = b.pos.toLocation(world);
        Location mid = c.clone();
        mid.setY((top + bottom) / 2);
        for (LivingEntity e : world.getNearbyLivingEntities(mid, PATH_RADIUS.d() + 1, (top - bottom) / 2 + 2, PATH_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            double dx = e.getLocation().getX() - c.getX(), dz = e.getLocation().getZ() - c.getZ();
            if (Math.sqrt(dx * dx + dz * dz) > PATH_RADIUS.d() + e.getWidth() / 2) continue;
            double y = e.getLocation().getY();
            if (y > top || y + e.getHeight() < bottom) continue;
            hit(owner, b, e, new Vector(0, -1, 0));
        }
    }

    private void impact(Player owner, Blade b, double groundY) {
        World world = owner.getWorld();
        Location at = new Location(world, b.pos.getX(), groundY, b.pos.getZ());
        for (LivingEntity e : world.getNearbyLivingEntities(at.clone().add(0, 1, 0), IMPACT_RADIUS.d() + 1, 2, IMPACT_RADIUS.d() + 1)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            if (AbilityUtil.distanceToBody(at.toVector().add(new Vector(0, 0.3, 0)), e) > IMPACT_RADIUS.d()) continue;
            Vector out = e.getLocation().toVector().subtract(at.toVector()).setY(0);
            hit(owner, b, e, out.lengthSquared() < 1e-6 ? new Vector(1, 0, 0) : out);
        }
        // 바닥 블록 파편 + 그 블록이 부서지는 소리 (블록을 못 찾으면 돌)
        Block below = at.clone().subtract(0, 0.5, 0).getBlock();
        org.bukkit.block.data.BlockData debris = below.getType().isAir() || !below.getType().isSolid()
                ? Material.STONE.createBlockData() : below.getBlockData();
        Sound breakSound;
        try {
            breakSound = debris.getSoundGroup().getBreakSound();
        } catch (Exception e) {
            breakSound = Sound.BLOCK_STONE_BREAK;
        }
        world.playSound(at, breakSound, 1.6f, 0.6f);
        world.playSound(at, breakSound, 1.2f, 0.9f);
        world.playSound(at, Sound.BLOCK_ANVIL_LAND, 0.8f, 0.5f);
        world.spawnParticle(Particle.BLOCK, at.clone().add(0, 0.3, 0), 120, 1.4, 0.3, 1.4, 0.4, debris);   // 튀는 파편
        world.spawnParticle(Particle.BLOCK, at.clone().add(0, 1.0, 0), 40, 0.6, 0.8, 0.6, 0.6, debris);
        world.spawnParticle(Particle.FALLING_DUST, at.clone().add(0, 1.5, 0), 25, 1.5, 0.8, 1.5, 0, debris);
        AbilityUtil.ring(at, IMPACT_RADIUS.d(), new Particle.DustOptions(org.bukkit.Color.fromRGB(0xFFFFFF), 1.2f), 28);

        // 꽂힌 검은 잠깐 남았다가 사라짐
        UUID uuid = owner.getUniqueId();
        if (b.task != null) b.task.cancel();
        blades.remove(uuid);
        ItemDisplay display = b.display;
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (display.isValid()) {
                display.getWorld().spawnParticle(Particle.CLOUD, display.getLocation(), 10, 0.3, 1.0, 0.3, 0.02);
                display.remove();
            }
        }, 20L);
        plugin.getAbilityManager().setCooldown(owner, Cool.AB, COOLDOWN.d());
    }

    private void hit(Player owner, Blade b, LivingEntity e, Vector push) {
        if (!b.hit.add(e.getUniqueId())) return;
        e.setNoDamageTicks(0);
        AbilityUtil.abilityDamage(e, swordDamage(owner, b.item, e) * DAMAGE_RATIO.d() * b.water.damage(), owner);
        int fire = b.item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_ASPECT);
        if (fire > 0) e.setFireTicks(Math.max(e.getFireTicks(), 80 * fire));
        int kb = b.item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.KNOCKBACK);
        if (kb > 0) Cc.push(e, Cc.Type.KNOCKBACK, AbilityUtil.knockback(push, 3.0 * kb, 0.3));
    }

    /** 검 피해 = 그 검의 무기 공격력 + 인챈트 추가 피해 + 플레이어 공격력(손에 든 무기 제외) — 20번과 같은 계산 */
    private static double swordDamage(Player owner, ItemStack item, LivingEntity target) {
        double weapon = 0;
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
        return Math.max(0, weapon) + StatBridge.getPureAttack(owner);
    }

    private void remove(UUID uuid, boolean cooldown) {
        Blade b = blades.remove(uuid);
        if (b == null) return;
        if (b.task != null) b.task.cancel();
        if (b.display != null) b.display.remove();
        Player p = plugin.getServer().getPlayer(uuid);
        if (p != null && cooldown) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
    }

    // =========================================================================
    // 패시브: 낮게 날기 + 느린 이동 (22번과 같은 방식, 높이만 2칸)
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        GameMode mode = player.getGameMode();
        if (mode == GameMode.SPECTATOR) return;

        slowed.add(uuid);
        boolean sprinting = player.isSprinting();
        float walk = sprinting ? (float) ((float) WALK_SPEED.d() / 1.3) : (float) WALK_SPEED.d();
        float fly = sprinting ? (float) FLY_SPEED.d() / 2f : (float) FLY_SPEED.d();
        if (Math.abs(player.getWalkSpeed() - walk) > 1e-4) player.setWalkSpeed(walk);
        if (Math.abs(player.getFlySpeed() - fly) > 1e-4) player.setFlySpeed(fly);

        double height = heightAboveGround(player);
        if (height > MAX_HOVER.d()) {
            if (player.getAllowFlight() && !tooHigh.contains(uuid)) {
                tooHigh.add(uuid);
                player.setFlying(false);
                player.setAllowFlight(false);
            }
            return;
        }
        if (tooHigh.remove(uuid) || !player.getAllowFlight()) {
            player.setAllowFlight(true);
            flightGranted.add(uuid);
            player.setFallDistance(0);
        }
        if (!player.isFlying()) player.setFlying(true);
    }

    /** 발밑에서 지면(단단한 블록·물·용암·가루눈)까지의 높이 */
    private static double heightAboveGround(Player player) {
        Location feet = player.getLocation();
        World world = feet.getWorld();
        int x = feet.getBlockX(), z = feet.getBlockZ();
        for (int y = feet.getBlockY(); y >= Math.max(world.getMinHeight(), feet.getBlockY() - 40); y--) {
            Block b = world.getBlockAt(x, y, z);
            if (b.isLiquid() || b.getType() == Material.POWDER_SNOW) return feet.getY() - (y + 1);
            if (!b.isPassable()) return feet.getY() - b.getBoundingBox().getMaxY();
        }
        return 99;
    }

    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (!event.isFlying() && owns(event.getPlayer())) event.setCancelled(true);
    }

    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Blade b = blades.get(player.getUniqueId());
        if (b != null) {
            if (b.phase == Phase.FOLLOW) {
                double left = Math.max(0, (AUTO_DROP_MS.l() - (System.currentTimeMillis() - b.createdAt)) / 1000.0);
                return Component.text("대검 " + Cool.format(left) + "s  좌클릭: 내리꽂기", NamedTextColor.AQUA);
            }
            return Component.text("대검 낙하!", NamedTextColor.WHITE);
        }
        double ab = manager.get(player, Cool.AB);
        if (ab <= 0) return null;
        return Component.text("대검 낙하 " + Cool.format(ab) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        remove(uuid, true);
        Player p = plugin.getServer().getPlayer(uuid);
        tooHigh.remove(uuid);
        if (p == null) {
            flightGranted.remove(uuid);
            slowed.remove(uuid);
            return;
        }
        if (slowed.remove(uuid)) {
            p.setWalkSpeed(DEFAULT_WALK);
            p.setFlySpeed(DEFAULT_FLY);
        }
        if (flightGranted.remove(uuid)) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }
}
