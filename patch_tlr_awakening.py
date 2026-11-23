"""Build or apply a small delta for the Android patch2 OBB's awakening waits."""

import argparse
from collections import defaultdict
import hashlib
import json
from pathlib import Path
import shutil
import struct
from zipfile import ZipFile
import zlib

from read_tlr_pak import read_index
from tlr_kismet import Package


def sha1_file(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha1').hexdigest()


def block_of_size(data, size):
    compressed = zlib.compress(data, 9)
    if len(compressed) > size:
        from zopfli.zlib import compress
        compressed = compress(bytes(data), numiterations=30)
    if len(compressed) > size:
        raise ValueError(f'Changed block needs {len(compressed)} bytes, but only {size} fit')
    return compressed.ljust(size, b'\0')


def zip_member_offset(source, member):
    with source.open('rb') as file:
        file.seek(member.header_offset)
        header = file.read(30)
    if header[:4] != b'PK\x03\x04' or member.flag_bits or member.compress_type:
        raise ValueError('Expected a stored OBB entry without a data descriptor')
    n, extra = struct.unpack_from('<HH', header, 26)
    return member.header_offset + 30 + n + extra


def build(source, report, destination, delta_path):
    expected = json.loads(report.read_text(encoding='utf-8'))
    if expected['errors'] or expected['shared'] or len(expected['records']) != 216:
        raise ValueError('Expected 216 isolated awakening comparisons')
    groups = defaultdict(set)
    for row in expected['records']:
        groups[row['map']].add((row['offset'], row['visits']))
    operations = {}
    with ZipFile(source) as archive:
        member, = archive.infolist()
        base = zip_member_offset(source, member)
        with archive.open(member) as pak:
            entries = read_index(pak, member.file_size)
            pak.seek(member.file_size - 44)
            _, _, index_at, index_size, digest = struct.unpack('<IIqq20s', pak.read(44))
            pak.seek(index_at)
            index = bytearray(pak.read(index_size))
            for name, changes in groups.items():
                asset = name.removesuffix('.umap') + '.uexp'
                at, compressed_size, _, method, ranges, encrypted = entries[asset]
                if method != 1 or encrypted:
                    raise ValueError(f'Unsupported map compression: {asset}')
                pak.seek(at + 28)
                original_digest = pak.read(20)
                original_blocks = []
                modified_blocks = []
                decoded_offset = 0
                changed = 0
                for start, end in ranges:
                    pak.seek(at + start)
                    chunk = pak.read(end - start)
                    original_blocks.append(chunk)
                    raw = zlib.decompress(chunk)
                    within = sorted((pos - decoded_offset, old) for pos, old in changes
                                    if decoded_offset <= pos < decoded_offset + len(raw))
                    decoded_offset += len(raw)
                    if within:
                        new = bytearray(raw)
                        for pos, old in within:
                            if pos + 4 > len(raw) or struct.unpack_from('<i', raw, pos)[0] != old:
                                raise ValueError(f'Unexpected wait at {asset}:{pos}')
                            struct.pack_into('<i', new, pos, 1)
                            changed += 1
                        chunk = block_of_size(new, end - start)
                        operations[base + at + start] = chunk
                    modified_blocks.append(chunk)
                if changed != len(changes) or sum(map(len, original_blocks)) != compressed_size:
                    raise ValueError(f'Incomplete changes for {asset}')
                if hashlib.sha1(b''.join(original_blocks)).digest() != original_digest:
                    raise ValueError(f'Unexpected original asset checksum: {asset}')
                new_digest = hashlib.sha1(b''.join(modified_blocks)).digest()
                index_slot = index.find(original_digest)
                if index_slot < 0 or index.find(original_digest, index_slot + 1) != -1:
                    raise ValueError(f'Asset checksum is not unique in the PAK index: {asset}')
                index[index_slot:index_slot + 20] = new_digest
                operations[base + at + 28] = new_digest
                merged = b''.join(zlib.decompress(block) for block in modified_blocks)
                if any(struct.unpack_from('<i', merged, pos)[0] != 1 for pos, _ in changes):
                    raise ValueError(f'Rebuilt waits could not be verified for {asset}')
        operations[base + index_at] = bytes(index)
        operations[base + member.file_size - 20] = hashlib.sha1(index).digest()
        central_at = archive.start_dir
    with source.open('rb') as inp, destination.open('xb') as out:
        shutil.copyfileobj(inp, out, 8 << 20)
    with destination.open('r+b') as out:
        for offset, data in sorted(operations.items()):
            out.seek(offset)
            out.write(data)
        crc = 0
        out.seek(base)
        remaining = member.file_size
        while remaining:
            block = out.read(min(remaining, 8 << 20))
            if not block:
                raise ValueError('Incomplete output OBB')
            remaining -= len(block)
            crc = zlib.crc32(block, crc)
        for offset in (member.header_offset + 14, central_at + 16):
            packed = struct.pack('<I', crc)
            out.seek(offset)
            out.write(packed)
            operations[offset] = packed
    # Keep only differing spans of the large PAK index in the release delta.
    index_position = base + index_at
    operations.pop(index_position)
    with source.open('rb') as inp:
        inp.seek(index_position)
        old_index = inp.read(index_size)
    i = 0
    while i < len(index):
        if old_index[i] == index[i]:
            i += 1
            continue
        start = i
        while i < len(index) and old_index[i] != index[i]:
            i += 1
        operations[index_position + start] = bytes(index[start:i])
    with ZipFile(destination) as test:
        if test.testzip() is not None:
            raise ValueError('Output ZIP CRC verification failed')
    delta = dict(size=source.stat().st_size, original_sha1=sha1_file(source),
                 modified_sha1=sha1_file(destination),
                 operations=[[offset, data.hex()] for offset, data in sorted(operations.items())])
    delta_path.write_bytes(zlib.compress(json.dumps(delta, separators=(',', ':')).encode(), 9))
    print('Patch2 SHA-1:', delta['modified_sha1'])


def apply(source, delta_path, destination):
    delta = json.loads(zlib.decompress(delta_path.read_bytes()))
    if source.stat().st_size != delta['size'] or sha1_file(source) != delta['original_sha1']:
        raise ValueError('Source is not the original patch2.obb for this exact version')
    previous_end = 0
    with source.open('rb') as inp, destination.open('xb') as out:
        shutil.copyfileobj(inp, out, 8 << 20)
    with destination.open('r+b') as out:
        for offset, encoded in delta['operations']:
            data = bytes.fromhex(encoded)
            if offset < previous_end or offset + len(data) > delta['size']:
                raise ValueError('Invalid delta offset')
            out.seek(offset)
            out.write(data)
            previous_end = offset + len(data)
    if sha1_file(destination) != delta['modified_sha1']:
        raise ValueError('Patched OBB SHA-1 did not match')
    destination.with_suffix('.obb.hash').write_text(delta['modified_sha1'], encoding='ascii')
    destination.with_suffix('.obb.check').touch(exist_ok=False)
    print('Verified patched OBB:', destination)


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    subs = p.add_subparsers(dest='action', required=True)
    for name, args in (('build', ('source', 'report', 'destination', 'delta')),
                       ('apply', ('source', 'delta', 'destination'))):
        sub = subs.add_parser(name)
        for arg in args:
            sub.add_argument(arg, type=Path)
    options = p.parse_args()
    if options.action == 'build':
        build(options.source, options.report, options.destination, options.delta)
    else:
        apply(options.source, options.delta, options.destination)
