package org.ratta.minecraftCookieAbility.ability.abilities;

import org.ratta.minecraftCookieAbility.ability.Cc;
import org.ratta.minecraftCookieAbility.ability.Patch;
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
 *     손 모양은 숨기고 대나무 디스플레이가 휘두르는 대로 움직임 (94 성전사 망치 방식)
 *     평타 (좌클릭) = 4연타, 사거리 +10%, 간격 = 무기 공격 간격 ÷ 2 (공격 속도 2배), 휘두르기 0.2초 (간격이 더 짧으면 그만큼), 0.6초 안 치면 1타부터
 *       1타 : 오른쪽 → 왼쪽, 왼쪽으로 15도 올라가며 / 2타 : 왼쪽 → 오른쪽 수평 / 3타 : 위 → 아래, 25도 비스듬히 (위가 왼쪽 — 임의로 정한 값)
 *       4타 : 찌르기 (사거리 +40%, 폭 0.5, 넉백 4m), 끝나고 1.2초 딜레이 (딜레이는 4타만)
 *       피해 = 공격력 25%, 넉백 X (4타만). 이펙트 = 연두색, 끝 부분만 초록색
 *     휘두르는 동안 (0.2초) 앞쪽 (바라보는 방향 180도) : 날아오는 투사체를 부숨 · 히트스캔 · 근접 피해 상쇄
 */
public class Ability98_Bamboo implements Ability, Listener {

    // ===== /rk-patch 로 바꿀 수 있는 수치 (patch.yml, 기본값 = 여기) =====
    private static final Patch.Val AIR_JUMPS = Patch.ofInt(98, "passive", "air_jumps", 8, "9단 = 땅 + 8");
    private static final Patch.Val JUMP_VY = Patch.of(98, "passive", "jump_vy", 0.42, "JUMP_VY");
    private static final Patch.Val COOLDOWN = Patch.of(98, "sit F arm", "cooldown", 30, "COOLDOWN");
    private static final Patch.Val ARM_MS = Patch.ofInt(98, "sit F arm", "arm_ms", 18000, "기본 18초 + 마법 5당 1초 (사용자 2026-12-05)");
    private static final Patch.Val ARM_MS_PER_AP = Patch.of(98, "sit F arm", "arm_ms_per_ap", 1000.0 / 5, "ARM_MS_PER_AP");
    private static final Patch.Val WINDUP_MS = Patch.ofInt(98, "sit F arm", "windup_ms", 1000, "켤 때 선딜 1초 (그동안 평타 X)");
    private static final Patch.Val HIT_EXTEND_MS = Patch.ofInt(98, "sit F arm", "hit_extend_ms", 1000, "능력으로 피해를 주면 +1초, 1.1초마다 한 번 (사용자 2026-12-05, 최대치 없음)");
    private static final Patch.Val HIT_EXTEND_ICD_MS = Patch.ofInt(98, "sit F arm", "hit_extend_icd_ms", 1100, "능력으로 피해를 주면 +1초, 1.1초마다 한 번 (사용자 2026-12-05, 최대치 없음)");
    private static final Patch.Val MOVE_MULT = Patch.of(98, "sit F arm", "move_mult", 1.4, "MOVE_MULT");
    private static final Patch.Val RATIO = Patch.of(98, "left combo", "ratio", 0.25, "RATIO");
    private static final Patch.Val ATK_SPEED_MULT = Patch.of(98, "left combo", "atk_speed_mult", 3.45, "평타 간격 = 무기 공격 간격 ÷ 3.45 (공격 속도 230% × 1.5 = 345%, 사용자 2026-12-05 \"지금에서 50% 더\")");
    private static final Patch.Val REACH_MULT = Patch.of(98, "left combo", "reach_mult", 1.1, "REACH_MULT");
    private static final Patch.Val THRUST_REACH_MULT = Patch.of(98, "left combo", "thrust_reach_mult", 1.4, "THRUST_REACH_MULT");
    private static final Patch.Val THRUST_DMG_MULT = Patch.of(98, "left combo", "thrust_dmg_mult", 1.2, "찌르기 피해 +20% (사용자 2026-12-05)");
    private static final Patch.Val THRUST_KNOCK = Patch.of(98, "left combo", "thrust_knock", 4.8, "4m × 1.2 (사용자 2026-12-05)");
    private static final Patch.Val THRUST_WIDTH = Patch.of(98, "left combo", "thrust_width", 0.5, "THRUST_WIDTH");
    private static final Patch.Val THRUST_DELAY_MS = Patch.ofInt(98, "left combo", "thrust_delay_ms", 1200, "4타 뒤 딜레이 (사용자)");
    private static final Patch.Val COMBO_RESET_MS = Patch.ofInt(98, "left combo", "combo_reset_ms", 600, "COMBO_RESET_MS");
    private static final Patch.Val ARC_DEG = Patch.of(98, "left combo", "arc_deg", 60, "휘두르기 좌우 ±60도 — 임의로 정한 값");
    private static final Patch.Val SPIN_COOLDOWN = Patch.of(98, "spin", "spin_cooldown", 30, "SPIN_COOLDOWN");
    private static final Patch.Val SPIN_MS = Patch.ofInt(98, "spin", "spin_ms", 1500, "SPIN_MS");
    private static final Patch.Val SPIN_EXTEND_MS = Patch.ofInt(98, "spin", "spin_extend_ms", 2000, "SPIN_EXTEND_MS");
    private static final Patch.Val SPIN_RADIUS = Patch.of(98, "spin", "spin_radius", 3.0, "SPIN_RADIUS");
    private static final Patch.Val SPIN_RATIO = Patch.of(98, "spin", "spin_ratio", 0.15, "SPIN_RATIO");
    private static final Patch.Val SPIN_HIT_TICKS = Patch.ofInt(98, "spin", "spin_hit_ticks", 2, "SPIN_HIT_TICKS");
    private static final Patch.Val SPIN_HEIGHT = Patch.of(98, "spin", "spin_height", 3.0, "판정 높이 (발밑부터)");
    // ===== 여기까지 =====
    private static final int GROUND_GRACE = 3;                  // 땅을 떠난 뒤 3틱이 지나야 공중 점프 — 임의로 정한 값

