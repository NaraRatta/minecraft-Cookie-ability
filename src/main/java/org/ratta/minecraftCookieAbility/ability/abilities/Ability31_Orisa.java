package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.title.Title;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCreativeEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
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

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 31번 - 오리사
 *   [창을 들고 F] 투창: 손의 창이 인벤토리에서 사라지고(그 칸은 잠김), 화면 오른쪽 위에 창이 나타났다가 0.5초 뒤 바라보는 방향으로 날아감.
 *       20m 는 일직선, 그 뒤로는 곡선을 그리며 떨어짐. 적을 관통하고, 블록에 닿으면 꽂힘.
 *       피해 = 순수 공격력 80% + 창 인챈트(날카로움·강타·살충) + 같은 등급 검의 공격력
 *       맞은 대상은 6m + 마법 15당 1m 넉백, 밀려나다 벽에 부딪히면 공격력 40% 추가 피해
 *       18초 뒤(기술가속 적용) 창이 날아서 돌아오고 원래 칸으로 들어감. 그동안 그 칸에는 다른 아이템을 넣을 수 없음.
 *       게임을 나가면 꽂힌 창은 사라지고, 다시 들어오면 18초 뒤에 돌아옴.
 *   [창을 들고 Q] 바라보는 방향으로 7m + 마법 20당 1m 돌진 (그 창은 버려지지 않음). 쿨타임 cool_ac 20초
 *   (2026-11-28 : 앉기 + F 궁극기 (0% → 500% 내리꽂기) 삭제 — 버그가 심해 사용자 요청)
 */
public class Ability31_Orisa implements Ability, Listener {

    // ===== 수치 설정 =====
    private static final int HOLD_TICKS = 10;               // 화면 오른쪽 위에 떠 있는 시간 (0.5초)
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val PURE_RATIO = Patch.of(31, "F spear", "pure_ratio", 0.8, "순수 공격력 80%");
    private static final Patch.Val WALL_RATIO = Patch.of(31, "F spear", "wall_ratio", 0.4, "벽 충돌 추가 피해 = 공격력 40%");
    private static final Patch.Val KNOCKBACK = Patch.of(31, "F spear", "knockback", 6.0, "넉백 6m");
    private static final Patch.Val KNOCKBACK_PER_AP = Patch.ofInt(31, "F spear", "knockback_per_ap", 15, "마법 15당 +1m");
    private static final Patch.Val RETURN_SECONDS = Patch.of(31, "F spear", "return_seconds", 18.0, "창이 돌아오기까지 (기술가속 적용)");
    private static final Patch.Val THROW_SPEED = Patch.of(31, "F spear", "throw_speed", 1.6, "날아가는 속도 (블록/틱)");
    private static final Patch.Val STRAIGHT_DISTANCE = Patch.of(31, "F spear", "straight_distance", 20.0, "일직선으로 날아가는 거리");
    private static final Patch.Val MAX_TRAVEL = Patch.of(31, "F spear", "max_travel", 120.0, "MAX_TRAVEL");
    private static final Patch.Val HIT_RADIUS = Patch.of(31, "F spear", "hit_radius", 0.6, "HIT_RADIUS");
    private static final Patch.Val LUNGE_COOLDOWN = Patch.of(31, "Q lunge", "lunge_cooldown", 20.0, "Q 쿨타임 (cool_ac)");
    private static final Patch.Val LUNGE_BASE = Patch.of(31, "Q lunge", "lunge_base", 7.0, "Q 돌진 거리 7m");
    private static final Patch.Val LUNGE_PER_AP = Patch.ofInt(31, "Q lunge", "lunge_per_ap", 20, "마법 20당 +1m");
    // ===== 여기까지 =====
    private static final double GRAVITY = 0.06;             // 그 뒤 떨어지는 힘
    private static final int WALL_CHECK_TICKS = 25;         // 넉백 후 벽 충돌을 확인하는 시간
    private static final double RETURN_SPEED = 2.0;
    private static final int LUNGE_TICKS = 6;               // 돌진에 걸리는 틱 (매 틱 속도를 줘서 땅 마찰에 안 막힘)
    /** 창 그림은 검과 반대쪽 대각선으로 그려져 있어서, 창끝이 "앞"(진행 방향)을 향하게 맞추는 보정 각도.
     *  날아갈 때 창끝이 뒤를 향하면 135 로 바꾸면 됨 */
    private static final float SPEAR_FIX_DEG = -45f;
    private static final long GUI_DROP_WINDOW_MS = 100;

