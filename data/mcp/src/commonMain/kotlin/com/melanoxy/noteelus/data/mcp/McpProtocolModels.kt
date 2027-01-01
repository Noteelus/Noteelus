package com.melanoxy.noteelus.data.mcp

import com.melanoxy.noteelus.core.notee.MCP_SERVER_INSTRUCTIONS
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.encodeToJsonElement
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

const val MCP_PROTOCOL_VERSION_LATEST = "2025-03-26"
const val MCP_PROTOCOL_VERSION_COMPAT = "2024-11-05"
val MCP_SUPPORTED_PROTOCOL_VERSIONS = setOf(
    MCP_PROTOCOL_VERSION_LATEST,
    MCP_PROTOCOL_VERSION_COMPAT,
    "2025-06-18",
)

const val JSON_RPC_VERSION = "2.0"

// Standard JSON-RPC 2.0 error codes
const val JSON_RPC_PARSE_ERROR = -32700
const val JSON_RPC_INVALID_REQUEST = -32600
const val JSON_RPC_METHOD_NOT_FOUND = -32601
const val JSON_RPC_INVALID_PARAMS = -32602
const val JSON_RPC_INTERNAL_ERROR = -32603

// Noteelus MCP application error codes
const val MCP_ERROR_APP_LOCKED = -32001
const val MCP_ERROR_READ_ONLY = -32002
const val MCP_ERROR_DISABLED = -32003
const val MCP_ERROR_UNAUTHORIZED = -32004

val mcpJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

@Serializable
data class JsonRpcError(
    val code: Int,
    val message: String,
    val data: JsonElement? = null,
)

@Serializable
data class JsonRpcResponse(
    val jsonrpc: String = JSON_RPC_VERSION,
    val id: JsonElement? = null,
    val result: JsonElement? = null,
    val error: JsonRpcError? = null,
)

data class McpRawDispatchResult(
    val responseJson: String?,
    val isInitialize: Boolean = false,
)

@Serializable
data class McpToolAnnotations(
    val title: String? = null,
    val readOnlyHint: Boolean = false,
    val destructiveHint: Boolean = false,
    val idempotentHint: Boolean = false,
    val openWorldHint: Boolean = false,
)

@Serializable
data class McpToolDefinition(
    val name: String,
    val description: String,
    val inputSchema: JsonObject,
    val annotations: McpToolAnnotations = McpToolAnnotations(),
)

@Serializable
data class McpResourceDefinition(
    val uri: String,
    val name: String,
    val description: String,
    val mimeType: String = "text/markdown",
)

@Serializable
data class McpPromptArgument(
    val name: String,
    val description: String,
    val required: Boolean = false,
)

@Serializable
data class McpPromptDefinition(
    val name: String,
    val description: String,
    val arguments: List<McpPromptArgument> = emptyList(),
)

@Serializable
data class McpContentBlock(
    val type: String,
    val text: String? = null,
    val data: String? = null,
    val mimeType: String? = null,
) {
    companion object {
        fun text(value: String): McpContentBlock = McpContentBlock(type = "text", text = value)
        fun image(base64: String, mimeType: String): McpContentBlock =
            McpContentBlock(type = "image", data = base64, mimeType = mimeType)
    }
}

@Serializable
data class McpToolCallResult(
    val content: List<McpContentBlock>,
    val isError: Boolean = false,
) {
    companion object {
        fun json(payload: JsonElement, isError: Boolean = false): McpToolCallResult =
            McpToolCallResult(
                content = listOf(McpContentBlock.text(mcpJson.encodeToString(JsonElement.serializer(), payload))),
                isError = isError,
            )

        fun error(message: String, code: String? = null, details: JsonObject? = null): McpToolCallResult {
            val payload = buildJsonObject {
                put("error", message)
                if (code != null) put("code", code)
                if (details != null) put("details", details)
            }
            return json(payload, isError = true)
        }
    }
}

@Serializable
data class McpResourceContents(
    val uri: String,
    val mimeType: String,
    val text: String? = null,
    val blob: String? = null,
)

@Serializable
data class McpPromptMessage(
    val role: String,
    val content: McpContentBlock,
)

@Serializable
data class McpPromptResult(
    val description: String,
    val messages: List<McpPromptMessage>,
)

fun jsonRpcSuccess(id: JsonElement?, result: JsonElement): JsonRpcResponse =
    JsonRpcResponse(id = id, result = result)

fun jsonRpcFailure(id: JsonElement?, code: Int, message: String, data: JsonElement? = null): JsonRpcResponse =
    JsonRpcResponse(id = id, error = JsonRpcError(code = code, message = message, data = data))

