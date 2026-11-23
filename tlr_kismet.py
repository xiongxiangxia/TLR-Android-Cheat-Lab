"""Inspect Kismet objects in cooked TLR maps without changing the assets."""

import argparse
from pathlib import Path
import re
import struct


class Package:
    def __init__(self, path):
        self.load(path.read_bytes(), path.with_suffix('.uexp').read_bytes())

    @classmethod
    def from_bytes(cls, header, data):
        pkg = cls.__new__(cls)
        pkg.load(header, data)
        return pkg

    def load(self, header, data):
        self.data = data
        if struct.unpack_from('<Ii', header) != (0x9E2A83C1, -7):
            raise ValueError('Unexpected package header')
        self.header_size, = struct.unpack_from('<i', header, 24)
        count, cursor, _, _, exports, export_at, imports, import_at = struct.unpack_from('<8i', header, 41)
        self.names = []
        for _ in range(count):
            length, = struct.unpack_from('<i', header, cursor)
            cursor += 4
            end = cursor + (length if length >= 0 else -length * 2)
            self.names.append(header[cursor:end].decode('utf-8' if length >= 0 else 'utf-16-le').rstrip('\0'))
            cursor = end + 4
        self.imports = [self.name_at(header, import_at + i * 28 + 20) for i in range(imports)]
        self.exports = [None]
        for i in range(exports):
            start = export_at + i * 104
            cls, _, _, outer = struct.unpack_from('<4i', header, start)
            name = self.name_at(header, start + 16)
            size, at = struct.unpack_from('<qq', header, start + 28)
            self.exports.append((cls, outer, name, at - self.header_size, size))

    def name_at(self, data, cursor):
        index, serial = struct.unpack_from('<2i', data, cursor)
        if not 0 <= index < len(self.names):
            raise ValueError(f'Invalid FName index {index}')
        name = self.names[index]
        return f'{name}_{serial - 1}' if serial else name

    def object_name(self, index):
        if index < 0:
            return self.imports[-index - 1]
        return self.exports[index][2] if index else 'None'

    def properties(self, at, end):
        while at + 8 <= end:
            name = self.name_at(self.data, at)
            at += 8
            if name == 'None':
                return
            kind = self.name_at(self.data, at)
            size, _ = struct.unpack_from('<2i', self.data, at + 8)
            at += 16
            metadata_size = {
                'BoolProperty': 1, 'StructProperty': 24, 'ByteProperty': 8,
                'EnumProperty': 8, 'ArrayProperty': 8, 'SetProperty': 8, 'MapProperty': 16,
            }.get(kind, 0)
            at += metadata_size
            has_guid = self.data[at]
            at += 1 + (16 if has_guid else 0)
            if size < 0 or at + size > end:
                raise ValueError(f'Invalid property {name} {kind} {size}')
            yield name, kind, at, size
            at += size

    def object_array_tags(self, at, size, property_name):
        """Read nested arrays of Kismet object links from a tagged property."""
        if property_name not in self.names:
            return
        key = struct.pack('<4i', self.names.index(property_name), 0, self.names.index('ArrayProperty'), 0)
        for match in re.finditer(re.escape(key), self.data[at:at + size]):
            start = at + match.start() + len(key)
            length, slot, inner, serial, guid, count = struct.unpack_from('<4iBi', self.data, start)
            if (slot or serial or guid or inner != self.names.index('ObjectProperty')
                    or length != 4 + 4 * count or start + 17 + length > at + size):
                continue
            yield struct.unpack_from(f'<{count}i', self.data, start + 21)

    def compare_inputs(self, at, size):
        for name, kind, offset, length in self.properties(at, at + size):
            if name == 'VariableLinks' and kind == 'ArrayProperty':
                yield from self.object_array_tags(offset, length, 'LinkedVariables')

    def awakening_waits(self):
        """Return only compares directly linked to a character's party-in counter."""
        for index, (cls, _, name, at, size) in enumerate(self.exports[1:], 1):
            if self.object_name(cls) != 'SeqCond_CompareInt':
                continue
            inputs = tuple(self.compare_inputs(at, size))
            if len(inputs) != 2 or any(len(group) != 1 for group in inputs):
                continue
            values = []
            for group in inputs:
                cls, _, _, pos, length = self.exports[group[0]]
                cls_name = self.object_name(cls)
                if cls_name not in ('AoySeqVar_Quest_Int01', 'SeqVar_Int'):
                    break
                fields = {key: (kind, offset, length) for key, kind, offset, length
                          in self.properties(pos, pos + length)}
                values.append((cls_name, fields))
            if [item[0] for item in values] != ['AoySeqVar_Quest_Int01', 'SeqVar_Int']:
                continue
            if 'm_EnumRow' not in values[0][1] or 'IntValue' not in values[1][1]:
                continue
            _, flag_at, flag_size = values[0][1]['m_EnumRow']
            _, threshold_at, threshold_size = values[1][1]['IntValue']
            if flag_size != 8 or threshold_size != 4:
                continue
            flag = self.name_at(self.data, flag_at)
            if re.fullmatch(r'[a-z0-9_]+_partyin_cnt', flag, re.I):
                threshold, = struct.unpack_from('<i', self.data, threshold_at)
                yield index, name, flag, threshold, threshold_at, inputs[1][0]

    def shared_wait_values(self, waits):
        compares = {row[0] for row in waits}
        constants = {row[-1] for row in waits}
        if not constants:
            return
        tag = struct.pack('<4i', self.names.index('VariableLinks'), 0, self.names.index('ArrayProperty'), 0)
        for index, (_, _, name, at, size) in enumerate(self.exports[1:], 1):
            if index in compares or self.data.find(tag, at, at + size) < 0:
                continue
            for refs in self.compare_inputs(at, size):
                for ref in constants.intersection(refs):
                    yield index, name, ref


def describe(pkg, kind, at, size):
    if kind == 'IntProperty' and size == 4:
        return str(struct.unpack_from('<i', pkg.data, at)[0])
    if kind == 'NameProperty' and size == 8:
        return pkg.name_at(pkg.data, at)
    if kind == 'ObjectProperty' and size == 4:
        index, = struct.unpack_from('<i', pkg.data, at)
        return f'{index}:{pkg.object_name(index)}'
    if kind == 'StrProperty' and size >= 4:
        length, = struct.unpack_from('<i', pkg.data, at)
        if length > 0 and length + 4 == size:
            return pkg.data[at+4:at+size].decode('utf-8', errors='replace').rstrip('\0')
    return pkg.data[at:at + min(size, 24)].hex(' ')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('map', type=Path)
    parser.add_argument('filter')
    args = parser.parse_args()
    p = Package(args.map)
    for index, (cls, outer, name, at, size) in enumerate(p.exports[1:], 1):
        cls_name = p.object_name(cls)
        if not re.search(args.filter, f'{cls_name}/{name}/{p.object_name(outer)}', re.I):
            continue
        print(f'{index}: {name} {cls_name} in {p.object_name(outer)} @{at:x}')
        try:
            for key, kind, offset, length in p.properties(at, at+size):
                print(f'  {offset:06x} {key} {kind} {describe(p, kind, offset, length)}')
        except (IndexError, ValueError, struct.error) as exc:
            print(f'  {exc}')
