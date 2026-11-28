package com.example.backlogium.domain

import java.util.Locale

private val isoCountries = Locale.getISOCountries().toSet()

internal fun steamStoreCountry(value: String?): String? =
    value?.trim()?.uppercase(Locale.ROOT)?.takeIf { it in isoCountries }
