"""Prepare the pinned bsnes-mercury libretro sources for Android."""
import hashlib
from pathlib import Path
import re
import subprocess
import sys
import tempfile

root = Path(sys.argv[1])
with tempfile.TemporaryDirectory() as directory:
    subprocess.run([sys.executable, str(Path(__file__).with_name("assemble-snes-spc700.py")),
                    directory], check=True, stdout=subprocess.DEVNULL)
    image = (Path(directory) / "spc700-boot-rom.bin").read_bytes()
if hashlib.sha256(image).hexdigest() != "69ef17c3f4ff6f44ca3d86a344360e785fb1eb0ff0f51305e46c70d594a7fb65":
    raise SystemExit("Unexpected SPC700 boot image")


def replace(relative, pattern, replacement):
    path = root / relative
    text = path.read_text(encoding="utf-8")
    if replacement in text:
        return
    updated, count = re.subn(pattern, lambda _: replacement, text, flags=re.S)
    if count != 1:
        raise SystemExit(f"Unexpected upstream source: {relative}")
    path.write_text(updated, encoding="utf-8", newline="\n")


rows = [", ".join(f"0x{value:02x}" for value in image[start:start + 8])
        for start in range(0, len(image), 8)]
replace("target-libretro/libretro.cpp", r"const uint8 iplrom\[64\] = \{.*?\};",
        "// SPC700 replacement: GPL-3.0-or-later, Copyright (c) 2026 StackBlender LLC.\n"
        "const uint8 iplrom[64] = {\n  " + ",\n  ".join(rows) + "\n};")
replace("sfc/chip/dsp1/dsp1emu.cpp", r"const uint16 Dsp1::DataRom\[1024\] = \{.*?\};",
        "const uint16 Dsp1::DataRom[1024] = {}; // Retrobit excludes the DSP1 ROM.")
replace("sfc/cartridge/markup.cpp",
        r'if \(node\["name"\]\.data == "dsp1\.program\.rom" \|\| node\["name"\]\.data == "dsp1b\.program\.rom"\) \{.*?\n        \}',
        'if (node["name"].data == "dsp1.program.rom" || node["name"].data == "dsp1b.program.rom") {\n'
        '          parse_markup_necdsp(root); // DSP1 requires cartridge-supplied firmware.\n'
        '          return;\n        }')
