#!/usr/bin/env python3
"""Build the Retrobit store graphics with Windows Edge and the Python standard library.

Run with --dry-run to check the local artwork and temporary HTML/SVG without Edge.
The manifest contains 35 listing screenshots and five brand graphics.
"""

from __future__ import annotations

import argparse
from dataclasses import dataclass
from html import escape
from pathlib import Path
import re
import shutil
import struct
import subprocess
import sys
from tempfile import NamedTemporaryFile, TemporaryDirectory
import xml.etree.ElementTree as ET


WORKSPACE = Path(__file__).resolve().parents[2]
SOURCE = WORKSPACE / "Retrobit/tools/_tmp_store_src"
ARTWORK = WORKSPACE / "Retrobit ARTWORK/artwork"
PLAY = Path("google-play")
PRESS = Path("press-kit")
EDGE_EXE = r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe"
SLOGAN = "EVERY ERA. ONE UNIVERSE."
PNG_HEADER = b"\x89PNG\r\n\x1a\n\x00\x00\x00\x0dIHDR"
SVG_NS = "http://www.w3.org/2000/svg"

TV_CAPTURES = (
    "en_tv_pro_01_psp", "en_tv_pro_02_gba", "en_tv_pro_04_n64", "en_tv_pro_05_ps1",
    "en_tv_pro_06_snes", "en_tv_pro_07_neogeo", "en_tv_pro_08_sega", "en_tv_pro_09_nes",
    "en_tv_pro_palettes", "en_tv_phonepad", "en_tv_controllers", "tr_tv_pro_09_psp",
    "tr_tv_phonepad", "tr_tv_palettes_pro", "tr_tv_palettes_unlocked",
)
PHONE_CAPTURES = (
    "en_phone_pro_01", "en_phone_pro_02", "en_phone_pro_03", "en_phone_pro_04",
    "en_phone_palettes", "en_phone_phonepad", "en_phone_gamepad_tab",
)
PROPS = {
    "hero": "hero_bg_16x9",
    "gamepad": "prop_gamepad_3d",
    "cartridge": "prop_cartridge_3d",
    "crt": "prop_crt_tv_3d",
}


@dataclass(frozen=True)
class Asset:
    path: Path
    size: tuple[int, int] | None = None

    @property
    def uri(self) -> str:
        return self.path.resolve().as_uri()


ASSETS = {
    "brand-icon": Asset(ARTWORK / "retrobit-app-icon-original.png"),
    "brand-banner": Asset(ARTWORK / "Retrobit_banner.jpeg"),
    **{key: Asset(SOURCE / "props" / f"{stem}.jpg") for key, stem in PROPS.items()},
    **{stem: Asset(SOURCE / "mumu" / f"{stem}.png", (1920, 1080)) for stem in TV_CAPTURES},
    **{stem: Asset(SOURCE / "mumu" / f"{stem}.png", (1080, 1920)) for stem in PHONE_CAPTURES},
}


@dataclass(frozen=True)
class Copy:
    filename: str
    headline: tuple[str, ...]
    description: str
    cards: tuple[str, ...]


@dataclass(frozen=True)
class Scene:
    accent: str
    phone: str
    tv_en: str
    tv_tr: str
    prop: str | None


EN = (
    Copy("01_universe", ("EVERY ERA.", "ONE UNIVERSE."),
         "9 classic consoles unified in one clean library", ("9 CLASSIC CONSOLES",)),
    Copy("02_living_room", ("BUILT FOR", "LIVING ROOMS"),
         "Full Android TV & gamepad navigation out of the box", ("ANDROID TV", "GAMEPAD READY")),
    Copy("03_phonepad", ("PHONE = TV", "GAMEPAD"),
         "Turn any phone into a Wi-Fi QR or Bluetooth controller", ("WI-FI QR", "BLUETOOTH")),
    Copy("04_worlds", ("5 WORLDS", "PER CONSOLE"),
         "Curated pixel backdrops, OLED themes & 10 palettes", ("10 PALETTES",)),
    Copy("05_play_your_way", ("PLAY YOUR", "WAY"),
         "4-player couch co-op, Touch Studio & CRT/LCD shaders", ("4-PLAYER CO-OP", "CRT · LCD SHADERS")),
    Copy("06_supporter", ("ZERO ADS.", "NO SUBSCRIPTION."),
         "Free forever to play · Optional lifetime Supporter Pack", ("PAY ONCE · KEEP FOREVER",)),
)
TR = (
    Copy("01_evren", ("HER ÇAĞ.", "TEK EVREN."),
         "9 klasik konsol tek bir düzenli kütüphanede", ("9 KLASİK KONSOL",)),
    Copy("02_salon", ("SALONUN İÇİN", "TASARLANDI"),
         "Android TV ve oyun kumandasıyla kutudan çıktığı gibi gezin", ("ANDROID TV", "KUMANDA DESTEĞİ")),
    Copy("03_phonepad", ("TELEFONUN TV", "KUMANDAN"),
         "Telefonunu Wi-Fi QR kodu veya Bluetooth ile oyun kumandasına dönüştür", ("WI-FI QR", "BLUETOOTH")),
    Copy("04_dunyalar", ("HER KONSOLA", "5 DÜNYA"),
         "Piksel arka planları, OLED temalar ve 10 renk paleti", ("10 RENK PALETİ",)),
    Copy("05_oyna", ("DİLEDİĞİN", "GİBİ OYNA"),
         "4 kişilik yerel oyun, Dokunmatik Stüdyo ve CRT/LCD filtreleri", ("4 KİŞİLİK YEREL OYUN", "CRT · LCD FİLTRELERİ")),
    Copy("06_destekci", ("REKLAM YOK.", "ABONELİK YOK."),
         "Her zaman ücretsiz oyna · İsteğe bağlı ömür boyu Destekçi Paketi", ("BİR KEZ ÖDE · HEP SENİN",)),
)

