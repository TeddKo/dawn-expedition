"""성장 경제를 계산해 다음 설계 과제를 알려준다: python3 tools/economy.py [economy.json]

전투 없이 전투력만 비교하는 간이 계산이다. enemy의 값은 이 계산의 보정값이고 게임의 적 상승률은
core의 BattleTuning에 있다. 성장 속도는 ./gradlew :core:growthSim이 실제 엔진으로 잰다.
"""
import itertools, json, math, os, sys

TOOL = os.path.abspath(__file__)
DATA = os.path.join(os.path.dirname(os.path.dirname(TOOL)), 'assets', 'economy', 'economy.json')


def load(path):
    with open(path, encoding='utf-8') as f:
        return json.load(f)


def check(data):
    """계산이 끝나지 않거나 뜻이 없어지는 값."""
    project = data['project']
    rising = [data['training']['growth'], data['enhance']['growth'], data['gold']['growth']]
    positive = [data['training']['cost'], data['enhance']['cost'], data['level']['xp'][0], *data['facility']['cost'],
                project['cost'], project['growth'], project['big'],
                *(rate for _, rate in data['enhance']['odds']), *(item.get('price', 1) for item in data['items'])]
    if min(rising) <= 1 or min(positive) <= 0:
        raise ValueError('비용과 가격은 0보다 크고 증가율은 1보다 커야 함')
    if sum(data['split'].values()) > 1 + 1e-9:
        raise ValueError('골드 배분의 합이 1을 넘음')


def bonus(table, level):
    return next((x for need, x in table if level >= need), 1)


def situations(jobs):
    """일마다 상황에 따른 배율과 그 상황의 비중."""
    axes = ('times', 'weather', 'news')
    for combo in itertools.product(*(jobs[axis] for axis in axes)):
        now = dict(zip(axes, combo))
        weight = math.prod(jobs[axis][now[axis]] / sum(jobs[axis].values()) for axis in axes)
        pay = {}
        for job in jobs['list']:
            jackpot = job.get('jackpot', {'chance': 0, 'hours': 0})
            pay[job['name']] = job['rate'] * (1 + jackpot['chance'] * jackpot['hours']) * math.prod(
                x for when, x in job['when'] if all(now[k] == v for k, v in when.items()))
        yield weight, pay


def work_income(data, workers, built):
    """한 일에 하나씩, 잘되는 일부터 맡긴 일꾼들의 시간당 수입. 단위는 1시간분."""
    work, facility = data['work'], data['facility']
    best = sum(weight * sum(sorted(pay.values(), reverse=True)[:workers]) for weight, pay in situations(data['jobs']))
    return best * work['rate'] * work['aptitude'] * work['quality'] \
        * (1 + facility['work_bonus'] * built / facility['count'])


