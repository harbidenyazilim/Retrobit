#!/usr/bin/env python3
"""boxart-probe.py — Retrobit kapak (box art) otomatik-esleme dizinini inceleyen/tekrar oynatan kanit araci.

Bu araç YALNIZCA okur: app/src/main/assets/boxart_index.bin (gzip'li TSV) ve
app/src/main/java/com/retrobit/app/data/*.kt kaynaklarindaki eslestirme mantiginin birebir portunu
kullanir. Gradle/cihaz/ag kullanimi yoktur.

Modlar
  index                      : dizinin yapisini (format, anahtar sayisi, sistem dagilimi) raporlar
  variants --name NAME       : CoverRepository.indexLookupVariants uretimini basar
  replay --format F --in FILE [--console C] : gercek baslik listesi uzerinde offline esleme tekrari
                                               ve KOK NEDEN siniflandirmasi

Desteklenen --format degerleri
  zipset   : bir SATIR = ".../Konsol Klasoru/roms/ic.zip" yolu (build-logs/qa-1.25.3/*.txt)
  ngclass  : TSV; 1. sutun zip dosya adi (build-logs/mibox-1256/logs/neogeo-classify.tsv)
  ngtitles : TSV; "baslik<TAB>NEOGEO" (build-logs/mibox-1256/logs/device-neogeo-titles.tsv)
  names    : her satir tek baslik/dosya gomlegi
Ciktilar makine-okur TSV + ozet. Kod referanslari CoverRepository.kt satirlariyla verilir.
"""

from __future__ import annotations

import argparse
import collections
import gzip
import os
import re
import sys

# --------------------------------------------------------------------------------------
# CoverRepository.kt portu (yalnizca salt-mantik kisimlar)
# --------------------------------------------------------------------------------------

# INDEX_REPOS — CoverRepository.kt:602-615
INDEX_REPOS = {
    "nes": "Nintendo_-_Nintendo_Entertainment_System",
    "snes": "Nintendo_-_Super_Nintendo_Entertainment_System",
    "n64": "Nintendo_-_Nintendo_64",
    "gb": "Nintendo_-_Game_Boy",
    "gbc": "Nintendo_-_Game_Boy_Color",
    "gba": "Nintendo_-_Game_Boy_Advance",
    "genesis": "Sega_-_Mega_Drive_-_Genesis",
    "sms": "Sega_-_Master_System_-_Mark_III",
    "gg": "Sega_-_Game_Gear",
    "ps1": "Sony_-_PlayStation",
    "psp": "Sony_-_PlayStation_Portable",
    "neogeo": "SNK_-_Neo_Geo",
}

# CoverRepository.kt:657-659
GLUED_SUFFIX = re.compile(r"(?:\s+|(?<=[a-z0-9]))(USA|EUR|JPN|PAL|NTSC|Rev\s*[A-Z0-9]|v\d+(?:\.\d+)?)$")

# CoverRepository.kt:649-656
ROMAN_WORD_TO_ARABIC = {"ii": "2", "iii": "3", "iv": "4", "v": "5",
                        "vi": "6", "vii": "7", "viii": "8", "ix": "9"}
ARABIC_WORD_TO_ROMAN = {"2": "II", "3": "III", "4": "IV", "5": "V",
                        "6": "VI", "7": "VII", "8": "VIII", "9": "IX"}

RE_SPLIT_LOWER_UPPER = re.compile(r"([a-z])([A-Z])")
RE_SPLIT_RUNS = re.compile(r"([A-Z]+)([A-Z][a-z])")
RE_SPLIT_LETTER_DIGIT = re.compile(r"([A-Za-z])(\d)")
RE_SPLIT_DIGIT_LETTER = re.compile(r"(\d)([A-Za-z])")
RE_WS = re.compile(r"\s+")
RE_TOKEN_SPLIT = re.compile(r"[^\w\d]+", re.UNICODE)


def split_merged_title(text: str) -> str:  # CoverRepository.kt:641-647
    t = RE_SPLIT_LOWER_UPPER.sub(r"\1 \2", text)
    t = RE_SPLIT_RUNS.sub(r"\1 \2", t)
    t = RE_SPLIT_LETTER_DIGIT.sub(r"\1 \2", t)
    t = RE_SPLIT_DIGIT_LETTER.sub(r"\1 \2", t)
    return RE_WS.sub(" ", t).strip()


def strip_decorations(raw: str) -> str:  # CoverRepository.kt:617-624
    t = re.sub(r"^\d{2,4}\s*[-.]\s+", "", raw)
    t = re.sub(r"\s*#.*$", "", t)
    t = re.sub(r"\s*\[[^\]]*]", "", t)
    t = re.sub(r"\s*\([^)]*\)", "", t)
    t = t.replace("_", " ")
    return RE_WS.sub(" ", t).strip()


