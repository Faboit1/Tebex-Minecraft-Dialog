![Logo](https://www.tebex.io/assets/img/logos/tebex.svg#gh-light-mode-only)
![Static Badge](https://img.shields.io/badge/spigot-1.8--1.21.x-brightgreen)
![Static Badge](https://img.shields.io/badge/paper-1.21.6+-brightgreen)
![Static Badge](https://img.shields.io/badge/folia-1.21.6+-brightgreen)
![Static Badge](https://img.shields.io/badge/fabric-1.16.5+-brightgreen)
![Static Badge](https://img.shields.io/badge/neoforge-26.1+-brightgreen)
![Static Badge](https://img.shields.io/badge/bungeecord-1.18+-brightgreen)
![Static Badge](https://img.shields.io/badge/velocity-1.16.5+-brightgreen)

## About This Fork

This is a fork of the official [Tebex-Minecraft](https://github.com/tebexio/Tebex-Minecraft) plugin that replaces the chest GUI shop with Minecraft's native **Dialog API** (1.21.6+). Instead of opening inventory-based menus, players see a proper dialog window with clickable buttons for categories and packages.

### Fork Features

- **Dialog-based shop UI** using the Minecraft 1.21.6+ Dialog API (`/dialog show`)
- **Cursor shop** on Paper 26.2+ with [CursorMenus](#cursor-shop-cursormenus) installed: a full-screen
  menu with a mouse cursor, 3D item icons, sale and free badges, and a spend profile
- **Shop API** so other plugins can build their own shop interface on the store
- **Sprite icons** on buttons for item/block textures (MC 1.21.9+), resolved per client
  version via [CheeseCore](https://github.com/Faboit1/CheeseCore) when it is installed
- **Folia and Canvas support** with reflection-based scheduler detection
- **MiniMessage formatting** in all dialog text strings (e.g. `<red>`, `<bold>`, `<gradient:red:blue>`)
- **Sale display** with configurable sale suffix, color, and strikethrough pricing
- **Free package cooldowns** configured per package ID, tracked in a local SQLite database
- **Free package reminders** that periodically tell players when they have something to claim
- **Package descriptions** shown as tooltips on hover, fetched from the Tebex Headless API
- **Money-spent placeholders** (`%tebex_money_spent%`, this month / week / today) with a
  configurable currency and number format
- **Configurable checkout messages**, with a separate one for Bedrock players
- **Fully configurable** text, button widths, per-view columns, price formats, and free/sale
  markers via `config.yml`
- **Upgrade-safe config**: new options are added to an existing `config.yml` automatically,
  comments intact, without touching values you have changed
- Falls back to the original chest GUI on servers below 1.21.6

### Contents

- [Quick start](#quick-start)
- [How It Works](#how-it-works)
- [Cursor shop (CursorMenus)](#cursor-shop-cursormenus)
- [Dialog Configuration](#dialog-configuration)
  - [Tooltips](#tooltips) · [Sprite icons](#sprite-icons) · [Columns](#columns)
  - [Escape and back navigation](#escape-and-back-navigation) · [Text Formatting](#text-formatting)
- [Free Packages](#free-packages)
- [Placeholders](#placeholders)
- [Messages](#messages)
- [Installation and Setup](#installation-and-setup)
- [Usage and Commands](#usage-and-commands)
- [Compatibility](#compatibility)
- [Shop API for developers](#shop-api-for-developers)
  - [Basket checkout](#basket-checkout-api-2)
- [Building](#building)

### Quick start

After the normal Tebex setup (`/tebex secret <key>`), three optional settings unlock the
features this fork adds:

```yaml
# Package descriptions on hover. PUBLIC webstore identifier, not your secret key.
headless-token: 't66x-0123456789abcdef0123456789abcdef01234567'

# Free package claimable once every 12 hours, keyed by Tebex package ID.
free-packages:
  cooldowns:
    1234567: 43200

# Currency for the %tebex_money_spent% placeholders.
money-spent:
  currency: '€'
```

For sprite icons on buttons, also install
[CheeseCore](https://github.com/Faboit1/CheeseCore) — no configuration needed, it is
detected automatically. See [Sprite icons](#sprite-icons) for why it matters.

### How It Works

On servers running MC 1.21.6+, the `/buy` command opens a dialog window instead of a chest inventory. The dialog displays:
- **Category view**: Lists all store categories as buttons. Subcategories are shown inline with a configurable prefix.
- **Package view**: Lists packages in a category with prices, sale indicators, and optional sprite icons. Clicking a package opens the Tebex checkout link.
- **Tooltips**: Hovering over a package button shows its description (if available from the store).

Purchase commands are fulfilled automatically every 3 seconds by default (configurable via `check-interval` in `config.yml`). Store listings refresh every 5 minutes.

**Test servers on the same store.** A server that uses your main server's secret key would also claim purchase commands, so some deliveries would run on the test server instead. Set `deliver-commands: false` in the test server's `config.yml`: it still shows the store and `/buy`, but never fetches the command queue, so every purchase is delivered by the main server.

## Cursor shop (CursorMenus)

On Paper 26.2 or newer, installing the **CursorMenus** plugin alongside this one turns `/buy` into
a full-screen shop with a mouse cursor: the player's camera locks, a cursor follows their mouse,
and the store is drawn in front of them with real 3D item icons. No resource pack or client mod.

- **Store**: category cards, then subcategories and packages, then a package page with its full
  description, price and a Buy button. Sales show the old price struck through with a `-25%` badge.
- **Free**: everything the player can claim right now, from anywhere in the store.
- **Profile**: what the player has spent in total, this month, this week and today.

Buying closes the menu and the checkout link arrives in chat, exactly as in the dialog shop: the
purchase goes through the same validation, so the cursor shop can never start a checkout the
dialog shop would refuse.

`/buy` hands over to the cursor shop automatically when CursorMenus is installed. You get the
dialog shop instead when:

- the player is on **Bedrock** (Floodgate): display-entity menus and mouse input don't exist there;
- CursorMenus is not installed, or is off (`tebex.enabled: false` in its config);
- you turn the hand-off off here:

```yaml
gui:
  cursor:
    enabled: true   # false = always use the dialog/chest shop
```

`/buy package <id>` always goes straight to checkout: it is the command the dialog's buttons run.
The cursor shop's look, tab names and wording are configured in CursorMenus' own `config.yml`.

## Dialog Configuration

All dialog settings are under `gui.dialog` in `config.yml`:

```yaml
gui:
  dialog:
    enabled: true          # Use dialogs instead of chest GUI (1.21.6+ only)
    sprites: true          # Show item/block icons on buttons (1.21.9+ only)
    sprite-version-check: true  # Set false to send sprites regardless of detected version
    log-json: false        # Log the dialog JSON and detected version each time the shop opens
    cheesecore: true       # Use CheeseCore for sprites when installed (recommended)
    approximate-sprites: true  # Show the colour swatch for chests, banners and similar
    button-width: 200      # Button width in pixels
    columns: 1             # Fallback column count for views without their own setting
    home-columns: 1        # Columns in the top-level category list
    category-columns: 1    # Columns when viewing a category's packages
    body-text: "Please select a category:"
    category-body-text: "Select a package to purchase:"
    close-button: "Close"
    back-button: "« Back"
    subcategory-prefix: "[+] "
    free-marker: "<red>[FREE]<reset> "
    free-text: "Free"
    sale-suffix: "(Sale)"
    sale-color: "<yellow>"
    price-format: "%currency%%price%"
    free-on-cooldown-format: "%currency%0"
    tooltips:
      enabled: true
      categories: {}
      packages: {}
```

### Tooltips

Hovering a button shows the store description for that category or package.

**The plugin API cannot supply these.** Its `/packages` response has no description field at
all — that is why tooltips come out empty on their own, not a formatting problem. Descriptions
come from Tebex's public **Headless API** instead, which needs your webstore identifier:

```yaml
headless-token: 't66x-0123456789abcdef0123456789abcdef01234567'
```

This is the **public** webstore identifier from the Tebex creator panel, not your secret key —
it is safe to share and safe to commit. With it set, category and package descriptions are
fetched on every listing refresh (every 5 minutes) and shown on hover.

Descriptions are HTML, so they are converted to plain text: `<br>` and closing block tags
become line breaks, entities are decoded, and the result is truncated at
`gui.dialog.tooltips.max-length` (256 characters by default, 0 to disable) because a full
package description can run to several paragraphs.

You can also set tooltip text yourself, keyed by ID. This wins over the Headless description,
and works with no token set at all:

```yaml
gui:
  dialog:
    tooltips:
      enabled: true
      categories:
        98765: "Our best deals"
      packages:
        1234567: "Claimable once every 12 hours"
```

Configured text supports MiniMessage tags; Headless descriptions are plain text after their
HTML is stripped.

**If no tooltips appear**, set `gui.dialog.log-json: true` and open the shop — `withTooltip=0`
in the log line confirms none were attached. Then check, in order: is `headless-token` set, and
is it the public webstore identifier rather than the secret key? A wrong token logs a warning
with the HTTP status on the next refresh. Run `/tebex refresh` to retry without a restart.

### Sprite icons

Sprites are native atlas icons and need no resource pack, but they require **MC 1.21.9+** —
on 1.21.6–1.21.8 buttons fall back to plain text.

**Install [CheeseCore](https://github.com/Faboit1/CheeseCore) for these to work properly.**
Resolving a material to a sprite is not something that can be done from the material name:

- Which atlas holds a texture changed between versions. Item textures lived in
  `minecraft:blocks` until 1.21.10 and moved to a dedicated `minecraft:items` atlas in 1.21.11.
- A material's sprite is often not named after the material. `GRASS_BLOCK` draws
  `block/grass_block_side`, `CRAFTING_TABLE` draws `block/crafting_table_front`.

CheeseCore derives both from the real client assets for every supported version, and with
ViaVersion installed resolves against each player's own client, so a mixed-version server
renders correctly for everyone. Drop it in `plugins/` and it is picked up automatically —
no configuration needed. Set `gui.dialog.cheesecore: false` to ignore it.

Without CheeseCore the built-in resolver guesses `block/<material>` or `item/<material>`,
which is right for plain blocks and items and wrong for everything else.

Chests, banners, shulker boxes, mob heads and shields are drawn by a block entity and have no
flat texture anywhere in the client's assets. The best that can be shown for them is the colour
Minecraft uses for their break particles, which reads as a solid swatch — relevant because
`CHEST` is the default category material. Set `gui.dialog.approximate-sprites: false` to leave
those buttons text-only instead.

#### If sprites still do not appear

Set `gui.dialog.log-json: true` and open the shop. Every dialog is logged with the JSON that
was sent and what the version probes saw:

```
[Tebex] Dialog for Steve [cheesecore=available, sprites=true, minecraftVersion=26.2, bukkitVersion=26.2-R0.1-SNAPSHOT, dedicatedItemAtlas=true, buttons=4, withSprite=4, withTooltip=0]: {...}
```

Prefer this over `/tebex debug true`, which also enables the purchase queue check's own
logging — that runs every few seconds and buries everything else.

`withSprite=0` means no button got an icon. Read `cheesecore=` for why: `not installed` falls
back to the built-in resolver, `installed but not enabled` means it failed to start (check its
own startup errors), and `available` means CheeseCore itself declined — the client is below
1.21.9, or the configured material genuinely has no sprite.

## Columns

`gui.dialog.columns` sets the default, and each view can override it:

```yaml
gui:
  dialog:
    columns: 1
    home-columns: 2       # two columns of categories
    category-columns: 1   # one column of packages
```

A view with no setting of its own falls back to `columns`, so an existing config that only
sets `columns` keeps behaving exactly as before.

## Escape and back navigation

Pressing Escape runs the dialog's exit action. In a category or subcategory that action is the
Back button, so Escape walks the player up one level instead of closing the shop; only the
top-level menu exits outright.

## Text Formatting

Dialog text values are parsed into real JSON text components, so styling that legacy colour
codes cannot express works too:

| Tag | Effect |
|-----|--------|
| `<red>`, `<yellow>`, … | Named colours (all 16) |
| `<#ff8800>`, `<color:#ff8800>` | Hex colours |
| `<bold>`/`<b>`, `<italic>`/`<i>`, `<underlined>`/`<u>`, `<strikethrough>`/`<st>`, `<obfuscated>` | Formatting |
| `<shadow:black>`, `<shadow:#00ff00:0.5>` | Text shadow colour and alpha |
| `<reset>`, `</red>`, `</bold>` | Clear all styling, or close one tag |
| `&c`, `&l`, `&r` | Legacy codes, still accepted |

So `free-marker: "<red><shadow:black:1>[FREE] "` renders red text with a solid black shadow.
Unrecognised tags (`<gradient:…>`, for example) are left in the text as-is rather than dropped.

Chat messages (`messages.checkout`, the free package reminder) go through the legacy colour-code
path instead, so `<shadow:…>` has no effect there.

## Free Packages

A package counts as free when its price is 0 after any sale is applied. By default free packages
can be claimed as often as a player likes; a cooldown makes them claimable once per period.

```yaml
free-packages:
  # Cooldown in seconds for every free package with no entry under 'cooldowns'.
  # 0 means free packages can always be claimed.
  default-cooldown: 0

  # Per-package cooldowns in seconds, keyed by Tebex package ID.
  cooldowns:
    1234567: 43200   # this package is claimable once every 12 hours

  # Periodically reminds players who have something free waiting.
  reminder:
    enabled: true
    interval-minutes: 10
    message: "<green>You have free items waiting! Use <yellow>/buy<green> to claim them."
```

The cadence can be changed in game with `/showfreereminder <off|1m|5m|10m>` (permission
`tebex.showfreereminder`). It writes the new setting into `config.yml`, keeping the file's
comments intact, and takes effect immediately. Only players who actually have something
claimable are messaged.

Find a package's ID in the URL when you edit it in the Tebex creator panel. Useful values:
`3600` (1 hour), `43200` (12 hours), `86400` (24 hours).

Cooldowns are resolved in this order, so config always wins:

1. `free-packages.cooldowns.<packageId>`
2. `meta.cooldown_seconds` from the Tebex API, on stores that expose package meta
3. `free-packages.default-cooldown`

The API meta path is a convenience for stores that return it — the Tebex plugin API does not
expose package meta for every store, so the config is the reliable place to set a cooldown.

Claims are recorded in `plugins/Tebex/data.db` (SQLite) per player and package, and expired
entries are pruned every 10 minutes.

## Placeholders

Requires [PlaceholderAPI](https://www.spigotmc.org/resources/placeholderapi.6245/). The
expansion registers itself on startup — there is nothing to download from eCloud.

| Placeholder | Shows |
|---|---|
| `%tebex_money_spent%` | Total the player has ever spent, e.g. `4,5` |
| `%tebex_money_spent_this_month%` | Spent since the 1st of this month |
| `%tebex_money_spent_this_week%` | Spent since the start of this week |
| `%tebex_money_spent_today%` | Spent since midnight |
| `%tebex_currency%` | The configured currency symbol, e.g. `€` |
| `%tebex_free_in_store%` | `true` / `false` — has something free to claim |
| `%tebex_free_marker%` | The free marker text, or empty when nothing is claimable |

Append `_raw` to any money placeholder for the unformatted number
(`%tebex_money_spent_raw%` → `4.5`), which is what you want when another plugin needs to
compare or do maths on the value.

### Where the figures come from

Your store's real payment history, via the Tebex `/user` lookup — not a local tally. So
they include purchases made before this plugin was installed, survive restarts and world
resets, and cannot drift out of sync with what Tebex actually charged. **Refunds and
chargebacks are excluded.**

Amounts are in your store's own currency as charged. If your store bills in more than one
currency, the totals are summed as-is without conversion.

### Formatting

```yaml
money-spent:
  enabled: true
  currency: '€'
  format: '%amount%'          # '%currency%%amount%' -> €4,5   '%amount% %currency%' -> 4,5 €
  decimal-separator: ','
  thousands-separator: '.'
  decimals: 2
  trim-trailing-zeros: true   # 4.50 -> "4,5" rather than "4,50"
  group-thousands: false      # true -> "1.234,5"
  cache-seconds: 300
  timezone: ''                # e.g. 'Europe/Amsterdam'; empty uses the server's
  week-starts-monday: true    # false uses the server locale's first day of week
```

Separators are set here rather than read from the server's locale, because the locale of a
Minecraft server rarely matches its audience.

`timezone` and `week-starts-monday` decide where the today / this week / this month
boundaries fall. With the default, "this week" starts at midnight on the most recent
Monday.

### Offline, cracked and mixed-UUID servers

Which identifier your store knows a player by is decided **per player**, not per server.

An offline or cracked server manufactures a player's UUID from their name, which produces a
version 3 (name-based) UUID the store has likely never seen. A real Mojang account has a
version 4 (random) one. Reading the UUID in hand is therefore more reliable than any
server-wide online-mode flag, and it is the only approach that works on a mixed server —
cracked players alongside premium, proxy-authenticated or Floodgate ones.

Whichever form is tried first, the others are tried after, so a wrong guess costs one extra
request rather than a missing figure. Override it if you need to:

```yaml
money-spent:
  lookup-by: auto   # auto | username | uuid
```

### Performance

PlaceholderAPI resolves on the main thread, so these never make a request while rendering:
lookups run in the background and every read is served from a cache. A player's figures are
fetched when they join and refreshed at most once per `cache-seconds`, with one in-flight
request per player however many times the placeholder appears on a scoreboard.

The practical consequence: after a purchase, the total updates within `cache-seconds`
(5 minutes by default) rather than instantly. Lower it if you want faster updates, at the
cost of more API calls. A player whose figures have never been fetched shows `0` for the
moment it takes the first lookup to return.

## Messages

```yaml
messages:
  checkout: "<green>Checkout started! Complete payment here: <yellow>%url%"
  # Sent instead to Bedrock players, who cannot click links in chat.
  checkout-bedrock: "<green>Checkout started! Type this link into your browser: <yellow>%url%"
```

`%url%` is the checkout link and `%player%` is the player's name. Setting a message to an empty
string suppresses it. The refusal messages (`package-unknown`, `purchase-too-fast`, and the
`basket-*` ones for [basket checkout](#basket-checkout-api-2)) are listed with comments in
`config.yml`. These apply to the Bukkit/Paper/Folia plugin; Fabric, NeoForge, and the
proxy platforms keep their built-in checkout text.

New options are added to an existing `config.yml` automatically on startup, so upgrading does not
require deleting the file. Values you have already changed are left alone.

## Installation and Setup

1. Create a free webstore at https://tebex.io/
2. Download the latest version of the plugin from the Releases tab of this repository.
3. Place the downloaded Tebex `.jar` in the `plugins` folder for plugin platforms, or the `mods` folder for Fabric and NeoForge.
4. Restart your server / reload your plugins
5. Run `tebex.secret your-key-here` as a server admin to connect the server to Tebex.

Your secret key can always be found at: https://creator.tebex.io/game-servers. Click Connect Game Server, and then choose Plugin to view your secret key.

## Usage and Commands

Note: Not all commands are available on all platforms. Proxy servers may have a reduced set of commands. Use `tebex.help` to get the relevant list of commands on any platform.

### Permissions
All commands have a permission node which matches with the exact command name. For example a player must have `tebex.help` as a permission in order to view available
commands.

### User Commands
```
showfreereminder <off|1m|5m|10m>    Sets how often free package reminders are sent
tebex.help                          Shows available commands
tebex.secret <key>                  Sets your store's secret key
tebex.info                          Shows store information
tebex.checkout <packId> <username>  Creates payment link for a package
```

### Administrator Commands
```
tebex.sendlink <name> <package>     Sends payment link to player
tebex.report <message>              Reports a problem to Tebex
tebex.ban <name>                    Bans a user from the webstore
tebex.lookup <name>                 Looks up user transaction info
```

### Debug Commands
```
tebex.debug <true/false>    Enables debug logging
tebex.forcecheck            Force runs all time-based events
tebex.refresh               Reloads store and package info
```

## Compatibility

| Platform | Versions | Dialog UI | Notes |
|----------|----------|-----------|-------|
| Spigot | 1.8 - 1.21.x | 1.21.6+ | Falls back to chest GUI on older versions |
| Paper | 1.21.6+ | Yes | Recommended for best performance |
| Folia | 1.21.6+ | Yes | Full support via reflection-based schedulers |
| Canvas | 26.x+ | Yes | Uses `getMinecraftVersion()` for accurate version detection |
| Fabric | 1.16.5+ | No | Uses original implementation |
| NeoForge | 26.1+ | No | Uses original implementation |
| BungeeCord | 1.18+ | N/A | Proxy platform |
| Velocity | 1.16.5+ | N/A | Proxy platform |


## Shop API for developers

This fork publishes the store as a Bukkit service, so another plugin can build its own shop
interface without depending on Tebex internals. The interfaces are in `io.tebex.plugin.api`:

```java
RegisteredServiceProvider<TebexShop> rsp =
        Bukkit.getServicesManager().getRegistration(TebexShop.class);
TebexShop shop = rsp == null ? null : rsp.getProvider();

for (ShopCategory category : shop.categories()) {
    for (ShopPackage pkg : category.packages()) {
        String price = shop.formatPrice(pkg.effectivePrice());
        boolean free = pkg.isFree() && pkg.isClaimable(player);
    }
}

ShopPurchase result = shop.purchase(player, packageId);   // same validation as the built-in shops
```

- Everything returned is an **immutable snapshot**, rebuilt only when the listing refreshes, so
  reading it on every click is cheap.
- `purchase()` applies the same checks as the dialog shop (the package must be published,
  attempts are rate limited, free-package cooldowns are handled), sends the outcome to chat, and
  delivers the checkout link a moment later.
- To replace `/buy`, register a `ShopMenuProvider`. Tebex offers the player to it first and falls
  back to its own shop if it returns false, throws, or the player is on Bedrock.
- Compile against copies of the interfaces and **do not shade them**: at runtime they must come
  from Tebex's own classloader, or the services lookup finds nothing. On enable, check that
  `shop.apiVersion()` is at least the version whose methods you call (`TebexShop.API_VERSION`
  in the copy you compiled against).

### Basket checkout (API 2)

A shop with a cart can check several packages out at once, so the player pays once:

```java
if (shop.basketAvailable()) {
    ShopPurchase result = shop.checkout(player, Arrays.asList(rankId, keyId, keyId)); // two keys
}
```

- It needs `headless-token` set (the same one that gives tooltips their descriptions).
  `basketAvailable()` is false until Tebex has accepted it at a listing refresh; without it, buy
  packages one at a time with `purchase()`. A list of one package is the same as `purchase()` and
  works without the token.
- A package listed twice is bought twice (quantity 2). Free packages, and packages set to
  "disable quantity" in the Tebex panel (typically ranks), may appear only once:
  `ShopPackage.allowsMultiple()` says which. At most `TebexShop.MAX_BASKET_ITEMS` (25) items,
  counting repeats.
- The basket is validated as a whole, all or nothing, with the same checks as `purchase()`. The
  rate limit counts it as one attempt.
- The link arrives in chat a moment later with the usual `messages.checkout` text; the
  `messages.basket-*` keys cover the refusals. Under the hood it creates a Tebex Headless API
  basket for the player's username, adds each package, and sends the basket's checkout link. The
  basket is created by the server, so Tebex sees the server's IP address for it.

## Resources

- [Frequently Asked Questions](https://docs.tebex.io/creators/faq)
- [Tebex Academy](https://www.youtube.com/@tebex/videos) - Video tutorials
- [Technical Support](mailto:support@tebex.io) - Email support@tebex.io
- [Developer Documentation](https://docs.tebex.io/developers/)

## Building

### Requirements
- JDK 8+
- Gradle (wrapper included)

### Build
Run `./build.sh` or `./gradlew collectBuilds`. Built jars are placed in the `builds/` directory.
