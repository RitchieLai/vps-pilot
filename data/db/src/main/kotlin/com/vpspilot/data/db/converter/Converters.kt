package com.vpspilot.data.db.converter

import androidx.room.TypeConverter

/**
 * Room 类型转换器。
 *
 * 由于所有枚举在实体中均以 String 存储（便于后续增删枚举值而无需迁移），
 * 此处主要处理可能出现的特殊类型。
 */
class Converters {

    @TypeConverter
    fun fromLongList(value: List<Long>?): String? =
        value?.joinToString(",")

    @TypeConverter
    fun toLongList(value: String?): List<Long>? =
        value?.takeIf { it.isNotBlank() }
            ?.split(",")
            ?.mapNotNull { it.trim().toLongOrNull() }

    @TypeConverter
    fun fromStringList(value: List<String>?): String? =
        value?.joinToString("\u001F")

    @TypeConverter
    fun toStringList(value: String?): List<String>? =
        value?.takeIf { it.isNotEmpty() }
            ?.split("\u001F")
}
