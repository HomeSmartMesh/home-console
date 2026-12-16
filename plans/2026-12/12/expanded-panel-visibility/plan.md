# Expanded panel visibility

Opened 2026-12-12. Expanding a dashboard panel should reveal its header and full contents when there is enough room. A taller panel should start at the viewport top, leaving its lower details available by scrolling.

Use the shared `revealOnExpand` modifier on the entire panel, including both its header and expanded content. It uses the dashboard's active vertical scroll viewport. Nested panels can apply it independently.

Verify a near-bottom expansion in Heating, Sockets, Lights and Batteries. Check that a tall light group starts at the top and that manual scrolling can continue through the remaining rows.
