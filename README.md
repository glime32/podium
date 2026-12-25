<p align="center"><img src="docs/banner.png" alt="Podium" width="100%"></p>

<p align="center"><img src="docs/demo.webp" alt="A new player takes first place: the old statue sinks into its step and the new one comes up" width="100%"></p>
<p align="center"><sub>Real game footage, as a French player sees it: everybody reads the plaques in their own language. The players are simulated, so they wear the default skins.</sub></p>

Podium puts your three best players of the week on a podium at spawn, as statues with their own skin. They look at whoever walks by. When somebody takes the lead, the old statue sinks into its step and the new one comes up.

One command builds it. No other plugin needed, nothing to install for players. *[Version française plus bas.](#français)*

## What it does

- Ranks players on blocks mined, mobs or players killed, fish caught, trades, time played, distance, or any number [PlaceholderAPI](https://placeholderapi.com) can give, such as their balance, with its decimals if you ask (`decimals: true`).
- Starts again every day, week or month, or never. Only what players do during the period counts, even if they had played for years before you installed it.
- Gives the prizes you choose to the first three. Winners who are away get theirs when they come back.
- Writes the plaques in the language of whoever reads them: two players in front of the same statue can read "12 blocks" and "12 blocs".
- Keeps last week's winners up until somebody scores.
- Works in a spawn protected by WorldGuard, even where creatures are not allowed to spawn.

## Install

Paper or Folia 26.3, Java 25. Put `podium-1.0.2.jar` in `plugins/`, restart, stand where you want the podium and type `/podium create miners`.

## Configuration

```yaml
boards:
  miners:                      # the name you type after /podium create
    count: blocks-mined        # or mobs-killed, players-killed, fish-caught, trades, time-played, distance
    every: week                # day, week, month or ever
    hand: diamond_pickaxe      # what the statues hold
    prizes:
      1: [give <player> diamond 16]
      2: [give <player> diamond 8]
      3: [give <player> diamond 4]
  richest:
    count: "%vault_eco_balance%"
    every: ever
    title: "Richest players"
    unit: "<n> $"
steps:                         # blocks of the podium, you can replace them in the world afterwards
  body: polished_deepslate
  tops: [gold_block, iron_block, waxed_copper_block]
journal: false                 # true writes what the plugin does and why, to send with a bug report
```

| Command | Permission | |
|---|---|---|
| `/podium top [board]` | `podium.top`, everyone | the ten best |
| `/podium create <board>` | `podium.admin` | build a podium in front of you |
| `/podium remove` | `podium.admin` | remove the closest one, blocks included |
| `/podium finish <board>` | `podium.admin` | close the period now and give the prizes |
| `/podium reload` | `podium.admin` | read the configuration again |

Right-clicking a statue shows the ranking too.

## Build

`./gradlew build`. The jar is in `build/libs/`.

## Commissions

I write custom plugins for Minecraft servers. Contact: [glime32.github.io/portfolio](https://glime32.github.io/portfolio).

MIT licence.

---

## Français

Podium met vos trois meilleurs joueurs de la semaine sur un podium, au spawn, en statues avec leur propre skin. Elles suivent des yeux ceux qui passent. Quand quelqu'un prend la tête, l'ancienne statue s'enfonce dans sa marche et la nouvelle en sort.

Une seule commande le construit : placez-vous devant l'endroit voulu et tapez `/podium create miners`. Aucun autre plugin, rien à installer pour les joueurs. Il marche dans un spawn protégé par WorldGuard, même là où les créatures n'ont pas le droit d'apparaître.

**Ce qui compte.** Blocs minés, monstres ou joueurs tués, poissons, échanges, temps de jeu, distance, ou n'importe quel nombre donné par PlaceholderAPI, comme l'argent, avec ses décimales si vous le demandez (`decimals: true`). Le classement repart chaque jour, chaque semaine ou chaque mois, ou jamais. Seul ce qui est fait pendant la période compte, même pour un joueur présent depuis des années.

**Les prix.** Vos commandes, pour les trois premiers. Un gagnant absent reçoit le sien à son retour. Les gagnants de la semaine passée restent en place jusqu'à ce que quelqu'un marque.

**Les langues.** Chaque joueur lit les plaques dans la langue de son jeu, français ou anglais.

**Installer.** Paper ou Folia 26.3, Java 25. `config.yml` est commenté en français et en anglais, les commandes sont dans le tableau plus haut.

J'écris des plugins sur mesure pour serveurs Minecraft : [glime32.github.io/portfolio](https://glime32.github.io/portfolio).
