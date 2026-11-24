"""Keep the bundled RMS checks in sync with the contents of a test APK."""

import argparse
from hashlib import sha256
from pathlib import Path
import re
import struct
from zipfile import ZipFile
import zlib


RMS = 'lib/arm64-v8a/libRMS.so'
CONFIG_OFFSET = 0x5E68
CONFIG_SIZE = 0x1264
SIGNER_NAME = 'TLRTEST'
SIGNATURE = f'META-INF/{SIGNER_NAME}.RSA'
CRC64_POLYNOMIAL = 0xC96C5795D7870F42
CRC64_MASK = (1 << 64) - 1
FILE_RULE = re.compile(rb'^\?apk\["([^"]+)", 0x[0-9A-F]+\]', re.MULTILINE)
LIB_RULE = re.compile(rb'^\?lib\["([^"]+)", "[0-9A-F]+"\]', re.MULTILINE)
SIGN_RULE = re.compile(rb'^\?sign\["[^"]+", "[0-9A-F]+", 0x[0-9A-F]+, 0x[0-9A-F]+\]', re.MULTILINE)


def swap_header(payload):
    payload[0], payload[3] = payload[3], payload[0]
    payload[1], payload[5] = payload[5], payload[1]


def read_config(library):
    length, crc = struct.unpack_from('>II', library, CONFIG_OFFSET)
    payload = bytearray(library[CONFIG_OFFSET + 8:CONFIG_OFFSET + CONFIG_SIZE])
    if zlib.crc32(payload) != crc:
        raise ValueError('RMS configuration CRC mismatch')
    swap_header(payload)
    config = zlib.decompress(payload)
    if len(config) != length:
        raise ValueError('RMS configuration length mismatch')
    return config


def write_config(library, config):
    payload = bytearray(zlib.compress(config, 9))
    capacity = CONFIG_SIZE - 8
    if len(payload) > capacity:
        config = b''.join(line for line in config.splitlines(keepends=True)
                          if not line.lstrip().startswith(b'#'))
        payload = bytearray(zlib.compress(config, 9))
    if len(payload) > capacity:
        raise ValueError('RMS configuration exceeds its existing capacity')
    swap_header(payload)
    payload.extend(bytes(capacity - len(payload)))
    block = struct.pack('>II', len(config), zlib.crc32(payload)) + payload
    return library[:CONFIG_OFFSET] + block + library[CONFIG_OFFSET + CONFIG_SIZE:]


def rms_checksum(library):
    # RMS stores its CRC-64/XZ in PT_GNU_STACK's virtual address and
    # substitutes 1 for that field while hashing the complete library.
    phoff, = struct.unpack_from('<Q', library, 32)
    count, = struct.unpack_from('<H', library, 56)
    if library[:6] != b'\x7fELF\x02\x01' or phoff != 64 or count != 9:
        raise ValueError('Unexpected RMS ELF header')
    # The RMS loader reads 56-byte ELF64 headers regardless of e_phentsize.
    offsets = [pos + 16 for pos in range(phoff, phoff + count * 56, 56)
               if struct.unpack_from('<I', library, pos)[0] == 0x6474E551]
    if len(offsets) != 1:
        raise ValueError('Expected one PT_GNU_STACK header in RMS')
    offset, = offsets
    canonical = bytearray(library)
    struct.pack_into('<Q', canonical, offset, 1)
    crc = CRC64_MASK
    for value in canonical:
        crc ^= value
        for _ in range(8):
            crc = (crc >> 1) ^ (CRC64_POLYNOMIAL if crc & 1 else 0)
    return offset, crc ^ CRC64_MASK


def rms_code_checksum(library):
    # This RMS build runs a separate CRC-32 over the executable PT_LOAD
    # starting at 0x2a0, after the loadable headers. The expected value
    # lives in the low 32 bits of PT_GNU_STACK's physical address.
    if struct.unpack_from('<II6Q', library, 64 + 56)[:7] != (1, 5, 0, 0, 0, 0x5a70, 0x5a70):
        raise ValueError('Unexpected RMS executable segment')
    if struct.unpack_from('<I', library, 64 + 7 * 56)[0] != 0x6474E551:
        raise ValueError('Unexpected RMS stack header')
    return 64 + 7 * 56 + 24, zlib.crc32(library[0x2a0:0x5a70])


def expected_config(package, config, certificate):
    if len(certificate) < 32 or not certificate.startswith(b'\x30'):
        raise ValueError('Expected a DER-encoded RSA signer certificate')

    def file_rule(match):
        name = match[1]
        return b'?apk["%s", 0x%08X]' % (name, package.getinfo(name.decode('ascii')).CRC)

    def lib_rule(match):
        name = match[1]
        digest = sha256(package.read('lib/arm64-v8a/' + name.decode('ascii'))).hexdigest().upper()
        return b'?lib["%s", "%s"]' % (name, digest.encode('ascii'))

    marker = certificate[:24].hex().upper().encode('ascii')
    signature_rule = b'?sign["%s", "%s", 0x%X, 0x%08X]' % (
        SIGNATURE.encode('ascii'), marker, len(certificate), zlib.crc32(certificate))
    config, files = FILE_RULE.subn(file_rule, config)
    config, libs = LIB_RULE.subn(lib_rule, config)
    config, signatures = SIGN_RULE.subn(lambda _: signature_rule, config)
    if (files, libs, signatures) != (2, 2, 1):
        raise ValueError('Unexpected RMS integrity configuration')
    return config


def update(source, destination, certificate):
    with ZipFile(source) as package:
        library = package.read(RMS)
        config = expected_config(package, read_config(library), certificate)
        library = bytearray(write_config(library, config))
        code_offset, code_checksum = rms_code_checksum(library)
        struct.pack_into('<I', library, code_offset, code_checksum)
        offset, checksum = rms_checksum(library)
        struct.pack_into('<Q', library, offset, checksum)
        with destination.open('xb') as stream, ZipFile(stream, 'w') as rebuilt:
            for entry in package.infolist():
                if entry.filename.startswith('META-INF/') and entry.filename.upper().endswith(
                    ('.SF', '.RSA', '.DSA', '.EC', '/MANIFEST.MF')
                ):
                    continue
                content = library if entry.filename == RMS else package.read(entry)
                rebuilt.writestr(entry, content)


def verify(apk, certificate):
    with ZipFile(apk) as package:
        library = package.read(RMS)
        code_offset, code_checksum = rms_code_checksum(library)
        if struct.unpack_from('<I', library, code_offset)[0] != code_checksum:
            raise ValueError('RMS executable checksum does not match the library')
        offset, checksum = rms_checksum(library)
        if struct.unpack_from('<Q', library, offset)[0] != checksum:
            raise ValueError('RMS native self-check does not match the library')
        config = read_config(library)
        if config != expected_config(package, config, certificate):
            raise ValueError('RMS checks disagree with the signed APK contents')
        signature = package.read(SIGNATURE)
        marker = certificate[:24]
        offset = signature.find(marker)
        if offset <= 0 or signature[offset:offset + len(certificate)] != certificate:
            raise ValueError('RMS signature check cannot find the build certificate')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('action', choices=('update', 'verify'))
    parser.add_argument('apk', type=Path)
    parser.add_argument('certificate', type=Path)
    parser.add_argument('--output', type=Path)
    args = parser.parse_args()
    certificate = args.certificate.read_bytes()
    if args.action == 'update':
        if args.output is None:
            parser.error('update requires --output')
        update(args.apk, args.output, certificate)
    else:
        verify(args.apk, certificate)
