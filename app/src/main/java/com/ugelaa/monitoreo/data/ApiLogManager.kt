package com.ugelaa.monitoreo.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import okio.Buffer
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import java.util.UUID

data class ApiLogRecord(
    val id: String = UUID.randomUUID().toString(),
    val url: String,
    val endpoint: String,
    val method: String,
    val statusCode: Int,
    val requestBody: String?,
    val responseBody: String?,
    val isHtmlError: Boolean
)

object ApiLogManager {
    private val _records = MutableStateFlow<List<ApiLogRecord>>(emptyList())
    val records: StateFlow<List<ApiLogRecord>> = _records.asStateFlow()

    private val _isDevModeEnabled = MutableStateFlow(false)
    val isDevModeEnabled: StateFlow<Boolean> = _isDevModeEnabled.asStateFlow()

    private val _isConsolaVisible = MutableStateFlow(true)
    val isConsolaVisible: StateFlow<Boolean> = _isConsolaVisible.asStateFlow()

    private val _isHtmlError = MutableStateFlow(false)
    val isHtmlError: StateFlow<Boolean> = _isHtmlError.asStateFlow()

    private val _htmlErrorDetails = MutableStateFlow<String?>(null)
    val htmlErrorDetails: StateFlow<String?> = _htmlErrorDetails.asStateFlow()

    fun setDevModeEnabled(enabled: Boolean) {
        _isDevModeEnabled.value = enabled
        if (enabled) {
            _isConsolaVisible.value = true
        }
    }

    fun setConsolaVisible(visible: Boolean) {
        _isConsolaVisible.value = visible
    }

    fun addRecord(record: ApiLogRecord) {
        val currentList = _records.value.toMutableList()
        if (currentList.size >= 50) {
            currentList.removeAt(0)
        }
        currentList.add(record)
        _records.value = currentList
    }

    fun setHtmlError(isError: Boolean, errorMsg: String? = null) {
        _isHtmlError.value = isError
        _htmlErrorDetails.value = errorMsg
    }

    fun clearLogs() {
        _records.value = emptyList()
        _isHtmlError.value = false
        _htmlErrorDetails.value = null
    }
}

class ApiLoggerInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request: Request = chain.request()

        var requestBodyString: String? = null
        try {
            val body = request.body
            if (body != null) {
                val buffer = Buffer()
                body.writeTo(buffer)
                val contentType = body.contentType()
                val charset: Charset = contentType?.charset(StandardCharsets.UTF_8) ?: StandardCharsets.UTF_8
                requestBodyString = buffer.readString(charset)
            }
        } catch (e: Exception) {
            requestBodyString = null
        }

        val fullUrl = request.url.toString()
        val endpoint = request.url.encodedPath

        val response: Response
        try {
            response = chain.proceed(request)
        } catch (e: Exception) {
            ApiLogManager.setHtmlError(true, "Error de red: ${e.localizedMessage}")
            val errorRecord = ApiLogRecord(
                url = fullUrl,
                endpoint = endpoint,
                method = request.method,
                statusCode = 0,
                requestBody = requestBodyString,
                responseBody = "EXCEPCIÓN / ERROR DE RED: ${e.localizedMessage}",
                isHtmlError = true
            )
            ApiLogManager.addRecord(errorRecord)
            throw e
        }

        var responseBodyString: String? = null
        try {
            val responseBody = response.peekBody(1024 * 1024)
            responseBodyString = responseBody.string()
        } catch (e: Exception) {
            responseBodyString = ""
        }

        val rawBody = responseBodyString ?: ""
        val isHtml = rawBody.trimStart().startsWith("<!DOCTYPE html", ignoreCase = true) ||
                rawBody.trimStart().startsWith("<html", ignoreCase = true) ||
                (rawBody.contains("Laravel", ignoreCase = true) && rawBody.contains("exception", ignoreCase = true))

        if (isHtml || response.code == 500) {
            ApiLogManager.setHtmlError(true, "El servidor (Laravel) está sufriendo un error interno y está devolviendo una PÁGINA WEB HTML")
        } else {
            ApiLogManager.setHtmlError(false, null)
        }

        val record = ApiLogRecord(
            url = fullUrl,
            endpoint = endpoint,
            method = request.method,
            statusCode = response.code,
            requestBody = requestBodyString,
            responseBody = rawBody,
            isHtmlError = isHtml || response.code == 500
        )
        ApiLogManager.addRecord(record)

        return response
    }
}
