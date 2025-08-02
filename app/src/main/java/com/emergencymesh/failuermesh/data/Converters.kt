package com.emergencymesh.failuermesh.data

import androidx.room.TypeConverter
import com.emergencymesh.failuermesh.model.ConnectionState
import com.emergencymesh.failuermesh.model.LocationData
import com.emergencymesh.failuermesh.model.MessageType
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.gson.GsonBuilder

class Converters {
    private val gson = Gson()

    @TypeConverter
    fun fromMessageType(messageType: MessageType): String {
        return messageType.name
    }

    @TypeConverter
    fun toMessageType(value: String): MessageType {
        return MessageType.valueOf(value)
    }

    @TypeConverter
    fun fromConnectionState(connectionState: ConnectionState): String {
        return connectionState.name
    }

    @TypeConverter
    fun toConnectionState(value: String): ConnectionState {
        return ConnectionState.valueOf(value)
    }

    @TypeConverter
    fun fromLocationData(locationData: LocationData?): String? {
        return locationData?.let { gson.toJson(it) }
    }

    @TypeConverter
    fun toLocationData(value: String?): LocationData? {
        return value?.let { gson.fromJson(it, LocationData::class.java) }
    }
} 