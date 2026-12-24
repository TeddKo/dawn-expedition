import copy
import unittest

from skills import check, load


class SkillTest(unittest.TestCase):
    def setUp(self):
        self.data = load()

    def errors(self, change):
        data = copy.deepcopy(self.data)
        change(data)
        return check(data)

    def test_data_is_valid(self):
        self.assertEqual(check(self.data), [])

    def test_errors(self):
        beast = lambda d, i=0: d['beasts'][i]['skills'][0]
        boss = lambda d: d['bosses']['land'][0]['skills']
        cases = {
            'fx': lambda d: beast(d)['fx'].update(shape='laser'),
            '겹치는 이름': lambda d: beast(d).update(name=beast(d, 1)['name']),
            '겹치는 효과': lambda d: beast(d).update(effect=beast(d, 1)['effect']),
            '겹치는 모양': lambda d: beast(d).update(fx=dict(beast(d, 1)['fx'])),
            '마물': lambda d: d['beasts'].pop(),
            '단계': lambda d: d['pets'][0]['skills'][2].update(fx=dict(d['pets'][0]['skills'][0]['fx'])),
            '큰 기술': lambda d: [s.pop('telegraph', None) for s in boss(d)],
            '국면': lambda d: [s.pop('below', None) for s in boss(d)],
            '지옥': lambda d: [s.pop('borrowable', None) for s in boss(d)],
            '보호막': lambda d: beast(d).update(effect='자신에게 보호막 40%'),
            '20%를 넘음': lambda d: d['pets'][0]['skills'][1].update(effect='자신에게 보호막 22%'),
            '제어': lambda d: beast(d).update(effect='하나를 5초 동안 묶음'),
            '피해량': lambda d: beast(d).update(effect='하나에 900% 피해'),
            '끝말': lambda d: [beast(d, i).update(name=f'{i}번 이름끝') for i in range(5)],
            '새 땅 재료': lambda d: d['parts']['biomes'].pop('바다'),
        }
        for word, change in cases.items():
            with self.subTest(word):
                self.assertTrue(any(word in e for e in self.errors(change)), self.errors(change))


if __name__ == '__main__':
    unittest.main()
