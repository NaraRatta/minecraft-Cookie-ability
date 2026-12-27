package org.ratta.minecraftCookieAbility.ability;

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
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.SwingAnimation;
import net.kyori.adventure.text.format.TextColor;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.ratta.minecraftCookieAbility.MinecraftCookieAbility;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * 전투태세 공통 틀 (69·70번)
 *   [앉기 + F] 전투태세 : 핫바를 무기 아이템으로 바꿈 (원래 핫바는 저장 → 플레이어 데이터에도 직렬화, 57·58·59번과 같은 방식). 태세 자체는 UI 표시 X
 *   9번 칸 = 취소 (고르면 바로 끝, 핫바 복구). (예전의 "6초 동안 안 쓰면 끝" 은 사용자 요청으로 뺌 — IDLE_EXIT)
 *   무기 피해는 태세에 들어가기 직전에 들고 있던 무기의 공격력을 따름 (atk)
 *   태세 중 블록·엔티티 상호작용 거리 = 0 (블록을 보고 좌클릭해도 허공 좌클릭처럼 무기가 작동, 블록을 못 부숨)
 *   내 폭발 범위 안에 내가 있으면 피해 없이 크게 넉백 : 14m + 마법 1당 1m (로켓 점프)
 *   1번 칸 = 탄약 무기 : 좌클릭 사격 (하위 클래스), Q = 재장전, 우클릭 = 줌 켜기/끄기. 액션바 "n/탄약 | 재장전 Q"
 *   들고 있는 칸의 무기 모델 (블록 디스플레이) 을 손 앞에 그림. 석궁 자세가 필요한 무기는 장전된 석궁 아이템 (모양은 숨김) 으로 팔을 들게 함
 *   줌 중에는 총을 화면 가운데로, 달리는 중에는 석궁 자세 무기를 내리고 쏠 수 없음.
 *   다른 사람에게 보내는 팔 휘두르기는 취소 (내 화면은 휘두름 — attack_animation NONE 은 두 손이 내려가서 뺌).
 *   무기마다 내 화면 / 다른 사람 화면 위치를 따로 줄 수 있음 (ownerUp · othersDown, 0 이면 하나로 같이)
 *
 * 줌 : 서버에서 시야를 좁히는 방법은 이동 속도 속성뿐이라 줌 중에는 이동이 느려짐 (50번 프레야와 같음, 일부러 카메라를 바꾸는 기능이라 규칙 13 예외)
 */
public abstract class CombatStance implements Ability, Listener {

    protected static final boolean IDLE_EXIT = false;         // 6초 동안 안 쓰면 끝 (사용자 요청으로 끔, 9번 칸으로 끝냄)
    protected static final long IDLE_MS = 6000;
    protected static final long ZOOM_TOGGLE_GAP_MS = 250;
    protected static final double ZOOM_SLOW = -0.6;           // 이동 속도 -60% → 시야 확대 — 임의로 정한 값
    protected static final boolean HIDE_ITEM_MODEL = true;    // 손에 든 아이템 모양 숨김 (minecraft:air 모델) — 안 되면 false
    protected static final int CANCEL_SLOT = 8;
    protected static final boolean NO_SWING_ITEM = false;     // 아이템 attack_animation NONE (켜면 좌클릭마다 두 손이 내려감 → 끔)
    protected static final boolean HIDE_SWING_FROM_OTHERS = true;   // 다른 사람에게 보내는 휘두르기 취소
    protected static final double SPRINT_LOWER_DEG = 55;      // 달릴 때 총을 내리는 각도 — 임의로 정한 값
    protected static final double ZOOM_DOWN = 0.3;            // 줌 때 화면 가운데 (눈 아래 0.3m) — 임의로 정한 값
    protected static final double SELF_BLAST_BASE = 14.0;     // 내 폭발에 내가 있으면 넉백 거리
    protected static final double SELF_BLAST_PER_AP = 1.0;

    /** 무기 칸 하나 */
    public record Weapon(int slot, String name, TextColor color, Material icon, boolean crossbowPose, CubeModel model, Vector3f pivotPx, float scale,
                         Quaternionf modelFix, double forward, double right, double down, boolean yawOnly, double ownerUp, double othersDown) {
        boolean split() {
            return ownerUp != 0 || othersDown != 0;
        }

        boolean hasModel() {
            return model != null && !model.isEmpty();
        }
    }

    protected static class Data {
        public boolean active;
        public ItemStack[] saved;
        public int savedHeld;
        public long lastAction;
        public int ammo = -1;               // -1 = 아직 안 정함 (꽉 채움)
        public long reloadUntil;            // 0 = 재장전 중 아님
        public final AbilityUtil.Infinity infinity = new AbilityUtil.Infinity();   // 무한 인챈트 (탄창마다)
        public boolean zoom;
        public long lastZoomToggle;
        public CubeModel.Instance held;
        public CubeModel.Instance heldOther;      // 다른 사람용 (split 무기)
        public Weapon heldWeapon;
        public BukkitRunnable task;
        public boolean restoreOnRespawn;
        public double atk = -1;                   // 태세 직전 들고 있던 무기의 공격력
    }

