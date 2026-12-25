package com.po4yka.runatal.architecture

import java.nio.file.Path
import org.junit.Test

class LayerArchitectureTest {
    private val sources = resolveProductionSourcesRoot().resolve("com/po4yka/runatal")

    @Test
    fun `domain is independent and UI accesses storage through contracts`() {
        val violations = listOf(
            forbiddenImports("domain", "android.", "androidx.", "com.po4yka.runatal.data.", "com.po4yka.runatal.ui."),
            forbiddenImports("ui", "com.po4yka.runatal.data.", "androidx.datastore.", "androidx.room3."),
            forbiddenImports("data", "com.po4yka.runatal.ui.")
        ).flatten()
        assertNoArchitectureViolations(violations)
    }

    @Test
    fun `baseline profile targets compiled app methods`() {
        val profile = resolveProductionSourcesRoot().resolveSibling("baseline-prof.txt").toFile()
        val rules = profile.readLines().filter { it.isNotBlank() && !it.startsWith("#") }
        check(rules.isNotEmpty())
        val violations = rules.filterNot { rule ->
            val owner = rule.substringAfter('L').substringBefore(';').replace('/', '.')
            val method = rule.substringAfter("->").substringBefore('(')
            val type = Class.forName(owner, false, javaClass.classLoader)
            if (method == "<init>") type.declaredConstructors.isNotEmpty()
            else type.declaredMethods.any {
                if (method.endsWith('*')) it.name.startsWith(method.dropLast(1)) else it.name == method
            }
        }
        assertNoArchitectureViolations(violations)
    }

    private fun forbiddenImports(layer: String, vararg prefixes: String): List<String> {
        val root: Path = sources.resolve(layer)
        val files = root.toFile().walkTopDown().filter { it.extension == "kt" }.toList()
        check(files.isNotEmpty())
        return files.flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                if (prefixes.any { line.trim().startsWith("import $it") }) {
                    "${file.path}:${index + 1}: $line"
                } else null
            }
        }
    }
}
