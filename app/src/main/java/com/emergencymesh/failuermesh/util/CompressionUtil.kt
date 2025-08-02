package com.emergencymesh.failuermesh.util

import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.Inflater

object CompressionUtil {
    
    fun compress(data: String): ByteArray {
        val input = data.toByteArray(StandardCharsets.UTF_8)
        val deflater = Deflater()
        deflater.setInput(input)
        deflater.finish()
        
        val compressed = ByteArray(1024)
        val compressedLength = deflater.deflate(compressed)
        
        // Create result with original size and compressed data
        val result = ByteArray(4 + compressedLength)
        result[0] = (input.size shr 24).toByte()
        result[1] = (input.size shr 16).toByte()
        result[2] = (input.size shr 8).toByte()
        result[3] = input.size.toByte()
        System.arraycopy(compressed, 0, result, 4, compressedLength)
        
        return result
    }

    fun decompress(compressedData: ByteArray): String {
        // Extract original size
        val originalSize = (compressedData[0].toInt() and 0xFF shl 24) or
                (compressedData[1].toInt() and 0xFF shl 16) or
                (compressedData[2].toInt() and 0xFF shl 8) or
                (compressedData[3].toInt() and 0xFF)
        
        val compressedLength = compressedData.size - 4
        val compressedBytes = ByteArray(compressedLength)
        System.arraycopy(compressedData, 4, compressedBytes, 0, compressedLength)
        
        val inflater = Inflater()
        inflater.setInput(compressedBytes)
        
        val decompressed = ByteArray(originalSize)
        val decompressedLength = inflater.inflate(decompressed)
        
        return String(decompressed, 0, decompressedLength, StandardCharsets.UTF_8)
    }

    fun getCompressionRatio(original: String): Double {
        val originalBytes = original.toByteArray(StandardCharsets.UTF_8)
        val compressedBytes = compress(original)
        return compressedBytes.size.toDouble() / originalBytes.size
    }

    fun shouldCompress(data: String, threshold: Double = 0.8): Boolean {
        return getCompressionRatio(data) < threshold
    }
} 