#!/usr/bin/env python3
"""Generate the nine localized Play Store drafts and check their field limits."""

from pathlib import Path

OUT = Path(__file__).resolve().parents[2] / "Retropro" / "google-play" / "listings"
VERSION = "1.25.7"
LIMITS = {"title": 30, "short": 80, "full": 4000, "whatsnew": 500}

LISTINGS = {
    "en-US": {
        "label": "English (United States)",
        "title": "Retrobit - Retro Game Library",
        "short": "Every Era. One Universe. 9 retro consoles on Android TV and phone. No ads.",
        "full": """Every Era. One Universe. Bring your favorite console eras together in one clean retro game library. Pick up where you left off on your Android phone or bring the classics back to the big screen.

9 BUILT-IN CONSOLES
Play NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP, and Neo Geo directly in Retrobit with 10 bundled libretro cores.
Import a ZIP or 7z archive in one step. Retrobit sorts games by console and fetches covers and metadata automatically. Browse Cover Center or add your own cover art for free.

ANDROID TV, PHONE & COUCH CO-OP
Navigate Android TV with your remote’s D-pad from the first launch. Phonepad turns your phone into a wireless TV gamepad. Scan the TV’s QR code to pair over Wi-Fi, or connect via Bluetooth. Round up as many as 4 players for local co-op in supported games.

FREE TO PLAY, FOREVER
Pick up after an interruption with auto-recovery and keep 2 manual save slots per game. Fast-forward, use built-in cheats, make your own touch layouts in Touch Studio, and back up or restore saves with ZIP. Zero ads, zero tracking SDKs, zero accounts.

OPTIONAL LIFETIME SUPPORTER PACK
Pay once and keep it for life, with no subscription. Make each console your own with exclusive retro worlds and 5 curated backdrops per console, or use your own art. Pick OLED and console color themes, 10 Material 3 palettes, 4 extra CRT/LCD shaders, and 5 touch controller skins. Try themes, palettes, shaders, and skins with 12-second live previews.
Unlock TV attract mode, play stats, a shareable Showcase collage, and 5 manual save slots per game.

BRING YOUR OWN GAME BACKUPS
Retrobit includes no commercial ROMs or BIOS files. Import only backups of games you own.""",
        "whatsnew": """• Retrobit now speaks Brazilian Portuguese, German, French, Japanese, and Italian.
• Custom covers are free across the app.
• Try themes, palettes, shaders, and touch skins in 12-second live previews.
• Updated for Android 16 with stronger HTTPS network security.""",
    },
    "tr-TR": {
        "label": "Türkçe (Türkiye)",
        "title": "Retrobit - Retro Oyun Arşivi",
        "short": "Her Dönem. Tek Evren. Android TV ve telefonda 9 retro konsol. Reklamsız.",
        "full": """Her Dönem. Tek Evren. Sevdiğin konsol dönemlerini düzenli bir retro oyun arşivinde buluştur. Android telefonunda kaldığın yerden devam et ya da klasikleri yeniden büyük ekrana taşı.

TEK ARŞİVDE 9 YERLEŞİK KONSOL
NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP ve Neo Geo oyunlarını 10 yerleşik libretro çekirdeğiyle doğrudan Retrobit’te oyna.
ZIP veya 7z arşivini tek adımda içe aktar. Oyunlar konsollarına göre ayrılır, kapaklar ve oyun bilgileri otomatik getirilir. Kapak Merkezi’ne göz at veya kendi kapağını ücretsiz ekle.

ANDROID TV, TELEFON VE AYNI EKRANDA OYUN
Android TV’de açılıştan itibaren kumandanın yön tuşlarıyla (D-pad) gezin. Phonepad, telefonunu TV için kablosuz oyun koluna dönüştürür. Wi-Fi üzerinden eşleştirmek için TV’deki QR kodunu okut veya Bluetooth ile bağlan. Destekleyen oyunlarda aynı ekranda 4 kişiye kadar birlikte oyna.

HER ZAMAN ÜCRETSİZ OYNA
Kesinti sonrası otomatik kurtarmayla devam et, oyun başına 2 manuel kayıt yuvası kullan. Hızlı ileri sar, yerleşik hileleri kullan, Touch Studio’da kendi dokunmatik tuş düzenini oluştur. Kayıtlarını ZIP olarak yedekle veya geri yükle. Reklam yok, takip SDK’sı yok, hesap yok.

İSTEĞE BAĞLI ÖMÜR BOYU DESTEKÇİ PAKETİ
Bir kez satın al, ömür boyu kullan. Abonelik yok. Her konsola özel retro dünyaları ve özenle seçilmiş 5 arka planı keşfet veya kendi görselini kullan. OLED ve konsol renk temaları, 10 Material 3 paleti, 4 ek CRT/LCD filtresi ve 5 dokunmatik kontrol görünümü arasından seç. Temaları, paletleri, filtreleri ve kontrol görünümlerini 12 saniyelik canlı önizlemeyle dene.
TV tanıtım modu, oyun istatistikleri, paylaşılabilir Vitrin kolajı ve oyun başına 5 manuel kayıt yuvasının kilidini aç.

KENDİ OYUN YEDEKLERİNİ KULLAN
Retrobit ticari ROM veya BIOS dosyası içermez. Yalnızca sahip olduğun oyunların yedeklerini içe aktar.""",
        "whatsnew": """• Beş yeni dil: Brezilya Portekizcesi, Almanca, Fransızca, Japonca ve İtalyanca.
• Özel kapaklar uygulamanın her yerinde ücretsiz.
• Temaları, paletleri, filtreleri ve dokunmatik kontrol görünümlerini 12 saniyelik canlı önizlemeyle dene.
• Android 16 uyumluluğu ve güçlendirilmiş HTTPS ağ güvenliği.""",
    },
    "es-ES": {
        "label": "Español (España)",
        "title": "Retrobit - Biblioteca Retro",
        "short": "Todas las eras. Un universo. 9 consolas retro en Android TV y móvil.",
        "full": """Todas las eras. Un universo. Reúne tus clásicos en una biblioteca retro bien ordenada. Retoma la partida en tu móvil Android o vuelve a disfrutarla en la tele.

9 CONSOLAS INTEGRADAS
Juega a NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP y Neo Geo directamente en Retrobit con 10 núcleos libretro integrados.
Importa un archivo ZIP o 7z en un solo paso. Retrobit ordena tus juegos por consola y busca automáticamente sus carátulas y fichas. Explora el Centro de Carátulas o añade tus propias imágenes gratis.

ANDROID TV, MÓVIL Y COOPERATIVO LOCAL
Navega por Android TV con la cruceta del mando (D-pad) desde el primer momento. Con Phonepad, tu móvil es un mando inalámbrico para la tele. Escanea el QR de la pantalla para enlazar por Wi-Fi o conéctate por Bluetooth. Juega en cooperativo local con hasta 4 personas en títulos compatibles.

JUEGA GRATIS PARA SIEMPRE
Retoma la partida tras un imprevisto con la recuperación automática y usa 2 ranuras de guardado manual por juego. Acelera con el avance rápido, activa trucos integrados y diseña tus controles táctiles con Touch Studio. Haz copias de tus partidas en ZIP y restáuralas cuando quieras. Sin anuncios, sin SDK de seguimiento y sin cuentas.

PACK DE APOYO OPCIONAL DE POR VIDA
Paga una sola vez y consérvalo para siempre, sin suscripción. Descubre mundos retro exclusivos y 5 fondos seleccionados por consola, o usa tus propias imágenes. Elige temas OLED y colores de consola, 10 paletas Material 3, 4 filtros gráficos CRT/LCD adicionales y 5 estilos de mando táctil. Prueba temas, paletas, filtros y estilos durante 12 segundos en directo.
Desbloquea el modo demostración para TV, las estadísticas, un collage de escaparate para compartir y 5 ranuras de guardado manual por juego.

USA TUS PROPIAS COPIAS DE SEGURIDAD
Retrobit no incluye ROM comerciales ni archivos BIOS. Importa solo copias de seguridad de juegos que tengas.""",
        "whatsnew": """• Cinco idiomas nuevos: portugués de Brasil, alemán, francés, japonés e italiano.
• Carátulas personalizadas gratis en toda la aplicación.
• Vistas previas en directo de 12 segundos para temas, paletas, filtros y estilos táctiles.
• Compatibilidad con Android 16 y seguridad de red reforzada con HTTPS.""",
    },
    "es-419": {
        "label": "Español (Latinoamérica)",
        "title": "Retrobit - Biblioteca Retro",
        "short": "Todas las eras. Un universo. 9 consolas retro en Android TV y tu celular.",
        "full": """Todas las eras. Un universo. Organiza tus clásicos en una sola biblioteca retro y ten tu próxima partida a la mano. Juega en tu celular Android o reúne a tus amigos frente a la TV.

9 CONSOLAS INTEGRADAS
Juega directamente en Retrobit con 10 núcleos libretro integrados. Disfruta NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP y Neo Geo.
Importa un archivo ZIP o 7z en un solo paso. Retrobit acomoda tus juegos por consola y consigue portadas y datos automáticamente. Explora el Centro de Portadas o agrega tus propias imágenes gratis.

ANDROID TV, CELULAR Y COOPERATIVO LOCAL
Usa el control direccional (D-pad) para navegar en Android TV desde que abres la app. Con Phonepad, tu celular se convierte en un control inalámbrico para la TV. Escanea el código QR de la pantalla para emparejarlo por Wi-Fi o conéctalo por Bluetooth. Juega en cooperativo local con hasta 4 personas en juegos compatibles.

JUEGA GRATIS PARA SIEMPRE
Vuelve a tu partida con la recuperación automática después de una interrupción y usa 2 espacios de guardado manual por juego. Usa el avance rápido, activa trucos integrados, personaliza tus controles táctiles con Touch Studio y respalda o restaura partidas en ZIP. Cero anuncios, cero SDK de rastreo y cero cuentas.

PAQUETE DE APOYO OPCIONAL DE POR VIDA
Compra una sola vez y consérvalo de por vida, sin suscripción. Dale a cada consola un mundo retro exclusivo y elige entre 5 fondos seleccionados por consola o usa tus propias imágenes. Personaliza tu biblioteca con temas OLED y colores de consola, 10 paletas Material 3, 4 filtros CRT/LCD adicionales y 5 diseños de control táctil. Prueba temas, paletas, filtros y diseños con vistas previas en vivo de 12 segundos.
Desbloquea el modo demo para TV, las estadísticas, un collage de exhibición para compartir y 5 espacios de guardado manual por juego.

USA TUS PROPIOS RESPALDOS
Retrobit no incluye ROM comerciales ni archivos BIOS. Importa solo respaldos de los juegos que tienes.""",
        "whatsnew": """• Cinco idiomas nuevos: portugués de Brasil, alemán, francés, japonés e italiano.
• Portadas personalizadas gratis en toda la app.
• Vistas previas en vivo de 12 segundos para temas, paletas, filtros y diseños táctiles.
• Compatibilidad con Android 16 y mejoras de seguridad de red con HTTPS.""",
    },
    "pt-BR": {
        "label": "Português (Brasil)",
        "title": "Retrobit - Jogos Retrô e TV",
        "short": "Todas as eras. Um universo. 9 consoles retrô no Android TV e no celular.",
        "full": """Todas as eras. Um universo. Reúna seus clássicos em uma biblioteca de jogos retrô e deixe tudo pronto para a próxima partida. Jogue no celular Android ou leve seus favoritos para a tela grande.

9 CONSOLES INTEGRADOS
Jogue NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP e Neo Geo direto no Retrobit, com 10 núcleos libretro integrados.
Importe arquivos ZIP ou 7z em uma única etapa. O Retrobit organiza os jogos por console e busca capas e informações automaticamente. Explore a Central de Capas ou adicione suas próprias capas de graça.

ANDROID TV, CELULAR E COOPERATIVO NO SOFÁ
Navegue na Android TV com o direcional (D-pad) do controle remoto desde o início. O Phonepad transforma seu celular em um controle sem fio para a TV. Escaneie o QR code da tela para parear via Wi-Fi ou conecte por Bluetooth. Jogue no modo cooperativo local com até 4 pessoas em títulos compatíveis.

JOGUE DE GRAÇA PARA SEMPRE
Retome a partida com a recuperação automática após uma interrupção e use 2 espaços de salvamento manual por jogo. Use o avanço rápido e os códigos de trapaça integrados, monte seu layout de toque no Touch Studio e faça ou restaure backups de partidas em ZIP. Zero anúncios, zero SDKs de rastreamento e zero contas.

PACOTE DE APOIO OPCIONAL E VITALÍCIO
Pague uma vez e use para sempre, sem assinatura. Descubra mundos retrô exclusivos e 5 fundos selecionados por console ou use suas próprias imagens. Escolha temas OLED e cores de consoles, 10 paletas Material 3, 4 filtros CRT/LCD extras e 5 visuais de controle por toque. Experimente temas, paletas, filtros e visuais em prévias ao vivo de 12 segundos.
Desbloqueie o modo demonstração para TV, estatísticas, uma colagem da Vitrine para compartilhar e 5 espaços de salvamento manual por jogo.

USE SEUS PRÓPRIOS BACKUPS
O Retrobit não inclui ROMs comerciais nem arquivos BIOS. Importe apenas cópias de backup de jogos que você possui.""",
        "whatsnew": """• Cinco novos idiomas: português do Brasil, alemão, francês, japonês e italiano.
• Capas personalizadas grátis em todo o app.
• Prévias ao vivo de 12 segundos para temas, paletas, filtros e visuais dos controles por toque.
• Compatibilidade com Android 16 e segurança de rede reforçada com HTTPS.""",
    },
    "de-DE": {
        "label": "Deutsch (Deutschland)",
        "title": "Retrobit - Retro-Bibliothek",
        "short": "Alle Zeiten. Ein Universum. 9 Retro-Konsolen auf Android TV und Handy.",
        "full": """Alle Zeiten. Ein Universum. Sammle deine Spieleklassiker in einer übersichtlichen Retro-Bibliothek. Spiel auf dem Android-Handy weiter oder hol deine Favoriten zurück auf den großen Bildschirm.

9 INTEGRIERTE KONSOLEN
Mit 10 integrierten Libretro-Kernen spielst du NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP und Neo Geo direkt in Retrobit.
Importiere ZIP- oder 7z-Archive in einem Schritt. Retrobit sortiert deine Spiele nach Konsole und lädt Cover und Spielinfos automatisch. Stöbere in der Cover-Zentrale oder füge eigene Cover kostenlos hinzu.

ANDROID TV, HANDY UND COUCH-KOOP
Steuere Android TV von Anfang an mit dem Steuerkreuz (D-Pad) deiner Fernbedienung. Phonepad macht dein Handy zum kabellosen TV-Controller. Scanne zum Koppeln per WLAN den QR-Code am Fernseher oder verbinde dich per Bluetooth. Spielt unterstützte Spiele im lokalen Koop mit bis zu 4 Personen.

DAUERHAFT KOSTENLOS SPIELEN
Setze nach einer Unterbrechung dank automatischer Wiederherstellung dein Spiel fort und nutze 2 manuelle Speicherplätze pro Spiel. Spule vor, nutze integrierte Cheats und gestalte deine Touch-Steuerung im Touch Studio. Sichere Spielstände als ZIP und stelle sie bei Bedarf wieder her. Keine Werbung, keine Tracking-SDKs, keine Konten.

OPTIONALES SUPPORTER-PAKET AUF LEBENSZEIT
Einmal kaufen und dauerhaft freischalten, ganz ohne Abo. Entdecke exklusive Retro-Welten und 5 ausgewählte Hintergründe je Konsole oder verwende eigene Bilder. Wähle OLED- und Konsolenfarbthemen, 10 Material-3-Farbpaletten, 4 zusätzliche CRT-/LCD-Shader und 5 Designs für die Touch-Steuerung. Probiere Themen, Paletten, Shader und Designs in einer 12-sekündigen Live-Vorschau aus.
Dazu kommen der TV-Demomodus, Spielstatistiken, eine teilbare Showcase-Collage und 5 manuelle Speicherplätze pro Spiel.

NUTZE DEINE EIGENEN SICHERUNGSKOPIEN
Retrobit enthält keine kommerziellen ROMs oder BIOS-Dateien. Importiere nur Sicherungskopien deiner eigenen Spiele.""",
        "whatsnew": """• Fünf neue Sprachen: brasilianisches Portugiesisch, Deutsch, Französisch, Japanisch und Italienisch.
• Eigene Cover sind in der ganzen App kostenlos.
• 12 Sekunden Live-Vorschau für Themen, Paletten, Shader und Touch-Designs.
• Für Android 16 aktualisiert, mit verbesserter HTTPS-Netzwerksicherheit.""",
    },
    "fr-FR": {
        "label": "Français (France)",
        "title": "Retrobit - Jeux Rétro & TV",
        "short": "Toutes les époques. Un univers. 9 consoles rétro sur Android TV et mobile.",
        "full": """Toutes les époques. Un univers. Retrouve tes classiques dans une bibliothèque rétro bien organisée. Reprends ta partie sur ton téléphone Android ou redécouvre tes jeux sur grand écran.

9 CONSOLES INTÉGRÉES
Joue aux jeux NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP et Neo Geo directement dans Retrobit grâce à 10 cœurs libretro intégrés.
Importe une archive ZIP ou 7z en une seule étape. Retrobit classe tes jeux par console et récupère automatiquement les jaquettes et les infos. Explore le Centre des jaquettes ou ajoute tes propres visuels gratuitement.

ANDROID TV, TÉLÉPHONE ET COOP LOCALE
Dès le lancement, navigue sur Android TV avec les touches directionnelles (D-pad) de ta télécommande. Phonepad transforme ton téléphone en manette sans fil pour la TV. Scanne le code QR affiché à l’écran pour le jumeler en Wi-Fi ou connecte-le en Bluetooth. Retrouvez-vous jusqu’à 4 sur le canapé pour jouer en coop locale dans les jeux compatibles.

JOUE GRATUITEMENT POUR TOUJOURS
Reprends ta partie après une interruption grâce à la récupération automatique et utilise 2 emplacements de sauvegarde manuelle par jeu. Accélère le jeu, active les codes de triche intégrés, personnalise tes commandes tactiles dans Touch Studio et sauvegarde ou restaure tes parties au format ZIP. Zéro pub, zéro SDK de suivi, zéro compte.

PACK DE SOUTIEN FACULTATIF, À VIE
Un achat unique, valable à vie, sans abonnement. Découvre des univers rétro exclusifs et 5 arrière-plans sélectionnés par console, ou ajoute tes propres images. Choisis des thèmes OLED et des couleurs de console, 10 palettes Material 3, 4 filtres CRT/LCD supplémentaires et 5 habillages de manette tactile. Essaie thèmes, palettes, filtres et habillages avec des aperçus en direct de 12 secondes.
Débloque le mode démo sur TV, les statistiques, un collage Vitrine à partager et 5 emplacements de sauvegarde manuelle par jeu.

UTILISE TES PROPRES COPIES DE SAUVEGARDE
Retrobit ne fournit aucune ROM commerciale ni aucun fichier BIOS. Importe uniquement des copies de sauvegarde de jeux que tu possèdes.""",
        "whatsnew": """• Cinq nouvelles langues : portugais du Brésil, allemand, français, japonais et italien.
• Jaquettes personnalisées gratuites dans toute l’application.
• Aperçus en direct de 12 secondes pour les thèmes, palettes, filtres et habillages tactiles.
• Compatibilité Android 16 et sécurité réseau HTTPS renforcée.""",
    },
    "ja-JP": {
        "label": "日本語（日本）",
        "title": "Retrobit - レトロゲームライブラリ",
        "short": "すべての時代を、ひとつの宇宙へ。Android TVとスマホで9機種のレトロゲームを楽しもう。",
        "full": """すべての時代を、ひとつの宇宙へ。懐かしのゲームを、見やすいひとつのレトロゲームライブラリに。Androidスマホで続きを遊ぶもよし、テレビの大画面でみんなと楽しむもよし。

9機種に標準対応
NES、SNES、N64、Game Boy / GBC、GBA、SEGA（Mega Drive / Genesis、Master System、Game Gear、SG-1000）、PlayStation 1、PSP、Neo Geoを、10個の内蔵libretroコアですぐにプレイできます。
ZIPや7zのアーカイブをワンステップで取り込み。ゲームは機種ごとに自動で整理され、カバー画像やゲーム情報も自動取得。カバーセンターで探したり、自分の画像を無料でカバーに設定したりできます。

ANDROID TV、スマホ、最大4人のローカル協力プレイ
Android TVは起動直後からリモコンの方向キー（Dパッド）で操作できます。Phonepadを使えば、スマホがテレビ用のワイヤレスゲームパッドに。テレビに表示されたQRコードを読み取ってWi-Fiでペアリングするか、Bluetoothで接続。対応ゲームなら同じ画面で最大4人の協力プレイが楽しめます。

ずっと無料で遊べる
中断しても自動復元で続きから。ゲームごとに手動セーブ枠が2つ使えます。早送りや内蔵チート機能に加え、Touch Studioでタッチ操作の配置を自由に調整。セーブデータはZIPでバックアップ・復元できます。広告なし、追跡用SDKなし、アカウント不要。

買い切りのサポーターパック（任意）
一度購入すればずっと使えます。サブスクリプションはありません。機種ごとの限定レトロワールドと各5種類の厳選背景から選べるほか、自分の画像も設定できます。OLED・ゲーム機カラーのテーマ、10種類のMaterial 3パレット、4種類の追加CRT/LCDシェーダー、5種類のタッチコントローラースキンを収録。テーマ、パレット、シェーダー、スキンは12秒間のライブプレビューで試せます。
テレビ向けデモモード、プレイ統計、シェアできるショーケースコラージュ、ゲームごとに5つの手動セーブ枠も使えます。

お手持ちのゲームのバックアップをご用意ください
Retrobitに市販ゲームのROMやBIOSファイルは含まれていません。ご自身が所有するゲームのバックアップのみを取り込んでください。""",
        "whatsnew": """• ブラジルポルトガル語、ドイツ語、フランス語、日本語、イタリア語の5言語に対応しました。
• アプリ全体でカバー画像のカスタマイズが無料になりました。
• テーマ、パレット、シェーダー、タッチスキンを12秒間ライブプレビューできます。
• Android 16に対応し、HTTPS通信のセキュリティを強化しました。""",
    },
    "it-IT": {
        "label": "Italiano (Italia)",
        "title": "Retrobit - Libreria Retrò",
        "short": "Ogni epoca. Un universo. 9 console retrò su Android TV e smartphone.",
        "full": """Ogni epoca. Un universo. Riunisci i tuoi classici in una libreria retrò sempre in ordine. Riprendi la partita sul tuo smartphone Android o riporta i tuoi giochi preferiti sul grande schermo.

9 CONSOLE INTEGRATE
Gioca a NES, SNES, N64, Game Boy / GBC, GBA, SEGA (Mega Drive / Genesis, Master System, Game Gear, SG-1000), PlayStation 1, PSP e Neo Geo direttamente in Retrobit con 10 core libretro integrati.
Importa un archivio ZIP o 7z in un solo passaggio. Retrobit organizza i giochi per console e trova automaticamente copertine e informazioni. Esplora il Centro copertine o aggiungi le tue immagini gratis.

ANDROID TV, SMARTPHONE E COOPERATIVA LOCALE
Naviga su Android TV con i tasti direzionali del telecomando (D-pad) sin dal primo avvio. Phonepad trasforma il tuo smartphone in un controller wireless per la TV. Scansiona il codice QR sullo schermo per abbinarlo via Wi-Fi oppure collegalo via Bluetooth. Giocate in cooperativa locale fino a 4 persone nei titoli compatibili.

GIOCA GRATIS PER SEMPRE
Riprendi la partita dopo un’interruzione con il recupero automatico e usa 2 slot di salvataggio manuale per gioco. Usa l’avanzamento rapido, attiva i trucchi integrati e personalizza i comandi touch in Touch Studio. Crea e ripristina backup ZIP delle partite. Zero pubblicità, zero SDK di tracciamento, zero account.

PACCHETTO SOSTENITORE FACOLTATIVO A VITA
Compralo una volta e tienilo per sempre, senza abbonamento. Scopri mondi retrò esclusivi e 5 sfondi selezionati per console oppure usa le tue immagini. Scegli temi OLED e colori delle console, 10 palette Material 3, 4 shader CRT/LCD aggiuntivi e 5 skin per i comandi touch. Prova temi, palette, shader e skin con anteprime dal vivo di 12 secondi.
Sblocca la modalità demo per TV, le statistiche di gioco, un collage Vetrina da condividere e 5 slot di salvataggio manuale per gioco.

USA I TUOI BACKUP
Retrobit non include ROM commerciali né file BIOS. Importa solo copie di backup dei giochi che possiedi.""",
        "whatsnew": """• Cinque nuove lingue: portoghese brasiliano, tedesco, francese, giapponese e italiano.
• Copertine personalizzate gratis in tutta l’app.
• Anteprime dal vivo di 12 secondi per temi, palette, shader e skin touch.
• Compatibilità con Android 16 e sicurezza di rete HTTPS rafforzata.""",
    },
}


