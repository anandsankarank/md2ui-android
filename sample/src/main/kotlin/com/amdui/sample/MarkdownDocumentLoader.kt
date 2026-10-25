package com.amdui.sample

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader

object MarkdownDocumentLoader {

    /**
     * Loads markdown or MDUI content from Android assets folder.
     * Searches in "mdui/", root assets, and candidate extensions ("mdui", "md", "amdui").
     */
    fun load(context: Context, filename: String, ext: String = "mdui"): String {
        val extensions = listOf(ext, "mdui", "md", "amdui").distinct()
        val subdirectories = listOf("mdui/", "")

        for (sub in subdirectories) {
            for (candidateExt in extensions) {
                val assetPath = "$sub$filename.$candidateExt"
                try {
                    context.assets.open(assetPath).use { inputStream ->
                        BufferedReader(InputStreamReader(inputStream)).use { reader ->
                            val content = reader.readText()
                            if (content.isNotBlank()) return content
                        }
                    }
                } catch (_: Exception) {
                    // Try next candidate
                }
            }
        }

        return "# Document Not Found\nCould not load `$filename.$ext` from Android assets."
    }
}
