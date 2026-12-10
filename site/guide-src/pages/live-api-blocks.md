# Live Data (API Blocks)

An `api` block lets a note fetch live JSON data from any `https://` endpoint when you click refresh (**↻**), then weave those values right into your sentences, tables, and formulas.

## Your First API Block

Give the block a short name (letters, digits, or underscores) after ` ```api `, followed by `GET https://...`:

````markdown
```api weather
GET https://api.open-meteo.com/v1/forecast?latitude=48.85&longitude=2.35&current=temperature_2m,wind_speed_10m
```

Right now in Paris it is **$weather.current.temperature_2m °C** with wind at **$weather.current.wind_speed_10m km/h**.
````

- **On demand & offline safe**: Noteelus never fetches URLs silently in the background unless you refresh the block. Without internet, the rest of your note still works normally.
- **HTTPS only**: Plain `http://` endpoints are refused for safety.

## Dynamic Query Parameters

You can reference variables from the same note inside the URL using `${...}`:

````markdown
::var[Latitude]{lat=35.68}
::var[Longitude]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Keeping API Keys Safe (`{{key}}`)

Never paste a secret API key directly into a Markdown note! Instead:

1. Store your secret once in Noteelus's device-local key store, bound strictly to its destination hostname (for example `api.example.com`).
2. Reference it inside your header or URL with `{{my_key}}`:

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

Noteelus checks that the key is bound to `api.example.com` before sending and never writes the secret into the note file or logs.
