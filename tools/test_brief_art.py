"""Run with python3 -m unittest discover -s tools. No Android device required."""
from pathlib import Path
import unittest
import xml.etree.ElementTree as ET

from brief_webp import validate

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "docs/brief"
RES = ROOT / "app/src/main/res"
ANDROID = "{http://schemas.android.com/apk/res/android}"


class ArtworkTest(unittest.TestCase):
    def test_launcher_layers_and_cut(self):
        source = ET.parse(ART / "launcher.svg")
        paths = [p.get("d") for p in source.findall(".//{*}g[@id='sunrise']/{*}path")]
        self.assertTrue(paths)
        for name in ("ic_launcher_foreground", "ic_launcher_monochrome", "ic_nowbrief"):
            drawable = ET.parse(RES / "drawable" / f"{name}.xml")
            self.assertEqual(paths, [p.get(ANDROID + "pathData") for p in drawable.findall(".//path")])
        cut = ET.parse(ART / "cuts/nowbrief.svg")
        self.assertEqual(" ".join(paths), cut.find("{*}path").get("d"))

    def test_line_art_has_matching_vectors_and_closed_cuts(self):
        for xml in (RES / "drawable").glob("ic_brief_*.xml"):
            with self.subTest(icon=xml.stem):
                name = xml.stem.removeprefix("ic_brief_")
                source = ART / "icons" / f"{name}.svg"
                if not source.exists():
                    source = ART / f"{xml.stem}.svg"
                path = ET.parse(source).find("{*}path")
                self.assertEqual(path.get("d"), ET.parse(xml).find("path").get(ANDROID + "pathData"))
                outline = ET.parse(ART / "cuts" / f"{name}.svg").find("{*}path")
                self.assertNotIn("stroke", outline.attrib)
                self.assertGreater(outline.get("d").count("M"), 0)
                self.assertEqual(outline.get("d").count("M"), outline.get("d").count("Z"))

    def test_night_intro_joins_the_preview_star_loop(self):
        try:
            from PIL import Image
        except ImportError:
            self.skipTest("Pillow is required to decode animated WebP")

        def frame(name, index):
            with Image.open(RES / "drawable-nodpi" / f"brief_motion_{name}.webp") as image:
                image.seek(image.n_frames - 1 if index == -1 else index)
                # Premultiply alpha to ignore RGB values in transparent pixels.
                return image.convert("RGBa").tobytes()

        self.assertTrue(frame("lock_night", -1) == frame("stars", 0),
                        "The night intro must settle on the preview's stars")

    def test_webp_format_and_timing(self):
        def check(name, width, height, seconds, loops):
            with self.subTest(animation=name):
                raw = (RES / "drawable-nodpi" / f"brief_{name}.webp").read_bytes()
                data = bytearray(raw)
                validate(data, width, height, seconds, loops)
                self.assertEqual(data, raw, "The final hold must end exactly on the loop boundary")

        for period in ("morning", "afternoon", "evening", "night"):
            check(f"flow_{period}", 1344, 364, 6, 0)
            check(f"motion_lock_{period}", 416, 416, 6, 1)
            check("motion_" + ("stars" if period == "night" else period), 416, 416, 4, 0)
