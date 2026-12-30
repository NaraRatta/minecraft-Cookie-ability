package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.DamageLook;
import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
import com.destroystokyo.paper.entity.Pathfinder;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Wolf;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.HotbarStash;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 87번 - 조련사 (Claude, 2026-12-01)
 *   [앉기 + F] 그 자리에 늑대 (진짜 늑대, 기본 행동 없음 — 길찾기만 씀, 물에서는 직접 띄워 헤엄). 10초 동안 핫바가 전부 뼈다귀 → 좌클릭 · 우클릭 = 뼈다귀 던지기 (한 번에 2개까지)
 *        늑대는 땅에 떨어진 뼈다귀로 달려감 (던진 순서대로). 갈 수 없는 곳이면 실망하고 사라짐. 뼈다귀를 먹으면 그 자리에 앉음.
 *        두 번 던지거나 10초가 지나면 능력 끝 (핫바 복구) → 쿨타임 10초. 늑대 · 남은 뼈다귀는 그 쿨타임이 끝날 때까지 남음 (늑대가 먼저 사라지면 그때 쿨타임 시작).
 *   물기 : 늑대가 달리는 길 위 엔티티, 또는 앉아 있는 늑대 1m (3×3) 안에 들어온 엔티티를 물음 (한 번에 하나).
 *        물린 대상 = 늑대 입 앞에 붙어서 움직일 수 없음 (속박) + 늑대가 주인 쪽으로 최대 6초 끌고 옴 (속도 50%), 2초마다 물기 피해.
 *        물린 몹 (공격할 수 있는 몹, 플레이어 X) 은 늑대에게 어그로가 끌려 늑대를 공격. 11초 안에 뼈다귀에 못 닿으면 실망.
 *        늑대가 죽으면 바로 풀림. 무언가를 물었으면 그 뒤로는 뼈다귀를 물러 가지 않음 (끌고 온 뒤 그 자리에 앉음)
 *   주인이 앉아 있는 늑대 1m 안에 들어가면 신속 II 3초 (시전마다 한 번)
 */
