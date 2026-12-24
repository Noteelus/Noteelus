# Yazma, Biçimlendirme ve Not Bağlantıları

Alt araç çubuğu düğmelerini kullanarak notları biçimlendirin veya Bölünmüş Görünümde doğrudan düz Markdown yazın. Katı Markdown'ın aksine, **tek bir satır sonu Enter'a bastığınız yerde hemen görünür**.

## Metin Stilleri, Renkler ve Vurgular

:::example[Metin stilleri ve satır içi renkler]
**Kalın**, *italik*, ***ikisi birden***, ~~üstü çizili~~ ve `satır içi kod`.

:red[Acil], :green[onaylandı], :blue[referans], :hl[vurgulandı] ve :u[altı çizili].

Rota: Paris -> Lizbon.
---result---
**Kalın**, *italik*, ***ikisi birden***, ~~üstü çizili~~ ve `satır içi kod`.

:red[Acil], :green[onaylandı], :blue[referans], :hl[vurgulandı] ve :u[altı çizili].

Rota: Paris -> Lizbon.
:::

> [!note] Düz karakter olarak semboller
> Bir sembolü düz metin olarak korumak için önüne ters eğik çizgi `\` koyun (örneğin `\$bütçe` veya `\*italik değil\*`).

## Başlıklar, Listeler ve Etkileşimli Kontrol Listeleri

Başlıklar için satıra `#` ile `######` arası işaretlerle, madde işaretli listeler için `-` ile, numaralı listeler için `1.` ile ve doğrudan işlenmiş sayfada işaretleyebileceğiniz etkileşimli onay kutuları için `- [ ]` veya `- [x]` ile başlayın.

:::example[Etkileşimli kontrol listeleri]
- [x] Alfama'da otel rezervasyonu yap
- [ ] Çevrimdışı haritayı indir
- [ ] Evrensel priz adaptörünü koy
---result---
- [x] Alfama'da otel rezervasyonu yap
- [ ] Çevrimdışı haritayı indir
- [ ] Evrensel priz adaptörünü koy
:::

## Belirtme Kutuları ve Daraltılabilir Bölümler

Önemli noktalara dikkat çekmek için belirtme kutularını (`tip`, `note`, `important` veya `warning`) kullanın:

```markdown
> [!tip] İsteğe bağlı başlık
> Faydalı hatırlatma veya ipucu.

> [!warning]
> Bunu yapmadan önce dikkat edin.
```

Uzun kontrol listelerini veya ek ayrıntıları daraltılabilir bir `:::details` bloğunun içine gizleyin (açık başlaması için `{open}` ekleyin):

```markdown
:::details[Bavul listesini genişletmek için tıklayın]
- Yağmurluk
- Seyahat şarj cihazı
:::

:::details[Varsayılan olarak açık]{open}
Otomatik olarak genişletilmiş başlar.
:::
```

## Web Bağlantıları ve Bağlı Notlar

- **Web bağlantıları**: Herhangi bir `https://...` adresini doğrudan yapıştırın veya `[Noteelus](https://noteelus.github.io/)` şeklinde yazın. Her Alan, Kapsayıcı, Klasör veya Not için bağlantıları hangi tarayıcının açacağını seçebilirsiniz (bkz. [Alanlar, Tarayıcılar ve Hızlı Arama](/guide/spaces-and-organization/#choose-which-web-browser-opens-your-links)).
- **Başka bir not bağlayın**: Çalışma alanınızdaki herhangi bir notu seçmek için düzenleyicide `::note[` yazın (veya araç çubuğunda **Not bağla** düğmesine tıklayın):

```markdown
::note[Aylık Bütçe]{budget=c436986d-64b8-4c57-91d0-789b124f22ba}
```

Karta tıkladığınızda o not açılır; ayrıca geçerli notun içinden o notun değişkenlerini (örneğin `$budget.remaining`) okuyabilirsiniz.

## Web Klipleri (Görsel Kartlar) {#web-clips-visual-cards}

[Menü Çubuğu Webclip](/guide/quick-capture-and-clipboard/#4-quick-note-screen-ocr-webclip) ile bir sayfa kaydettiğinizde Noteelus bir `:::webclip` kapsayıcı bloğu (`mode="easel"`, `mode="article"` veya `mode="bookmark"`) ekler:

```markdown
:::webclip[Noteelus Kullanım Kılavuzu]{url="https://noteelus.github.io/guide/" mode="easel" vw=1280 vh=800 sy=0 updated="2026-12-11T09:00:00Z" domain="noteelus.github.io"}
![Noteelus Kullanım Kılavuzu](webclip_snapshot.png)
:::
```

- **Web kartı (`easel`)**: Yakalanan anlık görüntüyü tek tıkla **Yenile** düğmesi ve isteğe bağlı `crop="left,top,width,height"` / kaydırma (`vw`, `vh`, `sy`) öznitelikleriyle etkileşimli bir kart içinde gösterir.
- **Makale (`article`)** ve **Yer imi (`bookmark`)**: Çıkarılan çevrimdışı Markdown gövdesini veya özet `excerpt` metnini aynı `:::webclip` bloğu içinde saklar; böylece her şey notunuzla birlikte düzenli şekilde taşınır.

## Metin İçinde Görselleri Boyutlandırma ve Yerleştirme

Görsel **Fotoğraf Düzenleyici**'yi kullanmanın yanı sıra, gömülü bir fotoğrafın sayfada nasıl görüneceğini isteğe bağlı özniteliklerle ayarlayabilirsiniz:

```markdown
![Lizbon gün batımı](photo.png){w=60% align=center}
![Yakınlaştırılmış ayrıntı](photo.png){w=40% crop=50,10,45,60}
![Döndürülmüş](photo.png){w=30% rot=90}
```

## Tablo İçinde Görseller ve Onay Kutuları

Görsel kontrol listeleri, karşılaştırma matrisleri veya bavul tabloları oluşturmak için gömülü görselleri (`![Alt](photo.png)`) ve etkileşimli onay kutularını (`[ ]` / `[x]`) doğrudan tablo hücrelerinin içine yerleştirebilirsiniz. Büyük tablolar, uzun notlarda hızlı kalmak için akıcı şekilde kayar ve sanallaştırılır.
