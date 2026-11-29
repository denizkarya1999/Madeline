package com.developer27.madeline.inference

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WritingTriggerTest {
    private val phone = AppTrigger("C", "com.example.phone", "com.example.phone.Main", "Phone")
    private val messages = AppTrigger("MES", "com.example.messages", "com.example.messages.Main", "Messages")
    private val chat = AppTrigger("1MG", "com.example.chat", "com.example.chat.Home", "Chat")
    private val triggers = listOf(phone, messages, chat)

    @Test
    fun nothingWrittenSetsOffNothing() {
        assertNull(WritingTrigger.actionFor("", triggers))
        assertNull(WritingTrigger.actionFor("   ", triggers))
    }

    @Test
    fun aWrittenTriggerOpensItsApp() {
        assertEquals(TriggerAction.OpenApp(phone), WritingTrigger.actionFor("C", triggers))
        assertEquals(TriggerAction.OpenApp(messages), WritingTrigger.actionFor("MES", triggers))
        assertEquals(TriggerAction.OpenApp(chat), WritingTrigger.actionFor("1MG", triggers))
    }

    @Test
    fun aTriggerIsTheWholeTextNotAPartOfIt() {
        assertEquals(TriggerAction.Undefined("CC"), WritingTrigger.actionFor("CC", triggers))
        assertEquals(TriggerAction.Undefined("ME"), WritingTrigger.actionFor("ME", triggers))
        assertEquals(TriggerAction.Undefined("MESS"), WritingTrigger.actionFor("MESS", triggers))
    }

    @Test
    fun stringsWrittenSeveralAtOnceAreOneText() {
        // AirWriting.append sets strings written in one go apart with a space.
        assertEquals(TriggerAction.OpenApp(messages), WritingTrigger.actionFor(AirWriting.append("ME", "S"), triggers))
        assertEquals(TriggerAction.CallNumber("123456"), WritingTrigger.actionFor(AirWriting.append("123", "456"), triggers))
    }

    @Test
    fun aStrokeDownIsBothIAnd1AndACircleBothOAnd0() {
        // The handwriting model reads a stroke down as 1 at the start of a text and as I after letters.
        assertEquals(TriggerAction.OpenApp(chat), WritingTrigger.actionFor("IMG", triggers))
        val io = AppTrigger("IO", "com.example.io", "com.example.io.Main", "In and out")
        assertEquals(TriggerAction.OpenApp(io), WritingTrigger.actionFor("10", listOf(io)))
        assertEquals(TriggerAction.OpenApp(io), WritingTrigger.actionFor("I0", listOf(io)))
        assertEquals(TriggerAction.OpenApp(io), WritingTrigger.actionFor("1O", listOf(io)))
    }

    @Test
    fun aNumberThatIsNoTriggerCanBeCalled() {
        assertEquals(TriggerAction.CallNumber("123"), WritingTrigger.actionFor("123", triggers))
        assertEquals(TriggerAction.CallNumber("0"), WritingTrigger.actionFor("0", triggers))
        assertEquals(TriggerAction.CallNumber("911"), WritingTrigger.actionFor("911", emptyList()))
    }

    @Test
    fun aNumberThatIsATriggerOpensItsApp() {
        val seven = AppTrigger("7", "com.example.radio", "com.example.radio.Main", "Radio")
        assertEquals(TriggerAction.OpenApp(seven), WritingTrigger.actionFor("7", triggers + seven))
        assertEquals(TriggerAction.CallNumber("77"), WritingTrigger.actionFor("77", triggers + seven))
    }

    @Test
    fun aTextWithoutATriggerSetsOffNothingAndCanBeGivenOne() {
        assertEquals(TriggerAction.Undefined("CALL"), WritingTrigger.actionFor("CALL", triggers))
        assertEquals(TriggerAction.Undefined("A1"), WritingTrigger.actionFor("A1", triggers))
        assertEquals(TriggerAction.Undefined("C"), WritingTrigger.actionFor("C", emptyList()))
    }

    @Test
    fun aTriggerIsKeptInCapitalsWithItsLettersAndDigitsOnly() {
        assertEquals("MES", WritingTrigger.textOf("Mes"))
        assertEquals("1MG", WritingTrigger.textOf(" 1mg "))
        assertEquals("AB12", WritingTrigger.textOf("a-b 1.2!"))
        assertEquals("", WritingTrigger.textOf(" -?"))
        // A small i is the capital I in every language of the phone.
        assertEquals("MI", WritingTrigger.textOf("mi"))
        assertEquals(WritingTrigger.MAX_LENGTH, WritingTrigger.textOf("ABCDEFGHIJKLMNOPQRSTUVWXYZ").length)
    }

    @Test
    fun aLongerTextThanATriggerCanBeIsNotTakenForOne() {
        val longest = AppTrigger("ABCDEFGHIJKL", "com.example.long", "com.example.long.Main", "Long")
        assertEquals(TriggerAction.OpenApp(longest), WritingTrigger.actionFor("ABCDEFGHIJKL", listOf(longest)))
        assertEquals(
            TriggerAction.Undefined("ABCDEFGHIJKLM"),
            WritingTrigger.actionFor("ABCDEFGHIJKLM", listOf(longest))
        )
    }

    @Test
    fun aNewTriggerIsAddedAtTheEnd() {
        val maps = AppTrigger("MAP", "com.example.maps", "com.example.maps.Main", "Maps")
        assertEquals(listOf(phone, messages, chat, maps), WritingTrigger.with(triggers, maps))
    }

    @Test
    fun aTriggerTakesThePlaceOfOneWrittenTheSameWay() {
        val otherMessages = AppTrigger("MES", "com.example.sms", "com.example.sms.Main", "SMS")
        assertEquals(listOf(phone, otherMessages, chat), WritingTrigger.with(triggers, otherMessages))
        // IMG is drawn as 1MG is.
        val pictures = AppTrigger("IMG", "com.example.pictures", "com.example.pictures.Main", "Pictures")
        assertEquals(listOf(phone, messages, pictures), WritingTrigger.with(triggers, pictures))
    }

    @Test
    fun aTriggerCanBeRemoved() {
        assertEquals(listOf(phone, chat), WritingTrigger.without(triggers, "MES"))
        assertEquals(triggers, WritingTrigger.without(triggers, "XYZ"))
        assertTrue(WritingTrigger.without(listOf(phone), "c").isEmpty())
    }

    @Test
    fun storedTriggersAreReadBackAsTheyWere() {
        assertEquals(triggers, WritingTrigger.decode(WritingTrigger.encode(triggers)))
        assertEquals(emptyList<AppTrigger>(), WritingTrigger.decode(WritingTrigger.encode(emptyList())))
        assertEquals(emptyList<AppTrigger>(), WritingTrigger.decode(null))
    }

    @Test
    fun anAppNameWithATabOrALineBreakIsStoredOnOneLine() {
        val odd = AppTrigger("X", "com.example.odd", "com.example.odd.Main", "Two\twords\nhere")
        assertEquals(
            listOf(odd.copy(appName = "Two words here")),
            WritingTrigger.decode(WritingTrigger.encode(listOf(odd)))
        )
    }

    @Test
    fun whatIsNotATriggerIsLeftOutWhenReadingBack() {
        val stored = listOf(
            "C\tcom.example.phone\tcom.example.phone.Main\tPhone",
            "half a line",
            "\tcom.example.none\tcom.example.none.Main\tNo text",
            "MES\t\tcom.example.messages.Main\tNo package",
            // Written the same way as the first one: the first one stays.
            "c\tcom.example.other\tcom.example.other.Main\tOther",
            "mes\tcom.example.messages\tcom.example.messages.Main\tMessages"
        ).joinToString("\n")
        assertEquals(listOf(phone, messages), WritingTrigger.decode(stored))
    }
}
