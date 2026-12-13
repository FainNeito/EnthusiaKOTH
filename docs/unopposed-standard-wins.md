# Ordinary KOTH payouts

For future public matches, set `reward-protection.allow-unopposed-standard-wins` to true to allow a scoring winner to receive the ordinary payout without an independent opponent. The default is false. Keep `require-opposition` true for Guild Blitz Pioneer. Its schedule validator requires that setting.

At match initialization the service selects a copy of the protection policy for ordinary rounds. Blitz retains the original policy. Account, roster, minimum team count, repeat opponent checks and rival-based cosmetic requirements remain in effect. The change does not replay completed matches.

On 71d5bee the new regression first failed to compile because the round setting and selector were absent. With the patch, the guild deposit and recorded win were verified once each, with the original Blitz policy unchanged. Schedule validation also passed with Guild Pioneer and the new setting enabled. JDK 21 Gradle test and shadowJar completed with 755 tests passed and 2 skipped. The SMP configuration was saved and read back on December 12, 2026. The jar remains local. Verify the next eligible ordinary payout and Blitz schedule after deployment.
