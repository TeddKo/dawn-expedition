import unittest

from scenes import H, Scene, W, WIDE_H, WIDE_W, Wide, fronts, scenes, wide_fronts, wide_scenes


PLACES = tuple(f'tower-{n}' for n in range(1, 11)) + ('dungeon-gold', 'dungeon-forge', 'dungeon-library', 'maze',
                                                     'throne-1', 'throne-2', 'throne-3', 'abyss')


class ScenesTest(unittest.TestCase):
    def test_57_full_backdrops_with_unique_keys(self):
        made = scenes()
        self.assertEqual(57, len(made))
        self.assertEqual(57, len({key for _, key, _, _ in made}))
        full = {(x, y) for x in range(W) for y in range(H)}
        for _, key, _, pixels in made:
            self.assertEqual(full, set(pixels), key)

    def test_scrolling_patterns_have_no_seam(self):
        for name, args in (('bricks', ('6f90b0', '5a7898')), ('waves', (10, '2f7f9c', '7fd0dc'))):
            s = Scene(('000000', '000000'), '000000', 0)
            getattr(s, name)(*args)
            shifted = {(x, y): s.px[(x + 17) % W, y] for x, y in s.px}
            self.assertEqual(s.px, shifted, name)

    def test_front_layers_cover_only_the_lower_part_of_resting_scenes(self):
        layers = fronts()
        self.assertEqual(['rest-spring-front', 'rest-ward-front'], sorted(layers))
        keys = {key for _, key, _, _ in scenes()}
        for name, pixels in layers.items():
            self.assertIn(name.removesuffix('-front'), keys)
            self.assertTrue(all(0 <= x < W and 18 <= y < H for x, y in pixels), name)
            self.assertTrue(all((x, 33) in pixels for x in (10, 44)), name)

    def test_wide_backdrops_fill_164x72_and_cover_every_popup_scene(self):
        made = wide_scenes()
        regions = ('forest', 'canyon', 'volcano', 'drowned', 'frost', 'night')
        keys = {f'wide-{r}-{p}' for r in regions for p in ('road', 'mid', 'deep', 'boss')}
        keys |= {f'wide-{k}' for k in ('village-day', 'village-dusk', 'village-night', 'camp', 'growth', 'rest-ward', 'rest-spring')}
        keys |= {f'wide-{k}' for k in PLACES}
        self.assertEqual(keys, set(made))
        full = {(x, y) for x in range(WIDE_W) for y in range(WIDE_H)}
        for key, pixels in made.items():
            self.assertEqual(full, set(pixels), key)
            self.assertLessEqual(len(set(pixels.values())), 72, key)

    def test_wide_region_backdrops_tile_without_a_seam(self):
        def jump(px, a, b):
            return sum(px[a, y] != px[b, y] for y in range(WIDE_H))

        for key, px in wide_scenes().items():
            if key.endswith(('-road', '-mid', '-deep', '-boss')) or key.removeprefix('wide-') in PLACES:
                inside = max(jump(px, x, x + 1) for x in range(WIDE_W - 1))
                self.assertLessEqual(jump(px, WIDE_W - 1, 0), inside, key)
        for name, args in (('bricks', ('6f90b0', '5a7898')), ('waves', (40, '2f7f9c', '7fd0dc'))):
            s = Wide(('000000', '000000'), '000000', 0)
            before = dict(s.px)
            getattr(s, name)(*args)
            changed = {(x, y): s.px[x, y] for x, y in s.px if y < s.FLOOR and s.px[x, y] != before[x, y]}
            self.assertEqual(changed, {((x + 41) % WIDE_W, y): c for (x, y), c in changed.items()}, name)

    def test_wide_front_layers_cover_only_the_ground(self):
        layers = wide_fronts()
        self.assertEqual(['wide-rest-spring-front', 'wide-rest-ward-front'], sorted(layers))
        for name, pixels in layers.items():
            self.assertIn(name.removesuffix('-front'), wide_scenes())
            self.assertTrue(all(0 <= x < WIDE_W and 40 <= y < WIDE_H for x, y in pixels), name)

    def test_drawing_is_deterministic(self):
        self.assertEqual(scenes(), scenes())
        self.assertEqual(wide_scenes(), wide_scenes())


if __name__ == '__main__':
    unittest.main()