def strip_subtitle(raw: str) -> str:  # CoverRepository.kt:626-633
    t = re.sub(r"\s*\([^)]*\)", "", raw)
    t = re.sub(r"\s*\[[^\]]*]", "", t)
    dash = t.find(" - ")
    colon = t.find(": ")
    slash = t.find(" _ ")
    cands = [i for i in (dash, colon, slash) if i > 2]
    cut = min(cands) if cands else None
    return t[:cut].strip() if cut is not None else t.strip()


def compact_key(text: str) -> str:  # CoverRepository.kt:635-639
    return "".join(c for c in text.lower() if ("a" <= c <= "z") or ("0" <= c <= "9"))


def normalize_roman_tokens(text: str) -> str:  # CoverRepository.kt:662-671
    spaced = split_merged_title(text)
    tokens = [t for t in re.split(r"[^0-9A-Za-z\u00C0-\u024F]+", spaced) if t]
    if not tokens:
        return ""
    out = []
    for idx, tok in enumerate(tokens):
        low = tok.lower()
        out.append(ROMAN_WORD_TO_ARABIC[low] if (idx > 0 and low in ROMAN_WORD_TO_ARABIC) else low)
    return " ".join(out)


def canonical_roman_key(text: str) -> str:  # CoverRepository.kt:673
    return compact_key(normalize_roman_tokens(text))


def trailing_digits(key: str) -> str:  # CoverRepository.kt:675-679
    i = len(key) - 1
    while i >= 0 and key[i].isdigit():
        i -= 1
    return key[i + 1:]


def fuzzy_max_distance(length: int) -> int:  # CoverRepository.kt:710-715
    if length < 6:
        return 0
    if length <= 8:
        return 1
    if length <= 17:
        return 2
    return 3


def fuzzy_acceptable(a: str, b: str, dist: int) -> bool:  # CoverRepository.kt:717-726
    max_len = max(len(a), len(b))
    if max_len < 6:
        return False
    if max_len <= 8:
        starts_close = (a[0] == b[0]) or (len(a) >= 2 and len(b) >= 2 and a[0] == b[1] and a[1] == b[0])
        return dist <= 1 and starts_close
    return dist * 100 <= max_len * 18


def dl_bounded(a: str, b: str, max_dist: int) -> int:  # CoverRepository.kt:729-761
    n, m = len(a), len(b)
    if abs(n - m) > max_dist:
        return max_dist + 1
    if a == b:
        return 0
    prev_prev = [0] * (m + 1)
    prev = list(range(m + 1))
    curr = [0] * (m + 1)
    for i in range(1, n + 1):
        curr[0] = i
        row_min = i
        ai = a[i - 1]
        for j in range(1, m + 1):
            cost = 0 if ai == b[j - 1] else 1
            best = min(prev[j] + 1, curr[j - 1] + 1, prev[j - 1] + cost)
            if i > 1 and j > 1 and ai == b[j - 2] and a[i - 2] == b[j - 1]:
                best = min(best, prev_prev[j - 2] + 1)
            curr[j] = best
            if best < row_min:
                row_min = best
        if row_min > max_dist:
            return max_dist + 1
        prev_prev, prev, curr = prev, curr, prev_prev
    return prev[m]


def index_lookup_variants(raw: str) -> list:  # CoverRepository.kt:763-818
    clean = strip_decorations(raw)
    if not clean:
        return []
    no_glued = GLUED_SUFFIX.sub("", clean).strip() or clean
    spaced = split_merged_title(no_glued)
    roman_norm = normalize_roman_tokens(no_glued)
    seeds = list(dict.fromkeys([
        clean, no_glued, spaced, roman_norm,
        strip_subtitle(clean), strip_subtitle(no_glued), strip_subtitle(spaced),
        normalize_roman_tokens(strip_subtitle(no_glued)),
    ]))
    out = []
    seen = set()

    def emit(base):
        if not base or base in seen:
            return
        seen.add(base)
        out.append(base)

    def emit_key(base):
        if not base:
            return
        emit(base)
        if base.startswith("the") and len(base) > 5:
            emit(base[3:])
        else:
            emit("the" + base)
        if base.endswith("1") and len(base) > 4 and not base[-2].isdigit():
            no_one = base[:-1]
            emit(no_one)
            if not no_one.startswith("the"):
                emit("the" + no_one)
        roman_swaps = [("2", "ii"), ("3", "iii"), ("4", "iv"), ("5", "v"), ("6", "vi"),
                       ("7", "vii"), ("8", "viii"), ("ii", "2"), ("iii", "3"), ("iv", "4"),
                       ("vi", "6"), ("vii", "7"), ("viii", "8")]
        for frm, to in roman_swaps:
            if base.endswith(frm) and len(base) > len(frm) + 2:
                swapped = base[:-len(frm)] + to
                emit(swapped)
                if swapped.startswith("the") and len(swapped) > 5:
                    emit(swapped[3:])
                else:
                    emit("the" + swapped)

    for s in seeds:
        emit_key(compact_key(s))
        if re.search(r"\band\b", s, re.IGNORECASE):
            emit_key(compact_key(re.sub(r"\s+and\s+", " ", s, flags=re.IGNORECASE)))
        if "&" in s:
            emit_key(compact_key(s.replace("&", " and ")))
        if s.lower().endswith(", the"):
            emit_key("the" + compact_key(s[:-5]))
        elif s.lower().startswith("the "):
            emit_key(compact_key(s[4:]) + "the")
    return out


