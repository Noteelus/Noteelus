# Kurulum ve Günlük Kullanım

Noteelus hesap ekranı veya internet bağlantısı istemeden doğrudan not defterinizi açar.

## 1. Bilgisayarınıza veya Telefonunuza Kurun

Sisteminize uygun ücretsiz yükleyiciyi [İndirme sayfasından](/download/) indirin:

| Cihaz | Dosya | İlk açılış notu |
|:------|:------|:----------------|
| **Mac** (Apple Silicon ve Intel) | `.pkg` | macOS doğrulanmamış geliştirici uyarısı verirse **Sistem Ayarları → Gizlilik ve Güvenlik** bölümünü açıp **Yine de Aç**'a tıklayın. |
| **Windows 10 / 11** | `.exe` | Windows SmartScreen çıkarsa **Ek bilgi → Yine de çalıştır**'a tıklayın. |
| **Linux (x86_64)** | `.AppImage` / Snap | `.AppImage` dosyasını çalıştırılabilir yapın (`chmod +x Noteelus-*.AppImage` veya sağ tık → **Özellikler**) ve çalıştırın (FUSE 3 kullanır, yedek seçenek: `--appimage-extract-and-run`). Ubuntu ve Snap destekleyen dağıtımlarda `sudo snap install noteelus` komutunu da kullanabilirsiniz. |
| **Android telefon veya tablet** | `.apk` | İndirilen `.apk` dosyasına dokunun ve istendiğinde kurulum izni verin. |
| **Web (Noteelus Anywhere)** | [Tarayıcıda aç](/anywhere/) | Herhangi bir modern tarayıcıda uygulama kurmadan Google Drive ile eşitlenen notlarınıza ve şifreli kasalarınıza erişin. |

> [!tip] Mac, Windows veya Linux'ta Noteelus'u zaten kullanıyor musunuz?
> Bilgisayarınızda **Ayarlar → Telefonuma yükle** menüsünü açın ve ev Wi-Fi ağınız üzerinden Android kameranızla QR kodu tarayın. Tüm adımlar için [Bilgisayar ve Telefon Eşitleme](/guide/phone-and-sync/) sayfasına bakın.

## 2. Nasıl Yazmak İstediğinizi Seçin

Doğrudan tamamlanmış sayfa üzerinde çalışabilir veya düz metin düzenleyiciyle yan yana ilerleyebilirsiniz:

- **Sade Sayfa**: Okurken veya sunum yaparken sol düzenleyici bölmesini katlayın. Onay kutularını yine işaretleyebilir, tarif veya bütçe sayılarını değiştirebilir, harita durakları ekleyebilir ve sağ tıklayarak (veya **Blok ekle** seçeneğini seçerek) doğrudan sayfa üzerine başlık, liste, fotoğraf veya tablo ekleyebilirsiniz.
- **Bölünmüş Görünüm (Masaüstü)**: Solda düzenleyiciyi, sağda işlenmiş sayfayı açık tutun; siz yazarken değişiklikler anında güncellenir ve biçimlendirme araç çubuğu altta yer alır.
- **Tablet Modu (Android tabletler ve iPad)**: Geniş tablet ekranlarında Noteelus, notu ve düzenleyiciyi yan yana gösterir, Ajanda yan notunu haftanızın yanında açar ve Ayarları iki sütun halinde düzenler. **Ayarlar → Tablet modu** bölümünden ayarlayın.
- **Telefon Düzeni (Android ve iOS)**: Küçük ekranda listeleri, gezi planlarını ve tarifleri rahatça okuyun; bir şey eklemek istediğinizde dokunarak düzenlemeye geçin.

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="Lizbon gezi notunu görüntüleyen bir akıllı telefonda Noteelus." caption="Gezi planlarını, kontrol listelerini ve notları Android telefon ve tabletlerde okuyup güncelleyin; iPhone ve iPad desteği geliştirme aşamasındadır."}

## 3. Temalar, Yazı Tipleri, Diller ve Pencereyi Üstte Tutma

Noteelus'un görünümünü ve davranışını ayarlamak için **Ayarlar**'ı (sol çubuktaki dişli simgesi) açın:

- **Temalar**: **Sistem** ayarını izleyin, gündüz **Açık** kağıt temasını kullanın veya tercih ettiğiniz vurgu rengiyle birlikte üç koyu paletten birini (**Grafit**, **Mürekkep** veya **Moka**) seçin.
- **Görünüme Göre Yazı Tipleri**: Düzenleme (JetBrains Mono, IBM Plex Mono ve PT Mono gibi eş aralıklı seçenekler dahil) ve okuma (Inter, Literata ve Nunito dahil) için ayrı yazı tipleri seçin.
- **7 Arayüz Dili**: İstediğiniz zaman **Sistem** veya **English**, **Français**, **Español**, **Português (Brasil)**, **Русский**, **Türkçe** ve **简体中文** arasında geçiş yapın.
- **Pencereyi Üstte Tut**: Bir tarifi, kontrol listesini veya toplantı notunu tarayıcınızın ya da görüntülü görüşmenizin üzerinde görünür tutmak için pencere çubuğundaki raptiye düğmesine tıklayın (veya Ayarlar'da **Her zaman üstte** seçeneğini açın).
- **Bu Kılavuzu Ayarlar'dan Açın**: Buraya geri dönmek istediğinizde uygulama içinde **Ayarlar → Hakkında → Kullanım kılavuzu** yolunu izleyin.

::media{light="/assets/comp-themes.jpg?v=7" dark="/assets/comp-themes-dark.jpg?v=7" alt="Açık Kağıt ve Koyu Mürekkep temalarında Noteelus." caption="Gündüz okuma için Açık Kağıt, akşam çalışmaları için Grafit, Mürekkep veya Moka."}

::media{light="/assets/guide/guide-settings.jpg?v=3" dark="/assets/guide/guide-settings-dark.jpg?v=3" alt="Dil, Google Drive, Kilit ve Görünüm seçeneklerini gösteren Noteelus Ayarlar paneli." caption="Ayarlar'da dil, isteğe bağlı Google Drive eşitlemesi, otomatik kilitleme süresi ve tema seçenekleri."}
