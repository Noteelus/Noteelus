# Budget de novembre

::var[Salaire net (€)]{salaire=2450}
::var[Épargne visée (€)]{épargne=300}

Table: Dépenses
| Poste | Prévu (€) | Dépensé (€) | Écart (€) |
|:------|----------:|------------:|----------:|
| Loyer | 780 | 780 | =prévu - dépensé |
| Courses | 350 | 312,40 | =prévu - dépensé |
| Transports | 75 | 75 | =prévu - dépensé |
| Loisirs | 120 | 164,90 {bg=red} | =prévu - dépensé |
| Abonnements | 45 | 41,98 | =prévu - dépensé |
| **Total** | =sum(dépenses.prévu) | =sum(dépenses.dépensé) | =sum(dépenses.écart) |

::var-hide{reste=${salaire - sum(dépenses.dépensé) - épargne}}

Après l'épargne de $épargne €, il reste **$reste €** pour la fin du mois.

> [!warning] Les loisirs dépassent
> ${abs(dépenses.écart[3])} € de plus que prévu : deux concerts le même mois.

```graph-pie Où va l'argent {colors=violet,green,blue,orange,teal}
x: dépenses.poste
y: dépenses.dépensé
```

```graph-bar Prévu et dépensé (€) {height=240 colors=blue,orange}
x: dépenses.poste
y: dépenses.prévu
y: dépenses.dépensé
```

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
