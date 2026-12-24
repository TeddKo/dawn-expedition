"""플레이어 캐릭터 '원정대장'의 그림: 직업 12 x 모습 2 x (기본 + 전직 2갈래 x 2단계)."""
import math

GOLD, WOOD, IRON, STEEL, DARK = 'f0c65a', '8b5e3a', 'aab4c4', 'dfe6ee', '2e2838'


def star(c, x, y, r, col):
    k = r * .3
    c.P([(x, y - r), (x + k, y - k), (x + r, y), (x + k, y + k), (x, y + r), (x - k, y + k), (x - r, y), (x - k, y - k)], col, True)


# ---- 머리 장비: 실루엣의 위쪽이 직업을 말한다. a = 강조색 ----
def h_band(c, a):    c.L(9.5, 8.5, 22.5, 8.5, 1.8, a); c.P([(23, 8), (29, 5), (27, 9), (29, 12)], a)
def h_helm(c, a):    c.P([(9, 11), (9.5, 6), (13, 3.5), (19, 3.5), (22.5, 6), (23, 11), (20, 8.5), (12, 8.5)], IRON); c.L(16, 1.5, 16, 8, 1.8, a)
def h_wing(c, a):    h_helm(c, a); c.P2([(9.5, 8), (3, 1), (4, 6), (3, 7), (9.5, 11)], 'fffaf0')
def h_circlet(c, a): c.L(10, 8.5, 22, 8.5, 1.2, DARK); c.P([(14, 8), (16, 3), (18, 8), (16, 10)], a, True)
def h_crest(c, a):   h_helm(c, a); c.P2([(10, 7), (3, 4), (8, 3), (6, 1), (13, 5)], a)
def h_plume(c, a):   h_helm(c, a); c.P([(14, 4), (15, 1), (24, 1), (29, 6), (22, 4), (18, 5)], a)
def h_horn(c, a):    c.P2([(10, 9), (3, 8), (2, 1), (6, 5), (12, 6)], 'f3e2c0'); c.L(9.5, 8, 22.5, 8, 2.6, a)
def h_crown(c, a):   c.P([(9.5, 8.5), (8.5, 2), (12.5, 5), (16, 1), (19.5, 5), (23.5, 2), (22.5, 8.5)], a)
def h_iron(c, a):    c.P([(9, 10), (9, 6), (12, 4), (20, 4), (23, 6), (23, 10), (20, 7.5), (12, 7.5)], a); c.P2([(10, 6), (7, 2), (12, 4)], IRON)
def h_scout(c, a):   c.P([(8, 9), (12, 3), (21, 3.5), (26, 9)], a); c.P([(12, 4), (4, 1), (9, 7)], 'e8584a')
def h_brim(c, a):    c.P([(11, 7), (12, 2), (20, 2), (21, 7)], a); c.L(4, 8, 28, 8, 2, a); c.L(11.5, 6, 20.5, 6, 1, GOLD, True)
def h_fin(c, a):     c.L(9.5, 8.5, 22.5, 8.5, 1.8, a); c.P2([(9.5, 9), (1, 2), (4, 8), (1, 11), (9.5, 12)], '7ae8d0')
def h_hood(c, a):    c.P([(7, 17), (7.5, 8), (12, 3), (16, 1), (20, 3), (24.5, 8), (25, 17), (22, 14), (22, 9.5), (16, 7), (10, 9.5), (10, 14)], a)
def h_mask(c, a):    h_hood(c, a); c.P([(9.5, 16), (22.5, 16), (20, 19.5), (12, 19.5)], 'd8453a')
def h_veil(c, a):    c.P2([(12, 6), (6, 9), (3, 20), (7, 18), (10, 11)], a); c.L(10, 8, 22, 8, 1.2, GOLD); c.P([(10, 16), (22, 16), (19, 19), (13, 19)], a, True)
def h_knot(c, a):    c.E(16, 4, 3.4, 3, DARK); c.L(12.5, 5.5, 19.5, 5.5, 1.4, a); c.L(10, 8.5, 22, 8.5, 1.6, a)
def h_wizard(c, a):  c.P([(10, 8), (14, 3), (23, 1), (19, 4), (22, 8)], a); c.L(6, 8.5, 26, 8.5, 2, a); c.L(11, 7, 21, 7, 1, GOLD, True)
def h_archwiz(c, a): c.P([(9, 8), (13, 3), (16, 1), (4, 1), (13, 2), (20, 2), (23, 8)], a); c.L(2, 8.5, 30, 8.5, 2.2, a); c.E(16, 5.5, 1.8, 1.6, '9fe0ee', True)
def h_stars(c, a):   c.L(10, 8.5, 22, 8.5, 1.2, a); star(c, 16, 4, 4, 'ffe27a')
def h_witch(c, a):   c.P([(10, 8), (11, 4), (6, 2), (17, 2), (22, 8)], a); c.L(5, 8.5, 27, 9, 2.4, a); c.E(16, 6, 1.6, 1.3, 'b6f04a', True)
def h_skull(c, a):   h_hood(c, a); c.E(16, 5, 3.6, 3, 'f3ecd8'); c.E(14.6, 5.4, .9, .9, DARK, True); c.E(17.4, 5.4, .9, .9, DARK, True)
def h_coif(c, a):    h_hood(c, a); c.L(16, 2, 16, 7, 1.4, GOLD, True); c.L(13.5, 4, 18.5, 4, 1.4, GOLD, True)
def h_mitre(c, a):   c.P([(10, 8), (10.5, 4), (16, 1), (21.5, 4), (22, 8)], a); c.L(16, 2, 16, 8, 1.4, GOLD, True); c.L(10, 8, 22, 8, 1.4, GOLD, True)
def h_judge(c, a):   c.P([(10, 8), (9, 2), (23, 2), (22, 8)], DARK); c.L(7, 8.5, 25, 8.5, 1.8, DARK); c.L(10, 6.5, 22, 6.5, 1.4, a, True)
def h_goggle(c, a):  c.L(9, 7.5, 23, 7.5, 1.8, WOOD); c.E2(12.5, 7, 3, 2.8, GOLD); c.E2(12.5, 7, 1.6, 1.5, a, True)
def h_beret(c, a):   c.E(13.5, 6, 8, 3.2, a); c.P([(17, 5), (27, 1), (24, 5), (20, 7)], 'fff2b0')
def h_wreath(c, a):  c.L(9.5, 8, 22.5, 8, 2, a); [c.E(x, 6.4, 1.6, 1.6, k) for x, k in ((11, GOLD), (16, 'fffaf0'), (21, GOLD))]
def h_cap(c, a):     c.P([(9, 8.5), (12, 3), (20, 3), (25, 5), (28, 13), (24, 10), (23, 8.5)], a); c.E(28, 13.5, 2, 2, 'fff2b0')
def h_antler(c, a):  c.P2([(11, 8), (7, 5), (3, 5), (6, 3.5), (5, 1), (9, 3), (13, 7)], a); c.L(10, 8.5, 22, 8.5, 1.4, a)
def h_beast(c, a):   c.P2([(8.5, 13), (7, 1), (13, 5)], a); c.P([(8, 11), (9, 5), (16, 3.5), (23, 5), (24, 11), (20, 8), (12, 8)], a)


