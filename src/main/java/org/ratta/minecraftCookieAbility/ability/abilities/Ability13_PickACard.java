package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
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
import org.ratta.minecraftCookieAbility.ability.Patch;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.Root;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 13번 - 고유능력 : 덱섞기   [공격: 우클릭 + F]  (트위스티드 페이트 참고)
 *   시전하면 카드가 0.6초마다 레드 → 골드 → 그린 → 블루 로 바뀜. 바뀌는 중에 F 를 누르면 그 카드로 확정.
 *   확정한 카드는 6초 동안 들고 있을 수 있고, 좌클릭하면 조준점에서 가장 가까운 엔티티에게 느리게 유도되는 카드를 던짐.
 *   (색 맞춘 양털을 50% 크기로, 지나간 자리에 0.6초 동안 색 이펙트, 벽에 막힘)
 *   - 레드 : 반경 3.5m 광역, 공격력 100% + 마법 1당 0.2, 구속 II 5초
 *   - 골드 : 공격력 100% + 경직 (1초 + 마법 1당 0.1초)
 *   - 그린 : 공격력 100%, 가한 피해 × (마법 1당 1%) 회복
 *   - 블루 : 공격력 100% + 마법 1당 1, 맞추면 이 능력 쿨타임 2초 감소
 *   던지거나 6초가 지나면 쿨타임 cool_ab 8초
 *
 * 보조능력 : 속임수   [유틸: 앉기 + F]
 *   제자리에 내 모습·장비 그대로의 분신을 남기고 3초 + 마법 1당 0.1초 동안 날 수 있음
 *   (그동안 공격·아이템 사용·설치·파괴·버튼 등 상호작용 불가). 끝나면 그 자리 아래 바닥으로 순간이동.
 *   - 쿨타임 cool_ac 120초
 */
public class Ability13_PickACard implements Ability, Listener {

    // ===== 수치 설정 =====
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val COOLDOWN = Patch.of(13, "right F", "cooldown", 8.0, "쿨타임 (cool_ab)");
    private static final Patch.Val CYCLE_MS = Patch.ofInt(13, "right F", "cycle_ms", 600, "카드 바뀌는 간격 (0.6초)");
    private static final Patch.Val HOLD_MS = Patch.ofInt(13, "right F", "hold_ms", 6000, "확정한 카드 들고 있는 시간");
    private static final Patch.Val CARD_RATIO = Patch.of(13, "left card", "card_ratio", 1.0, "카드 피해 = 공격력 × 100% (4색 공통)");
    private static final Patch.Val RED_RADIUS = Patch.of(13, "left card", "red_radius", 3.5, "레드 광역 반경");
    private static final Patch.Val RED_PER_AP = Patch.of(13, "left card", "red_per_ap", 0.2, "레드: 마법 1당 +0.2");
    private static final Patch.Val RED_SLOW_TICKS = Patch.ofInt(13, "left card", "red_slow_ticks", 5 * 20, "레드: 구속 II 5초");
    private static final Patch.Val GOLD_STAGGER = Patch.of(13, "left card", "gold_stagger", 1.0, "골드: 경직 1초 + 마법 1당 0.1초");
    private static final Patch.Val GOLD_STAGGER_PER_AP = Patch.of(13, "left card", "gold_stagger_per_ap", 0.1, "골드: 경직 1초 + 마법 1당 0.1초");
    private static final Patch.Val GREEN_HEAL_PER_AP = Patch.of(13, "left card", "green_heal_per_ap", 0.01, "그린: 마법 1당 가한 피해의 1% 회복");
    private static final Patch.Val BLUE_PER_AP = Patch.of(13, "left card", "blue_per_ap", 1.0, "블루: 마법 1당 +1");
    private static final Patch.Val BLUE_COOLDOWN_CUT = Patch.of(13, "left card", "blue_cooldown_cut", 2.0, "블루: 적중 시 쿨타임 -2초");
    private static final Patch.Val CARD_SPEED = Patch.of(13, "left card", "card_speed", 0.6, "카드 속도 (블록/틱) — 느린 유도탄");
    private static final Patch.Val CARD_RANGE = Patch.of(13, "left card", "card_range", 40.0, "최대 비행 거리");
    private static final Patch.Val TRICK_COOLDOWN = Patch.of(13, "sit F", "trick_cooldown", 120.0, "속임수 쿨타임 (cool_ac)");
    private static final Patch.Val TRICK_BASE = Patch.of(13, "sit F", "trick_base", 3.0, "속임수 비행 시간 (강제 비행)");
    private static final Patch.Val TRICK_PER_AP = Patch.of(13, "sit F", "trick_per_ap", 0.1, "마법 1당 +0.1초");
    private static final Patch.Val TRICK_GLOW_RANGE = Patch.of(13, "sit F", "trick_glow_range", 100.0, "속임수 중 이 거리 안 모든 엔티티 발광");
    // ===== 여기까지 =====
    private static final long MAX_CYCLE_MS = 6000;          // 6초 동안 안 고르면 그때 카드로 자동 확정
    private static final double CARD_TURN = 0.15;           // 유도 세기 (0~1, 클수록 급하게 꺾임)
    private static final double TARGET_CONE_DEG = 30.0;     // 조준점에서 이 각도 안의 엔티티만 유도 대상
    private static final int TRAIL_TICKS = 12;              // 경로 이펙트 유지 (0.6초)

