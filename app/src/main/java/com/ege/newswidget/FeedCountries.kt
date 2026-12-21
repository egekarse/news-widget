package com.ege.newswidget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/** First tab is always the home country. Changing it requires an explicit replacement. */
internal fun List<Region>.editFeedCountry(country: Region, replacement: Region? = null): List<Region> {
    if (country !in COUNTRIES) return this
    if (country != first()) return if (country in this) this - country else this + country
    if (replacement == null || replacement !in COUNTRIES || replacement == country) return this
    return (listOf(replacement) + drop(1)).distinct()
}

internal fun List<Region>.moved(from: Int, to: Int): List<Region> =
    toMutableList().apply { add(to, removeAt(from)) }

internal fun AppSettings.withFeedCountries(chosen: List<Region>): AppSettings {
    val countries = chosen.filter { it in COUNTRIES }.distinct()
    return if (countries.isEmpty()) this else copy(home = countries.first(), regions = countries)
}

@Composable
internal fun FeedCountriesDialog(selected: List<Region>, onDismiss: () -> Unit, onSave: (List<Region>) -> Unit) {
    var chosen by rememberSaveable(selected) { mutableStateOf(ArrayList(selected)) }
    var replacing by rememberSaveable { mutableStateOf(false) }
    // Keep each row in place as the user checks and unchecks it.
    val rows = remember(selected) { selected + COUNTRIES.filterNot { it in selected } }
    fun back() { if (replacing) replacing = false else onDismiss() }
    AppAlertDialog(
        onDismissRequest = ::back,
        title = { Text(stringResource(if (replacing) R.string.replace_home else R.string.countries)) },
        text = {
            val home = chosen.first()
            key(replacing) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    if (replacing) Text(stringResource(R.string.replace_home_hint, regionName(home)),
                        Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    for (country in rows) {
                        if (replacing && country == home) continue
                        val checked = country in chosen
                        val action = when {
                            replacing -> Modifier.clickable {
                                chosen = ArrayList(chosen.editFeedCountry(home, country))
                                replacing = false
                            }
                            country == home -> Modifier.clickable { replacing = true }
                            else -> Modifier.toggleable(checked, role = Role.Checkbox) {
                                chosen = ArrayList(chosen.editFeedCountry(country))
                            }
                        }
                        Row(Modifier.fillMaxWidth().then(action).heightIn(min = 50.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            CountryMark(country)
                            Text(regionName(country), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            if (country == home) {
                                Text(stringResource(R.string.home_country) + " ›", Modifier.wrapContentWidth(),
                                    color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.labelMedium)
                            } else if (!replacing) Checkbox(checked = checked, onCheckedChange = null)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (!replacing) TextButton(onClick = { onSave(chosen) }) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = ::back) { Text(stringResource(if (replacing) R.string.back else R.string.cancel)) }
        },
    )
}
