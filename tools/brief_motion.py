"""Build transparent 60 fps animated icon layers from the existing SVG palette.

Run after brief_vectors.py. Requires PyGObject with librsvg, and FFmpeg with
libwebp_anim. Only the small badge is decoded during playback in System UI.
"""
from math import cos, pi, sqrt
from pathlib import Path
from brief_webp import FPS, encode_webp
import xml.etree.ElementTree as ET
import gi

gi.require_version("Rsvg", "2.0")
gi.require_version("GdkPixbuf", "2.0")
from gi.repository import GdkPixbuf, Rsvg

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/res/drawable-nodpi"
OUT.mkdir(exist_ok=True)
# A 104dp badge at xxxhdpi. Sample at twice the target on each axis so
# thin glints and fractional translations have accurate alpha coverage.
SIDE = 104 * 4


def pulse(t, start, peak, release, end):
    if t <= start or t >= end:
        return 0
    if peak <= t <= release:
        return 1
    p = (t - start) / (peak - start) if t < peak else (end - t) / (end - release)
    return (1 - cos(pi * p)) / 2


def layer(path, x, y, scale, angle=0, dy=0, opacity=1):
    return (f'<g opacity="{opacity}" transform="translate({x} {y+dy}) rotate({angle}) '
            f'scale({scale}) translate({-x} {-y})">{path}</g>')


def stars(t, shapes):
    # Anchor, delay, expansion and spin for each of the four stars.
    timing = [(56, 52, .35, .13, 10), (34, 60, .08, .26, -14),
              (38, 29, .66, .38, 18), (71, 73, .96, .37, -15)]
    for i, (x, y, delay, size, spin) in enumerate(timing):
        k = pulse(t - delay, 0, .5, .52, 1.35)
        yield layer(shapes[i], x, y, 1 + size*k, spin*k, -k*(1.6 if i == 0 else 1))


def sunrise(t, shapes):
    glow = pulse(t, .05, .99, 1.1, 2.32)
    rise = pulse(t, .06, .98, 1.27, 2.32)
    glint = pulse(t, .52, 1.04, 1.15, 1.82)
    yield layer(shapes[0], 52, 52, 1 + .038*glow)
    yield (f'<path transform="translate(52 50) scale(1 {1+.27*rise}) translate(-52 -50)" '
           'fill="white" d="M34 50A18 18 0 0 1 70 50Z"/>')
    yield '<rect x="29.6" y="49.9" width="44.8" height="4.9" rx="2.45" fill="white"/>'
    for i, (y, w, shrink) in enumerate([(59, 32.2, .24), (67, 14.2, .34)]):
        k = pulse(t - .32*i, .25, .92, 1.06, 2.27)
        width = w * (1 - k*shrink)
        yield (f'<rect x="{52-width/2}" y="{y+k*1.1}" width="{width}" height="4.2" '
               f'rx="2.1" fill="white" opacity="{.71+.29*k}"/>')
    yield f'<circle cx="52" cy="52" r="32" fill="url(#glow)" opacity="{.19*glow}"/>'
    yield layer('<path fill="white" d="M72 28Q72.6 33.4 77 34Q72.6 34.6 72 40Q71.4 34.6 67 34Q71.4 33.4 72 28"/>',
                72, 34, .9+.18*glint, 12*glint, -2*glint, glint)
    yield layer('<path fill="white" d="M31 35Q31.5 38.5 34.5 39Q31.5 39.5 31 43Q30.5 39.5 27.5 39Q30.5 38.5 31 35"/>',
                31, 39, .95, 0, -2*glint, .94*pulse(t, .86, 1.29, 1.33, 1.94))


def clouds(t, shapes):
    phase = 2 * pi * t / 4
    lift = (1 - cos(phase)) / 2
    yield shapes[0]
    # Reveal more of the round sun as the cloud drifts away.
    rise = 3.75 * lift - 1.375
    half_width = sqrt(18**2 - rise**2)
    yield (f'<circle cx="52" cy="{39-rise}" r="18" fill="url(#glow)" opacity="{.15*lift}"/>')
    yield (f'<path fill="white" d="M{52-half_width} 50A18 18 0 {int(rise > 0)} 1 {52+half_width} 50Z"/>')
    yield '<rect x="29.6" y="49.9" width="44.8" height="4.9" rx="2.45" fill="white"/>'
    for i, (y, width) in enumerate(((59, 32.2), (67, 14.2))):
        wave = (1 - cos(phase - .175 - i * .825)) / 2
        span = width * (1 - (.15 + .04 * i) * wave)
        yield (f'<rect x="{52-span/2}" y="{y + .5 * wave}" width="{span}" height="4.2" '
               f'rx="2.1" fill="white" opacity="{.73 + .125 * wave}"/>')
    dx = -4.75 * cos(phase)
    yield (f'<path transform="translate({dx} {-.75 * lift})" fill="#eff9ff" '
           'd="M54 54a5 5 0 0 1 0-10a8 8 0 0 1 15 1a4.5 4.5 0 0 1 0 9Z"/>')


