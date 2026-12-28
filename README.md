# Ironman Menu Icons

Shows the ironman icon next to a player's name when you right-click them, like the icon in chat.

Works for ironmen, hardcore ironmen, ultimate ironmen and group ironmen.

## How it knows

1. **Chat.** If a player has talked near you, in a private message, or in a friends or clan chat since you started RuneLite, the plugin uses the icon from their message.
2. **Hiscores.** Otherwise it looks up their name on the official Old School RuneScape hiscores. The icon appears in the open menu when the answer arrives. You can turn this off in the settings.

## Limits

- Group ironmen are only recognised from chat, because RuneLite cannot look them up individually.
- Ironmen who are not ranked on the ironman hiscores are only recognised from chat.
- A player who gave up ironman status is shown as an ironman until they gain experience and the hiscores update.
- Nothing is shown in the Wilderness, on PvP worlds or in other PvP areas, because Jagex does not allow extra information about possible opponents.
- Nothing is shown on worlds with separate characters, such as Leagues and Deadman.

## Privacy and requests

- Names are only sent to the official hiscores, through RuneLite's own hiscore client.
- Lookups only happen when you open a menu on a player, for at most three players per menu. Results are kept for an hour.
- Nothing is saved to disk or shared.
- Menu entries are never added, removed or reordered.

## Development

`./gradlew run` starts RuneLite with the plugin loaded. `./gradlew test` runs the tests.
