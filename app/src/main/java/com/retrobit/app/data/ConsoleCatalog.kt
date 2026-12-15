package com.retrobit.app.data

import java.util.Locale

object ConsoleCatalog {

    // Active definitions only; archived ROMs, cores, saves and database ids are left untouched.
    val consoles: List<ConsoleInfo> = listOf(
        ConsoleInfo(
            id = "nes",
            name = "Nintendo Entertainment System",
            trName = "Nintendo Entertainment System",
            shortName = "NES",
            color = 0xFFE4572E,
            glyph = "cartridge",
            extensions = listOf("nes", "unf", "unif"),
            libretroSystem = "Nintendo_-_Nintendo_Entertainment_System",
            cores = listOf("fceumm"),
            descEn = "Blow the dust off the cartridge, sit cross-legged before the glowing CRT, and chase high scores until dinner.",
            descTr = "Kartuşa üfleyip halıya bağdaş kurduğumuz, tüplü televizyonun sıcaklığında 8-bit mucizelerle büyüdüğümüz ilk göz ağrısı.",
            descEs = "Soplar el cartucho, sentarse en la alfombra frente al televisor de tubo y perseguir récords hasta la cena.",
            descPtBr = "Assoprar o cartucho, sentar no tapete diante da TV de tubo e correr atrás de recordes até a hora do jantar.",
            descDe = "Pusten in die Kassette, im Schneidersitz vor dem Röhrenfernseher sitzen und bis zum Abendessen Highscores jagen.",
            descFr = "Souffler dans la cartouche, s'asseoir sur le tapis devant la télé cathodique et chasser les records jusqu'au dîner.",
            descJa = "カセットに息を吹きかけ、ブラウン管テレビの前で正座しながら、夕飯までハイスコアを追いかけた原点の8ビット。",
            descIt = "Soffiare nella cartuccia, sedersi sul tappeto davanti al televisore a tubo catodico e inseguire i record fino a cena.",
            year = 1983,
            maker = "Nintendo"
        ),
        ConsoleInfo(
            id = "snes",
            name = "Super Nintendo",
            trName = "Super Nintendo",
            shortName = "SNES",
            color = 0xFF8B7CFF,
            glyph = "cartridge",
            extensions = listOf("sfc", "smc", "fig", "swc"),
            libretroSystem = "Nintendo_-_Super_Nintendo_Entertainment_System",
            cores = listOf("bsnes_mercury_performance_openipl"),
            descEn = "Golden 16-bit summers, unforgettable chiptune orchestras, and Saturday mornings that felt like they'd never end.",
            descTr = "16-bit'in altın çağı: unutulmaz melodiler, renkli piksel diyarları ve hiç bitmesin dediğimiz o cumartesi sabahları.",
            descEs = "Veranos dorados de 16 bits, bandas sonoras inolvidables y mañanas de sábado que parecían eternas.",
            descPtBr = "Verões dourados de 16 bits, trilhas sonoras inesquecíveis e manhãs de sábado que pareciam nunca acabar.",
            descDe = "Goldene 16-Bit-Sommer, unvergessliche Chiptune-Orchester und Samstagmorgen, die scheinbar nie endeten.",
            descFr = "Des étés dorés en 16 bits, des bandes-son inoubliables et des samedis matin qui semblaient ne jamais finir.",
            descJa = "黄金の16ビットの夏、心に残る名曲の数々、終わらない気がした土曜日の朝。",
            descIt = "Estati dorate a 16 bit, colonne sonore indimenticabili e mattine di sabato che sembravano non finire mai.",
            year = 1990,
            maker = "Nintendo"
        ),
        ConsoleInfo(
            id = "n64",
            name = "Nintendo 64",
            trName = "Nintendo 64",
            shortName = "N64",
            color = 0xFF22C55E,
            glyph = "controller",
            extensions = listOf("n64", "z64", "v64"),
            libretroSystem = "Nintendo_-_Nintendo_64",
            cores = listOf("mupen64plus_next_gles3"),
            descEn = "Four-player split-screen chaos, an iconic three-handle pad, and the magic of stepping into 3D worlds for the very first time.",
            descTr = "Dört kişilik bölünmüş ekran kahkahaları, efsanevi üç kollu kumanda ve 3 boyutlu dünyalara ilk kez adım attığımız o büyülü yıllar.",
            descEs = "Tardes de pantalla dividida entre cuatro, el mítico mando de tres brazos y la magia de pisar mundos 3D por primera vez.",
            descPtBr = "Caos em tela dividida para quatro jogadores, o icônico controle de três pontas e a magia de explorar mundos 3D pela primeira vez.",
            descDe = "Vierspieler-Splitscreen-Chaos, das ikonische Dreizack-Gamepad und die Magie, zum allerersten Mal 3D-Welten zu betreten.",
            descFr = "Le chaos en écran partagé à quatre, la manette iconique à trois branches et la magie de découvrir des mondes 3D pour la première fois.",
            descJa = "4人分割画面の大騒ぎ、伝説の三叉コントローラー、そして初めて3D世界へ踏み出したあの魔法。",
            descIt = "Caos a schermo condiviso in quattro, l'iconico controller a tre impugnature e la magia di entrare in mondi 3D per la prima volta.",
            year = 1996,
            maker = "Nintendo"
        ),
        // The id stays "gb" so existing libraries, saves and settings keep working; the face is GBC.
        ConsoleInfo(
            id = "gb",
            name = "Game Boy Color",
            trName = "Game Boy Color",
            shortName = "GBC",
            color = 0xFF2DD4BF,
            glyph = "handheld",
            extensions = listOf("gb", "gbc"),
            libretroSystem = "Nintendo_-_Game_Boy",
            cores = listOf("gambatte"),
            descEn = "Two AA batteries, Link Cable battles at recess, and whole adventures carried right in your schoolbag.",
            descTr = "İki kalem pil, teneffüste takas edilen kartuşlar ve battaniye altında fenerle sürdürülen o büyülü cep maceraları.",
            descEs = "Dos pilas AA, intercambios de cartuchos en el recreo y aventuras enteras bajo la manta con una linterna.",
            descPtBr = "Duas pilhas AA, batalhas com cabo Link no recreio e aventuras inteiras levadas dentro da mochila.",
            descDe = "Zwei AA-Batterien, Link-Kabel-Duelle auf dem Schulhof und ganze Abenteuer direkt im Rucksack.",
            descFr = "Deux piles AA, des duels par câble Link à la récréation et des aventures entières glissées dans le cartable.",
            descJa = "単3電池2本、休み時間の通信ケーブル対戦、ランドセルに入れて持ち歩いた小さな大冒険。",
            descIt = "Due pile stilo AA, sfide con il cavo Link a ricreazione e intere avventure portate nello zaino.",
            year = 1998,
            maker = "Nintendo"
        ),
        ConsoleInfo(
            id = "gba",
            name = "Game Boy Advance",
            trName = "Game Boy Advance",
            shortName = "GBA",
            color = 0xFFA855F7,
            glyph = "handheld",
            extensions = listOf("gba"),
            libretroSystem = "Nintendo_-_Game_Boy_Advance",
            cores = listOf("mgba"),
            descEn = "Back-seat road trips chasing passing streetlights, crisp 32-bit pixel art, and endless RPG worlds tucked in your pocket.",
            descTr = "Gece yolculuklarında sokak lambası ışığıyla oynanan, cepte koca bir 16-bit/32-bit evreni taşıyan efsane el konsolu.",
            descEs = "Viajes nocturnos cazando la luz de las farolas, pixel art vibrante y mundos RPG infinitos en la palma de tu mano.",
            descPtBr = "Viagens no banco de trás caçando a luz dos postes, pixel art de 32 bits nítido e mundos de RPG infinitos no bolso.",
            descDe = "Nächtliche Autofahrten im Licht der Straßenlaternen, gestochen scharfe 32-Bit-Pixelkunst und endlose RPG-Welten für die Hosentasche.",
            descFr = "Les trajets nocturnes sous les lampadaires, un pixel art 32 bits éclatant et des mondes RPG infinis dans la poche.",
            descJa = "街灯の明かりを頼りに遊んだ夜のドライブ、鮮明な32ビットのドット絵、ポケットに詰まった果てしないRPGの世界。",
            descIt = "Viaggi notturni inseguendo la luce dei lampioni, pixel art a 32 bit nitidissima e mondi RPG infiniti in tasca.",
            year = 2001,
            maker = "Nintendo"
        ),
        // The id stays "genesis" so existing libraries, saves and settings keep working.
        ConsoleInfo(
            id = "genesis",
            name = "SEGA",
            trName = "SEGA",
            shortName = "SEGA",
            color = 0xFF2563EB,
            glyph = "controller",
            extensions = listOf("md", "sms", "gg", "sg", "gen", "bin", "smd", "68k", "sgd"),
            libretroSystem = "Sega_-_Mega_Drive_-_Genesis",
            cores = listOf("blastem", "gearsystem"),
            descEn = "That iconic 'SE-GA!' chime, blazing 16-bit speed, and pure arcade attitude — Mega Drive, Master System and Game Gear united.",
            descTr = "O meşhur 'SE-GA!' açılış sesi, baş döndüren hız ve saf arcade ruhu: Mega Drive, Master System ve Game Gear tek çatıda.",
            descEs = "Ese inolvidable grito de '¡SE-GA!', velocidad vertiginosa y puro espíritu arcade: Mega Drive, Master System y Game Gear juntos.",
            descPtBr = "Aquele icônico 'SE-GA!', velocidade fulminante em 16 bits e pura atitude arcade — Mega Drive, Master System e Game Gear unidos.",
            descDe = "Dieser legendäre 'SE-GA!'-Jingle, rasante 16-Bit-Geschwindigkeit und pure Arcade-Attitüde — Mega Drive, Master System und Game Gear vereint.",
            descFr = "Ce légendaire jingle « SE-GA ! », une vitesse fulgurante en 16 bits et un pur esprit arcade : Mega Drive, Master System et Game Gear réunis.",
            descJa = "あの忘れられない「セーガー！」のサウンド、疾走する16ビット、純粋なアーケード魂——メガドライブ、マスターシステム、ゲームギアが一つに。",
            descIt = "Quel mitico jingle 'SE-GA!', velocità fulminea a 16 bit e puro spirito arcade: Mega Drive, Master System e Game Gear insieme.",
            year = 1985,
            maker = "Sega"
        ),
        ConsoleInfo(
            id = "ps1",
            name = "PlayStation",
            trName = "PlayStation",
            shortName = "PS1",
            color = 0xFF94A3B8,
            glyph = "disc",
            extensions = listOf("bin", "cue", "iso", "chd", "pbp", "img", "m3u", "exe"),
            libretroSystem = "Sony_-_PlayStation",
            cores = listOf("pcsx_rearmed"),
            descEn = "That goosebump-inducing startup symphony, precious memory card blocks, and late-night sessions that defined a generation.",
            descTr = "Tüyleri diken diken eden o efsane açılış sesi, gözümüz gibi baktığımız hafıza kartları ve sabaha kadar süren dostluk turnuvaları.",
            descEs = "Esa sinfonía de inicio que aún eriza la piel, los bloques sagrados de la memory card y las madrugadas con amigos.",
            descPtBr = "Aquela sinfonia de abertura de arrepiar, blocos preciosos no Memory Card e madrugadas que marcaram uma geração.",
            descDe = "Diese Gänsehaut-Startmelodie, kostbare Memory-Card-Blöcke und durchzockte Nächte, die eine ganze Generation prägten.",
            descFr = "Cette symphonie de démarrage qui donne des frissons, les précieux blocs de carte mémoire et les nuits blanches qui ont marqué une génération.",
            descJa = "鳥肌が立つ起動音、大切なメモリーカードのブロック、一時代を築いた深夜の熱戦。",
            descIt = "Quella sinfonia d'avvio da brividi, i preziosi blocchi della Memory Card e le nottate che hanno definito una generazione.",
            year = 1994,
            maker = "Sony"
        ),
        ConsoleInfo(
            id = "psp",
            name = "PlayStation Portable",
            trName = "PlayStation Portable",
            shortName = "PSP",
            color = 0xFF0F766E,
            glyph = "handheld",
            extensions = listOf("iso", "cso", "pbp", "chd"),
            libretroSystem = "Sony_-_PlayStation_Portable",
            cores = listOf("ppsspp"),
            descEn = "Console-grade worlds in your jacket pocket: the gentle whirr of spinning UMDs, bus-window rides, and a glossy widescreen ahead of its time.",
            descTr = "Dönen UMD diskinin o tanıdık sesi, yağmurlu otobüs camları ve çağının ötesinde parlak geniş ekranıyla cepte tam bir konsol.",
            descEs = "Mundos de sobremesa en el bolsillo: el suave zumbido del disco UMD, viajes junto a la ventanilla y una pantalla panorámica adelantada a su tiempo.",
            descPtBr = "Mundos de console no bolso da jaqueta: o zumbido suave dos UMDs girando, viagens na janela do ônibus e uma tela widescreen à frente do seu tempo.",
            descDe = "Konsolenwelten in der Jackentasche: das leise Surren der UMD, Busfahrten am Fenster und ein brillanter Breitbildschirm seiner Zeit voraus.",
            descFr = "Des mondes dignes d'une console de salon dans la poche : le doux ronronnement de l'UMD, les trajets côté fenêtre et un écran large en avance sur son temps.",
            descJa = "ジャケットのポケットに据え置き級の世界。UMDが回る小さな音、バスの窓辺、時代を先取りした美しいワイド画面。",
            descIt = "Mondi da console fissa in tasca: il ronzio del disco UMD, i viaggi al finestrino e uno schermo widescreen avanti sui tempi.",
            year = 2004,
            maker = "Sony"
        ),
        ConsoleInfo(
            id = "neogeo",
            name = "Neo Geo",
            trName = "Neo Geo",
            shortName = "NEOGEO",
            color = 0xFFEAB308,
            glyph = "neogeo",
            extensions = listOf("neo"),
            libretroSystem = "SNK_-_Neo_Geo",
            cores = listOf("geolith"),
            descEn = "The clink of fresh arcade tokens, thunderous 24-bit sprites, and the fierce thrill of crowds gathering behind the cabinet.",
            descTr = "Makineye atılan jetonun o tatlı şıngırtısı, dev piksel dövüşçüler ve atari salonunda arkanda toplanan kalabalığın heyecanı.",
            descEs = "El tintineo de las monedas, sprites gigantes de 24 bits y la emoción de tener a todo el salón arcade mirando tu partida.",
            descPtBr = "O tilintar das fichas no fliperama, sprites gigantes de 24 bits e a emoção da galera reunida atrás da máquina.",
            descDe = "Das Klimpern frischer Arcade-Münzen, gewaltige 24-Bit-Sprites und der Nervenkitzel, wenn sich Zuschauer hinter dem Automaten versammeln.",
            descFr = "Le tintement des jetons d'arcade, des sprites 24 bits gigantesques et le frisson de la foule massée derrière la borne.",
            descJa = "ゲームセンターに響くコインの音、圧倒的な24ビットの巨大ドット絵、筐体の後ろに人だかりができる熱気。",
            descIt = "Il tintinnio dei gettoni in sala giochi, enormi sprite a 24 bit e il brivido della folla radunata dietro al cabinato.",
            year = 1990,
            maker = "SNK"
        )
    )

