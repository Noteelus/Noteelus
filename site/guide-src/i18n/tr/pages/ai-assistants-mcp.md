# Yapay Zeka Asistanları (MCP)

Claude Desktop, Claude Code, Cursor, Gemini CLI veya Antigravity gibi yerel yapay zeka asistanlarını macOS, Windows ve Linux üzerinde doğrudan Noteelus notlarınıza, canlı formüllerinize, Haftalık Ajandanıza ve dosya eklerinize bağlayın.

Her şey Model Context Protocol (MCP) üzerinden bilgisayarınızda yerel olarak çalışır. Verileriniz hiçbir Noteelus sunucusundan geçmez ve siz açıkça etkinleştirene kadar MCP kapalı kalır.

::media{light="/assets/guide/guide-mcp-server.jpg?v=3" dark="/assets/guide/guide-mcp-server-dark.jpg?v=3" alt="Sunucu denetimlerini, izinleri, Alan filtrelerini, Claude Desktop, Cursor, Claude Code, Antigravity ve Gemini CLI için tek tıkla kurulumu, manuel bağlantı düğmelerini, son etkinlik günlüğünü ve kayan MCP düzenleme bildirimini gösteren Noteelus Yapay Zeka Bağlayıcısı (MCP) ayarları." caption="Ayarlar -> Yapay Zeka Bağlayıcısı (MCP) bölümünden yerel MCP sunucusunu açın, izinleri ve Alanları seçin, desteklenen uygulamaları tek tıkla bağlayın."}

## 1. Tek Tıkla Etkinleştirin ve Bağlayın

1. Masaüstünde **Ayarlar → Yapay Zeka Bağlayıcısı (MCP)** bölümünü açın.
2. **Yerel MCP sunucusunu etkinleştir** anahtarını açın. Noteelus yalnızca `127.0.0.1` adresine bağlı yerel bir sunucu (varsayılan bağlantı noktası `41731`) başlatır ve yeşil **Dinleniyor** durum etiketini gösterir.
3. **Bir yapay zeka asistanı bağla** altında **Claude Desktop**, **Cursor**, **Claude Code**, **Antigravity** veya **Gemini CLI** yanındaki **Kur** düğmesine tıklayın (Noteelus **Gemini** uygulamasını da algılar). Noteelus, mevcut diğer MCP sunucularınızı koruyarak ilgili uygulamanın yapılandırma dosyasını günceller.
4. `noteelus` araçlarının görünmesi için yapay zeka uygulamanızı yeniden başlatın (veya MCP sunucularını yenileyin).

Asistanınız bir araç çağırdığında Noteelus kapalıysa, `Noteelus --mcp` başlatıcısı Noteelus'u menü çubuğunda veya sistem tepsisinde sessizce açar ve isteği iletir.

## 2. Asistanınız Neler Yapabilir

Seçtiğiniz izinlere göre bağlı bir asistan not defterinizle canlı olarak çalışabilir:

- **Notları arama ve okuma**: Alanlara, kapsayıcılara ve klasörlere göz atma, aksan duyarsız tam metin veya anlamsal arama (`modality` ve PDF `page` sonuçlarıyla), benzer notları bulma (`find_similar_notes`), eklerde arama (`search_attachments`), ekranda açık olan notu inceleme ve tam Markdown içeriğini okuma.
- **Notları güvenle düzenleme**: Yeni not oluşturma, belirli satırları güncelleme, bölüm ekleme, yeniden adlandırma, taşıma veya Çöp Kutusuna gönderme (kalıcı silme yapılmaz).
- **Canlı formüller ve tablolar (Notee 1)**: Hesaplanan alan değerlerini okuma, biçimlendirmeyi bozmadan `::var` alanı güncelleme, tablo toplam satırının üstüne yeni satır ekleme, tek hücreyi düzenleme ve formül hatalarını anında denetleme.
- **Haftalık Ajandayı düzenleme**: Haftanın görevlerini, mıknatıslarını, etkinliklerini ve hedeflerini görüntüleme, görev ekleme veya güncelleme (**alt görevler** dahil), mıknatıs yerleştirme veya işaretleme ve görevleri notlara bağlama.
- **Dosya eklerini inceleme ve ekleme**: Nota ekli metin belgelerini (PDF, DOCX, ODT, RTF, Markdown, kod) ve görselleri listeleme ve okuma ya da diskten 50 MiB boyut sınırı olmadan yerel dosya ekleme.
- **İsteğe bağlı Pano Geçmişi (Maccy)**: Varsayılan olarak kapalıdır. Asistanın son kopyalanan metinleri aramasını veya kopyalanan görselleri görmesini isterseniz **Pano geçmişine izin ver (Maccy)** seçeneğini açın. Parola yöneticisi ve gizli pano öğeleri her zaman hariç tutulur.