def index_keys_for_console(console_id: str, file_name: str) -> list:  # CoverRepository.kt:144-155
    ext = file_name.rsplit(".", 1)[-1].lower() if "." in file_name else ""
    if console_id == "gb":
        return ["gbc", "gb"] if ext == "gbc" else ["gb", "gbc"]
    if console_id == "genesis":
        if ext == "sms":
            return ["sms", "genesis"]
        if ext == "gg":
            return ["gg", "sms", "genesis"]
        return ["genesis", "sms", "gg"]
    return [console_id]


# --------------------------------------------------------------------------------------
# Dizin yukleme — CoverRepository.kt:82-142
# --------------------------------------------------------------------------------------

class SystemIndex:
    __slots__ = ("repo", "exact", "base", "fuzzy")

    def __init__(self, repo):
        self.repo = repo
        self.exact = {}
        self.base = {}
        self.fuzzy = collections.defaultdict(dict)


def load_index(path: str):
    raw = gzip.open(path, "rb").read().decode("utf-8")
    lines = raw.split("\n")
    parsed = 0
    idx = {}
    for line in lines:
        if not line.strip():
            continue
        t1 = line.find("\t")
        if t1 <= 0:
            continue
        t2 = line.find("\t", t1 + 1)
        if t2 <= t1 + 1:
            continue
        sys_id = line[:t1]
        gal = "Named_Boxarts" if line[t1 + 1] == "B" else "Named_Titles"
        stem = line[t2 + 1:]
        parsed += 1
        si = idx.setdefault(sys_id, SystemIndex(INDEX_REPOS.get(sys_id, "?")))
        entry = (gal, stem)
        clean = strip_decorations(stem)
        full_key = compact_key(clean)
        roman_key = canonical_roman_key(clean)
        if full_key and full_key not in si.exact:
            si.exact[full_key] = entry
        if roman_key and roman_key != full_key and roman_key not in si.exact:
            si.exact[roman_key] = entry
        if len(roman_key) >= 5:
            si.fuzzy[trailing_digits(roman_key)].setdefault(roman_key, entry)
        base_key = compact_key(strip_decorations(strip_subtitle(stem)))
        base_roman = canonical_roman_key(strip_decorations(strip_subtitle(stem)))
        if base_key and base_key != full_key and base_key not in si.base:
            si.base[base_key] = entry
            if base_roman and base_roman != base_key and base_roman not in si.base:
                si.base[base_roman] = entry
            if len(base_roman) >= 6:
                si.fuzzy[trailing_digits(base_roman)].setdefault(base_roman, entry)
    return idx, len(lines), parsed


# --------------------------------------------------------------------------------------
# KNOWN_TITLES haritasi — NeoGeoZipConverter.kt:535-776
# --------------------------------------------------------------------------------------

def load_known_titles(kt_path: str) -> dict:
    if not os.path.isfile(kt_path):
        return {}
    src = open(kt_path, encoding="utf-8").read()
    start = src.find("private val KNOWN_TITLES")
    if start < 0:
        return {}
    end = src.find("\n    )", start)
    block = src[start:end if end > 0 else start + 40000]
    return dict(re.findall(r'"([^"]+)"\s+to\s+"([^"]*)"', block))


def display_title(file_name: str, known: dict) -> str:  # NeoGeoZipConverter.kt:520-533
    stem = re.split(r"[\\/]", file_name)[-1]
    stem = stem[: stem.rfind(".")] if "." in stem else stem
    key = stem.lower()
    if key in known:
        return known[key]
    t = stem.replace("_", " ").replace("-", " ")
    t = RE_WS.sub(" ", t).strip()
    words = [w[:1].upper() + w[1:] for w in t.split(" ")]
    out = " ".join(words)
    return out if out.strip() else stem



ABBREV_ALIASES = [
    (r"(?i)^kof", "the king of fighters "),
    (r"(?i)kof", "king of fighters"),
    (r"(?i)svc", "snk vs capcom"),
    (r"(?i)^aof", "art of fighting "),
    (r"(?i)aof", "art of fighting"),
    (r"(?i)^ff", "fatal fury "),
    (r"(?i)^ss", "samurai shodown "),
    (r"(?i)^ms", "metal slug "),
    (r"(?i)^pb", "puzzle bobble "),
    (r"(?i)^wh", "world heroes "),
    (r"(?i)^bt", "baseball stars"),
]


def make_alias_expander(known):
    def expand(names):
        out = []
        for n in names:
            low = n.lower().strip()
            if low in known:
                out.append(known[low])
            for rx, rep in ABBREV_ALIASES:
                if re.search(rx, low):
                    out.append(re.sub(rx, rep, low))
        return [o for o in out if o.strip()]
    return expand