SCENES = (
    Scene("cyan", "en_phone_pro_04", "en_tv_pro_05_ps1", "tr_tv_pro_09_psp", "cartridge"),
    Scene("violet", "en_phone_pro_04", "en_tv_pro_05_ps1", "tr_tv_pro_09_psp", "crt"),
    Scene("pink", "en_phone_phonepad", "en_tv_phonepad", "tr_tv_phonepad", "gamepad"),
    Scene("cyan", "en_phone_palettes", "en_tv_pro_palettes", "tr_tv_palettes_unlocked", None),
    Scene("violet", "en_phone_gamepad_tab", "en_tv_controllers", "tr_tv_palettes_unlocked", None),
    Scene("gold", "en_phone_pro_04", "en_tv_pro_06_snes", "en_tv_pro_06_snes", None),
)
COAST = "en_tv_pro_02_gba"


@dataclass(frozen=True)
class Graphic:
    destination: Path
    width: int
    height: int
    kind: str
    lang: str = "en"
    slide: int | None = None
    transparent: bool = False

    @property
    def artboard(self) -> tuple[int, int]:
        if self.kind == "tablet":
            return 1200, 1920
        return self.width, self.height


def manifest() -> list[Graphic]:
    graphics = [
        Graphic(PLAY / "graphics/app-icon-512.png", 512, 512, "app-icon"),
        Graphic(PLAY / "graphics/feature-graphic-1024x500.png", 1024, 500, "feature"),
        Graphic(PLAY / "graphics/tv-banner-1280x720.png", 1280, 720, "banner"),
        Graphic(PRESS / "retrobit-logo-transparent.png", 1600, 500, "press-logo", transparent=True),
        Graphic(PRESS / "retrobit-icon-transparent.png", 1024, 1024, "press-icon", transparent=True),
    ]
    for kind, width, height in (("phone", 1080, 1920), ("tv", 1920, 1080)):
        for lang, captions in (("en", EN), ("tr", TR)):
            for slide, copy in enumerate(captions):
                destination = PLAY / "screenshots" / f"{kind}-{lang}" / f"{copy.filename}.png"
                graphics.append(Graphic(destination, width, height, kind, lang, slide))
    for group, width, height in (("tablet-7", 1200, 1920), ("tablet-10", 1600, 2560),
                                 ("desktop", 1920, 1080)):
        slides = (0, 2, 3) if group == "desktop" else (0, 1, 2, 3)
        kind = "desktop" if group == "desktop" else "tablet"
        for number, slide in enumerate(slides, start=1):
            destination = PLAY / "screenshots" / group / f"{number:02}.png"
            graphics.append(Graphic(destination, width, height, kind, slide=slide))
    return graphics


def mark() -> str:
    # Same pixel geometry as the source symbol in tools/generate-brand.py.
    return f'''<svg class="mark" xmlns="{SVG_NS}" viewBox="24 24 60 60" aria-hidden="true">
  <path fill="#13212E" d="M34 24H74L84 34V74L74 84H34L24 74V34Z" />
  <path fill="#36E0CD" d="M34 24H74L84 34V48H80V36L72 28H36L28 36V72L36 80H48V84H34L24 74V34Z" />
  <path fill="#FF4E9B" d="M80 56H84V74L74 84H56V80H72L80 72Z" />
  <path fill="#36E0CD" fill-rule="evenodd" d="M36 36H60V42H66V54H60V60H48V72H36Z M48 42H58V54H48Z" />
  <path fill="#F4F7FF" d="M48 60H60V66H66V72H54V66H48Z" />
  <path fill="#FF4E9B" d="M70 48H74V52H70Z" />
</svg>'''


GLYPHS = {
    "display": "M3 5H21V16H3Z M8 20H16 M12 16V20",
    "pad": "M8 8H16Q20 8 21 13L22 17Q22 20 19 19L15 16H9L5 19Q2 20 2 17L3 13Q4 8 8 8Z M6 12H12 M9 9V15 M16 12H18 M18 14H20",
    "wifi": "M2 8Q12 0 22 8 M5 12Q12 6 19 12 M8 16Q12 12 16 16 M12 20V21",
    "bluetooth": "M12 2V22L18 17L6 7 M12 2L18 7L6 17",
    "spark": "M12 2L15 9L22 12L15 15L12 22L9 15L2 12L9 9Z",
    "pixels": "M3 3H9V9H3Z M15 3H21V9H15Z M3 15H9V21H3Z M15 15H21V21H15Z",
}
SWATCHES = ("#36E0CD", "#4EA5FF", "#8B78FF", "#FF4E9B", "#FFD166", "#F4F7FF")
CONSOLES = ("NES", "SEGA", "SNES", "PS1", "N64", "GBC", "GBA", "PSP", "NEO GEO")