# ---- 무기와 손에 든 것 (오른손 x=25, 왼쪽은 x=6) ----
def blade(c, x0, y0, x1, y1, w, col):
    c.L(x0, y0, x1, y1, w, col); c.L(x0 - 2.6, y0 - 1.2, x0 + 2.8, y0 + .6, 1.6, GOLD); c.L(x0, y0, x0 - .6, y0 + 4, 1.6, WOOD)


def pole(c, x, top=4):
    c.L(x, 29, x, top, 1.6, WOOD)


def w_sword(c):   blade(c, 25.5, 21, 28, 7, 2.6, STEEL)
def w_paladin(c):
    blade(c, 26, 20, 28.5, 8, 2.4, 'fff2b0')
    c.P([(1, 16), (12, 16), (12, 23), (6.5, 29), (1, 23)], GOLD); c.P([(2.5, 17.5), (10.5, 17.5), (10.5, 22.5), (6.5, 27), (2.5, 22.5)], 'fffaf0', True)
    c.L(6.5, 18, 6.5, 26, 1.8, '4a7ad8', True); c.L(3, 21, 10, 21, 1.8, '4a7ad8', True)
def w_runeblade(c):
    c.P([(23, 20), (24, 7), (30, 1), (30, 12), (27.5, 21)], 'b06cf0'); c.L(25.5, 18, 28.5, 6, 1, 'f4e4ff', True)
    c.L(22.5, 20.5, 29.5, 22, 1.6, DARK); c.L(25.5, 21, 25, 25, 1.6, DARK); star(c, 5, 22, 3.6, 'd9a8ff')
def w_spear(c):   pole(c, 26.5, 8); c.P([(26.5, 1), (29.5, 6), (26.5, 10), (23.5, 6)], STEEL); c.P([(23.5, 10), (29.5, 10), (26.5, 13)], 'd8453a')
def w_lance(c):
    c.L(20, 28, 25, 20, 1.8, WOOD); c.P([(22.5, 19), (30, 1), (27.5, 22)], STEEL); c.L(21.5, 19.5, 28.5, 23, 2.2, 'd8453a')
def w_halberd(c):
    pole(c, 27); c.P([(27, 3), (21, 5), (21, 11), (27, 12)], STEEL); c.P([(26, 1), (28.5, 1), (28, 8), (30.5, 9), (27, 12)], STEEL)
    c.P([(1, 17), (11, 17), (11, 29), (1, 29)], '9a3444'); c.L(2, 18, 10, 18, 1.2, GOLD, True); c.E(6, 23, 2.2, 2.2, GOLD)
