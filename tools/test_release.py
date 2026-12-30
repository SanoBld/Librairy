#!/usr/bin/env python3
"""python3 tools/test_release.py"""
import unittest

from release import Refused, notes, pending, resolve

TAGS = {"v1.0.0", "v1.0.1"}
PUSH = {"GITHUB_REF_TYPE": "branch"}


def log(*headings):
    return "# Changelog\n<!-- ## v9.9.9 -->\n" + "".join(f"## {h}\ntext of {h}\n" for h in headings)


class ReleaseTest(unittest.TestCase):
    def test_one_app_alone(self):
        out = resolve(PUSH, log("Clock v1.0.2", "v1.0.1"), TAGS)
        self.assertEqual(("clock-v1.0.2", "1.0.2", "clock:Horloge"), (out["tag"], out["version"], out["apps"]))

    def test_every_app(self):
        out = resolve(PUSH, log("v1.1.0", "v1.0.1"), TAGS)
        self.assertEqual("v1.1.0", out["tag"])
        self.assertEqual(7, len(out["apps"].split()))

    def test_nothing_new(self):
        for headings in (("v1.0.1",), ("Next version", "Clock v1.0.2", "v1.0.1")):
            self.assertIn("reason", resolve(PUSH, log(*headings), TAGS))

    def test_several_apps_oldest_first(self):
        text = log("Map v1.0.3", "Horloge v1.0.2", "v1.0.1", "v1.0.0")
        self.assertEqual([("clock", "1.0.2"), ("maps", "1.0.3")], pending(text, TAGS))
        self.assertEqual([("maps", "1.0.3")], pending(text, TAGS | {"clock-v1.0.2"}))

    def test_number_has_to_go_up(self):
        for heading, tags in (("Clock v1.0.1", TAGS), ("Clock v1.0.2", TAGS | {"clock-v1.0.2-beta", "clock-v1.0.3"}),
                              ("v1.0.2", TAGS | {"clock-v1.0.2"}), ("Toaster v1.0.2", TAGS), ("v0.9.0", {"v1.0.1"})):
            with self.assertRaises(Refused, msg=heading):
                resolve(PUSH, log(heading, "v1.0.1"), tags)
        # another app's number does not matter
        self.assertEqual("maps-v1.0.2", resolve(PUSH, log("Map v1.0.2", "v1.0.1"), TAGS | {"clock-v1.5.0"})["tag"])

    def test_by_hand_and_by_tag(self):
        out = resolve({"IN_VERSION": "1.0.2", "IN_APP": "clock", "IN_PRERELEASE": "true",
                       "GITHUB_REF_TYPE": "branch"}, "", TAGS)
        self.assertEqual(("clock-v1.0.2-beta", "true", "false"), (out["tag"], out["prerelease"], out["chain"]))
        tag = {"GITHUB_REF_TYPE": "tag", "GITHUB_REF_NAME": "weather-v1.0.2"}
        self.assertEqual("weather:Meteo", resolve(tag, "", TAGS | {"weather-v1.0.2"})["apps"])

    def test_notes(self):
        text = log("Clock v1.0.2", "v1.0.1")
        self.assertEqual("text of Clock v1.0.2", notes(text, "clock-v1.0.2"))
        self.assertEqual("text of v1.0.1", notes(text, "v1.0.1"))


if __name__ == "__main__":
    unittest.main()
