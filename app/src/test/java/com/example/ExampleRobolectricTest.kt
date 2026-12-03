package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    @Config(qualifiers = "fa")
    fun `read persian app_name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("آکادمی سنتورا", appName)
    }

    @Test
    @Config(qualifiers = "en")
    fun `read english app_name from en locale context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("SANTURA Academy", context.getString(R.string.app_name))
        assertEquals("Learn the Art of Santur", context.getString(R.string.app_tagline))
    }

    @Test
    @Config(qualifiers = "fr")
    fun `non-english locale falls back to default persian app_name`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("آکادمی سنتورا", context.getString(R.string.app_name))
        assertEquals("آکادمی هوشمند آموزش سنتور", context.getString(R.string.app_tagline))
    }
}
