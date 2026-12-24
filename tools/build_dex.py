"""데이터(JSON)와 그림 코드로 앱 그림과 도감을 만든다: python3 tools/build_dex.py"""
import collections, json, os
from beasts_art import B as BEASTS
from boss_art import A as BOSSES
from designs import D
from item_art import items
from i18n import texts
from keepers import JOBS, draw
from pixel import Canvas, png, rgb
from scenes import H as SCENE_H, W as SCENE_W, WIDE_H, WIDE_W, fronts, scenes, wide_fronts, wide_scenes

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CARD = {'숲': 'dcebc8', '수정': 'e4daf5', '번개': 'faf0b8', '바람': 'd3f0ee', '불꽃': 'f8dfc6'}
BEATS = {'숲': '수정', '수정': '번개', '번개': '바람', '바람': '불꽃', '불꽃': '숲'}
SCALE = (.62, .82, 1.0)
DELAYS = (520, 420, 520, 130)


def idle(drawing, k=1, *args):
    """대기 4프레임."""
    c = Canvas(k)
    drawing(c, *args)
    return [c.raster(), c.raster(drop=1), c.raster(), c.raster(blink=True)]


def frames(key, s):
    return idle(D[key], SCALE[s], s)


def card(pix, col):
    bg = rgb(col)
    out = {(x, y): bg for x in range(36) for y in range(36) if min(x, 35 - x) + min(y, 35 - y) > 2}
    out.update({(x + 2, y + 2): p for (x, y), p in pix.items()})
    return out


PAGES = ('pets', 'heroes', 'monsters', 'bosses', 'lands')
LANG_NAMES = {'ko': '한국어', 'en': 'English', 'ja': '日本語'}


def read(path):
    with open(f'{ROOT}/assets/{path}', encoding='utf-8') as fh:
        return json.load(fh)


def table(head, rows):
    return ['| ' + ' | '.join(head) + ' |', '|' + '---|' * len(head)] + ['| ' + ' | '.join(map(str, r)) + ' |' for r in rows]


def skill_list(t, prefix, count):
    return '<br>'.join(f"**{t[f'{prefix}.s{i}.name']}**: {t[f'{prefix}.s{i}.effect']}" for i in range(1, count + 1))


def pets_page(t, mons):
    term = lambda kind, ko: t[f'term.{kind}.{ko}']
    out = [f"![{t['ui.pets.banner'].format(n=len(mons))}](../img/banner.png)", '',
           t['ui.pets.intro'].format(lines=len(mons), total=len(mons) * 3), '']
    rows = []
    for el in CARD:
        n = collections.Counter(m['rarity'] for m in mons if m['element'] == el)
        name = term('element', el)
        rows.append([f"[{name}](#{name.lower().replace(' ', '-')})", term('element', BEATS[el]), sum(n.values()),
                     n['일반'], n['희귀'], n['전설']])
    out += table([t['ui.col.element'], t['ui.col.beats'], t['ui.col.lines']]
                 + [term('rarity', r) for r in ('일반', '희귀', '전설')], rows)
    legends = [m for m in mons if m['rarity'] == '전설']
    out += ['', f"## {t['ui.pets.legends']}", '', t['ui.pets.legendsIntro'].format(n=len(legends)), '']
    for m in legends:
        p = f"pet.{m['key']}"
        out.append(f"- **{t[p + '.name3']}** ({term('element', m['element'])}): {t[p + '.desc']}")
    for el in CARD:
        rows = []
        for m in (m for m in mons if m['element'] == el):
            p = f"pet.{m['key']}"
            cells = [f'<img src="../img/{m["key"]}-{s}.png" width="108" alt="{t[f"{p}.name{s}"]}"><br>**{t[f"{p}.name{s}"]}**'
                     for s in (1, 2, 3)]
            about = (f"{t[f'{p}.motif']}<br>{term('role', m['role'])} · {term('rarity', m['rarity'])}<br>"
                     f"{skill_list(t, p, 1)}<br><br>{t[f'{p}.desc']}")
            rows.append([f"{m['no']:03d}", *cells, about])
        out += ['', f"## {term('element', el)}", '']
        out += table([t['ui.col.number'], t['ui.col.first'], 'Lv.10', 'Lv.30', t['ui.col.about']], rows)
    return out


