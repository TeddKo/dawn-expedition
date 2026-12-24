import unittest

from item_art import items

SLOTS = ('weapon', 'offhand', 'helm', 'armor', 'gloves', 'boots', 'necklace', 'ring')


class ItemArtTest(unittest.TestCase):
    def test_every_slot_and_the_shop_have_their_own_picture(self):
        made = items()
        self.assertEqual(sorted(SLOTS + ('shop',)), sorted(made))
        self.assertEqual(len(made), len({frozenset(p.items()) for p in made.values()}))
        for key, pixels in made.items():
            self.assertGreater(len(pixels), 80, key)
            self.assertTrue(all(0 <= x < 32 and 0 <= y < 32 for x, y in pixels), key)


if __name__ == '__main__':
    unittest.main()
