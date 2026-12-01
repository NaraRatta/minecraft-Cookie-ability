"""Auric 데이터팩 v10 (2026-11-20 : 바닐라 대검 → 장검 (주괴 조합) · 어두운 검 · 빛의 검 추가. v9 = 2026-11-17)
Auric 데이터팩 v8 (2026-11-17) — 아이템 · 조합법 · 화살 피해만. 시리즈 효과는 전부 플러그인 (AuricGear)
사용법 : python -I dp_v8.py <v2 데이터팩 폴더 (바닐라 재료 대검 · 활 레시피를 가져올 곳)> <새 폴더>
"""
import json, os, shutil, sys

src, out = sys.argv[1:]
if os.path.exists(out):
    shutil.rmtree(out)
A = os.path.join(out, 'data', 'auric')
R = os.path.join(A, 'recipe')
F = os.path.join(A, 'function')
for d in (R, os.path.join(F, 'bow'), os.path.join(A, 'advancement'), os.path.join(out, 'data', 'minecraft', 'recipe'),
          os.path.join(out, 'data', 'minecraft', 'tags', 'function')):
    os.makedirs(d, exist_ok=True)

# ---------- 그대로 가져오는 것 ----------
shutil.copy(os.path.join(src, 'pack.mcmeta'), out)
for f in ('load.json', 'tick.json'):
    shutil.copy(os.path.join(src, 'data', 'minecraft', 'tags', 'function', f), os.path.join(out, 'data', 'minecraft', 'tags', 'function'))
shutil.copy(os.path.join(src, 'data', 'minecraft', 'recipe', 'crossbow.json'), os.path.join(out, 'data', 'minecraft', 'recipe'))
for f in ('new_arrow', 'roll'):
    shutil.copy(os.path.join(src, 'data', 'auric', 'function', 'bow', f + '.mcfunction'), os.path.join(F, 'bow'))


def wf(rel, text):
    open(os.path.join(F, rel), 'w', encoding='utf-8', newline='\n').write(text.strip('\n') + '\n')


