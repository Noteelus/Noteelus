package com.melanoxy.noteelus.data.services

interface FileStorageManager {
    suspend fun saveFile(fileName: String, data: ByteArray): String
    suspend fun readFile(filePath: String): ByteArray?
    suspend fun deleteFile(filePath: String): Boolean
    suspend fun fileExists(filePath: String): Boolean
}