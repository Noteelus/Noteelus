# Anlamsal ve Görsel Arama

macOS ve Windows üzerinde tam kelimeleri hatırlamadığınızda bile notları, PDF belgelerini, fotoğrafları, videoları, ses kayıtlarını ve panoya kopyalanan öğeleri anlamına göre bulun.

Her şey bilgisayarınızda ONNX Runtime üzerinde çalışan **EmbeddingGemma 2 (Q4, Apache 2.0)** modeliyle yerel olarak yürütülür. Verileriniz hiçbir dış yapay zeka sunucusuna gönderilmez ve siz etkinleştirip bir paket indirene kadar özellik kapalı kalır.

::media{light="/assets/guide/guide-semantic-search.jpg?v=2" dark="/assets/guide/guide-semantic-search-dark.jpg?v=2" alt="Modüler Metin, Görsel ve Ses model paketlerini, Google Drive dizin eşitlemesini, Anlamsal ve Görsel etiketli Hızlı Arama sonuçlarını ve Not Haritası kartını gösteren Noteelus Anlamsal arama ayarları." caption="Ayarlar -> Anlamsal arama bölümünden yerel aramayı açın, istediğiniz paketleri indirin ve ilişkili notları Hızlı Arama ile Not Haritasında keşfedin."}

## 1. Etkinleştirme ve Model Paketlerini İndirme

1. Masaüstünde **Ayarlar → Anlamsal arama** bölümünü açın.
2. **Anlamsal aramayı etkinleştir** anahtarını açın.
3. İhtiyacınıza göre paketleri seçip indirin:
   - **Metin ve belgeler (~206 MB)**: notları, kod bloklarını, PDF/DOCX/ODT/RTF/Markdown eklerini, MCP aramasını ve pano metinlerini dizinler.
   - **Görsel (+109 MB, isteğe bağlı)**: fotoğrafları, GIF'leri, video karelerini ve kopyalanan görselleri altyazı eklemeden açıklamayla bulunacak şekilde dizinler.
   - **Ses (+189 MB, isteğe bağlı)**: ses kayıtlarını ve ses eklerini anlamına göre dizinler.

İndirilen her dosya SHA-256 doğrulamasından geçer. Yeni bir model sürümü yayınlandığında gösterilen başlık üzerinden güncelleyebilir veya erteleyebilirsiniz.

Boşta RAM kullanımını sıfırda tutmak için motor, 5 dakika işlem yapılmadığında bellekten otomatik olarak boşaltılır (0 MB RAM).

## 2. Anlamsal Aramanın Çalıştığı Yerler

Kurulumun ardından anlam tabanlı arama, Noteelus içinde beş yerde anahtar kelime aramasına eklenir:

- **Hızlı Arama (`⌘P` / `Ctrl+P`) ve Gezgin**: tam kelime eşleşmeleri anında en üstte kalır, kısa bir gecikmenin ardından **Anlamsal**, **Görsel** veya **Ses** etiketli sonuçlar eklenir.
- **Not Haritası (`⇧⌘G` / `Ctrl+Shift+G`)**: dizinlenmiş notlarınızı küme bulutları, `::note` bağlantıları, seçili not etrafında Yerel radar görünümü, anahtar kavramlar, en yakın notlar ve vektörleştirilmiş bölümler içeren etkileşimli 2B haritada keşfetmek için yan çubuk simgesine tıklayın.
- **Dosyalar Kitaplığı**: dosya adını bilmeden bir fotoğraf, video, ses veya PDF belgesinin içeriğini tarif ederek dosyayı bulun.
- **Pano Geçmişi (Maccy)**: kopyalanmış metinler, bağlantılar ve ekran görüntüleri arasında fikre göre arayın (vektörler yalnızca o bilgisayarda `clipboard-history/vectors.bin` içinde tutulur, Drive ile eşitlenmez ve silindiğinde hemen temizlenir).
- **Yapay Zeka Asistanları (MCP)**: yerel MCP sunucusu açıkken `search_notes` aracı `hybrid` (varsayılan), `lexical` ve `semantic` modlarını destekler.

## 3. Not Haritasını Keşfedin

::media{light="/assets/guide/guide-notes-map.jpg?v=2" dark="/assets/guide/guide-notes-map-dark.jpg?v=2" alt="Konu kümelerini, anlamsal bağlantıları, ::note bağlantılarını, dizinlenmiş ekleri ve anahtar kavramlar, en yakın notlar, 256B vektör dalga formu ile vektörleştirilmiş blokları gösteren yüzen cam denetçiyi sunan Noteelus Not Haritası." caption="Anlamsal kümeleri, not bağlantılarını ve vektörleştirilmiş bölümleri keşfetmek için yan çubuktan veya ⇧⌘G / Ctrl+Shift+G ile Not Haritasını açın."}

- **Haritayı açma**: yan çubuktaki harita simgesine tıklayın veya `⇧⌘G` (`Windows` ve `Linux` üzerinde `Ctrl+Shift+G`) kısayolunu kullanın.
- **Tümü ve Yerel görünümleri**: **Tümü** (konu kümesi bulutları, anlamsal bağlantılar, `::note` bağlantıları ile Alan ve benzerlik eşiği filtreleri içeren tam 2B görünüm) ile **Yerel** (seçili not etrafında eş merkezli yakınlık halkaları) arasında geçiş yapın.
- **Yüzen denetçi**: anahtar kavramları, benzerlik yüzdeleriyle en yakın notları, 256B vektör dalga formunu ve vektörleştirilmiş blokları incelemek, nota atlamak veya Yerel görünüme geçmek için herhangi bir düğüme tıklayın.
- **Otomatik yeniden dizinleme**: bir notu düzenlediğinizde arka plan dizinleme vektörlerini otomatik olarak günceller. Haritanın sol üstündeki kapsama menüsünden veya **Ayarlar → Anlamsal arama** üzerinden istediğiniz zaman yeniden dizinleyebilirsiniz.

## 4. Telefon ve Google Drive Eşitlemesi

Telefonlar ONNX modelini indirmez ve yerel yapay zeka hesaplaması çalıştırmaz. Bilgisayarınızda **Dizini Google Drive ile eşitle** seçeneğini açmanız yeterlidir:

- Bilgisayarınız hafif nicelenmiş vektörler (256 boyut, `int8`) hesaplar ve bunları kendi Google Drive hesabınız üzerinden (`semantic-index.nidx`) eşitler.
- Android ve iOS bu eşitlenmiş dizini doğrudan okuyarak telefonunuzda model indirmeden **Not Haritasını** açar.

## 5. Gizlilik, Kilitli Klasörler ve Anahtarlık

- **%100 yerel işleme**: metinler, görseller ve sesler dış yapay zeka API'lerine gitmeden bilgisayarınızda kalır.
- **Şifreli klasörler**: kilidi açık şifreli klasörler yalnızca AES-GCM mühürlü vektörler saklar (`sealed-semantic-index.nidx`), şifreli sesler ise diske geçici dosya yazılmadan bellekte çözülür.
- **Sıkı dışlama**: kilitli klasörler görünmez kalır ve **Anahtarlık** (parolalar, 2FA kodları, ödeme kartları) hiçbir zaman dizinlenmez. **Uygulama Kilidi** açıkken dizinleme de duraklatılır.

> [!tip] Kapatması ve temizlemesi kolay
> İstediğiniz zaman **Ayarlar → Anlamsal arama** üzerinden özelliği kapatabilir, Görsel, Ses veya Metin paketlerini hiçbir nota dokunmadan silebilirsiniz.
