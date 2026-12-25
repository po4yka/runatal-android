package com.po4yka.runatal.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class RunicScriptTest {
    @Test
    fun `stored keys recognize reference and history formats without inventing a script`() {
        RunicScript.entries.forEach { script ->
            assertThat(RunicScript.fromKey(script.name)).isEqualTo(script)
            assertThat(RunicScript.fromKey(script.name.lowercase())).isEqualTo(script)
        }
        assertThat(RunicScript.fromKey("custom")).isNull()
    }
}