def save(n, d):
    json.dump(d, open(os.path.join(R, n + '.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=2)


def load_src(n):
    return json.load(open(os.path.join(src, 'data', 'auric', 'recipe', n + '.json'), encoding='utf-8'))


def mods(dmg_total, spd_total):
    return [
        {'type': 'minecraft:attack_damage', 'id': 'minecraft:base_attack_damage', 'amount': round(dmg_total - 1, 3), 'operation': 'add_value', 'slot': 'mainhand'},
        {'type': 'minecraft:attack_speed', 'id': 'minecraft:base_attack_speed', 'amount': round(spd_total - 4, 4), 'operation': 'add_value', 'slot': 'mainhand'},
    ]


def L(text, color):
    return {'text': text, 'italic': False, 'color': color}


wf('load.mcfunction', '''
scoreboard objectives add auric.tmp dummy
scoreboard players set #1000 auric.tmp 1000
''')
wf('tick.mcfunction', '''
execute as @e[type=#minecraft:arrows,tag=!auric.arw] run function auric:bow/new_arrow
''')
wf('bow/read_shooter.mcfunction', 'function auric:bow/pick')

# ---------- 바닐라 재료 대검 · 활 · 석궁 (도끼 ×1.5, 속도 ÷1.3) ----------
LONG_INGOT = {'stone': 'minecraft:cobblestone', 'copper': 'minecraft:copper_ingot', 'iron': 'minecraft:iron_ingot',
              'gold': 'minecraft:gold_ingot', 'diamond': 'minecraft:diamond', 'netherite': 'minecraft:netherite_ingot'}
for mat, (d, s) in {'stone': (9, 0.8), 'copper': (9, 0.8), 'iron': (9, 0.9), 'gold': (7, 1.0), 'diamond': (9, 1.0), 'netherite': (10, 1.0)}.items():
    r = load_src(mat + '_greatsword')
    # 2026-12-01 : 장검 = 도끼 공격력 + 1, 공격속도 (도끼 ÷ 1.3) − 0.15, 사정거리 +2
    r['result']['components']['minecraft:attribute_modifiers'] = mods(d + 1, s / 1.3 - 0.15) + [
        {'type': 'minecraft:entity_interaction_range', 'id': 'auric:longsword_reach', 'amount': 2.0, 'operation': 'add_value', 'slot': 'mainhand'}]
    # 2026-11-20 : 이름 대검 → 장검, 칼 위 재료 = 블록 → 주괴 (돌은 주괴가 없어 조약돌 그대로)
    nm = r['result']['components'].get('minecraft:item_name')
    if isinstance(nm, dict):
        nm['text'] = nm['text'].replace('대검', '장검')
    r['key']['B'] = LONG_INGOT[mat]
    save(mat + '_greatsword', r)
for f in os.listdir(os.path.join(src, 'data', 'auric', 'recipe')):
    if f.split('_')[0] in ('stone', 'copper', 'iron', 'gold', 'diamond', 'netherite') and ('_bow' in f or '_crossbow' in f):
        shutil.copy(os.path.join(src, 'data', 'auric', 'recipe', f), R)

# ---------- 시리즈 ----------
# 키 : (이름 앞말, 주괴 아이템, 공격력 +, 낫 공격력, 내구도 배율, 색, 주괴 이름, 주괴 재료)
SER = {
    'star': ('별의', 'auric_ingot:star', 0, 4, 1.5, 'gray', '별 주괴', None),
    'resin': ('수지', 'auric_ingot:resin', 1, 5, 1.5, 'gold', '수지 주괴', 'minecraft:resin_brick'),
    'tear': ('눈물바랜', 'auric_ingot:tear', 1, 5, 1.5, 'white', '눈물바랜 주괴', 'minecraft:ghast_tear'),
    'frost': ('프로스트', 'auric_ingot:frost', 2, 5, 1.6, 'aqua', '프로스트 주괴', 'minecraft:blue_ice'),
    'prismarine': ('프리즈머린', 'auric_ingot:prismarine', 2, 5, 1.6, 'dark_aqua', '프리즈머린 주괴', 'minecraft:prismarine_crystals'),
    'jade': ('비취', 'auric_ingot:jade', 2, 5, 1.7, 'green', '비취 주괴', 'minecraft:emerald'),
    'magma': ('마그마', 'auric_ingot:magma', 2, 5, 1.7, 'red', '마그마 주괴', 'minecraft:magma_cream'),
    'cherry': ('체리 블라썸', 'auric_ingot:cherry', 3, 8, 1.8, 'light_purple', '체리 주괴', 'minecraft:cherry_sapling'),
    'berry': ('열매', 'auric_ingot:berry', 3, 8, 1.8, 'red', '열매 주괴', 'minecraft:sweet_berries'),
    'amethyst': ('자수정', 'auric_ingot:amethyst', 4, 7, 1.9, 'light_purple', '자수정 주괴', 'minecraft:amethyst_shard'),
    'echo': ('메아리', 'auric_ingot:echo', 4, 7, 1.9, 'dark_aqua', '메아리 주괴', 'minecraft:echo_shard'),
    # 2026-11-17 새 시리즈 6종 : 슬라임 · 꿀 (−2, 근접 공격속도 −0.40, 내구도 ×1.3) / 밀 · 당근 (−2, ×1.0) / 석영 · 청금석 (+1, ×1.6)
    'slime': ('슬라임', 'auric_ingot:slime', -2, 3, 1.3, 'green', '슬라임 주괴', 'minecraft:slime_block'),
    'honey': ('꿀', 'auric_ingot:honey', -2, 3, 1.3, 'gold', '꿀 주괴', 'minecraft:honey_block'),
    'wheat': ('밀', 'auric_ingot:wheat', -2, 3, 1.0, 'yellow', '밀 주괴', 'minecraft:wheat'),
    'carrot': ('당근', 'auric_ingot:carrot', -2, 3, 1.0, 'gold', '당근 주괴', 'minecraft:carrot'),
    'quartz': ('석영', 'auric_ingot:quartz', 1, 5, 1.6, 'white', '석영 주괴', 'minecraft:quartz_block'),
    'lapis': ('청금석', 'auric_ingot:lapis', 1, 5, 1.6, 'blue', '청금석 주괴', 'minecraft:lapis_block'),
    # 달 : 주괴는 운석 (주괴 8종) 을 화로에 10분 → 플러그인 레시피 (auric_recipes_to_plugin.py 가 추가)
    'moon': ('달의', 'auric_ingot:moon', 7, 8, 2.3, 'blue', '달의 주괴', None),
}
SPD = {'slime': -0.4, 'honey': -0.4}     # 근접 무기 공격속도 변화 (창은 바닐라 값을 그대로 둠)
SWORD_DMG = {'carrot': 8, 'wheat': 8, 'honey': 7, 'slime': 7}   # 검 공격 피해 따로 (2026-12-01, 예전 = 네더라이트 8 − 2 = 6)
INGOT_ID = {'amethyst': 'enchanted_amethyst_ingot', 'echo': 'echo_shard_ingot'}
KNAME = {'sword': '검', 'axe': '도끼', 'pickaxe': '곡괭이', 'shovel': '삽', 'hoe': '괭이', 'spear': '창', 'bow': '활',
         'crossbow': '석궁', 'greatsword': '장검', 'darksword': '어두운 검', 'lightsword': '빛의 검', 'helmet': '투구', 'chestplate': '흉갑', 'leggings': '레깅스', 'boots': '부츠'}
BASE = {'sword': 'netherite_sword', 'axe': 'netherite_axe', 'pickaxe': 'netherite_pickaxe', 'shovel': 'netherite_shovel',
        'hoe': 'netherite_hoe', 'spear': 'netherite_spear', 'bow': 'bow', 'crossbow': 'crossbow', 'greatsword': 'diamond_sword',
        'darksword': 'netherite_sword', 'lightsword': 'netherite_sword',
        'helmet': 'diamond_helmet', 'chestplate': 'diamond_chestplate', 'leggings': 'diamond_leggings', 'boots': 'diamond_boots'}
TOOLS = ['sword', 'axe', 'pickaxe', 'shovel', 'hoe', 'spear', 'bow', 'crossbow', 'greatsword']
ARMOR = ['helmet', 'chestplate', 'leggings', 'boots']
SLOT = {'helmet': 'head', 'chestplate': 'chest', 'leggings': 'legs', 'boots': 'feet'}
ARMOR_DUR = {'helmet': 407, 'chestplate': 592, 'leggings': 555, 'boots': 481}
NETH = {'sword': (8, 1.6), 'axe': (10, 1.0), 'pickaxe': (6, 1.2), 'shovel': (6.5, 1.0)}
WEAPON = {'sword', 'axe', 'greatsword', 'spear', 'bow', 'crossbow', 'hoe', 'darksword', 'lightsword'}
# 어두운 검 (밤 모양) · 빛의 검 (낮 모양) : 이 시리즈만, 대검 공격력 +2 · 같은 공격속도 (스킨 느낌)
DL = list(SER)                      # 2026-11-20 : 모든 시리즈
DL_NAME = {'star': '별', 'moon': '달', 'tear': '눈물', 'cherry': '체리'}   # 이름 앞말 (— 임의로 정한 값)
MINE = {'pickaxe', 'axe', 'shovel', 'hoe'}
ARROW = {'bow': (9, 17), 'crossbow': (9, 18)}
TPL = {k: load_src('amethyst_' + k) for k in TOOLS}       # 별 장비 모양 = 예전 자수정 레시피
ARMOR_PAT = {'helmet': ['III', 'I I'], 'chestplate': ['I I', 'III', 'III'], 'leggings': ['III', 'I I', 'I I'], 'boots': ['I I', 'I I']}

T = {  # 설명 : weapon / tool / both / armor
    'resin': {'both': ['초당 1스택 (최대 17)'],
              'weapon': ['대상 시야 75도 밖에서 때리면 스택당 피해 +10% (3스택 소모)'],
              'tool': ['채굴: 스택당 파괴 속도 +20% (블록마다 5스택 소모)'],
              'armor': ['내 시야 75도 안에서 맞으면 받는 피해 −착용 수 × 25% × 스택/17 (4스택 소모)', '2초간 안 맞으면 초당 1스택 (최대 17)']},
    'tear': {'both': ['초당 1스택 (최대 17)'],
             'weapon': ['대상 시야 75도 안에서 때리면 스택당 피해 +10% (3스택 소모)'],
             'tool': ['채굴: 스택당 파괴 속도 +20% (블록마다 5스택 소모)'],
             'armor': ['내 시야 75도 밖에서 맞으면 받는 피해 −착용 수 × 25% × 스택/17 (4스택 소모)', '2초간 안 맞으면 초당 1스택 (최대 17)']},
    'frost': {'both': ['초당 1스택 (최대 6)'],
              'weapon': ['3스택 이상이면 때릴 때 1.5초 속박 (3스택 소모)', '속박된 대상에게 피해 +스택 × 20%'],
              'tool': ['채굴: 블록을 캐기 시작하면 1스택 소모, 그 블록 파괴 속도 +200%'],
              'armor': ['3초마다 1토큰 (최대 6). 피해 · 속박을 무효 (토큰 5 − 착용 수 소모)']},
    'prismarine': {'weapon': ['때릴 때마다 1토큰. 3토큰이면 0.5초 뒤 그 3번 피해의 합만큼 추가 피해', '추가 피해 뒤 1초간 쌓이지 않음, 5초간 안 때리면 초기화'],
                   'tool': ['채굴: 물속에서 파괴 속도 +200%'],
                   'armor': ['산소 소모 −착용 수 × 25%', '(7 − 착용 수)번째 피해마다 무효 (10초간 안 맞으면 초기화)']},
    'jade': {'both': ['2.7초마다 1중첩 (최대 20)'],
             'weapon': ['추가 피해 = 공격력 × (75% + 대상이 잃은 체력 % × 중첩/10). 맞힐 때마다 10중첩 소모, 그 뒤 1초간 중첩 X'],
             'tool': ['채굴: 파괴 속도 +75% + 중첩/5 × (60 − 경도)/60 (블록마다 1중첩 소모, 1.5초 간격)'],
             'armor': ['받는 피해 −착용 수 × 15% × 내가 잃은 체력 비율']},
    'magma': {'both': ['2.7초마다 1중첩 (최대 20)'],
              'weapon': ['추가 피해 = 공격력 × (75% + 대상의 남은 체력 % × 중첩/10). 맞힐 때마다 10중첩 소모, 그 뒤 1초간 중첩 X'],
              'tool': ['채굴: 파괴 속도 +75% + 중첩/5 × 경도/60 (블록마다 1중첩 소모, 1.5초 간격)'],
              'armor': ['받는 피해 −착용 수 × 15% × 내 남은 체력 비율']},
    'cherry': {'weapon': ['직접 때린 대상에게 7초간 간섭. 피해를 줄 때 다른 간섭 대상 모두에게 그 피해의 25%', '간섭 대상을 직접 때리면 피해 +10%', '내가 간섭을 건 대상 1마리당 피해 +10%'],
               'armor': ['받은 피해의 착용 수 × 12% 반사']},
    'berry': {'both': ['들고 있으면 초당 1토큰 (최대 20). 때리거나 캘 때 모두 써서 토큰당 체력 0.5 회복'],
              'armor': ['(7 − 착용 수)초마다 1토큰 (최대 30). 체력이 덜 찼으면 2초마다 1토큰으로 체력 0.5 회복']},
    'amethyst': {'weapon': ['공격 쿨타임이 다 찼을 때 때리면 1스택 (최대 20), 스택당 피해 +11%'],
                 'tool': ['캘 때마다 1스택 (최대 20), 스택당 파괴 속도 +10%'],
                 'both': ['무기 · 도구 스택은 따로. 5초간 못 쌓으면 무기 초당 −2 · 도구 초당 −1'],
                 'armor': ['맞을 때마다 1토큰 (0.5초 간격, 최대 20). 받는 피해 −75% × 착용 수/4 × 토큰/20', '4초간 안 맞으면 0.25초마다 −1']},
    'echo': {'both': ['8초간 때리거나 캐지 않으면 바로 20스택. 때리거나 캐는 동안 초당 −5'],
             'weapon': ['스택당 피해 +10%'],
             'tool': ['스택당 파괴 속도 +10%'],
             'armor': ['6초간 안 맞으면 바로 20토큰. 받는 피해 −토큰 × 5% × 착용 수/4. 맞는 동안 초당 −4']},
    'star': {},
    'slime': {'both': ['들고 있으면 2초마다 1스택 (최대 9), 안 들고 있으면 초당 −2'],
              'weapon': ['공격 쿨타임이 다 찼을 때 때리면 대상을 스택 m 만큼 넉백'],
              'tool': ['채굴: 주변 3×3 의 같은 블록도 함께 캠 (1스택 소모)'],
              'armor': ['입고 있으면 2초마다 1스택 (최대 9), 벗으면 사라짐',
                        '나를 때린 대상을 스택 × 0.25 × 착용 수 m 넉백 (대상마다 2초에 한 번)',
                        '낙하 피해를 무효로 하고 떨어진 높이의 50% 로 튕겨 오름 (10초에 한 번)']},
    'honey': {'both': ['들고 있으면 2초마다 1스택 (최대 9), 안 들고 있으면 초당 −2'],
              'weapon': ['때린 플레이어의 공격속도 −스택 × 0.1 (1.5초)', '몹이면 스택 × 0.25초간 주는 피해 0 (스택 전부 소모)'],
              'tool': ['채굴: 캔 블록이 바로 인벤토리로'],
              'armor': ['입고 있으면 2초마다 1스택 (최대 9), 벗으면 사라짐',
                        '나를 때린 대상에게 무기와 같은 효과 (대상마다 3초에 한 번)',
                        '벽에 붙어 떨어지면 천천히 미끄러지고 낙하 거리가 다시 시작됨']},
    'wheat': {'both': ['들고 있으면 4초마다 1스택 (최대 9), 안 들고 있으면 초당 −1',
                       '때리거나 캘 때 1스택 소모 → 배고픔 반 칸 회복 (꽉 차면 포만감, 최대 10), 내구도 1 추가 소모'],
              'armor': ['4 × (5 − 착용 수)초마다 1스택 (최대 9), 벗으면 사라짐',
                        '맞으면 1스택 소모 → 배고픔 반 칸 회복 (꽉 차면 포만감, 최대 10), 갑옷 내구도 1 추가 소모']},
    'carrot': {'weapon': ['때릴 때 배고픔 반 칸 소모 → 피해 × (1 + 1.25 × 배고픔 비율)', '배고픔이 없으면 증가 없음'],
               'armor': ['받는 피해 −착용 수 × 13%', '내구도가 3배 빨리 닳음']},
    'quartz': {'both': ['들고 있으면 초당 1스택 (최대 20)'],
               'weapon': ['20스택이면 때릴 때 대상 최대 체력 10% 추가 피해 (스택 0으로)'],
               'armor': ['입고 있으면 초당 1스택 (최대 20), 벗으면 사라짐',
                         '20스택일 때 최대 체력 10% 이상의 피해를 착용 수 × 25% 확률로 막음 (스택 0으로)']},
    'lapis': {'both': ['들고 있으면 초당 1스택 (최대 20)'],
              'weapon': ['20스택이면 때릴 때 인챈트 효과 2배 (날카로움 · 강타 · 살충 · 발화 · 밀치기 · 약탈, 스택 0으로)'],
              'tool': ['채굴: 20스택이면 행운 2배 (스택 0으로)'],
              'armor': ['입고 있으면 초당 1스택 (최대 20), 벗으면 사라짐',
                        '20스택일 때 맞으면 보호 인챈트 효과 ×1.5 (착용 4개면 ×2) (스택 0으로)']},
    'moon': {'both': ['공중에 2초 이상 있으면 1초마다 1스택 (최대 25), 땅에 닿으면 0.5초마다 −1 (물 · 용암은 공중 아님)'],
             'weapon': ['스택당 피해 +9%, 때리면 1초 뒤 9스택 소모 (1초에 한 번)'],
             'armor': ['공중에 2초 이상 + 5초간 안 맞았으면 1초마다 1스택 (최대 25), 땅에서는 0.5초마다 −1',
                       '스택당 받는 피해 −착용 수 %, 맞으면 3스택 감소']},
}

recipes = []

# 별 주괴
save('star_ingot', {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': ['NNN', 'NSS', 'SS '],
                    'key': {'N': 'minecraft:netherite_ingot', 'S': 'minecraft:nether_star'},
                    'result': {'id': 'minecraft:structure_void', 'count': 2, 'components': {
                        'minecraft:item_model': 'auric:star_ingot',
                        'minecraft:item_name': {'text': '별 주괴', 'italic': False},
                        'minecraft:custom_data': {'auric_item': 'star_ingot'},
                        'minecraft:lore': [L('별에 버무린 금속. 모든 시리즈 주괴의 바탕이 된다.', 'gray')]}}})

# 시리즈 주괴 : 가운데 별 주괴 + 재료 4 + 다이아 4 (두 배치)
for s, (pre, base, plus, hoe, durx, color, iname, mat) in SER.items():
    if s == 'star' or mat is None:
        continue
    iid = INGOT_ID.get(s, s + '_ingot')
    res = {'id': 'minecraft:structure_void', 'count': 1, 'components': {'minecraft:item_model': 'auric:' + iid,
                                                  'minecraft:item_name': {'text': iname, 'italic': False},
                                                  'minecraft:custom_data': {'auric_item': iid}}}
    if base == 'minecraft:debug_stick':      # 디버그 막대는 원래 1개씩만 쌓이고 반짝임 → 64개 · 반짝임 끔
        res['components']['minecraft:max_stack_size'] = 64
        res['components']['minecraft:enchantment_glint_override'] = False
    for suffix, pat in (('', ['MDM', 'DSD', 'MDM']), ('_b', ['DMD', 'MSM', 'DMD'])):
        save(iid + suffix, {'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pat,
                            'key': {'M': mat, 'D': 'minecraft:diamond', 'S': SER['star'][1]}, 'result': res})


def components(s, k):
    pre, base, plus, hoe, durx, color, iname, mat = SER[s]
    name = '%s_%s' % (s, k)
    c = {'minecraft:item_model': 'auric:' + name,
         'minecraft:item_name': {'text': ('%s의 어두운 검' % DL_NAME.get(s, pre) if k == 'darksword' else
                                          '%s 빛의 검' % DL_NAME.get(s, pre) if k == 'lightsword' else
                                          '%s %s' % (pre, KNAME[k])), 'italic': False},
         'minecraft:custom_data': {'auric_item': name, 'auric_series': s}}
    if k in ARMOR:
        c['minecraft:max_damage'] = round(ARMOR_DUR[k] * durx)
        c['minecraft:equippable'] = {'slot': SLOT[k], 'asset_id': 'auric:' + s, 'equip_sound': 'minecraft:item.armor.equip_diamond'}
    else:
        c['minecraft:max_damage'] = round((384 if k == 'bow' else 465 if k == 'crossbow' else 2031) * durx)
        if k in NETH:
            d, sp = NETH[k]
            total = SWORD_DMG[s] if k == 'sword' and s in SWORD_DMG else d + plus
            c['minecraft:attribute_modifiers'] = mods(total, sp + SPD.get(s, 0))
        elif k == 'hoe':
            c['minecraft:attribute_modifiers'] = mods(hoe, 4.0 + SPD.get(s, 0))
        elif k == 'greatsword':
            # 2026-12-01 : 시리즈 대검 → 장검 = 도끼 공격력 + 3, 공격속도 (도끼 ÷ 1.3) − 0.25, 사정거리 +2
            #   (플러그인 resources/auric_recipes.json 에 직접 반영함)
            c['minecraft:attribute_modifiers'] = mods(10 + plus + 3, (1.0 + SPD.get(s, 0)) / 1.3 - 0.25) + [
                {'type': 'minecraft:entity_interaction_range', 'id': 'auric:longsword_reach', 'amount': 2.0, 'operation': 'add_value', 'slot': 'mainhand'}]
        elif k in ('darksword', 'lightsword'):
            c['minecraft:attribute_modifiers'] = mods((10 + plus) * 1.5 + 2, 1.0 / 1.3 + SPD.get(s, 0))
    lore = []
    if k in ('bow', 'crossbow'):
        lo, hi = ARROW[k]
        lore.append(L('화살 피해 %d~%d' % (lo + plus, hi + plus), 'dark_green'))
    if k == 'darksword':
        lore.append(L('끝나지 않는 별의 밤을 벼린 검.', 'dark_purple'))
    elif k == 'lightsword':
        lore.append(L('저물지 않는 태양의 낮을 벼린 검.', 'yellow'))
    elif s == 'star':
        lore.append(L('별에 버무린 %s이다. 빛바랜 %s들의 원형이다.' % (KNAME[k], '갑옷' if k in ARMOR else '무기'), 'gray'))
    tx = T[s]
    if k in ARMOR:
        lore += [L(t, color) for t in tx.get('armor', [])]
    else:
        lines = list(tx.get('both', []))
        if k in WEAPON:
            lines += tx.get('weapon', [])
        if k in MINE:
            lines += tx.get('tool', [])
        lore += [L(t, color) for t in lines]
        if s != 'star':
            lore.append(L('다른 시리즈의 무기 · 도구와 함께 가질 수 없음', 'dark_gray'))
    lore.append(L('수선 적용 불가', 'gray'))
    c['minecraft:lore'] = lore
    return c


for s in SER:
    for k in TOOLS + ARMOR:
        name = '%s_%s' % (s, k)
        res = {'id': 'minecraft:' + BASE[k], 'count': 1, 'components': components(s, k)}
        if s == 'star':
            if k in ARMOR:
                r = {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': ARMOR_PAT[k],
                     'key': {'I': SER['star'][1]}, 'result': res}
            else:
                r = json.loads(json.dumps(TPL[k]))
                r['key'] = {kk: (SER['star'][1] if v == 'minecraft:structure_block' else v) for kk, v in r['key'].items()}
                r['result'] = res
        else:
            # 가운데 = 같은 종류의 별 아이템 (플러그인이 진짜 별 아이템인지 확인), 2·4·6·8칸 = 시리즈 주괴
            r = {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': [' I ', 'ISI', ' I '],
                 'key': {'I': SER[s][1], 'S': 'minecraft:' + BASE[k]}, 'result': res}
        save(name, r)

# ---------- 어두운 검 · 빛의 검 ----------
# 별 : 가운데 별의 검 (플러그인이 진짜 별의 검인지 확인) + 별 주괴 2 · 8칸 = 어두운 검 / 4 · 6칸 = 빛의 검
# 다른 시리즈 : 가운데 별의 어두운 검 · 빛의 검 + 그 시리즈 주괴 2 · 4 · 6 · 8칸 → 시리즈 검과 모양 · 재료가 같아서
#   조합대 레시피는 하나 (시리즈 검) 만 두고, 플러그인이 가운데 아이템을 보고 결과를 어두운 검 · 빛의 검으로 바꿈 → 여기서는 give_only
for s in DL:
    for k, pat in (('darksword', ['I', 'S', 'I']), ('lightsword', ['ISI'])):
        name = '%s_%s' % (s, k)
        res = {'id': 'minecraft:' + BASE[k], 'count': 1, 'components': components(s, k)}
        if s == 'star':
            r = {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': pat,
                 'key': {'I': SER['star'][1], 'S': 'minecraft:' + BASE['sword']}, 'result': res}
        else:
            r = {'type': 'minecraft:crafting_shaped', 'category': 'equipment', 'pattern': [' I ', 'ISI', ' I '],
                 'key': {'I': SER[s][1], 'S': 'minecraft:' + BASE[k]}, 'result': res, 'auric_give_only': True}
        save(name, r)

# ---------- 화살 피해 (시리즈 배율은 플러그인이 맡으므로 series:"none") ----------
lines = []
for hand in ('mainhand', 'offhand'):
    for mat, (lo, hi) in {'stone': (6, 12), 'copper': (8, 12), 'iron': (9, 14), 'gold': (7, 13), 'diamond': (8, 16), 'netherite': (9, 17)}.items():
        lines.append((hand, mat + '_bow', lo, hi, 3000))
    for mat, (lo, hi) in {'stone': (6, 12), 'copper': (6, 12), 'iron': (7, 13), 'gold': (6, 12), 'diamond': (8, 15), 'netherite': (9, 18)}.items():
        lines.append((hand, mat + '_crossbow', lo, hi, 3150))
    for s in SER:
        for k, ref in (('bow', 3000), ('crossbow', 3150)):
            lo, hi = ARROW[k]
            lines.append((hand, '%s_%s' % (s, k), lo + SER[s][2], hi + SER[s][2], ref))
wf('bow/pick.mcfunction', '\n'.join(
    'execute if items entity @s weapon.%s *[minecraft:custom_data~{auric_item:"%s"}] run return run data modify storage auric:tmp bow set value {min:%d,max:%d,ref:%d,mul:1000,series:"none"}'
    % l for l in lines))

# ---------- 레시피 해금 : 네더라이트 해금 없앰 (2026-11-17). 찢어진 편지 (플러그인) 로 하나씩 랜덤 해금 ----------
recipes = sorted('auric:' + f[:-5] for f in os.listdir(R) if f.endswith('.json'))
print('recipes', len(recipes))
