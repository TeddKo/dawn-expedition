import tempfile
import unittest
from pathlib import Path

import release


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        folder = tempfile.TemporaryDirectory()
        self.addCleanup(folder.cleanup)
        self.folder = Path(folder.name)
        (self.folder / "main" / "dmg").mkdir(parents=True)
        (self.folder / "main" / "dmg" / "DawnExpedition-1.2.0.dmg").write_bytes(b"abc")
        self.out = self.folder / "out"

    def collect(self, version="1.2.0", suffix="-macos-arm64.dmg"):
        return release.collect(version, suffix, self.folder / "main", self.out)

    def test_installer_gets_the_name_the_app_looks_for(self):
        self.assertEqual("DawnExpedition-1.2.0-macos-arm64.dmg", self.collect().name)

    def test_bad_version_suffix_or_count_is_refused(self):
        for version in ("v1.2.0", "0.1.0", "1.2", "1.2.0-rc1", "1.2.0;ls"):
            with self.assertRaises(ValueError):
                self.collect(version)
        with self.assertRaises(ValueError):
            self.collect(suffix="-linux.deb")
        with self.assertRaises(ValueError):
            self.collect(suffix="-windows-x64.msi")

    def test_sums_list_every_file_once_and_not_themselves(self):
        self.collect()
        (self.out / "LICENSE").write_bytes(b"")
        release.write_sums(self.out)
        release.write_sums(self.out)
        self.assertEqual(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
            "  DawnExpedition-1.2.0-macos-arm64.dmg\n",
            (self.out / release.SUMS).read_text().splitlines(keepends=True)[0],
        )
        self.assertEqual(2, len((self.out / release.SUMS).read_text().splitlines()))

    def test_updater_knows_the_same_names(self):
        kotlin = Path(__file__).parent.parent / "desktopApp/src/main/kotlin/dawn/desktop/update"
        source = (kotlin / "UpdateLogic.kt").read_text(encoding="utf-8")
        self.assertIn(release.SUMS, source)
        self.assertIn('"-macos-${if (arm) "arm64" else "x64"}.dmg"', source)
        self.assertIn('"-windows-x64.msi"', source)


if __name__ == "__main__":
    unittest.main()
