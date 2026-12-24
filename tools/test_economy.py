import copy
import json
import os
import subprocess
import sys
import tempfile
import unittest

from economy import (DATA, TOOL, concentration, dead_sink, drift, gold_copy, job_balance, load, nothing_new, report,
                     signals, simulate, surplus, work_cap, work_income)


class ModelTest(unittest.TestCase):
    def test_model_matches_table(self):
        data = load(DATA)
        for target in data['targets']:
            with self.subTest(target['name']):
                run = simulate(data, target['tokens'])
                self.assertEqual((run['clear'], run['village']), (target['clear'], target['village']))


def row(training=0, equipment=0, saved=0, new=True, opened=('training', 'equipment')):
    spent = {'training': training, 'equipment': equipment, 'village': 0, 'project': 0, 'supplies': 0}
    return {'spent': spent, 'saved_hours': saved, 'new': new, 'open': set(opened)}


class SpendingTest(unittest.TestCase):
    def setUp(self):
        self.data = load(DATA)

    def spent(self, sink):
        return sum(r['spent'][sink] for r in simulate(self.data, 2000000)['days'])

    def test_closed_village_step_pays_projects(self):
        self.data['facility']['open_stages'] = [1000] * 10
        self.assertEqual(self.spent('village'), 0)
        self.assertGreater(self.spent('project'), 0)

    def test_project_price_changes_number_of_new_things(self):
        def news(cost):
            self.data['project']['cost'] = cost
            return sum(r['new'] for r in simulate(self.data, 2000000)['days'])

        self.assertGreater(news(20), news(200))

    def test_equipment_is_bought_one_slot_at_a_time(self):
        self.data['enhance'].update(cost=1000, growth=1.0001)
        self.data['days'] = 300
        self.assertGreater(self.spent('equipment'), 0)


class WorkTest(unittest.TestCase):
    def setUp(self):
        self.data = load(DATA)

    def test_one_worker_per_job(self):
        jobs = self.data['jobs']
        jobs['list'] = [{'name': 'a', 'rate': 3, 'when': []}, {'name': 'b', 'rate': 1, 'when': []}]
        base = self.data['work']['rate'] * self.data['work']['aptitude'] * self.data['work']['quality']
        for workers, rate in ((1, 3), (2, 4), (8, 4)):
            self.assertAlmostEqual(work_income(self.data, workers, 0), base * rate)

    def test_cap(self):
        self.assertIsNone(work_cap(self.data))
        self.data['work']['rate'] = 0.046
        self.assertIsNotNone(work_cap(self.data))


