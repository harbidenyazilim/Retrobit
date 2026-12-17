"""Rebuild the gzip TSV index from local libretro-thumbnails checkouts (filenames only).

python tools/build-boxart-index.py --repos X:/thumbnails --out build-logs/boxart_index.bin
python tools/build-boxart-index.py --from-index app/src/main/assets/boxart_index.bin --out build-logs/boxart_index.bin
"""
import argparse
import gzip
from pathlib import Path
import re

SOURCE = Path(__file__).resolve().parents[1] / 'app/src/main/java/com/retrobit/app/data/CoverRepository.kt'


def load_repos():
    block = SOURCE.read_text(encoding='utf-8').split('private val INDEX_REPOS = mapOf(', 1)[1].split(')', 1)[0]
    repos = dict(re.findall(r'"([^"]+)" to "([^"]+)"', block))
    if not repos:
        raise ValueError('No system mapping found')
    return repos


def from_repos(root, repos):
    for system, repo in repos.items():
        found = False
        for gallery, directory in [('B', 'Named_Boxarts'), ('T', 'Named_Titles')]:
            files = (root / repo / directory).glob('*.png')
            for path in sorted(files, key=lambda p: p.name):
                found = True
                yield system, gallery, path.stem
        if not found:
            raise ValueError(f'Missing or empty thumbnail repository {repo}')


def from_index(path):
    with gzip.open(path, 'rt', encoding='utf-8') as stream:
        for line in stream:
            yield line.rstrip('\r\n').split('\t')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument('--repos', type=Path)
    group.add_argument('--from-index', type=Path)
    parser.add_argument('--out', type=Path, required=True)
    args = parser.parse_args()
    repos = load_repos()
    rows = from_repos(args.repos, repos) if args.repos else from_index(args.from_index)
    lines = []
    for system, gallery, stem in rows:
        if system not in repos or gallery not in ('B', 'T') or not stem or any(c in stem for c in '\t\r\n/\\'):
            raise ValueError(f'Invalid index entry for {system}')
        lines.append(f'{system}\t{gallery}\t{stem}\n')
    if not lines:
        raise ValueError('Empty index')
    # Ordering determines tie breaks. Retain it when repacking an existing index.
    with args.out.open('xb') as raw:
        with gzip.GzipFile(filename='', mode='wb', fileobj=raw, mtime=0) as out:
            out.write(''.join(lines).encode('utf-8'))
    print(f'{len(lines)} records written to {args.out}')


if __name__ == '__main__':
    main()
