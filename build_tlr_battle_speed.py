"""Build an unsigned TLR APK with speed, drops, automatic QTE and party equipment."""

import argparse
import hashlib
from pathlib import Path
import zipfile


LIBRARY = "lib/arm64-v8a/libUE4.so"
KNOWN_LIBRARY_SHA256 = "1dc21aab02391670888421ef2be89cd6207b650f21887e4dbdb44e94934f8ef8"
PATCHES = (
    (0x55C5614, "00198052", "00328052"),  # Battle turbo: 200% -> 400%.
    (0x57FB368, "0110201e", "0110231e"),  # Field dash: 2.0 -> 6.0.
    (0x55C97A0, "2303961a", "e303192a"),  # Normal drop 1.
    (0x55C97D8, "2303961a", "e303192a"),  # Normal drop 2.
    (0x55C980C, "23039b1a", "e303192a"),  # Rare drop 1.
    (0x55C9840, "2303961a", "e303192a"),  # Rare drop 2.
    (0x55C9908, "2301931a", "e303092a"),  # Optional drop 1 after eligibility check.
    (0x55C997C, "2301951a", "e303092a"),  # Optional drop 2 after eligibility check.
    # Automatic QTE enters the no-button random roll. Use its existing success branch.
    (0x5BBFEF0, "aa000054", "05000014"),
    # Enter the existing all-member equipment option path, including its guest check.
    (0x5B2A0CC, "e9000034", "1f2003d5"),
)


def build(source, destination):
    with zipfile.ZipFile(source) as original:
        library = original.read(LIBRARY)
        if hashlib.sha256(library).hexdigest() != KNOWN_LIBRARY_SHA256:
            raise ValueError("Unsupported libUE4.so build")
        patched = bytearray(library)
        for offset, before, after in PATCHES:
            expected, replacement = bytes.fromhex(before), bytes.fromhex(after)
            end = offset + len(expected)
            if len(expected) != len(replacement) or library[offset:end] != expected:
                raise ValueError(f"Instruction differs from expected input at {offset:#x}")
            patched[offset:end] = replacement
        with destination.open("xb") as stream, zipfile.ZipFile(stream, "w") as rebuilt:
            for entry in original.infolist():
                name = entry.filename
                if name.startswith("META-INF/") and name.upper().endswith(
                    (".SF", ".RSA", ".DSA", ".EC", "/MANIFEST.MF")
                ):
                    continue
                rebuilt.writestr(entry, patched if name == LIBRARY else original.read(entry))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path)
    parser.add_argument("destination", type=Path)
    args = parser.parse_args()
    build(args.source, args.destination)