def glyph(name: str) -> str:
    return (f'<svg xmlns="{SVG_NS}" viewBox="0 0 24 24" aria-hidden="true">'
            f'<path d="{GLYPHS[name]}" fill="none" stroke="currentColor" stroke-width="1.6" '
            'stroke-linecap="round" stroke-linejoin="round" /></svg>')


def img(key: str, css_class: str = "", alt: str = "") -> str:
    return (f'<img class="{css_class}" src="{escape(ASSETS[key].uri, quote=True)}" '
            f'alt="{escape(alt, quote=True)}" decoding="sync" />')


def atmosphere(hero: bool = False, world: str | None = None) -> str:
    layers = img("hero", "hero-image") if hero else ""
    if world:
        layers += img(world, "ambient-world")
    return f'<div class="atmosphere" aria-hidden="true">{layers}<div class="grid"></div><div class="stars"></div></div>'


def prop(name: str | None) -> str:
    return img(name, f"prop prop-{name}") if name else ""


def wordmark() -> str:
    return '<span class="wordmark">RETRO<span>BIT</span></span>'


def signature() -> str:
    return f'<div class="signature" aria-label="Retrobit">{mark()}{wordmark()}</div>'


def lockup(css_class: str) -> str:
    return (f'<div class="lockup {css_class}">{mark()}<div class="lockup-type">'
            f'<h1>{wordmark()}</h1><p>{SLOGAN}</p></div></div>')


def device(kind: str, key: str, position: str, lang: str) -> str:
    alt = "Retrobit arayüzü" if lang == "tr" else "Retrobit interface"
    titlebar = ('<div class="titlebar" aria-hidden="true"><i></i><i></i><i></i>'
                '<span>Retrobit</span></div>') if kind == "browser" else ""
    return (f'<div class="device {kind} {position}"><div class="rim">{titlebar}'
            f'<div class="display">{img(key, "capture", alt)}</div></div></div>')


def card(label: str, css_class: str, *, icons: tuple[str, ...] = (), extra: str = "") -> str:
    return (f'<div class="glass {css_class}"><div class="glass-label">'
            f'{"".join(map(glyph, icons))}<span>{escape(label)}</span></div>{extra}</div>')


def slide_cards(slide: int, copy: Copy) -> str:
    labels = copy.cards
    if slide == 0:
        chips = "".join(f"<span>{console}</span>" for console in CONSOLES)
        return card(labels[0], "consoles-card", icons=("pixels",), extra=f'<div class="chips">{chips}</div>')
    if slide == 1:
        return card(labels[0], "tv-card", icons=("display",), extra=f'<p>{escape(labels[1])}</p>')
    if slide == 2:
        extra = f'<div class="pairing">{glyph("bluetooth")}<span>{escape(labels[1])}</span></div>'
        return card(labels[0], "pair-card", icons=("wifi",), extra=extra)
    if slide == 3:
        swatches = "".join(f'<i style="--swatch:{color}"></i>' for color in SWATCHES)
        return card(labels[0], "palette-card", icons=("pixels",), extra=f'<div class="swatches" aria-hidden="true">{swatches}</div>')
    if slide == 4:
        return (card(labels[0], "coop-card", icons=("pad",))
                + card(labels[1], "shader-card", icons=("display",)))
    return card(labels[0], "supporter-card", icons=("spark",))


def slide_content(graphic: Graphic) -> tuple[str, str, str]:
    slide = graphic.slide
    if slide is None:
        raise ValueError(f"Missing slide for {graphic.destination}")
    lang = graphic.lang
    copy = (TR if lang == "tr" else EN)[slide]
    scene = SCENES[slide]
    tv_capture = scene.tv_tr if lang == "tr" else scene.tv_en
    headline = "".join(f"<span>{escape(line)}</span>" for line in copy.headline)
    intro = f'<header class="intro"><h1>{headline}</h1><p>{escape(copy.description)}</p></header>'

    if slide == 5:
        screens = (device("television", tv_capture, "world-main", lang)
                   + device("pane", COAST, "world-side", lang))
    elif graphic.kind == "tablet":
        screens = device("tablet-frame", tv_capture, "main-device", lang)
    elif graphic.kind == "desktop":
        screens = device("browser", tv_capture, "main-device", lang)
    elif graphic.kind == "tv" or slide == 1:
        screens = device("television", tv_capture, "main-device", lang)
        if graphic.kind == "phone":
            screens += device("handset", scene.phone, "preview", lang)
    else:
        screens = device("handset", scene.phone, "main-device", lang)

    world = tv_capture if slide in (0, 1, 5) else None
    content = atmosphere(world=world) + signature() + prop(scene.prop) + screens + intro + slide_cards(slide, copy)
    return " ".join(copy.headline), f"{graphic.kind} slide slide-{slide} theme-{scene.accent}", content


