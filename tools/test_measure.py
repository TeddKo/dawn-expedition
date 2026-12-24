import unittest

from measure import parse_cpu_time, summarize


class MeasureTest(unittest.TestCase):
    def test_parse(self):
        self.assertEqual(parse_cpu_time('1:02.50'), 62.5)
        self.assertEqual(parse_cpu_time('2:00:01'), 7201)

    def test_summary(self):
        r = summarize([(0, 10.0, 180), (60, 10.3, 200), (120, 10.9, 220)])
        self.assertEqual(r, {'cpu_percent': 0.75, 'mb_max': 220, 'mb_last': 220, 'ok': True})
        self.assertFalse(summarize([(0, 0, 100), (60, 0.6, 100)])['ok'])
        self.assertFalse(summarize([(0, 0, 100), (60, 0.1, 250)])['ok'])


if __name__ == '__main__':
    unittest.main()
