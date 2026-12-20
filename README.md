# Boss Task Roller

A RuneLite plugin that rolls a random boss task, such as "Kill 20 Duke Sucellus".

- Four kinds of goals: a number of kills, any unique drop (a boss's own teleport item counts too), an amount of gp, or as many kills as you can within a time.
- Bingo cards of 3 x 3 or 5 x 5 boss tasks that all count at the same time.
- Group tasks: roll one task for your whole RuneLite party. Everyone has to complete it on their own and sees how far the others are.
- The player who makes the party is its owner. Only the owner can roll for the group and correct kills, also those of the others.
- Team bingo: the whole party fills in one card together. Everyone's kills, drops and gp add up, also while you're not online at the same time. A kill you make together counts for each of you.
- Group bingo races: the whole party gets the same card. Who has the first line, and who finishes the card first?
- Counts your kills on the task by itself.
- Shows only the drops you got on the current task, with their value.
- Keeps finished tasks and their drops in a log, separately for each account.
- Lets you choose which bosses can come up and how long tasks are.
- Shows progress over the game and can notify you when a task is done.

Group tasks and races share only the task or card and your progress on it (kills, gp, time, drops that
finish a square, finished squares and when you finished a line or the card), your name and who owns the party
with your party, through RuneLite's own party service.

Drops need RuneLite's own Loot Tracker plugin to be on. Single raid bosses and Gemstone Crab
have to be counted with the +1 button.

Boss pictures are from the [Old School RuneScape Wiki](https://oldschool.runescape.wiki) and are © Jagex Ltd.
The license of this repository covers the code, not the pictures.

To try it from source, run `./gradlew run`.