    protected final MinecraftCookieAbility plugin;
    private final NamespacedKey weaponKey, zoomKey, reachKey;
    private final HotbarStash hotbar;
    protected final Map<UUID, Data> data = new HashMap<>();
    protected final Set<CubeModel.Instance> liveModels = new HashSet<>();
    private final Set<BukkitRunnable> liveTasks = new HashSet<>();

    protected CombatStance(MinecraftCookieAbility plugin, String prefix) {
        this.plugin = plugin;
        this.weaponKey = new NamespacedKey(plugin, prefix + "_weapon");
        this.zoomKey = new NamespacedKey(plugin, prefix + "_zoom");
        this.reachKey = new NamespacedKey(plugin, prefix + "_reach");
        this.hotbar = new HotbarStash(plugin, prefix + "_saved", prefix + "_held", this::isWeaponItem);
        plugin.getServer().getPluginManager().registerEvents(this, plugin);
    }

    // ===== 하위 클래스가 정할 것 =====

    protected abstract List<Weapon> weapons();

    protected abstract int maxAmmo(Player p);

    /** 좌클릭 (slot = 들고 있는 칸, 무기가 있을 때만) */
    protected abstract void fire(Player p, Data d, int slot);

    protected long reloadMs() {
        return 4000;
    }

    protected boolean zoomable(int slot) {
        return slot == 0;
    }

    /** true 면 6초 대기로 끝나지 않음 (지속 기술 중 등) */
    protected boolean busy(Player p, Data d) {
        return false;
    }

    /** 태세 중 매 틱 */
    protected void tickStance(Player p, Data d) {
    }

    /** 태세가 끝날 때 (지속 중인 것 정리) */
    protected void onStanceEnd(Player p, Data d) {
    }

    /** 칸과 상관없이 들고 있어야 하는 무기 (예 : V4 작동 중) */
    protected Weapon forcedWeapon(Player p, Data d) {
        return null;
    }

    /** true 면 그 무기 모델을 손에 그리지 않음 (예 : 72번 역작 비활성) */
    protected boolean hideHeld(Player p, Data d, Weapon w) {
        return false;
    }

    /** 좌클릭을 먼저 가로챔 (예 : V4 작동 중) — true 면 무기 사격 안 함 */
    protected boolean leftClickOverride(Player p, Data d) {
        return false;
    }

    /** 1번 칸 이외의 칸을 들고 있을 때 액션바 (null = 없음) */
    protected Component slotBar(Player p, Data d, int slot) {
        return null;
    }

    /** 무장 중 무기 효과 (오릭 시리즈 등) 를 낼 무기 = 무장 직전 들고 있던 아이템 (79번은 핫바 최고 공격력으로 덮어씀) */
    protected ItemStack stanceWeapon(Player p, Data d) {
        if (d.saved == null || d.savedHeld < 0 || d.savedHeld >= d.saved.length) return null;
        return d.saved[d.savedHeld];
    }

    /** 이 무기 아이템 모양 (리소스팩 item_model). null = 숨김 (minecraft:air) — 80번 활 (2026-11-30) */
    protected NamespacedKey itemModel(Weapon w) {
        return null;
    }

    /** true 면 그 무기를 활처럼 당길 수 있는 아이템으로 (consumable · 활 자세, 끝나지 않음) */
    protected boolean drawable(Weapon w) {
        return false;
    }

    /** 지금 들고 있는 칸의 아이템을 실제로 '사용' (당기기) 하게 둘지 — drawable 무기에서만 의미 있음 */
    protected boolean allowItemUse(Player p, int slot) {
        return false;
    }

    /** true 면 그 무기 아이템의 원래 우클릭을 그대로 씀 (망원경 등) — onRightClick 도 false 를 돌려줘야 함 */
    protected boolean vanillaUse(Weapon w) {
        return false;
    }

    /** 태세가 아닐 때 액션바 (쿨타임 등, null = 없음) */
    protected Component idleBar(Player p) {
        return null;
    }

    // =========================================================================
    // 공통
    // =========================================================================

    protected Data data(Player p) {
        Data d = data.computeIfAbsent(p.getUniqueId(), k -> new Data());
        if (d.ammo < 0) {
            d.ammo = maxAmmo(p);
            d.infinity.start(p);
        }
        return d;
    }

    protected boolean inStance(Player p) {
        Data d = data.get(p.getUniqueId());
        return d != null && d.active;
    }