def validate():
    errors = []
    for locale, listing in LISTINGS.items():
        for field, limit in LIMITS.items():
            count = len(listing[field])
            if not 1 <= count <= limit:
                errors.append(f"{locale}/{field}: {count} characters (expected 1–{limit})")
    if errors:
        raise SystemExit("\n".join(errors))


def render(locale, listing):
    headings = {
        "title": "Başlık",
        "short": "Kısa açıklama",
        "full": "Tam açıklama",
        "whatsnew": f"Yeni neler var — {VERSION}",
    }
    sections = [f"# Retrobit — Play Store vitrin metni ({locale} · {listing['label']})"]
    for field, limit in LIMITS.items():
        value = listing[field]
        sections.append(
            f"## {headings[field]} ({len(value)}/{limit})\n\n"
            f"```\n{value}\n```"
        )
    return "\n\n".join(sections) + "\n"


def main():
    validate()
    OUT.mkdir(parents=True, exist_ok=True)
    for locale, listing in LISTINGS.items():
        path = OUT / f"listing-{locale}.md"
        path.write_text(render(locale, listing), encoding="utf-8", newline="\n")
        counts = " | ".join(
            f"{field} {len(listing[field])}/{limit}" for field, limit in LIMITS.items()
        )
        print(f"{path.name} | {counts}")


if __name__ == "__main__":
    main()
