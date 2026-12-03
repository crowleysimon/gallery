package com.crowleysimon.gallery.ui.format

import android.content.res.Resources
import com.crowleysimon.gallery.R
import com.crowleysimon.gallery.domain.DateGroupLabel
import java.time.format.TextStyle

fun DateGroupLabel.text(resources: Resources): String = when (this) {
    DateGroupLabel.Today -> resources.getString(R.string.date_today)
    DateGroupLabel.Yesterday -> resources.getString(R.string.date_yesterday)
    is DateGroupLabel.Month -> month.getDisplayName(TextStyle.FULL, resources.configuration.locales[0])
    is DateGroupLabel.MonthYear -> resources.getString(
        R.string.date_month_year,
        month.getDisplayName(TextStyle.FULL, resources.configuration.locales[0]),
        year,
    )
}
