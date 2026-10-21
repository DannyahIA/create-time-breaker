"""
Builds the Ponder schematics in src/main/resources/assets/timebreaker/ponder.

    python tools/ponder/schematics.py

Rings are traced as a 4-connected digital circle, then scaled up three times so every run of the staircase is at
least three pieces long. That leaves a straight piece in the middle of each run, which is where quadrupoles and
RF cavities can go; a plain digital circle has none along its diagonals.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
import nbt  # noqa: E402

OUT = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'timebreaker', 'ponder')

# Directions on the horizontal plane as (dx, dz), named like Minecraft's.
STEPS = {'east': (1, 0), 'west': (-1, 0), 'south': (0, 1), 'north': (0, -1)}
OPPOSITE = {'east': 'west', 'west': 'east', 'south': 'north', 'north': 'south'}
SIDES = ['north', 'east', 'south', 'west', 'up', 'down']

# Same limits as RingScanner.
DIPOLE_REACH = 2
MAX_UNFOCUSED_RUN = 12


def direction(a, b):
    for name, (dx, dz) in STEPS.items():
        if (a[0] + dx, a[1] + dz) == b:
            return name
    raise ValueError((a, b))


def digital_circle(width):
    """A closed 4-connected loop of cells around a circle filling a width x width box, clockwise from the top."""
    c = (width - 1) / 2
    r = (width - 1) / 2
    cells = []

    def add(cell):
        if not cells or cells[-1] != cell:
            cells.append(cell)

    steps = 4000
    for i in range(steps):
        t = 2 * math.pi * i / steps - math.pi / 2
        cell = (round(c + r * math.cos(t)), round(c + r * math.sin(t)))
        if cells and abs(cell[0] - cells[-1][0]) == 1 and abs(cell[1] - cells[-1][1]) == 1:
            # Diagonal step: go through whichever corner lies nearer the circle.
            last = cells[-1]
            options = [(cell[0], last[1]), (last[0], cell[1])]
            add(min(options, key=lambda p: abs(math.hypot(p[0] - c, p[1] - c) - r)))
        add(cell)
    while cells[-1] == cells[0]:
        cells.pop()
    # Cut out any little loops so each cell appears once.
    seen, loop = {}, []
    for cell in cells:
        if cell in seen:
            del loop[seen[cell] + 1:]
            seen = {p: i for i, p in enumerate(loop)}
            continue
        seen[cell] = len(loop)
        loop.append(cell)
    return loop


def runs_of(loop):
    dirs = [direction(loop[i], loop[(i + 1) % len(loop)]) for i in range(len(loop))]
    # Start at a direction change so the first run is whole.
    start = next(i for i in range(len(dirs)) if dirs[i] != dirs[i - 1])
    dirs = dirs[start:] + dirs[:start]
    runs = []
    for d in dirs:
        if runs and runs[-1][0] == d:
            runs[-1][1] += 1
        else:
            runs.append([d, 1])
    return runs


def scaled_ring(base_width, extra):
    """Cells of a round ring base_width cells across scaled by three, widened by `extra` on each axis."""
    runs = [[d, n * 3] for d, n in runs_of(digital_circle(base_width))]
    for axis in (('east', 'west'), ('south', 'north')):
        for d in axis:
            longest = max((r for r in runs if r[0] == d), key=lambda r: r[1])
            longest[1] += extra
    cells, pos = [], (0, 0)
    for d, n in runs:
        for _ in range(n):
            cells.append(pos)
            pos = (pos[0] + STEPS[d][0], pos[1] + STEPS[d][1])
    assert pos == (0, 0), 'ring does not close'
    assert len(set(cells)) == len(cells), 'ring crosses itself'
    min_x = min(x for x, _ in cells)
    min_z = min(z for _, z in cells)
    return [(x - min_x, z - min_z) for x, z in cells]


def plan_ring(cells, cavities):
    """Picks an element for every piece: dipoles on bends, cavities on the longest straights, quadrupoles between."""
    size = len(cells)
    outs = [direction(cells[i], cells[(i + 1) % size]) for i in range(size)]
    ins = [OPPOSITE[outs[i - 1]] for i in range(size)]
    straight = [ins[i] == OPPOSITE[outs[i]] for i in range(size)]
    kinds = ['dipole' if not straight[i] else 'pipe' for i in range(size)]

    # Cavities: spread over the four longest straight stretches, two pieces apart, centred in each.
    stretches, i = [], 0
    while i < size:
        if straight[i] and not straight[i - 1]:
            j = i
            while straight[j % size]:
                j += 1
            stretches.append((i, j - i))
            i = j
        else:
            i += 1
    stretches.sort(key=lambda s: -s[1])
    per = [cavities // 4 + (1 if k < cavities % 4 else 0) for k in range(4)]
    for (start, length), count in zip(stretches[:4], per):
        first = start + (length - (2 * count - 1)) // 2
        for k in range(count):
            kinds[(first + 2 * k) % size] = 'rf_cavity'

    # Quadrupoles: every 6 to 8 pieces where a straight piece is free, never more than the scanner allows apart.
    first = next(i for i in range(size) if kinds[i] == 'pipe')
    kinds[first] = 'quadrupole'
    gap = 0
    for step in range(1, size):
        i = (first + step) % size
        gap += 1
        if kinds[i] == 'pipe' and gap >= 6:
            kinds[i] = 'quadrupole'
            gap = 0

    check_ring(kinds, straight)
    return kinds, ins, outs


def check_ring(kinds, straight):
    size = len(kinds)
    for i in range(size):
        if not straight[i]:
            assert any(kinds[(i + o) % size] == 'dipole' for o in range(-DIPOLE_REACH, DIPOLE_REACH + 1)), f'bend {i} unbent'
    quads = [i for i in range(size) if kinds[i] == 'quadrupole']
    gaps = [(quads[(k + 1) % len(quads)] - quads[k]) % size - 1 for k in range(len(quads))]
    assert max(gaps) <= MAX_UNFOCUSED_RUN, f'unfocused run of {max(gaps)}'


def plate(blocks, width, depth):
    for x in range(width):
        for z in range(depth):
            blocks[(x, 0, z)] = ('minecraft:white_concrete' if (x + z) % 2 == 0 else 'minecraft:light_gray_concrete', {})


def ring_blocks(blocks, cells, kinds, ins, outs, offset, y=1):
    for (x, z), kind, a, b in zip(cells, kinds, ins, outs):
        pos = (x + offset[0], y, z + offset[1])
        axis = 'x' if {a, b} == {'east', 'west'} else 'z'
        sides = {side: side in (a, b) for side in SIDES}
        if kind == 'pipe':
            blocks[pos] = ('timebreaker:beam_pipe', dict(sides, shape=axis))
        elif kind == 'dipole':
            blocks[pos] = ('timebreaker:dipole', sides)
        elif kind == 'quadrupole':
            blocks[pos] = ('timebreaker:quadrupole', {'axis': axis})
        elif kind == 'rf_cavity':
            blocks[pos] = ('timebreaker:rf_cavity', {'axis': axis})
            blocks[(pos[0], y + 1, pos[2])] = ('create:creative_motor', {'facing': 'down'})


def build_ring(name, base_width, cavities, decorate=None):
    cells = scaled_ring(base_width, 1)
    kinds, ins, outs = plan_ring(cells, cavities)
    width = max(x for x, _ in cells) + 1
    size = (width + 2, 3, width + 2)
    blocks = {}
    plate(blocks, size[0], size[2])
    ring_blocks(blocks, cells, kinds, ins, outs, (1, 1))

    # The injector goes west of the middle of the west side, facing a plain pipe.
    west = [(i, c) for i, c in enumerate(cells) if c[0] == 0 and kinds[i] == 'pipe']
    i, (x, z) = min(west, key=lambda e: abs(e[1][1] - width // 2))
    injector = (0, 1, z + 1)
    blocks[injector] = ('timebreaker:particle_injector', {'facing': 'east'})
    if decorate:
        decorate(blocks, size, injector)

    nbt.write(os.path.join(OUT, 'ring', name + '.nbt'), nbt.structure(size, blocks))
    diameter = round((width + width) / 2)
    print(f'ring/{name}: {len(cells)} pieces, diameter {diameter}, injector at {injector}, '
          f'{kinds.count("dipole")} dipoles, {kinds.count("quadrupole")} quadrupoles, {kinds.count("rf_cavity")} cavities')


def level_one_extras(blocks, size, injector):
    x, y, z = injector
    blocks[(x, y, z - 1)] = ('minecraft:lever', {'face': 'floor', 'facing': 'east', 'powered': False})
    blocks[(x, y, z + 1)] = ('timebreaker:temporal_discharger', {'powered': False})
    blocks[(x, y + 1, z + 1)] = ('minecraft:stone_button', {'face': 'floor', 'facing': 'east', 'powered': False})
    # Something inside the ring to rewind: a little tree and a path.
    cx, cz = size[0] // 2, size[2] // 2
    for dy in range(1, 4):
        blocks[(cx, dy, cz)] = ('minecraft:oak_log', {'axis': 'y'})
    for dx in range(-1, 2):
        for dz in range(-1, 2):
            if (dx, dz) != (0, 0):
                blocks[(cx + dx, 3, cz + dz)] = ('minecraft:oak_leaves', {'persistent': True, 'distance': 1, 'waterlogged': False})
    blocks[(cx, 4, cz)] = ('minecraft:oak_leaves', {'persistent': True, 'distance': 1, 'waterlogged': False})
    for dx in range(-3, 4):
        blocks[(cx + dx, 1, cz + 2)] = ('minecraft:dirt_path', {})


def build_vessel(name, radius):
    """A temporal core in a vessel of containment glass, an emitter at each axis point with a shaft and a motor."""
    c = radius + 2
    cy = radius + 3
    size = (2 * c + 1, cy + radius + 3, 2 * c + 1)
    blocks = {}
    plate(blocks, size[0], size[2])
    for x in range(c - radius, c + radius + 1):
        for y in range(cy - radius, cy + radius + 1):
            for z in range(c - radius, c + radius + 1):
                if max(abs(x - c), abs(y - cy), abs(z - c)) == radius:
                    blocks[(x, y, z)] = ('timebreaker:containment_glass', {})
    blocks[(c, cy, c)] = ('timebreaker:temporal_chamber', {})
    axes = {'east': (1, 0, 0, 'x'), 'west': (-1, 0, 0, 'x'), 'south': (0, 0, 1, 'z'), 'north': (0, 0, -1, 'z'),
            'up': (0, 1, 0, 'y'), 'down': (0, -1, 0, 'y')}
    opposite = {'east': 'west', 'west': 'east', 'south': 'north', 'north': 'south', 'up': 'down', 'down': 'up'}
    for side, (dx, dy, dz, axis) in axes.items():
        emitter = (c + dx * radius, cy + dy * radius, c + dz * radius)
        blocks[emitter] = ('timebreaker:containment_emitter', {'facing': side})
        blocks[(emitter[0] + dx, emitter[1] + dy, emitter[2] + dz)] = ('create:shaft', {'axis': axis, 'waterlogged': False})
        blocks[(emitter[0] + 2 * dx, emitter[1] + 2 * dy, emitter[2] + 2 * dz)] = ('create:creative_motor', {'facing': opposite[side]})
    nbt.write(os.path.join(OUT, 'core', name + '.nbt'), nbt.structure(size, blocks))
    print(f'core/{name}: size {size}, core at {(c, cy, c)}')


if __name__ == '__main__':
    os.makedirs(os.path.join(OUT, 'ring'), exist_ok=True)
    os.makedirs(os.path.join(OUT, 'core'), exist_ok=True)
    build_ring('level_one', 6, 3, level_one_extras)
    build_ring('day_zero', 19, 16)
    build_vessel('containment', 3)
    build_vessel('large_vessel', 5)
