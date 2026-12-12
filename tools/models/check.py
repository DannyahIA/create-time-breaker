"""
Checks the mod's blockstates and models the way the game loads them, for when the client can't be started.

    python tools/models/check.py

Follows the rules of vanilla's BlockElement and Variant deserializers plus NeoForge's face data: elements inside
-16..32, valid faces and rotations, every texture reference resolving to a file, every model a blockstate or item
names existing, and every combination of a block's properties matching one variant.
"""
import itertools
import json
import os
import sys

ASSETS = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets')
DIRS = ['north', 'south', 'east', 'west', 'up', 'down']
BOOL = ['true', 'false']
SIDES = {d: BOOL for d in DIRS}

# Each block's state properties, as its Java class declares them.
PROPERTIES = {
    'beam_pipe': dict(SIDES, shape=['x', 'y', 'z', 'bent']),
    'dipole': SIDES,
    'quadrupole': {'axis': ['x', 'z']},
    'rf_cavity': {'axis': ['x', 'z'], 'sideways': BOOL},
    'recovery_cavity': {'axis': ['x', 'z'], 'sideways': BOOL},
    'light_port': {'facing': ['north', 'south', 'east', 'west']},
    'particle_injector': {'facing': ['north', 'south', 'east', 'west']},
    'temporal_discharger': {'powered': BOOL, 'mode': ['rewind', 'travel', 'day_zero']},
    'temporal_chamber': {},
    'containment_emitter': {'facing': DIRS},
    'containment_glass': {},
    'field_regulator': {'facing': DIRS},
}
VANILLA_PARENTS = {'minecraft:block/block', 'minecraft:block/cube', 'minecraft:block/cube_all', 'minecraft:block/orientable',
                   'minecraft:item/generated', 'minecraft:item/handheld'}
errors = []


def path_of(location, kind, ext):
    namespace, path = location.split(':') if ':' in location else ('minecraft', location)
    return os.path.join(ASSETS, namespace, kind, path + ext)


def load_json(path, what):
    try:
        with open(path, encoding='utf-8') as f:
            return json.load(f)
    except FileNotFoundError:
        errors.append(f'{what}: missing {os.path.relpath(path, ASSETS)}')
    except json.JSONDecodeError as e:
        errors.append(f'{what}: bad JSON, {e}')
    return None


def textures_of(location, seen=()):
    """The model's texture map with its parents' underneath, or None if a parent is missing."""
    if location in VANILLA_PARENTS:
        return {}
    if location in seen:
        errors.append(f'{location}: parent loop')
        return {}
    model = load_json(path_of(location, 'models', '.json'), location)
    if model is None:
        return None
    textures = {}
    if 'parent' in model:
        parent = textures_of(model['parent'], seen + (location,))
        if parent is None:
            errors.append(f'{location}: parent {model["parent"]} is missing')
            return None
        textures.update(parent)
    textures.update(model.get('textures', {}))
    return textures


