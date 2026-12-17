#!/usr/bin/env python3
"""Retrobit Play vitrini: gercek TV ekran gorusmelerine magaza maddelerini yerlestirir.

Girdi  : Retrobit/build-logs/*.png  (1920x1080 cihaz yakalamalari, gecici)
Cikti  : Retropro/google-play/graphics/screenshots/*.jpg (16:9, 1920x1080)
Kullanim: python tools/store_screens.py
"""

import argparse
import os
from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), ".."))
LOGS = os.path.join(ROOT, "build-logs")
OUT = os.path.abspath(
    os.path.join(ROOT, "..", "Retropro", "google-play", "screenshots", "campaign-v94")
)

W, H = 1920, 1080
ACCENT_A = (232, 74, 255)
ACCENT_B = (255, 184, 77)
INK = (246, 244, 252)
SUB = (206, 200, 224)
KICK = (176, 168, 200)
FONT_DIR = "C:/Windows/Fonts"


def font(name, size):
    return ImageFont.truetype(os.path.join(FONT_DIR, name), size)


def wrap(draw, text, fnt, max_w):
    words, lines, cur = text.split(), [], ""
    for word in words:
        trial = (cur + " " + word).strip()
        if draw.textlength(trial, font=fnt) <= max_w:
            cur = trial
        else:
            if cur:
                lines.append(cur)
            cur = word
    if cur:
        lines.append(cur)
    return lines


def scrim(base, band_h):
    """Alt bant icin dikey + sola dogru yatay karartma ekler."""
    top = H - band_h
    dark = Image.new("RGBA", base.size, (0, 0, 0, 0))
    dd = ImageDraw.Draw(dark)
    max_a = 214
    for y in range(top, H):
        t = (y - top) / max(1, band_h - 1)
        a = int(max_a * (t ** 1.35))
        dd.line([(0, y), (W, y)], fill=(6, 4, 12, a))
    for x in range(0, 1100, 4):
        a = int(110 * (1 - x / 1100))
        dd.line([(x, top - 40), (x, H)], fill=(6, 4, 12, a))
    out = base.convert("RGBA")
    out.alpha_composite(dark)
    return out


def panel(base, box, alpha=232):
    """Uygulama arayuzuyle çakismasi imkansiz sol-alt bilgi paneli."""
    layer = Image.new("RGBA", base.size, (0, 0, 0, 0))
    ImageDraw.Draw(layer).rounded_rectangle(box, radius=34, fill=(8, 6, 18, alpha))
    out = base.convert("RGBA")
    out.alpha_composite(layer)
    return out.convert("RGB")


def accent_bar(draw, x, y, h=10, w=190):
    for i in range(w):
        t = i / (w - 1)
        col = tuple(int(ACCENT_A[k] + (ACCENT_B[k] - ACCENT_A[k]) * t) for k in range(3))
        draw.line([(x + i, y), (x + i, y + h)], fill=col)


def caption(src, kicker, headline, body, dst):
    im = Image.open(src).convert("RGB")
    if im.size != (W, H):
        im = im.resize((W, H), Image.LANCZOS)
    box = (48, 762, 1348, 1046)
    im = scrim(im, 300)
    im = panel(im, box)
    d = ImageDraw.Draw(im)

    x, y = box[0] + 44, box[1] + 34
    max_w = box[2] - box[0] - 88
    d.text((x + 4, y), kicker.upper(), font=font("segoeui.ttf", 28), fill=KICK)
    y += 46

    hf = font("segoeuib.ttf", 60)
    for line in wrap(d, headline, hf, max_w):
        d.text((x + 3, y + 3), line, font=hf, fill=(0, 0, 0))
        d.text((x, y), line, font=hf, fill=INK)
        y += 68
    y += 2
    accent_bar(d, x, y)
    y += 28

    bf = font("segoeui.ttf", 34)
    for line in wrap(d, body, bf, max_w):
        d.text((x + 2, y + 2), line, font=bf, fill=(0, 0, 0))
        d.text((x, y), line, font=bf, fill=SUB)
        y += 44

    os.makedirs(os.path.dirname(dst), exist_ok=True)
    im.save(dst, "JPEG", quality=92, progressive=True, optimize=True)
    return dst


LABELS = {
    "tr": ["TV arayüzü", "Phonepad", "Standart paket", "Destekçi paketi", "Tek satın alma"],
    "en": ["TV interface", "Phonepad", "Standard package", "Supporter pack", "One-time purchase"],
    "es": ["Interfaz de TV", "Phonepad", "Paquete estándar", "Paquete de apoyo", "Compra única"],
}

