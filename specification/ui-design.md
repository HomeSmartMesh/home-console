# Home Console UI design

This is the visual style of every Home Console screen. It was agreed on 2026-12-17 after a side-by-side review of all screens and before/after mocks of each change. It first shipped in 0.9.0 (36). The [Slate style packet](../plans/2026-12/17/slate-style/plan.md) records how it was decided.

The tokens and shared components live in [`Style.kt`](../android/app/src/main/java/io/github/homesmartmesh/homeconsole/Style.kt). A new screen uses those components rather than its own colours, cards or markers. If a screen needs something the components don't cover, add it to `Style.kt` and to this page.

## Principles

- Each element looks the same on every screen. A card, an expand marker, a switch or a unit should not change from one tab to the next.
- A colour either belongs to the theme or carries a meaning. Colours that carry a meaning stay the same whatever the theme.
- Structure comes from spacing and section titles, not from frames and borders.
- Each control shows whether it can be operated. It never hides its state to do so.

## Colours

### Theme

These brand colours can change if the theme changes. Material's default purple and the earlier forest greens are not used.

| Token | Value | Use |
| --- | --- | --- |
| `Accent` | `#3A5878` | Primary buttons (Away), selected tab, links, the heating target value |
| `Tint` | `#DFE6EE` | Selected segmented button, the room-pictogram fill |
| `Inset` | `#EEF2F6` | Panel for expanded details, chart paper |
| `Screen` | `#F2F4F6` | Screen background |
| `Card` | `#FFFFFF` | Cards |
| `Ink` | `#1A2230` | Primary text and icons |
| `Muted` | `#56606D` | Secondary text, units, section titles, chevrons |
| `Divider` | `#DEE3E9` | Row dividers, inactive slider tracks, chart grid |
| `Outline` | `#A3AFBD` | Outlined buttons |
| `Weather` | `#E7ECF2` | Outside weather panel on Home |

`homeColorScheme()` maps these tokens onto the whole Material 3 scheme, so stock components such as segmented buttons, dialogs and menus pick them up without per-screen overrides.

### Colours with a fixed meaning

| Token | Value | Meaning |
| --- | --- | --- |
| `Fresh` | `#12A65B` | A reading is fresh, or a service is online and healthy. Use it only for status, never as decoration. |
| `Stale` | `#8A8F93` | A reading is stale, unverified or unknown |
| `LightOn` | `#FFD833` | A light or relay is on |
| `Humidity` | `#246A9B` | Humidity, in charts and in the drop icon |
| `Temperature` | `#A5343C` | Temperature, in charts and in the warm end of the thermometer |

Charts other than humidity and temperature keep their default colours. For example, the socket power trend is `#386C78`.

Warnings use amber `Warning` `#90501F`, on `WarningTint` `#F9EBDD` where they need a surface, and errors use the Material error colour. They are only for states that need attention.

## Layout

| Measure | Value |
| --- | --- |
| Screen margin | 16 dp (`ScreenMargin`) |
| Gap between cards | 8 dp (`CardGap`), also between columns in two-column layouts |
| Card padding | 12 dp (`CardPadding`) |
| Card shape | 12 dp radius, 1 dp shadow, no border (`HomeCard`) |
| Inset shape | 10 dp radius, 12 dp padding, inside the card with 12 dp to the card edge (`ExpandedInset`) |
| Leading icon | 24 dp, bare, in `Ink`. No frame or background square |
| Section icon | 20 dp, bare, beside a section title |
| Touch targets | At least 48 dp high for rows. The switch and a standalone chevron meet the minimum interactive size |

A group of cards, such as a room on Sockets or Batteries or a room in the Health device list, gets a `SectionTitle` above the cards: `titleSmall`, semi-bold, in `Muted`. It never gets a coloured header band or a frame around the whole group.

A single list of rows, such as Home or Services, can sit straight on the screen with `Divider` lines between the rows.

## Row anatomy

Every collapsible row reads from left to right in the same order:

1. A leading icon, 24 dp.
2. The name, in sentence case (`displayName`). The raw device name is shown in the expanded details when it differs.
3. The freshness dot (`FreshDot`, 7 dp), straight after the name. When a reading is old, its short age follows the dot, for example "22h".
4. The values. Each value uses `ValueText`: the number is in the row's style, and the unit is 55 % of its size (at least 11 sp), in `Muted`, after a thin space.
5. A switch or slider, where the row has one.
6. The chevron, always last.

Columns that line up from row to row, such as temperature and humidity on Home, keep fixed weights so the values align down the list.

## Expanding

- The chevron (`ExpandChevron`) is the only expand marker. It points down when the row is closed and turns to point up when it is open. Do not use "+/−", "⌃/⌄", "^", text buttons or a second marker anywhere in the expanded area.
- Tapping anywhere on the header row, apart from its controls, toggles the row. Where controls take up the middle of the row, the chevron is its own 40 dp target with a spoken label, such as "Show room lights".
- Expanded content opens inside the same card, in `ExpandedInset`. A nested group, such as a light group or the Retro light, is a row inside the inset with a divider above it. It is never a card inside a card.
- The row stays in place when it opens (`revealOnExpand`).

## Switches

There is one switch, `HomeSwitch`, used for every on/off item: room lights, light groups, single lights and socket relays. The track is 52 × 32 dp. The knob is 24 dp when on and 16 dp when off.

| State | Track | Knob |
| --- | --- | --- |
| On, can be changed | `LightOn` yellow | White, raised with a 2 dp shadow |
| Off, can be changed | `#E4E7EB` with a `#76808C` border | `#76808C`, raised |
| On, read-only | `#F4E6A0`, pale yellow | `#FBFAF4`, flat |
| Off, read-only | `#EEF0F3` with a `#D3D8DE` border | `#B6BEC8`, flat |

