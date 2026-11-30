"""
Auric 시리즈 레시피를 데이터팩에서 플러그인으로 옮기기 (Claude, 2026-11-17)
사용법 : python -I auric_recipes_to_plugin.py <데이터팩 폴더 (dp_v8.py 결과)> <플러그인 resources/auric_recipes.json>

왜 : 데이터팩 레시피는 재료를 아이템 종류로만 봐서, 주괴마다 남이 안 쓰는 기본 블록을 바탕으로 쓰고 리소스팩으로 그 블록 그림을 덮어야 했음
     (→ 진짜 강화된 심층암 · 방벽 등이 주괴처럼 보임). 플러그인 레시피는 RecipeChoice.ExactChoice 로 "정확히 그 주괴" 만 받을 수 있음.
하는 일 :
  - 바닐라 재료 대검 · 활 · 석궁 (stone/copper/iron/gold/diamond/netherite_*) 을 뺀 auric 레시피를 전부 읽어 JSON 으로 저장하고 데이터팩에서 지움
  - 아이템은 "id[컴포넌트=SNBT,…]" 문자열 (플러그인이 ItemFactory.createItemStack 으로 만듦)
  - 재료가 'auric_ingot:<시리즈>' 자리표시면 exact (그 주괴 아이템 문자열), 아니면 material (아이템 id)
  - 주괴는 전부 구조물 공허 (structure_void) 바탕, 구분은 custom_data · item_model
  - 운석 (서로 다른 시리즈 주괴 8종 → 플러그인이 "서로 다름" 확인) · 달의 주괴 (운석을 화로에 10분) 추가
"""
import json
import os
import re
import sys

dp, out = sys.argv[1:]
R = os.path.join(dp, 'data', 'auric', 'recipe')
VANILLA = ('stone_', 'copper_', 'iron_', 'gold_', 'diamond_', 'netherite_')


def snbt(v):
    if isinstance(v, bool):
        return 'true' if v else 'false'
    if isinstance(v, int):
        return str(v)
    if isinstance(v, float):
        return repr(v) + 'd'
    if isinstance(v, str):
        return '"' + v.replace('\\', '\\\\').replace('"', '\\"') + '"'
    if isinstance(v, list):
        return '[' + ','.join(snbt(x) for x in v) + ']'
    if isinstance(v, dict):
        parts = []
        for k, x in v.items():
            key = k if re.fullmatch(r'[A-Za-z0-9_\-.+]+', k) else snbt(k)
            parts.append('%s:%s' % (key, snbt(x)))
        return '{' + ','.join(parts) + '}'
    raise TypeError(v)


def item_string(res):
    comps = res.get('components', {})
    s = res['id']
    if comps:
        s += '[' + ','.join('%s=%s' % (k, snbt(v)) for k, v in comps.items()) + ']'
    return s


files = sorted(f for f in os.listdir(R) if f.endswith('.json') and not f.startswith(VANILLA))
data = {f[:-5]: json.load(open(os.path.join(R, f), encoding='utf-8')) for f in files}

# 'auric_ingot:<시리즈>' → 주괴 아이템 문자열 (별 주괴 포함)
SER_OF = {'enchanted_amethyst_ingot': 'amethyst', 'echo_shard_ingot': 'echo'}
ingot = {}
for name, r in data.items():
    res = r['result']
    iid = res.get('components', {}).get('minecraft:custom_data', {}).get('auric_item', '')
    if iid.endswith('_ingot'):
        ingot['auric_ingot:' + SER_OF.get(iid, iid[:-6])] = item_string({'id': res['id'], 'components': res['components']})

# 운석 · 달의 주괴 (조합대 레시피가 아니라 여기서 만듦)
L = lambda t, c: {'text': t, 'italic': False, 'color': c}
METEOR = item_string({'id': 'minecraft:structure_void', 'components': {
    'minecraft:item_model': 'auric:meteor', 'minecraft:item_name': {'text': '운석', 'italic': False},
    'minecraft:custom_data': {'auric_item': 'meteor'},
    'minecraft:lore': [L('여덟 갈래의 힘이 뭉쳐 떨어진 돌. 화로에서 오래 달구면 무언가가 드러난다.', 'gray')]}})
ingot['auric_ingot:moon'] = item_string({'id': 'minecraft:structure_void', 'components': {
    'minecraft:item_model': 'auric:moon_ingot', 'minecraft:item_name': {'text': '달의 주괴', 'italic': False},
    'minecraft:custom_data': {'auric_item': 'moon_ingot'},
    'minecraft:lore': [L('운석 속에 잠들어 있던 밤의 금속.', 'gray')]}})


def choice(item_id):
    if item_id in ingot:
        return {'exact': ingot[item_id]}
    assert not item_id.startswith('auric_ingot:'), item_id
    return {'material': item_id}


recipes = []
for name, r in data.items():
    res = r['result']
    entry = {'key': name, 'category': r.get('category', 'misc'), 'count': res.get('count', 1),
             'result': item_string({'id': res['id'], 'components': res.get('components', {})})}
    if r.get('auric_give_only'):            # 조합대 레시피 없이 아이템만 (예 : 시리즈 어두운 검 — 플러그인이 시리즈 검 결과를 바꿈)
        recipes.append({'key': name, 'give_only': True, 'result': entry['result']})
        os.remove(os.path.join(R, name + '.json'))
        continue
    if r['type'] == 'minecraft:crafting_shaped':
        w = max(len(row) for row in r['pattern'])
        entry['shape'] = [row.ljust(w) for row in r['pattern']]
        entry['ingredients'] = {c: choice(i) for c, i in r['key'].items()}
    else:
        entry['shapeless'] = [choice(i) for i in r['ingredients']]
    recipes.append(entry)
    os.remove(os.path.join(R, name + '.json'))

SERIES_INGOTS = [v for k, v in ingot.items() if k not in ('auric_ingot:star', 'auric_ingot:moon')]
recipes.append({'key': 'meteor', 'category': 'misc', 'count': 1, 'result': METEOR,
                'shape': ['III', 'I I', 'III'], 'ingredients': {'I': {'exact_any': SERIES_INGOTS}},
                'distinct': True})
recipes.append({'key': 'moon_ingot', 'category': 'misc', 'count': 1, 'result': ingot['auric_ingot:moon'],
                'furnace': {'input': METEOR, 'cook_ticks': 12000, 'xp': 10.0}})

# 레시피 없이 명령어 (/wepon-give) 로만 주는 아이템 : 세계밖에서 떨어진 찢어진 편지 (1개씩, 우클릭 → 제작법 하나 랜덤 해금)
recipes.append({'key': 'torn_letter', 'give_only': True, 'result': item_string({'id': 'minecraft:structure_void', 'components': {
    'minecraft:item_model': 'auric:torn_letter',
    'minecraft:item_name': {'text': '세계밖에서 떨어진 찢어진 편지', 'italic': False},
    'minecraft:custom_data': {'auric_item': 'torn_letter'},
    'minecraft:max_stack_size': 1,
    'minecraft:lore': [L('우클릭하면 잊혀진 제작법 하나가 떠오른다.', 'gray')]}})})

os.makedirs(os.path.dirname(out), exist_ok=True)
json.dump({'recipes': recipes}, open(out, 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('moved', len(recipes), 'recipes, ingots', len(ingot), '-> left in datapack:', len(os.listdir(R)))
