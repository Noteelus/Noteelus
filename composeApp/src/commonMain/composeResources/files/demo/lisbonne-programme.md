# Lisbonne, du 12 au 15 mars 2027

![Lisbonne au coucher du soleil](49920eb6-6357-4d78-baa9-cfd32945879a.png){w=80% align=center}

::var[Vol aller]{départ="ven. 12 mars, 7 h 05"}
::var-edit-int[Nombre de voyageurs]{voyageurs=2}
::var[Billets réservés ?]{billets=true}
::var[Quartier de l'hôtel]{quartier=Alfama options=Alfama,Baixa,"Bairro Alto",Belém}

Quatre jours dans le quartier de l'$quartier, ${if(billets, "billets en poche", "billets encore à prendre")}. Le budget est dans sa note : **$budget.coût €** à $voyageurs.

## Le programme

| Jour | Matin | Après-midi | Soir |
|:-----|:------|:-----------|:-----|
| Ven. 12 | Arrivée, tram 28 | Alfama, château Saint-Georges {bg=blue} | Dîner fado |
| Sam. 13 | Belém, pastéis de nata | Tour de Belém, monastère | Bairro Alto |
| Dim. 14 | LX Factory | Musée Gulbenkian {bg=green} | Coucher de soleil au Miradouro |
| Lun. 15 | Marché de Campo de Ourique | Retour, vol de 16 h 40 {bg=red} | |

En bleu le jour chargé, en vert le musée réservé, en rouge l'heure à ne pas rater.

## L'itinéraire

```map-2d Escapade au Portugal {height=320 color=orange}
- Paris
  date: 2027-03-12
  mode: flight
  Vol matinal vers Lisbonne

- Lisbonne
  date: 2027-03-12
  mode: land
  Alfama, Belém et le tram 28
  ![Lisbonne au coucher du soleil](49920eb6-6357-4d78-baa9-cfd32945879a.png)
  ![Le tram 28](60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png)

- Sintra
  date: 2027-03-14
  mode: land
  coords: 38.7979, -9.3906
  Palais de Pena et jardins de la Regaleira

- Cascais
  date: 2027-03-15
  mode: land
  coords: 38.6979, -9.4215
  Front de mer avant le retour
```

## La météo sur place

```api lisbonne
GET https://api.open-meteo.com/v1/forecast?latitude=38.72&longitude=-9.14&current=temperature_2m,wind_speed_10m
```

Touchez ↻ dans la boîte : il fait $lisbonne.current.temperature_2m °C à Lisbonne en ce moment, avec un vent de $lisbonne.current.wind_speed_10m km/h. L'adresse est celle d'Open-Meteo, gratuite et sans clé. Sans réseau, la boîte dit qu'elle n'a pas de réponse et le reste de la note s'affiche.

## Ce qu'on veut voir

![Le tram 28](60cfbe19-fdd4-4c48-b5c9-fec14eec0a93.png) ![Les toits de l'Alfama](49920eb6-6357-4d78-baa9-cfd32945879a.png){crop=0,45,55,40} ![Le pont sur le Tage](49920eb6-6357-4d78-baa9-cfd32945879a.png){crop=55,40,45,45}

Et le tram 28 qui passe, en GIF animé : il joue tout seul dans la note. Passez le pointeur dessus, ou touchez-le : son bouton rond le met en pause et le relance (au doigt, « Agrandir » à côté l'ouvre en grand ; à la souris, un appui long dessus l'ouvre). Réglages › Apparence › « Animer les GIF » les fige tous sur leur première image.

![Le tram 28 qui passe](f288ffa1-e4a0-45a6-aa4d-5c4a7697478f.gif){w=50% align=center}

## Les papiers

![Réservation de l'hôtel](c14a2b08-3f47-4683-96b3-c897c396430f.pdf)

::note[La valise]{valise=421f3be8-6db7-4ea1-8da1-b183f9f20180}
::note[Budget du voyage]{budget=86363948-8cea-48f0-9d0b-00a5369324cb}

---

Retour au point de départ :

::note[Bienvenue]{bienvenue=9d589599-f801-4186-9c2a-660621359295}