    protected boolean owns(Player p) {
        return plugin.getAbilityManager().getAbility(p) == this;
    }

    /** 공격·재장전·기술 사용 = 6초 대기 초기화 */
    protected void markAction(Data d) {
        d.lastAction = System.currentTimeMillis();
    }

    protected Weapon weaponAt(int slot) {
        for (Weapon w : weapons()) if (w.slot() == slot) return w;
        return null;
    }

    protected boolean reloading(Data d) {
        return d.reloadUntil != 0;
    }

    @Override
    public boolean onSwapHand(Player player, AbilityManager manager) {
        Data d = data(player);
        if (d.active) return true;                          // 태세 중 F = 손 바꾸기 막기
        if (!AbilityUtil.isUtilCombo(player)) return false;
        enter(player, d);
        return true;
    }

    @Override
    public boolean onLeftClick(Player player, AbilityManager manager) {
        Data d = data.get(player.getUniqueId());
        if (d == null || !d.active) return false;
        if (leftClickOverride(player, d)) return true;
        int slot = player.getInventory().getHeldItemSlot();
        Weapon w = weaponAt(slot);
        if (w == null) return true;
        if (w.crossbowPose() && player.isSprinting()) return true;      // 달리는 중엔 못 쏨
        fire(player, d, slot);
        return true;
    }

    @Override
    public boolean onRightClick(Player player, AbilityManager manager) {
        Data d = data.get(player.getUniqueId());
        if (d == null || !d.active) return false;
        int slot = player.getInventory().getHeldItemSlot();
        long now = System.currentTimeMillis();
        if (zoomable(slot) && weaponAt(slot) != null && manager.isFreshRightClick(player) && now - d.lastZoomToggle >= ZOOM_TOGGLE_GAP_MS) {
            d.lastZoomToggle = now;
            setZoom(player, d, !d.zoom);
        }
        return true;
    }

    // ===== 태세 시작·끝 =====

    /** 무기 피해 기준 공격력 : 태세에 들어가기 직전 들고 있던 무기 기준 (태세가 아니면 지금) */
    protected double atk(Player p) {
        Data d = data.get(p.getUniqueId());
        if (d != null && d.atk >= 0) return d.atk;
        return stanceAttack(p);
    }

    /** 무장할 때 기록하는 공격력 (활을 쓰는 80번은 활 기준으로 바꿈) */
    protected double stanceAttack(Player p) {
        return StatBridge.getAttackDamage(p);
    }