def simulate(data, tokens):
    level, stages, hero_data, pet_data = data['level'], data['stages'], data['hero'], data['pet']
    gold, split, training, enhance = data['gold'], data['split'], data['training'], data['enhance']
    facility, work_data, monster, enemy = data['facility'], data['work'], data['monster'], data['enemy']
    project, incomes = data['project'], [work_income(data, n, 0) for n in range(data['work']['max_slots'] + 1)]
    star, tickets = data['starlight'], data['tickets']
    per_stage, total = stages['per_difficulty'], stages['total']

    def need_xp(lv):
        return level['xp'][0] * math.pow(lv, level['xp'][1])

    def income(stage):
        return gold['base'] * math.pow(gold['growth'], stage)

    def pet(lv):
        return math.pow(pet_data['level_growth'], lv - 1) * bonus(pet_data['bonus'], lv)

    hero, hero_xp, pets, pet_xp = 1, 0, [1] * len(pet_data['xp_share']), [0] * len(pet_data['xp_share'])
    mon, mon_xp, trained, stage, ticket = 1, 0, 0, 1, 0
    saved_train, saved_equip, saved_village, enhanced, built, projects, invested = 0, 0, 0, 0, 0, 0, 0
    unlocked, clear, village, days = set(), [], None, []
    steps = facility['count'] * len(facility['open_stages'])
    cost_equip = cost_village = 0
    for day in range(1, data['days'] + 1):
        spent = dict.fromkeys(data['sinks'], 0)
        new = False
        mode = min(len(level['caps']) - 1, (stage - 1) // per_stage)
        cap, enhance_cap = level['caps'][mode], enhance['caps'][mode]
        village_cap = facility['steps'][mode] * facility['count']
        light = star['per_day'] * math.sqrt(tokens / star['tokens']) if (day - 1) % 7 < star['weekdays'] else 0
        weekly = tickets['weekly'] if day % 7 == 0 and tokens else 0
        ticket = min(tickets['max'], ticket + light / tickets['starlight'] + weekly)
        for i, share in enumerate(pet_data['xp_share']):
            pet_xp[i] += light * share * (1 + pet_data['difficulty_xp_bonus'] * mode)
            while pets[i] < cap and pet_xp[i] >= need_xp(pets[i]):
                pet_xp[i] -= need_xp(pets[i])
                pets[i] += 1
        hourly_xp = hero_data['xp_per_hour'] * math.pow(hero_data['xp_growth'], min(stage, hero_data['xp_stage_cap']))
        earned = 24 * hourly_xp
        hero_xp += earned
        while hero < cap and hero_xp >= need_xp(hero):
            hero_xp -= need_xp(hero)
            hero += 1
        if hero >= monster['open_level']:
            mon_xp += earned * monster['xp_share']
            while mon < hero and mon_xp >= need_xp(mon):
                mon_xp -= need_xp(mon)
                mon += 1

        now = income(stage)
        dungeon = gold['dungeon_hours'] if stage > gold['dungeon_after_stage'] else 0
        slots = 0
        if hero >= monster['open_level']:
            slots = min(work_data['max_slots'], work_data['first_slots'] + built // facility['count'])
        work = incomes[slots] * (1 + facility['work_bonus'] * built / facility['count']) * work_data['hours']
        got = (gold['hunt_hours'] + gold['sale_hours'] + dungeon + work) * now
        saved_train += got * split['training']
        saved_equip += got * split['equipment']
        saved_village += got * split['village']
        spent['supplies'] = got * split['supplies']
        village_open = built < min(steps, village_cap) and stage >= facility['open_stages'][built // facility['count']]
        open_sinks = {'training', 'supplies'} | ({'equipment'} if enhanced < enhance_cap * enhance['slots'] else set()) \
            | ({'village'} if village_open else {'project'})

        while saved_train >= training['cost'] * math.pow(training['growth'], trained):
            cost = training['cost'] * math.pow(training['growth'], trained)
            saved_train -= cost
            spent['training'] += cost
            trained += 1
        while True:
            step = enhanced // enhance['slots']
            odds = next(rate for top, rate in enhance['odds'] if top is None or step < top)
            cost_equip = enhance['cost'] * math.pow(enhance['growth'], step) * now / odds
            if step >= enhance_cap or saved_equip < cost_equip:
                break
            saved_equip -= cost_equip
            spent['equipment'] += cost_equip
            enhanced += 1
        if enhanced >= enhance_cap * enhance['slots']:
            saved_village += saved_equip * project['equipment_share']
            saved_train += saved_equip * (1 - project['equipment_share'])
            saved_equip = 0
        while True:
            step = built // facility['count'] + 1
            if built >= steps:
                village = village or day
            if built >= steps or built >= village_cap:
                break
            opens = facility['open_stages'][step - 1]
            cost_village = (facility['cost'][0] + step * facility['cost'][1]) \
                * income(max(opens, facility['stage_floor'] * step))
            if stage < opens or saved_village < cost_village:
                break
            saved_village -= cost_village
            spent['village'] += cost_village
            built += 1
            new = True
        while built >= min(steps, village_cap) or stage < facility['open_stages'][built // facility['count']]:
            turn = projects % (project['kinds'] + 1)
            cost = project['cost'] * math.pow(project['growth'], projects // (project['kinds'] + 1)) \
                * (project['big'] if turn == project['kinds'] else 1)
            paid = min(saved_village / now, cost - invested)
            saved_village -= paid * now
            invested += paid
            spent['project'] += paid * now
            if invested < cost - 1e-9:
                break
            invested = 0
            projects += 1
            new = True

        region = (stage - 1) // stages['region']
        mine = math.pow(hero_data['level_growth'], hero - 1) * bonus(hero_data['bonus'], hero) \
            * (1 + hero_data['region_bonus'] * region) * (1 + enhance['power'] * enhanced / enhance['slots'])
        helper = monster['power'] * pet(mon) if hero >= monster['open_level'] else 0
        count = sum(stage >= opens for opens in pet_data['open_stages'])
        team = pet(pets[0]) + sum(max(pet(pets[i]), helper) for i in range(1, count))
        power = (mine + team) / 2 * (1 + training['power'] * trained)
        while stage <= total:
            log, left = 0, stage
            for growth in enemy['growth']:
                part = min(per_stage, left)
                log += math.log(growth) * part
                left -= part
                if left <= 0:
                    break
            boss = stage % stages['region'] == 0
            rank = enemy['boss'] if boss else enemy['mid_boss'] if stage % stages['half_region'] == 0 else 1
            if power < math.exp(log) * rank * enemy['power'] or boss and ticket < 1:
                break
            if stage % per_stage == 0:
                clear.append(day)
                new = True
            stage += 1

        for feature in data['features']:
            if feature['name'] not in unlocked and \
                    stage >= feature.get('stage', 0) and hero >= feature.get('level', 0):
                unlocked.add(feature['name'])
                new = True
        idle = saved_train if training['cost'] * math.pow(training['growth'], trained) \
            > got * split['training'] * data['signals']['new_days'] else 0
        if enhanced < enhance_cap * enhance['slots'] and cost_equip > got * split['equipment'] * data['signals']['new_days']:
            idle += saved_equip
        if village_open and cost_village > got * split['village'] * data['signals']['new_days']:
            idle += saved_village
        days.append({'spent': spent, 'saved_hours': idle / income(stage), 'new': new, 'open': open_sinks})
    return {'clear': clear, 'village': village, 'days': days}


def surplus(data, days):
    rule = data['signals']
    run = 0
    for day, row in enumerate(days, 1):
        run = run + 1 if row['saved_hours'] > rule['surplus_hours'] else 0
        if run == rule['surplus_days']:
            most = max(r['saved_hours'] for r in days)
            return day - run + 1, f'쓰지 못한 골드 최대 {most:,.0f}시간분 (기준 {rule["surplus_hours"]:,g}시간분)'


def shares(data, days):
    """최근 기간의 사용처별 지출 비율."""
    window = data['signals']['window']
    for day in range(window, len(days) + 1):
        sums = {sink: sum(r['spent'][sink] for r in days[day - window:day]) for sink in data['sinks']}
        whole = sum(sums.values())
        if whole:
            yield day, {sink: value / whole for sink, value in sums.items()}


def concentration(data, days):
    for day, share in shares(data, days):
        sink = max(share, key=share.get)
        if share[sink] > data['signals']['top_share']:
            return day, f'{data["sinks"][sink]["name"]}: 최근 지출의 {share[sink]:.0%}'


def dead_sink(data, days):
    rule, found = data['signals'], {}
    for day, share in shares(data, days):
        for sink, value in share.items():
            if all(sink in r['open'] for r in days[max(0, day - rule['dead_days']):day]) and value < rule['dead_share']:
                found.setdefault(sink, (day, value))
    if found:
        parts = [f'{data["sinks"][s]["name"]} {value:.1%}({day}일째)' for s, (day, value) in found.items()]
        return min(day for day, _ in found.values()), '최근 지출 비율 ' + ', '.join(parts)


def nothing_new(data, days):
    limit = data['signals']['new_days']
    last, first, longest = 0, None, 0
    for day, row in enumerate(days, 1):
        if row['new']:
            last = day
        longest = max(longest, day - last)
        if day - last > limit and first is None:
            first = day
    if first:
        return first, f'새것 없이 가장 길게 {longest}일 (기준 {limit}일)'


def job_shares(jobs):
    """적성 없는 일꾼에게 각 일이 최선인 시간의 비율."""
    wins = {job['name']: 0 for job in jobs['list']}
    for weight, pay in situations(jobs):
        best = [name for name, value in pay.items() if math.isclose(value, max(pay.values()))]
        for name in best:
            wins[name] += weight / len(best)
    return wins


def job_balance(data):
    rule = data['signals']
    out = [f'{name} {share:.1%}' for name, share in job_shares(data['jobs']).items()
           if not rule['job_min'] <= share <= rule['job_max']]
    if out:
        return 1, f'최선인 때의 비율 {", ".join(out)} (기준 {rule["job_min"]:.0%}~{rule["job_max"]:.0%})'


def gold_copy(data):
    trade = data['trade']
    items = {item['name']: item for item in data['items']}

    def cheapest(name):
        item = items[name]
        ways = [item['price']] if 'price' in item else []
        if item.get('craft'):
            ways.append(item['price'] * (1 - trade['craft_discount']))
        if 'combine' in item:
            recipe = item['combine']
            ways.append(cheapest(recipe['from']) * recipe['count'] + recipe['fee'])
        return min(ways)

    out = []
    for name, item in items.items():
        if not item.get('sellable', True):
            continue
        sale = item['price'] * trade['sell_rate'] * (1 + trade['market_bonus'])
        if item.get('material'):
            sale *= trade['best_material_price']
        if sale >= cheapest(name):
            out.append(f'{name} 얻기 {cheapest(name):g}시간분, 팔기 {sale:g}시간분')
    if out:
        return 1, ', '.join(out)


def drift(data, target, run):
    pairs = list(zip(('쉬움', '보통', '어려움', '지옥', '마을 완성'),
                     [*target['clear'], target['village']],
                     [*run['clear'], *[None] * (len(target['clear']) - len(run['clear'])), run['village']]))
    out = [(want, f'{label} {f"{got}일" if got else "도달 못 함"} (표 {want}일)')
           for label, want, got in pairs
           if got is None or abs(got - want) > want * data['signals']['drift']]
    if out:
        return min(want for want, _ in out), ', '.join(text for _, text in out)


def work_cap(data):
    """행운을 뺀 일터 수입이 사냥 수입에서 넘지 말아야 할 비율."""
    steps = data['facility']['count'] * len(data['facility']['open_stages'])
    share = work_income(data, data['work']['max_slots'], steps)
    if share > data['work']['cap']:
        return 1, f'마을 완성 뒤 사냥 수입의 {share:.0%} (상한 {data["work"]["cap"]:.0%})'


SERIES = {'골드가 남음': surplus, '쓸 곳이 쏠림': concentration, '죽은 사용처': dead_sink, '새것이 없음': nothing_new}


def signals(data):
    """켜진 신호마다 (시작일, 설명). 여러 토큰 사용량 중 가장 먼저 켜진 것."""
    check(data)
    found = {}

    def keep(label, result, who=None):
        if result and (label not in found or result[0] < found[label][0]):
            found[label] = (result[0], f'{result[1]} [{who}]' if who else result[1])

    keep('골드 복사', gold_copy(data))
    keep('일터 상한', work_cap(data))
    for target in data['targets']:
        run = simulate(data, target['tokens'])
        keep('성장 어긋남', drift(data, target, run), target['name'])
        for label, find in SERIES.items():
            keep(label, find(data, run['days'][:data['horizon']]), target['name'])
    keep('일이 쏠림', job_balance(data))
    order = ['골드 복사', '성장 어긋남', '일터 상한', *SERIES, '일이 쏠림']
    return {label: found[label] for label in order if label in found}


def report(found, data):
    out = ['다음 설계 과제' if found else '새로 설계할 것 없음']
    out += [f'- {label}: {text}, {day}일째부터' for label, (day, text) in found.items()]
    out += ['', '계산하지 않은 것'] + [f'- {text}' for text in data['not_modeled']]
    return '\n'.join(out)


def main(path=DATA):
    try:
        data = load(path)
        print(report(signals(data), data))
    except (OSError, ValueError, KeyError, TypeError, IndexError, AttributeError,
            ArithmeticError, StopIteration, RecursionError) as error:
        print(f'데이터가 깨짐: {type(error).__name__}: {error}')
        return 1
    return 0


if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8')
    sys.exit(main(*sys.argv[1:]))