def brand_content(kind: str) -> tuple[str, str, str]:
    if kind == "press-logo":
        return "Retrobit logo", kind, lockup("press-lockup")
    if kind == "press-icon":
        return "Retrobit icon", kind, mark()
    if kind == "app-icon":
        return "Retrobit app icon", kind, '<div class="icon-light"></div>' + mark()
    if kind == "banner":
        return ("Retrobit Android TV banner", kind,
                atmosphere(hero=True) + prop("crt") + prop("gamepad")
                + lockup("banner-lockup"))
    pills = '<div class="feature-pills"><span>9 CONSOLES</span><span>ANDROID TV &amp; PHONE</span><span>ZERO ADS</span></div>'
    content = (atmosphere(hero=True) + device("pane", "en_tv_pro_05_ps1", "feature-world", "en")
               + prop("gamepad") + lockup("feature-lockup") + pills)
    return "Retrobit feature graphic", kind, content


CSS = """
:root {
  --ink:#08111F; --indigo:#131B3E; --cyan:#36E0CD; --pink:#FF4E9B;
  --violet:#8B78FF; --gold:#FFD166; --paper:#F4F7FF;
  --display:'Segoe UI Black','Bahnschrift','Arial Black',sans-serif;
}
* { box-sizing:border-box; }
html, body { margin:0; width:100%; height:100%; overflow:hidden; }
body { color:var(--paper); font-family:'Segoe UI',sans-serif; }
h1, p { margin:0; }
h1, .wordmark { font-family:var(--display); font-weight:900; letter-spacing:-.02em; line-height:.96; }
img { display:block; }
.canvas { width:var(--art-w); height:var(--art-h); transform:scale(var(--scale));
  transform-origin:top left; position:relative; overflow:hidden; isolation:isolate;
  --accent:var(--cyan); --accent-rgb:54 224 205; }
.theme-pink { --accent:var(--pink); --accent-rgb:255 78 155; }
.theme-violet { --accent:var(--violet); --accent-rgb:139 120 255; }
.theme-gold { --accent:var(--gold); --accent-rgb:255 209 102; }
.atmosphere, .hero-image, .grid, .stars { position:absolute; inset:0; }
.atmosphere {
  background:radial-gradient(ellipse at 78% 34%,rgb(var(--accent-rgb) / .23),transparent 57%),
    radial-gradient(ellipse at 24% 74%,#49308285,transparent 58%),
    radial-gradient(ellipse at 90% 102%,#70154c80,transparent 50%),
    linear-gradient(138deg,var(--ink) 5%,var(--indigo) 62%,#0B1024 100%);
}
.hero-image { width:100%; height:100%; object-fit:cover; opacity:.84; }
.ambient-world { position:absolute; inset:0; width:100%; height:100%; object-fit:cover;
  opacity:.19; filter:blur(12px) saturate(1.4);
  mask-image:radial-gradient(ellipse at 76% 52%,#000 3%,transparent 67%); }
.grid { inset:58% -65% -38%; transform:perspective(540px) rotateX(59deg);
  background-image:linear-gradient(rgb(var(--accent-rgb) / .25) 1px,transparent 1px),
    linear-gradient(90deg,rgb(var(--accent-rgb) / .25) 1px,transparent 1px);
  background-size:82px 82px; mask-image:linear-gradient(transparent,#000 44%,transparent 87%); }
.stars { opacity:.57;
  background-image:radial-gradient(circle at 28% 19%,#e4f7ff 1px,transparent 1.9px),
    radial-gradient(circle at 73% 36%,var(--accent) 1.2px,transparent 2px),
    radial-gradient(circle at 55% 78%,#b5a7ff 1px,transparent 1.8px);
  background-size:177px 173px,251px 207px,233px 277px;
  mask-image:radial-gradient(ellipse at 66% 41%,#000,transparent 83%); }
.mark { display:block; width:100%; height:auto; overflow:visible; }
.wordmark { display:inline-block; white-space:nowrap; }
.wordmark span { color:var(--cyan); }
.signature { display:flex; gap:17px; align-items:center; position:absolute; z-index:4;
  font-size:35px; }
.signature .mark { width:48px; flex:none; }
.intro { position:absolute; z-index:4; }
.intro h1 { font-size:var(--headline,108px); }
.intro h1 span { display:block; }
.intro h1 span:last-child { color:var(--accent); }
.intro p { margin-top:25px; color:#DDE6FA; font-size:var(--description,40px); font-weight:600;
  line-height:1.27; text-wrap:pretty; }
.prop { position:absolute; z-index:1; object-fit:contain; aspect-ratio:1;
  mix-blend-mode:lighten; -webkit-mask-image:radial-gradient(circle,#000 56%,transparent 82%); }
.device { position:absolute; z-index:2; --rim:2px; --bezel:12px; --radius:27px; }
.rim { position:relative; padding:var(--bezel); border:var(--rim) solid transparent;
  border-radius:var(--radius); isolation:isolate;
  background:linear-gradient(147deg,#202938,#070C14 27%,#080C14 74%,#202031) padding-box,
    linear-gradient(132deg,var(--cyan),#3D517C 43%,#65437C 68%,var(--pink)) border-box;
  box-shadow:0 28px 54px #030612b8, 0 0 42px rgb(var(--accent-rgb) / .16), inset 0 0 12px #9bacd22c; }
.display { position:relative; overflow:hidden; border-radius:calc(var(--radius) - var(--bezel));
  background:#080D17; }
.capture { width:100%; height:100%; object-fit:contain; }
.television .display, .pane .display, .browser .display { aspect-ratio:16 / 9; }
.television::after { content:''; position:absolute; top:calc(100% - 1px); left:37%; width:26%; height:46px;
  clip-path:polygon(40% 0,60% 0,65% 71%,100% 87%,100% 100%,0 100%,0 87%,35% 71%);
  background:linear-gradient(#242B44,#0B1220 81%,var(--accent)); }
.television::before { content:''; position:absolute; top:calc(100% + 26px); left:22%; width:56%; height:41px;
  background:radial-gradient(ellipse,rgb(var(--accent-rgb) / .45),transparent 69%); }
.handset { --radius:66px; --bezel:12px; --rim:3px; }
.handset .display { aspect-ratio:9 / 16; }
.handset .rim::after { content:''; position:absolute; height:8px; width:8px; border-radius:50%;
  top:23px; left:calc(50% - 4px); background:#070A12; box-shadow:0 0 0 2px #4B506F; }
.handset.preview { --radius:37px; --bezel:8px; }
.handset.preview .rim::after { top:15px; height:5px; width:5px; }
.tablet-frame { --radius:44px; --bezel:22px; --rim:3px; }
.tablet-frame .display { aspect-ratio:16 / 10; }
.tablet-frame .rim::after { content:''; position:absolute; top:8px; left:50%; width:5px; height:5px;
  border-radius:50%; background:#697388; }
.pane { --bezel:8px; }
.browser { --bezel:9px; --radius:23px; }
.titlebar { height:47px; display:flex; align-items:center; gap:10px; padding:0 15px 7px;
  color:#C9D4EB; font-size:16px; font-weight:600; }
.titlebar i { width:10px; height:10px; border-radius:50%; background:var(--pink); }
.titlebar i:nth-child(2) { background:var(--gold); }
.titlebar i:nth-child(3) { background:var(--cyan); }
.titlebar span { margin-left:auto; margin-right:auto; }
.browser .display { border-radius:5px 5px 13px 13px; }
.glass { position:absolute; z-index:5; padding:23px 25px; border:1px solid rgb(var(--accent-rgb) / .55);
  border-radius:23px; background:linear-gradient(145deg,#243453eb,#101628f0 78%);
  backdrop-filter:blur(16px); box-shadow:0 18px 36px #060713c9,0 0 24px rgb(var(--accent-rgb) / .17),inset 0 1px #ffffff2e;
  font-size:26px; font-weight:800; letter-spacing:.035em; line-height:1.18; }
.glass-label, .pairing { display:flex; gap:13px; align-items:center; white-space:nowrap; }
.glass svg { width:29px; height:29px; flex:none; color:var(--accent); filter:drop-shadow(0 0 7px rgb(var(--accent-rgb) / .5)); }
.glass p, .pairing { font-weight:700; font-size:.78em; color:#DCE5FB; }
.glass p { margin:11px 0 0 42px; }
.pairing { margin-top:13px; padding-top:13px; border-top:1px solid #bbc9f03d; }
.pairing svg { width:25px; height:25px; margin-inline:2px; color:#A89BFF; }
.chips { display:grid; grid-template-columns:repeat(3,minmax(0,1fr)); gap:8px; margin-top:16px; }
.chips span { background:#b4d7fa18; border:1px solid #c0ddff29; border-radius:8px; text-align:center;
  padding:7px 4px; font-size:16px; white-space:nowrap; }
.swatches { display:flex; gap:10px; margin-top:17px; }
.swatches i { display:block; width:28px; height:28px; border-radius:8px; background:var(--swatch);
  box-shadow:0 0 12px color-mix(in srgb,var(--swatch) 45%,transparent),inset 0 0 0 1px #ffffff80; }
.supporter-card { background:linear-gradient(140deg,#4D366D,#21142F 71%); color:#FFF0CE; }

.phone .signature, .tablet .signature { top:96px; left:83px; }
.phone .intro, .tablet .intro { top:207px; left:83px; width:920px; }
.phone .intro p, .tablet .intro p { max-width:810px; }
.phone .main-device { top:652px; left:217px; width:555px; transform:rotate(-3deg); }
.phone .prop { top:1370px; left:8px; width:430px; }
.phone .consoles-card { top:1137px; right:55px; }
.phone.slide-1 .main-device { top:716px; left:82px; width:870px; transform:rotate(-4deg); }
.phone .preview { top:1090px; left:667px; width:260px; transform:rotate(7deg); z-index:3; }
.phone.slide-1 .prop { top:1380px; left:17px; width:410px; }
.phone .tv-card { top:1305px; left:101px; }
.phone.slide-2 .main-device { top:660px; left:240px; transform:rotate(3deg); }
.phone.slide-2 .prop { top:1372px; left:631px; width:422px; }
.phone .pair-card { top:1027px; left:66px; }
.phone.slide-3 .main-device { left:290px; top:637px; transform:rotate(3deg); }
.phone .palette-card { top:1190px; left:76px; }
.phone.slide-4 .main-device { top:654px; left:259px; }
.phone .coop-card { top:1000px; right:61px; }
.phone .shader-card { top:1320px; left:60px; }
.phone.slide-5 { --headline:92px; }
.phone .world-main { top:679px; left:105px; width:863px; transform:rotate(-4deg); }
.phone .world-side { top:1130px; left:203px; width:765px; transform:rotate(4deg); z-index:3; }
.phone .supporter-card { top:1552px; left:108px; }
.phone.slide-5 .ambient-world { opacity:.3; }

.tablet .intro { width:1030px; --headline:114px; }
.tablet .main-device { top:701px; left:96px; width:1008px; transform:rotate(-3deg); }
.tablet.slide-2 .main-device, .tablet.slide-3 .main-device { transform:rotate(2deg); }
.tablet .prop { top:1150px; left:2px; width:576px; }
.tablet .consoles-card, .tablet .tv-card, .tablet .pair-card, .tablet .palette-card { top:1240px; right:75px; }
.tablet.slide-2 .prop { top:1150px; left:601px; }
.tablet.slide-2 .pair-card { right:auto; left:101px; }
.tablet.slide-1 .tv-card { top:1220px; }

.tv .signature, .desktop .signature { top:72px; left:84px; }
.tv .intro, .desktop .intro { top:282px; left:84px; width:553px; --headline:76px; --description:33px; }
.tv .intro p, .desktop .intro p { max-width:480px; }
.tv.slide-2 .intro, .desktop.slide-2 .intro, [lang="tr"] .tv.slide-1 .intro,
[lang="tr"] .tv.slide-3 .intro { --headline:70px; }
.tv.slide-5 .intro { --headline:64px; }
.tv .main-device, .desktop .main-device { top:165px; left:645px; width:1160px; }
.tv.slide-0 .main-device, .desktop.slide-0 .main-device { transform:rotate(-2deg); }
.tv.slide-1 .main-device { top:190px; }
.tv.slide-3 .main-device, .desktop.slide-3 .main-device { top:166px; transform:rotate(1.5deg); }
.tv .prop, .desktop .prop { top:632px; left:46px; width:374px; }
.tv .consoles-card, .desktop .consoles-card { top:682px; right:85px; }
.tv .tv-card { top:761px; right:86px; }
.tv .pair-card, .desktop .pair-card { top:732px; right:86px; }
.tv .palette-card, .desktop .palette-card { top:745px; right:94px; }
.tv .coop-card { top:688px; right:86px; }
.tv .shader-card { top:794px; right:230px; }
.tv .world-main { top:140px; left:702px; width:1097px; transform:rotate(-3deg); }
.tv .world-side { top:618px; left:1150px; width:632px; transform:rotate(4deg); z-index:3; }
.tv .supporter-card { top:801px; left:703px; }

.lockup { position:absolute; display:flex; align-items:center; gap:35px; z-index:4; }
.lockup .mark { flex:none; }
.lockup h1 { font-size:var(--brand-size); }
.lockup p { margin-top:17px; white-space:nowrap; font-size:var(--slogan-size); font-weight:800; letter-spacing:.1em; }
.app-icon { background:radial-gradient(ellipse at 27% 24%,#173D50,transparent 51%),
  radial-gradient(ellipse at 78% 83%,#3D1C55,transparent 57%),linear-gradient(146deg,#0C1726,var(--ink) 65%); }
.icon-light { position:absolute; inset:0; background:
  radial-gradient(ellipse at 31% 34%,#36e0cd4d,transparent 44%),
  radial-gradient(ellipse at 70% 70%,#ff4e9b43,transparent 45%); }
.app-icon .mark { position:absolute; top:73px; left:73px; width:366px;
  filter:drop-shadow(-12px -9px 20px #36e0cd59) drop-shadow(12px 15px 23px #ff4e9b55); }
.feature .atmosphere { background:linear-gradient(115deg,#08111F,#131B3E); }
.feature .atmosphere::after, .banner .atmosphere::after { content:''; position:absolute; inset:0;
  background:linear-gradient(90deg,#08111ff5 0%,#08111fcc 39%,#08111f2b 73%,#08111f17); }
.feature-lockup { top:91px; left:57px; flex-direction:column; align-items:flex-start; gap:23px;
  --brand-size:95px; --slogan-size:22px; }
.feature-lockup .mark { width:78px; }
.feature-lockup p { margin-top:12px; }
.feature-world { top:105px; left:568px; width:412px; transform:rotate(-8deg); --radius:19px; }
.feature .prop-gamepad { top:207px; left:710px; width:286px; z-index:3; }
.feature-pills { position:absolute; top:361px; left:58px; display:flex; gap:9px; z-index:4; }
.feature-pills span { padding:9px 11px; border:1px solid #36e0cd65; border-radius:50px;
  color:#E6FFFC; background:#13283cda; font-size:13px; font-weight:800; letter-spacing:.05em; }
.banner .ambient-world { opacity:.84; filter:saturate(1.15); mask-image:linear-gradient(90deg,transparent 25%,#000 73%); }
.banner-lockup { left:92px; top:170px; flex-direction:column; align-items:flex-start; gap:24px;
  --brand-size:140px; --slogan-size:32px; }
.banner-lockup .mark { width:142px; filter:drop-shadow(0 0 22px #36e0cd55); }
.banner .prop-crt { top:220px; left:785px; width:420px; }
.banner .prop-gamepad { top:432px; left:924px; width:277px; z-index:2; }
.press-lockup { left:113px; top:103px; gap:55px; --brand-size:165px; --slogan-size:41px; }
.press-lockup .mark { width:294px; }
.press-lockup p { color:var(--cyan); }
.press-icon .mark { position:absolute; top:92px; left:92px; width:840px; }
"""


