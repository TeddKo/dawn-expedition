"""모든 스킬과 이펙트 데이터를 검사하고 요약한다: python3 tools/skills.py"""
import collections, json, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
FILES = {
    'keepers': 'keepers/keepers.json', 'pets': 'monsters/monsters.json', 'beasts': 'beasts/beasts.json',
    'bosses': 'bosses/bosses.json', 'parts': 'world/boss_skills.json', 'world': 'world/parts.json',
    'lands': 'world/lands.json',
}
SHAPES = ('slash thrust shot rain bolt burst beam wave quake vortex shield heal aura bind summon breath mark '
          'swarm').split()
TONES = 'forest crystal thunder wind flame light dark ice water blood steel gold'.split()
DETAILS = 'none sparks leaves shards feathers embers bubbles runes stars bones coins pages snow smoke notes'.split()
BEAST_LANDS = {'속삭이는 숲': '숲', '수정 협곡': '수정', '잿빛 화산': '불꽃', '가라앉은 왕도': '번개',
               '서리 성채': '바람', '밤의 성': None}
# 종류: (수, 스킬 수)
BOSSES = {'mid': (6, 3), 'land': (6, 4), 'dungeon': (3, 3), 'tower': (10, 2)}
MAX_SHARE = .15


def load():
    out = {}
    for key, path in FILES.items():
        with open(os.path.join(ROOT, 'assets', path), encoding='utf-8') as f:
            out[key] = json.load(f)
    return out


def foes(data):
    """보스마다 (이름, 스킬 목록)."""
    bosses = data['bosses']
    out = [(b['name'], b['skills']) for kind in BOSSES for b in bosses[kind]]
    out += [(g['name'], g['skills']) for g in bosses['belmor']['gates']]
    out += [(land[k]['name'], land[k]['skills']) for land in bosses['written'] for k in ('mid', 'boss')]
    return out


def skills(data):
    """(묶음, 주인, 스킬) 목록. 새 땅 재료는 따로."""
    out = []
    for job in data['keepers']['jobs']:
        out += [('원정대장', job['name'], s) for s in [job['skill']] + [p['skill'] for p in job['paths']]]
    out += [('환수', m['key'], s) for m in data['pets'] for s in m['skills']]
    out += [('마물', b['name'], s) for b in data['beasts'] for s in b['skills']]
    out += [('보스', name, s) for name, group in foes(data) for s in group]
    return out


def templates(data):
    return [t for group in data['parts']['templates'].values() for t in group]


def valid_fx(fx):
    keys = {'shape', 'tone', 'size', 'count', 'detail'}
    return (keys <= set(fx) <= keys | {'shake', 'flash'} and fx['shape'] in SHAPES and fx['tone'] in TONES
            and fx['detail'] in DETAILS and fx['size'] in (1, 2, 3, 4) and fx['count'] in range(1, 9)
            and all(fx.get(k, True) is True and (k not in fx or fx['size'] >= 3) for k in ('shake', 'flash')))


def twice(label, values):
    return [f'{label}: {v}' for v, n in collections.Counter(values).items() if n > 1]


def fixed_names(data):
    """스킬이 아닌 이름."""
    keepers, bosses = data['keepers'], data['bosses']
    out = [n for m in data['pets'] for n in m['names']]
    out += [b['name'] for b in data['beasts']]
    out += [n for n, _ in foes(data)]
    out += [land['name'] for land in data['lands']['lands']]
    out += list(BEAST_LANDS)
    out += [j['name'] for j in keepers['jobs']] + [p['name'] for j in keepers['jobs'] for p in j['paths']]
    out += [t['name'] for key in ('traits', 'natures') for t in keepers[key]]
    out.append(bosses['belmor']['name'])
    return out


