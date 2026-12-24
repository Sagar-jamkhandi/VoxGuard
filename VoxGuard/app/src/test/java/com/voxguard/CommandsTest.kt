package com.voxguard
import org.junit.Assert.*
import org.junit.Test

class CommandsTest {
  @Test fun variations() = listOf("Hey Vox, open YouTube.", "hey vox launch youtube", "Hey Vox, can you open YouTube?")
    .forEach { assertEquals(Cmd.Open("youtube"), parse(it)) }
  @Test fun wakeRequired() { assertNull(parse("open youtube")) }
  @Test fun lock() = assertEquals(Cmd.Lock, parse("Hey Vox, lock my phone."))
  @Test fun unknownApp() = assertTrue(matchApps("zzz", listOf("YouTube" to 1)).isEmpty())
  @Test fun exactWins() = assertEquals(1, matchApps("you tube", listOf("YouTube" to 1, "YouTube Music" to 2)).size)
}
