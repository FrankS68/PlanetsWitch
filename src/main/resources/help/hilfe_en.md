# Help for Planetswitch
<!--
English version of hilfe.md: same topics in the same order. The line “Seiten: …” stays as it is, it
names the routes and is not shown.
-->

## First steps

Planetswitch evaluates games and players of **planets.nu**. The pages in the menu:

- **Top Officers:** the best of each race and how their values develop
- **Game List** and **Player List:** all loaded games and players
- **Constellations:** who was in which game with whom, as a graph
- **Player Pairs:** who has played together especially often
- **Player Analysis** and **Game Analysis:** finished evaluations to read

Details and analyses open as a **tab on the right** next to the page. The tabs stay open while you move on
in the menu, until you close them with the **X**.

On a phone the menu is behind the button at the top left. There the analyses cover the page; with
**Back** and **Analyses** at the top right you switch between them.

You choose the **language** at the bottom of the menu. Switching reloads the page and closes open tabs.
The texts written by Aletheia are only available in German.

If you log in with Discord or another provider, you can **link your planets account** at the bottom of the
menu. For this you briefly put a code into the description of your profile at planets.nu; you do not need your
password. Then **My games** and **My post-mortem** are there for you as well.

## Top Officers
Seiten: "", topofficers

Choose a **Race** at the top: the table shows the current top officers of this race, the chart below
shows their development. With **Value** you decide what the chart shows: rating, place, experience or
tons sunk.

In every row:

- **Graph** shows the player in the constellations.
- **Games** shows their games in the Game List.
- The button under **Player analysis** opens their analysis as a tab.

## Finding and viewing games
Seiten: Games, details

- **Search:** The search field of the **Game List** searches name and status, e.g. “Finished” for finished games.
- **Sort:** click the header of a column.
- **Details:** A click on a game opens description, players and all values as a tab. They are loaded
  fresh from planets.nu, which takes a few seconds.
- **Player matrix** is the second tab in the details (see its own topic).
- Further tabs in the details show events, the score table and charts of the game.

If you come from the Top Officers via **Games**, you only see the games of this player. **show all games**
removes this restriction.

## Scores and charts of a game
Seiten: rawscores, shipscores, ScoreShipss, events

Click a game in the **Game List** and choose the tab in the details. The data is loaded from planets.nu
on the first click, which takes a few seconds.

- **Game scores:** planets, starbases, warships and freighters per turn and slot
- **Planets, Capital ships, Freighters** and **Starbases chart:** the same value for all slots as a chart
- **Game events:** what happened when, e.g. players joining, alliances, resignations and the victory; the newest is at the top

In the charts a **dot with a name** means: from here on somebody else plays the slot. **Dashed**
means: the slot was vacant.

## Finding players
Seiten: players

The **Player List** shows all loaded players. A click on a header sorts. The button under
**Player analysis** opens the analysis as a tab; if there is none yet, it is created first.

Is a player missing? In the **Constellations** find a game with them, right-click it and choose **Load players**.

## Constellations: reading the graph
Seiten: graph

The graph connects players, games and top officers. When opened it shows **My games**: you and
your games of the last twelve months. The app loads missing ones from planets.nu.

The list of searches at the top also offers **Top officers**: the first three of each race and the games in
which several of them have met. The page starts with it if you are neither logged in
with a planets.nu account nor have linked one.

- **Yellow** games are finished, **green** ones are not. Top officers are purple triangles.
- The **line** from a player to a finished game shows how it ended for them: **gold** won,
  **blue** survived, **red** defeated or left earlier, **grey** not known.
- **Move:** drag with the mouse button held down, zoom with the mouse wheel.
- **Games since:** only shows games created from this day on (twelve months in **My games**,
  six in **Top officers**). Clear the field to see all.

**Right-click a game:** load players, open scores, show details, load archive.
For your finished games there is also **My post-mortem**.

**Right-click a player:** load active games or the whole history, archive finished games,
open the player analysis.

What you load this way is added to the graph. If you then see less than expected, it is often because of the
date in **Games since**.

## Constellations: filtering and saving searches
Seiten: graph

The button **Filter** opens the conditions.

1. Add a **+ Condition** and choose label, property, operator and value, e.g. `Player`, `name`, `=` and
   the name. With `IN`, separate several values with commas.
2. **+ Group** combines conditions with AND or OR.
3. **Apply** shows the result.