def token_prefixes(names):
    out = []
    for n in names:
        toks = [t for t in split_merged_title(strip_decorations(n)).split(" ")
                if t.strip("(),.[]!#$&~'")]
        for k in range(len(toks) - 1, 1, -1):
            out.append(" ".join(toks[:k]))
    return out


def dash_split(names):
    out = []
    for n in names:
        for sep in (" - ", ": ", " _ ", " + ", " and "):
            if sep in n:
                left, right = n.split(sep, 1)
                out.append(left.strip())
                out.append(right.strip())
    return out


# --------------------------------------------------------------------------------------
# Esleme (lookupInIndex) + kok neden siniflandirmasi
# --------------------------------------------------------------------------------------

def lookup(idx, sys_keys, raw_names, allow_prefix=False):
    """CoverRepository.kt:157-226 — (pass, sysKey, key, entry) veya None."""
    variants = []
    seen = set()
    for raw in raw_names:
        for v in index_lookup_variants(raw):
            if v not in seen:
                seen.add(v)
                variants.append(v)
    if not variants:
        return None, variants
    for sys_key in sys_keys:  # Pass 1 / 2
        si = idx.get(sys_key)
        if si is None:
            continue
        for v in variants:
            if v in si.exact:
                return ("pass1-exact", sys_key, v, si.exact[v]), variants
        for v in variants:
            if len(v) >= 3 and v in si.base:
                return ("pass2-subtitle", sys_key, v, si.base[v]), variants
    fq = []  # Pass 3
    for raw in raw_names:
        k = canonical_roman_key(strip_decorations(raw))
        if len(k) >= 6 and k not in fq:
            fq.append(k)
    for sys_key in sys_keys:
        si = idx.get(sys_key)
        if si is None or not fq:
            continue
        best = None
        for q in fq:
            bucket = si.fuzzy.get(trailing_digits(q))
            if not bucket:
                continue
            md = fuzzy_max_distance(len(q))
            if md <= 0:
                continue
            for cand in bucket:
                ld = abs(len(cand) - len(q))
                if ld > md:
                    continue
                d = dl_bounded(q, cand, md)
                if 1 <= d <= md and fuzzy_acceptable(q, cand, d):
                    if best is None or d < best[0]:
                        best = (d, cand, si.exact.get(cand) or si.base.get(cand))
        if best:
            return ("pass3-fuzzy", sys_key, best[1], best[2]), variants
    if allow_prefix:  # Pass 4
        hq = []
        for raw in raw_names:
            k = canonical_roman_key(strip_decorations(raw))
            if len(k) >= 8 and k not in hq:
                hq.append(k)
        for sys_key in sys_keys:
            si = idx.get(sys_key)
            if si is None:
                continue
            for q in hq:
                bucket = si.fuzzy.get(trailing_digits(q)) or {}
                hits = sorted((k for k in bucket if k.startswith(q)), key=len)
                if hits:
                    return ("pass4-prefix", sys_key, hits[0],
                            si.exact.get(hits[0]) or si.base.get(hits[0])), variants
    return None, variants


DISC_RE = re.compile(r"^(slus|slpm|scus|scps|sces|sce[ab]|npj[hpuj]|ulus|ules|ule[ts]|pcth)[-_ ]?\d", re.I)
HACK_RE = re.compile(r"(?i)(plus|ultra|magic|unique|extra|hero|bootleg|oroshi|edit|special|xtreme|super\s*plus|s[1234]$|\d{2,4}$)")
PD_RE = re.compile(r"(?i)\((pd|homebrew|hacked|unl)\)|\bpd\b|homebrew|by .{0,30}\(pd\)")
NO_SPACE_CONCAT = re.compile(r"^[a-z]+\d*[a-z]+\d*[a-z]+$")


