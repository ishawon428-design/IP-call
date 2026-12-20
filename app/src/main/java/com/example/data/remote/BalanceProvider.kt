package com.example.data.remote

import com.example.core.common.BalanceAuthType
import com.example.core.database.SipAccountEntity
import com.example.core.security.CredentialCipher
import com.example.core.security.SecureLogger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import java.util.concurrent.TimeUnit

data class BalanceFetchResult(
    val amount: Double? = null,
    val currency: String? = null,
    val remainingCreditText: String? = null,
    val error: String? = null,
    val unavailable: Boolean = false
)

/**
 * Modular provider-agnostic SIP balance fetcher.
 * Supports Provider REST API, Bearer Token, Basic Auth, API Key Header, and Query Param auth.
 * Strictly refuses to invent or calculate balances from SIP registration status.
 */
class BalanceProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val mapAdapter = Moshi.Builder().build()
        .adapter<Map<String, Any?>>(
            Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)
        )

    suspend fun fetchBalance(account: SipAccountEntity): BalanceFetchResult =
        withContext(Dispatchers.IO) {
            val authType = runCatching { BalanceAuthType.valueOf(account.balanceAuthType) }
                .getOrDefault(BalanceAuthType.NONE)

            if (authType == BalanceAuthType.USSD) {
                return@withContext BalanceFetchResult(
                    unavailable = true,
                    error = "Use the SIM USSD trigger button to query ${account.balanceUssdCode.ifBlank { "provider code" }}."
                )
            }

            val rawUrl = account.balanceApiUrl.trim()
            if (rawUrl.isBlank()) {
                return@withContext BalanceFetchResult(
                    unavailable = true,
                    error = UNAVAILABLE_MESSAGE
                )
            }

            val parsedUrl = rawUrl.toHttpUrlOrNull()
                ?: return@withContext BalanceFetchResult(error = "Invalid balance API URL")

            if (!parsedUrl.isHttps) {
                return@withContext BalanceFetchResult(
                    error = "Balance API endpoint must use HTTPS for credential security"
                )
            }

            val secretToken = runCatching {
                CredentialCipher.decrypt(account.encryptedBalanceApiToken)
            }.getOrDefault("")

            val finalUrl = if (authType == BalanceAuthType.QUERY_PARAM && secretToken.isNotBlank()) {
                parsedUrl.newBuilder()
                    .addQueryParameter(account.balanceApiHeaderName.ifBlank { "api_key" }, secretToken)
                    .build()
            } else parsedUrl

            val reqBuilder = Request.Builder()
                .url(finalUrl)
                .header("Accept", "application/json")

            when (authType) {
                BalanceAuthType.BEARER_TOKEN -> {
                    if (secretToken.isNotBlank()) {
                        reqBuilder.header("Authorization", "Bearer $secretToken")
                    }
                }
                BalanceAuthType.BASIC_AUTH -> {
                    val user = account.balanceAuthUsername.ifBlank { account.username }
                    reqBuilder.header("Authorization", Credentials.basic(user, secretToken))
                }
                BalanceAuthType.API_KEY_HEADER -> {
                    if (secretToken.isNotBlank()) {
                        reqBuilder.header(account.balanceApiHeaderName.ifBlank { "X-API-Key" }, secretToken)
                    }
                }
                else -> Unit
            }

            if (account.balanceHttpMethod.equals("POST", true)) {
                reqBuilder.post("{}".toRequestBody("application/json".toMediaType()))
            } else {
                reqBuilder.get()
            }

            return@withContext try {
                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        return@use BalanceFetchResult(
                            error = "Provider API returned HTTP ${response.code}"
                        )
                    }
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) {
                        return@use BalanceFetchResult(
                            unavailable = true,
                            error = UNAVAILABLE_MESSAGE
                        )
                    }
                    parseJsonBalance(
                        jsonString = body,
                        balancePath = account.balanceJsonPath.ifBlank { "balance" },
                        currencyPath = account.balanceCurrencyPath.ifBlank { "currency" },
                        creditPath = account.balanceCreditPath
                    )
                }
            } catch (ex: Exception) {
                SecureLogger.w("BalanceProvider", "Balance fetch failed: ${ex.javaClass.simpleName}")
                BalanceFetchResult(error = ex.message ?: "Network error contacting balance endpoint")
            }
        }

    fun parseJsonBalance(
        jsonString: String,
        balancePath: String,
        currencyPath: String,
        creditPath: String
    ): BalanceFetchResult {
        return runCatching {
            val root = mapAdapter.fromJson(jsonString)
                ?: return@runCatching BalanceFetchResult(error = "Could not parse JSON balance response")
            val rawBal = extractPath(root, balancePath)
            val amount = when (rawBal) {
                is Number -> rawBal.toDouble()
                is String -> rawBal.replace(Regex("[^0-9.-]"), "").toDoubleOrNull()
                else -> null
            }
            val currency = extractPath(root, currencyPath)?.toString()?.takeIf { it.isNotBlank() }
            val credit = if (creditPath.isNotBlank()) {
                extractPath(root, creditPath)?.toString()?.takeIf { it.isNotBlank() }
            } else null

            if (amount == null && credit == null) {
                BalanceFetchResult(
                    unavailable = true,
                    error = "Balance field '$balancePath' not found in provider response"
                )
            } else {
                BalanceFetchResult(amount = amount, currency = currency ?: "USD", remainingCreditText = credit)
            }
        }.getOrElse {
            BalanceFetchResult(error = "Could not parse JSON balance response")
        }
    }

    private fun extractPath(root: Map<String, Any?>, path: String): Any? {
        var current: Any? = root
        for (segment in path.split('.').map { it.trim() }.filter { it.isNotEmpty() }) {
            current = when (current) {
                is Map<*, *> -> current[segment]
                is List<*> -> segment.toIntOrNull()?.let { idx -> current.getOrNull(idx) }
                else -> null
            }
            if (current == null) return null
        }
        return current
    }

    companion object {
        const val UNAVAILABLE_MESSAGE = "Balance information unavailable from this provider."
    }
}