def heroes_page(t, data):
    def pic(key, tag, alt):
        return f'<img src="../img/keeper-{key}-{tag}.png" width="96" alt="{alt}">'

    def skill(p, cooldown):
        return t['ui.skill'].format(name=t[f'{p}.s1.name'], cooldown=cooldown, effect=t[f'{p}.s1.effect'])

    def row(name, key, tag, about):
        return [f'**{name}**'] + [pic(key, g + tag, f"{name} {t['ui.col.' + word]}")
                                  for g, word in (('f', 'female'), ('m', 'male'))] + [about]

    n = len(data['jobs'])
    out = [f"![{t['ui.heroes.banner']}](../img/keepers.png)", '',
           t['ui.heroes.intro'].format(jobs=n, paths=n * 2, pics=n * 10), '']
    out += table([t['ui.col.level'], t['ui.col.unlock']], [[lv, t[f'ui.level.{lv}']] for lv in (1, 5, 15, 20, 30)])
    out += ['', f"## {t['ui.heroes.classes']}"]
    for j in data['jobs']:
        p, key = f"job.{j['key']}", j['key']
        name = t[f'{p}.name']
        role = t['term.role.' + j['role']]
        out += ['', f'### {name}', '', f"{role} · {t[f'{p}.intro']} · {t[f'{p}.effect']}", '']
        rows = [row(name, key, '1', skill(p, j['skill']['cooldown']))]
        for b, path in zip('ab', j['paths']):
            q = f'{p}.{b}'
            woke = t['ui.heroes.woke'].format(title=t[f'{q}.title'], name=t[f'{q}.name'])
            about = (f"{t[f'{q}.intro']}<br>{skill(q, path['skill']['cooldown'])}<br>"
                     + t['ui.heroes.passive'].format(effect=t[f'{q}.passive']))
            rows.append(row(t[f'{q}.name'], key, '2' + b, about))
            rows.append(row(woke, key, '3' + b, t['ui.heroes.awaken']))
        out += table(['', t['ui.col.female'], t['ui.col.male'], t['ui.col.skills']], rows)
    for title, kind, key in (('ui.heroes.traits', 'trait', 'traits'), ('ui.heroes.natures', 'nature', 'natures')):
        out += ['', f'## {t[title].format(n=len(data[key]))}', '']
        out += table([t['ui.col.name'], t['ui.col.effect']],
                     [[t[f'{kind}.{i}.name'], t[f'{kind}.{i}.effect']] for i in range(len(data[key]))])
    return out


def monsters_page(t, beasts):
    term = lambda kind, ko: t[f'term.{kind}.{ko}']
    out = [t['ui.monsters.intro'].format(n=len(beasts))]
    for region in dict.fromkeys(b['land'] for b in beasts):
        rows = []
        for b in (b for b in beasts if b['land'] == region):
            p = f"beast.{b['key']}"
            rows.append([f'<img src="../img/beast-{b["key"]}.png" width="72" alt="{t[f"{p}.name"]}"><br>**{t[f"{p}.name"]}**', term('element', b['element']), term('role', b['role']),
                         term('grade', b['grade']), ', '.join(term('aptitude', a) for a in b['aptitudes']),
                         f"{t[f'{p}.motif']}<br>{t[f'{p}.desc']}", skill_list(t, p, len(b['skills']))])
        out += ['', f"## {term('region', region)}", '']
        out += table([t[f'ui.col.{c}'] for c in ('name', 'element', 'role', 'grade', 'aptitude', 'about', 'skills')], rows)
    return out


def portrait(key, alt):
    return f'<img src="../img/boss-{key}.png" width="96" alt="{alt}">'


