package org.ratta.minecraftCookieAbility;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.command.brigadier.argument.resolvers.selector.PlayerSelectorArgumentResolver;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;

import java.util.List;

/**
 * /ck-ability <대상> <번호>
 *
 * 대상: 닉네임 또는 선택자(@a, @p, @r, @s, @a[distance=..10] 등)
 * 번호: 부여할 능력 번호 (0 = 능력 해제)
 * 권한: cookieability.admin (기본값 OP)
 */
public class AbilityCommand {

    public static final String PERMISSION = "cookieability.admin";

    private final AbilityStorage storage;
    private final AbilityManager manager;
    private final AbilityDescriptions descriptions;

    public AbilityCommand(AbilityStorage storage, AbilityManager manager, AbilityDescriptions descriptions) {
        this.storage = storage;
        this.manager = manager;
        this.descriptions = descriptions;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("ck-ability")
                .requires(source -> source.getSender().hasPermission(PERMISSION))
                .then(Commands.argument("대상", ArgumentTypes.players())
                        .then(Commands.argument("번호", IntegerArgumentType.integer(AbilityStorage.NONE))
                                .executes(this::execute)))
                .build();
    }

    /** /ck-gacha <대상> : 지금 능력을 뺀 나머지에서 같은 확률로 하나 (메뉴 플러그인의 능력 뽑기가 부름, 2026-12-18) */
    public LiteralCommandNode<CommandSourceStack> buildGacha() {
        return Commands.literal("ck-gacha")
                .requires(source -> source.getSender().hasPermission(PERMISSION))
                .then(Commands.argument("대상", ArgumentTypes.players())
                        .executes(ctx -> {
                            List<Player> targets = ctx.getArgument("대상", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
                            for (Player target : targets) {
                                List<Integer> pool = manager.ids();
                                pool.remove(Integer.valueOf(storage.getAbility(target.getUniqueId())));
                                if (pool.isEmpty()) continue;
                                int ability = pool.get(java.util.concurrent.ThreadLocalRandom.current().nextInt(pool.size()));
                                give(target, ability);
                                var a = manager.getAbilityById(ability);
                                target.showTitle(net.kyori.adventure.title.Title.title(
                                        Component.text(a == null ? ability + "번" : a.name(), NamedTextColor.GOLD),
                                        Component.text("능력 " + ability + "번을 뽑았습니다!", NamedTextColor.YELLOW)));
                                target.playSound(target.getLocation(), org.bukkit.Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1.2f);
                                ctx.getSource().getSender().sendMessage(Component.text(target.getName() + " → 뽑기 " + ability + "번", NamedTextColor.YELLOW));
                            }
                            return targets.isEmpty() ? 0 : Command.SINGLE_SUCCESS;
                        }))
                .build();
    }

    private void give(Player target, int ability) {
        storage.setAbility(target, ability);
        manager.reset(target);
        manager.refresh(target);
        if (ability == AbilityStorage.NONE) {
            target.sendMessage(Component.text("능력이 해제되었습니다.", NamedTextColor.GRAY));
        } else {
            target.sendMessage(Component.text("능력 " + ability + "번이 부여되었습니다.", NamedTextColor.GREEN));
            descriptions.show(target, ability);
        }
    }

    private int execute(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        List<Player> targets = ctx.getArgument("대상", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        int ability = IntegerArgumentType.getInteger(ctx, "번호");

        if (targets.isEmpty()) {
            sender.sendMessage(Component.text("대상 플레이어를 찾을 수 없습니다.", NamedTextColor.RED));
            return 0;
        }

        for (Player target : targets) {
            give(target, ability);   // 저장 · 쿨타임 초기화 · 패시브 확인 · 안내
        }

        String who = targets.size() == 1 ? targets.get(0).getName() : targets.size() + "명";
        String what = ability == AbilityStorage.NONE ? "의 능력을 해제했습니다." : "에게 능력 " + ability + "번을 부여했습니다.";
        sender.sendMessage(Component.text(who + what, NamedTextColor.YELLOW));

        return Command.SINGLE_SUCCESS;
    }
}
