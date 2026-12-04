package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;
import org.ratta.minecraftCookieAbility.ability.Ability;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.ability.AbilityUtil;
import org.ratta.minecraftCookieAbility.ability.Cool;
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.DoubleFunction;

/**
 * 98번 - 대나무 (Claude, 2026-12-04)   [유틸: 앉기 + F]
 *   패시브 : 9단 점프 (땅 점프 + 공중에서 점프 키 8번)
 *   [앉기 + F] 무장 (최대 15초, 다시 앉기 + F · 칸 바꾸기 = 끝, 끝난 뒤 쿨타임 30초) : 든 아이템이 대나무 모양 (리소스팩 bamboo_stalk:stalk), 이동 속도 +40%
 *     평타 (좌클릭) = 4연타, 사거리 +10%, 한 번 휘두르기 0.2초 + 끝난 뒤 최소 0.2초 (공격 속도 영향), 0.6초 안 치면 1타부터
 *       1타 : 오른쪽 → 왼쪽, 왼쪽으로 15도 올라가며 / 2타 : 왼쪽 → 오른쪽 수평 / 3타 : 위 → 아래, 25도 비스듬히 (위가 왼쪽 — 임의로 정한 값)
 *       4타 : 찌르기 (사거리 +40%, 폭 0.5, 넉백 4m), 끝나고 0.7초 딜레이
 *       피해 = 공격력 25%, 넉백 X (4타만). 이펙트 = 연두색, 끝 부분만 초록색
 *     휘두르는 동안 (0.2초) 앞쪽 (바라보는 방향 180도) : 날아오는 투사체를 부숨 · 히트스캔 · 근접 피해 상쇄
 */
public class Ability98_Bamboo implements Ability, Listener {

    private static final int AIR_JUMPS = 8;                     // 9단 = 땅 + 8
    private static final double JUMP_VY = 0.42;

    private static final long ARM_MS = 15000;
    private static final double COOLDOWN = 30;
    private static final double MOVE_MULT = 1.4;
    private static final double REACH_MULT = 1.1, THRUST_REACH_MULT = 1.4;
    private static final int SWING_TICKS = 4;                   // 0.2초
    private static final long GAP_MS = 200;                     // 휘두르기가 끝난 뒤 최소 (검 기준, 공격 속도 영향)
    private static final long THRUST_DELAY_MS = 700;
    private static final long COMBO_RESET_MS = 600;
    private static final double RATIO = 0.25;
    private static final double ARC_DEG = 60;                   // 휘두르기 좌우 ±60도 — 임의로 정한 값
    private static final double THRUST_WIDTH = 0.5;
    private static final double THRUST_KNOCK = 4.0;
    private static final double SAMPLE_STEP = 0.3, HIT_PAD = 0.25;
    private static final double[] TRAIL_R = {0.45, 0.65, 0.85, 1.0};
    private static final Particle.DustOptions LIME = new Particle.DustOptions(Color.fromRGB(0xA8E86A), 1.0f);
    private static final Particle.DustOptions GREEN = new Particle.DustOptions(Color.fromRGB(0x2E8B2E), 1.1f);
    private static final NamespacedKey MODEL = new NamespacedKey("bamboo_stalk", "stalk");
    private static final TextColor BAMBOO = TextColor.color(0x7CC34A);
    private static final String SRC = "bamboo";

    private static final class State {
        // 점프
        int airJumps;
        boolean jumpHeld;
        // 무장
        boolean on;
        int slot = -1;
        long until;
        // 평타
        int combo;                    // 다음 타 (0 ~ 3)
        int swing = -1;               // 지금 휘두르는 타 (-1 = 없음)
        int t;
        long nextAttack, lastEnd;
        double reach, dmg;
        final Set<UUID> hit = new HashSet<>();
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final NamespacedKey kOrig, kOrigName;

    public Ability98_Bamboo(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        kOrig = new NamespacedKey(plugin, "bamboo_orig_model");
        kOrigName = new NamespacedKey(plugin, "bamboo_orig_name");
        PlayerSpeed.init(plugin);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickAll, 1L, 1L);
    }