def w_axe(c):     pole(c, 26, 6); c.P([(26, 6), (19.5, 2), (20.5, 15), (26, 11)], STEEL); c.P([(26, 6), (30.5, 3), (30.5, 14), (26, 11)], IRON)
def w_bloodblade(c):
    c.P([(23, 19), (23.5, 6), (27, 1), (30.5, 6), (29, 9), (30.5, 12), (28, 19)], 'd42a3c'); c.L(26.5, 17, 27, 5, 1, 'ff9a8a', True)
    c.L(22, 20, 30, 20, 2, DARK); c.L(26, 21, 25.5, 26, 1.6, DARK); c.E(5, 23, 2.4, 2.8, 'd42a3c')
def w_maul(c):    pole(c, 26, 9); c.P([(19, 3), (30.5, 3), (30.5, 14), (19, 14)], IRON); c.L(22, 3.5, 22, 13.5, 1.4, DARK, True); c.L(27.5, 3.5, 27.5, 13.5, 1.4, DARK, True)
def bow(c, tall, col):
    y0, y1 = 15 - tall, 15 + tall
    pts = [(23.5 + 6.5 * math.sin(math.pi * i / 10), 15 - tall * math.cos(math.pi * i / 10)) for i in range(11)]
    for p, q in zip(pts, pts[1:]): c.L(*p, *q, 1.8, col)
    c.L(23.5, y0, 20.5, 19, .7, 'fff6e4', True); c.L(20.5, 19, 23.5, y1, .7, 'fff6e4', True)
def quiver(c, col):
    c.L(5, 26, 8.5, 17, 3.4, WOOD); [c.P([(x, 18), (x - 1.5, 13), (x + 1.5, 14)], col) for x in (6.5, 9.5)]
def w_bow(c):     quiver(c, 'fffaf0'); bow(c, 10, WOOD)
def w_longbow(c): quiver(c, 'e8584a'); bow(c, 14, GOLD); c.L(19, 22, 30, 22, 1.2, STEEL); c.P([(30.8, 22), (28, 20), (28, 24)], STEEL)
def w_windbow(c):
    bow(c, 11, '1f8a9a'); c.L(20, 9, 26, 6, 1.4, '3fc4ac'); c.L(26, 6, 31, 9, 1.4, '3fc4ac'); c.L(21, 24, 27, 26, 1.4, '3fc4ac'); c.L(27, 26, 31, 22, 1.4, '3fc4ac')
    c.P([(11, 18), (1, 14), (5, 19), (1, 26), (8, 22), (12, 21)], '7ae8d0')
def dagger(c, x, y, dx, dy, col=STEEL):
    c.L(x, y, x + dx, y + dy, 2, col); c.L(x - 2, y + .5, x + 2, y - .5, 1.4, GOLD); c.L(x, y, x - dx * .35, y - dy * .35, 1.4, DARK)
def w_daggers(c): dagger(c, 25, 22, 4, -8); dagger(c, 7, 22, -4, -8)
def w_assassin(c):
    dagger(c, 26, 17, 3, 11, 'e4ecf8'); c.P([(12, 19), (1, 16), (4, 19), (1, 22), (12, 22)], 'd8453a'); c.L(5, 25, 2, 28, 1.6, STEEL)
def w_dancer(c):
    c.P([(23, 23), (30.5, 8), (31, 17), (28, 24)], 'ffd0ec'); c.P([(9, 23), (1.5, 8), (1, 17), (4, 24)], 'ffd0ec')
def gaunt(c, x, y, r, col):
    c.E(x, y, r, r * .9, col); c.L(x - r * .7, y + r * .3, x + r * .7, y + r * .3, .8, DARK, True)
def punch(c, col, r):     # 한 주먹은 머리 옆으로 치켜들고 한 주먹은 허리에: 16px 에서도 자세가 보인다
    c.L(21, 20, 27, 15, 2.6, 'f0e0d0'); gaunt(c, 26.5, 12, r, col); gaunt(c, 6, 24, r - .4, col)
def w_fists(c):   punch(c, 'd8453a', 4.4)
def w_saint(c):
    punch(c, GOLD, 5); star(c, 27, 3, 3.6, 'fff2b0')
def w_ki(c):
    c.E(25.5, 19, 5.6, 5.6, '5ab8f8'); c.E(24.5, 18, 3, 3, 'dff6ff', True); c.E(6, 23, 2.4, 2.4, '8fd4ff'); c.L(24, 11, 28, 8, 1.2, '8fd4ff')
def staff(c, col, orb, r):
    c.L(26, 29, 26, 11, 1.6, col); c.E(26, 8, r, r, orb)
def w_staff(c):   staff(c, WOOD, '7ad8f0', 3.4)
def w_archstaff(c):
    c.L(26, 29, 26, 11, 1.8, GOLD); c.P([(26, 1), (30, 7), (26, 13), (22, 7)], '6ae0f8'); c.E(4, 20, 2.6, 2.6, 'f28a3a'); c.E(6, 27, 2, 2, 'b8f060')