def document(graphic: Graphic) -> str:
    title, css_class, content = (brand_content(graphic.kind) if graphic.slide is None
                                 else slide_content(graphic))
    width, height = graphic.artboard
    style = f"--art-w:{width}px;--art-h:{height}px;--scale:{graphic.width / width:.10g}"
    background = "transparent" if graphic.transparent else "#08111F"
    return f'''<!DOCTYPE html>
<html lang="{graphic.lang}">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>{escape(title)}</title>
  <style>{CSS}</style>
</head>
<body style="background:{background}">
  <main class="canvas {css_class}" style="{style}" aria-label="{escape(title, quote=True)}">
    {content}
  </main>
</body>
</html>
'''


def png_size(path: Path, *, transparent: bool = False) -> tuple[int, int]:
    with path.open("rb") as stream:
        data = stream.read(29)
    if len(data) != 29 or not data.startswith(PNG_HEADER):
        raise ValueError(f"Invalid PNG header: {path}")
    width, height = struct.unpack('>II', data[16:24])
    if not width or not height:
        raise ValueError(f"Invalid PNG dimensions: {path}")
    if transparent and data[25] not in (4, 6):
        raise ValueError(f"Transparent PNG has no alpha channel: {path}")
    return width, height


def jpeg_size(path: Path) -> tuple[int, int]:
    with path.open("rb") as stream:
        if stream.read(2) == b"\xff\xd8":
            while stream.read(1) == b"\xff":
                marker = stream.read(1)
                while marker == b"\xff":
                    marker = stream.read(1)
                if marker in (b"", b"\xd9", b"\xda"):
                    break
                length = int.from_bytes(stream.read(2), "big")
                if length < 2:
                    break
                if marker[0] in (0xC0, 0xC1, 0xC2, 0xC3, 0xC5, 0xC6, 0xC7,
                                 0xC9, 0xCA, 0xCB, 0xCD, 0xCE, 0xCF):
                    frame = stream.read(5)
                    if len(frame) == 5:
                        height, width = struct.unpack(">HH", frame[1:])
                        if width and height:
                            return width, height
                    break
                stream.seek(length - 2, 1)
    raise ValueError(f"Invalid JPEG frame: {path}")


