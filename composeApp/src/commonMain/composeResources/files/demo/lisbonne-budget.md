# Budget du voyage

::var-edit-int[Nombre de voyageurs]{voyageurs=2}
::var-edit-int[Nombre de nuits]{nuits=3}
::var[Prix de la chambre par nuit (€)]{chambre=95}

Table: Dépenses
| Poste | Par personne (€) | Total (€) |
|:------|-----------------:|----------:|
| Avion aller-retour | 142 | =par_personne * voyageurs |
| Hôtel | =chambre * nuits / voyageurs | =chambre * nuits |
| Repas | 120 | =par_personne * voyageurs |
| Transports, billets de 24 h | 25 | =par_personne * voyageurs |
| Visites | 48 | =par_personne * voyageurs |
| **Total** | =sum(dépenses.par_personne) | =sum(dépenses.total) |

::var-hide{coût=${sum(dépenses.total)}}

Le voyage coûte **$coût €**, soit ${coût / voyageurs} € par personne et ${round(coût / voyageurs / (nuits + 1))} € par personne et par jour.

```graph-pie Où part l'argent {colors=blue,violet,gold,teal,green}
x: dépenses.poste
y: dépenses.total
```

::note[Lisbonne : le programme]{programme=5aa42d76-eed1-4a1a-b486-3589d8396fc1}

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