    private enum Phase { HOLD, FLYING, STUCK, RETURNING }

    private static final class Javelin {
        WaterShot water, returnWater;
        ItemStack item;
        ItemDisplay display;
        Phase phase = Phase.HOLD;
        Vector pos;
        Vector vel;
        double travelled;
        int ticks;
        long returnAt;
        final Set<UUID> hit = new HashSet<>();
        BukkitRunnable task;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey placeholderKey;
    private final Map<UUID, Javelin> javelins = new HashMap<>();
    /** 나갔다 들어와서 창이 돌아오길 기다리는 중 (돌아오는 시각) */
    private final Map<UUID, Long> offlineReturn = new HashMap<>();
    private final Map<UUID, Long> lastInventoryClick = new HashMap<>();
    private final Set<UUID> quitting = new HashSet<>();
    private final Set<UUID> noFall = new HashSet<>();

    public Ability31_Orisa(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.placeholderKey = new NamespacedKey(plugin, "ability31_placeholder");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 31;
    }

    @Override
    public String name() {
        return "오리사";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private static boolean isSpear(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SPEAR");
    }

    private boolean isPlaceholder(ItemStack item) {
        if (item == null || item.getType() != Material.BARRIER || !item.hasItemMeta()) return false;
        return item.getItemMeta().getPersistentDataContainer().has(placeholderKey, PersistentDataType.STRING);
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        // 창을 들고 F → 투창
        if (!isSpear(AbilityUtil.mainHand(player))) return false;
        if (javelins.containsKey(uuid) || offlineReturn.containsKey(uuid)) return true;
        throwJavelin(player);
        return true;
    }

    // =========================================================================
    // 투창
    // =========================================================================

    private void throwJavelin(Player player) {
        UUID uuid = player.getUniqueId();
        PlayerInventory inv = player.getInventory();
        int slot = inv.getHeldItemSlot();
        ItemStack spear = inv.getItem(slot).clone();
        inv.setItem(slot, makePlaceholder(spear));

        Javelin j = new Javelin();
        j.item = spear;
        j.returnAt = System.currentTimeMillis() + returnMillis(player);
        j.pos = holdPosition(player);
        j.display = player.getWorld().spawn(j.pos.toLocation(player.getWorld()), ItemDisplay.class, d -> {
            ItemStack look = spear.clone();
            look.setAmount(1);
            d.setItemStack(look);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(),
                    new Quaternionf().rotateY((float) Math.toRadians(-90)).rotateZ((float) Math.toRadians(SPEAR_FIX_DEG)),
                    new Vector3f(1.2f, 1.2f, 1.2f), new Quaternionf()));
        });
        javelins.put(uuid, j);
        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 0.8f, 1.4f);

