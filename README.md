# Écoute-bébé Ambre (Android)

Application Android libre (FOSS) d'écoute-bébé sans data : l'unité enfant est un simple téléphone Android avec une SIM. Les parents écoutent en appelant ce téléphone (décrochage automatique) et pilotent l'application par SMS.

*Dérivé de [Coma Phone](https://github.com/yardenac/comaphone) (licence MIT).*

## Fonctionnement

- **Unité enfant** : un seul téléphone, seule l'app Ambre y est installée. Il reste dans la chambre de l'enfant ; il n'émet aucun son (pas de sonnerie active par l'app, pas de bip, pas de vibration).
- **Unité parent** : n'importe quel téléphone. Pour écouter : appelez simplement l'unité enfant — l'app décroche automatiquement si votre numéro est approuvé et si le décrochage automatique est activé. Pour piloter : envoyez des SMS.

## Réglages (sur l'unité enfant)

Au premier lancement, l'app demande de choisir un **PIN** : il protège toutes les commandes SMS. L'écran principal permet ensuite de :

- activer/désactiver le **décrochage automatique** ;
- choisir **quels appels entrants sont décrochés** : numéros approuvés uniquement (défaut), tous les numéros, tous les contacts du téléphone, ou uniquement les contacts favoris (étoilés) ;
- choisir quoi faire **si un appel est déjà en cours** : ignorer le nouvel appel (défaut) ou le décrocher (l'appel en cours est mis en attente) ;
- activer/désactiver le **haut-parleur pour le prochain appel** ;
- gérer la liste des **numéros approuvés** (saisie manuelle ou sélection depuis les contacts) et changer le PIN.

Les numéros approuvés sont comparés au numéro de l'appelant avec la comparaison téléphone d'Android (`PhoneNumberUtils.compare`) : `0612 34 56 78`, `+33612345678` et `33612345678` désignent le même numéro, quel que soit le format saisi (le `+` est conservé dans la liste).

### Haut-parleur et Bluetooth

Lorsque le haut-parleur est demandé (`SPK ON` ou `NEXTSPK ON`), l'app force le son vers le haut-parleur du téléphone : elle coupe d'abord le Bluetooth en cours (écouteurs connectés à proximité de l'unité enfant compris), puis essaie plusieurs mécanismes de routage en escalade, dont l'API « communication device » d'Android 12+, jusqu'à ce que le haut-parleur soit effectivement actif.

Sur certaines ROMs (/e/OS récent inclus), la pile téléphonie ignore ces mécanismes tiers : l'app propose alors deux contournements :

1. **« Compagnon de routage d'appel »** : après acceptation du rôle système (*Call companion*), l'app est liée aux appels et route le son avec l'API officielle `setAudioRoute`. (Disponible selon les ROMs.)
2. **« Assistante d'écran »** : un service d'accessibilité, à activer dans les réglages d'accessibilité du téléphone, repère l'écran d'appel du composeur et appuie lui-même sur son bouton haut-parleur. Aucune donnée n'est collectée ; l'écran du téléphone s'allume pendant les appels décrochés.

## Commandes SMS

Syntaxe : `PIN COMMANDE [arguments]`, insensible à la casse (`help`, `Help` et `HELP` sont équivalents, ainsi que `on`/`ON`/`Oui`). Une commande sans PIN valide en tête de message est ignorée silencieusement. Tout numéro connaissant le PIN peut exécuter une commande.

| Commande | Effet |
|---|---|
| `HELP` | Renvoie la liste des commandes |
| `SPK ON` / `SPK OFF` | Active/désactive le haut-parleur pendant l'appel en cours |
| `NEXTSPK ON` / `NEXTSPK OFF` | Active/désactive le haut-parleur pour le prochain appel |
| `ADD <numéro>` | Ajoute un numéro aux numéros approuvés |
| `REMOVE <numéro>` | Retire un numéro des numéros approuvés |
| `LIST` | Renvoie la liste des numéros approuvés |
| `STATUS` | Renvoie batterie, réseau et état de l'app |
| `AUTOANSWER ON` / `AUTOANSWER OFF` | Active/désactive le décrochage automatique |

Exemple : `1234 AUTOANSWER ON`

## Langue

Au premier lancement, l'app demande la langue (français ou anglais). Elle est modifiable ensuite via le menu ⋮ → Langue de l'écran principal.

## Compilation

Aucun outil local n'est nécessaire : GitHub Actions compile l'APK release et publie une release à chaque tag `v*` (ex. `v1.0.0`). Un artifact APK est aussi produit sur chaque build.

## Sécurité

- Le PIN est la défense principale : l'usurpation de l'expéditeur SMS est possible sur le réseau mobile, seule la connaissance du PIN protège les commandes.
- Le PIN n'est stocké qu'en hash SHA-256 sur l'unité enfant.
- La clé de signature de l'APK (`app/ambre-release.keystore`) est versionnée dans le dépôt avec son mot de passe, pour permettre la compilation et la mise à jour de l'app sans outil local. C'est un choix assumé pour un usage familial ; si vous voulez la garder secrète, retirez-la du dépôt et passez par des secrets GitHub (`KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`).

## Prérequis

- L'unité enfant doit contenir une SIM avec forfait SMS et crédit d'appel.
- L'écoute par appel consomme du crédit ; les appels très longs peuvent être coupés par l'opérateur.
- Compatible Android 8.0+ (API 26+). Ciblée et testée sur /e/OS (AOSP).
