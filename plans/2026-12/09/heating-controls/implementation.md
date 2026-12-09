# Implementation

Home Automation a5b2e28 is deployed on Silent with dedicated heating writes enabled. Android c8d255c builds as Home Console 0.6.0 and is installed on the S24+. Presets and the Away target are server configuration. The request route reuses the durable per-thermostat command store and waits for confirmation. The Home Console tile continues displaying the reported setpoint while controls show the pending selection.

Lighting command feedback now overlays the switch-off button and reports errors through a snackbar. The room grid keeps its bounds and control styling during requests.
