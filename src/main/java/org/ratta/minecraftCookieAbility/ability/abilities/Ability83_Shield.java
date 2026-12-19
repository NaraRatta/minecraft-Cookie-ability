package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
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
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 83번 - 방패 수호자 (이름은 임의로 정함)
 *
 * 패시브 : 피해를 주면 (기술 피해 포함) 최대 체력 5% (최소 1) 회복. 1초에 한 번
 *
 * [앉기 + F] 왼손에 능력 방패를 줌 (버리거나 상자 등에 넣으려 하면 사라짐). 왼손에 아이템이 있으면 안 됨
 *
 * 방패를 우클릭으로 들어 올리고 있는 동안만 (왼손 · 오른손 상관없이, 2026-11-26 사용자 요청) :
 *   Q 강화하기 : 10초 동안 흡수 (최대 체력 50%) + 이동 속도 +40% + 패시브가 1초마다 저절로 발동 (해석). 쿨타임 30초 (cool_ab, 쓸 때부터)
 *               ⚠ Q 는 주 손에 아이템이 있어야 서버에 신호가 옴 (빈손이면 게임이 신호를 안 보냄)
 *   달리기 방패밀기 : 정면 9m 돌진, 부딪힌 대상 공격력 100% + 속박 2초 (첫 충돌에서 멈춤). 쿨타임 10초 (cool_ac)
 *   F 방패던지기 : 부메랑 (초속 30m) 1초 날아갔다가 내 쪽으로 돌아옴. 맞은 대상 공격력 100% (가는 길 · 오는 길 각각 한 번)
 *               쿨타임 6초 (cool_ps) — 임의로 정한 값
 *
 * 규칙 (2026-11-26) : 쿨타임 중 누르면 자막 없이 소리로만 알림
 */
