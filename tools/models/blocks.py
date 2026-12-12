"""
Builds the mod's block models, blockstates, item models and their pixel art.

    python tools/models/blocks.py

Drawn to sit next to Create's own machines: its palettes (green-grey andesite, brass shading to red, salmon copper,
dark planks, pale blue glass), casings as a bevelled frame round a recessed panel, pipes with brass rims at their
ends and glass windows, rivets instead of noise. Only the time-energy crystals glow, through NeoForge's per-face
light data. Textures are 16x16, one texel per pixel of model.

Pipe-like parts are modelled along Y, so a texture runs the same way on all four sides, and turned into place by the
blockstates: x=90 lays a part from up to north, then y turns it round.
"""
import glob
import json
import os

from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'timebreaker')
TEX = os.path.join(ROOT, 'textures', 'block', 'accel')
MODELS = os.path.join(ROOT, 'models')
STATES = os.path.join(ROOT, 'blockstates')

DIRS = ['north', 'south', 'east', 'west', 'up', 'down']
GLOW = {'block_light': 15, 'sky_light': 15}


# ---------------------------------------------------------------------------------------------------------------
# Pixel art

def ramp(*hexes):
    return [tuple(int(h[i:i + 2], 16) for i in (0, 2, 4)) + (255,) for h in hexes]


# Dark to light. Create's materials, so the blocks look made of the same stuff.
ANDESITE = ramp('404543', '494c4a', '505351', '585b58', '60635f', '686c68', '707570', '828784', '8f9691', '9aa49d', 'a8b3ab')
WOOD = ramp('3f2a16', '553a1f', '5a4424', '614b2e', '70522e', '7a5a34', '82613a', '886539')
DARK_WOOD = ramp('291a0c', '301e0e', '3a2411', '442b15', '492e16', '4f3118', '53381a', '5a3e1e')
BRASS = ramp('592424', '724731', '9e6947', 'af794f', 'bf8e55', 'cea05a', 'd7aa5e', 'e4b763', 'eec168', 'f7cb6c', 'fbdc7d', 'ffeb8c')
COPPER = ramp('6e3324', '904931', '9a5038', 'a75a40', 'b26247', 'c26b4c', 'c87456', 'd67b5b', 'e3826c', 'f0a283')
IRON = ramp('2b2b2e', '353438', '3f3e42', '444444', '494848', '4f4f4f', '595858', '676161', '757171', '8d8b8b', '989797', 'b7b5b5')
GLASS = ramp('7baeb7', '8bc1cd', 'a8d0d9', 'd0eae9', 'f4fbfb')
# The mod's own: time-energy crystal.
VIOLET = ramp('24163f', '3a2368', '53348f', '6d48b8', '8862d6', 'a482ec', 'c3a8f8', 'e2d4ff', 'f6f0ff')
# The same crystal tuned for travelling back: the world goes, the bubble stays.
BLUE = ramp('10203f', '1b3468', '27508f', '3a6fb8', '5590d6', '78b0ec', 'a3cdf8', 'd4e8ff', 'f0f8ff')
# And for folding over to Day Zero: the gold of the first sunrise.
DAWN = ramp('3a2408', '5e3a0c', '8a5a12', 'b8801c', 'dca22e', 'f0c04a', 'f8d878', 'fdeeb0', 'fffbe8')


class Canvas:
    def __init__(self, fill=None):
        self.img = Image.new('RGBA', (16, 16), fill or (0, 0, 0, 0))
        self.px = self.img.load()

    def set(self, x, y, c):
        if 0 <= x < 16 and 0 <= y < 16:
            self.px[x, y] = c

    def rect(self, x0, y0, x1, y1, c):
        """Fills x0..x1, y0..y1 inclusive."""
        for x in range(x0, x1 + 1):
            for y in range(y0, y1 + 1):
                self.set(x, y, c)

    def ring(self, x0, y0, x1, y1, top_left, bottom_right):
        """A one pixel outline, lit along the top and left, shaded along the bottom and right."""
        for x in range(x0, x1 + 1):
            self.set(x, y0, top_left)
            self.set(x, y1, bottom_right)
        for y in range(y0, y1 + 1):
            self.set(x0, y, top_left)
            self.set(x1, y, bottom_right)

    def rivet(self, x, y, light, dark):
        self.set(x, y, light)
        self.set(x + 1, y + 1, dark)

    def save(self, name):
        self.img.save(os.path.join(TEX, name + '.png'))