    private enum Card {
        RED("레드", Material.RED_WOOL, 0xFF3030),
        GOLD("골드", Material.YELLOW_WOOL, 0xFFD700),
        GREEN("그린", Material.LIME_WOOL, 0x55FF55),
        BLUE("블루", Material.BLUE_WOOL, 0x3C78FF);

        final String label;
        final Material wool;
        final int rgb;

        Card(String label, Material wool, int rgb) {
            this.label = label;
            this.wool = wool;
            this.rgb = rgb;
        }
    }

    private enum Phase { NONE, CYCLING, HOLDING }

    private static final class State {
        Phase phase = Phase.NONE;
        long cycleStart;
        Card card;
        long holdUntil;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    /** 속임수 중 (상호작용 불가) */
    private final Set<UUID> tricking = new HashSet<>();
    private final Set<UUID> flightGranted = new HashSet<>();
    private final Map<UUID, Mannequin> clones = new HashMap<>();
    private final Map<UUID, BukkitRunnable> trickTasks = new HashMap<>();
    /** 머리 위 카드 표시 (2026-12-04 메모) + 보여 주고 있는 카드 */
    private final Map<UUID, ItemDisplay> heads = new HashMap<>();
    private final Map<UUID, Card> shown = new HashMap<>();
    private final Map<UUID, Integer> handSent = new HashMap<>();   // 손에 든 카드 다시 보낸 틱

    /** 리소스팩 카드 그림 (pickacard:red · gold · green · blue, tools/card_rp.py) */
    private static org.bukkit.inventory.ItemStack cardItem(Card card) {
        org.bukkit.inventory.ItemStack it = new org.bukkit.inventory.ItemStack(Material.PAPER);
        org.bukkit.inventory.meta.ItemMeta meta = it.getItemMeta();
        meta.setItemModel(new org.bukkit.NamespacedKey("pickacard", card.name().toLowerCase(java.util.Locale.ROOT)));
        it.setItemMeta(meta);
        return it;
    }

    /** 카드를 고르는 중 · 들고 있는 동안 : 머리 위에 지금 카드 + 손에 카드 (보이는 것만, 실제 아이템은 그대로) */
    private void syncVisual(Player p, State s) {
        UUID id = p.getUniqueId();
        Card card = s.phase == Phase.CYCLING ? cycledCard(s) : s.phase == Phase.HOLDING ? s.card : null;
        if (card == null) {
            hideVisual(p, id);
            return;
        }
        ItemDisplay d = heads.get(id);
        if (d == null || !d.isValid()) {
            d = p.getWorld().spawn(p.getLocation().add(0, p.getHeight() + 0.5, 0), ItemDisplay.class, e -> {
                e.setPersistent(false);
                e.setBillboard(Display.Billboard.VERTICAL);
                e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
                e.setTransformation(new Transformation(new Vector3f(0, 0.45f, 0), new Quaternionf(), new Vector3f(0.55f, 0.55f, 0.55f), new Quaternionf()));
            });
            p.addPassenger(d);
            heads.put(id, d);
            shown.remove(id);
        }
        int tick = p.getTicksLived();
        boolean changed = shown.get(id) != card;
        if (changed) {
            d.setItemStack(cardItem(card));
            shown.put(id, card);
        }
        if (changed || tick - handSent.getOrDefault(id, -100) >= 20) {   // 바뀌었거나 1초마다 (새로 온 사람도 보이게)
            handSent.put(id, tick);
            org.bukkit.inventory.ItemStack shownItem = cardItem(card);
            for (Player v : p.getWorld().getPlayers()) {
                if (v.getLocation().distanceSquared(p.getLocation()) < 64 * 64) v.sendEquipmentChange(p, org.bukkit.inventory.EquipmentSlot.HAND, shownItem);
            }
        }
    }

