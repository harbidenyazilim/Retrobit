"""Bundle only the .cht path index for supported systems, never cheat contents."""
import json
from pathlib import Path
import subprocess
import zipfile

API = "https://api.github.com/repos/libretro/libretro-database/git/trees/"
SYSTEMS = {
    "Nintendo - Nintendo Entertainment System", "Nintendo - Super Nintendo Entertainment System",
    "Nintendo - Game Boy", "Nintendo - Game Boy Color", "Nintendo - Game Boy Advance",
    "Nintendo - Nintendo 64", "Sega - Mega Drive - Genesis", "Sega - Master System - Mark III",
    "Sega - Game Gear", "Sega - SG-1000", "Sony - PlayStation", "Sony - PlayStation Portable",
    "SNK - Neo Geo", "FBNeo - Arcade Games", "MAME",
}


def tree(ref):
    raw = subprocess.check_output(["curl", "-fsSL", "--retry", "2", API + ref])
    data = json.loads(raw)
    if data.get("truncated"):
        raise ValueError("Incomplete Git tree")
    return data["tree"]


if __name__ == "__main__":
    root = next(entry["sha"] for entry in tree("master") if entry["path"] == "cht")
    paths = {system: [] for system in sorted(SYSTEMS)}
    for entry in tree(root + "?recursive=1"):
        system, _, path = entry["path"].partition("/")
        if system in paths and path.lower().endswith(".cht") and entry["type"] == "blob":
            paths[system].append(path)
    count = sum(map(len, paths.values()))
    if count < 1000:
        raise ValueError("Unexpectedly small cheat index")
    dest = Path(__file__).resolve().parents[1] / "app/src/main/assets/cheat_paths.zip"
    with zipfile.ZipFile(dest, "w") as archive:
        archive.comment = f"libretro/libretro-database cht tree {root}".encode()
        for system, names in paths.items():
            archive.writestr(zipfile.ZipInfo(system), "\n".join(names), compress_type=zipfile.ZIP_DEFLATED)
    print(f"{count} names, {dest.stat().st_size} bytes")