    @Override
    public int id() {
        return 98;
    }

    @Override
    public String name() {
        return "대나무";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    private boolean owns(Player p) {
        return plugin.getAbilityManager() != null && plugin.getAbilityManager().getAbility(p) == this;
    }

    // =========================================================================
    // 패시브 : 9단 점프
    // =========================================================================

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        Player p = event.getPlayer();
        if (!owns(p)) return;
        State s = state(p);
        boolean jump = event.getInput().isJump();
        boolean pressed = jump && !s.jumpHeld;
        s.jumpHeld = jump;
        if (!pressed || p.isOnGround() || p.isFlying() || p.isGliding() || p.isSwimming() || p.isInsideVehicle()
                || p.isInWater() || p.isClimbing() || p.getGameMode() == GameMode.SPECTATOR) return;
        if (s.airJumps >= AIR_JUMPS || AbilityUtil.isSilenced(p)) return;
        s.airJumps++;
        Vector v = p.getVelocity();
        p.setVelocity(new Vector(v.getX(), JUMP_VY, v.getZ()));
        p.setFallDistance(0);
        Location at = p.getLocation();
        p.getWorld().spawnParticle(Particle.DUST, at, 6, 0.25, 0.05, 0.25, 0, LIME);
        p.getWorld().playSound(at, Sound.BLOCK_BAMBOO_STEP, 0.8f, 1.2f + s.airJumps * 0.05f);
    }

