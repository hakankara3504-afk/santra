# Santra

Türkçe canlı skor uygulaması: futbol, basketbol, tenis, voleybol, hentbol, buz hokeyi, Amerikan futbolu, beyzbol, ragbi, Avustralya futbolu ve MMA.

- `app/` Android uygulaması (Kotlin, Jetpack Compose, Hilt, Room, Retrofit, DataStore)
- `domain/` Android'den bağımsız kurallar: lig düzeni, metinler, bildirim farkları, demo verisi ve testleri
- `server/` API anahtarını saklayan, yanıtları önbelleğe alan ve bildirim gönderen Node sunucusu

Uygulama veri sağlayıcısıyla doğrudan konuşmaz: **telefon → senin sunucun → API-Sports / API-Tennis**.

## 1. APK'yı üretmek

**GitHub ile (bilgisayar gerekmez)**

1. GitHub'da gizli (private) bir depo aç ve bu klasörün içindekileri yükle. `.github` klasörü de gitmeli.
2. Depoda **Actions → APK** işini aç. Yükleme sonrası kendiliğinden başlar; başlamadıysa **Run workflow**'a dokun.
3. İş bitince **Santra-APK** dosyasını indir, zip'ten çıkan `Santra.apk` dosyasını telefona kur.

**Android Studio ile**

1. Klasörü **Open** ile aç, Gradle eşitlemesinin bitmesini bekle (JDK 17 gerekir).
2. `./gradlew :app:assembleRelease` çalıştır. APK: `app/build/outputs/apk/release/app-release.apk`

APK yalnızca ARM64 içindir, Vivo X300'e uygundur. En düşük sürüm Android 8.0.

## 2. Vivo X300'e kurmak

1. `Santra.apk` dosyasına dokun, sorulursa bu kaynaktan yüklemeye izin ver.
2. Uygulamayı aç. Sunucu henüz yoksa **Demo verisiyle gez** ile bütün ekranları deneyebilirsin.
3. Bildirimlerin gecikmemesi için telefon ayarlarında Santra'ya otomatik başlatma ve arka planda çalışma izni ver.

## 3. Gerçek skorlar: sunucuyu kurmak

1. https://dashboard.api-football.com adresinden API anahtarı al. Tek anahtar tenis dışındaki 10 branşı kapsar.
   - Ücretsiz plan günde 100 istek verir ve futbolda güncel sezonu kapsamayabilir. Canlı takip için ücretli plan gerekir.
   - Planlar branş başına satılır. Yalnızca futbol alırsan diğer branşlar ücretsiz sınırda kalır.
2. Tenis istersen https://api-tennis.com adresinden ayrı anahtar al.
3. `server/` klasörünü Docker ya da Node 20+ çalıştıran bir yere kur. `render.yaml`, Render için hazırdır.
4. Ortam değişkenlerini gir (tam liste: `server/.env.example`):

| Değişken | Gerekli mi | Açıklama |
|---|---|---|
| `API_SPORTS_KEY` | Evet | API-Sports anahtarı |
| `TENNIS_API_KEY` | Tenis için | API-Tennis anahtarı |
| `FIREBASE_SERVICE_ACCOUNT` | Bildirim için | Hizmet hesabı JSON'u |
| `NOTIFY_SPORTS` | Hayır | Bildirim gönderilecek branşlar; azaltmak istek tasarrufu sağlar |

5. Uygulamada **Profil → Veri sunucusu** bölümüne sunucunun `https://` adresini yaz.
   Adresi APK'ya gömmek için GitHub'da `SANTRA_SERVER_URL` adlı Actions değişkeni tanımla.

Bilgisayarda denemek için: `cd server && API_SPORTS_KEY=... npm start`

Boşta uyuyan ücretsiz barındırmalarda bildirimler de durur; bildirim istiyorsan sürekli açık bir sunucu seç.

## 4. Bildirimler (Firebase)

1. https://console.firebase.google.com adresinde proje aç, `com.santra.skor` paket adıyla Android uygulaması ekle.
2. `google-services.json` dosyasını `app/` klasörüne koy ya da içeriğini GitHub'da `GOOGLE_SERVICES_JSON` adlı gizli değer olarak kaydet. APK'yı yeniden derle.
3. Proje ayarları → Hizmet hesapları bölümünden yeni özel anahtar üret, içeriğini sunucuda `FIREBASE_SERVICE_ACCOUNT` olarak kaydet.

Firebase kurulmadıysa bildirimler yalnızca uygulama açıkken üretilir. Hizmet hesabı dosyasını depoya koyma.

## 5. Test

- Sunucu: `cd server && npm test`
- Kurallar: `./gradlew :domain:test`

Telefonda bakılacaklar: canlı skorun yenilenmesi, uçak modunda son verinin görünmesi, bir ligi sürükleyip uygulamayı kapatıp açınca sıranın korunması, bildirime dokununca maçın açılması.

## Bilmen gerekenler

- `app/santra-personal.jks` kişisel kurulum içindir ve parolası açıktır. Play Store'a çıkacaksan kendi anahtarını `SANTRA_KEYSTORE`, `SANTRA_KEYSTORE_PASSWORD`, `SANTRA_KEY_ALIAS`, `SANTRA_KEY_PASSWORD` ile ver.
- Kadro, oyuncu puanı, gol krallığı ve oyuncu sayfaları yalnızca futbolda vardır; diğer branşlarda sağlayıcı bu veriyi vermediği için o sekmeler gösterilmez.
- Takım ve lig logoları sahiplerine aittir. Uygulamayı yayımlayacaksan kullanım haklarını sağlayıcının koşullarından kontrol et.
