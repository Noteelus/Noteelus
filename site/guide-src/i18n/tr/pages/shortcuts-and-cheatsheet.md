# Kısayollar ve Hızlı Başvuru

macOS ve Windows/Linux için masaüstü klavye kısayolları ve ardından tek sayfalık sözdizimi özet tablosu.

## Gezinme ve Alanlar

| Eylem | macOS | Windows / Linux |
|:------|:------|:----------------|
| Hızlı Komut Paleti (not ve eylem arama) | [[⌘P]] | [[Ctrl+P]] |
| Birleşik Medya Galerisini Aç | [[⇧⌘F]] | [[Ctrl+Shift+F]] |
| Haftalık Ajandayı aç veya kapat | [[⇧⌘A]] | [[Ctrl+Shift+A]] |
| Etkileşimli Not Haritasını aç | [[⇧⌘G]] | [[Ctrl+Shift+G]] |
| Geçmişteki önceki not | [[⌘[]] | [[Alt+←]] |
| Geçmişteki sonraki not | [[⌘]]] | [[Alt+→]] |
| 1–9 arası Alana geç | [[Ctrl+1]] … [[Ctrl+9]] | [[Alt+1]] … [[Alt+9]] |
| Alanlar arasında sola / sağa geç | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] | [[Ctrl+Alt+←]] / [[Ctrl+Alt+→]] |

## Genel Yakalama ve Pano (Masaüstü)

Bu kısayollar Noteelus çalışırken herhangi bir uygulamadan çalışır (her kısayolu **Ayarlar → Tepsi, Yakalama & Pano** bölümünden tek tek özelleştirebilir veya devre dışı bırakabilirsiniz):

| Eylem | macOS | Windows / Linux |
|:------|:------|:----------------|
| Pano Geçmişini Aç | [[⌃⇧V]] | [[Ctrl+Alt+Shift+V]] |
| Hızlı Not | [[⌃⇧N]] | [[Ctrl+Alt+Shift+N]] |
| Ekran Görüntüsü (Alan / Pencere / Tam Ekran) | [[⌃⇧2]] | [[Ctrl+Alt+Shift+2]] |
| Ekran görüntüsü sırasında Alan / Pencere geçişi | [[Space]] | [[Space]] |
| İşaretlenmiş ekran görüntüsünü diske kaydet | [[⌘S]] | [[Ctrl+S]] |
| Manuel Kaydırmalı Yakalama | [[⌃⇧3]] | [[Ctrl+Alt+Shift+3]] |
| Video ve Ses Kaydet | [[⌃⇧4]] | [[Ctrl+Alt+Shift+4]] |
| Webclip (Web kartı / Makale / Yer imi) | [[⌃⇧W]] | [[Ctrl+Alt+Shift+W]] |

**Pano Geçmişi** paleti (`⌃⇧V` / `Ctrl+Alt+Shift+V`) içindeyken:

| Eylem | macOS | Windows / Linux |
|:------|:------|:----------------|
| Seçili öğeyi önceki uygulamaya yapıştır | [[Enter]] | [[Enter]] |
| Düz metin olarak yapıştır | [[Shift+Enter]] | [[Shift+Enter]] |
| Seçili öğeyi Noteelus'a gönder | [[⌘Enter]] | [[Ctrl+Enter]] |
| Seçili öğeyi sabitle / sabitlemeyi kaldır | [[⌘P]] | [[Ctrl+P]] |

## Yazma, Biçimlendirme ve Tablolar

| Eylem | macOS | Windows / Linux |
|:------|:------|:----------------|
| Geçerli notta bul | [[⌘F]] | [[Ctrl+F]] |
| Geçerli notta bul ve değiştir | [[⌥⌘F]] | [[Ctrl+H]] |
| Kalın / İtalik / Altı çizili | [[⌘B]] / [[⌘I]] / [[⌘U]] | [[Ctrl+B]] / [[Ctrl+I]] / [[Ctrl+U]] |
| Bağlantı / not bağlantısı ekle | [[⌘K]] | [[Ctrl+K]] |
| Geri al / Yinele | [[⌘Z]] / [[⇧⌘Z]] | [[Ctrl+Z]] / [[Ctrl+Y]] |
| Sonraki / Önceki tablo hücresi | [[Tab]] / [[Shift+Tab]] | [[Tab]] / [[Shift+Tab]] |
| Aşağıya tablo satırı ekle | [[Enter]] | [[Enter]] |

## Yardımlı Video Düzenleyici

| Eylem | Kısayol |
|:------|:--------|
| Tamamlanan kesimin önizlemesini oynat / duraklat | [[Space]] |
| Oynatmayı baştan başlat | Yeniden başlat düğmesi |
| Başlangıcı / Bitişi burada işaretle | [[I]] / [[O]] |
| Oynatma konumunda bölümü böl | [[S]] |
| Video efektleri (Yakınlaştırma, Spot ışığı, Bulanıklaştırma, Hız) | Efektler düğmesinin üzerine gelin |
| Kare atla / ±1 sn atla | [[←]] / [[→]] (±1 sn için [[Shift]] basılı tutun) |
| Zaman çizelgesini yakınlaştır | [[⌘]] / [[Ctrl]] + kaydırma |

## Tek Sayfalık Sözdizimi Özeti

````markdown
# Başlık 1        ## Başlık 2
**kalın**  *italik*  ~~üstü çizili~~  `kod`  a -> b
:red[kırmızı]  :green[yeşil]  :blue[mavi]  :hl[vurgu]  :u[altı çizili]

- [ ] Kontrol listesi öğesi
> [!tip] Belirtme kutusu başlığı
> Faydalı ipucu metni.

:::details[Daraltılabilir bölüm]
Gizli ayrıntılar burada.
:::

::var[Bütçe ($)]{budget=2200}
::var-hide{left=${budget - sum(giderler.harcanan)}}
::note[Bağlı not]{ref=UUID}

Table: Giderler
| Kalem | Plan | Harcanan | Fark |
|:------|-----:|---------:|-----:|
| Yemek | 420 | 378 {bg=green} | =plan - harcanan |
| **Toplam** | =sum(giderler.plan) | =sum(giderler.harcanan) | =sum(giderler.fark) |

```graph-bar Bütçe {height=220 colors=blue,orange}
x: giderler.kalem
y: giderler.plan
y: giderler.harcanan
```

```map-3d Gezi {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
- Tokyo
```
````
