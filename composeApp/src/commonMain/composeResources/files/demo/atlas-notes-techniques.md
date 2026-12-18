# Notes techniques

## Demander les créneaux libres

```bash
curl -s "https://api.atlas.example/v1/creneaux?date=2027-01-15" \
  -H "Authorization: Bearer $JETON"
```

La réponse :

```json
{
  "date": "2027-01-15",
  "creneaux": [
    { "heure": "09:00", "libre": true },
    { "heure": "09:30", "libre": false }
  ]
}
```

## Le modèle dans l'application

```kotlin
data class Creneau(val heure: String, val libre: Boolean)

fun premierLibre(creneaux: List<Creneau>): Creneau? =
    creneaux.firstOrNull { it.libre }
```

La fonction `premierLibre` rend `null` quand la journée est pleine.

## Les codes d'erreur

| Code | Ce que ça veut dire | Que faire |
|:----:|:--------------------|:----------|
| `400` | Requête mal formée | Vérifier le format de la date |
| `401` | Jeton expiré | Se reconnecter |
| `409` {bg=red} | Créneau pris entre-temps | Proposer le suivant |
| `503` | Serveur en maintenance | Réessayer dans 5 minutes |

> [!caution]
> Ne jamais coller un vrai jeton dans une note : il partirait sur Drive avec elle.

## Schéma d'architecture

```board Architecture Atlas {file=d4e5f601-7a8b-4c9d-9e0f-112233445566.noteeboard h=320}
- @note[Projet Atlas : suivi](e7f2880a-6950-4820-8328-3d3663528768)
- [s1] App mobile
- [s2] API Atlas
- [s3] Base locale
- [s4] Paiement
```

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
