Status: Open

# Slate style unification implementation

Home Console 0.9.0 (36) adds `Style.kt` and applies it to every screen.

`Style.kt` contains:

- the colour tokens and the Material colour scheme
- the shared card, inset and section title
- the chevron, the freshness dot and the value-with-unit text
- `HomeSwitch`
- the sentence-case `displayName`

Changes by screen:

- **Home:** rows end with a chevron.
- **Heating:** cards use the shared card and units.
- **Room history:** uses the shared palette and an inset panel, and the openings toggle has a chevron.
- **Lights:** each room is a card. Groups and the Retro light are rows inside the inset, and each row's freshness dot follows its name.
- **Sockets:** rooms have section titles, with one card per meter. The live power is shown above the chart, the duplicate "^" row is gone, and the segmented buttons no longer show a check mark.
- **Batteries:** the freshness dot and age follow the name. Room sections are plain, and each row ends with a chevron.
- **Health:** each device has a type icon inferred from its fields and ends with a chevron. Expanded details sit in the inset.
- **Services and room pictograms:** the leftover greens were replaced with theme colours.

Verified on December 17:

- The debug compile, unit tests and signed release build passed. Vital lint was excluded as before.
- The signer is `2ffa6ad2…36a3`.
- The APK was installed on the Galaxy S24+ under the phone lease, version-verified and launched.
- Every tab and one expanded card per screen were captured at font scale 1.0 and showed no layout breaks. The captures are in the Electro Context `projects/home-automation/.cache/slate-style/` cache.
- The shared Electro phone deployment record has the APK hash.

Remaining:

- Check font scale 1.3.
- Check the Tab S7+ two-column layouts.
