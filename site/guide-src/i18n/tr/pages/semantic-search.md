# Anlamsal ve Görsel Arama

macOS, Windows ve Linux üzerinde tam kelimeleri hatırlamadığınızda bile notları, PDF belgelerini, fotoğrafları, videoları, ses kayıtlarını ve panoya kopyalanan öğeleri anlamına göre bulun.

Her şey bilgisayarınızda ONNX Runtime üzerinde çalışan **EmbeddingGemma 2 (Q4, Apache 2.0)** modeliyle yerel olarak yürütülür. Verileriniz hiçbir dış yapay zeka sunucusuna gönderilmez ve siz etkinleştirip bir paket indirene kadar özellik kapalı kalır.

::media{light="/assets/guide/guide-semantic-search.jpg?v=3" dark="/assets/guide/guide-semantic-search-dark.jpg?v=3" alt="Modüler Metin, Görsel ve Ses model paketlerini, Google Drive dizin eşitlemesini, Anlamsal ve Görsel etiketli Hızlı Arama sonuçlarını ve Not Haritası kartını gösteren Noteelus Anlamsal arama ayarları." caption="Ayarlar → Yerel çıkarım bölümünden yerel aramayı açın, istediğiniz paketleri indirin ve ilişkili notları Hızlı Arama ile Not Haritasında keşfedin."}

## 1. Etkinleştirme ve Model Paketlerini İndirme

1. Masaüstünde **Ayarlar → Yerel çıkarım** bölümünü açın.
2. **Anlamsal aramayı etkinleştir** anahtarını açın.
3. İhtiyacınıza göre paketleri seçip indirin:
   - **Metin ve belgeler (~206 MB)**: notları, beyaz tahtaları, `:::webclip` kartlarını, kod bloklarını, sayfa sayfa PDF'leri, Office dosyalarını (DOCX, XLSX, PPTX, ODT, ODS, ODP), RTF, Markdown, kaynak kodu eklerini, MCP aramasını ve pano metinlerini dizinler.
   - **Görsel (+109 MB, isteğe bağlı)**: fotoğrafları, GIF'leri, video karelerini, kopyalanan görselleri ve taranmış PDF'leri (ilk 3 sayfa) altyazı eklemeden açıklamayla bulunacak şekilde dizinler.
   - **Ses (+189 MB, isteğe bağlı)**: ses kayıtlarını ve ses eklerini anlamına göre dizinler.

İndirilen her dosya SHA-256 doğrulamasından geçer. Yeni bir model sürümü yayınlandığında gösterilen başlık üzerinden güncelleyebilir veya erteleyebilirsiniz.

Boşta RAM kullanımını sıfırda tutmak için motor, 5 dakika işlem yapılmadığında bellekten otomatik olarak boşaltılır (0 MB RAM).

## 2. Anlamsal Aramanın Çalıştığı Yerler

Kurulumun ardından anlam tabanlı arama, Noteelus içinde beş yerde anahtar kelime aramasına eklenir:

- **Hızlı Arama (`⌘P` / `Ctrl+P`) ve Gezgin**: tam kelime eşleşmeleri anında en üstte kalır, kısa bir gecikmenin ardından **Anlamsal**, **Görsel** veya **Ses** etiketli sonuçlar eklenir. Eşleşen PDF'ler sayfa rozetleri (`p.N`) gösterir ve doğrudan o sayfaya atlar. [Yerel YZ](/guide/local-ai/) paketiyle birlikte kullanıldığında `⌘P` / `Ctrl+P` içinde **Notlarıma sor** özelliği de açılır.
- **Not Haritası (`⇧⌘G` / `Ctrl+Shift+G`)**: dizinlenmiş notlarınızı ve belgelerinizi küme etiketli topografik eş yükselti haritası, `::note` bağlantıları, seçili not etrafında Yerel radar görünümü, anahtar kavramlar, en yakın notlar ve vektörleştirilmiş bölümlerle keşfetmek için yan çubuk simgesine tıklayın.
- **Medya Kitaplığı**: dosya adını bilmeden bir fotoğraf, video, ses veya PDF belgesinin içeriğini tarif etmek için araç çubuğundan veya kenar çubuğundan **Medya** galerisini açın ya da bir dosya seçip **Filtrele**, ardından **Benzerleri göster** veya **Benzerleri hariç tut** seçeneğini kullanın.
- **Pano Geçmişi (Maccy)**: kopyalanmış metinler, bağlantılar ve ekran görüntüleri arasında fikre göre arayın (vektörler yalnızca o bilgisayarda `clipboard-history/vectors.bin` içinde tutulur, Drive ile eşitlenmez ve silindiğinde hemen temizlenir).
- **Yapay Zeka Asistanları (MCP)**: yerel MCP sunucusu açıkken `search_notes` aracı `modality` ve PDF `page` üst verileriyle `hybrid` (varsayılan), `lexical` ve `semantic` modlarını destekler; yanında `find_similar_notes` ve `search_attachments` araçları da yer alır.

