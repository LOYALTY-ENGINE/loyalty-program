# Plans et limites

Le noyau dit ce qu'un plan autorise, Loyalty compte. Tout est compté par organisation.

| Clé | Ce qui est compté | Au-delà |
|---|---|---|
| `loyalty.members` | Membres ayant un compte de points | Refus des nouveaux membres ; les autres continuent |
| `loyalty.events.per_month` | Événements traités dans la fenêtre du plan | Signalé, jamais refusé |
| `loyalty.rules` | Règles non archivées | Création refusée |
| `loyalty.campaigns` | Campagnes ni terminées ni annulées | Création refusée |
| `loyalty.promos` | Offres actives et non expirées | Activation refusée |
| `loyalty.referral` | Programme de parrainage actif | Activation refusée si la fonctionnalité n'est pas incluse |

## Activation

`KERNEL_PLANS_ENABLED=false` (défaut) : on compte, on ne refuse rien. Passer à `true` quand
`GET /api/client-applications/me` renverra `plan`. La requête précise l'organisation par
`X-Organization-Id` ; **à confirmer avec Yowyob**, le cahier ne le dit pas. Une réponse portant
sur une autre organisation est ignorée.

## Règles

- Limite `null` : sans limite. Clé absente : pas de limite non plus, avec un avertissement au journal.
- Noyau indisponible : dernier plan connu, sinon aucune limite. Lecture gardée deux minutes.
- Plan rétrogradé : rien n'est supprimé, seules les créations suivantes sont refusées.
- Un événement rejoué avec la même clé d'idempotence n'est compté qu'une fois.
- La vérification et l'écriture se font sous un verrou PostgreSQL par organisation et par compteur.
- Une création limitée occupe deux connexions PostgreSQL (le verrou, puis l'écriture). Si un pool est un jour
  branché, le dimensionner en conséquence : trop petit, il se bloquerait sous la charge.
- L'activation planifiée des campagnes n'est pas contrôlée : la campagne a déjà été comptée à sa création.
- Aucune création par lot n'existe aujourd'hui.

## Routes

- `GET /api/v1/usage` (administrateur) : période, consommation et limite de chaque compteur.
- Refus : `402` avec `error: "plan_limit_reached"`, `limit`, `used`, `allowed`, `periodEnd`, `message`.
