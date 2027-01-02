# Yerel YZ, çeviri ve Sihirli Silgi

macOS, Windows ve Linux üzerinde Noteelus, tamamen bilgisayarınızda çevrimdışı çalışan isteğe bağlı yerel YZ araçları sunar: yerel çevirmen, düzenleyici yazma yardımcısı, **Notlarıma sor**, fotoğraflar için **Sihirli Silgi** ve satır içi OCR çevirisi.

Bu özellikler bulut API çağrısı olmadan yerel ONNX modellerini (**Qwen3-1.7B INT4**, **LaMa**, **RT-DETR-v2** ve **PP-OCRv5 / Apple Vision / Manga-OCR**) kullanır. Paketi indirene kadar her şey kapalı kalır.

## 1. Yerel YZ paketini etkinleştirin ve indirin

1. Masaüstünde **Ayarlar → Yerel çıkarım** bölümünü açın.
2. **BD & Comics (~1,7 GB)** paketini yükleyin. Bu tek paket hem çevrimdışı çizgi roman çevirisini hem de bu sayfadaki tüm yerel YZ araçlarını etkinleştirir. Çizgi roman çevirecekseniz çeviri anahtarını da buradan açın.
3. İsteğe bağlı: dikey Japonca, Korece ve Çince OCR için **Manga & Manhwa (~535 MB)** paketini ekleyin.

Paketi yüklemeden önce bir yerel YZ aracını açarsanız Noteelus pencere içinde tek tıkla indirme bandı gösterir. İndirilen her dosya SHA-256 özetiyle doğrulanır.

Yerel ONNX çıkarımı yalnızca masaüstünde çalışır. Android ve iOS üzerinde, bilgisayarınızda oluşturulan anlamsal dizinler ve çizgi roman çevirileri Google Drive veya LAN üzerinden eşitlenir.

## 2. Çevrimdışı Yerel Çevirmen

Otomatik kaynak dil algılama, dil değiştirme, panodan yapıştırma, **OCR görsel**, kopyalama ve **Not olarak kaydet** seçenekleriyle 14 dil arasında çeviri yapın.

**Yerel Çevirmen** aracını şu noktalardan açabilirsiniz:

- **Hızlı arama (`⌘P` / `Ctrl+P`)**: **Yerel Çevirmen** öğesini seçin.
- **Düzenleyici araç çubuğu**: **Yerel YZ**, ardından **Yerel Çevirmen** seçeneğine tıklayın.
- **Menü çubuğu / sistem tepsisi**: `#` simgesine sol tıklayıp **Yerel Çevirmen** öğesini açın.
- **Tiny Noteelus**: etkin sekmedeki metni çevirmek için **Yerel Çevirmen** düğmesine tıklayın.
- **Pano geçmişi**: kopyalanan herhangi bir metin veya görseldeki çeviri düğmesine tıklayın (görseller önce yerel OCR ile okunur).

## 3. Yazma yardımcısı ve not düzenleme

Düzenleyici araç çubuğunda **Yerel YZ** menüsünü açarak seçili metni, geçerli paragrafı veya tüm notu işleyebilirsiniz:

- **Seçimi / paragrafı çevir**: çeviriyi önizleyin, yerinde değiştirin veya altına iki dilli olarak ekleyin.
- **Tüm notu çevir**: Noteelus biçimlendirmesini koruyarak blok blok çeviri yapar. Notu değiştirebilir veya **Yeni kopya not** oluşturabilirsiniz.
- **Yazım ve dilbilgisi düzeltme**: yazım hatalarını ve anlatım bozukluklarını giderir.
- **Yeniden yaz**: **Daha kısa**, **Daha açık** veya **Daha resmi** seçeneklerini kullanın.
- **Yapıştırılan / OCR metni temizle**: gereksiz satır sonlarını ve tanıma hatalarını temizler.
- **Ana noktaları özetle**: uzun notları kısa madde listesine dönüştürür.
- **Toplantı notlarını yapılandır**: ham notları net bölümlere ayırır.
- **Görevleri çıkar → Ajanda**: eyleme geçirilebilir görevleri, tarihleri ve öncelikleri algılar ve seçtiklerinizi [Haftalık Ajanda](/guide/weekly-agenda/) içine ekler.
- **Otomatik düzenle (başlık, özet, etiketler)**: başlık, kısa özet ve etiket önerip tek tıkla uygular.

## 4. Notlarıma sor (Yerel Mini-RAG)

[[⌘P]] (Windows ve Linux için [[Ctrl+P]]) tuşlarına basın, notlarınızla ilgili doğal dilde bir soru yazın ve **Notlarıma sor** seçeneğine tıklayın.

Noteelus, [Anlamsal ve Görsel Arama](/guide/semantic-search/) (EmbeddingGemma 2) ile sözcüksel aramayı birleştirerek ilgili pasajları toplar ve Qwen3-1.7B ile yerel bir yanıt üretir. Yanıtın altındaki tıklanabilir kaynak etiketleri ilgili notu doğrudan açar.

## 5. Fotoğraflarda Sihirli Silgi (LaMa)

LaMa kullanarak fotoğraflardaki istenmeyen nesneleri veya metinleri yerel olarak silin:

1. Nottaki bir fotoğrafın **•••** menüsünü açıp **Görseli düzenle** seçeneğine tıklayın (veya masaüstünde fotoğraf düzenleyicisinden aracı açın).
2. **Sihirli Silgi** aracını seçin ve **Fırça** boyutunu ayarlayın.
3. Silmek istediğiniz öğenin veya metnin üzerini boyayıp **Sil** düğmesine tıklayın.
4. Geri almak için **Silmeyi geri al**, yeniden çizmek için **Maskeyi temizle** seçeneğini kullanın.

## 6. OCR çevirisi, hızlı yakalama ve çizgi romanlar

- **Notlardaki görseller**: **••• → Metni çıkar** bölümünü açın ve satır içi **Çevir** çubuğuyla tanınan metni çevirip **Kopyala** veya **Çeviriyi ekle** seçeneğini kullanın.
- **Yakalama sonrası önizleme kartı**: ekran görüntüsünde **OCR ve Çevir** düğmesiyle metni doğrudan okuyup çevirebilirsiniz.
- **Hızlı not penceresi**: kaydetmeden önce **Otomatik düzenle** ve **Çevir** seçeneklerini kullanın.
- **Çizgi roman çevirisi**: aynı yerel YZ paketi [Çizgi Roman Kitaplığı ve Okuyucu](/guide/comic-library/) içindeki çevrimdışı balon çevirisi, VO/VF geçişi ve rötuş özelliklerini çalıştırır.

## 7. Gizlilik ve kilitli klasörler

- **%100 yerel işleme**: metinler, ekran görüntüleri, fotoğraflar ve sorular bilgisayarınızda işlenir ve harici bir YZ sunucusuna gönderilmez.
- **Mühürlü ve kilitli klasörler**: kilitli kapsayıcılara dokunulmaz. Şifreli klasörlere ait önbellekler şifreli kalır ve kilitlendiğinde temizlenir.

> [!tip] İstediğiniz zaman kolayca kaldırın
> İndirilen model paketlerini veya çeviri önbelleklerini notlarınıza ve eklerinize dokunmadan istediğiniz zaman **Ayarlar → Yerel çıkarım** bölümünden silebilirsiniz.
