package com.crowleysimon.gallery.ui.format

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import com.crowleysimon.gallery.domain.DateGroupLabel
import java.time.Month
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DateLabelsTest {
    private val resources: Resources = localizedResources(Locale.US)

    @Test
    fun todayAndYesterdayUseStringResources() {
        assertEquals("Today", DateGroupLabel.Today.text(resources))
        assertEquals("Yesterday", DateGroupLabel.Yesterday.text(resources))
    }

    @Test
    fun monthLabelsUseTheResourcesLocale() {
        assertEquals("September", DateGroupLabel.Month(Month.SEPTEMBER).text(resources))
        assertEquals("October 2025", DateGroupLabel.MonthYear(Month.OCTOBER, 2025).text(resources))
    }

    private fun localizedResources(locale: Locale): Resources {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val configuration = Configuration(context.resources.configuration).apply {
            setLocale(locale)
        }
        return context.createConfigurationContext(configuration).resources
    }
}
