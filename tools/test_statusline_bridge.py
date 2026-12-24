import json
import os
import subprocess
import sys
import tempfile
import time
import unittest

HERE = os.path.dirname(os.path.abspath(__file__))
WINDOWS = os.name == 'nt'
SAMPLE = {
    'cwd': '/tmp/가짜 폴더', 'session_id': 'made-up',
    'rate_limits': {
        'five_hour': {'used_percentage': 42.5, 'resets_at': 1766480000},
        'seven_day': {'used_percentage': 7, 'resets_at': 1766900000},
    },
}
ORIGINAL = r'''
import sys
data = sys.stdin.buffer.read()
open(sys.argv[1], 'wb').write(data)
sys.stdout.buffer.write('모델 "A"  42%\n'.encode('utf-8'))
sys.exit(3)
'''


class BridgeTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory(prefix='bridge 시험 ')
        self.addCleanup(folder.cleanup)
        self.dir = folder.name
        self.target = os.path.join(self.dir, 'limits.json')
        self.received = os.path.join(self.dir, 'received.bin')
        self.script = os.path.join(self.dir, 'original.py')
        with open(self.script, 'w', encoding='utf-8') as fh:
            fh.write(ORIGINAL)

    def run_bridge(self, data, *command, target=None):
        if WINDOWS:
            shell = ['powershell', '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', os.path.join(HERE, 'statusline_bridge.ps1')]
        else:
            shell = ['sh', os.path.join(HERE, 'statusline_bridge.sh')]
        return subprocess.run([*shell, target or self.target, *command], input=data, capture_output=True, timeout=60)

    def original(self):
        return [sys.executable, self.script, self.received]

    def saved(self):
        with open(self.target, encoding='utf-8') as fh:
            return json.load(fh)

    def test_saves_only_limits(self):
        for text in (json.dumps(SAMPLE), json.dumps(SAMPLE, indent=2)):
            result = self.run_bridge(text.encode())
            self.assertEqual((result.returncode, result.stdout), (0, b''))
            saved = self.saved()
            self.assertLess(abs(saved.pop('at') - time.time()), 60)
            self.assertEqual(saved, SAMPLE['rate_limits'])

    def test_passes_original_output(self):
        data = json.dumps(SAMPLE, ensure_ascii=False).encode() + b'\n'
        result = self.run_bridge(data, *self.original())
        self.assertEqual(result.returncode, 3)
        self.assertEqual(result.stdout, '모델 "A"  42%\n'.encode())
        with open(self.received, 'rb') as fh:
            self.assertEqual(fh.read(), data)

    def test_missing_limits_keeps_file(self):
        with open(self.target, 'w', encoding='utf-8') as fh:
            fh.write('{"at": 1}')
        for text in ('{"cwd": "/tmp"}', '{"rate_limits": {"five_hour": null}}', 'not json', ''):
            self.assertEqual(self.run_bridge(text.encode()).returncode, 0, text)
            self.assertEqual(self.saved(), {'at': 1}, text)

    def test_unwritable_target(self):
        target = os.path.join(self.dir, 'missing', 'limits.json')
        result = self.run_bridge(json.dumps(SAMPLE).encode(), *self.original(), target=target)
        self.assertEqual((result.returncode, result.stdout), (3, '모델 "A"  42%\n'.encode()))


if __name__ == '__main__':
    unittest.main()
