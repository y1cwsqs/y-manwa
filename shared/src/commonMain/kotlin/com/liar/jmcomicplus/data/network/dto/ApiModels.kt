package com.liar.jmcomicplus.data.network.dto

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.serializer

object FlexibleStringListSerializer : KSerializer<List<String>> {

    private inline fun <reified T> listSerializer(): KSerializer<List<T>> =
        ListSerializer(serializer<T>())

    override val descriptor: SerialDescriptor = listSerializer<String>().descriptor

    override fun deserialize(decoder: Decoder): List<String> {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            val element = jsonDecoder.decodeJsonElement()
            return when (element) {
                is JsonArray -> element.mapNotNull {
                    (it as? JsonPrimitive)?.contentOrNull
                }
                is JsonPrimitive -> element.contentOrNull
                    ?.split(',')
                    ?.map { it.trim() }
                    ?.filter { it.isNotBlank() }
                    .orEmpty()
                else -> emptyList()
            }
        }
        return decoder.decodeSerializableValue(listSerializer<String>())
    }

    override fun serialize(encoder: Encoder, value: List<String>) {
        encoder.encodeSerializableValue(listSerializer<String>(), value)
    }
}

object LenientStringSerializer : KSerializer<String> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LenientString", PrimitiveKind.STRING)

    override fun deserialize(decoder: Decoder): String {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            return (jsonDecoder.decodeJsonElement() as? JsonPrimitive)?.contentOrNull.orEmpty()
        }
        return decoder.decodeString()
    }

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
}

object LenientIntSerializer : KSerializer<Int> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientInt", PrimitiveKind.INT)

    override fun deserialize(decoder: Decoder): Int {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive
            return element?.contentOrNull?.toDoubleOrNull()?.toInt() ?: 0
        }
        return decoder.decodeInt()
    }

    override fun serialize(encoder: Encoder, value: Int) = encoder.encodeInt(value)
}

object LenientLongSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientLong", PrimitiveKind.LONG)

    override fun deserialize(decoder: Decoder): Long {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive
            return element?.contentOrNull?.toDoubleOrNull()?.toLong() ?: 0L
        }
        return decoder.decodeLong()
    }

    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeLong(value)
}

object LenientDoubleSerializer : KSerializer<Double> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LenientDouble", PrimitiveKind.DOUBLE)

    override fun deserialize(decoder: Decoder): Double {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            val element = jsonDecoder.decodeJsonElement() as? JsonPrimitive
            return element?.contentOrNull?.toDoubleOrNull() ?: 0.0
        }
        return decoder.decodeDouble()
    }

    override fun serialize(encoder: Encoder, value: Double) = encoder.encodeDouble(value)
}

object LenientBooleanSerializer : KSerializer<Boolean> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("LenientBoolean", PrimitiveKind.BOOLEAN)

    override fun deserialize(decoder: Decoder): Boolean {
        val jsonDecoder = decoder as? JsonDecoder
        if (jsonDecoder != null) {
            val element = jsonDecoder.decodeJsonElement()
            if (element is JsonPrimitive) {
                return when {
                    element.isString -> element.content == "true" || element.content == "1"
                    element.booleanOrNull != null -> element.booleanOrNull!!
                    element.intOrNull != null -> element.intOrNull != 0
                    else -> false
                }
            }
            return false
        }
        return decoder.decodeBoolean()
    }

    override fun serialize(encoder: Encoder, value: Boolean) {
        encoder.encodeBoolean(value)
    }
}

private val CREATED_KEYS = listOf("created_at", "create_time", "createtime", "addtime", "time")

private val UPDATED_KEYS = listOf("update_at", "update_time", "updatetime", "addtime", "time")

private val ACTOR_KEYS = listOf("actors", "actor", "roles", "cast")

private val WORK_KEYS = listOf("works", "work")

private val UPLOADER_KEYS = listOf("uploader", "upload_username", "username", "upload_name")

object ComicDetailTransform : JsonTransformingSerializer<ComicDetailDto>(ComicDetailDto.serializer()) {