def classify(idx, console, sys_keys, raw_names, variants):
    """Miss kok nedeni: ilk esen etiket doner."""
    present = [k for k in sys_keys if k in idx]
    if not present:
        return "sys-absent", ""
    if not variants:
        return "blank-or-all-decorated", ""
    # ayni anahtar baska sistemde var mi?
    for v in variants:
        for k, si in idx.items():
            if k in sys_keys:
                continue
            if v in si.exact or v in si.base:
                return "key-other-system", k + ":" + (si.exact.get(v) or si.base.get(v))[1]
    # baslangic-makale / bolge/parentez farki: tam anahtar degil ama "the" dusurulunce/eklenince var mi
    for v in variants:
        alt = v[3:] if v.startswith("the") else "the" + v
        for k in present:
            if alt in idx[k].exact or alt in idx[k].base:
                return "article-mismatch", k + ":" + (idx[k].exact.get(alt) or idx[k].base.get(alt))[1]
    # token-on-kesim: isim ikinci baslik/bos kelimeyle sisirilmis
    for raw in raw_names:
        clean = strip_decorations(raw)
        toks = [t for t in re.split(r"[^0-9A-Za-z\u00C0-\u024F]+", split_merged_title(clean)) if t]
        for n in range(len(toks) - 1, 1, -1):
            pref = canonical_roman_key(" ".join(toks[:n]))
            if len(pref) < 3:
                continue
            for k in present:
                if pref in idx[k].exact or pref in idx[k].base:
                    return "multi-title-concatenated", k + ":" + (idx[k].exact.get(pref) or idx[k].base.get(pref))[1]
    # kisaltilmis/girintili kuyruk: indeks anahtari sorguyu prefix olarak iceriyor (pass4 kapaliyse)
    for k in present:
        si = idx[k]
        for q in {canonical_roman_key(strip_decorations(r)) for r in raw_names}:
            if len(q) < 6:
                continue
            bucket = si.fuzzy.get(trailing_digits(q)) or {}
            pref = [c for c in bucket if c.startswith(q) or q.startswith(c)]
            if pref:
                return "truncation-or-extension", k + ":" + sorted(pref, key=len)[0]
    # yakin-esleme butcesini asan sahne isimleri
    for k in present:
        si = idx[k]
        for q in {canonical_roman_key(strip_decorations(r)) for r in raw_names}:
            if len(q) < 5:
                continue
            bucket = si.fuzzy.get(trailing_digits(q)) or {}
            for cand in bucket:
                if abs(len(cand) - len(q)) > 3:
                    continue
                d = dl_bounded(q, cand, 3)
                if d <= 3:
                    return "near-miss-beyond-budget", k + ":%d:%s" % (d, cand)
    joined = " ".join(raw_names).lower()
    stem = raw_names[0].lower() if raw_names else ""
    if DISC_RE.match(stem) or re.search(r"(?i)\bdisc\b|\bdis[ck]\b|track|\.cue|\.bin\b|\.pbp", joined):
        return "disc-cue-stem", ""
    if PD_RE.search(joined):
        return "homebrew-pd", ""
    if any(NO_SPACE_CONCAT.match(s) or HACK_RE.search(s) for s in raw_names):
        return "scene-stem-or-hack", ""
    if any(len(canonical_roman_key(strip_decorations(s))) < 6 for s in raw_names):
        return "short-abbrev-key", ""
    return "no-similar-key", ""


# --------------------------------------------------------------------------------------
# Dataset okuyuculari
# --------------------------------------------------------------------------------------

DIR_TO_CONSOLE = [
    (re.compile(r'snes|sfc|super\s*famicom|super\s*nintendo', re.I), 'snes'),
    (re.compile(r'(?<![a-z])nes(?![a-z])|famicom|nintendo\s*entertainment', re.I), 'nes'),
    (re.compile(r'n64|nintendo\s*64', re.I), 'n64'),
    (re.compile(r'gbc|game\s*boy\s*color', re.I), 'gbc'),
    (re.compile(r'gba|game\s*boy\s*advance', re.I), 'gba'),
    (re.compile(r'game\s*gear|(?<![a-z])gg(?![a-z])', re.I), 'gg'),
    (re.compile(r'master\s*system|(?<![a-z])sms(?![a-z])', re.I), 'sms'),
    (re.compile(r'mega\s*drive|genesis|(?<![a-z])md(?![a-z])', re.I), 'genesis'),
    (re.compile(r'game\s*boy', re.I), 'gb'),
    (re.compile(r'playstation\s*portable|(?<![a-z])psp(?![a-z])', re.I), 'psp'),
    (re.compile(r'neo\s*geo', re.I), 'neogeo'),
    (re.compile(r'(?<![a-z])ps(?![a-z])?1|playstation', re.I), 'ps1'),
    (re.compile(r'arcade|mame|fbneo', re.I), 'arcade'),
    (re.compile(r'atari', re.I), 'atari2600'),
    (re.compile(r'(?<![a-z])nds(?![a-z])', re.I), 'nds'),
]


def console_from_path(path: str) -> str:
    parts = [p for p in re.split(r"[\\/]", path) if p]
    for p in reversed(parts[:-1]):
        for rx, cid in DIR_TO_CONSOLE:
            if rx.search(p):
                return cid
    return "unknown"


def read_records(fmt, path, default_console):
    recs = []
    with open(path, encoding="utf-8", errors="replace") as fh:
        for line in fh:
            line = line.rstrip("\n").rstrip("\r")
            if not line.strip():
                continue
            if fmt == "zipset":
                if not line.lower().endswith(".zip") or line.startswith("Archive:"):
                    continue
                file_name = re.split(r"[\\/]", line)[-1]
                recs.append((console_from_path(line), file_name, None))
            elif fmt == "ngclass":
                if line.startswith("file\t"):
                    continue
                file_name = line.split("\t")[0]
                if not file_name:
                    continue
                recs.append(("neogeo", file_name + (".zip" if "." not in file_name else ""), None))
            elif fmt == "ngtitles":
                cols = line.split("\t")
                title = cols[0].strip()
                if not title or title.startswith("A bas"):
                    continue
                cid = (cols[1].strip().lower() if len(cols) > 1 and cols[1].strip() else "neogeo")
                recs.append((cid, None, title))
            else:
                recs.append((default_console or "nes", None, line.strip()))
    return recs


# --------------------------------------------------------------------------------------
# Modlar
# --------------------------------------------------------------------------------------