# (dosya, kaynak png {tr,en,es}, başlık {tr,en,es}, gövde {tr,en,es})
CONTENT = [
    (
        "01-tv",
        {"tr": "tr-50-home.png", "en": "en-30-home.png", "es": "es-50-home.png"},
        {
            "tr": "TELEVİZYONDA RETRO",
            "en": "RETRO ON YOUR TV",
            "es": "RETRO EN TU TV",
        },
        {
            "tr": "Televizyonuna harici cihaz bağlamadan retro oyunları oyna. Eski günleri hatırla.",
            "en": "Play retro games on your TV without plugging in an extra device. Remember the old days.",
            "es": "Juega juegos retro en tu TV sin conectar ningún aparato extra. Recuerda aquella época.",
        },
    ),
    (
        "02-phonepad",
        {"tr": "tr-52-phonepad.png", "en": "en-32-phonepad.png", "es": "es-52-phonepad.png"},
        {
            "tr": "KUMANDA YOK, TELEFON VAR",
            "en": "NO GAMEPAD NEEDED",
            "es": "SIN MANDO, CON EL MÓVIL",
        },
        {
            "tr": "Oyun koluna bile ihtiyaç yok: Phonepad özelliği ile telefonu oyun kolu olarak kullan.",
            "en": "No gamepad required: Phonepad turns your phone into a controller.",
            "es": "Ni siquiera hace falta un mando: Phonepad convierte tu móvil en un mando.",
        },
    ),
    (
        "03-ucretsiz-sinirsiz",
        {"tr": "tr-51-neslist.png", "en": "en-31-neslist.png", "es": "es-51-neslist.png"},
        {
            "tr": "ÜCRETSİZ VE SINIRSIZ",
            "en": "FREE AND UNLIMITED",
            "es": "GRATIS E ILIMITADO",
        },
        {
            "tr": "Standart paket ücretsiz ve sınırsız. Kusursuz oyun deneyimi ve reklam yok.",
            "en": "The standard package is free and unlimited. A flawless play experience with no ads.",
            "es": "El paquete estándar es gratis e ilimitado. Una experiencia impecable y sin anuncios.",
        },
    ),
    (
        "04-destekci-arayuz",
        {
            "tr": "tr-70-destekci-uyarlama.png",
            "en": "en-70-destekci-uyarlama.png",
            "es": "es-70-destekci-uyarlama.png",
        },
        {
            "tr": "MÜKEMMEL ESTETİK ARAYÜZ",
            "en": "A BEAUTIFUL INTERFACE",
            "es": "UNA INTERFAZ PRECIOSA",
        },
        {
            "tr": "Destekçi paketi ile mükemmel estetik arayüz, havalı animasyonlar ve özelleştirme seçeneklerine sahip ol.",
            "en": "The supporter pack brings a beautiful interface, cool animations and customisation options.",
            "es": "El paquete de apoyo trae una interfaz preciosa, animaciones atractivas y opciones de personalización.",
        },
    ),
    (
        "05-bir-kez-ode",
        {"tr": "tr-41-storage.png", "en": "en-25-storage.png", "es": "es-41-storage.png"},
        {
            "tr": "BİR KEZ ÖDE, SANA KALSIN",
            "en": "PAY ONCE, IT'S YOURS",
            "es": "PAGA UNA VEZ, ES TUYO",
        },
        {
            "tr": "Bir kere öde, sonsuza kadar senin olsun. Arkadaşlarınla keyifli vakit geçir, eski günleri hatırla.",
            "en": "Pay once and it stays yours forever. Have fun with friends and remember the old days.",
            "es": "Paga una vez y es tuyo para siempre. Disfruta con amigos y recuerda aquella época.",
        },
    ),
]


def main():
    for code in ("tr", "en", "es"):
        out_dir = os.path.join(OUT, code)
        os.makedirs(out_dir, exist_ok=True)
        for i, (name, src, heads, bodies) in enumerate(CONTENT):
            path = os.path.join(LOGS, src[code])
            if not os.path.exists(path):
                raise SystemExit("Eksik kaynak: " + path)
            kicker = "%s · %s" % (i + 1, LABELS[code][i])
            out = caption(
                path,
                kicker,
                heads[code],
                bodies[code],
                os.path.join(out_dir, "%s.jpg" % name),
            )
            print(code, os.path.basename(out), os.path.getsize(out), "bayt")


