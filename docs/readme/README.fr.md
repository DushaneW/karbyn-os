<p align="center"><img src="../images/banner.gif" alt="Karbyn OS" width="720"></p>

<h3 align="center">Un système privé pour téléphone, basé sur GrapheneOS</h3>

<p align="center">SMS et appels chiffrés, redémarrage d'urgence et pare-feu pour chaque application. Actifs dès le premier démarrage.</p>

<p align="center"><a href="../../README.md">English</a> · <a href="README.pl.md">Polski</a> · <a href="README.de.md">Deutsch</a> · <b>Français</b> · <a href="README.es.md">Español</a> · <a href="README.uk.md">Українська</a></p>

<p align="center"><img src="../images/screens-fr.webp" alt="Ce qu'il contient"></p>

> [!WARNING]
> **Ceci est un aperçu.** Les applications fonctionnent et peuvent être essayées dans un émulateur Android. Le système lui-même n'a encore été ni compilé ni démarré sur un téléphone, et personne hors du projet n'a examiné le code. Ne comptez pas dessus quand l'enjeu est réel.

## Télécharger

| | | |
|---|---|---|
| **Sur votre ordinateur** | Deux téléphones dans des fenêtres, lancés par un double-clic. Votre propre téléphone ne risque rien. | **[Guide](../install/README.fr.md#1-sur-un-ordinateur)** |
| **Sur un téléphone Android** | Karbyn SMS, Karbyn Call, Notes, Coffre-fort, Safe Share et l'écran d'accueil, sur Android 13 ou plus récent. | **[Télécharger](../../../../releases/latest)** · [Guide](../install/README.fr.md#2-des-applications-seules-sur-un-téléphone-android) |
| **Le système complet sur un Pixel** | Pas encore disponible : il faut d'abord le compiler et le tester. | [À quoi s'attendre](../install/README.fr.md#3-le-système-complet-sur-un-pixel) |

Compiler le système demande Linux, 32 Go de mémoire et environ 240 Go d'espace disque. [Le guide de développement](../development.md#build-the-os) l'explique.

## Ce qu'il contient

| | |
|---|---|
| **Karbyn&nbsp;SMS** | Messages chiffrés de bout en bout par SMS ordinaire, avec [libsignal](https://github.com/signalapp/libsignal). Sans compte ni serveur. Deux personnes s'associent en scannant chacune le code QR de l'autre. |
| **Karbyn&nbsp;Call** | Appels chiffrés avec modificateur de voix. Le serveur intermédiaire transmet le son sans pouvoir l'écouter. |
| **Bouclier** | Redémarre le téléphone, ce qui efface les clés de la mémoire : avec un bouton, cinq pressions sur le bouton d'alimentation, après 5 mots de passe erronés ou quand la carte SIM est retirée. |
| **Pare-feu** | Coupe l'accès à Internet d'une application, ou l'accorde pour 5, 15 ou 60 minutes. Les nouvelles applications commencent sans. |
| **Karbyn&nbsp;Store** | Installe Signal, Session, Telegram, Proton Mail et Tor Browser le premier jour, puis les met à jour chaque jour. Il vérifie la signature du développeur et refuse tout le reste. F-Droid et Accrescent mènent à d'autres applications. |
| **Notes** | Notes chiffrées avec photos, protégées par leur propre mot de passe. |
| **Coffre-fort** | Chiffre des fichiers avec un mot de passe. Un petit programme les ouvre aussi sur un ordinateur. |
| **Safe&nbsp;Share** | Retire la position, l'appareil et les dates des photos, vidéos et fichiers PDF avant l'envoi. |
| **Téléphone,&nbsp;SMS** | Pour tous ceux qui n'ont pas Karbyn OS. Les deux indiquent clairement que rien n'est chiffré. |
| **Écran&nbsp;d'accueil** | Horloge, recherche, glisser-déposer, points de notification et six couleurs. |

Chaque application parle 15 langues.

<p align="center"><img src="../images/chat.webp" alt="Karbyn SMS" width="560"><br><sub>Karbyn SMS sur deux téléphones. Le réseau ne transporte qu'un texte illisible.</sub></p>

## Actif dès le premier démarrage

Rien n'est à activer, et les options pour les développeurs restent désactivées.

- Le port USB ne fait que charger. Un ordinateur ne trouve aucun appareil.
- Un téléphone verrouillé redémarre après 4 heures, après 5 mots de passe erronés et quand la carte SIM est retirée.
- Les nouvelles applications n'ont ni Internet, ni capteurs, ni accès au presse-papiers tant que vous ne l'autorisez pas.
- Les chiffres du code PIN changent de place.
- Le Wi-Fi, le Bluetooth et le NFC s'éteignent quand ils ne servent pas, et la localisation est désactivée.
- Le marquage de la mémoire protège toutes les applications sur les téléphones compatibles.

La liste complète, comparée à GrapheneOS : [docs/security.md](../security.md)

## Ce qu'il ne peut pas faire

- Le réseau mobile sait toujours où se trouve un téléphone dont la radio est active.
- Avec les SMS chiffrés, l'opérateur voit encore qui écrit à qui et quand.
- Aucun téléphone n'est inviolable. Un long mot de passe et un redémarrage laissent le moins de prise à un attaquant.
- Cinq pressions sur le bouton d'alimentation remplacent l'appel SOS d'Android. Les appels d'urgence depuis l'écran verrouillé fonctionnent toujours.

## Documentation

- [security.md](../security.md): protections, limites et points ouverts
- [messages-protocol.md](../messages-protocol.md): le fonctionnement des SMS chiffrés
- [calls.md](../calls.md): le fonctionnement des appels et l'installation d'un relais
- [vault-format.md](../vault-format.md): le format des fichiers du Coffre-fort
- [roadmap.md](../roadmap.md): la suite
- [development.md](../development.md): tests, compilation, organisation du projet

Les documents sont en anglais.

## Licence

MIT, sauf Karbyn SMS, sous AGPL-3.0 à cause de libsignal.

Karbyn OS n'est ni affilié à GrapheneOS, Signal, Session, Telegram, Proton ou au Tor Project, ni approuvé par eux.
