# Projet Atlas : suivi

*La nouvelle application de réservation de l'agence. Livraison prévue le 31 janvier 2027.*

::var[Où en est le projet]{statut="En cours" options="À lancer","En cours","En recette",Livré}
::var[Avancement réel (%)]{avancement=47}
::var[Budget validé par le client ?]{budget=true}
::var-ro[Cheffe de projet]{cheffe="Inès Moreau"}

## Les lots

Table: Lots
| Lot | Responsable | Prévus (j) | Passés (j) | Reste (j) | État |
|:----|:------------|-----------:|-----------:|----------:|:----:|
| Maquettes | Inès | 12 | 12 | =prévus - passés | Fini {bg=green} |
| API de réservation | Karim | 25 | 19 | =prévus - passés | En cours {bg=blue} |
| Paiement | Léa | 15 | 6 | =prévus - passés | En retard {bg=red} |
| Tests | Karim | 10 | 0 | =prévus - passés | À faire |
| **Total** | | =sum(lots.prévus) | =sum(lots.passés) | =sum(lots.reste) | |

Il reste **${sum(lots.reste)} jours** de travail : à trois, environ ${ceil(sum(lots.reste) / 3)} jours ouvrés.

```graph-bar Jours par lot {colors=blue,orange}
x: lots.lot
y: lots.prévus
y: lots.passés
```

## L'avancement

Table: Progression
| Mois | Prévu (%) | Réel (%) |
|:-----|----------:|---------:|
| Septembre | 10 | 10 |
| Octobre | 30 | 28 |
| Novembre | 55 | =avancement |

```graph Avancement prévu et réel (%) {colors=teal,orange}
x: progression.mois
y: progression.prévu
y: progression.réel
```

## La maquette du chargement

L'animation validée par le client, à reprendre telle quelle :

![La barre de chargement](81e15542-1f2b-4744-bfc3-6e8f11fed631.mp4){w=60% align=center}

:::details[Les décisions déjà prises]

- **3 septembre** : une seule base de code pour iPhone et Android.
- **15 octobre** : le paiement passe par le prestataire actuel de l'agence.
- **10 novembre** : la date de livraison est maintenue.

:::

::note[Réunion du 10 novembre]{reunion=555d2965-36c6-4af9-bfca-b686df505346}
::note[Notes techniques]{technique=1c917f11-2fdf-4845-a1a0-c1f5bd83020d}

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
