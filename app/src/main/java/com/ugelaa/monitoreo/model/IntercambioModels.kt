package com.ugelaa.monitoreo.model

data class CambioFechaItem(
    val lugares_visitas_id: Int,
    val fecha: String,
    val fecha_interrupcion: String? = null
)

data class IntercambiarFechasRequest(
    val plan_id: Int,
    val fecha_interrupcion: String? = null,
    val observacion_visita_fecha: String,
    val cambios: List<CambioFechaItem>
)

data class ObservacionEstadoRequest(
    val lugares_visitas_id: Int,
    val observacion_visita_estado: String
)

data class ApiSimpleResponse(
    val success: Boolean,
    val message: String?
)