Player names are case-sensitive. For players you name this way the app also loads their
latest games from planets.nu.

**Saving:** enter a name in the filter and choose **Save**. Searches are private; with a tick at
**Public** everybody sees them. You get them back at the top under **Saved search**.

## Player Pairs
Seiten: playerpairs

Shows which two players were often in the same games.

- **Minimum shared games** sets from when on a pair is listed.
- **Player** restricts the list to a name, a part of it is enough.
- A click on a **pair** shows the shared games with race and place of both, a click on a
  **game** shows its details.

Only players who are loaded in the database are counted. The number does not say whether the two were allies.

## Player matrix: who knows whom?
Seiten: playermatrix, details

For one game the matrix shows which of its players have already played together. You find it as the
second tab in the details of a game.

- The number counts other games in which both took part **at the same time**.
- A click on a number lists these games with their winners. A click on a game opens its details with the
  game analyses.
- A **?** means: the history of a player could not be loaded.

In anonymous games the names are not known, so the matrix stays empty.

## Player Analysis
Seiten: playeranalysis, players

A click on a player in the list opens their analysis as a tab. It has three parts:

- **Overview:** record and course of the last finished games. Under **Course of the game** you choose a
  game, under **Values** the chart for it.
- **In depth:** how the player writes and plays, with Aletheia’s assessment and answers to fixed questions
- **Dialogues:** all messages of a game in chronological order, with contradictions and oddities

For a player who is not in the list, the button for the analysis is in the **Player List**, in the
**Top Officers** and in the details of a game.

**Aletheia** is the AI that writes the assessments. She can be wrong; the numbers beside them come from
the turn data. She writes in German.

## Game Analysis
Seiten: analysis

Evaluates the turns of a top officer in one game. A click on a game in the list opens the
analysis as a tab:

- **Economy:** mines, factories, planets, money and minerals per turn
- **Tech:** when which starbase was upgraded
- **Ships:** what was built and with which equipment
- **Ship trades:** who handed over which ships to whom, on request with the captured ones
- **Victory points** (only in Victory Score games): points of all players and who held which title when
- **Contacts** and **Messages:** who wrote to whom and when

## Post-mortem: why did the game end like this?
Seiten: details, Games, playeranalysis

For **finished** games the player table in the details has the column **Post-mortem**. **view** opens
a finished one, **create …** offers to make one.

Two shorter ways: right-click one of your finished games in the **Constellations** and choose **My post-mortem**,
or use the column **Post-mortem** next to the name of a game in the **Player analysis**.

It describes which developments led to the result, how the main opponents worked and whether there was a coalition
against the player. For this it also reads the turns and messages of the main opponents, which are open once a game has
finished. Older post-mortems only get these parts after **Create again**.

It also shows turning points, what went well, what cost the game and what could be done differently next
time, together with the comparison with winners and opponents and the lost ships and planets.

Post-mortems, dossiers and the review of dialogues take a few minutes. Only admins start dossiers and
reviews. You can have post-mortems of your own finished games created yourself, one per day, once an admin has
allowed it for you. If you log in with Discord, your planets account has to be linked, too.

## This is annoying: sending wishes
Seiten: wuensche

Is something annoying, missing or hard to understand? Click **This is annoying** at the bottom of the menu,
write it down briefly and send it. The page you are on and your name are sent along.

**My Wishes** shows what you have sent and its status:

- **noted:** received, but not created as a task yet
- **open:** on the task list
- **done:** finished

## In-Depth Questions (admins only)
Seiten: vertiefung-fragen

Every dossier in the tab **In depth** of a player analysis answers these questions. Enter a new question
in the field at the top and choose **Add question**: Aletheia answers it in her next runs.

## Setting up users, login and wishes (admins only)
Seiten: admin

- **Users:** admit new accounts (only waiting ones are shown at first, the others with the checkboxes “Active” and “Blocked”), change the role, block, assign a planets account to Discord logins,
  allow single users post-mortems of their own games
- **Login:** enter the credentials for Discord and other providers, switch the login with Planets.nu off
  and on. Switching it off needs an admin who can still log in with another provider
- **Wishes (Vikunja):** enter address, project and API token of Vikunja, then every wish becomes a
  task. Without Vikunja the wishes are only listed under **My Wishes**. From there they can be sent
  later.
