package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Color;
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
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.MannequinDefaults;
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.SprintDash;
import org.ratta.minecraftCookieAbility.ability.Tokens;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 26번 - 환등사   (2026-12-16 사용자 기획, 예전 26 대시를 대체)
 *   [앉기 + F] 제자리에 내 모습의 마네킹을 남김. 지속 10초, 토큰 2개 · 30초마다 1개 충전 (쓴 순간부터, 쿨타임 가속 O, cool_ab)
 *       지속 중 다시 [앉기 + F] = 일찍 끝냄. 10초가 지나면 마네킹이 사라지고 그 자리에서 다시 보임
 *   마네킹 : 맞는 판정이 모두 나에게 (피해는 내 방어력으로 계산, 넉백은 마네킹만). 몹은 마네킹을 노림.
 *       화염 저항 · 수중 호흡 없음 → 마네킹이 물 · 용암에 있으면 익사 · 용암 피해가 나에게.
 *       CC 는 마네킹에만 걸림 (나는 X), 속박 · 경직 중에는 불러오기 불가
 *   지속 중 나 : 완전 투명 (든 아이템 · 갑옷도 안 보임), 모든 타겟팅 · 피해 (물 · 용암 포함) · 투사체가 통과, 몸 충돌 X.
 *       직접 공격 X → 좌클릭하면 마네킹이 내가 보는 방향으로 돌아 공격 (공격 사거리 × 1.2, 판정 폭 1.5배).
 *       활 · 석궁 · 삼지창 등 투사체는 마네킹 자리에서 나감. 아이템 줍기는 마네킹만 (내 인벤토리로), 모든 섭취 불가, 공용 대시 X.
 *       블록 설치 · 부수기 · 문 등은 실제 내가 함
 *   [F] 마네킹을 내 위치로 불러옴 : 마지막으로 불러온 뒤 지나온 길이 1.5초 동안 빛으로 남음.
 *       1초에 한 번 (쿨타임 가속 X). 액션바 가능 = 흰색 / 불가 = 회색, 불가할 때 누르면 소리만
 */
