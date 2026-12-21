# Retrobit sürüm optimizasyonu

Bu belge performans değişikliklerini karşılaştırılabilir biçimde hazırlamak, ölçmek ve paketlemek için kullanılır. Geçmiş sürüm sonuçları ve sınırlamalar [DEVELOPMENT.md](DEVELOPMENT.md) dosyasındadır.

## Sürüme göre çalışma

| Sürüm veya değişiklik | Karşılaştırma | Öncelikli doğrulama |
|---|---|---|
| Küçük Android yaması | Aynı varyant ve ABI’de son kabul edilen sürüm ile aday | Etkilenen ekran, hata yolu, eski kütüphaneden yükseltme |
| Açılış, arayüz veya bellek iyileştirmesi | Aynı uygulama verisiyle ve ART derleme durumuyla iki küçültülmüş Play test APK’sı | Mi Box’ta TV odağı ve çizim, MuMu’da portre ve kısa yatay düzen, açılış ve arka plandan dönüş |
| İçe aktarma, katalog veya kapak değişikliği | Aynı arşiv, katalog sorgusu, veri kümesi, önbellek ve ağ koşulları | MuMu’da ilk ve yinelenen ZIP, toplu ilerleme, çevrimdışı/yeniden deneme, kapak ve liste konumu |
| Native çekirdek veya grafik değişikliği | Aynı oyun sahnesi, çekirdek seçenekleri, görüntü modu, ses ve ABI | Mi Box’ta gerçek yüzey ve ses, gerekirse fiziksel ARM64, MuMu’da x86_64 işlev kontrolü |
| Mağaza adayı | Son mağaza sürümünün üretime denk derlemesi ile imzalanacak aday | Release lint, R8 ve profil, ABI, imza, uygulama kimliği, APK/AAB boyutu ve eski kayıtlarla açılış |
| Yalnız web katalog verisi | Önceki ve yeni `featured-games.json` aynı katalog anlık görüntüsünde | Tüm oyunlar, her konsol, sayfalama, başlangıç paketleri ve mobil/TV web yerleşimi |

## 1. Karşılaştırmayı sabitle

1. Referans ve adayın Git revizyonunu, `versionName`, `versionCode`, varyant, paket kimliği, APK SHA-256 ve ABI’sini kaydet. Cihazın Android sürümünü, yenileme hızını, termal durumunu ve ART derleme durumunu not et. Kütüphane boyutu, tema, filtre ve önbellek iki koşuda eşleşsin.
2. Test kütüphanesini üretim verisinden ayrı tut. Kullanıcı kurulumunu güncellemeye yetki verildiğinde kayıt ve durum dosyalarının SHA-256 listelerini önce ve sonra karşılaştır. Temiz başlangıç gerektiğinde boş bir QA paketi kullan. Uygulama verisini silme ve kaldırma işlemlerinde çalışma alanının yetki kuralları geçerlidir.
3. Soğuk, sıcak ve ilk kurulum senaryolarını ayrı kaydet. Donanım ve iş yükü izin verdiğinde en az üç eş koşuyu AB, BA, AB sırasıyla tekrarla. İlk etkileşimdeki takılmayı ayrı satırda göster. Aykırı ölçümleri hata nedeni veya ortam koşuluyla beraber kaydet. MuMu açıkken aynı bilgisayarda R8, Gradle veya yoğun arka plan işi çalıştırma.
4. Katalog listesi, oyun içi emülasyon, kapak yükleme ve ROM hazırlama için ayrı sayaçlar tut. Süre iyileşmesini `(önce - sonra) / önce`, hız oranını `önce / sonra` ile hesapla. Geciken kare oranı, geciken kare/tuş, p50 ve p95 birlikte raporlansın.

## 2. Ölçüm akışı

Cihaz ve paket kimliğini açıkça seç. Aşağıdaki PowerShell örneği bir tur içindir. ADB’nin SDK’dan erişilebilir olması, hedefin bağlı olması ve test APK’sının zaten kurulu olması gerekir.

