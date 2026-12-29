package io.github.rajeshsub.tessera.data.vault

import java.io.File
import java.io.OutputStream

class SafBackupManager(
    private val vaultFile: File,
) {
    fun backup(outputStream: OutputStream) {
        outputStream.write(vaultFile.readBytes())
    }
}
