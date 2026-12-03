package dev.russell.audiolimit.blocking

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class ForegroundAppTest {
    private val keyboard = "com.google.android.inputmethod.latin"

    @Test
    fun `overlays keep the app underneath in front`() {
        assertThat(ForegroundApp.after("spotify", "com.android.systemui", keyboard)).isEqualTo("spotify")
        assertThat(ForegroundApp.after("spotify", keyboard, keyboard)).isEqualTo("spotify")
    }

    @Test
    fun `any other window takes over`() {
        assertThat(ForegroundApp.after("spotify", "com.google.android.apps.nexuslauncher", keyboard))
            .isEqualTo("com.google.android.apps.nexuslauncher")
        assertThat(ForegroundApp.after(null, "youtube", null)).isEqualTo("youtube")
    }
}
