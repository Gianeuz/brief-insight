"""Generate the NowBrief SVGs and Android VectorDrawables with Cairo and Pango.

Run with Python 3, python3-gi, python3-gi-cairo, gir1.2-pango-1.0 and fonts-lato.
Lato's glyphs are outlined at build time, so the host's font settings cannot
change a label's spacing or cause a line break.
"""
from pathlib import Path
import cairo
import gi

gi.require_version("Pango", "1.0")
gi.require_foreign("cairo")
gi.require_version("PangoCairo", "1.0")
from gi.repository import Pango, PangoCairo

ROOT = Path(__file__).resolve().parents[1]
SVG = ROOT / "docs" / "brief"
DRAWABLE = ROOT / "app/src/main/res/drawable"
SVG.mkdir(exist_ok=True)
TEXT_SCALE = 0.90
# Greeting, greeting gradient, highlight gradient, sunrise gradient.
THEMES = {
    "morning": ("Morning brief", ("5B8FF7", "88D6C6"), ("547DCA", "478EA8"),
                ("0878FA", "18AEFF", "2BDEFA")),
    "afternoon": ("Midday brief", ("6CB87D", "C9BE77"), ("6CB87D", "C9BE77"),
                  ("FFD553", "20B4CC", "00B9C7")),
    "evening": ("Evening brief", ("7D82E6", "9E638D"), ("7D82E6", "9E638D"),
                ("8434FF", "EC71F6", "FFD698")),
    "night": ("Late night recap", ("3754BA", "7A57B8"), ("5A6BA8", "6F7A99"),
              ("8434FF", "EC71F6", "FFD698")),
}


def num(value):
    return f"{value:.2f}".rstrip("0").rstrip(".") or "0"


def lettering(words, size, weight, center_y, left=None, scale=TEXT_SCALE):
    # Use visible ink, not font leading. Weight the cap line and baseline
    # more than the narrow tails on 'g', 'y' and 'p'.
    ctx = cairo.Context(cairo.RecordingSurface(cairo.CONTENT_ALPHA, None))
    opts = cairo.FontOptions()
    opts.set_hint_metrics(cairo.HINT_METRICS_OFF)
    opts.set_hint_style(cairo.HINT_STYLE_NONE)
    ctx.set_font_options(opts)
    layout = PangoCairo.create_layout(ctx)
    layout.get_context().set_round_glyph_positions(False)
    font = Pango.FontDescription.from_string("Lato " + weight)
    font.set_absolute_size(size * Pango.SCALE)
    layout.set_font_description(font)
    layout.set_text(words, -1)
    PangoCairo.layout_path(ctx, layout)
    x1, y1, x2, y2 = ctx.path_extents()
    baseline = layout.get_baseline() / Pango.SCALE
    width = x2 - x1
    # Center in the remaining capsule with a slight pull toward the badge.
    start = left if left is not None else min(125, 224 - width / 2)
    assert 80 <= start and start + width <= 346, (words, start, width)
    dx = start - x1
    dy = center_y - (y1 + baseline) / 2 - (y2 - baseline) * 0.25
    # Scale around the original optical center. Both highlight lines share
    # one anchor so their left edges and line spacing stay proportional.
    anchor = (start + width / 2 if left is None else 218, 52)
    offsets = (dx, dy)
    def coordinate(p, axis):
        return num(anchor[axis] + scale * (p + offsets[axis] - anchor[axis]))

    path = []
    for op, pts in ctx.copy_path():
        if op == cairo.PATH_MOVE_TO and pts == (0, 0):
            continue
        path.append("MLCZ"[op] + " ".join(coordinate(p, i % 2)
                                          for i, p in enumerate(pts)))
    return "".join(path)


def spark(x, y, w, h):
    return (f"M{x} {y-h} C{x+w*.25} {y-h*.31} {x+w*.4} {y-h*.2} {x+w} {y} "
            f"C{x+w*.4} {y+h*.2} {x+w*.25} {y+h*.31} {x} {y+h} "
            f"C{x-w*.25} {y+h*.31} {x-w*.4} {y+h*.2} {x-w} {y} "
            f"C{x-w*.4} {y-h*.2} {x-w*.25} {y-h*.31} {x} {y-h}Z")


