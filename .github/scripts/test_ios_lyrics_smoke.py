import re
import tempfile
from pathlib import Path
import unittest

import ios_lyrics_smoke as smoke


class FixtureReadinessTests(unittest.TestCase):
    def wait_for(self, case, markers):
        with tempfile.TemporaryDirectory() as directory:
            log = Path(directory) / "console.log"
            log.write_text("\n".join(markers) + "\n", encoding="utf-8")
            return smoke.wait_ready(case, log, lambda: True, timeout=0.2)

    def test_each_configured_layout_becomes_ready(self):
        for case, stages in smoke.CASES.items():
            with self.subTest(case=case):
                follow = f"{smoke.MARKER}:FOLLOW_SETTLED:{case}"
                ready = f"{smoke.MARKER}:READY:{case}:" + ":".join(stages)
                self.assertEqual(self.wait_for(case, [follow, ready]), ready)

    def test_wrong_case_and_layout_are_rejected(self):
        case = "romanized-off"
        follow = f"{smoke.MARKER}:FOLLOW_SETTLED:{case}"
        for suffix in [
            "romanized-on:none:phonetic",
            "romanized-off:none:phonetic",
            "romanized-off:none:phonetic-hidden-extra",
        ]:
            with self.subTest(suffix=suffix):
                with self.assertRaisesRegex(smoke.SmokeError, "Wrong case or visual layout"):
                    self.wait_for(case, [follow, f"{smoke.MARKER}:READY:{suffix}"])

    def test_readiness_requires_initial_follow_to_settle(self):
        ready = f"{smoke.MARKER}:READY:timed-cover:decoded:timed"
        with self.assertRaisesRegex(smoke.SmokeError, "before initial lyric follow settled"):
            self.wait_for("timed-cover", [ready])

    def test_embedded_or_suffixed_tokens_are_not_markers(self):
        ready = f"{smoke.MARKER}:READY:timed-cover:decoded:timed"
        for text in ["prefix" + ready, ready + ":extra"]:
            with self.subTest(text=text):
                self.assertEqual(smoke.fixture_markers(text.encode("ascii")), [])


class VersionAlignmentTests(unittest.TestCase):
    """iOS 版本号必须跟 Android defaultConfig 一致：发版两边说同一句话。"""

    def test_ios_version_matches_android_default_config(self):
        root = Path(__file__).resolve().parents[2]
        gradle = (root / "app" / "build.gradle.kts").read_text(encoding="utf-8")
        start = gradle.index("defaultConfig {")
        depth = 0
        block_lines = []
        for line in gradle[start:].splitlines():
            block_lines.append(line)
            depth += line.count("{") - line.count("}")
            if depth == 0:
                break
        block = "\n".join(block_lines)
        name = re.search(r'versionName\s*=\s*"([^"]+)"', block)
        code = re.search(r"versionCode\s*=\s*(\d+)", block)
        self.assertIsNotNone(name, "app/build.gradle.kts defaultConfig 里找不到 versionName")
        self.assertIsNotNone(code, "app/build.gradle.kts defaultConfig 里找不到 versionCode")
        project = (root / "iosApp" / "project.yml").read_text(encoding="utf-8")
        marketing = re.search(r'MARKETING_VERSION:\s*"([^"]+)"', project)
        build = re.search(r'CURRENT_PROJECT_VERSION:\s*"([^"]+)"', project)
        self.assertIsNotNone(marketing, "iosApp/project.yml 里找不到 MARKETING_VERSION")
        self.assertIsNotNone(build, "iosApp/project.yml 里找不到 CURRENT_PROJECT_VERSION")
        self.assertEqual(marketing.group(1), name.group(1), "iOS MARKETING_VERSION 与 Android versionName 不一致")
        self.assertEqual(build.group(1), code.group(1), "iOS CURRENT_PROJECT_VERSION 与 Android versionCode 不一致")


if __name__ == "__main__":
    unittest.main()