    private val byId = consoles.associateBy { it.id }

    fun get(id: String?): ConsoleInfo? = byId[id]

    /** One card can span several libretro thumbnail repositories, chosen by the ROM extension. */
    fun thumbnailSystem(consoleId: String, fileName: String): String? {
        val console = get(consoleId) ?: return null
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (console.id) {
            "genesis" -> when (ext) {
                "sms" -> "Sega_-_Master_System_-_Mark_III"
                "gg" -> "Sega_-_Game_Gear"
                "sg" -> "Sega_-_SG-1000"
                else -> console.libretroSystem
            }
            "gb" -> if (ext == "gbc") "Nintendo_-_Game_Boy_Color" else console.libretroSystem
            else -> console.libretroSystem
        }
    }

    /** Applies the player's carousel order; custom ids keep their saved rank, unknowns follow. */
    fun sortSystems(
        systems: List<ConsoleInfo>,
        mode: String,
        customOrder: List<String>,
        counts: Map<String, Int>,
        isTr: Boolean
    ): List<ConsoleInfo> {
        val originalRank = systems.withIndex().associate { it.value.id to it.index }
        fun nameOf(system: ConsoleInfo) = system.localizedName(isTr).lowercase()
        return when (mode) {
            SettingsData.CONSOLE_SORT_COUNT ->
                systems.sortedWith(compareByDescending<ConsoleInfo> { counts[it.id] ?: 0 }.thenBy(::nameOf))
            SettingsData.CONSOLE_SORT_NAME -> systems.sortedBy(::nameOf)
            SettingsData.CONSOLE_SORT_CUSTOM -> {
                if (customOrder.isEmpty()) systems
                else {
                    val rank = customOrder.withIndex().associate { it.value to it.index }
                    systems.sortedWith(
                        compareBy<ConsoleInfo> { rank[it.id] ?: Int.MAX_VALUE }
                            .thenBy { originalRank[it.id] ?: 0 }
                    )
                }
            }
            else -> systems.sortedWith(
                compareBy<ConsoleInfo> { if (it.year > 0) it.year else Int.MAX_VALUE }.thenBy(::nameOf)
            )
        }
    }

