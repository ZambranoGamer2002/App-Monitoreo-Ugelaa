package com.ugelaa.monitoreo.model

data class LugarVisita(
    val id: Int,
    val lugares: String,
    val lugar_gps: String?,
    val latitud: String?,
    val longitud: String?,
    var fecha: String,
    var estado: String?,
    var fecha_interrupcion: String? = null,
    var observacion_visita_fecha: String? = null,
    var observacion_visita_estado: String? = null
)
