# Newcomer protection and KOTH admission

A player whose osNewbie protection is active cannot enter the configured bounds of an enabled KOTH arena, even between matches. This uses the same boundary as permanent arena protection (WorldGuard region or native protected region plus capture zone). It does not use the player's rank, newcomer RTP eligibility or playtime and never changes their protection.

Normal movement, teleports and portals are checked at entry. A protected player who logs in inside an arena or would respawn there is sent to a server world spawn outside the arena; the same correction applies to protected vehicle passengers crossing the boundary. Verify that the server has a safe world spawn outside all KOTH arenas before rollout. Existing players can still leave the arena normally.

osNewbie is optional for non-Enthusia installs. When it is installed but cannot answer, KOTH denies new entry rather than assuming protection has ended. No command, permission, arena bounds or saved data changes are required.

## Verification before rollout

- With the exact osNewbie build, walk and teleport to an outer part of the arena, away from the capture point; both should be blocked while protection is active.
- End protection through normal osNewbie behavior, then repeat; both attempts should work immediately.
- Check a portal, vehicle crossing, and logging in or respawning inside. Check nearby legal routes and any event collectibles in the arena; their placement is not changed.
