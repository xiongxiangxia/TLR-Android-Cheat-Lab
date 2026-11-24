"""Replace the embedded RMS menu module with the compiled preview."""

import argparse
import json
from pathlib import Path
import struct
from zipfile import ZipFile
import zlib


RMS_LIBRARY = 'lib/arm64-v8a/libRMS.so'
RMS_OFFSET = 0x6EC95 - 0x2000
RMS_SIZE = 0x7CF2
ATTACH = '    invoke-static {v5}, Ltlr/preview/ProficiencyPreview;->attach(Landroid/widget/LinearLayout;)V'
HP_ATTACH = '    invoke-static {v5, v2, v7}, Lcom/fiveplay/mod/RMS/internal/ModMenuRMS;->attachTlrPreview(Landroid/widget/LinearLayout;Landroid/app/Activity;Ljava/lang/Object;)V'
ASSIGN = '    iput-object v5, v7, Lcom/fiveplay/mod/RMS/internal/ModMenuRMS;->generalModMenu:Landroid/view/View;'


def hook_smali(path, external_helper=False):
    source = path.read_text(encoding='utf-8')
    attach = HP_ATTACH if external_helper else ATTACH
    if attach in source:
        return
    if source.count(ASSIGN) != 1:
        raise ValueError('Unexpected RMS menu construction')
    hook = '\n'.join((
        '    :try_start_proficiency', attach, '    :try_end_proficiency',
        '    .catch Ljava/lang/LinkageError; {:try_start_proficiency .. :try_end_proficiency} :catch_proficiency',
        '    goto :after_proficiency', '    :catch_proficiency',
        '    move-exception v9', '    :after_proficiency', '', ASSIGN,
    ))
    source = source.replace(ASSIGN, hook)
    if external_helper:
        source += Path(__file__).with_name('preview_bridge.smali').read_text(encoding='utf-8')
    path.write_text(source, encoding='utf-8')


def unpack_module(library):
    length, crc = struct.unpack_from('>II', library, RMS_OFFSET)
    payload = bytearray(library[RMS_OFFSET + 8:RMS_OFFSET + RMS_SIZE])
    if zlib.crc32(payload) != crc:
        raise ValueError('RMS menu CRC mismatch')
    payload[0], payload[3] = payload[3], payload[0]
    payload[1], payload[5] = payload[5], payload[1]
    module = zlib.decompress(payload)
    if len(module) != length or not module.startswith(b'dex\n'):
        raise ValueError('Invalid RMS menu module')
    return module


def replace_module(library, dex):
    unpack_module(library)
    payload = bytearray(zlib.compress(dex, 9))
    if len(payload) > RMS_SIZE - 8:
        from zopfli.zlib import compress
        payload = bytearray(compress(dex, numiterations=15))
    if len(payload) > RMS_SIZE - 8:
        raise ValueError('Rebuilt RMS menu exceeds its existing capacity')
    payload[0], payload[3] = payload[3], payload[0]
    payload[1], payload[5] = payload[5], payload[1]
    payload.extend(bytes(RMS_SIZE - 8 - len(payload)))
    block = struct.pack('>II', len(dex), zlib.crc32(payload)) + payload
    patched = library[:RMS_OFFSET] + block + library[RMS_OFFSET + RMS_SIZE:]
    if unpack_module(patched) != dex:
        raise ValueError('RMS module round trip failed')
    return patched


def build(source, destination, menu, helper=None, enemy_hp=False, awakening_delta=None,
          encounter_selector=False):
    if awakening_delta:
        awakening = json.loads(zlib.decompress(awakening_delta.read_bytes()))
    with ZipFile(source) as original, destination.open('xb') as stream, ZipFile(stream, 'w') as rebuilt:
        for entry in original.infolist():
            name = entry.filename
            if name.startswith('META-INF/') and name.upper().endswith(
                ('.SF', '.RSA', '.DSA', '.EC', '/MANIFEST.MF')
            ):
                continue
            content = original.read(name)
            if name == RMS_LIBRARY:
                content = replace_module(content, menu.read_bytes())
            if enemy_hp and name == 'lib/arm64-v8a/libUE4.so':
                from patch_enemy_hp import patch
                content = patch(content)
            if encounter_selector and name == 'lib/arm64-v8a/libUE4.so':
                from patch_encounter import patch
                content = patch(content)
            if awakening_delta and name == 'AndroidManifest.xml':
                old, new = awakening['original_sha1'], awakening['modified_sha1']
                for codec in ('ascii', 'utf-16-le'):
                    raw = old.encode(codec)
                    if content.count(raw) == 1:
                        content = content.replace(raw, new.encode(codec))
                        break
                else:
                    raise ValueError('Could not find the expected patch2 OBB digest in the manifest')
            rebuilt.writestr(entry, content)
        if helper:
            if 'classes2.dex' in original.namelist():
                raise ValueError('APK already contains classes2.dex')
            rebuilt.writestr('classes2.dex', helper.read_bytes(), compress_type=8)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    actions = parser.add_subparsers(dest='action', required=True)
    extract = actions.add_parser('extract-menu')
    extract.add_argument('apk', type=Path)
    extract.add_argument('destination', type=Path)
    hook = actions.add_parser('hook-smali')
    hook.add_argument('path', type=Path)
    hook.add_argument('--external-helper', action='store_true')
    pack = actions.add_parser('build')
    for key in ('source', 'destination', 'menu'):
        pack.add_argument(key, type=Path)
    pack.add_argument('--helper', type=Path)
    pack.add_argument('--enemy-hp', action='store_true')
    pack.add_argument('--encounter-selector', action='store_true')
    pack.add_argument('--awakening-delta', type=Path)
    args = parser.parse_args()
    if args.action == 'extract-menu':
        with ZipFile(args.apk) as package:
            args.destination.write_bytes(unpack_module(package.read(RMS_LIBRARY)))
    elif args.action == 'hook-smali':
        hook_smali(args.path, args.external_helper)
    else:
        build(args.source, args.destination, args.menu, args.helper, args.enemy_hp,
              args.awakening_delta, args.encounter_selector)
