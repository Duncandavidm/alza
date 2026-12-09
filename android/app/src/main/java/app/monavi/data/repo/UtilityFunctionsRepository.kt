package app.monavi.data.repo

import app.monavi.data.model.ConversionResult
import app.monavi.data.model.ParsedVoiceTransaction
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.math.BigDecimal

/**
 * Edge Functions sueltas que en iOS viven en servicios de Core:
 * ExchangeRateService.swift, DeviceCheckService.swift y
 * VoiceTransactionRecognizer.swift.
 */
object UtilityFunctionsRepository {

    /** Monedas comunes que se ofrecen en el selector (ExchangeRateService.commonCurrencies). */
    val commonCurrencies = listOf("USD", "EUR", "GBP", "MXN", "COP", "PEN", "CLP", "BRL", "CAD")

    /** Edge Function `exchange-rate`. */
    suspend fun convert(amount: BigDecimal, from: String, to: String): ConversionResult =
        invokeFunctionDecoding("exchange-rate", buildJsonObject {
            put("from", from)
            put("to", to)
            put("amount", amount.toDouble())
        })

    /**
     * Edge Function `device-check` (0103). En iOS el token es de Apple
     * DeviceCheck (`DCDevice.generateToken`, en base64); en Android quien
     * llama debe dar el token equivalente. Cada cuanto se manda (24 h) lo
     * decide quien llama.
     */
    suspend fun deviceCheck(deviceToken: String, deviceId: String) {
        invokeFunction("device-check", buildJsonObject {
            put("device_token", deviceToken)
            put("device_id", deviceId)
        })
    }

    /** Edge Function `parse-voice-transaction` (frases que el parser local no entiende). */
    suspend fun parseVoiceTransaction(transcript: String): ParsedVoiceTransaction =
        invokeFunctionDecoding("parse-voice-transaction", buildJsonObject { put("transcript", transcript) })
}