def cmd_index(args):
    idx, total_lines, parsed = load_index(args.index)
    raw = open(args.index, "rb").read()
    infl = gzip.decompress(raw)
    name = "?"
    if len(raw) > 10 and raw[3] & 0x08:
        nul = raw.find(bytes([0]), 10)
        if nul > 10:
            name = raw[10:nul].decode("latin-1")
    print("asset           :", args.index)
    print("ham bayt        :", len(raw), "  magic:", raw[:2].hex(), "(1f8b = gzip)")
    print("gzip FNAME      :", name, " ISIZE(son 4 bayt):", raw[-4:].hex())
    print("acyk bayt       :", len(infl), "UTF-8")
    print("toplam satir    :", total_lines, "  gecerli kayit:", parsed)
    print("format          : <sysId>\\t<B|T>\\t<No-Intro dosya gomlegi>   (gzip + UTF-8, baslik satiri YOK)")
    print("                  B -> Named_Boxarts, T -> Named_Titles   [CoverRepository.kt:97]")
    print()
    print("%-10s %8s %8s %8s %8s %8s" % ("sysId", "satir", "exact", "base", "fuzzy", "repo"))
    per_sys = collections.Counter()
    with gzip.open(args.index, "rt", encoding="utf-8") as fh:
        for line in fh:
            per_sys[line.split("\t", 1)[0]] += 1
    for sys_id in sorted(per_sys, key=lambda s: -per_sys[s]):
        si = idx[sys_id]
        print("%-10s %8d %8d %8d %8d %s" % (sys_id, per_sys[sys_id], len(si.exact),
                                            len(si.base), sum(len(v) for v in si.fuzzy.values()),
                                            si.repo))
    print("toplam exact anahtar:", sum(len(s.exact) for s in idx.values()))
    print("toplam base anahtar :", sum(len(s.base) for s in idx.values()))
    missing = [c for c in ("arcade", "atari2600", "nds", "sg", "32x", "saturn") if c not in idx]
    print("indeks OLMAYAN konsollar (orn.):", ", ".join(missing))


def cmd_variants(args):
    idx, _, _ = load_index(args.index)
    known = load_known_titles(args.ng)
    raw = [args.name]
    if args.console == "neogeo":
        raw.append(display_title(args.name, known))
    v = index_lookup_variants(args.name)
    print("variants (%d):" % len(v))
    for x in v:
        marks = []
        for sys_id in (index_keys_for_console(args.console, args.name + ".bin")):
            si = idx.get(sys_id)
            if not si:
                continue
            if x in si.exact:
                marks.append("%s:EXACT=%s" % (sys_id, si.exact[x][1]))
            if x in si.base:
                marks.append("%s:BASE=%s" % (sys_id, si.base[x][1]))
        print("  %-40s %s" % (x, " | ".join(marks)))
    hit, _ = lookup(idx, index_keys_for_console(args.console, args.name + ".bin"), raw)
    print("lookup ->", hit)