    private void hideVisual(Player p, UUID id) {
        ItemDisplay d = heads.remove(id);
        if (d != null) d.remove();
        shown.remove(id);
        if (handSent.remove(id) != null && p != null && p.isOnline()) {        // 진짜 손 아이템으로 되돌림
            org.bukkit.inventory.ItemStack real = p.getInventory().getItemInMainHand();
            for (Player v : p.getWorld().getPlayers()) {
                if (v.getLocation().distanceSquared(p.getLocation()) < 64 * 64) v.sendEquipmentChange(p, org.bukkit.inventory.EquipmentSlot.HAND, real);
            }
            p.updateInventory();
        }
    }

    public Ability13_PickACard(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        Root.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    @Override
    public int id() {
        return 13;
    }

    @Override
    public String name() {
        return "덱섞기";
    }

    private State state(Player player) {
        return states.computeIfAbsent(player.getUniqueId(), id -> new State());
    }

    private static Card cycledCard(State s) {
        int index = (int) ((System.currentTimeMillis() - s.cycleStart) / CYCLE_MS.l()) % Card.values().length;
        return Card.values()[index];
    }

    // =========================================================================
    // 입력
    // =========================================================================

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        State s = state(player);

        // 카드가 바뀌는 중: F = 지금 카드로 확정
        if (s.phase == Phase.CYCLING) {
            lock(player, s);
            return true;
        }

        if (AbilityUtil.isUtilCombo(player)) {
            startTrick(player, manager);
            return true;
        }

        if (AbilityUtil.isAttackCombo(manager, player)) {
            if (s.phase == Phase.NONE && manager.isReady(player, Cool.AB)) {
                s.phase = Phase.CYCLING;
                s.cycleStart = System.currentTimeMillis();
                manager.showActionBar(player);
                player.playSound(player.getLocation(), Sound.ITEM_BOOK_PAGE_TURN, 1.0f, 1.4f);
            }
            return true;
        }
        return false;
    }

    private void lock(Player player, State s) {
        s.card = cycledCard(s);
        s.phase = Phase.HOLDING;
        s.holdUntil = System.currentTimeMillis() + HOLD_MS.l();
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 1.0f, 1.6f);
        syncVisual(player, s);
    }

