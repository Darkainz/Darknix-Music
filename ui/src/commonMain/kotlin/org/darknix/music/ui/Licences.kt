package org.darknix.music.ui

/** Les textes livrés (composeResources/files/licences). Sans [file], le texte n'est pas inclus. */
internal enum class Licence(
    val label: String,
    val file: String?,
) {
    GPL_3("GPL-3.0", "files/licences/gpl-3.0.txt"),
    APACHE_2("Apache-2.0", "files/licences/apache-2.0.txt"),
    MIT("MIT", "files/licences/mit.txt"),

    // Les notices MIT et BSD portent le nom de leur auteur : chaque projet a son propre texte.
    MIT_NAYUKI("MIT", "files/licences/mit-nayuki.txt"),
    MIT_HARFBUZZ("MIT", "files/licences/mit-harfbuzz.txt"),
    MIT_EXPAT("MIT", "files/licences/mit-expat.txt"),
    MIT_LIBFFI("MIT", "files/licences/mit-libffi.txt"),

    MIT_D3D12MA("MIT", "files/licences/mit-d3d12ma.txt"),
    BSD_2_ZENTUS("BSD-2-Clause", "files/licences/bsd-2-zentus.txt"),
    BSD_3_SKIA("BSD-3-Clause", "files/licences/bsd-3-skia.txt"),
    BSD_3_WEBP("BSD-3-Clause", "files/licences/bsd-3-libwebp.txt"),
    LIBPNG("libpng-2.0", "files/licences/libpng.txt"),
    ZLIB("Zlib", "files/licences/zlib.txt"),
    LIBJPEG_TURBO("IJG, BSD-3-Clause, Zlib", "files/licences/libjpeg-turbo.txt"),
    GPL_2_CLASSPATH("GPL-2.0 with Classpath Exception", "files/licences/gpl-2.0-classpath.txt"),
    MPL_2("MPL-2.0", "files/licences/mpl-2.0.txt"),
    UNICODE_3("Unicode-3.0", "files/licences/unicode-3.0.txt"),
}

/** Un composant livré avec les applications ; [platform] quand il n'est que dans l'une. */
internal class Component(
    val name: String,
    val licence: Licence,
    val platform: String? = null,
)

/**
 * D'après les dépendances d'exécution résolues par Gradle (`releaseRuntimeClasspath` d'app-android,
 * `runtimeClasspath` d'app-windows), indirectes comprises, plus le code contenu dans les bibliothèques natives
 * et le JDK livré avec Windows. À revoir quand elles changent.
 */
internal val components =
    listOf(
        Component("Darknix Music", Licence.GPL_3),
        Component("innertubex (MetrolistGroup)", Licence.GPL_3),
        Component("QuackJS (MetrolistGroup)", Licence.GPL_3),
        Component("vlcj, vlcj-natives (Caprica Software)", Licence.GPL_3, "Windows"),
        Component("AndroidX / Jetpack, Media3", Licence.APACHE_2),
        Component("Compose Multiplatform (JetBrains)", Licence.APACHE_2),
        Component("Kotlin, JetBrains annotations", Licence.APACHE_2),
        Component("kotlinx: coroutines, serialization, io, datetime, atomicfu", Licence.APACHE_2),
        Component("Ktor", Licence.APACHE_2),
        Component("OkHttp, Okio", Licence.APACHE_2),
        Component("SQLDelight", Licence.APACHE_2),
        Component("kaml, snakeyaml-engine-kmp", Licence.APACHE_2),
        Component("urlencoder", Licence.APACHE_2),
        Component("JSpecify", Licence.APACHE_2),
        Component("Guava, failureaccess, listenablefuture", Licence.APACHE_2, "Android"),
        Component("Skiko", Licence.APACHE_2, "Windows"),
        Component("JetBrains Runtime API", Licence.APACHE_2, "Windows"),
        // Double licence LGPL-2.1+ ou Apache-2.0 : la seconde est retenue.
        Component("Java Native Access (JNA)", Licence.APACHE_2, "Windows"),
        // La bibliothèque SQLite qu'il contient est dans le domaine public.
        Component("sqlite-jdbc, SQLite", Licence.APACHE_2, "Windows"),
        Component("sqlite-jdbc: Zentus code", Licence.BSD_2_ZENTUS, "Windows"),
        Component("SLF4J", Licence.MIT),
        Component("QR Code generator (Project Nayuki)", Licence.MIT_NAYUKI, "Android"),
        Component("Public Suffix List (OkHttp, Guava)", Licence.MPL_2),
        // Ce que contiennent skiko-windows-x64.dll (Skiko) et jnidispatch.dll (JNA).
        Component("Skia (Skiko)", Licence.BSD_3_SKIA, "Windows"),
        Component("ICU (Skiko)", Licence.UNICODE_3, "Windows"),
        Component("libpng (Skiko)", Licence.LIBPNG, "Windows"),
        Component("zlib (Skiko)", Licence.ZLIB, "Windows"),
        Component(
            "libjpeg-turbo, based in part on the work of the Independent JPEG Group",
            Licence.LIBJPEG_TURBO,
            "Windows",
        ),
        Component("HarfBuzz (Skiko)", Licence.MIT_HARFBUZZ, "Windows"),
        Component("Expat (Skiko)", Licence.MIT_EXPAT, "Windows"),
        Component("libwebp (Skiko)", Licence.BSD_3_WEBP, "Windows"),
        Component("Wuffs (Skiko)", Licence.APACHE_2, "Windows"),
        // Double licence Apache-2.0 ou MIT : la première est retenue.
        Component("SPIRV-Cross (Skiko)", Licence.APACHE_2, "Windows"),
        Component("D3D12 Memory Allocator, AMD (Skiko)", Licence.MIT_D3D12MA, "Windows"),
        Component("libffi (JNA)", Licence.MIT_LIBFFI, "Windows"),
        Component("OpenJDK 17 (Eclipse Temurin)", Licence.GPL_2_CLASSPATH, "Windows"),
    )

private const val BLOCK_LINES = 8

/** À partir de cette longueur, une ligne a été coupée à la main : la suivante la prolonge. */
private const val WRAPPED_FROM = 60

/**
 * Le texte en blocs d'au plus huit lignes, chacun pouvant prendre le focus : c'est ainsi qu'il défile à la
 * télécommande. Les lignes coupées à la main sont recollées pour les écrans étroits ; aucun mot ne change.
 */
internal fun licenceBlocks(text: String): List<String> =
    text
        .replace("\r\n", "\n")
        .split(Regex("\n\\s*\n"))
        .filter { it.isNotBlank() }
        .flatMap { paragraph ->
            val lines = paragraph.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val joined = StringBuilder()
            lines.forEachIndexed { index, line ->
                if (index > 0) joined.append(if (lines[index - 1].length >= WRAPPED_FROM) ' ' else '\n')
                joined.append(line)
            }
            joined.lines().chunked(BLOCK_LINES).map { it.joinToString("\n") }
        }
