package org.ratta.minecraftCookieAbility.ability.abilities;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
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
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Levelled;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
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
import org.ratta.minecraftCookieAbility.ability.CubeModel;
import org.ratta.minecraftCookieAbility.ability.PlayerSpeed;
import org.ratta.minecraftCookieAbility.ability.StatBridge;
import org.ratta.minecraftCookieAbility.ability.WaterShot;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 96번 - 대머리 (Claude, 2026-12-04)   [유틸: 앉기 + F]
 *   패시브 (무기 변환) : 도끼 · 검을 3초 동안 들고 있으면 변환 (모양 = 리소스팩 ashwake:torch_staff). 든 무기가 바뀌면 (칸 · 종류 · 인벤토리 조작) 풀림
 *     변환 중 : 공격 속도 × 1.3, 이동 속도 +20%, 불타는 대상에게 피해 +25% · 때릴 때마다 화상 +1.5초
 *     기본 공격 = 바라보는 방향 (위아래 포함) 부채꼴 범위 공격 : 반지름 = 상호작용 거리 × 1.2, 각도 120도 — 임의로 정한 값. 피해는 평소 공격과 같음 (차지 비율 · 날카로움 · 발화), 넉백 X
 *     범위 표시 = 94번 궤적처럼 불꽃 + 주황 가루 (오른쪽 → 왼쪽 3틱). 공격 쿨타임이 다 차기 전에는 휘두르지 않음 (항상 100% 피해)
 *     변환된 무기 이름 = "횃불", 내 주변을 밝힘 (클라이언트 빛 블록 15)
 *   [앉기 + F] 대머리 빛 (쿨타임 14초, 쓴 때부터) : 아침 · 낮 (23000 ~ 12000틱) + 머리 위가 하늘로 뚫린 곳, 네더 · 엔드 X, 비 오는 날 X (횃불이 있어도)
 *     횃불 · 랜턴 (진짜 아이템) 을 양손 중 하나에 들거나 무기가 횃불로 변환된 상태면 어디서나 가능하지만 화상 3초
 *     정수리에서 위로 빛기둥 (폭 1m, 30m, 블록에 막힘) 9초. 고개를 숙이면 앞으로 기울고, 완전히 숙이면 정면
 *     빛기둥 안에서 나를 바라보는 (시선 60도 안 — 임의로 정한 값) 대상 : 실명 5초 + 화상 8초 (횃불 3초), 효과 동안 체력 회복 X, 주변에 빛. 한 번 시전에 대상당 1번 — 임의로 정한 값
 */
public class Ability96_Bald implements Ability, Listener {

    // ----- 패시브 -----
    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val CONVERT_MS = Patch.ofInt(96, "passive convert", "convert_ms", 3000, "CONVERT_MS");
    private static final Patch.Val ATK_SPEED_BONUS = Patch.of(96, "passive convert", "atk_speed_bonus", 0.3, "× 1.3");
    private static final Patch.Val MOVE_MULT = Patch.of(96, "passive convert", "move_mult", 1.2, "+20%");
    private static final Patch.Val BURN_BONUS = Patch.of(96, "passive convert", "burn_bonus", 1.25, "불타는 대상 +25%");
    private static final Patch.Val BURN_EXTEND_TICKS = Patch.ofInt(96, "passive convert", "burn_extend_ticks", 30, "불타는 대상을 부채꼴로 때릴 때마다 화상 +1.5초 (사용자)");
    private static final Patch.Val REACH_MULT = Patch.of(96, "passive convert", "reach_mult", 1.2, "REACH_MULT");
    private static final Patch.Val FAN_HALF_DEG = Patch.of(96, "passive convert", "fan_half_deg", 60, "부채꼴 120도 — 임의로 정한 값");
    private static final Patch.Val CHARGE_NEED = Patch.of(96, "passive convert", "charge_need", 0.95, "공격 쿨타임 95% 이상 (네트워크 지연 여유) — 임의로 정한 값");
    private static final Patch.Val BEAM_COOLDOWN = Patch.of(96, "sit F beam", "beam_cooldown", 14, "BEAM_COOLDOWN");
    private static final Patch.Val BEAM_MS = Patch.ofInt(96, "sit F beam", "beam_ms", 9000, "BEAM_MS");
    private static final Patch.Val BEAM_WIDTH = Patch.of(96, "sit F beam", "beam_width", 1.0, "BEAM_WIDTH");
    private static final Patch.Val BEAM_RANGE = Patch.of(96, "sit F beam", "beam_range", 30, "BEAM_RANGE");
    private static final Patch.Val FACE_DEG = Patch.of(96, "sit F beam", "face_deg", 60, "나를 바라본다 = 시선과 나 쪽 방향 사이 60도 안 — 임의로 정한 값");
    private static final Patch.Val BLIND_TICKS = Patch.ofInt(96, "sit F beam", "blind_ticks", 100, "BLIND_TICKS");
    private static final Patch.Val BURN_TICKS = Patch.ofInt(96, "sit F beam", "burn_ticks", 160, "BURN_TICKS");
    private static final Patch.Val TORCH_BURN_TICKS = Patch.ofInt(96, "sit F beam", "torch_burn_ticks", 60, "TORCH_BURN_TICKS");
    // ===== 여기까지 =====
    private static final double FAN_STEP_DEG = 7.5;
    private static final double SAMPLE_STEP = 0.3;
    private static final double HIT_PAD = 0.3;                  // 판정 점이 몸에서 이만큼 떨어져도 맞음 — 임의로 정한 값
    private static final double[] TRAIL_R = {0.45, 0.65, 0.85, 1.0};
    private static final int TRAIL_TICKS = 3;
    private static final int HELD_LIGHT = 15;                   // 변환 중 내 주변 빛 세기
    private static final NamespacedKey MODEL = new NamespacedKey("ashwake", "torch_staff");
    private static final Particle.DustTransition TRAIL = new Particle.DustTransition(Color.fromRGB(0xFF9A2E), Color.fromRGB(0xD8401A), 1.1f);

