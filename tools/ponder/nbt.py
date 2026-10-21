"""Minimal NBT reader/writer for structure templates (gzip compressed)."""
import gzip
import struct

END, BYTE, SHORT, INT, LONG, FLOAT, DOUBLE, BYTE_ARRAY, STRING, LIST, COMPOUND, INT_ARRAY, LONG_ARRAY = range(13)


class Tag:
    """A typed value, for writing values whose type a plain Python value doesn't settle."""

    def __init__(self, kind, value, element=None):
        self.kind, self.value, self.element = kind, value, element


def _read(data, offset, kind):
    if kind == BYTE:
        return struct.unpack_from('>b', data, offset)[0], offset + 1
    if kind == SHORT:
        return struct.unpack_from('>h', data, offset)[0], offset + 2
    if kind == INT:
        return struct.unpack_from('>i', data, offset)[0], offset + 4
    if kind == LONG:
        return struct.unpack_from('>q', data, offset)[0], offset + 8
    if kind == FLOAT:
        return struct.unpack_from('>f', data, offset)[0], offset + 4
    if kind == DOUBLE:
        return struct.unpack_from('>d', data, offset)[0], offset + 8
    if kind == BYTE_ARRAY:
        n = struct.unpack_from('>i', data, offset)[0]
        return list(data[offset + 4:offset + 4 + n]), offset + 4 + n
    if kind == STRING:
        n = struct.unpack_from('>H', data, offset)[0]
        return data[offset + 2:offset + 2 + n].decode('utf-8'), offset + 2 + n
    if kind == LIST:
        element = data[offset]
        n = struct.unpack_from('>i', data, offset + 1)[0]
        offset += 5
        items = []
        for _ in range(n):
            item, offset = _read(data, offset, element)
            items.append(item)
        return items, offset
    if kind == COMPOUND:
        result = {}
        while True:
            tag = data[offset]
            offset += 1
            if tag == END:
                return result, offset
            name, offset = _read(data, offset, STRING)
            result[name], offset = _read(data, offset, tag)
    if kind == INT_ARRAY:
        n = struct.unpack_from('>i', data, offset)[0]
        return list(struct.unpack_from('>%di' % n, data, offset + 4)), offset + 4 + 4 * n
    if kind == LONG_ARRAY:
        n = struct.unpack_from('>i', data, offset)[0]
        return list(struct.unpack_from('>%dq' % n, data, offset + 4)), offset + 4 + 8 * n
    raise ValueError(kind)


def read(path):
    data = gzip.open(path, 'rb').read()
    assert data[0] == COMPOUND
    _, offset = _read(data, 1, STRING)
    value, _ = _read(data, offset, COMPOUND)
    return value


def _kind(value):
    if isinstance(value, Tag):
        return value.kind
    if isinstance(value, bool) or isinstance(value, int):
        return INT
    if isinstance(value, float):
        return FLOAT
    if isinstance(value, str):
        return STRING
    if isinstance(value, list):
        return LIST
    if isinstance(value, dict):
        return COMPOUND
    raise TypeError(type(value))


def _write(value, kind):
    if isinstance(value, Tag):
        value = value.value
    if kind == BYTE:
        return struct.pack('>b', value)
    if kind == INT:
        return struct.pack('>i', value)
    if kind == LONG:
        return struct.pack('>q', value)
    if kind == FLOAT:
        return struct.pack('>f', value)
    if kind == DOUBLE:
        return struct.pack('>d', value)
    if kind == STRING:
        data = value.encode('utf-8')
        return struct.pack('>H', len(data)) + data
    if kind == LIST:
        element = _kind(value[0]) if value else END
        return bytes([element]) + struct.pack('>i', len(value)) + b''.join(_write(v, element) for v in value)
    if kind == COMPOUND:
        out = b''
        for name, v in value.items():
            k = _kind(v)
            out += bytes([k]) + _write(name, STRING) + _write(v, k)
        return out + bytes([END])
    raise ValueError(kind)


def write(path, root):
    with gzip.open(path, 'wb') as f:
        f.write(bytes([COMPOUND]) + _write('', STRING) + _write(root, COMPOUND))


def structure(size, blocks, data_version=3955):
    """blocks: dict (x, y, z) -> (name, {prop: value}). Air fills the rest, so placing it clears the area."""
    palette, index = [], {}
    entries = []
    sx, sy, sz = size
    for y in range(sy):
        for z in range(sz):
            for x in range(sx):
                name, props = blocks.get((x, y, z), ('minecraft:air', {}))
                key = (name, tuple(sorted(props.items())))
                if key not in index:
                    index[key] = len(palette)
                    entry = {'Name': name}
                    if props:
                        entry['Properties'] = {k: str(v).lower() for k, v in props.items()}
                    palette.append(entry)
                entries.append({'pos': [x, y, z], 'state': index[key]})
    return {'size': list(size), 'entities': [], 'blocks': entries, 'palette': palette, 'DataVersion': data_version}
