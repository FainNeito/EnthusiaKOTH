# Exclusive KOTH relics and activation gates

The legacy physical `sovereign_crown` challenge reward is held while the Crown of
Sorrow custody and transfer flow is developed. KOTH will not create new legacy
Crown relic claims or dispatch existing pending ones; separately earned tags are
unaffected. This guard does not cancel deliveries already accepted by LoreItems,
reconcile existing items, or prevent administrators from creating other items.

Each immutable challenge ID is the lifetime reward identity. Never rename
`sovereign_crown` to recycle its reward. Legacy ownership is a unique
database row, independent of seasons, reload, account inventory or item loss.
Back up the KOTH database; deleting/restoring it can destroy or rewind ownership.
No GUI, advancement grant or season reset transfers ownership. First qualifying
transaction wins; simultaneous contributors are ordered by scoring time then UUID.

Draft challenge metrics in progression.yml are inactive until TEST. All five
metrics must qualify, and the scoring/account/opposition policy must qualify each
match. Known allies collapse into one side across events. Unlisted cooperating
guilds cannot be proven independent from guild relations alone: reports prompt
staff inspection, not automatic punishment or a promise that collusion is impossible.

## Helmet template

The Crown is a netherite helmet with Protection IV, Respiration III, Aqua Affinity, Unbreaking III and Mending, and no
Thorns. LoreItems never lets its items lose durability, so it cannot break. Its name trembles in the Watcher's red, and so
does the last line of its lore; that needs `resource-pack/crown-text`, and other clients see the same words in colour,
standing still. The look needs `enthusia:crown_of_sorrow` from the server pack.

The `enthusiasignature:locked` marker in the command stops EnthusiaSignature from signing or tracking the Crown. Keep it.

Hold exactly this item for `/loreitems create`, preserving its metadata. The command is too long for chat, so run it from the
server console with your name in place of `<player>`:

```
item replace entity <player> weapon.mainhand with minecraft:netherite_helmet[item_model="enthusia:crown_of_sorrow",custom_data={PublicBukkitValues:{"enthusiasignature:locked":1b}},equippable={slot:"head",asset_id:"enthusia:crown_of_sorrow"},custom_name={"text":"Crown of Sorrow","color":"#C4382C","italic":false,"shadow_color":-14415353},lore=[{"text":"It was already warm when you put it on.","color":"#D0C6A4","italic":false},{"text":"Everyone who wore it is still in there.","color":"#D0C6A4","italic":false},{"text":"","color":"#D0C6A4","italic":false},{"text":"It does not come off.","color":"#DCD3B3","italic":false,"shadow_color":-14415353}],enchantments={protection:4,respiration:3,aqua_affinity:1,unbreaking:3,mending:1}]
```

To change a Crown that is already worn, hold the new item, open `/loreitems browse`, choose the Crown, then "Replace from
held item" and "Confirm revision". The worn Crown changes in place and keeps its wearer.

## Safe activation sequence

1. Keep production unchanged. Feature source is merged; see [tasks.md](tasks.md).
   Merge the owning network integration and verify runtime APIs, canonical pins
   and combined/trusted provider builds separately before deployment.
2. In TEST verify WorldGuard arena/notification regions and MaceGuard's current
   rotating warzone rules cover each arena. KOTH adds no separate combat rotation.
3. Inspect Signature signer UUID, tracker metadata, LoreItems definitions, actual
   enchantments, lore and helmet model. Test full inventory/offline delivery,
   restart/retry with the SAME claim ID and player identity.
4. Register the chosen earned tags in EnthusiaTags; tag IDs and LoreItems
   definition keys remain blank by default. A blank exclusive definition does
   not reserve ownership or complete that exclusive challenge.
5. Calibrate challenge difficulty, age/playtime, repeated opponents, scoring,
   account/roster and package value. Package quantities/currency have one fixed
   event pool; different item definitions still require economic value review.
6. Enable protection and progression together only after TEST acceptance. Enabled
   progression replaces legacy monetary and command rewards, avoiding a second pool.

## Claims and staff operations

Players: `/ekoth claims`, `/ekoth challenges`, `/ekoth eligibility`.
Staff: `/ekoth history`, `/ekoth reports <match UUID>`, `/ekoth readiness`.
`/ekoth reconcile` lists uncertain currency/XP claims. After checking the actual
provider, `/ekoth reconcile <claim-id> paid|retry <evidence>` records staff identity
and evidence. `retry` explicitly confirms unpaid; it never transfers a relic.
Economy/XP operations enter REVIEW before dispatch and never replay automatically.
Command acceptance is not proof of the XP amount; configure only a verified
supported companion command. LoreItems QUEUED means durable queue acceptance,
not physical delivery. Its operation IDs survive retries and restarts.

The readiness command reports world/region/provider/schedule/possible overlap
checks. MaceGuard arena scope, template authenticity/visuals and XP behavior remain
manual TEST gates. Observed membership history is not an invented joined-at value;
when the optional roster age gate is enabled, unknown history fails closed.
All guild relation changes conservatively exclude challenge credit for active
matches, including changes that might later return to the original relationship.

Current Advancements display-only renderer is supported via owner-bound
ProjectionService (0..1000 progress). Full renderer uses KothProgressionV1 (0..100),
with its own eKOTH rewards suppressed, ordinary triggers/admin grants blocked and
automatic root grants disabled. Provider failures preserve the current display.
