# Retrobit Privacy Policy / Gizlilik Politikası

**Effective date / Yürürlük tarihi: 30 November 2026 / 30 Kasım 2026**

## English

Retrobit is an Android application that organizes and runs game files selected by the user. Retrobit does not include, host, sell, or provide links to game ROMs.

### Data stored on the device

Retrobit stores imported game files, library records, game metadata, playtime, save files, save-state images, settings, controller mappings and device descriptors, and access permissions granted through the Android system picker on the user's device. If the user enters an optional Supporter Pack display name, that name is also stored locally. User-created save backups are written to the device's Downloads area only when the user requests a backup.

Retrobit does not operate a developer server for these records and does not upload ROM contents, save contents, the complete library database or settings. Android cloud backup and device-to-device transfer are disabled for the app's private data.

### Network requests and third-party services

Retrobit makes network requests for game metadata and cover images. These lookups can run automatically when opening the library or after importing games; they are not limited to an explicit search action. Individual game titles, ROM-derived filenames, system names and paths derived from them are transmitted for these lookups, but the complete library database, ROM contents and save contents are not uploaded.

- Game and system names may be sent over HTTPS to Wikipedia and Wikidata to retrieve game descriptions and metadata. Wikipedia images may also be requested from Wikimedia image servers.
- Cover image paths derived from game and system names may be requested over HTTPS from the libretro-thumbnails project hosted by GitHub.
- Opening the web cover picker starts a Bing image search using the game title, the system label when available, and a box-art suffix. Searches submitted in that picker send the entered query to Microsoft Bing. Result previews and the selected cover are loaded from third-party image hosts identified by the search results, so those hosts also receive image requests and connection information. Results can reference HTTP or HTTPS addresses; Android network-security restrictions apply.
- When the user explicitly downloads a cheat pack, Retrobit requests the libretro-database index and selected cheat file from GitHub. The selected request path can identify the game or cheat pack. ROM-name matching is performed locally.
- Optional Supporter Pack purchases are processed by Google Play Billing. On app startup, Retrobit automatically queries the `supporter_pack` product and existing Google Play purchases to determine price and restore entitlement; this does not start a payment. Google receives purchase information such as the product identifier, purchase token and order information, and processes payment information under its own terms and privacy policy. Retrobit uses the purchase response for local entitlement and acknowledgement; it stores the local entitlement state and purchase source, not payment card or bank details. Formatted price text is kept only in memory for display.
- Phonepad uses local Wi-Fi by default to connect a phone to Retrobit on a TV or tablet. Pairing uses a QR code or session code. The phone can discover the host on the local network or connect using its local IP address. During the session the devices exchange local addresses, session and controller identifiers, button and axis reports, and the controller layout for the current game. Retrobit does not send this traffic to a developer server or keep a history of controller inputs. The Wi-Fi packets are authenticated with the session key, but the payload is not encrypted. Bluetooth is also available. The phone can act as a Bluetooth HID gamepad for a paired host selected by the user. Button, axis and connection reports are sent to that host in real time and are not stored by Retrobit. A separate Bluetooth connection can send console and controller-layout identifiers, such as `gg`, `sms` or `gbc`, to the paired host. Device names and pairing information are handled by Android and may remain in the Android system pairing database.
- If the user launches a game in a supported external emulator, Retrobit grants that emulator temporary read access to the selected game file and sends its URI, MIME type and, for RetroArch, its absolute file path. The external emulator can therefore read the selected game file; its own privacy practices apply. If the user chooses the external RetroArch option in Settings, Android opens its Google Play store listing; Retrobit does not install it directly.
- If the user shares a generated Showcase collage, Android sends that image to the app or contact selected in the system share sheet. A user-selected personal photo used as a custom cover can be included in that collage.

These providers may receive ordinary connection information such as the device's IP address, user agent and request metadata, in addition to the game titles, system names or search queries described above. Their retention and processing are governed by their own policies; Retrobit cannot promise that third-party processing is ephemeral. Do not enter personal or confidential information in a cover search. Retrobit does not otherwise send the user's name, email address, account credentials, ROM contents or save contents in these requests.

### Accounts, advertising, and analytics

Retrobit does not create user accounts, display advertisements or add its own behavioral analytics. It does not request an advertising identifier. Google Play Billing is a third-party SDK and its processing is subject to Google's policies.

