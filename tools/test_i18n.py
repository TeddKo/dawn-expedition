import copy
import os
import re
import unittest

from build_dex import ROOT, pages
from i18n import HANGUL, LANGS, check, load, source


class I18nTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.src = source()
        cls.data = {lang: load(f'i18n/{lang}.json') for lang in LANGS}

    def errors(self, change):
        data = copy.deepcopy(self.data['en'])
        change(data)
        return check(self.src, data)

    def test_data_is_valid(self):
        for lang in LANGS:
            with self.subTest(lang):
                self.assertEqual(check(self.src, self.data[lang]), [])

    def test_errors(self):
        first, second = 'pet.moru.name1', 'pet.solbi.name1'
        cases = {
            '빠진 키': lambda d: d['text'].pop(first),
            '쓰지 않는 키': lambda d: d['text'].update(extra='x'),
            '쓰지 않는 이름': lambda d: d['names'].update(extra='x'),
            '빈 글': lambda d: d['text'].update({first: ' '}),
            '자리표': lambda d: d['text'].update({'gen.hint.LandCleared.0': 'Smoke'}),
            '숫자': lambda d: d['text'].update({'pet.moru.s1.effect': '13% shield'}),
            '한글': lambda d: d['text'].update({first: '모루'}),
            '겹치는 이름': lambda d: d['text'].update({first: d['text'][second]}),
        }
        for word, change in cases.items():
            with self.subTest(word):
                self.assertTrue(any(word in e for e in self.errors(change)), self.errors(change))

    def test_name_has_one_place(self):
        data = copy.deepcopy(self.data['en'])
        data['names']['belmor'] = 'Renamed'
        self.assertEqual(check(self.src, data), [])

    def test_pages(self):
        made = pages()
        for path, text in made.items():
            with self.subTest(path):
                with open(os.path.join(ROOT, 'dex', path), encoding='utf-8') as f:
                    self.assertEqual(f.read(), text, 'python3 tools/build_dex.py를 다시 실행할 것')
                for link in re.findall(r'\]\(([^)#]+)\)|src="([^"]+)"', text):
                    target = os.path.normpath(os.path.join(ROOT, 'dex', os.path.dirname(path), ''.join(link)))
                    self.assertTrue(os.path.exists(target) and target.startswith(os.path.join(ROOT, 'dex') + os.sep), target)
                if path.split('/')[0] in LANGS:
                    self.assertIsNone(HANGUL.search(text.replace('한국어', '')))


if __name__ == '__main__':
    unittest.main()
