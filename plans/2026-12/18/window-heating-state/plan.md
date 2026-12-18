# Open windows on the Heat tab

Opened 2026-12-18. The owner chose option B the same day, with the window tiles made lower and moved below the slider and presets. [Implementation and checks](implementation.md)

## Problem

Heat Cut pauses a room's valve while a window is open. The Heat tab shows only "Off" and 0%, without the reason. While paused, the API refuses target changes and the app disables the controls, so a contact sensor stuck at open would lock the owner out of heating.

## Options

![Option A puts a window icon beside the heating status word. Option B adds a strip under the lane that names the window and offers Heat anyway.](options.svg)

Chosen: B. It names the window, and the override is one tap away. It takes extra height only when something needs attention.

## Rules for either option

- The window icon is the one already used on Home.
- Heating controls stay usable in every window state. This replaces the current rejection while a valve is off.
- **Heat anyway** resumes heating until all the room's windows have closed. The next opening pauses it again. Heat Cut already acts only on the change between "all closed" and "one open", so its logic can stay.
- Setting a target while paused keeps the pause and applies when heating resumes. Only Heat anyway resumes heating.
- A sensor without a recent report never pauses heating. It shows as unknown.

## Work needed

- Home API: a resume and a pause action per room that send each valve make its own mode, plus target writes while paused. Check on a Eurotronic valve that a target written in window mode survives.
- Home API: add the opening time to `roomApertures`. `observedAt` is the latest report, not the opening.
- App: keep contact names and times, which the parser drops today. Show mode `heat` as "Heating", not "Boost", for the Shelly valve.
- Kitchen, Bedroom and Office follow the same rules. Bathroom has no window contact and shows no icon.