    // F 회전 베기 (사용자 2026-12-05) : 1.5초, 반경 3m 0.1초마다 공격력 15%, 그동안 평타 X · 새 CC 무시 · 들어오는 피해 무시, 시전 때 지속 +2초, 쿨타임 30초
    private static final float SPIN_DEG = 48f;                 // 틱당 회전 (1.5초에 4바퀴) — 임의로 정한 값
    private static final float SPIN_SCALE = 1.2f;              // 회전할 때 대나무 크기 배율 (길이 약 1.9 블록, 세로로 돌아도 땅에 안 닿게) — 임의로 정한 값
    // 회전 모습 (사용자 2026-12-05) : 오른쪽에서 세로로 돌리다가 → 왼쪽 → 다시 오른쪽. 대나무 가운데를 축으로 (봉 돌리기)
    private static final double SPIN_SIDE = 0.55;              // 몸 옆으로 떨어진 거리 — 임의로 정한 값
    private static final double SPIN_DOWN = 0.6, SPIN_FWD = 0.25;   // 회전 중심 (눈 기준 아래 · 앞)
    private static final float PROP_CENTER = 4.8f / 16f;       // 전용 모델에서 잡는 곳 → 대나무 가운데 (크기 1 기준, 블록)
    private static final int SWING_TICKS = 3;                   // 0.15초 (공격 간격이 더 짧으면 그만큼, 사용자 2026-12-05)
    private static final int THRUST = 4;                        // 찌르기 = 5타
    private static final int[] SEQ = {0, 1, 2, 3, 0, 1, 2, 3, THRUST};   // 1 2 3 4 1 2 3 4 5 타 (사용자 2026-12-05, 4타 = 아래 → 위 올려치기)
    private static final int FX_TICKS = 4;                      // 휘두르기 이펙트 하나 = 0.2초
    private static final float PROP_SCALE = 0.65f;              // 대나무 디스플레이 크기 (손에 든 크기와 같음)
    // 휘두를 때 쥐는 곳 (눈 기준 오른쪽 · 아래 · 앞) : 얼굴 · 가슴 한가운데 → 오른손 쪽 명치 앞 (2026-12-05 사진 : 얼굴에서 튀어나오고 몸을 뚫음) — 임의로 정한 값
    private static final double GRIP_RIGHT = 0.3, GRIP_DOWN = 0.6, GRIP_FWD = 0.4;
    // 휘두르기 전용 모델 (tools/bamboo_rp.py) : 잡는 곳 = 모델 가운데, 크기 1/2 → 디스플레이에서 2배. 회전 축이 손이라 끝이 흔들리지 않음
    private static final NamespacedKey PROP_MODEL = new NamespacedKey("bamboo_stalk", "stalk_prop");
    private static final NamespacedKey AIR = NamespacedKey.minecraft("air");
    private static final double SAMPLE_STEP = 0.3, HIT_PAD = 0.25;
    private static final double FX_MIN_R = 0.4, FX_STEP = 0.18;
    private static final Color FX_IN = Color.fromRGB(0xD8F7A8), FX_MID = Color.fromRGB(0x9BE35C), FX_EDGE = Color.fromRGB(0x2E9E2E);
    private static final Particle.DustOptions LIME = new Particle.DustOptions(Color.fromRGB(0xA8E86A), 1.0f);
    private static final Particle.DustOptions GREEN = new Particle.DustOptions(Color.fromRGB(0x2E8B2E), 1.1f);
    private static final NamespacedKey MODEL = new NamespacedKey("bamboo_stalk", "stalk");
    private static final TextColor BAMBOO = TextColor.color(0x7CC34A);
    private static final String SRC = "bamboo";