    override fun transformDeserialize(element: JsonElement): JsonElement {
        val obj = element as? JsonObject ?: return element

        fun pickTime(keys: List<String>): JsonElement? {
            for (key in keys) {
                val value = obj[key] ?: continue
                if (value !is JsonPrimitive) continue
                value.longOrNull?.let { return JsonPrimitive(normalizeEpochSeconds(it)) }
                val content = value.contentOrNull?.trim()
                if (content.isNullOrEmpty()) continue
                content.toLongOrNull()?.let { return JsonPrimitive(normalizeEpochSeconds(it)) }
                val date = DATE_PATTERN.find(content)
                if (date != null) {
                    val (y, m, d) = date.destructured
                    val epoch = daysFromCivil(y.toLong(), m.toLong(), d.toLong()) * 86_400L
                    return JsonPrimitive(epoch)
                }
            }
            return null
        }

        fun pickArray(keys: List<String>): JsonElement? {
            for (key in keys) {
                val value = obj[key]
                if (value is JsonArray) return value
            }
            return null
        }

        fun pickString(keys: List<String>): JsonElement? {
            for (key in keys) {
                val value = obj[key]
                if (value is JsonPrimitive && !value.contentOrNull.isNullOrBlank()) return value
            }
            return null
        }

        val created = pickTime(CREATED_KEYS)
        val updated = pickTime(UPDATED_KEYS)
        val actors = pickArray(ACTOR_KEYS)
        val works = pickArray(WORK_KEYS)
        val uploader = pickString(UPLOADER_KEYS)
        if (created == null && updated == null && actors == null && works == null && uploader == null) {
            return element
        }

        val map = obj.toMutableMap()
        if (created != null) map["created_at"] = created
        if (updated != null) map["update_at"] = updated
        if (actors != null) map["actors"] = actors
        if (works != null) map["works"] = works
        if (uploader != null) map["uploader"] = uploader
        return JsonObject(map)
    }

    private val DATE_PATTERN = Regex("""\d{4}-\d{2}-\d{2}""")

    private fun normalizeEpochSeconds(value: Long): Long =
        if (kotlin.math.abs(value) >= 100_000_000_000L) value / 1000L else value

    private fun daysFromCivil(y: Long, m: Long, d: Long): Long {
        val yy = if (m <= 2) y - 1 else y
        val era = (if (yy >= 0) yy else yy - 399) / 400
        val yoe = yy - era * 400
        val doy = (153 * (if (m > 2) m - 3 else m + 9) + 2) / 5 + d - 1
        val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
        return era * 146097 + doe - 719468
    }

}

@Serializable
data class HomeSectionDto(
    val id: String = "",
    val title: String = "",
    val slug: String = "",
    val type: String = "",
    val filter_val: String = "",
    val content: List<ComicItemDto> = emptyList(),
)

@Serializable
data class ComicItemDto(
    @Serializable(with = LenientStringSerializer::class)
    val id: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val author: String = "",
    val description: String? = null,
    val name: String = "",
    val image: String = "",
    val category: CategoryDto? = null,
    val category_sub: CategoryDto? = null,
    @Serializable(with = LenientBooleanSerializer::class)
    val liked: Boolean = false,
    @Serializable(with = LenientBooleanSerializer::class)
    val is_favorite: Boolean = false,
    @Serializable(with = LenientLongSerializer::class)
    val update_at: Long = 0L,
)

@Serializable
data class CategoryDto(
    val id: String? = null,
    val title: String? = null,
)

@Serializable
data class ComicListDto(
    val search_query: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val total: String = "",
    val redirect_aid: String? = null,
    val content: List<ComicItemDto> = emptyList(),
)

@Serializable
data class FavoriteListDto(
    @Serializable(with = LenientIntSerializer::class)
    val count: Int = 0,
    val list: List<ComicItemDto> = emptyList(),
    @Serializable(with = LenientIntSerializer::class)
    val total: Int = 0,
)

@Serializable
data class WatchHistoryListDto(
    val list: List<ComicItemDto> = emptyList(),
    @Serializable(with = LenientIntSerializer::class)
    val total: Int = 0,
)

@Serializable
data class DailyCheckDto(
    @Serializable(with = LenientIntSerializer::class)
    val daily_id: Int = 0,
    @Serializable(with = LenientStringSerializer::class)
    val three_days_coin: String = "0",
    @Serializable(with = LenientStringSerializer::class)
    val three_days_exp: String = "0",
    @Serializable(with = LenientStringSerializer::class)
    val seven_days_coin: String = "0",
    @Serializable(with = LenientStringSerializer::class)
    val seven_days_exp: String = "0",
    val event_name: String = "",
    @Serializable(with = LenientStringSerializer::class)
    val currentProgress: String = "0",
    val record: List<List<DailyRecordDto>> = emptyList(),
)

@Serializable
data class DailyRecordDto(
    val date: String = "",
    @Serializable(with = LenientBooleanSerializer::class)
    val signed: Boolean = false,
    @Serializable(with = LenientBooleanSerializer::class)
    val bonus: Boolean = false,
)

@Serializable
data class CheckInResponseDto(
    val msg: String = "",
)

