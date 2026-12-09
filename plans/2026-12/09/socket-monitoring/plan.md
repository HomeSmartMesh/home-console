# Room-by-room power monitoring

Home Automation owns meter discovery, live observations, counter units, and accumulated energy from InfluxDB. Android groups the meters by room and presents their live watts and recent history.

| Area | Approved monitoring inventory |
|---|---|
| Bathroom | Washing machine and Dryer |
| Kitchen | Dishwasher, Microwave, Fridge, and Freezer |
| Living room | TV, Sonos Front, Sonos Rear, Wi-Fi mesh, and Routers and servers |
| Office | PC and LIFX lamp |
| Bedroom | Poster Light |

Show 24 h and 30 d kWh and an hourly peak power line between the live value and energy totals when power varies. Keep missing readings, last-known values, and partial totals explicit. Sockets remain read-only.

Quiet the expanded Heating panel and use a temperature-dependent blue-to-red accent for preset buttons, slider and setpoint text.
