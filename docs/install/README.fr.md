# Installation

[English](README.md) · [Polski](README.pl.md) · [Deutsch](README.de.md) · **Français** · [Español](README.es.md) · [Українська](README.uk.md)

[← Retour à la présentation](../readme/README.fr.md)

Il y a trois façons de faire. Les deux premières fonctionnent aujourd'hui. La troisième demande un système compilé, qui n'existe pas encore.

| | | |
|---|---|---|
| **1. Sur un ordinateur** | Deux téléphones dans des fenêtres. Votre propre téléphone ne risque rien. | fonctionne |
| **2. Des applications seules sur un téléphone Android** | Karbyn SMS, Karbyn Call, Notes, Coffre-fort, Safe Share et l'écran d'accueil sur Android 13 ou plus récent. | fonctionne |
| **3. Le système complet sur un Pixel** | Remplace Android et efface le téléphone. | pas encore disponible |

## 1. Sur un ordinateur

Il faut Windows 10 ou 11 avec un processeur Intel ou AMD, 16 Go de mémoire et 25 Go d'espace libre.

1. [Téléchargez le projet au format ZIP](../../../../archive/refs/heads/main.zip) et décompressez-le. Pas dans un dossier en ligne comme OneDrive.
2. Installez Python s'il manque. Ouvrez le menu Démarrer, tapez `cmd`, appuyez sur Entrée et collez :

   ```
   winget install Python.Python.3.12
   ```
3. Double-cliquez sur `start.cmd` dans le dossier décompressé. Si Windows signale un fichier inconnu, choisissez *Informations complémentaires*, puis *Exécuter quand même*.
4. La fenêtre affiche un lien vers la licence des outils Android. Tapez `yes` si vous l'acceptez.
5. Patientez. Le premier démarrage télécharge environ 2 Go et crée deux téléphones. Les suivants sont bien plus rapides.
6. Deux fenêtres s'ouvrent : Ala et Ola. Laissez la fenêtre noire ouverte, elle transporte les messages entre les deux.

À essayer :

- Écrivez d'Ala à Ola dans Karbyn SMS et appelez dans Karbyn Call. Le premier démarrage les a déjà associées. Le micro de l'émulateur est coupé tant que vous ne l'activez pas dans son menu.
- Coupez Internet à Tor Browser dans le Pare-feu et regardez-le perdre sa connexion.
- Maintenez le bouton du Bouclier. Le téléphone redémarre.

Sous Linux, lancez `sh start.sh`. Cela n'a pas encore été testé. Pour tout supprimer, effacez le dossier.

## 2. Des applications seules sur un téléphone Android

Le téléphone garde son Android. Il faut Android 13 ou plus récent.

1. Ouvrez la [dernière version](../../../../releases/latest) sur le téléphone et touchez les fichiers voulus.
2. Ouvrez le fichier téléchargé. Android demande si le navigateur peut installer des applications : autorisez-le, puis revenez.
3. Pour Karbyn SMS, certains téléphones bloquent l'accès aux SMS des applications hors Play Store. Ouvrez *Paramètres > Applications > Karbyn SMS*, touchez les trois points et choisissez *Autoriser les paramètres restreints*.
4. Pour l'écran d'accueil, appuyez sur le bouton d'accueil et choisissez *Karbyn Home*.

| | |
|---|---|
| `Karbyn-SMS` | Association par scan. Les deux personnes ont besoin de l'application et d'un forfait SMS. |
| `Karbyn-Call` | Demande Karbyn-SMS et un [serveur relais](../calls.md#relay). |
| `Karbyn-Notes` | Fonctionne seule. |
| `Karbyn-Vault` | Fonctionne seule, aussi dès Android 8. |
| `Karbyn-SafeShare` | Fonctionne seule. Apparaît dans le menu de partage. |
| `Karbyn-Home` | Fonctionne seule. |

Bouclier, Pare-feu et Karbyn Store doivent faire partie du système et ne sont pas inclus. Sous un Android ordinaire, la protection du système lui-même manque aussi. Les fichiers sont signés avec une clé d'aperçu. Une version future devra peut-être être réinstallée, ce qui efface les données de ces applications.

Pour vérifier un téléchargement, comparez-le avec `SHA256SUMS.txt` de la même version :

```powershell
Get-FileHash Karbyn-SMS-0.7.0.apk
```

## 3. Le système complet sur un Pixel

**Il n'y a encore rien à télécharger.** Le système n'a jamais été compilé ni démarré sur un téléphone. Voici à quoi ressemblera l'installation, pour savoir à quoi s'attendre :

1. Prenez un Pixel [pris en charge par GrapheneOS](https://grapheneos.org/faq#supported-devices). Les autres téléphones ne marcheront pas. Ceux vendus par un opérateur ne peuvent souvent pas être déverrouillés.
2. Sauvegardez tout. Le téléphone est effacé deux fois.
3. Dans Android, touchez sept fois *Paramètres > À propos du téléphone > Numéro de build*, puis activez *Système > Options pour les développeurs > Déverrouillage OEM*.
4. Téléchargez le fichier d'installation et vérifiez sa signature.
5. Reliez le téléphone à l'ordinateur et déverrouillez le bootloader : `fastboot flashing unlock`. Confirmez sur le téléphone.
6. Lancez le script d'installation du fichier. Il écrit le système et la clé avec laquelle le téléphone le vérifie.
7. Verrouillez de nouveau le bootloader : `fastboot flashing lock`. Sans cette étape, n'importe qui peut remplacer le système.
8. Après le premier démarrage, tout ce qui figure dans la liste [Actif dès le premier démarrage](../readme/README.fr.md#actif-dès-le-premier-démarrage) est actif. Les options pour les développeurs sont désactivées.

Avec Linux, 32 Go de mémoire et 300 Go de disque, ou un serveur loué de ce type, une seule commande compile le système : [Build the OS](../development.md#build-the-os). Une telle version est signée avec des clés de test publiques. Servez-vous-en uniquement pour des essais et ne verrouillez pas le bootloader avec.

## En cas de problème

- **L'émulateur indique qu'aucun hyperviseur ne fonctionne.** Ouvrez *Activer ou désactiver des fonctionnalités Windows*, cochez *Plateforme de l'hyperviseur Windows* et redémarrez. Si cela ne suffit pas, activez la virtualisation dans le BIOS.
- **Les fenêtres sont lentes.** Fermez les autres programmes. Les deux téléphones demandent environ 6 Go de mémoire.
- **`start.cmd` s'est arrêté en route.** Relancez-le. Il reprend ce qui manque.
- **Un des téléphones a été fermé.** Double-cliquez de nouveau sur `start.cmd`.
