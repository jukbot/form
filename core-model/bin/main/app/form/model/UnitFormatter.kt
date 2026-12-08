package app.form.model

import java.util.Locale
import kotlin.math.roundToInt

/**
 * Locale-safe numeric, weight, and height formatter shared across UI and PDF/58mm report renderers.
 */
object UnitFormatter {
    private const val LB_PER_KG = 2.2046226
    private const val CM_PER_INCH = 2.54

    fun convertWeight(kg: Double, unitSystem: UnitSystem): Double =
        if (unitSystem == UnitSystem.IMPERIAL) kg * LB_PER_KG else kg

    fun weightUnit(unitSystem: UnitSystem): String =
        if (unitSystem == UnitSystem.IMPERIAL) "lb" else "kg"

    fun formatWeight(kg: Double, unitSystem: UnitSystem): String =
        String.format(Locale.US, "%.1f %s", convertWeight(kg, unitSystem), weightUnit(unitSystem))

    fun formatWeightDelta(deltaKg: Double, unitSystem: UnitSystem): String =
        String.format(Locale.US, "%+.1f %s", convertWeight(deltaKg, unitSystem), weightUnit(unitSystem))

    fun formatWeightRange(
        lowKg: Double,
        highKg: Double,
        unitSystem: UnitSystem,
        includeUnit: Boolean = false,
    ): String {
        val lo = formatOneDecimal(convertWeight(lowKg, unitSystem))
        val hi = formatOneDecimal(convertWeight(highKg, unitSystem))
        return if (includeUnit) "$lo–$hi ${weightUnit(unitSystem)}" else "$lo–$hi"
    }

    fun formatHeight(cm: Int, unitSystem: UnitSystem): String {
        if (unitSystem == UnitSystem.IMPERIAL) {
            val totalInches = (cm / CM_PER_INCH).roundToInt()
            return "${totalInches / 12}'${totalInches % 12}\""
        }
        return "$cm cm"
    }

    fun formatOneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

    fun formatTwoDecimals(value: Double): String = String.format(Locale.US, "%.2f", value)

    fun formatSignedOneDecimal(value: Double): String = String.format(Locale.US, "%+.1f", value)
}
