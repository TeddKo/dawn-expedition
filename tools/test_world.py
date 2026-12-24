import copy
import json
import os
import subprocess
import sys
import tempfile
import unittest

from i18n import texts
from world import LANDS, PARTS, TOOL, check, check_names, depth, load


class WorldTest(unittest.TestCase):
    def setUp(self):
        self.lands, self.parts = load(LANDS), load(PARTS)

    def errors(self, change):
        lands = copy.deepcopy(self.lands)
        change(lands)
        return check(lands, self.parts)

    def test_data_is_valid(self):
        self.assertEqual(check(self.lands, self.parts), [])
        self.assertEqual(depth(self.lands), 2)

    def test_errors(self):
        first = lambda d: d['lands'][0]
        cases = {
            '겹치는 id': lambda d: d['lands'].append(copy.deepcopy(first(d))),
            '겹치는 이름': lambda d: d['lands'][1].update(boss=first(d)['boss']),
            '없는 땅': lambda d: first(d)['rumors'][1].update(land='nowhere'),
            '이야기': lambda d: first(d)['story'].pop(),
            'LandCleared': lambda d: first(d)['rumors'].pop(0),
            '알 수 없는 지형': lambda d: first(d).update(biome='달'),
            '세력': lambda d: first(d).update(faction='없음'),
            '조건': lambda d: first(d)['rumors'][1]['trigger'].update(kind='Tokens'),
            '두 번': lambda d: d['lands'][3]['rumors'][0].update(land='salt-coast'),
            '순환': lambda d: d['lands'][3]['rumors'][0].update(land='blind-lighthouse'),
        }
        for word, change in cases.items():
            with self.subTest(word):
                self.assertTrue(any(word in e for e in self.errors(change)), self.errors(change))

    def assert_error(self, message, change):
        self.assertIn(message, self.errors(change))

    def test_child_biome_differs_from_parent(self):
        self.assert_error('blind-lighthouse: 부모 땅과 같은 지형',
                          lambda d: d['lands'][3].update(biome=d['lands'][0]['biome']))

    def test_start_rumor_needs_land(self):
        self.assert_error(f'start: 땅이 없는 시작 소문: {self.lands["start"][0]["hint"]}', lambda d: d['start'][0].pop('land'))

    def test_start_has_no_boss_rematches(self):
        self.assert_error('start: 시작 소문에는 BossRematches를 쓸 수 없음',
                          lambda d: d['start'][0]['trigger'].update(kind='BossRematches'))

    def test_start_has_no_land_cleared(self):
        self.assert_error('start: 시작 소문에는 LandCleared를 쓸 수 없음',
                          lambda d: d['start'][0]['trigger'].update(kind='LandCleared'))

    def test_start_is_not_empty(self):
        self.assert_error('start: 소문이 없음', lambda d: d['start'].clear())

    def test_every_land_has_a_rumor(self):
        self.assert_error('salt-coast: 가리키는 소문이 없음', lambda d: d['start'].pop(0))

    def test_land_has_two_or_three_rumors(self):
        message = 'salt-coast: 소문은 2~3개'
        self.assert_error(message, lambda d: d['lands'][0]['rumors'].pop())
        self.assert_error(message, lambda d: d['lands'][0]['rumors'].extend([d['lands'][0]['rumors'][1]] * 2))

    def test_names_are_unique_in_each_language(self):
        for lang in ('en', 'ja'):
            with self.subTest(lang):
                self.assertEqual(check_names(self.lands, self.parts, texts(lang)), [])

    def test_translated_names_collide(self):
        words = texts('en')
        same = dict(words, **{'gen.adjective.1': words['gen.adjective.0']})
        self.assertTrue(any('겹치는 이름' in e for e in check_names(self.lands, self.parts, same)))
        written = dict(words, **{'land.salt-coast.name': 'Singing Shore'})
        self.assertIn('겹치는 이름: Singing Shore', check_names(self.lands, self.parts, written))
        del words['gen.person.0']
        self.assertIn('빠진 번역: gen.person.0', check_names(self.lands, self.parts, words))

    def test_run(self):
        ok = subprocess.run([sys.executable, TOOL], capture_output=True, text=True, encoding='utf-8')
        self.assertEqual(ok.returncode, 0)
        self.assertIn('눈먼 등대', ok.stdout)
        self.assertIn('새 땅을 쓸 때', ok.stdout)
        self.lands['lands'][0]['story'].pop()
        with tempfile.TemporaryDirectory() as folder:
            path = os.path.join(folder, 'lands.json')
            with open(path, 'w', encoding='utf-8') as f:
                json.dump(self.lands, f)
            bad = subprocess.run([sys.executable, TOOL, path], capture_output=True, text=True, encoding='utf-8')
        self.assertEqual(bad.returncode, 1)


if __name__ == '__main__':
    unittest.main()
