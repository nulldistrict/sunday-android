# Sun Day for Android

[English](README.md) · **Türkçe**

Android için UV indeksi takibi ve D vitamini tahmini uygulaması. Özgür bir yazılımdır ve GNU GPL v3 veya daha yeni bir sürümüyle lisanslanmıştır.

Kotlin ve Jetpack Compose ile geliştirilen bu sürüm, kamu malı (public domain) bir iOS uygulaması olan [Sun Day](https://github.com/jackjackbits/sunday) temel alınarak hazırlanmıştır. D vitamini hesaplama modeli özgün uygulamayla aynıdır; ayrıntılara [METHODOLOGY.md](https://github.com/jackjackbits/sunday/blob/main/METHODOLOGY.md) üzerinden ulaşabilirsin.

<p align="center">
  <img src="fastlane/metadata/android/tr-TR/images/phoneScreenshots/1.png" width="260" alt="Anlık UV indeksini gösteren ana ekran">
  <img src="fastlane/metadata/android/tr-TR/images/phoneScreenshots/2.png" width="260" alt="Süren bir güneşlenme oturumu">
  <img src="fastlane/metadata/android/tr-TR/images/phoneScreenshots/3.png" width="260" alt="Oturum özeti">
</p>

## Kurulum

Sun Day, Android 8.0 ve üzeri sürümlerle çalışır. Google Play'de mevcut değil.

### GitHub Releases üzerinden

1. Telefonunda [Releases sayfasını](https://github.com/nulldistrict/sunday-android/releases/latest) aç.
2. **Assets** bölümünden `.apk` dosyasını indir.
3. İndirdiğin dosyayı aç. Android isterse tarayıcına ya da dosya yöneticisine bilinmeyen kaynaklardan uygulama yükleme izni ver.

Yeni sürümlerde bu adımları manuel olarak tekrarlaman gerekir.

### Obtainium ile (otomatik güncelleme)

[Obtainium](https://github.com/ImranR98/Obtainium), uygulamaları doğrudan GitHub sürümlerinden kurar ve yeni sürümleri otomatik denetler.

1. Obtainium'u [sürümler sayfasından](https://github.com/ImranR98/Obtainium/releases) veya F-Droid üzerinden kur.
2. **Add app** seçeneğine dokun, `https://github.com/nulldistrict/sunday-android` bağlantısını yapıştır ve **Add**'e bas. Telefonunda Obtainium kuruluysa doğrudan [bu bağlantıyı](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/nulldistrict/sunday-android) da açabilirsin.
3. **Install**'a dokun. Obtainium güncellemeleri arka planda kontrol eder.

### İzinler

- **Konum:** Bulunduğun noktanın UV değerini almak için gereklidir. *Uygulamayı kullanırken* veya *Yalnızca bu sefer* izinleri yeterlidir; Sun Day arka planda konum talep etmez. İzin verilmezse uygulama uyarı gösterir ve varsa son bilinen konumu kullanır.
- **Bildirimler (isteğe bağlı):** Güneş yanığı uyarısı ile gün doğumu, öğle ve gün batımı bildirimleri için kullanılır.

Kendi derlediğin ya da debug sürümler farklı bir anahtarla imzalanır. Release sürümünü kurmadan önce mevcut sürümü kaldırman gerekir (bu işlem uygulama verilerini siler).

## Özellikler

- Bulunduğun konum için anlık UV indeksi (saatlik tahminden ara değerle hesaplanır)
- UV, günün saati, kıyafet, güneş kremi, cilt tipi, yaş ve son 7 gündeki güneşlenmeye bağlı D vitamini üretim hızı ve günlük toplam
- Yanma sınırı takibi ve sınırın %80'ine ulaşıldığında bildirim (uygulama kapalıyken de çalışır)
- Gün doğumu, öğle ve gün batımı bildirimleri
- Bugünün önbellekteki saatlik UV verisiyle geçmiş güneşlenme kaydı ekleme
- Gece ay evresi gösterimi
- Önbellekteki tahminlerle çevrimdışı kullanım
- Başlat/Bitir düğmeli ana ekran widget'ı (küçük ve orta boyut)
- İsteğe bağlı Health Connect dışa aktarımı
- İngilizce ve Türkçe dil desteği

## Özgürlük ve gizlilik

- **Google Play Hizmetleri bağımlılığı yoktur.** Konum verisi doğrudan platformun `LocationManager` servisinden alınır; bu sayede LineageOS, GrapheneOS ve /e/OS gibi sistemlerde sorunsuz çalışır.
- **Kapalı kaynak veya izleyici bileşen içermez.** Bağımlılıklar AndroidX, Jetpack Compose, Glance, `kotlinx.coroutines`, `kotlinx.serialization` ve Health Connect istemcisinden oluşur (tümü Apache 2.0 lisanslıdır).
- **Hesap, reklam, analitik veya çökme raporlayıcı bulunmaz.**
- **Tek ağ isteği:** UV tahminleri yalnızca [Open-Meteo](https://open-meteo.com/)'dan çekilir ve koordinatlar yaklaşık 10 metreye yuvarlanır. iOS sürümünde düz HTTP ile alınan ay evresi bilgisi bu sürümde cihaz içinde hesaplanır.
- **Veriler cihazda kalır.** Geçmiş ve ayarlar uygulamanın özel depolama alanında saklanır. Health Connect aktarımı varsayılan olarak kapalıdır ve yalnızca yazma işlemi yapar; veri okumaz.

UV verisi: [Weather data by Open-Meteo.com](https://open-meteo.com/), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) lisansıyla sunulmaktadır.

## iOS uygulamasından farkları

- Ayarlar ve geçmiş cihazda tutulur; Health Connect (Apple Health karşılığı) yalnızca isteğe bağlı bir dışa aktarım hedefidir. "Bugün" değeri, Sun Day içinde kaydedilen oturumları baz alır.
- Yaş ve cilt tipi doğrudan uygulamada seçilir (Health Connect'te doğum tarihi ve cilt tipi alanları bulunmaz).
- Uygulama arka plandayken devam eden oturumlarda sabit bir UV değeri yerine saatlik UV tahmini üzerinden dakika bazlı hesaplama yapılır.
- Oturum bitirilirken daha erken bir bitiş saati seçilirse kazanılan miktar o süreye göre orantılı biçimde güncellenir.
- Geçmiş güneşlenme eklerken kullanılan yedek güneş konumu hesabında UTC zaman dilimi doğru şekilde uygulanır.

## Derleme

Gereksinimler: JDK 17 veya üzeri ve Android SDK (`compileSdk 37`).

```bash
git clone [https://github.com/nulldistrict/sunday-android.git](https://github.com/nulldistrict/sunday-android.git)
cd sunday-android
./gradlew assembleDebug
```

Derlenen APK dosyası `app/build/outputs/apk/debug/` dizinine oluşturulur. Birim testlerini çalıştırmak için:

```bash
./gradlew testDebugUnitTest
```

### Release derlemesi

`./gradlew assembleRelease` komutu imzasız ve küçültülmüş bir APK üretir. İmzalamak için `keystore.properties.example` dosyasını `keystore.properties` adıyla kopyalayıp (Git tarafından yok sayılır) anahtar bilgilerini girmen gerekir.

## Proje yapısı

```text
app/src/main/java/com/github/nulldistrict/sunday/
├── core/        D vitamini modeli, cilt/kıyafet/krem etkenleri, ay ve güneş hesapları (saf Kotlin)
├── data/        Ayarlar, yerel JSON deposu, Open-Meteo istemcisi
├── platform/    Konum, ağ, bildirimler, Health Connect
├── ui/          Compose ekranları ve alt sayfalar
├── widget/      Glance ana ekran widget'ı
└── SunDayController.kt   Uygulama durumu ve mantığı
```

## Lisans

Copyright (C) 2026 Sun Day for Android contributors

Bu program özgür yazılımdır: Özgür Yazılım Vakfı tarafından yayımlanan GNU Genel Kamu Lisansı'nın 3. sürümü ya da (isteğine bağlı olarak) daha sonraki sürümleri kapsamında yeniden dağıtabilir ve/veya değiştirebilirsin. Ayrıntılar için [LICENSE](LICENSE) dosyasına bakabilirsin. Lisansın bağlayıcı metni İngilizce sürümdür.

Özgün iOS uygulaması kamu malıdır; bu projenin özgün uygulamayla resmi bir bağı yoktur.