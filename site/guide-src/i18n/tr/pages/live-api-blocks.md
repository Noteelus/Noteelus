# Canlı Web Verisi (API Blokları)

Bir `api` bloğu, bir notun **yalnızca yenile (↻) düğmesine tıkladığınızda** bir `https://` adresinden canlı JSON verisi çekmesini (örneğin bir seyahat notu içinde güncel hava durumunu kontrol etmesini) ve metninizde veya tablolarınızda herhangi bir alanı göstermesini sağlar.

::media{light="/assets/guide/guide-api-blocks.jpg?v=1" dark="/assets/guide/guide-api-blocks-dark.jpg?v=1" alt="Lizbon canlı hava durumu verisini ve biçimlendirilmiş formül sonucunu gösteren Noteelus API bloğu" caption="Doğrudan not içinde yenilenen canlı Open-Meteo API bloğu ve formüllerde kullanılan alanlar."}

## Örnek: Gidilecek Yerde Güncel Hava Durumu

Open-Meteo ücretsizdir ve API anahtarı gerektirmez. Bir seyahat notuna şu bloğu ekleyin:

````markdown
```api lisbon
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

Şu anda Lizbon'da hava sıcaklığı **$lisbon.current.temperature_2m °C**, rüzgar hızı **$lisbon.current.wind_speed_10m km/h**.
````

- **İsteğe bağlı ve çevrimdışı güvenli**: Arka planda hiçbir şey çalışmaz. Çevrimdışı olduğunuzda kutu bağlantı olmadığını bildirir ve notunuzun geri kalanı her zamanki gibi çalışır.
- **Yalnızca HTTPS**: Düz `http://` adresleri reddedilir.

## Not Alanlarından Dinamik Parametreler

Aynı nottaki değişkenleri `${...}` ile URL'nin içine yerleştirebilirsiniz:

````markdown
::var[Enlem]{lat=35.68}
::var[Boylam]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Cihaza Özel Yerel API Anahtarları (`{{key}}`)

Özel bir API anahtarını asla doğrudan bir Markdown notuna yapıştırmayın:

1. Anahtarı bir kez cihazınızdaki Noteelus yerel anahtar deposuna kaydedin; anahtar yalnızca tek bir hedef sunucuya bağlanır (örneğin `api.example.com`).
2. Üst bilgi veya URL içinde `{{my_key}}` yazarak güvenli şekilde başvurun:

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

Noteelus göndermeden önce anahtarın `api.example.com` adresine bağlı olduğunu doğrular ve gizli anahtarı asla not metninizde veya eşitleme dosyalarınızda saklamaz.