## 3. Not Haritasını Keşfedin

::media{light="/assets/guide/guide-notes-map.jpg?v=3" dark="/assets/guide/guide-notes-map-dark.jpg?v=3" alt="Topografik küme eğrilerini, anlamsal bağlantıları, ::note bağlantılarını, belge ve medya düğümlerini ve anahtar kavramlar, en yakın notlar, 256B vektör dalga formu ile vektörleştirilmiş blokları gösteren yüzen cam denetçiyi sunan Noteelus Not Haritası." caption="Topografik anlamsal kümeleri, not bağlantılarını ve vektörleştirilmiş bölümleri keşfetmek için yan çubuktan veya ⇧⌘G / Ctrl+Shift+G ile Not Haritasını açın."}

- **Haritayı açma**: yan çubuktaki harita simgesine tıklayın veya `⇧⌘G` (`Windows` ve `Linux` üzerinde `Ctrl+Shift+G`) kısayolunu kullanın.
- **Tümü ve Yerel görünümleri**: **Tümü** (anlamsal kümeleri gruplandıran eş yükselti eğrileri, `::note` bağlantıları ve Alan ile benzerlik eşiğine göre filtrelenmiş isteğe bağlı belge, medya veya dizinlenmemiş düğümler) ile **Yerel** (seçili not etrafında eş merkezli yakınlık halkaları) arasında geçiş yapın. Telefonlarda kompakt iki satırlı üst çubuk, dikey modda Arama, Alanlar ve Filtrelere kolay erişim sağlar.
- **Yüzen denetçi**: anahtar kavramları, benzerlik yüzdeleriyle en yakın notları, 256B vektör dalga formunu ve vektörleştirilmiş blokları incelemek, nota atlamak veya Yerel görünüme geçmek için herhangi bir düğüme tıklayın.
- **Otomatik yeniden dizinleme**: bir notu düzenlediğinizde arka plan dizinleme vektörlerini otomatik olarak günceller. Haritanın sol üstündeki kapsama menüsünden veya **Ayarlar → Yerel çıkarım** üzerinden istediğiniz zaman yeniden dizinleyebilirsiniz.

## 4. Telefon ve Google Drive Eşitlemesi

Telefonlar ONNX modelini indirmez ve yerel yapay zeka hesaplaması çalıştırmaz. Bilgisayarınızda **Dizini Google Drive ile eşitle** seçeneğini açmanız yeterlidir:

- Bilgisayarınız hafif nicelenmiş vektörler (256 boyut, `int8`) hesaplar ve bunları sıkıştırılmış biçimde kendi Google Drive hesabınız üzerinden (`semantic-index.nidx`) eşitler.
- Android ve iOS bu eşitlenmiş dizini doğrudan okuyarak telefonunuzda model indirmeden **Not Haritasını** açar.
- Aynı Wi-Fi ağında, telefonunuzun arama sorgularını bilgisayarınızın yerel motoru üzerinden göndermesi için isteğe bağlı kimlik doğrulamalı **LAN sorgu gömme aktarımını** da etkinleştirebilirsiniz.

## 5. Gizlilik, Kilitli Klasörler ve Anahtarlık

- **%100 yerel işleme**: metinler, görseller ve sesler dış yapay zeka API'lerine gitmeden bilgisayarınızda kalır.
- **Şifreli klasörler**: kilidi açık şifreli klasörler yalnızca AES-GCM mühürlü vektörler saklar (`sealed-semantic-index.nidx`), şifreli sesler ise diske geçici dosya yazılmadan bellekte çözülür.
- **Sıkı dışlama**: kilitli klasörler görünmez kalır ve **Anahtarlık** (parolalar, 2FA kodları, ödeme kartları) hiçbir zaman dizinlenmez. **Uygulama Kilidi** açıkken dizinleme de duraklatılır.

> [!tip] Kapatması ve temizlemesi kolay
> İstediğiniz zaman **Ayarlar → Yerel çıkarım** üzerinden özelliği kapatabilir, Görsel, Ses veya Metin paketlerini hiçbir nota dokunmadan silebilirsiniz.
