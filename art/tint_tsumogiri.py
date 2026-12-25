"""Derive a pale-yellow variant from the existing face atlas without changing its UVs or artwork."""
from pathlib import Path
import struct
import zlib

from png_pixels import Canvas


def read_canvas_png(path):
    data = path.read_bytes()
    width, height, depth, color, *_ = struct.unpack(">IIBBBBB", data[16:29])
    assert (width, height, depth, color) == (384, 384, 8, 6)
    chunks, offset = [], 8
    while offset < len(data):
        size, kind = struct.unpack(">I4s", data[offset:offset + 8])
        if kind == b"IDAT":
            chunks.append(data[offset + 8:offset + 8 + size])
        offset += size + 12
    raw = zlib.decompress(b"".join(chunks))
    stride = width * 4 + 1
    assert len(raw) == stride * height and all(raw[y * stride] == 0 for y in range(height))
    return [raw[y * stride + 1:(y + 1) * stride] for y in range(height)]


root = Path(__file__).resolve().parents[1] / "src/main/resources/assets/maid_riichi/textures/gui"
original = read_canvas_png(root / "table_scene.png")
out = Canvas(384, 384)
for row, src in zip(out.rows, original):
    row[:] = src

# The white dragon (31) uses the same material as the other faces, without a glyph.
# Match its ivory pixels in each face; ink, borders, backs, and other materials stay exact.
blank_x, blank_y = (31 % 8) * 48, (31 // 8) * 64
for tile in range(37):
    left, top = (tile % 8) * 48, (tile // 8) * 64
    for y in range(64):
        for x in range(48):
            a, b = 4 * (left + x), 4 * (blank_x + x)
            rgba = original[top + y][a:a + 4]
            r, g, blue, alpha = rgba
            if alpha == 255 and r >= 245 and g >= 235 and blue >= 200 and rgba == original[blank_y + y][b:b + 4]:
                out.putpixel((left + x, top + y), (r, g - 1, blue - 33, alpha))
out.save(root / "table_tsumogiri.png")
