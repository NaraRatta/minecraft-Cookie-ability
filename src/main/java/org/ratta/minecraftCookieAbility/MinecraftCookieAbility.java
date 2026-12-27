package org.ratta.minecraftCookieAbility;

import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;
import org.ratta.minecraftCookieAbility.ability.AbilityListener;
import org.ratta.minecraftCookieAbility.ability.AbilityManager;
import org.ratta.minecraftCookieAbility.auric.AuricGear;
import org.ratta.minecraftCookieAbility.test.MoveTest;

public final class MinecraftCookieAbility extends JavaPlugin {

    private AbilityStorage abilityStorage;
    private AbilityManager abilityManager;
    private AuricGear auricGear;

    @Override
    public void onEnable() {
        // 저장된 능력 데이터 불러오기 (plugins/minecraft-Cookie-ability/abilities.yml)
        this.abilityStorage = new AbilityStorage(this);

        // 능력 수치 덮어쓰기 (plugins/minecraft-Cookie-ability/patch.yml) — 능력을 만들기 전에 읽어야 함
        org.ratta.minecraftCookieAbility.ability.Patch.init(this);

        // 능력 목록·쿨타임·액션바 관리 (0.1초 타이머 1개)
        this.abilityManager = new AbilityManager(this);
        this.abilityManager.start();
        getServer().getPluginManager().registerEvents(new AbilityListener(abilityManager), this);
        getServer().getPluginManager().registerEvents(new org.ratta.minecraftCookieAbility.ability.AnvilEnchants(), this);   // 모루 : 검 · 도끼 · 활에 다중 발사 · 관통 · 빠른 장전 · 무한

        new org.ratta.minecraftCookieAbility.ability.DisplayGuard(this);

        // Auric 데이터팩 무기의 낫 · 시리즈 공용 효과
        this.auricGear = new AuricGear(this);
        this.auricGear.start();

        MoveTest moveTest = new MoveTest(this);

        // 능력 뽑기 (메뉴 플러그인이 코인을 받고 /ck-gacha roll · undo · pick 을 부름)
        AbilityDescriptions gachaText = new AbilityDescriptions(this);
        Gacha gacha = new Gacha(this, abilityStorage, abilityManager, gachaText, p -> {
            abilityManager.reset(p);
            abilityManager.refresh(p);
        });
        getServer().getPluginManager().registerEvents(gacha, this);

        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event -> {
            // /ck-ability <대상> <번호>
            AbilityDescriptions descriptions = new AbilityDescriptions(this);
            event.registrar().register(
                    new AbilityCommand(abilityStorage, abilityManager, descriptions).build(),
                    "플레이어에게 능력을 부여합니다. (사용법: /ck-ability <닉네임|@선택자> <번호>, 0 = 해제)"
            );
            event.registrar().register(gacha.build(),
                    "능력 뽑기 (메뉴용) : /ck-gacha roll|undo|pick <대상>");
            // /info [플레이어] — 내 능력 설명 다시 보기 / (OP) 다른 사람 능력 번호
            event.registrar().register(new InfoCommand(abilityStorage, descriptions).build(),
                    "내 능력 설명을 다시 봅니다. (OP : /info <플레이어> = 그 사람의 능력 번호)");
            // /rk-patch <번호> [이름] [수치] — 능력 수치 보기 · 바꾸기 (patch.yml)
            event.registrar().register(new PatchCommand(abilityManager).build(),
                    "능력 수치를 보거나 바꿉니다. (/rk-patch <번호> = 목록, /rk-patch <번호> <이름> <수치|reset>, /rk-patch reload)");
            // [테스트] /move-test <초>
            event.registrar().register(
                    moveTest.build(),
                    "[테스트] 지정한 시간(최대 60초) 동안 누르고 있는 이동 키를 자막으로 표시합니다. (0 = 종료)"
            );
            // Auric 관리 : /wepon-give <시리즈> <종류>, /wepon-cancel <대상> [시리즈 종류]
            event.registrar().register(org.ratta.minecraftCookieAbility.auric.AuricCommands.give(),
                    "Auric 시리즈 아이템을 받습니다. (예: /wepon-give 수지 검, 편지 · 운석은 달 시리즈)");
            event.registrar().register(org.ratta.minecraftCookieAbility.auric.AuricCommands.cancel(),
                    "Auric 제작법을 회수합니다. (/wepon-cancel <대상> = 전부, 뒤에 <시리즈> <종류> = 그것만)");
        });

        getLogger().info("능력 플러그인이 활성화되었습니다.");
    }

    @Override
    public void onDisable() {
        org.ratta.minecraftCookieAbility.ability.SprintDash.shutdown();
        org.ratta.minecraftCookieAbility.ability.PackModel.removeAll();
        if (abilityManager != null) {
            abilityManager.stop();
        }
        if (auricGear != null) {
            auricGear.stop();
        }
        // 능력은 바뀔 때마다 바로 저장되지만, 혹시 모를 상황에 대비해 한 번 더 저장
        if (abilityStorage != null) {
            abilityStorage.save();
        }
    }

    public AbilityStorage getAbilityStorage() {
        return abilityStorage;
    }

    private final CharacterLink characterLink = new CharacterLink(this);

    /** 캐릭터 전환 (메뉴 플러그인이 리플렉션으로 부름) */
    public CharacterLink getCharacterLink() {
        return characterLink;
    }

    public AbilityManager getAbilityManager() {
        return abilityManager;
    }
}
