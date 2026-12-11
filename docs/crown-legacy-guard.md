# Crown legacy reward hold

- During the initial release, the legacy `sovereign_crown` challenge is neither
  exposed nor awarded, even in previously frozen policies. The display name
  for the future quest is Crown of Sorrow. The ID and previously stored records
  are unchanged.
- WHEN an existing pending legacy Crown relic claim is redeemed, THE SYSTEM SHALL
  retain it and SHALL NOT transition it or submit it to LoreItems.
- The hold is keyed to the existing immutable challenge ID and its relic claim
  form. Other challenges and claims remain unchanged. The hold does not cancel
  already accepted provider deliveries or inspect existing physical items.
- This change does not award, exchange, transfer or recover the Crown of Sorrow.
  Those operations require a separate verified custody implementation. It does
  not imply physical uniqueness.

Tests exercise the pending-claim boundary and new challenge-award behavior.
The repository has no project-local EARS or SPEAR state helpers; this file records
the scoped requirements and evidence. TEST and live provider behavior are not
established by local tests.
