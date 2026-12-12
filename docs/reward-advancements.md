# KOTH reward advancements · release and acceptance notes

## When this must be loaded

**For personal First Standard credit, the contributor journal must be loaded
before the first eligible public guild win.** The preceding build (f388c30)
can award the lifetime guild honor and its ordinary prize without this patch.
For a progression-off manual opener, it does not persist the qualifying
individual scorers. A restart *after* the win cannot recover them.

The lifecycle snapshot contains teams and team scores, not personal qualifying
seconds. The protection audit has team activity and exclusions. LumaGuilds
broadcasts its shared capture and streak receipts to online guild members;
those are not proof of taking the hill. Presence, a roster, a later recruit, a
guild-bank deposit, and a name in chat are not substitutes for scoring evidence.
Do not reconstruct a First Standard or guild Pioneer roster from these sources.
An older first remains on the leaderboard without fabricated personal credit.
A solo title has its own immutable winning player UUID.

## The existing ekoth tab

The pilot owns the root at (0,0). One row shows independent server firsts; each
collection row starts with its own tag milestone and leads to three bundled
rewards. No card grants, queues, retries, or pays anything. The exact source
catalogue is EnthusiaTags.KothCollection; there is no ambient player trail.

| Milestone | Kill animation | Join or death | Leave or kill message |
| --- | --- | --- | --- |
| First Ascent | Rimefall | Summit Call (join) | Frostline Farewell (leave) |
| Contender | Ember Sigil | Emberwake (death) | Standard Breaker (kill) |
| Warzone Veteran | Black Banner | Last Light (death) | Beneath the Ice (kill) |

The native Java view is 113 pixels tall. The four row origins are 0, 28, 56
and 84 pixels; the final 26-pixel frame ends at 110. The three helmets mark
tag tiers; every card has a distinct item icon. With the paired pilot, the
three titles and nine delivered cosmetics have one criterion each, rather
than a misleading 0/100. Only milestones need a progress meter.

The collection uses the existing opt-in switch. Do not enable progression on a
manual opener to make a tab appear. A previously earned collection remains
visible as paused even when the track is later disabled. Unrelated custom
challenges keep their keys and progress. A colliding historical bundle gets an
`archive/` display prefix; the claim ID never changes.

* **Milestones:** existing percentages, capped at 99 until the player's approved
  protected win has both its award and its exact typed `KOTH_TAG` claim.
  An earned claim can still be pending. All three children wait for the same
  provider-confirmed `GRANTED` receipt. An old `TAG` or a selected cosmetic
  cannot unlock the bundle. Use the existing `/koth claims` to claim.
* **First Standard:** the lifetime guild result plus personal scoring at the
  configured contributor threshold, committed on that winning event. Protection
  must verify a real opposing side, a stable roster and eligibility. Invalid
  accounts, allies, non-scoring members and late joiners do not qualify.
* **First Victor:** only the official lifetime solo winner's UUID.
* **Blitz Pioneer:** only the first completed official series, not a round. For
  guilds take the union of qualifying contributors to the champion's winning
  rounds in that series, even if another guild took the final round. For solo
  use the single champion. An unfinished or invalid series earns nothing.
* **Crown of Sorrow:** deliberately excluded by the existing source gate.
  No queue receipt, staging acknowledgment, completion percentage, tag or
  legacy relic claim can award the card or play audio. A future separate
  release must prove durable issuance, not merely eligibility. The companion
  pilot has the one-shot Last Watch presentation contract for that future
  work. This patch does not wire it to a quest or change custody.

## Recovery and verification

The only schema addition is `koth_honor_contributors(event_id, guild_key,
player_id)`. A new win captures witnesses in a savepoint inside the existing
transaction. Failure to store optional proof must not retry an economy payout.
Replay cannot add witnesses. Rollback to the earlier plugin leaves this table
unused; do not drop it. The personal honor cache follows the three immutable
title slots. Receipt reads are bounded and invalidated by commitment and
claim transitions. Reconciliation is silent, not a celebration. Shared UAA
teams are skipped. No new commands, permissions, whitelist edits or config
migrations are required.

Run `test shadowJar`, then the separately gated provider checks with their
actual provider artifacts. On a local, empty-world fixture verify owner-only
tab registration, independent-guild and solo cards, an incomplete Blitz, a
full series, pending/sending versus persisted delivery, two ordinary players,
rejoin, restart and a zero-award case. With the cosmetic track enabled only
on the fixture, check all 15 cards fit four rows at normal scale. With the
track off and no history, only armed or existing honors should appear.
Verify the Crown is absent and no sound is fired. Review the exact merged
candidate against live and already staged artifacts before any rollout.