def validate_assets() -> set[str]:
    files = set()
    errors = []
    for asset in ASSETS.values():
        try:
            size_reader = png_size if asset.path.suffix.lower() == ".png" else jpeg_size
            size = size_reader(asset.path)
            if asset.size is not None and size != asset.size:
                raise ValueError(f"{asset.path.name}: {size}, expected {asset.size}")
            files.add(asset.uri)
        except (OSError, ValueError) as exc:
            errors.append(str(exc))
    if errors:
        raise ValueError("Input artwork errors:\n  " + "\n  ".join(errors))
    return files


SVG_TAG = f"{{{SVG_NS}}}"
HTML_TAGS = set("html head meta title style body main header h1 p div span img i".split())
SVG_COMMANDS = {"M": 2, "L": 2, "H": 1, "V": 1, "Q": 4, "Z": 0}


def validate_svg(svg: ET.Element) -> None:
    view_box = tuple(map(float, svg.get("viewBox", "").split()))
    if len(view_box) != 4 or min(view_box[2:]) <= 0 or not len(svg):
        raise ValueError("Invalid inline SVG viewBox or empty SVG")
    for path in svg:
        if path.tag != SVG_TAG + "path" or len(path):
            raise ValueError("Expected a flat SVG path")
        # The supplied glyphs use absolute, explicitly repeated integer path commands.
        commands = re.findall(r"([MLHVQZ])((?:[\s,]*-?\d+)*)", path.get("d", "").strip())
        if not commands or commands[0][0] != "M":
            raise ValueError("SVG path must begin with a move command")
        source = path.attrib["d"]
        reconstructed = "".join(command + values for command, values in commands)
        if re.sub(r"\s+", "", source) != re.sub(r"\s+", "", reconstructed):
            raise ValueError(f"Invalid SVG path syntax: {source}")
        for command, values in commands:
            if len(re.findall(r"-?\d+", values)) != SVG_COMMANDS[command]:
                raise ValueError(f"Invalid arguments for SVG path command {command}")


