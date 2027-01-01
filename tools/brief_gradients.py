"""Generate looping Classic lock-screen pill backgrounds with FFmpeg."""
from math import cos, pi, sqrt
from pathlib import Path
from brief_webp import FPS, encode_webp
import xml.etree.ElementTree as ET

RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
# Cover the tallest permitted Classic pill (90dp at xxxhdpi), preserving 384:104.
WIDTH, HEIGHT = 1344, 364
SECONDS = 6

# The same six colors drive the native preview, overlay and RemoteViews.
PALETTES = {
    array.get("name").removeprefix("flow_"): [item.text.removeprefix("0x") for item in array]
    for array in ET.parse(RES / "values/brief_flow.xml").getroot()
}


def mix(left, right, weight):
    return tuple(a + (b - a) * weight for a, b in zip(left, right))


def capsule_edges():
    # Integrate the circular ends over each pixel. A single sample at y + .5
    # leaves visible steps near the horizontal tangents. The mask never moves.
    radius = HEIGHT / 2
    for y in range(HEIGHT):
        left = [radius - sqrt(radius**2 - (y + (i + .5) / 32 - radius)**2)
                for i in range(32)]
        for x in range(int(max(left)) + 1):
            coverage = sum(min(1, max(0, x + 1 - edge)) for edge in left) / len(left)
            alpha = round(255 * coverage)
            yield 4 * (y * WIDTH + x) + 3, alpha
            yield 4 * ((y + 1) * WIDTH - x) - 1, alpha


EDGE_ALPHA = tuple(capsule_edges())


def frame(colors, phase):
    row = bytearray()
    for x in range(WIDTH):
        u = x / (WIDTH - 1)
        wave = (1 - cos(phase - 1.6 * u)) / 2
        midpoint = .52 + .17 * cos(phase + pi)
        index, t = (0, u / midpoint) if u < midpoint else (1, (u - midpoint) / (1 - midpoint))
        resting = mix(colors[index], colors[index + 1], t)
        shifted = mix(colors[index + 3], colors[index + 4], t)
        row.extend(round(c) for c in mix(resting, shifted, wave))
        row.append(255)
    pixels = row * HEIGHT
    for offset, alpha in EDGE_ALPHA:
        pixels[offset] = alpha
    return pixels


def encode(period, stops):
    name = f"brief_flow_{period}"
    target = RES / "drawable-nodpi" / f"{name}.webp"
    colors = [bytes.fromhex(stop) for stop in stops]
    with encode_webp(target, WIDTH, HEIGHT, SECONDS, loops=0) as stream:
        for i in range(FPS * SECONDS):
            stream.write(frame(colors, 2 * pi * i / (FPS * SECONDS)))
    (RES / "drawable" / f"brief_gradient_{period}.xml").write_text(
        '<animated-image xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:src="@drawable/{name}"\n'
        '    android:autoStart="true" android:repeatCount="infinite" />\n'
    )


if __name__ == "__main__":
    for period, stops in PALETTES.items():
        encode(period, stops)
