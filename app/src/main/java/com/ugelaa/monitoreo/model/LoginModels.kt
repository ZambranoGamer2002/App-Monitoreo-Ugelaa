package com.ugelaa.monitoreo.model

data class LoginRequest(
    val nickname: String,
    val password: String
)

data class LoginResponse(
    val success: Boolean,
    val message: String,
    val token: String,
    val token_type: String,
    val usuario: Usuario
)

data class Usuario(
    val id: Int,
    val dni: String?,
    val nombre_completo: String,
    val nickname: String,
    val tipoUsuario_id: Int?
)

data class PerfilResponse(
    val success: Boolean,
    val usuario: PerfilUsuario?
)

data class PerfilUsuario(
    val id: Int?,
    val dni: String?,
    val nombre_completo: String?,
    val nickname: String?,
    val cargo: String?,
    val oficina: String?
)