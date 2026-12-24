# Données web en direct (blocs API)

Un bloc `api` permet à une note de récupérer des données JSON en direct depuis une adresse `https://` **uniquement lorsque vous cliquez sur actualiser (↻)**, par exemple pour vérifier la météo actuelle dans une note de voyage, et d'afficher n'importe quel champ dans votre texte ou vos tableaux.

::media{light="/assets/guide/guide-api-blocks.jpg?v=2" dark="/assets/guide/guide-api-blocks-dark.jpg?v=2" alt="Bloc API en direct dans Noteelus affichant la météo actualisée à Lisbonne et une formule formatée" caption="Un bloc API Open-Meteo actualisé directement dans la note, dont les valeurs sont réutilisées dans le texte et les formules."}

## Exemple : météo en direct de votre destination

Open-Meteo est gratuit et ne demande aucune clé API. Ajoutez ce bloc dans une note de voyage :

````markdown
```api lisbonne
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

En ce moment à Lisbonne, il fait **$lisbonne.current.temperature_2m °C** avec un vent à **$lisbonne.current.wind_speed_10m km/h**.
````

- **À la demande et sûr hors ligne** : rien ne s'exécute en arrière-plan. Hors connexion, l'encadré indique simplement l'absence de réseau et le reste de votre note fonctionne normalement.
- **HTTPS uniquement** : les adresses `http://` non chiffrées sont refusées.

## Paramètres dynamiques depuis les champs de la note

Vous pouvez insérer des variables de la même note dans l'URL avec `${...}` :

````markdown
::var[Latitude]{lat=35.68}
::var[Longitude]{lon=139.69}

```api prevision
GET https://api.open-meteo.com/v1/forecast?latitude=${lat}&longitude=${lon}&current=temperature_2m
```
````

## Clés API stockées localement (`{{key}}`)

Ne collez jamais une clé API privée directement dans le texte d'une note Markdown :

1. Enregistrez la clé une seule fois dans le coffre de clés local de Noteelus sur votre appareil, liée strictement à un seul hôte de destination (par exemple `api.example.com`).
2. Référencez-la en toute sécurité avec `{{ma_cle}}` dans un en-tête ou une URL :

````markdown
```api metriques
GET https://api.example.com/v1/summary
Authorization: Bearer {{ma_cle}}
```
````

Noteelus vérifie que la clé correspond bien à `api.example.com` avant l'envoi et ne stocke jamais le secret dans le texte de votre note ni dans les fichiers synchronisés.