def w_starstaff(c):
    c.L(26, 29, 26, 11, 1.6, '8890d8'); star(c, 26, 7, 6, 'ffe27a'); c.L(1, 26, 11, 17, 1, 'c8d0ff', True); star(c, 4, 22, 3, 'ffe27a')
def flame(c, x, y, r, col, core):
    c.P([(x - r, y), (x - r * .4, y - r), (x, y - r * 2.1), (x + r * .4, y - r), (x + r, y), (x, y + r)], col); c.E(x, y, r * .45, r * .55, core, True)
def w_grimoire(c):
    c.P([(1, 19), (6.5, 21), (12, 19), (12, 27), (6.5, 29), (1, 27)], '5a2a6a'); c.P([(2.5, 20), (6.5, 21.5), (10.5, 20), (10.5, 25.5), (6.5, 27), (2.5, 25.5)], 'f3e2c0', True)
    flame(c, 26, 18, 3.6, '8ae04a', 'f0ffc0')
def w_curse(c):   flame(c, 26.5, 20, 4.2, 'a44ae0', 'f4d8ff'); flame(c, 5.5, 20, 4.2, 'a44ae0', 'f4d8ff'); flame(c, 27, 8, 2.4, '8ae04a', 'f0ffc0')
def w_necro(c):
    c.L(26, 29, 26, 11, 1.6, '6a5a50'); c.E(26, 8, 4.4, 4, 'f3ecd8'); c.L(24, 11.5, 28, 11.5, 1.8, 'f3ecd8')
    c.E(24.4, 8, 1.1, 1.2, '4ae08a', True); c.E(27.6, 8, 1.1, 1.2, '4ae08a', True)
    c.P([(3, 29), (3, 24), (1, 21), (4, 23), (5, 20), (6, 23), (9, 21), (7, 24), (7, 29)], 'f3ecd8')
def cross(c, x, y, r, col):
    c.L(x, y - r, x, y + r * 1.3, 2, col); c.L(x - r, y, x + r, y, 2, col)
def w_cross(c):   c.L(26, 29, 26, 10, 1.6, WOOD); cross(c, 26, 7, 3.4, GOLD)
def w_crozier(c):
    c.L(26, 29, 26, 5, 1.8, GOLD); c.L(26, 5, 23, 2, 1.8, GOLD); c.L(23, 2, 20.5, 4, 1.8, GOLD); c.L(23, 2, 29, 2, 1.8, GOLD); c.E(26, 9, 2.6, 2.6, 'fff6c0')
    cross(c, 6, 22, 3, GOLD)
def w_judge(c):
    c.L(26, 29, 26, 12, 2, DARK); c.E(26, 8, 4.2, 4.2, IRON)
    for x, y in ((26, 1.5), (31, 4), (31, 12), (21, 12), (21, 4)): c.L(26, 8, x, y, 1.2, STEEL)
    c.L(2, 19, 11, 19, 1.2, GOLD); c.P([(1, 23), (6, 23), (3.5, 26)], GOLD); c.P([(7, 23), (12, 23), (9.5, 26)], GOLD); c.L(3.5, 19, 3.5, 23, .7, GOLD); c.L(9.5, 19, 9.5, 23, .7, GOLD)
def flask(c, x, y, r, col):
    c.L(x, y - r - 3, x, y - r + 1, 2.4, 'd8eef6'); c.L(x - 1.8, y - r - 3, x + 1.8, y - r - 3, 1.4, WOOD); c.E(x, y, r, r, col); c.E(x - r * .35, y - r * .3, r * .25, r * .3, 'ffffff', True)
def w_flask(c):   flask(c, 26, 23, 3.8, 'e85a9a'); c.P([(3, 16), (10, 16), (10, 27), (3, 27)], WOOD)
def w_elixir(c):
    flask(c, 25, 20, 5.8, '5ae06a'); c.E(28, 7, 1.6, 1.6, 'b8ffb0'); c.E(23, 4, 1.2, 1.2, 'b8ffb0')
    flask(c, 5, 24, 3.4, '5aa8f8')
def w_bomb(c):
    c.E(25, 21, 5.8, 5.8, '3a3444'); c.E(23.2, 19, 1.4, 1.4, IRON, True); c.L(27, 16, 28.5, 11, 1.2, 'f3e2c0'); star(c, 28.5, 8, 4.4, 'ffb02a'); c.E(28.5, 8, 1.2, 1.2, 'fff6c0', True)
    c.E(5, 25, 3.2, 3.2, '3a3444'); c.L(5, 22, 7, 19, 1, 'f28a3a')
def w_lute(c):
    c.L(20, 24, 29, 11, 2.2, WOOD); c.P([(27, 9), (30, 8), (31, 12), (28.5, 13)], WOOD); c.E(19, 24, 6, 4.8, 'd89040'); c.E(19, 24, 1.8, 1.6, DARK, True); c.L(16, 27, 29, 11, .7, 'fff6e4', True)
