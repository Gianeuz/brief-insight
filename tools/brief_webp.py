"""Write lossless RemoteViews animations from raw, straight-alpha RGBA frames."""
from contextlib import contextmanager
from pathlib import Path
from subprocess import PIPE, Popen
from tempfile import TemporaryDirectory

FPS = 60


def validate(data, width, height, seconds, loops):
    """Verify the WebP container and correct FFmpeg's last millisecond of rounding."""
    def number(start, length):
        return int.from_bytes(data[start:start + length], "little")

    if data[:4] != b"RIFF" or data[8:12] != b"WEBP" or number(4, 4) + 8 != len(data):
        raise ValueError("Invalid WebP file")
    pos = 12
    frame_times = []
    duration = 0
    size = repeat = None
    while pos < len(data):
        kind, length = data[pos:pos + 4], number(pos + 4, 4)
        start = pos + 8
        if kind == b"VP8X":
            size = number(start + 4, 3) + 1, number(start + 7, 3) + 1
        elif kind == b"ANIM":
            repeat = number(start + 4, 2)
        elif kind == b"ANMF":
            if data[start + 16:start + 20] != b"VP8L":
                raise ValueError("Expected a lossless VP8L frame")
            frame_times.append(start + 12)
            hold = number(start + 12, 3)
            # Every hold spans one or more ticks, rounded to whole milliseconds.
            ticks = round(hold * FPS / 1000)
            if ticks < 1 or abs(hold - ticks * 1000 / FPS) > 1:
                raise ValueError(f"Frame hold off the {FPS} fps timeline: {hold} ms")
            duration += hold
        pos = start + length + length % 2
    if size != (width, height) or repeat != loops or not frame_times or pos != len(data):
        raise ValueError(f"Invalid animation metadata: {size}, repeat={repeat}")
    # WebP stores integer milliseconds. Identical consecutive frames can be
    # merged, so adjust the final hold only, keeping all other timestamps.
    delta = seconds * 1000 - duration
    if abs(delta) > 1:
        raise ValueError(f"Unexpected animation duration: {duration} ms")
    last = frame_times[-1]
    data[last:last + 3] = (number(last, 3) + delta).to_bytes(3, "little")


@contextmanager
def encode_webp(target, width, height, seconds, loops):
    # Publish only complete, validated assets. Keep the previous drawable on errors.
    with TemporaryDirectory(dir=target.parent, prefix=".render-") as tmp:
        output = Path(tmp) / target.name
        with Popen(["ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba",
                    "-s", f"{width}x{height}", "-r", str(FPS), "-i", "-", "-c:v", "libwebp_anim",
                    "-pix_fmt", "bgra", "-lossless", "1", "-loop", str(loops), str(output)], stdin=PIPE) as proc:
            yield proc.stdin
        if proc.returncode:
            raise RuntimeError(f"Failed to encode {target.name}")
        data = bytearray(output.read_bytes())
        validate(data, width, height, seconds, loops)
        output.write_bytes(data)
        output.replace(target)