def bosses_page(t, bosses):
    def entry(p, boss, label=''):
        art = [portrait(boss['art'], t[f'{p}.name']), ''] if 'art' in boss else []
        return ['', f"### {label}{t[f'{p}.name']}", ''] + art + [
            f"- **{t[f'{p}.s{i}.name']}**: {t[f'{p}.s{i}.effect']}" for i in range(1, len(boss['skills']) + 1)]

    out = [t['ui.bosses.intro']]
    for region in dict.fromkeys(b['land'] for b in bosses['mid']):
        out += ['', f"## {t[f'term.region.{region}']}"]
        for kind in ('mid', 'land'):
            for i, b in enumerate(bosses[kind]):
                if b['land'] == region:
                    out += entry(f'boss.{kind}.{i}', b, t[f'ui.bosses.{kind}'] + ': ')
    out += ['', f"## {t['ui.bosses.dungeon']}"]
    for i, b in enumerate(bosses['dungeon']):
        out += entry(f'boss.dungeon.{i}', b)
    out += ['', f"## {t['ui.bosses.tower']}"]
    for i, b in enumerate(bosses['tower']):
        head, rest = entry(f'boss.tower.{i}', b)[:5], entry(f'boss.tower.{i}', b)[5:]
        out += head + [f"{t['ui.col.floors']} {i * 10 + 1}~{i * 10 + 10} · {t['ui.col.trial']}: {t[f'boss.tower.{i}.trial']}",
                       ''] + rest
    out += ['', f"## {t['ui.bosses.raid']}: {t['boss.belmor.name']}", '', portrait(bosses['belmor']['art'], t['boss.belmor.name'])]
    for i, gate in enumerate(bosses['belmor']['gates']):
        out += ['', f"### {t['ui.bosses.gate'].format(n=i + 1, name=t[f'boss.gate.{i}.name'])}", '']
        out += entry(f'boss.gate.{i}', gate)[3:]
    return out


def lands_page(t, lands, written, parts):
    skills = {w['land']: w for w in written}
    out = [t['ui.lands.intro'], '', f"![{t['ui.lands.backdrops']}](../img/scenes.png)", '', f"## {t['ui.lands.start']}", '']
    out += [f"- {t['start.' + r['land']]}" for r in lands['start']]
    out += ['', f"## {t['ui.lands.written']}"]
    for land in lands['lands']:
        p = f"land.{land['id']}"
        biome, faction = t['term.biome.' + land['biome']], t['term.faction.' + land['faction']]
        out += ['', f"### {t[f'{p}.name']}", '',
                f"{t['ui.col.biome']}: {biome} · {t['ui.lands.faction']}: {faction}", '']
        for i in range(len(land['story'])):
            out += [t[f'{p}.story{i}'], '']
        for k, label in (('mid', 'ui.bosses.mid'), ('boss', 'ui.bosses.land')):
            count = len(skills[land['name']][k]['skills'])
            out += [f"**{t[label]}: {t[f'{p}.{k}']}**", '', portrait(skills[land['name']][k]['art'], t[f'{p}.{k}']), '']
            out += [f"- **{t[f'{p}.{k}.s{i}.name']}**: {t[f'{p}.{k}.s{i}.effect']}" for i in range(1, count + 1)] + ['']
        out += [f"{t['ui.lands.rumors']}:", ''] + [f"- {t[f'{p}.rumor{i}']}" for i in range(len(land['rumors']))]

    name = t['gen.format.land'].format(adjective=t['gen.adjective.0'], place=t['gen.place.0.0'])
    boss = t['gen.format.boss'].format(title=t['gen.title.0'], name=t['gen.person.0'])
    out += ['', f"## {t['ui.lands.endless']}", '', t['ui.lands.endlessIntro'].format(land=name, boss=boss), '']
    out += table([t['ui.col.biome'], t['ui.col.places']],
                 [[t[f"term.biome.{b['name']}"], ', '.join(t[f'gen.place.{i}.{n}'] for n in range(len(b['places'])))]
                  for i, b in enumerate(parts['biomes'])])
    for label, keys in (('adjectives', [f'gen.adjective.{i}' for i in range(len(parts['adjectives']))]),
                        ('factions', [f'term.faction.{f}' for f in parts['factions']]),
                        ('titles', [f'gen.title.{i}' for i in range(len(parts['titles']))]),
                        ('names', [f'gen.person.{i}' for i in range(len(parts['names']))]),
                        ('events', [f'gen.event.{i}.name' for i in range(len(parts['events']))])):
        out += ['', f"### {t['ui.lands.' + label]}", '', ' · '.join(t[k] for k in keys)]
    return out