TV_FEATURE_SETS = {
    "standart": {
        "label": "STANDART PAKET",
        "accent": (100, 226, 208),
        "items": [
            ("01-tv-kutuphanesi", "Kütüphanen, televizyonunda.",
             "Konsol rafları, kumandayla gezinme ve hızlı erişim. Oyunlar dahil değildir."),
            ("02-oyun-listesi", "Arşivini kolayca keşfet.",
             "Ad, son oynama veya oynama süresine göre sırala; favorilerini tek yerde tut."),
            ("03-phonepad", "Telefonun, oyun kumandan.",
             "Phonepad ile Wi-Fi üzerinden bağlan; isteğe bağlı Bluetooth seçeneğini kullan."),
            ("04-oyun-kolu-ve-oyuncular", "Kumandalar hazır. Sıra sende.",
             "Bağlı oyun kollarını gör, oyuncu atamalarını ve tuş düzenini ayarla."),
            ("05-yedekleme", "Arşivin ve kayıtların seninle.",
             "Yedek oluştur, geri yükle ve cihazındaki depolama kullanımını gör."),
            ("06-kayit-ve-goruntu", "Oyunu kendi ayarınla oyna.",
             "Otomatik kayıt, son kayıttan başlatma ve görüntü filtresi seçenekleri."),
        ],
    },
    "destekci": {
        "label": "DESTEKÇİ PAKETİ",
        "accent": (255, 190, 112),
        "items": [
            ("01-konsol-dunyalari", "Her konsol, başka bir dünya.",
             "Piksel sanatlı arka planlarla kütüphaneni kişiselleştir. Oyunlar dahil değildir."),
            ("02-konsola-ozel-renkler", "Konsoluna özel bir atmosfer.",
             "Farklı renk paletleri ve retro arka planlarla TV arayüzüne karakter kat."),
            ("03-temalar-ve-filtreler", "Retro görünümü sen seç.",
             "OLED siyah, Amber CRT, Yeşil fosfor ve shader paketi seçeneklerini keşfet."),
            ("04-arka-plan-secimi", "Arka planın da sana özel.",
             "Hazır konsol dünyalarından birini seç veya kendi arka plan görselini ekle."),
            ("05-animasyon-ve-efektler", "Nostaljiye hareket kat.",
             "Ortam efektlerini, menü tarama çizgilerini ve animasyon geçişlerini ayrı ayrı ayarla."),
        ],
    },
}


def feature_frame(src, label, accent, number, headline, body):
    with Image.open(src) as source:
        if source.size != (W, H):
            raise ValueError(f"1920x1080 kaynak gerekli: {src}")
        screenshot = source.convert("RGB").resize((1600, 900), Image.Resampling.LANCZOS)
    canvas = Image.new("RGB", (W, H), (10, 11, 20))
    draw = ImageDraw.Draw(canvas)
    for y in range(H):
        t = 1 - y / H
        draw.line((0, y, W, y), fill=(10 + int(8 * t), 11 + int(5 * t), 20 + int(12 * t)))
    draw.rectangle((0, 0, W, 3), fill=accent)
    draw.text((80, 17), f"RETROBIT  /  TV ARAYÜZÜ  /  {number:02d}",
              font=font("segoeuib.ttf", 22), fill=accent)
    badge_font = font("segoeuib.ttf", 22)
    badge_width = int(draw.textlength(label, font=badge_font)) + 40
    badge_x = W - 80 - badge_width
    draw.rounded_rectangle((badge_x, 27, W - 80, 75), radius=15,
                           fill=(30, 29, 43), outline=accent, width=1)
    draw.text((badge_x + 20, 36), label, font=badge_font, fill=accent)
    title_font = font("segoeuib.ttf", 48)
    body_font = font("segoeui.ttf", 28)
    if draw.textlength(headline, font=title_font) > badge_x - 112:
        raise ValueError(f"Başlık etikete taşıyor: {headline}")
    if draw.textlength(body, font=body_font) > W - 160:
        raise ValueError(f"Açıklama çerçeveye taşıyor: {body}")
    draw.text((78, 47), headline, font=title_font, fill=INK)
    draw.text((80, 108), body, font=body_font, fill=SUB)
    draw.rectangle((157, 155, 1762, 1060), outline=(66, 62, 83), width=2)
    canvas.paste(screenshot, (160, 158))
    return canvas


def render_tv_features():
    root = os.path.join(os.path.dirname(OUT), "tv-features-v94")
    for code, data in TV_FEATURE_SETS.items():
        output_dir = os.path.join(root, code, "anlatimli")
        os.makedirs(output_dir, exist_ok=True)
        rows = (len(data["items"]) + 1) // 2
        overview = Image.new("RGB", (1600, 96 + rows * 456), (10, 11, 20))
        draw = ImageDraw.Draw(overview)
        draw.text((24, 17), f"RETROBIT / {data['label']}",
                  font=font("segoeuib.ttf", 32), fill=data["accent"])
        draw.text((24, 59), "TV arayüzü · Gerçek uygulama yakalamaları · 1920 × 1080",
                  font=font("segoeui.ttf", 22), fill=SUB)
        for index, (name, headline, body) in enumerate(data["items"]):
            source = os.path.join(root, code, "ham", name + ".png")
            canvas = feature_frame(source, data["label"], data["accent"], index + 1, headline, body)
            target = os.path.join(output_dir, name + ".jpg")
            canvas.save(target, "JPEG", quality=95, subsampling=0, optimize=True)
            thumbnail = canvas.resize((768, 432), Image.Resampling.LANCZOS)
            overview.paste(thumbnail, (24 + index % 2 * 784, 96 + index // 2 * 456))
            print(code, os.path.basename(target), os.path.getsize(target), "bayt")
        overview.save(os.path.join(root, code, "onizleme.jpg"), "JPEG", quality=93, subsampling=0)


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--tv-features", action="store_true",
                        help="Standart ve destekçi TV özellik setlerini ayrı çerçevelerde hazırla")
    args = parser.parse_args()
    if args.tv_features:
        render_tv_features()
    else:
        main()