def validate_html(path: Path, graphic: Graphic, assets: set[str]) -> None:
    source = path.read_text(encoding="utf-8")
    if not source.startswith("<!DOCTYPE html>\n"):
        raise ValueError("Missing HTML5 doctype")
    # Templates use the XML-compatible HTML5 subset so malformed nesting fails preflight.
    root = ET.fromstring(source)
    head = root.find("head")
    body = root.find("body")
    if (root.tag != "html" or root.get("lang") != graphic.lang
            or [child.tag for child in root] != ["head", "body"] or head is None or body is None
            or [child.tag for child in head] != ["meta", "meta", "title", "style"]
            or not head.findtext("title", "").strip() or not head.findtext("style", "").strip()
            or [child.tag for child in body] != ["main"]):
        raise ValueError("Invalid HTML document structure")
    if not root.findall(f".//{SVG_TAG}svg"):
        raise ValueError("Missing inline Retrobit mark")
    for node in root.iter():
        if node.tag == SVG_TAG + "svg":
            validate_svg(node)
        elif node.tag not in HTML_TAGS and node.tag != SVG_TAG + "path":
            raise ValueError(f"Unexpected markup element: {node.tag}")
        if node.tag == "img" and (node.get("src") not in assets or "alt" not in node.attrib):
            raise ValueError(f"Invalid local image reference: {node.get('src')}")
        if node.tag in {"img", "meta"} and (len(node) or node.text):
            raise ValueError(f"Void HTML element has content: {node.tag}")
    banned = re.compile(r"retrobit\s+test|game\s+corner|mini[- ]?games|oyun\s+köşesi", re.IGNORECASE)
    visible_text = " ".join(body.itertext())
    if banned.search(visible_text):
        raise ValueError("Forbidden copy found in template")


