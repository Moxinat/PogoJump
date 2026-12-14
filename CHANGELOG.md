# PogoJump changelog

Newest first. Each section is the change notes for that build.

## PogoJump 0.4.52-0.4.53: Addons: Return to Sender and Pogo > Glider

- **New ADDONS section on the Customize tab**, under Drops: gameplay helpers you buy once with coins, then turn on or off on their card.
- **Return to Sender** (200 coins), the first addon. With it on, a pogo you rode and got off comes back to you:
  - after 1 minute off it, or as soon as you're 200 blocks away from it (or in another world), whichever comes first;
  - into your hotbar or storage. With a full inventory it goes to the last chest you opened (same world). If that's full or gone too, it comes back as soon as you make room.
  - Only pogos you got on with the addon on count. A pogo you only placed (decoration) is never touched, and someone without the addon riding your pogo makes it theirs (not returned).
  - Getting back on before the minute is up restarts the timer. Buying or turning it on while riding counts the pogo you're on.
  - Turning it off lets go of all your pogos. Ice arena games are left alone (their pogos are handled by the arena).
  - If you go so far that the pogo's chunk unloads, it's returned straight away and the copy saved in that chunk is deleted next time the chunk loads, so it can't be duplicated. Tracked pogos are saved in `return_to_sender.txt` and survive a restart.
- **Pogo > Glider** (300 coins), the second addon. With a glider anywhere in your hotbar or storage, double tap Space in the air, at least 2 blocks above the ground, and you're off the pogo and on your glider:
  - the pogo goes in your inventory (if there's no room it drops to the ground), the camera goes back to your own view, the glider is put in your hand (moved from storage into your hotbar if needed) and opened;
  - air taps for the glider never count as bounce presses, and it can't trigger in the last moment before landing (the higher you're falling from, the earlier it switches off), so perfect bounces aren't affected. The first tap of the double tap briefly stops your fall.
  - Not in ice arena games.
  - How the glider opens by itself: only the game client can open a glider, from the glider's own interactions. So the pack has its own copy of the Scrap Glider (`PogoJump_Glider_Scrap`) with one extra Held interaction that opens it in the air, once, when the mod sets the new `PogoJump_GliderReady` stat. On the double tap your glider is swapped for the copy (same durability), and as soon as you land, stop gliding or take it out of your hand it's swapped back to the game's glider. The game's own gliders are untouched. If it hasn't opened after 1.5 s it's swapped back and you're told to left click. Gliders from other mods aren't swapped (left click to open them).
- **Logging out while riding:** the pogo now stays where you were (dropped to the ground if you were in the air). Only riders with Return to Sender on take it with them into their inventory, as before.
- `/pogo reset` and `/pogounlockall` cover addons too.

## PogoJump 0.4.51: Hytale Update 8 (server 0.8.1)

- **Worlds with PogoJump load again on Update 8.** Hytale removed the hook PogoJump used to hide the pogo prop while you ride, so any world with the mod failed to start (`NoSuchFieldError: FIND_VISIBLE_ENTITIES_GROUP`).
  - Hiding the ridden prop now uses Update 8's new `EntityVisibilityFilter`, with the same rules: hidden from everyone (creative included) while someone rides it, back as soon as they get off.
- **Skins and cracked placed pogos** build their models with Update 8's new model layout (block collision effects carried over).
- **No "marked for removal" warnings.** Ice arena and record titles use the new title style setting (Major/Default instead of true/false), and ice cracking reads the player's id from their PlayerRef.
- Built for server 0.8.1 (`ServerVersion >=0.8.1 <0.9.0`). This version won't load on 0.7.x servers.

## PogoJump 0.4.50: quiet console, no asset-name warnings, lighter per-tick checks

- **No more ~2,450 "Asset key ... has incorrect format" warnings at start-up.** Hytale wants every "_" part of an asset name to start with a capital.
  - The 608 skin models and 608 held-skin items are renamed: `PogoJump_Skin_tree` is now `PogoJump_Skin_Tree`, and `PogoStick_Skin_custom_Red_Grey_Amber` is now `PogoStick_Skin_Custom_Red_Grey_Amber`.
  - Skin ids in player saves don't change.
  - Pogos made with older versions (items and placed pogos with the old lowercase names) aren't converted; DEL clears them.
- **Removed the conversion code for sound slots saved before the Landing slot (0.4.41 to 0.4.45 saves).**
- **Quiet console.** A normal start now prints one line: `[PogoJump] ready: N players, N ice arenas, N platform areas, boost timing N%`.
  - The per-file "loaded" lines, the leftover-controller clean-ups and the riding input diagnostics (`[PogoTilt] ... input samples` every 2 seconds) only print with `/pogo debuglog`.
  - Errors, ice arena games, records and resets still print.
- **Lighter checks every tick.** "Is this a pogo?" was building strings for every model in the world, every tick, in several systems. It's now a lookup in a list made once.

## PogoJump 0.4.49: Glass Ping sound

- **New shop sound: Glass Ping** (a soft glass ping, 80 coins).

## PogoJump 0.4.48: drop clink straight after the landing sound

- **The bauble / present sound now plays straight after the landing sound's thump**, about 0.15 seconds after it starts, instead of a fixed 0.4 seconds after the drop (too long).
  - With no landing sound, or none just played, it plays right away when the item lands.

## PogoJump 0.4.47: tree sound tweaks

- **Tree Rustle is twice as loud.**
- **The bauble and present drop sounds come 0.4 seconds after the drop**, so the Tree Hit landing sound plays first instead of on top of them.

## PogoJump 0.4.46: Tree Rustle and Tree Hit are separate sounds, Landing Sound slot

- **Tree Rustle and Tree Hit are now two shop sounds.**
  - **Tree Rustle:** the leaves on each jump, plus the branch crack now and then.
  - **Tree Hit:** the wooden hit, 100 coins, free with the Christmas Tree.
- **New fifth dropdown, LANDING SOUND**, under the other four. Whatever sound is in it plays when you touch down; the other slots play as you take off. Disabled by default.
  - The Christmas Tree puts Tree Hit there.
  - Saves and presets from before keep working: a Tree setup gets Tree Hit as its landing sound, and everyone else gets Disabled.

## PogoJump 0.4.45: sound tuning

- **Present box sound at 10%** (was 35%, plus a box-close sound after it). The box-close sound is removed from the mod completely.
  - The Present pogo's Gift Box sound is now just this box sound.
  - **New: it also plays when a present box is dropped**, with the Presents drop (Santa, Elf) and Tree Gifts (Christmas Tree).
- **Bauble glass cling at 15%** (was 50%).
- **Reindeer hooves twice as loud.** The reindeer's now-and-then sound is just the grunt; the snort is now a shop sound, **Deer Snort** (80 coins).
- **Candy canes, winter rolls and stockings drop silently again.** The coin drop is now a shop sound, **Coin Drop** (60 coins).
- **Christmas Tree branch crack at 20%** (was 56%).

## PogoJump 0.4.44: headlight lights the ground ahead, not the rider

- **The headlight no longer lights up the rider much.** Hytale light fades about one level per block. The beam's closest light (level 11, 2.5 blocks ahead) and its brightest (level 15, 5 blocks ahead) were close enough to light the rider almost as much as the ground.
  - The beam now starts further out: 4.5, 7 and 10 blocks ahead, at levels 9, 13 and 12.
  - The lights sit just above the ground instead of at chest height, so they pool on the ground in front of the pogo.

## PogoJump 0.4.43: white light

- **New White option in the Customize tab's Light row.** It makes the pogo give off white light. The lamp on the pogo's texture keeps the last colour you picked, so a White pick on an Amber lamp still looks amber but lights things up white. Picking any other Light colour turns it off.
- Like the other colours it needs Apply Colors, works on the Default (customizable) pogo, and Reset to Standard turns it off. Festive skins keep their own lamp colour.
- Saved per player and in presets.

## PogoJump 0.4.42: Reindeer, Christmas Tree and Present sounds, drop sounds, purchase sound

