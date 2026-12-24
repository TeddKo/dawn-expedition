import sys
import tempfile
import unittest
from pathlib import Path

import smoke


@unittest.skipIf(sys.platform == "win32", "dmg는 macOS에서만 만들고, Windows의 symlink는 권한이 필요함")
class DmgLayout(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.mount = Path(folder.name)
        (self.mount / "DawnExpedition.app").mkdir()

    def test_needs_applications_shortcut(self):
        with self.assertRaisesRegex(SystemExit, "Applications"):
            smoke.check_shortcut(self.mount)

    def test_a_real_folder_is_not_a_shortcut(self):
        (self.mount / "Applications").mkdir()
        with self.assertRaisesRegex(SystemExit, "Applications"):
            smoke.check_shortcut(self.mount)

    def test_shortcut_to_applications(self):
        (self.mount / "Applications").symlink_to("/Applications")
        smoke.check_shortcut(self.mount)


class Notices(unittest.TestCase):
    def test_needs_licenses_and_java_legal_files(self):
        with tempfile.TemporaryDirectory() as folder:
            with self.assertRaisesRegex(SystemExit, "THIRD-PARTY-NOTICES"):
                smoke.check_notices(Path(folder) / "resources", Path(folder) / "runtime")


if __name__ == "__main__":
    unittest.main()
