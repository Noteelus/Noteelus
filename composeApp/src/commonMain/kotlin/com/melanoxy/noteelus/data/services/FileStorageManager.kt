package com.melanoxy.noteelus.data.services

interface FileStorageManager {
    fun getStoragePath(): String
    suspend fun saveFile(fileName: String, data: ByteArray): String
    suspend fun readFile(filePath: String): ByteArray?
    suspend fun deleteFile(filePath: String): Boolean
    suspend fun fileExists(filePath: String): Boolean
}