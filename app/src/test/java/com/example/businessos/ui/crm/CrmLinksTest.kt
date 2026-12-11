package com.example.businessos.ui.crm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CrmLinksTest {
    @Test
    fun whatsappLinkUsesTheKenyanNumberAndEncodesTheMessage() {
        assertEquals("https://wa.me/254712345678?text=Hello%20Jane%2C%20thanks", CrmLinks.whatsappUrl("0712 345 678", "Hello Jane, thanks"))
        assertEquals("https://wa.me/254712345678", CrmLinks.whatsappUrl("+254712345678", ""))
        assertNull(CrmLinks.whatsappUrl("12345", "hi"))
    }

    @Test
    fun socialLinksAcceptNamesOrFullLinks() {
        assertEquals("https://m.me/jane.doe", CrmLinks.messengerUrl("@jane.doe"))
        assertEquals("https://facebook.com/jane", CrmLinks.messengerUrl("https://facebook.com/jane"))
        assertEquals("https://ig.me/m/janeshoes", CrmLinks.instagramUrl(" @janeshoes "))
        assertEquals("https://www.tiktok.com/@janeshoes", CrmLinks.tiktokUrl("janeshoes"))
        assertNull(CrmLinks.instagramUrl(""))
    }

    @Test
    fun templatesFillInTheCustomerAndShop() {
        val text = CrmLinks.fill("Hello {name}, {business}: KSh {balance}", "Jane Wanjiku", "1,500.00", "Kariakor Leather")
        assertEquals("Hello Jane, Kariakor Leather: KSh 1,500.00", text)
        assertEquals("Hi our shop", CrmLinks.fill("Hi {business}", "A", "0", ""))
    }
}