## 3. Gizlilik, Kapsam ve Geri Alınabilirlik

Noteelus her MCP isteğinde sıkı yerel güvenlik kuralları uygular:

- **Salt okunur veya Okuma ve yazma**: İstediğiniz zaman **Salt okunur** (tüm düzenleme araçları asistanın araç listesinden gizlenir) ve **Okuma ve yazma** arasında geçiş yapın.
- **İzin verilen Alanlar**: **Tüm Alanlar** seçeneğini kullanın veya yalnızca belirli Alanları (örneğin **Kişisel** gizli kalırken yalnızca **İş**) seçin.
- **Anahtar Zinciri her zaman kapsam dışıdır**: Anahtar Zincirindeki parolalar, 2FA kodları ve ödeme kartları, kilidi açıkken bile MCP istemcilerine asla görünmez.
- **Kilitli şifreli klasörler görünmez**: Kilitli kasalar okunamaz veya listelenemez. Kilidi açık şifreli notlar yerinde düzenlenebilir; MCP bunları şifresiz bir klasöre taşımayı reddeder.
- **Otomatik sürüm geçmişi ve Çöp Kutusu**: Her yapay zeka düzenlemesinden önce Noteelus, notun sürüm geçmişine otomatik bir `MCP_EDIT` anlık görüntüsü kaydeder; böylece önceki sürümleri karşılaştırabilir veya geri yükleyebilirsiniz. MCP ile silme yalnızca Çöp Kutusuna taşır.
- **Uygulama Kilidi tüm istekleri durdurur**: Noteelus kilitliyken, kilidi açana kadar MCP sunucusu erişimi duraklatır.
- **Canlı izleme**: Bir asistan not değiştirdiğinde **Aç** bağlantılı kayan bir bildirim görmek için **Yapay zeka düzenlemelerinde bildirim göster** seçeneğini açın ve Ayarlar içindeki **Son etkinlik** günlüğünü inceleyin veya temizleyin.

## 4. Manuel Yapılandırma (Diğer MCP İstemcileri)

**Ayarlar → Yapay Zeka Bağlayıcısı (MCP)** içinde diğer MCP uyumlu istemciler için **stdio kopyala** veya **HTTP kopyala** düğmelerini kullanın:

- **Stdio (`Noteelus --mcp`, önerilen)**: Noteelus kapalıyken de çalışır (arka planda sessizce açılır) ve istemci yapılandırmasında belirteç gerektirmez:

```json
{
  "mcpServers": {
    "noteelus": {
      "command": "/Applications/Noteelus.app/Contents/MacOS/Noteelus",
      "args": ["--mcp"]
    }
  }
}
```

- **Doğrudan Streamable HTTP (`127.0.0.1`)**: İşletim sistemi anahtarlığında saklanan 256 bit Bearer belirteci kullanır (önceki belirteçleri anında geçersiz kılmak için istediğiniz zaman **Belirteci yenile** düğmesine tıklayın):

```json
{
  "mcpServers": {
    "noteelus": {
      "url": "http://127.0.0.1:41731/mcp",
      "headers": {
        "Authorization": "Bearer BELIRTECINIZ"
      }
    }
  }
}
```

> [!tip] Google Drive eşitlemesi otomatik kalır
> MCP üzerinden yapılan değişiklikler yerel olarak anında kaydedilir ve etkinse Google Drive eşitlemesi tarafından otomatik olarak alınır.
