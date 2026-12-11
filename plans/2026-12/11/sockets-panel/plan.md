# Sockets panel

Opened 2026-12-11. Use the same room and appliance pictogram style as Heating and Lights. Keep all room lanes open and put instantaneous watts beside the power trend. Pair 24 h and 30 d with their respective kWh totals, including partial and unavailable states. Show a compact, read-only relay indicator and add the observation age above one minute.

The API supplies hourly peak watts through the last full hour. Show a separate marker for fresh live watts after that cutoff. Keep data gaps visible.

Verify the layout at phone and tablet widths with late and missing readings, zero watts, partial history and the relay states. Confirm the relay indicator issues no command. [Implementation and verification](implementation.md)

The integration packet is under `VectorMind/electro-context/plans/2026-12/11/sockets-panel/` in the dev root.