def cmd_replay(args):
    idx, _, _ = load_index(args.index)
    known = load_known_titles(args.ng)
    recs = read_records(args.format, args.infile, args.console)
    out_rows = []
    pass_counter = collections.Counter()
    cause_counter = collections.Counter()
    cause_examples = collections.defaultdict(list)
    by_sys = collections.defaultdict(lambda: [0, 0, 0])
    sim_counter = collections.Counter()
    alias_expand = make_alias_expander(known)
    for console, file_name, title in recs:
        fname = re.split(r"[\\/]", file_name)[-1] if file_name else (title or "")
        ext = fname.rsplit(".", 1)[-1].lower() if "." in fname else "bin"
        sys_keys = index_keys_for_console(console, fname if file_name else fname + "." + ext)
        names = []
        if file_name:
            names.append(fname[: fname.rfind(".")] if "." in fname else fname)
        if title:
            names.append(title)
        if console == "neogeo":
            for n in list(names):
                dt = display_title(n + ".zip", known)
                if dt.strip():
                    names.append(dt)
        names = list(dict.fromkeys(n for n in names if n.strip()))
        if console == "all":
            sys_keys = list(idx.keys())
        hit, variants = lookup(idx, sys_keys, names, allow_prefix=False)
        flips = {}
        if hit is None and args.simulate:
            for fix in args.simulate.split(","):
                fix = fix.strip()
                if not fix:
                    continue
                probe = names
                if fix == "alias":
                    probe = names + alias_expand(names)
                elif fix == "droptail":
                    probe = names + token_prefixes(names)
                elif fix == "splitdash":
                    probe = names + dash_split(names)
                elif fix == "indexpair":
                    probe = names
                elif fix == "prefixpass":
                    probe = names
                extra, _ = lookup(idx, sys_keys, probe,
                                  allow_prefix=(fix in ("prefixpass", "droptail")))
                if extra:
                    flips[fix] = extra
        by_sys[console][0] += 1
        if hit:
            pass_counter[hit[0]] += 1
            pass_counter[hit[0] + "@" + console] += 1
            by_sys[console][1] += 1
            out_rows.append((console, " | ".join(names), "HIT", hit[0], hit[1], hit[3][1], "", ""))
        else:
            for k, v in flips.items():
                sim_counter[k + "@" + console] += 1
                sim_counter[k] += 1
            cause, detail = classify(idx, console, sys_keys, names, variants)
            cause_counter[cause] += 1
            cause_counter[cause + "@" + console] += 1
            if len(cause_examples[cause]) < args.examples:
                cause_examples[cause].append(" | ".join(names))
            by_sys[console][2] += 1
            out_rows.append((console, " | ".join(names), "MISS", "", "", "", cause, detail))
    if args.simulate:
        print("-- SIMULASYON: her tek bantis bugun MISS olan kacinin ustesinden gelir")
        for k in sorted(set(x for x in sim_counter if "@" not in x)):
            print("   %-12s +%-5d" % (k, sim_counter[k]))
            for c in sorted(set(y.split("@")[1] for y in sim_counter
                                if "@" in y and y.split("@")[0] == k),
                            key=lambda z: -sim_counter[k + "@" + z]):
                print("        %-10s +%d" % (c, sim_counter[k + "@" + c]))
        print()
    total = len(recs)
    hits = sum(pass_counter[p] for p in ("pass1-exact", "pass2-subtitle", "pass3-fuzzy", "pass4-prefix"))
    print("=== REPLAY  format=%s  kayit=%d  (%s)" % (args.format, total, args.infile))
    print("HIT %d  (%.1f%%)   MISS %d  (%.1f%%)" % (
        hits, 100.0 * hits / total if total else 0, total - hits,
        100.0 * (total - hits) / total if total else 0))
    print()
    print("-- pass dagilimi")
    for p in ("pass1-exact", "pass2-subtitle", "pass3-fuzzy", "pass4-prefix"):
        print("   %-16s %5d" % (p, pass_counter[p]))
    print()
    print("-- konsol bazinda")
    print("   %-10s %6s %6s %6s %7s" % ("console", "kayit", "hit", "miss", "oran"))
    for c in sorted(by_sys, key=lambda k: -by_sys[k][0]):
        n, h, m = by_sys[c]
        print("   %-10s %6d %6d %6d %6.1f%%" % (c, n, h, m, 100.0 * h / n if n else 0))
    print()
    print("-- KOK NEDEN (yalnizca miss)")
    for cause, n in cause_counter.most_common():
        if "@" in cause:
            continue
        print("   %-28s %5d" % (cause, n))
        for ex in cause_examples[cause]:
            print("        ornek: %s" % ex)
    print()
    print("-- kok neden x konsol (en buyuk 30)")
    for cause, n in cause_counter.most_common():
        if "@" not in cause:
            continue
        print("   %-46s %5d" % (cause, n))
    if args.out:
        d = os.path.dirname(os.path.abspath(args.out))
        if d:
            os.makedirs(d, exist_ok=True)
        with open(args.out, "w", encoding="utf-8", newline="") as fh:
            fh.write("console\tquery\tsys\tpass\tstem\tcause\tdetail\n")
            for r in out_rows:
                fh.write("\t".join(r) + "\n")
        print("detay TSV ->", args.out)


def main():
    try:
        sys.stdout.reconfigure(encoding="utf-8", errors="replace")
    except Exception:
        pass
    here = os.path.dirname(os.path.abspath(__file__))
    repo = os.path.dirname(here)
    ap = argparse.ArgumentParser(description="Retrobit boxart index probe/replay")
    ap.add_argument("mode", choices=["index", "variants", "replay", "candidates"])
    ap.add_argument("--index", default=os.path.join(
        repo, "app", "src", "main", "assets", "boxart_index.bin"))
    ap.add_argument("--ng", default=os.path.join(
        repo, "app", "src", "main", "java", "com", "retrobit", "app", "data", "NeoGeoZipConverter.kt"))
    ap.add_argument("--format", default="names",
                    choices=["zipset", "ngclass", "ngtitles", "names"])
    ap.add_argument("--in", dest="infile")
    ap.add_argument("--console", default=None)
    ap.add_argument("--name", default=None)
    ap.add_argument("--examples", type=int, default=3)
    ap.add_argument("--out", default=None)
    ap.add_argument("--simulate", default=None,
                    help="virgulle: prefixpass,droptail,alias,dash_split")
    args = ap.parse_args()
    if args.mode == "candidates":
        cmd_candidates(args)
    elif args.mode == "index":
        cmd_index(args)
    elif args.mode == "variants":
        cmd_variants(args)
    else:
        if not args.infile:
            ap.error("replay icin --in gerekli")
        cmd_replay(args)

# --------------------------------------------------------------------------------------
# ag adayı URL formülü — CoverRepository.kt:434-456 (libretroCandidates) + :482-504
# --------------------------------------------------------------------------------------

