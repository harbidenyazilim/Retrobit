"""Build the tag fallback for library entries imported before the feed included tags."""
import argparse
import json
from pathlib import Path

CONSOLES = {
    "NES": "nes", "SNES": "snes", "N64": "n64", "GB": "gb", "GBC": "gb",
    "GBA": "gba", "MegaDrive": "genesis", "MasterSystem": "genesis",
    "GameGear": "genesis", "SG1000": "genesis", "PS1": "ps1", "PSP": "psp", "NeoGeo": "neogeo",
}


def build(public):
    def load(name):
        return json.loads((public / name).read_text(encoding="utf-8"))

    audited = load("audit_tags.json")
    result = {}
    for name in ("games.json", "community_games.json"):
        for game in load(name)["games"]:
            console = CONSOLES.get(game["platform"])
            if console is None:
                continue
            tags = list(dict.fromkeys((game.get("tags") or []) + audited.get(game["id"], [])))
            key = console + "/" + game["filename"].split("/")[-1]
            if key in result and result[key] != tags:
                result[key] = []  # ambiguous filename: do not infer tags
            else:
                result[key] = tags
    return {key: tags for key, tags in result.items() if tags}


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("public", type=Path, help="rom-catalog/public directory")
    tags = build(parser.parse_args().public)
    if not tags:
        raise ValueError("No audited games found")
    dest = Path(__file__).resolve().parents[1] / "app/src/main/assets/catalog_tags.json"
    lines = [json.dumps(key, ensure_ascii=False) + ": " + json.dumps(value)
             for key, value in sorted(tags.items())]
    dest.write_text("{\n" + ",\n".join(lines) + "\n}\n", encoding="utf-8", newline="\n")
    print(f"{len(tags)} tagged filenames")
