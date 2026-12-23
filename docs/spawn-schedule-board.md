# Spawn schedule board

Base 5dbf248. Use a separate schedule-board type in the existing one-second text display service. Place it through holograms.yml so other servers opt in.

- BOARD-01. Show the next future scheduled arena, its type and team, local start and countdown. Use Winterfell for SMP arena koth2. Preserve arena IDs and player-facing names elsewhere.
- BOARD-02. Use the scheduled Blitz rule when present. Omit stale slots, handle idle or locked schedules and keep the command visible.
- BOARD-03. Show up to three guilds from the existing cached all-time wins lookup. Never insert sample records.
- BOARD-04. Match the transparent Warzone board with shadowed, centered text. Keep existing hologram types unchanged.

Check HologramRendererTest before and after implementation. Run the full test suite and inspect the shaded jar. After activation inspect the spawn sightline, countdown rollover and /ekoth schedule together.