    private void enter(Player p, Data d) {
        d.atk = stanceAttack(p);            // 핫바를 바꾸기 전에
        saveHotbar(p, d);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), stanceWeapon(p, d));   // 무기 효과는 이 무기 기준
        PlayerInventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) inv.setItem(i, null);
        for (Weapon w : weapons()) inv.setItem(w.slot(), weaponItem(w));
        inv.setItem(CANCEL_SLOT, cancelItem());
        inv.setHeldItemSlot(0);
        setReach(p, false);
        d.active = true;
        markAction(d);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, 1.0f, 0.8f);
        p.playSound(p.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 0.6f, 1.6f);
        UUID uuid = p.getUniqueId();
        d.task = new BukkitRunnable() {
            @Override
            public void run() {
                Player q = Bukkit.getPlayer(uuid);
                if (q == null || !d.active) {
                    cancel();
                    return;
                }
                tick(q, d);
            }
        };
        d.task.runTaskTimer(plugin, 1L, 1L);
        plugin.getAbilityManager().showActionBar(p);
    }

    protected void exit(Player p, Data d) {
        if (!d.active) return;
        d.active = false;
        if (d.task != null) d.task.cancel();
        d.task = null;
        setZoom(p, d, false);
        setReach(p, true);
        removeHeld(d);
        onStanceEnd(p, d);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        restoreHotbar(p, d);
        p.playSound(p.getLocation(), Sound.ITEM_ARMOR_EQUIP_LEATHER, 0.8f, 1.2f);
        plugin.getAbilityManager().showActionBar(p);
    }

    private void tick(Player p, Data d) {
        long now = System.currentTimeMillis();
        if (!owns(p) || p.isDead()) {
            exit(p, d);
            return;
        }
        // 재장전
        if (d.reloadUntil != 0) {
            markAction(d);
            if (now >= d.reloadUntil) {
                d.reloadUntil = 0;
                d.ammo = maxAmmo(p);
                d.infinity.start(p);
                p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_END, 1.0f, 1.2f);
            }
        }
        if (busy(p, d)) markAction(d);
        if (IDLE_EXIT && now - d.lastAction > IDLE_MS) {
            exit(p, d);
            return;
        }
        int slot = p.getInventory().getHeldItemSlot();
        if (d.zoom && !zoomable(slot)) setZoom(p, d, false);
        tickStance(p, d);
        if (!d.active) return;
        updateHeld(p, d, slot);
        plugin.getAbilityManager().showActionBar(p);
    }

    // ===== 탄약 =====

    /** 1발 쓰기. 없으면 false */
    protected boolean useAmmo(Player p, Data d) {
        if (reloading(d)) return false;
        refillInfinity(p, d);
        if (d.ammo <= 0) return false;
        d.ammo--;
        return true;
    }

    /** 무한 인챈트 : 탄창을 다 썼으면 그 탄창으로 맞힌 횟수만큼 돌려줌 (직접 재장전 전까지 1번) */
    protected void refillInfinity(Player p, Data d) {
        if (d.ammo == 0) d.ammo = d.infinity.refund(p, maxAmmo(p));
    }

    protected void startReload(Player p, Data d) {
        if (reloading(d) || d.ammo >= maxAmmo(p)) return;
        d.reloadUntil = System.currentTimeMillis() + AbilityUtil.quick(p, reloadMs());   // 빠른 장전
        markAction(d);
        p.playSound(p.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 1.0f, 0.9f);
    }

    // ===== 줌 =====

    private void setZoom(Player p, Data d, boolean on) {
        if (d.zoom == on) return;
        d.zoom = on;
        AttributeInstance move = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null) {
            move.removeModifier(zoomKey);
            if (on) move.addModifier(new AttributeModifier(zoomKey, ZOOM_SLOW, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
        p.playSound(p.getLocation(), on ? Sound.ITEM_SPYGLASS_USE : Sound.ITEM_SPYGLASS_STOP_USING, 1.0f, 1.0f);
    }

    /** 상호작용 거리 : 태세 중 0 (on = 원래대로) */
    private void setReach(Player p, boolean on) {
        for (Attribute a : new Attribute[]{Attribute.BLOCK_INTERACTION_RANGE, Attribute.ENTITY_INTERACTION_RANGE}) {
            AttributeInstance inst = p.getAttribute(a);
            if (inst == null) continue;
            inst.removeModifier(reachKey);
            if (!on) inst.addModifier(new AttributeModifier(reachKey, -1.0, AttributeModifier.Operation.MULTIPLY_SCALAR_1));
        }
    }

    /** 줌 강제로 끄기 (예 : 72번 역작 사격 후) */
    protected void zoomOff(Player p, Data d) {
        setZoom(p, d, false);
    }

    protected boolean zoomed(Data d) {
        return d.zoom;
    }

    // ===== 손에 든 모델 =====

    private void updateHeld(Player p, Data d, int slot) {
        Weapon w = forcedWeapon(p, d);
        if (w == null) w = weaponAt(slot);
        if (w != null && (!w.hasModel() || hideHeld(p, d, w))) w = null;
        if (w != d.heldWeapon) {
            removeHeld(d);
            d.heldWeapon = w;
            if (w != null) {
                d.held = w.model().spawn(heldLocation(p, w, d, true), heldRotation(p, w, d), w.scale(), w.pivotPx(), 1.5f);
                liveModels.add(d.held);
                if (w.split()) {
                    d.heldOther = w.model().spawn(heldLocation(p, w, d, false), heldRotation(p, w, d), w.scale(), w.pivotPx(), 1.5f);
                    liveModels.add(d.heldOther);
                    d.held.onlyFor(plugin, p);
                    d.heldOther.hideFrom(plugin, p);
                }
            }
        }
        if (w == null || d.held == null || !d.held.isValid()) return;
        if (d.held.location().getWorld() != p.getWorld()) {
            removeHeld(d);
            return;
        }
        Quaternionf rot = heldRotation(p, w, d);
        d.held.moveTo(heldLocation(p, w, d, true));
        d.held.pose(rot, w.scale(), 1);
        if (d.heldOther != null && d.heldOther.isValid()) {
            d.heldOther.moveTo(heldLocation(p, w, d, false));
            d.heldOther.pose(rot, w.scale(), 1);
        }
    }

    private void removeHeld(Data d) {
        for (CubeModel.Instance m : new CubeModel.Instance[]{d.held, d.heldOther}) {
            if (m == null) continue;
            m.remove();
            liveModels.remove(m);
        }
        d.held = null;
        d.heldOther = null;
        d.heldWeapon = null;
    }

    /** 줌 중인 총은 화면 가운데 */
    private boolean centered(Data d, Weapon w) {
        return d != null && d.zoom && zoomable(w.slot()) && w.crossbowPose();
    }

    /** 달리는 중이면 석궁 자세 무기를 내림 */
    private static boolean lowered(Player p, Weapon w) {
        return w.crossbowPose() && p.isSprinting();
    }

    /**
     * 손 앞 위치 : 눈 기준 (앞 forward, 오른쪽 right, 아래 down) — 시선 회전을 따라감 (yawOnly 면 좌우만).
     * forOwner = 내 화면용이면 ownerUp 만큼 위, 다른 사람용이면 othersDown 만큼 아래
     */
    protected Location heldLocation(Player p, Weapon w, Data d, boolean forOwner) {
        Location eye = p.getEyeLocation();
        Quaternionf q = w.yawOnly() ? CubeModel.look(eye.getYaw(), 0) : CubeModel.look(eye.getYaw(), eye.getPitch());
        double right = w.right(), down = w.down();
        if (centered(d, w)) {
            right = 0;
            down = ZOOM_DOWN;
        }
        if (lowered(p, w)) down += 0.25;
        if (w.split()) down += forOwner ? -w.ownerUp() : w.othersDown();
        Vector3f local = new Vector3f((float) -right, (float) -down, (float) w.forward());
        Vector3f off = q.transform(local);
        return eye.clone().add(off.x, off.y, off.z);
    }

    protected Quaternionf heldRotation(Player p, Weapon w, Data d) {
        Location eye = p.getEyeLocation();
        float pitch = w.yawOnly() ? 0 : eye.getPitch();
        if (lowered(p, w)) pitch = (float) Math.min(90, pitch + SPRINT_LOWER_DEG);
        return CubeModel.look(eye.getYaw(), pitch).mul(w.modelFix());
    }

    /** 총구 위치 (모델 앞쪽 끝 근처) */
    protected Location muzzle(Player p, Weapon w, double extraForward) {
        Weapon m = new Weapon(w.slot(), w.name(), w.color(), w.icon(), w.crossbowPose(), w.model(), w.pivotPx(), w.scale(), w.modelFix(),
                w.forward() + extraForward, w.right(), w.down(), false, 0, 0);
        return heldLocation(p, m, data.get(p.getUniqueId()), true);
    }

    /** 그 칸의 무기 아이템을 다시 넣음 (석궁 자세 바꾸기 등) */
    protected void setWeaponItem(Player p, Weapon w) {
        p.getInventory().setItem(w.slot(), weaponItem(w));
    }

    /** 그 칸 무기 아이템의 모양만 바꿈 (칸 40 = 왼손) */
    protected void setWeaponModel(Player p, int slot, NamespacedKey model) {
        ItemStack it = p.getInventory().getItem(slot);
        if (!isWeaponItem(it)) return;
        ItemMeta meta = it.getItemMeta();
        if (meta.hasItemModel() && model.equals(meta.getItemModel())) return;
        meta.setItemModel(model);
        it.setItemMeta(meta);
        p.getInventory().setItem(slot, it);
    }

    // ===== 아이템 =====

    protected ItemStack weaponItem(Weapon w) {
        ItemStack it;
        if (w.crossbowPose()) {
            it = new ItemStack(Material.CROSSBOW);
            CrossbowMeta cm = (CrossbowMeta) it.getItemMeta();
            cm.addChargedProjectile(new ItemStack(Material.ARROW));
            it.setItemMeta(cm);
        } else {
            it = new ItemStack(w.icon());
        }
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text((w.slot() + 1) + ". " + w.name(), w.color() != null ? w.color() : NamedTextColor.GOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, "w" + w.slot());
        NamespacedKey model = itemModel(w);
        if (model != null) meta.setItemModel(model);
        else if (HIDE_ITEM_MODEL) meta.setItemModel(NamespacedKey.minecraft("air"));
        it.setItemMeta(meta);
        if (drawable(w)) {
            var use = io.papermc.paper.datacomponent.item.Consumable.consumable()
                    .consumeSeconds(3600f)
                    .animation(io.papermc.paper.datacomponent.item.consumable.ItemUseAnimation.BOW)
                    .hasConsumeParticles(false);
            // 26.4 : sound() 가 Key 대신 Sound 를 받음 → 레지스트리에서 "소리 없음" 을 찾아 넣음
            org.bukkit.Sound silent = org.bukkit.Registry.SOUND_EVENT.get(org.bukkit.NamespacedKey.minecraft("intentionally_empty"));
            if (silent != null) use.sound(silent);
            it.setData(DataComponentTypes.CONSUMABLE, use.build());
        }
        if (NO_SWING_ITEM) it.setData(DataComponentTypes.ATTACK_ANIMATION, SwingAnimation.swingAnimation().type(SwingAnimation.Animation.NONE).build());
        return it;
    }

    private ItemStack cancelItem() {
        ItemStack it = new ItemStack(Material.BARRIER);
        ItemMeta meta = it.getItemMeta();
        meta.customName(Component.text("9. 취소", NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false));
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, "cancel");
        it.setItemMeta(meta);
        return it;
    }

    protected boolean isWeaponItem(ItemStack it) {
        return it != null && it.hasItemMeta() && it.getItemMeta().getPersistentDataContainer().has(weaponKey, PersistentDataType.STRING);
    }

    // ----- 핫바 저장·복구 (58번과 같은 방식) -----

    private void saveHotbar(Player p, Data d) {
        d.saved = hotbar.save(p);                          // 공용 HotbarStash (PDC 에도 저장)
        d.savedHeld = p.getInventory().getHeldItemSlot();
    }

    private void restoreHotbar(Player p, Data d) {
        if (d.saved == null) return;
        hotbar.restore(p, d.saved, d.savedHeld);
        d.saved = null;
    }

    private void clearSavedPdc(Player p) {
        hotbar.clearPdc(p);
    }


    @EventHandler
    public void onJoinRestore(PlayerJoinEvent event) {
        Player p = event.getPlayer();
        AttributeInstance move = p.getAttribute(Attribute.MOVEMENT_SPEED);
        if (move != null) move.removeModifier(zoomKey);
        setReach(p, true);
        hotbar.restoreOnJoin(p);                         // 공용 HotbarStash
    }

    // ----- 무기 아이템 보호 · 입력 -----

    /** Q = 재장전 (무기를 버리지 않음) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (!isWeaponItem(event.getItemDrop().getItemStack())) return;
        event.setCancelled(true);
        Player p = event.getPlayer();
        Data d = data.get(p.getUniqueId());
        if (d != null && d.active) {
            onDropKey(p, d);
        }
    }

    /** 태세 중 Q (기본 = 재장전) */
    protected void onDropKey(Player p, Data d) {
        d.infinity.rearm(p);                                // 무한 : 직접 재장전하면 다시 켜짐
        startReload(p, d);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player p && inStance(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInvClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (isWeaponItem(event.getCurrentItem()) || isWeaponItem(event.getCursor())) {
            event.setCancelled(true);
            return;
        }
        if (event.getHotbarButton() >= 0 && isWeaponItem(p.getInventory().getItem(event.getHotbarButton()))) event.setCancelled(true);
        if (inStance(p) && event.getSlotType() == org.bukkit.event.inventory.InventoryType.SlotType.QUICKBAR) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent event) {
        if (!inStance(event.getPlayer())) return;
        event.setUseInteractedBlock(Event.Result.DENY);
        Player p = event.getPlayer();
        int slot = p.getInventory().getHeldItemSlot();
        Weapon w = weaponAt(slot);
        boolean draw = w != null && event.getAction().isRightClick() && (vanillaUse(w) || drawable(w) && allowItemUse(p, slot));
        event.setUseItemInHand(draw ? Event.Result.ALLOW : Event.Result.DENY);   // 장전된 석궁이 실제로 쏘지 않게 (활 당기기는 허용)
    }

    /** 다른 사람에게 팔 휘두르기를 숨길지 (아이템을 손에 그대로 드는 92번은 보임) */
    protected boolean hideSwing(Player p) {
        return HIDE_SWING_FROM_OTHERS;
    }

    /** 다른 사람에게 보이는 팔 휘두르기 취소 */
    @EventHandler(ignoreCancelled = true)
    public void onSwing(PlayerAnimationEvent event) {
        if (hideSwing(event.getPlayer()) && inStance(event.getPlayer()) && isWeaponItem(event.getPlayer().getInventory().getItemInMainHand())) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent event) {
        if (event.getEntity() instanceof Player p && inStance(p)) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (isWeaponItem(event.getItemInHand()) || inStance(event.getPlayer())) event.setCancelled(true);
    }

    /** 9번 칸 = 취소 */
    @EventHandler(ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player p = event.getPlayer();
        Data d = data.get(p.getUniqueId());
        if (d == null || !d.active || event.getNewSlot() != CANCEL_SLOT) return;
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> exit(p, d));
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDeathStance(PlayerDeathEvent event) {
        Player p = event.getEntity();
        Data d = data.get(p.getUniqueId());
        if (d == null || !d.active) return;
        d.active = false;
        if (d.task != null) d.task.cancel();
        d.task = null;
        setZoom(p, d, false);
        setReach(p, true);
        removeHeld(d);
        onStanceEnd(p, d);
        AbilityUtil.setStanceWeapon(p.getUniqueId(), null);
        event.getDrops().removeIf(this::isWeaponItem);
        if (event.getKeepInventory()) {
            d.restoreOnRespawn = true;
        } else {
            if (d.saved != null) for (ItemStack it : d.saved) if (it != null && !it.getType().isAir()) event.getDrops().add(it);
            for (int i = 0; i < 9; i++) if (isWeaponItem(p.getInventory().getItem(i))) p.getInventory().setItem(i, null);
            d.saved = null;
            clearSavedPdc(p);
        }
    }

    @EventHandler
    public void onRespawnStance(PlayerRespawnEvent event) {
        Player p = event.getPlayer();
        Data d = data.get(p.getUniqueId());
        if (d == null || !d.restoreOnRespawn) return;
        d.restoreOnRespawn = false;
        Bukkit.getScheduler().runTask(plugin, () -> restoreHotbar(p, d));
    }

    @EventHandler
    public void onDisableStance(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) return;
        for (Map.Entry<UUID, Data> en : data.entrySet()) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p != null) exit(p, en.getValue());
        }
        for (BukkitRunnable r : new ArrayList<>(liveTasks)) r.cancel();
        liveTasks.clear();
        for (CubeModel.Instance m : new ArrayList<>(liveModels)) m.remove();
        liveModels.clear();
    }

    // =========================================================================
    // 투사체 · 폭발 도우미
    // =========================================================================

    /** 날아가는 모델 투사체 */
    public final class Shot {
        public Shot() {
        }

        public Player owner;
        public CubeModel model;
        public Quaternionf modelFix = CubeModel.X_TO_Z;  // 모델 앞쪽 → +Z
        public Vector3f pivotPx = new Vector3f();
        public float scale = 1f;
        public Location pos;
        public Vector vel;                // 블록/틱
        public double gravity;            // 블록/틱²
        public double maxDist;
        public double hitRadius = 0.4;
        public Consumer<Location> onEnd;  // 맞거나 끝까지 갔을 때 (그 자리)
        public Consumer<Location> trail;  // 매 틱 효과
        double traveled;
        private WaterShot water;
        CubeModel.Instance inst;

        public double damageMult() {
            return water.damage();
        }
    }

    protected void launch(Shot s) {
        s.water = new WaterShot(s.maxDist);
        if (s.model != null && !s.model.isEmpty()) {
            s.inst = s.model.spawn(s.pos, CubeModel.lookAlong(s.vel).mul(s.modelFix), s.scale, s.pivotPx, 4.0f);
            liveModels.add(s.inst);
        }
        BukkitRunnable r = new BukkitRunnable() {
            @Override
            public void run() {
                World w = s.pos.getWorld();
                double len = s.vel.length();
                Vector dir = len > 1e-6 ? s.vel.clone().multiply(1 / len) : new Vector(0, -1, 0);
                double step = Math.min(len * s.water.speed(), s.maxDist - s.traveled);
                Vector from = s.pos.toVector();
                Vector next = from.clone().add(dir.clone().multiply(step));
                Location hitAt = null;
                if (step > 1e-6) {
                    RayTraceResult hit = w.rayTrace(s.pos, dir, step, FluidCollisionMode.NEVER, true, s.hitRadius, e -> AbilityUtil.canHit(s.owner, e));
                    if (hit != null) {
                        next = hit.getHitPosition();
                        hitAt = next.toLocation(w);
                        if (hit.getHitBlockFace() != null) hitAt.add(hit.getHitBlockFace().getDirection().multiply(0.2));
                    }
                }
                boolean active = s.water.advance(w, from, next);
                if (s.water.speed() < WaterShot.MIN_SPEED) {
                    finishShot(s, this, false);
                    return;
                }
                boolean shortened = !active && s.water.range() < s.maxDist;
                if (shortened) {
                    s.pos = next.toLocation(w);
                } else if (hitAt == null) {
                    s.pos.add(dir.clone().multiply(step));
                    s.traveled += step;
                } else {
                    s.pos = hitAt;
                }
                if (s.inst != null) {
                    s.inst.moveTo(s.pos);
                    s.inst.pose(CubeModel.lookAlong(s.vel).mul(s.modelFix), s.scale, 1);
                }
                if (s.trail != null) s.trail.accept(s.pos.clone());
                s.vel.setY(s.vel.getY() - s.gravity);
                if (shortened || hitAt != null || s.traveled >= s.maxDist - 1e-6 || !s.pos.isChunkLoaded()) {
                    finishShot(s, this, true);
                }
            }
        };
        liveTasks.add(r);
        r.runTaskTimer(plugin, 1L, 1L);
    }

    private void finishShot(Shot s, BukkitRunnable r, boolean impact) {
        r.cancel();
        liveTasks.remove(r);
        if (s.inst != null) {
            s.inst.remove();
            liveModels.remove(s.inst);
        }
        if (impact && s.onEnd != null) s.onEnd.accept(s.pos.clone());
    }

    /** 반지름 radius 안 (몸 기준 거리) 살아 있는 엔티티에 피해. damageOf(대상, 가운데에서 거리) */
    protected int damageArea(Player owner, Location center, double radius, java.util.function.ToDoubleBiFunction<LivingEntity, Double> damageOf) {
        selfBlast(owner, center, radius);
        int n = 0;
        for (Entity e : center.getWorld().getNearbyEntities(center, radius + 2, radius + 2, radius + 2)) {
            if (!(e instanceof LivingEntity le) || !AbilityUtil.canHit(owner, e)) continue;
            double dist = AbilityUtil.distanceToBody(center.toVector(), le);
            if (dist > radius) continue;
            double dmg = damageOf.applyAsDouble(le, dist);
            if (dmg <= 0) continue;
            le.setNoDamageTicks(0);
            AbilityUtil.abilityDamage(le, dmg, owner);
            n++;
        }
        return n;
    }

    /** 내 폭발 범위 안에 내가 있으면 피해 없이 폭발 반대쪽으로 크게 날아감 (14m + 마법 1당 1m) */
    protected void selfBlast(Player owner, Location center, double radius) {
        if (owner == null || !owner.isOnline() || owner.getWorld() != center.getWorld()) return;
        if (AbilityUtil.distanceToBody(center.toVector(), owner) > radius) return;
        double dist = SELF_BLAST_BASE + StatBridge.getMagic(owner) * SELF_BLAST_PER_AP;
        Vector dir = owner.getLocation().add(0, owner.getHeight() / 2, 0).toVector().subtract(center.toVector());
        if (dir.lengthSquared() < 1e-4) dir = new Vector(0, 1, 0);
        dir.normalize();
        Vector v = dir.multiply(dist / 8.0);
        v.setY(Math.max(v.getY(), 0.5));
        owner.setVelocity(v);
        owner.setFallDistance(0);
    }

    /** 폭발 연출 (블록 파괴 X) */
    protected static void boom(Location at, double radius) {
        World w = at.getWorld();
        w.spawnParticle(radius >= 4 ? Particle.EXPLOSION_EMITTER : Particle.EXPLOSION, at, radius >= 4 ? 2 : 3, radius * 0.2, radius * 0.2, radius * 0.2, 0);
        w.spawnParticle(Particle.FLAME, at, (int) (30 * radius), radius * 0.4, radius * 0.3, radius * 0.4, 0.08);
        w.spawnParticle(Particle.LARGE_SMOKE, at, (int) (12 * radius), radius * 0.4, radius * 0.3, radius * 0.4, 0.03);
        w.playSound(at, Sound.ENTITY_GENERIC_EXPLODE, (float) Math.min(4.0, 1.0 + radius * 0.3), 0.9f);
    }

    protected void trackModel(CubeModel.Instance m) {
        liveModels.add(m);
    }

    protected void untrackModel(CubeModel.Instance m) {
        m.remove();
        liveModels.remove(m);
    }

    protected void trackTask(BukkitRunnable r) {
        liveTasks.add(r);
    }

    protected void untrackTask(BukkitRunnable r) {
        liveTasks.remove(r);
    }

    // =========================================================================
    // 액션바 · 초기화
    // =========================================================================

    @Override
    public Component actionBar(Player player, AbilityManager manager) {
        Data d = data.get(player.getUniqueId());
        if (d == null || !d.active) return idleBar(player);
        int slot = player.getInventory().getHeldItemSlot();
        if (reloading(d)) {
            // 재장전은 칸을 바꿔도 계속됨 (어느 칸에서든 표시)
            double left = Math.max(0, (d.reloadUntil - System.currentTimeMillis()) / 1000.0);
            Component r = Component.text("재장전 중 " + Cool.format(left) + "s", NamedTextColor.YELLOW);
            Component other = slot == 0 ? null : slotBar(player, d, slot);
            return other == null ? r : r.append(Component.text("  |  ", NamedTextColor.DARK_GRAY)).append(other);
        }
        if (slot == 0) {
            Component sep = Component.text(" | ", NamedTextColor.DARK_GRAY);
            return Component.text(d.ammo + "/" + maxAmmo(player), d.ammo > 0 ? NamedTextColor.WHITE : NamedTextColor.RED)
                    .append(sep).append(Component.text("재장전 Q", NamedTextColor.GRAY));
        }
        return slotBar(player, d, slot);
    }

    @Override
    public boolean ticksPassively() {
        return true;
    }

    @Override
    public void onTick(Player player, AbilityManager manager) {
        if (actionBar(player, manager) != null) manager.showActionBar(player);
    }

    /** 능력을 새로 받을 때 : 태세 끝, 탄약 꽉 채움 */
    @Override
    public void clear(UUID uuid) {
        Data d = data.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (d != null && d.active && p != null) exit(p, d);
        data.remove(uuid);
    }

    /** 나갈 때 : 태세만 끝내고 탄약은 남김 (재장전 중이면 취소) */
    @Override
    public void onQuit(UUID uuid) {
        Data d = data.get(uuid);
        Player p = Bukkit.getPlayer(uuid);
        if (d != null && d.active && p != null) exit(p, d);
        if (d != null) d.reloadUntil = 0;
    }
}
