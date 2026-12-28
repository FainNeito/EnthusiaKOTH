# Monthly Crown KOTH

One solo KOTH a month, in its own arena, open to everyone. The winner takes the Crown of Sorrow: the first one ever if
nobody has it, otherwise the same physical Crown from whoever wears it, online or not. A holder who wins keeps it.

It is held back by `CrownRelease.APPROVED`. Until that source gate is opened, these settings do nothing.

## What must be set

KOTH `config.yml`

- `crown-monthly.enabled: true` and `arena`. The arena is used for nothing else; ordinary rotations skip it. Changing
  `enabled` needs a restart. `crown-quest` and `crown-recovery` must stay off.
- `week`, `day`, `time` in `general.timezone`. The default is the first Saturday at 5 PM. `/ekoth reload` applies a change.
- `schedule.enabled: true` and `reward-protection.enabled: true`.

KOTH `progression.yml`

- `enabled: true`
- under `integrity`: `require-contest`, `require-readiness` and `hold-suspicious` true, and the arena in `accepted-arenas`.

LoreItems `config.yml`

- `crown-first-award-enabled: true` with `crown-first-award-definition-id` and `crown-first-award-revision` of the Crown,
  a netherite helmet made with `/loreitems create`
- `crown-reclamation-offline-enabled: true` and `crown-recovery-events-enabled: true`

Players need `/ekoth crown accept` allowed by any command whitelist. `/ekoth crown status` needs `enthusiakoth.admin`; it
lists anything above that is missing.

## Rules

- Winners also earn cosmetics by their number of monthly wins, kept for good and redeemed with `/koth claims`: one win
  gives the Crown of Sorrow title, two give the Still Warm title with a join and leave message, three give the Given to
  the Crown title with a kill message. This needs an EnthusiaTags build that has them and `koth-collection.enabled: true`.
- The event is announced 72, 24 and 1 hours ahead.
- Players accept losing their worn helmet once per event, before or during it. Until then they neither score nor contest.
- The Crown moves only after the match is verified. A held match waits for `/ekoth reviewmatch`; a rejected one moves nothing.
- A winner who is offline has until the next monthly event starts to come back. The old holder loses the Crown at once; it is
  set aside, nobody wears it, and it equips when the winner joins. After the deadline their win is over, and the Crown goes to
  whoever wins next. If nobody wins that event either, it stays set aside for the one after.
- A handover that has already begun is finished, not cut short.
- A winner who leaves with the Crown on, before it is confirmed, keeps it: LoreItems confirms it from their save. This needs
  `crown-reclamation-offline-enabled`.
- An event nobody plays, or one cut off by a server stop, has no winner. To play it again, set a new day and time and reload.
- The earn sound goes to the new wearer and moves with them. Many of the Watcher's voices then mumble over
  each other inside the wearer's own head, with a rattling throat. All of it stops at once. Nobody else hears any of it. The
  sounds need the Enthusia resource pack and are not heard on Bedrock.
- Whoever loses the Crown, in an event or by being killed, hears those voices rush in and be cut off, and reads "You lost the
  Crown" on their screen and in chat (`watcher.bereft`). Bedrock players get the words. Someone who was killed gets this after
  respawning.

## The arena and the Watcher's arrival

These work with or without the Crown release gate, so they can be set up and previewed first.

1. Paste `crown-arena-base.schem` with its origin on the capture point. This is what stands there between events.
2. Set `arena-build.above: 32`, then `/ekoth build <arena> base`.
3. `/ekoth layout import <arena> <name> crown-arena` for the full arena.
4. Set `crown-arrival.enabled: true`. `arena` can stay empty to use `crown-monthly.arena`.
5. Put `resource-pack/crown-arrival` into the server resource pack. `resource-pack/crown-old-gold` is the matching Crown for
   players: it replaces the pack's `crown_of_sorrow` files. If the Crown's look changes, replace `crown_layer.png` and rerun
   `watcher_model.py`.
