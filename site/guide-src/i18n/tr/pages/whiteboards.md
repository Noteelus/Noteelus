# Sonsuz Beyaz Tahtalar

Noteelus içinde mimari diyagramlar, zihin haritaları ve görsel panolar çizin; isterseniz ağaçta bağımsız bir `.noteeboard` dosyası olarak, isterseniz herhangi bir Markdown notunun içine gömülü şekilde kullanın.

::media{light="/assets/guide/guide-whiteboard.jpg?v=1" dark="/assets/guide/guide-whiteboard-dark.jpg?v=1" alt="Gruplanmış şekiller, etiketli bağlantılar, yapışkan not, bağlı not kartı ve mini harita içeren Noteelus Sonsuz Beyaz Tahta" caption="Çerçeveler, şekiller, dik açılı bağlantılar, yapışkan not, bağlı not kartı ve canlı mini harita ile Architecture Atlas görünümü."}

## Tuvale Neler Ekleyebilirsiniz

- **Şekiller ve Çerçeveler**: İlgili düğümleri gruplamak için dikdörtgenler, yuvarlatılmış kutular, eşkenar dörtgenler, daireler ve başlıklı çerçeveler.
- **Yapışkan Notlar ve Metin**: Renkli yapışkan notlar ve serbest yerleştirilen metin etiketleri.
- **Bağlantılar**: İsteğe bağlı etiketli oklar ve kenarlara oturan dik açılı bağlantılar.
- **Serbest Çizim**: Düzenli diyagramların yanında hızlı eskizler için kalem aracı.
- **Bağlı Not Kartları**: Notu canlı önizleme kartı olarak tahtaya bırakın ve doğrudan ilgili Markdown notunu açın.
- **Gezinme ve Mini Harita**: Sonsuz tuvalde yakınlaştırıp kaydırın, ızgarayı açıp kapatın ve sağ alttaki mini harita ile içeriğe odaklanın.

## Bağımsız Tahta ve Not İçi Tahta

- **Bağımsız tahta**: Kenar çubuğundan veya klasör menüsünden oluşturun; aktif Alan içinde tam genişlikte açılır ve notlarınızla birlikte eşzamanlanır.
- **Not içi tahta**: Metin, tablo ve diyagramların aynı sayfada kalması için `.noteeboard` dosyasını bir notun içine gömün.

## Söz Dizimi Referansı

Mevcut bir tahta dosyasını `board` kod bloğuyla Markdown notuna gömün:

````markdown
```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=320}
```
````

- `file`: Etkin Alanın dosyalar klasöründe kayıtlı `.noteeboard` dosya adı.
- `h`: Not içindeki isteğe bağlı önizleme yüksekliği (ör. `240` ile `560` arası).
