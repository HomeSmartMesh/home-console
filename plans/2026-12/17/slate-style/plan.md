# Slate style unification

The user reviewed every screen side by side and found small inconsistencies:

- Some screens framed their sections and others did not.
- Lane spacing differed between screens.
- Expand markers included "+/−", "⌃/⌄", "^" and no marker at all.
- Switch styles differed.
- The palette mixed green and the default Material purple.

The user then approved each change from before/after mocks. The mocks are in the Electro Context `projects/home-automation/.cache/ui-review/` cache.

The decisions:

- **Theme.** Slate blue replaces green as the app theme.
- **Fixed-meaning colours.** Humidity stays blue and temperature stays red. Other charts keep the default colours.
- **Expand marker.** A chevron at the end of each row is the only expand marker. Expanded content sits in a tinted inset within the same card.
- **Switches.** There is a single switch everywhere, including for read-only relays. A read-only switch has a flat, pale knob that keeps its on/off position (concept 5, "Raised vs flat"). There are no On/Off pills, lock icons or dashes.
- **Sliders.** Sliders keep a clear thumb marker.
- **Kept as they are:** the humidity drop with its level variants, the window and thermometer icons, and the balcony plant icon.
- **Cards and sections.** Cards are unframed, and room sections have plain titles. Icons are bare at 24 dp. The freshness dot comes after the name. Values have muted units.

The accepted style is recorded in the [Android specification](../../../../specification/android.md#visual-style).
