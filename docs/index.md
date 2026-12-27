---
title: "Retrobit — Every Era. One Universe."
description: "Retro emulator for NES, SNES, PS1, PSP, N64, GBA & Sega on Android TV, Fire TV & phone. Download on Google Play or GitHub Releases, and read the EN/TR privacy policy."
---

<style>
.retrobit-showcase {
  --ink: #08111F;
  --turquoise: #36E0CD;
  --fuchsia: #FF4E9B;
  --violet: #8B78FF;
  --text: #F3F6FF;
  --muted: #C1CDE0;
  --line: #30415C;
  margin: 0 0 2rem;
  overflow: hidden;
  border: 1px solid var(--line);
  border-radius: 1.5rem;
  background: var(--ink);
  color: var(--text);
  font-family: system-ui, -apple-system, "Segoe UI", sans-serif;
}

.retrobit-showcase .retrobit-hero {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 1fr);
  align-items: center;
  gap: clamp(1.25rem, 4vw, 2.75rem);
  padding: clamp(1.25rem, 4vw, 3rem);
  background:
    radial-gradient(ellipse at top right, #8B78FF2B, transparent 58%),
    radial-gradient(ellipse at bottom left, #36E0CD1A, transparent 58%);
}

.retrobit-showcase .retrobit-brand {
  display: flex;
  align-items: center;
  gap: .625rem;
  font-size: 1rem;
  font-weight: 700;
  letter-spacing: .06em;
}

.retrobit-showcase .retrobit-icon {
  display: block;
  width: 2.75rem;
  height: auto;
  border: 1px solid var(--line);
  border-radius: .75rem;
}

.retrobit-showcase .retrobit-slogan {
  margin: 1rem 0 .75rem;
  padding: 0;
  border: 0;
  color: var(--text);
  font-size: clamp(2rem, 5.4vw, 4.125rem);
  font-weight: 800;
  line-height: 1.03;
  letter-spacing: -.045em;
}

.retrobit-showcase .retrobit-slogan span {
  display: block;
  color: var(--turquoise);
}

.retrobit-showcase .retrobit-intro {
  max-width: 36ch;
  margin: 0;
  color: var(--muted);
  font-size: clamp(1rem, 1.5vw, 1.125rem);
  line-height: 1.55;
}

.retrobit-showcase .retrobit-banner {
  display: block;
  width: 100%;
  height: auto;
  border: 1px solid var(--line);
  border-radius: 1rem;
  box-shadow: 0 1rem 2.5rem #0005;
}

.retrobit-showcase .retrobit-actions {
  display: flex;
  flex-wrap: wrap;
  gap: .5rem;
  margin-top: 1.375rem;
}

.retrobit-showcase .retrobit-button {
  display: inline-flex;
  min-height: 2.75rem;
  align-items: center;
  justify-content: center;
  gap: .5rem;
  padding: .5rem .75rem;
  border: 1px solid #647896;
  border-radius: .625rem;
  background: var(--ink);
  color: var(--text);
  font-size: .875rem;
  font-weight: 650;
  line-height: 1.25;
  text-align: center;
  text-decoration: none;
}

.retrobit-showcase .retrobit-button:hover {
  border-color: var(--turquoise);
  color: var(--turquoise);
}

.retrobit-showcase .retrobit-button:focus-visible {
  outline: 2px solid var(--turquoise);
  outline-offset: 3px;
}

.retrobit-showcase .retrobit-button.retrobit-primary {
  border-color: var(--turquoise);
  background: var(--turquoise);
  color: var(--ink);
}

.retrobit-showcase .retrobit-button.retrobit-primary:hover {
  border-color: #8BF4E7;
  background: #8BF4E7;
}

.retrobit-showcase .retrobit-social {
  display: flex;
  flex-wrap: wrap;
  gap: .5rem;
  margin-top: .625rem;
}

.retrobit-showcase .retrobit-social-btn {
  display: inline-flex;
  min-height: 2.375rem;
  align-items: center;
  justify-content: center;
  gap: .4rem;
  padding: .375rem .7rem;
  border: 1px solid #3C5070;
  border-radius: .625rem;
  background: #101C30;
  color: var(--muted);
  font-size: .8125rem;
  font-weight: 600;
  line-height: 1.2;
  text-decoration: none;
}

.retrobit-showcase .retrobit-social-btn svg {
  width: 1rem;
  height: 1rem;
  flex-shrink: 0;
}

.retrobit-showcase .retrobit-social-btn:hover {
  border-color: var(--turquoise);
  color: var(--text);
}

.retrobit-showcase .retrobit-social-btn:focus-visible {
  outline: 2px solid var(--turquoise);
  outline-offset: 2px;
}

.retrobit-showcase .retrobit-social-btn.retrobit-social-ig {
  border-color: var(--fuchsia);
  background: #FF4E9B1A;
  color: var(--text);
}

.retrobit-showcase .retrobit-social-btn.retrobit-social-ig:hover {
  border-color: #FF88BC;
  background: #FF4E9B2E;
}

.retrobit-showcase .retrobit-features {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: .75rem;
  padding: 0 clamp(1.25rem, 4vw, 3rem) clamp(1.25rem, 4vw, 2.5rem);
}

.retrobit-showcase .retrobit-card {
  --accent: var(--turquoise);
  padding: 1rem;
  border: 1px solid var(--line);
  border-radius: .875rem;
  background: #101C30;
}

.retrobit-showcase .retrobit-card:nth-child(3n + 2) { --accent: var(--violet); }
.retrobit-showcase .retrobit-card:nth-child(3n) { --accent: var(--fuchsia); }

.retrobit-showcase .retrobit-card h2 {
  margin: 0 0 .375rem;
  padding: 0 0 0 .625rem;
  border: 0;
  border-left: 3px solid var(--accent);
  color: var(--text);
  font-size: 1rem;
  font-weight: 700;
  line-height: 1.25;
}

.retrobit-showcase .retrobit-card p {
  margin: 0;
  color: var(--muted);
  font-size: .9375rem;
  line-height: 1.5;
}

#english, #türkçe { scroll-margin-top: 1rem; }

@media (max-width: 48rem) {
  .retrobit-showcase .retrobit-hero { grid-template-columns: minmax(0, 1fr); }
  .retrobit-showcase .retrobit-features { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}

@media (max-width: 34rem) {
  .retrobit-showcase .retrobit-features { grid-template-columns: minmax(0, 1fr); }
}
</style>

<div class="retrobit-showcase">
  <header class="retrobit-hero">
    <div>
      <div class="retrobit-brand">
        <img class="retrobit-icon" src="assets/retrobit-icon.png" width="1024" height="1024" alt="">
        <span>Retrobit</span>
      </div>
      <h1 id="retrobit-slogan" class="retrobit-slogan">Every Era. <span>One Universe.</span></h1>
      <p class="retrobit-intro">Nine classic consoles in one clean library with automatic cover art, Android TV D-pad navigation, and 4-player PhonePad wireless controllers. Free forever, zero ads.</p>
      <nav class="retrobit-actions" aria-label="Get Retrobit and read the privacy policy">
        <a class="retrobit-button retrobit-primary" href="https://play.google.com/store/apps/details?id=com.retrobit.app">Get it on Google Play <span aria-hidden="true">↗</span></a>
        <a class="retrobit-button" href="https://github.com/harbidenyazilim/Retrobit/releases">Fire TV &amp; APK Releases <span aria-hidden="true">↗</span></a>
        <a class="retrobit-button" href="https://github.com/harbidenyazilim/Retrobit#faq--troubleshooting">FAQ &amp; Support <span aria-hidden="true">↗</span></a>
        <a class="retrobit-button" href="#english">Privacy Policy EN</a>
        <a class="retrobit-button" href="#türkçe" lang="tr">Gizlilik Politikası TR</a>
      </nav>
      <nav class="retrobit-social" aria-label="Retrobit community links">
        <a class="retrobit-social-btn" href="https://github.com/harbidenyazilim/Retrobit" target="_blank" rel="noopener noreferrer">
          <svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M12 .5C5.65.5.5 5.65.5 12c0 5.08 3.29 9.39 7.86 10.91.58.11.79-.25.79-.56 0-.28-.01-1.02-.02-2-3.2.7-3.88-1.54-3.88-1.54-.52-1.33-1.28-1.69-1.28-1.69-1.05-.72.08-.7.08-.7 1.16.08 1.77 1.19 1.77 1.19 1.03 1.77 2.7 1.26 3.36.96.1-.75.4-1.26.73-1.55-2.55-.29-5.24-1.28-5.24-5.68 0-1.25.45-2.28 1.18-3.08-.12-.29-.51-1.46.11-3.04 0 0 .97-.31 3.17 1.18a11 11 0 0 1 5.77 0c2.2-1.49 3.17-1.18 3.17-1.18.62 1.58.23 2.75.11 3.04.74.8 1.18 1.83 1.18 3.08 0 4.41-2.69 5.39-5.26 5.67.41.36.78 1.06.78 2.14 0 1.55-.01 2.79-.01 3.17 0 .31.21.68.8.56A11.51 11.51 0 0 0 23.5 12C23.5 5.65 18.35.5 12 .5z"/></svg>
          <span>GitHub</span>
        </a>
        <a class="retrobit-social-btn retrobit-social-ig" href="https://www.instagram.com/retrobitapp/" target="_blank" rel="noopener noreferrer">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><rect x="2" y="2" width="20" height="20" rx="5" ry="5"/><path d="M16 11.37A4 4 0 1 1 12.63 8 4 4 0 0 1 16 11.37z"/><line x1="17.5" y1="6.5" x2="17.51" y2="6.5"/></svg>
          <span>Instagram @retrobitapp</span>
        </a>
        <a class="retrobit-social-btn" href="https://www.tiktok.com/@retrobitapp" target="_blank" rel="noopener noreferrer">
          <svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M19.59 6.69a4.83 4.83 0 0 1-3.77-4.25V2h-3.45v13.67a2.89 2.89 0 0 1-5.2 1.74 2.89 2.89 0 0 1 2.31-4.64 2.93 2.93 0 0 1 .88.13V9.4a6.84 6.84 0 0 0-1-.05A6.33 6.33 0 0 0 5 20.1a6.34 6.34 0 0 0 10.86-4.43v-7a8.16 8.16 0 0 0 4.77 1.52v-3.4a4.85 4.85 0 0 1-1-.1z"/></svg>
          <span>TikTok @retrobitapp</span>
        </a>
        <a class="retrobit-social-btn" href="https://www.youtube.com/@Harbidenyazilim" target="_blank" rel="noopener noreferrer">
          <svg viewBox="0 0 24 24" fill="currentColor" aria-hidden="true"><path d="M23.5 6.2a3 3 0 0 0-2.1-2.1C19.5 3.6 12 3.6 12 3.6s-7.5 0-9.4.5A3 3 0 0 0 .5 6.2 31.3 31.3 0 0 0 0 12a31.3 31.3 0 0 0 .5 5.8 3 3 0 0 0 2.1 2.1c1.9.5 9.4.5 9.4.5s7.5 0 9.4-.5a3 3 0 0 0 2.1-2.1A31.3 31.3 0 0 0 24 12a31.3 31.3 0 0 0-.5-5.8zM9.6 15.6V8.4l6.3 3.6-6.3 3.6z"/></svg>
          <span>YouTube @Harbidenyazilim</span>
        </a>
      </nav>
    </div>
    <img class="retrobit-banner" src="assets/retrobit-banner.jpeg" width="3404" height="1216" alt="">
  </header>
  <section class="retrobit-features" aria-label="Retrobit features">
    <article class="retrobit-card">
      <h2>9 Built-in Consoles</h2>
      <p>NES, SNES, N64, GB/GBC, GBA, SEGA, PS1, PSP &amp; Neo Geo with 10 bundled cores. Import ZIP, 7z, folders, or custom JSON feeds.</p>
    </article>
    <article class="retrobit-card">
      <h2>Android TV &amp; 4-Player PhonePad</h2>
      <p>Navigate with your TV remote’s D-pad, or turn up to 4 phones into wireless gamepads via Wi-Fi QR pairing or Bluetooth.</p>
    </article>
    <article class="retrobit-card">
      <h2>Shaders, Cheats &amp; Fast-Forward</h2>
      <p>CRT/LCD shaders, built-in cheat codes, up to 8× fast-forward, auto-recovery save states, Touch Studio, and ZIP save backups.</p>
    </article>
    <article class="retrobit-card">
      <h2>Zero Ads &amp; Zero Tracking</h2>
      <p>Free forever with zero ads, zero tracking SDKs, and no Retrobit account. Bring your own game backups.</p>
    </article>
    <article class="retrobit-card">
      <h2>Fire TV &amp; Android 8.0+</h2>
      <p>Available on Google Play for Android TV &amp; mobile, plus matching Universal APK releases on GitHub (Fire TV Downloader code: <strong>8270554</strong>).</p>
    </article>
    <article class="retrobit-card">
      <h2>Optional Arcade Shop</h2>
      <p>Lifetime Supporter Pack (themes, shaders, worlds, 12s live previews), Unlimited Cloud Pass, and token packs with daily free refills.</p>
    </article>
  </section>
</div>

# Retrobit Privacy Policy / Gizlilik Politikası

**Effective date / Yürürlük tarihi: 15 December 2026 / 15 Aralık 2026**

## English

Retrobit is an Android application that organizes and runs game files selected by the user. Retrobit does not include, host, sell, or provide links to game ROMs.

### Data stored on the device

Retrobit stores imported game files, library records, game metadata, playtime, save files, save-state images, settings, controller mappings and device descriptors, and access permissions granted through the Android system picker on the user's device. If the user enters an optional Supporter Pack display name, that name is also stored locally. User-created save backups are written to the device's Downloads area only when the user requests a backup.

Retrobit does not operate a developer server for these records and does not upload ROM contents, save contents, the complete library database or settings. Android cloud backup and device-to-device transfer are disabled for the app's private data.

### Network requests and third-party services

Retrobit makes network requests for game metadata and cover images. These lookups can run automatically when opening the library or after importing games; they are not limited to an explicit search action. Individual game titles, ROM-derived filenames, system names and paths derived from them are transmitted for these lookups, but the complete library database, ROM contents and save contents are not uploaded.

- Game and system names may be sent over HTTPS to Wikipedia and Wikidata to retrieve game descriptions and metadata. Wikipedia images may also be requested from Wikimedia image servers.
- Cover image paths derived from game and system names may be requested over HTTPS from the libretro-thumbnails project hosted by GitHub.
- Opening the web cover picker starts a Bing image search using the game title, the system label when available, and a box-art suffix. Searches submitted in that picker send the entered query to Microsoft Bing. Result previews and the selected cover are loaded over HTTPS from third-party image hosts identified by the search results, so those hosts also receive image requests and connection information; cleartext HTTP traffic to public hosts is blocked by Android's network security configuration.
- When the user explicitly downloads a cheat pack, Retrobit matches filenames against a bundled or cached index. It requests the selected cheat file and periodic libretro-database index updates over HTTPS from jsDelivr CDN (`data.jsdelivr.com`, `cdn.jsdelivr.net`, `fastly.jsdelivr.net`) and, as a fallback, GitHub (`api.github.com`, `raw.githubusercontent.com`). The selected request path can identify the game or cheat pack. ROM-name matching is performed locally.
- If the user adds a custom catalog feed or opens an external `.rbpack` / `retrobit://import` / `retrobit://catalog` link, Retrobit connects directly to the user-specified HTTPS address (or a user-enabled local network address) to fetch the catalog, cover previews, or selected files. Retrobit does not operate or host custom catalog servers; the privacy practices of the server chosen by the user apply.
- Optional Supporter Pack purchases are processed by Google Play Billing. On app startup, Retrobit automatically queries the `supporter_pack` product and existing Google Play purchases to determine price and restore entitlement; this does not start a payment. Google receives purchase information such as the product identifier, purchase token and order information, and processes payment information under its own terms and privacy policy. Retrobit uses the purchase response for local entitlement and acknowledgement; it stores the local entitlement state and purchase source, not payment card or bank details. Formatted price text is kept only in memory for display.
- On Google Play builds, after several completed play sessions, Retrobit may invoke the official Google Play In-App Review sheet so the user can optionally rate the app on Google Play. Review eligibility counters are stored strictly on-device; any rating or review is handled directly by Google Play under Google's privacy policy.
- Phonepad uses local Wi-Fi by default to connect a phone to Retrobit on a TV or tablet. Pairing uses a QR code or session code. The phone can discover the host on the local network or connect using its local IP address. During the session the devices exchange local addresses, session and controller identifiers, button and axis reports, and the controller layout for the current game. Retrobit does not send this traffic to a developer server or keep a history of controller inputs. The Wi-Fi packets are authenticated with the session key, but the payload is not encrypted. Bluetooth is also available. The phone can act as a Bluetooth HID gamepad for a paired host selected by the user. Button, axis and connection reports are sent to that host in real time and are not stored by Retrobit. A separate Bluetooth connection can send console and controller-layout identifiers, such as `gg`, `sms` or `gbc`, to the paired host. Device names and pairing information are handled by Android and may remain in the Android system pairing database.
- If the user launches a game in a supported external emulator, Retrobit grants that emulator temporary read access to the selected game file and sends its URI, MIME type and, for RetroArch, its absolute file path. The external emulator can therefore read the selected game file; its own privacy practices apply. If the user chooses the external RetroArch or PPSSPP store links in Settings, Android opens their Google Play store listing; Retrobit does not install them directly.
- If the user shares a generated Showcase collage, Android sends that image to the app or contact selected in the system share sheet. A user-selected personal photo used as a custom cover can be included in that collage.

These providers may receive ordinary connection information such as the device's IP address, user agent and request metadata, in addition to the game titles, system names or search queries described above. Their retention and processing are governed by their own policies; Retrobit cannot promise that third-party processing is ephemeral. Do not enter personal or confidential information in a cover search. Retrobit does not otherwise send the user's name, email address, account credentials, ROM contents or save contents in these requests.

### Accounts, advertising, and analytics

Retrobit does not create user accounts, display advertisements or add its own behavioral analytics. It does not request an advertising identifier. Retrobit adds no advertising, analytics or crash-reporting SDKs. The official Google Play Billing SDK (`com.android.billingclient:billing`) includes Google’s transport library as a transitive dependency. Even without a purchase, this library may send limited SDK and billing diagnostics to Google at `firebaselogging.googleapis.com` under Google’s privacy policy.

### Permissions

Retrobit uses internet and network-state access for the services described above, including automatic metadata and cover lookups. On older Android versions, limited storage permissions may be used to import user-selected files. Current Android versions use the system file picker. The Google Play version does not request all-files access.

### Retention and deletion

Library records, settings, controller mappings, downloaded cheat packs, custom covers and the Supporter Pack entitlement have no automatic expiration and remain until the user removes them or clears the app's data. Successful metadata entries have a logical retention period of up to 30 days with a 512-record cache limit; cheat indexes have a logical retention period of up to 30 days. Expired entries can remain physically in the cache until a later successful write or cache cleanup. The image disk cache is limited to 48–96 MB depending on device class. Temporary import files older than six hours are removed on a later app start.

Removing a game from the library removes its library record but does not delete its imported ROM or save files. The in-app cover-cache control clears cached images, not custom covers, metadata, cheat packs, ROMs or saves. Files intentionally exported to Downloads, and source game files outside Retrobit's private storage, are controlled separately by the user and may remain after uninstalling.

Some bundled emulator cores contain optional achievement, reporting or local-network code. Retrobit's normal player flow does not enable or expose those features. If such a feature is enabled by a supported configuration, the selected service or network peer may receive the relevant emulated game or connection data.

Because Retrobit has no user accounts or developer server, there is no remote account data to delete.

### Children

Retrobit is not directed to children and does not knowingly collect personal information from children.

### Changes

This policy may be updated when Retrobit's data practices change. The effective date above identifies the current version.

### Contact

Questions about this policy can be sent to **harbidenyazilim@gmail.com**.

---

## Türkçe

Retrobit, kullanıcının seçtiği oyun dosyalarını düzenleyen ve çalıştıran bir Android uygulamasıdır. Retrobit oyun ROM'u içermez, barındırmaz, satmaz veya ROM bağlantısı sunmaz.

### Cihazda saklanan veriler

Retrobit; içe aktarılan oyun dosyalarını, kütüphane kayıtlarını, oyun üst verilerini, oynama süresini, kayıt dosyalarını, durum kaydı görsellerini, ayarları, kontrolör eşlemelerini ve cihaz tanımlayıcılarını ve Android sistem dosya seçicisi aracılığıyla verilen erişim izinlerini kullanıcının cihazında saklar. Kullanıcı isteğe bağlı bir Destekçi Paketi görünen adı girdiyse bu ad da yerel olarak saklanır. Kullanıcının oluşturduğu kayıt yedekleri, yalnızca kullanıcı yedekleme istediğinde cihazın İndirilenler alanına yazılır.

Retrobit bu kayıtlar için bir geliştirici sunucusu işletmez; ROM içeriğini, kayıt içeriğini, kütüphane veritabanının tamamını veya ayarları yüklemez. Uygulamanın özel verileri için Android bulut yedekleme ve cihazdan cihaza aktarım kapalıdır.

### Ağ istekleri ve üçüncü taraf hizmetleri

Retrobit, oyun üst verileri ve kapak görselleri için ağ istekleri yapar. Bu sorgular kütüphane açılırken veya oyunlar içe aktarıldıktan sonra otomatik çalışabilir; yalnızca açık bir arama eylemiyle sınırlı değildir. Sorgularda tekil oyun adları, ROM adından türetilen dosya adları, sistem adları ve bunlardan türetilen yollar gönderilir; kütüphane veritabanının tamamı, ROM içeriği ve kayıt içeriği yüklenmez.

- Oyun açıklamalarını ve üst verilerini almak için oyun ve sistem adları HTTPS üzerinden Wikipedia ve Wikidata'ya gönderilebilir. Wikipedia görselleri Wikimedia görsel sunucularından da istenebilir.
- Oyun ve sistem adlarından türetilen kapak görseli yolları, HTTPS üzerinden GitHub'da barındırılan libretro-thumbnails projesinden istenebilir.
- Web kapak seçicisini açmak, oyun adı, varsa sistem etiketi ve `box art` ifadesiyle bir Bing görsel araması başlatır. Bu seçicide yapılan aramalar, girilen sorguyu Microsoft Bing'e gönderir. Sonuç önizlemeleri ve seçilen kapak, arama sonuçlarının işaret ettiği üçüncü taraf görsel sunucularından HTTPS üzerinden yüklenir; bu sunucular da görsel isteğini ve bağlantı bilgilerini alır. Genel internet adreslerine şifresiz HTTP bağlantıları Android ağ güvenliği yapılandırmasıyla engellenir.
- Kullanıcı açıkça bir hile paketi indirdiğinde Retrobit, dosya adlarını uygulamadaki veya önbellekteki dizinle eşleştirir. Seçilen hile dosyasını ve dönemsel libretro-database dizin güncellemelerini HTTPS üzerinden önce jsDelivr CDN (`data.jsdelivr.com`, `cdn.jsdelivr.net`, `fastly.jsdelivr.net`), yedek olarak da GitHub (`api.github.com`, `raw.githubusercontent.com`) üzerinden ister. Seçilen istek yolu oyunu veya hile paketini belirleyebilir. ROM adıyla eşleştirme yerel olarak yapılır.
- Kullanıcı özel bir katalog kaynağı eklerse veya harici bir `.rbpack` / `retrobit://import` / `retrobit://catalog` bağlantısı açarsa Retrobit, kataloğu, kapak önizlemelerini veya seçilen dosyaları almak için doğrudan kullanıcının belirttiği HTTPS adresine (veya kullanıcı izin verdiyse yerel ağ adresine) bağlanır. Retrobit özel katalog sunucusu işletmez veya barındırmaz; kullanıcının seçtiği sunucunun kendi gizlilik uygulamaları geçerlidir.
- İsteğe bağlı Destekçi Paketi satın alımları Google Play Billing tarafından işlenir. Uygulama başlangıcında Retrobit, fiyatı ve mevcut hakkı belirlemek için `supporter_pack` ürününü ve Google Play satın alımlarını otomatik sorgular; bu sorgu ödeme başlatmaz. Google, ürün kimliği, satın alma belirteci ve sipariş bilgisi gibi satın alma verilerini alır; ödeme bilgilerini kendi koşulları ve gizlilik politikası kapsamında işler. Retrobit satın alma yanıtını yerel hak ve onay işlemi için kullanır; ödeme kartı veya banka bilgileri yerine yerel hak durumunu ve satın alma kaynağını saklar. Biçimlendirilmiş fiyat metni yalnızca ekranda göstermek için bellekte tutulur.
- Google Play sürümlerinde, birkaç tamamlanmış oyun oturumunun ardından Retrobit, kullanıcının uygulamayı isteğe bağlı olarak Google Play'de puanlayabilmesi için resmî Google Play Uygulama İçi Değerlendirme (In-App Review) ekranını açabilir. Uygunluk sayaçları yalnızca cihazda tutulur; puan ve yorumlar doğrudan Google Play tarafından kendi gizlilik politikası kapsamında işlenir.
- Phonepad varsayılan olarak telefonu TV veya tabletteki Retrobit’e yerel Wi-Fi üzerinden bağlar. Eşleştirme için QR kodu veya oturum kodu kullanılır. Telefon ana cihazı yerel ağda bulabilir veya yerel IP adresiyle bağlanabilir. Oturumda cihazlar yerel adresleri, oturum ve kumanda tanımlayıcılarını, düğme ve eksen girdilerini ve geçerli oyunun kumanda düzenini paylaşır. Retrobit bu trafiği bir geliştirici sunucusuna göndermez ve kumanda girdilerinin geçmişini tutmaz. Wi-Fi paketleri oturum anahtarıyla doğrulanır, paket içeriği şifrelenmez. Bluetooth da kullanılabilir. Telefon, kullanıcının seçtiği eşleşmiş ana cihaz için Bluetooth HID oyun kolu olarak çalışabilir. Düğme, eksen ve bağlantı raporları gerçek zamanlı olarak bu ana cihaza gönderilir ve Retrobit tarafından saklanmaz. Ayrı bir Bluetooth bağlantısı, eşleşmiş ana cihaza `gg`, `sms` veya `gbc` gibi konsol ve kontrolör düzeni tanımlayıcılarını gönderebilir. Cihaz adları ve eşleşme bilgileri Android tarafından yönetilir ve Android sistem eşleşme veritabanında kalabilir.
- Kullanıcı bir oyunu desteklenen harici bir emülatörde açarsa Retrobit, bu emülatöre seçilen oyun dosyası için geçici okuma erişimi verir; URI, MIME türü ve RetroArch için dosyanın mutlak yolu gönderilir. Harici emülatör seçilen oyun dosyasını okuyabilir; kendi gizlilik uygulamaları geçerlidir. Kullanıcı Ayarlar'daki harici RetroArch veya PPSSPP mağaza bağlantılarını seçerse Android, bu uygulamaların Google Play sayfasını açar; Retrobit bu uygulamaları doğrudan kurmaz.
- Kullanıcı oluşturulan bir Vitrin kolajını paylaşırsa Android, bu görseli sistem paylaşım sayfasında seçilen uygulamaya veya kişiye gönderir. Özel kapak olarak kullanılan kullanıcı seçimi kişisel fotoğraf bu kolaja dahil edilebilir.

Bu hizmet sağlayıcıları, yukarıda belirtilen oyun/sistem adları ve arama sorgularının yanında cihazın IP adresi, kullanıcı aracısı ve istek üst verileri gibi olağan bağlantı bilgilerini alabilir. Saklama ve işleme süreleri kendi politikalarına bağlıdır; Retrobit üçüncü taraf işlemenin geçici olduğunu garanti edemez. Kapak aramasına kişisel veya gizli bilgi girmeyin. Retrobit bu sorgular dışında kullanıcının adını, e-posta adresini, hesap bilgilerini, ROM içeriğini veya kayıt içeriğini göndermez.

### Hesaplar, reklam ve analiz

Retrobit kullanıcı hesabı oluşturmaz, reklam göstermez veya kendi davranış analizi sistemini eklemez. Reklam kimliği istemez. Retrobit reklam, analiz veya çökme raporlama SDK’sı eklemez. Resmî Google Play Billing SDK’sı (`com.android.billingclient:billing`), dolaylı bağımlılık olarak Google’ın veri aktarım kitaplığını içerir. Satın alma yapılmasa bile bu kitaplık, SDK ve faturalandırmayla ilgili sınırlı tanılama verilerini Google’ın gizlilik politikası kapsamında `firebaselogging.googleapis.com` adresine gönderebilir.

### İzinler

Retrobit, otomatik üst veri ve kapak sorguları dahil yukarıda açıklanan hizmetler için internet ve ağ durumu erişimini kullanır. Eski Android sürümlerinde kullanıcı tarafından seçilen dosyaları içe aktarmak için sınırlı depolama izinleri kullanılabilir. Güncel Android sürümlerinde sistem dosya seçicisi kullanılır. Google Play sürümü tüm dosyalara erişim izni istemez.

### Saklama ve silme

Kütüphane kayıtlarının, ayarların, kontrolör eşlemelerinin, indirilen hile paketlerinin, özel kapakların ve Destekçi Paketi hakkının otomatik sona erme süresi yoktur; kullanıcı kaldırana veya uygulama verilerini temizleyene kadar kalır. Başarılı üst verisi kayıtlarının mantıksal saklama süresi en fazla 30 gün ve 512 kayıt sınırıdır; hile dizinlerinin mantıksal saklama süresi en fazla 30 gündür. Süresi dolan kayıtlar, sonraki başarılı yazma veya önbellek temizliğine kadar fiziksel olarak önbellekte kalabilir. Görsel disk önbelleği cihaz sınıfına bağlı olarak 48–96 MB ile sınırlıdır. Altı saatten eski geçici içe aktarma dosyaları sonraki uygulama başlangıcında silinir.

Bir oyunu kütüphaneden kaldırmak kütüphane kaydını siler; içe aktarılan ROM veya kayıt dosyalarını silmez. Uygulama içi kapak önbelleği denetimi yalnızca önbelleğe alınmış görselleri temizler; özel kapakları, üst verileri, hile paketlerini, ROM'ları veya kayıtları silmez. İndirilenler alanına özellikle dışa aktarılan dosyalar ve Retrobit'in özel depolaması dışındaki kaynak oyun dosyaları kullanıcının denetimindedir ve uygulama kaldırıldıktan sonra kalabilir.

Bazı paketlenmiş emülatör çekirdekleri isteğe bağlı başarım, raporlama veya yerel ağ kodu içerir. Retrobit'in normal oynatıcı akışı bu özellikleri etkinleştirmez veya sunmaz. Desteklenen bir yapılandırmayla bu özelliklerden biri etkinleştirilirse ilgili hizmet veya ağ eşi, gereken emüle edilmiş oyun veya bağlantı verisini alabilir.

Retrobit kullanıcı hesabı veya geliştirici sunucusu kullanmadığı için silinecek uzak hesap verisi yoktur.

### Çocuklar

Retrobit çocuklara yönelik değildir ve çocuklardan bilerek kişisel bilgi toplamaz.

### Değişiklikler

Retrobit'in veri uygulamaları değiştiğinde bu politika güncellenebilir. Yukarıdaki yürürlük tarihi geçerli sürümü belirtir.

### İletişim

Bu politikayla ilgili sorular **harbidenyazilim@gmail.com** adresine gönderilebilir.
