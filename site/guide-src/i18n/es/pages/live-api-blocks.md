# Datos web en vivo (bloques API)

Un bloque `api` permite que una nota consulte datos JSON en directo desde una dirección `https://` **solo cuando haces clic en consultar de nuevo (↻)**, por ejemplo para ver el tiempo actual dentro de una nota de viaje, y mostrar cualquier campo en tu texto o tablas.

::media{light="/assets/guide/guide-api-blocks.jpg?v=2" dark="/assets/guide/guide-api-blocks-dark.jpg?v=2" alt="Bloque API en vivo en Noteelus mostrando el clima actualizado de Lisboa y el resultado formateado en una fórmula" caption="Bloque API de Open-Meteo consultado dentro de una nota, con valores en directo reutilizados en fórmulas y texto."}

## Ejemplo: el tiempo en vivo en tu destino

Open-Meteo es gratuito y no requiere clave API. Añade este bloque a una nota de viaje:

````markdown
```api lisbon
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

Ahora mismo en Lisboa hace **$lisbon.current.temperature_2m °C** con viento de **$lisbon.current.wind_speed_10m km/h**.
````

- **Bajo demanda y seguro sin conexión**: No se ejecuta nada en segundo plano. Cuando no tienes conexión, la tarjeta indica sin red y el resto de tu nota funciona con normalidad.
- **Solo HTTPS**: Las direcciones `http://` sin cifrar se rechazan.

## Parámetros dinámicos desde campos de la nota

Puedes insertar variables de la misma nota dentro de la URL con `${...}`:

````markdown
::var[Latitud]{lat=35.68}
::var[Longitud]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Claves API locales del dispositivo (`{{key}}`)

Nunca pegues una clave API privada directamente en una nota Markdown:

1. Guarda la clave una vez en el almacén local de claves de Noteelus en tu dispositivo, vinculada estrictamente a un único sitio de destino (por ejemplo `api.example.com`).
2. Referénciala de forma segura con `{{my_key}}` dentro de una cabecera o URL:

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

Noteelus comprueba que la clave esté vinculada a `api.example.com` antes de enviarla y nunca guarda el secreto en el texto de la nota ni en los archivos sincronizados.