public class Ability87_Tamer implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(87, "sit F", "cooldown", 10, "능력 (뼈다귀 핫바) 이 끝날 때부터. 늑대 · 뼈다귀는 쿨타임이 끝날 때까지 남음 (2026-12-01)");
    private static final Patch.Val WINDOW_MS = Patch.ofInt(87, "sit F", "window_ms", 10_000, "WINDOW_MS");
    private static final Patch.Val BONES = Patch.ofInt(87, "sit F", "bones", 2, "BONES");
    private static final Patch.Val THROW_SPEED = Patch.of(87, "sit F", "throw_speed", 0.9, "— 임의로 정한 값");
    private static final Patch.Val WOLF_SPEED = Patch.of(87, "wolf", "wolf_speed", 1.6, "길찾기 속도 배율 — 임의로 정한 값");
    private static final Patch.Val EAT_RANGE = Patch.of(87, "wolf", "eat_range", 1.3, "EAT_RANGE");
    private static final Patch.Val FETCH_GIVE_UP_MS = Patch.ofInt(87, "wolf", "fetch_give_up_ms", 11000, "뼈다귀로 달리기 시작해서 11초 안에 못 닿으면 실망 (2026-12-01)");
    private static final Patch.Val WOLF_HP = Patch.of(87, "wolf", "wolf_hp", 20, "주인 체력을 못 읽을 때 기준 (주인 20 → 15)");
    private static final Patch.Val WOLF_STAT_MULT = Patch.of(87, "wolf", "wolf_stat_mult", 0.75, "늑대 체력 · 방어력 = 주인의 75% (2026-12-02)");
    private static final Patch.Val BITE_DMG = Patch.of(87, "bite", "bite_dmg", 0.5, "물 때 공격력 50% — 임의로 정한 값");
    private static final Patch.Val BITE_GAP_MS = Patch.ofInt(87, "bite", "bite_gap_ms", 2000, "물고 있는 동안 2초마다 피해");
    private static final Patch.Val DRAG_MS = Patch.ofInt(87, "bite", "drag_ms", 6000, "최대 6초 끌고 옴 (2026-12-01)");
    private static final Patch.Val SIT_RANGE = Patch.of(87, "bite", "sit_range", 1.0, "앉은 늑대 3×3");
    private static final Patch.Val SPEED_TICKS = Patch.ofInt(87, "bite", "speed_ticks", 60, "SPEED_TICKS");
    // ===== 여기까지 =====
    private static final double THROW_LIFT = 0.25;   // — 임의로 정한 값
    private static final double FOLLOW_RANGE = 96;              // 길찾기 거리 (늑대 기본 16 이라 멀리 던지면 길을 못 찾았음)
    private static final double PATH_END_OK = 2.0;              // 길 끝이 뼈다귀에서 2m 안이면 갈 수 있는 걸로
    /** 물고 올 때 속도 50% — /rk-patch 값으로 매번 계산 */
    private static double dragSpeed() {
        return WOLF_SPEED.d() * 0.5;
    }

    private static final class Bone {
        Item item;
        boolean landed;
    }

    private static final class Run {
        Wolf wolf;
        long windowUntil;               // 뼈다귀 핫바 10초 끝
        long until = Long.MAX_VALUE;    // 늑대 · 뼈다귀 끝 = 쿨타임 끝 (핫바가 끝나야 정해짐)
        boolean cdStarted;
        boolean hotbar;                 // 뼈다귀 핫바 중
        ItemStack[] saved;
        int savedHeld;
        int thrown;
        final ArrayDeque<Bone> bones = new ArrayDeque<>();
        final List<Bone> allBones = new ArrayList<>();
        Bone fetching;
        long fetchSince, fetchGiveUp;
        boolean sitting;
        boolean bitSomething;
        LivingEntity bitten;
        long dragUntil, nextBite;
        boolean speedGiven;
        double atk;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey boneKey, wolfKey, thrownKey;
    private final HotbarStash hotbar;
    private final Map<UUID, Run> runs = new HashMap<>();

    public Ability87_Tamer(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.boneKey = new NamespacedKey(plugin, "tamer_bone");
        this.wolfKey = new NamespacedKey(plugin, "tamer_wolf");
        this.thrownKey = new NamespacedKey(plugin, "tamer_thrown");
        this.hotbar = new HotbarStash(plugin, "tamer_saved", "tamer_held", this::isBoneItem);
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
        return 87;
    }

    @Override
    public String name() {
        return "조련사";
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        Run r = runs.get(player.getUniqueId());
        if (r != null && r.hotbar) return true;              // 뼈다귀 중 F = 손 바꾸기 막기
        if (!AbilityUtil.isUtilCombo(player)) return false;
        if (r != null) return true;                           // 늑대가 아직 있음
        if (!manager.isReady(player, Cool.AB)) {
            manager.coolSound(player);                       // 쿨타임 = 소리만 (규칙 14)
            return true;
        }
        start(player, manager);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        return throwIfBone(player);
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Run r = runs.get(player.getUniqueId());
        if (r == null || !r.hotbar) return false;
        if (manager.isFreshRightClick(player)) throwBone(player, r);
        return true;
    }

    private boolean throwIfBone(Player p) {
        Run r = runs.get(p.getUniqueId());
        if (r == null || !r.hotbar) return false;
        throwBone(p, r);
        return true;
    }

    // =========================================================================
    // 시작 · 뼈다귀 · 끝
    // =========================================================================

    private boolean isBoneItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(boneKey, PersistentDataType.BYTE);
    }

    private ItemStack boneItem(int left) {
        ItemStack it = new ItemStack(Material.BONE, Math.max(1, left));
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("뼈다귀 (좌클릭 · 우클릭 = 던지기)", NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(boneKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    private static double attr(Player p, Attribute at, double def) {
        AttributeInstance i = p.getAttribute(at);
        return i == null ? def : i.getValue();
    }

    private void start(Player p, AbilityManager m) {
        Run r = new Run();
        r.windowUntil = System.currentTimeMillis() + WINDOW_MS.l();
        r.atk = StatBridge.getAttackDamage(p);
        Location at = p.getLocation();
        r.wolf = p.getWorld().spawn(at, Wolf.class, w -> {
            AbilityUtil.own(w, p);
            w.setPersistent(false);
            w.setRemoveWhenFarAway(false);
            w.setOwner(p);
            w.setAdult();
            // 체력 · 방어력 · 방어 강도 = 주인의 75% (2026-12-02)
            double hp = Math.max(1, attr(p, Attribute.MAX_HEALTH, WOLF_HP.d() / WOLF_STAT_MULT.d()) * WOLF_STAT_MULT.d());
            AttributeInstance a = w.getAttribute(Attribute.MAX_HEALTH);
            if (a != null) a.setBaseValue(hp);
            AttributeInstance ar = w.getAttribute(Attribute.ARMOR);
            if (ar != null) ar.setBaseValue(attr(p, Attribute.ARMOR, 0) * WOLF_STAT_MULT.d());
            AttributeInstance tg = w.getAttribute(Attribute.ARMOR_TOUGHNESS);
            if (tg != null) tg.setBaseValue(attr(p, Attribute.ARMOR_TOUGHNESS, 0) * WOLF_STAT_MULT.d());
            AttributeInstance fr = w.getAttribute(Attribute.FOLLOW_RANGE);
            if (fr != null) fr.setBaseValue(FOLLOW_RANGE);
            w.setHealth(hp);
            w.getPersistentDataContainer().set(wolfKey, PersistentDataType.STRING, p.getUniqueId().toString());
        });
        Bukkit.getMobGoals().removeAllGoals(r.wolf);           // 따라다니기 · 공격 같은 기본 행동 X (길찾기만)
        r.wolf.getPathfinder().setCanFloat(true);              // 물 위로 길 찾기 (2026-12-01)
        r.wolf.setSitting(true);
        r.sitting = true;
        // 핫바 = 뼈다귀
        r.saved = hotbar.save(p);
        r.savedHeld = p.getInventory().getHeldItemSlot();
        for (int i = 0; i < 9; i++) p.getInventory().setItem(i, boneItem(BONES.i()));
        r.hotbar = true;
        runs.put(p.getUniqueId(), r);
        p.getWorld().playSound(at, Sound.ENTITY_WOLF_AMBIENT, 1.2f, 1.0f);
        p.getWorld().spawnParticle(Particle.CLOUD, at.clone().add(0, 0.5, 0), 12, 0.4, 0.3, 0.4, 0.02);
        m.showActionBar(p);
    }

    private void throwBone(Player p, Run r) {
        if (r.thrown >= BONES.i()) return;
        r.thrown++;
        Location eye = p.getEyeLocation();
        Item it = p.getWorld().dropItem(eye.clone().add(eye.getDirection().multiply(0.5)), new ItemStack(Material.BONE), e -> {
            e.setCanPlayerPickup(false);
            e.setCanMobPickup(false);
            e.setUnlimitedLifetime(true);
            e.setPickupDelay(Integer.MAX_VALUE);
            e.setPersistent(false);
            e.getPersistentDataContainer().set(thrownKey, PersistentDataType.STRING, p.getUniqueId().toString());
        });
        it.setVelocity(eye.getDirection().normalize().multiply(THROW_SPEED.d()).add(new Vector(0, THROW_LIFT, 0)).multiply(1 / AbilityUtil.arcSlow(p)));   // 곡사 = 공격속도 (2026-12-01)
        Bone b = new Bone();
        b.item = it;
        r.bones.addLast(b);
        r.allBones.add(b);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_SNOWBALL_THROW, 1.0f, 0.8f);
        if (r.thrown >= BONES.i()) endHotbar(p, r);                // 두 번 던지면 능력 (핫바) 끝 — 늑대는 남음
        else for (int i = 0; i < 9; i++) if (isBoneItem(p.getInventory().getItem(i))) p.getInventory().getItem(i).setAmount(BONES.i() - r.thrown);
    }

    /** 능력 끝 (두 번 던짐 · 10초) : 핫바 복구 + 쿨타임 10초 시작, 늑대 · 뼈다귀는 쿨타임이 끝날 때까지 */
    private void endHotbar(Player p, Run r) {
        if (r.hotbar) {
            r.hotbar = false;
            if (p != null && p.isOnline()) hotbar.restore(p, r.saved, r.savedHeld);
            r.saved = null;
        }
        startCooldown(p, r);
    }

    private void startCooldown(Player p, Run r) {
        if (r.cdStarted) return;
        r.cdStarted = true;
        r.until = System.currentTimeMillis() + (long) (COOLDOWN.d() * 1000);
        if (p != null && p.isOnline()) {
            plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
            plugin.getAbilityManager().showActionBar(p);
        }
    }

    /** 끝 = 늑대 · 뼈다귀 없앰 + 쿨타임 시작 */
    private void finish(Player p, Run r, boolean poof) {
        endHotbar(p, r);
        release(r);
        if (r.wolf != null && r.wolf.isValid() && !r.wolf.isDead()) {
            if (poof) r.wolf.getWorld().spawnParticle(Particle.CLOUD, r.wolf.getLocation().add(0, 0.4, 0), 10, 0.3, 0.2, 0.3, 0.02);
            r.wolf.remove();
        }
        for (Bone b : r.allBones) if (b.item != null) b.item.remove();
        r.allBones.clear();
        r.bones.clear();
        if (p != null) {
            runs.remove(p.getUniqueId());
            startCooldown(p, r);                                  // 늑대가 먼저 사라진 경우 (쿨타임이 아직이면 지금부터)
            if (p.isOnline()) plugin.getAbilityManager().showActionBar(p);
        }
    }

    private void release(Run r) {
        r.bitten = null;
        r.dragUntil = 0;
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, Run> en : new HashMap<>(runs).entrySet()) {
            Run r = en.getValue();
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !p.isOnline() || p.isDead()) {
                finish(p, r, false);
                runs.remove(en.getKey());
                continue;
            }
            if (r.wolf == null || !r.wolf.isValid() || r.wolf.isDead()) {
                finish(p, r, false);
                continue;
            }
            if (r.hotbar && now >= r.windowUntil) endHotbar(p, r);
            boolean dragging = r.bitten != null && now < r.dragUntil;
            if (now >= r.until && !dragging) {
                finish(p, r, true);
                continue;
            }
            tickBones(r);
            swim(r);
            if (r.bitten != null) tickDrag(p, r, now);
            else if (!r.bitSomething) tickFetch(p, r, now);
            if (r.sitting && r.bitten == null) tickSitBite(p, r);
            if (r.bitten == null && !r.sitting && r.fetching == null) sit(r);
            if (r.wolf.getTarget() != null) r.wolf.setTarget(null);
        }
    }

    private void tickBones(Run r) {
        for (Bone b : r.allBones) {
            if (!b.landed && b.item.isValid() && b.item.isOnGround()) b.landed = true;
        }
    }

    /** 헤엄 : 기본 행동 (뜨기) 을 지웠으므로 물에 있으면 직접 띄움 (바닐라 뜨기와 같은 세기) */
    private static void swim(Run r) {
        if (!r.wolf.isInWater() && !r.wolf.isInLava()) return;
        if (r.sitting) r.wolf.setSitting(false);
        Vector v = r.wolf.getVelocity();
        if (v.getY() < 0.08) r.wolf.setVelocity(v.setY(Math.min(0.08, v.getY() + 0.06)));
    }

    private void sit(Run r) {
        if (r.wolf.isInWater()) {                                   // 물에선 앉지 않고 떠 있음
            r.wolf.getPathfinder().stopPathfinding();
            r.sitting = true;
            return;
        }
        r.wolf.getPathfinder().stopPathfinding();
        r.wolf.setSitting(true);
        r.sitting = true;
    }

    /** 땅에 떨어진 뼈다귀로 달려감 (던진 순서). 갈 수 없으면 실망하고 사라짐 */
    private void tickFetch(Player p, Run r, long now) {
        if (r.fetching == null) {
            Bone next = r.bones.peekFirst();
            if (next == null || !next.landed) return;
            if (!next.item.isValid()) {
                r.bones.pollFirst();
                return;
            }
            Pathfinder pf = r.wolf.getPathfinder();
            Pathfinder.PathResult path = pf.findPath(next.item.getLocation());
            if (!reachable(path, next.item.getLocation())) {
                disappoint(p, r);
                return;
            }
            r.bones.pollFirst();
            r.fetching = next;
            r.fetchSince = now;
            r.fetchGiveUp = now + FETCH_GIVE_UP_MS.l();
            r.wolf.setSitting(false);
            r.sitting = false;
            pf.moveTo(path, WOLF_SPEED.d());
            r.wolf.getWorld().playSound(r.wolf.getLocation(), Sound.ENTITY_WOLF_AMBIENT, 1.0f, 1.3f);
        }
        Bone b = r.fetching;
        if (b == null) return;
        if (!b.item.isValid()) {
            r.fetching = null;
            return;
        }
        if (r.wolf.getLocation().distance(b.item.getLocation()) <= EAT_RANGE.d()) {
            // 먹음
            r.wolf.getWorld().playSound(r.wolf.getLocation(), Sound.ENTITY_GENERIC_EAT, 1.0f, 1.2f);
            r.wolf.getWorld().spawnParticle(Particle.ITEM, b.item.getLocation().add(0, 0.2, 0), 8, 0.15, 0.1, 0.15, 0.05, new ItemStack(Material.BONE));
            b.item.remove();
            r.fetching = null;
            sit(r);
            return;
        }
        if (now > r.fetchGiveUp) {
            disappoint(p, r);
            return;
        }
        // 0.5초마다 길 다시 (먼 거리는 길이 중간에 끊기기도 함)
        if (!r.wolf.getPathfinder().hasPath() || (now - r.fetchSince) % 500 < 50) {
            Pathfinder.PathResult again = r.wolf.getPathfinder().findPath(b.item.getLocation());
            if (again != null) r.wolf.getPathfinder().moveTo(again, WOLF_SPEED.d());
        }
        // 달리는 길 위 엔티티 = 물기
        LivingEntity hit = firstTouching(p, r, r.wolf.getBoundingBox().expand(0.4, 0.2, 0.4));
        if (hit != null) bite(p, r, hit);
    }

    /** 갈 수 있는지 : 끝까지 닿거나, 길 끝이 뼈다귀에서 2m 안 */
    private static boolean reachable(Pathfinder.PathResult path, Location bone) {
        if (path == null) return false;
        if (path.canReachFinalPoint()) return true;
        Location end = path.getFinalPoint();
        return end != null && end.getWorld() == bone.getWorld() && end.distance(bone) <= PATH_END_OK;
    }

    private void disappoint(Player p, Run r) {
        World w = r.wolf.getWorld();
        w.playSound(r.wolf.getLocation(), Sound.ENTITY_WOLF_WHINE, 1.2f, 1.0f);
        w.spawnParticle(Particle.ANGRY_VILLAGER, r.wolf.getLocation().add(0, 1, 0), 3, 0.2, 0.2, 0.2, 0);
        p.sendActionBar(Component.text("늑대가 실망해서 떠났습니다", NamedTextColor.GRAY));
        finish(p, r, true);
    }

    private LivingEntity firstTouching(Player p, Run r, BoundingBox box) {
        for (Entity e : r.wolf.getWorld().getNearbyEntities(box)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(p, le) || le == r.wolf) continue;
            if (le.getPersistentDataContainer().has(wolfKey, PersistentDataType.STRING)) continue;
            if (AbilityUtil.isCcImmune(le)) continue;
            return le;
        }
        return null;
    }

    /** 앉아 있는 늑대 1m (3×3) : 엔티티 = 물기, 주인 = 신속 II 3초 (한 번) */
    private void tickSitBite(Player p, Run r) {
        Location c = r.wolf.getLocation();
        BoundingBox area = new BoundingBox(c.getX() - SIT_RANGE.d() - 0.5, c.getY() - 0.5, c.getZ() - SIT_RANGE.d() - 0.5,
                c.getX() + SIT_RANGE.d() + 0.5, c.getY() + 2.0, c.getZ() + SIT_RANGE.d() + 0.5);
        if (!r.speedGiven && p.getWorld() == r.wolf.getWorld() && p.getBoundingBox().overlaps(area)) {
            r.speedGiven = true;
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, SPEED_TICKS.i(), 1, false, true, true));
            p.playSound(p.getLocation(), Sound.ENTITY_WOLF_PANT, 1.0f, 1.2f);
        }
        LivingEntity hit = firstTouching(p, r, area);
        if (hit != null) bite(p, r, hit);
    }

    /** 물기 : 피해 + 4초 동안 늑대 입 앞에 붙여 주인 쪽으로 끌고 옴 */
    private void bite(Player p, Run r, LivingEntity le) {
        r.bitten = le;
        r.bitSomething = true;
        r.dragUntil = System.currentTimeMillis() + DRAG_MS.l();
        r.nextBite = System.currentTimeMillis() + BITE_GAP_MS.l();
        if (r.fetching != null) {
            r.bones.addFirst(r.fetching);                       // 물러 가던 뼈다귀는 그대로 둠 (다시 물러 가지 않음)
            r.fetching = null;
        }
        r.wolf.setSitting(false);
        r.sitting = false;
        le.setNoDamageTicks(0);
        try (var look = DamageLook.special(p)) {
            AbilityUtil.abilityDamage(le, r.atk * BITE_DMG.d(), p);
        }
        if (canFight(le)) ((Mob) le).setTarget(r.wolf);       // 공격할 수 있는 몹 = 늑대에게 어그로
        r.wolf.getWorld().playSound(le.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.2f, 1.0f);
        r.wolf.getWorld().spawnParticle(Particle.CRIT, le.getLocation().add(0, le.getHeight() / 2, 0), 10, 0.3, 0.3, 0.3, 0.2);
        if (le instanceof Player v) v.sendActionBar(Component.text("늑대에게 물렸습니다!", NamedTextColor.RED));
    }

    /** 공격할 수 있는 몹 (플레이어 제외) */
    private static boolean canFight(LivingEntity le) {
        return le instanceof Mob && !(le instanceof Player) && le.getAttribute(Attribute.ATTACK_DAMAGE) != null;
    }

    private void tickDrag(Player p, Run r, long now) {
        LivingEntity le = r.bitten;
        if (le.isDead() || !le.isValid() || le.getWorld() != r.wolf.getWorld() || now >= r.dragUntil || AbilityUtil.isCcImmune(le)) {
            release(r);
            sit(r);
            return;
        }
        // 늑대는 주인 쪽으로
        if (p.getWorld() == r.wolf.getWorld() && r.wolf.getLocation().distance(p.getLocation()) > 2.0) {
            if (now % 500 < 50 || !r.wolf.getPathfinder().hasPath()) r.wolf.getPathfinder().moveTo(p.getLocation(), dragSpeed());
        } else {
            r.wolf.getPathfinder().stopPathfinding();
        }
        // 물린 대상 = 늑대 입 앞에 고정 (속박)
        Vector f = r.wolf.getLocation().getDirection().setY(0);
        if (f.lengthSquared() < 1e-6) f = new Vector(0, 0, 1);
        Location mouth = r.wolf.getLocation().add(f.normalize().multiply(0.9));
        BoundingBox to = le.getBoundingBox().shift(mouth.toVector().subtract(le.getLocation().toVector()));
        if (le instanceof Player) {
            // 플레이어 = 순간이동 대신 입 쪽으로 당기는 속도 (매 틱 teleport 하면 화면이 고정됨, 2026-12-02)
            Vector pull = mouth.toVector().subtract(le.getLocation().toVector());
            if (pull.length() > 1.0) pull.normalize();
            Cc.push(le, Cc.Type.PULL, pull);
        } else {
            if (!le.getWorld().hasCollisionsIn(to)) {
                mouth.setYaw(le.getLocation().getYaw());
                mouth.setPitch(le.getLocation().getPitch());
                le.teleport(mouth);
            }
            Cc.push(le, Cc.Type.HOLD, new Vector());
        }
        le.setFallDistance(0);
        if (canFight(le) && ((Mob) le).getTarget() != r.wolf) ((Mob) le).setTarget(r.wolf);   // 물린 몹은 늑대를 먼저
        if (now >= r.nextBite) {                                // 2초마다 물기 피해
            r.nextBite = now + BITE_GAP_MS.l();
            le.setNoDamageTicks(0);
            try (var look = DamageLook.special(p)) {
                AbilityUtil.abilityDamage(le, r.atk * BITE_DMG.d(), p, AbilityUtil.Kind.EXTRA);
            }
            r.wolf.getWorld().playSound(le.getLocation(), Sound.ENTITY_WOLF_GROWL, 1.0f, 1.2f);
        }
        if (now % 500 < 50) r.wolf.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, le.getLocation().add(0, le.getHeight(), 0), 1, 0.1, 0.1, 0.1, 0);
    }

    // =========================================================================
    // 늑대 · 뼈다귀 보호
    // =========================================================================

    private boolean isOurWolf(Entity e) {
        return e instanceof Wolf && e.getPersistentDataContainer().has(wolfKey, PersistentDataType.STRING);
    }

    /** 늑대는 스스로 노리지 않음 */
    @EventHandler(ignoreCancelled = true)
    public void onWolfTarget(EntityTargetEvent event) {
        if (isOurWolf(event.getEntity())) event.setCancelled(true);
    }

    /** 주인이 때린 피해 X */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onWolfHit(EntityDamageByEntityEvent event) {
        if (!isOurWolf(event.getEntity())) return;
        Entity src = event.getDamager();
        if (src instanceof Projectile pr && pr.getShooter() instanceof Entity sh) src = sh;
        String owner = event.getEntity().getPersistentDataContainer().get(wolfKey, PersistentDataType.STRING);
        if (src.getUniqueId().toString().equals(owner)) event.setCancelled(true);
    }

    /** 늑대가 죽으면 물린 대상 바로 풀림 + 끝 */
    @EventHandler
    public void onWolfDeath(EntityDeathEvent event) {
        if (!isOurWolf(event.getEntity())) return;
        event.getDrops().clear();
        event.setDroppedExp(0);
        for (Map.Entry<UUID, Run> en : new HashMap<>(runs).entrySet()) {
            if (en.getValue().wolf == event.getEntity()) {
                Player p = Bukkit.getPlayer(en.getKey());
                Run r = en.getValue();
                release(r);
                Bukkit.getScheduler().runTask(plugin, () -> finish(p, r, false));
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBonePickup(EntityPickupItemEvent event) {
        if (event.getItem().getPersistentDataContainer().has(thrownKey, PersistentDataType.STRING)) event.setCancelled(true);
    }

    // ----- 뼈다귀 핫바 보호 -----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBoneDrop(PlayerDropItemEvent event) {
        if (isBoneItem(event.getItemDrop().getItemStack())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBoneClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isBoneItem(event.getCurrentItem()) || isBoneItem(event.getCursor())) event.setCancelled(true);
        if (event.getHotbarButton() >= 0 && isBoneItem(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBoneUse(PlayerInteractEvent event) {
        if (isBoneItem(event.getItem())) {
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onOwnerDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        event.getDrops().removeIf(this::isBoneItem);
        Run r = runs.get(p.getUniqueId());
        if (r == null || !r.hotbar) return;
        r.hotbar = false;
        if (event.getKeepInventory()) {
            ItemStack[] saved = r.saved;
            int held = r.savedHeld;
            Bukkit.getScheduler().runTask(plugin, () -> hotbar.restore(p, saved, held));
        } else {
            if (r.saved != null) for (ItemStack it : r.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
            for (int i = 0; i < 9; i++) if (isBoneItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
            hotbar.clearPdc(p);
        }
        r.saved = null;
    }

    @EventHandler
    public void onOwnerJoin(PlayerJoinEvent event) {
        hotbar.restoreOnJoin(event.getPlayer());
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Run r = runs.get(player.getUniqueId());
        Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
        long now = System.currentTimeMillis();
        if (r != null) {
            long end = r.hotbar ? r.windowUntil : r.until;
            Component c = Component.text((r.hotbar ? "뼈다귀 " : "늑대 ") + Cool.format(Math.max(0, (end - now) / 1000.0)) + "s", NamedTextColor.GOLD);
            if (r.hotbar) c = c.append(sep).append(Component.text("뼈다귀 " + (BONES.i() - r.thrown), NamedTextColor.WHITE));
            String st = r.bitten != null ? "물고 끌어오는 중" : r.fetching != null ? "뼈다귀로 달리는 중" : "앉아 있음";
            return c.append(sep).append(Component.text(st, r.bitten != null ? NamedTextColor.RED : NamedTextColor.GRAY));
        }
        double cd = manager.get(player, Cool.AB);
        return cd > 0 ? Component.text("늑대 " + Cool.format(cd) + "s", NamedTextColor.GRAY) : null;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void clear(UUID uuid) {
        Run r = runs.remove(uuid);
        if (r != null) {
            Player p = Bukkit.getPlayer(uuid);
            endHotbar(p, r);
            release(r);
            if (r.wolf != null && r.wolf.isValid()) r.wolf.remove();
            for (Bone b : r.allBones) if (b.item != null) b.item.remove();
        }
    }

    @Override
    public void onQuit(UUID uuid) {
        clear(uuid);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(runs.keySet())) clear(id);
    }
}
