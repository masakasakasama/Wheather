package com.example.weather.widget

import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** One UI lists these on the lock screen only with these exact values, which no compiler checks. */
class LockWidgetResourcesTest {
    private fun xml(path: String): Element =
        DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/$path")).documentElement

    private fun Element.children(tag: String): List<Element> =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    private fun Element.attributeNames(): Set<String> =
        (0 until attributes.length).map { attributes.item(it).nodeName }.filterNot { it.startsWith("xmlns") }.toSet()

    @Test fun providersAreDeclaredAsInTheAlarmApp() {
        for ((name, size, width) in listOf(Triple("tiny", "tiny", "40dp"), Triple("wide", "small", "110dp"))) {
            val info = xml("res/xml/lock_widget_${name}_info.xml")
            assertEquals("0x2000", info.getAttribute("android:widgetCategory"))
            assertEquals(width, info.getAttribute("android:minWidth"))
            assertEquals("40dp", info.getAttribute("android:minHeight"))
            assertEquals("none", info.getAttribute("android:resizeMode"))
            assertEquals("1800000", info.getAttribute("android:updatePeriodMillis"))
            assertEquals("", info.getAttribute("android:configure"))
            val samsung = xml("res/xml/lock_widget_${name}_samsung.xml")
            assertEquals("samsung-appwidget-info", samsung.tagName)
            assertEquals(
                setOf(
                    "android:initialLayout", "android:previewLayout",
                    "app:targetHost", "app:widgetSize", "app:widgetStyle",
                ),
                samsung.attributeNames(),
            )
            for (file in listOf(info, samsung)) {
                assertEquals("lockAndAod", file.getAttribute("app:targetHost"))
                assertEquals(size, file.getAttribute("app:widgetSize"))
                assertEquals("monotone", file.getAttribute("app:widgetStyle"))
            }
        }
        val flags = xml("res/values/samsung_widget_attrs.xml").children("flag")
            .associate { it.getAttribute("name") to it.getAttribute("value") }
        assertEquals("2", flags["lockAndAod"])
        assertEquals("2", flags["monotone"])
        assertEquals("1", flags["tiny"])
        assertEquals("2", flags["small"])
    }

    @Test fun manifestNamesBothReceiversWithTheSamsungMetaData() {
        val receivers = xml("AndroidManifest.xml").children("receiver").associateBy { it.getAttribute("android:name") }
        for ((name, file) in listOf("LockWidgetTinyReceiver" to "tiny", "LockWidgetWideReceiver" to "wide")) {
            val receiver = assertNotNull(receivers[".widget.$name"])
            assertEquals("true", receiver.getAttribute("android:exported"))
            val metaData = receiver.children("meta-data")
                .associate { it.getAttribute("android:name") to it.getAttribute("android:resource") }
            assertEquals("@xml/lock_widget_${file}_info", metaData["android.appwidget.provider"])
            assertEquals("@xml/lock_widget_${file}_samsung", metaData["samsung.appwidget.monotone.info"])
            Class.forName("com.example.weather.widget.$name", false, javaClass.classLoader)
        }
    }
}
