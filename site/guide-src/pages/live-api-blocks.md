# Live Web Data (API Blocks)

Want to check the live weather at your travel destination right inside your trip note — or pull fresh public JSON data into a table or summary? An `api` block fetches an `https://` URL **only when you click refresh (↻)** and lets you display any field right in your text.

## Example: Live Destination Weather

Open-Meteo is free and requires no account or API key. Drop this block into a travel note:

````markdown
```api lisbon
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

Right now in Lisbon it is **$lisbon.current.temperature_2m °C** with wind at **$lisbon.current.wind_speed_10m km/h**.
````

- **On demand & offline friendly**: Nothing runs behind your back. If you are offline on a plane, the box simply notes there is no network and the rest of your note works normally.
- **HTTPS only**: Unencrypted `http://` addresses are refused for safety.

## Using Your Own Variables in the URL

You can insert note variables inside the address with `${...}`:

````markdown
::var[Latitude]{lat=35.68}
::var[Longitude]{lon=139.69}

```api forecast
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Keeping Private API Keys Off Your Notes (`{{key}}`)

If a web service requires a personal API key, **never paste the secret into a note**:

1. Save the key once inside Noteelus's device-local key store, locked strictly to that one website (for example `api.example.com`).
2. Reference it safely with `{{my_key}}` in your header or URL:

````markdown
```api metrics
GET https://api.example.com/v1/summary
Authorization: Bearer {{my_key}}
```
````

Noteelus verifies that the key is bound to `api.example.com` before sending and never saves the secret into your note file or sync history.