def badge(colors):
    return [
        ("M52 20A32 32 0 1 0 52 84A32 32 0 1 0 52 20Z", (52, 20, 52, 84, colors)),
        ("M32 50H34A18 18 0 0 1 70 50H72A2.4 2.4 0 0 1 72 54.8H32A2.4 2.4 0 0 1 32 50Z", "FFFFFF"),
        ("M38 59H66A2.1 2.1 0 0 1 66 63.2H38A2.1 2.1 0 0 1 38 59Z "
         "M47 67H57A2.1 2.1 0 0 1 57 71.2H47A2.1 2.1 0 0 1 47 67Z", "B5FFFFFF"),
    ]


def write(name, paths, icon=False, motion=None, width=384, height=104):
    if icon:
        width, height = 64, 64
    view = f"0 0 {width} {height}"
    xml = ['<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    xmlns:aapt="http://schemas.android.com/aapt"',
           f'    android:width="{width}dp" android:height="{height}dp"',
           f'    android:viewportWidth="{width}" android:viewportHeight="{height}">']
    svg = [f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{view}">']
    if icon:
        xml.append('  <group android:translateX="-20" android:translateY="-20">')
        svg.append('  <g transform="translate(-20 -20)">')
    for i, (path, fill) in enumerate(paths):
        if isinstance(fill, str):
            opacity = int(fill[:2], 16) / 255 if len(fill) == 8 else 1
            line = ' android:strokeColor="#33152854" android:strokeWidth="0.6"' if fill == "text" else ""
            color = "FFFFFF" if line else fill
            xml.append(f'    <path android:fillColor="#{color}"{line} android:pathData="{path}"/>')
            stroke = ' stroke="#152854" stroke-opacity=".2" stroke-width=".6"' if line else ""
            svg.append(f'    <path fill="#{color[-6:]}" opacity="{num(opacity)}"{stroke} d="{path}"/>')
        else:
            x, y, u, v, colors = fill
            xml.extend([f'    <path android:pathData="{path}">',
                        '        <aapt:attr name="android:fillColor">',
                        f'            <gradient android:startX="{x}" android:startY="{y}" android:endX="{u}" android:endY="{v}">'])
            svg.append(f'    <linearGradient id="g{i}" gradientUnits="userSpaceOnUse" x1="{x}" y1="{y}" x2="{u}" y2="{v}">')
            for j, color in enumerate(colors):
                offset = num(j / (len(colors) - 1))
                xml.append(f'                <item android:offset="{offset}" android:color="#{color}"/>')
                svg.append(f'        <stop offset="{offset}" stop-color="#{color}"/>')
            xml.extend(['            </gradient>', '        </aapt:attr>', '    </path>'])
            svg.extend(['    </linearGradient>', f'    <path fill="url(#g{i})" d="{path}"/>'])
    if icon:
        xml.append("  </group>")
        svg.append("  </g>")
    if motion:
        # Keep the lettering and gradient in a vector layer. The animated
        # 104-unit square is confined to the icon column at the left.
        import xml.etree.ElementTree as ET
        android = "http://schemas.android.com/apk/res/android"
        ET.register_namespace("android", android)
        ET.register_namespace("aapt", "http://schemas.android.com/aapt")
        background = ET.fromstring("\n".join(xml + ["</vector>"]))
        for child, (_, fill) in zip(list(background)[1:], paths[1:]):
            if fill != "text":
                background.remove(child)
        layers = ET.Element("layer-list")
        ET.SubElement(layers, "item").append(background)
        item = ET.SubElement(layers, "item", {
            f"{{{android}}}width": "104dp", f"{{{android}}}height": "104dp",
            f"{{{android}}}gravity": "left|center_vertical"})
        ET.SubElement(item, "animated-image", {
            f"{{{android}}}src": "@drawable/brief_motion_" + motion,
            f"{{{android}}}autoStart": "true", f"{{{android}}}repeatCount": "infinite"})
        ET.indent(layers, "    ")
        (DRAWABLE / f"{name}_animated.xml").write_text(ET.tostring(layers, encoding="unicode") + "\n")
    (DRAWABLE / f"{name}.xml").write_text("\n".join(xml + ["</vector>", ""]))
    (SVG / f"{name}.svg").write_text("\n".join(svg + ["</svg>", ""]))


for period, (title, primary, secondary, colors) in THEMES.items():
    if period != "night":  # Night has a separate home badge.
        write(f"brief_badge_{period}", badge(colors), icon=True)
    for detail in (False, True):
        gradient = secondary if detail else primary
        paths = [("M52 0H332A52 52 0 0 1 332 104H52A52 52 0 0 1 52 0Z", (0, 52, 384, 52, gradient))]
        stars = period == "night" or (detail and period == "morning")
        if stars:
            paths.extend([(spark(56, 52, 22, 26), (34, 52, 78, 52, ("139DFF", "1353EA"))),
                          (spark(34, 60, 12, 15), (22, 60, 46, 60, ("02D7FF", "197AFF"))),
                          (spark(38, 29, 6, 8), "10B9EC"), (spark(71, 73, 6, 8), "1166F7")])
        else:
            paths.extend(badge(colors))
        if period == "night" and not detail:
            write("brief_badge_stars", paths[1:], icon=True)
        if detail:
            paths.extend([(lettering("Now Brief", 29, "Bold", 36, 114), "text"),
                          (lettering("Get today’s highlight", 23, "Semibold", 68, 114), "text")])
        else:
            paths.append((lettering(title, 32, "Bold", 52), "text"))
        motion = "stars" if stars else period
        write(f"brief_{period}_" + ("highlight" if detail else "greeting"), paths, motion=motion)

# Contact sheet for comparing baselines and margins without changing the phone's clock.
sheet = ['<svg xmlns="http://www.w3.org/2000/svg" width="1040" height="612" viewBox="0 0 1040 612">',
         '  <rect width="1040" height="612" fill="#10131A"/>']
for row, period in enumerate(THEMES):
    for column, state in enumerate(("greeting", "highlight")):
        item = (SVG / f"brief_{period}_{state}.svg").read_text()
        item = item.replace('<svg ', f'<svg x="{16 + column * 511}" y="{14 + row * 149}" width="490" height="133" ')
        prefix = f"{period}-{state}-"
        sheet.append(item.replace('id="g', f'id="{prefix}g').replace('url(#g', f'url(#{prefix}g'))
(SVG / "preview.svg").write_text("\n".join(sheet + ["</svg>", ""]))


# Keep the label dark on a soft tint of each period's badge.
HOME_BACKGROUNDS = {
    "morning": ("9CC8FF", "B4E3FB", "D2FFF7"),
    "afternoon": ("C9FBEA", "F0F3DA", "FFE3BC"),
    "evening": ("CDBDFF", "F3C7F0", "FFD9C1"),
    "night": ("96B4FF", "B7BAFF", "D6C7FF"),
}
for period, theme in THEMES.items():
    name = "brief_home" if period == "night" else f"brief_home_{period}"
    colors = ("5112E7", "3846FA", "3569FF") if period == "night" else theme[3]
    # Nearly concentric badge with the left cap. Allow a little more room
    # at the flat text edge and lift the label to balance the lowercase ink.
    write(name, [
        ("M52.5 0H179.5A52.5 52.5 0 0 1 179.5 105H52.5A52.5 52.5 0 0 1 52.5 0Z",
         (0, 52, 232, 52, HOME_BACKGROUNDS[period])),
        ("M54 18.5A34 34 0 1 0 54 86.5A34 34 0 1 0 54 18.5Z",
         (54, 18.5, 54, 86.5, colors)),
        ("M35.5 51H37.5A16.5 16.5 0 0 1 70.5 51H72.5A2 2 0 0 1 72.5 55H35.5A2 2 0 0 1 35.5 51Z", "FFFFFF"),
        ("M41 59H67A1.9 1.9 0 0 1 67 62.8H41A1.9 1.9 0 0 1 41 59Z "
         "M49 66.5H59A1.9 1.9 0 0 1 59 70.3H49A1.9 1.9 0 0 1 49 66.5Z", "93FFFFFF"),
        (lettering("Now brief", 22.5, "Bold", 51.6, 100, scale=1), "050A10"),
    ], width=232, height=105)
