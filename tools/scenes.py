"""상태바와 팝업에 쓰는 68x36 배경. 가로로 이어 붙일 수 있게 x 좌표를 감는다."""
import math, random
from pixel import mix, rgb

W, H, FLOOR = 68, 36, 27
DIAMOND = ((0, -2), (-1, -1), (1, -1), (-2, 0), (2, 0), (-1, 1), (1, 1), (0, 2))


class Scene:
    W, H, FLOOR, TILE = W, H, FLOOR, W

    def __init__(self, sky, floor, seed):
        self.px, self.r = {}, random.Random(seed)
        top, low = rgb(sky[0]), rgb(sky[1])
        for y in range(self.H):
            band = mix(top, low, min(y // (self.FLOOR // 5), 5) / 5)
            for x in range(self.W):
                self.px[x, y] = band
        self.floor(floor)

    def p(self, x, y, c):
        if 0 <= y < self.H:
            self.px[int(x) % self.W, int(y)] = rgb(c)

    def rect(self, x, y, w, h, c):
        for i in range(w):
            for j in range(h):
                self.p(x + i, y + j, c)

    def tri(self, cx, base, half, h, c, light=None):
        for j in range(h):
            n = round(half * (1 - j / h))
            for i in range(-n, n + 1):
                self.p(cx + i, base - j, light if light and i < 0 else c)

    def disc(self, cx, cy, r, c):
        for x in range(-r, r + 1):
            for y in range(-r, r + 1):
                if x * x + y * y <= r * r + r * .6:
                    self.p(cx + x, cy + y, c)

    def floor(self, c):
        base, y = rgb(c), self.FLOOR
        for j in range(y, self.H):
            for x in range(self.W):
                self.px[x, j] = mix(base, (12, 10, 24), min(.55, (j - y) * .07))
        for x in range(self.W):
            self.px[x, y] = mix(base, (255, 255, 235), .25)

    def specks(self, n, c, top=0, low=None):
        for _ in range(n):
            self.p(self.r.randrange(self.W), self.r.randrange(top, low or self.FLOOR), c)

    def hills(self, y, amp, c, k=2, ph=0.0):
        for x in range(self.W):
            t = 2 * math.pi * x / self.W
            h = y - amp * (math.sin(k * t + ph) * .6 + math.sin((k + 3) * t + ph * 2) * .4)
            for j in range(round(h), self.FLOOR):
                self.p(x, j, c)

    def peaks(self, base, h, c, light, step=17, cap=None):
        for i, x in enumerate(range(0, self.W, step)):
            g = h - (i * 5) % 7
            self.tri(x + 6, base, 11, g, c, light)
            if cap:
                self.tri(x + 6, base - g + 5, 3, 5, cap)

    def pine(self, x, h, c, light=None):
        self.rect(x, self.FLOOR - 3, 1, 3, '3b2a2a')
        for k in range(3):
            self.tri(x, self.FLOOR - 2 - k * h // 4, 5 - k, h // 2, c, light)

    def tree(self, x, h, bark, leaf, light):
        self.rect(x - 1, self.FLOOR - h, 3, h, bark)
        for dx, dy, r in ((-4, 1, 3), (4, 1, 3), (0, -2, 4)):
            self.disc(x + dx, self.FLOOR - h + dy, r, leaf)
        self.disc(x - 1, self.FLOOR - h - 3, 2, light)

    def trunk(self, x, w, c, light):
        self.rect(x, 0, w, self.FLOOR, c)
        self.rect(x, 0, 1, self.FLOOR, light)
        for i in range(3):
            self.p(x - 1 - i, self.FLOOR - 1 + i // 2, c)
            self.p(x + w + i, self.FLOOR - 1 + i // 2, c)

    def crystal(self, x, h, w, c, light, base=None, up=True):
        base = self.FLOOR if base is None else base
        for j in range(h):
            n = w if j < h * .6 else max(0, round(w * (h - j) / (h * .4)))
            for i in range(-n, n + 1):
                self.p(x + i, base - j if up else base + j, light if i < 0 or i == n else c)

    def column(self, x, top, w, c, light, broken=False):
        self.rect(x, top, w, self.FLOOR - top, c)
        self.rect(x, top, 1, self.FLOOR - top, light)
        self.rect(x - 1, self.FLOOR - 2, w + 2, 2, c)
        if broken:
            self.p(x, top - 1, c)
            self.p(x + 1, top - 2, c)
        else:
            self.rect(x - 1, top, w + 2, 2, light)

    def tower(self, x, top, w, c, light, lit='ffd36b'):
        self.rect(x, top, w, self.FLOOR - top, c)
        self.rect(x, top, 1, self.FLOOR - top, light)
        for i in range(0, w, 2):
            self.p(x + i, top - 1, c)
        self.rect(x + w // 2, top + 4, 1, 2, lit)

    def house(self, x, w, h, wall, roof, lit=None):
        self.rect(x, self.FLOOR - h, w, h, wall)
        self.tri(x + w // 2, self.FLOOR - h - 1, w // 2 + 2, h - 1, roof)
        self.rect(x + w // 2 - 1, self.FLOOR - h + 2, 2, 2, lit or '5a4a52')

    def arch(self, x, top, w, c, inside):
        self.rect(x, top, w, self.FLOOR - top, c)
        for j in range(top + 2, self.FLOOR):
            n = min(w // 2 - 2, j - top)
            self.rect(x + w // 2 - n, j, n * 2, 1, inside)

    def lamp(self, x, y, c='ffd36b'):
        for dx, dy in ((-1, 0), (1, 0), (0, -1), (0, 1)):
            self.p(x + dx, y + dy, 'c98a3c')
        self.p(x, y, c)

    def post(self, x, y, c='4a3a3c'):
        self.rect(x, y, 1, self.FLOOR - y, c)
        self.lamp(x, y - 1)

    def moon(self, x, y, r=4, c='f3edcf', bite=None):
        self.disc(x, y, r, c)
        if bite:
            self.disc(x + 2, y - 1, r - 1, bite)

    def star(self, x, y, c='fff3b0', big=True):
        self.p(x, y, 'ffffff')
        for d in range(1, 3 if big else 2):
            for dx, dy in ((d, 0), (-d, 0), (0, d), (0, -d)):
                self.p(x + dx, y + dy, c)

    def waves(self, y, c, light):
        for j in range(y, self.FLOOR):
            for x in range(self.W):
                self.p(x, j, light if (x % self.TILE + j * 5) % 17 < 5 and j % 2 == y % 2 else c)

    def cloud(self, x, y, c):
        self.disc(x, y, 2, c)
        self.disc(x + 4, y - 1, 3, c)
        self.disc(x + 8, y, 2, c)
        self.rect(x - 1, y + 1, 11, 2, c)

    def spikes(self, y, c, light, step=7, h=6):
        for i, x in enumerate(range(3, self.W, step)):
            for j in range(h - i % 3 * 2 + 1):
                n = max(0, 2 - j // 2)
                for d in range(-n, n + 1):
                    self.p(x + d, y + j, light if d < 0 else c)

    def bricks(self, c, line, top=0):
        self.rect(0, top, self.W, self.FLOOR - top, c)
        for y in range(top, self.FLOOR, 4):
            self.rect(0, y, self.W, 1, line)
            for x in range(self.W):
                if x % self.TILE % 17 == y // 4 % 2 * 8:
                    self.rect(x, y, 1, 4, line)

    def flame(self, x, y):
        self.tri(x, y, 2, 6, 'e8642c')
        self.tri(x, y, 1, 3, 'ffd36b')

    def grass(self, n, c):
        for _ in range(n):
            x = self.r.randrange(self.W)
            self.rect(x, self.FLOOR - 1 - self.r.randrange(2), 1, 2, c)


def forest(s, part):
    s.hills(17, 3, '2f6b56', 2, 1)
    for x, h in ((4, 16), (18, 13), (31, 20), (47, 15), (60, 18)):
        s.pine(x, h, '23523f' if part != 'deep' else '1d3f3b', '3a7a55' if part != 'deep' else '2a5a4c')
    if part == 'road':
        s.tree(36, 17, '5a4030', '3f8f4e', '7cc163')
        s.tree(64, 15, '5a4030', '4a9a52', '8ccb6a')
    if part == 'mid':
        for x in (1, 33, 62):
            s.crystal(x + 1, 13, 2, '66707a', '8b97a0')
        s.moon(52, 6, 5)
    if part == 'deep':
        for x in (0, 31, 63):
            s.trunk(x, 5, '2b2430', '4a3f4c')
        for x, y in ((27, 9), (40, 6), (45, 12), (58, 5)):
            s.lamp(x, y, 'b8f27c')
        for x in (30, 38, 66):
            s.rect(x, 24, 1, 3, 'd8cfc0')
            s.rect(x - 1, 23, 3, 1, 'c8506a')
    if part == 'boss':
        s.disc(34, 6, 12, '2d4a30')
        s.disc(24, 3, 8, '3c5f38')
        s.disc(46, 3, 8, '35552f')
        s.trunk(30, 9, '3a2a2c', '5c4440')
        for x, y in ((32, 12), (36, 12)):
            s.rect(x, y, 2, 2, 'd7f25a')
        s.rect(32, 17, 5, 2, '160f18')
    s.grass(26, '6db35a' if part == 'road' else '3f7a4a')


def canyon(s, part):
    s.peaks(FLOOR, 18, '6a5aa8', '8a78c8')
    if part in ('road', 'mid'):
        for x, h in ((3, 9), (33, 14), (39, 9), (62, 11)):
            s.crystal(x, h, 2, 'a07ae0', 'dcc4ff')
    if part == 'mid':
        s.rect(0, 22, W, 5, 'b58a78')
        s.hills(23, 1, 'c79a80', 3)
        s.crystal(50, 12, 3, 'd86aa8', 'ffc0e0')
        s.crystal(34, 17, 3, 'd86aa8', 'ffc0e0')
    if part == 'deep':
        s.rect(0, 0, W, FLOOR, '3a2f68')
        for x, h in ((5, 10), (20, 6), (35, 11), (48, 7), (60, 12)):
            s.crystal(x, h, 2, '6f5ac8', 'a894f0', 0, False)
        for x, h in ((0, 12), (33, 15), (41, 8), (64, 13)):
            s.crystal(x, h, 2, '58c0d8', 'c0f4ff')
    if part == 'boss':
        s.rect(0, 0, W, FLOOR, '43376f')
        for x in (3, 29, 55):
            s.rect(x, 2, 12, 25, 'cfc3ea')
            s.rect(x + 1, 3, 10, 24, '8fb4dc')
            for d in range(9):
                s.p(x + 2 + d, 14 - d, 'e8f8ff')
                s.p(x + 2 + d, 19 - d, 'c4e0f4')


def volcano(s, part):
    if part != 'deep':
        s.tri(46, FLOOR, 26, 21, '4a3038', '5f3d42')
        s.rect(43, 6, 7, 2, 'ff9a3c')
        for x, y in ((46, 8), (45, 10), (46, 12), (47, 14), (46, 16), (44, 18)):
            s.rect(x, y, 2, 2, 'f2602c')
        s.cloud(38, 3, '6b4a50')
    if part == 'road':
        s.tri(8, FLOOR, 11, 12, '3c2830', '503640')
        for x in (31, 63):
            s.rect(x, 17, 1, 10, '241a22')
            s.rect(x - 2, 19, 2, 1, '241a22')
            s.rect(x + 1, 21, 3, 1, '241a22')
    if part == 'mid':
        for x in (2, 32, 62):
            s.column(x, 9, 3, '3a2830', '62464c')
            s.flame(x + 1, 8)
    if part == 'deep':
        s.rect(0, 0, W, FLOOR, '3a2028')
        s.spikes(0, '26161e', '54303a', 8, 9)
        for x in (10, 33, 57):
            s.rect(x, 0, 3, FLOOR, 'e8582a')
            s.rect(x + 1, 0, 1, FLOOR, 'ffc04a')
        s.rect(0, 24, W, 3, 'ff8a34')
    if part == 'boss':
        s.rect(0, 20, W, 7, 'f0602c')
        for x in range(0, W, 6):
            s.rect(x, 20 + x % 4, 3, 1, 'ffd060')
        for x in (0, 30, 60):
            for j in range(20):
                s.rect(x + round(math.sin(j / 5) * 2), 7 + j, 3, 1, 'd8c8b0' if j % 4 else '9a8878')
    s.specks(16, 'ffb050')


def drowned(s, part):
    if part != 'deep':
        s.hills(15, 2, '35708a', 3)
        for x, t, w in ((4, 10, 7), (20, 14, 6), (45, 7, 7), (58, 12, 6)):
            s.tower(x, t, w, '2f5a78', '4a7e98', 'ffe27a')
    if part == 'road':
        s.waves(21, '2f7f9c', '7fd0dc')
        for x in (31, 38, 65):
            s.column(x, 11 + x % 5, 3, '8fb0b4', 'c8dcd8', True)
    if part == 'mid':
        s.arch(26, 5, 18, '547a88', '1f4258')
        s.arch(60, 5, 18, '547a88', '1f4258')
        for x in range(30, 40, 3):
            s.rect(x, 9, 1, 14, '9ab8bc')
        s.waves(23, '2f7f9c', '7fd0dc')
    if part == 'deep':
        for x in (0, 30, 62):
            s.column(x, 4, 4, '3f7c94', '78b4c0')
        for x in (8, 26, 38, 56):
            for j in range(12):
                s.p(x + round(math.sin(j / 2)), 26 - j, '3fae88')
        s.specks(18, 'bdf0f4')
    if part == 'boss':
        s.rect(0, 0, W, FLOOR, '1f3c5c')
        s.rect(25, 3, 19, 24, 'c0a45a')
        s.rect(27, 6, 15, 21, '2f5078')
        for x in (25, 34, 43):
            s.star(x, 3, 'ffe27a', False)
        for x in (3, 13, 52, 62):
            s.column(x, 5, 3, '54829c', '8fc0cc')
        for x, y in ((9, 0), (48, 0)):
            for j in range(14):
                s.p(x + j % 3 - 1 + j // 3, y + j, 'ffef8a')


def frost(s, part):
    if part in ('road', 'mid'):
        s.peaks(FLOOR, 20, '7fa4c4', 'a8c8dc', 17, 'f4fbff')
    if part == 'road':
        for x in (2, 33, 63):
            s.pine(x, 15, '4a7a8c', 'e8f6fa')
        s.tower(44, 12, 6, '6a88a8', '8fb0c8')
    if part == 'mid':
        for x in (0, 31, 62):
            s.crystal(x + 2, 18, 3, '8fc8e4', 'e4f8ff')
        s.hills(24, 1, 'e4f2f8', 3)
    if part == 'deep':
        s.bricks('6f90b0', '5a7898')
        s.spikes(0, 'c4e8f8', 'ffffff', 7, 8)
        for x in (28, 60):
            s.arch(x, 8, 10, '8fb0c8', '2f4a6c')
    if part == 'boss':
        s.rect(0, 0, W, FLOOR, '587ca4')
        for x, c in ((4, 'a8dcf4'), (30, 'f4c8dc'), (56, 'a8dcf4')):
            s.rect(x, 2, 9, 20, 'dcecf4')
            for i in range(7):
                for j in range(18):
                    s.p(x + 1 + i, 3 + j, c if (i + j) % 5 else 'ffffff')
            s.rect(x + 4, 3, 1, 18, '7898b4')
        s.rect(26, 23, 18, 4, 'e4f4fc')
    s.specks(22, 'ffffff')


def night(s, part):
    s.specks(14, 'b8a8e0', 0, 14)
    if part == 'road':
        s.moon(37, 6, 5, 'e8d8f4', '3a2c5c')
        for x, t in ((2, 12), (14, 8), (48, 7), (60, 11)):
            s.tower(x, t, 7, '1e1838', '3c3060', 'e85a7a')
        s.hills(24, 1, '2a2044', 3)
    if part == 'mid':
        s.bricks('3a3054', '2a2240')
        for x in (28, 62):
            s.rect(x, 2, 9, 16, 'a83c58')
            for dx, dy in DIAMOND:
                s.p(x + 4 + dx, 9 + dy, 'e8c060')
    if part == 'deep':
        s.bricks('2c2444', '1e1834')
        for x in (2, 30, 58):
            s.arch(x, 5, 12, '4a3c68', '100c20')
            s.lamp(x + 6, 9, 'c07cff')
    if part == 'boss':
        s.rect(0, 0, W, FLOOR, '1c1434')
        for x in (0, 14, 50, 63):
            s.column(x, 3, 4, '3c3060', '6a5890')
        s.disc(34, 9, 8, '7a3cb0')
        s.disc(34, 9, 5, '0c0818')
        for x, y in ((24, 4), (44, 4), (22, 14), (46, 14), (34, 0)):
            s.star(x, y, 'e0a8ff', False)


def village_day(s):
    s.cloud(24, 5, 'ffffff')
    s.cloud(52, 3, 'f4faff')
    s.hills(19, 2, '86b86a', 2)
    s.house(0, 11, 8, 'e8d0a8', 'c05a4a')
    s.house(29, 10, 9, 'f0dcb8', '4f7fae')
    s.house(56, 11, 8, 'e8d0a8', 'c88a3c')
    s.post(43, 14)
    s.grass(20, '7cc163')


def village_dusk(s):
    s.disc(38, 13, 6, 'ffe08a')
    s.hills(20, 2, '8a5a6c', 2)
    s.house(0, 11, 8, '8a6068', '6a3848', 'ffd36b')
    s.house(28, 10, 9, '946870', '4a4470', 'ffd36b')
    s.house(56, 11, 8, '8a6068', '7a4a40', 'ffd36b')
    s.post(43, 13)


def village_night(s):
    s.specks(20, 'cfd8ff', 0, 14)
    s.moon(37, 6, 4, 'f3edcf', '24305c')
    s.house(0, 11, 8, '3c4468', '28284c', 'ffd36b')
    s.house(28, 11, 8, '444c70', '2c3058', 'ffd36b')
    s.house(55, 12, 9, '3c4468', '30284c', 'ffd36b')


def camp(s):
    s.specks(14, 'e0dcff', 0, 10)
    s.hills(18, 3, '3c4a68', 2)
    for x in (24, 46, 66):
        s.pine(x, 13, '26384c', '34506a')
    s.tri(6, FLOOR - 1, 10, 13, 'b87848', 'd89a5c')
    s.tri(6, FLOOR - 1, 3, 7, '4a2c2c')
    s.rect(31, 26, 6, 1, '4a3028')
    s.flame(34, 25)
    s.rect(56, 20, 1, 7, '8a6a4a')
    s.rect(53, 20, 7, 1, '8a6a4a')


def altar(s):
    for x in (6, 20, 34, 48, 62):
        for j in range(FLOOR):
            s.rect(x - j // 9, j, 2 + j // 9 * 2, 1, 'f4c860' if x != 34 else 'fff0b0')
    for x, y in ((14, 6), (27, 10), (41, 5), (55, 9)):
        s.star(x, y, 'fffbe0')
    s.rect(22, 24, 24, 3, 'f8e8b8')
    s.rect(26, 21, 16, 3, 'e8cc88')


TOWER_BRICKS = (('6a5a70', '54465c'), ('4a6650', '3a5240'), ('7a88b0', '64729a'), ('4c5a80', '3a4668'), ('6a4c40', '54392f'),
                ('7a4448', '603438'), ('c8a468', 'b08c54'), ('5a6468', '464e54'), ('2c2c58', '202044'), ('58406c', '463258'))
TOWER_FLOORS = ('8a7890', '5a7a5c', 'a0b0d0', '6a7aa0', '94684c', '8a5054', 'e0c080', '6c787c', '3c3c70', '7a5c90')


def tower(s, zone):
    c, line = TOWER_BRICKS[zone]
    s.bricks(c, line)
    if zone == 0:
        for i in range(9):
            s.rect(20 + i * 4, 24 - i * 2, 50, 3, '8a7890')
        for x, y in ((6, 8), (33, 6), (60, 3)):
            s.lamp(x, y)
    if zone == 1:
        for x in (3, 30, 40, 64):
            for j in range(26):
                s.p(x + round(math.sin(j / 3) * 2), j, '2c4030')
                if j % 5 == 2:
                    s.p(x + round(math.sin(j / 3) * 2) + 1, j, '9ac86a')
            s.disc(x, 8, 2, 'd8486a')
    if zone == 2:
        for x in (4, 28, 54):
            s.rect(x, 3, 11, 22, 'e0d0a0')
            s.rect(x + 1, 4, 9, 20, 'b0d0ec')
            for d in range(8):
                s.p(x + 1 + d, 14 - d, 'ffffff')
    if zone == 3:
        s.rect(24, 0, 20, 24, '28345c')
        s.rect(58, 0, 20, 24, '28345c')
        for x in (33, 66):
            for j in range(20):
                s.rect(x + (j % 6 if j % 12 < 6 else 6 - j % 6) - 2, j, 2, 1, 'fff08a')
    if zone == 4:
        for y in (1, 9, 17):
            s.rect(0, y + 7, W, 1, 'a87c50')
            for x in range(W):
                if (x * 7 + y) % 9:
                    s.rect(x, y + (x * 3 + y) % 3, 1, 7 - (x * 3 + y) % 3, ('b0483c', '3f7088', 'c89a48', '5a8050')[(x // 2 + y) % 4])
    if zone == 5:
        s.disc(29, 9, 7, 'c8404c')
        s.disc(40, 9, 7, 'c8404c')
        s.tri(34, 12, 0, 1, 'c8404c')
        for j in range(12):
            s.rect(23 + j, 12 + j, max(1, 24 - j * 2), 1, 'c8404c')
        s.rect(27, 6, 3, 3, 'f49098')
        for x in (6, 58):
            s.rect(x, 0, 3, FLOOR, '9a3440')
    if zone == 6:
        s.hills(20, 3, 'e0c080', 2)
        for x in (31, 63):
            s.tri(x + 2, 8, 6, 8, 'f4dca0')
            for j in range(16):
                s.p(x + 2, 8 + j, 'f4dca0')
    if zone == 7:
        for x, h in ((2, 11), (31, 13), (41, 9), (62, 12)):
            s.rect(x, FLOOR - h, 7, h, '98a4a4')
            s.rect(x + 1, FLOOR - h - 1, 5, 1, '98a4a4')
            for dx, dy in DIAMOND:
                s.p(x + 3 + dx, FLOOR - h + 4 + dy, '5a6468')
        s.specks(8, '7cf0c8')
    if zone == 8:
        s.rect(0, 0, W, FLOOR, '1a1a3c')
        for x, y in ((5, 5), (30, 4), (42, 10), (60, 3), (22, 13)):
            s.star(x, y, '8890c8')
        for x in (33, 63):
            s.tri(x, FLOOR, 5, 12, '6a70a8', '9098d0')
    if zone == 9:
        s.arch(26, 2, 18, 'c0a060', '1c1430')
        s.lamp(35, 12, 'ffffff')
        s.disc(35, 12, 2, 'ffd36b')
        for x in (6, 56):
            s.rect(x, 3, 7, 15, '3c5a90')
            s.star(x + 3, 9, 'ffe27a', False)


def gold_mine(s):
    s.spikes(0, '3c2c28', '6a5040', 8, 7)
    for x in (0, 30, 60):
        s.rect(x, 4, 3, 23, '8a6040')
    s.rect(0, 4, W, 3, '9a6c48')
    for x, r in ((12, 5), (38, 6), (52, 4)):
        s.disc(x, FLOOR, r, 'e8b030')
        s.disc(x - 1, FLOOR - 2, r - 2, 'ffe070')
    s.specks(12, 'ffe070')


def old_forge(s):
    s.bricks('4c4450', '3a343e')
    s.rect(26, 5, 18, 22, '6a5a5c')
    s.rect(29, 12, 12, 15, 'f0702c')
    s.rect(32, 16, 6, 11, 'ffd060')
    for x in (4, 56):
        s.disc(x + 3, 9, 6, '8a6a4c')
        s.disc(x + 3, 9, 3, '4c4450')
    s.rect(50, 22, 7, 2, '9aa4b0')
    s.rect(52, 24, 3, 3, '7a8490')


def old_library(s):
    s.rect(0, 0, W, FLOOR, '4a342c')
    for y in (0, 9, 18):
        s.rect(0, y + 8, W, 1, 'b08450')
        for x in range(W):
            if x % 17 not in (0, 1):
                s.rect(x, y + (x * 5 + y) % 3, 1, 8 - (x * 5 + y) % 3, ('3c7888', '8a4a7c', 'b89048', '4c7c58', 'a84a3c')[(x // 2 * 3 + y) % 5])
            else:
                s.rect(x, y, 1, 9, '8a6440')
    for x, y in ((34, 5), (48, 10)):
        s.rect(x, y, 5, 3, 'fff4d8')
        s.p(x + 2, y, 'c8a878')


def maze(s):
    s.bricks('2f5058', '233e46')
    for x in (3, 28, 53):
        s.arch(x, 6, 13, '58808a', '0c1a20')
    s.lamp(9, 4, '7cf0e0')
    s.lamp(34, 4, 'ff9ad0')
    s.lamp(59, 4, 'b0f27c')
    s.specks(8, '7cf0e0')


def throne(s, gate):
    s.specks(26, 'd0c4ff', 0, 22)
    if gate == 0:
        s.disc(35, 9, 9, 'e8a040')
        s.disc(35, 9, 7, '08060f')
        s.hills(23, 2, '241a3c', 2)
    if gate == 1:
        for x in (1, 13, 28, 38, 50, 62):
            s.rect(x, 13, 5, 14, '4a3c78')
            s.disc(x + 2, 11, 2, '4a3c78')
            s.p(x + 1, 11, 'ff7a90')
            s.p(x + 3, 11, 'ff7a90')
    if gate == 2:
        s.rect(27, 4, 15, 23, '4c3a70')
        s.tri(34, 6, 7, 6, '6a5494')
        s.rect(30, 11, 9, 16, '7c2c50')
        for i, x in enumerate((4, 13, 22, 46, 55, 64)):
            s.star(x, 7 + i % 2 * 5, 'ffe27a')


def abyss(s):
    for r, c in ((14, '241a48'), (11, '3a2468'), (8, '5c3490'), (5, '9a5cd0'), (2, 'f0d0ff')):
        s.disc(35, 12, r, c)
    s.specks(22, 'a08ce0')
    for x in (4, 17, 53, 64):
        s.rect(x - 3, 20 - x % 5, 8, 2, '6a5c90')
        s.tri(x, 22 - x % 5 + 2, 1, 2, '4a3c6c')


def job_mine(s):
    s.spikes(0, '4c4048', '6c5c60', 9, 6)
    for x in (0, 31, 62):
        s.rect(x, 3, 3, 24, '8a6040')
    s.rect(0, 3, W, 2, '9a6c48')
    for x, c in ((10, '7cc8e0'), (22, 'e08a5c'), (40, '7cc8e0'), (54, 'd8d0e0')):
        s.crystal(x, 6, 2, c, 'ffffff')
    s.lamp(37, 8)


def job_market(s):
    for x, c in ((0, 'd8504c'), (28, '4c88c0'), (54, '58a060')):
        s.rect(x, 9, 13, 3, c)
        for i in range(0, 13, 4):
            s.rect(x + i, 9, 2, 4, 'fff4e0')
        s.rect(x, 12, 1, 15, '7a5438')
        s.rect(x + 12, 12, 1, 15, '7a5438')
        s.rect(x, 20, 13, 3, 'a87848')
        for i in range(2, 11, 3):
            s.rect(x + i, 18, 2, 2, ('f0b040', 'e06050', '80b850')[i % 3])


def job_alley(s):
    s.bricks('8a7468', '74605a')
    s.rect(26, 0, 17, FLOOR, 'e0b890')
    s.house(29, 9, 7, 'c89a78', '945848', 'ffe08a')
    s.rect(4, 6, 6, 7, 'ffd98a')
    s.rect(56, 6, 6, 7, 'ffd98a')
    s.rect(44, 22, 6, 5, '9a6c44')
    s.rect(45, 21, 4, 1, 'ffe070')


def job_herbs(s):
    s.cloud(26, 4, 'ffffff')
    s.hills(17, 3, '6aa868', 2)
    s.hills(22, 1, '54925a', 3)
    for i, x in enumerate(range(1, W, 5)):
        s.rect(x, 21, 1, 6, '3c7a44')
        s.rect(x - 1, 20 - i % 2, 3, 2, ('f0a0c8', 'ffffff', 'f4d860', 'b08ce8')[i % 4])


def job_pier(s):
    s.disc(36, 8, 4, 'ffe8b0')
    s.waves(15, '3f8cb0', 'a0dcec')
    s.rect(0, 23, W, 4, '9a7048')
    for x in (3, 20, 37, 54):
        s.rect(x, 18, 2, 9, '6a4a34')
    s.tri(54, 14, 5, 9, 'fff4e4')
    s.rect(48, 15, 12, 2, '8a4c3c')


def job_road(s):
    s.cloud(48, 4, 'ffffff')
    s.hills(18, 3, '9ab060', 2)
    s.hills(23, 1, '7c9450', 3)
    s.rect(27, 14, 14, 8, 'b88450')
    s.rect(28, 10, 12, 4, 'e0c890')
    s.disc(30, 24, 3, '5a3c2c')
    s.disc(38, 24, 3, '5a3c2c')
    s.rect(62, 12, 1, 15, '6a4a34')
    s.rect(59, 12, 8, 3, 'c89a60')


def job_stage(s):
    s.rect(0, 0, W, FLOOR, '4a2c54')
    for x in (12, 35, 56):
        for j in range(24):
            s.rect(x - j // 5, j, 2 + j // 5 * 2, 1, '9a6c80')
    for x in range(0, W, 4):
        s.rect(x, 0, 3, 5 + x % 3, 'c83c4c')
        s.rect(x, 0, 1, 5 + x % 3, 'e8606c')
    for x in range(2, W, 8):
        s.lamp(x, 25)


def job_gate(s):
    s.specks(16, 'cfd8ff', 0, 10)
    s.moon(48, 5, 3)
    s.rect(0, 13, W, 14, '4c5478')
    for x in range(0, W, 4):
        s.rect(x, 11, 2, 2, '4c5478')
    s.arch(26, 7, 17, '5c6488', '181c34')
    for x in range(30, 40, 3):
        s.rect(x, 10, 1, 17, '7c84a4')
    s.lamp(22, 15)
    s.lamp(46, 15)


def rest_ward(s):
    for x in (0, 34):
        s.rect(x + 11, 2, 12, 11, '8a6248')
        s.rect(x + 12, 3, 10, 9, 'a8d8ec')
        s.rect(x + 16, 3, 1, 9, '8a6248')
        s.rect(x + 12, 7, 10, 1, '8a6248')
        s.rect(x + 9, 1, 3, 13, 'f4a8a0')
        s.rect(x + 22, 1, 3, 13, 'f4a8a0')
    s.rect(0, 18, W, 9, 'c8a888')
    for x in (1, 35):
        s.rect(x, 12, 2, 20, '7a5038')
        s.rect(x + 30, 20, 2, 12, '7a5038')
        s.rect(x + 2, 14, 28, 14, 'f4f0e8')


def rest_spring(s):
    s.r.seed(2)
    s.specks(26, 'dce4ff', 0, 12)
    s.star(33, 4, 'ffe9a0')
    s.star(62, 7, 'c8d8ff', False)
    s.star(6, 6, 'c8d8ff', False)
    s.hills(15, 2, '2c3464', 2)
    s.waves(18, '4a90b0', 'a8e4ec')
    for x in (0, 33, 66):
        s.disc(x, 20, 3, '5a5c74')
        s.disc(x - 1, 19, 1, '8c90a8')


def ward_front():
    px = {}

    def rect(x, y, w, h, c):
        px.update({(i, j): rgb(c) for i in range(x, x + w) for j in range(y, y + h)})

    for x, cover, light, dark in ((1, '4f8fb8', '8cc4e0', '3a6c90'), (35, 'd88850', 'f4b880', 'a8643a')):
        rect(x + 1, 20, 30, 11, cover)
        rect(x + 1, 20, 30, 2, 'f8f4ec')
        rect(x + 1, 22, 30, 1, light)
        for i in range(x + 4, x + 30, 7):
            rect(i, 25, 2, 2, light)
        rect(x + 1, 30, 30, 4, dark)
        rect(x, 18, 2, 16, '7a5038')
        rect(x + 30, 20, 2, 14, '7a5038')
    return px


def spring_front():
    px = {}
    for y in range(21, H):
        for x in range(W):
            wave = (x * 2 + y * 5) % 17 < 4 and y % 3 == 0
            px[x, y] = rgb('c8f4f4' if y == 21 and x % 5 else 'a8e4ec' if wave else '58a8c0' if y < 27 else '4490ac')
    for x in range(0, W, 9):
        for i in range(-3, 5):
            for j in range(-2, 3):
                if i * i / 14 + j * j / 5 <= 1 and H - 3 + j < H:
                    px[(x + i) % W, H - 3 + j] = rgb('8c90a8' if j < 0 else '5a5c74')
    return px


def fronts():
    """쉬는 캐릭터 앞에 덮는 투명 배경 그림의 {파일 이름: 픽셀}."""
    return {'rest-ward-front': ward_front(), 'rest-spring-front': spring_front()}


PARTS = (('road', '길'), ('mid', '중간보스 터'), ('deep', '깊은 곳'), ('boss', '보스 방'))
REGIONS = (
    ('forest', '속삭이는 숲', forest, ('8cc4b0', 'd4e8b8'), '5a8a4a'),
    ('canyon', '수정 협곡', canyon, ('9a90dc', 'f0c8e0'), '8a78b8'),
    ('volcano', '잿빛 화산', volcano, ('6a4048', 'e88a50'), '5a4048'),
    ('drowned', '가라앉은 왕도', drowned, ('3a6a90', '8cc8cc'), '4a7a8c'),
    ('frost', '서리 성채', frost, ('88b4d8', 'dceef8'), 'cfe4f0'),
    ('night', '밤의 성', night, ('241c44', '5c3c74'), '3c3058'),
)
ZONES = ('등불의 계단', '가시 정원', '거울 회랑', '폭풍 첨탑', '잠긴 도서관', '거인의 심장', '모래의 방', '이름 없는 묘지', '별의 무덤', '첫 원정대장의 방')
OTHERS = (
    ('마을과 야영', (('village-day', '등불 마을 낮', village_day, ('8cc8ec', 'e0f0e8'), '7aa858'),
               ('village-dusk', '등불 마을 저녁', village_dusk, ('c0689c', 'ffb870'), '7a5a58'),
               ('village-night', '휴식: 등불 마을 밤', village_night, ('24305c', '4c5c90'), '3c4468'),
               ('camp', '정비: 야영지', camp, ('3c3c70', 'a87890'), '4c5a50'),
               ('growth', '성장: 별빛 제단', altar, ('d89038', 'f0b850'), 'c89048'))),
    ('던전과 원정', (('dungeon-gold', '황금 광산', gold_mine, ('4c3830', '6c5038'), '7a5838'),
               ('dungeon-forge', '잊힌 대장간', old_forge, ('4c4450', '4c4450'), '5c545c'),
               ('dungeon-library', '고대 서고', old_library, ('4a342c', '4a342c'), '7a5840'),
               ('maze', '심연의 미궁', maze, ('2f5058', '2f5058'), '46707a'),
               ('throne-1', '꺼진 하늘', lambda s: throne(s, 0), ('0c0a1c', '3c2850'), '34284c'),
               ('throne-2', '옛 원정대', lambda s: throne(s, 1), ('141030', '3c2c60'), '342c54'),
               ('throne-3', '마지막 등불', lambda s: throne(s, 2), ('181438', '6c3c70'), '4c3c64'),
               ('abyss', '심연', abyss, ('0c0820', '1c1238'), '3c2c60'))),
    ('리타이어', (('rest-ward', '요양소', rest_ward, ('e8dcc4', 'd8c4a4'), 'a87c58'),
              ('rest-spring', '별빛 온천', rest_spring, ('1c2450', '4a4a88'), '2c3858'))),
    ('일터', (('job-mine', '광산 채굴', job_mine, ('5c4c50', '7c6460'), '6c5850'),
            ('job-market', '시장 장사', job_market, ('9cd0ec', 'f0e8c8'), 'c0a078'),
            ('job-alley', '구걸', job_alley, ('e0b890', 'e0b890'), '9a8478'),
            ('job-herbs', '약초 캐기', job_herbs, ('a0d8e0', 'e8f4c8'), '6a9850'),
            ('job-pier', '낚시', job_pier, ('f0b0a0', 'ffe0b8'), '9a7048'),
            ('job-road', '짐 나르기', job_road, ('98d0f0', 'e8f0d0'), 'c0a070'),
            ('job-stage', '거리 공연', job_stage, ('4a2c54', '4a2c54'), 'a87048'),
            ('job-gate', '야간 경비', job_gate, ('202850', '404c80'), '5c6080'))),
)


def scenes():
    """(묶음, 파일 이름, 표시 이름, 픽셀) 목록."""
    out = []
    for i, (key, name, draw, sky, floor) in enumerate(REGIONS):
        for part, label in PARTS:
            dim = [f'{v:02x}' for c in sky for v in mix(rgb(c), (20, 14, 40), {'road': 0, 'mid': .18, 'deep': .4, 'boss': .3}[part])]
            s = Scene((''.join(dim[:3]), ''.join(dim[3:])), floor, i * 10 + len(part))
            draw(s, part)
            out.append((name, f'{key}-{part}', label, s.px))
    for z, name in enumerate(ZONES):
        s = Scene(('6a5a70', '6a5a70'), TOWER_FLOORS[z], z)
        tower(s, z)
        out.append(('별의 탑', f'tower-{z + 1}', name, s.px))
    for group, items in OTHERS:
        for i, (key, name, draw, sky, floor) in enumerate(items):
            s = Scene(sky, floor, i + 40)
            draw(s)
            out.append((group, key, name, s.px))
    return out


WIDE_W, WIDE_H, WIDE_FLOOR = 164, 72, 56


class Wide(Scene):
    """팝업 장면용 164x72 배경. 발이 y=62에 닿는 길을 땅 가운데에 둠."""
    W, H, FLOOR, TILE = WIDE_W, WIDE_H, WIDE_FLOOR, 41

    def floor(self, c):
        base = rgb(c)
        for y in range(self.FLOOR, self.H):
            for x in range(self.W):
                if y == self.FLOOR:
                    tone = mix(base, (255, 255, 235), .3)
                elif 59 <= y < 66:
                    tone = mix(base, (232, 206, 160), .28 if 59 < y < 65 else .16)
                else:
                    tone = mix(base, (12, 10, 24), min(.5, (y - self.FLOOR) * .03))
                self.px[x, y] = tone
        for _ in range(70):
            x, y = self.r.randrange(self.W), self.r.randrange(self.FLOOR + 2, self.H)
            self.px[x, y] = mix(self.px[x, y], (12, 10, 24) if x % 3 else (255, 250, 220), .25)

    def far(self, y, amp, c, haze=.45, k=2, ph=0.0):
        """하늘빛을 섞어 멀리 보이게 한 능선."""
        sky = self.px[0, y - 6]
        self.hills(y, amp, ''.join(f'{v:02x}' for v in mix(rgb(c), sky, haze)), k, ph)

    def cottage(self, x, w, h, wall, roof, lit, chimney=True):
        base = self.FLOOR
        if chimney:
            self.rect(x + w - 7, base - h - 9, 4, 9, '6a4a44')
        for j in range(12):
            half = round((w / 2 + 3) * (j + 1) / 12)
            self.rect(x + w // 2 - half, base - h - 12 + j, half * 2, 1, roof if j % 3 else '3a2a3c')
        self.rect(x, base - h, w, h, wall)
        self.rect(x, base - h, w, 1, '3a2a3c')
        self.rect(x, base - 2, w, 2, '5a4a4c')
        for wx in (x + 3, x + w - 9):
            self.rect(wx - 1, base - h + 4, 8, 8, '4a3438')
            self.rect(wx, base - h + 5, 6, 6, lit)
            self.rect(wx + 2, base - h + 5, 1, 6, '4a3438')
            self.rect(wx, base - h + 7, 6, 1, '4a3438')
        self.rect(x + w // 2 - 3, base - 11, 6, 11, '6a4230')
        self.p(x + w // 2 + 1, base - 5, 'ffd36b')

    def well(self, x):
        base = self.FLOOR + 1
        self.rect(x, base - 7, 14, 7, '8a8c98')
        self.rect(x, base - 7, 14, 1, 'b8bac4')
        for i in range(x + 2, x + 14, 4):
            self.rect(i, base - 5, 1, 4, '62647a')
        for i in (x + 1, x + 12):
            self.rect(i, base - 17, 1, 10, '6a4a34')
        self.tri(x + 7, base - 17, 9, 6, '9a5044', 'b8685a')
        self.rect(x + 7, base - 16, 1, 6, '3a2a2a')
        self.rect(x + 6, base - 11, 3, 3, '7a5438')

    def lantern(self, x, glow):
        base = self.FLOOR + 2
        self.rect(x, base - 20, 2, 20, '3c3448')
        self.rect(x - 2, base - 26, 6, 6, '3c3448')
        self.rect(x - 1, base - 25, 4, 4, glow)
        self.rect(x, base - 27, 2, 1, '3c3448')


def wide_forest(s, part):
    s.far(34, 6, '3f7a5c', .5, 2, 1)
    s.far(43, 5, '2f6b4a', .2, 3)
    if part != 'boss':
        deep = part == 'deep'
        for x in range(3, 164, 11 if deep else 17):
            s.pine(x, 22 + x * 7 % 11, '1d3f3b' if deep else '2a5c46', '2a5a4c' if deep else '437f58')
    if part == 'road':
        for x, h in ((20, 30), (104, 34)):
            s.tree(x, h, '5a4030', '3f8f4e', '7cc163')
        for x in range(8, 164, 41):
            s.rect(x, 53, 1, 3, '3c6a34')
            s.p(x, 52, 'f4d860')
    if part == 'mid':
        s.moon(128, 12, 6)
        for x, h in ((14, 20), (50, 12), (96, 16), (140, 24)):
            s.crystal(x, h, 3, '5e6874', '8b97a0')
            s.rect(x - 2, 55 - h // 2, 3, 1, '9ac86a')
    if part == 'deep':
        for x in (8, 60, 118):
            s.trunk(x, 9, '2b2430', '4a3f4c')
        for x, y in ((28, 20), (40, 34), (86, 14), (102, 30), (146, 24), (156, 40)):
            s.lamp(x, y, 'b8f27c')
        for x in (36, 92, 100, 150):
            s.rect(x, 51, 2, 5, 'd8cfc0')
            s.rect(x - 2, 49, 6, 2, 'c8506a')
            s.rect(x - 1, 48, 4, 1, 'e0708a')
    if part == 'boss':
        for x, y, r, c in ((82, 14, 26, '2d4a30'), (52, 6, 18, '3c5f38'), (112, 6, 18, '35552f'), (6, 4, 16, '2d4a30'), (158, 4, 16, '35552f')):
            s.disc(x, y, r, c)
        s.trunk(72, 22, '3a2a2c', '5c4440')
        for x in (76, 86):
            s.rect(x, 24, 4, 3, 'd7f25a')
        s.rect(77, 34, 12, 4, '160f18')
        for x in (24, 140):
            s.trunk(x, 6, '32262a', '4c3a38')
    s.grass(70, '6db35a' if part == 'road' else '3f7a4a')


def wide_canyon(s, part):
    s.peaks(s.FLOOR, 36, '6a5aa8', '8a78c8', 41)
    s.far(45, 5, '7a64a8', .2, 4)
    if part in ('road', 'mid'):
        for x, h in ((8, 18), (16, 10), (58, 24), (100, 14), (108, 22), (150, 16)):
            s.crystal(x, h, 3, 'a07ae0', 'dcc4ff')
    if part == 'mid':
        s.hills(50, 2, 'b58a78', 3)
        for x, h in ((34, 30), (128, 36)):
            s.crystal(x, h, 6, 'd86aa8', 'ffc0e0')
    if part == 'deep':
        s.rect(0, 0, 164, s.FLOOR, '3a2f68')
        s.far(44, 7, '2c2450', 0, 3)
        for x in range(6, 164, 23):
            s.crystal(x, 9 + x % 13, 3, '6f5ac8', 'a894f0', 0, False)
        for x in range(2, 164, 29):
            s.crystal(x, 14 + x % 11, 3, '58c0d8', 'c0f4ff')
    if part == 'boss':
        s.rect(0, 0, 164, s.FLOOR, '43376f')
        for x in (6, 47, 88, 129):
            s.rect(x, 5, 28, 51, 'cfc3ea')
            s.rect(x + 2, 7, 24, 49, '8fb4dc')
            for d in range(18):
                s.p(x + 4 + d, 28 - d, 'e8f8ff')
                s.p(x + 4 + d, 36 - d, 'c4e0f4')
        for x in (41, 123):
            s.crystal(x, 22, 3, 'a07ae0', 'dcc4ff')
    s.specks(20, 'dcc4ff', 0, 30)


def wide_volcano(s, part):
    if part != 'deep':
        s.tri(114, s.FLOOR, 58, 44, '4a3038', '5f3d42')
        s.rect(108, 12, 13, 3, 'ff9a3c')
        for i in range(14):
            s.rect(113 + (0, 1, 2, 1, 0, -1, -2, -1)[i % 8], 14 + i * 3, 3, 3, 'f2602c')
        s.cloud(100, 7, '6b4a50')
        s.cloud(110, 3, '7a5a5c')
    s.far(46, 5, '3c2830', 0, 3)
    if part == 'road':
        s.tri(28, s.FLOOR, 24, 24, '3c2830', '503640')
        for x in (62, 148):
            s.rect(x, 32, 2, 24, '241a22')
            s.rect(x - 5, 37, 5, 2, '241a22')
            s.rect(x + 2, 43, 6, 2, '241a22')
            s.rect(x - 5, 33, 2, 4, '241a22')
    if part == 'mid':
        for x in (12, 53, 94, 135):
            s.column(x, 24, 7, '3a2830', '62464c')
            s.flame(x + 3, 21)
    if part == 'deep':
        s.rect(0, 0, 164, s.FLOOR, '3a2028')
        s.spikes(0, '26161e', '54303a', 41 // 3, 18)
        for x in (18, 70, 121):
            s.rect(x, 0, 7, s.FLOOR, 'e8582a')
            s.rect(x + 2, 0, 3, s.FLOOR, 'ffc04a')
        s.rect(0, 50, 164, 6, 'ff8a34')
        for x in range(0, 164, 41):
            s.rect(x + 8, 51, 9, 1, 'ffd060')
    if part == 'boss':
        s.rect(0, 42, 164, 14, 'f0602c')
        for x in range(164):
            if x % 41 % 9 < 4:
                s.p(x, 44 + x % 41 % 7, 'ffd060')
        for x in (8, 49, 90, 131):
            for j in range(42):
                s.rect(x + round(math.sin(j / 8) * 4), 14 + j, 4, 1, 'd8c8b0' if j % 5 else '9a8878')
    s.specks(34, 'ffb050', 0, 52)


def wide_drowned(s, part):
    if part != 'deep':
        s.far(34, 4, '35708a', .4, 3)
        for x, t, w in ((6, 22, 14), (34, 30, 10), (78, 14, 15), (112, 28, 12), (142, 20, 13)):
            s.tower(x, t, w, '2f5a78', '4a7e98', 'ffe27a')
            s.rect(x + 2, t + 12, 2, 3, 'ffe27a')
    if part == 'road':
        s.waves(42, '2f7f9c', '7fd0dc')
        for x in (24, 64, 98, 154):
            s.column(x, 26 + x % 11, 5, '8fb0b4', 'c8dcd8', True)
    if part == 'mid':
        for x in (20, 102):
            s.arch(x, 10, 40, '547a88', '1f4258')
            for i in range(x + 8, x + 34, 6):
                s.rect(i, 22, 1, 34, '9ab8bc')
        s.waves(48, '2f7f9c', '7fd0dc')
    if part == 'deep':
        for x in range(4, 164, 41):
            s.column(x, 8, 8, '3f7c94', '78b4c0')
        for x in (18, 30, 56, 72, 100, 112, 140, 152):
            for j in range(20 + x % 7):
                s.p(x + round(math.sin(j / 3) * 2), 55 - j, '3fae88')
                s.p(x + 1 + round(math.sin(j / 3) * 2), 55 - j, '2f8a70')
        s.specks(40, 'bdf0f4')
    if part == 'boss':
        s.rect(0, 0, 164, s.FLOOR, '1f3c5c')
        s.rect(60, 8, 44, 48, 'c0a45a')
        s.rect(64, 14, 36, 42, '2f5078')
        for x in (64, 82, 100):
            s.star(x, 7, 'ffe27a')
        for x in (8, 34, 124, 150):
            s.column(x, 12, 6, '54829c', '8fc0cc')
        for x in (22, 138):
            for j in range(30):
                s.rect(x + (j % 8 if j % 16 < 8 else 8 - j % 8), j, 2, 1, 'ffef8a')
        s.waves(52, '2f7f9c', '7fd0dc')


def wide_frost(s, part):
    if part in ('road', 'mid'):
        s.peaks(s.FLOOR, 40, '7fa4c4', 'a8c8dc', 41, 'f4fbff')
    s.far(47, 4, 'e4f2f8', .2, 3)
    if part == 'road':
        for x, h in ((8, 24), (22, 18), (66, 28), (96, 18), (150, 26)):
            s.pine(x, h, '4a7a8c', 'e8f6fa')
        s.tower(116, 26, 14, '6a88a8', '8fb0c8')
        s.tri(122, 25, 9, 8, 'e8f6fa', 'ffffff')
    if part == 'mid':
        for x in (12, 56, 100, 144):
            s.crystal(x, 24 + x % 9, 5, '8fc8e4', 'e4f8ff')
    if part == 'deep':
        s.bricks('6f90b0', '5a7898')
        s.spikes(0, 'c4e8f8', 'ffffff', 41 // 4, 16)
        for x in (20, 102):
            s.arch(x, 18, 30, '8fb0c8', '2f4a6c')
    if part == 'boss':
        s.rect(0, 0, 164, s.FLOOR, '587ca4')
        for i, x in enumerate((10, 51, 92, 133)):
            s.rect(x, 4, 21, 42, 'dcecf4')
            for a in range(19):
                for b in range(40):
                    s.p(x + 1 + a, 5 + b, ('a8dcf4', 'f4c8dc')[i % 2] if (a + b) % 7 else 'ffffff')
            s.rect(x + 10, 5, 1, 40, '7898b4')
            s.rect(x + 1, 24, 19, 1, '7898b4')
        s.rect(60, 49, 44, 7, 'e4f4fc')
    s.specks(46, 'ffffff', 0, 54)


def wide_night(s, part):
    s.specks(36, 'b8a8e0', 0, 30)
    if part == 'road':
        s.moon(82, 13, 9, 'e8d8f4', '3a2c5c')
        for x, t in ((4, 26), (30, 16), (44, 30), (108, 20), (126, 32), (146, 18)):
            s.tower(x, t, 13, '1e1838', '3c3060', 'e85a7a')
            s.rect(x + 3, t + 14, 2, 3, 'e85a7a')
        s.far(47, 4, '2a2044', 0, 3)
    if part == 'mid':
        s.bricks('3a3054', '2a2240')
        for x in (20, 61, 102, 143):
            s.rect(x, 5, 15, 34, 'a83c58')
            s.tri(x + 7, 44, 7, 5, '3a3054')
            for dx, dy in DIAMOND:
                s.rect(x + 6 + dx * 2, 19 + dy * 2, 2, 2, 'e8c060')
    if part == 'deep':
        s.bricks('2c2444', '1e1834')
        for x in (8, 49, 90, 131):
            s.arch(x, 14, 26, '4a3c68', '100c20')
            s.lamp(x + 13, 22, 'c07cff')
    if part == 'boss':
        s.rect(0, 0, 164, s.FLOOR, '1c1434')
        for x in (4, 34, 124, 154):
            s.column(x, 7, 8, '3c3060', '6a5890')
        s.disc(82, 24, 20, '7a3cb0')
        s.disc(82, 24, 14, '3a1c60')
        s.disc(82, 24, 9, '0c0818')
        for x, y in ((54, 10), (110, 10), (50, 36), (114, 36), (82, 1)):
            s.star(x, y, 'e0a8ff')


def wide_village(s, sky_time):
    day, dusk = sky_time == 'day', sky_time == 'dusk'
    lit = '8cb8d8' if day else 'ffd36b'
    if day:
        s.cloud(34, 9, 'ffffff')
        s.cloud(100, 6, 'f4faff')
        s.cloud(146, 13, 'ffffff')
    elif dusk:
        s.disc(84, 34, 12, 'ffe08a')
    else:
        s.specks(46, 'cfd8ff', 0, 30)
        s.moon(86, 11, 6, 'f3edcf', '262f60')
    far = {'day': '86b86a', 'dusk': '8a5a6c', 'night': '2c3460'}[sky_time]
    s.far(41, 6, far, .35, 2)
    s.far(49, 3, far, 0, 3, 1)
    walls = {'day': ('e8d0a8', 'f0dcb8'), 'dusk': ('a87468', 'b08070'), 'night': ('4a5276', '525a80')}[sky_time]
    roofs = {'day': ('c05a4a', '4f7fae', 'c88a3c'), 'dusk': ('7a3c48', '4a4470', '8a503c'), 'night': ('34305a', '303a66', '40305a')}[sky_time]
    s.cottage(5, 32, 21, walls[0], roofs[0], lit)
    s.cottage(62, 26, 18, walls[1], roofs[1], lit, False)
    s.cottage(123, 34, 22, walls[0], roofs[2], lit)
    s.well(43)
    s.lantern(104, 'f8f4e0' if day else 'ffd36b')
    for x in (38, 40, 94, 116, 160):
        s.disc(x, 54, 2, '4a8a4a' if day else '33584a' if dusk else '26444c')
    s.grass(50, {'day': '7cc163', 'dusk': '6a7a4a', 'night': '3c5a5c'}[sky_time])


def wide_camp(s):
    s.specks(36, 'e0dcff', 0, 24)
    s.moon(136, 10, 5)
    s.far(36, 7, '3c4a68', .35, 2)
    for x in range(6, 164, 13):
        s.pine(x, 17 + x * 5 % 9, '26384c', '34506a')
    s.tri(24, 58, 24, 30, 'b87848', 'd89a5c')
    s.tri(24, 58, 8, 17, '4a2c2c')
    s.rect(24, 27, 1, 4, '6a4a34')
    for dx, dy in ((-9, 0), (-6, 2), (-2, 3), (3, 3), (7, 2), (10, 0)):
        s.rect(82 + dx, 59 + dy, 3, 2, '8a8890')
    for i in range(12):
        s.p(76 + i, 61 - i // 3, '6a4228')
        s.p(88 - i, 61 - i // 3, '4a2c1c')
    s.rect(144, 47, 16, 11, '8a6a4a')
    s.rect(144, 47, 16, 2, 'a88660')
    s.rect(151, 47, 2, 11, '5a4030')


def wide_altar(s):
    for x in range(10, 164, 24):
        for y in range(s.FLOOR):
            half = 1 + y // 12
            s.rect(x - half, y, half * 2, 1, 'f4c860' if x != 82 else 'fff0b0')
    for x, y in ((24, 14), (48, 26), (68, 8), (100, 18), (120, 30), (144, 10)):
        s.star(x, y, 'fffbe0')
    for y, half, c in ((53, 48, 'e8cc88'), (50, 36, 'f8e8b8'), (47, 24, 'fff4d0')):
        s.rect(82 - half, y, half * 2, 4, c)
        s.rect(82 - half, y + 3, half * 2, 1, 'b89458')
    for x in (20, 140):
        s.column(x, 22, 5, 'e8cc88', 'fff4d0')
        s.lamp(x + 2, 19, 'ffffff')


def wide_ward(s):
    s.rect(0, 0, 164, 46, 'e8dcc4')
    s.rect(0, 44, 164, 12, 'c8a888')
    s.rect(0, 44, 164, 1, 'a88868')
    for x in (26, 108):
        s.rect(x, 7, 30, 28, '8a6248')
        s.rect(x + 2, 9, 26, 24, 'a8d8ec')
        s.disc(x + 21, 16, 4, 'fff4c0')
        s.rect(x + 14, 9, 2, 24, '8a6248')
        s.rect(x + 2, 20, 26, 2, '8a6248')
        for side in (x - 6, x + 28):
            s.rect(side, 5, 8, 32, 'f4a8a0')
            s.rect(side + 3, 5, 2, 32, 'd8807c')
    for x in (76, 157):
        s.rect(x, 30, 10, 2, '7a5038')
        s.rect(x + 3, 25, 4, 5, '6ac0a0')
        s.rect(x + 4, 22, 2, 3, 'e8f4ee')
    for x in (8, 90):
        s.rect(x, 36, 4, 36, '7a5038')
        s.rect(x + 62, 50, 4, 22, '7a5038')
        s.rect(x + 4, 46, 58, 18, 'f4f0e8')
        s.rect(x + 6, 42, 18, 9, 'ffffff')
        s.rect(x + 6, 50, 18, 1, 'd0ccc4')


def wide_spring(s):
    s.specks(50, 'dce4ff', 0, 28)
    for x, y in ((24, 9), (78, 6), (146, 13)):
        s.star(x, y, 'ffe9a0')
    s.moon(116, 12, 7, 'f3edcf', '232c5c')
    s.far(36, 6, '2c3464', .3, 2)
    for x in range(5, 164, 19):
        s.pine(x, 14 + x % 8, '1c2448', '2c3868')
    s.waves(48, '4a90b0', 'a8e4ec')
    for x in range(2, 164, 23):
        s.disc(x, 48, 5, '5a5c74')
        s.disc(x - 1, 46, 3, '8c90a8')


def wide_ward_front():
    px = {}

    def rect(x, y, w, h, c):
        px.update({(i, j): rgb(c) for i in range(x, x + w) for j in range(y, y + h) if j < WIDE_H})

    for x, cover, light, dark in ((8, '4f8fb8', '8cc4e0', '3a6c90'), (90, 'd88850', 'f4b880', 'a8643a')):
        rect(x + 4, 54, 58, 12, cover)
        rect(x + 4, 54, 58, 3, 'f8f4ec')
        rect(x + 4, 57, 58, 1, light)
        for i in range(x + 10, x + 58, 10):
            rect(i, 60, 3, 3, light)
        rect(x + 4, 66, 58, 4, dark)
        rect(x, 40, 4, 32, '7a5038')
        rect(x + 62, 50, 4, 22, '7a5038')
    return px


def wide_spring_front():
    px = {}
    for y in range(55, WIDE_H):
        for x in range(WIDE_W):
            wave = (x % 41 * 2 + y * 5) % 17 < 4 and y % 3 == 0
            px[x, y] = rgb('c8f4f4' if y == 55 and x % 5 else 'a8e4ec' if wave else '58a8c0' if y < 64 else '4490ac')
    for x in range(0, WIDE_W, 41):
        for centre, size in ((8, 7), (29, 5)):
            for i in range(-size, size + 1):
                for j in range(-3, 3):
                    if i * i / size ** 2 + j * j / 9 <= 1:
                        px[(x + centre + i) % WIDE_W, 69 + j] = rgb('8c90a8' if j < 0 else '5a5c74')
    return px


def wide_fronts():
    """팝업 장면에서 쉬는 캐릭터 앞에 덮는 투명 배경 그림의 {파일 이름: 픽셀}."""
    return {'wide-rest-ward-front': wide_ward_front(), 'wide-rest-spring-front': wide_spring_front()}


def wide_tower(s, zone):
    """별의 탑 열 구역. 작은 그림과 같은 벽돌색과 표식을 넓게 반복."""
    c, line = TOWER_BRICKS[zone]
    s.bricks(c, line)
    every = range(0, 164, 41)
    if zone == 0:
        for i in range(12):
            s.rect(40 + i * 9, 54 - i * 4, 124, 5, '8a7890')
        for x in every:
            s.lamp(x + 14, 14)
    if zone == 1:
        for x in every:
            for j in range(48):
                s.p(x + 8 + round(math.sin(j / 5) * 3), j, '2c4030')
                if j % 7 == 3:
                    s.rect(x + 9 + round(math.sin(j / 5) * 3), j, 3, 2, '9ac86a')
            s.disc(x + 8, 16 + x % 3 * 4, 4, 'd8486a')
    if zone == 2:
        for x in every:
            s.rect(x + 8, 7, 24, 45, 'e0d0a0')
            s.rect(x + 10, 9, 20, 41, 'b0d0ec')
            for d in range(17):
                s.rect(x + 11 + d, 30 - d, 2, 1, 'ffffff')
    if zone == 3:
        for x in (20, 102):
            s.rect(x, 0, 42, 50, '28345c')
        for x in (41, 123):
            for j in range(42):
                s.rect(x + (j % 12 if j % 24 < 12 else 12 - j % 12) - 5, j, 3, 1, 'fff08a')
    if zone == 4:
        for y in (2, 20, 38):
            s.rect(0, y + 14, 164, 2, 'a87c50')
            for i in range(0, 164, 3):
                k = i % 41 // 3 + y
                s.rect(i, y + k % 5, 2, 14 - k % 5, ('b0483c', '3f7088', 'c89a48', '5a8050')[k % 4])
    if zone == 5:
        for x in (82,):
            s.disc(x - 11, 16, 13, 'c8404c')
            s.disc(x + 11, 16, 13, 'c8404c')
            for j in range(24):
                s.rect(x - 23 + j, 21 + j, max(1, 47 - j * 2), 1, 'c8404c')
            s.rect(x - 15, 9, 6, 5, 'f49098')
        for x in (10, 148):
            s.rect(x, 0, 6, s.FLOOR, '9a3440')
    if zone == 6:
        s.far(43, 6, 'e0c080', 0, 2)
        for x in (40, 122):
            s.tri(x, 20, 15, 18, 'f4dca0')
            for j in range(30):
                s.p(x, 20 + j, 'f4dca0')
            s.tri(x, 50, 10, 6, 'f4dca0')
    if zone == 7:
        for x in every:
            for dx, h in ((6, 22), (26, 17)):
                s.rect(x + dx, s.FLOOR - h, 12, h, '98a4a4')
                s.rect(x + dx + 2, s.FLOOR - h - 2, 8, 2, '98a4a4')
                for a, b in DIAMOND:
                    s.rect(x + dx + 5 + a * 2, s.FLOOR - h + 7 + b * 2, 2, 2, '5a6468')
        s.specks(20, '7cf0c8')
    if zone == 8:
        s.rect(0, 0, 164, s.FLOOR, '1a1a3c')
        s.specks(26, '8890c8', 0, 40)
        for x in every:
            s.star(x + 11, 9 + x % 4 * 3, '8890c8')
        for x in (30, 76, 134):
            s.tri(x, s.FLOOR, 9, 28, '6a70a8', '9098d0')
    if zone == 9:
        s.arch(60, 4, 44, 'c0a060', '1c1430')
        s.disc(82, 26, 6, 'ffd36b')
        s.lamp(82, 26, 'ffffff')
        for x in (14, 134):
            s.rect(x, 5, 16, 34, '3c5a90')
            s.star(x + 8, 18, 'ffe27a')


def wide_gold_mine(s):
    s.spikes(0, '3c2c28', '6a5040', 41 // 3, 14)
    for x in range(2, 164, 41):
        s.rect(x, 8, 6, s.FLOOR - 8, '8a6040')
        s.rect(x, 8, 2, s.FLOOR - 8, '9a7450')
    s.rect(0, 8, 164, 5, '9a6c48')
    for x, r in ((24, 10), (70, 7), (112, 12), (146, 8)):
        s.disc(x, s.FLOOR, r, 'e8b030')
        s.disc(x - 2, s.FLOOR - 4, r - 4, 'ffe070')
    s.specks(30, 'ffe070')


def wide_forge(s):
    s.bricks('4c4450', '3a343e')
    s.rect(62, 10, 40, 46, '6a5a5c')
    s.rect(68, 24, 28, 32, 'f0702c')
    s.rect(75, 33, 14, 23, 'ffd060')
    for x in (24, 140):
        s.disc(x, 20, 13, '8a6a4c')
        s.disc(x, 20, 6, '4c4450')
    for x in (8, 118):
        s.rect(x, 45, 18, 5, '9aa4b0')
        s.rect(x + 5, 50, 8, 6, '7a8490')
    s.specks(18, 'ffb050', 0, 52)


def wide_library(s):
    s.rect(0, 0, 164, s.FLOOR, '4a342c')
    for y in (0, 19, 38):
        s.rect(0, y + 16, 164, 2, 'b08450')
        for i in range(0, 164, 3):
            k = i % 41 // 3
            if k % 7:
                s.rect(i, y + (k * 5 + y) % 4, 2, 16 - (k * 5 + y) % 4, ('3c7888', '8a4a7c', 'b89048', '4c7c58', 'a84a3c')[(k * 3 + y) % 5])
            else:
                s.rect(i, y, 2, 16, '8a6440')
    for x, y in ((48, 12), (98, 28), (132, 8)):
        s.rect(x, y, 10, 6, 'fff4d8')
        s.rect(x + 5, y, 1, 6, 'c8a878')


def wide_maze(s):
    s.bricks('2f5058', '233e46')
    for x, glow in zip((8, 49, 90, 131), ('7cf0e0', 'ff9ad0', 'b0f27c', '7cf0e0')):
        s.arch(x, 14, 26, '58808a', '0c1a20')
        s.lamp(x + 13, 9, glow)
    s.specks(20, '7cf0e0')


def wide_throne(s, gate):
    s.specks(60, 'd0c4ff', 0, 44)
    if gate == 0:
        s.disc(82, 22, 20, 'e8a040')
        s.disc(82, 22, 16, '08060f')
        s.far(48, 4, '241a3c', 0, 3)
    if gate == 1:
        for x in range(4, 164, 41):
            for dx, top in ((0, 28), (20, 34)):
                s.rect(x + dx, top, 11, s.FLOOR - top, '4a3c78')
                s.disc(x + dx + 5, top - 4, 5, '4a3c78')
                s.rect(x + dx + 2, top - 5, 2, 2, 'ff7a90')
                s.rect(x + dx + 7, top - 5, 2, 2, 'ff7a90')
    if gate == 2:
        s.rect(64, 8, 36, 48, '4c3a70')
        s.tri(82, 14, 17, 13, '6a5494')
        s.rect(71, 24, 22, 32, '7c2c50')
        for i, x in enumerate((8, 30, 52, 112, 134, 156)):
            s.star(x, 12 + i % 2 * 14, 'ffe27a')


def wide_abyss(s):
    for r, c in ((34, '241a48'), (27, '3a2468'), (20, '5c3490'), (12, '9a5cd0'), (5, 'f0d0ff')):
        s.disc(82, 26, r, c)
    s.specks(60, 'a08ce0')
    for x in (10, 40, 124, 152):
        y = 42 - x % 7
        s.rect(x - 7, y, 18, 4, '6a5c90')
        s.tri(x + 2, y + 9, 5, 5, '4a3c6c')


WIDE_PLACES = tuple(
    (f'tower-{z + 1}', lambda s, z=z: wide_tower(s, z), (TOWER_BRICKS[z][0], TOWER_BRICKS[z][0]), TOWER_FLOORS[z])
    for z in range(10)
) + (
    ('dungeon-gold', wide_gold_mine, ('4c3830', '6c5038'), '7a5838'),
    ('dungeon-forge', wide_forge, ('4c4450', '4c4450'), '5c545c'),
    ('dungeon-library', wide_library, ('4a342c', '4a342c'), '7a5840'),
    ('maze', wide_maze, ('2f5058', '2f5058'), '46707a'),
    ('throne-1', lambda s: wide_throne(s, 0), ('0c0a1c', '3c2850'), '34284c'),
    ('throne-2', lambda s: wide_throne(s, 1), ('141030', '3c2c60'), '342c54'),
    ('throne-3', lambda s: wide_throne(s, 2), ('181438', '6c3c70'), '4c3c64'),
    ('abyss', wide_abyss, ('0c0820', '1c1238'), '3c2c60'),
)


WIDE_REGIONS = {'forest': wide_forest, 'canyon': wide_canyon, 'volcano': wide_volcano,
                'drowned': wide_drowned, 'frost': wide_frost, 'night': wide_night}
WIDE_OTHERS = (
    ('village-day', lambda s: wide_village(s, 'day'), ('8cc8ec', 'e0f0e8'), '7aa858'),
    ('village-dusk', lambda s: wide_village(s, 'dusk'), ('c0689c', 'ffb870'), '7a5a58'),
    ('village-night', lambda s: wide_village(s, 'night'), ('24305c', '4c5c90'), '3c4468'),
    ('camp', wide_camp, ('3c3c70', 'a87890'), '4c5a50'),
    ('growth', wide_altar, ('d89038', 'f0b850'), 'c89048'),
    ('rest-ward', wide_ward, ('e8dcc4', 'd8c4a4'), 'a87c58'),
    ('rest-spring', wide_spring, ('1c2450', '4a4a88'), '2c3858'),
)


def wide_scenes():
    """팝업 장면 배경의 {파일 이름: 픽셀}. 이름은 상태바 배경 이름 앞에 wide- 를 붙인 것."""
    out = {}
    for i, (key, _, _, sky, floor) in enumerate(REGIONS):
        for part, _ in PARTS:
            dim = [''.join(f'{v:02x}' for v in mix(rgb(c), (20, 14, 40), {'road': 0, 'mid': .18, 'deep': .4, 'boss': .3}[part])) for c in sky]
            s = Wide(dim, floor, i * 10 + len(part))
            WIDE_REGIONS[key](s, part)
            out[f'wide-{key}-{part}'] = s.px
    for i, (key, draw, sky, floor) in enumerate(WIDE_OTHERS):
        s = Wide(sky, floor, i + 70)
        draw(s)
        out[f'wide-{key}'] = s.px
    for i, (key, draw, sky, floor) in enumerate(WIDE_PLACES):
        s = Wide(sky, floor, i + 90)
        draw(s)
        out[f'wide-{key}'] = s.px
    return out