def check_counts(data):
    out = []
    beasts, bosses = data['beasts'], data['bosses']
    if len(data['keepers']['jobs']) != 12:
        out.append('직업은 12개')
    if len(data['pets']) != 40 or any(len(m['skills']) != 3 for m in data['pets']):
        out.append('환수는 40계열, 단계 스킬 3개씩')
    if len(beasts) != 48:
        out.append('마물은 48종')
    out += twice('겹치는 마물 key', [b['key'] for b in beasts])
    for land, element in BEAST_LANDS.items():
        here = [b for b in beasts if b['land'] == land]
        if collections.Counter(b['grade'] for b in here) != {'일반': 6, '정예': 2}:
            out.append(f'{land}: 마물은 일반 6, 정예 2')
        if {b['role'] for b in here} != {'수호', '공격', '치유'}:
            out.append(f'{land}: 마물 역할이 고르지 않음')
        elements = collections.Counter(b['element'] for b in here)
        if (element and elements[element] != 5) or (not element and len(elements) != 5):
            out.append(f'{land}: 마물 속성 구성이 다름')
    for b in beasts:
        if len(set(b['aptitudes'])) != 2 or not set(b['aptitudes']) <= {'힘', '재주', '눈치', '매력', '인내'}:
            out.append(f'{b["name"]}: 마물 적성은 둘')
        if len(b['skills']) != (2 if b['grade'] == '정예' else 1):
            out.append(f'{b["name"]}: 마물 스킬은 일반 1, 정예 2')
    for kind, (count, per) in BOSSES.items():
        if len(bosses[kind]) != count or any(len(b['skills']) != per for b in bosses[kind]):
            out.append(f'{kind}: 보스 {count}, 스킬 {per}개씩')
    if [len(g['skills']) for g in bosses['belmor']['gates']] != [3, 3, 4]:
        out.append('벨모어 관문 스킬은 3, 3, 4개')
    written = {(x['name'], x['mid'], x['boss']) for x in data['lands']['lands']}
    if {(x['land'], x['mid']['name'], x['boss']['name']) for x in bosses['written']} != written:
        out.append('직접 쓴 땅의 보스가 lands.json과 다름')
    if any(len(x['mid']['skills']) != 2 or len(x['boss']['skills']) != 3 for x in bosses['written']):
        out.append('직접 쓴 땅 스킬은 중간보스 2, 보스 3개')
    for b in bosses['mid'] + bosses['land']:
        if sum(bool(s.get('telegraph')) for s in b['skills']) != 1:
            out.append(f'{b["name"]}: 큰 기술은 하나')
    for b in bosses['land']:
        phase = [s for s in b['skills'] if 'below' in s]
        if len(phase) != 1 or phase[0]['below'] != 50 or phase[0].get('telegraph'):
            out.append(f'{b["name"]}: 국면 기술은 하나')
        if sum(bool(s.get('borrowable')) for s in b['skills']) != 1:
            out.append(f'{b["name"]}: 지옥에서 빌려 갈 기술은 하나')
    return out


def check_numbers(owner, s):
    """적의 스킬 수치."""
    text, out = s['effect'], []
    for percent, times in re.findall(r'(\d+)% 피해(?:를 (\d+)번)?', text):
        if '때린' in text:
            continue  # 되돌려 주는 피해는 작아도 됨
        total = int(percent) * int(times or 1)
        if s.get('telegraph'):
            low, high = 200, 300
        elif '전체' in text or '모두' in text:
            low, high = 55, 110
        elif '하나' in text:
            low, high = 110, 280
        else:
            low, high = 55, 280
        if not low <= total <= high:
            out.append(f'{owner} {s["name"]}: 피해량 {total}%가 {low}~{high}% 밖')
    if s.get('telegraph') and ('전체' not in text or '% 피해' not in text):
        out.append(f'{owner} {s["name"]}: 큰 기술은 팀 전체 피해')
    if any(not 8 <= int(n) <= 20 for n in re.findall(r'보호막 (\d+)%', text)):
        out.append(f'{owner} {s["name"]}: 보호막은 8~20%')
    control = re.findall(r'([\d.]+)초 (?:동안 )?(?:멈|묶|재우|재움|얼|기절|가둠|잠)', text)
    if any(float(n) > 2 for n in control):
        out.append(f'{owner} {s["name"]}: 제어는 2초까지')
    return out


