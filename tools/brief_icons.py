"""Compile the project's SVG logo and single-stroke icons. No runtime SVG parser.

Run with Python 3, fonttools and skia-pathops. Keep centerlines for Android
and expand the strokes into closed, welded outlines for cutting machines.
"""
from pathlib import Path
import xml.etree.ElementTree as ET

import pathops
from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.svgLib.path import parse_path

ROOT = Path(__file__).resolve().parents[1]
ART = ROOT / "docs/brief"
DRAWABLE = ROOT / "app/src/main/res/drawable"
CUTS = ART / "cuts"
SVG = "http://www.w3.org/2000/svg"
ANDROID = "http://schemas.android.com/apk/res/android"


def cut(name, view, path):
    if path.count("M") != path.upper().count("Z") or not path:
        raise ValueError(f"Open contours in {name}")
    (CUTS / f"{name}.svg").write_text(
        f'<svg xmlns="{SVG}" viewBox="0 0 {view} {view}">\n'
        f'  <path fill="#000000" fill-rule="nonzero" d="{path}"/>\n'
        '</svg>\n'
    )


def outline(path, width):
    shape = pathops.Path()
    parse_path(path, shape.getPen())
    # Skia's stroke tolerance is in device pixels. Work at 64x for smooth
    # small-radius corners and arcs, then emit coordinates in the 24-unit view.
    shape = shape.transform(64, 0, 0, 64, 0, 0)
    shape.stroke(width * 64, pathops.LineCap.ROUND_CAP, pathops.LineJoin.ROUND_JOIN, 4)
    shape.convertConicsToQuads(.025)
    shape.simplify()
    shape.convertConicsToQuads(.025)
    pen = SVGPathPen(None, ntos=lambda n: f"{n/64:.4f}".rstrip("0").rstrip("."))
    shape.draw(pen)
    return pen.getCommands()


def icon(source):
    svg = ET.parse(source).getroot()
    (path,) = svg.findall("{*}path")
    style = {**svg.attrib, **path.attrib}
    if (style["viewBox"] != "0 0 24 24" or style["fill"] != "none"
            or style["stroke-linecap"] != "round" or style["stroke-linejoin"] != "round"):
        raise ValueError(f"Unsupported line art in {source}")
    name = source.stem.removeprefix("ic_brief_")
    data = path.attrib["d"]
    width = style["stroke-width"]
    (DRAWABLE / f"ic_brief_{name}.xml").write_text(
        f'<vector xmlns:android="{ANDROID}"\n'
        '    android:width="24dp" android:height="24dp"\n'
        '    android:viewportWidth="24" android:viewportHeight="24">\n'
        f'    <path android:strokeColor="#FFFFFFFF" android:strokeWidth="{width}"\n'
        '        android:strokeLineCap="round" android:strokeLineJoin="round"\n'
        f'        android:pathData="{data}" />\n'
        '</vector>\n'
    )
    cut(name, 24, outline(data, float(width)))


def launcher():
    svg = ET.parse(ART / "launcher.svg").getroot()
    paths = svg.findall("{*}g[@id='sunrise']/{*}path")
    cut("nowbrief", 100, " ".join(p.attrib["d"] for p in paths))
    for name, dp, view in (("ic_launcher_foreground", 108, 150),
                           ("ic_launcher_monochrome", 108, 150),
                           ("ic_nowbrief", 24, 120)):
        offset = (view - 100) // 2
        xml = ['<!-- Modified by Gianeuz for Brief Insight (2026). See NOTICE. -->',
               f'<vector xmlns:android="{ANDROID}"',
               f'    android:width="{dp}dp"', f'    android:height="{dp}dp"',
               f'    android:viewportWidth="{view}"', f'    android:viewportHeight="{view}">',
               f'    <group android:translateX="{offset}" android:translateY="{offset}">']
        for path in paths:
            opacity = float(path.get("opacity", "1"))
            alpha = "" if opacity == 1 or name.endswith("monochrome") else f"{round(255 * opacity):02X}"
            xml.extend(['        <path', f'            android:fillColor="#{alpha}FFFFFF"',
                        f'            android:pathData="{path.get("d")}" />'])
        (DRAWABLE / f"{name}.xml").write_text("\n".join(xml + ['    </group>', '</vector>', '']))

    gradient = svg.find(".//{*}linearGradient")
    stops = "\n".join(
        f'                <item android:offset="{s.get("offset")}" android:color="{s.get("stop-color")}" />'
        for s in gradient
    )
    (DRAWABLE / 'ic_launcher_background.xml').write_text(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- Modified by Gianeuz for Brief Insight (2026). See NOTICE. -->
<vector xmlns:android="{ANDROID}"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="150"
    android:viewportHeight="150">
    <path android:pathData="{svg.find('{*}path').get('d')}">
        <aapt:attr name="android:fillColor">
            <gradient
                android:startX="{gradient.get('x1')}" android:startY="{gradient.get('y1')}"
                android:endX="{gradient.get('x2')}" android:endY="{gradient.get('y2')}"
                android:type="linear">
{stops}
            </gradient>
        </aapt:attr>
    </path>
</vector>
''')


if __name__ == "__main__":
    CUTS.mkdir(exist_ok=True)
    launcher()
    for source in sorted((ART / "icons").glob("*.svg")) + sorted(ART.glob("ic_brief_*.svg")):
        icon(source)
