# Formüller, Alanlar ve Canlı Grafikler

Noteelus etkileşimli alanları, hesaplamalar, tablolar, grafikler ve seyahat haritaları için tam sözdizimi başvurusu.

## Etkileşimli Alanlar (`::var`)

Her `::var` satırı işlenmiş sayfada düzenlenebilir bir alana dönüşür. Sağda değiştirdiğinizde soldaki düz metin otomatik olarak güncellenir.

```markdown
::var[Ev sahibi adı]{host="Camille"}
::var[Aylık bütçe ($)]{budget=2450}
::var-edit-int[Misafirler]{guests=6}
::var[Ev yapımı hamur?]{homemade=true}
::var[Semt]{area=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}
::var-ro[Adres]{address="12 Maple Street"}
::var[Kişi başı pay ($)]{share=${budget / guests}}
::var-hide{remaining=${budget - sum(giderler.harcanan)}}
```

- `::var-edit-int` yalnızca tam sayıları kabul eder.
- `options=...` açılır seçim listesi oluşturur.
- `::var-ro` salt okunur bir alan gösterir.
- `::var-hide` bir alan kartı göstermeden değer hesaplar; böylece metinde doğrudan `$remaining` başvurusu kullanabilirsiniz.

## Satır İçi Matematik, Adlandırılmış Tablolar ve Notlar Arası Değerler

- Bir değişkeni metin içinde `$ad` ile gösterin veya `${...}` içinde bir ifade hesaplayın (örneğin `${budget - sum(giderler.harcanan)}`).
- Bir tabloyu adlandırmak için boru işaretli tablonun hemen üstüne `Table: Giderler` yazın. Formüller için hücrelere `=` ile başlayın (aynı satırdaki diğer sütunlara `=plan - harcanan` gibi veya tüm sütunlara `=sum(giderler.harcanan)` gibi başvurun) ve bir hücreyi renklendirmek için sonuna `{bg=green}`, `{bg=red}` veya `{bg=blue}` ekleyin.
- Bağlı bir nottaki (`::note[Bütçe]{budget=UUID}`) değerleri `$budget.remaining` biçiminde okuyun.

## 13 Yerleşik İşlevin Tamamı

| İşlev | Örnek | Hesapladığı değer |
|:------|:------|:------------------|
| `sum(list)` | `=sum(giderler.harcanan)` | Bir sütundaki veya listedeki sayıların toplamı |
| `avg(list)` | `=avg(giderler.harcanan)` | Sayıların ortalaması |
| `min(list)` | `=min(giderler.harcanan)` | En küçük sayı |
| `max(list)` | `=max(giderler.harcanan)` | En büyük sayı |
| `count(list)` | `=count(giderler.kalem)` | Boş olmayan öğelerin sayısı |
| `round(x, n)` | `=round(budget / 7, 2)` | `x` değerini `n` ondalık basamağa yuvarlar |
| `abs(x)` | `=abs(-45)` | Mutlak değer (`45`) |
| `floor(x)` | `=floor(7.8)` | Aşağı yuvarlar (`7`) |
| `ceil(x)` | `=ceil(7.2)` | Yukarı yuvarlar (`8`) |
| `if(cond, a, b)` | `=if(guests > 4, "Büyük masa", "Küçük")` | Doğruysa `a`, yanlışsa `b` seçer |
| `len(value)` | `=len(host)` | Metindeki karakter veya listedeki öğe sayısı |
| `upper(text)` | `=upper(host)` | BÜYÜK HARFLİ metin |
| `lower(text)` | `=lower(host)` | küçük harfli metin |

## Canlı Grafikler (`graph-line`, `graph-bar`, `graph-pie`)

Grafikleri tablo sütunlarından veya düz listelerden besleyin; `orange`, `blue`, `gold`, `green`, `violet`, `pink`, `teal` veya `red` kullanarak `{height=120..600 colors=...}` ayarlayın (ya da işlenmiş grafiğe tıklayarak bunları görsel olarak değiştirin):

::media{light="/assets/guide/guide-charts.jpg?v=1" dark="/assets/guide/guide-charts-dark.jpg?v=1" alt="Markdown tablo sütunlarından beslenen canlı çizgi grafik ve halka pasta grafik içeren Noteelus notu" caption="Doğrudan bir not içindeki tablo sütunlarından oluşturulan graph-line ve graph-pie blokları."}

````markdown
```graph-bar Planlanan vs Harcanan ($) {height=220 colors=blue,orange}
x: giderler.kalem
y: giderler.plan
y: giderler.harcanan
```

```graph-pie Bütçe Dağılımı {colors=violet,green,blue,orange,teal}
x: ["Kira", "Yemek", "Canlı"]
y: [1150, 378, 165]
```
````

## Harita Ayarları Başvurusu {#map-settings-reference}

Herhangi bir `map-3d` veya `map-2d` bloğunu üzerine gelindiğinde açılan araç çubuğundan ayarlayın veya metnini doğrudan düzenleyin:

````markdown
```map-3d Asya Gezisi {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  CDG havalimanından akşam kalkış.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Fuji Dağı manzaralı ryokan.
```
````

- **Başlık seçenekleri**: `height=280..680`, `style=dots|wireframe`, `color=orange|blue|gold|green|violet|pink|teal|red`, `unit=km|mi`, `timeline=full|minimal|off`, `route=on|off`, `visited=on|off`, `graticule=on|off`, `shadow=on|off` ve kaydedilen kamera görünümü `view=lat,lon,zoom`.
- **Adım alanları**: `date:` (`YYYY-MM-DD`), `mode:` (`auto`, `flight`, `land`, `boat`, `walk`), `coords:` (`lat, lon`), `pays:` / `country:` (2 harfli kod), düz metin notları ve `![Açıklama](photo.jpg)`.