        j.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !j.display.isValid()) {
                    j.display.remove();
                    cancel();
                    return;
                }
                tickJavelin(p, j);
                plugin.getAbilityManager().showActionBar(p);
            }
        };
        j.task.runTaskTimer(plugin, 1L, 1L);
    }

    private long returnMillis(Player player) {
        double haste = Math.max(-50, Math.min(90, StatBridge.getSkillHaste(player)));
        return (long) (RETURN_SECONDS.d() * (1 - haste / 100.0) * 1000);
    }

    /** 화면 기준 오른쪽 위 */
    private static Vector holdPosition(Player p) {
        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection();
        Vector right = AbilityUtil.horizontalRight(p);
        Vector up = right.clone().crossProduct(look).normalize();
        return eye.toVector().add(look.clone().multiply(0.9)).add(right.multiply(0.55)).add(up.multiply(0.45));
    }

    private void tickJavelin(Player owner, Javelin j) {
        World world = owner.getWorld();
        j.ticks++;
        switch (j.phase) {
            case HOLD -> {
                j.pos = holdPosition(owner);
                place(j, owner.getEyeLocation().getDirection(), world);
                if (j.ticks >= HOLD_TICKS) {
                    j.phase = Phase.FLYING;
                    j.water = new WaterShot(MAX_TRAVEL.d());
                    double af = AbilityUtil.arcSlow(owner);   // 곡사 = 공격속도 (2026-12-01)
                    AbilityUtil.setArc(j, af);
                    j.vel = owner.getEyeLocation().getDirection().multiply(THROW_SPEED.d() / af);
                    world.playSound(owner.getLocation(), Sound.ITEM_TRIDENT_THROW, 1.0f, 0.9f);
                }
            }
            case FLYING -> {
                if (j.travelled > STRAIGHT_DISTANCE.d()) j.vel.add(new Vector(0, -GRAVITY * AbilityUtil.arcOf(j), 0));
                Vector move = j.vel.clone().multiply(j.water.speed());
                double len = move.length();
                RayTraceResult wall = world.rayTraceBlocks(j.pos.toLocation(world), j.vel, len, FluidCollisionMode.NEVER, true);
                Vector next = wall != null ? wall.getHitPosition() : j.pos.clone().add(move);
                boolean active = j.water.advance(world, j.pos, next);
                if (!active && j.water.speed() < WaterShot.MIN_SPEED) {
                    finishReturn(owner, j);
                    return;
                }
                boolean shortened = !active && j.water.range() < MAX_TRAVEL.d();
                if (!shortened) pierce(owner, j, j.pos.clone(), next);
                j.travelled += next.distance(j.pos);
                j.pos = next;
                place(j, j.vel, world);
                if (j.ticks % 2 == 0) world.spawnParticle(Particle.CRIT, j.pos.toLocation(world), 1, 0.05, 0.05, 0.05, 0);
                if (shortened || wall != null || j.travelled > MAX_TRAVEL.d() || j.pos.getY() < world.getMinHeight()) {
                    j.phase = Phase.STUCK;
                    world.playSound(j.pos.toLocation(world), Sound.ITEM_TRIDENT_HIT_GROUND, 1.0f, 0.9f);
                }
            }
            case STUCK -> { }
            case RETURNING -> {
                Vector target = owner.getEyeLocation().toVector().subtract(new Vector(0, 0.4, 0));
                Vector to = target.clone().subtract(j.pos);
                double speed = RETURN_SPEED * j.water.speed() * j.returnWater.speed();
                if (to.length() <= speed || !owner.getWorld().equals(j.display.getWorld())) {
                    finishReturn(owner, j);
                    return;
                }
                Vector step = to.normalize().multiply(speed);
                Vector next = j.pos.clone().add(step);
                if (!j.returnWater.advance(world, j.pos, next) || j.water.speed() * j.returnWater.speed() < WaterShot.MIN_SPEED) {
                    finishReturn(owner, j);
                    return;
                }
                j.pos = next;
                place(j, step, world);
                return;
            }
        }
        if (j.phase != Phase.HOLD && System.currentTimeMillis() >= j.returnAt) {
            j.phase = Phase.RETURNING;
            j.returnWater = new WaterShot(MAX_TRAVEL.d() + owner.getEyeLocation().toVector().distance(j.pos));
            world.playSound(j.pos.toLocation(world), Sound.ITEM_TRIDENT_RETURN, 1.0f, 1.0f);
        }
    }

    private static void place(Javelin j, Vector facing, World world) {
        Location at = j.pos.toLocation(world);
        if (facing.lengthSquared() > 1e-6) at.setDirection(facing);
        j.display.teleport(at);
    }

    /** 관통: 지나간 구간의 적마다 1번 */
    private void pierce(Player owner, Javelin j, Vector from, Vector to) {
        World world = owner.getWorld();
        Vector mid = from.clone().add(to).multiply(0.5);
        double reach = from.distance(to) / 2 + HIT_RADIUS.d() + 1;
        Vector dir = to.clone().subtract(from).setY(0);
        if (dir.lengthSquared() < 1e-6) dir = AbilityUtil.horizontalForward(owner);
        double knock = KNOCKBACK.d() + Math.floor(StatBridge.getMagic(owner) / KNOCKBACK_PER_AP.i());
        for (LivingEntity e : world.getNearbyLivingEntities(mid.toLocation(world), reach)) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > HIT_RADIUS.d()) continue;
            if (!j.hit.add(e.getUniqueId())) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, javelinDamage(owner, j.item, e) * j.water.damage(), owner, AbilityUtil.Kind.PROJECTILE_EXTRA);
            // 던진 창 자체의 내구도 (한 번 던질 때 1, 날아가는 중에 부서지지는 않음)
            if (j.hit.size() == 1 && j.item.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable dm
                    && dm.getDamage() + 1 < (dm.hasMaxDamage() ? dm.getMaxDamage() : j.item.getType().getMaxDurability())) j.item = j.item.damage(1, owner);
            int fire = j.item.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.FIRE_ASPECT);
            if (fire > 0) e.setFireTicks(Math.max(e.getFireTicks(), 80 * fire));
            Vector knockDir = dir.clone().normalize();
            Cc.push(e, Cc.Type.KNOCKBACK, AbilityUtil.knockback(knockDir, knock, 0.3));
            watchWall(owner, e, knockDir, j.water.damage());
            world.playSound(e.getLocation(), Sound.ITEM_TRIDENT_HIT, 1.0f, 1.0f);
        }
    }

    /** 넉백으로 밀려나다 벽에 부딪히면 공격력 40% 추가 피해 (1번) */
    private void watchWall(Player owner, LivingEntity e, Vector dir, double damageMult) {
        UUID ownerId = owner.getUniqueId();
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(ownerId);
                if (p == null || !e.isValid() || e.isDead() || ++t > WALL_CHECK_TICKS) {
                    cancel();
                    return;
                }
                if (t < 2) return;
                if (!AbilityUtil.canFit(e.getWorld(), e.getBoundingBox(), dir.clone().multiply(0.35))) {
                    e.setNoDamageTicks(0);
                    AbilityUtil.abilityDamage(e, StatBridge.getAttackDamage(p) * WALL_RATIO.d() * damageMult, p);
                    e.getWorld().playSound(e.getLocation(), Sound.ENTITY_PLAYER_BIG_FALL, 1.0f, 0.7f);
                    e.getWorld().spawnParticle(Particle.CRIT, e.getLocation().add(0, 1, 0), 12, 0.3, 0.4, 0.3, 0.2);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 순수 공격력 80% + 창 인챈트 + 같은 등급 검의 공격력 */
    private static double javelinDamage(Player owner, ItemStack spear, LivingEntity target) {
        double damage = StatBridge.getPureAttack(owner) * PURE_RATIO.d();
        int sharp = spear.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SHARPNESS);
        if (sharp > 0) damage += 0.5 * sharp + 0.5;
        int smite = spear.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.SMITE);
        if (smite > 0 && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_SMITE.isTagged(target.getType())) damage += 2.5 * smite;
        int bane = spear.getEnchantmentLevel(org.bukkit.enchantments.Enchantment.BANE_OF_ARTHROPODS);
        if (bane > 0 && org.bukkit.Tag.ENTITY_TYPES_SENSITIVE_TO_BANE_OF_ARTHROPODS.isTagged(target.getType())) damage += 2.5 * bane;
        Material sword = Material.matchMaterial(spear.getType().name().replace("_SPEAR", "_SWORD"));
        if (sword != null) damage += weaponAttack(new ItemStack(sword));
        return Math.max(0, damage);
    }

    private static double weaponAttack(ItemStack item) {
        double sum = 0;
        io.papermc.paper.datacomponent.item.ItemAttributeModifiers mods =
                item.getData(io.papermc.paper.datacomponent.DataComponentTypes.ATTRIBUTE_MODIFIERS);
        if (mods == null) return 0;
        for (io.papermc.paper.datacomponent.item.ItemAttributeModifiers.Entry en : mods.modifiers()) {
            if (en.attribute() == org.bukkit.attribute.Attribute.ATTACK_DAMAGE
                    && en.modifier().getOperation() == org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER) {
                sum += en.modifier().getAmount();
            }
        }
        return sum;
    }

    private void finishReturn(Player owner, Javelin j) {
        if (j.task != null) j.task.cancel();
        j.display.remove();
        javelins.remove(owner.getUniqueId());
        restoreSpear(owner, j.item);
        owner.playSound(owner.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.0f, 1.2f);
    }

    // =========================================================================
    // 잠긴 칸 (자리 표시 아이템)
    // =========================================================================

    private ItemStack makePlaceholder(ItemStack spear) {
        ItemStack ph = new ItemStack(Material.BARRIER);
        ItemMeta meta = ph.getItemMeta();
        meta.displayName(Component.text("투창 회수 대기 중", NamedTextColor.GRAY));
        try {
            meta.setMaxStackSize(1);
        } catch (Exception ignored) {
            // 일부 버전에서 지원 안 하면 무시 (PDC 가 달라서 어차피 다른 아이템과 겹치지 않음)
        }
        meta.getPersistentDataContainer().set(placeholderKey, PersistentDataType.STRING,
                Base64.getEncoder().encodeToString(spear.serializeAsBytes()));
        ph.setItemMeta(meta);
        return ph;
    }

    /** 자리 표시 아이템이 있는 칸에 창을 되돌려 놓음 (칸이 없으면 인벤토리에 넣고, 꽉 차면 발밑에 떨굼) */
    private void restoreSpear(Player p, ItemStack spear) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (isPlaceholder(it)) {
                if (spear == null) spear = decode(it);
                inv.setItem(i, spear);
                return;
            }
        }
        if (spear == null) return;
        Map<Integer, ItemStack> left = inv.addItem(spear);
        for (ItemStack rest : left.values()) p.getWorld().dropItemNaturally(p.getLocation(), rest);
    }

    private ItemStack decode(ItemStack placeholder) {
        try {
            String raw = placeholder.getItemMeta().getPersistentDataContainer().get(placeholderKey, PersistentDataType.STRING);
            return raw == null ? null : ItemStack.deserializeBytes(Base64.getDecoder().decode(raw));
        } catch (Exception e) {
            return null;
        }
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInvClick(InventoryClickEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
        boolean locked = isPlaceholder(event.getCurrentItem()) || isPlaceholder(event.getCursor());
        if (!locked && event.getHotbarButton() >= 0 && event.getWhoClicked() instanceof Player p) {
            locked = isPlaceholder(p.getInventory().getItem(event.getHotbarButton()));
        }
        if (locked) event.setCancelled(true); // 잠긴 칸은 옮기거나 바꿀 수 없음
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onInvDrag(InventoryDragEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
        if (isPlaceholder(event.getOldCursor())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onCreative(InventoryCreativeEvent event) {
        lastInventoryClick.put(event.getWhoClicked().getUniqueId(), System.currentTimeMillis());
    }

    /** 잠긴 칸의 방벽은 설치·사용 불가 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(org.bukkit.event.block.BlockPlaceEvent event) {
        if (isPlaceholder(event.getItemInHand())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onUse(org.bukkit.event.player.PlayerInteractEvent event) {
        if (isPlaceholder(event.getItem())) event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (isPlaceholder(event.getMainHandItem()) || isPlaceholder(event.getOffHandItem())) event.setCancelled(true);
    }

    /** Q: 자리 표시 아이템은 못 버림 / 창을 들고 Q → 튕겨 나가기 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        ItemStack dropped = event.getItemDrop().getItemStack();
        if (isPlaceholder(dropped)) {
            event.setCancelled(true);
            return;
        }
        if (!owns(p) || !isSpear(dropped)) return;
        if (System.currentTimeMillis() - lastInventoryClick.getOrDefault(p.getUniqueId(), 0L) <= GUI_DROP_WINDOW_MS) return;
        event.setCancelled(true);
        AbilityManager manager = plugin.getAbilityManager();
        if (!manager.isReady(p, Cool.AC)) return;
        manager.setCooldown(p, Cool.AC, LUNGE_COOLDOWN.d());
        double distance = LUNGE_BASE.d() + Math.floor(StatBridge.getMagic(p) / LUNGE_PER_AP.i());
        Vector look = p.getEyeLocation().getDirection().normalize();
        Vector perTick = look.clone().multiply(distance / LUNGE_TICKS);
        UUID uuid = p.getUniqueId();
        noFall.add(uuid);
        new BukkitRunnable() {
            private int t = 0;

            @Override
            public void run() {
                Player q = plugin.getServer().getPlayer(uuid);
                if (q == null || t++ >= LUNGE_TICKS) {
                    cancel();
                    return;
                }
                Vector v = perTick.clone();
                if (t == 1) v.setY(Math.max(v.getY(), 0.25)); // 처음에 살짝 떠서 땅에 안 걸리게
                q.setVelocity(v);
                q.getWorld().spawnParticle(Particle.CLOUD, q.getLocation().add(0, 0.3, 0), 2, 0.2, 0.1, 0.2, 0.01);
            }
        }.runTaskTimer(plugin, 0L, 1L);
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_2, 1.0f, 1.2f);
        p.getWorld().spawnParticle(Particle.CLOUD, p.getLocation(), 10, 0.3, 0.2, 0.3, 0.03);
    }

    /** 죽으면 잠긴 칸 대신 원래 창이 떨어짐 */
    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        List<ItemStack> drops = event.getDrops();
        for (int i = 0; i < drops.size(); i++) {
            if (!isPlaceholder(drops.get(i))) continue;
            ItemStack spear = decode(drops.get(i));
            if (spear != null && !event.getKeepInventory()) drops.set(i, spear);
            else drops.remove(i--);
        }
        UUID uuid = event.getEntity().getUniqueId();
        Javelin j = javelins.remove(uuid);
        if (j != null) {
            if (j.task != null) j.task.cancel();
            j.display.remove();
        }
        offlineReturn.remove(uuid);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onQuit(PlayerQuitEvent event) {
        quitting.add(event.getPlayer().getUniqueId());
        lastInventoryClick.remove(event.getPlayer().getUniqueId());
    }

    /** 다시 들어오면: 잠긴 칸이 있으면 18초 뒤 창이 돌아옴 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        boolean has = false;
        for (ItemStack it : p.getInventory().getContents()) {
            if (isPlaceholder(it)) {
                has = true;
                break;
            }
        }
        if (!has) return;
        UUID uuid = p.getUniqueId();
        long at = System.currentTimeMillis() + returnMillis(p);
        offlineReturn.put(uuid, at);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            Long due = offlineReturn.get(uuid);
            if (due == null || due != at) return;
            offlineReturn.remove(uuid);
            Player q = plugin.getServer().getPlayer(uuid);
            if (q != null) {
                restoreSpear(q, null);
                q.playSound(q.getLocation(), Sound.ITEM_TRIDENT_RETURN, 1.0f, 1.0f);
            }
        }, returnMillis(p) / 50 + 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent event) {
        if (event.getCause() == EntityDamageEvent.DamageCause.FALL && noFall.remove(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (offlineReturn.containsKey(player.getUniqueId())) manager.showActionBar(player);
    }


    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        List<String> parts = new ArrayList<>();
        Javelin j = javelins.get(uuid);
        Long off = offlineReturn.get(uuid);
        if (j != null) parts.add("투창 회수 " + Cool.format(Math.max(0, (j.returnAt - now) / 1000.0)) + "s");
        else if (off != null) parts.add("투창 회수 " + Cool.format(Math.max(0, (off - now) / 1000.0)) + "s");
        double ac = manager.get(player, Cool.AC);
        if (ac > 0) parts.add("돌진 " + Cool.format(ac) + "s");
        if (parts.isEmpty()) return null;
        return Component.text(String.join("  |  ", parts), NamedTextColor.GRAY);
    }

    /** 캐릭터 전환 : 던진 창을 바로 돌려받고 떠남 (clear 와 같음) */
    @Override
    public void onCharacterLeave(Player player) {
        quitting.remove(player.getUniqueId());
        clear(player.getUniqueId());
    }

    @Override
    public void clear(UUID uuid) {
        Javelin j = javelins.remove(uuid);
        Player p = plugin.getServer().getPlayer(uuid);
        if (j != null) {
            if (j.task != null) j.task.cancel();
            j.display.remove(); // 맵에 꽂힌 창 제거
            // 나가는 게 아니라 능력이 바뀐 경우에는 창을 바로 돌려줌 (나간 경우에는 다시 들어오면 18초 뒤 돌아옴)
            if (p != null && !quitting.contains(uuid)) restoreSpear(p, j.item);
        } else if (p != null && !quitting.contains(uuid) && offlineReturn.containsKey(uuid)) {
            restoreSpear(p, null);
        }
        offlineReturn.remove(uuid);
        quitting.remove(uuid);
        noFall.remove(uuid);
    }
}
