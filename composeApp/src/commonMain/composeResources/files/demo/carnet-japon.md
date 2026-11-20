# Carnet de voyage : Japon & Corée

Deux semaines entre Tokyo, Kyoto et Séoul : le trajet complet sur le globe 3D, puis le détail du parcours en train sur la carte 2D. Survolez la carte pour afficher la barre discrète (**3D | 2D**, **+ Étape**, réglages, plein écran) ou cliquez sur une étape pour la centrer et la modifier.

## L'itinéraire complet

```map-3d Japon & Corée 2026 {height=380 style=dots color=orange unit=km}
- Paris
  date: 2026-04-02
  mode: flight
  Départ CDG, vol de nuit vers Haneda.

- Tokyo
  date: 2026-04-03
  mode: land
  Shibuya, Yanaka et les premiers cerisiers.

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Ryokan, onsen et vue sur le mont Fuji.

- Kyoto
  date: 2026-04-07
  mode: land
  Fushimi Inari à l'aube, balade à Gion.

- Hiroshima
  date: 2026-04-10
  mode: boat
  Traversée en ferry vers l'île de Miyajima.

- Séoul
  date: 2026-04-12
  mode: flight
  Bukchon Hanok, marché de Gwangjang et Seongsu.
```

> [!tip] Planche imprimable & zoom fluide
> Au repos comme à l'export PDF, aucun bouton ne surcharge la page. Survolez la carte pour passer en **2D**, zoomer sur un pays (le globe en points fond alors automatiquement en relief papier net) ou ajouter une étape.

## Le tronçon en Shinkansen (vue 2D)

La même syntaxe avec `map-2d` ouvre directement la carte Blueprint, cadrée sur la région du trajet :

```map-2d Parcours rail au Japon {height=320 color=blue timeline=off}
- Tokyo
  date: 2026-04-03
  mode: land
  Gare de Tokyo

- Hakone
  date: 2026-04-05
  mode: land
  coords: 35.2324, 139.1069
  Odawara → téléphérique

- Kyoto
  date: 2026-04-07
  mode: land
  Shinkansen Nozomi (2 h 10)

- Hiroshima
  date: 2026-04-10
  mode: land
  Parc du Mémorial
```

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