    val discExtensions: Set<String> = setOf("iso", "chd", "pbp", "cue", "gdi", "cdi", "cso", "m3u")
    val archiveExtensions: Set<String> = setOf("zip", "7z")
    val programExtensions: Set<String> = setOf("exe")
    val genericExtensions: Set<String> = setOf("rom", "bin", "img")
    val discConsoleIds: Set<String> = setOf("ps1", "psp")
    /** Pocket systems: their screen worlds use an LCD treatment instead of a CRT tube. */
    val handheldConsoleIds: Set<String> = setOf("gb", "gba", "psp")
    fun isHandheld(id: String?): Boolean = id in handheldConsoleIds
    val allExtensions: Set<String> = consoles.flatMap { it.extensions }.toSet()
    val cartridgeExtensions: Set<String> =
        allExtensions - discExtensions - archiveExtensions - programExtensions - genericExtensions

    fun acceptsExtension(consoleId: String, ext: String): Boolean {
        val normalized = ext.trim().removePrefix(".").lowercase(Locale.ROOT)
        val console = get(consoleId) ?: return false
        return normalized in console.extensions
    }

    /** A valid folder hint wins; an unsupported id never falls through to an active family. */
    fun consoleForExtension(ext: String, hint: String? = null): ConsoleInfo? {
        val normalized = ext.trim().removePrefix(".").lowercase(Locale.ROOT)
        if (hint != null) {
            if (get(hint) == null) return null
            if (acceptsExtension(hint, normalized)) return get(hint)
        }
        // ZIP is an archive, never a game by itself; BIN requires an explicit valid console hint.
        if (normalized in genericExtensions || normalized in archiveExtensions ||
            normalized in programExtensions) return null
        return consoles.singleOrNull { normalized in it.extensions }
    }

