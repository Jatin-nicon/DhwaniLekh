"""
Generate a crisp multi-resolution Windows .ico file (assets/dhwanilekh.ico)
using only the Python standard library (zlib + struct).
"""

from pathlib import Path
import struct
import zlib


def _make_png(size: int) -> bytes:
    """Render an RGBA icon of `size x size` with a dark rounded badge and cyan waveform bars."""
    pixels = bytearray(size * size * 4)
    cx = (size - 1) / 2.0
    cy = (size - 1) / 2.0
    radius = size * 0.44
    corner_r = size * 0.22

    # 5 vertical waveform bars relative to size
    bar_specs = [
        (-0.24, 0.14),
        (-0.12, 0.26),
        (0.00, 0.34),
        (0.12, 0.24),
        (0.24, 0.15),
    ]
    bar_half_w = max(1.0, size * 0.036)

    for y in range(size):
        for x in range(size):
            # Rounded square signed distance
            dx = max(abs(x - cx) - (radius - corner_r), 0.0)
            dy = max(abs(y - cy) - (radius - corner_r), 0.0)
            dist = (dx * dx + dy * dy) ** 0.5 - corner_r

            idx = (y * size + x) * 4
            if dist > 0.75:
                # Transparent outside
                continue

            # Subtle border vs dark slate fill
            if dist > -max(1.2, size * 0.045):
                r, g, b = 56, 189, 248  # #38bdf8 sky-400 border
            else:
                r, g, b = 17, 24, 39    # #111827 slate-900 background

            # Check waveform bars
            nx = (x - cx) / size
            ny = abs(y - cy) / size
            for bx, bh in bar_specs:
                if abs(x - (cx + bx * size)) <= bar_half_w and ny <= bh * 0.68:
                    r, g, b = 56, 189, 248
                    if abs(bx) < 0.01:
                        r, g, b = 248, 250, 252  # Highlight center bar
                    break

            alpha = 255
            if dist > -0.5:
                alpha = int(max(0.0, min(1.0, 0.75 - dist)) * 255)

            pixels[idx] = r
            pixels[idx + 1] = g
            pixels[idx + 2] = b
            pixels[idx + 3] = alpha

    # Encode RGBA as PNG
    raw = bytearray()
    stride = size * 4
    for y in range(size):
        raw.append(0)  # filter type 0
        start = y * stride
        raw.extend(pixels[start : start + stride])

    def _chunk(tag: bytes, data: bytes) -> bytes:
        return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)

    ihdr = struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0)
    idat = zlib.compress(bytes(raw), level=9)
    return b"\x89PNG\r\n\x1a\n" + _chunk(b"IHDR", ihdr) + _chunk(b"IDAT", idat) + _chunk(b"IEND", b"")


def build_ico(output_path: Path) -> None:
    sizes = [16, 32, 48, 64, 128, 256]
    images = [_make_png(s) for s in sizes]

    output_path.parent.mkdir(parents=True, exist_ok=True)
    header = struct.pack("<HHH", 0, 1, len(images))
    offset = 6 + 16 * len(images)
    entries = bytearray()
    for size, png_data in zip(sizes, images):
        w_byte = 0 if size >= 256 else size
        h_byte = 0 if size >= 256 else size
        entries.extend(struct.pack("<BBBBHHII", w_byte, h_byte, 0, 0, 1, 32, len(png_data), offset))
        offset += len(png_data)

    output_path.write_bytes(header + bytes(entries) + b"".join(images))


if __name__ == "__main__":
    target = Path(__file__).resolve().parent.parent / "assets" / "dhwanilekh.ico"
    build_ico(target)
    print(f"Generated icon: {target}")