def w_warhorn(c):
    c.L(5, 29, 5, 2, 1.4, WOOD); c.P([(5, 2), (14, 3), (11, 6), (14, 10), (5, 11)], 'e0453a'); star(c, 8.5, 6.5, 2.6, GOLD)
    c.L(20, 22, 24, 20, 2.2, GOLD); c.P([(23, 19), (31, 12), (31, 24), (24, 23)], GOLD); c.E(30, 18, 1.4, 4, '8b5e3a', True)
def w_harp(c):
    c.L(30, 10, 29, 28, 2, GOLD); c.L(30, 10, 25, 12, 2, GOLD); c.L(25, 12, 21.5, 19, 2, GOLD); c.L(21.5, 19, 29, 28, 2, GOLD)
    for x in (24, 26.5): c.L(x, 14, x, 23, .7, 'fff6e4', True)
    c.P([(5, 14), (9, 15), (6, 18), (7, 22), (10, 24), (5, 24), (2, 19)], 'fff2b0')
def spirit(c, x, y, r, col):
    c.E(x, y, r, r, col); c.P([(x - r * .8, y), (x - r * 1.3, y - r * 1.4), (x, y - r * .7)], col)
    c.E(x - r * .35, y, .7, .8, DARK, True); c.E(x + r * .4, y, .7, .8, DARK, True)
def w_spirit(c):  c.L(26, 29, 26, 17, 1.4, WOOD); spirit(c, 26, 12, 4.6, '6ae0c8')
def w_elements(c):
    for x, y, r, k in ((4.5, 21, 3.6, 'f2703a'), (27.5, 21, 3.6, '5aa8f8'), (27, 7, 3.4, '6ac84a'), (5, 7, 3.4, 'f8d83a')): c.E(x, y, r, r, k); c.E(x - 1, y - 1, 1, 1, 'ffffff', True)
def w_beast(c):
    c.P([(19, 29), (19, 20), (17.5, 14), (22, 17), (26, 17), (30.5, 14), (29, 20), (30, 29)], 'e89a4a'); c.E(24, 22, 5.4, 4.6, 'e89a4a'); c.E(24, 24, 2.6, 1.9, 'fff6e4', True)
    c.E(22, 20.5, .9, 1.1, DARK, True); c.E(26, 20.5, .9, 1.1, DARK, True); c.E(24, 23.3, .9, .7, DARK, True)
    c.L(4, 29, 7, 16, 1.4, WOOD); c.P([(5, 15), (7, 9), (10.5, 15), (7.5, 18)], '6ae0c8')


# ---- 등 뒤 ----
def cape(c, col):    c.P([(10, 17), (22, 17), (28, 29), (4, 29)], col)
def wings(c, col):   c.P2([(12, 19), (1, 9), (1, 15), (4, 15), (2, 21), (7, 20), (6, 25), (12, 23)], col)
def quills(c, col):  c.P2([(11, 18), (2, 12), (7, 20), (1, 22), (8, 23), (3, 28), (13, 25)], col)
def ring(c, col):
    pts = [(16, 1.5), (27, 6), (30, 17), (26, 26), (6, 26), (2, 17), (5, 6)]
    for (x0, y0), (x1, y1) in zip(pts, pts[1:] + pts[:1]): c.L(x0, y0, x1, y1, 1.2, col, True)
def shade(c, col):   c.E(10, 11, 6, 5.5, col, True); c.P([(5, 14), (15, 14), (14, 28), (1, 28)], col, True)


# ---- 직업: (머리 장비, 강조색, 손에 든 것, 옷 모양, 옷 색, 바지, 등 뒤) ----
def look(head, accent, weapon, body, top, pants, back=None, back_col=None):
    return head, accent, weapon, body, top, pants, back, back_col