    fun consoleForIsoHeader(header: ByteArray): ConsoleInfo? {
        if (header.size < 40 || header[0] != 1.toByte() || header[6] != 1.toByte() ||
            String(header, 1, 5, Charsets.US_ASCII) != "CD001") return null
        return when (String(header, 8, 32, Charsets.US_ASCII).trim(' ', '\u0000')) {
            "PSP GAME" -> get("psp")
            "PLAYSTATION" -> get("ps1")
            else -> null
        }
    }

    private fun normalizeAlias(value: String): String = value.lowercase(Locale.ROOT)
        .replace('_', ' ').replace(Regex("[^a-z0-9]+"), " ").trim()

    private val pathAliases: Map<String, String> = buildMap {
        fun aliases(id: String, vararg values: String) {
            values.forEach { put(normalizeAlias(it), id) }
        }
        consoles.forEach { system ->
            aliases(system.id, system.id, system.name, system.trName)
            system.libretroSystem?.let { aliases(system.id, it) }
        }
        aliases("nes", "famicom", "nintendo nes", "nintendo famicom")
        aliases("snes", "sfc", "super famicom", "nintendo snes", "super nintendo", "super nintendo entertainment system")
        aliases("n64", "nintendo 64", "nintendo n64")
        aliases("gb", "gb", "gameboy", "game boy", "nintendo gb", "nintendo game boy", "gbc", "nintendo gbc", "gameboy color", "nintendo game boy color")
        aliases("gba", "gba", "nintendo gba", "gameboy advance", "nintendo game boy advance")
        aliases("genesis", "mega drive", "megadrive", "md", "sega mega drive", "sega genesis",
            "sega mega drive genesis", "sega mega drive sega genesis", "mega drive genesis",
            "master system", "mastersystem", "sms", "sega master system", "mark iii",
            "sega master system mark iii", "game gear", "gamegear", "gg", "sega game gear",
            "sg1000", "sg 1000", "sega sg 1000")
        // The merged card is named "SEGA", but a bare Sega folder may hold Saturn or CD .bin files.
        remove("sega")
        aliases("ps1", "ps1", "psx", "sony ps1", "sony psx", "sony playstation")
        aliases("psp", "psp", "sony psp")
        aliases("neogeo", "neogeo", "neo geo", "snk neogeo", "snk neo geo", "neogeo aes", "neo geo aes", "neogeo mvs", "neo geo mvs")
    }