def check_parts(data):
    parts, out = data['parts'], []
    biomes = parts['biomes']
    if set(biomes) != {b['name'] for b in data['world']['biomes']}:
        out.append('새 땅 재료: 지형이 parts.json과 다름')
    out += twice('새 땅 재료: 겹치는 앞말', [w for b in biomes.values() for w in b['words']])
    for name, b in biomes.items():
        if b['tone'] not in TONES or len(b['words']) < 4:
            out.append(f'새 땅 재료: {name}의 색과 앞말')
    for kind, group in parts['templates'].items():
        shapes = [t['fx']['shape'] for t in group]
        if len(group) < 4 or len(set(shapes)) != len(shapes):
            out.append(f'새 땅 재료: {kind} 틀은 모양이 다른 4개 이상')
    every = [t['fx']['shape'] for t in templates(data)]
    out += twice('새 땅 재료: 겹치는 틀 모양', every)
    for t in templates(data):
        if not valid_fx({**t['fx'], 'tone': 'light'}):
            out.append(f'새 땅 재료: 잘못된 fx {t["noun"]}')
        out += check_numbers('새 땅 재료', {'name': t['noun'], **t})
    return out


def check(data):
    out = check_counts(data) + check_parts(data)
    found = skills(data)
    basics = [j['basic'] for j in data['keepers']['jobs']]
    out += [f'{owner} {s["name"]}: 잘못된 fx' for _, owner, s in found if not valid_fx(s['fx'])]
    out += [f'잘못된 기본 공격 fx: {fx}' for fx in basics if not valid_fx(fx) or fx['size'] != 1]
    if out:
        return out

    names = [s['name'] for _, _, s in found]
    generated = [f'{w} {t["noun"]}' for b in data['parts']['biomes'].values() for w in b['words']
                 for t in templates(data)]
    out += twice('겹치는 이름', names + generated + fixed_names(data))
    out += twice('겹치는 효과', [s['effect'] for _, _, s in found] + [t['effect'] for t in templates(data)])
    ends = collections.Counter(n.split()[-1] for n in names if ' ' in n)
    out += [f'같은 끝말이 너무 많음: {w} {n}개' for w, n in ends.items() if n > 4]
    out += [f'긴 이름: {n}' for n in names if len(n.split()) > 3 or max(map(len, n.split())) > 6]

    groups = {job['name']: [job['basic']] + [s['fx'] for s in [job['skill']] + [p['skill'] for p in job['paths']]]
              for job in data['keepers']['jobs']}
    for land in BEAST_LANDS:
        groups[land] = [s['fx'] for b in data['beasts'] if b['land'] == land for s in b['skills']]
    groups.update({name: [s['fx'] for s in group] for name, group in foes(data)})
    for name, group in groups.items():
        out += twice(f'{name}: 겹치는 모양과 색', [f'{fx["shape"]}/{fx["tone"]}' for fx in group])

    for m in data['pets']:
        first, second, third = (s['fx'] for s in m['skills'])
        if first == second or (first['shape'], first['count']) == (third['shape'], third['count']) or second == third:
            out.append(f'{m["key"]}: 단계마다 이펙트가 달라야 함')
        if [s['power'] for s in m['skills']] != [1.0, 1.15, 1.3]:
            out.append(f'{m["key"]}: 단계 위력은 1.0, 1.15, 1.3')

    out += [f'{owner} {s["name"]}: 보호막이 20%를 넘음' for _, owner, s in found
            if any(int(n) > 20 for n in re.findall(r'보호막 (\d+)%', s['effect']))]
    shapes = collections.Counter(s['fx']['shape'] for _, _, s in found)
    out += [f'{s}: 5번보다 적게 씀' for s in SHAPES if shapes[s] < 5]
    out += [f'{s}: 전체의 15%를 넘음' for s, n in shapes.items() if n > len(found) * MAX_SHARE]
    for b in data['beasts']:
        for s in b['skills']:
            out += check_numbers(b['name'], s)
    for name, group in foes(data):
        for s in group:
            out += check_numbers(name, s)
    return out


def main():
    data = load()
    errors = check(data)
    if errors:
        print('\n'.join(errors))
        return 1
    found = skills(data)
    print('| 묶음 | 스킬 |\n|---|---|')
    for group, n in collections.Counter(g for g, _, _ in found).items():
        print(f'| {group} | {n} |')
    print(f'| 합계 | {len(found)} |')
    print(f'기본 공격 {len(data["keepers"]["jobs"])}, 새 땅 스킬 틀 {len(templates(data))}\n')
    print('| 모양 | 수 |\n|---|---|')
    for shape, n in collections.Counter(s['fx']['shape'] for _, _, s in found).most_common():
        print(f'| {shape} | {n} |')
    return 0


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    sys.exit(main())