def grain(x, y, every, offset=0):
    """A fixed scatter of specks, the same every run."""
    return (x * 7 + y * 13 + offset) % every == 0


def textures():
    os.makedirs(TEX, exist_ok=True)
    for old in glob.glob(os.path.join(TEX, '*.png')):
        os.remove(old)

    # Andesite: grey-green stone, lit top-left, for frames, collars and bases.
    c = Canvas(ANDESITE[8])
    for x in range(16):
        for y in range(16):
            if grain(x, y, 11):
                c.set(x, y, ANDESITE[7])
            elif grain(x, y, 9, 4):
                c.set(x, y, ANDESITE[9])
    c.ring(0, 0, 15, 15, ANDESITE[10], ANDESITE[5])
    c.save('andesite')

    # Brass: warm plate with diagonal shine, shading to red, for rims, bands and frames.
    c = Canvas(BRASS[7])
    for x in range(16):
        for y in range(16):
            d = (x - y) % 9
            if d == 0:
                c.set(x, y, BRASS[9])
            elif d == 1:
                c.set(x, y, BRASS[8])
            elif d == 5:
                c.set(x, y, BRASS[6])
    c.ring(0, 0, 15, 15, BRASS[10], BRASS[4])
    c.save('brass')

    # Copper: riveted plates, for cavity bodies and barrels.
    c = Canvas(COPPER[5])
    for x in range(16):
        for y in range(16):
            d = (x + y) % 11
            if d == 0:
                c.set(x, y, COPPER[7])
            elif d == 1:
                c.set(x, y, COPPER[6])
    for x in (4, 11):
        for y in range(16):
            c.set(x, y, COPPER[2])
            c.set(x + 1, y, COPPER[7])
        for y in range(1, 16, 4):
            c.rivet(x, y, COPPER[9], COPPER[1])
    c.ring(0, 0, 15, 15, COPPER[8], COPPER[3])
    c.save('copper')

    # Copper windings: turns of wire, each lit on top and shadowed underneath.
    c = Canvas()
    for y in range(16):
        tone = [COPPER[8], COPPER[6], COPPER[2]][y % 3]
        for x in range(16):
            c.set(x, y, tone)
            if y % 3 == 0 and (x + (y // 3) * 5) % 7 == 0:
                c.set(x, y, COPPER[9])
    c.save('coil')

    # Iron plate with rivets, for magnet poles and covers.
    c = Canvas(IRON[6])
    for x in range(1, 15):
        for y in range(1, 15):
            if (x + y) % 6 == 0:
                c.set(x, y, IRON[7])
    c.ring(0, 0, 15, 15, IRON[9], IRON[3])
    for x, y in [(2, 2), (12, 2), (2, 12), (12, 12)]:
        c.rivet(x, y, IRON[11], IRON[2])
    c.save('iron')

    # Casings: a two pixel frame of the material round a recessed panel of planks, rivets in the corners.
    def casing(name, frame, planks, rivet, vertical):
        c = Canvas(frame[-4])
        c.ring(0, 0, 15, 15, frame[-2], frame[-8])
        c.ring(1, 1, 14, 14, frame[-1], frame[-6])
        c.ring(2, 2, 13, 13, planks[0], planks[2])
        for i in range(10):
            for j in range(10):
                along, across = (j, i) if vertical else (i, j)
                seam = across in (3, 6)
                if seam:
                    tone = planks[0]
                elif across in (0, 4, 7):
                    tone = planks[-1]
                else:
                    tone = planks[-3] if (along + across * 3) % 5 else planks[-4]
                c.set(3 + i, 3 + j, tone)
        for x, y in [(1, 1), (13, 1), (1, 13), (13, 13)]:
            c.rivet(x, y, rivet[0], rivet[1])
        c.save(name)

    casing('andesite_casing', ANDESITE, WOOD, (BRASS[10], BRASS[3]), vertical=True)
    casing('brass_casing', BRASS[2:], DARK_WOOD, (IRON[11], BRASS[1]), vertical=False)

    # Beam pipe, running up the texture: across it, dark edges and a lit middle, like Create's pipes. The window
    # version has glass in the middle to watch the beam through; inside, the bore is dark.
    profile = [IRON[4], IRON[7], IRON[9], IRON[10], IRON[10], IRON[8], IRON[7], IRON[4]]
    for name, window in [('pipe', False), ('pipe_window', True)]:
        c = Canvas()
        for x in range(16):
            for y in range(16):
                c.set(x, y, profile[(x - 4) % 8])
        for x in range(16):
            for y in (0, 15):
                c.set(x, y, IRON[6] if profile[(x - 4) % 8] != IRON[4] else IRON[3])
        if window:
            for y in range(3, 13):
                c.set(5, y, IRON[3])
                c.set(10, y, IRON[9])
                for x in range(6, 10):
                    c.set(x, y, (0, 0, 0, 0))
            for x in range(5, 11):
                c.set(x, 3, IRON[3])
                c.set(x, 12, IRON[9])
            # Glass like Create's: pale along the edges, clear in the middle, one streak of shine across it.
            for y in range(4, 12):
                c.set(6, y, GLASS[2])
                c.set(9, y, GLASS[0])
            for x, y in [(8, 5), (7, 6), (8, 9), (7, 10)]:
                c.set(x, y, GLASS[4])
        c.save(name)

    # Bands: every row one colour, so a band a pixel tall comes out clean wherever it falls on the texture.
    for name, tones in [('brass_band', [BRASS[9], BRASS[7], BRASS[8], BRASS[6]]), ('copper_band', [COPPER[8], COPPER[6], COPPER[7], COPPER[5]])]:
        c = Canvas()
        for y in range(16):
            for x in range(16):
                c.set(x, y, tones[y % 4])
        c.save(name)

    Canvas(IRON[1]).save('pipe_inner')

    # A pipe's end seen head on: brass rim, the pipe wall, the dark bore.
    c = Canvas()
    for x in range(16):
        for y in range(16):
            d = max(abs(x - 7.5), abs(y - 7.5))
            if d >= 4.5:
                c.set(x, y, BRASS[9] if x < 8 and y < 8 else BRASS[7] if x + y < 15 else BRASS[5])
            elif d >= 3.5:
                c.set(x, y, IRON[8] if x + y < 15 else IRON[5])
            else:
                c.set(x, y, IRON[0] if d < 2 else IRON[1])
    c.save('rim_end')

    # Time-energy crystal, cut like Create's rose quartz: facets brightening to the middle. Dim when unpowered.
    def crystal(name, ramp_):
        c = Canvas()
        for x in range(16):
            for y in range(16):
                d = abs(x - 7.5) + abs(y - 7.5)
                level = 7 if d < 3 else 6 if d < 5 else 5 if d < 7 else 4 if d < 9 else 3
                if (x + y) % 4 == 0 and level < 7:
                    level += 1
                c.set(x, y, ramp_[min(level, len(ramp_) - 1)])
        c.ring(0, 0, 15, 15, ramp_[5], ramp_[2])
        for i in range(3):
            c.set(3 + i, 2 + i, ramp_[-1])
        c.save(name)

    crystal('crystal', VIOLET)
    crystal('crystal_dim', [VIOLET[0]] + VIOLET[:-1])
    crystal('crystal_blue', BLUE)
    crystal('crystal_blue_dim', [BLUE[0]] + BLUE[:-1])
    crystal('crystal_dawn', DAWN)
    crystal('crystal_dawn_dim', [DAWN[0]] + DAWN[:-1])

    # Glass lens: pale blue round a white-hot middle.
    c = Canvas()
    for x in range(16):
        for y in range(16):
            d = ((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5
            c.set(x, y, GLASS[4] if d < 2.6 else GLASS[3] if d < 4.6 else GLASS[2] if d < 6.2 else GLASS[1])
    for x, y in [(4, 5), (5, 4), (4, 6), (6, 4)]:
        c.set(x, y, GLASS[4])
    c.save('lens')


# ---------------------------------------------------------------------------------------------------------------
# Models

def cube(frm, to, tex, skip=(), glow=(), uv=None):
    """An element from frm to to. tex is a texture key, or a dict of face -> key; faces in glow shine."""
    faces = {}
    for d in DIRS:
        if d in skip:
            continue
        key = tex.get(d, tex.get('all')) if isinstance(tex, dict) else tex
        if key is None:
            continue
        face = {'texture': '#' + key}
        if uv and d in uv:
            face['uv'] = uv[d]
        if d in glow or 'all' in glow:
            face['neoforge_data'] = dict(GLOW)
        faces[d] = face
    return {'from': list(frm), 'to': list(to), 'faces': faces}


TEXTURES = {k: 'timebreaker:block/accel/' + k for k in
            ['andesite', 'andesite_casing', 'brass', 'brass_casing', 'brass_band', 'copper', 'copper_band', 'coil', 'iron',
             'pipe', 'pipe_window', 'pipe_inner', 'rim_end', 'crystal', 'crystal_dim', 'crystal_blue', 'crystal_blue_dim', 'crystal_dawn',
             'crystal_dawn_dim', 'lens']}


def model(name, elements, particle='iron', extra=None):
    textures_used = {'particle': TEXTURES[particle]}
    for el in elements:
        for face in el['faces'].values():
            key = face['texture'][1:]
            textures_used[key] = (extra or {}).get(key, TEXTURES.get(key))
    data = {'parent': 'minecraft:block/block', 'render_type': 'minecraft:cutout', 'textures': textures_used, 'elements': elements}
    path = os.path.join(MODELS, 'block', name + '.json')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, indent=1)
    return data


def item(name, parent):
    path = os.path.join(MODELS, 'item', name + '.json')
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        json.dump({'parent': 'timebreaker:block/' + parent}, f, indent=2)


def state(name, data):
    with open(os.path.join(STATES, name + '.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(data, f, indent=2)


# Blockstate rotations that turn a part modelled facing north, or facing up, toward each side.
FACING_ROT = {'north': {}, 'south': {'y': 180}, 'east': {'y': 90}, 'west': {'y': 270}, 'up': {'x': 270}, 'down': {'x': 90}}
UP_ROT = {'up': {}, 'down': {'x': 180}, 'north': {'x': 90}, 'south': {'x': 90, 'y': 180}, 'east': {'x': 90, 'y': 90},
          'west': {'x': 90, 'y': 270}}
NORMALS = {'up': (0, 1, 0), 'down': (0, -1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0)}


def turn_point(p, x_rot, y_rot, centre=8):
    x, y, z = p
    for _ in range(x_rot // 90 % 4):
        y, z = z, 2 * centre - y
    for _ in range(y_rot // 90 % 4):
        x, z = 2 * centre - z, x
    return x, y, z


def turn(elements, x=0, y=0):
    """Elements turned the way a blockstate's x then y rotation would, keeping inside-out elements inside out."""
    out = []
    for el in elements:
        frm, to = el['from'], el['to']
        a, b = turn_point(frm, x, y), turn_point(to, x, y)
        lo = [min(a[i], b[i]) for i in range(3)]
        hi = [max(a[i], b[i]) for i in range(3)]
        new_from, new_to = list(lo), list(hi)
        for axis in range(3):
            if frm[axis] > to[axis]:
                unit = [0, 0, 0]
                unit[axis] = 1
                moved = [abs(v) for v in turn_point(unit, x, y, centre=0)]
                j = moved.index(1)
                new_from[j], new_to[j] = hi[j], lo[j]
        faces = {}
        for d, data in el['faces'].items():
            normal = tuple(round(v) for v in turn_point(NORMALS[d], x, y, centre=0))
            faces[next(f for f, n in NORMALS.items() if n == normal)] = data
        out.append(dict(el, **{'from': new_from, 'to': new_to, 'faces': faces}))
    return out


def pipe_y(y0, y1, window=False):
    """A length of beam pipe up the middle, open at the ends, with its bore showing through any window."""
    elements = [cube((4, y0, 4), (12, y1, 12), 'pipe_window' if window else 'pipe', skip=('up', 'down'))]
    if window:
        elements.append(cube((4.1, y0, 11.9), (11.9, y1, 4.1), 'pipe_inner', skip=('up', 'down')))
    return elements


def rim_y(y0, y1):
    """A brass rim round the pipe, showing the bore end on."""
    return cube((3, y0, 3), (13, y1, 13), {'all': 'brass', 'up': 'rim_end', 'down': 'rim_end'})


def frame(tex, lo=0, hi=16, t=2, corners=True):
    """The twelve edges of a cube, t thick: the frame of a casing. Without corners, the uprights stop short of them."""
    a, b = lo + t, hi - t
    beams = []
    for x0, x1 in [(lo, a), (b, hi)]:
        for z0, z1 in [(lo, a), (b, hi)]:
            beams.append(cube((x0, lo if corners else a, z0), (x1, hi if corners else b, z1), tex))
    for y0, y1 in [(lo, a), (b, hi)]:
        for z0, z1 in [(lo, a), (b, hi)]:
            beams.append(cube((a, y0, z0), (b, y1, z1), tex, skip=('east', 'west')))
        for x0, x1 in [(lo, a), (b, hi)]:
            beams.append(cube((x0, y0, a), (x1, y1, b), tex, skip=('north', 'south')))
    return beams


def collars():
    """Andesite bearings where Create's shaft comes through, open at the end so the shaft shows."""
    return [cube((5, 5, 0), (11, 11, 1), 'andesite', skip=('north',)),
            cube((5, 5, 15), (11, 11, 16), 'andesite', skip=('south',))]


def octagon(y0, y1, inset, tex, glow=()):
    """An octagonal ring round the beam: two crossed boxes."""
    return [cube((inset, y0, inset + 2), (16 - inset, y1, 14 - inset), tex, glow=glow),
            cube((inset + 2, y0, inset), (14 - inset, y1, 16 - inset), tex, glow=glow)]


DISCHARGER_CRYSTALS = {'rewind': 'crystal', 'travel': 'crystal_blue', 'day_zero': 'crystal_dawn'}


def discharger_model(mode, powered):
    return 'temporal_discharger' + ('' if mode == 'rewind' else '_' + mode) + ('_powered' if powered else '')


def build_models():
    # Beam pipe, up the middle: like Create's pipes, runs join smoothly and the rims are left to the machines it goes
    # through; a glass window shows the beam. Bent pieces are a joint with an arm per opening.
    model('beam_pipe/straight', pipe_y(0, 16, window=True), particle='pipe')
    model('beam_pipe/node', [cube((4, 4, 4), (12, 12, 12), 'pipe')], particle='pipe')
    model('beam_pipe/arm', pipe_y(12, 16), particle='pipe')

    # Dipole: an andesite-framed electromagnet, its windings showing between the beams; a rim on each open side.
    model('dipole/body', [cube((1, 1, 1), (15, 15, 15), {'all': 'coil', 'up': 'iron', 'down': 'iron'})] + frame('andesite'),
          particle='andesite')
    model('dipole/side_open', [rim_y(15, 16)], particle='andesite')

    # Quadrupole, beam up the middle: a brass frame, a coil pad on each of the four sides round the beam, rims on the
    # ends.
    model('quadrupole', [
        cube((1, 1, 1), (15, 15, 15), {'all': 'brass_casing', 'up': 'iron', 'down': 'iron'}),
        cube((4, 3, 0.5), (12, 13, 1), 'coil'), cube((4, 3, 15), (12, 13, 15.5), 'coil'),
        cube((0.5, 3, 4), (1, 13, 12), 'coil'), cube((15, 3, 4), (15.5, 13, 12), 'coil'),
        rim_y(0, 1), rim_y(15, 16),
    ] + frame('brass'), particle='brass')

    # Cavities, beam up the middle and shaft along Z: an octagonal pillbox between pipe stubs, banded twice. The RF
    # cavity is copper banded with brass; the recovery cavity brass banded with copper round a glowing seam where
    # the beam's energy comes back out.
    def cavity(body, band, seam):
        elements = pipe_y(2, 3) + pipe_y(13, 14) + [rim_y(0, 2), rim_y(14, 16)]
        elements += octagon(3, 13, 1, body)
        elements += octagon(4, 5, 0.5, band + '_band') + octagon(11, 12, 0.5, band + '_band')
        if seam:
            elements += octagon(7.5, 8.5, 0.75, 'crystal', glow=('all',))
        return elements + collars()

    for name, parts in [('rf_cavity', ('copper', 'brass', False)), ('recovery_cavity', ('brass', 'copper', True))]:
        elements = cavity(*parts)
        model(name, elements, particle=parts[0])
        model(name + '_sideways', turn(elements, y=90), particle=parts[0])

    # Light port, facing up off its dipole: a bolted brass mount, a short pipe, a brass bezel round a glowing lens.
    model('light_port', [
        cube((3, 0, 3), (13, 2, 13), 'brass'),
        cube((5, 2, 5), (11, 10, 11), 'pipe', skip=('up', 'down')),
        cube((3, 10, 3), (13, 13, 13), 'brass'),
        cube((4, 13, 4), (12, 14, 12), 'lens', glow=('all',)),
    ], particle='brass')

    # Particle injector, nozzle north toward the ring: a brass-cased machine on an andesite plinth, an ion source in a
    # little brass cage on top.
    model('particle_injector', [
        cube((0, 0, 0), (16, 2, 16), {'all': 'andesite', 'up': 'andesite_casing'}),
        cube((1, 2, 2), (15, 13, 16), 'brass_casing'),
        cube((4, 4, 1), (12, 12, 2), 'pipe', skip=('north', 'south')),
        cube((3, 3, 0), (13, 13, 1), {'all': 'brass', 'north': 'rim_end'}),
        cube((5, 13, 6), (11, 14, 12), 'brass'),
        cube((6, 14, 7), (10, 16, 11), 'crystal', glow=('all',)),
    ] + [cube((x, 14, z), (x + 1, 16, z + 1), 'brass') for x in (5, 10) for z in (6, 11)], particle='brass')

    # Temporal discharger: an andesite plinth, a copper coil column with brass rings, a crystal that lights when fired.
    def discharger(powered, mode):
        return [
            cube((0, 0, 0), (16, 3, 16), {'all': 'andesite', 'up': 'andesite_casing'}),
            cube((5, 3, 5), (11, 11, 11), 'coil'),
            cube((4, 4, 4), (12, 5, 12), 'brass'),
            cube((4, 9, 4), (12, 10, 12), 'brass'),
            cube((4, 11, 4), (12, 12.5, 12), 'brass'),
            cube((5, 12.5, 5), (11, 16, 11), DISCHARGER_CRYSTALS[mode] + ('' if powered else '_dim'),
                 glow=('all',) if powered else ()),
        ]

    # The crystal shows the mode: violet to rewind, blue to travel back, gold to fold over to Day Zero.
    for mode in DISCHARGER_CRYSTALS:
        for powered in (False, True):
            model(discharger_model(mode, powered), discharger(powered, mode), particle='andesite')

    # Temporal core: an open brass frame with crystal corners, so the hole shows inside.
    corners = [cube((x, y, z), (x + 2, y + 2, z + 2), 'crystal', glow=('all',)) for x in (0, 14) for y in (0, 14) for z in (0, 14)]
    model('temporal_chamber', frame('brass', corners=False) + corners, particle='brass')

    # Containment emitter, shaft to the north: an andesite casing, a copper barrel, a brass ring round a glowing lens.
    model('containment_emitter', collars()[:1] + [
        cube((1, 1, 1), (15, 15, 8), 'andesite_casing'),
        cube((4, 4, 8), (12, 12, 13), 'copper'),
        cube((3, 3, 13), (13, 13, 15), 'brass'),
        cube((5, 5, 15), (11, 11, 16), 'lens', glow=('all',)),
    ], particle='andesite')

    # Field regulator, shaft to the north: a brass casing with a bezel round the clock dial on its front.
    model('field_regulator', collars()[:1] + [
        cube((1, 1, 1), (15, 15, 13), 'brass_casing'),
        cube((2, 2, 13), (14, 14, 14.5), 'brass'),
        cube((3, 3, 14.5), (13, 13, 15), 'dial', uv={'south': [0, 0, 16, 16]}),
    ], particle='brass', extra={'dial': 'timebreaker:block/field_regulator_dial'})


def build_states():
    sides = ['north', 'east', 'south', 'west', 'up', 'down']
    along = {'y': {}, 'z': {'x': 90}, 'x': {'x': 90, 'y': 90}}
    pipe = [{'when': {'shape': shape}, 'apply': dict({'model': 'timebreaker:block/beam_pipe/straight'}, **rot)}
            for shape, rot in along.items()]
    pipe.append({'when': {'shape': 'bent'}, 'apply': {'model': 'timebreaker:block/beam_pipe/node'}})
    for side in sides:
        pipe.append({'when': {'shape': 'bent', side: 'true'}, 'apply': dict({'model': 'timebreaker:block/beam_pipe/arm'}, **UP_ROT[side])})
    state('beam_pipe', {'multipart': pipe})

    dipole = [{'apply': {'model': 'timebreaker:block/dipole/body'}}]
    for side in sides:
        dipole.append({'when': {side: 'true'}, 'apply': dict({'model': 'timebreaker:block/dipole/side_open'}, **UP_ROT[side])})
    state('dipole', {'multipart': dipole})

    state('quadrupole', {'variants': {f'axis={a}': dict({'model': 'timebreaker:block/quadrupole'}, **along[a]) for a in 'zx'}})
    state('temporal_discharger', {'variants': {
        f'mode={mode},powered={str(p).lower()}': {'model': 'timebreaker:block/' + discharger_model(mode, p)}
        for mode in DISCHARGER_CRYSTALS for p in (False, True)}})
    for cavity in ['rf_cavity', 'recovery_cavity']:
        variants = {}
        for a in 'zx':
            variants[f'axis={a},sideways=false'] = dict({'model': f'timebreaker:block/{cavity}'}, **along[a])
            variants[f'axis={a},sideways=true'] = dict({'model': f'timebreaker:block/{cavity}_sideways'}, **along[a])
        state(cavity, {'variants': variants})
    state('light_port', {'variants': {f'facing={f}': dict({'model': 'timebreaker:block/light_port'}, **UP_ROT[f])
                                      for f in ['north', 'east', 'south', 'west']}})
    for name in ['containment_emitter', 'field_regulator']:
        state(name, {'variants': {f'facing={f}': dict({'model': f'timebreaker:block/{name}'}, **r) for f, r in FACING_ROT.items()}})


def build_items():
    # A dipole in the hand: straight through, open east and west.
    body = json.load(open(os.path.join(MODELS, 'block', 'dipole', 'body.json')))
    side = json.load(open(os.path.join(MODELS, 'block', 'dipole', 'side_open.json')))
    elements = list(body['elements'])
    for rot in (UP_ROT['east'], UP_ROT['west']):
        elements += turn(side['elements'], rot.get('x', 0), rot.get('y', 0))
    model('dipole/item', elements, particle='andesite')
    item('dipole', 'dipole/item')
    # Pipe-like blocks lie along X in the hand, as they mostly do in a ring.
    straight = json.load(open(os.path.join(MODELS, 'block', 'beam_pipe', 'straight.json')))
    model('beam_pipe/item', turn(straight['elements'], 90, 90), particle='pipe')
    item('beam_pipe', 'beam_pipe/item')
    for name in ['quadrupole', 'rf_cavity', 'recovery_cavity']:
        block = json.load(open(os.path.join(MODELS, 'block', name + '.json')))
        model(name + '_item', turn(block['elements'], 90, 90), particle=block['textures']['particle'].split('/')[-1])
        item(name, name + '_item')
    for name in ['light_port', 'particle_injector', 'temporal_discharger', 'temporal_chamber', 'containment_emitter',
                 'field_regulator']:
        item(name, name)


if __name__ == '__main__':
    textures()
    build_models()
    build_states()
    build_items()
    print('ok')
