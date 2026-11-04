# Courses de la semaine
## Marché du samedi

Liste pour **samedi matin**, à finir :red[avant midi] ; horaires sur [le site du marché](https://example.com/horaires).

::var[Budget (€)]{budget=80}
::var[Courses faites ?]{fait=false}
::var[Magasin]{magasin=marché options=marché,supérette}

Table: courses
| Article | Qté | Prix (€) | Total (€)   |
|---------|----:|---------:|------------:|
| Pâtes   | 2   | 1.20     | =qté * prix |
| Café    | 1   | 6.50     | =qté * prix |
| Fruits  | 3   | 2.10     | =qté * prix |

::var-hide{reste=${budget - sum(courses.total)}}

Sur $budget €, il reste **$reste €**, soit ${reste / 3} € par personne.

- [x] Acheter le café
- [ ] Passer au $magasin

> Ne jamais faire les courses le ventre vide.

---

```graph-bar Dépenses (€)
x: courses.article
y: courses.total
```

```graph-line Températures (°C)
x: [8, 12, 16]
y: [10, 14, 12]
```

![La plage](3f2a9c1e-5b7d-4c1a-9e0f-2a6b8c4d1e93.jpg) ![Le phare](9b1c07d4-2e6f-4a8b-b1c3-5d7e9f0a2b4c.jpg)

```api meteo
GET https://api.open-meteo.com/v1/forecast?latitude=45.78&longitude=3.08&current=temperature_2m&hourly=temperature_2m
```

Il fait $meteo.current.temperature_2m °C à Clermont, au plus ${max(meteo.hourly.temperature_2m)} °C.

```graph-line Prévisions (°C)
x: meteo.hourly.time
y: meteo.hourly.temperature_2m
```

```api gh
GET https://api.github.com/user
Authorization: Bearer {{github}}
```

J'ai $gh.public_repos dépôts publics sur GitHub.

```kotlin
fun total(qte: Int, prix: Double) = qte * prix
```

::note[Budget annuel]{annuel=7c9e6679-7425-40de-944b-e07fc1f90ae7}

Épargne prévue cette année : $annuel.epargne €.

## En plus

> [!tip]
> Prendre les sacs : il en faut ${ceil(count(courses.article) / 2)}.

::var[Mot pour le marchand]{mot="Pas de sac, merci"}

Table : sorties
| Sortie    | Prix               |
|-----------|-------------------:|
| Cinéma    | 9,50               |
| Musée     | 12                 |
| Concert   |                    |
| **Total** | =sum(sorties.prix) |

:::details[Liste dictée et ticket]

![Liste dictée](5c1d2e3f-4a5b-4c6d-8e7f-9a0b1c2d3e4f.m4a)

![Ticket de caisse](a7e2b9c4-1d3f-4e5a-9b6c-7d8e9f0a1b2c.pdf)

:::
