package com.music.openchord.desktop.os

import java.awt.FileDialog
import java.awt.Frame
import java.awt.GraphicsEnvironment
import java.io.FilenameFilter
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit
import javax.swing.JFileChooser
import javax.swing.SwingUtilities
import javax.swing.UIManager
import javax.swing.filechooser.FileNameExtensionFilter

/**
 * Native desktop directory and file picker with XDG (`zenity`/`kdialog`) support on Linux,
 * AWT/Swing dialogs on Windows/macOS, and safe `null` returns in headless environments.
 */
object DesktopFilePicker {

    /**
     * Prompts the user to choose a directory, returning `null` if cancelled or headless.
     */
    fun pickDirectory(
        title: String = "Select Folder",
        initialDir: Path? = null,
        isHeadless: () -> Boolean = { GraphicsEnvironment.isHeadless() },
        osName: String = System.getProperty("os.name").orEmpty(),
    ): Path? {
        if (isHeadless()) return null
        if (isLinux(osName)) {
            when (
                val linux = pickWithLinuxTool(
                    zenityArgs = buildZenityDirectoryArgs(title, initialDir),
                    kdialogArgs = buildKdialogDirectoryArgs(title, initialDir),
                )
            ) {
                is DialogOutcome.Selected -> return linux.path
                DialogOutcome.Cancelled -> return null
                DialogOutcome.Unavailable -> Unit
            }
        }
        return runOnEdt {
            installSystemLookAndFeel()
            val chooser = JFileChooser(initialDir?.toFile()).apply {
                dialogTitle = title
                fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
                isAcceptAllFileFilterUsed = false
            }
            if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
                chooser.selectedFile?.toPath()
            } else {
                null
            }
        }
    }

    /**
     * Prompts the user to pick an existing file to open, returning `null` if cancelled or headless.
     */
    fun pickOpenFile(
        title: String = "Open File",
        initialDir: Path? = null,
        extensions: List<String> = emptyList(),
        isHeadless: () -> Boolean = { GraphicsEnvironment.isHeadless() },
        osName: String = System.getProperty("os.name").orEmpty(),
    ): Path? = pickFile(
        title = title,
        defaultName = null,
        initialDir = initialDir,
        extensions = extensions,
        save = false,
        isHeadless = isHeadless,
        osName = osName,
    )

    /**
     * Prompts the user to choose a destination file path to save, returning `null` if cancelled or headless.
     */
    fun pickSaveFile(
        title: String = "Save File",
        defaultName: String = "",
        initialDir: Path? = null,
        extensions: List<String> = emptyList(),
        isHeadless: () -> Boolean = { GraphicsEnvironment.isHeadless() },
        osName: String = System.getProperty("os.name").orEmpty(),
    ): Path? = pickFile(
        title = title,
        defaultName = defaultName,
        initialDir = initialDir,
        extensions = extensions,
        save = true,
        isHeadless = isHeadless,
        osName = osName,
    )

    private fun pickFile(
        title: String,
        defaultName: String?,
        initialDir: Path?,
        extensions: List<String>,
        save: Boolean,
        isHeadless: () -> Boolean,
        osName: String,
    ): Path? {
        if (isHeadless()) return null
        val normalizedExts = normalizeExtensions(extensions)
        val nativeOutcome = if (isLinux(osName)) {
            pickWithLinuxTool(
                zenityArgs = if (save) {
                    buildZenitySaveArgs(title, defaultName.orEmpty(), initialDir, normalizedExts)
                } else {
                    buildZenityOpenArgs(title, initialDir, normalizedExts)
                },
                kdialogArgs = if (save) {
                    buildKdialogSaveArgs(title, defaultName.orEmpty(), initialDir, normalizedExts)
                } else {
                    buildKdialogOpenArgs(title, initialDir, normalizedExts)
                },
            )
        } else {
            pickWithAwtFileDialog(
                title = title,
                mode = if (save) FileDialog.SAVE else FileDialog.LOAD,
                initialDir = initialDir,
                defaultName = defaultName,
                extensions = normalizedExts,
            )
        }
        return when (nativeOutcome) {
            is DialogOutcome.Selected -> nativeOutcome.path
            DialogOutcome.Cancelled -> null
            DialogOutcome.Unavailable -> pickWithSwingFileChooser(
                title = title,
                initialDir = initialDir,
                defaultName = defaultName,
                extensions = normalizedExts,
                save = save,
            )
        }
    }

    private fun pickWithAwtFileDialog(
        title: String,
        mode: Int,
        initialDir: Path?,
        defaultName: String?,
        extensions: List<String>,
    ): DialogOutcome = runOnEdt {
        var dialog: FileDialog? = null
        try {
            dialog = FileDialog(null as Frame?, title, mode).apply {
                initialDir?.let { directory = it.toAbsolutePath().toString() }
                if (!defaultName.isNullOrBlank()) {
                    file = defaultName
                }
                if (extensions.isNotEmpty()) {
                    filenameFilter = FilenameFilter { _, name ->
                        extensions.any { ext -> name.endsWith(".$ext", ignoreCase = true) }
                    }
                }
                isVisible = true
            }
            val selectedFile = dialog.file ?: return@runOnEdt DialogOutcome.Cancelled
            val selectedDir = dialog.directory
            val path = if (selectedDir != null) Path.of(selectedDir, selectedFile) else Path.of(selectedFile)
            DialogOutcome.Selected(path)
        } catch (_: Throwable) {
            DialogOutcome.Unavailable
        } finally {
            dialog?.dispose()
        }
    } ?: DialogOutcome.Unavailable

    private fun pickWithSwingFileChooser(
        title: String,
        initialDir: Path?,
        defaultName: String?,
        extensions: List<String>,
        save: Boolean,
    ): Path? = runOnEdt {
        installSystemLookAndFeel()
        val chooser = JFileChooser(initialDir?.toFile()).apply {
            dialogTitle = title
            if (extensions.isNotEmpty()) {
                val label = extensions.joinToString(", ") { "*.$it" }
                fileFilter = FileNameExtensionFilter(label, *extensions.toTypedArray())
            }
            if (save && !defaultName.isNullOrBlank()) {
                val baseDir = initialDir?.toFile() ?: currentDirectory
                selectedFile = baseDir.resolve(defaultName)
            }
        }
        val status = if (save) chooser.showSaveDialog(null) else chooser.showOpenDialog(null)
        if (status == JFileChooser.APPROVE_OPTION) chooser.selectedFile?.toPath() else null
    }

    private fun pickWithLinuxTool(
        zenityArgs: List<String>,
        kdialogArgs: List<String>,
    ): DialogOutcome {
        val zenityOutcome = runLinuxDialog(zenityArgs)
        if (zenityOutcome !== DialogOutcome.Unavailable) {
            return zenityOutcome
        }
        return runLinuxDialog(kdialogArgs)
    }

    private fun runLinuxDialog(command: List<String>): DialogOutcome {
        return try {
            val process = ProcessBuilder(command)
                .redirectErrorStream(false)
                .start()
            val finished = process.waitFor(10, TimeUnit.MINUTES)
            if (!finished) {
                process.destroyForcibly()
                return DialogOutcome.Cancelled
            }
            val output = process.inputStream.bufferedReader().readText().trim()
            if (process.exitValue() == 0 && output.isNotEmpty()) {
                DialogOutcome.Selected(Path.of(output.lineSequence().first()))
            } else {
                DialogOutcome.Cancelled
            }
        } catch (_: Throwable) {
            DialogOutcome.Unavailable
        }
    }

    private fun <T> runOnEdt(block: () -> T): T? {
        if (SwingUtilities.isEventDispatchThread()) {
            return runCatching(block).getOrNull()
        }
        var result: T? = null
        return try {
            SwingUtilities.invokeAndWait {
                result = block()
            }
            result
        } catch (_: Throwable) {
            null
        }
    }

    private fun installSystemLookAndFeel() {
        runCatching {
            UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName())
        }
    }

    private fun isLinux(osName: String): Boolean = osName.contains("linux", ignoreCase = true)

    private fun normalizeExtensions(extensions: List<String>): List<String> =
        extensions.map { it.trim().removePrefix("*.").removePrefix(".") }
            .filter { it.isNotEmpty() }

    private fun buildZenityDirectoryArgs(title: String, initialDir: Path?): List<String> = buildList {
        addAll(listOf("zenity", "--file-selection", "--directory", "--title=$title"))
        initialDir?.takeIf { Files.exists(it) }?.let {
            add("--filename=${it.toAbsolutePath()}/")
        }
    }

    private fun buildZenityOpenArgs(
        title: String,
        initialDir: Path?,
        extensions: List<String>,
    ): List<String> = buildList {
        addAll(listOf("zenity", "--file-selection", "--title=$title"))
        initialDir?.takeIf { Files.exists(it) }?.let {
            add("--filename=${it.toAbsolutePath()}/")
        }
        if (extensions.isNotEmpty()) {
            val filter = extensions.joinToString(" ") { "*.$it" }
            add("--file-filter=$filter")
        }
    }

    private fun buildZenitySaveArgs(
        title: String,
        defaultName: String,
        initialDir: Path?,
        extensions: List<String>,
    ): List<String> = buildList {
        addAll(listOf("zenity", "--file-selection", "--save", "--confirm-overwrite", "--title=$title"))
        val suggested = when {
            initialDir != null && defaultName.isNotBlank() -> initialDir.resolve(defaultName).toAbsolutePath().toString()
            initialDir != null -> "${initialDir.toAbsolutePath()}/"
            defaultName.isNotBlank() -> defaultName
            else -> null
        }
        suggested?.let { add("--filename=$it") }
        if (extensions.isNotEmpty()) {
            val filter = extensions.joinToString(" ") { "*.$it" }
            add("--file-filter=$filter")
        }
    }

    private fun buildKdialogDirectoryArgs(title: String, initialDir: Path?): List<String> =
        listOf(
            "kdialog",
            "--getexistingdirectory",
            initialDir?.toAbsolutePath()?.toString() ?: ".",
            "--title",
            title,
        )

    private fun buildKdialogOpenArgs(
        title: String,
        initialDir: Path?,
        extensions: List<String>,
    ): List<String> = buildList {
        add("kdialog")
        add("--getopenfilename")
        add(initialDir?.toAbsolutePath()?.toString() ?: ".")
        if (extensions.isNotEmpty()) {
            add(extensions.joinToString(" ") { "*.$it" })
        }
        add("--title")
        add(title)
    }

    private fun buildKdialogSaveArgs(
        title: String,
        defaultName: String,
        initialDir: Path?,
        extensions: List<String>,
    ): List<String> = buildList {
        add("kdialog")
        add("--getsavefilename")
        val target = when {
            initialDir != null && defaultName.isNotBlank() -> initialDir.resolve(defaultName).toAbsolutePath().toString()
            initialDir != null -> initialDir.toAbsolutePath().toString()
            defaultName.isNotBlank() -> defaultName
            else -> "."
        }
        add(target)
        if (extensions.isNotEmpty()) {
            add(extensions.joinToString(" ") { "*.$it" })
        }
        add("--title")
        add(title)
    }

    private sealed interface DialogOutcome {
        data class Selected(val path: Path) : DialogOutcome
        data object Cancelled : DialogOutcome
        data object Unavailable : DialogOutcome
    }
}
