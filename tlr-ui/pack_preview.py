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
MENU_LAYOUT = ASSIGN + '''

    new-instance v5, Landroid/view/WindowManager$LayoutParams;

    const/4 v10, -0x2

    const/4 v11, -0x2'''
LARGE_MENU_LAYOUT = ASSIGN + '''

    new-instance v5, Landroid/view/WindowManager$LayoutParams;

    iget v10, v0, Landroid/util/DisplayMetrics;->widthPixels:I
    mul-int/lit8 v10, v10, 0x15
    div-int/lit8 v10, v10, 0x19

    iget v11, v0, Landroid/util/DisplayMetrics;->heightPixels:I
    mul-int/lit8 v11, v11, 0x31
    div-int/lit8 v11, v11, 0x32'''
LEGACY_LANGUAGE = 'sget-object v6, Lcom/fiveplay/mod/RMS/internal/ModMenuRMS$Language;->Russian:'
RESTORED_MENU = '\n    :cond_b9\n    new-instance v1, Ljava/util/ArrayList;'
ENGLISH_RESTORED_MENU = '''
    :cond_b9
    invoke-static {}, Lcom/fiveplay/mod/RMS/internal/ModMenuRMS;->setTlrEnglish()V

    new-instance v1, Ljava/util/ArrayList;'''
CLOSE_BUTTON_CHILD = '    invoke-virtual {v3, v5}, Landroid/widget/LinearLayout;->addView(Landroid/view/View;)V\n\n'
SHOW_MENU = '    invoke-virtual {p1, v1}, Landroid/view/View;->setVisibility(I)V\n\n    goto :goto_db'
PREPARE_MENU = '''    invoke-virtual {p1}, Landroid/view/View;->getTag()Ljava/lang/Object;
    move-result-object p2
    instance-of v2, p2, Ljava/lang/Runnable;
    if-eqz v2, :tlr_show_menu
    check-cast p2, Ljava/lang/Runnable;
    invoke-interface {p2}, Ljava/lang/Runnable;->run()V
    :tlr_show_menu
'''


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
    if external_helper:
        if any(source.count(marker) != 1 for marker in (MENU_LAYOUT, LEGACY_LANGUAGE, RESTORED_MENU)):
            raise ValueError('Unexpected RMS layout or language setting')
        source = source.replace(MENU_LAYOUT, LARGE_MENU_LAYOUT)
        source = source.replace(LEGACY_LANGUAGE, LEGACY_LANGUAGE.replace('Russian', 'English'))
        source = source.replace(RESTORED_MENU, ENGLISH_RESTORED_MENU)
        # Genesis still owns the Hide button and its language callback.
        genesis_path = path.with_name('GenesisRMS.smali')
        genesis = genesis_path.read_text(encoding='utf-8')
        if genesis.count(CLOSE_BUTTON_CHILD) != 1:
            raise ValueError('Unexpected RMS Close button construction')
        genesis_path.write_text(genesis.replace(CLOSE_BUTTON_CHILD, ''), encoding='utf-8')
        touch_path = path.with_name('ModMenuRMS$1.smali')
        touch = touch_path.read_text(encoding='utf-8')
        if touch.count(SHOW_MENU) != 1:
            raise ValueError('Unexpected RMS menu opening path')
        touch_path.write_text(touch.replace(SHOW_MENU, PREPARE_MENU + SHOW_MENU), encoding='utf-8')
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


def improve_high_damage(library):
    from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN

    address = 0x3DE0
    resume = 0x3E0C
    original = bytes.fromhex(
        'e4060094 08c0e7d2 0000621e 0201679e 01d0641e 0008621e '
        '0008611e 0190621e 0028611e 0800791e 137d131b'
    )
    if library[address:resume] != original:
        raise ValueError('Unexpected RMS High damage multiplier')
    assembler = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
    # The existing checks before this block require the toggle and an enemy target.
    # Keep zero/negative results and already higher damage unchanged.
    adjusted = bytes(assembler.asm(f'''
        cmp w19, #0
        b.le {resume:#x}
        movz w8, #0x4240
        movk w8, #0xf, lsl #16
        cmp w19, w8
        csel w19, w19, w8, ge
        b {resume:#x}
    ''', addr=address)[0])
    nop = bytes.fromhex('1f2003d5')
    patched = adjusted + nop * ((len(original) - len(adjusted)) // len(nop))
    if len(patched) != len(original):
        raise ValueError('High damage code exceeds its existing block')
    return library[:address] + patched + library[resume:]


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
                if encounter_selector:
                    content = improve_high_damage(content)
            if enemy_hp and name == 'lib/arm64-v8a/libUE4.so':
                from patch_enemy_hp import patch
                content = patch(content)
            if encounter_selector and name == 'lib/arm64-v8a/libUE4.so':
                from patch_encounter import patch
                content = patch(content)
                from patch_speed_settings import patch as patch_speed
                content = patch_speed(content)
                if enemy_hp:
                    from patch_enemy_attack import patch as patch_attack
                    content = patch_attack(content)
                    from patch_graphics_options import patch as patch_graphics
                    content = patch_graphics(content)
                    from patch_teleport import patch as patch_teleport
                    content = patch_teleport(content)
                    from patch_title_reset import patch as patch_title_reset
                    content = patch_title_reset(content)
                    from patch_game_speed import patch as patch_game_speed
                    content = patch_game_speed(content)
                    from patch_combat_effects import patch as patch_combat_effects
                    content = patch_combat_effects(content)
                    from patch_inventory import patch as patch_inventory
                    content = patch_inventory(content)
                    from patch_training_emergency import patch as patch_training_emergency
                    content = patch_training_emergency(content)
                    from patch_training_selection import patch as patch_training_selection
                    content = patch_training_selection(content)
                    from patch_party_presets import patch as patch_party
                    content = patch_party(content)
                    from patch_party_talk import patch as patch_party_talk
                    content = patch_party_talk(content)
                    from patch_quick_save import patch as patch_quick_save
                    content = patch_quick_save(content)
                    from patch_quick_load import patch as patch_quick_load
                    content = patch_quick_load(content)
                    from keystone import Ks, KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN
                    assembler = Ks(KS_ARCH_ARM64, KS_MODE_LITTLE_ENDIAN)
                    for site, destination in ((0x5B7E7D4, 0x5B7E83C),
                                              (0x5B7EA40, 0x5B7EAA8),
                                              (0x5B7ED78, 0x5B7EDE0)):
                        if content[site:site + 4] != bytes.fromhex('605e40f9'):
                            raise ValueError('Unexpected startup logo instruction')
                        content[site:site + 4] = bytes(assembler.asm(
                            f'b {destination:#x}', addr=site)[0])
                    # Logo input is normally consulted only when this flag is set.
                    # Allow the native skip route even when touch input has not set it.
                    for site in (0x5B7E7BC, 0x5B7EA28, 0x5B7ED60):
                        if content[site:site + 4] != bytes.fromhex('81040054'):
                            raise ValueError('Unexpected startup logo input gate')
                        content[site:site + 4] = bytes.fromhex('1f2003d5')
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
            rebuilt.writestr('assets/tlr_encounters.tsv',
                             Path(__file__).with_name('encounters.tsv').read_bytes(), compress_type=8)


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
