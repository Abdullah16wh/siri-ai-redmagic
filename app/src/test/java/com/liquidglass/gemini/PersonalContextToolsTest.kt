package com.liquidglass.gemini

import com.liquidglass.gemini.model.DemoWidgets
import com.liquidglass.gemini.model.GeminiWidgetType
import com.liquidglass.gemini.model.RichWidgetData
import com.liquidglass.gemini.tools.GeminiWidgetActionHandler
import com.liquidglass.gemini.tools.PersonalContextTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalContextToolsTest {

    @Test
    fun widgetTypes_wireAliasesAndLegacyInferenceResolveCorrectly() {
        assertEquals(GeminiWidgetType.SPORTS, GeminiWidgetType.fromWireName("scoreboard"))
        assertEquals(GeminiWidgetType.WEATHER, GeminiWidgetType.fromWireName("forecast"))
        assertEquals(GeminiWidgetType.FLIGHT, GeminiWidgetType.fromWireName("boarding-pass"))
        assertEquals(GeminiWidgetType.CALENDAR, GeminiWidgetType.fromWireName("meeting"))
        assertEquals(GeminiWidgetType.TIMER, GeminiWidgetType.fromWireName("countdown"))
        assertEquals(GeminiWidgetType.MEDIA, GeminiWidgetType.fromWireName("now_playing"))
        assertEquals(GeminiWidgetType.STOCK, GeminiWidgetType.fromWireName("finance"))
        assertEquals(GeminiWidgetType.NAVIGATION, GeminiWidgetType.fromWireName("directions"))
        assertEquals(GeminiWidgetType.PHOTO_RECALL, GeminiWidgetType.fromWireName("photo"))
        assertEquals(GeminiWidgetType.SMART_HOME, GeminiWidgetType.fromWireName("thermostat"))
        assertEquals(GeminiWidgetType.TRANSLATION, GeminiWidgetType.fromWireName("translate"))
        assertEquals(GeminiWidgetType.ACTION_RESULT, GeminiWidgetType.fromWireName("calculator"))

        assertEquals(
            GeminiWidgetType.FLIGHT,
            GeminiWidgetType.inferFromLegacyFields("SFO", "On Time", "UA 875 · Gate G14")
        )
        assertEquals(
            GeminiWidgetType.PHOTO_RECALL,
            GeminiWidgetType.inferFromLegacyFields("IMG", "Kyoto", "14 photos matched")
        )
        assertEquals(
            GeminiWidgetType.TIMER,
            GeminiWidgetType.inferFromLegacyFields("TMR", "Active", "Tea")
        )
    }

    @Test
    fun demoWidgets_coverExpandedGeminiWidgetSet() {
        val types = DemoWidgets.all.mapNotNull { it.second?.type }.toSet()
        assertTrue(GeminiWidgetType.SPORTS in types)
        assertTrue(GeminiWidgetType.WEATHER in types)
        assertTrue(GeminiWidgetType.FLIGHT in types)
        assertTrue(GeminiWidgetType.CALENDAR in types)
        assertTrue(GeminiWidgetType.TIMER in types)
        assertTrue(GeminiWidgetType.STOCK in types)
        assertTrue(GeminiWidgetType.MEDIA in types)
        assertTrue(GeminiWidgetType.NAVIGATION in types)
        assertTrue(GeminiWidgetType.SMART_HOME in types)
        assertTrue(GeminiWidgetType.PHOTO_RECALL in types)
        assertTrue(GeminiWidgetType.TRANSLATION in types)
    }

    @Test
    fun registeredTools_includesAllGeminiAssistantFunctions() {
        val names = PersonalContextTools.ALL_TOOL_NAMES.toSet()
        val expected = setOf(
            PersonalContextTools.TOOL_CROSS_REFERENCE_SCREEN_PHOTOS,
            PersonalContextTools.TOOL_SEARCH_USER_PHOTOS,
            PersonalContextTools.TOOL_RENDER_RICH_WIDGET,
            PersonalContextTools.TOOL_GET_CALENDAR_EVENTS,
            PersonalContextTools.TOOL_GET_LIVE_WEATHER,
            PersonalContextTools.TOOL_MANAGE_TIMER,
            PersonalContextTools.TOOL_CONTROL_MEDIA,
            PersonalContextTools.TOOL_GET_DEVICE_STATUS,
            PersonalContextTools.TOOL_OPEN_MAPS_OR_LINK,
            PersonalContextTools.TOOL_CALCULATE_OR_CONVERT
        )
        assertEquals(expected, names)
        assertEquals(10, PersonalContextTools.ALL_TOOL_NAMES.size)
        assertEquals("04:22", PersonalContextTools.formatDurationMmSs(262))
        assertEquals("1:01:01", PersonalContextTools.formatDurationMmSs(3661))
        assertEquals(262, GeminiWidgetActionHandler.parseMmSsToSeconds("04:22"))
        assertEquals(3661, GeminiWidgetActionHandler.parseMmSsToSeconds("1:01:01"))
        assertEquals("Partly Sunny", PersonalContextTools.describeWmoWeatherCode(2))
        assertEquals("Thunderstorm", PersonalContextTools.describeWmoWeatherCode(95))
    }

    @Test
    fun mathAndUnitConversion_evaluateAccurately() {
        assertEquals(33.0, PersonalContextTools.evaluateMathExpression("3 + 5 * 6")!!, 0.0001)
        assertEquals(20.0, PersonalContextTools.evaluateMathExpression("(2 + 3) * 4")!!, 0.0001)
        assertEquals(8.0, PersonalContextTools.evaluateMathExpression("2^3")!!, 0.0001)
        assertNull(PersonalContextTools.evaluateMathExpression("10 / 0"))

        assertEquals(212.0, PersonalContextTools.convertUnits(100.0, "C", "F")!!, 0.01)
        assertEquals(0.0, PersonalContextTools.convertUnits(32.0, "fahrenheit", "celsius")!!, 0.01)
        assertEquals(6.21371, PersonalContextTools.convertUnits(10.0, "km", "miles")!!, 0.001)
        assertEquals(100.0, PersonalContextTools.convertUnits(45.3592, "kg", "lbs")!!, 0.05)
    }

    @Test
    fun timerTicker_decrementsAndCompletesAtZero() {
        val running = RichWidgetData(
            leftCode = "TMR",
            leftScore = "00:02",
            centerLabel = "Active",
            centerSubLabel = "Focus",
            rightCode = "SET",
            rightScore = "00:10",
            type = GeminiWidgetType.TIMER,
            durationSeconds = 2,
            isActive = true,
            primaryValue = "00:02"
        )
        val afterOne = GeminiWidgetActionHandler.tickTimerWidgetOneSecond(running)
        assertNotNull(afterOne)
        assertEquals(1, afterOne!!.durationSeconds)
        assertEquals("00:01", afterOne.primaryValue)
        assertTrue(afterOne.isActive)

        val afterTwo = GeminiWidgetActionHandler.tickTimerWidgetOneSecond(afterOne)
        assertNotNull(afterTwo)
        assertEquals(0, afterTwo!!.durationSeconds)
        assertEquals("00:00", afterTwo.primaryValue)
        assertFalse(afterTwo.isActive)
        assertEquals("Done", afterTwo.badge)
    }
}
