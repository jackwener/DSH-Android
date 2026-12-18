package io.github.jackwener.dsh.feature.conversation

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The sidebar sliding out (menu button or edge swipe) takes the keyboard down. The single place that sees both
 * is the drawer's own state in HomeScreen, so the guard is on that state, not on each way of opening it.
 */
class HomeDrawerKeyboardTest {
    @Test fun `opening the drawer hides the keyboard and drops focus`() {
        val src = File("src/main/java/io/github/jackwener/dsh/feature/conversation/HomeScreen.kt").also {
            assertTrue("run from the app module: ${it.absolutePath}", it.isFile)
        }.readText()
        val effect = Regex("""snapshotFlow\s*\{\s*drawer\.targetValue\s*}\.collect\s*\{[^\n]*DrawerValue\.Open[^\n]*keyboard\?\.hide\(\)[^\n]*clearFocus\(\)""")
        assertTrue("HomeScreen must hide the keyboard whenever the drawer's target is Open", effect.containsMatchIn(src))
    }
}
