package org.ratta.minecraftCookieAbility;

import com.mojang.brigadier.Command;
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

import java.util.List;

/**
 * /info            — 누구나. 내 능력 설명을 다시 띄움
 * /info <플레이어> — OP (cookieability.admin). 그 플레이어의 능력 번호 · 이름
 * 2026-12-06 사용자 요청
 */
public class InfoCommand {

    private final AbilityStorage storage;
    private final AbilityDescriptions descriptions;

    public InfoCommand(AbilityStorage storage, AbilityDescriptions descriptions) {
        this.storage = storage;
        this.descriptions = descriptions;
    }

    public LiteralCommandNode<CommandSourceStack> build() {
        return Commands.literal("info")
                .executes(this::self)
                .then(Commands.argument("플레이어", ArgumentTypes.players())
                        .requires(src -> src.getSender().hasPermission(AbilityCommand.PERMISSION))
                        .executes(this::other))
                .build();
    }

    private int self(CommandContext<CommandSourceStack> ctx) {
        CommandSender sender = ctx.getSource().getSender();
        if (!(sender instanceof Player p)) {
            sender.sendMessage(Component.text("플레이어만 쓸 수 있어요. (/info <플레이어>)", NamedTextColor.RED));
            return 0;
        }
        int id = storage.getAbility(p.getUniqueId());
        if (id == AbilityStorage.NONE || !descriptions.show(p, id)) {
            p.sendMessage(Component.text("지금 가진 능력이 없어요.", NamedTextColor.GRAY));
            return 0;
        }
        return Command.SINGLE_SUCCESS;
    }

    private int other(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        CommandSender sender = ctx.getSource().getSender();
        List<Player> targets = ctx.getArgument("플레이어", PlayerSelectorArgumentResolver.class).resolve(ctx.getSource());
        if (targets.isEmpty()) {
            sender.sendMessage(Component.text("대상 플레이어를 찾을 수 없습니다.", NamedTextColor.RED));
            return 0;
        }
        for (Player t : targets) {
            int id = storage.getAbility(t.getUniqueId());
            String what = id == AbilityStorage.NONE ? "능력 없음" : id + "번 - " + descriptions.name(id);
            sender.sendMessage(Component.text(t.getName() + " : ", NamedTextColor.YELLOW)
                    .append(Component.text(what, NamedTextColor.WHITE)));
        }
        return Command.SINGLE_SUCCESS;
    }
}