JOBS = {
    'swordsman': (look(h_band, 'd8453a', w_sword, 'plate', '7f9fd0', '3a4a6a'),
                  look(h_wing, '4a7ad8', w_paladin, 'plate', 'dfe6ee', '4a6ab0', cape, '3f68c0'),
                  look(h_circlet, 'd9a8ff', w_runeblade, 'coat', '453660', '2a2238', cape, '7a3ab8')),
    'lancer': (look(h_helm, 'd8453a', w_spear, 'plate', '5f9a8a', '3a5a56'),
               look(h_crest, 'd8453a', w_lance, 'plate', 'b8404e', '4a2a3a', wings, '7a2a44'),
               look(h_plume, 'e0453a', w_halberd, 'plate', 'c8a050', '6a3a3a', cape, '8a2a34')),
    'berserker': (look(h_horn, '8b5e3a', w_axe, 'bare', 'a5693f', '5a3a2e', quills, '8b6a4a'),
                  look(h_crown, 'd42a3c', w_bloodblade, 'coat', '8a1f30', '2e1f2a', wings, '4a1420'),
                  look(h_iron, '5a5666', w_maul, 'plate', '6a6a78', '3a3444', quills, 'a86a3a')),
    'archer': (look(h_scout, '5f9a4a', w_bow, 'tunic', '6aa85a', '7a5a3e'),
               look(h_brim, '8a4a34', w_longbow, 'coat', 'b0643c', '4a3a30', cape, '6a3a2a'),
               look(h_fin, '3fc4ac', w_windbow, 'tunic', '4ac8b0', '2f6a70')),
    'rogue': (look(h_hood, '5a4a7a', w_daggers, 'tunic', '6a5498', '33283f'),
              look(h_mask, '33303f', w_assassin, 'coat', '3a3648', '24202e'),
              look(h_veil, 'e878c0', w_dancer, 'robe', 'b04a98', '4a2a58', shade, '5a4a80')),
    'fighter': (look(h_band, 'd8453a', w_fists, 'bare', 'e8a33d', '6b4a35'),
                look(h_knot, 'f0c65a', w_saint, 'bare', 'fffaf0', 'c0392f'),
                look(h_band, '5ab8f8', w_ki, 'robe', '3f9a9a', '2a5a66')),
    'mage': (look(h_wizard, '4a5ac8', w_staff, 'robe', '4a5ac8', '2a3270'),
             look(h_archwiz, 'b83a58', w_archstaff, 'robe', 'b83a58', '5a1f38', cape, '7a2440'),
             look(h_stars, 'ffe27a', w_starstaff, 'robe', '263a78', '141c40', ring, '8890e8')),
    'warlock': (look(h_hood, '4a2a5a', w_grimoire, 'robe', '5a3470', '2a1a34'),
                look(h_witch, '6a2a8a', w_curse, 'robe', '7a3a9a', '2e1a40', quills, '4a1f60'),
                look(h_skull, '2e2a34', w_necro, 'robe', '3a3a40', '1f2a24', wings, '4a5a50')),
    'priest': (look(h_coif, 'fffaf0', w_cross, 'robe', 'fffaf0', 'e8c070'),
               look(h_mitre, 'fff6e4', w_crozier, 'robe', 'f8ecd0', 'd8a840', cape, 'e8b84a'),
               look(h_judge, 'd8453a', w_judge, 'coat', 'f0e6da', 'a82a34', cape, 'b8303a')),
    'alchemist': (look(h_goggle, '7ad8f0', w_flask, 'coat', 'c98f58', '5a4a44'),
                  look(h_wreath, '4a9a4a', w_elixir, 'robe', '5aa878', '2f5a4a'),
                  look(h_goggle, 'ff9a2a', w_bomb, 'coat', '6a5a50', '3a3038', quills, 'c85a2a')),
    'bard': (look(h_beret, 'd9587a', w_lute, 'tunic', 'e8847a', '5a3a5a'),
             look(h_plume, 'f0c65a', w_warhorn, 'coat', 'd0453a', '4a2a3a'),
             look(h_cap, '5a6ac0', w_harp, 'robe', '8a9ae0', '3a3a78', ring, 'fff2b0')),
    'summoner': (look(h_antler, '8a5a3a', w_spirit, 'robe', '3f8a78', '24504a'),
                 look(h_crown, 'f0c65a', w_elements, 'robe', 'e8e4f4', '6a5ab0', cape, '5a4ab0'),
                 look(h_beast, 'c86a34', w_beast, 'tunic', '8a6a4a', '4a3428', quills, 'd89050')),
}

# 직업: (피부, (여 머리 모양, 색), (남 머리 모양, 색))
FACES = {
    'swordsman': ('f3cba6', ('long', 'b9793f'), ('short', '5a3a2e')),
    'lancer':    ('d9a074', ('tails', '3a2430'), ('swept', '3a2c34')),
    'berserker': ('a8714c', ('long', 'c9533f'), ('spiky', 'c9533f')),
    'archer':    ('f6d6b4', ('tails', 'f0c98a'), ('swept', 'c98f58')),
    'rogue':     ('f3cba6', ('bob', 'd9d2e8'), ('spiky', '8f82c0')),
    'fighter':   ('d9a074', ('bun', '4a2f3a'), ('spiky', '2f2430')),
    'mage':      ('f6d6b4', ('long', '8b4a35'), ('curly', '6b4a35')),
    'warlock':   ('f3cba6', ('long', 'c8c0e0'), ('swept', 'e4e0f0')),
    'priest':    ('f6d6b4', ('long', 'e8c060'), ('short', 'd9b05a')),
    'alchemist': ('8a5a3e', ('bob', 'e0748a'), ('curly', '2a2028')),
    'bard':      ('f3cba6', ('bun', 'c9533f'), ('curly', 'e8a33d')),
    'summoner':  ('a8714c', ('long', '2f5a50'), ('short', '2f4a6a')),
}