def sunset(t, shapes):
    # Move a circular sun behind the horizon without flattening the disc.
    phase = 2 * pi * t / 4
    drop = 6 * (1 - cos(phase))
    half_width = sqrt(18**2 - drop**2)
    yield shapes[0]
    yield (f'<path fill="white" d="M{52-half_width} 50A18 18 0 0 1 {52+half_width} 50Z"/>')
    yield '<rect x="29.6" y="49.9" width="44.8" height="4.9" rx="2.45" fill="white"/>'
    # The two reflection bars share one SVG path. Keep their thickness
    # constant and let the reflection follow the sun with a small delay.
    ripple = (1 - cos(phase - .45)) / 2
    yield (f'<g transform="translate(52 {ripple*.7}) scale({1-.20*ripple} 1) '
           f'translate(-52 0)">{shapes[2]}</g>')


def lock_intro(draw):
    """Orbit three glints, then reveal the period badge and hold on its final frame."""
    def frames(t, shapes):
        reveal = pulse(t, 1.88, 2.48, 6, 7)
        if reveal < 1:
            # Offset the pulses so the dominant glint passes from blue to mint.
            for i, color in enumerate(("#136DFF", "#2BF3CF", "#5ADFFF")):
                phase = t*3.15 + i*2*pi/3
                radius = (10 + 6*(1-cos(t*pi))) * (1-reveal)
                x, y = 52 + radius*cos(phase), 52 + radius*cos(phase-pi/2)
                size = (9 + 5*cos(phase*2-i)) * (1-reveal)
                yield (f'<g transform="translate({x} {y}) scale({size})" opacity="{1-reveal}">'
                       f'<path fill="{color}" d="M0 -1Q.15 -.15 1 0Q.15 .15 0 1Q-.15 .15 -1 0Q-.15 -.15 0 -1Z"/></g>')
        if reveal:
            badge = ''.join(draw(min(3.99, max(0, t-2)), shapes))
            scale = .62 + .38*reveal + .06*pulse(t, 2.24, 2.48, 2.5, 2.83)
            yield layer(badge, 52, 52, scale, opacity=reveal)
    return frames


def encode(name, art, draw, seconds=4, side=SIDE, loops=0):
    svg = ET.parse(ROOT / f"docs/brief/brief_{art}.svg")
    ET.register_namespace("", "http://www.w3.org/2000/svg")
    defs = ''.join(ET.tostring(g, encoding="unicode") for g in svg.findall('{*}linearGradient')[1:])
    shapes = [ET.tostring(p, encoding="unicode") for p in svg.findall('{*}path')[1:]]
    head = (f'<svg xmlns="http://www.w3.org/2000/svg" width="{2 * side}" height="{2 * side}" viewBox="0 0 104 104">'
            f'<defs>{defs}<radialGradient id="glow"><stop stop-color="white"/>'
            '<stop offset="1" stop-color="white" stop-opacity="0"/></radialGradient></defs>')
    target = OUT / f"brief_motion_{name}.webp"
    with encode_webp(target, side, side, seconds, loops) as stream:
        for frame in range(seconds * FPS):
            data = head + ''.join(draw(frame / FPS, shapes)) + '</svg>'
            pixels = Rsvg.Handle.new_from_data(data.encode()).get_pixbuf()
            downsampled = pixels.scale_simple(side, side, GdkPixbuf.InterpType.BILINEAR)
            stream.write(downsampled.get_pixels())


if __name__ == "__main__":
    for period, draw in (("morning", sunrise), ("afternoon", clouds), ("evening", sunset)):
        encode(period, period + "_greeting", draw)
    encode("stars", "night_highlight", stars)
    for period, draw in (("morning", sunrise), ("afternoon", clouds), ("evening", sunset), ("night", sunset)):
        encode("lock_" + period, period + "_greeting", lock_intro(draw), seconds=6, loops=1)
