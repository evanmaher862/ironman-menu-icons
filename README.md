# Ironman Menu Icons

Shows the ironman icon next to a player's name when you right-click them, like the icon in chat.

Works for ironmen, hardcore ironmen, ultimate ironmen and group ironmen, including hardcore and unranked groups.

## How it knows

Chat and armour come straight from the game, so the plugin prefers those, and the newest one wins. Otherwise it uses remembered players, then the hiscores:

1. **Chat.** If a player talks near you, in a private message, or in a friends or clan chat, the plugin uses the icon from their message.
2. **Armour.** If a player wearing any piece of ironman armour comes into view, the plugin remembers the matching icon. You do not need to right-click them while they are wearing it. Each set belongs to one account type, and players lose it when they give up ironman status.
3. **Remembered players.** Ironmen you have come across before are recognised right away, even after restarting RuneLite.
4. **Hiscores.** Otherwise the plugin looks up the player's name on the official Old School RuneScape hiscores.

During a hiscores lookup, the standard ironman icon can appear first. It changes to the hardcore or ultimate icon, or disappears for a former ironman, once the rest of the answer arrives. You can close the menu while a lookup is running. The result will be ready the next time you right-click that player.

### Hiscores lookups in detail

- The ironman hiscores are checked first. Most players are not on them, so this is usually the only request.
- For players who are, the normal, hardcore and ultimate hiscores are checked at the same time. The lookup finishes as soon as the answers settle the account type, without waiting for the rest.
- A request with no answer after 3 seconds is tried once more, and whichever answer comes first is used. After 12 seconds the plugin gives up on that request.
- Ironmen are looked up again when you right-click them, at most once a day. Their icon stays visible in the meantime. Group ironmen are never looked up again, because the hiscores cannot confirm them.
- Players who are not found on the ironman hiscores are looked up again after an hour. This is never saved.
- After three failed lookups in a row, new lookups pause for 10 seconds.

## Settings

| Setting | Default | What it does |
|---|---|---|
| Look up on hiscores | On | Looks up players who are not already known. When off, only chat, armour and remembered players are used. |
| Remember ironmen | On | Saves the names of ironmen on your computer. **Turning it off deletes the saved names** and stops any more from being saved. |

With **Remember ironmen** off, players are still remembered until you close RuneLite or turn the plugin off.

If you change the setting while the plugin itself is turned off, the saved names are deleted the next time the plugin starts.

## Limits

- Group ironmen cannot be looked up by name on the hiscores. They are recognised once they have talked near you or you have seen them wearing group ironman armour.
- Ironmen who are not ranked on the ironman hiscores are also only recognised from chat or armour.
- An unranked group ironman who started as a solo ironman can look like a former ironman on the hiscores, so no icon is shown until chat or armour identifies them.
- A player who gave up ironman status can be shown as an ironman until they gain experience and the hiscores update.
- A remembered group ironman who leaves the mode keeps their icon until they talk in public chat near you, you see them in a different type of ironman armour, or 90 days have passed.
- If a remembered player changes their name, the old name keeps its icon until it is checked again or expires.
- If several RuneLite windows are open, each keeps its own list and the last one to save replaces the file. To delete the saved names, turn the setting off in every open window, or close the others first.
- An ironman who loses hardcore or ultimate status can keep the old icon for up to a day, or longer if you do not right-click them, unless the game shows their new icon or armour first.
- When the hiscores are slow or down, an icon can take several seconds or not appear at all. If a lookup fails after the standard icon has appeared, that icon stays until the menu closes and the result is not remembered.
- Nothing is shown in the Wilderness, on PvP worlds or in other PvP areas, because Jagex does not allow extra information about possible opponents. Armour is not checked there either.
- Nothing is shown on worlds with separate characters, such as Leagues and Deadman.

## Privacy

**What is sent:** the names of players you right-click, only to the official hiscores and only through RuneLite's own hiscore client. At most three players are looked up each time you open a menu. Nothing is sent anywhere else.

**What is saved:** with **Remember ironmen** on, one file on your computer, `.runelite/plugin-data/ironman-menu-icons/ironmen.csv`. Each line has:

- the player's name
- their ironman type
- whether it came from the game or the hiscores
- when it was last confirmed

This includes ironmen the plugin recognised from chat or armour, even if you never right-clicked them. Other players, locations and messages are never saved. Names are removed 90 days after they were last confirmed, and at most 10,000 are kept. To clear the list, turn the setting off.

The plugin only adds an icon to the text of menu entries. It never adds, removes or reorders them.

## Changes

### 1.2.0

- Notices ironman armour on players who come into view, without a right-click. This recognises more group ironmen.
- A remembered icon is updated when a player is seen in a different type of ironman armour, for example after a group loses hardcore status.
- The saved file is no longer rewritten every time RuneLite starts.
- Added a Plugin Hub icon.

### 1.1.1

- Hiscores requests that get no answer within 3 seconds are tried once more automatically.
- Slow answers are used for up to 12 seconds, instead of being thrown away after 5.
- Lookups finish as soon as the account type is settled, so one slow or failed answer is less likely to hold them up.
- Ironmen found on the hiscores are looked up again once a day instead of every hour.
- The README explains how hiscores lookups work.

### 1.1.0

- Recognises ironmen, including group ironmen, from their armour.
- Remembers ironmen after RuneLite is closed, with a setting to turn this off.
- Shows an icon after the first hiscores answer instead of waiting for all of them.

### 1.0.1

- Faster hiscores lookups, and a shorter pause when lookups fail.

### 1.0.0

- First version.

## Development

`./gradlew run` starts RuneLite with the plugin loaded. `./gradlew test` runs the tests.