    // =========================================================================
    // 무장
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (!AbilityUtil.isUtilCombo(p)) return false;
        State s = state(p);
        if (s.on) {
            end(p, s, true);
            return true;
        }
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return true;
        }
        ItemStack main = p.getInventory().getItemInMainHand();
        if (main.getType().isAir()) {
            m.flashError(p, "대나무로 바꿀 무기를 들어야 합니다");
            return true;
        }
        start(p, s);
        return true;
    }

    private void start(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        ItemStack main = inv.getItemInMainHand();
        ItemMeta meta = main.getItemMeta();
        if (meta == null) return;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(kOrig, PersistentDataType.STRING, meta.hasItemModel() ? meta.getItemModel().toString() : "");
        pdc.set(kOrigName, PersistentDataType.STRING, meta.hasCustomName() ? GsonComponentSerializer.gson().serialize(meta.customName()) : "");
        meta.setItemModel(MODEL);
        meta.customName(Component.text("대나무", BAMBOO).decoration(TextDecoration.ITALIC, false));
        main.setItemMeta(meta);
        inv.setItemInMainHand(main);
        s.on = true;
        s.slot = inv.getHeldItemSlot();
        s.until = System.currentTimeMillis() + ARM_MS;
        s.combo = 0;
        s.swing = -1;
        PlayerSpeed.set(p, SRC, MOVE_MULT, 1, false);
        World w = p.getWorld();
        w.spawnParticle(Particle.DUST, p.getLocation().add(0, 1, 0), 20, 0.4, 0.6, 0.4, 0, LIME);
        w.playSound(p.getLocation(), Sound.BLOCK_BAMBOO_PLACE, 1f, 0.8f);
        plugin.getAbilityManager().showActionBar(p);
    }

    /** 무장 끝 (cooldown = 쿨타임 시작) */
    private void end(Player p, State s, boolean cooldown) {
        if (!s.on) return;
        s.on = false;
        s.swing = -1;
        restoreInventory(p);
        PlayerSpeed.clear(p, SRC);
        if (cooldown && p.isOnline()) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BAMBOO_BREAK, 0.8f, 1.0f);
    }

    private boolean tagged(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(kOrig, PersistentDataType.STRING);
    }

    private boolean restore(ItemStack it) {
        if (!tagged(it)) return false;
        ItemMeta meta = it.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String orig = pdc.get(kOrig, PersistentDataType.STRING), name = pdc.get(kOrigName, PersistentDataType.STRING);
        pdc.remove(kOrig);
        pdc.remove(kOrigName);
        meta.setItemModel(orig == null || orig.isEmpty() ? null : NamespacedKey.fromString(orig));
        meta.customName(name == null || name.isEmpty() ? null : GsonComponentSerializer.gson().deserialize(name));
        it.setItemMeta(meta);
        return true;
    }

    private void restoreInventory(Player p) {
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack it = inv.getItem(i);
            if (restore(it)) inv.setItem(i, it);
        }
        ItemStack cursor = p.getItemOnCursor();
        if (restore(cursor)) p.setItemOnCursor(cursor);
    }

    // =========================================================================
    // 평타 : 4연타
    // =========================================================================

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on) return false;
        long now = System.currentTimeMillis();
        if (s.swing >= 0 || now < s.nextAttack) return true;
        if (now - s.lastEnd > COMBO_RESET_MS) s.combo = 0;
        s.swing = s.combo;
        s.combo = (s.combo + 1) % 4;
        s.t = 0;
        s.hit.clear();
        AttributeInstance ri = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = ri == null ? 3.0 : ri.getValue();
        s.reach = reach * (s.swing == 3 ? THRUST_REACH_MULT : REACH_MULT);
        s.dmg = StatBridge.getAttackDamage(p) * RATIO;
        World w = p.getWorld();
        if (s.swing == 3) w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.8f, 1.6f);
        else w.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.6f, 1.5f + s.swing * 0.1f);
        return true;
    }

    /** 시선 기준 (+X 왼쪽, +Y 위, +Z 앞) : a = 오른쪽 +, dip = 아래 + */
    private static Vector3f sph(double a, double dip) {
        double ar = Math.toRadians(a), dr = Math.toRadians(dip);
        return new Vector3f((float) (-Math.cos(dr) * Math.sin(ar)), (float) -Math.sin(dr), (float) (Math.cos(dr) * Math.cos(ar)));
    }

    private static final double TAN15 = Math.tan(Math.toRadians(15)), TAN25 = Math.tan(Math.toRadians(25));

    /** k = 0 ~ 1 일 때 휘두르는 방향 */
    private static DoubleFunction<Vector3f> path(int swing) {
        return switch (swing) {
            case 0 -> k -> {                                       // 오른쪽 아래 → 왼쪽 위 (왼쪽으로 15도 올라감)
                double a = ARC_DEG - 2 * ARC_DEG * k;
                return sph(a, a * TAN15);
            };
            case 1 -> k -> sph(-ARC_DEG + 2 * ARC_DEG * k, 0);    // 왼쪽 → 오른쪽 수평
            default -> k -> {                                      // 위 → 아래, 위쪽이 왼쪽으로 25도
                double dip = -60 + 120 * k;
                return sph(dip * TAN25, dip);
            };
        };
    }

    private void tickSwing(Player p, State s) {
        if (s.swing < 0) return;
        s.t++;
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Quaternionf look = CubeModel.look(eye.getYaw(), eye.getPitch());
        Vector ev = eye.toVector();
        guard(p, s, eye);
        if (s.swing == 3) {
            if (s.t == 1) thrust(p, s, w, eye);
        } else {
            DoubleFunction<Vector3f> f = path(s.swing);
            double k0 = (s.t - 1) / (double) SWING_TICKS, k1 = s.t / (double) SWING_TICKS;
            List<Vector> pts = new ArrayList<>();
            int steps = 5;
            for (int j = 0; j <= steps; j++) {
                Vector3f d3 = look.transform(f.apply(k0 + (k1 - k0) * j / steps));
                Vector d = new Vector(d3.x, d3.y, d3.z);
                double max = s.reach;
                for (double r = SAMPLE_STEP; r <= s.reach + 1e-6; r += SAMPLE_STEP) {
                    Vector q = ev.clone().add(d.clone().multiply(r));
                    if (!w.getBlockAt(q.getBlockX(), q.getBlockY(), q.getBlockZ()).isPassable()) {
                        max = r - SAMPLE_STEP;
                        break;
                    }
                    pts.add(q);
                }
                for (double fr : TRAIL_R) {
                    double r = s.reach * fr;
                    if (r > max + 1e-6) break;
                    Vector q = ev.clone().add(d.clone().multiply(r));
                    w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, fr >= 1.0 ? GREEN : LIME);
                }
            }
            for (LivingEntity e : w.getNearbyLivingEntities(eye, s.reach + 2)) {
                if (!AbilityUtil.canHit(p, e) || s.hit.contains(e.getUniqueId())) continue;
                BoundingBox box = e.getBoundingBox().expand(HIT_PAD);
                boolean touched = false;
                for (Vector q : pts) if (box.contains(q)) {
                    touched = true;
                    break;
                }
                if (!touched) continue;
                s.hit.add(e.getUniqueId());
                e.setNoDamageTicks(0);
                AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, s.dmg, p));
                w.spawnParticle(Particle.DUST, e.getLocation().add(0, e.getHeight() / 2, 0), 6, 0.2, 0.3, 0.2, 0, GREEN);
                w.playSound(e.getLocation(), Sound.BLOCK_BAMBOO_HIT, 1f, 1.2f);
            }
        }
        if (s.t >= SWING_TICKS) {
            long now = System.currentTimeMillis();
            s.lastEnd = now;
            long gap = AbilityUtil.attackInterval(p, GAP_MS);
            s.nextAttack = now + (s.swing == 3 ? Math.max(gap, THRUST_DELAY_MS) : gap);
            s.swing = -1;
        }
    }

    private void thrust(Player p, State s, World w, Location eye) {
        Vector dir = eye.getDirection();
        Vector a = eye.toVector();
        double len = s.reach;
        var rt = w.rayTraceBlocks(eye, dir, len, org.bukkit.FluidCollisionMode.NEVER, true);
        if (rt != null) len = rt.getHitPosition().distance(a);
        Vector b = a.clone().add(dir.clone().multiply(len));
        for (double d = 0.4; d <= len; d += 0.25) {
            Vector q = a.clone().add(dir.clone().multiply(d));
            w.spawnParticle(Particle.DUST, q.getX(), q.getY(), q.getZ(), 1, 0.02, 0.02, 0.02, 0, d > len - 0.5 ? GREEN : LIME);
        }
        for (LivingEntity e : w.getNearbyLivingEntities(a.clone().midpoint(b).toLocation(w), len / 2 + 2)) {
            if (!AbilityUtil.canHit(p, e) || s.hit.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToSegment(a, b, e) > THRUST_WIDTH / 2) continue;
            s.hit.add(e.getUniqueId());
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, s.dmg, p));
            Vector rel = e.getLocation().toVector().subtract(p.getLocation().toVector());
            e.setVelocity(AbilityUtil.knockback(rel.lengthSquared() < 1e-4 ? dir : rel, THRUST_KNOCK, 0.25));
            w.spawnParticle(Particle.CRIT, e.getLocation().add(0, e.getHeight() / 2, 0), 8, 0.2, 0.3, 0.2, 0.3);
            w.playSound(e.getLocation(), Sound.BLOCK_BAMBOO_BREAK, 1f, 0.8f);
        }
    }

    // ----- 휘두르는 동안 앞쪽 막기 -----

    /** 앞쪽 (시선 수평 기준 180도) 인지 */
    private static boolean front(Player p, Location from) {
        if (from == null) return false;
        Vector to = from.toVector().subtract(p.getLocation().toVector()).setY(0);
        if (to.lengthSquared() < 1e-6) return true;
        return to.normalize().dot(AbilityUtil.horizontalForward(p)) >= 0;
    }

    /** 앞쪽 사거리 안 투사체를 부숨 */
    private void guard(Player p, State s, Location eye) {
        double r = s.reach + 1;
        for (Entity e : p.getWorld().getNearbyEntities(eye, r, r, r)) {
            if (!(e instanceof Projectile pr) || !pr.isValid()) continue;
            if (pr.getShooter() instanceof Entity sh && sh.equals(p)) continue;
            if (!front(p, pr.getLocation())) continue;
            Location at = pr.getLocation();
            pr.remove();
            p.getWorld().spawnParticle(Particle.DUST, at, 8, 0.15, 0.15, 0.15, 0, GREEN);
            p.getWorld().playSound(at, Sound.BLOCK_BAMBOO_HIT, 1f, 1.6f);
        }
    }

    /** 휘두르는 동안 앞에서 오는 근접 · 투사체 · 히트스캔 피해 = 상쇄 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !s.on || s.swing < 0) return;
        DamageSource src = event.getDamageSource();
        DamageType type = src.getDamageType();
        EntityDamageEvent.DamageCause c = event.getCause();
        boolean melee = c == EntityDamageEvent.DamageCause.ENTITY_ATTACK || c == EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK
                || type == DamageType.PLAYER_ATTACK || type == DamageType.MOB_ATTACK || type == DamageType.MOB_ATTACK_NO_AGGRO;
        boolean shot = c == EntityDamageEvent.DamageCause.PROJECTILE || type == DamageType.ARROW || type == DamageType.TRIDENT
                || type == DamageType.MOB_PROJECTILE || type == DamageType.FIREBALL || type == DamageType.UNATTRIBUTED_FIREBALL;
        if (!melee && !shot) return;
        Location from = src.getDirectEntity() != null && !(src.getDirectEntity() instanceof Player && type == DamageType.ARROW)
                ? src.getDirectEntity().getLocation()
                : src.getCausingEntity() != null ? src.getCausingEntity().getLocation() : src.getSourceLocation();
        if (!front(p, from)) return;
        event.setCancelled(true);
        Location at = p.getEyeLocation().add(AbilityUtil.horizontalForward(p).multiply(0.6));
        p.getWorld().spawnParticle(Particle.DUST, at, 8, 0.2, 0.2, 0.2, 0, GREEN);
        p.getWorld().playSound(at, Sound.BLOCK_BAMBOO_HIT, 1f, 1.4f);
    }

    // =========================================================================
    // 틱
    // =========================================================================

    private void tickAll() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, State> en : new ArrayList<>(states.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            State s = en.getValue();
            if (p == null) continue;
            if (p.isOnGround() || p.isFlying() || p.isInWater()) s.airJumps = 0;
            if (!s.on) continue;
            ItemStack main = p.getInventory().getItemInMainHand();
            if (now >= s.until || p.isDead() || p.getInventory().getHeldItemSlot() != s.slot || !tagged(main) || !owns(p)) {
                end(p, s, true);
                continue;
            }
            tickSwing(p, s);
        }
    }

    // =========================================================================
    // 아이템 보호 · 죽음 · 접속
    // =========================================================================

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) end(p, s, true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) end(p, s, true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) end(p, s, true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack it = event.getItemDrop().getItemStack();
        if (restore(it)) event.getItemDrop().setItemStack(it);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        for (ItemStack it : event.getDrops()) restore(it);
        Player p = event.getEntity();
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) end(p, s, true);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        restoreInventory(event.getPlayer());
        PlayerSpeed.clear(event.getPlayer(), SRC);
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> en : states.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null && en.getValue().on) end(p, en.getValue(), false);
        }
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s != null && s.on) {
            return Component.text(String.format("대나무 %.1fs", Math.max(0, s.until - System.currentTimeMillis()) / 1000.0), BAMBOO);
        }
        double cd = m.get(p, Cool.AB);
        return cd > 0 ? Component.text("대나무 " + Cool.format(cd) + "s", NamedTextColor.GRAY) : null;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && s.on) end(p, s, false);
    }

    @Override
    public void onQuit(UUID uuid) {
        State s = states.get(uuid);
        if (s == null) return;
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && s.on) end(p, s, false);
    }

    @Override
    public void interrupt(Player p) {
        State s = states.get(p.getUniqueId());
        if (s != null) s.swing = -1;
    }
}
