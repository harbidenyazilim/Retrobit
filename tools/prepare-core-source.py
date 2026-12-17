import hashlib
from pathlib import Path
import sys


# Hashes cover LF-normalized files from the pinned revisions and tested cleanups.
MGBA_FILES = (
    (
        'src/gb/gb.c',
        'dc8e4c9d664ae29016978a84e79250af7fb46b22ecb1445ac43db1ad0f2c18ae',
        '6126a2cb949ef0f6ac2461a3518babbd2917068f1061008c9d164da2acf96284',
        ((31, 19), (791, 1)),
    ),
    (
        'src/gb/video.c',
        'b5171c9b90441c9bb2b555ca2df95c32687cfe7dc7f4c5f20b186c5621fd72f1',
        '724629e59a720f2135a642493c6cdb52c3328c94d0645507ca6ca44a29f1ce3b',
        ((42, 240), (334, 1), (340, 5)),
    ),
)


FCEUMM_FILES = (
    (
        'src/boards/6_8_12_17_561_562.c',
        'e0e4df6a5f87b38876dec08ad23b0f04c93bafa9a6d3331afcb4ee55f04ecac6',
        'cdb468598765a3384e9c315a22465ea1cb33971df6868c9a44299feb08170145',
        ((231, 11), (408, 1)),
    ),
)

CORE_FILES = {'fceumm': FCEUMM_FILES, 'mgba': MGBA_FILES}


def prepare(core, root):
    pending = []
    for relative, original, cleaned, ranges in CORE_FILES[core]:
        path = root / relative
        raw = path.read_bytes()
        data = raw.replace(b'\r\n', b'\n')
        digest = hashlib.sha256(data).hexdigest()
        if digest == cleaned:
            continue
        if digest != original:
            raise SystemExit(f'Unexpected {core} input: {relative} ({digest})')
        lines = data.splitlines(keepends=True)
        for start, count in reversed(ranges):
            del lines[start - 1:start - 1 + count]
        result = b''.join(lines)
        if hashlib.sha256(result).hexdigest() != cleaned:
            raise SystemExit(f'Unexpected {core} cleanup output: {relative}')
        if b'\r\n' in raw:
            result = result.replace(b'\n', b'\r\n')
        pending.append((path, result))
    for path, result in pending:
        path.write_bytes(result)


if __name__ == '__main__':
    if len(sys.argv) != 3 or sys.argv[1] not in CORE_FILES:
        raise SystemExit('Usage: prepare-core-source.py fceumm|mgba SOURCE_DIRECTORY')
    prepare(sys.argv[1], Path(sys.argv[2]))