### Permissions

Retrobit uses internet and network-state access for the services described above, including automatic metadata and cover lookups. On older Android versions, limited storage permissions may be used to import user-selected files. Current Android versions use the system file picker. The Google Play version does not request all-files access.

### Retention and deletion

Library records, settings, controller mappings, downloaded cheat packs, custom covers and the Supporter Pack entitlement have no automatic expiration and remain until the user removes them or clears the app's data. Successful metadata entries have a logical retention period of up to 30 days with a 512-record cache limit; cheat indexes have a logical retention period of up to 30 days. Expired entries can remain physically in the cache until a later successful write or cache cleanup. The image disk cache is limited to 10–250 MB depending on available storage. Temporary import files older than six hours are removed on a later app start.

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
- Web kapak seçicisini açmak, oyun adı, varsa sistem etiketi ve `box art` ifadesiyle bir Bing görsel araması başlatır. Bu seçicide yapılan aramalar, girilen sorguyu Microsoft Bing'e gönderir. Sonuç önizlemeleri ve seçilen kapak, arama sonuçlarının işaret ettiği üçüncü taraf görsel sunucularından yüklenir; bu sunucular da görsel isteğini ve bağlantı bilgilerini alır. Sonuçlar HTTP veya HTTPS adreslerine başvurabilir; Android ağ güvenliği kısıtlamaları uygulanır.
- Kullanıcı açıkça bir hile paketi indirdiğinde Retrobit, GitHub'dan libretro-database dizinini ve seçilen hile dosyasını ister. Seçilen istek yolu oyunu veya hile paketini belirleyebilir. ROM adıyla eşleştirme yerel olarak yapılır.
- İsteğe bağlı Destekçi Paketi satın alımları Google Play Billing tarafından işlenir. Uygulama başlangıcında Retrobit, fiyatı ve mevcut hakkı belirlemek için `supporter_pack` ürününü ve Google Play satın alımlarını otomatik sorgular; bu sorgu ödeme başlatmaz. Google, ürün kimliği, satın alma belirteci ve sipariş bilgisi gibi satın alma verilerini alır; ödeme bilgilerini kendi koşulları ve gizlilik politikası kapsamında işler. Retrobit satın alma yanıtını yerel hak ve onay işlemi için kullanır; ödeme kartı veya banka bilgileri yerine yerel hak durumunu ve satın alma kaynağını saklar. Biçimlendirilmiş fiyat metni yalnızca ekranda göstermek için bellekte tutulur.
- Phonepad varsayılan olarak telefonu TV veya tabletteki Retrobit’e yerel Wi-Fi üzerinden bağlar. Eşleştirme için QR kodu veya oturum kodu kullanılır. Telefon ana cihazı yerel ağda bulabilir veya yerel IP adresiyle bağlanabilir. Oturumda cihazlar yerel adresleri, oturum ve kumanda tanımlayıcılarını, düğme ve eksen girdilerini ve geçerli oyunun kumanda düzenini paylaşır. Retrobit bu trafiği bir geliştirici sunucusuna göndermez ve kumanda girdilerinin geçmişini tutmaz. Wi-Fi paketleri oturum anahtarıyla doğrulanır, paket içeriği şifrelenmez. Bluetooth da kullanılabilir. Telefon, kullanıcının seçtiği eşleşmiş ana cihaz için Bluetooth HID oyun kolu olarak çalışabilir. Düğme, eksen ve bağlantı raporları gerçek zamanlı olarak bu ana cihaza gönderilir ve Retrobit tarafından saklanmaz. Ayrı bir Bluetooth bağlantısı, eşleşmiş ana cihaza `gg`, `sms` veya `gbc` gibi konsol ve kontrolör düzeni tanımlayıcılarını gönderebilir. Cihaz adları ve eşleşme bilgileri Android tarafından yönetilir ve Android sistem eşleşme veritabanında kalabilir.
- Kullanıcı bir oyunu desteklenen harici bir emülatörde açarsa Retrobit, bu emülatöre seçilen oyun dosyası için geçici okuma erişimi verir; URI, MIME türü ve RetroArch için dosyanın mutlak yolu gönderilir. Harici emülatör seçilen oyun dosyasını okuyabilir; kendi gizlilik uygulamaları geçerlidir. Kullanıcı Ayarlar'daki harici RetroArch seçeneğini seçerse Android, uygulamanın Google Play mağaza sayfasını açar; Retrobit bu uygulamayı doğrudan kurmaz.
- Kullanıcı oluşturulan bir Vitrin kolajını paylaşırsa Android, bu görseli sistem paylaşım sayfasında seçilen uygulamaya veya kişiye gönderir. Özel kapak olarak kullanılan kullanıcı seçimi kişisel fotoğraf bu kolaja dahil edilebilir.

