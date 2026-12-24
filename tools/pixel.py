"""32x32 픽셀 캔버스와 PNG/APNG 출력. 표준 라이브러리만 쓴다."""
import math, struct, zlib

N = 32


def rgb(h):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


class Canvas:
    """원본 좌표는 다 자란 크기 기준이다. k 로 바닥 가운데(16, 29)를 향해 줄인다."""

    def __init__(self, k):
        self.k, self.px, self.id, self.n, self.eyes = k, {}, {}, 0, []

    def _t(self, x, y):
        return 16 + (x - 16) * self.k, 29 + (y - 29) * self.k

    def _paint(self, test, col, flat):
        self.n += 1
        base = rgb(col)
        tones = (mix(base, (255, 250, 225), .38), base, mix(base, (38, 24, 66), .32))
        for y in range(1, N - 1):
            for x in range(1, N - 1):
                v = test(x + .5, y + .5)
                if v is not None:
                    self.px[x, y] = base if flat else tones[0 if v < -.42 else 1 if v < .38 else 2]
                    self.id[x, y] = self.n

    def E(self, x, y, rx, ry, col, flat=False):
        x, y = self._t(x, y)
        rx, ry = max(rx * self.k, .8), max(ry * self.k, .8)

        def test(px, py):
            u, v = (px - x) / rx, (py - y) / ry
            return u * .55 + v * .8 if u * u + v * v <= 1 else None
        self._paint(test, col, flat)

    def P(self, pts, col, flat=False):
        pts = [self._t(*p) for p in pts]
        xs, ys = [p[0] for p in pts], [p[1] for p in pts]
        cx, cy = (min(xs) + max(xs)) / 2, (min(ys) + max(ys)) / 2
        w, h = max(max(xs) - cx, 1), max(max(ys) - cy, 1)

        def test(px, py):
            inside = False
            for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]):
                if (y0 > py) != (y1 > py) and px < (x1 - x0) * (py - y0) / (y1 - y0) + x0:
                    inside = not inside
            return (px - cx) / w * .5 + (py - cy) / h * .7 if inside else None
        self._paint(test, col, flat)

    def L(self, x0, y0, x1, y1, w, col, flat=False):
        (x0, y0), (x1, y1) = self._t(x0, y0), self._t(x1, y1)
        r = max(w * self.k / 2, .6)
        d2 = (x1 - x0) ** 2 + (y1 - y0) ** 2 or 1

        def test(px, py):
            t = min(1, max(0, ((px - x0) * (x1 - x0) + (py - y0) * (y1 - y0)) / d2))
            dx, dy = px - x0 - t * (x1 - x0), py - y0 - t * (y1 - y0)
            return (dx * .5 + dy * .8) / r if dx * dx + dy * dy <= r * r else None
        self._paint(test, col, flat)

    def E2(self, x, *a, **k):
        self.E(x, *a, **k); self.E(32 - x, *a, **k)

    def P2(self, pts, *a, **k):
        self.P(pts, *a, **k); self.P([(32 - x, y) for x, y in pts], *a, **k)

    def L2(self, x0, y0, x1, y1, *a, **k):
        self.L(x0, y0, x1, y1, *a, **k); self.L(32 - x0, y0, 32 - x1, y1, *a, **k)

    def eye(self, x, y, kind='big', col='241a36'):
        self.eyes.append((*self._t(x, y), kind, col))

    def eye2(self, x, y, kind='big', col='241a36'):
        self.eye(x, y, kind, col); self.eye(32 - x, y, kind, col)

    def raster(self, blink=False, drop=0):
        out = dict(self.px)
        for (x, y), i in self.id.items():          # 겹친 부위 사이의 경계
            for q in ((x, y - 1), (x - 1, y), (x + 1, y), (x, y + 1)):
                if self.id.get(q, i) > i:
                    out[x, y] = mix(self.px[x, y], (38, 24, 66), .42)
                    break
        for ex, ey, kind, col in self.eyes:
            x, y, c = math.floor(ex - .5), math.floor(ey - 1), rgb(col)
            if blink or kind == 'sleepy':
                dots = [(0, 1, c), (1, 1, c)]
            elif kind == 'fierce':                  # 안쪽으로 치켜 내려온 눈썹과 작은 눈
                d = 1 if ex < 16 else -1
                brow = mix(c, (20, 10, 30), .7)
                x0 = x if ex < 16 else x + 1
                dots = [(x0 - x - d, -1, brow), (x0 - x, 0, brow), (x0 - x + d, 0, brow), (x0 - x + 2 * d, 1, brow),
                        (x0 - x, 1, c), (x0 - x + d, 1, c)]
            elif kind == 'dot':
                dots = [(0, 0, c), (0, 1, c)] if ex < 16 else [(1, 0, c), (1, 1, c)]
            elif kind == 'glow':
                dots = [(0, 0, c), (1, 0, mix(c, (255, 255, 255), .7)), (0, 1, c), (1, 1, c)]
            else:
                dots = [(0, 0, (255, 255, 255)), (1, 0, c), (0, 1, c), (1, 1, c), (0, 2, c), (1, 2, c)]
            for dx, dy, q in dots:
                out[x + dx, y + dy] = q
        body = dict(out)
        for (x, y) in body:                         # 바깥 윤곽선
            for q in ((x, y - 1), (x - 1, y), (x + 1, y), (x, y + 1)):
                if q not in body and 0 <= q[0] < N and 0 <= q[1] < N:
                    out[q] = mix(body[x, y], (30, 18, 52), .78)
        if drop:                                    # 숨쉬기: 윗부분만 1px 내려간다
            cut = 29 - round(9 * self.k)
            low = {p: c for p, c in out.items() if p[1] > cut}
            low.update({(x, y + 1): c for (x, y), c in out.items() if y <= cut})
            out = low
        return out


def scaled(pix, z, w=N, h=N):
    rows = []
    for y in range(h):
        row = b''.join(bytes((*pix[x, y], 255)) * z if (x, y) in pix else bytes(4 * z) for x in range(w))
        rows += [b'\0' + row] * z
    return zlib.compress(b''.join(rows), 9)


def _chunk(t, d):
    return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d))


def png(path, frames, z, w=N, h=N, delays=None):
    """frames 가 둘 이상이면 APNG 로 쓴다."""
    out = b'\x89PNG\r\n\x1a\n' + _chunk(b'IHDR', struct.pack('>IIBBBBB', w * z, h * z, 8, 6, 0, 0, 0))
    if len(frames) > 1:
        out += _chunk(b'acTL', struct.pack('>II', len(frames), 0))
    seq = 0
    for i, f in enumerate(frames):
        if len(frames) > 1:
            out += _chunk(b'fcTL', struct.pack('>IIIIIHHBB', seq, w * z, h * z, 0, 0, delays[i], 1000, 1, 0)); seq += 1
        data = scaled(f, z, w, h)
        if i:
            out += _chunk(b'fdAT', struct.pack('>I', seq) + data); seq += 1
        else:
            out += _chunk(b'IDAT', data)
    with open(path, 'wb') as fh:
        fh.write(out + _chunk(b'IEND', b''))
