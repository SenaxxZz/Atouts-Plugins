# Atouts

Un plugin Spigot/Paper qui permet aux joueurs d'acheter des atouts (Force, Speed, Haste,
Fire Resistance, Night Vision) avec l'argent du serveur.

## Compatibilité

- Serveurs : Spigot ou Paper de la **1.7.10 jusqu'à la 26.4** (26.3 comprise).
- Le plugin est compilé contre l'API Spigot 1.8.8 et n'utilise que des méthodes présentes
  depuis la 1.7.10. Les éléments renommés par Mojang (par exemple `EYE_OF_ENDER` devenu
  `ENDER_EYE`, `INCREASE_DAMAGE` devenu `STRENGTH`) sont retrouvés par leur nom.
- Java 8 minimum (les serveurs récents demandent Java 25, ce qui est compatible).

## Dépendances

| Plugin | Requis | Rôle |
|---|---|---|
| Vault | oui | Accès à l'économie du serveur |
| Un plugin d'économie (ex : EssentialsX) | oui | Gère l'argent des joueurs |
| LuckPerms | non (recommandé) | Attribue les permissions des atouts via son API |

Sans LuckPerms, le menu s'ouvre mais les achats, `give` et `delete` sont refusés avec un message.

## Commandes

| Commande | Permission | Description |
|---|---|---|
| `/atouts` | `atouts.use` | Ouvre le menu des atouts |
| `/atouts give <joueur> <atout>` | `atouts.give` | Ajoute un atout à un joueur |
| `/atouts delete <joueur> <atout>` | `atouts.delete` | Retire un atout à un joueur |
| `/atouts check <joueur>` | `atouts.checkpurchases` | Affiche les atouts d'un joueur |
| `/atouts reload` | `atouts.reload` | Recharge la configuration |
| `/atouts help` | `atouts.help` | Affiche l'aide |

Les atouts valides sont : `force`, `speed`, `haste`, `fireresistance`, `nightvision`.

## Fonctionnement

- Dans le menu, un atout verrouillé ouvre une confirmation avant le paiement.
- Le joueur voit son solde dans le menu. S'il n'a pas assez d'argent, le message indique la somme manquante.
- L'argent est débité, puis la permission est ajoutée avec l'API LuckPerms. Si LuckPerms
  n'est pas disponible ou si l'enregistrement échoue, le joueur est remboursé automatiquement.
- Après l'achat, l'effet est appliqué tout de suite. Il est aussi ré-appliqué à la connexion
  et après une mort, tant que l'atout reste actif.
- Un atout déjà acheté peut être désactivé puis réactivé d'un clic. L'état est enregistré
  dans `plugins/Atouts/disabled.yml` et conservé après un redémarrage.

## Configuration

Le fichier `config.yml` contient :

- `prices` : le prix de chaque atout.
- `messages` : tous les textes affichés, avec les codes couleur `&` et les variables
  `{player}`, `{perk}`, `{price}`, `{missing}`, `{list}`, `{sub}`, `{usage}`.

Le fichier `plugins/Atouts/disabled.yml` garde les atouts désactivés par les joueurs.

## Compilation

```bash
mvn package
```

Le fichier `target/atouts-2.0.0.jar` est créé. Copiez-le dans le dossier `plugins/` du serveur.