Bu hizmet sağlayıcıları, yukarıda belirtilen oyun/sistem adları ve arama sorgularının yanında cihazın IP adresi, kullanıcı aracısı ve istek üst verileri gibi olağan bağlantı bilgilerini alabilir. Saklama ve işleme süreleri kendi politikalarına bağlıdır; Retrobit üçüncü taraf işlemenin geçici olduğunu garanti edemez. Kapak aramasına kişisel veya gizli bilgi girmeyin. Retrobit bu sorgular dışında kullanıcının adını, e-posta adresini, hesap bilgilerini, ROM içeriğini veya kayıt içeriğini göndermez.

### Hesaplar, reklam ve analiz

Retrobit kullanıcı hesabı oluşturmaz, reklam göstermez veya kendi davranış analizi sistemini eklemez. Reklam kimliği istemez. Google Play Billing üçüncü taraf SDK'sıdır ve işlemesi Google'ın politikalarına tabidir.

### İzinler

Retrobit, otomatik üst veri ve kapak sorguları dahil yukarıda açıklanan hizmetler için internet ve ağ durumu erişimini kullanır. Eski Android sürümlerinde kullanıcı tarafından seçilen dosyaları içe aktarmak için sınırlı depolama izinleri kullanılabilir. Güncel Android sürümlerinde sistem dosya seçicisi kullanılır. Google Play sürümü tüm dosyalara erişim izni istemez.

### Saklama ve silme

Kütüphane kayıtlarının, ayarların, kontrolör eşlemelerinin, indirilen hile paketlerinin, özel kapakların ve Destekçi Paketi hakkının otomatik sona erme süresi yoktur; kullanıcı kaldırana veya uygulama verilerini temizleyene kadar kalır. Başarılı üst verisi kayıtlarının mantıksal saklama süresi en fazla 30 gün ve 512 kayıt sınırıdır; hile dizinlerinin mantıksal saklama süresi en fazla 30 gündür. Süresi dolan kayıtlar, sonraki başarılı yazma veya önbellek temizliğine kadar fiziksel olarak önbellekte kalabilir. Görsel disk önbelleği kullanılabilir depolamaya bağlı olarak 10–250 MB ile sınırlıdır. Altı saatten eski geçici içe aktarma dosyaları sonraki uygulama başlangıcında silinir.

Bir oyunu kütüphaneden kaldırmak kütüphane kaydını siler; içe aktarılan ROM veya kayıt dosyalarını silmez. Uygulama içi kapak önbelleği denetimi yalnızca önbelleğe alınmış görselleri temizler; özel kapakları, üst verileri, hile paketlerini, ROM'ları veya kayıtları silmez. İndirilenler alanına özellikle dışa aktarılan dosyalar ve Retrobit'in özel depolaması dışındaki kaynak oyun dosyaları kullanıcının denetimindedir ve uygulama kaldırıldıktan sonra kalabilir.

Bazı paketlenmiş emülatör çekirdekleri isteğe bağlı başarım, raporlama veya yerel ağ kodu içerir. Retrobit'in normal oynatıcı akışı bu özellikleri etkinleştirmez veya sunmaz. Desteklenen bir yapılandırmayla bu özelliklerden biri etkinleştirilirse ilgili hizmet veya ağ eşi, gereken emüle edilmiş oyun veya bağlantı verisini alabilir.

Retrobit kullanıcı hesabı veya geliştirici sunucusu kullanmadığı için silinecek uzak hesap verisi yoktur.

### Çocuklar

Retrobit çocuklara yönelik değildir ve çocuklardan bilerek kişisel bilgi toplamaz.

### Değişiklikler

Retrobit'in veri uygulamaları değiştiğinde bu politika güncellenebilir. Yukarıdaki yürürlük tarihi geçerli sürümü belirtir.

### İletişim

Bu politikayla ilgili sorular **harbidenyazilim@gmail.com** adresine gönderilebilir.