@Serializable
data class WeekComicListDto(
    @Serializable(with = LenientIntSerializer::class)
    val total: Int = 0,
    val list: List<ComicItemDto> = emptyList(),
)

@Serializable
data class WeekDataDto(
    val categories: List<WeekCategoryDto> = emptyList(),
    val type: List<WeekTypeDto> = emptyList(),
)

@Serializable
data class WeekCategoryDto(
    val id: String = "",
    val time: String = "",
    val title: String = "",
)

@Serializable
data class WeekTypeDto(
    val id: String = "",
    val title: String = "",
)

@Serializable
data class ComicDetailDto(
    @Serializable(with = LenientIntSerializer::class)
    val id: Int = 0,
    val name: String = "",
    val description: String = "",
    @Serializable(with = FlexibleStringListSerializer::class)
    val author: List<String> = emptyList(),
    @Serializable(with = LenientIntSerializer::class)
    val total_views: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    val total_photos: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    val likes: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    val comment_total: Int = 0,
    @Serializable(with = FlexibleStringListSerializer::class)
    val tags: List<String> = emptyList(),
    @Serializable(with = FlexibleStringListSerializer::class)
    val actors: List<String> = emptyList(),
    @Serializable(with = FlexibleStringListSerializer::class)
    val works: List<String> = emptyList(),
    val uploader: String = "",
    @Serializable(with = LenientBooleanSerializer::class)
    val is_favorite: Boolean = false,
    @Serializable(with = LenientBooleanSerializer::class)
    val liked: Boolean = false,
    val related_list: List<RelatedComicDto> = emptyList(),
    val series: List<SeriesItemDto> = emptyList(),
    val series_id: String = "",
    val price: String = "",
    @Serializable(with = LenientBooleanSerializer::class)
    val purchased: Boolean = false,

    @Serializable(with = LenientLongSerializer::class)
    val created_at: Long = 0,

    @Serializable(with = LenientLongSerializer::class)
    val update_at: Long = 0,
)

@Serializable
data class RelatedComicDto(
    @Serializable(with = LenientStringSerializer::class)
    val id: String = "",
    val name: String = "",
    val author: String = "",
)

@Serializable
data class SeriesItemDto(
    @Serializable(with = LenientStringSerializer::class)
    val id: String = "",
    val name: String? = null,
    val title: String? = null,

    @Serializable(with = LenientStringSerializer::class)
    val sort: String = "",
    @SerialName("display_order")
    @Serializable(with = LenientStringSerializer::class)
    val displayOrder: String = "",
)

@Serializable
data class RemoteSettingDto(
    val img_host: String = "",
    val app_shunts: List<ShuntDto> = emptyList(),
)

@Serializable
data class ShuntDto(
    val title: String = "",
    val key: String = "",
)

@Serializable
data class CategoryListDto(
    val categories: List<CategoryItemDto> = emptyList(),
    val blocks: List<CategoryBlockDto> = emptyList(),
)

@Serializable
data class CategoryItemDto(
    val id: String = "",
    val name: String = "",
    val slug: String = "",
    val total_albums: String = "",
    val type: String = "",
    @SerialName("sub_categories")
    val subCategories: List<CategoryItemDto> = emptyList(),
)

@Serializable
data class CategoryBlockDto(
    val title: String = "",
    val content: List<String> = emptyList(),
)

@Serializable
data class LoginDto(
    @Serializable(with = LenientIntSerializer::class)
    val uid: Int = 0,
    val username: String = "",
    val email: String = "",
    val photo: String = "",
    val coin: String = "",
    @Serializable(with = LenientIntSerializer::class)
    val album_favorites: Int = 0,
    val level_name: String = "",
    @Serializable(with = LenientIntSerializer::class)
    val level: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    val nextLevelExp: Int = 0,
    @Serializable(with = LenientIntSerializer::class)
    val exp: Int = 0,
    @Serializable(with = LenientDoubleSerializer::class)
    val expPercent: Double = 0.0,
    @Serializable(with = LenientIntSerializer::class)
    val album_favorites_max: Int = 0,
)

@Serializable
data class CommentListDto(
    val list: List<CommentDto> = emptyList(),
    @Serializable(with = LenientStringSerializer::class)
    val total: String = "0",
)

@Serializable
data class CommentDto(
    @SerialName("AID") val aid: String? = null,
    @SerialName("CID") val cid: String = "",
    @SerialName("UID") val uid: String = "",
    val username: String = "",
    val nickname: String = "",
    val likes: String = "",
    val addtime: String = "",
    val content: String = "",
    val photo: String = "",
    val spoiler: String = "",
    val replys: List<CommentDto> = emptyList(),
)
