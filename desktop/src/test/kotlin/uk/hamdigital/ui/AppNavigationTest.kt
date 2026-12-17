// SPDX-License-Identifier: GPL-3.0-only
package uk.hamdigital.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import uk.hamdigital.Screen
import uk.hamdigital.core.Mode

class AppNavigationTest {
    @Test
    fun satelliteDoesNotAlsoSelectFunctionModes() {
        assertFalse(isAdvancedNavSelected(Screen.Satellite))
        assertFalse(isAdvancedNavSelected(Screen.AudioChat))
        assertFalse(isAdvancedNavSelected(Screen.Control))
        assertTrue(isAdvancedNavSelected(Screen.Functions))
        assertTrue(isAdvancedNavSelected(Screen.ModePage(Mode.FT8)))
        assertTrue(isAdvancedNavSelected(Screen.ModePage(Mode.APRS)))
    }
}
