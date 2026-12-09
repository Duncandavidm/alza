package app.monavi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.monavi.core.i18n.tr
import app.monavi.ui.theme.MonAviBrand
import app.monavi.ui.theme.MonAviTheme
import app.monavi.ui.theme.weight

/** Un país de la app (Shared/AppRegion.swift `AppCountry`), sin depender de la capa de datos. */
@Immutable
data class CountryOption(
    val code: String,
    val flag: String,
    val name: String,
    val currencyName: String,
) {
    /** "🇵🇦 Panamá" */
    val label: String get() = "$flag $name"
}

/** Los países disponibles, con los mismos textos que iOS. */
object AppCountries {
    val panama: CountryOption get() = CountryOption("PA", "🇵🇦", tr("Panamá"), tr("Dólar estadounidense (USD)"))
    val colombia: CountryOption get() = CountryOption("CO", "🇨🇴", "Colombia", tr("Peso colombiano (COP)"))
    val available: List<CountryOption> get() = listOf(panama, colombia)
}

/**
 * Lista de países con bandera y moneda (Core/UI/CountryPicker.swift), para la bienvenida
 * y Mi perfil. Va dentro de una sección de lista: cada país es una fila.
 */
@Composable
fun CountryPicker(
    selectedCode: String,
    onSelect: (CountryOption) -> Unit,
    modifier: Modifier = Modifier,
    countries: List<CountryOption> = AppCountries.available,
    showDividers: Boolean = true,
) {
    val colors = MonAviTheme.colors
    val type = MonAviTheme.type
    Column(modifier) {
        countries.forEachIndexed { index, country ->
            val isSelected = country.code == selectedCode
            Row(
                Modifier
                    .fillMaxWidth()
                    .iosClickable(role = Role.RadioButton) { onSelect(country) }
                    .semantics(mergeDescendants = true) {
                        contentDescription = "${country.name}, ${country.currencyName}"
                        selected = isSelected
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(country.flag, fontSize = 34.sp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(country.name, style = type.body.weight(FontWeight.SemiBold), color = colors.label)
                    Text(country.currencyName, style = type.caption, color = colors.secondaryLabel)
                }
                if (isSelected) {
                    Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MonAviBrand.primary, modifier = Modifier.size(22.dp))
                }
            }
            if (showDividers && index < countries.lastIndex) {
                androidx.compose.material3.HorizontalDivider(
                    modifier = Modifier.padding(start = 62.dp),
                    thickness = app.monavi.ui.theme.MonAviDimens.hairline,
                    color = colors.separator,
                )
            }
        }
    }
}