def prepare_templates(graphics: list[Graphic], directory: Path, assets: set[str]) -> list[Path]:
    destinations = {graphic.destination for graphic in graphics}
    screenshots = sum(graphic.slide is not None for graphic in graphics)
    if len(destinations) != len(graphics) or screenshots != 35 or len(graphics) != 40:
        raise ValueError("Expected 35 unique screenshots and five unique brand graphics")
    paths = []
    errors = []
    for index, graphic in enumerate(graphics, start=1):
        path = directory / f"{index:02}-{graphic.destination.stem}.html"
        try:
            path.write_text(document(graphic), encoding="utf-8")
            validate_html(path, graphic, assets)
            paths.append(path)
        except (OSError, ValueError, ET.ParseError) as exc:
            errors.append(f"{graphic.destination.as_posix()}: {exc}")
    if errors:
        raise ValueError("Template errors:\n  " + "\n  ".join(errors))
    return paths


def render(graphic: Graphic, html_path: Path, out_path: Path, profile_dir: Path) -> None:
    profile_dir.mkdir()
    width, height = graphic.width, graphic.height
    cmd = [
        EDGE_EXE,
        "--headless=new",
        "--disable-gpu",
        "--no-first-run",
        "--hide-scrollbars",
        "--force-device-scale-factor=1",
        f"--user-data-dir={profile_dir}",
        f"--window-size={width},{height}",
        f"--screenshot={out_path}",
    ]
    if graphic.transparent:
        cmd.append("--default-background-color=00000000")
    cmd.append(html_path.as_uri())
    completed = subprocess.run(cmd, capture_output=True, text=True, errors="replace", timeout=60)
    if completed.returncode or not out_path.is_file():
        detail = (completed.stderr or completed.stdout).strip()
        raise ValueError(f"Edge failed for {graphic.destination.as_posix()} (exit {completed.returncode})\n{detail}")
    actual = png_size(out_path, transparent=graphic.transparent)
    if actual != (width, height):
        raise ValueError(f"{graphic.destination.as_posix()}: got {actual[0]}x{actual[1]}, expected {width}x{height}")


def publish(staged: Path, destination: Path) -> None:
    destination.parent.mkdir(parents=True, exist_ok=True)
    with NamedTemporaryFile(dir=destination.parent, suffix=".png.tmp", delete=False) as stream:
        temporary = Path(stream.name)
    try:
        shutil.copyfile(staged, temporary)
        temporary.replace(destination)
    finally:
        temporary.unlink(missing_ok=True)


def print_summary(graphics: list[Graphic], dry_run: bool) -> None:
    rows = [(f"Retropro/{graphic.destination.as_posix()}", f"{graphic.width}x{graphic.height}",
             "yes" if graphic.transparent else "no") for graphic in graphics]
    width = max(len(path) for path, _, _ in rows)
    print(f"\n{'Output':<{width}}  {'Pixels':<10}  {'Alpha':<5}  Status")
    print("-" * (width + 32))
    for path, pixels, alpha in rows:
        status = "HTML/SVG valid" if dry_run else "PNG verified"
        print(f"{path:<{width}}  {pixels:<10}  {alpha:<5}  {status}")
    if dry_run:
        print(f"\nDry run passed: {len(ASSETS)} input images, 35 screenshot specs, 5 brand specs, 0 errors. No Edge or PNG writes.")
    else:
        print(f"\nRendered and verified {len(graphics)} PNGs in Retropro.")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dry-run", action="store_true", help="Validate assets and HTML/SVG without launching Edge.")
    args = parser.parse_args()
    graphics = manifest()
    try:
        assets = validate_assets()
        with TemporaryDirectory(prefix="retrobit-store-") as scratch:
            directory = Path(scratch).resolve()
            templates = prepare_templates(graphics, directory, assets)
            if not args.dry_run:
                if not Path(EDGE_EXE).is_file():
                    raise ValueError(f"Microsoft Edge executable not found: {EDGE_EXE}")
                staged_files = []
                for index, (graphic, template) in enumerate(zip(graphics, templates, strict=True), start=1):
                    print(f"[{index:02}/{len(graphics)}] {graphic.destination.as_posix()}", flush=True)
                    staged = directory / f"{index:02}.png"
                    render(graphic, template, staged, directory / f"profile-{index:02}")
                    staged_files.append(staged)
                for graphic, staged in zip(graphics, staged_files, strict=True):
                    publish(staged, WORKSPACE / "Retropro" / graphic.destination)
        print_summary(graphics, args.dry_run)
    except (OSError, ValueError, subprocess.TimeoutExpired) as exc:
        print(f"Store graphics generation failed: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