class SignalTest(unittest.TestCase):
    """문서의 기준값 바로 앞뒤에서 신호가 바뀌는지 확인."""

    def setUp(self):
        self.data = load(DATA)

    def test_data_uses_documented_limits(self):
        self.assertEqual(self.data['signals'], {
            'surplus_hours': 48, 'surplus_days': 7, 'window': 30, 'top_share': 0.6, 'dead_days': 30,
            'dead_share': 0.02, 'new_days': 14, 'job_max': 0.4, 'job_min': 0.05, 'drift': 0.2})

    def test_clean_data_is_silent(self):
        self.assertEqual(signals(self.data), {})

    def test_surplus(self):
        self.assertIsNone(surplus(self.data, [row(saved=49)] * 6 + [row(saved=48)] + [row(saved=49)] * 6))
        self.assertEqual(surplus(self.data, [row()] + [row(saved=49)] * 7)[0], 2)

    def test_gold_with_nothing_affordable_is_surplus(self):
        self.data['training']['cost'] = 1e30
        self.assertIn('골드가 남음', signals(self.data))

    def test_concentration(self):
        self.assertIsNone(concentration(self.data, [row(60, 40)] * 40))
        self.assertIsNone(concentration(self.data, [row(100, 0)] * 29))
        self.assertEqual(concentration(self.data, [row(61, 39)] * 40)[0], 30)
        self.assertIsNone(concentration(self.data, [row(100, 0)] * 15 + [row(0, 100)] * 15))

    def test_dead_sink(self):
        self.assertIsNone(dead_sink(self.data, [row(98, 2)] * 40))
        self.assertEqual(dead_sink(self.data, [row(99, 1)] * 40)[0], 30)
        closed = [row(100, 0, opened=['training'])]
        self.assertIsNone(dead_sink(self.data, closed * 40 + [row(100, 0)] * 29))
        self.assertEqual(dead_sink(self.data, closed * 40 + [row(100, 0)] * 30)[0], 70)

    def test_nothing_new(self):
        self.assertIsNone(nothing_new(self.data, [row()] + [row(new=False)] * 14 + [row()]))
        self.assertEqual(nothing_new(self.data, [row()] + [row(new=False)] * 15)[0], 16)

    def test_job_balance(self):
        def balance(*rates):
            times = {str(i): share for i, share in enumerate(rates)}
            self.data['jobs'] = {'times': times, 'weather': {'맑음': 1}, 'news': {'평범한 날': 1}, 'list': [
                {'name': i, 'rate': 1, 'when': [[{'times': i}, 2]]} for i in times]}
            return job_balance(self.data)

        self.assertIsNone(balance(40, 30, 25, 5))
        self.assertIn('0 41', balance(41, 29, 25, 5)[1])
        self.assertIn('3 4.0%', balance(40, 30, 26, 4)[1])

    def test_gold_copy(self):
        def copies(items, **trade):
            self.data['items'] = items
            self.data['trade'] = {'sell_rate': 0.5, 'market_bonus': 0, 'best_material_price': 1,
                                  'craft_discount': 0, **trade}
            return gold_copy(self.data)

        plain = [{'name': 'a', 'price': 1}]
        self.assertIsNone(copies(plain))
        self.assertIsNotNone(copies(plain, sell_rate=1))
        self.assertIsNotNone(copies(plain, market_bonus=1))
        self.assertIsNone(copies(plain, best_material_price=2))
        self.assertIsNotNone(copies([{'name': 'a', 'price': 1, 'material': True}], best_material_price=2))
        self.assertIsNone(copies(plain, craft_discount=0.5))
        self.assertIsNotNone(copies([{'name': 'a', 'price': 1, 'craft': True}], craft_discount=0.5))
        combine = {'from': 'a', 'count': 3, 'fee': 0}
        self.assertIsNotNone(copies(plain + [{'name': 'b', 'price': 6, 'combine': combine}]))
        self.assertIsNone(copies(plain + [{'name': 'b', 'price': 6, 'combine': {**combine, 'fee': 0.1}}]))

    def test_growth_drift(self):
        target = {'clear': [100], 'village': 100}
        for day, wrong in ((80, False), (79, True), (120, False), (121, True), (None, True)):
            with self.subTest(day):
                run = {'clear': [day] if day else [], 'village': 100}
                self.assertEqual(drift(self.data, target, run) is not None, wrong)

    def test_split_over_one_is_broken(self):
        self.data['split']['training'] = 0.36
        with self.assertRaises(ValueError):
            signals(self.data)


class RunTest(unittest.TestCase):
    def run_tool(self, text=None):
        with tempfile.TemporaryDirectory() as folder:
            path = DATA
            if text is not None:
                path = os.path.join(folder, 'economy.json')
                with open(path, 'w', encoding='utf-8') as f:
                    f.write(text)
            return subprocess.run([sys.executable, TOOL, path], capture_output=True, text=True, encoding='utf-8')

    def test_clean_run_exits_zero(self):
        done = self.run_tool()
        self.assertEqual(done.returncode, 0, done.stdout + done.stderr)
        self.assertIn('새로 설계할 것 없음', done.stdout)
        self.assertIn('계산하지 않은 것', done.stdout)

    def test_report_lists_tasks(self):
        self.assertIn('- 골드 복사: a, 3일째부터', report({'골드 복사': (3, 'a')}, load(DATA)))

    def test_broken_data_exits_one(self):
        data = load(DATA)
        missing = dict(data)
        del missing['training']
        free = copy.deepcopy(data)
        free['training']['growth'] = 1
        for text in ('{', json.dumps(missing), json.dumps(free)):
            with self.subTest(text[:20]):
                done = self.run_tool(text)
                self.assertEqual(done.returncode, 1, done.stdout + done.stderr)
                self.assertIn('데이터가 깨짐', done.stdout)


if __name__ == '__main__':
    unittest.main()
