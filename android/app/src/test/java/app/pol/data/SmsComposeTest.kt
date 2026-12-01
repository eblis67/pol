package app.pol.data

import org.junit.Assert.assertEquals
import org.junit.Test

class SmsComposeTest {

    @Test fun plainNumberPassesThrough() {
        assertEquals("09123456789", normalizeRecipient("09123456789"))
        assertEquals("+989123456789", normalizeRecipient("+989123456789"))
    }

    @Test fun separatorsAreStripped() {
        assertEquals("09123456789", normalizeRecipient("0912 345 67 89"))
        assertEquals("+989123456789", normalizeRecipient("+98 (912) 345-67.89"))
    }

    @Test fun persianAndArabicDigitsBecomeLatin() {
        assertEquals("09123456789", normalizeRecipient("۰۹۱۲۳۴۵۶۷۸۹"))
        assertEquals("+989123456789", normalizeRecipient("+۹۸ ۹۱۲ ۳۴۵ ۶۷۸۹"))
        assertEquals("09123456789", normalizeRecipient("٠٩١٢٣٤٥٦٧٨٩"))
    }

    @Test fun lettersAndEmptiesAreRefused() {
        assertEquals("", normalizeRecipient(""))
        assertEquals("", normalizeRecipient("   "))
        assertEquals("", normalizeRecipient("mom"))
        assertEquals("", normalizeRecipient("+"))
        assertEquals("", normalizeRecipient("---"))
    }

    @Test fun strayPlusInsideIsDropped() {
        assertEquals("0912", normalizeRecipient("09+12"))
    }

    private val choices = listOf(
        ContactChoice("Ali Rezaei", "+989121112233"),
        ContactChoice("Sara Ahmadi", "09354445566"),
        ContactChoice("Ali Rezaei", "02122334455"),
        ContactChoice("Bank", "10000123"),
    )

    @Test fun blankQueryKeepsAllInOrder() {
        assertEquals(choices, filterChoices(choices, ""))
        assertEquals(choices, filterChoices(choices, "  "))
    }

    @Test fun nameMatchIsCaseInsensitiveSubstring() {
        assertEquals(listOf(choices[0], choices[2]), filterChoices(choices, "ali"))
        assertEquals(listOf(choices[1]), filterChoices(choices, "AHMADI"))
    }

    @Test fun numberMatchUsesNumberKey() {
        // A national-format query finds the +98 contact, and the full form finds it too.
        assertEquals(listOf(choices[0]), filterChoices(choices, "09121112233"))
        assertEquals(listOf(choices[0]), filterChoices(choices, "+98 912 111 2233"))
        assertEquals(listOf(choices[3]), filterChoices(choices, "10000123"))
    }

    @Test fun noMatchGivesEmpty() {
        assertEquals(emptyList<ContactChoice>(), filterChoices(choices, "zzz"))
    }
}