```powershell
$serial = Read-Host 'ADB hedefi'
$pkg = Read-Host 'Test paket kimliği'
$activity = (adb -s $serial shell cmd package resolve-activity --brief $pkg | Select-Object -Last 1).Trim()
if (!$activity -or !$activity.StartsWith("$pkg/")) { throw 'Ana etkinlik bulunamadı' }
adb -s $serial shell am start -S -W -n $activity
adb -s $serial shell dumpsys gfxinfo $pkg reset
```

Belirlediğin hareket dizisini iki sürüme de uygula. TV referans dizisinde Mini Oyunlar’dan 5 sağ ve 5 sol hareket iki defa uygulandı. Normal seride tuşlar arasında 250 ms beklendi. 90 ms’lik hızlı seri ayrı tutuldu. Son hareketten sonra kare ve bellek verilerini al.

```powershell
adb -s $serial shell dumpsys gfxinfo $pkg framestats > build-logs/aday-ui-01.txt
adb -s $serial shell dumpsys meminfo $pkg
adb -s $serial shell dumpsys thermalservice
adb -s $serial shell dumpsys activity exit-info $pkg
python tools/tv-frame-stats.py build-logs/aday-ui-01.txt
```

- `am start -W` ilk görüntüyü ölçmek için kullanılır. İlk işlevsel ekranı ayrıca işaretle. Macrobenchmark eklenirse başlangıç ve kare metriklerini ayrıştır ve ART derleme modunu her iki örnek için eşitle. [Android Baseline Profile ölçümü](https://developer.android.com/topic/performance/baselineprofiles/measure-baselineprofile) · [Android Macrobenchmark](https://developer.android.com/topic/performance/benchmarking/macrobenchmark-overview)
- `gfxinfo` Compose/ana arayüzü izler. Oyun yüzeyi için SurfaceFlinger sunum aralıklarını, çekirdek kare hedefini ve görünür pikseli birlikte incele. 50 Hz ve 60 Hz örneklerini kendi hedefleriyle karşılaştır.
- Perfetto ile ana iş parçacığı, Choreographer, semantik, yerleşim, RenderThread ve SwapBuffers sürelerine bak. Erişilebilirlik, ses veya görsel kalite ayarlarını değiştirirsen bunu ayrı bir deney olarak kaydet. Birbirini kapsayan dilimleri toplama.
- `tools/tv-frame-stats.py` kısa turda beklenen hareket sayısını ve tek pencereyi doğrular. Hızlı tuşlar aynı zaman kümesine düşerse Android’in ham sayaçlarını kullan. `tools/perf-sample.sh` için `ADB` ve `SERIAL` değerlerini kendi ortama göre ver. RSS, PSS ve anlık CPU’yu farklı metrikler olarak raporla.
- PhonePad için eşleşme, basma/bırakma ve kesintiden dönüşü doğrula. SRAM’e kadar tuş ölçümü, fiziksel kumandadan panele toplam gecikmeden ayrı tutulur. AudioFlinger tampon değerlerini uçtan uca ses gecikmesine çevirmeden raporla.

## 3. Darboğaza göre değiştir

- **TV ve Compose**. Karuselde tek kaydırma sahibi kullan. Odak, seçili kart ve erişilebilirlik bilgisini aynı karede hizala. Ölçümde görüntü çözme veya çizim öne çıkarsa küçük statik varlıklardan başla. Mini Oyunlar giriş ve çıkışı, ilk D-pad adımı, çevrimde son kart, başlıktan dönüş ve dolu kütüphane yerleşimi regresyon senaryolarıdır.
- **Açılış ve ART**. Ayarları bir kez yayınla, yalnız gerekli bileşenleri açılışta oluştur ve pahalı kapak/çekirdek işini ilk etkileşimli kare sonrasına al. Profil değiştiğinde `app/src/main/baseline-prof.txt` girişlerini, birleştirilmiş profili ve APK içindeki ikili çıktıyı kontrol et. `tools/launcher-profile.py` yalnız uyumlu profil dökümleriyle kullanılır. Profil etkisini ölçerken R8 ve uygulama davranışını aynı tut.
- **Depolama ve hile**. Önce kesin başlık eşleşmesi, sonra sistem ve disk ayrımlı adaylar. Toplu SQLite yazımını tek deyimle sürdür. Çakışma, iptal, düşük alan, yinelenen ZIP ve arşiv içi dosya adı senaryolarını kapsa. `cheat_paths.zip` güncellenecekse üretim betiğini ve önbelleği beraber doğrula.
- **ROM aktarımı ve kapak**. Küçük dosya, büyük düz adres, ZIP üyesi, PS1/PSP diski, ilk bayt ve kesilmiş Range zinciri ayrı senaryolardır. İstek ve zaman örneklerini aşamalara böl. Standart ve destekçi temalarını karşılaştır. Sahip olunan veya sentetik test dosyasıyla bayt sayısını ve SHA-256’yı doğrula. TLS, ETag, Content-Range, CRC ve güvenli yedek yol korunur. Kapakta özel seçim, disk önbelleği ve HTTP 404/410 alternatifi ayrı doğrulanır.
- **Native ve oyuncu**. CRT camı ve GL yüzeyinin kadrajını, arşivden çıkan gerçek uzantıyı ve çekirdeğin bildirdiği oranı karşılaştır. Siyah görüntü şüphesinde geç karede piksel denetimi yap. Kısa L1 + R2 dokunuşu, bir saniyelik basış, analog ve dijital R2, odak kaybı ve bağlantı kesilmesini kapsa. PGO çalışmasında ABI, NDK ve kaynak parmak izi eşleşen profil kullan. Bir çekirdeğin ABI kazanımını diğer ABI’lere genelleme.
- **Kararlılık ve paket**. Arka plana gidip dönerken işlerin iptalini, kayıt kuyruğunu, SQLite mutabakatını ve ANR/çökme kayıtlarını incele. R8 veya bağımlılık değişikliğinde serileştirme, JNI adları, yerel kütüphaneler, Play hak geri yükleme ve lisans kayıtlarını kontrol et.

## 4. Paketle, karar ver ve kaydet

Windows’ta projenin JDK 17 kurulumunu kullan. Aşağıdaki komutlar farklı amaçlar içindir ve sırayla bağımsız çalıştırılır. Derleme sırasında aynı çıktı dizinine yazan ikinci Gradle işi başlatma.

```powershell
.\gradlew.bat :app:compilePlayDebugKotlin
.\gradlew.bat :app:lintPlayRelease :app:stagePlayApk -PsupporterTestUnlock=true
.\gradlew.bat :app:lintVitalPlayRelease :app:verifyPlayDistribution :app:bundlePlayRelease -PsupporterTestUnlock=false
```

Test APK’sını yalnız uygun cihazda kullan. Mağaza adayı için gerekli imza yapılandırması ile paket adı ve etiket kontrolleri [geliştirme kaydındaki derleme bölümünde](DEVELOPMENT.md#10-derleme-imza-lint-test-teslim) tanımlıdır. Mağaza sürümünde `Retrobit` etiketi ve `com.retrobit.app` kimliği geçerlidir.

Sürüm kaydına senaryo, cihaz, önce/sonra ölçümleri, örnek sayısı, davranış denetimi, ham kayıt yolu, gözlenen regresyonlar ve açık kapsamı yaz. Açılış hızlanırken sıcak dönüş veya bellekte gerileme varsa ayrı belirt. Aynı koşulda yinelenen kazanım görüldüğünde değişikliği koru. Ciddi davranış bozukluğunda önceki işleyen çözümü temel al. Önceki sürümü geri yüklemek gerekiyorsa veritabanı ve kayıt biçiminin geriye uyumunu önce incele.