    private static final class State {
        // 점프
        int airJumps;
        boolean jumpHeld;
        int groundTick;               // 마지막으로 땅에 있던 서버 틱
        Location prev;                // 지난 틱 위치 (수평 속도 = 위치 차이)
        double mx, mz;
        boolean handHidden;           // 휘두르는 동안 = 손 아이템 숨기고 디스플레이로
        // 무장
        boolean on;
        int slot = -1;
        long until, readyAt;
        long lastExtend;              // 마지막으로 지속시간이 늘어난 때 (1.1초마다 한 번)
        long spinUntil;               // F 회전 베기 끝나는 때 (0 = 안 함)
        int spinTick;
        float spinAngle;
        // 평타
        int combo;                    // 다음 타 (0 ~ 3)
        int swing = -1;               // 지금 휘두르는 타 (-1 = 없음)
        int t, swingTicks = SWING_TICKS;
        long nextAttack, lastEnd;
        int lastSwing = -1;           // 마지막으로 끝난 타 (콤보 사이엔 그 끝 자세를 유지)
        org.bukkit.entity.ItemDisplay prop;   // 손 대신 그리는 대나무 (휘두르는 대로 움직임)
        org.bukkit.util.Transformation sent;  // 마지막으로 보낸 자세 (같으면 안 보냄)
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
        AbilityUtil.addCcImmunity(e -> e instanceof Player pl && spinning(states.get(pl.getUniqueId())));   // 회전 베기 = 새 CC 무시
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
        // 땅에서 누른 보통 점프는 건드리지 않음 : 땅을 떠난 지 GROUND_GRACE 틱 넘고, 발밑이 비어 있을 때만 공중 점프 (2026-12-04 일반 점프 씹힘 수정)
        if (!pressed || Bukkit.getCurrentTick() - s.groundTick < GROUND_GRACE || !AbilityUtil.isAirborne(p) || p.isFlying() || p.isGliding()
                || p.isSwimming() || p.getGameMode() == GameMode.SPECTATOR) return;
        if (s.airJumps >= AIR_JUMPS.i() || AbilityUtil.isSilenced(p)) return;
        s.airJumps++;
        // 위로만 밀어 올림 : 수평 = 지금 실제로 움직이는 만큼 그대로 (서버의 getVelocity 는 플레이어 수평 속도가 0 이라 쓰면 멈춤)
        p.setVelocity(new Vector(s.mx, JUMP_VY.d(), s.mz));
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
        if (!AbilityUtil.isUtilCombo(p)) {
            State st = states.get(p.getUniqueId());
            return st != null && st.on && trySpin(p, st, m);       // 무장 중 F = 회전 베기
        }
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
        meta.setItemModel(MODEL);                                  // 평소 = 손에 대나무 아이템. 휘두르는 동안만 숨기고 디스플레이 (updateProp)
        meta.customName(Component.text("대나무", BAMBOO).decoration(TextDecoration.ITALIC, false));
        main.setItemMeta(meta);
        inv.setItemInMainHand(main);
        s.on = true;
        s.handHidden = false;
        s.slot = inv.getHeldItemSlot();
        long now0 = System.currentTimeMillis();
        s.readyAt = now0 + WINDUP_MS.l();
        s.until = s.readyAt + ARM_MS.l() + Math.round(StatBridge.getMagic(p) * ARM_MS_PER_AP.d());
        s.lastExtend = 0;
        s.spinUntil = 0;
        s.combo = 0;
        s.swing = -1;
        s.lastSwing = -1;
        PlayerSpeed.set(p, SRC, MOVE_MULT.d(), 1, false);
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
        s.spinUntil = 0;
        removeProp(s);
        restoreInventory(p);
        PlayerSpeed.clear(p, SRC);
        if (cooldown && p.isOnline()) plugin.getAbilityManager().setCooldown(p, Cool.AB, COOLDOWN.d());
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
        if (s.swing >= 0 || now < s.nextAttack || now < s.readyAt || spinning(s)) return true;   // 선딜 · 회전 베기 동안 X
        if (now - s.lastEnd > COMBO_RESET_MS.l()) s.combo = 0;
        long interval = Math.round(1000.0 / (Math.max(0.1, AbilityUtil.weaponAttackSpeed(p)) * ATK_SPEED_MULT.d()));
        s.swingTicks = (int) Math.max(2, Math.min(SWING_TICKS, Math.round(interval / 50.0)));
        s.nextAttack = now + interval;
        s.swing = SEQ[s.combo];
        s.combo = (s.combo + 1) % SEQ.length;
        s.t = 0;
        s.hit.clear();
        AttributeInstance ri = p.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        double reach = ri == null ? 3.0 : ri.getValue();
        s.reach = reach * (s.swing == THRUST ? THRUST_REACH_MULT.d() : REACH_MULT.d());
        s.dmg = StatBridge.getAttackDamage(p) * RATIO.d() * (s.swing == THRUST ? THRUST_DMG_MULT.d() : 1);
        World w = p.getWorld();
        if (s.swing == THRUST) w.playSound(p.getLocation(), Sound.ITEM_TRIDENT_THROW, 0.8f, 1.6f);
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
                double a = ARC_DEG.d() - 2 * ARC_DEG.d() * k;
                return sph(a, a * TAN15);
            };
            case 1 -> k -> sph(-ARC_DEG.d() + 2 * ARC_DEG.d() * k, 0);    // 왼쪽 → 오른쪽 수평
            case 3 -> k -> {                                       // 4타 : 아래 → 위 올려치기, 3타와 반대로 아래가 왼쪽 · 위가 오른쪽 25도
                double dip = 60 - 120 * k;
                return sph(-dip * TAN25, dip);
            };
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
        if (s.swing == THRUST) {
            if (s.t == 1) thrust(p, s, w, eye);
        } else {
            DoubleFunction<Vector3f> f = path(s.swing);
            double k0 = (s.t - 1) / (double) s.swingTicks, k1 = s.t / (double) s.swingTicks;
            List<Vector> pts = new ArrayList<>();
            int steps = 6;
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
                // 이펙트 : 손 가까이부터 끝까지 부채꼴을 채움. TRAIL 입자 = 정확히 FX_TICKS (0.2초) 뒤 사라짐, 휘두르는 쪽으로 살짝 끌림
                Vector3f n3 = look.transform(f.apply(Math.min(1, k0 + (k1 - k0) * (j + 1) / steps)));
                Vector tangent = new Vector(n3.x, n3.y, n3.z).subtract(d);
                for (double r = FX_MIN_R; r <= max + 1e-6; r += FX_STEP) {
                    Vector q = ev.clone().add(d.clone().multiply(r));
                    Location to = q.clone().add(tangent.clone().multiply(r * 0.5)).toLocation(w);
                    boolean edge = r > max - FX_STEP;
                    w.spawnParticle(Particle.TRAIL, q.getX(), q.getY(), q.getZ(), edge ? 2 : 1, 0.02, 0.02, 0.02, 0,
                            new Particle.Trail(to, edge ? FX_EDGE : (r < max * 0.5 ? FX_IN : FX_MID), FX_TICKS), true);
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
                extend(s);
                e.setNoDamageTicks(0);
                AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, s.dmg, p));
                w.spawnParticle(Particle.DUST, e.getLocation().add(0, e.getHeight() / 2, 0), 6, 0.2, 0.3, 0.2, 0, GREEN);
                w.playSound(e.getLocation(), Sound.BLOCK_BAMBOO_HIT, 1f, 1.2f);
            }
        }
        if (s.t >= s.swingTicks) {
            long now = System.currentTimeMillis();
            s.lastEnd = now;
            s.lastSwing = s.swing;
            if (s.swing == THRUST) s.nextAttack = now + THRUST_DELAY_MS.l();     // 5타 (찌르기) 만 딜레이
            s.swing = -1;
        }
    }

    /** 능력으로 피해를 주면 지속시간 +1초 (1.1초마다 한 번) */
    private static void extend(State s) {
        long now = System.currentTimeMillis();
        if (now - s.lastExtend < HIT_EXTEND_ICD_MS.l()) return;
        s.lastExtend = now;
        s.until += HIT_EXTEND_MS.l();
    }

    /** 회전 중 대나무가 몸 옆 어디에 있는지 (+ = 오른쪽) : 오른쪽 → 왼쪽 → 오른쪽, 양 끝에서 잠깐씩 머묾 */
    private static double spinSide(int tick) {
        double ph = Math.cos(2 * Math.PI * tick / (SPIN_MS.l() / 50.0));
        return SPIN_SIDE * Math.max(-1, Math.min(1, ph * 2.2));
    }

    private static boolean spinning(State s) {
        return s != null && s.on && s.spinUntil != 0;
    }

    // ----- F 회전 베기 -----

    private boolean trySpin(Player p, State s, AbilityManager m) {
        long now = System.currentTimeMillis();
        if (now < s.readyAt || spinning(s)) return true;
        if (!m.isReady(p, Cool.AC)) {
            m.coolSound(p);
            return true;
        }
        if (AbilityUtil.isSilenced(p)) {
            m.flashError(p, "침묵 상태입니다");
            return true;
        }
        s.swing = -1;
        s.spinUntil = now + SPIN_MS.l();
        s.spinTick = 0;
        s.spinAngle = 0;
        s.until += SPIN_EXTEND_MS.l();
        m.setCooldown(p, Cool.AC, SPIN_COOLDOWN.d());
        p.getWorld().playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, 1f, 1.3f);
        return true;
    }

    private void tickSpin(Player p, State s, long now) {
        if (now >= s.spinUntil) {
            s.spinUntil = 0;
            s.lastEnd = 0;                                         // 끝나면 바로 손 아이템으로
            s.lastSwing = -1;
            return;
        }
        s.spinTick++;
        float from = s.spinAngle;
        s.spinAngle += SPIN_DEG;
        World w = p.getWorld();
        Location eye = p.getEyeLocation();
        Location c = p.getLocation().add(0, 1.0, 0);
        Quaternionf flat = CubeModel.look(eye.getYaw(), 0);
        // 이펙트 = 대나무 모습 그대로 (2026-12-05 사용자) : 옆에서 세로로 도는 대나무가 이번 틱에 지나간 자리를 양 끝까지 채움 (TRAIL 0.2초)
        Vector3f off = flat.transform(new Vector3f((float) -spinSide(s.spinTick), (float) -SPIN_DOWN, (float) SPIN_FWD));
        Vector mid = new Vector(eye.getX() + off.x, eye.getY() + off.y, eye.getZ() + off.z);
        double half = 19.2 / 16.0 * PROP_SCALE * SPIN_SCALE;        // 대나무 길이의 절반 (블록)
        for (int j = 0; j <= 4; j++) {
            double a = from + (s.spinAngle - from) * j / 4.0;
            Vector3f d3 = flat.transform(new Quaternionf().rotationX((float) Math.toRadians(a)).transform(new Vector3f(0, 1, 0)));
            Vector3f n3 = flat.transform(new Quaternionf().rotationX((float) Math.toRadians(a + SPIN_DEG / 4.0)).transform(new Vector3f(0, 1, 0)));
            Vector d = new Vector(d3.x, d3.y, d3.z), tangent = new Vector(n3.x, n3.y, n3.z).subtract(d);
            for (int sgn = -1; sgn <= 1; sgn += 2) {               // 가운데 → 양 끝
                for (double r = 0.15; r <= half + 0.3 + 1e-6; r += 0.15) {
                    Vector q = mid.clone().add(d.clone().multiply(r * sgn));
                    boolean edge = r > half;
                    w.spawnParticle(Particle.TRAIL, q.getX(), q.getY(), q.getZ(), 1, 0.02, 0.02, 0.02, 0,
                            new Particle.Trail(q.clone().add(tangent.clone().multiply(r * sgn * 0.5)).toLocation(w), edge ? FX_EDGE : (r < half * 0.5 ? FX_IN : FX_MID), FX_TICKS), true);
                }
            }
        }
        if (s.spinTick % 4 == 1) w.playSound(c, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.7f, 1.2f + (s.spinTick % 8) * 0.03f);
        if (s.spinTick % SPIN_HIT_TICKS.i() != 0) return;
        double dmg = StatBridge.getAttackDamage(p) * SPIN_RATIO.d();
        // 판정 : 내 둘레 반경 3m (수평) × 발밑부터 높이 3m 원기둥 — 몸이 조금이라도 걸치면
        Location feet = p.getLocation();
        BoundingBox zone = new BoundingBox(feet.getX() - SPIN_RADIUS.d(), feet.getY(), feet.getZ() - SPIN_RADIUS.d(),
                feet.getX() + SPIN_RADIUS.d(), feet.getY() + SPIN_HEIGHT.d(), feet.getZ() + SPIN_RADIUS.d());
        for (LivingEntity e : w.getNearbyLivingEntities(c, SPIN_RADIUS.d() + 2)) {
            if (!AbilityUtil.canHit(p, e)) continue;
            BoundingBox b = e.getBoundingBox();
            if (!b.overlaps(zone)) continue;
            double dx = Math.max(b.getMinX() - feet.getX(), Math.max(0, feet.getX() - b.getMaxX()));
            double dz = Math.max(b.getMinZ() - feet.getZ(), Math.max(0, feet.getZ() - b.getMaxZ()));
            if (dx * dx + dz * dz > SPIN_RADIUS.d() * SPIN_RADIUS.d()) continue;
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, dmg, p));
            extend(s);
            w.spawnParticle(Particle.DUST, e.getLocation().add(0, e.getHeight() / 2, 0), 3, 0.2, 0.3, 0.2, 0, GREEN);
        }
    }

    /** 회전 베기 동안 : 들어오는 피해 무시 (공허 · /kill 만 예외) */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onSpinHurt(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player p) || !spinning(states.get(p.getUniqueId()))) return;
        EntityDamageEvent.DamageCause c = event.getCause();
        if (c == EntityDamageEvent.DamageCause.VOID || c == EntityDamageEvent.DamageCause.KILL) return;
        event.setCancelled(true);
    }

    /** 회전 베기 동안 : 새로 들어오는 해로운 효과 무시 (이미 걸린 건 그대로) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSpinPotion(org.bukkit.event.entity.EntityPotionEffectEvent event) {
        if (!(event.getEntity() instanceof Player p) || event.getNewEffect() == null || !spinning(states.get(p.getUniqueId()))) return;
        if (event.getAction() != org.bukkit.event.entity.EntityPotionEffectEvent.Action.ADDED
                && event.getAction() != org.bukkit.event.entity.EntityPotionEffectEvent.Action.CHANGED) return;
        if (event.getCause() == org.bukkit.event.entity.EntityPotionEffectEvent.Cause.EXPIRATION) return;
        if (event.getNewEffect().getType().getCategory() == org.bukkit.potion.PotionEffectTypeCategory.HARMFUL) event.setCancelled(true);
    }

    /** 회전 베기 동안 : 넉백 무시 */
    @EventHandler(ignoreCancelled = true)
    public void onSpinKnock(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        if (event.getEntity() instanceof Player p && spinning(states.get(p.getUniqueId()))) event.setCancelled(true);
    }

    private void thrust(Player p, State s, World w, Location eye) {
        Vector dir = eye.getDirection();
        Vector a = eye.toVector();
        double len = s.reach;
        var rt = w.rayTraceBlocks(eye, dir, len, org.bukkit.FluidCollisionMode.NEVER, true);
        if (rt != null) len = rt.getHitPosition().distance(a);
        Vector b = a.clone().add(dir.clone().multiply(len));
        for (double d = FX_MIN_R; d <= len; d += FX_STEP * 0.7) {
            Vector q = a.clone().add(dir.clone().multiply(d));
            Location to = q.clone().add(dir.clone().multiply(0.6)).toLocation(w);
            w.spawnParticle(Particle.TRAIL, q.getX(), q.getY(), q.getZ(), 3, 0.06, 0.06, 0.06, 0,
                    new Particle.Trail(to, d > len - 0.5 ? FX_EDGE : FX_MID, FX_TICKS), true);
        }
        for (LivingEntity e : w.getNearbyLivingEntities(a.clone().midpoint(b).toLocation(w), len / 2 + 2)) {
            if (!AbilityUtil.canHit(p, e) || s.hit.contains(e.getUniqueId())) continue;
            if (AbilityUtil.distanceToSegment(a, b, e) > THRUST_WIDTH.d() / 2) continue;
            s.hit.add(e.getUniqueId());
            extend(s);
            e.setNoDamageTicks(0);
            AbilityUtil.withKnockback(0, () -> AbilityUtil.abilityDamage(e, s.dmg, p));
            Vector rel = e.getLocation().toVector().subtract(p.getLocation().toVector());
            Cc.push(e, Cc.Type.KNOCKBACK, AbilityUtil.knockback(rel.lengthSquared() < 1e-4 ? dir : rel, THRUST_KNOCK.d(), 0.25));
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
            if (p.isOnGround() || p.isFlying() || p.isInWater()) {
                s.airJumps = 0;
                s.groundTick = Bukkit.getCurrentTick();
            }
            Location cur = p.getLocation();
            if (s.prev != null && s.prev.getWorld() == cur.getWorld()) {
                s.mx = Math.max(-1.5, Math.min(1.5, cur.getX() - s.prev.getX()));
                s.mz = Math.max(-1.5, Math.min(1.5, cur.getZ() - s.prev.getZ()));
            } else {
                s.mx = s.mz = 0;
            }
            s.prev = cur;
            if (!s.on) continue;
            ItemStack main = p.getInventory().getItemInMainHand();
            if (now >= s.until || p.isDead() || p.getInventory().getHeldItemSlot() != s.slot || !tagged(main) || !owns(p)) {
                end(p, s, true);
                continue;
            }
            tickSwing(p, s);
            if (s.spinUntil != 0) tickSpin(p, s, now);
            boolean attacking = s.swing >= 0 || s.spinUntil != 0 || now - s.lastEnd < COMBO_RESET_MS.l();
            if (attacking != s.handHidden) {
                s.handHidden = attacking;
                ItemMeta meta = main.getItemMeta();
                meta.setItemModel(attacking ? AIR : MODEL);
                main.setItemMeta(meta);
                p.getInventory().setItemInMainHand(main);
            }
            if (attacking) updateProp(p, s);
            else removeProp(s);
        }
    }

    // ----- 대나무 디스플레이 (성전사 망치처럼 휘두르는 대로) -----

    private void updateProp(Player p, State s) {
        Location eye = p.getEyeLocation();
        Quaternionf look = CubeModel.look(eye.getYaw(), eye.getPitch());
        Vector3f dir;
        double right = 0.3, down = 0.45, fwd = 0.3;
        // 떨림 대책 (2026-12-05) : 매 틱 자세를 보내면 패킷 도착 간격이 고르지 않아 보간이 끊김 → 휘두르기는 "시작 자세 (1틱) → 끝 자세 (나머지 틱 동안 한 번에 보간)" 두 번만 보냄
        int dur = 1;
        float scaleMul = 1f;
        if (s.spinUntil != 0) {                                    // 회전 베기 : 오른쪽 세로 → 왼쪽 세로 → 오른쪽 (시선 수평 기준)
            look = CubeModel.look(eye.getYaw(), 0);
            dir = new Vector3f(0, 1, 0);                           // 회전은 아래에서 rotationX 로 따로
            right = spinSide(s.spinTick);
            down = SPIN_DOWN;
            fwd = SPIN_FWD;
            scaleMul = SPIN_SCALE;
        } else if (s.swing >= 0 && s.swing < THRUST) {
            if (s.t > 2) return;                                   // 끝 자세로 보간 중
            dir = path(s.swing).apply(s.t <= 1 ? 0 : 1);
            if (s.t == 2) dur = Math.max(1, s.swingTicks - 1);
            right = GRIP_RIGHT;
            down = GRIP_DOWN;
            fwd = GRIP_FWD;
        } else if (s.swing == THRUST) {                                 // 찌르기 : 당긴 자세 → 쭉 내밀기 → (끝나면) 당김
            if (s.t > 2) return;
            dir = new Vector3f(0, -0.05f, 1);
            right = GRIP_RIGHT * 0.6;
            down = GRIP_DOWN - 0.1;
            fwd = s.t <= 1 ? 0.15 : 0.85;
        } else if (s.lastSwing >= 0 && s.lastSwing < THRUST) {         // 콤보 사이 : 방금 휘두른 끝 자세 그대로 (평소 자세로 튀었다 돌아오지 않게)
            dir = path(s.lastSwing).apply(1);
            right = GRIP_RIGHT;
            down = GRIP_DOWN;
            fwd = GRIP_FWD;
        } else if (s.lastSwing == THRUST) {                             // 찌른 뒤 : 당긴 자세
            dir = new Vector3f(0, -0.05f, 1);
            right = GRIP_RIGHT * 0.6;
            down = GRIP_DOWN - 0.1;
            fwd = 0.15;
        } else {
            dir = sph(-15, -40);                                   // 평소 : 오른손에 비스듬히 (끝이 왼쪽 위)
        }
        Vector3f off = look.transform(new Vector3f((float) -right, (float) -down, (float) fwd));
        // 내 몸에 태운 디스플레이 : 탑승 자리 = 발 + 키. 거기서 손 자리까지를 이동값으로 (클라이언트가 내 움직임을 그대로 따라감 → 떨림 X)
        Location ride = p.getLocation().add(0, p.getHeight(), 0);
        Vector3f hand = new Vector3f((float) (eye.getX() + off.x - ride.getX()), (float) (eye.getY() + off.y - ride.getY()), (float) (eye.getZ() + off.z - ride.getZ()));
        Location at = ride.clone();
        at.setYaw(0);
        at.setPitch(0);
        dir.normalize();
        Quaternionf rot = new Quaternionf(look).mul(new Quaternionf().rotationTo(0, 1, 0, dir.x, dir.y, dir.z));   // 모델 +Y = 대나무 끝
        float sc = PROP_SCALE * 2 * scaleMul;                      // 전용 모델은 1/2 크기
        if (s.spinUntil != 0) {                                    // 앞으로 굴러가듯 세로 회전 (위 → 앞 → 아래), 대나무 가운데가 손 자리에 오게
            rot = new Quaternionf(look).mul(new Quaternionf().rotationX((float) Math.toRadians(s.spinAngle)));
            hand.add(rot.transform(new Vector3f(0, -PROP_CENTER * sc, 0)));
        }
        org.bukkit.util.Transformation tr = new org.bukkit.util.Transformation(hand, rot, new Vector3f(sc, sc, sc), new Quaternionf());
        if (s.prop != null && (!s.prop.isValid() || s.prop.getWorld() != p.getWorld() || s.prop.getVehicle() != p)) removeProp(s);
        if (s.prop != null && tr.equals(s.sent)) return;
        s.sent = tr;
        if (s.prop == null) {
            ItemStack it = new ItemStack(org.bukkit.Material.STICK);
            ItemMeta meta = it.getItemMeta();
            meta.setItemModel(PROP_MODEL);
            it.setItemMeta(meta);
            s.prop = p.getWorld().spawn(at, org.bukkit.entity.ItemDisplay.class, d -> {
                d.setPersistent(false);
                d.setItemStack(it);
                d.setItemDisplayTransform(org.bukkit.entity.ItemDisplay.ItemDisplayTransform.NONE);
                d.setTransformation(tr);
            });
            p.addPassenger(s.prop);
            return;
        }
        s.prop.setInterpolationDuration(dur);
        s.prop.setInterpolationDelay(0);
        s.prop.setTransformation(tr);
    }

    private static void removeProp(State s) {
        if (s.prop != null) s.prop.remove();
        s.prop = null;
        s.sent = null;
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
            long now = System.currentTimeMillis();
            if (now < s.readyAt) return Component.text(String.format("대나무 준비 %.1fs", (s.readyAt - now) / 1000.0), NamedTextColor.GRAY);
            Component bar = Component.text(String.format("대나무 %.1fs", Math.max(0, s.until - now) / 1000.0), BAMBOO);
            double sc = m.get(p, Cool.AC);
            return sc > 0 ? bar.append(Component.text("  회전 " + Cool.format(sc) + "s", NamedTextColor.GRAY)) : bar;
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
