package org.wayfind.routing

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.addJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.wayfind.model.DistanceUnits
import org.wayfind.model.LatLng
import org.wayfind.model.Route
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Heading for the first location when rerouting while moving (03 §6.4). */
data class StartHeading(val degrees: Int, val tolerance: Int = 45)

class RoutingException(message: String, val httpCode: Int? = null) : IOException(message)

/**
 * Client for Stadia Maps' hosted Valhalla routing endpoint (03 §3.2).
 * Docs: https://docs.stadiamaps.com/routing/standard-routing/
 *
 * The key is sent in the `Authorization: Stadia-Auth <key>` header rather than the
 * `api_key` query parameter, so it doesn't end up in logged URLs.
 */
class StadiaRoutingClient(
    private val apiKey: String,
    private val http: OkHttpClient = defaultHttpClient(),
    private val baseUrl: String = "https://api.stadiamaps.com",
) {
    /** Fetches a route and returns the raw response body, for saving to testdata/. */
    suspend fun routeRaw(
        start: LatLng,
        destination: LatLng,
        units: DistanceUnits = DistanceUnits.MILES,
        language: String = "en-US",
        heading: StartHeading? = null,
        id: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val body = buildRequest(start, destination, units, language, heading, id).toString()
        val request = Request.Builder()
            .url("$baseUrl/route/v1")
            .header("Authorization", "Stadia-Auth $apiKey")
            .post(body.toRequestBody(JSON))
            .build()
        http.newCall(request).execute().use { resp ->
            val text = resp.body.string()
            if (!resp.isSuccessful) {
                throw RoutingException("Stadia routing failed: HTTP ${resp.code}: ${text.take(500)}", resp.code)
            }
            text
        }
    }

    suspend fun route(
        start: LatLng,
        destination: LatLng,
        units: DistanceUnits = DistanceUnits.MILES,
        language: String = "en-US",
        heading: StartHeading? = null,
        id: String? = null,
    ): Route = parseValhallaRoute(routeRaw(start, destination, units, language, heading, id))

    companion object {
        private val JSON = "application/json".toMediaType()

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        internal fun buildRequest(
            start: LatLng,
            destination: LatLng,
            units: DistanceUnits,
            language: String,
            heading: StartHeading?,
            id: String?,
        ): JsonObject = buildJsonObject {
            putJsonArray("locations") {
                addJsonObject {
                    put("lat", start.lat)
                    put("lon", start.lng)
                    heading?.let {
                        put("heading", it.degrees)
                        put("heading_tolerance", it.tolerance)
                    }
                }
                addJsonObject {
                    put("lat", destination.lat)
                    put("lon", destination.lng)
                }
            }
            put("costing", "auto")
            put("units", units.valhallaName)
            putJsonObject("directions_options") { put("language", language) }
            id?.let { put("id", it) }
        }
    }
}
