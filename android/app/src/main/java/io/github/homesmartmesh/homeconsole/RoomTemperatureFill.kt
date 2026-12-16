package io.github.homesmartmesh.homeconsole

internal fun roomTemperatureFill(room: String, temperatureC: Double, outsideC: Double?, month: Int): Float {
    val seasonalOutside = when (month) {
        12, 1, 2 -> 3.0
        6, 7, 8 -> 23.0
        else -> 12.0
    }
    val outside = outsideC?.takeIf { it.isFinite() } ?: seasonalOutside
    val adjustment = ((outside - 10.0) / 8.0).coerceIn(-1.5, 2.5)
    val roomOffset = when (room) {
        "bedroom" -> -1.5
        "hallway" -> -1.0
        "bathroom" -> 1.5
        else -> 0.0
    }
    val center = if (room == "balcony") 14.0 + 2.0 * adjustment else 21.5 + roomOffset + adjustment
    val halfRange = if (room == "balcony") 12.0 else 5.0
    return ((temperatureC - center + halfRange) / (2 * halfRange)).coerceIn(0.0, 1.0).toFloat()
}
