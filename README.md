# Ironman Menu Icons

Shows the ironman icon next to a player's name when you right-click them, like the icon in chat.

Works for ironmen, hardcore ironmen, ultimate ironmen and group ironmen, including hardcore and unranked groups.

## How it knows

The plugin uses the first of these that has an answer:

1. **Chat.** If a player talks near you, in a private message, or in a friends or clan chat, the plugin uses the icon from their message.
2. **Armour.** If a player is wearing any piece of ironman armour, the plugin uses the matching icon. Each set belongs to one account type, and players lose it when they give up ironman status.
3. **Remembered players.** Ironmen you have come across before are recognised right away, even after restarting RuneLite.
4. **Hiscores.** Otherwise the plugin looks up the player's name on the official Old School RuneScape hiscores.

During a hiscores lookup, the standard ironman icon can appear first. It changes to the hardcore or ultimate icon, or disappears for a former ironman, once the rest of the answer arrives. You can close the menu while a lookup is running. The result will be ready the next time you right-click that player.

## Settings

| Setting | Default | What it does |
|---|---|---|
| Look up on hiscores | On | Looks up players who are not already known. When off, only chat, armour and remembered players are used. |
| Remember ironmen | On | Saves the names of ironmen on your computer. **Turning it off deletes the saved names** and stops any more from being saved. |

With **Remember ironmen** off, players are still remembered until you close RuneLite or turn the plugin off.

If you change the setting while the plugin itself is turned off, the saved names are deleted the next time the plugin starts.

## Limits

- Group ironmen cannot be looked up by name on the hiscores. They are recognised once they have talked near you or you have right-clicked them while they were wearing group ironman armour.
- Ironmen who are not ranked on the ironman hiscores are also only recognised from chat or armour.
- A player who gave up ironman status can be shown as an ironman until they gain experience and the hiscores update.
- A remembered group ironman who leaves the mode keeps their icon until they talk in public chat near you, or until 90 days have passed.
- If a remembered player changes their name, the old name keeps its icon until it is checked again or expires.
- If several RuneLite windows are open, each keeps its own list and the last one to save replaces the file. To delete the saved names, turn the setting off in every open window, or close the others first.
- After three failed lookups in a row, new lookups pause for 10 seconds.
- Nothing is shown in the Wilderness, on PvP worlds or in other PvP areas, because Jagex does not allow extra information about possible opponents.
- Nothing is shown on worlds with separate characters, such as Leagues and Deadman.

## Privacy

**What is sent:** the names of players you right-click, only to the official hiscores and only through RuneLite's own hiscore client. At most three players are looked up each time you open a menu. Nothing is sent anywhere else.

**What is saved:** with **Remember ironmen** on, one file on your computer, `.runelite/plugin-data/ironman-menu-icons/ironmen.csv`. Each line has:

- the player's name
- their ironman type
- whether it came from the game or the hiscores
- when it was last confirmed

Only ironmen are saved, never other players, locations or messages. Names are removed 90 days after they were last confirmed, and at most 10,000 are kept. To clear the list, turn the setting off.

The plugin only adds an icon to the text of menu entries. It never adds, removes or reorders them.

## Changes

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
