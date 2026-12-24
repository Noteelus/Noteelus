# Bütçeler, Tarifler ve Canlı Listeler

Noteelus sıradan notların içinde toplamları hesaplayabilir, miktarları ölçekleyebilir ve grafikleri güncelleyebilir; böylece günlük hesaplamalar için ayrı bir elektronik tablo açmanıza gerek kalmaz.

## Tarifleri Otomatik Ölçekleyin

Bir tarif notunun üstüne **Porsiyon** sayacı koyun. Bu sayıyı 2, 6 veya 10 misafir için değiştirdiğinizde tablodaki tüm malzeme gramajları anında güncellenir. Ayrıca uyumlu hazırlık notlarını göstermek için bir Evet/Hayır anahtarı (örneğin *Ev yapımı hamur?*) ekleyebilirsiniz.

::media{light="/assets/guide/guide-recipe.jpg?v=3" dark="/assets/guide/guide-recipe-dark.jpg?v=3" alt="Porsiyon sayacı, ev yapımı hamur anahtarı ve otomatik ölçeklenen malzeme tablosuyla Noteelus'taki Büyükannenin Elmalı Tart tarifi notu." caption="Tüm malzeme miktarlarını otomatik olarak yeniden hesaplamak için sayfadaki 'Kaç porsiyon?' değerini değiştirin."}

> [!tip] Yemek yaparken kullanışlıdır
> Bilgisayarınızda pencereyi üstte sabitleyin (*Her zaman üstte*) veya tarifi [Bilgisayar ve Telefon Eşitleme](/guide/phone-and-sync/) aracılığıyla Android telefonunuzda açın. Hatta adımların hemen altına kısa bir mutfak zamanlayıcısı ses klibi bile ekleyebilirsiniz.

## Aylık ve Gezi Bütçelerini Takip Edin

Planlanan ve gerçekleşen harcamaları basit bir tabloya yazın. Bir sayıyı değiştirdiğinizde satır farkları, sütun toplamları, kalan bakiyeniz ve gömülü grafikler anında güncellenir.

::media{light="/assets/guide/guide-smart-notes.jpg?v=3" dark="/assets/guide/guide-smart-notes-dark.jpg?v=3" alt="Etkileşimli bütçe kartı, hesaplanan Giderler tablosu ve Planlanan vs Harcanan çubuk grafiğiyle Noteelus Bölünmüş Görünümdeki Aylık Bütçe notu." caption="Toplamları, kalan bütçeyi ve çubuk grafikleri hemen güncellemek için notta veya tabloda bir sayıyı düzenleyin."}

:::example[Canlı aylık bütçe örneği]
::var[Aylık bütçe ($)]{budget=2200}

Table: Giderler
| Kalem | Plan | Harcanan | Fark |
|:------|-----:|---------:|-----:|
| Kira | 1150 | 1150 | =plan - harcanan |
| Yemek | 420 | 378 {bg=green} | =plan - harcanan |
| Canlı | 120 | 165 {bg=red} | =plan - harcanan |
| **Toplam** | =sum(giderler.plan) | =sum(giderler.harcanan) | =sum(giderler.fark) |

Kalan: **${budget - sum(giderler.harcanan)} USD**
---result---
::var[Aylık bütçe ($)]{budget=2200}

| Kalem | Plan | Harcanan | Fark |
|:------|-----:|---------:|-----:|
| Kira | 1150 | 1150 | 0 |
| Yemek | 420 | 378 {bg=green} | 42 |
| Canlı | 120 | 165 {bg=red} | -45 |
| **Toplam** | 1690 | 1693 | -3 |

Kalan: **507 USD**
:::

## Araç Çubuğuyla Tablo ve Grafik Oluşturun

Canlı notları kullanmak için sözdizimini ezberlemeniz gerekmez:

- **Hazır bloklar ekleyin**: Başlangıç şablonu eklemek için alt araç çubuğunda **Alan**, **Tablo** veya **Grafik** düğmesine tıklayın (veya notun içinde sağ tıklayın).
- **Hızlı tablo düzenleme**: Bir tablonun üzerine gelin ve sütun ya da satır eklemek için sağ veya alt kenarındaki **+** düğmelerine tıklayın. Hücreler arasında geçmek için [[Tab]], aşağıya yeni satır eklemek için [[Enter]] tuşuna basın veya bir hücreyi yeşil, kırmızı ya da mavi renklendirmek için sağ tıklayın. Tablo hücrelerinin içine doğrudan **gömülü görseller ve etkileşimli onay kutuları** da yerleştirebilirsiniz.
- **Görsel grafik denetimleri**: Herhangi bir grafiğe (**Çizgi**, **Çubuk** veya **Pasta**) tıklayın veya üzerine gelin; metni düzenlemeden türünü, renklerini, başlığını veya yüksekliğini değiştirin.

*(13 yerleşik işlevin tamamı, açılır liste alanları ve notlar arası toplamlar için [Formüller, Alanlar ve Canlı Grafikler](/guide/formulas-and-charts/) sayfasına bakın.)*