def pages():
    """dex 아래의 경로: 글."""
    mons, beasts = read('monsters/monsters.json'), read('beasts/beasts.json')
    keeper, bosses = read('keepers/keepers.json'), read('bosses/bosses.json')
    lands, parts = read('world/lands.json'), read('world/parts.json')
    out, index = {}, ['# 새벽 원정대 도감', '']
    for lang, lang_name in LANG_NAMES.items():
        t = texts(lang)
        body = {'pets': pets_page(t, mons), 'heroes': heroes_page(t, keeper), 'monsters': monsters_page(t, beasts),
                'bosses': bosses_page(t, bosses), 'lands': lands_page(t, lands, bosses['written'], parts)}
        for page in PAGES:
            other = ' · '.join(f'[{n}](../{c}/{page}.md)' for c, n in LANG_NAMES.items() if c != lang)
            nav = ' · '.join(f"[{t[f'ui.nav.{p}']}]({p}.md)" for p in PAGES if p != page)
            out[f'{lang}/{page}.md'] = '\n'.join([f"# {t[f'ui.title.{page}']}", '', other, '', nav, ''] + body[page]) + '\n'
        index.append(f'- {lang_name}: ' + ' · '.join(f"[{t[f'ui.nav.{p}']}]({lang}/{p}.md)" for p in PAGES))
    out['README.md'] = '\n'.join(index) + '\n'
    return out


def sprite(folder, name, fs, dex_name, bg):
    """앱이 읽는 128x32 가로 줄과 도감의 움직이는 그림."""
    strip = {(x + 32 * f, y): p for f, pix in enumerate(fs) for (x, y), p in pix.items()}
    png(f'{ROOT}/assets/{folder}/{name}.png', [strip], 1, 128, 32)
    png(f'{ROOT}/dex/img/{dex_name}.png', [card(f, bg) for f in fs], 4, 36, 36, DELAYS)


def foes():
    """포획 마물과 보스의 그림."""
    beasts, bosses = read('beasts/beasts.json'), read('bosses/bosses.json')
    assert {b['key'] for b in beasts} == set(BEASTS), '마물 데이터와 그림이 다르다'
    used = [b['art'] for kind in ('mid', 'land', 'dungeon', 'tower') for b in bosses[kind]]
    used += [bosses['belmor']['art']] + [w[k]['art'] for w in bosses['written'] for k in ('mid', 'boss')]
    assert sorted(used) == sorted(BOSSES), '보스 데이터와 그림이 다르다'
    for b in beasts:
        sprite('beasts', b['key'], idle(BEASTS[b['key']]), f"beast-{b['key']}", CARD[b['element']])
    for key, drawing in BOSSES.items():
        sprite('bosses', key, idle(drawing), f'boss-{key}', 'e6e8f0')


