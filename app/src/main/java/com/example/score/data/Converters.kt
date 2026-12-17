package com.example.score.data

import androidx.room.TypeConverter

class Converters {
    @TypeConverter
    fun fromTargetType(value: TargetType): String = value.name

    @TypeConverter
    fun toTargetType(value: String): TargetType = TargetType.valueOf(value)
}