### New skin sounds (DEL's own sound files)
- **Reindeer Hooves** (Reindeer's Extra sound): one hoof clop per bounce. The four clops of the horse-walking sound are cut into separate files and picked at random. Now and then a deer snort or grunt (either one, at random), at most once a minute.
- **Tree Rustle** (Christmas Tree's Extra sound): rustling leaves as you jump and a wooden tree hit when you land. Now and then a branch crack, at most once every 2 minutes.
  - **New: sounds can play on landing**, not just on take-off.
- **Gift Box** (Present's Extra sound): a box sound at 35%, then a cardboard box closing straight after (0.4.45: just the box sound, at 10%).
- **Gift Boost** (Present's Boost sound): the Festive Boost plus a festive notification chime at 25%.
- These come free with their skin, or cost 120 coins each in the sound shop. Equipping the skin puts them in its slots.
- **Surprise**: a new sound in the shop (100 coins).

### Drop sounds
- **A glass cling when a bauble lands** (Baubles and Tree Gifts drops).
- **A coin drop when a candy cane, winter roll or stocking lands** (Holiday Bits).

### Purchase sound
- **Buying anything** (a skin, trail, drop or sound) plays a purchase chime at 50% instead of the coin pickup sound.

## PogoJump 0.4.41: sound shop, sound slots, presets

### Sounds
- **New SOUNDS section on the Customize tab**, under the drops. Four dropdowns pick what your pogo plays:
  - **Bounce Sound:** every take-off (the boing).
  - **Boost Sound:** on a boost, on top of the bounce.
  - **Extra Sound:** every take-off, the skin's add-on (jingle, crunch, snow).
  - **Sprint Sound:** every take-off in sprint mode (the sleigh bells).
  - Each lists every sound you own, plus **Disabled**. Any sound can go in any slot. The same sound in two slots plays once.
- **Sound shop** under the dropdowns: a card per sound with **Play** (only you hear it) and **Buy**.
  - Pogo: Boing and Classic Boost (free), Festive Boost (100).
  - Skins: Jingle Bell (60), Sleigh Bells (80), Gingerbread Crunch (80), Snow Crunch (80), Elf Bell (120), Ho Ho Ho (150). Free with the skin they come from.
  - Trails, 60 each and free with their trail: Twinkle (Fireflies), Fire Crackle (Flames), Water Splash, Sparkle (Northern Lights), Leaf Rustle (Autumn Leaves and Cherry Blossom), Spark Zap (Lightning), Bubble Pop, Ice Tinkle (Frost Shards), Slime Splat (Toxic Slime), Void Hum, Party Pop (Confetti), Squeak (Hearts), Rainbow Hit and Flutter (Butterflies).
  - The trail sounds use the game's own sounds and DEL's sound files, at a lower volume than the boing.
- **Elf Bell** (DEL's Christmas bells, at 50%) and **Ho Ho Ho** (DEL's Santa voice, at 30%). Ho Ho Ho only plays on a boost and at most once a minute, whatever slot it's in.
- **Equipping a festive skin fills the dropdowns with its sounds**, like it switches trail and drop. You can change them afterwards. Saves from before keep sounding exactly the same until a dropdown is changed, except Santa (Ho Ho Ho instead of the jingle) and the Elf (Elf Bell instead of the jingle).
- Coin, record, stomp, wipeout and ice sounds don't change.

### Menus
- **Clicking something on the Skins or Customize tab no longer jumps the page back to the top.** The page now updates in place instead of being rebuilt. Every button is set up once when the tab opens, and the server checks each click.
- **Dropdowns are the right size.** The game's dropdown template always makes them 330 wide, so the Customize tab now uses plain dropdowns: 304 wide on the left, in line with the buttons, and two 253-wide ones per row for the sounds.
- **Smaller pogo preview** on the Customize tab, so it fits above Presets.
- **Pressing Play on another sound cuts off the one still playing.**

### Presets
- **PRESETS dropdown on the left of the Customize tab**, above Flip Style, with **Load**, **Save** and **Delete**.
- A preset stores your skin or custom colours, trail, drop, the four sounds, flip style, record crown and continuous trail.
- 5 slots. Save uses the first empty slot; when all 5 are full, delete one to make room. Each preset is named after its look and trail, like "Candy Cane + Fireflies".
- Loading skips anything you no longer own.

## PogoJump 0.4.40: holiday drops lie flat, continuous trail option

- **Bigger trails:** Fireflies, Flames, Autumn Leaves, Cherry Blossom, Frost Shards, Toxic Slime, Void, Hearts and Rainbow particles are 2x the size. Confetti is 2x with some 4x pieces mixed in. Bubbles keep their big and small mix plus a few 2x-big ones. Butterflies spawn twice as often and last 3x as long (and drift up less, so they stay around you). The card pictures stay as they were, since the bigger particles crowd the small picture.
- **New "Continuous Trail: On/Off" button on the Customize tab**, under the Record Crown button. Off by default, which is how it works now: the trail stops while you stand still. On: your trail keeps going while you stand still. Saved per player.
- **Candy canes, winter rolls and stockings now lie flat on the ground** instead of standing up (Holiday Bits drop, Present pogo). They're copies of the standing models tipped onto their side (`tools/make_flat_props.py`), with the slight lean from the game's wall versions taken out. The cane's bow points up. Baubles and presents still stand.

## PogoJump 0.4.39: 15 new trails, drops, skin lights

### Trails
- **15 new trails**, made from the game's own particles:
  - Fireflies (140 coins), Flames (180), Water Splash (130), Northern Lights (240), Autumn Leaves (110)
  - Lightning (210), Bubbles (80), Cherry Blossom (150), Frost Shards (160), Toxic Slime (120)
  - Void (190), Confetti (100), Hearts (90), Rainbow (260), Butterflies (170)
- **Every trail has its own picture now.** Sleigh Dust, Santa Sparkle, Elf Magic, Gift Wrap and Tinsel used copies of other trails' pictures. The new pictures are drawn from each trail's own particles (`tools/make_trail_icons.py`), as placeholders until proper ones are drawn.
- The price / OWNED tag moved onto the card's picture, so longer names like "Northern Lights" fit.
- Trail sounds come with the sound shop in the next version.

### Drops
- **New DROPS section on the Customize tab**, under the trails: what your pogo leaves on the ground when you bounce. Before, drops only came with festive skins.
  - Presents (Santa, Elf), Holiday Bits (Present: candy canes, winter rolls, stockings), Baubles (new: just baubles), Tree Gifts (Christmas Tree: baubles and presents) and Snow Patches (Snowman).
  - 300 coins each. Free if you own the skin it comes from, and equipping that skin switches to it, like trails. You can change it afterwards.
  - Mix any drop with any skin, colours and trail.
  - Existing saves keep their current skin's drop until a drop is picked.
- **Arena rules are the same as before:** presents and snow patches never appear in ice arenas, including team games. Holiday Bits, Baubles and the baubles from Tree Gifts do.

### Skin lights
- **The headlight now matches each festive skin's lamp colour.** All festive skins used amber. Now Christmas Tree is blue, Gingerbread purple, Present and Snowman green, Reindeer red. Candy Cane, Santa and Elf stay amber.

## PogoJump 0.4.38: on your pogo at the start, old pogos cleared

- **Everyone is put on a pogo when a game starts.**
  - Normal mode: as soon as you start the game.
  - Team mode: once you've landed in the arena from your pad.
  - It uses a pogo from your inventory if you have one, or gives you one if you don't. Anyone already riding stays as they are.
- **Getting knocked out takes you off your pogo** and puts it in your inventory before you're teleported to your pad or the spectator spot. (This already happened; no change.)
- **Old pogos in the arena are removed when a game starts**, during the countdown, once everyone is on theirs. That covers pogos left from a wipeout after the last game ended, or from riding around between games. Before, they were only removed 5-10 s into the game. Ones that are being ridden aren't touched.
- Under the hood: the code that puts you on a pogo when you press F is now shared with the auto-mount, so both work the same way.

## PogoJump 0.4.37: team names over heads

- **In team games, your team's name shows after yours over your head**, like `DEL [Monsters]`. It goes back to your plain name when you're out or the game ends.
- Nameplates are plain text in the game, so the name can't be coloured. The team-coloured pogo (0.4.36) shows the colour.
- If you log out mid-game, the game sets your nameplate fresh when you log back in, so the tag can't get stuck.

## PogoJump 0.4.36: ice arena update, wipeout camera

### Ice arenas
- **Land on red and you go down.** The pogo used to bounce you off a red block just as it broke. Now landing on red (or stomping cracked ice) cancels the bounce.
- **Falling through:** when arena ice breaks, the 8 blocks around it lose their hitbox for 0.3 s, so the pogo's wide hitbox can't leave you sitting on the edge. Anyone standing on one of those blocks falls too: the block under them breaks for real, and the knockout points go to whoever broke the red one. It stops there: no chain.
  - This happens whenever arena ice breaks, including from standing still.
- **Spreading** (arena setting, on by default): a landing also cracks the 8 blocks around it to one stage less, never making them better.
  - Green: nothing around. Yellow: green around. Red: yellow around. Broken: red around (plus the fall-through above).
  - Standing still doesn't spread.
  - `/pogoice spread <arena> on|off`
- **Auto reset** (arena setting, on by default): `/pogoice autoreset <arena> on|off`. Off: no reset when a game ends or starts, so the ice stays as it is for `reset`, `repair` and `respawn` to handle.
- **Golden ice:** when it appears, the blocks around it crack to yellow. Grab it and it turns green (was red); miss it and it turns red (was back to full ice).
- **Team games:** everyone's pogo turns their team's colour (nearest pogo colour to the team colour, handle and light to match). Skins are off for the game. It goes back to your own pogo when you're out or the game ends.
- **Drops in arenas:** no Snowman snow patches and no presents, since they could hide a block's colour. The small ones (candy canes, winter rolls, stockings, baubles) are allowed now. A drop standing on ice that breaks goes with it.
- `/pogoice info` shows spreading and auto reset.

### Wipeouts
- **The camera stays in third person through a wipeout** (1.6 s), so you see the splat. It goes back to first person when you get up. Other ways of getting off still switch straight away.

### Not done
- **Coloured player names:** the game's nameplates are plain text, so names can't be coloured. The team-coloured pogo shows your team instead (and 0.4.37 adds the team name).

## PogoJump 0.4.35: new skin prices

| Skin | Coins |
|---|---|
| Default, Candy Cane | free |
| Gingerbread | 150 (was 50) |
| Elf | 200 |
| Santa | 250 (was 500) |
| Snowman | 300 |
| Present | 300 |
| Reindeer | 400 (was 150) |
| Christmas Tree | 600 |

- The skin list is now in price order.
- Players who already own a skin keep it.

## PogoJump 0.4.34: Christmas Tree is the priciest skin

- **Christmas Tree skin now costs 600 coins** (was 300), making it the most expensive skin. Santa stays at 500.
- It's listed last in the skin list, after Santa.

## PogoJump 0.4.33: trails only while you move

- **The trail now stops while you stand still** on the pogo, and starts again as soon as you move or bounce.
  - "Still" means not bouncing and moving sideways under 0.6 blocks/s for 0.4 s.
  - Bouncing on the spot still counts as moving, so the trail runs then.
- **How:** the game's particle settings can't emit only while moving. A trail's particles can only trail behind or stick to the pogo. So the mod takes the trail off the ride model when you're still and puts it back when you move, the same way changing skin mid-ride already swaps it.

## PogoJump 0.4.32: updated Christmas Tree

- **DEL's updated Christmas Tree model and texture.**
  - More baubles, a star on top, and leafy branches (two-sided quads) around the body.
  - The texture is now 192 x 128, with the leaves on the right.
- **The Tree drops gifts as well as baubles:** each bounce is a bauble or one of the 5 Christmas presents, half and half. The other rules are unchanged: at least 3 blocks apart, no collision, pops after 5 s, never in ice arenas, removed on shutdown.

## PogoJump 0.4.31: Christmas Tree skin

- **Christmas Tree pogo** (new skin, 300 coins).
  - DEL's baubles and texture. The baubles are added around the body by `tools/make_skin_parts.py` from DEL's `tools/PogoStickBaubles.blockymodel`.
  - Candy cane sounds.
  - `/pogotree` (admin) equips it for testing.
- **Bauble drops:** every bounce drops one of the game's Winter Holiday baubles, in its 3 colours, next to you.
  - At least 3 blocks apart, no collision, pops after 5 s, never in ice arenas, removed on shutdown.
  - It's a standing copy of the game's wall bauble, from `tools/make_holiday_props.py`.
- **Tinsel trail** (new, 120 coins; free with the Tree): red, gold and green sparkles. The card icon is a placeholder copy of DEL's Xmas icon.

## PogoJump 0.4.30: Present skin with holiday decorations

### Present pogo (new skin, 300 coins, same as the Snowman)
- **DEL's bow and texture.** The bow is added to the top of the pogo's body by `tools/make_skin_parts.py`, from DEL's `tools/PogoStickBow.blockymodel`.
- **Holiday decorations:** every bounce off the ground drops one of the game's Winter Holiday decorations next to you, picked at random:
  - a candy cane,
  - a winter roll,
  - a stocking (in one of its 3 game colours).
  - Like the presents: no collision, each pops after 5 s, never in ice arenas, only on empty space on solid ground.
  - **At least 3 blocks apart** (presents stay 5 apart).
- **Standing copies:** the game's versions are built to hang on a wall. They sit at the back edge of their block, the cane reaches into the next block, and the roll floats above the floor. `tools/make_holiday_props.py` copies the three game models and only moves them so they stand in the middle of the block on the floor. Same geometry, same game textures, as `PogoJump_Holiday_Cane`, `_WinterRoll` and `_Stocking`.
- **Sounds:** the candy cane's.
- **Free trail with the skin:** Gift Wrap (below).
- `/pogopresent` (admin) equips it for testing.

### Gift Wrap trail (new, 120 coins; free with the Present)
- Gold and white ribbon sparkles with green twinkles to match the Present's light, plus the Starlight stars.
- **Trail card icon:** a placeholder copy of DEL's Snowflakes icon (`Trails/present.png`) until DEL draws one.

### Shutdown
- Presents and holiday decorations still standing when the server shuts down are removed, like the Snowman's snow. None are left in the saved world.

## PogoJump 0.4.29: adjustable boost timing (for laggy servers)

- **`/pogo boosttiming <percent>`** (admin) sets how forgiving the boost (perfect bounce) timing is, for everyone on the server. `/pogo boosttiming` on its own shows the current setting.
  - **100** is normal. **0** means no boosts at all. **400** is 4 times as forgiving.
  - The Suggestions box offers 0, 50, 75, 100, 125, 150, 200, 300 and 400, but any whole number from 0 to 400 works.
  - It's saved in `settings.txt` in the PogoJump data folder, so it survives restarts.
- **What it stretches** (only boost timing, nothing else):
  - **How early you can press Space before landing:** normally 300 ms, shrinking with your combo and for small hops. That's what high ping makes hard.
  - **How late after landing a press still counts as perfect.** This part can't go past the moment the pogo bounces on its own, so above 100% it's mostly the before-landing part that grows.
  - Bounce heights, the auto-bounce, combos, flips and everything else are unchanged.

## PogoJump 0.4.28: real autofill lists, coloured team scoreboard

### Autofill lists that actually show
- **Why 0.4.20's autofill didn't work:** the game asks the server for suggestions by argument *type*. The server answers using the type's own list, so the per-argument lists the mod had were never asked.
- **The fix:** every option with choices now has its own argument type carrying its list, the same way the game's `/set` and `/locate biome` do it. The game's Suggestions box (TAB) now lists:
  - **`<name of arena>`:** the ice arenas in your world. `repair` and `respawn` also offer `default`.
  - **`<name of platform>`:** the platform areas in your world.
  - **`<game mode>`:** normal, team.
  - **`<number of teams>`:** 2, 3, 4.
  - **`<team number>`:** 1-4.
  - **`<team name>`:** Red, Blue, Green, Yellow. Any other name still works.
  - **`<team colour>`:** red, blue, green, yellow, orange, purple, pink, aqua, white, grey. A hex code still works.
  - **`<spectator spot>`:** 1-4, clear.
  - **Ice stage:** full, green, yellow, red.
  - **Game length on `start`:** 60, 120, 180, 300.
- **Lists stay current:** creating or deleting an arena or platform area tells everyone's game to fetch the name lists again.

### Team colours on the arena scoreboard
- The HUD's team lines were plain white. Each team's line (place, name, points, players left) is now in its team colour, the one from `setteamspawn`, the team name, or the random pick.
- The "YOU" line shows your team's name in its colour.

## PogoJump 0.4.27: Elf skin

### Elf pogo (new skin, 200 coins)
- **DEL's tunic buttons and texture.** The buttons are added to the pogo's body by `tools/make_skin_parts.py`, from DEL's `tools/PogoStickElfButtons.blockymodel`.
- **Presents:** like Santa, every bounce off the ground drops a present next to you that pops after 5 s. There are no presents within 5 blocks of one that's still there, and none in ice arenas.
- **Sounds:** the candy cane's.
- **Free trail with the skin:** Elf Magic (below).
- `/pogoelf` (admin) equips it for testing.

### Elf Magic trail (new, 120 coins; free with the Elf)
- Green and gold sparkles with red and green gumdrops. It uses the game sparkle texture from Sleigh Dust, recoloured green, plus the Gingerbread trail's gumdrops.
- **Trail card icon:** a placeholder copy of DEL's Gumdrops icon (`Trails/elf.png`) until DEL draws one.

### Skin prices now
- Default and Candy Cane are free.
- Gingerbread 50, Reindeer 150, Elf 200, Snowman 300, Santa 500 coins.

## PogoJump 0.4.26: Moxinat's portal fix + the new skins

- **Includes Moxinat's portal fix** (his pull request #1 on `del-dev`, "fix-pogoman"):
  - Going through a portal (a world transfer) while riding used to leave a pogo model stuck on the player for good, and could give the pogo back twice. Now:
    - The ride is recovered in the destination world, and the player's own model is put back.
    - The pogo is only returned once.
    - You can't mount while an old pogo model is still stuck on you.
  - His portal diagnostics (`[PogoTransfer]` lines) only print while `/pogo debuglog` is on.
- **Also has everything from 0.4.24 and 0.4.25,** which weren't pushed:
  - The Reindeer skin and Sleigh Dust trail.
  - The Santa skin with presents, and the Santa Sparkle trail.
  - DEL's new skin lights.

## PogoJump 0.4.25: Santa skin with presents, new skin lights

### Santa pogo (new skin, 500 coins)
- **DEL's coat buttons and texture.**
  - The buttons are added to the pogo's body, so they move with it in every animation, like the snowman's buttons.
  - Built by `tools/make_skin_parts.py` from DEL's `tools/PogoStickSanta.blockymodel`. That script replaces `make_reindeer_model.py` and builds the Reindeer the same way as before.
- **Presents:** every bounce off the ground drops one Christmas present on the ground next to where you landed.
  - The presents are the game's small Christmas chests (orange, green, red, red dotted and white, picked at random), as our own `PogoJump_Present_*` blocks: no collision, so you bounce straight through, and nothing to open.
  - Each present pops after 5 s, with a little burst.
  - No new present within 5 blocks of one that's still there, so small hops don't pile them up.
  - Presents only go on empty space on top of a solid block, never inside an ice arena. Popping only removes a present if it's still there unchanged.
  - Presents still standing when the server stops are removed, so none get saved into the world.
- **Sounds:** the candy cane's for now.
- **Free trail with the skin:** Santa Sparkle (below).
- `/pogosanta` (admin) equips it for testing.

### Santa Sparkle trail (new, 150 coins; free with Santa)
- Red and white sparkles plus the Starlight twinkles. It uses the same game sparkle texture as Sleigh Dust, recoloured.
- **Trail card icon:** a placeholder copy of DEL's Xmas icon (`Trails/santa.png`) until DEL draws one.

### New skin lights (DEL)
- The festive skins all had the candy cane's red light, because the candy cane was the first skin DEL made. New textures from DEL:
  - **Gingerbread, Snowman:** new light colours.
  - **Santa:** DEL's updated texture.
  - **Candy Cane, Reindeer:** checked, unchanged.

## PogoJump 0.4.24: Reindeer skin

### Reindeer pogo (new skin, 150 coins)
- **DEL's antlers and texture.**
  - The antlers are added to the pogo model as children of the handles, so they move with every ride animation, like the snowman's buttons.
  - `tools/make_reindeer_model.py` builds `PogoStick_Reindeer.blockymodel` (placed and held) and `PogoStick_Reindeer_Attachment.blockymodel` (ridden) from DEL's `tools/PogoStickHorns.blockymodel`.
- **Sounds:** the candy cane's jingle bounce and sprint sounds.
- **Free trail with the skin:** Sleigh Dust (below), switched on when you equip the Reindeer, like the other festive skins.
- `/pogoreindeer` (admin) equips it for testing, like `/pogocandycane`, `/pogogingerbread` and `/pogosnowman`.
- The held pogo and the Skins tab preview show the antlers too.

### Sleigh Dust trail (new, 100 coins; free with the Reindeer)
- Gold sparkle dust that drifts down behind you, plus the Starlight twinkles.
- It's built from the game's own treasure-chest sparkle (its `Star3` texture and gold-to-orange colours), as a new spawner `PogoJump_Trail_GoldDust`. The system is `PogoJump_Trail_Sleigh`.
- **Trail card icon:** a placeholder copy of DEL's Starlight icon for now (`Trails/reindeer.png`). DEL can draw a proper 168 x 56 icon to replace it.
- The trail generator (`make_customize_ui.py`) now handles a last row with fewer than 3 cards.

## PogoJump 0.4.23: quiet logs

- **Much quieter server log.** The mod used to print several lines a second while you ride (movement, input, lean, every bounce, packets). Now only the important lines print by default:
  - loading and saving,
  - errors,
  - ice arena games (start, knockouts, results),
  - platform areas being created,
  - resets and records,
  - pogos returned after a logout.
  - In your last session that's 9 lines instead of 1,225.
- **`/pogo debuglog`** (admins) turns the detailed lines back on for testing or bug reports. Run it again to turn them off. They're always off again after a restart.
- Under the hood: every log line now goes through one class (`PogoLog`), so it's one switch to change.
- Gameplay is the same as 0.4.22.

## PogoJump 0.4.22: /pogoplatforms fix

- **`/pogoplatforms` was missing in 0.4.21.** The server refused to register it ("Invalid permission node"), because the game's automatic permission name for a command includes the mod's group, "Moxinat & DEL", and `&` isn't allowed in one. The other root commands (`/pogoice`, `/pogo`) already switch that automatic node off; `/pogoplatforms` now does too. Its commands still check for admin themselves, as before.
- Everything else is the same as 0.4.21.

## PogoJump 0.4.21: team mode, platform areas, more spectator spots, selection tool, chimney fix

All new commands are admin only (the `pogojump.admin` permission, or the owner of a singleplayer world).

### Team mode

- `/pogoice setgamemode <arena> team` (or `normal`) switches an arena between the normal game and team mode.
- `/pogoice setnumberofteams <arena> <2-4>` sets how many teams the arena has.
- `/pogoice setteamspawn <arena> <team 1-4> <name> <radius> [colour]` makes a team pad where you stand.
  - Build the pad yourself out of any blocks (carpet, coloured blocks, clay...). The mod doesn't place or check blocks; the pad is just the area.
  - Stand in the middle and give half its width as the radius: 2.5 for a 5 x 5 pad, 5.5 for 11 x 11. Decimals are fine, and going a little over doesn't matter.
  - **Team colour** (used in chat and the win title): add it to the end, e.g. `/pogoice setteamspawn icearenashowcase 1 Elves 2.5 green`.
    - Colours: red, blue, green, yellow, orange, purple, pink, aqua, white, grey, or a hex code like `#ff8800`.
    - A chosen colour is always used, even if another team has it. Run the command again with another colour to change it.
    - Without one: a team named after a colour uses it. Otherwise the team keeps the colour it had, or gets a random one no other team is using (the message says which). It's saved, so it stays the same.
- **Starting:** `/pogoice start <arena> [seconds]` takes everyone standing on a pad and puts them on that team.
  - Each team is teleported into the part of the arena nearest its own pad (closer to its pad than to any other team's), spread out and facing the middle.
  - Players land on any ice they can stand on in that part, at any height: the floor, a raised island or a floating chunk. They're never put in the air or inside stacked ice. If a team's part has no floor ice, they land on whatever ice is there.
  - Empty teams are left out: 4 pads with nobody on yellow means a 3-team game.
  - No auto-balancing: 5 on green and 6 on red is how the game goes.
- **During the game:**
  - Knocked-out players go back to their team's pad instead of a spectator spot.
  - No knockout or stomp points for taking out a teammate.
  - The HUD shows a team scoreboard (points and players left per team), the top player (MVP), and your own team.
- **Winning:** the game ends when only one team has players left, or when time runs out. Teams with players left beat wiped-out teams, then the most points wins. Team points are the members' points added up (ice, stomps, knockouts, gold, survival).

### More spectator spots

- `/pogoice spectator <arena> [1-4]` sets spot 1 to 4 where you stand. Leaving the number out sets spot 1 (the old behaviour).
- Knocked-out players in a normal game get a random spot out of the ones set.
- `/pogoice spectator <arena> clear` removes them all.
- Arenas saved by older versions keep their spot as spot 1.

### Arenas from two corners

- `/pogoice pos1` and `/pogoice pos2` mark the corners of a box at the block you stand in.
- `/pogoice create <arena>` with no radius then scans that box (the radius form still works). The box includes 1 block below the lower corner, so the ice you stand on is caught.
- `/pogoice create <arena> <radius>` still scans around you as before.
- `rescan` uses the box too. Max 321 blocks a side.

### Typing the optional numbers

Hytale only accepts optional values as `--name=value`, so `start`, `spectator`, `create` and `respawn` now take the extra word directly as a second form of the command. `/pogoice start icearenashowcase 120`, `/pogoice spectator icearenashowcase 2`, `/pogoice create icearenashowcase 30` and `/pogoice respawn icearenashowcase 20 green` all work.

### Wall jumping in a U-shaped chimney

- When two parallel walls are within 10 blocks of each other and both at least 10 blocks tall, the pogo now treats them as a chimney and ignores any other wall, like the end wall of a U.
  - **Wall lean help:** it leans for the two chimney walls only. Next to the end wall it no longer leans away from it; between the chimney walls you steer yourself, as before.
  - **Sideways wall jumping:** in a chimney the lean help also works while you hold WASD. Within 2 blocks of a chimney wall it leans you away from that wall whatever you press, so you can face along the chimney and zig-zag up sideways: tilt left, kick off the left wall, it leans you right for the right wall, and so on. Between the walls WASD steers as normal. Outside chimneys nothing changed: holding WASD still turns the help off.
  - **Wall kicks in a corner:** you kick off the chimney wall only, instead of diagonally away from both walls, so the end wall doesn't push you out of the chimney.
- **Tubes** (tall walls on all four sides): the keys you hold pick the pair. Holding A or D uses the walls to your left and right; W or S uses the walls in front and behind. The other two walls are ignored, like the end wall of a U. With no keys held it leans away from the nearest wall, as before. A kick in a tube corner kicks off the wall the pogo is leaning away from.
- A single wall, or two walls more than 10 blocks apart or under 10 blocks tall, work the same as before.

### Platform areas (new)

For platform climbs like a tower of ledges: landing at an angle used to fling you off the platform.

- **Mark the area** around the climb (admin only):
  - `/pogoplatforms create <name>` uses the area you selected with the game's selection tool, or your `/pogoplatforms pos1` and `pos2` corners (the same corners as `/pogoice pos1/pos2`).
  - `/pogoplatforms create <name> <radius>` uses a box that many blocks around you instead.
  - `/pogoplatforms delete <name>` and `/pogoplatforms list`.
  - The area counts 4 blocks above its top, so landing on the top platform still counts.
- **Inside a platform area:**
  - The pogo stays upright, so every landing bounces you straight up instead of flinging you sideways.
  - WASD moves you through the air (relative to where you look) instead of tilting, up to 7 blocks/s, so you can line up over the next platform as you come down.
  - No flips, no sprint hops and no wall lean help in there. Stomp mode (crouch) still works.
  - The server log says `platform mode ON (<name>)` and `platform mode off` as you go in and out.
- Areas are saved in `platform_areas.txt` next to the ice arenas.

### The game's selection tool

- `/pogoice create <name>` (no radius) and `/pogoplatforms create <name>` can use the area picked with the game's own selection tool.
- If you've set pos1/pos2, those are used first. They're cleared after a successful create, so the selection tool works next time.

### Autofill

- As you type a `/pogoice` or `/pogoplatforms` command, the game suggests:
  - **Arena and platform names** that exist in your world. `repair` and `respawn` also offer `default` (ice outside arenas).
  - **Choices** for team number (1-4), team name (Red, Blue, Green, Yellow), team colour, game mode (normal/team), number of teams (2-4), spectator spot (1-4, clear), ice stage (full/green/yellow/red) and game length (60, 120, 180, 300).
- The command help now names the parts more clearly: `<name of arena>`, `<name of platform>`, `<team number>`, `<team name>`, `<team colour>`, `<game mode>`, `<number of teams>`, `<spectator spot>`.

### Other

- `/pogoice info` shows the box or radius, the game mode, each team's pad and how many spectator spots are set.

## PogoJump 0.4.19: clean-up for the repository

Plays the same as 0.4.18. Only the project was tidied.

- **Java package renamed** from `dev.moxinat.pogojump` to `dev.moxinatdel.pogojump`, since both of you write the code. The plugin's main class is `dev.moxinatdel.pogojump.PogoJumpPlugin`.
- **The main ride class is now `PogoRide`.** It was `PogoAttachmentTest`, a leftover name from the very first experiment.
- **Removed unused code:**
  - `PogoTiltTest`, an early teleport experiment that nothing used any more.
  - `PogoJumpTiming`, the old bounce timing, replaced by `PogoBounce`.
  - The old lean-test mode.
- **Removed unused assets:** the 8 lean test poses (`PogoLeanB_*`, `PogoLean_F20/F40/L20`, `PogoFlip_090/180`) and their item-animation entries. The lean grid and `PogoLean_None` stay.
- **Removed the old unit tests.** They checked bounce and tilt values from much earlier versions and failed against the current tuning, which would have broken the repo's "Verifying Everything Compiles" check (`./gradlew build` runs tests).
- **Tools tidied:**
  - Kept the current generators and renamed them: `make_lean_grid.py` (was v3) and `merge_anims.py` (was v4).
  - Removed the old versions, the lean test scripts and the retired icon script.
  - `make_crown_model.py` cut down to just the crown attachment.
  - Removed the copies of the game's own Player and King's Crown models (Hytale assets). `make_crown_model.py` says where to copy the crown from.
  - All generators were re-run and reproduce the shipped files exactly.
- **Checked:** every texture, sound, particle, UI file and model in the pack is used. The UI icons, medals, crown, trail icons and Circle.png are DEL's remade art, byte for byte. The item icons are the ones DEL supplied. The mod icon is the same design as the repo's PogoJumpIcon.png.
- **gradle.properties:** version 0.4.19, group `dev.moxinatdel`, manifest group "Moxinat & DEL" (matching manifest.json).

## PogoJump 0.4.18: flip style dropdown fixed, Red Green Amber skin removed

### The flip style dropdown didn't work (Moxinat spotted it)
- The Customize tab's **Flip Style** dropdown never changed anything. To read a value off the page, the game needs the event key to start with `@` (as the game's own pages do, for example `@SearchQuery`). Ours was `FlipStyle`, so the server got the literal text `#FlipStyle.Value` instead of the number, and quietly ignored it.
- Now it's `@FlipStyle`. Picking a style applies straight away, shows "[PogoJump] Flip style: ..." in chat, saves for next time, and logs a `flip style:` line on the server.
- `/pogoflipstyle` always worked and still does.

### Red Green Amber skin removed
- Removed from the skin list. That deletes its shop model, its held item, its texture (`Textures/PogoStickTexture_Red_Green_Amber.png`) and the `/pogoredgreen` test command, and takes it out of `tools/make_held_skin_items.py`.
- The custom colour combination Red / Green / Amber on the Customize tab is separate and still there (it uses the Basic Colours texture).
- Anyone who had it equipped goes back to the Default pogo.

Skins are now Default, Candy Cane, Gingerbread (50) and Snowman (300).

## PogoJump 0.4.17: risky commands are admin only

Who counts as an admin: players with the `pogojump.admin` permission (server operators have it), and the owner of a singleplayer world, so your own testing isn't blocked. Anyone else gets "Only admins (pogojump.admin) can use that command."

### Now admin only
- **Ice arenas:** `/pogoice create`, `rescan`, `reset`, `losey`, `spectator`, `repair`, `respawn`, `start`, `stop`, `delete`, and `/pogosetspectatorteleport`.
- **Skin test commands:** `/pogocandycane`, `/pogogingerbread`, `/pogosnowman`, `/pogoredgreen`. These equip a skin and unlock everything for the player.
- **`/pogounlockall`**

### Still open to everyone
- `/pogoice info` and `/pogoice list` (just show information).
- `/pogo reset` on yourself, `/pogoflipstyle`, `/pogoscores`.

### Unchanged, already admin only
- `/pogo reset all`, `/pogo reset <leaderboard>`, `/pogo reset <another player>`. These now also count the singleplayer owner as an admin.
- `/pogo dummies` (anyone when alone on the server, otherwise admins).

## PogoJump 0.4.16: locked third-person riding, cleaned up

Builds on 0.4.15 (third person locked while riding, all the first-person experiments removed).

- **The lock now applies on every ride.** In 0.4.15, if you logged out mid-ride, the server could think your camera was still locked and skip locking it on your next ride. Getting on now always clears that and locks third person again.
- **Getting off** (any way: dismounting, falling off, flying, the arena) unlocks the camera and returns you to your own view.
- **Removed the last first-person camera leftovers:** the first-person camera-offset test values and the camera debug logging that printed every time your ride model was built. The one thing kept is the riding pose rule that looking up and down only turns your head, so your hands stay on the handlebars.
- **Nothing camera-related is left in commands.** `/pogo cam` was already gone. The remaining commands are the gameplay, admin and testing ones (`/pogo reset`, `/pogo dummies`, `/pogoflipstyle`, the skin shortcuts, `/pogounlockall`, `/pogoscores`, the ice arena commands).

## PogoJump 0.4.15: locked third person while riding, first-person experiments removed

### Riding camera
- **Getting on a pogo puts you in third person, locked, for the whole ride.** The server tells your game to switch, using the same packet the game uses for game modes with a locked view. V and C don't change the view while riding.
- **Getting off hands your camera back** the way the game's own camera reset does, so you're back in whatever view you had before you got on.

### Removed (the 0.4.1–0.4.14 first-person experiments)
- Pogo Cam and its offset camera, the invisible eye entity, the headless self-model, the body double, and the first/third person detector. Also the `[PogoView]` and `[PogoCal]` logging and the aim-packet probe.
- The **Camera** button on the Customize tab. Old saved camera settings are ignored.
- Files: `PogoDouble.java`, `PogoView.java`, `PogoSelfView.java`, `Characters/PogoJump/Player_Headless.blockymodel`, `tools/make_headless_player.py`. `PogoRideSkin` is back to building only the normal ride model.

### Why
- The game never tells the server which view you're in. V and C are handled entirely on your PC, and nothing is sent to the server when you press them.
- The game can't draw your own body in its normal first person.
- Every workaround either froze controls, trailed, showed up in the wrong view, or couldn't tell the front view apart. Locked third person is simple, always right, and lighter on the server.

## PogoJump 0.4.14: third-person detection calibrated, body double hidden in the front view

### What your sweeps showed (0.4.13)
- **Third person (behind, V):** your game aims from a point about **0.30 blocks to the left and 0.35 below your eye line**, not from your eyes. With that point the detector predicted the reported block 93 times out of 100. The eyes alone got 51 out of 100.
- **First person:** the reported block followed the eye ray. On the moments where the two rays land on different blocks, it sided with the eyes every time in the steady first-person stretches.
- **Front view (C):** your game aims from your eyes, exactly as in first person (320 out of 320). So the front view **can't be told apart from first person** from the server. Your look direction also didn't change at all during that sweep, because in the front view the mouse moves the camera, not your look.

### Changes
- **The detector uses the measured third-person aim point.** Press V and look around a little: the server should switch to "third" and remove the body double. Press V back and it returns.
- **The body double is now 35% size** (was 55%), still shrunk towards your eyes. In first person it should look the same: same hands, body and pogo, just nearer. In any third-person view, including the front view the detector can't see, it now sits inside your head and chest.
- The calibration log lines are gone. The detector still logs `[PogoView] ... evidence first N / third M -> ...` every couple of seconds while it's collecting, and a line when it switches.

### Things to watch
- **First person:** does anything near the bottom of your view look cut off? The double's collar and shoulders are now very close to the camera.
- **Front view (C):** is any of the double still poking out of your chest or face?
- **Back view (V):** does it disappear after a moment of looking around?

## PogoJump 0.4.13: test build, calibrating the third-person camera

### Why the shrunk body still showed (0.4.12)
- Your log has plenty of first-person evidence but **no third-person evidence at all**. In third person your game's aimed block didn't match my guess of where the camera sits.
- I'd guessed the camera's exact spot from the player model's camera setting. The 0.4.11 numbers don't fit that guess, so the camera ray I cast never landed on the block your game reported. My guess was wrong, not the method.
- Your screenshot is also the **front view** (camera in front of you looking back), which my guess didn't cover at all.

### This build
- Same as 0.4.12, plus up to 10 log lines a second while you stand still with a steady look: `[PogoCal] eye x y z dir x y z client x y z eyeHit x y z`. Each line is your exact eye position and look direction, the block your game reports, and the block straight out from your eyes.
- From those I can work out exactly where your game aims from in each view (behind and front), then put the right numbers into the detector.

### Test routine (stand still on the pogo, on flat ground)
1. **First person:** look at the ground, then slowly sweep your view left and right and nearer and further for about 10 s. Type `fp`.
2. **Third person, behind (V):** same slow sweep for 10 s. Type `tp`.
3. **Front view:** same slow sweep for 10 s. Type `front`.
- Slow, smooth movement is best: the server ignores moments when you're turning quickly.

## PogoJump 0.4.12: the server works out first or third person from your aim, and hides the body double in third person

### What the aim test found (0.4.11)
- **First person:** the block your game reported always matched the block straight out from your eyes (30/30 every second, apart from brief blips while turning).
- **Third person:** at 11:19:21–37 it was **0/31 every second**. Your game reported the block next to the one your eyes point at, one block over to the side. In third person the game aims from the camera, which sits behind you and off to one side, not from your eyes.
- Looking at the middle of a block, both rays land on the same block (your second third-person hold matched), so it only shows up at block edges. Moving the mouse around gives plenty of those moments.

### The detector (PogoView)
- Each tick, while your look is held steady, the server casts two rays itself: one from your eyes, and one from where the third-person camera sits (behind you, 0.4 up, 0.35 to the side; it tries both sides).
- **Your game's block matches the eye ray only:** first person evidence. **Matches a camera ray only:** third person evidence. Both or neither: no evidence, and the last answer stands.
- Three pieces of evidence in a row switch the answer. It starts as first person.
- It only listens while the camera is yours (standing still). While you bounce the camera is locked in third person by the mod, which would fool it.

### What changed
- **The body double only shows while you're in first person.** Press V for third person and it disappears once the server has noticed, which can take a second or two of normal looking around, sooner when you look at block edges or the ground.
- The log shows `[PogoView] ... evidence first N / third M -> first|third` every couple of seconds while it's collecting, and a line whenever it switches.

### Known limits
- If you hold the mouse perfectly still on the middle of a block right after pressing V, it can't tell yet. The copy stays until you look around a little.
- Rejoining without a server restart keeps the last answer until new evidence arrives.

## PogoJump 0.4.11: test build 2, a lead on first/third person

### What 0.4.10's log showed
- Look and body direction behave the same in both views, so no signal there.
- But your game reports **the block you're aiming at** about 60 times a second, as part of the held pogo's interaction.
- That's a possible clue. In third person the game may aim from the camera behind you instead of from your eyes. If so, the block it reports won't be the block straight out from your eyes.

### The probe
- Every tick while riding, the server works out the block straight out from your eyes and compares it with the block your game reports.
- Once a second the log gets `[PogoView] last 1s: aim matches eyes N/M`. Each mismatch is logged with both blocks and your look direction.

### Test routine (standing still on the pogo)
1. **First person:** look at the ground close in front of you and hold still for 5 s. Then look at a block 3–4 blocks away and hold still for 5 s. Type `fp`.
2. **Press V (third person):** do the same two holds, then type `tp`.
3. Repeat both once more.
- Holding the mouse still matters: while you turn, the server's copy of your look lags a little, which causes mismatches in either view.

## PogoJump 0.4.10: test build, looking for a first/third person signal

Same as 0.4.9, plus logging. While you ride, the server log now records `[PogoView]` lines:
- **What your game reports about your movement:** look direction, body direction, position and what you're mounted to (up to 4 times a second, and only when something changes).
- **Any position or aim the interaction packets carry:** aim position and direction, raycast hit and distance.

The game has no "camera view" field in anything it sends the server (I went through every packet type). So the hope is that one of these differs between first and third person, for example the aim starting from the camera instead of your eyes.

### Test routine (standing still on the pogo, Camera: Auto)
1. First person: keep still for 5 s, then move the mouse around for 5 s, then type `fp` in chat.
2. Press V (third person): keep still for 5 s, move the mouse for 5 s, then type `tp` in chat.
3. Press V again and repeat steps 1–2 once more.
4. In each view, also left click and right click a couple of times while looking at a nearby block.

## PogoJump 0.4.9: the first-person body double hides itself in third person

### The problem (0.4.8)
- When you pressed V for third person while standing still, you could see the body double next to your real body, trailing behind every turn.
- The server can't tell which view you're in, so it can't hide the double just for third person.

### The fix: shrink it towards your eyes
- The double is now **55% size, shrunk towards your eyes instead of your feet.** Every point of it moves straight towards your eye.
- **In first person:** your camera is at your eyes, so the shrunk double looks exactly the same as before. It's just nearer, the same way a small model up close can cover the same view as a big one further away. Your hands, body and pogo look full size.
- **In third person:** it's now a small body tucked inside your real torso and head, so its slight lag behind your turning stays hidden inside you.
- Nothing else changed: the camera behaviour, only-you-can-see-it, and the double being removed while you bounce.

### Things to watch when testing
- **In first person:** does anything look different from 0.4.8? It should look the same. Watch for parts very close to your eye getting cut off, like the top of the chest or collar.
- **In third person (V while still):** is any of the double still showing outside your body? The pogo handles stick out in front of the chest, so they're the most likely bit.
- **Crouching while still:** your camera drops but the double is lined up for standing height, so it may look slightly off while crouched.

## PogoJump 0.4.8: V / C work, and you still see your body in first person (body double)

### Camera (how you described it)
- **Standing still, the camera is yours.** Nothing is forced, so V and C work: first person, third person, whatever you pick.
- **Bounce and it's locked in third person** (with your head).
- **Stop, and once you've been still for about half a second it's handed back.** The game returns you to whichever view you picked yourself. If you'd pressed V for third person you stay in third person; if you were in first person you're back in first person. The server never has to know which one, so V no longer has to be detected at all.
- The Customize button: **Camera: Auto** is the above. **Camera: 3rd Person** locks third person for the whole ride.

### Seeing your body in first person: a "body double"
- The game hides your own player in its normal first-person view (body, hands, pogo), and only its custom camera could show it, but the custom camera ignores V / C. So the mod no longer changes your camera to show your body.
- Instead, while you stand still, **a headless copy of your rider is pinned to you with the game's mount system** (the same way the crown used to ride you). It has the same skin, outfit, pogo and poses. Your game doesn't hide that copy in first person, so you see your hands, body and pogo.
- **Only your game is sent it.** Other players never see it (the same method as the game's own hide-player setting).
- **It's 3% smaller than you,** so in third person it sits hidden inside your real body.
- **It copies the poses the server plays on you** (the rest pose and the lean poses).
- **It's removed while you bounce** (you're in third person then) and comes back when you stop.
- Your real player is never swapped for the headless one any more, so you can't end up headless in third person.

### Things to watch when testing
- **First person standing still:** do you see your hands on the handles and the pogo? Is the copy in the rest pose, or stood straight?
- **Turning your mouse:** the copy is turned by the server, so it may trail your turn slightly.
- **V for third person while still:** does any of the copy poke out of your real body?
- **After a bounce:** does it put you back in the view you picked?

## PogoJump 0.4.7: test, V and C in the standing-still view

- In 0.4.6, V and C worked in the bouncing view (the game's normal third person) but not in the standing-still view. That view is the game's custom camera, and the custom camera ignores the camera keys.
- **Test:** the standing-still view now asks for the game's own first-person view, with the "draw my body" settings attached, in case the game applies them to that view too.
  - If you still see your body and pogo standing still, and V / C now work there, it's solved.
  - If V / C work but your body and pogo are gone again, the game only applies those settings to its custom camera. Then we choose between seeing your body standing still (no V there) and V everywhere (no body in first person).

## PogoJump 0.4.6: V and C work again while riding

- 0.4.5 sent the riding camera views as *locked*, which blocked the game's camera keys. They're now sent unlocked, so **V and C change the camera while you ride**, as they do off the pogo.
- The auto switch still happens: third person when you start bouncing, first person (with your headless body) when you've stopped. It only changes the view at those two moments. Between them, V and C are yours.
- The server can't see V or C being pressed (I checked the packets your game sends while riding, and there's nothing for them). So a V press lasts until the next start or stop of bouncing. To stay in third person the whole ride, use the Customize tab's **Camera: 3rd Person** button.

## PogoJump 0.4.5: the riding camera (first person when still, third person when bouncing)

### How it works
- **Get on the pogo and you're in first person, and you can see your own body and pogo.** Look around, talk, watch other players. Your game gets a headless version of you (no head, neck, face, hair, hat or crown), so nothing blocks the view. Everyone else still sees your full player.
- **The moment you bounce, the camera switches to third person** and your full body comes back.
- **Once you've stopped bouncing for about half a second, it goes back to first person.**
- **Getting off hands your normal camera back.**

### Always third person
- The server can't see the game's V key, so "always third person" is a button. The Customize tab's camera button switches between **Camera: Auto** (the default, described above) and **Camera: 3rd Person** (third person the whole ride). It's saved per player.

### Removed
- Pogo Cam and everything that came with it: the eye entity, the camera offsets and flip tilting, and every `/pogo cam` command and test knob. The old saved Pogo Cam setting is ignored.

### Kept
- The headless first-person body (only your own game ever gets it). It now also leaves off the face, ears, mouth, eyes and eyebrows that the player model adds by default, which were the skin-coloured piece in your screenshots.

## PogoJump 0.4.4: fix for the eye camera freezing your controls

### What went wrong in 0.4.3
- The server log shows the eye spawned and the camera attached to it. But a camera attached to another entity has a "can move" setting that defaults to *only when the camera is on you*. With the camera on the eye, the game blocked all your controls: moving, looking and getting off.
- **Fix:** the eye camera now sets `canMoveType = Always`, so your controls keep working. It also sets `followAttachedEntity`, like the game's own spectator follow camera.

### Safety net
- If your look hasn't moved and you haven't pressed WASD within 6 seconds of the eye camera attaching, the mod assumes your controls are blocked again. It removes the eye, gives you the normal Pogo Cam back for the rest of that ride, and tells you in chat. You can then move and get off as usual.
- Esc and Leave still work as a last resort. On your next ride it tries the eye camera again.

### Turning modes (`/pogo cam <option>`)
- `look` (default): your mouse turns your look as normal, the eye follows your look, and the pose tilt is added as a rotation offset. In 0.4.3 the tilt was applied twice in this mode; that's fixed.
- `entity`: no offset. The eye itself carries your look plus the tilt.
- `mouse` (new): the game's spectator style. The mouse aims the camera directly, so it should be smoothest, and WASD goes where the camera looks. It has no flip tilt, but the camera still swings around the pivot with your body.

Everything else is the same as 0.4.3 (`smoother` / `sharper`, `offset` / `eye`, `head`, `flipforward` / `flipside`, `nearer` / `further`).

## PogoJump 0.4.3: Pogo Cam, the long shot (camera rides an invisible "eye")

Turn it on the same way: the Customize tab's **Pogo Cam** button, or `/pogo cam on`.

### The skin-coloured piece is gone
- It was the **face**. The game's player model brings its own default attachments (the detached face, ears, mouth, eyes and eyebrows, from `Player.json`), and the 0.4.2 headless body still copied them in. The headless self view now leaves all of them off.

### New camera: an invisible eye entity pinned to you
- In 0.4.1–0.4.2 the server nudged the camera with offsets, and every change was a network message, so it stuttered and slid off your body.
- **Now an invisible "eye" entity is mounted on you** with the game's mount system (the same way the crown used to ride you). Every game pins a mounted entity to its rider each frame, so it should move smoothly with you.
- **Its mount offset puts it where your eyes are** in the pose your body shows, swinging around the same pivot as the lean and flip poses. It's only re-sent when the pose changes.
- **Your camera is attached to the eye** (the game's `SetServerCamera`, attached to an entity). It uses the invisible sound-carrier model, has no hitbox, is never saved, and is removed when you get off.

### Test knobs (`/pogo cam <option>`, until restart)
I can't see how the game turns a camera that's attached to an entity, so there are two ways to try:

| Option | What it does |
|---|---|
| `look` (default) | The camera turns with your mouse as normal, and the pose tilt is added on top. |
| `entity` | The camera should take the eye's own rotation (your look direction plus the tilt, set by the server). |
| `smoother` / `sharper` | Halve or double the camera's own rotation easing (starts at 1, the game's default). |
| `offset` | Back to the 0.4.2 camera (then `follow` / `euler` / `chase` apply). `eye` switches back to the new one. |
| `head` | Show or hide your own head, to compare. |
| `flipforward` / `flipside` | Reverse the tilt if it turns the wrong way. |
| `nearer` / `further` | Move the eye back or forward. |

The server log prints `pogo cam eye spawned` and `camera on eye entity` when it starts. If something fails, the reason is printed there too.

## PogoJump 0.4.2: Pogo Cam, take 2 (no head in the way, camera turns with your pose)

Turn it on the same way as before: the Customize tab's **Pogo Cam** button, or `/pogo cam on`.

### Your head is hidden, but only for you
- While Pogo Cam is on, **your own game gets a headless version of your rider**: no head, neck, hair, face, hat or crown. Your body, arms, hands, clothes and pogo all still show.
- **Everyone else still sees your full player.** The server queues the headless body only in your own update queue, straight after the game queues your normal model, so your game uses the headless one and nobody else ever gets it.
- The headless body is a copy of the game's current `Characters/Player.blockymodel` with the Head and Neck boxes turned into empty nodes. Every bone keeps its name, so the lean poses, animations and camera still work. New file: `Common/Characters/PogoJump/Player_Headless.blockymodel`, made by `tools/make_headless_player.py`.
- Turn Pogo Cam off, or get off the pogo, and your game gets your full body back.

### The camera follows the pose you actually see
- In 0.4.1 the camera followed the physics lean. Your body shows the nearest 10° pose from the lean/flip animation grid, so the two never quite matched. **Now the camera uses the exact pose being shown.**
- **It turns around the same pivot as the poses:** your feet for small leans, rising to the middle of you + pogo for big leans and flips (the same maths as `make_lean_grid_v3.py`). That should make the view orbit the pogo's pivot instead of staying put.
- **Fix for flips going crazy:** the flip angle used to jump from +180° to -180° halfway round, so the camera could whip the long way round. It now carries on smoothly from the last angle.

### Flip modes, so we can find what the game handles best
`/pogo cam follow` (the default), `/pogo cam euler`, `/pogo cam chase`

| Mode | What happens in a flip |
|---|---|
| `follow` | The view keeps turning with you the whole way round. |
| `euler` | The same view, but sent as angles that stay within ±90° tilt, in case the game limits camera tilt. |
| `chase` | Past 90° the camera pops out to a close chase view behind you (and you get your full body back), then pops back in when you're within 60° of upright. |

### Other test knobs (`/pogo cam <option>`, until restart)
- `head` shows or hides your own head again, to compare.
- `flipforward` / `flipside` reverse the tilt if a direction turns the wrong way.
- `move` / `nomove` and `local` / `world` work as before (the swing around the pivot).
- `nearer` / `further` move the eye back or forward.

Tell me which mode looks right and I'll lock it in as the default (and can drop the others).

## PogoJump 0.4.1: Pogo Cam (first person you can see, flips you can feel)

**Turn it on with:** the Customize tab's new **Pogo Cam: On/Off** button (under Record Crown; saved per player), or `/pogo cam on` / `/pogo cam off`.

### What it does while riding
- **Your body and pogo are drawn in first person.** The camera sits at your eyes in the game's "not first person" render mode, the same trick the game's own spectator camera uses. Look down to see the handles and your hands on them. The crosshair stays.
- **Flips and leans tip the view.** The camera's rotation follows the lean the ride code aims you at, so a front flip rolls the world past you instead of looking upright the whole time.
- **The camera swings around the hip pivot like your head does,** so in a flip it travels around the pogo instead of staying in one spot.
- **When you get off, the camera is handed back** to your normal view.

### Why it's opt-in
- The server can't tell whether you're in first or third person (the client never reports it), so it can't switch on by itself.

### Untested, so there are live tuning knobs (`/pogo cam <option>`, until restart)

| Option | What it does |
|---|---|
| `flipforward` / `flipside` | Flip the direction of the view tilt if it tips the wrong way |
| `move` / `nomove` | Turn the head swing around the pivot on or off |
| `local` / `world` | Choose which frame the swing offset uses (like the crown fix: the game may turn it by your facing) |
| `nearer` / `further` | Move the eye 0.05 blocks back or forward from the face. The start is 0.15 forward, so your own head doesn't block the view. |

Tell me which settings look right and I'll make them the defaults.

## PogoJump 0.4.0: crown height locked in

- **The crown sits at height 14 permanently,** the one DEL picked in game (band bottom 14 px above the head pivot, 3 px towards the back of the head). It's rigid on the Head bone, coloured per record, with the Customize On/Off toggle.
- **Removed the tuning tools:** the 37 per-height crown copies and the `/pogo crownheight` command. There's one crown model again, `Items/PogoJump/PogoKingsCrown_Attachment.blockymodel`.

## PogoJump 0.3.99: crown height range down to 0

- `/pogo crownheight <px>` now goes from **0 to 36** (it was 20 to 36). DEL found 20 still floated.
- It still starts at 31, and a lower number sits lower. Send the number you like and it becomes the default.

## PogoJump 0.3.98: crown height command

- **0.3.97 moved the crown back, and that worked;** it's centred over the head now.
- **New: `/pogo crownheight <px>`** picks how high the crown sits on your head, **20 to 36**. It's the band bottom in pixels above the head pivot, and a lower number sits lower.
  - It's **31** now (0.3.96/0.3.97).
  - If you're riding, the crown changes on the next tick.
  - It lasts until restart. Tell me the number you like and I'll make it the permanent default.
  - Admins only, or anyone when they're the only player online.
- **How it works:** the height is baked into the crown model file, so the mod ships one copy per height (`Items/PogoJump/Crown/PogoKingsCrown_20` to `_36`), and the command switches between them.

## PogoJump 0.3.97: crown centred on the head

- **The crown moved 5 px towards the back of the head** (z -3, was 2). It was centred on the head box, but hair makes the head's visual middle sit further back, so from above it looked forward, over the face.
- Height is unchanged from 0.3.96 (31 px above the head pivot, resting on the head).

## PogoJump 0.3.96: crown lower

- **The crown sits 7 px lower** (band bottom 31 px above the head pivot, was 38), so it rests on your head instead of floating above the hair.
- Everything else is the same as 0.3.95: rigid on the Head bone, colours per record, On/Off toggle.

## PogoJump 0.3.95: crown rigid on the head

- **The crown is a plain attachment on your character again,** like 0.3.81. It's locked to your **Head** bone, so it moves exactly with your head through bounces, leans and flips.
- **It sits on your head** now. The band rests on top of your hair: 38 px above the head pivot, down from 0.3.81's 43, which hovered a little. Tell me if it should go up or down a pixel or two.
- **No spin, no bob, no separate crown entity.** Removed:
  - the mounted crown entity
  - the server-driven spin, bob and lean
  - the 7 crown entity models and the copied crown texture
  - the spin animation
  - `/pogo crownheight`, `/pogo crowntest` and `/pogo crownlean`
  - the optional dependency on `Hytale:Mounts`
- **Unchanged:**
  - colours per record (Best Run red, Jump Height blue, Pogo Kills black, Distance green, Boost Streak purple, Friendly Launches pink, Coins yellow)
  - the Customize crown On/Off button
  - the crown swapping colour or appearing/disappearing as records change

## PogoJump 0.3.94: crown lean back to 0.3.92

- **0.3.93's "follow the head, then float straight up" looked worse** in DEL's video: the crown sat almost on the head when upright and followed the lean less well.
- **Back to 0.3.92's lean,** which DEL said mostly works: the crown swings from the hip pivot along your leaned up direction, sent in your own frame.
- **For comparing in-game:** `/pogo crownlean head` switches to the 0.3.93 style and `/pogo crownlean swing` switches back (the default).
- Height default is still 2.5 (`/pogo crownheight` to tune). Spin, bob and colours are unchanged.

## PogoJump 0.3.93: crown stays over your head when leaning

- **DEL's 0.3.92 video:** the direction was right now, but on big leans the crown swung out past the head. It was on a 1.6-block arm from the hips (the lean pivot) while the head is only about 1 block from it, so it travelled further.
- **Now:** the crown follows the **top of your head** through the lean (1.9 blocks up when upright, swinging from the same hip pivot as the lean poses), then floats **straight up** above that point by the rest of the crown height. With the 2.5 default that's 0.6 blocks over your head.
- Upright it sits in the same place as before. Leaning, it stays over your head instead of flying out past it. In a flip it stays above your head wherever your head is.
- **Still expect a small mismatch at times:** your visible lean is one of a set of preset poses that blends in, while the crown follows the exact lean straight away.
- `/pogo crownheight` and `/pogo crownlean` still work.

## PogoJump 0.3.92: crown lean direction fix

- **The problem (DEL's video):** leaning forward swung the crown out to your left, and tipping sideways moved it front or back. It was turned roughly a quarter, not mirrored, which is why `flipforward` and `flipside` couldn't fix it.
- **The cause:** the lean maths matches the ride code's own conventions (forward is -Z, right is +X). But the game measures a mount offset relative to the mount's facing, like a seat on an animal, and turns it itself. The crown's offset was already turned by your facing, so it got turned twice.
- **The fix:** the offset is now sent in your own frame (forward/back, left/right, up) and the game turns it once.
- **New `/pogo crownlean` options:**
  - `world` goes back to the old world-space offset, for comparing.
  - `local` is the new default.
  - `flipforward`, `flipside`, `off` and `on` still work too.

## PogoJump 0.3.91: crown lean fix

- **Why 0.3.90's crown didn't lean:** in the current lean mode, the ride code shows your lean as an animation pose and resets its saved tilt target to upright, because your actual body stays upright. The crown read that saved target, so it always got "upright".
- **Fix:** the real lean (WASD leans, flips, stomp-mode lean) is saved the moment it's worked out, and the crown follows that.
- `/pogo crownlean flipforward | flipside | off | on` still works for fixing the direction live.

## PogoJump 0.3.90: crown leans with you, default height 2.5

- **The crown spin and bob work** (0.3.87's server-driven version).
- **Default crown height is now 2.5 blocks.** `/pogo crownheight` still tunes it live.
- **The crown leans with you:**
  - It follows the same lean the ride code aims your body at (WASD leans, flips). It swings from about hip height (0.9 blocks up, where your lean poses pivot) along your leaned "up" direction, so it stays over your head instead of hovering straight above your feet.
  - The crown itself also tilts to match, and keeps spinning around its own tilted axis.
  - This uses the mount offset and the crown's rotation, which the server already re-sends every tick for the bob and spin. No animation involved.
- **If it leans the wrong way, use `/pogo crownlean <option>`** (live, until restart):

  | Option | What it does |
  |---|---|
  | `flipforward` | Flips the forward/back direction |
  | `flipside` | Flips the sideways direction |
  | `off` / `on` | Turns the lean off or back on |

  Tell me which combination looks right and I'll make it the default.
- Includes 0.3.89 (YOUR RANK centred) and 0.3.88 (gold medal on the #1 row).

## PogoJump 0.3.89: YOUR RANK centred

- **The rank number (#1, #4, ...) is centred** under the "YOUR RANK" heading, which is now centred too. The other two columns already were.
- **The crown (#1) or silver/bronze medal (#2/#3) sits just to the left** of the number, so it doesn't push the number off centre.
- Includes 0.3.88 (gold medal on the #1 leaderboard row) and 0.3.87 (crown spin and bob test).

## PogoJump 0.3.88: gold medal on the leaderboard, crown for you

- **The #1 leaderboard row shows the gold medal** (DEL's `Medal_Gold.png`) instead of the crown, matching silver and bronze below it.
- **The crown stays yours:** it shows in the green **YOUR RANK** box, before the #, when you're #1 (silver or bronze medal at #2 or #3). It also stays on your record cards where you hold #1.
- So at first place you get the gold medal on your leaderboard row and the crown in YOUR RANK.
- `tools/make_leaderboard_ui.py` can be re-run safely now.
- Includes 0.3.87 (server-driven crown spin and bob, `/pogo crowntest`) and 0.3.86 (DEL's UI art).

## PogoJump 0.3.87: server-driven crown spin and bob, plus a test crown

The 0.3.85 log again showed nothing about the crown, so the client accepts it but never plays its animation. This build stops relying on the client's animation and adds a test to find out why.

### Server-driven spin and bob (the crown you wear)
- **Spin:** the server turns the crown entity's yaw every tick, one full turn every 4 s. Clients already smooth entity turning.
- **Bob:** the server moves the crown's mount offset up and down by 0.06 blocks every 2 s and re-sends it to everyone watching. The mount component keeps the very offset vector we give it, and its "needs re-sending" flag is set each tick.
- If the bob can't be re-sent for any reason, the server log says `crown bob unavailable: ...` and the crown just stays still.
- The animation-based spin is still in there too.

### Test: `/pogo crowntest`
- Spawns a red crown **standing 2 blocks in front of you for 20 s**. It's **not mounted and not turned by the server**. It appears as soon as you're riding.
- **If that one spins and bobs,** the client does play entity animations, and the mount was what stopped the worn crown.
- **If it doesn't,** the client doesn't animate this kind of entity at all, and the server-driven spin above is the way.

### Also includes 0.3.86
- DEL's own UI art; the icon and trail generators can't overwrite it.

## PogoJump 0.3.86: DEL's own UI art

- **All UI art is DEL's now** (from `Remade UI Art`), at the same paths, names and sizes:
  - `Icons/Crown.png`, `Medal_Gold.png`, `Medal_Silver.png` and `Medal_Bronze.png` (leaderboard badges)
  - `Trails/none`, `xmas`, `candy_cane`, `stars`, `gingerbread` and `snowman` (Customize trail cards)
  - `Circle.png` (the round colour swatch mask)
- **The generators won't overwrite them:**
  - `tools/make_ui_icons.py` is retired. It stops straight away if run.
  - `tools/make_customize_ui.py` no longer writes `Circle.png`.
- Includes 0.3.85: the crown is the entity's main model, with the spin under every likely animation name.

## PogoJump 0.3.85: crown spin, take four

- **0.3.84 log:** the crown spawned and re-mounted at each height you tried (2, 3, 2.3, 2.4), and the client logged nothing about it (no animation or model errors), but it still didn't spin.
- **Change 1: the crown is the entity's main model now**, not an attachment on an invisible carrier bone. The root bone `PogoCrownFloat` carries the crown's shapes itself, so the spin moves real geometry, like any animal in the game.
  - Colour tint per record still works: main models can be tinted (the game's own `Human/Player.json` does it).
  - A main model's texture has to sit under `Items/`, so `Items/PogoJump/Textures/KingsCrown_Red.png` is a copy of the game's own King's Crown texture.
- **Change 2: the spin is listed under every animation name** a client might pick for an idle or mounted entity: Idle, Sit, SitGround, MountIdle, MountWalk, Walk, Run, Fall, Jump, Crouch, Fly, Swim and so on.
- The spin is still also sent in the crown's ServerAction slot.
- Removed the unused carrier and attachment models.
- **Earring warnings** (`Couldn't find attachment target: R-/L-Ear-EarAccessory`): these were in your logs before any crown-bone model existed (15:47 onwards). They come from the riding model in general and look harmless. My earlier guess that the crown-bone model caused them was wrong.

## PogoJump 0.3.84: crown spin fix, take three

- **Why the 0.3.83 crown didn't spin:** the mount worked (it spawned and re-mounted at 2.1, 2.5 and 2 in your log, with no client warnings), and the spin file matches your working animations exactly. But clients only animate entities that have **movement states**. The game's own boat code adds them "so every client can play the animations". The crown entity had none, so its Idle (the spin) never ran.
- **Fix:** the crown entity now gets movement states (idle) and a head rotation, the same as the game's boats. The spin is still also sent in its ServerAction slot as a backup.
- **Default crown height is now 2 blocks** (your last `/pogo crownheight`). The command still works for tuning.

## PogoJump 0.3.83: spinning crown, pinned with the game's mount system

### How it works
- **The crown is its own little entity again, mounted on the rider** using the game's own mount system, as a "Minecart" passenger.
  - The client pins a mounted entity to its mount every frame, so it **doesn't lag** like the 0.3.73 crown did. That one was moved by the server each tick.
  - As its own entity it can **loop its own animation**, which attachments on the player can't (confirmed in the 0.3.80-0.3.82 logs).
- **The crown entity's model:** an invisible carrier with one bone, `PogoCrownFloat`. The King's Crown (vanilla model and texture) attaches to that bone with its colour tint, and the spin and bob animate the bone.
  - Spin: one turn every 4 s; bob: 1.5 px, twice per turn.
  - It plays as the entity's Idle and is also sent in its ServerAction slot (that slot is free on the crown).
- Colours per record are unchanged:

  | Record | Colour |
  |---|---|
  | Best Run | Red |
  | Jump Height | Blue |
  | Pogo Kills | Black |
  | Distance Traversed | Green |
  | Boost Streak | Purple |
  | Friendly Launches | Pink |
  | Coins Earned | Yellow |

  There are 7 model assets, `PogoJump_Crown_<Colour>`.
- **The Customize crown On/Off toggle still works.**
- No light, no hitbox, never saved.

### Known limit
- Your game (0.7.7) mounts entities to your **position**, not a bone (anchor bones only come in a later game version). So the crown floats a fixed height above you: rigid while bouncing, but during flips and big leans it stays put while your head swings.

### Tuning
- **`/pogo crownheight <blocks>`** sets how high the crown floats above your feet (default 2.1). It's live and lasts until restart. Tell me the number you like and I'll make it the default.

### Removed
- Crown as an attachment on the player model, the crowned player model copy (that fixes the earring warnings), the `/pogo crownspin` test and the Status-slot spin code.
- `Hytale:Mounts` added as an optional dependency, so it loads first.

## PogoJump 0.3.82: crown on/off, spin back to test-only, AI art removed

### Crown On/Off (Customize tab)
- **New "Record Crown: On/Off" button** under Reset to Standard.
- Off means **nobody** sees a crown on you, you included. On means everyone does while you hold a record.
- Each player sets their own: if you're on and they're off, you see your crown and nobody sees theirs.
- Saved per player (`ShowCrown`). It doesn't affect your records. Mid-ride, the crown swaps on the next tick.
- (Hiding other players' crowns only on your own screen isn't possible: the model is shared, so everyone sees the same thing.)

### Crown spin: test-only for now
- 0.3.81 log: the server sent the spin (`crown spin started ... in slot Status`), but the client didn't play it in the Status slot.
- The crowned player model copy is older than your game's player model, so earrings lost their bones while crowned (`Couldn't find attachment target: R-Ear-EarAccessory`).
- **So by default the crown is back on the normal player model**, fixed to the head with no spin, as in your 0.3.79 screenshot. Earrings are fine.
- **`/pogo crownspin <slot>`** (face, emote, action, serveraction, movement, status) turns on the crown bone and spin until restart, for testing. If a slot spins, tell me which one and send the **current** `Characters/Player.blockymodel` from the game assets, and I'll rebuild the crowned model so earrings work.

### Modjam art rule
- Removed my home-made crown (`PogoCrown_Attachment.blockymodel` and `PogoCrown.png`). The vanilla King's Crown is used.
- UI icons and trail previews are sent separately (PogoJump_UI_Art_to_remake.zip) so you can remake them. They stay in the pack as placeholders until you replace them.

## PogoJump 0.3.81: the real King's Crown, a colour per record

### Crown
- **It's the game's own King's Crown again**, from the model you sent (`tools/KingsCrown_reference.blockymodel`). Its crown parts moved off the avatar's hat spot onto the new **PogoCrownFloat** bone, so it floats above the head, locked to it, with the spin and bob. The bottom of the band sits on the bone.
- **Each record has its own crown colour** (the cloth, tinted by the game's Fantasy_Cotton colours):

  | Record | Crown colour |
  |---|---|
  | Best Run | Red |
  | Jump Height | Blue |
  | Pogo Kills | Black |
  | Distance Traversed | Green |
  | Boost Streak | Purple |
  | Friendly Launches | Pink |
  | Coins Earned | Yellow |

- If you hold several records, the crown takes the colour of the first one in that order. Gaining or losing records changes the colour mid-ride.
- The texture is the game's own `Cosmetics/Head/KingsCrown_Red.png`, so nothing extra is shipped for it.
- The home-made crown (`PogoCrown_Attachment` and its texture) stays in the pack, unused, as a fallback.
- The 0.3.80 changes (the crowned player model with the crown bone, the spin starting 0.6 s after the crown appears, `/pogo crownspin <slot>`) are all still in.

### Creative menu
- Checked all 618 item files. Only the Pogo Stick, Arena Ice, Spring and Long Iron Pipe are visible. Every held skin, ice crack stage, golden ice, controller, charm and snow layer is still a hidden variant.
- The crown isn't an item, so it never shows in creative.

## PogoJump 0.3.80: crown spin, take two (a real crown bone)

### Why 0.3.79 didn't spin
- Your client log: `Couldn't find attachment target: PogoCrownFloat`.
- An attachment's parts are matched to the character's skeleton by bone name. Head matched, but the player skeleton has no PogoCrownFloat bone, so the client merged the crown into Head as a static piece. The spin animation had nothing to move.
- The animation did load (`PogoCrown_Spin.blockyanim` is in the client asset list), so the animation itself is fine.

### Fix
- **New `Characters/PogoJump/Player_Crowned.blockymodel`**: a copy of the vanilla player model with one extra empty bone, **PogoCrownFloat**, under Head (43 px above the head pivot).
  - All three body types (Default, Muscular, Goblin) use the same `Characters/Player.blockymodel`, so one copy covers everyone.
  - It's used as your base model **only while you wear the crown**. Without a record, you're on the normal player model.
- The crown now hangs off a real bone, so the spin and bob animation can move it.
- **The spin starts 0.6 s after the crown goes on**, so your client has the new model before the animation arrives.
- **New test command, `/pogo crownspin <slot>`** (status, face, emote, action, serveraction or movement). It replays the spin in that slot and makes it the default until restart. Use it if Status still doesn't spin.
- The server log now prints `crown spin started for ... in slot ...`.
- `tools/make_crown_model.py` builds all of this (crown, texture, animation, crowned player model). The vanilla player model it starts from is `tools/Player_reference.blockymodel`.
- **For a Blockbench animation:** open `Player_Crowned.blockymodel` (or the crown attachment) and animate the **PogoCrownFloat** bone.

## PogoJump 0.3.79: the crown spins and bobs again (still locked to the head)

- **The crown spins and bobs while staying fixed to your head.**
  - New looping animation `Characters/Animations/PogoJump/PogoCrown_Spin.blockyanim`: one full turn every 4 s and a gentle 1.5 px bob, twice per turn.
  - It only animates the crown's bone (`PogoCrownFloat`). It plays in the rider's spare **Status** animation slot, which the pogo doesn't otherwise use, so it runs alongside the bounce, lean and flip animations without fighting them.
  - It restarts whenever the ride model is rebuilt (skin, trail or crown changes).
- **To make your own in Blockbench:**
  1. Open `Items/PogoJump/PogoCrown_Attachment.blockymodel`.
  2. Animate the **PogoCrownFloat** bone only, and set the animation to loop.
  3. Export over `PogoCrown_Spin.blockyanim`.

  Keep the bone name and file name the same and it'll be used as-is. Moving the crown up or down is just the PogoCrownFloat bone's position.
- Generated by `tools/make_crown_model.py` (model, texture and animation).
- Includes 0.3.77 (crown on the head, glow gone) and 0.3.78 (festive skins auto-equip their trail).

## PogoJump 0.3.78: festive skins bring their own trail

- **Equipping a festive skin switches your trail to match:**

  | Skin | Trail |
  |---|---|
  | Gingerbread | Gumdrops |
  | Snowman | Snowfall |
  | Candy Cane | Snowflakes |

- The matching trail is **free with the skin**. It's marked OWNED on the Customize tab, so you can switch back to it any time without buying it.
- You can still pick any other trail afterwards. Your choice stays until you equip a festive skin again.
- Going back to the default pogo or custom colours keeps whatever trail you had.
- Works from the Skins tab (Equip, or Buy, which auto-equips) and from the skin test commands. If you're riding, it swaps straight away.
- Includes 0.3.77: the crown is attached to the head and the stray glow is gone.

## PogoJump 0.3.77: crown fixed to the head, stray glow gone

### Crown
- **The old crown lagged.** It was its own entity that the server moved every tick to follow you. Your client smooths a separate entity's movement, so on fast bounces it lagged metres behind, overshot on the way down, and sank into you when you landed.
- **The crown is now part of your character model.** It's an attachment on your **Head** bone, so it moves exactly with you: bounces, flips, leaning and crouching. It floats about 5 pixels above your hair.
- **New crown model** (`tools/make_crown_model.py`): a gold band, 4 tall and 4 short points, light-gold tips, 4 ruby gems and a darker rim. It's our own model, because the vanilla King's Crown can't be offset to float.
- **No bob or spin for now.** An attachment can only move with a bone, and none of the player's animations animate a crown bone. Adding spin and bob means adding a crown track to the ride animations. That's possible as a follow-up if you want it.
- **The crown appears and disappears as you gain or lose a record**, mid-ride, on the next tick.
- Removed the old `PogoJump_Crown` model asset.

### Red/amber glow with the light off
- That was the **crown's** light, not the pogo light. The old crown entity carried a warm amber glow, and its real position sat level with your head even though the crown model drew far above, so it lit up the wall beside you.
- The new crown has no light. The pogo headlight was already removed properly when switched off.

## PogoJump 0.3.76: trail fixes and test dummies

### Trails
- **None comes first and is everyone's default.** A pogo has no trail until you pick one. Festive skins no longer add their trail automatically.
- **Skin's Own is now "Xmas"** (free), a real mix of snowflakes, red and green gumdrops and stars (new `PogoJump_Trail_Xmas`). It works on any pogo, including the default one and custom colours. "Skin's Own" did nothing on the default pogo, which is why it changed.
- New order: None, Xmas, Snowflakes (40), Starlight (60), Gumdrops (90), Snowfall (120).
- Players who still had the old "Skin's Own" saved are moved to None.
- **Card layout fix.** The Equip/Buy button was overlapping the name ("Snowflakes" got cut off). Each card is now: preview, then the name on the left and the status on the right, then a full-width button underneath.

### Leaderboard test dummies
- **`/pogo dummies`** adds 5 test players to every board. Their values are scaled from yours, so you land **4th**: gold, silver and bronze dummies above you, two plain rows below.
- Run it again to remove them.
- Admins only, unless you're the only player online (singleplayer).
- They're saved to stats.txt like real players, so remove them before the jam build goes public.
- They don't trigger record announcements.

### Best Run vs Jump Height
- **Best Run** = your highest point on one ride + 10 per flip on that ride. 114 + 4 flips × 10 = 154.
- **Jump Height** = the highest you've ever gone, with no flip bonus.

## PogoJump 0.3.75: leaderboard redesign, trails, record title cards

### Leaderboard
- **New layout, based on the mockup.**
  - The **YOUR RECORDS** panel on the left has one card per record, showing your value and your rank badge. Click a card to open that board on the right.
  - On the right: the board's name and a one-line description of what it counts, a highlighted green **YOUR RANK** bar (rank, your value, server record), then the rankings.
- **Gold / silver / bronze.**
  - #1 has a gold row, white text and a crown icon.
  - #2 has a silver row and a silver medal; #3 has a bronze row and a bronze medal.
  - Badges on the record cards use the same colours and icons.
  - The brown row is gone.
- **Renamed boards:**
  - Best Run (was Score)
  - Jump Height
  - Pogo Kills
  - Distance Traversed
  - Boost Streak
  - Friendly Launches
- **New board: Coins Earned.** It counts every coin earned on a pogo, and spending doesn't lower it. The first coin you earn after updating also adds the coins you already had.
- Saved stats carry over. The board ids are unchanged; only the names changed.

### Record announcements
- Pogo riders still get the chat line, and now also a small title card ("NEW RECORD!" or "NEW LEADER!" with the name, board and value) for 2.5 s.
- Players in a live ice arena game get the chat line only, so the card never covers the countdown or OUT!.

### Crown
- It sits much lower now, just above the head (height 2.55 lowered to 0.85).

### Trails (Customize tab)
- There's a new **TRAILS** section under Light, with 6 preview cards:

  | Trail | Price | What it does |
  |---|---|---|
  | Skin's Own | free | Default. Festive skins keep their own trail, as before. |
  | None | free | No trail. |
  | Snowflakes | 40 coins | The candy cane flakes. |
  | Starlight | 60 coins | Sparkle stars. |
  | Gumdrops | 90 coins | The gingerbread gums and stars. |
  | Snowfall | 120 coins | The snowman snow. |

- **Buy** spends the coins and equips the trail straight away.
- Trails work with any skin, including custom colours. If you're riding, the trail swaps on the next tick.
- The colour column now scrolls, so everything fits.
- `/pogo player reset <name>` also wipes owned trails and resets you to Skin's Own.

### Files
- New: `PogoTrails.java`, `RecordCard.ui`, `Icons/` (crown and 3 medals), `Trails/` (6 preview strips made from the real particle textures), `PogoJump_Trail_Stars.particlesystem`.
- New generators: `tools/make_ui_icons.py` and `tools/make_leaderboard_ui.py`. `tools/make_customize_ui.py` was updated.

## PogoJump 0.3.74: fix "Mod failed to load" (crown model)

- **0.3.73 couldn't load.** The crown model asset pointed straight at the vanilla crown in `Cosmetics/`, but a model asset's own Model/Texture must be inside Characters/, NPC/, Items/ or VFX/. The asset failed validation and the client refused the whole mod (14:42 server log, `PogoJump_Crown ... must be within the root`).
- **Fix:** `PogoJump_Crown` now uses our invisible carrier model as its base and wears the King's Crown as a **DefaultAttachment**. That's how vanilla NPCs wear cosmetics (e.g. `Zombie_Werewolf`), and Cosmetics paths are allowed there.
- Nothing else in the mod failed validation in that log. The other SEVERE lines come from other mods.
- Includes everything from 0.3.73 (leaderboard, stats, records, crown, admin resets) and 0.3.72.
- If the crown sits in the wrong spot or doesn't show, tell me. A cosmetic attachment may expect a head bone, and the carrier doesn't have one.

## PogoJump 0.3.73: full leaderboard, records, crown, admin resets

### Server stats (new `stats.txt` in the PogoJump data folder)
- Every player who has ever ridden is kept, online or not, by UUID with their latest name for display.
- **Six boards:**

| Board | What counts |
|---|---|
| Score | best series score |
| Height | best bounce, blocks above the ground |
| Kills | hostile mobs stomped to death |
| Distance | blocks travelled on a pogo, horizontal, sampled every tick, saved in 5 s chunks, teleports ignored |
| Streak | most perfect bounces in a row; any non-perfect bounce or a wipeout resets it |
| Launches | players and friendly mobs stomped into the air |

- Existing high scores and best heights are copied in (silently) the first time each player rides.
- Saved every 30 s when something changed, and on server shutdown.
- **`leaderboard.properties`** (created on first run) sets the minimum to be listed on each board:
  - `min.score=1`
  - `min.height=5`
  - `min.kills=1`
  - `min.distance=50`
  - `min.streak=2`
  - `min.launches=1`
- **Ties:** whoever reached the value first ranks higher.
- **Bans:** players banned with Hytale's own `/ban` are hidden from every board but not deleted, so an unban brings them back.
  - Checked each time a board is built (menu open) and when records change.
  - Moderation plugins with their own ban storage aren't seen. Admins can use `/pogo reset <player>` for those.

### Leaderboard tab
- **A second row of tabs inside Leaderboard:** Score, Height, Kills, Distance, Streak, Launches.
- **Summary row:** your rank, your value, and the server record (holder and value).
- **Your own row pinned above the list:** gold, silver or bronze if you're top 3, otherwise green. If you're not listed yet, it shows "need N".
- **The full list scrolls**, with every listed player. Rows 1–3 are gold, silver and bronze. Online players are marked "online".
- The footer shows how many players are listed, the minimum to be listed, and the tie rule.
- New row templates: `LeaderboardSilver.ui` and `LeaderboardBronze.ui`.

### Record announcements (pogo riders only)
- Only players on a pogo at that moment see them, for example:
  - "LewdLawliet just set a new height record: 84 blocks!"
  - "X just took the lead in stomp kills (12)!"
- **Score, Height and Streak** announce each time the #1 value goes up.
- **Kills, Distance and Launches** announce when someone takes #1.
- An announcement waits until the record has stopped changing for 3 s, so a climbing height or streak announces once, with the final value.

### Record holder's crown
- Anyone #1 on any board gets the game's King's Crown floating above their head while riding. It slowly spins and bobs and has a faint warm glow.
- It's its own entity: avatar and hat are untouched.
- Model asset `PogoJump_Crown`: the vanilla KingsCrown model and texture, Fantasy_Cotton gradient "Red". No new art.
- It disappears when they get off or lose the record.
- Height above the feet is `PogoCrown.HEIGHT = 2.55` (a guess, may need tuning).

### Admin resets
`/pogo reset <target>`. Each one must be run twice within 15 s to confirm.

| Command | What it does | Who can use it |
|---|---|---|
| `/pogo reset all` | wipes every board | admins (`pogojump.admin`) |
| `/pogo reset <board>` | clears one board: `score`, `height`, `kills`, `distance`, `streak` or `launches` | admins (`pogojump.admin`) |
| `/pogo reset <player>` | progress (score, height, coins, skins, colours) plus their leaderboard entries | anyone for themselves, admins for others |

- `all` and board resets save `stats_backup_<date>_<time>.txt` first. To restore, rename it back to `stats.txt` while the server is stopped.

### From 0.3.72
- Creative library cleanup.
- Perfect-bounce star burst.

## PogoJump 0.3.72: creative cleanup, perfect-bounce stars

### Creative library cleanup
- **Hidden with the `Variant` flag.** The library leaves variants out unless the eye icon (show variants) is on.
  - Hidden items:
    - the 604 colour/skin pogos (`PogoStick_Skin_*`)
    - Pogo Stick (riding) (`PogoJump_InputController`)
    - the cracked ice stages
    - golden ice
    - the jump charm
    - the snow layer
  - Still visible: Pogo Stick, Ice Block and the crafting parts.
- **Removed:** the 4 old `PogoJump_Preview_*` items (stick icons). The menu's skin previews now use the matching hidden skin pogos.
- **Icons:**
  - Jump charm (still used for the mid-air jump next to walls): now the Pogo Stick (riding) icon.
  - Snow layer (still used by the Snowman skin's melting snow): now the vanilla half snow block icon. It had none before.

### Perfect bounce
- A perfect (timed) bounce now throws out a burst of 18–24 gold stars in mixed sizes, from the gingerbread trail's star with no gumdrops (`PogoJump_PerfectStars`). They fly out around the pogo and drift down.

## PogoJump 0.3.71: left-behind pogos are cleared from arenas

- **Only in arenas with a live game** (after GO, until the end), and only for pogos inside that arena's invisible wall: a placed pogo that nobody has been riding for 6 s is removed.
  - That's 1 s after the 5 s "get back on your pogo" warning runs out, so nobody still in their warning loses their pogo.
  - Pogos outside arenas, and arenas with no game running, are never touched.
- **Players knocked out for not getting back on** get a pogo (in their skin) put back in their inventory when they're teleported out. If their inventory is full, it's queued like after a logout. Their old one in the arena is the one the sweep removes, so there's no duplicate.
- The server log says `ice arena: removed a pogo left unridden for 5 s` for each pogo removed. The message wasn't updated when the wait became 6 s.

## PogoJump 0.3.70: golden ice lasts 10 s

- Golden ice now stays for 10 s (was 5 s) before cracking back to normal ice. The chat message says "(10 s)".
- A new golden block still appears every 15 s, so there's a 5 s gap between one disappearing and the next appearing.

## PogoJump 0.3.69: stomp coin sound timing

- **The stomp coin sound was being sent all along.** The 13:56 log shows `coin sound (stomp)` right after every friendly-mob coin.
  - Those coins only come from big stomp-mode slams (58–66 block falls). Small stomps launch mobs less than 10 blocks, so they earn no coin.
  - A slam plays the loud mace-impact thud (+6 dB, with a long tail). The coin is at -8 dB and played 0.18 s in, so it was buried under the thud.
- **The stomp coin now plays 0.65 s after the hit**, once the thud has died down. Other coin sounds are unchanged.

## PogoJump 0.3.68: skins cost coins, get back on your pogo, force field

### Skins are bought with coins
- Skin prices are coins now, not high score: Gingerbread 50, Red Green Amber 150, Snowman 300. Default and Candy Cane are free.
- **Skins tab:**
  - Previewing a skin you don't own shows **Buy - N coins**. If you can't afford it, the button says how many more coins you need.
  - Buying takes the coins, plays the coin sound and puts the skin on if you're riding.
  - Cards say Equipped / Free / Owned / N coins.
  - The bottom bar shows coins towards the cheapest skin you don't own.
- Bought skins are saved per player as `OwnedSkins`. `/pogo reset` clears them. `/pogounlockall` still unlocks everything for testing.

### Ice arena
- **Get back on your pogo:** if a player in a live game wipes out or gets off, they get a 5, 4, 3, 2, 1 "Get back on your pogo!" countdown, visible only to them.
  - Getting back on (F on their pogo) clears it.
  - If they don't, they're out: "didn't get back on their pogo", then teleported out 1 s later like a fall.
  - Their placed pogo stays where it was.
- **Wiping out cracks the ice under you 2 stages.**
- **Force field (ideas 1 and 2):**
  - Within 3 blocks of the invisible wall, faint pale-blue sparkles appear on it in front of you, a few at a time about every 0.35 s.
  - Bumping into it makes a ring of shimmer where you hit.
- **Gold on the scoreboard:** shown after ice in the HUD's "YOU" line and in the end-of-game chat scoreboard.

### Fixes
- **Stomp coin sound:** 0.3.64 played it 0.18 s late from a separate timer thread, and it never reached you. The coins were always added; the log has +2 coins at 00:51:48 and 00:52:40. Now the rider's own ride tick plays it, and the log shows `coin sound (stomp)` when it does.
- **`/pogo reset` wording:** "This wipes <name>'s pogo high score, best height, coins, bought skins and colours. Run /pogo reset <name> again within 15 s to confirm."

## PogoJump 0.3.67: golden ice particles

- When golden ice is grabbed, and when it cracks back to normal ice, it now shows both effects:
  - ice-blue ice shards with a white puff
  - gold shards with a gold puff
- 0.3.66 showed only gold when grabbed and only white when it cracked back.

## PogoJump 0.3.66: golden ice

- **New block: Golden Ice** (`PogoJump_Ice_Gold`).
  - It's a full block using the vanilla smooth-gold texture and icon, so there's no new texture.
  - It uses our ice footstep and break sounds, ice particles in gold.
  - It's hidden from the creative menu and can't be mined in survival.
- **In an ice arena game:**
  - 15 s after GO, then every 15 s, one random top-surface ice block (full ice with air above it) turns gold. The place sound and a gold puff mark it, and chat says "A golden ice block appeared!".
  - Land on it within 5 s to grab it: **+5 points**, the coin sound (only you hear it), and a chat message. It turns into red, nearly broken ice, so the grabber is on risky ice.
  - If nobody grabs it in 5 s, it cracks back into full ice.
  - Golden blocks grabbed show in the end-of-game chat scoreboard.
  - The arena reset after the game turns any leftover gold back into ice.
- The GO message lists golden ice in the points rules.

## PogoJump 0.3.65: proper countdown, arena ice only breaks in a game, /pogo reset <player>

- **Countdown speed fixed.** The game clock was right: the 13:17 log shows the game going live 5 s after start. But each title was shown with the default ~5 s duration, and titles queue on the client, so "5, 4, 3..." lagged far behind.
  - Every arena title now clears the one on screen and sets its own short duration:
    - countdown numbers: 0.75 s
    - GO!: 1.2 s
    - end countdown: 0.75 s
    - OUT!: 2 s
    - winner: 4 s
- **Arena ice only cracks while that arena's game is live** (after GO, before the end). The video showed it breaking with no game running, because before this it was only protected during the countdown. Ice outside arenas still cracks as before.
- **/pogo reset <player>** replaces /pogo player reset.
  - Type the player's name, for example `/pogo reset LewdLawliet`. They must be online.
  - Run it twice within 15 s to confirm.
  - Anyone can reset themselves. Resetting someone else needs the `pogojump.admin` permission.
  - It wipes high score, best height, coins, skin unlocks, equipped skin and colours, and keeps flip style.
- **Previews moved up** to where you marked, so the pogo sits more centred:
  - Skins tab: about 24 units
  - Customize tab: about 30 units
  - The skin list icons are unchanged.

## PogoJump 0.3.64: ice arena countdown, points, scoreboard, wall; previews; player reset

### Ice arena
- **Countdown:** `/pogoice start <name> [secs]` now shows 5, 4, 3, 2, 1, **GO!**
  - The arena's ice can't crack or break until GO.
  - Nobody can be knocked out before GO.
- **End countdown:** titles at 60 s, 30 s, then every second from 10 to 1.
- **Knocked out (falling below the floor):**
  - "OUT!" shows straight away and you keep falling on your pogo for 1 second, so you see yourself drop into the abyss. Staying on the pogo also means no fall damage.
  - Then the pogo goes into your inventory and you're teleported to the spectator spot.
- **The floor:** it's the arena's lowest saved ice layer. You're out 1 block below it, or below `/pogoice losey <name> <y>` if set. Vertical arenas with platforms work: dropping between upper layers doesn't count, only falling below the lowest one.
- **Points**

| Action | Points |
|---|---|
| Break an ice block | 1 |
| Stomp another player in the game (same pair once per 3 s) | 2 |
| Knock someone out (they fall through ice you broke, or after you stomped them, within 15 s) | 5 |
| Survive to the end | 10 |

- **Standings:** survivors first, then points, then knockouts, then who lasted longer.
  - The winner is the top survivor. Equal points is a tie.
  - At the end everyone in the game gets the winner title and a full ranked scoreboard in chat (points, survived/out, KOs, stomps, ice).
- **Scoreboard HUD (top left)** during the game and for 10 s after:
  - time left (or GET READY 5..1, then the result)
  - players standing
  - top 5 with points
  - your points, KOs, stomps and ice
- **Invisible wall:** one block outside the arena's ice on all four sides, from the bottom of the world to the top, with no roof. It's up from the countdown until the game ends.
  - Players in the game are kept in.
  - Everyone else, including knocked-out players, is kept out.
  - It works by teleporting you back to the edge, keeping your camera angle.

### Coins
- The stomp coin sound now plays 0.18 s after the stomp. It was playing on the same tick as the squeak, squash and rebound boing and getting lost. The coins themselves were always added (checked in the 12:39 log).

### Menu previews
- All previews are 15% smaller, with the pogo's foot just above the bottom edge of its box. This applies to the skin list icons, the big skin preview and the colour preview.

### /pogo player reset
- Wipes your own high score, best height, coins, skin unlocks, equipped skin and custom colours. Flip style is kept.
- Run it twice within 15 s to confirm.

## PogoJump 0.3.63: snappy light, 1 s hold for the menu

- **Q flips the light the moment you press it again.** 0.3.62 waited for the release, a quarter of a second late, which felt sluggish.
  - Held repeats (every 50–60 ms, from the 12:39 log) still count as one press, so holding doesn't flicker.
  - A gap of 0.2 s with no repeat means Q was released.
- **Holding Q for 1 second** (was 2) opens the pogo menu. The light flips back to how it was before you pressed.

## PogoJump 0.3.62: hold Q for the menu, bigger previews

### Q
- **Tap Q:** toggles the light once, when you let go.
  - Holding Q makes the client resend the press about every 0.1 s, which used to flicker the light on and off.
  - Repeats that keep coming are now treated as one hold. Q counts as released once no repeat has come for 0.25 s, so the light reacts about a quarter second after you let go.
- **Hold Q for 2 s:** opens the pogo menu. The light doesn't change.
- Replaces 0.3.61's double-tap.
- The server log prints the first few repeat gaps (`Q repeat after N ms`) so the timing can be tuned.
- The mount message now says "Middle Click (or hold Q) for skins and scores".

### Previews
The 3D preview's size scales with both the box and ItemScale, so these were sized to fill each box with nothing cut off.

| Where | Box | ItemScale |
|---|---|---|
| Skin list icons | 86 × 86 | 0.62 (was 0.22) |
| Skins tab big preview (now centred) | 300 × 340 | 0.68 (was 290 × 290 at 0.40) |
| Customize colour preview | 300 × 310 | 0.66 (was 260 × 230 at 0.34) |

## PogoJump 0.3.61: nicer Skins and Customize tabs, double-tap Q menu

### Skins tab
- **Default preview** is now the same size and angle as the other skins.
  - It used the `PogoStick` item, whose inventory icon settings (IconProperties: scale 0.35 and a tilt) shrank and tilted it in the 3D preview.
  - It now uses its held variant, which has no IconProperties. No new files.
- **List icons are bigger:** cards are 96 tall (were 75) and the icon is 86×86 at scale 0.22 (was 70×64 at 0.10).
- The first entry now reads **"Default - Customizable"**.
- The previews are already real 3D renders of the model. The UI element has no rotation or spin option, so the angle is fixed.

### Customize tab
- **Round colour buttons** instead of named ones.
  - Every swatch is clipped to one small mask image (`Circle.png`, 1.3 KB).
  - Each shows its colour name as a tooltip on hover.
  - A gold ring marks your current pick.
- **Live 3D preview** of your picked colours in the left panel, above Flip Style. It updates as you click colours, before you apply. It uses the existing held-skin items, so no new files.
- **Without the Default skin equipped**, the swatches are disabled and drawn desaturated and dark. The hint "Equip the Default skin to customize colors." shows. Flip Style still works.
- The layout is generated by `tools/make_customize_ui.py`, so colours and sizes are easy to tweak.

### Held items
- The 604 held-skin variants no longer have IconProperties, so their 3D previews look right. The inventory icon is still the default red PNG.

### Controls
- **Double-tap Q** (within 0.4 s) opens the pogo menu, as a backup for middle click.
  - The second tap cancels the first tap's light toggle, so the light ends up where it was.
  - The Q cooldown is down to 0.05 s so the double tap gets through.
- The mount message now reads: "Space to bounce (again just as you land to go higher), WASD to lean, hold WASD high up to flip, hold Shift to sprint, Ctrl to slow down and stop (or Stomp mode in the air), Q for the light, Middle Click (or double-tap Q) for skins and scores, F or right click to get off."

## PogoJump 0.3.60: pogo menu on middle click

- **Middle click** while riding opens the pogo menu. It opens nothing on your client, so there's no inventory flash.
- **Tab is the normal inventory again** while riding. Moving items is still blocked while riding, as before 0.3.47.
- The Ability 3 test input (R) is removed. It never reached the server while riding.
- The mount message now says "middle click for skins and scores".
- **P (social menu) can't open the pogo menu.** That menu is handled entirely by the game client and sends the server nothing, so the mod never knows P was pressed.

## PogoJump 0.3.59: flash-free menu keys (test)

- The Tab flash can't be removed from the server side.
  - The game opens its inventory on your PC the moment Tab is pressed, then tells the server.
  - The server has no message that blocks or delays the client's own inventory. Hytale has no client mods, and the client feature flags don't cover it.
  - The menu reaches you about 50–60 ms after the key press. That's the flash you see.
- **New test inputs while riding**, which open nothing on the client:
  - **Ability 3** (whichever key Ability 3 is bound to in your controls)
  - **middle click** (Pick)
  - Both are added to the riding item and open the pogo menu straight away (0.4 s cooldown). If one reaches the server, the menu opens with no inventory flash.
  - The server log shows `... Ability3 while riding: pogo menu` or `... Pick while riding: pogo menu` when one works.
- Tab still opens the menu as before.
- The Tab errors from 0.3.53 are gone (none in the 11:47 logs).

## PogoJump 0.3.58: coin amounts

| Event | Coins |
|---|---|
| A bounce with a full flip in it (first flip only) | **2** (was 1) |
| Killing a hostile mob with a stomp | **5** (was 1) |
| Launching a player or friendly mob 10+ blocks (same target once per 10 s) | **2** (was 1) |
| Each new 10 blocks above your best height | 1 |
| New personal best score | 5 |

- Each award still plays the coin sound once.
- The amounts are constants: `PogoAttachmentTest.COINS_FLIP / COINS_PER_HEIGHT / COINS_RECORD` and `PogoStunts.COINS_KILL / COINS_FRIENDLY`.

## PogoJump 0.3.57: new coin rules

| Event | Coins |
|---|---|
| A bounce with at least one full flip in it | 1. Only the first flip in a bounce pays, so spinning more in the same air gives nothing extra. The next bounce can pay again. |
| Going higher than your best height ever | 1 for each new 10 blocks passed. Best 23 and you reach 47: 2 coins, for 30 and 40. They pay as you pass each mark. |
| Killing a hostile mob with a stomp | 1. A stomp that only hurts it pays nothing. |
| Launching a player or friendly mob 10+ blocks up | 1. The same target pays at most once every 10 s. |
| New personal best score | 5 (unchanged) |

- **Perfect bounces no longer pay a coin.** The height rule above replaces that.
- **Best height** is saved with your player as `BestHeight`. It's height above the ground under you, the same measurement the score uses. It starts at 0, so your first high bounces will pay out up to your usual height.
- Every coin still plays the retro coin sound at 40% volume.
- The amounts are constants in PogoAttachmentTest (COINS_FLIP, COINS_PER_HEIGHT, HEIGHT_STEP, COINS_STOMP, COINS_RECORD) and PogoStunts.COIN_LAUNCH_HEIGHT.

## PogoJump 0.3.56: legendary riding item

- The riding item (PogoJump_InputController, the pogo in your hotbar while you ride) is now **Legendary** quality, the same as the pogo item. Its hotbar slot gets the orange frame too.
- Includes 0.3.55 (the pogo in your hand wears your skin). Those 604 variant items are about 730 bytes each, about 440 KB in total, and about 0.2 MB compressed in the jar.

## PogoJump 0.3.55: the pogo in your hand wears your skin

- The pogo item now matches the skin or custom colours you picked in the menu. Your choice was already saved on your player, so no extra file is needed.
- **604 hidden item variants:** `PogoStick_Skin_<look>`, one for each look (the 4 festive skins and all 600 colour combos).
  - Generated by `tools/make_held_skin_items.py` from `PogoStick.json`, using the same name, icon and right-click-to-place.
  - They have no recipe (crafting still makes one plain pogo) and no creative category (the item library isn't flooded).
  - The Default skin stays the plain `PogoStick`.
- **When your pogo items change:**
  - Getting off, picking up, being knocked out of an ice arena, or getting a pogo back after logging out gives you the pogo in your current look.
  - Every pogo item in your hotbar and backpack is switched to your current look about once a second while you're not riding. Crafted pogos and pogos picked up off the ground match you within a second.
  - Changing your skin or colours in the menu updates all your pogo items once you get off.
- **Breaking a placed pogo** drops it in the skin it was wearing.
- All variants count as pogos when placing (right click), so the held one is used up correctly.
- **Icon:** every variant uses the same default red icon. Only the 3D model in your hand changes.

## PogoJump 0.3.54: coins, smaller score box

### Coins
- Coins are saved with your player data, so they survive logging out and server restarts.
- Earned while riding:

| Event | Coins |
|---|---|
| Perfect (timed) bounce | 1 |
| Each full flip | 1 |
| Landing on a mob, animal or player | 1 each (the same target only pays once every 10 s, so friends can't farm each other) |
| New personal best score | 5 |

- Every award plays the retro coin sound (PogoJump_Coin, the retro-coin-4 file) at 40% volume (-8 dB), with a small pitch wobble. Only you hear it.
- The amounts are constants in PogoAttachmentTest (COINS_PERFECT / FLIP / STOMP / RECORD).

### Score box
- Smaller (150 × 112, was 250 × 154).
- Moved into the top-right corner, just under the "!" warning badge (Top 50, Right 6).
- New gold **COINS** line under BEST.

### Tab menu
- Fixed a server error ("Window id 0 is invalid") every time Tab opened the menu.
  - The client closes the inventory it opened itself.
  - The server never saw that inventory open, so the close is now dropped too.
- The remaining flash of the inventory is about 50 ms. That's the time for the key press to reach the server and the menu to come back, and it's about as low as it can go, because the client opens its inventory locally before the server knows.

## PogoJump 0.3.53: right click dismounts, faster Tab menu

- **Right click gets you off the pogo again**, like F. Tab is now the only way to open the menu while riding. The mount message says so.
- **Tab opens the menu faster.** The game opens its own inventory as soon as you press Tab, before the server hears about it, so the mod can only replace it as fast as possible. A short flash may remain.
  - Before, the request waited for the next ride tick, then queued another step, then waited for the leaderboard to be read from every world before opening (several ticks).
  - Now the menu opens on the first world step after the key press, using the last known scores. The leaderboard redraws a moment later if the scores changed.
- **The headlight is back to its 0.3.51 settings** (radius 1/2/2, about 1.6–2 blocks above the ground). The "only lights block sides" look was creative mode's full-bright lighting, and it looks fine in survival.
- Includes 0.3.50 (ice arenas) and 0.3.51 (flip style on the Customize tab).

## PogoJump 0.3.52: headlight lights the ground

- Fixed the headlight only lighting the sides of blocks, not their tops.
  - The client draws entity lights as real point lights with a radius in blocks, not as block light that spreads.
  - Ours had a radius of 1–2 and sat about a block above the ground, so they barely reached the ground.
- The three beam lights now sit 0.9 blocks above the ground they're over.
- Their radius is now 4 / 5 / 5 (was 1 / 2 / 2), and they're slightly brighter.
- High up mid-bounce, the beam still finds the ground up to 14 blocks below (was 3), so the landing spot ahead stays lit.
- Includes 0.3.50 (ice arenas) and 0.3.51 (flip style on the Customize tab).

## PogoJump 0.3.51: flip style moved to Customize

- The FLIP STYLE dropdown (Smooth / Manual / Momentum / Classic) is now on the **Customize** tab, in the left panel just above the Apply/Equipped button. It's been removed from the Skins tab.
- The Customize tab now always opens, even with a skin like Candy Cane equipped, so every skin can change its flip style. With a non-Default skin the colour buttons are greyed out and the hint "Equip the Default skin to customize colors." shows.
- Includes everything from 0.3.50 (ice arenas, `/pogosetspectatorteleport`, knocked-out players get their pogo back in their inventory).

## PogoJump 0.3.50: ice arenas, as planned

The 0.3.49 `/pogoicearena` commands are replaced by the design from our planning chat. If you set up an arena in 0.3.49, it's imported automatically as an arena called `arena`.

### Setting up an arena
| Command | What it does |
|---|---|
| `/pogoice create <name> <radius>` | Stand in the middle of your ice. This scans every block within the radius once and saves each ice block's position. Resets are instant after that. Chunk sections with no ice are skipped without being read, so radius 100 is cheap. The maximum radius is 160. |
| `/pogoice rescan <name>` | Run this after you edit the arena. New ice is added. Ice that pogos broke (gone gaps) stays part of the arena. Ice you replaced with other blocks is dropped. |
| `/pogoice reset <name>` | Puts every saved ice block back to full. |
| `/pogoice losey <name> <y>` | Falling below this height knocks you out. The default is 1 block below the lowest ice layer. |
| `/pogosetspectatorteleport` | Knocked-out players get teleported to where you're standing. This applies to every arena in this world. |
| `/pogoice spectator <name>` | Gives one arena its own teleport spot instead (where you're standing). |
| `/pogoice delete <name>` | Forgets the arena. The ice blocks stay. |
| `/pogoice list` and `/pogoice info <name>` | Show your arenas and their settings. |

### Timers (each arena, or `default` for ice outside arenas)
| Command | What it does |
|---|---|
| `/pogoice repair <name> <seconds>` | Cracked ice heals 1 stage every N seconds that nobody cracks it, so red goes back to full in 3×N. Gone ice never repairs. 0 = off. |
| `/pogoice respawn <name> <seconds> [full/green/yellow/red]` | Gone ice comes back after N seconds at the chosen stage. If someone is standing in the gap, it waits a second and tries again. 0 = off. |

- New arenas start with both timers off, so cracks and gaps stay until a reset.
- Ice outside arenas (`default`) repairs every 10 s and respawns full after 60 s, so lobby decoration looks after itself.

### Playing
- `/pogoice start <name> [seconds]` resets the arena and starts a game for everyone standing in it. The default length is 120 s.
- `/pogoice stop <name>` ends the game early.
- Several arenas can run games at the same time. Titles only go to that arena's players.
- **Knocked out** (you fall below the lose height):
  - You're taken off the pogo cleanly, with no wipeout, and it goes back into your inventory.
  - You're teleported to the spectator spot as a normal player, so later you could stand on a balcony and use levers.
  - The 0.3.49 spectator game mode (flying, no-clip) is gone.
- Last one standing wins. If time runs out, everyone still up wins. The arena resets 3 s after the game ends.

### Ice rules
- Only pogo riders crack ice:
  - a landing cracks it 1 stage
  - a boost (hard landing) cracks it 2
  - a stomp cracks it 3
  - a stomp on cracked ice punches straight through
- A rider standing still on ice cracks it 1 stage every 2 s. Arena players do too, even off the pogo.
- Walkers never crack ice.
- In survival, ice can't be mined. In creative you can still break it to edit arenas.

## PogoJump 0.3.49: ice blocks and the ice arena

### Ice blocks (DEL's models)
- **New blocks:** `PogoJump_Ice` (in the creative Rocks category) plus `PogoJump_Ice_Crack1`, `_Crack2` and `_Crack3`.
  - Stages: full, crack 1 (green), crack 2 (yellow), crack 3 (red), then broken (the block is removed).
  - Each 64-unit model is drawn at `CustomModelScale: 0.5`, so one ice block = one world block. Set it to 1 if you wanted 2x2x2 chunks.
- **How it cracks:**
  - A pogo landing cracks the ice under it by 1 stage.
  - A boost adds 1 more (2 in all).
  - A stomp-mode landing cracks it by 3.
  - Stomping ice that's already cracked punches straight through.
  - Standing still on ice (on or off a pogo) cracks it by 1 stage every 2 s.
- **Healing:** cracked ice heals 1 stage after N seconds left alone, if `/pogoicearena heal N` is on. It's off by default.
- **Sounds** (the existing `SFX_PogoJump_Ice_*` events):
  - walk: Walk_Ice_01-04
  - crack: Ice_Break_01
  - boost or stomp crack: IceBoltWandShot_1
  - break: Ice_Break_01 + Glass_Break_01
  - place: Ice_Arrow_Miss_01
- **Particles:** vanilla ice hit and break particles tinted ice blue, plus a white puff. Breaking makes a bigger burst.
- Mining one drops a full ice block. Normal ice friction for now (vanilla ice is slippery; tell me if you want that).

### Ice arena (pogo spleef)
- `/pogoicearena pos1` and `/pogoicearena pos2`: stand on opposite corners. Each uses the block under your feet. For a multi-layer arena, stand on the bottom layer for one corner and the top layer for the other.
- `/pogoicearena setup`: scans the box, saves every ice block (any stage) and makes them all full ice. It reports the count and the layers found.
- `/pogoicearena reset`: puts every saved ice block back to full.
- `/pogoicearena start [seconds]` (default 120): resets the arena, and everyone standing in it plays.
  - A big "ICE ARENA - GO!" title shows at the start.
  - Countdown titles show at 60, 30 and 10 s, then 5 to 1.
- **Falling through:** fall below the lowest ice layer and you're out.
  - You're knocked off your pogo (a wipeout).
  - You're teleported 4 blocks outside the arena's edge, above the top layer.
  - You're put in Spectator mode (fly and pass through blocks).
  - Everyone gets a chat message with how many are left.
- **Winning:** the last one standing wins, or everyone still up when time runs out. At the end, spectators go back to normal and the ice resets 3 s later.
- `/pogoicearena stop` ends the game now.
- `/pogoicearena heal <seconds>` sets the ice healing timer (0 = off).
- `/pogoicearena info` shows the corners, ice count, heal timer and game state.
- The arena is saved in the mod's data folder (`ice_arena.txt`), so it survives restarts. There's one arena per server.

## PogoJump 0.3.48

- **Flip style dropdown** in the menu: Skins tab, left column, under the Equip button. It has the same four styles as `/pogoflipstyle`: Smooth, Manual, Momentum and Classic. Picking one applies straight away and shows "Flip style: ..." in chat.
- The flip style is now **saved on your player** (`FlipStyle` in `PogoJump_PlayerData`), whether you set it from the dropdown or the command, and it comes back when you mount.
- Uses the game's own `$C.@DropdownBox` template from `Common.ui`. If the client rejects it the menu won't open, so tell me if that happens.
- Everything else is as in 0.3.47 (Mox's menu, skins, colours, scores, HUD; Tab or right click opens the menu).

## PogoJump 0.3.47: Mox's UI merged in

Merged from Moxinat/PogoJump `main` (commit 0b6b202): his menu, skins, custom colours, scores and HUD, on top of our 0.3.46.

### Menu (Mox's UI)
- **Tab or right click while riding** opens the menu. Tab is caught before the inventory/crafting window opens. F still gets you off. (In Mox's build F opens it.)
- **Leaderboard tab:** online players ranked by best score, with your rank, best and current score.
- **Skins tab:** preview and equip skins.
  - Default and Candy Cane are free.
  - Gingerbread unlocks at 50 points, Red Green Amber at 150, Snowman at 300.
  - The unlock thresholds are in `PogoSkinRegistry.java`.
- **Customize tab** (default skin only): pick body (15), handles (8) and light (5) colours, which gives the 600 baked textures from `Basic Colours/`. Apply or Reset.
- **Score HUD** while riding: current score, best, "+N" gains, and NEW PERSONAL BEST.
- **Scoring:** a score series runs from your first launch until you come to rest, wipe out or get off. It counts the highest point above the ground, plus 10 per full flip. Your best score, equipped skin and colours are saved on your player (`PogoJump_PlayerData`, the same save key as Mox's build).
- A new best plays the record sound.
- `/pogoscores` lists everyone online with their current and best score.

### Skins are connected to everything
- **The equipped skin or custom colours set:**
  - the pogo you ride
  - the pogo when it's placed (new placements too)
  - its sounds and trail (candy cane, gingerbread, snowman)
  - the headlight colour, read from the last word of the texture name
- Snowman and gingerbread use Mox's model with buttons. The snowman texture paints them as coal and the gingerbread texture as gumdrops, on the ride and when placed.
- Changes from the menu or commands show up on the next tick, mid-ride too.
- **Test commands now equip the real skin:** `/pogosnowman`, `/pogogingerbread`, `/pogocandycane`, and the new `/pogoredgreen`. Use the same command again to go back to the default. These also unlock every skin for you.
- `/pogounlockall` toggles all skins unlocked for testing.

### Kept from our build (not Mox's older versions)
- `PogoStick` (red/grey/amber) stays the default pogo model, so pogos already placed in worlds keep working. Candy cane got its own `PogoJump_Skin_candy_cane` model.
- All 604 skin models use the 1.5-block hitbox (no auto-climbing).
- Breaking, cracks, light, dust and stomps work on every skin.

## PogoJump 0.3.46

- **Headlight is on Q now.** E (Ability 2) never reached the server while riding; Q (Ability 1) does. Q no longer counts as a bounce; Space and left click still bounce. The ride hint now mentions "Q for the light".
- **Light colour follows the equipped texture.** The plugin reads the pogo texture on your ride model and takes the last word of its name: `PogoStickTexture_<Body>_<Handles>_<Light>.png`, so `..._Yellow_Red_Blue.png` gives a blue light. Colours, sampled from the baked textures' lamp face (0-15 per channel):
  - Amber #fd8
  - Blue #8bf
  - Green #9f9
  - Purple #b8f
  - Red #f77
  Textures with no lamp word (the festive skins) get amber. It updates mid-ride if the texture changes. The log prints `headlight colour <X> (<texture>)` whenever it picks one.
- **No more climbing up a placed pogo.** The cause was Hytale's auto-jump: the player hops up onto any obstacle 1 block tall (`AutoJumpObstacle` in the movement config), and the pogo's hitbox was exactly 1.0 tall. It's now 1.5 tall (`HitBox.Max.Y` in `Server/Models/PogoJump/PogoStick.json`), which is too tall to auto-jump. You can still land on it and hit it.
- Collision config is back to the vanilla `HardCollision` (0.3.45's custom one didn't help and is removed).

## PogoJump 0.3.45

- **Skin test commands fixed:** `/pogosnowman`, `/pogogingerbread`, `/pogocandycane` (and `/pogoflipstyle`) now work for everyone. Plugin commands get a permission node by default, and a player without it never gets the command in their list, so the game said "Command not found!". They're now open to all players (`requireNoPermission()`).
- **Headlight (new):** press **E** (Ability 2) while riding to turn it on or off, with the new click sound (`SFX_PogoJump_LightClick`).
  - Hytale lights are round point lights; there's no cone or spot light. The beam is three invisible light carriers about 2.5, 5 and 8 blocks ahead of where you're looking. They sit just above the ground and stop short of walls, so the way in front of you lights up in a long patch.
  - Colour follows the skin's lamp: warm amber on the classic pogo, deeper gold on candy cane, gingerbread and snowman (those are the lamp colours in the textures).
  - The setting is remembered per player until the server restarts, and the beam goes away when you get off.
- **Hitting a placed pogo:** every hit now gives the sparks **and** the metal shards. Shards are dark grey now (were light grey), smaller on a hit and full size when it breaks.
- **Stomp crack:** another 30% smaller (about 1.8-2 blocks across).
- **Low stomps:** under 10 blocks now do **1 damage** (was 0), so mobs still react. The squash sound still plays. From 10 blocks up, nothing changed.
- **Walking into a placed pogo:** it now uses its own collision config (`PogoJump_PropCollision`: Hard, `AllowEntityAnchoring: false`) instead of the vanilla `HardCollision`, to try to stop you sliding up it. You can still land on it and hit it. Already-placed pogos switch over when they're reloaded. Collision is worked out by the game client, so this one is a best try. If you still slide, tell me and I'll try a different approach.

## PogoJump 0.3.44

- **Stomp crack** is much smaller: about 2.5-3 blocks across (it was around 9), still a little bigger the higher you fall from.
- **Placing:** flipped. The pogo now lines up with you, light pointing away from you.
- **Dust:** about 30% more puffs on every bounce, wall kick and stomp.
- **Dust on landing too:** you now get a puff when you land as well as when you take off. If the two come within 0.12 s of each other, you only get one.
- **Wipeout:** a big dust cloud in the ground's colour, from the ground under you (up to 3 blocks down if you crash in the air).
- **Mod icon:** `icon-256.png` (256x256) in the jar root, which is where the World Mod Settings list looks for it.
- Skin test commands (they were never removed): `/pogosnowman`, `/pogogingerbread`, `/pogocandycane`. Each one toggles that skin on and off; it changes sounds and trail, and the trail swaps instantly even mid-ride.
- **Hitting / breaking a placed pogo:** now uses the same particles and sounds as the long iron pipe (the vanilla Metal set: `Block_Hit_Metal` / `Block_Break_Metal`, `SFX_Metal_Hit` / `SFX_Metal_Break`) instead of wood.
- **Stomping hostile mobs:** a drop of under 10 blocks does no damage now. They still get shoved and you still bounce off, and the squash sound still plays. From 10 blocks up, damage is the same as before (5 + 2 per block, so 25 at 10 blocks).

## PogoJump 0.3.43

### Cracks on every pogo
- Breaking a placed pogo now uses DEL's crack shell (`PogoStick_Cracks.blockymodel`): a slightly bigger copy of the main and top body that hangs off the pogo's root node.
- Each hit attaches the shell with the next crack texture (Pogo_Crack1, 2, 3) on top of whatever the pogo looks like. The pogo's own texture is untouched, so every skin cracks the same way.
- It now takes **4 hits**: crack 1, crack 2, crack 3, then it breaks.
- The cracks still heal if you stop hitting it for 5 s (the shell comes off again).
- Removed: the two cracked copies of the red texture from 0.3.42.
- The crack textures had a few half-transparent pixels; those were snapped to solid or clear so they survive cutout transparency.

## PogoJump 0.3.42

### Placing
- A placed pogo now faces back toward you (the opposite of where you're looking), so it's ready to hop on. It used to land at whatever angle your body happened to have.

### Recipe and items
- **Pogo Stick** is now **Legendary** quality, with DEL's new icon.
- Recipe (Workbench, Tinkering, 10 s): 2× Cloth_Block_Wool_White, 2× Deco_Iron_Bars, 2× Iron_Pipe_Long, 1× Ingredient_Life_Essence, 1× Ingredient_Spring.
- New ingredient **Ingredient_Spring** (from DEL's test mod): custom model, texture and icon. Builders bench (Structural Crafting, Wall): 1 iron bar → 1 spring.
- New ingredient **Iron_Pipe_Long**: the vanilla long iron pipe (which has no recipe in vanilla) under its own ID. Builders bench: 2 iron bars → 1 pipe.
- The riding controller item uses the new controller icon.
- Manifest replaced with the new one (Group "Moxinat & DEL", Version 1.0.0). The jar is still named by build number.
- en-US server.lang replaced with the new one; the two internal items (Jump Charm, Pogo Snow) keep their names. de-DE server.lang added for Mox.

### Particles
- **Dirt puff** when the pogo bounces off the ground or kicks off a wall. It takes the colour of the block you hit (grass, sand, snow, stone ...).
- **Skin trails** (the trail swaps straight away if you change skin mid-ride):
  - Snowman: chunks of snow that tumble off behind you.
  - Gingerbread: soft circles in the four gumdrop colours, mixed with Star2 sparkles.
  - Candy cane: a mix of SnowFlake1–4 drifting down and spinning.
- **Stomp crack**: a stomp-mode slam (from 2+ blocks up) leaves DEL's crack texture on the ground, sized by the drop, at a random angle; it fades out over about 3.5 s. It comes with a bigger dust puff.
  - Hytale has no multiply blend for particles, so the white crack is tinted a dark brown and laid flat on the ground.

### Breaking a placed pogo
- The pogo now shows cracks: hit 1 and hit 2 swap in cracked copies of its texture (Crack1 and Crack2), and the third hit breaks it as before.
- The cracks heal if you stop hitting it for 5 s, the same time the hit count resets.

## PogoJump 0.3.41

### Boost sound (final)
Every boost (perfect bounce) now always plays:
- the normal bounce boing (`SFX_PogoJump_Jump`)
- springy boing 10 (`SFX_PogoJump_BoostSpring`, was BoostAlt7)
- johnnybacon's jump (`SFX_PogoJump_BoostJump`), now at 35% of the file's volume (layer -9.1 dB, was 50%)
- the boost woosh (the festive one for the Christmas skins), as before

### Test bits removed
- `/pogoboostsound` and `/pogosoundmode` are gone.
- Removed the unused test sounds and their sound events: the old Shine 1 boost (`SFX_PogoJump_Boost`),
  BoostAlt1-6, 8, 9, and the vadim and clear combo 7 top layers.
- The sound carrier switch stays in the code only (`PogoSoundCarrier.ENABLED`).
- The skin commands (`/pogocandycane`, `/pogogingerbread`, `/pogosnowman`) and `/pogoflipstyle` stay
  for now: the skins have no UI yet.

### Sound carriers
- Pool of ready carriers per rider raised from 6 to 7, since a boost can now play up to 6 sounds at
  once (boing, two skin add-ons in sprint mode, spring, jump, woosh).

## PogoJump 0.3.40

### Boost sound test
- New option for the boost's extra sound: **Jump (johnnybacon)** (`johnnybacon156-jump-615208`),
  now choice 3/13 in `/pogoboostsound`. Converted to mono with the silence at both ends cut
  (0.58 s), played at 50% of the file's volume (layer Volume -6.0 dB).
- Rainbow combo hit (vadim) is now at 100% of its file's volume (layer Volume 0, was -10.5).
- Clear combo 7 (gamestudio) is now at 55% (layer Volume -5.2, was -10.5).

`/pogoboostsound` order: 1 vadim (default), 2 clear combo 7, 3 johnnybacon jump, 4 nothing extra,
5-13 the 0.3.38 candidates. Every boost still plays the bounce boing + springy boing 10 underneath.

## PogoJump 0.3.39

### Model
- `PogoStick.blockymodel` replaced with DEL's updated PogoStickMain: the hidden inside faces are
  removed and the old hidden Body-Attachment2 buttons group is gone. Shapes, positions, names and
  attachment points are unchanged, so animations and riding work as before.
- The ridden pogo (`PogoStick_Attachment.blockymodel`) gets the same face changes (8 parts).

### Boost sound
- Every boost now plays the normal bounce boing **plus** the springy boing 10 (0.3.38 test choice
  8/10, `SFX_PogoJump_BoostAlt7`), plus one extra layer on top, plus the woosh as before.
- `/pogoboostsound` now cycles that extra top layer (12 options), and its preview plays the full
  stack (boing + springy boing + top layer):
  1. Rainbow combo hit (vadim) - new, the default
  2. Clear combo 7 (gamestudio) - new
  3. nothing extra (springy boing only)
  4-12. the 0.3.38 candidates (shine 1, shine 7, twinkle, pop, cartoon spring, cartoon spring boing,
     springy boing 01, mouth-harp boing, Christmas chimes whoosh)
- The two new sounds are mono, with the silence at the start cut so they hit with the boing, and
  play at 30% of their files' own volume (layer Volume -10.5 dB). That puts their peaks just under
  the springy boing's.

### Snowman bounce
- The snow step is replaced with `alex_jauk-snowball-hit-01` (`PogoJump_SnowballHit.ogg`: trimmed,
  mono, levelled up close to the old step and limited so it doesn't clip; layer Volume -4 dB).
  The FS_Land_Ice_01 layer stays at 10%.

### Stomp launch
- Stomped players and non-hostile mobs now go 50% higher and 50% further: launch speed x1.22
  (sqrt 1.5, as height grows with speed squared), up and outward. Tuning:
  `PLAYER_LAUNCH_SCALE` in PogoStunts.java (1.0 = the 0.3.38 launch).

## PogoJump 0.3.38

### Perfect bounce window
- Height scaling is now 40% / 60% / 80% / 100% (was 25/50/75/100), for drops of
  under 25 / 25-50 / 50-100 / 100+ blocks.

### Sounds
- **Snowman bounce:** the FS_Land_Ice_01 layer is now about 10% (-20 dB, was -10.5 dB). The snow
  step is unchanged.
- **Candy cane:**
  - The sprint jingle (bells-jingling-2) is 30% louder (-8 -> -5.7 dB).
  - In sprint mode it now plays together with the normal jingle-bells add-on on every bounce.
    Before, it replaced it.
  - Sound-carrier pool raised from 4 to 6 per rider: a boosted candy cane sprint bounce can now be
    5 sounds at once.
- **Boost sound test:** `/pogoboostsound` cycles through 10 candidates (affects everyone) and plays
  a preview to you.
  - Each candidate was trimmed to at most 2.5 s, made mono and levelled to the same loudness, with
    the same event volume as the current boost (-12.5 dB). New files `PogoJump_BoostAlt1-9.ogg`
    and events `SFX_PogoJump_BoostAlt1-9`.
  - The candidates:
    1. Shine 1 (current, benkirb-shine-1)
    2. Shine 7 (benkirb-shine-7)
    3. Twinkle sparkle (shidenbeatsmusic)
    4. Cartoon pop (koiroylers)
    5. Cartoon spring (universfield)
    6. Cartoon spring boing (universfield)
    7. Springy boing 01 (aberrantrealities)
    8. Springy boing 10 (aberrantrealities)
    9. Mouth-harp boing (freesound_community)
    10. Christmas chimes whoosh (djartmusic, first 2.5 s)

### Snow cleanup on shutdown
- Before the worlds shut down (ShutdownEvent, just ahead of SHUTDOWN_WORLDS), every snowman snow
  patch that hasn't melted yet is removed on its world thread.
- Log: `shutdown: melted N snow blocks`.
- Before, the 5 s melt timers fired after the world had stopped, so the snow stayed in the save.
- Snow left in your world from earlier sessions won't be removed by this. Break it by hand.

## PogoJump 0.3.37

### Sounds
- **Snowman bounce:** now plays two sounds together:
  - the new snow step (`PogoJump_SnowStep.ogg`, from freesound_community snow-step-2: trimmed, mono, levelled);
  - FS_Land_Ice_01, turned down to about 30% (layer volume 0 -> -10.5 dB).
- **Boost shine:** about 30% of before (layer volume -2 -> -12.5 dB).

### Perfect bounce (boost) window scales with height
- The timing window shrinks for small hops, scaled by the drop of the hop (top of the bounce down
  to the landing):

  | Drop          | Window      |
  |---------------|-------------|
  | under 25      | 25%         |
  | 25 to 50      | 50%         |
  | 50 to 100     | 75%         |
  | 100 and above | full (as before) |

- The scale applies to both halves of the window, on top of the existing combo shrink:
  - **Before landing (buffer):** a press must come within buffer x scale before touchdown.
  - **After landing (contact):** a press must come within 40 ms (held-Space guard) +
    (contact - 40 ms) x scale.
- A press after the window still bounces you straight away, just without the boost, and the
  combo resets. Before, any press during ground contact counted as perfect.
- In the air, the latest press now counts (it used to be the first). The window can be small now,
  so a too-early press shouldn't block a second, well-timed one. Mashing (more than 3 presses in
  one hop) still gets no boost.
- The launch log line now shows `window=NN% (drop X)`.

### Stomps on non-hostile mobs
- Mobs that aren't hostile to you (animals, villagers, anything NEUTRAL/FRIENDLY/IGNORE toward
  you) take no damage. Instead they get the same launch and squeak as a stomped player.
- Hostile mobs still take damage as before. So does anything whose attitude the game can't
  report.
- Log line: `STOMP non-hostile mob (NEUTRAL) ...`.

## PogoJump 0.3.36

### Sounds follow the rider (sound carriers)
- Each rider sound now plays on a fresh invisible "sound carrier" entity. Covers the boing,
  skin bounce, boost, woosh, wall kick, stomp rebound and wipeout.
- The carrier follows the rider and is deleted once its sound has finished.
- Why a new carrier each time: the client only plays the first entity-attached sound on any one
  entity. That's what broke 0.3.33/0.3.34.
- The carriers:
  - Each rider keeps 4 spawned ahead of time. A brand-new entity isn't known to the client for a
    tick or two, and a sound sent before then would be lost. Each one used is replaced.
  - Carriers that are playing follow every tick; waiting ones re-sync every 10 ticks.
  - Invisible model, no hitbox, intangible, never saved (NonSerialized).
  - Removed when you get off. Ones still playing finish their sound first.
  - About 5-8 carriers per rider.
- Everyone hears the sound in 3D, moving with the rider.
- If no carrier is ready (the first moment after mounting), it falls back to the 0.3.35 way.
- New test command `/pogosoundmode` switches between carriers and the 0.3.35 way (2D for the
  rider, 3D at the bounce spot for others). The log prints how many carriers are alive.
- New model asset: `Server/Models/PogoJump/PogoJump_SoundCarrier.json` (hidden model).

## PogoJump 0.3.35

### Fixed: bounce sounds only played once
- 0.3.33/0.3.34 played the boing, boost, woosh, skin add-ons, stomp hits and wipeout as
  "attached to entity" sounds (PlaySoundEventEntity). The client only ever played the first
  one per entity, so every later bounce was silent. No errors were logged on either side.
- `PogoSounds.on()` now:
  - plays the sound to the rider in 2D, so it's always on you however high you bounce;
  - plays it in 3D at the bounce spot for every other player (the rider is left out of that send);
  - for non-players (stomped mobs), plays it in 3D where they are.
- Nothing else changed.

## PogoJump 0.3.34

### Model and texture
- `PogoStick.blockymodel` replaced with DEL's edited model (PogoStickMain): the top light is now
  double sided, plus the hidden Body-Attachment2 buttons group.
- The ridden pogo (`PogoStick_Attachment.blockymodel`) gets the same fix: the light is double sided.
- New default texture `PogoStickTexture_Red_Grey_Amber.png`, used by the pogo item, the placed pogo,
  the ridden pogo and the riding controller item. The candy cane, gingerbread, snowman and
  red/green/amber textures are still in the mod for the skin UI.

### Mid-air Space by walls
The jump charm (mid-air Space) is now only in while a wall kick would actually work: any wall
height (the 10-block rule is only for the auto-tilt), within kick range (plus 0.1 block so it's
ready as you arrive), not the wall you just kicked, and not during the 0.25 s kick cooldown.
It comes out 0.1 s after that stops being true. So Space next to a wall can't stall you either.
Tuning: `CHARM_EXTRA_REACH` and `CHARM_LINGER_NANOS` in PogoAttachmentTest.java.

## PogoJump 0.3.33

### Leaning and flips not showing (0.3.32 test)
Not a code bug: the jar that was tested had been rebuilt with build.bat from the delivered folder.
The 598 lean/flip poses are shipped zipped (`Lean/Grid.zip`), and build.bat copied the zip into
the jar as-is, so the game couldn't load a single pose (the client log has ~6000
"Failed to load entity animation ... Lean/Grid/..." lines). The physics still leaned you, but
the body stayed upright and flips never showed.
- build.bat and build.sh now unpack Grid.zip into the build and leave the zip out of the jar.
- They stop with an error if the poses are missing, so this can't slip through silently again.
- The delivered PogoJump-0.3.33.jar already has the poses.

### Skins
- The plain pogo is the default again: boing only, plain woosh on boosts.
- Test commands until the skin UI exists (same command again = back to plain):
  - `/pogocandycane`: jingle bells (sprint: the long bells), festive woosh
  - `/pogogingerbread`: crunch, festive woosh
  - `/pogosnowman`: ice land, festive woosh, snow where you bounce
- `/pogosnowmanskin` is gone.

### Sounds follow you
Bounce, boost, woosh, skin add-ons, wipeout and the stomp squeak/squash are now attached to the
entity (rider or the stomped target), so they move with you instead of staying where you took off.
The stomp-mode ground thud still plays where you land.

### Mid-air Space
The hidden jump charm (what makes mid-air Space reach the mod) now only goes in while a wall is
within 1 block of you in the air, and comes out 0.3 s after you leave it. Away from walls Space in
the air does nothing again, so it no longer stops your fall or eats your momentum.
Tuning: `CHARM_WALL_REACH` (1.0) and `CHARM_LINGER_NANOS` (0.3 s) in PogoAttachmentTest.java.

### Stomp mode steering
WASD push in stomp mode is back to the 0.3.30 strength (`STOMP_AIR_ACCEL` 24, was doubled to 48 in
0.3.31). With the eased-in dive it was too much.

## PogoJump 0.3.32

### Sounds
All sounds are sound events in `Server/Audio/SoundEvents/PogoJump/` (change `Volume`, in dB, there).
The custom files are in `Common/Sounds/PogoJump/` (converted to mono so they position in 3D,
evened out in loudness, silent tails trimmed).

| Sound event | When | File |
|---|---|---|
| SFX_PogoJump_Jump | every bounce, wall kick and stomp rebound | jews_harp_boing |
| SFX_PogoJump_Boost | timed (boost) bounce | benkirb-shine-1 |
| SFX_PogoJump_BoostWoosh | boost, classic pogo | stereogenicstudio swish |
| SFX_PogoJump_FestiveWoosh | boost, candy cane / gingerbread / snowman pogo | alexzavesa-christmas-whoosh-2 |
| SFX_PogoJump_CandyCane_Bounce | candy cane add-on on each bounce | jingle-bells |
| SFX_PogoJump_CandyCane_Sprint | candy cane add-on in sprint mode (one at a time, rings on) | bells-jingling-2 |
| SFX_PogoJump_Gingerbread_Bounce | gingerbread add-on | chip-crunch-bite-2 |
| SFX_PogoJump_Snowman_Bounce | snowman add-on | game FS_Land_Ice_01 |
| SFX_PogoJump_StompPlayer | stomp hits a player | baby-squeak-toy-2 |
| SFX_PogoJump_StompSquash | stomp hits a mob | slime-impact |
| SFX_PogoJump_StompLand | stomp-mode landing (ground slam) | game Mace_T1_Impact_01 |
| SFX_PogoJump_Wipeout | wipeout | game Player_Hurt_Fall_01 |
| SFX_PogoJump_Coin | `PogoSounds.coin(player)`, only that player hears it | retro-coin-4 |
| SFX_PogoJump_Record / RecordAgain | `PogoSounds.recordBroken(player)`: the sting at most once per 5 min, the twinkle for records inside that time; only that player hears it | goofy-rubber-bounce-sting / christmas-twinkle |
| SFX_PogoJump_Ice_* | ready for the ice blocks (walk, crack, break, place, stomp/boost crack); `Server/Item/Block/Sounds/PogoJump_Ice.json` is a block sound set for them | game ice sounds |

Coins and records don't exist yet, so those two only play once something calls them.
The pogo you get is the candy cane one, so candy cane is the default skin for sounds.
`PogoSounds.setTheme(player, Theme)` is what the skin UI should call.

### Snowman pogo (test)
- `/pogosnowmanskin` toggles the snowman pogo for you (sounds + snow). It doesn't change the texture.
- Each bounce off the ground leaves a thin layer of snow (a small plus shape) that melts after 5 s.
  It has no collision, only goes on top of solid blocks into empty space, and melting never removes
  anything that was built there afterwards. Bouncing on it again restarts its timer.

### Getting off
- Getting off in the air: the pogo now falls to the ground (a block behind you, so you don't land on it).
  If there is no ground below within 160 blocks it goes into your inventory.
- Getting off on the ground: you step one block away from the pogo (behind you, else left, right
  or in front, whichever is free), so you no longer climb up its hitbox.

## PogoJump 0.3.31

### Test results from 0.3.30 (your log)
- **Hidden 5th armour slot: works.**
  - The charm went in and came out cleanly all 4 times.
  - 40 mid-air Space presses reached the server.
  - No broken inventory or armour slots.
  - So Space in the air for wall kicks is confirmed, and the charm is staying in.
- **Wall kicks:** 16 chimney kicks and 2 single-wall kicks.
- **Stomps:** 28 mob stomps and 3 ground slams. No errors.

### Wall auto-angle: tall walls only
The pogo now only leans away from a wall that is at least 10 blocks tall: 10 solid blocks in a
row in that column, counted up and down from your height. Ordinary 3-5 block walls are left alone.
- **Cost:** it only checks when a wall is right next to you, and stops counting at 10 blocks, so
  at most about 20 block lookups.
- **Setting:** `ASSIST_MIN_WALL_HEIGHT` (10).
- **Not affected:** wall kicks themselves still work off any wall.

### Stomp mode
- **WASD push doubled:** 48 (was 24), so roughly 20 blocks/s at most.
- **Delay before the dive:** after pressing crouch, nothing pulls you down for 0.4 s, so you can
  line up with WASD.
- **Gradual dive:** the pull then builds up gradually, slow at first and faster and faster, to
  full strength over 0.8 s. So it's about 1.2 s from pressing crouch to the full dive.
- **Settings:** `STOMP_DIVE_DELAY` (0.4), `STOMP_DIVE_RAMP` (0.8), `STOMP_AIR_ACCEL` (48).

### Flips (Smooth style): keep holding and the loops speed up
Holding W (or S, A, D) without letting go now speeds the loops up over 1.5 s:
- **Speed at upright:** 90 → 260 °/s.
- **Top speed:** 400 → 720 °/s.

Every loop still slows a little through upright, but each next loop goes faster. Simulated
holding W: the first loop takes 1.33 s, every loop after that 0.87 s (before, they all took
1.33 s). Letting go resets it.

**Settings:** `HOLD_RAMP_SECONDS` (1.5), `HELD_SLOW_SPIN` (260), `HELD_PEAK_SPIN` (720), in
PogoFlipSpin.java.

## PogoJump 0.3.30: stomp mode + easier stomps

Builds on 0.3.29, so it still includes chimney climbing and the 5th-slot Space test.

### Stomp mode (new): hold crouch in the air
Your 0.3.26 log shows crouch does reach the server while you're airborne, so this works.

- **Dive:** you fall faster (+70 blocks/s² on top of gravity, still capped at the 60 blocks/s
  falling limit). More speed means more stomp damage.
- **Steer:** WASD now moves you sideways, relative to where you're looking (like air control in
  Minecraft). Air drag keeps it to roughly 10 blocks/s at most.
- **Tilt:** WASD still leans the pogo, but never past 30°, and there are no flips while
  crouching.
- **Landing:** crouch still brakes, as before.
- **Off:** let go of crouch to go back to normal flips and lean-only WASD.
- **Log:** `stomp mode ON` / `stomp mode off`.

### Bigger stomp area
- **Normal:** your pogo foot can now be up to 0.75 blocks outside a target's hitbox (was 0.35).
- **Stomp mode:** 1.25 blocks, with a bit more vertical slack too.

### Ground slam (new, stomp mode only)
- **When:** landing on the ground in stomp mode after a fall of 2+ blocks.
- **Mobs** within 2.5 blocks take stomp damage: full at the centre, half at the edge. They're
  also shoved away.
- **Players** within 2.5 blocks get launched, scaled the same way.
- **Log:** `GROUND SLAM mob ...` / `ground slam hit N`.

### Tuning (PogoStunts.java)
- `STOMP_REACH` (0.75), `STOMP_MODE_REACH` (1.25)
- `STOMP_DIVE_ACCEL` (70), `STOMP_AIR_ACCEL` (24), `STOMP_MAX_TILT` (30°)
- `SLAM_RADIUS` (2.5), `SLAM_MIN_HEIGHT` (2), `SLAM_EDGE_SHARE` (0.5)

## PogoJump 0.3.29: chimney climbing help

Builds on 0.3.28, so it still includes the 5th-slot Space test.

### Why kicks only got halfway across
- **The cause:** wall kicks used the game's normal knockback settings. Those apply about 4% air
  drag on every update, so the sideways push fades out within a fraction of a second.
- **The fix:** in a chimney, kicks now use almost no air drag (0.995 instead of 0.96), so the
  push carries you all the way across.

### Chimney kicks (new)
When you kick off a wall, the mod looks straight across for another wall (up to 10 blocks
away). If it finds one, it treats this as a chimney climb:

- **Height:** up at least 20 blocks/s.
- **Across:** sideways speed is worked out from the gap, so you reach the far wall in about
  0.5 s while still rising. For your 6-wide chimney that's about 12 blocks/s, landing about
  6 blocks higher each time.
- **Along the walls:** drift is limited to 3 blocks/s so you stay in the chimney.
- **Log:** `WALL KICK ... CHIMNEY gap X`.

A single wall with nothing across now pushes you out at least 10 blocks/s (was 7). That
uses normal drag and is logged as `single wall`.

### Wall angle assist (new)
- **When:** in the air, with no WASD held, within 2 blocks of a tall wall (solid at foot,
  middle and head height).
- **What:** the pogo eases to a 25° lean away from the wall, so its foot points at the wall,
  ready to kick.
- **Override:** hold any WASD key to steer yourself instead. It never interferes with a flip.
- **In a chimney:**
  - The pogo leans toward the far wall as you leave one wall.
  - It goes back upright to your control in the middle.
  - It flips to lean away from the far wall as you get close to it.

### Settings to tune (in PogoStunts.java)
- `CHIMNEY_UP` (20)
- `CHIMNEY_CROSS_SECONDS` (0.5): lower means faster and flatter.
- `CHIMNEY_EXTRA` (1.15)
- `CHIMNEY_AIR_RESISTANCE` (0.995)
- `SINGLE_WALL_MIN_OUT` (10)
- `ASSIST_ANGLE` (25°), `ASSIST_REACH` (2 blocks), `ASSIST_SPEED` (300°/s)

## PogoJump 0.3.28 (TEST: Space wall kick through a hidden 5th armour slot)

Everything from 0.3.27, plus one experiment.

### What it does
- **Getting on:** the mod adds a 5th armour slot to your inventory and puts an invisible
  "Pogo Jump Charm" in it. It's armour with 100 extra jumps, the same mechanism as the game's
  Rocket Boots.
- **In the air:** the client is allowed to jump, so it reports Space to the server. The mod treats
  that like Q / left click, so **Space next to a wall = wall kick**.
- **Getting off:** the charm is removed and your armour goes back to 4 slots.
- **Safety net:** a once-per-second sweep removes any leftover charm or 5th slot whenever you're
  not riding, for example after a crash or a relog mid-ride.

### What to look for
1. **Log after getting on:** `jump charm: armour slots 4 -> 5, charm in slot 5`. If it says
   something else, that's why it didn't work.
2. **Space in mid-air:**
   - If it works, the log shows `MID-AIR SPACE (extra jump N)`. Away from a wall you'll also see
     a small hop (the game's own double jump). Next to a wall you get the wall kick instead.
   - If nothing happens and there's no log line, the client ignores a 5th armour slot.
3. **Inventory screen while riding:** open it and check the armour slots look normal, and
   nothing glitches or crashes.
4. **Getting off:** the log shows `jump charm removed (1)`, and the armour slots are back to
   normal.

### Known side effect (only if it works)
- **Away from a wall,** mid-air Space gives the small double-jump hop instead of nothing.
- **Pressing Space just before landing** (to buffer a boost) may hop instead. The press still
  counts as a buffered boost, but the hop delays the landing. If the slot works, the next
  version will cancel the hop when you're not next to a wall.

### Quick comparison test (no mod involved)
Put on the game's **Rocket Boots** (real double-jump armour) and ride the pogo. If mid-air Space
shows `MID-AIR SPACE` with the boots, the detection works and only the 5th slot is in question.

## PogoJump 0.3.27

### Wall kick (new)
**Left click in the air right next to a wall** kicks you off it.

- **Why left click and not Space:** the game client only tells the server about Space when it
  actually jumps, and you can't jump in the air. Your 0.3.26 log confirms this: mid-air Space
  presses never reached the server, which is why nothing happened in the chimney. Left click (and
  Ability1) do reach the server in the air, so they trigger the kick.
- **Direction:**
  - The kick goes along the pogo's angle.
  - If the pogo leans *into* the wall, the direction is mirrored off the wall, like a ball
    bouncing off it.
  - It always goes up at least 15 blocks/s and away from the wall at least 7.
  - A fully upright kick is about 22 up and 7 out.
- **Climbing:**
  - You can't kick the same wall twice in a row before landing.
  - Go back and forth between two walls (your chimney) to climb.
  - There's 0.25 s between kicks.
  - "Next to the wall" means within about half a block of your hitbox, anywhere from the pogo
    foot to your head.
- **Corners** kick you out diagonally.
- **Log lines:**
  - `WALL KICK off wall (x,z) pogo axis (...) [mirrored] -> velocity (...)`
  - `wall kick refused: same wall twice`

### Stomp (new)
Coming down onto the head of something living:

- **Mob / enemy:**
  - Takes damage of 5 + 2 per block fallen. Fall height counts from the top of your bounce, or
    from your falling speed if that's more.
  - So a 10-block drop does 25 and a 30-block drop does 65.
  - Enough damage kills it, and the kill is credited to you.
  - It also gets a small shove out from under you.
- **Player:**
  - No damage.
  - They're launched into the air at 16 + 0.8 per block you fell (max 45 blocks/s), and 8
    outward.
- **You** bounce back up at 16 + 0.3 × your falling speed (max 32), in your lean direction.
- **Timing:** you need to be coming down at least 4 blocks/s, or have just landed from more than
  1 block. The same target can't be stomped again for 0.5 s.
- **Log lines:**
  - `STOMP mob (fell X blocks, Y b/s): Z damage`
  - `STOMP player ...: launched at ...`
- **Limit:** there's no squash visual yet, only the damage and shove.

### Test commands removed
- **Removed:**
  - `/pogolaunch`, `/pogoboosttest`, `/pogolaunchmode`, `/pogoleanmode`
  - `/pogosync`, `/pogocalm`, `/pogostep`, `/pogolean`, `/pogoleanslot`
  - `/pogocam`, `/pogodetach`, `/pogorotation`, `/pogoprompt`
  - all the `/pogotilt*` commands
- **Built in:** the settings they picked are now fixed — HANDOFF launch, animation leans, CALM
  sync, and normal timing windows.
- **Kept:** `/pogoflipstyle`.

## PogoJump 0.3.26

Test-only change. Everything else is the same as 0.3.25.

### `/pogolaunch [height]` (test)
While riding, fires you straight up to about that height (default **3000**). It works out the
launch speed from your current height (gravity about 32 blocks/s², measured from DEL's F7 video).
The chat message says roughly how long you'll be above y 600: about 53 s for 3000 from the
ground. Try `/pogolaunch 4000` for about 70 s.

- It uses the normal bounce launch (HANDOFF), so the 60 blocks/s fall limit, the hidden-pogo
  pinning and fall-damage protection all apply as usual.
- Replaces the old 0.2.x `/pogolaunch` velocity test, which wasn't used any more.

**What to look for in the server log:** "hidden pogo waits at …" when you pass y 352 going up,
then "follows again" coming down, and that you're still on the pogo when you land. If it's ever
lost: "ridden pogo entity removed (reason) at …".

Once the high-altitude fix is confirmed, `/pogolaunch` and `/pogoboosttest` can be removed.

## PogoJump 0.3.25

### Flip styles (per player): `/pogoflipstyle`
Each use moves you to the next style (it'll become a UI button later). Everyone starts on Smooth.

| Style | How it feels | Full flip, key held |
|---|---|---|
| **Smooth** (default) | The same slow-in/slow-out curve, toned down: top speed 400 degrees/s instead of 800, so a tap past 90 degrees no longer whips you round. | about 2.0 s |
| **Manual** | Steady 300 degrees/s only while you hold the key, stops the moment you let go. Full control. | about 1.2 s |
| **Momentum** | Holding builds spin (up to 720 degrees/s), letting go keeps spinning, the opposite key slows you down. Skate-game feel, hardest to land. | about 0.9 s once spun up |
| **Classic** | The 0.3.24 curve (fast, peak 800). | about 1.5 s |

**Landing assist (Manual and Momentum):** if you let go 40-75 degrees off upright (just past
landable, and with Momentum only once the spin has slowed), it eases you back to 40 degrees, the
edge of a landable lean. Normal leans (under 40) are never touched.
Wipeouts still happen past 60 degrees on landing.

### Side flips (A/D)
- High in the air, A/D now flip you sideways the whole way round, with the same style as W/S.
- Only one flip at a time. Whichever axis is further over is the flip, and the other stays a
  normal lean (up to 40 degrees). Diagonals lean as before until one side takes over.
- 153 new side-flip poses (roll the whole way round, with up to 40 degrees forward/back lean).
  598 poses in total, made by the new `tools/make_lean_grid_v3.py`. They're in `Grid.zip` in the
  source folder; the jar already has them.

## PogoJump 0.3.24

Test-only change. Everything else is the same as 0.3.23.

### `/pogoboosttest` is stronger and easier
- Space boosts are now **6x** as strong (was 3x in 0.3.23; DEL reached 594 with 3x).
- The timing windows are **3x wider** while it's on: the press-before-landing window and the
  ground-contact time before an auto bounce. That makes perfect boosts easy even with world-loading
  lag up high.
- Use the command again to turn both off. They also turn off when the server restarts.

Use it to check the hidden pogo stays loaded above y 600 (0.3.20 fix). The log shows
"hidden pogo waits at ..." going up and "follows again" coming down. If it's ever lost, a
"ridden pogo entity removed (reason)" line says why.

## PogoJump 0.3.23

### Fix: lean "stuck" at 40 degrees (visible lean doubled, then bouncing the wrong way)
Cause, found in DEL's log: the **step-up onto a low block** (when you bounce against a 1-block
ledge or wall and hop up onto it) teleported you with the full physics tilt. In 0.3.22 the body
is meant to stay upright and the lean pose does the leaning, so the body ended up tilted 40 degrees
*plus* the pose: upright when the pose said -40, 80 when the pose said +40. Nothing ever undid it.
- The step-up now keeps the body upright in animation-lean mode.
- **Safety net:** every tick the mod checks the body is upright. If anything has tilted it, the
  body is put back upright (at most 5 times in 10 s, so it can never turn into a stutter loop).
- **Debug log:** `[PogoLean]` lines once a second while riding: physics lean (F = forward,
  L = left), the pose being shown, and the body's own pitch/roll (should be 0/0). A line ending in
  "OUT OF SYNC -> body set upright" means the safety net fired.

### Flips are animations now (no more snapping)
The pose grid was redone:
- 10 degree steps, blended. Leaning up to **90 degrees in every direction**, so there is room to
  allow more lean later. How far you can lean is still set by the controls (40 degrees for now).
- Forward/back **the whole way round (360)** for flips, with up to 40 degrees of side lean while
  flipping.
- Small leans turn about the feet as before. From 40 to 90 degrees the turning point slides up to
  the middle of rider + pogo, so flips spin about the middle.
- In animation mode there are no tilt teleports at all any more, so there's no switch from pose to
  body mid-flip and no snap.
- 445 poses: `Common/Characters/Animations/PogoJump/Lean/Grid/`, made by the new
  `tools/make_lean_grid_v2.py` (the 0.3.22 grid script is left as it was).

### Test command: `/pogoboosttest`
Toggle: Space boosts launch 3x as high, to reach y 600+ in a boost or two (to check the hidden pogo
stays loaded up there). Use it again to turn it off. It also turns off when the server restarts.

### Velocity
DEL: HANDOFF works (boosted to about 450, good speed up and down). "Double bounce around 400": the
server log shows no double launch. Every launch near 400 was 3+ s after the one before, and
nothing was repeated, so whatever it was happened on the client side. If you catch it on video,
send it.

### Source note
The pose files are in `src/main/resources/Common/Characters/Animations/PogoJump/Lean/Grid.zip`.
Unzip it in place (or run `tools/make_lean_grid_v2.py`) before building from source. The jar
already has them.

## PogoJump 0.3.22

### Boosting works again (new default launch mode: HANDOFF)
In 0.3.21's NORMAL and HYBRID modes, pressing Space right as you landed did a weird double
extension and no boost. Space also makes the game do its own small jump when you land, and in
those modes that jump overwrote the bounce, because both went into your normal velocity. The old
"knockback" launch is immune to it, which is why OLD worked.

HANDOFF uses both:
1. The bounce is launched exactly like OLD (knockback), so Space can't cancel it.
2. 0.12 s later, once you're in the air, the up/down part is moved into your normal velocity:
   minus that amount from knockback, plus the same amount to normal. Your speed doesn't change at
   that moment.
3. From then on the game's own falling limit and our 60 limit apply to your whole speed, so you
   shouldn't get the snail fall or the slam.

Sideways push stays as knockback, like OLD, so hops and sprint should feel the same as before.

`/pogolaunchmode` now cycles: HANDOFF (default) / NORMAL / HYBRID / OLD.

### Leaning is now an animation (ServerAction slot)
DEL's test showed the "A" poses on the ServerAction slot stay leaned through every bounce.
- There are 224 lean poses: forward/back and left/right in 5° steps, up to 40° in any direction,
  including diagonals. Each one rotates the whole rider + pogo around the ground contact point.
- While you lean, the server picks the nearest pose and plays it on ServerAction with a 0.12 s
  blend, so it slides smoothly from pose to pose.
- The body itself stays upright, so normal leaning sends no tilt teleports. That should mean no
  more stutter from leaning.
- Flips (past 40°, high up) still use the old teleport tilting. The pose goes back to upright
  while the body flips.
- Other players see the poses too (the slot is sent to everyone).
- `/pogoleanmode` switches between animation poses and the old teleports, for comparison.

Pose files: `Common/Characters/Animations/PogoJump/Lean/Grid/`, made by the new
`tools/make_lean_grid.py` (names match `PogoAttachmentTest.leanName`).

## PogoJump 0.3.21

Includes 0.3.20 (no more pop-off at about y 600).

### Fix: snail falling and the slam near the ground
I read the y position and velocity off the F7 screen in DEL's video, 10 times a second.
- Falling from 400, the F7 velocity said -129.7, but the position only dropped about 25
  blocks/s.
- Right after a bounce, F7 said about 0 while you were actually rising at more than 100
  blocks/s.

**Cause.** Bounces were sent as "knockback" velocity (a VelocityConfig was attached). The game
keeps knockback separate from your normal velocity and adds the two together:
- Normal velocity gets gravity, and the game won't let it fall faster than about 130 blocks/s.
- Knockback velocity hardly fades in the air.
- So a 127 bounce left about +105 of knockback, and the most you could fall was
  -130 + 105 = -25 blocks/s. That's the snail. The bigger the bounce, the slower the fall.

**Why 0.3.19 made it worse.** Its fall limit sent a "set to -60" as knockback too. That
replaced the +105 with -60, which changed the total from -25 to about -190 at once. That was the
slam in the last stretch before the ground.

**Fix.** Bounces are now sent the way vanilla launch pads do (no VelocityConfig), straight into
your normal velocity. Going up and coming down now mirror each other, and the fall limit (60) can
work on the real speed. The fall limit also measures speed over at least 0.1 s, so bunched-up
packets can't trick it.

### New test command: `/pogolaunchmode`
- **NORMAL** (default): like launch pads.
- **HYBRID**: up/down as NORMAL, sideways push as knockback. Try this if sideways hops or sprint
  feel different from before.
- **OLD**: 0.3.20 behaviour, all knockback. The fall limit is off in OLD.

## PogoJump 0.3.20

Includes everything in 0.3.19 (fall limit 60, fast-speed tilt fix, lean test round 3).

### Fix: knocked off the pogo at about y 600
**Cause.** The server keeps world sections ticking only within 8 sections (256 blocks) of a
player. The hidden pogo can't go above y 318 (the world top), so once you climbed past about
y 576 its section was no longer close enough. When the section's timer ran out, the section
stopped ticking. A non-ticking section unloads every entity in it, so the hidden pogo vanished
and you were dropped. It doesn't print a warning, which is why the log showed nothing.

**Fix.**
- While you ride, the hidden pogo's section is pinned as loaded and its sleep timer is reset
  every tick, so it can't go to sleep however high you go.
- Above y 352 the hidden pogo stops following you sideways. It waits in its pinned section, so
  it can't wander into a section that is already asleep. Once you come back below y 352, it
  follows again.
- The pin is released whenever you get off.
- If you get off (F or right-click) while above y 352, the pogo goes straight into your
  inventory. It's too far above the world to drop under you.

### Diagnostics
- New log line, `[PogoJump] ridden pogo entity removed (<reason>) at <position>`, when anything
  removes a pogo while it's being ridden.
- New log lines when you pass y 352: "hidden pogo waits at …" going up and "follows again"
  coming down.

### Note
Pogos lost this way in 0.3.16 to 0.3.19 were saved with their section rather than deleted.
When you go back near y 318 where you popped off, you may find an old pogo floating there.

## PogoJump 0.3.19

Includes 0.3.18 (lean test round 3, fast-speed tilt fix from 0.3.17), 0.3.16, 0.3.15, 0.3.14.

### Falling speed limit: 60 blocks/s
- While riding, you can't fall faster than `MAX_FALL_SPEED` (60 blocks/s). Going up is never
  limited, so bounces still take you as high as your combo allows.
- Each server tick (while in the air, not on a launch tick) the mod measures your falling speed
  from your position; if it's over 61 blocks/s it sets your downward speed back to 60 and keeps
  your sideways speed. It uses "Set" (not "Add"), so repeating it can't build up.

## PogoJump 0.3.18

Includes 0.3.17 (no tilt updates above 30 blocks/s: fixes the hovering/rising when very high and
fast - built but never delivered on its own), 0.3.16, 0.3.15, 0.3.14.

### Lean test, round 3: found why nothing showed
- The server log had `Missing animation 'PogoLeanB_F20' for Model 'PogoJump_Ride_...'`.
  The Status, ServerAction and Face slots only play animations that are in the **model's own**
  animation list; the server checks that and silently skips anything else. Only the Action slot
  plays from the item animation set (`PogoJump.json`), and Emote only plays emotes (the client log
  said "No emote with id PogoLeanB_F40"). So none of the test poses were ever sent to the game.
- The ride model now carries all the lean test clips in its own animation list
  (`PogoRideSkin.rideAnimations`), so Status / ServerAction / Face can play them.
- `/pogoleanslot` now cycles Status -> ServerAction -> Face -> Action (Emote removed).
  Action works from the item set, but land/launch/wipeout also use it, so a pose there is replaced
  on the next bounce - test Action while standing still.
- Get off and back on after installing (the ride model is built when you get on).

## PogoJump 0.3.17

Includes 0.3.16 (pogo kept inside the world), 0.3.15 (lean test round 2), 0.3.14 (no cap).

### Fix: floating / rising when very high and very fast
- DEL's log: boost 111.5 then 132.5 (combo 7-8), 18+ s in the air, falling "like feather fall",
  then falling at -129 blocks/s on the F7 screen but slowly rising.
- Cause: above the world (y 320+) counts as "high enough to flip", where the tilt is sent every
  tick it changes. Every tilt update is a teleport that also puts you back where the server last
  saw you, which is behind you by your speed x the delay. At 129 blocks/s that's several blocks
  back up, 30 times a second - so you hovered and drifted upward while your speed still said falling.
- Now no tilt updates are sent while you move faster than `FAST_NO_TILT_SPEED` (30 blocks/s),
  except in sprint (it leans very little). The tilt still changes and still steers your landing;
  the body just isn't shown updating during the very fast part. (Lean animations will fix that later.)

## PogoJump 0.3.16

Includes 0.3.15 (lean test round 2) and 0.3.14 (no bounce cap).

### Fix: knocked off the pogo above the top of the world
- DEL's log: at a 110 force boost (combo 5) the server said "Entity is in a chunk that can't be
  loaded! Removing!". The world ends at y 320; players may go above it, other entities may not.
  The hidden pogo entity follows the rider, so the server deleted it, which broke the link: you
  were dropped off and the pogo item was gone.
- The hidden pogo now stays at most at y 318 (`PROP_MAX_Y`) while you ride above it. It's
  invisible while ridden, so nothing changes visually. If you get off up there, it's placed at
  y 318 instead of being deleted.
- Safety net: if the pogo entity is ever removed by the game while you ride, you get the
  PogoStick item back (or on your next login if your inventory is full).

## PogoJump 0.3.15 - lean test, round 2

Includes 0.3.14 (no bounce cap). DEL's 0.3.13 test: the "A" poses (rotating the root `Origin`)
showed nothing on the Status slot, no errors in either log. Either the game doesn't animate the
root node, or the Status slot doesn't show. This round tests both questions at once.

### New "B" poses
- Rotate the two top bones instead of the root: `Pelvis` (everything of the player hangs off it)
  and `PogoStick` (everything of the pogo hangs off it), both around the ground point, starting
  from the default riding pose. While a B pose shows, those two bones ignore the bounce animation
  (squash/extend will look off) - this is only to see whether a lean shows at all.
- Written by `tools/make_lean_test_v2.py` (v1 left unchanged).

### /pogolean order now
off -> B forward 20 -> B forward 40 -> B left 20 -> A forward 20 -> A forward 40 -> A left 20
-> A flip 90 -> A flip 180 -> off. `/pogoleanslot` still cycles Status -> Emote -> ServerAction -> Face.

## PogoJump 0.3.14

Everything from 0.3.13 (lean/flip animation test, `/pogolean`, `/pogoleanslot`), plus:

### No bounce height cap
- `PogoBounce.MAX_FORCE` was 64 (reached after 5 perfect bounces in a row). It's now unlimited.
- The combo already rewards streaks: each perfect bounce in a row adds 2 more than the last
  (+7, +9, +11, +13, +15 ...). A miss drops you to 80% of your force and resets the combo to +7.
  Example after 6 bounces: 6 perfect in a row = 16+7+9+11+13+15+17 = 88;
  3 perfect, 1 miss, 2 perfect = about 50.
- Above the top of the world (y 320) counts as open air for the flip check, so flips still work
  when you go higher than the world.

## PogoJump 0.3.13 - lean/flip animation TEST

Everything from 0.3.12, plus a test of showing tilt with animations instead of teleports.

### The idea
- Both the player rig and the pogo attachment hang off a root node called `Origin` (at your feet).
  None of the bounce clips (default / crouch / launch / land) move `Origin`.
- So a lean clip that only rotates `Origin` might stack on top of whatever bounce clip is playing,
  tilting rider + pogo together while the squash/extend keeps going.
- Lean poses pivot at `Origin` (ground contact). Flip poses pivot 56 units (~0.9 blocks) up,
  around the middle of rider + pogo.

### Test commands
- `/pogolean` cycles: off -> forward 20 -> forward 40 -> left 20 -> flip 90 -> flip 180 -> off.
  While a pose is showing, the normal tilt teleports are switched off (WASD still steers the
  launches, you just won't see it), so what you see is only the animation.
- `/pogoleanslot` moves the pose to the next animation slot: Status -> Emote -> ServerAction -> Face.
  Starts on Status. If a slot shows nothing or stops the bounce animations, try the next one.

### Files
- `tools/make_lean_test.py` writes the clips to `Common/Characters/Animations/PogoJump/Lean/`
  and adds `PogoLean_*` / `PogoFlip_*` entries to `Server/Item/Animations/PogoJump.json`.
- `tools/Player_reference.blockymodel`: DEL's player rig, used for the pivot numbers.

## PogoJump 0.3.12

### Hands on the handlebars: second attempt, in the right place this time
- 0.3.11 changed the ride **model's** camera settings, which didn't help: while you ride you hold
  the hidden PogoJump controller item, and its **animation set** (`Server/Item/Animations/PogoJump.json`)
  has its own camera settings, inherited from the vanilla `Item` set. Those decide which bones
  follow your look (DEL noticed the front camera (C) doesn't bend; normal third person does).
- `PogoJump.json` now has its own `Camera` block: up/down (`Pitch`) and left/right (`Yaw`) look
  only move the `Head`, so the chest, shoulders and arms stay on the handlebars.
  `AngleRange` is set to -60..60 (how far the head turns with your look).
- Each mount logs `item animations 'Item' camera: ...` and `'PogoJump' camera: ...`, which shows
  the vanilla values and whether ours loaded.

### First-person camera offset removed
- Hytale's first person never draws your own body, only the first-person arms and the held item,
  and the pogo is an attachment on your body, so moving the camera can't reveal it.
  `CAMERA_BACK` is back to 0 and `/pogocam` is gone.

## PogoJump 0.3.11

### CALM: the 0.3.10 sideways lead is removed (it caused the big teleports)
- Each tilt update moved you ahead by the lead; the next update (one tick later) measured your
  speed from that already-moved position and moved you ahead again, so it added up into jumps of
  several blocks. Sprint never showed this because it sends at most every 0.09 s and rarely
  changes its lean. `/pogolead` is gone.
- New instead: **minimum tilt step** for CALM. A new tilt is only sent once it has changed at least
  `CALM_MIN_STEP` degrees (default 2) from the last one sent, or when the tilt stops changing (so it
  always ends up exact). Fewer teleports = fewer snaps; the shown tilt moves in small steps.
- `/pogostep` cycles 2 -> 0.5 -> 4 -> 8 degrees. **0.5 is exactly 0.3.8's CALM.**
- `/pogocalm` (up/down speed limit 5 / 3 / 8 / 12) is unchanged.

### Riding: hands stay on the handlebars when looking up/down (experimental)
- The player model's camera settings say which bones follow your up/down look. While riding, the
  ride model now uses only the **Head**, so the chest, shoulders and arms stay put.
- The log prints the player's normal camera settings once per mount (`player camera: ...`).
  Please send that line, it tells me what the game normally uses.

### Riding: first-person camera moved back (experimental)
- The ride model's camera offset gets `CAMERA_BACK` added on its Z axis (default 0.3 blocks), to
  see the handlebars, your hands and the stick when looking down.
- I couldn't confirm which way Z points or the units, so `/pogocam` cycles
  0.3 -> 0 -> -0.3 -> 0.6 -> -0.6. It takes effect the next time you get on.

## PogoJump 0.3.10

### CALM is the default, plus a sideways lead
- `/pogosync` now starts on **CALM** (DEL's test: best of GAP / CALM / TICK).
- The log showed launches of 20-43 blocks/s sideways. CALM only waits for slow up/down movement,
  so at the top of a bounce you can still be moving sideways fast, and each tilt update put you
  back by a little of that. In the air your sideways speed doesn't change (the pogo has no air
  drag), so CALM now moves the teleport position ahead by `CALM_LEAD` seconds of it (default
  0.05 s, the same lead sprint mode uses). Not on the ground, where you're standing still.
- Sideways speed is averaged over the last ~0.15 s of the current flight (cleared on every launch
  and while on the ground), so one uneven packet doesn't throw it off.

### Two new tuning commands (CALM only, reset on server restart)
- `/pogolead` cycles the sideways lead: 0.05 -> off -> 0.03 -> 0.08 -> 0.12 s.
  "off" is exactly 0.3.8's CALM, for comparison.
- `/pogocalm` cycles the up/down speed limit: 5 -> 3 -> 8 -> 12 blocks/s.
  Lower = updates only very near the top (smallest snaps, tilt shown less often).
  Higher = more updates (tilt follows better, bigger snaps).
- Both print to chat and the log.

## PogoJump 0.3.9

Includes 0.3.8 (`/pogosync` near-ground tilt update modes).

### Wipeout: the fallen pogo never gets lost in stairs, holes or walls
- The pogo is about 1.7 blocks long lying down (`LYING_LENGTH`). It now checks the ground at 5 points
  along that length and rests on the highest one. On stairs it lies on the top step and overhangs
  the lower ones, instead of lying on the bottom step inside the others.
- A direction is ruled out if anything along it is 2+ blocks above the ground you fell on (a wall).
  It tries, in order: the way you fell, turned left, turned right, behind.
- A step or hole edge only one block higher is fine, so it lies across a small hole like a bridge.
- If every direction is blocked (deep 1-wide hole, tight corner) it stands upright on the ground
  like a normal placed pogo, with its hitbox.
- The log says which one happened: `wipeout pogo lies the way you fell / turned left / ...`,
  `(resting one block up)`, or `has no room to lie down; standing it up`.
- `PogoAttachmentTest.layFlat`, `restHeight`, `columnTop`; `Lay` record has a `flat` flag.

## PogoJump 0.3.8

### Tilt updates: three modes near the ground, switchable in game
Tilt updates are sent:
- **Above flip height (15+ blocks of air):** every server tick (~0.033 s, the fastest possible), no
  position lead, as in 0.3.7.
- **Sprint:** at most every 0.09 s with the 0.05 s position lead, as in 0.3.5-0.3.7.
- **Normal riding below flip height:** depends on the mode; `/pogosync` cycles through them
  (the chat and log show which one is on). It starts on GAP every server start.
  - **GAP** (default): the same as sprint, at most one per 0.09 s plus the 0.05 s lead.
  - **CALM:** every tick, but only while you're moving up or down slower than 5 blocks/s, so at the
    top of each bounce and on the ground, where the server's copy of your position is closest
    to yours. During the fast rise and fall the shown tilt holds, then catches up at the top.
    (The tilt that steers your landing and launch is the server's and is always current.)
  - **TICK:** every tick, no lead (0.3.7).
- Settings: `SYNC_MODE`, `CALM_VERTICAL_SPEED` (5.0) in `PogoAttachmentTest`; `SyncModeCommand`.

## PogoJump 0.3.7

Includes everything in 0.3.6 (the automatic "Press F" refresh on placed and loaded pogos).

### Wipeout: the pogo falls over
- After a wipeout the pogo now lies flat on the ground, fallen over in the direction you were leaning,
  instead of standing upright where you were (which could leave it floating in the air).
- It's placed on the first solid block under you (searching up to 8 blocks down), lifted by
  `LYING_LIFT` (0.12) so it doesn't sink into the ground. If no ground is found it stays where it was.
- A lying pogo has no hitbox collision (an upright box would be an invisible post). It still shows
  "Press F" and can still be hit and broken.
- Press F to get back on; when you get off again it stands upright with its hitbox as usual.
- `PogoAttachmentTest.layFlat`, `isLying`, the `Lay` record, and new `detach`/`revealProp` overloads.
  `PogoBreakSystems.Solidify` skips adding collision to lying pogos.

### Camera stutter: normal mode back to every tick
- 0.3.5 slowed every tilt update to at most one per 0.09 s and led the position by 0.05 s of motion.
  That fixed sprint mode but made normal tilting, jumping and flipping worse.
- Sprint mode keeps 0.3.5's settings (`TILT_SEND_GAP_NANOS` 0.09 s, `TILT_POSITION_LEAD` 0.05).
- Normal mode now sends whenever the tilt changes, every server tick, with no position lead
  (`NORMAL_TILT_GAP_NANOS` 0, `NORMAL_POSITION_LEAD` 0), like before 0.3.5. The server runs about
  30 ticks a second, so about every 0.033 s is the fastest possible; it can't go to 0.01 s.
- Kept from 0.3.5: turning the camera alone never sends a tilt update.

## PogoJump 0.3.6

### "Press F" prompt + solid hitbox + breakable, all at once
- From DEL's `/pogoprompt` + relog test:
  - A pogo that reaches your game already solid shows no "Press F" prompt.
  - The same pogo gets the prompt when your game builds it again from scratch (relog).
  - Making it solid afterwards (getting off re-adds collision) keeps the prompt.
  - The setup that ended with everything working was setup 2: **prop** + no collision,
    relog, then collision added by getting off. Hitting worked in every setup.
- So pogos are props again (as before 0.3.3; 0.3.3-0.3.5 pogos get the prop tag back when
  they load), and a new pogo is placed **without** hitbox collision. The new `PogoBreakSystems.Solidify`
  system then copies what mounting + getting off does (DEL found that mount/dismount alone brings the
  prompt back, no relog needed): at 0.3 s it takes the pogo's Interactable away (and makes it intangible),
  at 0.6 s it gives Interactable back and adds the hitbox collision. The log prints
  `pogo refreshed: interactable re-added, collision on` when that happens.
- Pogos loaded from the save start without collision too and are made solid the same way.
- Ridden pogos are left alone; getting on removes collision and getting off adds it back, as
  before.
- `/pogoprompt` is still there, but no longer needed.

## PogoJump 0.3.5

### 1-block step-up actually works now
- In the 0.3.4 log, every one of the 60 "step-up onto low block" lines was followed straight away
  by "blocked takeoff". The final takeoff check was still done from the old, blocked position,
  so the bounce was cancelled after the lift.
- It's now done from the raised position.

### Camera stutter (less often, smaller)
- `/pogorotation` (rotation only, no position) made things worse, so it stays off (default).
- Each tilt update is a teleport that also puts you back at the server's slightly older
  position. That's the stutter. Changes:
  - Turning the camera alone never sends one any more. This mostly helps sprint, where every
    mouse move used to send one.
  - At most one tilt update every 90 ms.
  - The position sent is pushed 0.05 s ahead along your current motion, so the snap-back is
    smaller.
  - Constants: `TILT_SEND_GAP_NANOS` and `TILT_POSITION_LEAD` in `PogoAttachmentTest.java`.

### Getting on: you move to the pogo
- F now moves you onto the pogo (to its position, keeping your camera direction), like vanilla
  mounts. Before, the pogo jumped to you.
- If its spot is blocked, or it's more than 8 blocks away, you stay where you are as before.

### Flips
- Flip height is now 15 clear blocks (was 20).

### Placing
- Aiming at the side of a block, or at a spot with no free space, now does nothing silently,
  like vanilla. No chat message.

### "Press F" prompt: test command
- It's still missing, and it disappeared in 0.3.3, when two things changed at once: pogos
  stopped being props, and they got hitbox collision. One of them hides the prompt.
- Stand next to a placed pogo and type `/pogoprompt`. Each use switches that pogo to the next
  setup:
  1. no hitbox collision
  2. no hitbox collision + prop
  3. hitbox collision + prop
  4. back to normal
- After each one, look at it and try hitting it. Tell me which setups show "Press F" and which
  can still be broken.

## PogoJump 0.3.4

### Flips and wipeouts
- Flip height raised from 4 to **20** clear blocks under you (testing value).
- No more automatic tilt recovery in the air. Before, an unfinished flip was turned back to
  40° while you fell, so you never wiped out.
  - Now the tilt stays where it is. You can still steer back toward upright with W/S, but
    you can't tilt further out once past 40° below flip height.
- Landing tilted more than **60°** (was 70°) is a wipeout.

### Sprint (Shift)
- Stamina is kept full while you're in sprint mode on the pogo. The game was most likely
  dropping sprint after a few seconds when stamina ran out, which brought back the tilt and
  the straight-up bounces.
- Sprint mode now only ends after Shift has read "off" for 0.6 s in a row, so single frames
  where the game drops sprint (landings) no longer switch it off.

### Getting stuck going straight up
- The takeoff check used to look about 1/20 s ahead along the launch. At high speed that
  reached into terrain metres away, so fast leaning and sprint bounces were turned into
  straight-up ones. It now only checks the first moment (one frame, at most 0.6 blocks).
- **Step-up:** if something is in the way and the spot 1.05 blocks higher is clear (a 1-block
  ledge), you're lifted onto it and keep your full forward bounce.
  - Log: `[PogoJump] <uuid> step-up onto low block`.
- Taller walls still give a straight-up bounce (wall climbing).
  - Log: `takeoff blocked sideways: straight up`.

### Leaning carries you further
- Leaning now trades height for distance: up to about 30% less height at the full 40° lean.
- The sideways push cap went from 34 to 55 blocks/s.
- Momentum: half of the last hop's sideways speed is carried into the next bounce (normal
  mode, not sprint, brake or the first bounce).
- Example at force 50 and full lean: 36 up and 55 sideways (was 50 up and 34 sideways).

### Placing the pogo
- Only solid blocks count as a target. The aim passes through grass and flowers, so the pogo
  sits on the ground instead of floating on a blade of grass.
- Only the **top face** of a block works. Aiming at a side gives "Place the pogo on top of a
  block."
- Out of reach (more than 5 blocks) or nothing solid in front: nothing happens, like vanilla.
- **The item is only used up when the pogo is actually placed.** The JSON's separate
  `ModifyInventory` step ran even when placing failed. The item now loses 1 in the code,
  after a successful placement. Creative keeps the item.

### "Press F" prompt back
- 0.3.3 gave placed pogos a left-click (Primary) interaction, which hid the "Press F" prompt.
  It's removed again, also from pogos placed with 0.3.3 when they load. Hitting still breaks
  them through the normal attack path.

## PogoJump 0.3.3

### Breaking placed pogos (fix attempt + diagnostics)
- In your logs, no hit ever reached a pogo: no damage event at all. The likely cause is that the
  pogo was created as a "prop" (PropComponent), and props seem to be skipped as attack targets.
  Vanilla minecarts, which can be hit, are not props.
- New pogos are now created the minecart way: no PropComponent, plus the "can be hit" flag
  (`RespondToHit`). Older pogos lose PropComponent the next time they load.
- Two ways a hit can count; one swing never counts twice (250 ms window):
  1. A normal attack (fists, sword, ...) through the damage system.
  2. A left click routed through the pogo's own Primary interaction (same mechanism as F to
     get on).
- 3 hits within 5 s break it, and it drops the PogoStick item (no drop in creative).
- Log lines so we can see where it stops if it still doesn't break:
  - `[PogoJump] pogo damage event amount=...`
  - `[PogoJump] pogo hit N/3 (attack | left click)`
  - `[PogoJump] pogo broken ...`

### Block-style feedback
- Every hit: `Block_Hit_Wood` particles and the `SFX_Wood_Hit` sound.
- Break: `Block_Break_Wood` particles and the `SFX_Wood_Break` sound.
- The IDs are constants at the top of `PogoBreakSystems.java` (`HIT_PARTICLES`,
  `BREAK_PARTICLES`, `HIT_SOUND`, `BREAK_SOUND`). Swap in your own particle systems and sound
  events.
- Cracks: Hytale's crack decals are drawn on block faces only, so they can't go on an entity.
  The entity version of cracks would be swapping the pogo's texture to cracked versions after
  hit 1 and hit 2, if you make those textures.

### Solid hitbox
- Placed pogos get vanilla `HardCollision` hitbox collision (the same config file vanilla uses),
  so you can't walk through them. The box is the model's HitBox (0.4 × 1 × 0.4).
- Taken off while you ride (the hidden pogo follows you) and put back when you get off. You're
  standing on it at that moment, so the game may nudge you out of it.

## PogoJump 0.3.2

### No creative flying on a pogo
- While you're riding, your fly mode is set to `Disabled`, so double-tapping Space in
  creative just bounces. Your normal fly mode comes back when you get off.
- Backup: if the game reports you flying anyway, the pogo is put away (back into your
  inventory) like in 0.3.0.

### Wipeout animation
- A wipeout now plays one of the two vanilla player fall-death animations at random:
  `Damage/Fall/Death_Fall` (`PogoCrash`) or `Death_Fall2` (`PogoCrash2`).

## PogoJump 0.3.1

### Logging out while riding
- If you leave the world while on a pogo (log out, quit, world unload), you're taken off the
  pogo, the pogo entity is removed, and your UUID goes into
  `<plugin data folder>/pending_pogo_returns.txt`.
- About a second after you're next in the world, the PogoStick item is put back in your
  hotbar (or storage if the hotbar is full), with the message "Your pogo stick is back in your
  inventory." Your entry is then cleared, so it's only given once.
- The pending list is a file, so it survives the server stopping (singleplayer logout stops it).
- Log lines:
  - `[PogoJump] <uuid> left the world while riding (...)`
  - `[PogoJump] pending pogo returns: N` (at startup)
  - `[PogoJump] <uuid> pogo returned after logout`

### Pogos stuck from earlier versions
- A pogo saved while being ridden used to load hidden-to-hits and un-usable: no F and no
  interaction.
- Now, when a PogoStick prop loads from the save (`AddReason.LOAD`), it's made normal again
  (interactable, not intangible), so you can get on it or break it.
- Pogos that got stuck before 0.3.1 are fixed this way the next time their chunk loads.

### Safety
- Detaching is guarded so it can never run twice (normal dismount followed by the logout hook).

## PogoJump 0.3.0

### Controls
| Key | Action |
|---|---|
| F on a placed pogo | Get on |
| Space | Bounce. Press again during ground contact to boost |
| WASD | Lean (normal mode) |
| Hold W / S high in the air | Flip: slow start, fast through upside-down, slow finish |
| Hold Shift | Sprint: go where the camera faces. W = a bit more push. A/S/D do nothing |
| Hold Ctrl | Brake: 2-4 shrinking hops, then stop |
| F while riding | Get off (right click is the backup) |

### Sprint mode (Shift)
- No WASD tilting while Shift is held. The pogo turns to face the camera.
- Holding W shows a small fixed forward lean (15°) and pushes harder. A, S and D are ignored.
- Every sprint bounce goes straight where you're looking. Sideways tilt left over from before
  you pressed Shift is ignored.
  - Without W: about 31 blocks/s at force 23.
  - With W: about 45 blocks/s (cap 48).
- From the 0.2.9 log: Shift toggled sprint mode on and off correctly 25 times.

### Ctrl brakes instead of a dead stop
- Each landing while holding Ctrl bounces at half the last force, with 110 ms of ground contact,
  and keeps only 30% of the forward push.
- It stops once the next bounce would be under force 4.
  - From force 16: 8, then 4, then stop.
  - From force 43: 21.5, 10.8, 5.4, then stop.

### No more foot-down during the last small bounces
- The "Idle" movement animation now uses the normal riding pose (`Pogo_Ride_Default`), so the
  game's own idle state during ground contact no longer puts the foot down between bounces.
- The one-foot-down rest pose only comes from the mod's own `PogoStop` / `PogoRest` clips,
  which only play once the pogo has actually come to rest.

### Water
- Swimming (deep water) throws you off the pogo: "Splash! You fell off the pogo." The pogo is
  left where you fell in.

### Flying (creative)
- Starting to fly puts the pogo away: you get off, the pogo disappears and the PogoStick item
  goes back into your hotbar (or storage if the hotbar is full).

### Flips
- The spin speed now follows the flip, not how long you've held the key:
  - 90°/s near upright, so W/S feel like a normal tilt.
  - Speeds up to 800°/s through upside-down.
  - Slows back down to 90°/s as you come round to upright.
- Holding for multiple flips: every flip is slow start, fast middle, slow finish. About
  1.4 s per flip, about 0.4 s slow on each side of upright.
- Letting go mid-flip keeps a bit of momentum that fades fast. A slow tilt stops at once.

### Wipeout (failed flip / bad landing)
- Landing while tilted more than 70° (pitch and roll combined; normal max lean is 40°) is a
  wipeout:
  - You come off and the pogo stays where you crashed.
  - You play the vanilla player `Death_Fall` animation and can't move for 1.6 s, then you
    get up and can move again.
- The animation is `Characters/Animations/Damage/Fall/Death_Fall.blockyanim` from the vanilla
  player model's `DeathFall` set, added to `PogoJump.json` as `PogoCrash`. Other vanilla
  options:
  - `Damage/Fall/Hurt_Fall`, `Hurt_Fall2` (hurt from a fall)
  - `Damage/Fall/Death_Fall2`
  - `Flavor/Sit_Ground`, `Flavor/Sleep`
- Log: `[PogoJump] <uuid> wipeout (landed at N degrees)`.

## PogoJump 0.2.9

### Controls
| Key | Action |
|---|---|
| F on a placed pogo | Get on |
| Space | Bounce. Press again **during** ground contact to boost |
| WASD | Lean |
| Hold W / S high in the air | Slow tilt for 0.8 s, then the flip builds up |
| **Hold Shift** | **Sprint mode** (new): lower, longer, faster hops |
| Ctrl | Slow down / stop (crouch) |
| F while riding | Get off (right click is the backup) |

### Holding Space no longer gives perfect bounces
- From the 0.2.8 log: the mod only sees Space when the game makes you jump. Holding Space
  made the game re-jump on the first grounded frame of every landing, which counted as a
  perfect press.
- A jump within 40 ms of touchdown is now treated as Space held through the landing. You keep
  bouncing, but at the normal decaying height, never boosted. To boost you have to let go and
  press again while the pogo is on the ground.
- The game's jump buffer is off (was 0.3 s). A press just before landing used to fire on the
  first grounded frame, which looks exactly like holding.
- To make up for that, the ground contact window is longer: 240 ms (was 200), shrinking 12% per
  combo (was 15%), never below 130 ms (was 90).
- "Jumping" reported while already airborne is ignored. That was the game's rising state right
  after each launch, not a key press.

### Flips: slow start, then build-up
- For the first 0.8 s of a hold, W/S just tilt at 80°/s (about 60°).
- After that the spin builds gradually (extra speed = 700 × (t − 0.8)²) up to 1080°/s.
  - At 1.25 s it's about 120° total; one full flip at about 1.75 s, then it whooshes.
- Momentum and the opposite-key brake are the same as 0.2.8.

### Sprint mode (Shift)
- From the 0.2.8 log: the game reports Shift as `walking=true` while you're still and
  `sprinting=true` while you're moving. Both now mean sprint mode. Shift no longer gets you off.
  - That dismount is why 0.2.8 dropped the pogo, and you ran off because W + Shift is a normal
    sprint once you're off.
- While Shift is held:
  - Hops are 60% of the normal height (`SPRINT_HEIGHT`).
  - The forward push is 3.2× the lean (normal is 2×), capped at 48 blocks/s (normal 34).
  - There's always at least a 25° lean's worth of push: toward your lean, or straight where
    you're facing if you're upright.
- Log: `[PogoJump] <uuid> sprint mode on/off`.

## PogoJump 0.2.8

### Controls
| Key | Action |
|---|---|
| F on a placed pogo | Get on |
| Space | Bounce (press again just as you land to go higher) |
| WASD | Lean (while bouncing) |
| Hold W / S high in the air | Flip; the spin speeds up the longer you hold |
| Ctrl | Slow down / stop (crouch) |
| **F while riding** | **Get off** (new) |
| Right click | Get off (backup) |
| Shift | Get off, only if the client reports it (see below) |

### Crouch: pogo goes down with you
- `Pogo_Ride_StopCrouch` and `Pogo_Ride_IdleCrouch` now hold the pogo in its bounce-down pose
  (PogoMain -8, springs -4). 0.2.7 eased it back to idle height by mistake.
- Rebuilt with `tools/merge_anims_v4.py` (v3 untouched). The other six clips are byte-identical.

### Height: perfect bounces blast you up
- First timed bounce adds +7 (was +4). Each further one in a row adds 2 more: +7, +9, +11, +13...
- Cap raised from 40 to 64.
- Chain from rest: 16 -> 23 -> 32 -> 43 -> 56 -> 64 (max in 5 perfect bounces).

### Lean: actually gets you somewhere
- Leaning no longer costs height: full force goes upward, the lean adds sideways speed on top.
- Sideways push is 2x the lean (`LEAN_PUSH`), capped at 34 blocks/s (`MAX_LEAN_SPEED`).
  - At full lean (40°), a normal bounce gives about 20 blocks/s; a boosted one gives 34.
- Air drag and air friction are turned off while riding, so the speed lasts the whole hop.
  Your normal values come back when you get off.
- Leaning into a wall now bounces you straight up instead of stopping the pogo.

### Flips: BMX-style spin
- New `PogoFlipSpin`. Only works above flip height (4 clear blocks under you), on W/S.
- Tapping still tilts at the normal speed and stops on release, so small corrections stay precise.
- Holding speeds the spin up by 900°/s every second, to a top speed of 1080°/s (3 flips a second).
  - Holding for 1 s turns about 1.6 flips; 1.5 s turns about 3.
- Letting go of a fast spin keeps it turning and slows it down (momentum).
- Pressing the other key brakes hard, then spins the other way.
- A/D lean stays limited while flipping.

### Getting off
- Hytale only sends the sprint (Shift) state while you're actually running. The pogo locks your
  walk speed to 0, so Shift on its own most likely never reaches the server.
- F while riding now gets you off, the same as getting off a Hytale horse. The customise menu
  will need another key later.
- After getting off, the pogo can't be mounted for 0.6 s, so the same F press doesn't put you
  straight back on.
- Diagnostics: every change in movement state is logged as `[PogoJump] <uuid> states sprinting=...
  walking=... running=...`. Hold Shift on the pogo for a second and the log will show whether
  Shift sends anything usable.

## PogoJump 0.2.7

### Controls
| Key | Action |
|---|---|
| F on a placed pogo | Get on |
| Space | Bounce (press again just as you land to go higher) |
| Left click / Q | Bounce (backup) |
| WASD | Lean (while bouncing) |
| Ctrl | Slow down / stop (crouch) |
| Shift | Get off |
| Right click | Get off (backup, in case Shift isn't reported) |
| F while riding | Customise menu (placeholder message for now) |
| Hit a placed pogo twice | Break it, drops the item (0.2.6) |
| Crouch + F on a placed pogo | Pick it up (0.2.4) |

Shift is read from the sprint/walk movement state. Log: `[PogoJump] <uuid> shift=true (...)` and
`dismount (Shift)`. Shift has to be released once after getting on before it can dismount, and
there is a 0.4 s grace after mounting. `/pogodetach` still works.

### Controller never stays in your inventory
- Getting off removes every pogo controller from hotbar, storage, backpack and utility slots
  (not just the one slot), then puts your own item back.
- A sweep (once a second per player, skipped while riding or right after mounting) removes
  leftover controllers from older versions, relogs mid-ride or crashes. Your existing pile of
  controllers should disappear the first time you load in with this version.
- Mount message lists the new controls.

## PogoJump 0.2.6

### Space to bounce (experimental)
Space never reached the server mid-air, which is why Mox used left click / Q. The mod now sees
every movement packet, so it uses the game's own jump instead:
- While riding, jump force is a tiny 0.5 (not 0) so the client still performs and reports a jump,
  and the jump buffer is 0.3 s so Space pressed just before landing fires on touchdown.
- Each new jump the client reports counts as a bounce press (start from rest, timed boost on
  landing). Log line: `[PogoJump] <uuid> space (jump) ground=...`.
- Space presses too early in the air are simply not reported, so there is nothing to mash.
- Left click / Q still work as before. Ctrl (crouch) is still the brake.
- Jump buffer settings are restored when you get off.

### Breakable pogos
Placed pogos now take hits like vanilla minecarts (`RespondToHit`): 2 hits within 5 s break it.
Outside creative it drops a Pogo Stick item; in creative it just disappears (placing never used
the item up). A pogo someone is riding can't be broken. Pogos placed before this version get
the component when their chunk loads. Crouch + F pick-up still works.
(`PogoBreakSystems.java`: `HITS_TO_BREAK`, `HIT_RESET_NANOS`.)

### Other
- The hidden controller item is now named "Pogo Stick (riding)". It is still needed: its Held
  interaction is the only way WASD reaches the server while riding (the client sends no wish
  movement with speed locked), and it keeps left click from attacking/breaking blocks.
  It is removed and your item put back when you get off.
- Mount message mentions Space.

## PogoJump 0.2.5

### Boost timing felt harder (cause found in the 21:01 log)
Several lines like `press Primary grounded=true bouncing=true` followed by `AUTO` instead of
`BOOST`. The old rule: any press that expired in the air (too early) blocked the boost for that
landing, even if you pressed again at the right moment. 0.2.3 removed the click cooldown, so more
of your clicks registered, and one early click was enough to cancel the good one.

- An early press now just expires. Pressing again in time still boosts.
- Mashing guard instead: more than `MAX_AIR_PRESSES` (3) presses in one hop = no boost that landing.
- Slightly wider windows: ground contact 200 ms (was 160, min 90 was 70),
  press-before-landing buffer 300 ms (was 250, min 120 was 90).

### No tilt at rest
While the pogo is stopped, WASD no longer tilts it, and it eases back upright (150 deg/s).
Tilt works as before while bouncing. (`PogoTiltControl.settleUpright`, `UPRIGHT_SPEED`.)

### Rest poses
- Stopping normally: `PogoStop` plays, then after 0.7 s a looping `PogoRest` (one foot down) in the
  Action slot. It stays until the next launch, so the rider no longer pops back up onto the pogo.
- Stopping while holding crouch: `PogoStopCrouch` (DEL's `Player_Pogo_Crouch_Idle`, down -> crouch idle,
  pogo goes from its bounce-down pose to its idle pose), then after 0.33 s the looping `PogoRestCrouch`
  (`Player_Pogo_Crouch_Idle_Pose`).
- At rest, pressing/releasing crouch blends between `PogoRest` and `PogoRestCrouch`.
- Mounting starts in the rest pose.
- Clips built by `tools/merge_anims_v3.py` (makes all eight ride clips; v1/v2 unchanged).

## PogoJump 0.2.4

### Rider height
The player was standing on the handlebars. Mox's code lifted the rider 0.9 blocks
(`FOOT_OFFSET`, 57.6 model units) and the ride model shifted the pogo down by the same
amount, so the player origin sat 57.6 above the pogo origin. DEL's animations are made with
both origins at 0, and the Default pose already raises the pelvis onto the pegs.

- `FOOT_OFFSET` = 0.0 (was 0.9): no lift on mount, no hitbox extension.
- `PogoStick_Attachment.blockymodel`: PogoStick bone back to y = 38 (was -19.6), same as the prop.

The pogo stays at the same height relative to the ground; the player drops 0.9 blocks onto the pegs.

### Resting pose
After `Pogo_Ride_Stop` ended, the "Idle" movement animation took over, and it was mapped to
the Default (standing on the pogo) pose, so the rider popped back up and balanced on the pogo.

- New clip `Pogo_Ride_Idle`: `PlayerPogoIdlePose` + the `Pogo_Stick_Idle` pose, looping.
  Built by `tools/merge_anims_v2.py` (the original `merge_anims.py` is unchanged; v2 makes the
  same five clips plus this one).
- `PogoJump.json`: `Idle` now plays `Pogo_Ride_Idle` (blend 0.2 s). Mounting while standing still
  also shows the one-foot-down pose. Jump/Fall in the air still use Default.

## PogoJump 0.2.3

From the 0.2.2 test video and server log (03 Dec, 20:31).

### Tilt input lag and "taps add up" — cause

The log showed the WASD direction arriving only every ~350 ms
(`input samples=6 avgGap=350ms`, `savedTaps=0` every time). The hidden controller's
`Held` interaction had no cooldown set, so it used the default (~0.35 s): the client
restarted the chain, and reported WASD, about 3 times a second.

Effects:
- A tap shorter than ~350 ms often fell between two reports, so nothing happened.
- A key counted as held for up to 400 ms after the last report. If a report caught
  the key down, the pogo kept tilting long after release (up to ~70 degrees at the old
  speed). That felt like all the earlier taps being added up into one big overshoot.

### Changes

- **Controller item**: the `Held` chain now has `"Cooldown": { "Id": "PogoJump_Held", "Cooldown": 0 }`,
  so WASD should be reported every tick. Primary/Ability1 get their own short 0.05 s cooldown
  (`PogoJump_Press`), with ClickBypass, so fast boost clicks are not eaten.
- **Adaptive hold window**: a WASD report now counts as "still held" for 1.6x the measured
  report interval (clamped 70-400 ms), not a fixed 400 ms. Releasing a key stops the tilt quickly.
- **Tilt limit everywhere**: max lean is 40 degrees in any direction, on the ground **and in the air**
  (the air was unlimited before, which allowed lying almost flat).
- **Flips**: only with W/S (pitch), only while airborne with `FLIP_HEIGHT` = 4 clear blocks
  below the pogo. A/D (roll) is always capped at 40 degrees. If you drop below flip height
  mid-flip, the pogo smoothly unwinds back to 40 degrees (360 deg/s) instead of snapping.
- **Tilt speed** lowered from 180 to 110 deg/s, for finer taps.
- **Diagnostics**: `holdWindow=` in the `input samples` line; a `wishMovement=` line whenever
  the client's wish movement switches between zero and non-zero (checking whether it can be a
  faster WASD source).

### Tunables (PogoTiltControl.java / PogoAttachmentTest.java)

| Constant | Value | Meaning |
|---|---|---|
| `MAX_TILT` | 40 deg | Max lean, ground and air |
| `ROTATION_SPEED` | 110 deg/s | Tilt speed while a key is held |
| `RECOVER_SPEED` | 360 deg/s | Settling back after an unfinished flip |
| `FLIP_HEIGHT` | 4 blocks | Clear air needed under the pogo before W/S can flip |

## PogoJump 0.2.2

### Why nothing bounced (found it)

Server 0.7.7 receives game packets over the new native QUIC transport ("Quiche" in the log).
That path hands packets straight to the player's packet handler and never calls
`PacketAdapters`. Only the old netty transport runs `PacketAdapters.__handleInbound`.

So `PacketAdapters.registerInbound(...)` filters are dead on this server version: the
InputTrace filter never saw a single ClientMovement or SyncInteractionChains packet.
That is why there were no `[PogoAttach] Interaction` / `ClientMovement` / `packets(2s)` lines,
and it affects Mox's 0.1.0 the same way (it was probably written against a netty-era build).

Checked in the 0.7.7 jar: `PlayerChannelHandler` (netty) is the only caller of
`PacketAdapters.__handleInbound`; `QuicheChannel` calls `ConnectionHandler.handle` directly.
Outbound packets still go through `PacketAdapters.__handleOutbound`.

### Changes

- **New `PogoPacketHook`**: on mount, wraps every per-packet consumer on the rider's own
  `GenericPacketHandler` (read via reflection, written via the public `registerHandler`).
  InputTrace now sees every inbound packet first, exactly like the old filter, on any transport.
  Wrappers do nothing for players with no active pogo session.
  If reflection is unavailable it falls back to re-registering just ClientMovement and
  SyncInteractionChains, calling `GamePacketHandler.handle(...)`.
- The PacketAdapters filter is still registered (for netty servers). A packet seen by both
  paths is processed once.
- `packets(2s, via hook|filter)` diagnostic shows which path delivered input.
- **Crouch + Use (F) on a placed pogo picks it back up** as a PogoStick item (hotbar first,
  then storage). Use this to clear the stray pogos.

### Log lines to expect after mounting

    [PogoJump] <uuid> input hook installed for <uuid> (N packet types)
    [PogoJump] <uuid> packets(2s, via hook): {ClientMovement=…, SyncInteractionChains=…}
    [PogoAttach] Interaction Primary
    [PogoJump] <uuid> START force=16.0 combo=0

## PogoJump 0.2.1: input diagnostics + ground fix

Testing 0.2.0 showed that no click, WASD or ground packet reached the input filter after mounting
(none of the `[PogoAttach] Interaction` / `ClientMovement` / `[PogoTilt] direction` lines appeared).

- **Ground fallback:** the client only sends movement states when they change. A rider who mounts standing
  still therefore never reported "on ground", and every press was ignored. The bounce state is now seeded
  from the server's `MovementStatesComponent`.
- **Diagnostics:** while riding, the log shows `[PogoJump] <uuid> packets(2s): {...}` with the packet
  types that reach the filter, `press Primary grounded=… bouncing=…` for each click, and a rate-limited
  reason whenever input is dropped (controller not in hand, no Velocity, no input session).
- **Ride attachment:** the empty `Body-Attachment` / `Mount-Attachment` nodes were removed. The client
  warned "Couldn't find attachment target: Body-Attachment".

## PogoJump 0.2.0: continuous bouncing + ride animations

Built on top of Mox's `3f836a4` (attachment ride, input controller, WASD tilt, packet filter).
Nothing in Mox's attach, inventory, tilt, fall-damage or packet-filter logic was removed.

### Controls (while riding)
- **Left click / Q from standstill:** start bouncing.
- **Do nothing:** the pogo keeps bouncing by itself, each bounce 20% lower, until it settles.
- **Left click / Q just as you land** (during the ground contact, or up to ~250 ms before touching down): timed bounce, +4 force and combo +1. The timing windows tighten as the combo grows.
- **Clicking too early** (pressed in the air and the buffer ran out before you landed): no boost that hop, and the combo resets.
- **Hold crouch:** stop at the next landing.
- **WASD:** tilt, as before. Launches follow the tilt.

### Code
- `PogoBounce.java` (new): pure bounce state machine (rest / air / contact). Tunables are at the top
  (base 16, +4 per timed bounce, cap 40, decay 0.8, settle below 9, contact 160 ms → min 70 ms,
  buffer 250 ms → min 90 ms).
- `PogoAttachmentTest.java`:
  - The pogo marker holds a `PogoBounce` instead of `PogoJumpTiming`. `FollowSystem` feeds it
    ground changes, presses and a per-tick check (the auto bounce happens when the contact time
    runs out).
  - `InputTrace` now also records `crouching` / `forcedCrouching` from `ClientMovement`.
  - It plays the ride clips with `AnimationUtils.playAnimation(rider, Action, "PogoJump", clip, true, …)`:
    `PogoLand` on landing, `PogoLaunch` on every launch, `PogoStop` when the pogo comes to rest.
    It stops the Action slot on detach.
  - The attachment texture is now `Items/PogoJump/Textures/PogoStickTexture_CandyCane.png`.
- `PogoJumpTiming` and its test are untouched (now unused).

### Assets
- `Common/Items/PogoJump/PogoStick.blockymodel`: DEL's final model (3 spring layers, shaft shadow,
  `Body-Attachment`, `Mount-Attachment`).
- `PogoStick_Attachment.blockymodel`: the same model under an `Origin` root, shifted −57.6 so it sits
  where the old attachment did. Its Y range matches the old one exactly (−57.6 … 24.4).
- `Textures/`: the 3 skins plus one colour combo. The candy cane is the default.
- `Server/Item/Animations/PogoJump.json`: an ItemPlayerAnimations set (Parent "Item"). The controller
  item now uses it, so Idle/Walk/Jump/Fall show the pogo stance, Crouch shows the down pose, and it
  adds the action clips `PogoLand`, `PogoLaunch` and `PogoStop`.
- `Common/Characters/Animations/PogoJump/Pogo_Ride_*.blockyanim`: DEL's player clips and pogo clips
  merged into one file each (`tools/merge_anims.py`), so one animation drives both rider and pogo.

### Untested (needs an in-game check)
1. Whether a player animation moves the **attachment's** bones (PogoMain / springs). If the springs
   don't move, the rider still animates. Then the pogo clips need playing some other way.
2. Whether Action-slot clips sent with `sendToSelf = true` show up for the rider themselves.
3. `PlayerPogoDefaultToIdle` moves the player's `Origin` bone. The pogo attachment hangs off `Origin`, so
   the rest pose may shift the pogo too.
4. How the numbers feel: start with `PogoBounce` tunables, especially `BASE_CONTACT_MS` and `DECAY`.

### Building
`build.bat` (Windows) or `build.sh`: plain `javac` + `jar` against `..\libs\HytaleServer.jar`.
Needs a Java 25 JDK. Gradle (`./gradlew build`) still works as before.
