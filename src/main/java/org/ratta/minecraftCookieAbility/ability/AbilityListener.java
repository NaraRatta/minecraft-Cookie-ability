package org.ratta.minecraftCookieAbility.ability;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;

/**
 * 게임 입력 → 플레이어가 가진 능력으로 전달
 * 새 입력(공격 등)이 필요해지면 여기에 이벤트를 하나 추가하고 Ability 에 메서드를 하나 추가하면 됩니다.
 */
public class AbilityListener implements Listener {

    private final AbilityManager manager;

    public AbilityListener(AbilityManager manager) {
        this.manager = manager;
    }

    /** F키(왼손 들기) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onSwapHand(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        if (AbilityUtil.isSilenced(player) || Root.isDisarmed(player)) {   // 해킹 (매혹 · 납치 등) · 무장해제 중 = F 자체를 막음 (손 바꾸기도 X, 2026-12-04)
            event.setCancelled(true);
            return;
        }
        Ability ability = manager.getAbility(player);
        if (ability != null && ability.onSwapHand(player, manager)) {
            event.setCancelled(true); // 능력이 입력을 썼으면 실제 손 바꾸기는 하지 않음
        }
    }

    /**
     * 우클릭 / 좌클릭(허공·블록)
     * 💡 허공 클릭은 서버에 "이미 취소된 상태"로 들어오기 때문에 ignoreCancelled 를 쓰면 안 됩니다.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return; // 왼손 이벤트는 무시 (한 번만 처리)
        Action action = event.getAction();
        Player player = event.getPlayer();
        if (AbilityUtil.isSilenced(player)) return;          // 80번 납치 중 = 능력 X
        Ability ability = manager.getAbility(player);

        // ----- 좌클릭 -----
        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            if (ability != null && ability.onLeftClick(player, manager)) event.setCancelled(true);
            return;
        }

        // ----- 우클릭 -----
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        // 문·상자·버튼 같은 블록을 그냥 우클릭한 경우는 원래 동작 유지 (웅크리면 능력 사용)
        Block clicked = event.getClickedBlock();
        if (action == Action.RIGHT_CLICK_BLOCK && clicked != null
                && clicked.getType().isInteractable() && !player.isSneaking()
                && !(ability instanceof CombatStance cs && cs.inStance(player))) {      // 무장 중 = 블록 상호작용이 막혀 있으니 항상 능력 우클릭
            return;
        }

        // 능력을 먼저 부르고 시각을 기록 → 능력 안에서 "직전 우클릭"과 비교해 새로 누른 건지 알 수 있음
        if (ability != null && ability.onRightClick(player, manager)) {
            event.setCancelled(true);
        }
        manager.markRightClick(player);
    }

    /** 엔티티를 직접 때리는 좌클릭 */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onAttack(EntityDamageByEntityEvent event) {
        if (AbilityUtil.isDealingAbilityDamage()) return; // 능력이 준 피해는 좌클릭이 아님
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK) return;
        if (!(event.getDamager() instanceof Player player)) return;
        if (AbilityUtil.isSilenced(player)) return;          // 80번 납치 중 = 능력 X

        Ability ability = manager.getAbility(player);
        if (ability != null && ability.onLeftClick(player, manager)) event.setCancelled(true);
    }

    /** 넉백 배율 (AbilityUtil.withKnockback) */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onKnockback(io.papermc.paper.event.entity.EntityKnockbackEvent event) {
        double mult = AbilityUtil.knockMult();
        if (mult <= 0) event.setCancelled(true);
        else if (mult != 1) event.setKnockback(event.getKnockback().multiply(mult));
    }

    /** 능력이 던진 투사체가 맞았을 때 */
    @EventHandler
    public void onProjectileHit(ProjectileHitEvent event) {
        Projectile projectile = event.getEntity();
        Ability ability = manager.getProjectileAbility(projectile);
        if (ability == null) return;
        if (event.getHitBlock() != null) ShotTouch.touch(event.getHitBlock());   // 문 · 버튼 · 발판 (2026-12-21)
        if (!(projectile.getShooter() instanceof Player shooter)) return;
        AbilityUtil.Pierce pc = manager.pierceOf(projectile);
        if (pc != null && event.getHitEntity() instanceof org.bukkit.entity.LivingEntity le && le != shooter) {   // 관통 인챈트
            if (!pc.fresh(le)) {
                event.setCancelled(true);                    // 이미 뚫은 대상 = 통과
                return;
            }
            double m = pc.mult();
            boolean keep = pc.after(le);
            WaterShot.scope(WaterShot.ratio(projectile) * m, () -> ability.onProjectileHit(shooter, event, manager));
            if (keep && projectile.isValid()) event.setCancelled(true);   // 계속 날아감
            else manager.dropPierce(projectile);
            return;
        }
        if (pc != null) manager.dropPierce(projectile);
        WaterShot.scope(WaterShot.ratio(projectile), () -> ability.onProjectileHit(shooter, event, manager));   // 물속에서 느려진 만큼 피해도
    }

    /** 접속 시 패시브 능력 감시 등록 */
    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        manager.rejoin(event.getPlayer());
        manager.refresh(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        manager.remove(event.getPlayer().getUniqueId());
    }
}