# 각성의 빛: 전직 갈래별 색
AURA = {
    'swordsman': ('ffe27a', 'd9a8ff'), 'lancer': ('ff8a5a', 'ffd05a'), 'berserker': ('ff5a5a', 'ffa83a'),
    'archer': ('ffc86a', '9af4d8'), 'rogue': ('ff6a7a', 'ffa8e0'), 'fighter': ('ffd05a', '8fd4ff'),
    'mage': ('ff9ab0', 'a8b4ff'), 'warlock': ('c87af8', '8af0a8'), 'priest': ('fff2b0', 'ffb0a0'),
    'alchemist': ('a8f890', 'ffb05a'), 'bard': ('ffa870', 'c8b8ff'), 'summoner': ('8af0e0', 'ffc080'),
}


# ---- 각성의 빛: 직업마다 실루엣이 다르다. k = 빛 색 ----
def circle(c, x, y, rx, ry, w, col, n=16):
    pts = [(x + rx * math.cos(math.tau * i / n), y + ry * math.sin(math.tau * i / n)) for i in range(n)]
    for p, q in zip(pts, pts[1:] + pts[:1]):
        c.L(*p, *q, w, col, True)
def a_swords(c, k):   # 뒤에 부채꼴로 선 빛의 검
    for x, y in ((3, 4), (29, 4), (2, 16), (30, 16)):
        c.L(16, 21, x, y, 2.4, k, True)
def a_banners(c, k):  # 양옆의 긴 군기
    c.L2(3, 30, 3, 2, 1.2, k, True); c.P([(3, 2), (11, 3), (8, 7), (11, 11), (3, 12)], k, True); c.P([(29, 2), (21, 3), (24, 7), (21, 11), (29, 12)], k, True)
def a_mane(c, k):     # 치솟는 불길
    c.P([(2, 29), (1, 14), (5, 19), (4, 5), (10, 12), (11, 1), (16, 7), (21, 1), (22, 12), (28, 5), (27, 19), (31, 14), (30, 29)], k, True)
def a_wings(c, k):    # 새의 날개
    c.P2([(12, 17), (9, 8), (2, 2), (1, 10), (3, 11), (1, 16), (4, 17), (3, 22), (12, 23)], k, True)
def a_moon(c, k):     # 큰 초승달
    pts = [(16 + 14.5 * math.cos(t), 15 + 14 * math.sin(t)) for t in (math.pi * (.35 + 1.1 * i / 10) for i in range(11))]
    back = [(19 + 10 * math.cos(t), 13 + 10.5 * math.sin(t)) for t in (math.pi * (1.45 - 1.1 * i / 10) for i in range(11))]
    c.P(pts + back, k, True)
def a_burst(c, k):    # 땅에서 퍼지는 충격파
    c.P([(16 + r * math.cos(math.tau * i / 16), 17 + r * math.sin(math.tau * i / 16))
         for i, r in ((i, 17 if i % 2 == 0 else 8) for i in range(16))], k, True)
def a_circle(c, k):   # 마법진
    circle(c, 16, 15, 14, 14, 1.2, k)
    for i in range(6):
        t = math.tau * i / 6 - math.pi / 2
        c.E(16 + 14 * math.cos(t), 15 + 14 * math.sin(t), 2, 2, k, True)
def a_wisps(c, k):    # 휘감는 검은 불길
    for x in (4, 28):
        s = 1 if x < 16 else -1
        for px, py, r in ((x, 26, 3.4), (x - 2 * s, 20, 3), (x + s, 14, 2.6), (x - s, 8, 2), (x + 2 * s, 3, 1.4)):
            c.E(px, py, r, r, k, True)
def a_halo(c, k):     # 머리 뒤의 큰 광륜과 빛살
    circle(c, 16, 10, 12, 9, 2, k)
    c.L(16, 0, 16, 3, 2, k, True); c.L2(2, 3, 6, 6, 1.6, k, True); c.L2(0, 14, 4, 13, 1.6, k, True)
def a_bubbles(c, k):  # 솟아오르는 큰 거품
    for x, y, r in ((5, 22, 4.4), (28, 16, 3.8), (6, 8, 3), (25, 5, 2.6), (13, 3, 1.8), (29, 27, 2.4)):
        c.E(x, y, r, r, k, True); c.E(x - r * .35, y - r * .35, r * .3, r * .3, 'ffffff', True)
def a_notes(c, k):    # 큰 음표
    for x, y in ((4, 9), (27, 6), (3, 24), (28, 22)):
        c.E(x, y, 2.8, 2.2, k, True); c.L(x + 2, y, x + 2, y - 8, 1.4, k, True); c.L(x + 2, y - 8, x + 5, y - 5, 1.6, k, True)
def a_antlers(c, k):  # 거대한 뿔
    c.L2(11, 12, 4, 8, 2.4, k, True); c.L2(4, 8, 3, 1, 2, k, True); c.L2(6, 9, 10, 2, 1.6, k, True); c.L2(3, 6, 0, 4, 1.4, k, True)
    c.E2(3, 22, 2.6, 2.6, k, True)


