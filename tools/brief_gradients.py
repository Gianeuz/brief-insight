"""Generate looping Classic lock-screen pill backgrounds with FFmpeg."""
from math import cos, pi, sqrt
from pathlib import Path
from subprocess import PIPE, Popen

RES = Path(__file__).resolve().parents[1] / "app/src/main/res"
WIDTH, HEIGHT = 576, 156
FPS, SECONDS = 20, 6

# First three stops match the resting Classic pill. The cooler second
# palette travels from left to right, then eases back without a cut.
PALETTES = {
    "morning": ("5b8ff7", "68bae8", "88d6c6", "439cec", "54b1db", "62b8cf"),
    "afternoon": ("6cb87d", "9ac27a", "c9be77", "37afa1", "73bb89", "a7c87a"),
    "evening": ("7d82e6", "9c78c4", "9e638d", "686be2", "8876d5", "bc779e"),
    "night": ("3754ba", "5950b8", "7a57b8", "265cbb", "4242a8", "5745aa"),
}


def mix(left, right, weight):
    return tuple(a + (b - a) * weight for a, b in zip(left, right))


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
    radius = HEIGHT / 2
    for y in range(HEIGHT):
        inset = radius - sqrt(radius ** 2 - (y + .5 - radius) ** 2)
        for x in range(int(inset) + 1):
            alpha = round(255 * max(0, x + 1 - inset))
            pixels[4 * (y * WIDTH + x) + 3] = alpha
            pixels[4 * ((y + 1) * WIDTH - x) - 1] = alpha
    return pixels


def encode(period, stops):
    name = f"brief_flow_{period}"
    target = RES / "drawable-nodpi" / f"{name}.webp"
    colors = [bytes.fromhex(stop) for stop in stops]
    with Popen(["ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
                "-s", f"{WIDTH}x{HEIGHT}", "-r", str(FPS), "-i", "-", "-c:v", "libwebp_anim",
                "-lossless", "1", "-loop", "0", str(target)], stdin=PIPE) as proc:
        for i in range(FPS * SECONDS):
            proc.stdin.write(frame(colors, 2 * pi * i / (FPS * SECONDS)))
    if proc.returncode:
        raise RuntimeError(f"Failed to encode {period}")
    (RES / "drawable" / f"brief_gradient_{period}.xml").write_text(
        '<animated-image xmlns:android="http://schemas.android.com/apk/res/android"\n'
        f'    android:src="@drawable/{name}"\n'
        '    android:autoStart="true" android:repeatCount="infinite" />\n'
    )


if __name__ == "__main__":
    for period, stops in PALETTES.items():
        encode(period, stops)
