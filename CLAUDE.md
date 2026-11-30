# minecraft-Cookie-ability — Claude 안내

이 프로젝트에서 작업을 시작하면 **루트의 `HANDOFF.md` 를 먼저 끝까지 읽으세요.**
규칙·용어·코드 구조·능력 목록·진행 상황·변경 기록이 모두 거기 있습니다.
새 능력을 만들기 전에 **4-1. 60번대 이후 통일성 가이드** 를 꼭 볼 것 (공통 도구 CubeModel · CombatStance · tools/ 변환기).

핵심만 요약:
- 응답은 **한국어**. 사용자 용어: Ctrl = 앉기, Shift = 달리기 (표기는 "앉기·달리기"), ap = 마법 스탯
- 키 규칙 (10번 이후): 유틸 = 앉기 + F, 공격 = 우클릭 + F
- 액션바는 보여줄 게 없으면 null
- 새 능력 = `abilities/AbilityNN_이름.java` + `AbilityManager` import·register + `ability-descriptions.yml` 세 곳
- 사용자가 정하지 않은 수치는 기본값으로 정하고 "임의로 정한 값" 으로 알릴 것
- "기억만 해둬" = 구현하지 말고 `HANDOFF.md` 6번 "예정" 에 기획만 적기
- 빌드: 프로젝트에 `gradlew.bat` 이 없음 → `& "$env:USERPROFILE\.gradle\wrapper\dists\gradle-9.6.1-bin\4ticwg1pgcbps2hj28r8so764\gradle-9.6.1\bin\gradle.bat" jar`. 경고는 실패가 아님
- 이동 속도가 바뀌어도 카메라(시야)가 변하면 안 됨 → setWalkSpeed (작업 규칙 13)
- 작업을 마치면 `HANDOFF.md` 의 6번(진행 상황)·7번(변경 기록, 맨 위에 추가)을 갱신
