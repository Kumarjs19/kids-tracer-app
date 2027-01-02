package com.example.kidstracer.features.mathteacher

import com.example.kidstracer.features.mathteacher.data.KeyValueStore
import com.example.kidstracer.features.mathteacher.data.ParentPin
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ParentControlsEdgeCasesTest {
    private class Store : KeyValueStore {
        private val values = mutableMapOf<String, Any>()
        override fun getString(key: String) = values[key] as String?
        override fun putString(key: String, value: String) { values[key] = value }
        override fun getInt(key: String, default: Int) = values[key] as? Int ?: default
        override fun putInt(key: String, value: Int) { values[key] = value }
        override fun getLong(key: String, default: Long) = values[key] as? Long ?: default
        override fun putLong(key: String, value: Long) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }

    @Test fun fourDigitPinsAllowTheZeroAndNineBoundaries() {
        val pin = ParentPin(Store(), { 0L })

        assertTrue(pin.set("0000"))
        assertTrue(pin.verify("0000"))
        assertTrue(pin.set("9999"))
        assertTrue(pin.verify("9999"))
        assertFalse(pin.verify("0000"))
    }
}
