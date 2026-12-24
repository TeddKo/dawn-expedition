import tempfile
import unittest
import zipfile
from pathlib import Path

import notices

SKIKO = f"org.jetbrains.skiko:skiko-awt:{notices.SKIKO}"


class Render(unittest.TestCase):
    def test_a_dependency_without_a_notice_fails(self):
        with self.assertRaisesRegex(SystemExit, "com.example:new:1.0"):
            notices.render([(SKIKO, None), ("com.example:new:1.0", None)])

    def test_another_skiko_needs_its_native_notices_again(self):
        with self.assertRaisesRegex(SystemExit, "Skiko"):
            notices.render([("org.jetbrains.skiko:skiko-awt:999.0", None)])

    def test_lists_versions_and_the_texts_that_binaries_must_reproduce(self):
        text = notices.render([(SKIKO, None), ("org.jetbrains.kotlin:kotlin-stdlib:2.4.21", None)])
        for needed in (
            "org.jetbrains.kotlin:kotlin-stdlib:2.4.21",
            "Stephen Colebourne",
            "Independent JPEG Group",
            "Adobe Systems Incorporated",
            "The FreeType Project",
            "UNICODE LICENSE",
            "The ANGLE Project Authors",
            "Classpath Exception",
        ):
            self.assertIn(needed, text)

    def test_includes_notice_files_from_jars(self):
        with tempfile.TemporaryDirectory() as folder:
            jar = Path(folder) / "a.jar"
            with zipfile.ZipFile(jar, "w") as archive:
                archive.writestr("META-INF/NOTICE.txt", "Copyright Jar Notice")
            self.assertIn("Copyright Jar Notice", notices.render([(SKIKO, jar)]))


if __name__ == "__main__":
    unittest.main()
