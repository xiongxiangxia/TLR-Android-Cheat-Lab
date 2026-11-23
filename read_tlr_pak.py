"""Read selected assets from TLR's version-5 PAK inside an OBB."""

import argparse
import hashlib
from pathlib import Path
import re
import struct
from zipfile import ZipFile
import zlib


def read_index(pak, pak_size):
    pak.seek(pak_size - 44)
    magic, version, offset, size, digest = struct.unpack('<IIqq20s', pak.read(44))
    if (magic, version) != (0x5A6F12E1, 5) or not 0 <= offset < offset + size <= pak_size - 44:
        raise ValueError('Unsupported PAK footer')
    pak.seek(offset)
    data = pak.read(size)
    if hashlib.sha1(data).digest() != digest:
        raise ValueError('PAK index checksum mismatch')
    cursor = 0

    def read(fmt):
        nonlocal cursor
        fields = struct.unpack_from(fmt, data, cursor)
        cursor += struct.calcsize(fmt)
        return fields

    def read_name():
        nonlocal cursor
        length, = read('<i')
        end = cursor + (length if length >= 0 else -length * 2)
        raw = data[cursor:end]
        cursor = end
        return raw.decode('utf-8' if length >= 0 else 'utf-16-le').rstrip('\0')

    read_name()  # Mount point.
    count, = read('<i')
    entries = {}
    for _ in range(count):
        name = read_name()
        at, size, unpacked, method = read('<qqqI20x')
        ranges = []
        if method:
            blocks, = read('<i')
            ranges = [read('<qq') for _ in range(blocks)]
        encrypted, _ = read('<BI')
        entries[name] = (at, size, unpacked, method, ranges, encrypted)
    if cursor != len(data):
        raise ValueError('PAK index length mismatch')
    return entries


def extract(pak, entry):
    at, size, unpacked, method, ranges, encrypted = entry
    if encrypted or method not in (0, 1):
        raise ValueError('Unsupported compression or encryption')
    if method:
        chunks = []
        for start, end in ranges:
            pak.seek(at + start)
            chunks.append(zlib.decompress(pak.read(end - start)))
        data = b''.join(chunks)
    else:
        pak.seek(at + 53)
        data = pak.read(size)
    if len(data) != unpacked:
        raise ValueError('Unexpected asset length')
    return data


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('obb', type=Path)
    parser.add_argument('pattern')
    parser.add_argument('destination', type=Path)
    args = parser.parse_args()
    with ZipFile(args.obb) as obb:
        entry = next(item for item in obb.infolist() if item.filename.endswith('.pak'))
        with obb.open(entry) as pak:
            for name, meta in read_index(pak, entry.file_size).items():
                if re.search(args.pattern, name, re.IGNORECASE):
                    relative = Path(name)
                    if relative.is_absolute() or '..' in relative.parts:
                        raise ValueError(f'Unexpected asset path: {name}')
                    out = args.destination / relative
                    out.parent.mkdir(parents=True, exist_ok=True)
                    out.write_bytes(extract(pak, meta))
                    print(name)
