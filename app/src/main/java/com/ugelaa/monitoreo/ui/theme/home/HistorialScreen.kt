package com.ugelaa.monitoreo.ui.theme.home

import android.content.Context
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.ExperimentalMaterialApi
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.pullrefresh.PullRefreshIndicator
import androidx.compose.material.pullrefresh.pullRefresh
import androidx.compose.material.pullrefresh.rememberPullRefreshState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ugelaa.monitoreo.data.RetrofitClient
import com.ugelaa.monitoreo.model.Visita
import com.ugelaa.monitoreo.ui.theme.*
import kotlinx.coroutines.launch
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

@OptIn(ExperimentalMaterialApi::class)
@Composable
fun PantallaHistorialVisitas(navController: NavController, token: String) {
    val context = LocalContext.current
    val sharedPrefCache = context.getSharedPreferences("CacheVisitas", Context.MODE_PRIVATE)
    val sharedPrefEstados = context.getSharedPreferences("EstadoVisitas", Context.MODE_PRIVATE)
    val gson = remember { Gson() }
    val coroutineScope = rememberCoroutineScope()

    var listaVisitas by remember { mutableStateOf<List<Visita>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }

    val cargarHistorial = {
        coroutineScope.launch {
            if (token.isNotEmpty()) {
                isLoading = true
                try {
                    val response = RetrofitClient.apiService.getVisitas("Bearer $token")
                    if (response.isSuccessful && response.body() != null) {
                        var rawString = response.body()!!.string().trim()

                        if (rawString.startsWith("\"") && rawString.endsWith("\"")) {
                            rawString = try {
                                gson.fromJson(rawString, String::class.java).trim()
                            } catch (e: Exception) {
                                rawString.substring(1, rawString.length - 1).replace("\\\"", "\"")
                            }
                        }

                        if (rawString.startsWith("[")) {
                            val type = object : TypeToken<List<Visita>>() {}.type
                            val listaApi: List<Visita> = gson.fromJson(rawString, type)
                            listaVisitas = listaApi
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                } finally {
                    isLoading = false
                }
            }
        }
    }

    val pullRefreshState = rememberPullRefreshState(refreshing = isLoading, onRefresh = { cargarHistorial() })

    LaunchedEffect(Unit) {
        val jsonGuardado = sharedPrefCache.getString("planes_offline", null)
        if (!jsonGuardado.isNullOrEmpty() && jsonGuardado != "null") {
            try {
                val type = object : TypeToken<List<Visita>>() {}.type
                val datosCacheados: List<Visita>? = gson.fromJson(jsonGuardado, type)
                if (datosCacheados != null) {
                    listaVisitas = datosCacheados
                }
            } catch (e: Exception) {}
        }
    }

    LaunchedEffect(token) {
        if (token.isNotEmpty() && listaVisitas.isEmpty()) {
            cargarHistorial()
        }
    }

    val visitasHistorial = listaVisitas.filter { visita ->
        !esPlanActivo(visita, sharedPrefEstados, sharedPrefCache)
    }

    Box(modifier = Modifier.fillMaxSize().pullRefresh(pullRefreshState)) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp).verticalScroll(rememberScrollState())) {
            Spacer(modifier = Modifier.height(32.dp))
            Text(text = "Historial de Visitas", fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, color = AsideFondo, letterSpacing = (-0.5).sp)
            Text(text = "Desliza hacia abajo para cargar visitas finalizadas o caducadas.", color = GrisTexto, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp, bottom = 28.dp))

            if (isLoading && visitasHistorial.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AzulPrincipal, strokeWidth = 4.dp, modifier = Modifier.size(48.dp))
                }
            } else if (visitasHistorial.isEmpty()) {
                Box(modifier = Modifier.fillMaxWidth().padding(top = 64.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.History, contentDescription = null, tint = GrisTexto.copy(alpha = 0.4f), modifier = Modifier.size(64.dp))
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(text = "Aún no tienes visitas en el historial.", textAlign = TextAlign.Center, color = GrisTexto, fontSize = 15.sp)
                    }
                }
            } else {
                visitasHistorial.forEach { visita ->
                    // 👇 MODIFICACIÓN: Evaluamos dinámicamente si realmente terminó o solo venció el tiempo
                    val estadoLocal = sharedPrefEstados.getString("visita_${visita.id}", "")
                    val estaFinalizada = estadoLocal == "FINALIZADO" || estadoLocal == "FINALIZADA" || estadoLocal == "COMPLETADO" || visita.estado?.uppercase(Locale.ROOT) == "FINALIZADO" || visita.estado?.uppercase(Locale.ROOT) == "FINALIZADA"

                    // Si está finalizada de verdad = Verde. Si se venció pero no la acabó = Rojo.
                    val textoEstado = if (estaFinalizada) "FINALIZADO" else "NO CULMINADO"
                    val colorEstado = if (estaFinalizada) Color(0xFF2E7D32) else Color(0xFFD32F2F)

                    VisitaCardPremium(
                        nombrePlan = visita.nombre_visitas ?: "Sin Nombre",
                        fecha = "Del ${visita.fecha_inicio ?: "-"} al ${visita.fecha_fin ?: "-"}",
                        estado = textoEstado,
                        colorBadge = colorEstado,
                        isExpired = true, // Esto hace que la tarjeta se vea ligeramente opaca (modo lectura)
                        onClick = {
                            // Al hacer clic, abre CapturaScreen (que ya modificamos para leer estos estados)
                            val idCodificado = visita.id.toString()
                            val nombreCodificado = URLEncoder.encode(visita.nombre_visitas ?: "Visita", StandardCharsets.UTF_8.toString())
                            navController.navigate("captura_visita/$idCodificado/$nombreCodificado")
                        }
                    )
                    Spacer(modifier = Modifier.height(20.dp))
                }
                Spacer(modifier = Modifier.height(40.dp))
            }
        }

        PullRefreshIndicator(
            refreshing = isLoading,
            state = pullRefreshState,
            modifier = Modifier.align(Alignment.TopCenter),
            backgroundColor = Color.White,
            contentColor = AzulPrincipal
        )
    }
}