6. Make his voices with `python resource-pack/watcher_voices.py <recordings.json> <output>` and add the output to the pack. Every
   line is cut together from words said for something else; the script's first lines explain the file. The recordings, that file
   and the output are private, so none of them belong in this repository.
7. Make the trembling text with `python resource-pack/crown_text.py <output> 97=<26.3 client jar> 104=<26.4 client jar>`, add the
   folders to the pack and the entries it prints to `pack.mcmeta`. It is optional: without it the words stand still. It replaces
   the client's text shader for exactly those pack formats, so make it again, and test it, for each new client version.
   Players on any other version keep their own shader.

`/ekoth build <arena> preview` plays all of it without a KOTH; add `crown` or `empty` to choose which Watcher comes.
`/ekoth sound crown-arrival`, `crown-arrival-empty`, `crown-start`, `crown-capture`, `crown-lost`, `crown-overtime` and
`crown-victory` play the sounds.

Only players at the arena hear a KOTH start or end, for every KOTH: inside its WorldGuard region, or its protected area, or
within 48 blocks of the capture zone if it has neither. Somebody who muted KOTH notifications hears neither the start sound nor
the end sound.

When the event is due, the arena builds itself in `build-seconds` (13 or more) while dusk falls over the WorldGuard region in
`night.region`. The Watcher gathers over the hill and is gone as the KOTH goes live. While nobody wears the Crown it falls into his hand, he
holds it over himself, and his head leaves his shoulders to go up into it. When somebody wears it, he comes without it and
points at them if they are there. A Crown set aside for a winner who has not come back counts as worn by nobody.
Night is only what players in the region see; the world's clock is untouched. It lifts when the arena goes back to its base.

While `crown-arrival` is on, this arena's KOTH also has its own capture, lost, overtime and victory sounds, its own messages,
titles and bars (`watcher:` in the language file, several versions of most lines), whispers to one player at a time
(`crown-whispers`), and no fireworks. A saved language file from before keeps its old `crown.monthly-*` lines; delete those
to get the new ones.

Only Java players who loaded the resource pack see the Watcher and hear his voice. Everyone else gets the build, night,
particles and ordinary sounds. His models come from `resource-pack/watcher_model.py`, his movement and glitching from
`WatcherArrival.kt`, and `resource-pack/render_arrival.py` draws it without the game.

## Isolated server evidence, 2026-12-21

Paper 26.3-28, real LoreItems, LumaGuilds and advancement renderer, four bots, and a test-only build with the gate open.
Never more than one Crown existed at a time.

| Case | Result |
| --- | --- |
| First Crown ever | Given once, including after a restart in the middle of the award |
| Holder online, holder offline | Same Crown moved; the old holder has none, also after rejoining |
| Holder wins | Kept, no second ceremony |
| Player who never accepted stands on the hill all match | Did not win and did not block |
| Accepting during the match | Counted from then on |
| Holder killed by a player | Killer wears it at once |
| Winner disconnects before the end | Delivered on rejoin |
| Winner stays away, someone else wins the next event | The new winner gets it; the first gets nothing on returning |
| Winner stays away, nobody wins the next event | Win expires; the winner after that gets it |
| First-ever winner stays away | Win expires with nothing issued (repeated on wiped databases) |
| Winner quits within a second of the Crown landing, and stays away | Confirmed from their save; the next winner takes it |
| Server killed as the Crown lands, winner stays away | Confirmed if it was saved, undone if not; the next winner takes it |
| Arena builds, runs, is reloaded or killed mid-build | Back to its base, 160 of 160 sampled blocks |
| Night inside the region, leaving, rejoining, reload | Dark inside only; the normal sky returns |
| Server killed at capture, at delivery and at confirmation | One Crown, on the right player, after each restart |
| Server killed during the match | Event closed at startup and staff told; Crown unmoved |
| Held match approved, held match rejected | Moved; not moved |
| Nobody plays | Cancelled, Crown unmoved |

Not covered: seeing the Watcher or hearing the sounds in a real client, Bedrock players, the production configuration, and a named WorldGuard region
for the arena (the test used the arena's own protected region).
