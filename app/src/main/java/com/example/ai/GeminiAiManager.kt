package com.example.ai

import android.util.Log
import com.example.model.AppAuditItem
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "GeminiAiManager"

data class AiSecurityAuditResult(
    val appName: String,
    val riskAssessment: String,
    val riskSummary: String,
    val permissionAnalysis: List<String>,
    val recommendations: List<String>
)

class GeminiAiManager {

    // Lazy initialization mandated by Firebase AI Logic skill
    private val generalModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash"
        )
    }

    private val structuredAuditModel by lazy {
        val auditSchema = Schema.obj(
            properties = mapOf(
                "appName" to Schema.string(description = "The name of the analyzed application"),
                "riskAssessment" to Schema.string(description = "Risk level: Low, Moderate, High, or Critical"),
                "riskSummary" to Schema.string(description = "Executive summary of the security audit"),
                "permissionAnalysis" to Schema.array(
                    items = Schema.string(),
                    description = "Analysis of risky permissions held by the app"
                ),
                "recommendations" to Schema.array(
                    items = Schema.string(),
                    description = "Step-by-step security actions for the user"
                )
            ),
            optionalProperties = emptyList()
        )

        val config = generationConfig {
            responseMimeType = "application/json"
            responseSchema = auditSchema
        }

        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            generationConfig = config
        )
    }

    /**
     * Stream general security/cloud queries with Gemini 3.8 Flash.
     */
    fun streamAskGemini(prompt: String): Flow<String> = flow {
        withTimeout(60_000L) {
            val responseStream = generalModel.generateContentStream(prompt)
            responseStream.collect { chunk ->
                chunk.text?.let { textChunk ->
                    if (textChunk.isNotEmpty()) {
                        emit(textChunk)
                    }
                }
            }
        }
    }

    /**
     * Generate an in-depth structured security analysis for a specific installed app.
     */
    suspend fun auditAppWithGemini(app: AppAuditItem): AiSecurityAuditResult {
        return withTimeout(60_000L) {
            val prompt = """
                Perform an Android application security and permission audit for:
                - Application Name: ${app.appName}
                - Package Identifier: ${app.packageName}
                - Version: ${app.versionName} (Target SDK ${app.targetSdk}, System App: ${app.isSystemApp})
                - Signature Valid: ${app.signatureValid}
                - Current Threat Score: ${app.threatScore} / 100 (${app.threatLevel.label})
                - High-Risk Permissions: ${app.dangerousPermissions.ifEmpty { listOf("None") }.joinToString(", ")}
                - Security Flags: ${app.securityFlags.ifEmpty { listOf("None") }.joinToString(", ")}
                
                Evaluate whether the requested permissions match typical functional requirements for this category of application,
                identify any potential data exfiltration or background abuse vectors, and provide actionable remediation advice.
            """.trimIndent()

            val response = structuredAuditModel.generateContent(prompt)
            val jsonText = response.text ?: throw IllegalStateException("Model returned empty response")
            val json = JSONObject(jsonText)

            val permissionsArray = json.optJSONArray("permissionAnalysis")
            val permissionsList = mutableListOf<String>()
            if (permissionsArray != null) {
                for (i in 0 until permissionsArray.length()) {
                    permissionsList.add(permissionsArray.getString(i))
                }
            }

            val recommendationsArray = json.optJSONArray("recommendations")
            val recommendationsList = mutableListOf<String>()
            if (recommendationsArray != null) {
                for (i in 0 until recommendationsArray.length()) {
                    recommendationsList.add(recommendationsArray.getString(i))
                }
            }

            AiSecurityAuditResult(
                appName = json.optString("appName", app.appName),
                riskAssessment = json.optString("riskAssessment", if (app.threatScore >= 45) "High" else "Moderate"),
                riskSummary = json.optString("riskSummary", "Analysis completed."),
                permissionAnalysis = permissionsList,
                recommendations = recommendationsList
            )
        }
    }

    /**
     * Generate overall fleet/system security summary from all installed apps and threat reports.
     */
    suspend fun generateSystemAuditSummary(
        totalApps: Int,
        criticalCount: Int,
        highRiskAppNames: List<String>,
        reportsCount: Int
    ): String {
        return withTimeout(60_000L) {
            val prompt = """
                Analyze the security posture of an Android device running AppPulse Security Shield:
                - Total installed applications audited: $totalApps
                - High-threat applications detected: $criticalCount
                - High-risk packages: ${highRiskAppNames.joinToString(", ")}
                - Historical threat reports stored: $reportsCount
                
                Provide a concise, professional executive security briefing (3 paragraphs) covering:
                1. Overall device threat posture and exposure rating.
                2. Key areas of vulnerability (e.g. location, camera, background SMS, overlay attacks).
                3. Top 3 immediate actions the administrator should take.
            """.trimIndent()

            val response = generalModel.generateContent(prompt)
            response.text ?: "Device security analysis completed successfully."
        }
    }
}