def check_model(location, checked):
    if location in checked or location in VANILLA_PARENTS:
        return
    checked.add(location)
    textures = textures_of(location)
    if textures is None:
        return
    model = load_json(path_of(location, 'models', '.json'), location)
    if 'parent' in model and not model['parent'] in VANILLA_PARENTS:
        check_model(model['parent'], checked)
    for key, value in textures.items():
        resolved = resolve(textures, value)
        if resolved is None:
            errors.append(f'{location}: texture #{key} never resolves')
        elif not os.path.exists(path_of(resolved, 'textures', '.png')):
            if not resolved.startswith(('minecraft:', 'create:')):
                errors.append(f'{location}: texture {resolved} has no file')
    for index, element in enumerate(model.get('elements', [])):
        what = f'{location} element {index}'
        for corner in ('from', 'to'):
            values = element.get(corner)
            if not values or len(values) != 3:
                errors.append(f'{what}: needs 3 numbers in {corner}')
                continue
            if any(v < -16 or v > 32 for v in values):
                errors.append(f'{what}: {corner} {values} outside -16..32')
        rotation = element.get('rotation')
        if rotation and rotation.get('angle') not in (-45, -22.5, 0, 22.5, 45):
            errors.append(f'{what}: rotation angle {rotation.get("angle")}')
        if not element.get('faces'):
            errors.append(f'{what}: no faces')
        for face, data in element.get('faces', {}).items():
            if face not in DIRS:
                errors.append(f'{what}: no such face {face}')
            ref = data.get('texture', '')
            if not ref.startswith('#') or resolve(textures, ref) is None:
                errors.append(f'{what} {face}: texture {ref!r} unresolved')
            uv = data.get('uv')
            if uv is not None and (len(uv) != 4 or any(v < 0 or v > 16 for v in uv)):
                errors.append(f'{what} {face}: uv {uv}')
            if data.get('rotation', 0) not in (0, 90, 180, 270):
                errors.append(f'{what} {face}: face rotation {data["rotation"]}')
            if data.get('cullface', 'north') not in DIRS:
                errors.append(f'{what} {face}: cullface {data["cullface"]}')
            extra = data.get('neoforge_data')
            if extra is not None:
                unknown = set(extra) - {'color', 'block_light', 'sky_light', 'ambient_occlusion'}
                if unknown:
                    errors.append(f'{what} {face}: unknown neoforge_data {unknown}')
                for light in ('block_light', 'sky_light'):
                    if light in extra and (not isinstance(extra[light], int) or not 0 <= extra[light] <= 15):
                        errors.append(f'{what} {face}: {light} {extra[light]}')


def resolve(textures, value, depth=0):
    if depth > 10:
        return None
    if value.startswith('#'):
        return resolve(textures, textures[value[1:]], depth + 1) if value[1:] in textures else None
    return value


def check_apply(block, apply, checked):
    for model in apply if isinstance(apply, list) else [apply]:
        if model.get('x', 0) not in (0, 90, 180, 270) or model.get('y', 0) not in (0, 90, 180, 270):
            errors.append(f'{block}: rotation x={model.get("x")} y={model.get("y")}')
        check_model(model['model'], checked)


def parse_key(block, key, properties):
    values = {}
    for pair in filter(None, key.split(',')):
        name, _, value = pair.partition('=')
        if name not in properties or value not in properties[name]:
            errors.append(f'{block}: variant {key!r} names {pair}, which the block does not have')
        values[name] = value
    return values


def check_state(block, properties, checked):
    state = load_json(os.path.join(ASSETS, 'timebreaker', 'blockstates', block + '.json'), block)
    if state is None:
        return
    if 'variants' in state:
        variants = [(parse_key(block, key, properties), apply) for key, apply in state['variants'].items()]
        for _, apply in variants:
            check_apply(block, apply, checked)
        names = sorted(properties)
        for combo in itertools.product(*(properties[n] for n in names)):
            values = dict(zip(names, combo))
            if not any(all(values.get(k) == v for k, v in key.items()) for key, _ in variants):
                errors.append(f'{block}: no variant for {values}')
    for part in state.get('multipart', []):
        for name, value in part.get('when', {}).items():
            if name not in properties or any(v not in properties[name] for v in str(value).split('|')):
                errors.append(f'{block}: multipart condition {name}={value}')
        check_apply(block, part['apply'], checked)


if __name__ == '__main__':
    checked = set()
    for block, properties in PROPERTIES.items():
        check_state(block, properties, checked)
        item = load_json(path_of('timebreaker:' + block, 'models/item', '.json'), block + ' item')
        if item and 'parent' in item:
            check_model(item['parent'], checked)
    models_dir = os.path.join(ASSETS, 'timebreaker', 'models', 'block')
    for folder, _, files in os.walk(models_dir):
        for name in files:
            location = 'timebreaker:block/' + os.path.relpath(os.path.join(folder, name), models_dir)[:-5].replace(os.sep, '/')
            if location not in checked:
                print('unused:', location)
    for error in errors:
        print('ERROR', error)
    print(f'{len(checked)} models checked, {len(errors)} errors')
    sys.exit(1 if errors else 0)
