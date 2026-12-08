package ma.etherealmber.atlascommerce.data.model

import com.squareup.moshi.JsonAdapter
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter

/** Non-null wrapper makes Moshi emit an explicit JSON null for create-only CAS writes. */
data class ExplicitNullableString(val value: String?)

class ExplicitNullableStringJsonAdapter : JsonAdapter<ExplicitNullableString>() {
    override fun fromJson(reader: JsonReader): ExplicitNullableString {
        return if (reader.peek() == JsonReader.Token.NULL) {
            reader.nextNull<Unit>()
            ExplicitNullableString(null)
        } else ExplicitNullableString(reader.nextString())
    }

    override fun toJson(writer: JsonWriter, value: ExplicitNullableString?) {
        if (value?.value == null) {
            val previousSerializeNulls = writer.serializeNulls
            writer.serializeNulls = true
            try {
                writer.nullValue()
            } finally {
                writer.serializeNulls = previousSerializeNulls
            }
        } else {
            writer.value(value.value)
        }
    }
}