- A read-only switch is flat and pale, and it still shows whether the item is on or off. This covers a relay without control, an unavailable feed and the stale-data state. It has no lock icon and no dashes, and it is never replaced by an On/Off label.
- A socket relay can show `!` for overpower or `?` for an unknown state inside the knob.
- An item that cannot be reached at all shows "Unavailable" in place of the switch.

## Sliders

- Sliders keep a visible thumb as the marker that shows they can be adjusted.
- The active track is the item's colour: yellow for light brightness, red for the heating target. The inactive track is `Divider`.
- A short readout such as "Off" or "42%" sits at the end of the slider.

## Heating lanes

- The top row holds the room pictogram, name, freshness dot and age of the target report, window icon, a 16 dp humidity drop with its value, and the chevron.
- Below it are three columns: room temperature, target with its direction icon, and the radiator metal temperature above the valve opening. A room without a metal sensor labels the third column "Valve".
- The window icon lines up with the radiator icon, and the humidity with the metal temperature. A room without a window sensor keeps the empty icon slot.
- The metal temperature is grey, and turns `#9A4F25` from 5 °C above the room temperature. An old reading stays grey and shows its age in place of the unit.

## Windows on the Heating tab

- The window icon sits before the humidity in the lane's top row. It is amber when a window is open and shows "?" when the state is unknown.
- The collapsed lane shows no window message. A paused room shows "Paused" in place of the valve percentage.
- A strip under the window tiles in the expanded details appears only when something needs attention (`WindowStrip`). Amber names the open window, how long it has been open and whether the valve has closed, with one button: **Heat anyway** or **Pause**. A white strip reports a sensor that stopped reporting and has no button.
- **Heat anyway** is a temporary override of the window pause. It ends when every window of the room has closed.
- A paused room shows the target it will resume at. The target controls stay usable, under the title "Target once resumed".
- The expanded card lists each window in one low tile (`WindowTiles`), below the slider and presets. The icon and colour carry the state. The first word is dropped when all names in the room share it.

## Bottom row

- The bottom row holds the status of Silent and the version, then **Health**, **Services** and **About**. Health has two tabs, **Devices** and **Batteries**.
- Unread warnings put the same 6 dp `Accent` dot after **Health**. Health then opens on **Devices**, **Warnings**, and showing the list there marks them as read for all phones. New ones keep a dot in the list until it is left. Warnings that are gone are grey.
- A newer app version is a `Tint` banner above the row with **Update** and **Hide**. After Hide, a 6 dp `Accent` dot follows **About**.

- **About** has the card **Connection away from home** with **Add profile** or **Remove profile**, and the row **Way to Silent**: Home network, Android’s VPN or Built-in connection.

## Approval of the phone

- Until the phone is approved, one page replaces the whole app: its code, the command for Silent with **Copy the command**, a turning mark, and the connection to Silent at the bottom. It gives way by itself after the approval, and comes back when the phone is removed.
- When Silent refuses the phone, the page says why instead of showing a code.

## Agents chat

- The tab opens on a landing page: what is left of both subscriptions, then the chats under **Working now**, **Ready to read** and **Earlier**, and one **New chat** button at the bottom. A working chat shows its current step. There are no preset actions.
- The tab is there only when the role of the phone gets the agents.
- Without a way to Silent, the page and an open chat say why, for example to connect to home Wi-Fi or VPN.
- A chat fills the whole window, without the tabs and the bottom row. The back arrow at the top left and Android's back both return to the landing page. A job continues meanwhile, and an unsent text is kept.
- The message box is a rounded card at the bottom with one round button, **Send** or **Stop**. A new chat has the agent choice in it, which opens a sheet with the models and limits.
- Questions are `Tint` bubbles on the right. Answers are plain text on the screen, below one `Muted` line with the time and the steps that expands.
- While an agent works, a `HomeCard` lists the last four steps with a check mark, and the current one with a turning mark.

## Charts

- Charts sit on the `Inset` panel. They use `Divider` grid lines and `Muted` labels, with the lanes sharing a value gutter on the right.
- The socket power chart follows the lane style. The live power is shown above the chart as "Live power … W". Max, Now and 0 W are labels in the gutter, not a large number inside the plot.
- Humidity is always blue and temperature always red, in charts and in their icons.

## Other controls

- **Segmented buttons** show no check mark (`icon = {}`). The selected segment uses `Tint`.
- **Primary actions** (Away, Set target) use filled buttons in `Accent` with the card shape. "All lights off" stays black, because it acts across the whole house.
- **Secondary actions** inside details, such as Force valve closed, Reconfigure reporting and Record battery change, use outlined or text buttons in the theme colours.

## Icons

- Room pictograms, device icons and socket pictograms are line icons in `Ink`.
- The balcony uses the plant pictogram.
- The humidity drop keeps its fill level and size variants for low, medium and high humidity.
- The thermometer stays on Home. The window icon is shared by Home and Heating.
- Health infers a device's type icon from the fields it reports: contact sensor, radiator valve, weather sensor, plug or switch.

## Accessibility

- The chevron's spoken label says what opens, for example "Show Washing machine power chart". When the whole header row handles the tap, the chevron is hidden from accessibility, and the row reports "Expanded" or "Collapsed" instead.
- A switch reads as a switch with its state. A read-only relay says "read-only" in its description.
- Freshness dots have a spoken description, such as "Current power reading" or "Unverified or older reading".
- Layouts must hold at font scale 1.3 without clipping. The first 0.9.0 check covered font scale 1.0 only, so 1.3 and the Tab S7+ two-column layouts are still to be verified.