    private val leadingFolderDecoration = Regex("^(?:roms?|games?) ")
    private val trailingFolderDecoration = Regex(" (?:roms?|games?)$")
    // Rejection only, never aliases: a sibling/expansion must not inherit a parent system hint.
    private val unsupportedFamily = Regex(
        "(?:^| )(?:playstation ?(?:[2-5]|vita)|ps ?[2-5]|ps ?vita|" +
            "sega ?cd|mega ?cd|sega ?32x|32x|saturn|" +
            "famicom disk system|family computer disk system|fds|satellaview|sufami ?turbo|" +
            "atari ?(?:5200|7800|jaguar|lynx))(?: |$)"
    )

    /**
     * Console wording for web image searches. Full display names read best on a search engine,
     * except for merged families (GB/GBC, SEGA) where the file name picks the exact box.
     */
    fun searchLabel(consoleId: String, fileName: String): String {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        return when (consoleId) {
            "gb" -> if (extension == "gbc") "Game Boy Color" else "Game Boy"
            "genesis" -> when (extension) {
                "sms" -> "Sega Master System"
                "gg" -> "Game Gear"
                "sg" -> "Sega SG-1000"
                else -> "Sega Genesis"
            }
            "neogeo" -> "Neo Geo"
            else -> get(consoleId)?.name ?: ""
        }
    }

