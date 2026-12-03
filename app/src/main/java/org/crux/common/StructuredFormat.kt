package org.crux.common

/** How a structured on-device reply is constrained while the model writes it. */
public sealed interface StructuredFormat {
    /** JSON matching a JSON schema. Whitespace and length are left to the model. */
    public data class JsonSchema(
        val schema: String,
    ) : StructuredFormat

    /** Text matching a regular expression, which can also cap the length of every field. */
    public data class Pattern(
        val regex: String,
    ) : StructuredFormat
}