    // ----- 대머리 빛 -----
    private static final double CROWN_UP = 0.3;                 // 눈 → 정수리
    private static final double OWNER_SKIP = 1.6;               // 내 화면에선 이만큼 떨어진 곳부터 그림 (시야 가림 방지) — 임의로 정한 값
    private static final int LIGHT_LEVEL = 12;                  // 불탄 대상 주변 빛 세기 — 임의로 정한 값

    private static final class State {
        // 변환
        int slot = -1;
        Material type;
        long holdSince;
        boolean converted;
        long lastSwing;
        long lastSwingAt;
        Location light;             // 변환 중 내 주변 빛 (클라이언트 빛 블록)
        // 빛
        Beam beam;
    }

    private static final class Beam {
        BukkitRunnable task;
        final List<BlockDisplay> others = new ArrayList<>(), mine = new ArrayList<>();
        final List<BlockDisplay> bounce = new ArrayList<>();   // 다중 발사 : 벽에 1번 튕긴 빛 (모두에게 보임)
        final Set<UUID> hit = new HashSet<>();
        long until;
        boolean torch;
    }

    /** 대머리 빛에 맞은 대상 : 끝나는 시각 (회복 X · 빛) */
    private static final class Burned {
        long until;
        Location light;
    }

    private final MinecraftCookieAbility plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private final Map<UUID, Burned> burned = new HashMap<>();
    private final NamespacedKey kOrig, kOrigName, kAtkSpeed;

    public Ability96_Bald(MinecraftCookieAbility plugin) {
        this.plugin = plugin;
        kOrig = new NamespacedKey(plugin, "bald_orig_model");
        kOrigName = new NamespacedKey(plugin, "bald_orig_name");
        kAtkSpeed = new NamespacedKey(plugin, "bald_atkspeed");
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
        new BukkitRunnable() {
            @Override
            public void run() {
                tickBurned();
            }
        }.runTaskTimer(plugin, 5, 5);
    }

    @Override
    public int id() {
        return 96;
    }

    @Override
    public String name() {
        return "대머리";
    }

    private State state(Player p) {
        return states.computeIfAbsent(p.getUniqueId(), k -> new State());
    }

