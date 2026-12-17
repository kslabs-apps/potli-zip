package com.ks.zipextractor.desktop

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

class ShortLocationTest {
    // issue: ZE-007
    @Test
    fun aFolderInsideTheHomeFolderIsShownFromTheTilde() {
        val home = File(System.getProperty("user.home")).absoluteFile
        val inside = File(home, "Temp" + File.separator + "a.zip")
        assertEquals("~" + File.separator + "Temp", shortLocation(inside))
        assertEquals("~", shortLocation(File(home, "a.zip")))
        val neighbour = File(home.parentFile, home.name + "x")
        assertEquals(neighbour.path, shortLocation(File(neighbour, "a.zip")))
    }
}
