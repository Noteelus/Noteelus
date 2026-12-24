# Bilgisayar ve Telefon Eşitleme

Masanızda Mac, Windows veya Linux üzerinde yazın, aynı notları Android telefonunuzda açın ya da **Noteelus Anywhere** (`/anywhere/`) ile bir tarayıcıdan erişin.

## 1. QR Kodla Android Telefonunuza Noteelus Kurun

Mac, Windows veya Linux bilgisayarınızda Noteelus zaten kuruluysa Android uygulamasını doğrudan ev Wi-Fi ağınız üzerinden aktarabilirsiniz:

1. Bilgisayarınızda **Ayarlar → Telefonuma yükle** menüsünü açın.
2. Android kameranızla QR kodu tarayın (her iki cihazın da aynı Wi-Fi ağında olması gerekir).
3. Bağlantıyı açın, istendiğinde kuruluma izin verin ve Noteelus'u başlatın.
4. Bilgisayarınız Google Drive'a bağlıysa notlarınızı indirmek için telefonunuzda aynı Google hesabıyla oturum açın.

Mobilde ve webde, macOS, Windows ve Linux doğrudan yükleyici bağlantılarını paylaşmak, kopyalamak veya açmak için **Ayarlar → Notlar ve veriler → Bilgisayarıma yükle** bölümünü açın.

::media{light="/assets/guide/guide-phone-install.jpg?v=3" dark="/assets/guide/guide-phone-install-dark.jpg?v=3" alt="Bir QR kodu ve adım adım Android kurulum yönergelerini gösteren Noteelus Telefonuma yükle penceresi." caption="Android yükleyicisini bir QR koduyla yerel Wi-Fi üzerinden doğrudan bilgisayarınızdan gönderin."}

## 2. Noteelus Anywhere (Web Uygulaması)

Uygulama kurmadan Google Drive ile eşitlenen notlarınızı ve şifreli kasalarınızı okumak ve düzenlemek için herhangi bir modern tarayıcıda [Noteelus Anywhere](/anywhere/) adresini açın:

- **Sekmeye özel oturum**: Aynı sekmede sayfa yenilemelerinde oturum açık kalır; tek tıkla yeniden bağlanmak için isteğe bağlı **Bu cihazı hatırla** anahtarı (varsayılan olarak kapalı) bulunur.
- **Bellekte şifreli oynatma**: Şifreli fotoğraflar, sesler ve videolar şifresiz disk önbelleği bırakmadan doğrudan RAM'de çözülür.

## 3. Google Drive ve Ajanda ile Cihazlar Arasında Eşitleyin

Google Drive ve Google Takvim eşitlemesi isteğe bağlıdır. **Ayarlar → Google Drive ve Ajanda** bölümünden etkinleştirdiğinizde:

- **Kendi Drive'ınıza özel**: Noteelus Google Drive'ınızda tek bir `Noteelus` klasörü oluşturur ve yalnızca o klasör içinde oluşturduğu dosyalara erişebilir. Diğer Drive dosyalarınızı veya fotoğraflarınızı göremez.
- **Doğrudan eşitleme**: Veriler arada üçüncü taraf bir Noteelus sunucusu olmadan doğrudan cihazlarınız ile Google Drive arasında gider.
- **Alan başına bir Google hesabı**: **Kişisel** Alanını kişisel Gmail hesabınızla, **İş** Alanını iş hesabınızla eşitleyin ve özel bir Alanı kesinlikle **Yalnızca yerel** tutun.
- **Tek oturumla Drive ve Takvim**: Tek Google girişi hem Drive'ı hem Google Takvim'i bağlar (isterseniz yalnızca takvim hesapları da ekleyebilirsiniz). Mıknatıslar, görevler, haftalık hedefler ve sabitlenen notlar Drive `Noteelus` klasörünüzde gizli biçimde eşitlenir.
- **Çakışma güvenliği**: Aynı notu iki cihazda çevrimdışı düzenlerseniz Noteelus değişikliklerinizi sessizce ezmek yerine her iki sürümü de korur.

> [!tip] Cihaza özel çıkış yapma
> Ayarlar'da Google Drive bağlantısını kesmek yalnızca o cihazın oturumunu kapatır. İsteğe bağlı bir anahtar, o cihazdaki yerel notlarınızı tutup tutmayacağınızı veya temiz bir şekilde kaldırıp kaldırmayacağınızı seçmenizi sağlar.

## 4. Akıllı Medya Depolama ile Telefon Alanından Tasarruf Edin

**Ayarlar → Google Drive → Varsayılan medya depolama** bölümünde eklerin her cihazda nasıl saklanacağına karar verin:

- **Yerel**: Her fotoğrafı, videoyu ve PDF'yi o cihazda çevrimdışı indirili tutar.
- **Büyük medyalar Drive'da (≥ 3 MB)**: Küçük fotoğrafları yerelde tutarken daha büyük videoları ve dosyaları Drive'da saklar; Oynat'a bastığınızda videoları isteğe bağlı olarak akışla oynatır.
- **Tümü çevrimiçi**: Ekleri yalnızca açtığınızda getirerek yerel disk kullanımını en aza indirir.

::media{light="/assets/comp-mobile.jpg?v=7" dark="/assets/comp-mobile-dark.jpg?v=7" alt="Eşitlenmiş bir seyahat notunu gösteren Android'de Noteelus." caption="Eşitlenmiş notları Android telefon ve tabletlerde görüntüleyin ve düzenleyin; iPhone ve iPad desteği geliştirme aşamasındadır."}

## 5. Hızlı Delta Güncellemeleri ve Yerel ZIP Yedekleri

macOS, Windows, Linux ve Android'de Noteelus, yakın sürümler arasında yükseltme yaparken kompakt **delta güncellemelerini** otomatik olarak indirir ve gerektiğinde tam yükleyiciye geçer.

Google Drive olmadan bile her şeyi istediğiniz zaman yedekleyebilir veya dışa aktarabilirsiniz:

- **Otomatik yerel ZIP yedekleri**: Düzenli `.zip` arşivlerini otomatik olarak kaydetmek için **Ayarlar → Notlar ve veriler** altındaki Otomatik yedekleme ayarından bilgisayarınızda veya harici diskinizde herhangi bir klasör seçin.
- **PDF veya PNG olarak dışa aktarın**: Herhangi bir notu yazdırılabilir bir PDF (tabloları, grafikleri ve kadrajlanmış haritaları koruyarak) veya yüksek çözünürlüklü bir görsel olarak kaydedin.
- **Markdown + `media/` olarak indirin**: Bir notu, klasörü, kapsayıcıyı veya tüm Alanı dışa aktarın. Başvurulan tüm fotoğraflar, videolar veya PDF'ler `.zip` arşivi içindeki bir `media/` klasöründe otomatik olarak paketlenir; böylece dosyalarınız her yerde okunabilir kalır.