    /** 카드를 들고 있을 때 좌클릭 = 던지기 */
    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null || s.phase != Phase.HOLDING) return false;
        Card card = s.card;
        s.phase = Phase.NONE;
        hideVisual(player, player.getUniqueId());
        manager.setCooldown(player, Cool.AB, COOLDOWN.d());
        throwCard(player, card, manager);
        return true;
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s == null) return;
        long now = System.currentTimeMillis();
        syncVisual(player, s);
        if (s.phase == Phase.CYCLING) {
            if (now - s.cycleStart >= MAX_CYCLE_MS) lock(player, s);
            manager.showActionBar(player);
        } else if (s.phase == Phase.HOLDING) {
            if (now >= s.holdUntil) {
                s.phase = Phase.NONE;
                hideVisual(player, player.getUniqueId());
                manager.setCooldown(player, Cool.AB, COOLDOWN.d());
            }
            manager.showActionBar(player);
        }
    }

    // =========================================================================
    // 카드 던지기
    // =========================================================================

    private void throwCard(Player owner, Card card, AbilityManager manager) {
        AbilityUtil.useWear(owner, null);
        Vector aim = owner.getEyeLocation().getDirection();
        flyCard(owner, card, manager, aim);
        if (AbilityUtil.multishot(owner)) for (Vector d : AbilityUtil.multiDirs(aim)) flyCard(owner, card, manager, d); // 다중 발사 : 카드 3장
    }

    private void flyCard(Player owner, Card card, AbilityManager manager, Vector dir) {
        Location eye = owner.getEyeLocation();
        World world = eye.getWorld();
        LivingEntity target = pickTarget(owner);

        ItemDisplay display = world.spawn(eye, ItemDisplay.class, d -> {          // 2026-12-04 : 양털 → 카드 그림
            d.setItemStack(cardItem(card));
            d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            d.setPersistent(false);
            d.setTeleportDuration(1);
            d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                    new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()));
        });
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(card.rgb), 1.0f);
        world.playSound(eye, Sound.ENTITY_SNOWBALL_THROW, 1.0f, 1.8f);

        new BukkitRunnable() {
            private final Vector pos = eye.toVector();
            private final Vector velocity = dir.clone();
            private final WaterShot water = new WaterShot(CARD_RANGE.d());
            private final AbilityUtil.Pierce pierce = new AbilityUtil.Pierce(owner);
            private final Deque<double[]> trail = new ArrayDeque<>(); // x, y, z, 생긴 틱
            private double travelled = 0;
            private int tick = 0;
            private float spin = 0;

            @Override
            public void run() {
                tick++;
                if (!owner.isOnline() || !display.isValid() || travelled > CARD_RANGE.d()) {
                    finish();
                    return;
                }

                // 유도
                if (target != null && target.isValid() && !target.isDead() && target.getWorld().equals(world)) {
                    Vector want = target.getBoundingBox().getCenter().subtract(pos).normalize();
                    velocity.multiply(1 - CARD_TURN).add(want.multiply(CARD_TURN)).normalize();
                }
                double step = CARD_SPEED.d() * water.speed();
                Vector move = velocity.clone().multiply(step);

                // 벽에 막힘
                RayTraceResult wall = world.rayTraceBlocks(pos.toLocation(world), velocity, step,
                        FluidCollisionMode.NEVER, true);
                Vector next = wall != null ? wall.getHitPosition() : pos.clone().add(move);
                if (!water.advance(world, pos, next) && (water.range() < CARD_RANGE.d() || water.speed() < WaterShot.MIN_SPEED)) {
                    finish();
                    return;
                }
                if (wall != null) {
                    world.spawnParticle(Particle.DUST, wall.getHitPosition().toLocation(world), 10, 0.1, 0.1, 0.1, 0, dust);
                    finish();
                    return;
                }

                pos.add(move);
                travelled += step;
                trail.addLast(new double[]{pos.getX(), pos.getY(), pos.getZ(), tick});

                // 엔티티 적중
                for (LivingEntity hit : world.getNearbyLivingEntities(pos.toLocation(world), 0.8)) {
                    if (!AbilityUtil.canHit(owner, hit)) continue;
                    if (AbilityUtil.distanceToBody(pos, hit) > 0.4 || !pierce.fresh(hit)) continue;
                    applyCard(owner, card, hit, manager, water.damage() * pierce.mult(), pos.clone().subtract(move));
                    if (pierce.after(hit)) continue;   // 관통
                    finish();
                    return;
                }

                // 카드 이동·회전 + 0.6초 남는 경로 이펙트
                spin += 0.5f;
                display.setInterpolationDelay(0);
                display.setInterpolationDuration(1);
                display.setTransformation(new Transformation(new Vector3f(),
                        new Quaternionf().rotateY(spin).rotateX((float) Math.toRadians(-70)), new Vector3f(0.7f, 0.7f, 0.7f), new Quaternionf()));   // 눕혀서 빙글빙글
                display.teleport(pos.toLocation(world));
                while (!trail.isEmpty() && tick - trail.peekFirst()[3] > TRAIL_TICKS) trail.removeFirst();
                if (tick % 2 == 0) {
                    for (double[] p : trail) world.spawnParticle(Particle.DUST, p[0], p[1], p[2], 1, 0, 0, 0, 0, dust);
                }
            }

            private void finish() {
                display.remove();
                cancel();
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    /** 조준점에서 각도가 가장 작은(가장 가까워 보이는) 엔티티 */
    private LivingEntity pickTarget(Player owner) {
        Location eye = owner.getEyeLocation();
        Vector look = eye.getDirection();
        double bestAngle = Math.toRadians(TARGET_CONE_DEG);
        LivingEntity best = null;
        for (LivingEntity e : owner.getWorld().getNearbyLivingEntities(eye, CARD_RANGE.d())) {
            if (!AbilityUtil.canHit(owner, e)) continue;
            Vector to = e.getBoundingBox().getCenter().subtract(eye.toVector());
            double angle = look.angle(to);
            if (angle < bestAngle && owner.hasLineOfSight(e)) {
                bestAngle = angle;
                best = e;
            }
        }
        return best;
    }

    private void applyCard(Player owner, Card card, LivingEntity hit, AbilityManager manager, double damageMult, org.bukkit.util.Vector from) {
        double attack = StatBridge.getAttackDamage(owner) * CARD_RATIO.d();
        double ap = StatBridge.getMagic(owner);
        World world = hit.getWorld();

        switch (card) {
            case RED -> {
                Location c = hit.getLocation();
                for (LivingEntity e : world.getNearbyLivingEntities(c, RED_RADIUS.d())) {
                    if (!AbilityUtil.canHit(owner, e) || AbilityUtil.distanceToBody(c.toVector(), e) > RED_RADIUS.d()) continue;
                    AbilityUtil.abilityDamage(e, (attack + ap * RED_PER_AP.d()) * damageMult, owner);
                    e.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, RED_SLOW_TICKS.i(), 1));
                }
                world.spawnParticle(Particle.EXPLOSION, c.clone().add(0, 1, 0), 1);
                world.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 0.7f, 1.5f);
            }
            case GOLD -> {
                AbilityUtil.abilityDamage(hit, attack * damageMult, owner, AbilityUtil.Kind.PROJECTILE, from);
                Root.stagger(hit, Math.round((GOLD_STAGGER.d() + ap * GOLD_STAGGER_PER_AP.d()) * 1000));
                world.spawnParticle(Particle.WAX_OFF, hit.getLocation().add(0, hit.getHeight() + 0.3, 0), 10, 0.3, 0.1, 0.3, 0);
                world.playSound(hit.getLocation(), Sound.BLOCK_ANVIL_LAND, 0.6f, 1.8f);
            }
            case GREEN -> {
                double before = hit.getHealth() + hit.getAbsorptionAmount();
                AbilityUtil.abilityDamage(hit, attack * damageMult, owner, AbilityUtil.Kind.PROJECTILE, from);
                double after = hit.isDead() ? 0 : hit.getHealth() + hit.getAbsorptionAmount();
                double heal = Math.max(0, before - after) * ap * GREEN_HEAL_PER_AP.d();
                if (heal > 0) owner.heal(heal);
                world.playSound(hit.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.5f, 2.0f);
            }
            case BLUE -> {
                AbilityUtil.abilityDamage(hit, (attack + ap * BLUE_PER_AP.d()) * damageMult, owner, AbilityUtil.Kind.PROJECTILE, from);
                manager.set(owner, Cool.AB, Math.max(0, manager.get(owner, Cool.AB) - BLUE_COOLDOWN_CUT.d()));
                world.playSound(hit.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 1.2f);
            }
        }
    }


    // =========================================================================
    // 보조: 속임수
    // =========================================================================

    private void startTrick(Player player, AbilityManager manager) {
        UUID uuid = player.getUniqueId();
        if (tricking.contains(uuid) || !manager.isReady(player, Cool.AC)) return;

        clones.put(uuid, AbilityUtil.spawnClone(player));
        tricking.add(uuid);
        if (!player.getAllowFlight()) {
            player.setAllowFlight(true);
            flightGranted.add(uuid);
        }
        player.setFlying(true);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ILLUSIONER_CAST_SPELL, 1.0f, 1.2f);
        manager.setCooldown(player, Cool.AC, TRICK_COOLDOWN.d());

        long ticks = Math.round((TRICK_BASE.d() + StatBridge.getMagic(player) * TRICK_PER_AP.d()) * 20);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> endTrick(uuid, true), ticks);

        // 속임수 중 : 강제 비행 + 100m 안의 나를 뺀 모든 엔티티 발광 (끝날 때까지)
        BukkitRunnable task = new BukkitRunnable() {
            private long t = 0;

            @Override
            public void run() {
                Player p = plugin.getServer().getPlayer(uuid);
                if (p == null || !tricking.contains(uuid) || t >= ticks) {
                    cancel();
                    return;
                }
                if (!p.getAllowFlight()) {
                    p.setAllowFlight(true);
                    flightGranted.add(uuid);
                }
                if (!p.isFlying()) p.setFlying(true);
                if (t % 5 == 0) {
                    int left = (int) Math.max(1, ticks - t);
                    for (LivingEntity e : p.getWorld().getNearbyLivingEntities(p.getLocation(), TRICK_GLOW_RANGE.d())) {
                        if (e == p || e.isDead()) continue;
                        if (e.getLocation().distanceSquared(p.getLocation()) > TRICK_GLOW_RANGE.d() * TRICK_GLOW_RANGE.d()) continue;
                        PotionEffect cur = e.getPotionEffect(PotionEffectType.GLOWING);
                        if (cur != null && cur.getDuration() >= left) continue;
                        e.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, left, 0, false, false, false));
                    }
                }
                t++;
            }
        };
        task.runTaskTimer(plugin, 0L, 1L);
        trickTasks.put(uuid, task);
    }

    /** 속임수 중에는 비행을 끌 수 없음 */
    @EventHandler(ignoreCancelled = true)
    public void onToggleFlight(PlayerToggleFlightEvent event) {
        if (!event.isFlying() && tricking.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    private void endTrick(UUID uuid, boolean dropToGround) {
        if (!tricking.remove(uuid)) return;
        BukkitRunnable task = trickTasks.remove(uuid);
        if (task != null) task.cancel();
        Mannequin clone = clones.remove(uuid);
        if (clone != null) clone.remove();

        Player player = plugin.getServer().getPlayer(uuid);
        if (player == null) {
            flightGranted.remove(uuid);
            return;
        }
        if (flightGranted.remove(uuid)) {
            player.setFlying(false);
            player.setAllowFlight(false);
        }
        if (dropToGround) {
            Location ground = AbilityUtil.groundBelow(player.getLocation(), 320);
            if (ground != null) {
                ground.setYaw(player.getLocation().getYaw());
                ground.setPitch(player.getLocation().getPitch());
                player.teleport(ground);
                player.setFallDistance(0);
            }
        }
    }

    /** 속임수 중에는 공격·아이템 사용·설치·파괴·버튼 등 상호작용 불가 */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        if (tricking.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteractEntity(PlayerInteractEntityEvent event) {
        if (tricking.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        if (tricking.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlace(BlockPlaceEvent event) {
        if (tricking.contains(event.getPlayer().getUniqueId())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player p && tricking.contains(p.getUniqueId())) event.setCancelled(true);
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        State s = states.get(player.getUniqueId());
        if (s != null && s.phase == Phase.CYCLING) {
            Card c = cycledCard(s);
            return Component.text("카드 선택 : ", NamedTextColor.GRAY)
                    .append(Component.text("[" + c.label + "]", TextColor.color(c.rgb)))
                    .append(Component.text("  (F 로 확정)", NamedTextColor.DARK_GRAY));
        }
        if (s != null && s.phase == Phase.HOLDING) {
            double left = Math.max(0, (s.holdUntil - System.currentTimeMillis()) / 1000.0);
            return Component.text(s.card.label + " 카드 ", TextColor.color(s.card.rgb))
                    .append(Component.text(Cool.format(left) + "s  좌클릭으로 던지기", NamedTextColor.GRAY));
        }
        double ab = manager.get(player, Cool.AB), ac = manager.get(player, Cool.AC);
        if (ab <= 0 && ac <= 0) return null;
        StringBuilder text = new StringBuilder();
        if (ab > 0) text.append("덱섞기 ").append(Cool.format(ab)).append("s");
        if (ac > 0) text.append(ab > 0 ? "  |  " : "").append("속임수 ").append(Cool.format(ac)).append("s");
        return Component.text(text.toString(), NamedTextColor.GRAY);
    }

    @Override
    public void clear(UUID uuid) {
        states.remove(uuid);
        hideVisual(plugin.getServer().getPlayer(uuid), uuid);
        endTrick(uuid, false);
    }
}