    /** Nearest directory alias wins; ROM/Games decorations and parentheticals like "Sega Mega Drive (Sega Genesis)" are allowed, not family substrings. */
    fun consoleHint(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val rawDirectories = path.replace('\\', '/').split('/').dropLast(1)
            .filter { it.isNotBlank() }.asReversed()
        for (rawDir in rawDirectories) {
            val directory = normalizeAlias(rawDir)
            pathAliases[directory]?.let { return it }
            if (unsupportedFamily.containsMatchIn(directory)) return null
            val trailingTrimmed = directory.replace(trailingFolderDecoration, "").trim()
            pathAliases[trailingTrimmed]?.let { return it }
            val decorated = trailingTrimmed.replace(leadingFolderDecoration, "").trim()
            pathAliases[decorated]?.let { return it }
            // Support combined folder names like "Sega Mega Drive (Sega Genesis)" or "Super Nintendo [SNES]".
            if ('(' in rawDir || '[' in rawDir) {
                val outer = normalizeAlias(rawDir.replace(Regex("[(\\[][^)\\]]*[)\\]]"), " "))
                pathAliases[outer]?.let { return it }
                val innerMatches = Regex("[(\\[]([^)\\]]+)[)\\]]").findAll(rawDir)
                for (match in innerMatches) {
                    val inner = normalizeAlias(match.groupValues[1])
                    pathAliases[inner]?.let { return it }
                }
            }
        }
        return null
    }
}
