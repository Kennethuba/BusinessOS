package com.example.businessos.util

import org.junit.Assert.assertEquals
import org.junit.Test

class ListScannerTest {
    @Test
    fun newItemNamesKeepSizesAndDropQuantitiesAndPrices() {
        assertEquals("Kiwi black 100ml", ListScanner.nameFrom("2 Kiwi black 100 ml @ 80"))
        assertEquals("Gum 5litre", ListScanner.nameFrom("Gum 5 litre 3 pcs = 450/-"))
        assertEquals("Sole rubber", ListScanner.nameFrom("12 Sole rubber 1,200"))
    }
}
