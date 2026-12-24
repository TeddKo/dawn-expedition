"""도감의 번역 데이터를 원문과 맞춰 본다: python3 tools/i18n.py [ko|en|ja --dump]

원문은 assets의 데이터와 assets/i18n/ko.json(도감 화면 문구)이다. 번역은 assets/i18n/{en,ja}.json에 있고
`names`의 이름은 `text`에서 {@이름}으로 쓴다. 그래서 이름은 언어마다 한 곳만 고치면 된다.
shortcut: id가 없는 항목은 목록 순번이 키다. 목록 중간에 끼워 넣으면 뒤의 번역이 밀리니 끝에 더할 것.
"""
import collections, json, os, re, sys

ASSETS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), 'assets')
LANGS = ('en', 'ja')
SLOT = re.compile(r'[{]([^{}]*)[}]')
NUMBER = re.compile(r'[+-]?[0-9]+(?:[.][0-9]+)?%?')
HANGUL = re.compile('[ㄱ-ㆎ가-힣]')


def load(path):
    with open(os.path.join(ASSETS, path), encoding='utf-8') as f:
        return json.load(f)


def source():
    """키: (한국어 원문, 이름이 겹치면 안 되는 묶음 또는 None)."""
    out = {}

    def add(key, text, group=None):
        assert out.get(key, (text,))[0] == text, f'한 키에 원문 둘: {key}'
        out[key] = (text, group)

    def term(kind, ko):
        add(f'term.{kind}.{ko}', ko, kind)

    def skills(prefix, items):
        for i, s in enumerate(items, 1):
            add(f'{prefix}.s{i}.name', s['name'], 'skill')
            add(f'{prefix}.s{i}.effect', s['effect'])

    def boss(prefix, b, group='boss'):
        add(f'{prefix}.name', b['name'], group)
        skills(prefix, b['skills'])

    for m in load('monsters/monsters.json'):
        p = f"pet.{m['key']}"
        for i, name in enumerate(m['names'], 1):
            add(f'{p}.name{i}', name, 'monster')
        add(f'{p}.motif', m['motif'])
        add(f'{p}.desc', m['desc'])
        skills(p, m['skills'])
        for kind in ('element', 'role', 'rarity'):
            term(kind, m[kind])

    for b in load('beasts/beasts.json'):
        p = f"beast.{b['key']}"
        add(f'{p}.name', b['name'], 'monster')
        add(f'{p}.motif', b['motif'])
        add(f'{p}.desc', b['desc'])
        skills(p, b['skills'])
        term('region', b['land'])
        for kind in ('element', 'role', 'grade'):
            term(kind, b[kind])
        for a in b['aptitudes']:
            term('aptitude', a)

    keepers = load('keepers/keepers.json')
    for j in keepers['jobs']:
        p = f"job.{j['key']}"
        add(f'{p}.name', j['name'], 'job')
        term('role', j['role'])
        for field in ('intro', 'effect'):
            add(f'{p}.{field}', j[field])
        skills(p, [j['skill']])
        for b, path in zip('ab', j['paths']):
            add(f'{p}.{b}.title', path['title'], 'jobtitle')
            add(f'{p}.{b}.name', path['name'], 'job')
            add(f'{p}.{b}.intro', path['intro'])
            add(f'{p}.{b}.passive', path['passive'])
            skills(f'{p}.{b}', [path['skill']])
    for kind, key in (('trait', 'traits'), ('nature', 'natures')):
        for i, t in enumerate(keepers[key]):
            add(f'{kind}.{i}.name', t['name'], kind)
            add(f'{kind}.{i}.effect', t['effect'])

    lands = load('world/lands.json')
    bosses = load('bosses/bosses.json')
    for kind in ('mid', 'land', 'dungeon', 'tower'):
        for i, b in enumerate(bosses[kind]):
            boss(f'boss.{kind}.{i}', b)
            if 'land' in b:
                term('region', b['land'])
            if 'trial' in b:
                add(f'boss.{kind}.{i}.trial', b['trial'])
    add('boss.belmor.name', bosses['belmor']['name'], 'boss')
    for i, gate in enumerate(bosses['belmor']['gates']):
        boss(f'boss.gate.{i}', gate, 'gate')

    by_name = {land['name']: land for land in lands['lands']}
    for land in lands['lands']:
        p = f"land.{land['id']}"
        add(f'{p}.name', land['name'], 'land')
        add(f'{p}.mid', land['mid'], 'boss')
        add(f'{p}.boss', land['boss'], 'boss')
        term('biome', land['biome'])
        term('faction', land['faction'])
        for i, text in enumerate(land['story']):
            add(f'{p}.story{i}', text)
        for i, r in enumerate(land['rumors']):
            add(f'{p}.rumor{i}', r['hint'])
    for r in lands['start']:
        add(f"start.{r['land']}", r['hint'])
    for w in bosses['written']:
        land = by_name[w['land']]
        for k in ('mid', 'boss'):     # 이름은 lands.json의 것을 써서 한 곳에서 고친다
            assert w[k]['name'] == land[k], f"보스 이름이 땅 데이터와 다르다: {w[k]['name']}"
            skills(f"land.{land['id']}.{k}", w[k]['skills'])

    economy = load('economy/economy.json')
    for i, f in enumerate(economy['features']):
        add(f'feature.{i}', f['name'], 'feature')
    for key, sink in economy['sinks'].items():
        add(f'sink.{key}', sink['name'], 'sink')
    for i, job in enumerate(economy['jobs']['list']):
        add(f'work.{i}', job['name'], 'work')
        term('aptitude', job['aptitude'])
        for when, _ in job['when']:
            for key, kind in (('news', 'news'), ('weather', 'weather'), ('times', 'time')):
                value = when.get(key, [])
                for v in [value] if isinstance(value, str) else value:
                    term(kind, v)
    for i, item in enumerate(economy['items']):
        add(f'item.{i}', item['name'], 'item')

    parts = load('world/parts.json')
    words = load('world/boss_skills.json')
    for i, biome in enumerate(parts['biomes']):
        term('biome', biome['name'])
        for n, place in enumerate(biome['places']):
            add(f'gen.place.{i}.{n}', place, 'place')
        for n, word in enumerate(words['biomes'][biome['name']]['words']):
            add(f'gen.word.{i}.{n}', word, 'word')
    for kind, key in (('adjective', 'adjectives'), ('title', 'titles'), ('person', 'names')):
        for i, value in enumerate(parts[key]):
            add(f'gen.{kind}.{i}', value, kind)
    for faction in parts['factions']:
        term('faction', faction)
    for i, event in enumerate(parts['events']):
        add(f'gen.event.{i}.name', event['key'], 'event')
        add(f'gen.event.{i}.begin', event['begin'])
        add(f'gen.event.{i}.end', event['end'])
    for i, text in enumerate(parts['echoes']):
        add(f'gen.echo.{i}', text)
    for kind, group in parts['hints'].items():
        for i, text in enumerate(group):
            add(f'gen.hint.{kind}.{i}', text)
    for kind, group in words['templates'].items():
        for i, t in enumerate(group):
            add(f'gen.skill.{kind}.{i}.noun', t['noun'], 'noun')
            add(f'gen.skill.{kind}.{i}.effect', t['effect'])

    for key, text in load('i18n/ko.json').items():
        add(key, text)
    return out


