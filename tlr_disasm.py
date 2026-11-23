import argparse
import bisect
import io
import pathlib
import struct
import sys
import zipfile

from capstone import Cs, CS_ARCH_ARM64, CS_MODE_ARM
from elftools.elf.elffile import ELFFile

parser = argparse.ArgumentParser(description='Inspect symbols in the local TLR APK.')
parser.add_argument('apk', type=pathlib.Path)
parser.add_argument('addresses', nargs='+', type=lambda value: int(value, 16))
parser.add_argument('--refs', action='store_true')
args = parser.parse_args()
with zipfile.ZipFile(args.apk) as apk:
    data = apk.read('lib/arm64-v8a/libUE4.so')
elf = ELFFile(io.BytesIO(data))
symbols = {s['st_value']: s for s in elf.get_section_by_name('.dynsym').iter_symbols()
           if s['st_value'] and s['st_info']['type'] == 'STT_FUNC'}
addresses = sorted(symbols)
targets = set(args.addresses)
decoder = Cs(CS_ARCH_ARM64, CS_MODE_ARM)

def show(address, length):
    offset = next(elf.address_offsets(address, length))
    for ins in decoder.disasm(data[offset:offset + length], address):
        target = (symbols.get(int(ins.op_str[1:], 16))
                  if ins.mnemonic in ('b', 'bl') and ins.op_str.startswith('#0x') else None)
        print(f'{ins.address:x} {ins.bytes.hex()} {ins.mnemonic:6} {ins.op_str:36} {target.name if target else ""}')

if args.refs:
    section = elf.get_section_by_name('.text')
    for index, (word,) in enumerate(struct.iter_unpack('<I', section.data())):
        if word & 0x7c000000 != 0x14000000:
            continue
        address = section['sh_addr'] + index * 4
        target = address + (((word & 0x3ffffff) ^ 0x2000000) - 0x2000000) * 4
        if target in targets:
            caller = symbols[addresses[bisect.bisect_right(addresses, address) - 1]]
            print(f'\n{address:x} {caller.name} -> {symbols[target].name}')
            show(address - 16, 48)
else:
    for address in sorted(targets):
        symbol = symbols[address]
        print(f'\n{symbol.name}')
        show(address, symbol['st_size'])
