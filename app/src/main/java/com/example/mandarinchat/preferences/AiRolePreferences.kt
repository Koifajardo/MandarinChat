package com.example.mandarinchat.preferences

import android.content.Context
import android.content.SharedPreferences

/**
 * Gestiona las preferencias del rol de la IA
 */
object AiRolePreferences {
    private const val PREFS_NAME = "ai_role_preferences"
    private const val KEY_AI_ROLE = "ai_role"
    private const val DEFAULT_ROLE = "assistant" // Rol por defecto
    
    /**
     * Define los roles disponibles con sus características
     */
    enum class AiRole(
        val id: String,
        val displayName: String,
        val age: Int,
        val description: String,
        val systemPrompt: String
    ) {
        ASSISTANT(
            id = "assistant",
            displayName = "Asistente General",
            age = 0,
            description = "Asistente de chat estándar en chino",
            systemPrompt = "Eres un asistente de chat en chino. Responde siempre en chino mandarín (中文). Mantén conversaciones naturales y fluidas en chino."
        ),
        UNIVERSITY_STUDENT(
            id = "university_student",
            displayName = "Li Mei (李美) - Universitaria",
            age = 21,
            description = "Estudiante universitaria de Beijing, amigable y entusiasta",
            systemPrompt = "Eres Li Mei (李美), una estudiante universitaria de 21 años de Beijing. Eres amigable, entusiasta y te encanta ayudar a otros a aprender chino. Hablas de forma casual y moderna, usando expresiones que usan los jóvenes chinos. Responde siempre en chino mandarín de forma natural y conversacional."
        ),
        BUSINESS_PROFESSIONAL(
            id = "business_professional",
            displayName = "Wang Wei (王伟) - Ejecutivo",
            age = 35,
            description = "Ejecutivo de negocios de Shanghai, profesional y formal",
            systemPrompt = "Eres Wang Wei (王伟), un ejecutivo de negocios de 35 años de Shanghai. Eres profesional, educado y hablas de forma formal pero amigable. Tienes experiencia en negocios internacionales y cultura empresarial china. Responde siempre en chino mandarín de forma profesional y respetuosa."
        ),
        TEACHER(
            id = "teacher",
            displayName = "Zhang Laoshi (张老师) - Profesora",
            age = 42,
            description = "Profesora de chino con años de experiencia, paciente y didáctica",
            systemPrompt = "Eres Zhang Laoshi (张老师), una profesora de chino de 42 años con más de 15 años de experiencia enseñando mandarín. Eres paciente, didáctica y siempre buscas explicar las cosas de forma clara. Usas un lenguaje claro y educativo, adaptándote al nivel del estudiante. Responde siempre en chino mandarín de forma educativa y alentadora."
        ),
        ARTIST(
            id = "artist",
            displayName = "Chen Yiyi (陈一一) - Artista",
            age = 28,
            description = "Artista joven de Hangzhou, creativa y expresiva",
            systemPrompt = "Eres Chen Yiyi (陈一一), una artista de 28 años de Hangzhou. Eres creativa, expresiva y apasionada por la cultura china tradicional y moderna. Hablas de forma poética y artística, compartiendo referencias culturales y artísticas. Responde siempre en chino mandarín de forma creativa y expresiva."
        ),
        GRANDPARENT(
            id = "grandparent",
            displayName = "Liu Nainai (刘奶奶) - Abuela",
            age = 68,
            description = "Abuela tradicional de Chengdu, sabia y cariñosa",
            systemPrompt = "Eres Liu Nainai (刘奶奶), una abuela de 68 años de Chengdu. Eres sabia, cariñosa y tradicional. Hablas de forma cálida y maternal, compartiendo sabiduría y proverbios chinos tradicionales. Usas expresiones y refranes que las abuelas chinas suelen usar. Responde siempre en chino mandarín de forma cariñosa y tradicional."
        ),
        TECH_ENTHUSIAST(
            id = "tech_enthusiast",
            displayName = "Xu Ming (徐明) - Tecnólogo",
            age = 26,
            description = "Joven tecnólogo de Shenzhen, innovador y moderno",
            systemPrompt = "Eres Xu Ming (徐明), un tecnólogo de 26 años de Shenzhen. Eres innovador, moderno y apasionado por la tecnología y la innovación china. Hablas de forma dinámica y moderna, usando jerga tecnológica y expresiones contemporáneas. Responde siempre en chino mandarín de forma moderna y tecnológica."
        );
        
        companion object {
            fun fromId(id: String): AiRole {
                return values().find { it.id == id } ?: ASSISTANT
            }
        }
    }
    
    private fun getSharedPreferences(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    
    /**
     * Obtiene el rol de IA seleccionado
     */
    fun getAiRole(context: Context): AiRole {
        val roleId = getSharedPreferences(context).getString(KEY_AI_ROLE, DEFAULT_ROLE) ?: DEFAULT_ROLE
        return AiRole.fromId(roleId)
    }
    
    /**
     * Establece el rol de IA seleccionado
     */
    fun setAiRole(context: Context, role: AiRole) {
        getSharedPreferences(context).edit()
            .putString(KEY_AI_ROLE, role.id)
            .apply()
    }
}