public class Ability83_Shield implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val HEAL_RATIO = Patch.of(83, "passive", "heal_ratio", 0.05, "HEAL_RATIO");
    private static final Patch.Val HEAL_GAP_MS = Patch.ofInt(83, "passive", "heal_gap_ms", 1000, "HEAL_GAP_MS");
    private static final Patch.Val BUFF_COOLDOWN = Patch.of(83, "shield Q", "buff_cooldown", 30, "BUFF_COOLDOWN");
    private static final Patch.Val BUFF_MS = Patch.ofInt(83, "shield Q", "buff_ms", 10000, "BUFF_MS");
    private static final Patch.Val BUFF_ABSORB = Patch.of(83, "shield Q", "buff_absorb", 0.5, "BUFF_ABSORB");
    private static final Patch.Val BUFF_SPEED = Patch.of(83, "shield Q", "buff_speed", 1.4, "BUFF_SPEED");
    private static final Patch.Val PUSH_COOLDOWN = Patch.of(83, "shield sprint push", "push_cooldown", 10, "PUSH_COOLDOWN");
    private static final Patch.Val PUSH_DIST = Patch.of(83, "shield sprint push", "push_dist", 9, "PUSH_DIST");
    private static final Patch.Val PUSH_TICKS = Patch.ofInt(83, "shield sprint push", "push_ticks", 9, "0.45초 (초속 20m) — 임의로 정한 값");
    private static final Patch.Val PUSH_DMG = Patch.of(83, "shield sprint push", "push_dmg", 1.0, "PUSH_DMG");
    private static final Patch.Val PUSH_ROOT_MS = Patch.ofInt(83, "shield sprint push", "push_root_ms", 2000, "PUSH_ROOT_MS");
    private static final Patch.Val THROW_COOLDOWN = Patch.of(83, "shield F throw", "throw_cooldown", 6, "— 임의로 정한 값");
    private static final Patch.Val THROW_DMG = Patch.of(83, "shield F throw", "throw_dmg", 1.0, "THROW_DMG");
    private static final Patch.Val THROW_SPEED = Patch.of(83, "shield F throw", "throw_speed", 30.0 / 20, "블록/틱");
    private static final Patch.Val THROW_OUT_TICKS = Patch.ofInt(83, "shield F throw", "throw_out_ticks", 20, "1초");
    private static final Patch.Val THROW_HIT_R = Patch.of(83, "shield F throw", "throw_hit_r", 0.9, "판정 반지름 — 임의로 정한 값");
    // ===== 여기까지 =====



    private static final int THROW_MAX_TICKS = 100;             // 돌아오는 데 최대 4초 — 임의로 정한 값

    private static final long INV_DROP_WINDOW_MS = 150;

    private static final class Thrown {
        final WaterShot water = new WaterShot(THROW_SPEED.d() * (THROW_MAX_TICKS + 1));
        ItemDisplay disp;
        Location pos;
        Vector dir;
        int tick;
        boolean back;
        final Set<UUID> hitOut = new HashSet<>();
        final Set<UUID> hitBack = new HashSet<>();
        float spin;
    }

    private static final class State {
        long lastHeal;
        long buffUntil;
        long nextAutoHeal;
        int pushTicks;
        Vector pushDir;
        boolean sprintPrev;
        Thrown thrown;
        long lastInvClick;
    }

    private final MinecraftCookieAbility plugin;
    private final NamespacedKey shieldKey, absorbKey;
    private final Map<UUID, State> states = new HashMap<>();

    public Ability83_Shield(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.shieldKey = new NamespacedKey(plugin, "shield83_item");
        this.absorbKey = new NamespacedKey(plugin, "shield83_absorb");
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 83;
    }

    @Override
    public String name() {
        return "방패 수호자";
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    /** 쿨타임 중 누름 → 소리만 (자막 X) */
    private void coolSound(Player p) {
        plugin.getAbilityManager().coolSound(p);
    }

    /** 방패를 우클릭으로 들어 올리고 있는 중 (왼손 · 오른손 상관없이) */
    private static boolean shieldUp(Player p) {
        if (!p.isHandRaised()) return false;
        ItemStack active = p.getActiveItem();
        return active != null && active.getType() == Material.SHIELD;
    }

    private static double maxHp(Player p) {
        AttributeInstance a = p.getAttribute(Attribute.MAX_HEALTH);
        return a == null ? 20 : a.getValue();
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (AbilityUtil.isUtilCombo(p)) {
            giveShield(p);
            return true;
        }
        if (!shieldUp(p)) return false;
        State s = state(p);
        if (s.thrown != null) return true;
        if (!m.isReady(p, Cool.PS)) {
            coolSound(p);
            return true;
        }
        throwShield(p, s);
        m.setCooldown(p, Cool.PS, THROW_COOLDOWN.d());
        m.showActionBar(p);
        return true;
    }

    private void giveShield(Player p) {
        PlayerInventory inv = p.getInventory();
        ItemStack off = inv.getItemInOffHand();
        if (isOurShield(off)) return;
        if (!off.getType().isAir()) {
            plugin.getAbilityManager().flash(p, Component.text("왼손에 아이템이 있어 발동되지 않습니다", NamedTextColor.RED), 1.5);
            return;
        }
        inv.setItemInOffHand(makeShield());
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1.0f, 1.0f);
    }

    private ItemStack makeShield() {
        ItemStack it = new ItemStack(Material.SHIELD);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text("수호자의 방패", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        meta.setUnbreakable(true);
        meta.getPersistentDataContainer().set(shieldKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    private boolean isOurShield(ItemStack it) {
        return it != null && it.getType() == Material.SHIELD && it.hasItemMeta()
                && it.getItemMeta().getPersistentDataContainer().has(shieldKey, PersistentDataType.BYTE);
    }

    /** Q : 방패를 들고 있으면 강화 (아이템은 안 버림) / 능력 방패를 버리면 사라짐 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        Player p = event.getPlayer();
        ItemStack dropped = event.getItemDrop().getItemStack();
        State s = states.get(p.getUniqueId());
        boolean fromInventory = s != null && System.currentTimeMillis() - s.lastInvClick <= INV_DROP_WINDOW_MS;
        if (owns(p) && !fromInventory && shieldUp(p)) {
            event.setCancelled(true);
            empower(p);
            return;
        }
        if (isOurShield(dropped)) {
            event.getItemDrop().remove();
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.6f, 1.4f);
        }
    }

    private void empower(Player p) {
        AbilityManager m = plugin.getAbilityManager();
        State s = state(p);
        if (!m.isReady(p, Cool.AB)) {
            coolSound(p);
            return;
        }
        long now = System.currentTimeMillis();
        s.buffUntil = now + BUFF_MS.l();
        s.nextAutoHeal = now;
        double amount = maxHp(p) * BUFF_ABSORB.d();
        AttributeInstance maxAbs = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (maxAbs != null) {
            maxAbs.removeModifier(absorbKey);
            maxAbs.addModifier(new AttributeModifier(absorbKey, amount, AttributeModifier.Operation.ADD_NUMBER));
        }
        p.setAbsorptionAmount(Math.max(p.getAbsorptionAmount(), amount));
        PlayerSpeed.set(p, "shield83_buff", BUFF_SPEED.d(), 1.0, false);
        m.setCooldown(p, Cool.AB, BUFF_COOLDOWN.d());
        World w = p.getWorld();
        w.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_NETHERITE, 1.0f, 0.8f);
        w.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.6f, 1.6f);
        w.spawnParticle(Particle.TOTEM_OF_UNDYING, p.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.2);
        m.showActionBar(p);
    }

    private void endBuff(Player p, State s) {
        s.buffUntil = 0;
        AttributeInstance maxAbs = p.getAttribute(Attribute.MAX_ABSORPTION);
        if (maxAbs != null) maxAbs.removeModifier(absorbKey);
        double cap = maxAbs == null ? 0 : maxAbs.getValue();
        if (p.getAbsorptionAmount() > cap) p.setAbsorptionAmount(cap);
        PlayerSpeed.clear(p, "shield83_buff");
    }

    // =========================================================================
    // 능력 방패 : 상자 등 다른 창에 넣으려 하면 사라짐
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null) s.lastInvClick = System.currentTimeMillis();
        Inventory top = event.getView().getTopInventory();
        boolean external = top.getType() != InventoryType.CRAFTING && top.getType() != InventoryType.PLAYER;
        if (!external) return;
        boolean inTop = event.getRawSlot() >= 0 && event.getRawSlot() < top.getSize();
        ItemStack cursor = event.getCursor(), current = event.getCurrentItem();
        boolean put = false;
        if (inTop && isOurShield(cursor)) put = true;                                   // 커서로 넣기
        if (!inTop && event.isShiftClick() && isOurShield(current)) put = true;         // 쉬프트로 옮기기
        if (inTop && (event.getClick() == ClickType.NUMBER_KEY)) {                       // 숫자키로 바꿔 넣기
            ItemStack hb = p.getInventory().getItem(event.getHotbarButton());
            if (isOurShield(hb)) {
                p.getInventory().setItem(event.getHotbarButton(), null);
                event.setCancelled(true);
                vanishSound(p);
                return;
            }
        }
        if (inTop && event.getClick() == ClickType.SWAP_OFFHAND && isOurShield(p.getInventory().getItemInOffHand())) {
            p.getInventory().setItemInOffHand(null);
            event.setCancelled(true);
            vanishSound(p);
            return;
        }
        if (!put) return;
        event.setCancelled(true);
        if (isOurShield(cursor)) p.setItemOnCursor(null);
        else if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY) event.setCurrentItem(null);
        vanishSound(p);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInvDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        Inventory top = event.getView().getTopInventory();
        if (top.getType() == InventoryType.CRAFTING || top.getType() == InventoryType.PLAYER) return;
        if (!isOurShield(event.getOldCursor())) return;
        boolean intoTop = false;
        for (int raw : event.getRawSlots()) if (raw < top.getSize()) intoTop = true;
        if (!intoTop) return;
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (isOurShield(p.getItemOnCursor())) p.setItemOnCursor(null);
        });
        vanishSound(p);
    }

    private static void vanishSound(Player p) {
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_BREAK, 0.6f, 1.4f);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isOurShield);
        State s = states.get(event.getEntity().getUniqueId());
        if (s != null) {
            endBuff(event.getEntity(), s);
            s.pushTicks = 0;
            removeThrown(s);
        }
    }

    // =========================================================================
    // 패시브 : 피해를 주면 회복
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeal(EntityDamageByEntityEvent event) {
        Entity dmg = event.getDamager();
        if (dmg instanceof Projectile pr && pr.getShooter() instanceof Player sh) dmg = sh;
        if (!(dmg instanceof Player p) || event.getEntity() == p || !owns(p)) return;
        if (!(event.getEntity() instanceof LivingEntity) || event.getFinalDamage() <= 0) return;
        heal(p, state(p));
    }

    private void heal(Player p, State s) {
        long now = System.currentTimeMillis();
        if (now - s.lastHeal < HEAL_GAP_MS.l() || p.isDead()) return;
        s.lastHeal = now;
        double max = maxHp(p);
        double amt = Math.max(1, max * HEAL_RATIO.d());
        p.setHealth(Math.min(max, p.getHealth() + amt));
        p.getWorld().spawnParticle(Particle.HEART, p.getLocation().add(0, 2.1, 0), 1, 0.2, 0.1, 0.2, 0);
    }

    // =========================================================================
    // 방패밀기 · 방패던지기
    // =========================================================================

    private void startPush(Player p, State s) {
        s.pushDir = AbilityUtil.horizontalForward(p);
        s.pushTicks = PUSH_TICKS.i();
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.0f, 0.8f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 0.6f);
    }

    private void tickPush(Player p, State s) {
        if (s.pushTicks <= 0) return;
        s.pushTicks--;
        Vector v = s.pushDir.clone().multiply(PUSH_DIST.d() / PUSH_TICKS.i());
        p.setVelocity(new Vector(v.getX(), Math.min(p.getVelocity().getY(), 0.1), v.getZ()));
        p.setFallDistance(0);
        World w = p.getWorld();
        w.spawnParticle(Particle.CLOUD, p.getLocation().add(0, 0.3, 0), 2, 0.2, 0.1, 0.2, 0.01);
        Vector front = p.getLocation().add(0, 1.0, 0).toVector().add(s.pushDir.clone().multiply(0.8));
        boolean hitAny = false;
        for (LivingEntity e : w.getNearbyLivingEntities(p.getLocation(), 3)) {
            if (!valid(p, e)) continue;
            if (AbilityUtil.distanceToBody(front, e) > 0.9) continue;
            hitAny = true;
            AbilityUtil.abilityDamage(e, StatBridge.getAttackDamage(p) * PUSH_DMG.d(), p);
            Root.apply(e, PUSH_ROOT_MS.l());
            w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() * 0.5, 0), 12, 0.3, 0.3, 0.3, 0.2);
        }
        if (hitAny) {
            s.pushTicks = 0;
            p.setVelocity(new Vector(0, p.getVelocity().getY(), 0));
            w.playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.2f, 0.5f);
            w.playSound(p.getLocation(), Sound.ENTITY_IRON_GOLEM_ATTACK, 1.0f, 0.9f);
        }
    }

    private static boolean valid(Player p, LivingEntity e) {
        return AbilityUtil.canHit(p, e);
    }

    private void throwShield(Player p, State s) {
        AbilityUtil.useWear(p, null);
        Thrown t = new Thrown();
        Location eye = p.getEyeLocation();
        t.dir = eye.getDirection().normalize();
        t.pos = eye.clone().add(t.dir.clone().multiply(0.6)).subtract(0, 0.3, 0);
        ItemStack shown = new ItemStack(Material.SHIELD);
        Location at = t.pos.clone();
        at.setYaw(0);
        at.setPitch(0);
        t.disp = p.getWorld().spawn(at, ItemDisplay.class, d -> {
            d.setPersistent(false);
            d.setItemStack(shown);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
        });
        s.thrown = t;
        p.getWorld().playSound(eye, Sound.ITEM_TRIDENT_THROW, 1.0f, 0.7f);
    }

    private void tickThrown(Player p, State s) {
        Thrown t = s.thrown;
        if (t == null) return;
        if (!t.disp.isValid() || !t.pos.getWorld().equals(p.getWorld()) || t.tick > THROW_MAX_TICKS) {
            removeThrown(s);
            return;
        }
        t.tick++;
        World w = t.pos.getWorld();
        Vector from = t.pos.toVector();
        double step = THROW_SPEED.d() * t.water.speed();
        Vector sampleEnd = null;
        if (!t.back && t.tick > THROW_OUT_TICKS.i()) t.back = true;
        if (t.back) {
            Vector home = p.getLocation().add(0, 1.0, 0).toVector().subtract(from);
            if (home.length() <= step + 0.5) {            // 받음
                w.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 0.8f, 1.3f);
                removeThrown(s);
                return;
            }
            t.dir = home.normalize();
        } else {
            var blk = w.rayTraceBlocks(t.pos, t.dir, step, FluidCollisionMode.NEVER, true);
            if (blk != null) {                                   // 벽에 맞으면 바로 돌아옴
                sampleEnd = blk.getHitPosition();
                w.playSound(t.pos, Sound.ITEM_SHIELD_BLOCK, 0.8f, 1.4f);
                t.back = true;
            }
        }
        Vector to = from.clone().add(t.dir.clone().multiply(step));
        if (!t.water.advance(w, from, sampleEnd != null ? sampleEnd : to)
                && (t.water.range() < THROW_SPEED.d() * (THROW_MAX_TICKS + 1) || t.water.speed() < WaterShot.MIN_SPEED)) {
            removeThrown(s);
            return;
        }
        t.pos.add(t.dir.clone().multiply(step));
        Set<UUID> hit = t.back ? t.hitBack : t.hitOut;
        double atk = StatBridge.getAttackDamage(p);
        for (LivingEntity e : w.getNearbyLivingEntities(t.pos, THROW_SPEED.d() + 3)) {
            if (!valid(p, e) || hit.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToSegment(from, to, e) > THROW_HIT_R.d()) continue;
            hit.add(e.getUniqueId());
            e.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(e, atk * THROW_DMG.d() * t.water.damage(), p, AbilityUtil.Kind.PROJECTILE, from);
            w.playSound(e.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.0f, 1.0f);
            w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() * 0.5, 0), 8, 0.2, 0.2, 0.2, 0.2);
        }
        t.spin += 50;
        Location at = t.pos.clone();
        at.setYaw(0);
        at.setPitch(0);
        t.disp.teleport(at);
        Quaternionf rot = new Quaternionf().rotateY((float) Math.toRadians(t.spin)).rotateX((float) Math.toRadians(90));
        t.disp.setInterpolationDelay(0);
        t.disp.setInterpolationDuration(1);
        t.disp.setTransformation(new Transformation(new Vector3f(), rot, new Vector3f(1.2f), new Quaternionf()));
        if (t.tick % 4 == 0) w.playSound(t.pos, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.4f, 1.6f);
    }

    private static void removeThrown(State s) {
        if (s.thrown == null) return;
        s.thrown.disp.remove();
        s.thrown = null;
    }

    // =========================================================================
    // 틱 · 액션바 · 정리
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        AbilityManager m = plugin.getAbilityManager();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!owns(p)) continue;
            State s = state(p);
            // 달리기 키를 새로 누름 → 방패밀기
            boolean sprint = p.getCurrentInput().isSprint();
            if (sprint && !s.sprintPrev && shieldUp(p) && s.pushTicks <= 0) {
                if (m.isReady(p, Cool.AC)) {
                    startPush(p, s);
                    m.setCooldown(p, Cool.AC, PUSH_COOLDOWN.d());
                    m.showActionBar(p);
                } else {
                    coolSound(p);
                }
            }
            s.sprintPrev = sprint;
            tickPush(p, s);
            tickThrown(p, s);
            if (s.buffUntil != 0) {
                if (now >= s.buffUntil) endBuff(p, s);
                else if (now >= s.nextAutoHeal) {                 // 강화 중 패시브 저절로 발동
                    s.nextAutoHeal = now + HEAL_GAP_MS.l();
                    heal(p, s);
                }
            }
        }
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (shieldUp(p) || (s != null && s.buffUntil != 0)) m.showActionBar(p);
    }

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        long now = System.currentTimeMillis();
        boolean buff = s != null && s.buffUntil > now;
        if (!shieldUp(p)) {
            return buff ? Component.text("강화 " + Cool.format((s.buffUntil - now) / 1000.0) + "s", NamedTextColor.AQUA) : null;
        }
        Component sep = Component.text("  |  ", NamedTextColor.DARK_GRAY);
        Component q = buff ? Component.text("강화 " + Cool.format((s.buffUntil - now) / 1000.0) + "s", NamedTextColor.AQUA)
                : item("Q 강화하기", m, p, Cool.AB);
        return q.append(sep).append(item("달리기 방패밀기", m, p, Cool.AC)).append(sep)
                .append(s != null && s.thrown != null ? Component.text("F 방패던지기", NamedTextColor.AQUA) : item("F 방패던지기", m, p, Cool.PS));
    }

    private static Component item(String label, AbilityManager m, Player p, Cool c) {
        if (m.isReady(p, c)) return Component.text(label, NamedTextColor.WHITE);
        return Component.text(label + " " + Cool.format(m.get(p, c)) + "s", NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null) {
            if (s != null) endBuff(p, s);
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) if (isOurShield(inv.getItem(i))) inv.setItem(i, null);
            if (isOurShield(inv.getItemInOffHand())) inv.setItemInOffHand(null);
            if (isOurShield(p.getItemOnCursor())) p.setItemOnCursor(null);
        }
        if (s != null) removeThrown(s);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(states.keySet())) {
            State s = states.get(id);
            Player p = Bukkit.getPlayer(id);
            if (p != null && s != null) endBuff(p, s);
            if (s != null) removeThrown(s);
        }
    }
}