    // =========================================================================
    // 패시브 : 무기 변환
    // =========================================================================

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player p, AbilityManager m) {
        State s = state(p);
        PlayerInventory inv = p.getInventory();
        ItemStack main = inv.getItemInMainHand();
        int slot = inv.getHeldItemSlot();
        boolean weapon = isWeapon(main);
        long now = System.currentTimeMillis();
        if (s.converted) {
            if (weapon && slot == s.slot && main.getType() == s.type && tagged(main)) {
                updateLight(p, s, false);
                return;
            }
            revert(p, s);
            s.holdSince = 0;
        }
        if (!weapon || p.isDead()) {
            s.holdSince = 0;
            s.slot = -1;
            return;
        }
        if (s.holdSince == 0 || slot != s.slot || main.getType() != s.type) {
            s.slot = slot;
            s.type = main.getType();
            s.holdSince = now;
        } else if (now - s.holdSince >= CONVERT_MS.l()) {
            convert(p, s);
        }
    }

    /** 도끼 · 검 (곡괭이 X) */
    private static boolean isWeapon(ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        return n.endsWith("_SWORD") || n.endsWith("_AXE");
    }

    private boolean tagged(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(kOrig, PersistentDataType.STRING);
    }

    private void convert(Player p, State s) {
        PlayerInventory inv = p.getInventory();
        ItemStack main = inv.getItemInMainHand();
        ItemMeta meta = main.getItemMeta();
        if (meta == null) return;
        NamespacedKey orig = meta.hasItemModel() ? meta.getItemModel() : null;
        meta.getPersistentDataContainer().set(kOrig, PersistentDataType.STRING, orig == null ? "" : orig.toString());
        meta.getPersistentDataContainer().set(kOrigName, PersistentDataType.STRING,
                meta.hasCustomName() ? GsonComponentSerializer.gson().serialize(meta.customName()) : "");
        meta.setItemModel(MODEL);
        meta.customName(Component.text("횃불", NamedTextColor.GOLD).decoration(TextDecoration.ITALIC, false));
        main.setItemMeta(meta);
        inv.setItemInMainHand(main);
        AttributeInstance as = p.getAttribute(Attribute.ATTACK_SPEED);
        if (as != null) {
            as.removeModifier(kAtkSpeed);
            as.addModifier(new AttributeModifier(kAtkSpeed, ATK_SPEED_BONUS.d(), AttributeModifier.Operation.MULTIPLY_SCALAR_1, EquipmentSlotGroup.ANY));
        }
        PlayerSpeed.set(p, "bald", MOVE_MULT.d(), 1.0, false);
        s.converted = true;
        s.lastSwing = 0;
        World w = p.getWorld();
        Location at = p.getLocation().add(0, 1.0, 0);
        w.spawnParticle(Particle.FLAME, at, 20, 0.35, 0.5, 0.35, 0.03);
        w.spawnParticle(Particle.LAVA, at, 4, 0.3, 0.3, 0.3, 0);
        w.playSound(at, Sound.ITEM_FIRECHARGE_USE, 0.8f, 0.8f);
    }

    /** 변환 풀기 : 인벤토리 (+ 커서) 의 변환된 무기 모양을 모두 원래대로 */
    private void revert(Player p, State s) {
        s.converted = false;
        updateLight(p, s, true);
        restoreInventory(p);
        AttributeInstance as = p.getAttribute(Attribute.ATTACK_SPEED);
        if (as != null) as.removeModifier(kAtkSpeed);
        PlayerSpeed.clear(p, "bald");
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

    /** 변환 표시가 있으면 원래 모양으로 (바꿨으면 true) */
    private boolean restore(ItemStack it) {
        if (!tagged(it)) return false;
        ItemMeta meta = it.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String orig = pdc.get(kOrig, PersistentDataType.STRING);
        String name = pdc.get(kOrigName, PersistentDataType.STRING);
        pdc.remove(kOrig);
        pdc.remove(kOrigName);
        meta.setItemModel(orig == null || orig.isEmpty() ? null : NamespacedKey.fromString(orig));
        meta.customName(name == null || name.isEmpty() ? null : GsonComponentSerializer.gson().deserialize(name));
        it.setItemMeta(meta);
        return true;
    }

    /** 변환 중 : 눈 칸 (안 되면 발 칸) 에 빛 블록을 근처 사람에게 보냄. off = 끔 */
    private void updateLight(Player p, State s, boolean off) {
        Location want = null;
        if (!off && p.isOnline() && !p.isDead()) {
            Block eye = p.getEyeLocation().getBlock(), feet = p.getLocation().getBlock();
            if (eye.getType().isAir()) want = eye.getLocation();
            else if (feet.getType().isAir()) want = feet.getLocation();
        }
        boolean refresh = Bukkit.getCurrentTick() % 40 == 0;          // 2초마다 다시 보냄 (청크 다시 받기 대비)
        if (want != null && want.equals(s.light) && !refresh) return;
        if (s.light != null && !s.light.equals(want)) sendReal(s.light);
        s.light = want;
        if (want != null) sendLight(want, HELD_LIGHT);
    }

    private static void sendLight(Location at, int level) {
        BlockData light = Material.LIGHT.createBlockData();
        if (light instanceof Levelled lv) lv.setLevel(level);
        for (Player v : at.getWorld().getPlayers()) {
            if (v.getLocation().distanceSquared(at) <= 64 * 64) v.sendBlockChange(at, light);
        }
    }

    private static void sendReal(Location at) {
        if (at.getWorld() == null) return;
        BlockData real = at.getBlock().getBlockData();
        for (Player v : at.getWorld().getPlayers()) {
            if (v.getLocation().distanceSquared(at) <= 80 * 80) v.sendBlockChange(at, real);
        }
    }

    // ----- 기본 공격 = 부채꼴 -----

    @Override
    public boolean onLeftClick(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        if (s == null || !s.converted) return false;
        swing(p, s, null);
        return false;                                              // 허공 · 블록 클릭은 그대로 (블록 부수기 O)
    }

    /** 변환 중 바닐라 근접 공격 · 휩쓸기 = 취소하고 부채꼴로 */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMelee(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return;
        if (!(event.getDamager() instanceof Player p)) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c != EntityDamageEvent.DamageCause.ENTITY_ATTACK && c != EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK) return;
        State s = states.get(p.getUniqueId());
        if (s == null || !s.converted) return;
        event.setCancelled(true);
        if (c == EntityDamageEvent.DamageCause.ENTITY_ATTACK && event.getEntity() instanceof LivingEntity t) swing(p, s, t);
    }

    private void swing(Player p, State s, LivingEntity direct) {
        long now = System.currentTimeMillis();
        if (now - s.lastSwingAt < 80) return;                      // 같은 클릭이 두 번 들어옴 (허공 클릭 + 엔티티 공격)
        s.lastSwingAt = now;
        AttributeInstance asAttr = p.getAttribute(Attribute.ATTACK_SPEED);
        double speed = asAttr == null ? 1.6 : Math.max(0.1, asAttr.getValue());
        double charge = s.lastSwing == 0 ? 1 : Math.min(1, (now - s.lastSwing) / (1000.0 / speed));
        if (charge < CHARGE_NEED.d()) return;                          // 공격 쿨타임이 다 차기 전 = 휘두르기 X (기다리던 시간도 그대로, 2026-12-04)
        s.lastSwing = now;
        double mult = 1.0;
        ItemStack weapon = p.getInventory().getItemInMainHand();
        int sharp = weapon.getEnchantmentLevel(Enchantment.SHARPNESS);
        int fire = weapon.getEnchantmentLevel(Enchantment.FIRE_ASPECT);
        double dmg = StatBridge.getAttackDamage(p) * mult + (sharp > 0 ? (0.5 * sharp + 0.5) * charge : 0);
        AttributeInstance ri = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = (ri == null ? 3.0 : ri.getValue()) * REACH_MULT.d();

        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Quaternionf look = CubeModel.look(eye.getYaw(), eye.getPitch());
        Vector ev = eye.toVector();
        int n = (int) Math.round(2 * FAN_HALF_DEG.d() / FAN_STEP_DEG);
        List<Vector> pts = new ArrayList<>();
        double[] maxR = new double[n + 1];
        Vector[] dirs = new Vector[n + 1];
        for (int j = 0; j <= n; j++) {
            double a = FAN_HALF_DEG.d() - j * FAN_STEP_DEG;            // 오른쪽 → 왼쪽
            Vector d = dir(look, a);
            dirs[j] = d;
            double max = reach;
            for (double r = SAMPLE_STEP; r <= reach + 1e-6; r += SAMPLE_STEP) {
                Vector q = ev.clone().add(d.clone().multiply(r));
                if (!w.getBlockAt(q.getBlockX(), q.getBlockY(), q.getBlockZ()).isPassable()) {
                    max = r - SAMPLE_STEP;
                    break;
                }
                pts.add(q);
            }
            maxR[j] = max;
        }
        // 궤적 (3틱 동안 오른쪽 → 왼쪽)
        for (int t = 0; t < TRAIL_TICKS; t++) {
            final int from = t * (n + 1) / TRAIL_TICKS, to = (t + 1) * (n + 1) / TRAIL_TICKS;
            Runnable draw = () -> {
                for (int j = from; j < to; j++) {
                    for (int k = 0; k < TRAIL_R.length; k++) {
                        double r = reach * TRAIL_R[k];
                        if (r > maxR[j] + 1e-6) break;
                        Vector q = ev.clone().add(dirs[j].clone().multiply(r));
                        if ((j + k) % 2 == 0) w.spawnParticle(Particle.FLAME, q.getX(), q.getY(), q.getZ(), 1, 0.02, 0.02, 0.02, 0.005);
                        else w.spawnParticle(Particle.DUST_COLOR_TRANSITION, q.getX(), q.getY(), q.getZ(), 1, 0, 0, 0, 0, TRAIL);
                    }
                }
            };
            if (t == 0) draw.run();
            else Bukkit.getScheduler().runTaskLater(plugin, draw, t);
        }
        w.playSound(eye, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.1f);
        w.playSound(eye, Sound.ITEM_FIRECHARGE_USE, 0.25f, 1.4f);

        boolean any = false;
        for (LivingEntity e : w.getNearbyLivingEntities(eye, reach + 2)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            boolean touched = e == direct;
            if (!touched) {
                BoundingBox box = e.getBoundingBox().expand(HIT_PAD);
                for (Vector q : pts) if (box.contains(q)) {
                    touched = true;
                    break;
                }
            }
            if (!touched) continue;
            boolean burning = e.getFireTicks() > 0;
            double d = burning ? dmg * BURN_BONUS.d() : dmg;
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, d, p));
            if (fire > 0) e.setFireTicks(Math.max(e.getFireTicks(), 80 * fire));
            if (burning && e.isValid() && !e.isDead()) e.setFireTicks(e.getFireTicks() + BURN_EXTEND_TICKS.i());   // 불타는 대상을 때릴 때마다 화상 +1.5초 (2026-12-06 사용자)
            Location at = e.getLocation().add(0, e.getHeight() / 2, 0);
            w.spawnParticle(Particle.FLAME, at, 6, 0.2, 0.3, 0.2, 0.02);
            if (!any) {
                any = true;
                w.playSound(at, charge > 0.9 ? Sound.ENTITY_PLAYER_ATTACK_STRONG : Sound.ENTITY_PLAYER_ATTACK_WEAK, 0.9f, 1f);
            }
        }
    }

    /** 시선 기준 오른쪽 a 도 방향 (위아래로 보면 면도 같이 기울어짐) */
    private static Vector dir(Quaternionf look, double a) {
        double ar = Math.toRadians(a);
        Vector3f v = look.transform(new Vector3f((float) -Math.sin(ar), 0, (float) Math.cos(ar)));
        return new Vector(v.x, v.y, v.z);
    }

    // ----- 변환된 무기가 밖으로 나가지 않게 -----

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        State s = states.get(p.getUniqueId());
        if (s != null && s.converted) revert(p, s);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.converted) {
            revert(p, s);
            s.holdSince = 0;
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        State s = states.get(p.getUniqueId());
        if (s != null && s.converted) {
            revert(p, s);
            s.holdSince = 0;
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        ItemStack it = event.getItemDrop().getItemStack();
        if (restore(it)) event.getItemDrop().setItemStack(it);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent event) {
        Player p = event.getEntity();
        for (ItemStack it : event.getDrops()) restore(it);
        State s = states.get(p.getUniqueId());
        if (s != null) {
            if (s.converted) revert(p, s);
            s.holdSince = 0;
            stopBeam(s);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player p = event.getPlayer();                             // 서버가 꺼질 때 변환 중이었으면 모양 복구
        restoreInventory(p);
        AttributeInstance as = p.getAttribute(Attribute.ATTACK_SPEED);
        if (as != null) as.removeModifier(kAtkSpeed);
        PlayerSpeed.clear(p, "bald");
    }

    @EventHandler
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, State> e : states.entrySet()) {
            Player p = Bukkit.getPlayer(e.getKey());
            stopBeam(e.getValue());
            if (p != null && e.getValue().converted) revert(p, e.getValue());
        }
        for (UUID id : new ArrayList<>(burned.keySet())) endBurned(id);
    }

    // =========================================================================
    // 앉기 + F : 대머리 빛
    // =========================================================================

    @Override
    public boolean onSwapHand(Player p, AbilityManager m) {
        if (!AbilityUtil.isUtilCombo(p)) return false;
        State s = state(p);
        if (s.beam != null) return true;
        if (!m.isReady(p, Cool.AB)) {
            m.coolSound(p);
            return true;
        }
        if (p.getWorld().hasStorm()) {                              // 비 오는 날 = 횃불을 들어도 X (2026-12-04)
            m.flashError(p, "비 오는 날에는 쓸 수 없습니다");
            return true;
        }
        boolean torch = holdsTorch(p) || s.converted;              // 변환된 횃불 무기도 진짜 횃불처럼 (2026-12-06 사용자)
        if (!torch && !sunny(p)) {
            m.flashError(p, "낮에 하늘이 보이는 곳에서만 쓸 수 있습니다 (횃불 · 랜턴을 들면 어디서나)");
            return true;
        }
        m.setCooldown(p, Cool.AB, BEAM_COOLDOWN.d());
        startBeam(p, s, torch);
        return true;
    }

    private static boolean holdsTorch(Player p) {
        return isTorch(p.getInventory().getItemInMainHand()) || isTorch(p.getInventory().getItemInOffHand());
    }

    /** 횃불 (레드스톤 횃불 X) · 랜턴 (바다 랜턴 X) */
    private static boolean isTorch(ItemStack it) {
        if (it == null) return false;
        String n = it.getType().name();
        if (n.endsWith("TORCH")) return !n.equals("REDSTONE_TORCH");
        return n.endsWith("LANTERN") && !n.equals("SEA_LANTERN");
    }

    /** 오버월드 아침 · 낮 + 머리 위가 하늘 */
    private static boolean sunny(Player p) {
        World w = p.getWorld();
        if (w.getEnvironment() != World.Environment.NORMAL) return false;
        long t = w.getTime() % 24000;
        if (!(t >= 23000 || t < 12000)) return false;
        Location eye = p.getEyeLocation();
        return w.getHighestBlockYAt(eye) < eye.getY();
    }

    private void startBeam(Player p, State s, boolean torch) {
        Beam b = new Beam();
        b.until = System.currentTimeMillis() + BEAM_MS.l();
        b.torch = torch;
        s.beam = b;
        World w = p.getWorld();
        Location at = p.getEyeLocation();
        at.setYaw(0);
        at.setPitch(0);
        b.others.add(display(w, at, Material.YELLOW_STAINED_GLASS));
        b.others.add(display(w, at, Material.WHITE_STAINED_GLASS));
        b.mine.add(display(w, at, Material.YELLOW_STAINED_GLASS));
        b.mine.add(display(w, at, Material.WHITE_STAINED_GLASS));
        for (BlockDisplay d : b.others) p.hideEntity(plugin, d);
        for (BlockDisplay d : b.mine) {
            d.setVisibleByDefault(false);
            p.showEntity(plugin, d);
        }
        if (AbilityUtil.multishot(p)) {
            b.bounce.add(display(w, at, Material.YELLOW_STAINED_GLASS));
            b.bounce.add(display(w, at, Material.WHITE_STAINED_GLASS));
        }
        w.playSound(at, Sound.BLOCK_BEACON_ACTIVATE, 1f, 1.6f);
        w.playSound(at, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 0.8f);
        b.task = new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead() || System.currentTimeMillis() >= b.until || s.beam != b
                        || plugin.getAbilityManager().getAbility(p) != Ability96_Bald.this) {
                    stopBeam(s);
                    return;
                }
                tickBeam(p, b, tick++);
            }
        };
        tickBeam(p, b, -1);
        b.task.runTaskTimer(plugin, 1, 1);
    }

    private BlockDisplay display(World w, Location at, Material m) {
        return w.spawn(at, BlockDisplay.class, d -> {
            d.setBlock(m.createBlockData());
            d.setBrightness(new Display.Brightness(15, 15));
            d.setPersistent(false);
            d.setShadowRadius(0);
            d.setTeleportDuration(1);
            d.setInterpolationDuration(1);
            d.setViewRange(2.0f);
        });
    }

    private void tickBeam(Player p, Beam b, int tick) {
        World w = p.getWorld();
        Location loc = p.getLocation();
        double yaw = Math.toRadians(loc.getYaw()), pitch = Math.toRadians(loc.getPitch());
        Vector fwd = new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
        Vector dir = fwd.multiply(Math.sin(pitch)).add(new Vector(0, Math.cos(pitch), 0)).normalize();   // 머리의 위쪽 (숙이면 앞으로)
        Location crown = p.getEyeLocation().add(dir.clone().multiply(CROWN_UP));
        double len = WaterShot.clip(w, crown.toVector(), dir, BEAM_RANGE.d());
        RayTraceResult rt = w.rayTraceBlocks(crown, dir, len, FluidCollisionMode.NEVER, true);
        if (rt != null) len = rt.getHitPosition().distance(crown.toVector());
        Quaternionf q = CubeModel.lookAlong(dir);
        Location at = crown.clone();
        at.setYaw(0);
        at.setPitch(0);
        pose(b.others, at, q, 0, len);
        pose(b.mine, at, q, Math.min(OWNER_SKIP, len), len);

        Vector a = crown.toVector(), end = a.clone().add(dir.clone().multiply(len));
        if (tick % 2 == 0) beamHits(p, b, w, a, end, dir, len);
        if (!b.bounce.isEmpty()) {                          // 다중 발사 : 벽에 1번 튕김 (사거리 다시)
            if (rt != null && rt.getHitBlockFace() != null) {
                Vector n = rt.getHitBlockFace().getDirection();
                Vector r = dir.clone().subtract(n.clone().multiply(2 * dir.dot(n))).normalize();
                Location from = end.toLocation(w).add(n.clone().multiply(0.05));
                double len2 = WaterShot.clip(w, from.toVector(), r, BEAM_RANGE.d());
                RayTraceResult rt2 = w.rayTraceBlocks(from, r, len2, FluidCollisionMode.NEVER, true);
                if (rt2 != null) len2 = rt2.getHitPosition().distance(from.toVector());
                Location at2 = from.clone();
                at2.setYaw(0);
                at2.setPitch(0);
                pose(b.bounce, at2, CubeModel.lookAlong(r), 0, len2);
                if (tick % 2 == 0) beamHits(p, b, w, from.toVector(), from.toVector().add(r.clone().multiply(len2)), r, len2);
            } else {
                pose(b.bounce, at, q, 0, 0.01);
            }
        }
        if (tick % 20 == 0) w.playSound(crown, Sound.BLOCK_BEACON_AMBIENT, 0.6f, 1.8f);
    }

    private void beamHits(Player p, Beam b, World w, Vector a, Vector end, Vector dir, double len) {
        for (int i = 0; i < 3; i++) {
            Vector pt = a.clone().add(dir.clone().multiply(Math.random() * len));
            w.spawnParticle(Particle.END_ROD, pt.getX(), pt.getY(), pt.getZ(), 1, 0.25, 0.25, 0.25, 0.01);
        }
        for (LivingEntity e : w.getNearbyLivingEntities(a.clone().midpoint(end).toLocation(w), len / 2 + 2)) {
            if (!AbilityUtil.canHit(p, e) || b.hit.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToSegment(a, end, e) > BEAM_WIDTH.d() / 2) continue;
            if (!facing(e, p)) continue;
            b.hit.add(e.getUniqueId());
            dazzle(e, b.torch);
        }
    }

    private static void pose(List<BlockDisplay> ds, Location at, Quaternionf q, double start, double len) {
        double l = Math.max(0.01, len - start);
        for (int i = 0; i < ds.size(); i++) {
            BlockDisplay d = ds.get(i);
            float wdt = (float) (i == 0 ? BEAM_WIDTH.d() : BEAM_WIDTH.d() * 0.45);
            Vector3f tr = new Quaternionf(q).transform(new Vector3f(-wdt / 2, -wdt / 2, (float) start));
            d.teleport(at);
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(1);
            d.setTransformation(new Transformation(tr, new Quaternionf(q), new Vector3f(wdt, wdt, (float) l), new Quaternionf()));
        }
    }

    /** e 가 p 쪽을 바라보는지 */
    private static boolean facing(LivingEntity e, Player p) {
        Location eye = e.getEyeLocation();
        Vector look = eye.getDirection();
        Vector to = p.getEyeLocation().toVector().subtract(eye.toVector());
        if (to.lengthSquared() < 1e-6) return true;
        return look.angle(to) <= Math.toRadians(FACE_DEG.d());
    }

    private void dazzle(LivingEntity e, boolean torch) {
        int burn = torch ? TORCH_BURN_TICKS.i() : BURN_TICKS.i();
        e.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, BLIND_TICKS.i(), 0, false, true, true));
        e.setFireTicks(Math.max(e.getFireTicks(), burn));
        Burned bd = burned.computeIfAbsent(e.getUniqueId(), k -> new Burned());
        bd.until = Math.max(bd.until, System.currentTimeMillis() + Math.max(BLIND_TICKS.i(), burn) * 50L);
        World w = e.getWorld();
        Location at = e.getEyeLocation();
        w.spawnParticle(Particle.FLASH, at, 1, 0, 0, 0, 0, Color.WHITE);
        w.spawnParticle(Particle.END_ROD, at, 12, 0.3, 0.3, 0.3, 0.05);
        w.playSound(at, Sound.ENTITY_BLAZE_SHOOT, 0.8f, 1.6f);
    }

    private void stopBeam(State s) {
        Beam b = s.beam;
        if (b == null) return;
        s.beam = null;
        if (b.task != null) b.task.cancel();
        for (BlockDisplay d : b.others) d.remove();
        for (BlockDisplay d : b.mine) d.remove();
        for (BlockDisplay d : b.bounce) d.remove();
    }

    // ----- 불탄 대상 : 회복 X · 주변 빛 -----

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onRegain(EntityRegainHealthEvent event) {
        Burned b = burned.get(event.getEntity().getUniqueId());
        if (b != null && System.currentTimeMillis() < b.until) event.setCancelled(true);
    }

    private void tickBurned() {
        long now = System.currentTimeMillis();
        for (Iterator<Map.Entry<UUID, Burned>> it = burned.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<UUID, Burned> e = it.next();
            Entity ent = Bukkit.getEntity(e.getKey());
            Burned b = e.getValue();
            if (!(ent instanceof LivingEntity le) || le.isDead() || !le.isValid() || now >= b.until) {
                revertLight(b);
                it.remove();
                continue;
            }
            Location eye = le.getEyeLocation();
            le.getWorld().spawnParticle(Particle.END_ROD, eye, 2, 0.4, 0.5, 0.4, 0.01);
            Block blk = eye.getBlock();
            Location want = blk.getType().isAir() ? blk.getLocation() : null;
            if (want != null && want.equals(b.light)) continue;
            revertLight(b);
            if (want == null) continue;
            b.light = want;
            sendLight(want, LIGHT_LEVEL);
        }
    }

    private static void revertLight(Burned b) {
        if (b.light == null) return;
        Location at = b.light;
        b.light = null;
        sendReal(at);
    }

    private void endBurned(UUID id) {
        Burned b = burned.remove(id);
        if (b != null) revertLight(b);
    }

    // =========================================================================
    // 액션바 · 정리
    // =========================================================================

    @Override
    public Component actionBar(Player p, AbilityManager m) {
        State s = states.get(p.getUniqueId());
        List<Component> parts = new ArrayList<>();
        if (s != null) {
            long now = System.currentTimeMillis();
            if (s.converted) {
                parts.add(Component.text("불꽃 무기", NamedTextColor.GOLD));
            } else if (s.holdSince > 0) {
                double left = Math.max(0, (CONVERT_MS.l() - (now - s.holdSince)) / 1000.0);
                parts.add(Component.text(String.format("변환 %.1fs", left), NamedTextColor.GRAY));
            }
            if (s.beam != null) {
                parts.add(Component.text(String.format("대머리 빛 %.1fs", Math.max(0, s.beam.until - now) / 1000.0), NamedTextColor.YELLOW));
            }
        }
        double cd = m.get(p, Cool.AB);
        if ((s == null || s.beam == null) && cd > 0) parts.add(Component.text(String.format("대머리 빛 %.1fs", cd), NamedTextColor.GRAY));
        if (parts.isEmpty()) return null;
        Component out = Component.empty();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) out = out.append(Component.text("  |  ", NamedTextColor.DARK_GRAY));
            out = out.append(parts.get(i));
        }
        return out;
    }

    @Override
    public void clear(UUID uuid) {
        State s = states.remove(uuid);
        if (s == null) return;
        stopBeam(s);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && s.converted) revert(p, s);
    }

    @Override
    public void onQuit(UUID uuid) {
        clear(uuid);
    }

    @Override
    public void interrupt(Player player) {
    }
}
