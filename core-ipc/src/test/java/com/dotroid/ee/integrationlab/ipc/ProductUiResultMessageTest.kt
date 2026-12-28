package com.dotroid.ee.integrationlab.ipc

import org.junit.Assert.assertEquals
import org.junit.Test

class ProductUiResultMessageTest {
    @Test
    fun settingsSaveIsReportedAsASuccessfulUpdate() {
        assertEquals(
            "Settings saved successfully",
            productUiResultMessage("SETTINGS", "COMPLETED", "ui:SETTINGS:app", "NOT_SUBMITTED", "settings_saved"),
        )
    }

    @Test
    fun closingSettingsWithoutASaveKeepsTheActionResult() {
        assertEquals(
            "SETTINGS action result=COMPLETED requestId=ui:SETTINGS:app certainty=NOT_SUBMITTED",
            productUiResultMessage("SETTINGS", "COMPLETED", "ui:SETTINGS:app", "NOT_SUBMITTED", "settings_closed"),
        )
    }
}
