"""List town Kismet comparisons using a character's recruitment visit counter."""

import argparse
import json
from pathlib import Path
import re
from zipfile import ZipFile

from read_tlr_pak import extract, read_index
from tlr_kismet import Package


def scan(root):
    records = []
    errors = []
    shared = []
    scanned = 0
    for obb_path in sorted(root.rglob('*.obb')):
        with ZipFile(obb_path) as obb:
            for member in obb.infolist():
                if not member.filename.endswith('.pak'):
                    continue
                with obb.open(member) as pak:
                    files = read_index(pak, member.file_size)
                    for name, header_entry in files.items():
                        if not re.fullmatch(r'TLR/Content/MAP/TOWN/.+\.umap', name, re.I):
                            continue
                        data_name = name.removesuffix('.umap') + '.uexp'
                        try:
                            header = extract(pak, header_entry)
                            if b'_partyin_cnt\0' not in header or b'SeqCond_CompareInt\0' not in header:
                                continue
                            package = Package.from_bytes(header, extract(pak, files[data_name]))
                            scanned += 1
                            waits = tuple(package.awakening_waits())
                            for index, node, flag, visits, offset, ref in waits:
                                records.append(dict(pak=member.filename, map=name, node=node,
                                                    export=index, flag=flag, visits=visits, offset=offset,
                                                    constant_export=ref))
                            for index, node, ref in package.shared_wait_values(waits):
                                shared.append(dict(map=name, node=node, export=index, constant_export=ref))
                        except (KeyError, ValueError, IndexError) as exc:
                            errors.append(dict(map=name, reason=str(exc)))
    return dict(scanned=scanned, records=records, shared=shared, errors=errors)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('game_files', type=Path)
    parser.add_argument('report', type=Path)
    args = parser.parse_args()
    result = scan(args.game_files)
    args.report.write_text(json.dumps(result, indent=2), encoding='utf-8')
    print(f"Scanned {result['scanned']} candidate maps, {len(result['records'])} comparisons, "
          f"{len(result['errors'])} unreadable candidates")