def keepers():
    """원정대장 그림을 만든다."""
    with open(f'{ROOT}/assets/keepers/keepers.json', encoding='utf-8') as fh:
        data = json.load(fh)
    assert [j['key'] for j in data['jobs']] == list(JOBS), '직업 데이터와 그림이 다르다'
    for stat in ('공격', '체력', '회복'):      # 특성 세 칸 + 성격 하나의 최댓값
        top3 = sorted((t.get('bonus', {}).get(stat, 0) for t in data['traits']), reverse=True)[:3]
        best = max(t.get('bonus', {}).get(stat, 0) for t in data['natures'])
        assert sum(top3) + best <= 30, f'{stat} 특성과 성격 합계가 30%를 넘는다'
    banner = {}
    for i, job in enumerate(JOBS):
        for g in (0, 1):
            for s, b in ((0, 0), (1, 0), (2, 0), (1, 1), (2, 1)):
                c = Canvas(1)
                draw(c, job, g, s, b)
                fs = [c.raster(), c.raster(drop=1), c.raster(), c.raster(blink=True)]
                name = f"{job}-{'fm'[g]}{s + 1}{'ab'[b] if s else ''}"
                strip = {(x + 32 * f, y): p for f, pix in enumerate(fs) for (x, y), p in pix.items()}
                png(f'{ROOT}/assets/keepers/{name}.png', [strip], 1, 128, 32)
                png(f'{ROOT}/dex/img/keeper-{name}.png', [card(f, 'e6e8f0') for f in fs], 4, 36, 36, DELAYS)
                spot = {(0, 0, 0): 0, (1, 2, 0): 1, (0, 2, 1): 2}.get((g, s, b))
                if spot is not None:
                    for (x, y), p in card(fs[0], 'e6e8f0').items():
                        banner[x + i % 4 * 114 + spot * 37 + 1, y + i // 4 * 38 + 1] = p
    png(f'{ROOT}/dex/img/keepers.png', [banner], 3, 4 * 114, 3 * 38)


def item_pictures():
    os.makedirs(f'{ROOT}/assets/items', exist_ok=True)
    for key, pix in items().items():
        png(f'{ROOT}/assets/items/{key}.png', [pix], 1)


def backdrops():
    os.makedirs(f'{ROOT}/assets/scenes', exist_ok=True)
    for key, pix in fronts().items():
        png(f'{ROOT}/assets/scenes/{key}.png', [pix], 1, SCENE_W, SCENE_H)
    for key, pix in (wide_scenes() | wide_fronts()).items():
        png(f'{ROOT}/assets/scenes/{key}.png', [pix], 1, WIDE_W, WIDE_H)
    sheet, made = {}, scenes()
    for i, (_, key, _, pix) in enumerate(made):
        png(f'{ROOT}/assets/scenes/{key}.png', [pix], 1, SCENE_W, SCENE_H)
        for (x, y), p in pix.items():
            sheet[x + i % 4 * (SCENE_W + 2) + 1, y + i // 4 * (SCENE_H + 2) + 1] = p
    png(f'{ROOT}/dex/img/scenes.png', [sheet], 3, 4 * (SCENE_W + 2), -(-len(made) // 4) * (SCENE_H + 2))


def main():
    with open(f'{ROOT}/assets/monsters/monsters.json', encoding='utf-8') as fh:
        mons = json.load(fh)
    assert {m['key'] for m in mons} == set(D), '데이터와 그림의 계열이 다르다'
    assert len({n for m in mons for n in m['names']}) == len(mons) * 3, '이름이 겹친다'
    for folder in ('img', 'ko', 'en', 'ja'):
        os.makedirs(f'{ROOT}/dex/{folder}', exist_ok=True)
    banner = {}
    for i, m in enumerate(mons):
        for s in range(3):
            fs = frames(m['key'], s)
            strip = {(x + 32 * f, y): p for f, pix in enumerate(fs) for (x, y), p in pix.items()}
            png(f"{ROOT}/assets/monsters/{m['key']}-{s + 1}.png", [strip], 1, 128, 32)
            png(f"{ROOT}/dex/img/{m['key']}-{s + 1}.png", [card(f, CARD[m['element']]) for f in fs], 4, 36, 36, DELAYS)
        for (x, y), p in card(fs[0], CARD[m['element']]).items():
            banner[x + i % 8 * 38 + 1, y + i // 8 * 38 + 1] = p
    png(f'{ROOT}/dex/img/banner.png', [banner], 3, 8 * 38, -(-len(mons) // 8) * 38)
    keepers()
    foes()
    backdrops()
    item_pictures()
    return pages()


if __name__ == '__main__':
    for name, text in main().items():
        with open(f'{ROOT}/dex/{name}', 'w', encoding='utf-8') as fh:
            fh.write(text)
