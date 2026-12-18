# Live Web Data (API Blocks)

An `api` block lets a note fetch live JSON data from an `https://` address **only when you click refresh (↻)**, such as checking current weather inside a trip note, and display any field in your text or tables.

::media{light="/assets/guide/guide-api-blocks.jpg?v=1" dark="/assets/guide/guide-api-blocks-dark.jpg?v=1" alt="Noteelus Live API Block showing refreshed Lisbon weather data and formatted formula result inside a note" caption="A live Open-Meteo API block fetched directly inside a note, with formatted values reused in formulas and status badges."}

## Example: Live Destination Weather

Open-Meteo is free and needs no API key. Add this block to a travel note:

````markdown
```api lisbon
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

Right now in Lisbon it is **$lisbon.current.temperature_2m °C** with wind at **$lisbon.current.wind_speed_10m km/h**.
````

- **On demand & offline safe**: Nothing runs in the background. When you are offline, the box reports no connection and the rest of your note works as usual.
- **HTTPS only**: Plain `http://` addresses are refused.

## Dynamic Parameters From Note Fields

You can insert variables from the same note into the URL with `${...}`:

````markdown
::var[Latitude]{lat=35.68}
::var[Longitude]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Device-Local API Keys (`{{key}}`)

Never paste a private API key directly into a Markdown note:

1. Save the key once inside Noteelus's local key store on your device, bound strictly to one destination host (for example `api.example.com`).
2. Reference it safely with `{{my_key}}` inside a header or URL:

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

Noteelus checks that the key is bound to `api.example.com` before sending and never stores the secret inside your note text or sync files.