WOKE = {
    'swordsman': a_swords, 'lancer': a_banners, 'berserker': a_mane, 'archer': a_wings, 'rogue': a_moon, 'fighter': a_burst,
    'mage': a_circle, 'warlock': a_wisps, 'priest': a_halo, 'alchemist': a_bubbles, 'bard': a_notes, 'summoner': a_antlers,
}


def draw(c, job, g, s, b=0):
    """g: 0 여, 1 남. s: 0 기본, 1 전직, 2 각성. b: 전직 갈래(0 a, 1 b)."""
    head, accent, weapon, body, top, pants, back, back_col = JOBS[job][1 + b if s else 0]
    skin, *hairs = FACES[job]
    style, hair = hairs[g]
    if s == 2:      # 각성: 직업마다 다른 모양의 빛이 뒤에 선다
        WOKE[job](c, AURA[job][b])
    if back:
        back(c, back_col)
    if style == 'long':
        c.P([(8, 11), (24, 11), (27, 23), (21, 24), (11, 24), (5, 23)], hair)
    if style == 'tails':
        c.E2(6.5, 17, 2.8, 5.5, hair)
    if style == 'bun':
        c.E2(8, 7, 3.2, 3.2, hair)
    c.L2(13.2, 25, 13.2, 28.6, 3.2, DARK if body == 'plate' else pants)
    if body == 'robe':
        c.P([(12, 18), (20, 18), (25, 29), (7, 29)], top); c.L(16, 20, 16, 28, 1.6, pants, True)
    elif body == 'coat':
        c.P([(11, 18), (21, 18), (24, 28), (8, 28)], top); c.P([(16, 19), (19, 28), (13, 28)], pants, True)
    else:
        wide = 1 if g else 0
        c.P([(12 - wide, 18), (20 + wide, 18), (22 + (1 - wide), 26.5), (10 - (1 - wide), 26.5)], top)
        c.L(10, 25.5, 22, 25.5, 1.2, pants, True)
    arm = skin if body == 'bare' else top
    c.L(11, 20, 8, 24, 2.6, arm); c.L(21, 20, 24, 23, 2.6, arm)
    if body == 'plate':
        c.E2(10.5, 19.5, 3, 2.4, IRON if top != 'dfe6ee' else GOLD)
    if body == 'bare':
        c.P([(14, 18), (18, 18), (16, 22)], skin, True)
    c.E(16, 13, 7, 6.2, skin)
    if style == 'spiky':
        c.P([(8, 13), (6, 7), (10, 7), (11, 3), (15, 5), (19, 2), (20, 6), (26, 5), (24, 13), (20, 9), (16, 11), (12, 9)], hair)
    elif style == 'curly':
        for x, y in ((9.5, 10), (12.5, 7), (16, 6.3), (19.5, 7), (22.5, 10)): c.E(x, y, 2.9, 2.7, hair)
    elif style == 'swept':
        c.P([(8, 14), (8, 7), (14, 4), (22, 5), (24.5, 13), (21, 9), (12, 11)], hair)
    elif style == 'short':
        c.P([(8.5, 12), (8, 8), (12, 5), (20, 5), (24, 8), (23.5, 12), (21, 9.5), (11, 9.5)], hair)
    else:
        c.P([(8.5, 15), (8, 8), (13, 5), (19, 5), (24, 8), (23.5, 15), (22, 11), (18, 9.5), (14, 11), (10, 11)], hair)
    head(c, accent)
    weapon(c)
    if weapon not in (w_fists, w_saint):
        c.E(24, 23.4, 1.5, 1.4, skin); c.E(8, 24.4, 1.4, 1.3, skin)
    if s:
        c.E(16, 20.5, 1.4, 1.3, GOLD)
    if s == 2:      # 각성: 금장식
        c.L(11, 24.6, 21, 24.6, 1.4, GOLD, True)
    c.eye2(13.2, 14, 'big', '3a2436')
    if head not in (h_mask, h_veil):
        c.E2(11, 16.4, 1, .7, 'f0a08a', True)


if __name__ == '__main__':      # 한눈에 보기: python3 tools/keepers.py 출력.png
    import sys
    from pixel import png
    from pixel import Canvas
    out = {(x, y): (232, 234, 238) for x in range(10 * 34) for y in range(12 * 34)}
    for i, job in enumerate(JOBS):
        for g in (0, 1):
            for n, (s, b) in enumerate(((0, 0), (1, 0), (2, 0), (1, 1), (2, 1))):
                c = Canvas(1); draw(c, job, g, s, b)
                for (x, y), p in c.raster().items():
                    out[x + (g * 5 + n) * 34 + 1, y + i * 34 + 1] = p
    png(sys.argv[1], [out], 3, 10 * 34, 12 * 34)