REGION_CODES = [("U", "USA"), ("E", "Europe"), ("J", "Japan"), ("W", "World"), ("K", "Korea"),
                ("F", "France"), ("G", "Germany"), ("I", "Italy"), ("S", "Spain"),
                ("N", "Netherlands"), ("P", "Brazil"), ("B", "Scandinavia"), ("H", "Portugal"),
                ("L", "Latin"), ("A", "Australia"), ("C", "China"), ("R", "Russia"), ("As", "Asia")]
REGION_TOKENS = set(("usa us u e j w k f g i s n p b h l a c r as ue uj je we eu europe japan world "
                     "australia brazil canada france germany spain italy netherlands scandinavia "
                     "portugal korea china russia asia united kingdom england taiwan en fr de es it "
                     "nl sv da no fi ja pt ru pl tr zh ko hu cs he el th id ro uk").split())
GALLERIES = ["Named_Boxarts", "Named_Titles", "Named_Snaps"]
REGION_TAGS = ["USA", "Europe", "World", "Japan", "USA, Europe", "Japan, USA", "USA, Europe, Australia"]
GB_SYSTEMS = {"Nintendo_-_Game_Boy", "Nintendo_-_Game_Boy_Color"}
GAME_BOY_SUFFIXES = ["", " (SGB Enhanced)", " (GB Compatible)", " (SGB Enhanced) (GB Compatible)"]
LANGUAGE_SUFFIXES = ["", " (En,Fr,De,Es,It)", " (En,Fr,De)", " (En,Fr,De,Es)"]
ARABIC_TO_ROMAN_LOCAL = {"2": "II", "3": "III", "4": "IV", "5": "V", "6": "VI",
                         "7": "VII", "8": "VIII", "9": "IX"}


def swap_roman_arabic_title(text):
    toks = [t for t in text.split(" ") if t.strip()]
    if len(toks) < 2:
        return text
    changed = False
    out = []
    for idx, tok in enumerate(toks):
        if idx == 0:
            out.append(tok)
            continue
        low = tok.lower()
        if low in ROMAN_WORD_TO_ARABIC:
            out.append(ROMAN_WORD_TO_ARABIC[low]); changed = True
        elif low in ARABIC_TO_ROMAN_LOCAL:
            out.append(ARABIC_TO_ROMAN_LOCAL[low]); changed = True
        else:
            out.append(tok)
    return " ".join(out) if changed else text


def keep_known_parentheticals(name):
    def rep(m):
        inner = m.group(0)[1:-1]
        toks = [t.strip().lower() for t in re.split(r"[,/+\s]+", inner) if t.strip()]
        return m.group(0) if toks and all(t in REGION_TOKENS for t in toks) else ""
    return RE_WS.sub(" ", re.sub(r"\s*\([^)]*\)", rep, name)).strip()


def expand_regions_local(name):
    for code, full in REGION_CODES:
        name = name.replace("(%s)" % code, "(%s)" % full)
    return name


def thumbnail_names(raw):
    base = raw.strip()
    if not base:
        return []
    ns = re.sub(r"^\d{2,4}\s+-\s+", "", base)
    nm = re.sub(r"\s*#.*$", "", ns)
    nt = re.sub(r"\s*\[[^\]]*]", "", nm)
    cleaned = RE_WS.sub(" ", nt).strip()
    expanded = expand_regions_local(cleaned)
    regions_only = keep_known_parentheticals(expanded)
    bare = RE_WS.sub(" ", re.sub(r"\s*\([^)]*\)", "", expanded)).strip()
    spaced_bare = split_merged_title(bare)
    roman_swapped = swap_roman_arabic_title(spaced_bare)
    names = [base, cleaned, expanded, regions_only, bare, spaced_bare, roman_swapped]
    names += [n.replace(" - ", " ") for n in list(names)]
    names += [re.sub(r"\s+and\s+", " & ", n, flags=re.I) for n in (regions_only, bare, spaced_bare)]
    names += [n.replace(" & ", " _ ") for n in list(names)]
    out = []
    for n in names:
        if n.strip() and n not in out:
            out.append(n)
    return out


def libretro_candidate_count(system, name):
    names = thumbnail_names(name)
    urls = []
    for i, cand in enumerate(names):
        gall = GALLERIES if i < 2 else GALLERIES[:1]
        urls += ["%s/%s/%s.png" % (system, g, cand) for g in gall]
    if names and "(" not in names[-1]:
        suffixes = GAME_BOY_SUFFIXES if system in GB_SYSTEMS else LANGUAGE_SUFFIXES
        for tag in REGION_TAGS:
            for sfx in suffixes:
                urls.append("Named_Boxarts/%s (%s)%s.png" % (names[-1], tag, sfx))
    return len(names), len(urls)


def cmd_candidates(args):
    print("%-46s %6s %7s" % ("ROM adi", "isim", "HEAD"))
    for line in open(args.infile, encoding="utf-8"):
        n = line.strip()
        if not n:
            continue
        cnt, urls = libretro_candidate_count("Sega_-_Mega_Drive_-_Genesis", n)
        print("%-46s %6d %7d" % (n[:46], cnt, urls))

if __name__ == "__main__":
    sys.exit(main())
