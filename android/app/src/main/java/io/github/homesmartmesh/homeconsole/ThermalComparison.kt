package io.github.homesmartmesh.homeconsole

internal data class ThermalComparison(val difference: Double) {
    val marker: Float get() = ((difference + 3.0) / 6.0).coerceIn(0.0, 1.0).toFloat()
    val label: String get() = when {
        difference < -0.5 -> "Below target"
        difference > 0.5 -> "Above target"
        else -> "Near target"
    }
}

internal fun compareTemperatures(
    measured: Reading<Double>,
    target: Reading<Double>,
    now: Long,
    current: Boolean,
): ThermalComparison? {
    if (!current) return null
    val temperature = measured.value ?: return null
    val setpoint = target.value ?: return null
    val measuredAt = measured.observedAt ?: return null
    val targetAt = target.observedAt ?: return null
    if (now - measuredAt !in 0 until 3_600 || now - targetAt !in 0 until 3_600) return null
    return ThermalComparison(temperature - setpoint)
}