def expand(text, names):
    """{@이름}을 그 언어의 이름으로 바꾼다. 없는 이름은 그대로 남는다."""
    def one(m):
        ref = m[1][1:]
        return expand(names[ref], names) if m[1].startswith('@') and ref in names else m[0]
    return SLOT.sub(one, text)


def texts(lang):
    """키: 그 언어의 글."""
    if lang == 'ko':
        return {key: ko for key, (ko, _) in source().items()}
    data = load(f'i18n/{lang}.json')
    return {key: expand(text, data['names']) for key, text in data['text'].items()}


def slots(text):
    """자리표. 한국어 조사 {이/가}는 번역에 없다."""
    return collections.Counter(s for s in SLOT.findall(text) if '/' not in s)


def check(src, data):
    names, raw = data['names'], data['text']
    out = [f'빠진 키: {k}' for k in src if k not in raw]
    out += [f'쓰지 않는 키: {k}' for k in raw if k not in src]
    used = {s[1:] for t in [*raw.values(), *names.values()] for s in SLOT.findall(t) if s.startswith('@')}
    out += [f'쓰지 않는 이름: {n}' for n in names if n not in used]
    out += [f'빈 글: {k}' for k, t in [*raw.items(), *names.items()] if not t.strip()]
    seen = collections.defaultdict(list)
    for key, (ko, group) in src.items():
        if key not in raw:
            continue
        text = expand(raw[key], names)
        if slots(text) != slots(ko):
            out.append(f'자리표가 다름: {key}')
        if collections.Counter(NUMBER.findall(text)) != collections.Counter(NUMBER.findall(ko)):
            out.append(f'숫자가 다름: {key}')
        if HANGUL.search(SLOT.sub('', text)):
            out.append(f'한글이 남음: {key}')
        if group:
            seen[group, text.strip().casefold()].append(key)
    out += [f'겹치는 이름: {", ".join(keys)}' for keys in seen.values() if len(keys) > 1]
    return out


def main(args):
    src = source()
    if args[1:] == ['--dump']:
        text = texts(args[0])
        print('\n'.join(f'{k}\t{text[k]}' for k in src))
        return 0
    errors = [f'{lang}: {e}' for lang in LANGS for e in check(src, load(f'i18n/{lang}.json'))]
    print('\n'.join(errors) or f'번역 {len(src)}개씩 {", ".join(LANGS)}: 문제 없음')
    return 1 if errors else 0


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    sys.exit(main(sys.argv[1:]))
