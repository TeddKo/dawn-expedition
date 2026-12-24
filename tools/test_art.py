import itertools
import os
import unittest

from beasts_art import B
from boss_art import A
from build_dex import ROOT, frames, idle, pages, read
from keepers import JOBS, draw


def shape(pixels):
    return frozenset(pixels)


class ArtTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.beasts = {key: idle(drawing) for key, drawing in B.items()}
        cls.bosses = {key: idle(drawing) for key, drawing in A.items()}

    def boss_keys(self):
        data = read('bosses/bosses.json')
        keys = [b['art'] for kind in ('mid', 'land', 'dungeon', 'tower') for b in data[kind]]
        return keys + [data['belmor']['art']] + [w[k]['art'] for w in data['written'] for k in ('mid', 'boss')]

    def test_every_beast_and_boss_has_a_picture_and_a_resource(self):
        self.assertEqual({b['key'] for b in read('beasts/beasts.json')}, set(B))
        self.assertEqual(sorted(self.boss_keys()), sorted(A))
        for folder, keys in (('beasts', B), ('bosses', A)):
            for key in keys:
                with open(f'{ROOT}/assets/{folder}/{key}.png', 'rb') as fh:
                    head = fh.read(24)
                self.assertEqual((128, 32), (int.from_bytes(head[16:20], 'big'), int.from_bytes(head[20:24], 'big')), key)

    def test_silhouettes_differ_and_fill_the_cell(self):
        made = self.beasts | self.bosses
        for key, fs in made.items():
            self.assertGreater(len(fs[0]), 250, key)
            # 졸린 눈은 깜박임이 없으니 숨쉬기만으로 두 모습이면 된다
            self.assertGreaterEqual(len({tuple(sorted(f.items())) for f in fs}), 2, f'{key} 대기 동작')
        for (a, fa), (b, fb) in itertools.combinations(made.items(), 2):
            # 탑 수호자는 마물 그림에 장비를 더한 것이라 바탕 마물과는 덜 달라도 된다
            least = 20 if a in B and b.startswith('tower-') else 80
            self.assertGreater(len(shape(fa[0]) ^ shape(fb[0])), least, f'{a} 와 {b} 의 실루엣이 같다')

    def test_awakened_heroes_have_their_own_silhouettes(self):
        def woke(job):
            return shape(idle(draw, 1, job, 0, 2, 0)[0])
        for a, b in itertools.combinations(JOBS, 2):
            self.assertGreater(len(woke(a) ^ woke(b)), 60, f'{a} {b}')

    def test_dex_shows_every_picture_in_every_language(self):
        made = pages()
        for lang in ('ko', 'en', 'ja'):
            text = made[f'{lang}/monsters.md'] + made[f'{lang}/bosses.md'] + made[f'{lang}/lands.md']
            for name in [f'beast-{k}' for k in B] + [f'boss-{k}' for k in A]:
                self.assertIn(f'../img/{name}.png', text, f'{lang} {name}')
                self.assertTrue(os.path.exists(f'{ROOT}/dex/img/{name}.png'), name)


if __name__ == '__main__':
    unittest.main()
