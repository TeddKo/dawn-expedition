"""직접 쓴 땅을 검사하고 연결 나무를 보여준다: python3 tools/world.py [lands.json]"""
import collections, json, os, sys

from i18n import LANGS, texts

TOOL = os.path.abspath(__file__)
DATA = os.path.join(os.path.dirname(os.path.dirname(TOOL)), 'assets', 'world')
LANDS = os.path.join(DATA, 'lands.json')
PARTS = os.path.join(DATA, 'parts.json')
MIN_DEPTH = 3


def load(path):
    with open(path, encoding='utf-8') as f:
        return json.load(f)


def links(rumors):
    return [r['land'] for r in rumors if r.get('land')]


def check(data, parts):
    lands = data['lands']
    by_id = {land['id']: land for land in lands}
    biomes = {b['name'] for b in parts['biomes']}
    out = []

    def twice(label, values):
        out.extend(f'{label}: {v}' for v, n in collections.Counter(values).items() if n > 1)

    twice('겹치는 id', [land['id'] for land in lands])
    twice('겹치는 이름', [land['name'] for land in lands])
    twice('겹치는 이름', [land[key] for land in lands for key in ('boss', 'mid')])
    groups = [('start', data['start'])] + [(land['id'], land['rumors']) for land in lands]
    targets = [t for _, rumors in groups for t in links(rumors)]
    twice('두 번 연결한 땅', targets)
    for owner, rumors in groups:
        out.extend(f'{owner}: 없는 땅 {t}' for t in links(rumors) if t not in by_id)
        out.extend(f'{owner}: 알 수 없는 조건 {r["trigger"]["kind"]}' for r in rumors
                   if r['trigger']['kind'] not in parts['hints'])
    start = data['start']
    if not start:
        out.append('start: 소문이 없음')
    out.extend(f'start: 땅이 없는 시작 소문: {r["hint"]}' for r in start if not r.get('land'))
    out.extend(f'start: 시작 소문에는 {kind}를 쓸 수 없음' for kind in ('LandCleared', 'BossRematches')
               if any(r['trigger']['kind'] == kind for r in start))
    out.extend(f'{name}: 가리키는 소문이 없음' for name in by_id if name not in targets)
    for land in lands:
        name = land['id']
        if not 2 <= len(land['rumors']) <= 3:
            out.append(f'{name}: 소문은 2~3개')
        out.extend(f'{t}: 부모 땅과 같은 지형' for t in links(land['rumors'])
                   if t in by_id and by_id[t]['biome'] == land['biome'])
        if len(land['story']) != 3:
            out.append(f'{name}: 이야기는 3개')
        if [r['trigger']['kind'] for r in land['rumors']].count('LandCleared') != 1:
            out.append(f'{name}: LandCleared 소문은 정확히 하나')
        if land['biome'] not in biomes:
            out.append(f'{name}: 알 수 없는 지형 {land["biome"]}')
        if land['faction'] not in parts['factions']:
            out.append(f'{name}: 알 수 없는 세력 {land["faction"]}')

    def cycle(name, path):
        if name in path:
            return True
        return name in by_id and any(cycle(t, path | {name}) for t in links(by_id[name]['rumors']))

    out.extend(f'{name}: 순환 연결' for name in by_id if cycle(name, set()))
    return out


def check_names(data, parts, words):
    """번역한 조합 이름과 직접 쓴 이름이 그 언어 안에서 겹치지 않는지."""
    lands = [f'gen.adjective.{a}' for a in range(len(parts['adjectives']))]
    places = [f'gen.place.{b}.{p}' for b, biome in enumerate(parts['biomes']) for p in range(len(biome['places']))]
    titles = [f'gen.title.{i}' for i in range(len(parts['titles']))]
    people = [f'gen.person.{i}' for i in range(len(parts['names']))]
    missing = [k for k in lands + places + titles + people if k not in words]
    if missing:
        return [f'빠진 번역: {k}' for k in missing]
    names = [words[f'land.{land["id"]}.name'] for land in data['lands']]
    names += [words['gen.format.land'].format(adjective=words[a], place=words[p]) for a in lands for p in places]
    bosses = [words[f'land.{land["id"]}.{key}'] for land in data['lands'] for key in ('boss', 'mid')]
    bosses += [words['gen.format.boss'].format(title=words[t], name=words[n]) for t in titles for n in people]
    return [f'겹치는 이름: {v}' for group in (names, bosses)
            for v, n in collections.Counter(group).items() if n > 1]


def depth(data):
    """시작에서 직접 쓴 땅만 따라간 가장 얕은 길이."""
    by_id = {land['id']: land for land in data['lands']}

    def shallow(name):
        return 1 + min((shallow(t) for t in links(by_id[name]['rumors'])), default=0)

    return min((shallow(t) for t in links(data['start'])), default=0)


def tree(data):
    by_id = {land['id']: land for land in data['lands']}

    def walk(name, level):
        yield f'{"  " * level}- {by_id[name]["name"]} ({name})'
        for target in links(by_id[name]['rumors']):
            yield from walk(target, level + 1)

    return [line for target in links(data['start']) for line in walk(target, 0)]


def main(path=LANDS):
    data = load(path)
    parts = load(PARTS)
    errors = check(data, parts)
    if not errors:
        errors = [f'{lang}: {e}' for lang in LANGS for e in check_names(data, parts, texts(lang))]
    if errors:
        print('\n'.join(errors))
        return 1
    print('\n'.join(tree(data)))
    print('\n땅이 없는 소문')
    for land in data['lands']:
        for r in land['rumors']:
            if not r.get('land'):
                print(f'- {land["id"]}: {r["hint"]} ({r["trigger"]["kind"]})')
    shallowest = depth(data)
    print(f'\n가장 얕은 길이: {shallowest}단계')
    if shallowest < MIN_DEPTH:
        print('새 땅을 쓸 때')
    return 0


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    sys.exit(main(*sys.argv[1:]))
