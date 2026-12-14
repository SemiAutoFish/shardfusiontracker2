# Shard Fusion Profit Tracker

A **client-side Fabric mod** for Hypixel SkyBlock. It prices every attribute-shard fusion
against live **Bazaar** data and ranks which shards are most profitable to fuse.

It is read-only: it never clicks, never automates, and sends nothing to Hypixel except the
public Bazaar API request (no API key needed).

## What it does

Press **J** (rebindable under Options > Controls) to open the tracker.

For every fusion recipe (~130,000 of them) it computes:

```
cost    = price of slot-1 stack + price of slot-2 stack
revenue = output price x output quantity x (1 - Bazaar tax)
profit  = revenue - cost
```

| Control | Meaning |
|---|---|
| **Buy: Order / Instant** | Buy inputs with a buy order (best price + 0.1) or instantly (walks the sell-offer book for the exact quantity). |
| **Sell: Offer / Instant** | List the output as a sell offer (best price - 0.1) or instant-sell (walks the buy-order book). |
| **Tax** | 1.25% base, 1.125% / 1% with Bazaar Flipper upgrades, or 5% when Derpy is mayor. |
| **Best per shard** | One row per output shard (its cheapest-to-make recipe). Also: *best per input pair*, or *all recipes*. |
| **Sort** | Profit per fusion, ROI, or market volume. |
| **Min volume** | Hides fusions the market can't actually feed. See below. |
| **Profit only** | Hide losing fusions. |

### Volume filter ("Fusions/wk")

Big margins on thin markets are usually traps. For each fusion the mod estimates how many
fusions per week the *slowest leg* of the trade could support, using the Bazaar's 7-day instant
buy / instant sell counts. It's shown as **FUSIONS/WK**. Default minimum is 25.

## Data sources

* **Prices:** `https://api.hypixel.net/v2/skyblock/bazaar` (public, refreshed every 60s while the screen is open).
* **Recipes:** the community [SkyShards](https://github.com/Campionnn/SkyShards) project's
  `fusion-data.json` (MIT licensed), downloaded on first launch and cached in
  `config/shardtracker/` for 24 hours. Nothing from that project is bundled in this mod.

If a new shard is missing, delete `config/shardtracker/fusion-data.json` to force a re-download.

## Building

Requires **Java 25** and Gradle 9.x (the versions in `gradle.properties` target Minecraft 26.1.2 / Fabric Loader 0.19.2).

```
gradle build
```

The jar appears in `build/libs/`. Drop it, plus the matching **Fabric API**, in your `mods` folder.

No local Java? Push this folder to a GitHub repo; `.github/workflows/build.yml` builds the jar and
attaches it to the run as an artifact.

**Using a different Minecraft version?** Edit `gradle.properties` (and the `depends` block in
`fabric.mod.json`) to the versions listed at https://fabricmc.net/develop/. Minecraft's internal
class names change between versions, so the GUI code may need small adjustments.

## Caveats

* Profits are **estimates** from a snapshot. Orders get undercut, prices move while you wait.
* Reptile recipes get extra output from the Crocodile pet; this mod uses the base output.
* The Fusion Machine lets you choose between several outputs for a given input pair. "Best per input pair" shows the best of those.
* Not affiliated with or endorsed by Hypixel.

## Project layout

```
core/   pure Java pricing logic (no Minecraft imports; unit-testable)
data/   background downloading, caching and settings persistence
gui/    the in-game screen
```