public class Ability26_Phantasm implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val DURATION_TICKS = Patch.ofInt(26, "sit F", "duration_ticks", 200, "지속 10초");
    private static final Patch.Val TOKENS = Patch.ofInt(26, "sit F", "tokens", 2, "토큰");
    private static final Patch.Val RECHARGE = Patch.of(26, "sit F", "recharge", 30.0, "1개 충전 (cool_ab)");
    private static final Patch.Val RECALL_MS = Patch.ofInt(26, "F recall", "recall_ms", 1000, "불러오기 간격 (가속 X)");
    private static final Patch.Val REACH_MULT = Patch.of(26, "left", "reach_mult", 1.2, "공격 사거리 배율");
    private static final Patch.Val HIT_WIDTH = Patch.of(26, "left", "hit_width", 0.15, "판정 폭 (대상 둘레 +0.15 = 1.5배) — 임의로 정한 값");
    // ===== 여기까지 =====
    private static final int PATH_SHOW_TICKS = 30;          // 경로 1.5초 — 임의로 정한 값
    private static final double PATH_STEP = 0.35;           // 경로 기록 간격 (m)
    private static final double PICKUP_RADIUS = 1.0;        // 마네킹이 줍는 거리 — 임의로 정한 값
    private static final Color PATH_COLOR = Color.fromRGB(255, 226, 150);
    private static final String SOURCE = "phantasm";
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS,
            EquipmentSlot.FEET, EquipmentSlot.HAND, EquipmentSlot.OFF_HAND};

    private static final class Show {
        Mannequin body;
        int ticks;
        long recallAt;              // 이 시각부터 다시 불러오기
        final List<Location> path = new ArrayList<>();
        PotionEffect prevInvis;
        boolean prevCollidable;
        BukkitTask task;
        int swungTick = -1;
    }

    private final MinecraftCookieAbility plugin;
    private final Tokens tokens = new Tokens(TOKENS, RECHARGE, Cool.AB);
    private final Map<UUID, Show> shows = new HashMap<>();
    private final NamespacedKey reachKey;
    private boolean forwarding;
    private boolean striking;

    public Ability26_Phantasm(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        this.reachKey = new NamespacedKey(plugin, "phantasm_reach");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 26;
    }

    @Override
    public String name() {
        return "환등사";
    }

    // =========================================================================
    // [앉기 + F] 시작 · 일찍 끝냄 / [F] 불러오기
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager manager) {
        Show s = shows.get(p.getUniqueId());
        if (p.isSneaking()) {
            if (s != null) {
                finish(p.getUniqueId());
                return true;
            }
            if (!tokens.use(p, manager)) {
                manager.coolSound(p);
                return true;
            }
            start(p);
            return true;
        }
        if (s == null) return false;
        recall(p, s, manager);
        return true;
    }

    private void start(Player p) {
        UUID id = p.getUniqueId();
        Show s = new Show();
        Mannequin m = AbilityUtil.spawnClone(p);
        m.addScoreboardTag(MannequinDefaults.RAW_TAG);   // 화염 저항 · 수중 호흡 X (물 · 용암 피해가 나에게)
        m.setImmovable(false);                           // 넉백은 마네킹이 받음
        m.setInvulnerable(false);
        AttributeInstance pMax = p.getAttribute(Attribute.MAX_HEALTH), mMax = m.getAttribute(Attribute.MAX_HEALTH);
        if (pMax != null && mMax != null) {
            mMax.setBaseValue(pMax.getValue());
            m.setHealth(mMax.getValue());
        }
        s.body = m;
        s.path.add(p.getLocation());

        s.prevInvis = p.getPotionEffect(PotionEffectType.INVISIBILITY);
        p.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, DURATION_TICKS.i() + 40, 0, false, false, false));
        s.prevCollidable = p.isCollidable();
        p.setCollidable(false);
        p.addScoreboardTag(AbilityUtil.GHOST_TAG);
        SprintDash.hold(p, SOURCE);
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);   // 직접 공격 X (엔티티에 손이 안 닿음)
        if (reach != null) {
            reach.removeModifier(reachKey);
            reach.addTransientModifier(new AttributeModifier(reachKey, -1000, AttributeModifier.Operation.ADD_NUMBER));
        }
        hideEquipment(p);
        for (Entity e : p.getNearbyEntities(32, 16, 32)) {          // 이미 나를 노리던 몹 → 마네킹
            if (e instanceof org.bukkit.entity.Mob mob && mob.getTarget() == p) mob.setTarget(m);
        }
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_RESONATE, 0.9f, 1.4f);
        p.getWorld().spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 24, 0.35, 0.6, 0.35, 0,
                new Particle.DustOptions(PATH_COLOR, 1.0f));
        shows.put(id, s);
        s.task = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(id), 1L, 1L);
    }

    private void recall(Player p, Show s, AbilityManager manager) {
        long now = System.currentTimeMillis();
        if (now < s.recallAt || Root.isRooted(s.body) || Root.isStaggered(s.body)) {
            manager.coolSound(p);
            return;
        }
        s.recallAt = now + RECALL_MS.l();
        List<Location> trail = new ArrayList<>(s.path);
        trail.add(p.getLocation());
        showPath(trail);
        Location to = p.getLocation();
        s.body.teleport(to);
        s.body.setVelocity(new Vector());
        s.body.setFallDistance(0);
        s.path.clear();
        s.path.add(to);
        p.getWorld().playSound(to, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
    }

    /** 지나온 길 : 1.5초 동안 빛 */
    private void showPath(List<Location> trail) {
        Particle.DustOptions dust = new Particle.DustOptions(PATH_COLOR, 0.9f);
        final int[] t = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (t[0] >= PATH_SHOW_TICKS) {
                task.cancel();
                return;
            }
            t[0] += 5;
            for (Location l : trail) {
                World w = l.getWorld();
                if (w != null) w.spawnParticle(Particle.DUST, l.clone().add(0, 0.15, 0), 1, 0.03, 0.03, 0.03, 0, dust);
            }
        }, 0L, 5L);
    }

    // =========================================================================
    // 매 틱
    // =========================================================================

    private void tick(UUID id) {
        Show s = shows.get(id);
        Player p = Bukkit.getPlayer(id);
        if (s == null) return;
        if (p == null || p.isDead() || !s.body.isValid() || s.body.getWorld() != p.getWorld() || ++s.ticks > DURATION_TICKS.i()) {
            finish(id);
            return;
        }
        Location here = p.getLocation();
        Location last = s.path.get(s.path.size() - 1);
        if (last.getWorld() != here.getWorld() || last.distanceSquared(here) >= PATH_STEP * PATH_STEP) s.path.add(here);
        AttributeInstance mMax = s.body.getAttribute(Attribute.MAX_HEALTH);
        if (mMax != null && s.body.getHealth() < mMax.getValue()) s.body.setHealth(mMax.getValue());   // 마네킹 체력 = 나 (따로 줄지 않음)
        if (s.ticks % 2 == 0) {
            hideEquipment(p);
            copyEquipment(p, s.body);
        }
        pickUp(p, s);
    }

    /** 마네킹 둘레의 아이템 → 내 인벤토리 */
    private static void pickUp(Player p, Show s) {
        for (Entity e : s.body.getNearbyEntities(PICKUP_RADIUS, 0.6, PICKUP_RADIUS)) {
            if (!(e instanceof Item item) || item.getPickupDelay() > 0 || !item.isValid()) continue;
            ItemStack stack = item.getItemStack();
            int before = stack.getAmount();
            Map<Integer, ItemStack> left = p.getInventory().addItem(stack.clone());
            int remain = left.values().stream().mapToInt(ItemStack::getAmount).sum();
            if (remain == before) continue;
            s.body.playPickupItemAnimation(item, before - remain);
            if (remain <= 0) item.remove();
            else {
                stack.setAmount(remain);
                item.setItemStack(stack);
            }
            p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.3f, 1.6f);
        }
    }

    private void finish(UUID id) {
        Show s = shows.remove(id);
        if (s == null) return;
        if (s.task != null) s.task.cancel();
        if (s.body != null && s.body.isValid()) {
            s.body.getWorld().spawnParticle(Particle.DUST, s.body.getLocation().add(0, 1, 0), 18, 0.3, 0.6, 0.3, 0,
                    new Particle.DustOptions(PATH_COLOR, 1.0f));
            s.body.remove();
        }
        SprintDash.release(id, SOURCE);
        Player p = Bukkit.getPlayer(id);
        if (p == null) return;
        p.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (s.prevInvis != null) p.addPotionEffect(s.prevInvis);
        p.setCollidable(s.prevCollidable);
        p.removeScoreboardTag(AbilityUtil.GHOST_TAG);
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (reach != null) reach.removeModifier(reachKey);
        showEquipment(p);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_BREAK, 0.8f, 1.3f);
    }

    // =========================================================================
    // 좌클릭 = 마네킹이 공격
    // =========================================================================

    @Override
    public boolean onLeftClick(Player p, AbilityManager manager) {
        Show s = shows.get(p.getUniqueId());
        if (s == null || striking) return false;
        int now = Bukkit.getCurrentTick();
        if (s.swungTick == now) return false;
        s.swungTick = now;
        Mannequin m = s.body;
        Location look = p.getEyeLocation();
        m.setRotation(look.getYaw(), look.getPitch());
        m.setBodyYaw(look.getYaw());
        m.swingMainHand();
        Location eye = m.getEyeLocation();
        Vector dir = look.getDirection();
        AttributeInstance reach = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double base = reach == null ? 3.0 : reach.getBaseValue();
        if (reach != null) for (AttributeModifier mod : reach.getModifiers()) {
            if (!mod.getKey().equals(reachKey) && mod.getOperation() == AttributeModifier.Operation.ADD_NUMBER) base += mod.getAmount();
        }
        double range = Math.max(0, base) * REACH_MULT.d();
        RayTraceResult hit = eye.getWorld().rayTrace(eye, dir, range, FluidCollisionMode.NEVER, true, HIT_WIDTH.d(),
                e -> e != m && e != p && AbilityUtil.canHit(p, e));
        if (hit != null && hit.getHitEntity() != null) {
            striking = true;
            try {
                p.attack(hit.getHitEntity());            // 진짜 평타 (무기 · 차지 · 치명타 · 인챈트 · 넉백 방향 = 내 시선)
            } finally {
                striking = false;
            }
        }
        return false;                                    // 블록 부수기는 실제 내가
    }

    /** 활 · 석궁 · 삼지창 · 던지는 것 → 마네킹 자리에서 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLaunch(ProjectileLaunchEvent event) {
        Projectile proj = event.getEntity();
        if (!(proj.getShooter() instanceof Player p)) return;
        Show s = shows.get(p.getUniqueId());
        if (s == null) return;
        Location look = p.getEyeLocation();
        s.body.setRotation(look.getYaw(), look.getPitch());
        s.body.setBodyYaw(look.getYaw());
        Vector offset = proj.getLocation().toVector().subtract(look.toVector());
        Location from = s.body.getEyeLocation().add(offset);
        from.setYaw(proj.getLocation().getYaw());
        from.setPitch(proj.getLocation().getPitch());
        Vector v = proj.getVelocity();
        proj.teleport(from);
        proj.setVelocity(v);
    }

    // =========================================================================
    // 판정 : 마네킹 → 나, 나는 통과
    // =========================================================================

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();
        if (victim instanceof Player p && shows.containsKey(p.getUniqueId())) {
            if (forwarding) return;
            EntityDamageEvent.DamageCause c = event.getCause();
            if (c == EntityDamageEvent.DamageCause.VOID || c == EntityDamageEvent.DamageCause.KILL
                    || c == EntityDamageEvent.DamageCause.WORLD_BORDER) return;
            event.setCancelled(true);                    // 본체는 아무것도 안 맞음 (물 · 용암 포함)
            return;
        }
        if (!(victim instanceof Mannequin m)) return;
        for (Map.Entry<UUID, Show> en : shows.entrySet()) {
            if (en.getValue().body != m) continue;
            Player owner = Bukkit.getPlayer(en.getKey());
            double amount = event.getDamage();
            event.setDamage(0);                          // 마네킹은 넉백 · 맞는 모습만
            if (owner == null || amount <= 0) return;
            DamageSource src = event.getDamageSource();
            if (src.getCausingEntity() == owner) return; // 내 공격이 내 마네킹에
            forwarding = true;
            try {
                owner.damage(amount, src);               // 내 방어력으로
            } finally {
                forwarding = false;
            }
            return;
        }
    }

    /** 넉백은 마네킹만 */
    @EventHandler(ignoreCancelled = true)
    public void onKnockback(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        if (event.getEntity() instanceof Player p && shows.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent event) {
        if (event.getHitEntity() instanceof Player p && shows.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    /** 나를 노리면 → 마네킹을 노림 */
    @EventHandler(ignoreCancelled = true)
    public void onTarget(EntityTargetEvent event) {
        if (!(event.getTarget() instanceof Player p)) return;
        Show s = shows.get(p.getUniqueId());
        if (s == null) return;
        if (event.getEntity() == s.body) event.setCancelled(true);
        else event.setTarget(s.body);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && shows.containsKey(p.getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onConsume(PlayerItemConsumeEvent event) {
        if (shows.containsKey(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        finish(event.getEntity().getUniqueId());
    }

    @EventHandler
    public void onPluginOff(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (UUID id : new ArrayList<>(shows.keySet())) finish(id);
    }

    // =========================================================================
    // 장비 숨기기 · 마네킹 장비 맞추기
    // =========================================================================

    private static void hideEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> air = new EnumMap<>(EquipmentSlot.class);
        for (EquipmentSlot slot : SLOTS) air.put(slot, new ItemStack(Material.AIR));
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, air);
        }
    }

    private static void showEquipment(Player p) {
        Map<EquipmentSlot, ItemStack> real = new EnumMap<>(EquipmentSlot.class);
        EntityEquipment eq = p.getEquipment();
        for (EquipmentSlot slot : SLOTS) {
            ItemStack it = eq.getItem(slot);
            real.put(slot, it == null ? new ItemStack(Material.AIR) : it);
        }
        for (Player viewer : p.getWorld().getPlayers()) {
            if (viewer != p) viewer.sendEquipmentChange(p, real);
        }
    }

    private static void copyEquipment(Player p, Mannequin m) {
        EntityEquipment from = p.getEquipment(), to = m.getEquipment();
        if (to == null) return;
        for (EquipmentSlot slot : SLOTS) {
            ItemStack want = from.getItem(slot);
            ItemStack have = to.getItem(slot);
            if (want == null ? have == null || have.getType().isAir() : want.equals(have)) continue;
            to.setItem(slot, want == null ? null : want.clone());
        }
    }

    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager manager) {
        Show s = shows.get(p.getUniqueId());
        String charge = tokens.bar(p, manager, "환등");
        if (s == null) return charge == null ? null : Component.text(charge, NamedTextColor.GRAY);
        double left = Math.max(0, DURATION_TICKS.i() - s.ticks) / 20.0;
        boolean ready = System.currentTimeMillis() >= s.recallAt && !Root.isRooted(s.body) && !Root.isStaggered(s.body);
        Component bar = Component.text("환등 " + String.format("%.1f", left) + "s", NamedTextColor.GOLD)
                .append(Component.text("  |  ", NamedTextColor.DARK_GRAY))
                .append(Component.text("F 불러오기", ready ? NamedTextColor.WHITE : NamedTextColor.GRAY));
        if (charge != null) bar = bar.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(Component.text(charge, NamedTextColor.GRAY));
        return bar;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager manager) {
        tokens.tick(p, manager);
    }

    @Override
    public void clear(UUID uuid) {
        finish(uuid);
        tokens.clear(uuid);
    }

    @Override
    public void onQuit(UUID uuid) {
        finish(uuid);
    }
}
