"""
Renders block models to isometric pictures, to look at them without starting the game.

    python tools/models/preview.py <out.png>

Draws every element texel by texel with Minecraft's automatic UVs and face shading, after the same x/y rotations a
blockstate applies, into a depth buffer. Block entity renderers (Create's shafts, the black hole) aren't part of a
model and don't show.
"""
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFont

ASSETS = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets')
# Other assets folders to look in, such as Create's unpacked from its jar, to draw its models next to ours.
ROOTS = [ASSETS]
SHADE = {'up': 1.0, 'down': 0.5, 'north': 0.8, 'south': 0.8, 'east': 0.6, 'west': 0.6}
NORMALS = {'up': (0, 1, 0), 'down': (0, -1, 0), 'north': (0, 0, -1), 'south': (0, 0, 1), 'east': (1, 0, 0), 'west': (-1, 0, 0)}
VIEW = (1, 1, 1)
_textures = {}


def resource(location, kind, ext):
    namespace, path = location.split(':') if ':' in location else ('minecraft', location)
    candidates = [os.path.join(root, namespace, kind, path + ext) for root in ROOTS]
    return next((c for c in candidates if os.path.exists(c)), candidates[0])


def texture(location):
    """The texture's first frame, or a flat grey one if it isn't anywhere we look (vanilla's, say)."""
    if location not in _textures:
        try:
            img = Image.open(resource(location, 'textures', '.png')).convert('RGBA')
            _textures[location] = img.crop((0, 0, img.width, img.width))
        except FileNotFoundError:
            _textures[location] = Image.new('RGBA', (16, 16), (128, 128, 128, 255))
    return _textures[location]


def load_model(location):
    """The model with its parents' textures underneath and the nearest elements in the chain."""
    with open(resource(location, 'models', '.json'), encoding='utf-8') as f:
        model = json.load(f)
    parent = model.get('parent', '')
    if parent and os.path.exists(resource(parent, 'models', '.json')):
        base = load_model(parent)
        model['textures'] = dict(base.get('textures', {}), **model.get('textures', {}))
        if 'elements' not in model and 'elements' in base:
            model['elements'] = base['elements']
    return model


def rotate_element(p, rotation):
    """A point turned by an element's own rotation, about its origin."""
    if not rotation or not rotation.get('angle'):
        return p
    angle = math.radians(rotation['angle'])
    c, s = math.cos(angle), math.sin(angle)
    ox, oy, oz = rotation.get('origin', (8, 8, 8))
    x, y, z = p[0] - ox, p[1] - oy, p[2] - oz
    axis = rotation['axis']
    if axis == 'x':
        y, z = y * c - z * s, y * s + z * c
    elif axis == 'y':
        x, z = x * c + z * s, -x * s + z * c
    else:
        x, y = x * c - y * s, x * s + y * c
    return x + ox, y + oy, z + oz


def resolve(textures, key):
    seen = 0
    while key.startswith('#') and seen < 10:
        key = textures.get(key[1:], key)
        seen += 1
    return key