internal sealed interface StaticMcpOutcome {
    data object NotStatic : StaticMcpOutcome
    data object NotificationIgnored : StaticMcpOutcome
    data class Replied(val response: JsonRpcResponse) : StaticMcpOutcome
}

/**
 * Shared handler for stateless MCP lifecycle & catalog methods (`initialize`, `ping`,
 * `tools/list`, `resources/list`, `prompts/list`, and client notifications).
 * Reused by both [McpServerEngine] and the offline `--mcp` stdio bridge so their responses stay identical.
 */
internal fun handleStaticMcpMethod(
    method: String,
    id: JsonElement?,
    params: JsonObject,
    appVersion: String,
    writeEnabled: Boolean,
    clipboardEnabled: Boolean,
    comicLibraryEnabled: Boolean = true,
): StaticMcpOutcome {
    val isNotification = id == null
    return when (method) {
        "initialize" -> {
            val requested = params.str("protocolVersion")
            val negotiated = requested?.takeIf { it in MCP_SUPPORTED_PROTOCOL_VERSIONS } ?: MCP_PROTOCOL_VERSION_LATEST
            val result = buildJsonObject {
                put("protocolVersion", negotiated)
                put("capabilities", buildJsonObject {
                    put("tools", buildJsonObject { put("listChanged", true) })
                    put("resources", buildJsonObject { put("subscribe", false); put("listChanged", false) })
                    put("prompts", buildJsonObject { put("listChanged", false) })
                })
                put("serverInfo", buildJsonObject {
                    put("name", "noteelus")
                    put("version", appVersion)
                })
                put("instructions", MCP_SERVER_INSTRUCTIONS)
            }
            StaticMcpOutcome.Replied(jsonRpcSuccess(id, result))
        }
        "notifications/initialized", "notifications/cancelled" -> StaticMcpOutcome.NotificationIgnored
        "ping" -> if (isNotification) StaticMcpOutcome.NotificationIgnored
        else StaticMcpOutcome.Replied(jsonRpcSuccess(id, JsonObject(emptyMap())))
        "tools/list" -> {
            val tools = McpToolCatalog.toolsFor(
                writeEnabled = writeEnabled,
                clipboardEnabled = clipboardEnabled,
                comicLibraryEnabled = comicLibraryEnabled,
            )
            StaticMcpOutcome.Replied(jsonRpcSuccess(id, buildJsonObject { put("tools", mcpJson.encodeToJsonElement(tools)) }))
        }
        "resources/list" -> StaticMcpOutcome.Replied(
            jsonRpcSuccess(id, buildJsonObject { put("resources", mcpJson.encodeToJsonElement(McpToolCatalog.RESOURCES)) })
        )
        "prompts/list" -> StaticMcpOutcome.Replied(
            jsonRpcSuccess(id, buildJsonObject { put("prompts", mcpJson.encodeToJsonElement(McpToolCatalog.PROMPTS)) })
        )
        else -> StaticMcpOutcome.NotStatic
    }
}

fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

fun JsonObject.bool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.booleanOrNull

fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.intOrNull

internal fun JsonObject.long(key: String): Long? =
    (this[key] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.longOrNull

internal fun schemaObject(
    required: List<String> = emptyList(),
    properties: MutableMap<String, JsonObject>.() -> Unit = {},
): JsonObject {
    val map = LinkedHashMap<String, JsonObject>()
    map.properties()
    return buildJsonObject {
        put("type", "object")
        put("properties", JsonObject(map))
        if (required.isNotEmpty()) {
            put("required", buildJsonArray { required.forEach { add(JsonPrimitive(it)) } })
        }
        put("additionalProperties", false)
    }
}

internal fun propString(description: String, enum: List<String>? = null): JsonObject = buildJsonObject {
    put("type", "string")
    put("description", description)
    if (enum != null) put("enum", buildJsonArray { enum.forEach { add(JsonPrimitive(it)) } })
}

internal fun propInt(description: String): JsonObject = buildJsonObject {
    put("type", "integer")
    put("description", description)
}

internal fun propBool(description: String): JsonObject = buildJsonObject {
    put("type", "boolean")
    put("description", description)
}

internal fun propStringArray(description: String): JsonObject = buildJsonObject {
    put("type", "array")
    put("description", description)
    put("items", buildJsonObject { put("type", "string") })
}

internal fun propStringMap(description: String): JsonObject = buildJsonObject {
    put("type", "object")
    put("description", description)
    put("additionalProperties", buildJsonObject { put("type", "string") })
}

internal fun propObject(description: String): JsonObject = buildJsonObject {
    put("type", "object")
    put("description", description)
}

internal fun propObjectArray(description: String): JsonObject = buildJsonObject {
    put("type", "array")
    put("description", description)
    put("items", buildJsonObject { put("type", "object") })
}