def rotate_point(p, x_rot, y_rot):
    x, y, z = p
    for _ in range((x_rot // 90) % 4):
        x, y, z = x, z, 16 - y
    for _ in range((y_rot // 90) % 4):
        x, y, z = 16 - z, y, x
    return x, y, z


def rotate_vector(v, x_rot, y_rot):
    x, y, z = v
    for _ in range((x_rot // 90) % 4):
        x, y, z = x, z, -y
    for _ in range((y_rot // 90) % 4):
        x, y, z = -z, y, x
    return x, y, z


def auto_uv(face, frm, to):
    x0, y0, z0 = frm
    x1, y1, z1 = to
    return {
        'north': [16 - x1, 16 - y1, 16 - x0, 16 - y0],
        'south': [x0, 16 - y1, x1, 16 - y0],
        'east': [16 - z1, 16 - y1, 16 - z0, 16 - y0],
        'west': [z0, 16 - y1, z1, 16 - y0],
        'up': [x0, z0, x1, z1],
        'down': [x0, 16 - z1, x1, 16 - z0],
    }[face]


def face_point(face, frm, to, u, v):
    """The point at (u, v), each 0 to 1 across the face the way its texture runs."""
    x0, y0, z0 = frm
    x1, y1, z1 = to
    dx, dy, dz = x1 - x0, y1 - y0, z1 - z0
    return {
        'north': (x1 - u * dx, y1 - v * dy, z0),
        'south': (x0 + u * dx, y1 - v * dy, z1),
        'east': (x1, y1 - v * dy, z1 - u * dz),
        'west': (x0, y1 - v * dy, z0 + u * dz),
        'up': (x0 + u * dx, y1, z0 + v * dz),
        'down': (x0 + u * dx, y0, z1 - v * dz),
    }[face]


def quads(model_location, x_rot=0, y_rot=0, offset=(0, 0, 0)):
    """Coloured quads, in world units of 1/16 block, for one model placed with a blockstate rotation at offset blocks."""
    model = load_model(model_location)
    textures = dict(model.get('textures', {}))
    out = []
    for element in model.get('elements', []):
        frm, to = element['from'], element['to']
        # An element inside out along one of a face's own directions turns that face to look the other way.
        inverted = [a > b for a, b in zip(frm, to)]
        for face, data in element['faces'].items():
            own = NORMALS[face]
            flips = sum(inverted[i] for i in range(3) if own[i] == 0)
            normal = rotate_vector(tuple(-v for v in own) if flips % 2 else own, x_rot, y_rot)
            if sum(n * v for n, v in zip(normal, VIEW)) <= 0:
                continue
            world_face = next(f for f, n in NORMALS.items() if n == tuple(round(v) for v in normal))
            shade = 1.0 if 'neoforge_data' in data else SHADE[world_face]
            img = texture(resolve(textures, data['texture']))
            u0, v0, u1, v1 = data.get('uv', auto_uv(face, frm, to))
            turns = data.get('rotation', 0) // 90 % 4
            if turns % 2:
                u0, v0, u1, v1 = v0, u0, v1, u1
            nu = max(1, math.ceil(abs(u1 - u0) - 1e-6))
            nv = max(1, math.ceil(abs(v1 - v0) - 1e-6))
            for i in range(nu):
                for j in range(nv):
                    tu = u0 + (i + 0.5) / nu * (u1 - u0)
                    tv = v0 + (j + 0.5) / nv * (v1 - v0)
                    if turns % 2:
                        tu, tv = tv, tu
                    if turns in (1, 2):
                        tu = 16 - tu if turns == 2 else tu
                        tv = 16 - tv
                    px = max(0, min(img.width - 1, int(tu * img.width / 16)))
                    py = max(0, min(img.height - 1, int(tv * img.height / 16)))
                    r, g, b, a = img.getpixel((px, py))
                    if a < 128:
                        continue
                    corners = [face_point(face, frm, to, i / nu, j / nv), face_point(face, frm, to, (i + 1) / nu, j / nv),
                               face_point(face, frm, to, (i + 1) / nu, (j + 1) / nv), face_point(face, frm, to, i / nu, (j + 1) / nv)]
                    corners = [rotate_element(c, element.get('rotation')) for c in corners]
                    corners = [rotate_point(c, x_rot, y_rot) for c in corners]
                    corners = [(c[0] + offset[0] * 16, c[1] + offset[1] * 16, c[2] + offset[2] * 16) for c in corners]
                    depth = sum(sum(c) for c in corners) / 4
                    out.append((depth, corners, (int(r * shade), int(g * shade), int(b * shade))))
    return out


def render(parts, scale=9, pad=24):
    all_quads = []
    for part in parts:
        all_quads += quads(*part)
    cos30, sin30 = math.cos(math.radians(30)), math.sin(math.radians(30))

    def project(p):
        x, y, z = p
        return ((x - z) * cos30 * scale, ((x + z) * sin30 - y) * scale)

    points = [project(c) for _, corners, _ in all_quads for c in corners]
    min_x = min(p[0] for p in points) - pad
    min_y = min(p[1] for p in points) - pad
    width = int(max(p[0] for p in points) - min_x + pad)
    height = int(max(p[1] for p in points) - min_y + pad)
    # A depth buffer, so thin parts and crossed boxes come out the way the game draws them: nearer is x + y + z.
    nearest = np.full((height, width), -np.inf)
    pixels = np.zeros((height, width, 4), dtype=np.uint8)
    edge = 0.02
    for _, corners, colour in all_quads:
        (ax, ay), (bx, by), _, (cx, cy) = [(p[0] - min_x, p[1] - min_y) for p in map(project, corners)]
        d0, d1, _, d3 = [sum(c) for c in corners]
        e1x, e1y, e2x, e2y = bx - ax, by - ay, cx - ax, cy - ay
        det = e1x * e2y - e1y * e2x
        if abs(det) < 1e-9:
            continue
        xs = [ax, bx, cx, bx + e2x]
        ys = [ay, by, cy, by + e2y]
        x0, x1 = max(0, int(min(xs))), min(width, int(max(xs)) + 2)
        y0, y1 = max(0, int(min(ys))), min(height, int(max(ys)) + 2)
        if x0 >= x1 or y0 >= y1:
            continue
        gx, gy = np.meshgrid(np.arange(x0, x1) + 0.5 - ax, np.arange(y0, y1) + 0.5 - ay)
        s = (gx * e2y - gy * e2x) / det
        t = (e1x * gy - e1y * gx) / det
        depth = d0 + s * (d1 - d0) + t * (d3 - d0)
        region = nearest[y0:y1, x0:x1]
        hit = (s >= -edge) & (s <= 1 + edge) & (t >= -edge) & (t <= 1 + edge) & (depth > region + 1e-4)
        region[hit] = depth[hit]
        pixels[y0:y1, x0:x1][hit] = colour + (255,)
    return Image.fromarray(pixels, 'RGBA')


def sheet(entries, columns=4, cell=300, background=(46, 48, 56)):
    """A grid of rendered pictures with a caption under each."""
    rows = (len(entries) + columns - 1) // columns
    out = Image.new('RGBA', (columns * cell, rows * (cell + 28)), background + (255,))
    draw = ImageDraw.Draw(out)
    try:
        font = ImageFont.truetype('arial.ttf', 18)
    except OSError:
        font = ImageFont.load_default()
    for index, (caption, picture) in enumerate(entries):
        picture.thumbnail((cell - 20, cell - 20))
        cx = (index % columns) * cell
        cy = (index // columns) * (cell + 28)
        out.alpha_composite(picture, (cx + (cell - picture.width) // 2, cy + (cell - picture.height) // 2))
        text_width = draw.textlength(caption, font=font)
        draw.text((cx + (cell - text_width) / 2, cy + cell + 2), caption, fill=(230, 232, 240), font=font)
    return out


def block(name, offset=(0, 0, 0), **properties):
    """The parts the game draws for a block in this state, read from its blockstate, at offset blocks."""
    with open(resource('timebreaker:' + name, 'blockstates', '.json'), encoding='utf-8') as f:
        data = json.load(f)
    properties = {k: str(v).lower() for k, v in properties.items()}

    def matches(when):
        if 'OR' in when:
            return any(matches(w) for w in when['OR'])
        return all(properties.get(k) in str(v).split('|') for k, v in when.items())

    applies = []
    for key, apply in data.get('variants', {}).items():
        wanted = dict(pair.split('=') for pair in key.split(',') if pair)
        if all(properties.get(k) == v for k, v in wanted.items()):
            applies.append(apply)
            break
    applies += [part['apply'] for part in data.get('multipart', []) if matches(part.get('when', {}))]
    return [(a['model'], a.get('x', 0), a.get('y', 0), offset)
            for apply in applies for a in (apply if isinstance(apply, list) else [apply])]


if __name__ == '__main__':
    # preview.py <out.png> [Create's assets folder, to draw some of its machines alongside]
    out = sys.argv[1]
    blocks = [
        ('Tubo de Feixe', block('beam_pipe', shape='x')),
        ('Tubo (curva)', block('beam_pipe', shape='bent', east=True, south=True)),
        ('Dipolo', block('dipole', west=True, south=True)),
        ('Quadrupolo', block('quadrupole', axis='x')),
        ('Cavidade de RF', block('rf_cavity', axis='x', sideways=False)),
        ('Cavidade de RF (deitada)', block('rf_cavity', axis='x', sideways=True)),
        ('Cavidade de Recuperacao', block('recovery_cavity', axis='x', sideways=False)),
        ('Porta de Luz', block('light_port', facing='south')),
        ('Injetor de Particulas', block('particle_injector', facing='south')),
        ('Descarregador Temporal', block('temporal_discharger', powered=True)),
        ('Nucleo Temporal', block('temporal_chamber')),
        ('Emissor de Contencao', block('containment_emitter', facing='north')),
        ('Regulador de Campo', block('field_regulator', facing='north')),
    ]
    entries = [(caption, render(parts)) for caption, parts in blocks]
    if len(sys.argv) > 2:
        ROOTS.append(sys.argv[2])
        for caption, location in [('Create: ventilador', 'encased_fan/block'), ('Create: prensa', 'mechanical_press/block'),
                                  ('Create: cano de vidro', 'fluid_pipe/window'), ('Create: motor a vapor', 'steam_engine/block')]:
            entries.append((caption, render([('create:block/' + location, 0, 0, (0, 0, 0))])))

    # A stretch of ring: pipe, quadrupole, RF cavity, recovery cavity on its side, pipe, into a dipole corner with a
    # light port.
    ring = (block('beam_pipe', (0, 0, 0), shape='x') + block('quadrupole', (1, 0, 0), axis='x')
            + block('rf_cavity', (2, 0, 0), axis='x', sideways=False) + block('recovery_cavity', (3, 0, 0), axis='x', sideways=True)
            + block('beam_pipe', (4, 0, 0), shape='x') + block('dipole', (5, 0, 0), west=True, south=True)
            + block('light_port', (6, 0, 0), facing='east') + block('beam_pipe', (5, 0, 1), shape='z'))
    sheet(entries).save(out)
    render(ring, scale=6).save(out.replace('.png', '_ring.png'))
    print('ok')
