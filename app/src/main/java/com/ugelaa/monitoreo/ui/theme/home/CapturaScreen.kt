package com.ugelaa.monitoreo.ui.theme.home

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.launch
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation.NavController
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.ugelaa.monitoreo.data.RetrofitClient
import com.ugelaa.monitoreo.data.local.AppDatabase
import com.ugelaa.monitoreo.data.local.VisitaEvidenciaEntity
import com.ugelaa.monitoreo.model.CambioFechaItem
import com.ugelaa.monitoreo.model.IntercambiarFechasRequest
import com.ugelaa.monitoreo.model.LugarVisita
import com.ugelaa.monitoreo.model.ObservacionEstadoRequest
import com.ugelaa.monitoreo.ui.theme.AsideFondo
import com.ugelaa.monitoreo.ui.theme.AzulPrincipal
import com.ugelaa.monitoreo.ui.theme.GrisFondoApp
import com.ugelaa.monitoreo.ui.theme.GrisTexto
import com.ugelaa.monitoreo.utils.SessionManager
import com.ugelaa.monitoreo.utils.observeConnectivityAsFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapturaScreen(navController: NavController, idVisita: String, nombrePlan: String) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val configuration = LocalConfiguration.current
    val isCompactWidth = configuration.screenWidthDp < 380

    val sessionManager = remember { SessionManager(context) }
    val coroutineScope = rememberCoroutineScope()
    val gson = remember { Gson() }

    val isOnline by observeConnectivityAsFlow(context).collectAsState(initial = true)
    val visitaDao = remember { AppDatabase.getDatabase(context).visitaDao() }
    val fusedLocationClient = remember { LocationServices.getFusedLocationProviderClient(context) }

    val nombrePlanLimpio = remember(nombrePlan) {
        try { URLDecoder.decode(nombrePlan, "UTF-8") } catch (e: Exception) { nombrePlan.replace("+", " ") }
    }

    val nicknameUsuario by sessionManager.getNickname.collectAsState(initial = "")
    val tokenGuardado by sessionManager.getToken.collectAsState(initial = "")

    val sharedPrefCache = context.getSharedPreferences("CacheVisitas", Context.MODE_PRIVATE)
    val sharedPrefEstados = context.getSharedPreferences("EstadoVisitas", Context.MODE_PRIVATE)
    var lugaresVisita by remember { mutableStateOf<List<LugarVisita>>(emptyList()) }
    var errorDetalle by remember { mutableStateOf("") }

    var diaExpandidoId by rememberSaveable { mutableStateOf<Int?>(null) }
    var bitmapPreview by remember { mutableStateOf<Bitmap?>(null) }
    var previewLugarId by rememberSaveable { mutableStateOf<Int?>(null) }
    var previewEtapa by rememberSaveable { mutableStateOf<String>("") }

    var isUploading by remember { mutableStateOf(false) }
    var isLoadingDetalle by remember { mutableStateOf(false) }
    var isGpsCargando by remember { mutableStateOf(false) }
    var serverErrorDetails by remember { mutableStateOf("") }
    var mostrarExitoDialog by remember { mutableStateOf(false) }
    var mensajeExitoDialog by remember { mutableStateOf("") }

    var refreshTrigger by remember { mutableStateOf(0) }

    var fechaCaptura by rememberSaveable { mutableStateOf("") }
    var horaCaptura by rememberSaveable { mutableStateOf("") }
    var anioCaptura by rememberSaveable { mutableStateOf("") }
    var mesCaptura by rememberSaveable { mutableStateOf("") }
    var numeroMesCaptura by rememberSaveable { mutableStateOf("") }
    var latitudCaptura by rememberSaveable { mutableStateOf("0.0") }
    var longitudCaptura by rememberSaveable { mutableStateOf("0.0") }
    var precisionCaptura by rememberSaveable { mutableStateOf("0.0") }

    var isGpsEnabled by remember { mutableStateOf(checkGpsStatusLocal(context)) }
    var isAutoTimeEnabled by remember { mutableStateOf(checkAutoTimeEnabledLocal(context)) }
    var isAirplaneModeOn by remember { mutableStateOf(checkAirplaneModeLocal(context)) }

    val isSystemReady = isGpsEnabled && isAutoTimeEnabled && !isAirplaneModeOn

    var showSecurityDialog by remember { mutableStateOf(false) }
    var securityDialogTitle by remember { mutableStateOf("") }
    var securityDialogMessage by remember { mutableStateOf("") }
    var securityDialogButtonText by remember { mutableStateOf("") }
    var securityDialogIcon by remember { mutableStateOf(Icons.Filled.Warning) }
    var securityDialogAction by remember { mutableStateOf<() -> Unit>({}) }

    fun lugarEstaBloqueado(lugar: LugarVisita): Boolean {
        val entradaHecha = sharedPrefEstados.getBoolean("visita_${idVisita}_lugar_${lugar.id}_ENTRADA", false)
        val estadoBd = lugar.estado?.uppercase(Locale.ROOT) ?: ""
        return entradaHecha ||
                estadoBd == "PROCESO" ||
                estadoBd == "EN PROCESO" ||
                estadoBd == "ENTRADA" ||
                estadoBd == "INTERMEDIO" ||
                estadoBd == "MEDIO" ||
                estadoBd == "SALIDA" ||
                estadoBd == "CULMINADO" ||
                estadoBd == "COMPLETADO" ||
                estadoBd == "NO CULMINADO"
    }

    fun ordenarLugaresCronologicamente(lista: List<LugarVisita>): List<LugarVisita> {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val sdfSlash = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
        return lista.sortedWith(Comparator { a, b ->
            val dateA = try { if (a.fecha.contains("/")) sdfSlash.parse(a.fecha) else sdf.parse(a.fecha) } catch (e: Exception) { Date(0) }
            val dateB = try { if (b.fecha.contains("/")) sdfSlash.parse(b.fecha) else sdf.parse(b.fecha) } catch (e: Exception) { Date(0) }
            (dateA ?: Date(0)).compareTo(dateB ?: Date(0))
        })
    }

    // Estados para el Asistente Interactivo de 2 Pasos (Intercambio de Fechas)
    var mostrarDialogoIntercambio by remember { mutableStateOf(false) }
    var isEnviandoIntercambio by remember { mutableStateOf(false) }

    // Estados para Observación General de Visita (observacion_visita_estado)
    var mostrarDialogoObsGeneral by remember { mutableStateOf(false) }
    var lugarSeleccionadoParaObs by remember { mutableStateOf<LugarVisita?>(null) }
    var textoObsEstado by remember { mutableStateOf("") }
    var isEnviandoObsGeneral by remember { mutableStateOf(false) }

    val motivosLista = remember {
        listOf(
            "a) Condiciones Climatológicas / Lluvias Intensas",
            "b) Institución Educativa Cerrada / Sin Atención",
            "c) Solicitud de Reprogramación por la Institución",
            "d) Problemas de Transporte / Inaccesibilidad de Vía"
        )
    }

    fun evaluarYSincronizarPlanPadre(lista: List<LugarVisita>) {
        if (lista.isEmpty()) return

        val todosTerminados = lista.all { lugar ->
            val salidaHecha = sharedPrefEstados.getBoolean("visita_${idVisita}_lugar_${lugar.id}_SALIDA", false)
            val estadoBd = lugar.estado?.uppercase(Locale.ROOT) ?: ""
            salidaHecha || estadoBd == "CULMINADO" || estadoBd == "COMPLETADO" || estadoBd == "NO CULMINADO"
        }

        val algunEnProceso = lista.any { lugar ->
            val entradaHecha = sharedPrefEstados.getBoolean("visita_${idVisita}_lugar_${lugar.id}_ENTRADA", false)
            val estadoBd = lugar.estado?.uppercase(Locale.ROOT) ?: ""
            entradaHecha || estadoBd == "PROCESO" || estadoBd == "EN PROCESO"
        }

        val nuevoEstadoLocal = if (todosTerminados) {
            "FINALIZADA"
        } else if (algunEnProceso) {
            "EN PROCESO"
        } else {
            "PENDIENTE"
        }

        sharedPrefEstados.edit().putString("visita_$idVisita", nuevoEstadoLocal).apply()

        if (todosTerminados && isOnline && tokenGuardado.isNotEmpty()) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    idVisita.toIntOrNull()?.let { planIdInt ->
                        RetrofitClient.apiService.planFinalizado("Bearer $tokenGuardado", planIdInt)
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    val cargarDetalle = {
        coroutineScope.launch {
            if (tokenGuardado.isNotEmpty()) {
                isLoadingDetalle = true
                try {
                    val response = RetrofitClient.apiService.getDetalleVisita(planId = idVisita, token = "Bearer $tokenGuardado")
                    if (response.isSuccessful && response.body() != null) {
                        val listaApi = response.body()!!

                        val evidenciasPendientes = visitaDao.obtenerEvidenciasPendientes()
                        val lugaresProtegidos = evidenciasPendientes.map { it.lugaresVisitasId }.toSet()

                        val lugaresVencidos = listaApi.filter {
                            getFechaStatus(it.fecha) == "PASADA" &&
                                    it.estado?.uppercase(Locale.ROOT) != "NO CULMINADO" &&
                                    it.estado?.uppercase(Locale.ROOT) != "CULMINADO" &&
                                    it.estado?.uppercase(Locale.ROOT) != "COMPLETADO" &&
                                    !lugaresProtegidos.contains(it.id.toString())
                        }.map { it.id }

                        if (lugaresVencidos.isNotEmpty()) {
                            try {
                                RetrofitClient.apiService.marcarLugaresVencidos("Bearer $tokenGuardado", lugaresVencidos)
                                val listaActualizada = listaApi.map { lugar ->
                                    if (lugaresVencidos.contains(lugar.id)) lugar.copy(estado = "NO CULMINADO") else lugar
                                }
                                lugaresVisita = ordenarLugaresCronologicamente(listaActualizada)
                            } catch (e: Exception) {
                                lugaresVisita = ordenarLugaresCronologicamente(listaApi)
                            }
                        } else {
                            lugaresVisita = ordenarLugaresCronologicamente(listaApi)
                        }

                        sharedPrefCache.edit().putString("detalle_${idVisita}", gson.toJson(lugaresVisita)).apply()
                        evaluarYSincronizarPlanPadre(lugaresVisita)
                    }
                } catch (e: Exception) {
                    if (lugaresVisita.isEmpty()) errorDetalle = "Sin conexión. Mostrando vista local si existe."
                } finally {
                    isLoadingDetalle = false
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isGpsEnabled = checkGpsStatusLocal(context)
                isAutoTimeEnabled = checkAutoTimeEnabledLocal(context)
                isAirplaneModeOn = checkAirplaneModeLocal(context)
                cargarDetalle()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(tokenGuardado) {
        val jsonOffline = sharedPrefCache.getString("detalle_${idVisita}", null)
        if (!jsonOffline.isNullOrEmpty()) {
            try {
                val type = object : TypeToken<List<LugarVisita>>() {}.type
                lugaresVisita = gson.fromJson(jsonOffline, type)
            } catch (e: Exception) {}
        }
        if (tokenGuardado.isNotEmpty() && lugaresVisita.isEmpty()) {
            cargarDetalle()
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap != null) {
            bitmapPreview = bitmap
            val now = Date()
            val localeEs = Locale("es", "ES")

            fechaCaptura = SimpleDateFormat("yyyy-MM-dd", localeEs).format(now)
            horaCaptura = SimpleDateFormat("HH:mm:ss", localeEs).format(now)
            anioCaptura = SimpleDateFormat("yyyy", localeEs).format(now)
            mesCaptura = SimpleDateFormat("MMMM", localeEs).format(now).uppercase(localeEs)
            numeroMesCaptura = SimpleDateFormat("M", localeEs).format(now)

            if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                isGpsCargando = true
                var gpsResuelto = false

                fusedLocationClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                    .addOnSuccessListener { location ->
                        if (!gpsResuelto) {
                            gpsResuelto = true
                            if (location != null) {
                                latitudCaptura = location.latitude.toString()
                                longitudCaptura = location.longitude.toString()
                                precisionCaptura = location.accuracy.toString()
                            } else {
                                latitudCaptura = "0.0"; longitudCaptura = "0.0"; precisionCaptura = "0.0"
                            }
                            isGpsCargando = false
                        }
                    }
                    .addOnFailureListener {
                        if (!gpsResuelto) {
                            gpsResuelto = true
                            latitudCaptura = "0.0"; longitudCaptura = "0.0"; precisionCaptura = "0.0"
                            isGpsCargando = false
                        }
                    }

                coroutineScope.launch {
                    kotlinx.coroutines.delay(7000L)
                    if (!gpsResuelto) {
                        gpsResuelto = true
                        fusedLocationClient.lastLocation.addOnSuccessListener { lastLoc ->
                            if (lastLoc != null) {
                                latitudCaptura = lastLoc.latitude.toString()
                                longitudCaptura = lastLoc.longitude.toString()
                                precisionCaptura = lastLoc.accuracy.toString()
                            } else {
                                latitudCaptura = "0.0"; longitudCaptura = "0.0"; precisionCaptura = "0.0"
                            }
                            isGpsCargando = false
                        }.addOnFailureListener {
                            latitudCaptura = "0.0"; longitudCaptura = "0.0"; precisionCaptura = "0.0"
                            isGpsCargando = false
                        }
                    }
                }

            } else {
                latitudCaptura = "0.0"; longitudCaptura = "0.0"; precisionCaptura = "0.0"
                isGpsCargando = false
            }
        } else {
            bitmapPreview = null
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] ?: false
        val locationGranted = permissions[Manifest.permission.ACCESS_FINE_LOCATION] ?: false
        if (cameraGranted && locationGranted) {
            cameraLauncher.launch()
        } else {
            showSecurityDialog = true
            securityDialogTitle = "Permisos Denegados"
            securityDialogMessage = "Para registrar la evidencia de manera segura, debes permitir el acceso a la Cámara y la Ubicación. Por favor, actívalos manualmente."
            securityDialogButtonText = "IR A AJUSTES"
            securityDialogIcon = Icons.Filled.Security
            securityDialogAction = {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply { data = Uri.fromParts("package", context.packageName, null) })
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = GrisFondoApp) {
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {

            // HEADER CON BOTÓN DISIMULADO DE INTERCAMBIO (Solo cuando hay >= 2 visitas)
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp),
                shadowElevation = 8.dp,
                color = AzulPrincipal
            ) {
                Box(modifier = Modifier.padding(top = 48.dp, bottom = 24.dp, start = 20.dp, end = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { navController.popBackStack() },
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.22f), CircleShape)
                                .size(44.dp)
                        ) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = "Volver", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Registro de Evidencias",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = if (isCompactWidth) 12.sp else 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = nombrePlanLimpio,
                                color = Color.White,
                                fontSize = if (isCompactWidth) 17.sp else 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                letterSpacing = (-0.4).sp
                            )
                        }

                        val estadoPlanLocal = sharedPrefEstados.getString("visita_$idVisita", "")
                        val esPlanFinalizadoOHistorial = estadoPlanLocal == "FINALIZADA" || estadoPlanLocal == "FINALIZADO" || estadoPlanLocal == "COMPLETADO"

                        if (lugaresVisita.size >= 2 && !esPlanFinalizadoOHistorial) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                onClick = { mostrarDialogoIntercambio = true },
                                color = Color.White.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.35f)),
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.clip(RoundedCornerShape(50))
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        horizontal = if (isCompactWidth) 10.dp else 13.dp,
                                        vertical = 8.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapVert,
                                        contentDescription = "Intercambiar Fechas",
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(5.dp))
                                    Text(
                                        text = "Intercambiar",
                                        color = Color.White,
                                        fontSize = if (isCompactWidth) 11.sp else 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.2.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {

                if (isLoadingDetalle && lugaresVisita.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = AzulPrincipal, strokeWidth = 4.dp, modifier = Modifier.size(48.dp))
                    }
                } else if (errorDetalle.isNotEmpty() && lugaresVisita.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(errorDetalle, color = Color.Red, fontWeight = FontWeight.Bold)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.widthIn(max = 700.dp).fillMaxSize(),
                        contentPadding = PaddingValues(top = 24.dp, bottom = 40.dp, start = 24.dp, end = 24.dp)
                    ) {

                        item {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                AnimatedVisibility(visible = !isOnline) {
                                    Surface(color = Color(0xFFFFEBEE), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
                                        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                                            Icon(Icons.Filled.CloudOff, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(24.dp))
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(text = "MODO SIN CONEXIÓN ACTIVADO", color = Color(0xFFD32F2F), fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, letterSpacing = 0.5.sp)
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            if (!isSystemReady) {
                                ElevatedCard(modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp), shape = RoundedCornerShape(16.dp), colors = CardDefaults.elevatedCardColors(containerColor = Color(0xFFFFEBEE)), elevation = CardDefaults.elevatedCardElevation(defaultElevation = 0.dp)) {
                                    Column(modifier = Modifier.padding(20.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Filled.Warning, null, tint = Color(0xFFD32F2F))
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text("ALERTA DE SEGURIDAD", fontWeight = FontWeight.ExtraBold, color = Color(0xFFD32F2F), fontSize = 15.sp)
                                        }
                                        Spacer(modifier = Modifier.height(12.dp))
                                        if (isAirplaneModeOn) {
                                            Text("El Modo Avión está activado. Cámara bloqueada.", color = Color.DarkGray, fontSize = 13.sp)
                                        } else if (!isAutoTimeEnabled) {
                                            Text("La Hora Automática está apagada. Cámara bloqueada.", color = Color.DarkGray, fontSize = 13.sp)
                                        } else if (!isGpsEnabled) {
                                            Text("El GPS está apagado. Cámara bloqueada.", color = Color.DarkGray, fontSize = 13.sp)
                                        }
                                    }
                                }
                            }
                        }

                        items(lugaresVisita) { lugar ->
                            DiaAccordionItem(
                                lugar = lugar,
                                idVisita = idVisita,
                                isExpanded = diaExpandidoId == lugar.id,
                                onToggleExpand = {
                                    bitmapPreview = null
                                    diaExpandidoId = if (diaExpandidoId == lugar.id) null else lugar.id
                                },
                                isSystemReady = isSystemReady,
                                context = context,
                                bitmapPreview = if (previewLugarId == lugar.id) bitmapPreview else null,
                                previewEtapa = previewEtapa,
                                fechaCaptura = fechaCaptura,
                                horaCaptura = horaCaptura,
                                isUploading = isUploading,
                                isGpsCargando = isGpsCargando,
                                latitudCaptura = latitudCaptura,
                                longitudCaptura = longitudCaptura,
                                isOnline = isOnline,
                                refreshTrigger = refreshTrigger,
                                onTomarFoto = { etapa ->
                                    val gpsActivo = checkGpsStatusLocal(context)
                                    val horaAutoActiva = checkAutoTimeEnabledLocal(context)
                                    val modoAvionActivo = checkAirplaneModeLocal(context)

                                    val hasCameraPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    val hasLocationPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

                                    if (!hasCameraPerm || !hasLocationPerm) {
                                        showSecurityDialog = true
                                        securityDialogTitle = "Permisos Faltantes"
                                        securityDialogMessage = "La aplicación requiere permisos de Cámara y Ubicación para registrar la evidencia."
                                        securityDialogButtonText = "PERMITIR"
                                        securityDialogIcon = Icons.Filled.Security
                                        securityDialogAction = {
                                            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION))
                                        }
                                    } else if (modoAvionActivo) {
                                        showSecurityDialog = true
                                        securityDialogTitle = "Modo Avión Detectado"
                                        securityDialogMessage = "Debes apagar el Modo Avión para poder registrar la foto correctamente y habilitar los sensores."
                                        securityDialogButtonText = "APAGAR MODO AVIÓN"
                                        securityDialogIcon = Icons.Filled.AirplanemodeActive
                                        securityDialogAction = {
                                            context.startActivity(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
                                        }
                                    } else if (!gpsActivo) {
                                        showSecurityDialog = true
                                        securityDialogTitle = "GPS Desactivado"
                                        securityDialogMessage = "El GPS de tu dispositivo se encuentra apagado. Es obligatorio encender la Ubicación para capturar la evidencia."
                                        securityDialogButtonText = "ENCENDER GPS"
                                        securityDialogIcon = Icons.Filled.LocationOff
                                        securityDialogAction = {
                                            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                                        }
                                    } else if (!horaAutoActiva) {
                                        showSecurityDialog = true
                                        securityDialogTitle = "Hora Automática"
                                        securityDialogMessage = "Por seguridad, necesitas activar la 'Hora Automática de la red' en los ajustes de tu celular."
                                        securityDialogButtonText = "ACTIVAR HORA"
                                        securityDialogIcon = Icons.Filled.TimerOff
                                        securityDialogAction = {
                                            context.startActivity(Intent(Settings.ACTION_DATE_SETTINGS))
                                        }
                                    } else {
                                        previewLugarId = lugar.id
                                        previewEtapa = etapa
                                        bitmapPreview = null
                                        cameraLauncher.launch()
                                    }
                                },
                                onGuardar = { etapa, observacionUsuario ->
                                    coroutineScope.launch {
                                        isUploading = true
                                        serverErrorDetails = ""
                                        try {
                                            val latDestino = lugar.latitud?.toDoubleOrNull()
                                            val lonDestino = lugar.longitud?.toDoubleOrNull()
                                            val latUsuario = latitudCaptura.toDoubleOrNull()
                                            val lonUsuario = longitudCaptura.toDoubleOrNull()

                                            val valorConexion = if (isOnline) "CONEXIÓN" else "SIN CONEXIÓN"
                                            var valorRango = "0"
                                            var valorDestino = "NO LLEGO AL LUGAR"
                                            var estaDentro = false

                                            if (latDestino != null && lonDestino != null && latUsuario != null && lonUsuario != null && latUsuario != 0.0) {
                                                val results = FloatArray(1)
                                                Location.distanceBetween(latDestino, lonDestino, latUsuario, lonUsuario, results)
                                                val distanciaMetros = results[0].toInt()
                                                estaDentro = distanciaMetros <= 300

                                                valorRango = distanciaMetros.toString()
                                                valorDestino = if (estaDentro) "SI LLEGO AL LUGAR" else "NO LLEGO AL LUGAR"
                                            }

                                            val textoLlegoParaMemoria = if (estaDentro) "SÍ" else "NO"

                                            val estadoVisitaReal = if (etapa.uppercase(Locale.ROOT) == "SALIDA") {
                                                val llegoE = sharedPrefEstados.getString("visita_${idVisita}_lugar_${lugar.id}_ENTRADA_llego", "SÍ")
                                                val llegoI = sharedPrefEstados.getString("visita_${idVisita}_lugar_${lugar.id}_INTERMEDIO_llego", "SÍ")

                                                if (llegoE == "NO" || llegoI == "NO" || !estaDentro) {
                                                    "NO CULMINADO"
                                                } else {
                                                    "CULMINADO"
                                                }
                                            } else {
                                                "PROCESO"
                                            }

                                            val observacionAutomatica = if (estaDentro) {
                                                "Se tomó la foto dentro del rango por $valorRango metros del lugar, Sí llegó al destino."
                                            } else {
                                                "Se tomó la foto fuera del rango por $valorRango metros del lugar, No llegó al destino."
                                            }

                                            val nombreArchivo = "visita_${idVisita}_dia_${lugar.id}_${etapa.lowercase()}.jpg"
                                            val fileFoto = bitmapToFile(context, bitmapPreview!!, nombreArchivo)

                                            if (isOnline) {
                                                val response = RetrofitClient.apiService.guardarVisita(
                                                    token = "Bearer $tokenGuardado",
                                                    planId = idVisita.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    lugaresVisitasId = lugar.id.toString().toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    estadoVisita = estadoVisitaReal.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    usuarioId = nicknameUsuario.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    estado = etapa.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    fecha = fechaCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    hora = horaCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    anio = anioCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    mes = mesCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    numeroMes = numeroMesCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    latitud = latitudCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    longitud = longitudCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    precisionGps = precisionCaptura.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    observacion = observacionAutomatica.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    observacionVisita = observacionUsuario.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    conexion = valorConexion.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    rango = valorRango.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    destino = valorDestino.toRequestBody("text/plain".toMediaTypeOrNull()),
                                                    foto = MultipartBody.Part.createFormData("foto", fileFoto.name, fileFoto.asRequestBody("image/jpeg".toMediaTypeOrNull()))
                                                )

                                                if (!response.isSuccessful) {
                                                    serverErrorDetails = "Fallo al subir evidencia. Código HTTP: ${response.code()}"
                                                    return@launch
                                                }
                                                mensajeExitoDialog = "La evidencia $etapa se subió correctamente."
                                            } else {
                                                val nuevaEvidenciaOffline = VisitaEvidenciaEntity(
                                                    planId = idVisita,
                                                    lugaresVisitasId = lugar.id.toString(),
                                                    estadoVisita = estadoVisitaReal,
                                                    usuarioId = nicknameUsuario,
                                                    estado = etapa,
                                                    fecha = fechaCaptura,
                                                    hora = horaCaptura,
                                                    anio = anioCaptura,
                                                    mes = mesCaptura,
                                                    numeroMes = numeroMesCaptura,
                                                    latitud = latitudCaptura,
                                                    longitud = longitudCaptura,
                                                    precisionGps = precisionCaptura,
                                                    observacion = observacionAutomatica,
                                                    observacionVisita = observacionUsuario,
                                                    conexion = valorConexion,
                                                    rango = valorRango,
                                                    destino = valorDestino,
                                                    rutaFotoLocal = fileFoto.absolutePath
                                                )
                                                visitaDao.insertarEvidencia(nuevaEvidenciaOffline)
                                                mensajeExitoDialog = "Modo Sin Conexión. Evidencia $etapa guardada en el dispositivo de forma segura."
                                            }

                                            sharedPrefEstados.edit()
                                                .putBoolean("visita_${idVisita}_lugar_${lugar.id}_$etapa", true)
                                                .putString("visita_${idVisita}_lugar_${lugar.id}_${etapa}_hora", horaCaptura)
                                                .putString("visita_${idVisita}_lugar_${lugar.id}_${etapa}_llego", textoLlegoParaMemoria)
                                                .putString("visita_${idVisita}_lugar_${lugar.id}_estado_final", estadoVisitaReal)
                                                .apply()

                                            evaluarYSincronizarPlanPadre(lugaresVisita)

                                            bitmapPreview = null
                                            refreshTrigger++
                                            mostrarExitoDialog = true

                                        } catch (e: Exception) {
                                            serverErrorDetails = "Problema de red o aplicación:\n\n${e.localizedMessage}"
                                        } finally {
                                            isUploading = false
                                        }
                                    }
                                },
                                onAbrirObsGeneral = { lugarObj ->
                                    lugarSeleccionadoParaObs = lugarObj
                                    textoObsEstado = lugarObj.observacion_visita_estado
                                        ?: sharedPrefEstados.getString("visita_${idVisita}_lugar_${lugarObj.id}_obs_estado", "")
                                                ?: ""
                                    mostrarDialogoObsGeneral = true
                                }
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                        }
                    }
                }
            }
        }

        if (showSecurityDialog) {
            AlertDialog(
                onDismissRequest = { showSecurityDialog = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(securityDialogIcon, contentDescription = null, tint = Color(0xFFD32F2F), modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(securityDialogTitle, color = Color(0xFFD32F2F), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
                    }
                },
                text = { Text(securityDialogMessage, fontSize = 15.sp, color = GrisTexto, lineHeight = 22.sp) },
                confirmButton = {
                    Button(
                        onClick = {
                            showSecurityDialog = false
                            securityDialogAction()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AzulPrincipal),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(securityDialogButtonText, color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showSecurityDialog = false }) {
                        Text("CANCELAR", color = Color.Gray, fontWeight = FontWeight.Bold)
                    }
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 8.dp
            )
        }

        if (mostrarExitoDialog) {
            AlertDialog(
                onDismissRequest = { },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (isOnline) Icons.Filled.CheckCircle else Icons.Filled.CloudOff, null, tint = if (isOnline) Color(0xFF4CAF50) else Color(0xFFF57C00))
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(if (isOnline) "Guardado Exitoso" else "Guardado Local", color = AsideFondo, fontWeight = FontWeight.ExtraBold)
                    }
                },
                text = { Text(mensajeExitoDialog, color = GrisTexto, fontSize = 15.sp) },
                confirmButton = {
                    Button(onClick = {
                        mostrarExitoDialog = false
                        cargarDetalle()
                    }, colors = ButtonDefaults.buttonColors(containerColor = AzulPrincipal), shape = RoundedCornerShape(12.dp)) {
                        Text("CONTINUAR", color = Color.White, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp))
                    }
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp),
                tonalElevation = 8.dp
            )
        }

        if (serverErrorDetails.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { serverErrorDetails = "" },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Error, contentDescription = null, tint = Color.Red)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Error de Conexión", color = Color.Red, fontWeight = FontWeight.ExtraBold)
                    }
                },
                text = { Text(serverErrorDetails, fontSize = 13.sp) },
                confirmButton = { TextButton(onClick = { serverErrorDetails = "" }) { Text("CERRAR", fontWeight = FontWeight.Bold) } },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // DIÁLOGO DE OBSERVACIÓN GENERAL (Conectado a api/movil/actualizarObservacionEstado)
        if (mostrarDialogoObsGeneral && lugarSeleccionadoParaObs != null) {
            val lugarObs = lugarSeleccionadoParaObs!!
            AlertDialog(
                onDismissRequest = { if (!isEnviandoObsGeneral) mostrarDialogoObsGeneral = false },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.EditNote, contentDescription = null, tint = AzulPrincipal, modifier = Modifier.size(26.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Observación General", fontWeight = FontWeight.Bold, color = AsideFondo, fontSize = 18.sp)
                    }
                },
                text = {
                    Column {
                        Text(
                            text = "Lugar: ${lugarObs.lugares}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AsideFondo
                        )
                        Text(
                            text = "Ingrese la justificación u observación del motivo por el que no completó o no llegó a la institución:",
                            fontSize = 12.sp,
                            color = GrisTexto,
                            modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                        )
                        OutlinedTextField(
                            value = textoObsEstado,
                            onValueChange = { textoObsEstado = it },
                            enabled = !isEnviandoObsGeneral,
                            placeholder = { Text("Escriba su justificación...", fontSize = 13.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp),
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val obsLimpia = textoObsEstado.trim()
                            if (obsLimpia.isEmpty()) {
                                Toast.makeText(context, "Escribe una justificación antes de guardar.", Toast.LENGTH_SHORT).show()
                                return@Button
                            }

                            if (!isOnline || tokenGuardado.isEmpty()) {
                                sharedPrefEstados.edit()
                                    .putString("visita_${idVisita}_lugar_${lugarObs.id}_obs_estado", obsLimpia)
                                    .apply()

                                val listaActualizada = lugaresVisita.map {
                                    if (it.id == lugarObs.id) it.copy(observacion_visita_estado = obsLimpia) else it
                                }

                                lugaresVisita = ordenarLugaresCronologicamente(listaActualizada)
                                sharedPrefCache.edit()
                                    .putString("detalle_${idVisita}", gson.toJson(lugaresVisita))
                                    .apply()

                                mostrarDialogoObsGeneral = false
                                mensajeExitoDialog = "Modo Sin Conexión: Observación general registrada localmente en el dispositivo."
                                mostrarExitoDialog = true
                            } else {
                                coroutineScope.launch(Dispatchers.IO) {
                                    withContext(Dispatchers.Main) { isEnviandoObsGeneral = true }
                                    try {
                                        val request = ObservacionEstadoRequest(
                                            lugares_visitas_id = lugarObs.id,
                                            observacion_visita_estado = obsLimpia
                                        )

                                        val response = RetrofitClient.apiService.actualizarObservacionEstado(
                                            token = "Bearer $tokenGuardado",
                                            request = request
                                        )

                                        if (response.isSuccessful && response.body()?.success == true) {
                                            sharedPrefEstados.edit()
                                                .putString("visita_${idVisita}_lugar_${lugarObs.id}_obs_estado", obsLimpia)
                                                .apply()

                                            val listaActualizada = lugaresVisita.map {
                                                if (it.id == lugarObs.id) it.copy(observacion_visita_estado = obsLimpia) else it
                                            }

                                            sharedPrefCache.edit()
                                                .putString("detalle_${idVisita}", gson.toJson(listaActualizada))
                                                .apply()

                                            withContext(Dispatchers.Main) {
                                                lugaresVisita = ordenarLugaresCronologicamente(listaActualizada)
                                                isEnviandoObsGeneral = false
                                                mostrarDialogoObsGeneral = false
                                                mensajeExitoDialog = response.body()?.message ?: "¡Observación general registrada exitosamente!"
                                                mostrarExitoDialog = true
                                            }
                                        } else {
                                            val mensajeError = extraerMensajeErrorLaravel(response.errorBody()?.string(), response.code())
                                            withContext(Dispatchers.Main) {
                                                isEnviandoObsGeneral = false
                                                Toast.makeText(context, mensajeError, Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    } catch (e: Exception) {
                                        withContext(Dispatchers.Main) {
                                            isEnviandoObsGeneral = false
                                            Toast.makeText(context, "Error de conexión: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        },
                        enabled = !isEnviandoObsGeneral,
                        colors = ButtonDefaults.buttonColors(containerColor = AzulPrincipal),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(
                            text = if (isEnviandoObsGeneral) "GUARDANDO..." else "GUARDAR",
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { mostrarDialogoObsGeneral = false },
                        enabled = !isEnviandoObsGeneral
                    ) {
                        Text("CANCELAR", color = GrisTexto)
                    }
                },
                containerColor = Color.White,
                shape = RoundedCornerShape(20.dp)
            )
        }

        // ASISTENTE INTERACTIVO DE 2 PASOS CON DRAG & DROP VERTICAL (Conectado a api/movil/actualizarFecha)
        if (mostrarDialogoIntercambio && lugaresVisita.size >= 2) {
            DialogoIntercambioFechas(
                lugaresOriginales = lugaresVisita,
                motivosLista = motivosLista,
                esBloqueado = { lugarEstaBloqueado(it) },
                isEnviando = isEnviandoIntercambio,
                onDismiss = {
                    if (!isEnviandoIntercambio) {
                        mostrarDialogoIntercambio = false
                    }
                },
                onConfirmar = { nuevoOrden, motivoFinal, observacionTexto ->
                    val planIdInt = idVisita.toIntOrNull()
                    val fechasSlots = lugaresVisita.map { it.fecha }
                    val fechaHoy = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
                    val obsFinal = "$motivoFinal - ${observacionTexto.trim()}"

                    val listaCambios = nuevoOrden.mapIndexedNotNull { pos, lugarTemp ->
                        val nuevaFechaPos = fechasSlots[pos]
                        if (lugarTemp.fecha != nuevaFechaPos) {
                            CambioFechaItem(
                                lugares_visitas_id = lugarTemp.id,
                                fecha = normalizarFechaApi(nuevaFechaPos),
                                fecha_interrupcion = normalizarFechaApi(lugarTemp.fecha)
                            )
                        } else null
                    }

                    if (planIdInt == null) {
                        Toast.makeText(context, "ID de plan inválido.", Toast.LENGTH_SHORT).show()
                    } else if (listaCambios.size < 2) {
                        Toast.makeText(context, "Debes intercambiar al menos 2 visitas con fechas distintas.", Toast.LENGTH_SHORT).show()
                    } else if (!isOnline || tokenGuardado.isEmpty()) {
                        // MODO SIN CONEXIÓN: reprogramar localmente
                        val nuevaListaActualizada = nuevoOrden.mapIndexed { pos, lugarTemp ->
                            val nuevaFechaPos = fechasSlots[pos]
                            val cambioOcurrio = lugarTemp.fecha != nuevaFechaPos
                            lugarTemp.copy(
                                fecha = nuevaFechaPos,
                                fecha_interrupcion = if (cambioOcurrio) lugarTemp.fecha else lugarTemp.fecha_interrupcion,
                                observacion_visita_fecha = if (cambioOcurrio) obsFinal else lugarTemp.observacion_visita_fecha
                            )
                        }

                        val listaOrdenada = ordenarLugaresCronologicamente(nuevaListaActualizada)

                        sharedPrefCache.edit()
                            .putString("detalle_${idVisita}", gson.toJson(listaOrdenada))
                            .apply()

                        lugaresVisita = listaOrdenada
                        mostrarDialogoIntercambio = false
                        evaluarYSincronizarPlanPadre(listaOrdenada)
                        mensajeExitoDialog = "Modo Sin Conexión: Fechas de visita reprogramadas y guardadas localmente en tu dispositivo."
                        mostrarExitoDialog = true
                    } else {
                        coroutineScope.launch(Dispatchers.IO) {
                            withContext(Dispatchers.Main) { isEnviandoIntercambio = true }
                            try {
                                val request = IntercambiarFechasRequest(
                                    plan_id = planIdInt,
                                    fecha_interrupcion = fechaHoy,
                                    observacion_visita_fecha = obsFinal,
                                    cambios = listaCambios
                                )

                                val response = RetrofitClient.apiService.actualizarFecha(
                                    token = "Bearer $tokenGuardado",
                                    request = request
                                )

                                if (response.isSuccessful && response.body()?.success == true) {
                                    val nuevaListaActualizada = nuevoOrden.mapIndexed { pos, lugarTemp ->
                                        val nuevaFechaPos = fechasSlots[pos]
                                        val cambioOcurrio = lugarTemp.fecha != nuevaFechaPos
                                        lugarTemp.copy(
                                            fecha = nuevaFechaPos,
                                            fecha_interrupcion = if (cambioOcurrio) lugarTemp.fecha else lugarTemp.fecha_interrupcion,
                                            observacion_visita_fecha = if (cambioOcurrio) obsFinal else lugarTemp.observacion_visita_fecha
                                        )
                                    }

                                    val listaOrdenada = ordenarLugaresCronologicamente(nuevaListaActualizada)

                                    sharedPrefCache.edit()
                                        .putString("detalle_${idVisita}", gson.toJson(listaOrdenada))
                                        .apply()

                                    withContext(Dispatchers.Main) {
                                        lugaresVisita = listaOrdenada
                                        isEnviandoIntercambio = false
                                        mostrarDialogoIntercambio = false
                                        evaluarYSincronizarPlanPadre(listaOrdenada)
                                        mensajeExitoDialog = response.body()?.message ?: "¡Fechas de visita reprogramadas e intercambiadas correctamente!"
                                        mostrarExitoDialog = true
                                    }
                                } else {
                                    val mensajeError = extraerMensajeErrorLaravel(response.errorBody()?.string(), response.code())
                                    withContext(Dispatchers.Main) {
                                        isEnviandoIntercambio = false
                                        Toast.makeText(context, mensajeError, Toast.LENGTH_LONG).show()
                                    }
                                }
                            } catch (e: Exception) {
                                withContext(Dispatchers.Main) {
                                    isEnviandoIntercambio = false
                                    Toast.makeText(context, "Error al actualizar fechas: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun DialogoIntercambioFechas(
    lugaresOriginales: List<LugarVisita>,
    motivosLista: List<String>,
    esBloqueado: (LugarVisita) -> Boolean,
    isEnviando: Boolean,
    onDismiss: () -> Unit,
    onConfirmar: (nuevoOrden: List<LugarVisita>, motivo: String, observacion: String) -> Unit
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current

    val isTablet = configuration.screenWidthDp >= 600
    val isLandscapeCompact = configuration.screenHeightDp < 500
    val maxDialogHeight = (configuration.screenHeightDp * 0.88f).dp

    var pasoActual by remember { mutableIntStateOf(1) }
    var listaOrdenTemp by remember(lugaresOriginales) { mutableStateOf(lugaresOriginales.toList()) }
    var motivoSeleccionado by remember { mutableStateOf(motivosLista.first()) }
    var observacionText by remember { mutableStateOf("") }

    // Estados del Drag & Drop
    var draggedItemId by remember { mutableStateOf<Int?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    val itemHeights = remember { mutableStateMapOf<Int, Int>() }
    val spacingPx = with(density) { 10.dp.toPx() }

    val currentLista by rememberUpdatedState(listaOrdenTemp)
    val currentEsBloqueado by rememberUpdatedState(esBloqueado)

    val fechasSlots = remember(lugaresOriginales) { lugaresOriginales.map { it.fecha } }
    val cantidadDesbloqueados = remember(lugaresOriginales) { lugaresOriginales.count { !esBloqueado(it) } }
    val hayCambios = remember(listaOrdenTemp, lugaresOriginales) {
        listaOrdenTemp.indices.any { listaOrdenTemp[it].id != lugaresOriginales[it].id }
    }

    fun procesarDesplazamientoDrag(itemId: Int, deltaY: Float) {
        dragOffsetY += deltaY
        val lista = currentLista
        val currentIndex = lista.indexOfFirst { it.id == itemId }
        if (currentIndex == -1) return

        if (dragOffsetY > 0f) {
            val targetIndex = (currentIndex + 1 until lista.size)
                .firstOrNull { !currentEsBloqueado(lista[it]) } ?: return

            var distToTarget = 0f
            for (k in (currentIndex + 1)..targetIndex) {
                distToTarget += (itemHeights[lista[k].id] ?: 140) + spacingPx
            }
            val targetHeight = (itemHeights[lista[targetIndex].id] ?: 140).toFloat()
            val threshold = (distToTarget - targetHeight * 0.45f).coerceAtLeast(24f)

            if (dragOffsetY >= threshold) {
                val mutable = lista.toMutableList()
                val tmp = mutable[currentIndex]
                mutable[currentIndex] = mutable[targetIndex]
                mutable[targetIndex] = tmp
                listaOrdenTemp = mutable
                dragOffsetY -= distToTarget
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        } else if (dragOffsetY < 0f) {
            val targetIndex = (currentIndex - 1 downTo 0)
                .firstOrNull { !currentEsBloqueado(lista[it]) } ?: return

            var distToTarget = 0f
            for (k in targetIndex until currentIndex) {
                distToTarget += (itemHeights[lista[k].id] ?: 140) + spacingPx
            }
            val targetHeight = (itemHeights[lista[targetIndex].id] ?: 140).toFloat()
            val threshold = (distToTarget - targetHeight * 0.45f).coerceAtLeast(24f)

            if (-dragOffsetY >= threshold) {
                val mutable = lista.toMutableList()
                val tmp = mutable[currentIndex]
                mutable[currentIndex] = mutable[targetIndex]
                mutable[targetIndex] = tmp
                listaOrdenTemp = mutable
                dragOffsetY += distToTarget
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isEnviando) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !isEnviando,
            dismissOnClickOutside = !isEnviando
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(if (isTablet) 0.72f else 0.93f)
                .widthIn(max = 560.dp)
                .heightIn(max = maxDialogHeight),
            shape = RoundedCornerShape(28.dp),
            color = Color.White,
            shadowElevation = 16.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {

                // CABECERA DEL ASISTENTE
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AzulPrincipal)
                        .padding(
                            horizontal = 20.dp,
                            vertical = if (isLandscapeCompact) 12.dp else 18.dp
                        )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(Color.White.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (pasoActual == 1) Icons.Filled.SwapVert else Icons.Filled.FactCheck,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (pasoActual == 1) "Reordenar Fechas" else "Confirmar Reprogramación",
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = if (isTablet) 19.sp else 17.sp
                            )
                            Text(
                                text = if (pasoActual == 1) "Paso 1 de 2 · Desliza para intercambiar" else "Paso 2 de 2 · Selecciona el motivo",
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = if (isTablet) 13.sp else 12.sp
                            )
                        }
                        IconButton(
                            onClick = { if (!isEnviando) onDismiss() },
                            enabled = !isEnviando,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Cerrar", tint = Color.White)
                        }
                    }
                }

                // BARRA INDICADORA DE PASOS (STEPPER)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF4F7FB))
                        .padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StepPill(
                        numero = "1",
                        etiqueta = "Ordenar",
                        activo = pasoActual == 1,
                        completado = pasoActual > 1
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(2.dp)
                            .padding(horizontal = 10.dp)
                            .background(if (pasoActual > 1) Color(0xFF2E7D32) else Color(0xFFD0D7E2))
                    )
                    StepPill(
                        numero = "2",
                        etiqueta = "Motivo",
                        activo = pasoActual == 2,
                        completado = false
                    )
                }

                // CUERPO DESPLAZABLE
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState(), enabled = draggedItemId == null)
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    if (pasoActual == 1) {
                        Surface(
                            color = if (cantidadDesbloqueados < 2) Color(0xFFFFEBEE) else AzulPrincipal.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (cantidadDesbloqueados < 2) Icons.Filled.Lock else Icons.Filled.TouchApp,
                                    contentDescription = null,
                                    tint = if (cantidadDesbloqueados < 2) Color(0xFFD32F2F) else AzulPrincipal,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = if (cantidadDesbloqueados < 2) {
                                        "Se requieren al menos 2 visitas pendientes para poder intercambiar fechas. Las visitas en proceso están bloqueadas."
                                    } else {
                                        "Desliza desde el ícono (⋮⋮) o mantén presionada una visita para cambiar su fecha."
                                    },
                                    fontSize = if (isTablet) 13.sp else 12.sp,
                                    color = if (cantidadDesbloqueados < 2) Color(0xFFC62828) else AsideFondo,
                                    lineHeight = 17.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            listaOrdenTemp.forEachIndexed { pos, lugarTemp ->
                                key(lugarTemp.id) {
                                    val isBloqueado = esBloqueado(lugarTemp)
                                    val fechaNuevaSlot = fechasSlots[pos]
                                    val cambioDeFecha = lugarTemp.fecha != fechaNuevaSlot
                                    val isDragging = draggedItemId == lugarTemp.id

                                    val scale by animateFloatAsState(
                                        targetValue = if (isDragging) 1.03f else 1f,
                                        label = "dragScale"
                                    )
                                    val elevation by animateDpAsState(
                                        targetValue = if (isDragging) 12.dp else if (cambioDeFecha) 4.dp else 2.dp,
                                        label = "dragElevation"
                                    )
                                    val borderColor by animateColorAsState(
                                        targetValue = when {
                                            isDragging -> AzulPrincipal
                                            isBloqueado -> Color(0xFFFFCDD2)
                                            cambioDeFecha -> AzulPrincipal.copy(alpha = 0.6f)
                                            else -> Color(0xFFE2E8F0)
                                        },
                                        label = "borderColor"
                                    )

                                    ElevatedCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .zIndex(if (isDragging) 10f else 0f)
                                            .onGloballyPositioned { coords ->
                                                itemHeights[lugarTemp.id] = coords.size.height
                                            }
                                            .graphicsLayer {
                                                translationY = if (isDragging) dragOffsetY else 0f
                                                scaleX = scale
                                                scaleY = scale
                                            },
                                        shape = RoundedCornerShape(16.dp),
                                        colors = CardDefaults.elevatedCardColors(
                                            containerColor = when {
                                                isDragging -> Color(0xFFF0F7FF)
                                                isBloqueado -> Color(0xFFFFF5F5)
                                                cambioDeFecha -> Color(0xFFF5F9FF)
                                                else -> Color.White
                                            }
                                        ),
                                        elevation = CardDefaults.elevatedCardElevation(defaultElevation = elevation)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .border(
                                                    width = if (isDragging || cambioDeFecha) 1.5.dp else 1.dp,
                                                    color = borderColor,
                                                    shape = RoundedCornerShape(16.dp)
                                                )
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .then(
                                                        if (!isBloqueado && cantidadDesbloqueados >= 2) {
                                                            Modifier.pointerInput(lugarTemp.id) {
                                                                detectDragGesturesAfterLongPress(
                                                                    onDragStart = {
                                                                        draggedItemId = lugarTemp.id
                                                                        dragOffsetY = 0f
                                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    },
                                                                    onDrag = { change, dragAmount ->
                                                                        change.consume()
                                                                        procesarDesplazamientoDrag(lugarTemp.id, dragAmount.y)
                                                                    },
                                                                    onDragEnd = {
                                                                        draggedItemId = null
                                                                        dragOffsetY = 0f
                                                                    },
                                                                    onDragCancel = {
                                                                        draggedItemId = null
                                                                        dragOffsetY = 0f
                                                                    }
                                                                )
                                                            }
                                                        } else Modifier
                                                    ),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .background(
                                                            when {
                                                                isBloqueado -> Color(0xFFD32F2F)
                                                                cambioDeFecha -> AzulPrincipal
                                                                else -> AsideFondo.copy(alpha = 0.85f)
                                                            },
                                                            CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${pos + 1}",
                                                        color = Color.White,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 14.sp
                                                    )
                                                }

                                                Spacer(modifier = Modifier.width(12.dp))

                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = lugarTemp.lugares,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = if (isTablet) 15.sp else 14.sp,
                                                        color = if (isBloqueado) GrisTexto else AsideFondo,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        lineHeight = 18.sp
                                                    )

                                                    Spacer(modifier = Modifier.height(6.dp))

                                                    if (cambioDeFecha) {
                                                        Surface(
                                                            color = AzulPrincipal.copy(alpha = 0.14f),
                                                            shape = RoundedCornerShape(8.dp)
                                                        ) {
                                                            Row(
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                verticalAlignment = Alignment.CenterVertically
                                                            ) {
                                                                Icon(
                                                                    Icons.Filled.EventRepeat,
                                                                    contentDescription = null,
                                                                    tint = AzulPrincipal,
                                                                    modifier = Modifier.size(13.dp)
                                                                )
                                                                Spacer(modifier = Modifier.width(4.dp))
                                                                Text(
                                                                    text = "${lugarTemp.fecha} ➔ $fechaNuevaSlot",
                                                                    fontSize = 11.sp,
                                                                    fontWeight = FontWeight.ExtraBold,
                                                                    color = AzulPrincipal
                                                                )
                                                            }
                                                        }
                                                    } else {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(
                                                                Icons.Filled.DateRange,
                                                                contentDescription = null,
                                                                tint = GrisTexto,
                                                                modifier = Modifier.size(13.dp)
                                                            )
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(
                                                                text = "Fecha: $fechaNuevaSlot",
                                                                fontSize = 12.sp,
                                                                color = GrisTexto,
                                                                fontWeight = FontWeight.Medium
                                                            )
                                                        }
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(8.dp))

                                            if (isBloqueado) {
                                                Surface(
                                                    color = Color(0xFFFFEBEE),
                                                    shape = RoundedCornerShape(10.dp)
                                                ) {
                                                    Column(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Filled.Lock,
                                                            contentDescription = "Bloqueado",
                                                            tint = Color(0xFFD32F2F),
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = "Fijo",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = Color(0xFFD32F2F)
                                                        )
                                                    }
                                                }
                                            } else {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(
                                                            if (isDragging) AzulPrincipal
                                                            else AzulPrincipal.copy(alpha = 0.10f)
                                                        )
                                                        .then(
                                                            if (cantidadDesbloqueados >= 2) {
                                                                Modifier.pointerInput(lugarTemp.id) {
                                                                    detectDragGestures(
                                                                        onDragStart = {
                                                                            draggedItemId = lugarTemp.id
                                                                            dragOffsetY = 0f
                                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                        },
                                                                        onDrag = { change, dragAmount ->
                                                                            change.consume()
                                                                            procesarDesplazamientoDrag(lugarTemp.id, dragAmount.y)
                                                                        },
                                                                        onDragEnd = {
                                                                            draggedItemId = null
                                                                            dragOffsetY = 0f
                                                                        },
                                                                        onDragCancel = {
                                                                            draggedItemId = null
                                                                            dragOffsetY = 0f
                                                                        }
                                                                    )
                                                                }
                                                            } else Modifier
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.DragIndicator,
                                                        contentDescription = "Deslizar para reordenar",
                                                        tint = if (isDragging) Color.White else AzulPrincipal,
                                                        modifier = Modifier.size(24.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (!hayCambios && cantidadDesbloqueados >= 2) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Aún no realizaste ningún cambio de orden.",
                                fontSize = 12.sp,
                                color = GrisTexto,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    } else {
                        Surface(
                            color = Color(0xFFF4F7FB),
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Resumen de Fechas a Intercambiar",
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp,
                                    color = AsideFondo
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                listaOrdenTemp.forEachIndexed { pos, lugarTemp ->
                                    val fechaNueva = fechasSlots[pos]
                                    if (lugarTemp.fecha != fechaNueva) {
                                        Row(
                                            modifier = Modifier.padding(vertical = 3.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                Icons.Filled.SwapHoriz,
                                                contentDescription = null,
                                                tint = AzulPrincipal,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "${lugarTemp.lugares}: ",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = AsideFondo,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            Text(
                                                text = "${lugarTemp.fecha} ➔ $fechaNueva",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = AzulPrincipal
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = "Seleccione el Motivo del Intercambio",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (isTablet) 14.sp else 13.sp,
                            color = AsideFondo
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        motivosLista.forEach { motivo ->
                            val isSelected = motivoSeleccionado == motivo
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { motivoSeleccionado = motivo },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isSelected) AzulPrincipal.copy(alpha = 0.09f) else Color(0xFFF8FAFC),
                                border = BorderStroke(
                                    width = if (isSelected) 1.5.dp else 1.dp,
                                    color = if (isSelected) AzulPrincipal else Color(0xFFE2E8F0)
                                )
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    RadioButton(
                                        selected = isSelected,
                                        onClick = { motivoSeleccionado = motivo },
                                        colors = RadioButtonDefaults.colors(selectedColor = AzulPrincipal)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = motivo,
                                        fontSize = if (isTablet) 13.sp else 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) AzulPrincipal else AsideFondo,
                                        lineHeight = 17.sp
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Justificación / Observación Adicional",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (isTablet) 14.sp else 13.sp,
                            color = AsideFondo
                        )
                        Spacer(modifier = Modifier.height(6.dp))

                        OutlinedTextField(
                            value = observacionText,
                            onValueChange = { observacionText = it },
                            placeholder = { Text("Detalle brevemente el motivo del cambio...", fontSize = 13.sp) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(if (isLandscapeCompact) 80.dp else 100.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = AzulPrincipal,
                                unfocusedBorderColor = GrisTexto.copy(alpha = 0.3f)
                            )
                        )
                    }
                }

                // PIE DE ACCIONES FIJO
                Divider(color = Color(0xFFE2E8F0))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pasoActual == 1) {
                        TextButton(
                            onClick = onDismiss,
                            enabled = !isEnviando
                        ) {
                            Text("CANCELAR", color = GrisTexto, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = { pasoActual = 2 },
                            enabled = hayCambios && cantidadDesbloqueados >= 2,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AzulPrincipal,
                                disabledContainerColor = Color(0xFFCBD5E1)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            Text("SIGUIENTE", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.Filled.ArrowForward, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                        }
                    } else {
                        TextButton(
                            onClick = { pasoActual = 1 },
                            enabled = !isEnviando
                        ) {
                            Icon(Icons.Filled.ArrowBack, contentDescription = null, tint = AzulPrincipal, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("ANTERIOR", color = AzulPrincipal, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                if (observacionText.isBlank()) {
                                    Toast.makeText(context, "Ingrese una observación para justificar el intercambio", Toast.LENGTH_SHORT).show()
                                } else {
                                    onConfirmar(listaOrdenTemp, motivoSeleccionado, observacionText)
                                }
                            },
                            enabled = !isEnviando,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2E7D32)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
                        ) {
                            if (isEnviando) {
                                CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("GUARDANDO...", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            } else {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("CONFIRMAR", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepPill(
    numero: String,
    etiqueta: String,
    activo: Boolean,
    completado: Boolean
) {
    val colorFondo = when {
        completado -> Color(0xFF2E7D32)
        activo -> AzulPrincipal
        else -> Color(0xFFCBD5E1)
    }
    val colorTexto = when {
        completado -> Color(0xFF2E7D32)
        activo -> AsideFondo
        else -> GrisTexto
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(colorFondo, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (completado) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
            } else {
                Text(numero, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = etiqueta,
            color = colorTexto,
            fontSize = 12.sp,
            fontWeight = if (activo || completado) FontWeight.ExtraBold else FontWeight.Medium
        )
    }
}

@Composable
fun DiaAccordionItem(
    lugar: LugarVisita, idVisita: String, isExpanded: Boolean, onToggleExpand: () -> Unit,
    isSystemReady: Boolean, context: Context,
    bitmapPreview: Bitmap?, previewEtapa: String, fechaCaptura: String, horaCaptura: String,
    isUploading: Boolean, isGpsCargando: Boolean, latitudCaptura: String, longitudCaptura: String, isOnline: Boolean,
    refreshTrigger: Int,
    onTomarFoto: (String) -> Unit, onGuardar: (String, String) -> Unit,
    onAbrirObsGeneral: (LugarVisita) -> Unit
) {
    val sharedPref = context.getSharedPreferences("EstadoVisitas", Context.MODE_PRIVATE)

    remember(refreshTrigger) { refreshTrigger }

    val estadoBackend = lugar.estado?.uppercase(Locale.ROOT) ?: "PENDIENTE"

    val pesoBackend = when (estadoBackend) {
        "COMPLETADO", "SALIDA", "CULMINADO", "FINALIZÓ", "CULMINO" -> 3
        "INTERMEDIO", "MEDIO" -> 2
        "ENTRADA", "PROGRESO", "PROCESO" -> 1
        else -> 0
    }

    val entradaGuardada = sharedPref.getBoolean("visita_${idVisita}_lugar_${lugar.id}_ENTRADA", false) || pesoBackend >= 1
    val intermedioGuardado = sharedPref.getBoolean("visita_${idVisita}_lugar_${lugar.id}_INTERMEDIO", false) || sharedPref.getBoolean("visita_${idVisita}_lugar_${lugar.id}_MEDIO", false) || pesoBackend >= 2
    val salidaGuardada = sharedPref.getBoolean("visita_${idVisita}_lugar_${lugar.id}_SALIDA", false) || pesoBackend >= 3

    val horaEntrada = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_ENTRADA_hora", "") ?: ""
    val horaIntermedio = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_INTERMEDIO_hora", "") ?: sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_MEDIO_hora", "") ?: ""
    val horaSalida = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_SALIDA_hora", "") ?: ""

    val llegoEntrada = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_ENTRADA_llego", "") ?: ""
    val llegoIntermedio = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_INTERMEDIO_llego", "") ?: ""
    val llegoSalida = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_SALIDA_llego", "") ?: ""

    val estadoFinalLocal = sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_estado_final", "") ?: ""
    val esNoCulminadoLocal = estadoFinalLocal == "NO CULMINADO"

    val etapaActiva = when {
        !entradaGuardada -> "ENTRADA"
        !intermedioGuardado -> "INTERMEDIO"
        !salidaGuardada -> "SALIDA"
        else -> "COMPLETADO"
    }

    val fechaStatus = getFechaStatus(lugar.fecha)
    val isDateValid = fechaStatus == "HOY"

    val visitaStatusText: String
    val visitaStatusColor: Color

    if (etapaActiva == "COMPLETADO" && estadoBackend != "NO CULMINADO" && !esNoCulminadoLocal) {
        visitaStatusText = "CULMINADO"
        visitaStatusColor = Color(0xFF2E7D32)
    } else {
        if (fechaStatus == "PASADA" || estadoBackend == "NO CULMINADO" || esNoCulminadoLocal) {
            visitaStatusText = "NO CULMINADO"
            visitaStatusColor = Color(0xFFD32F2F)
        } else if (entradaGuardada || intermedioGuardado || salidaGuardada) {
            visitaStatusText = "EN PROCESO"
            visitaStatusColor = Color(0xFFF57C00)
        } else {
            visitaStatusText = "PENDIENTE"
            visitaStatusColor = AzulPrincipal
        }
    }

    val tieneEvidenciaTomada = entradaGuardada || intermedioGuardado || salidaGuardada
    val obsEstadoGuardada = lugar.observacion_visita_estado
        ?: sharedPref.getString("visita_${idVisita}_lugar_${lugar.id}_obs_estado", "")
    val yaTieneObsGeneral = !obsEstadoGuardada.isNullOrBlank()

    val iconRotation by animateFloatAsState(targetValue = if (isExpanded) 180f else 0f, label = "accordionRot")

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)),
        colors = CardDefaults.elevatedCardColors(containerColor = if (etapaActiva == "COMPLETADO" && !esNoCulminadoLocal) Color(0xFFF1F8E9) else Color.White),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().clickable { onToggleExpand() }.padding(20.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.size(48.dp).background(if (etapaActiva == "COMPLETADO" && !esNoCulminadoLocal) Color(0xFF4CAF50) else AzulPrincipal.copy(alpha = 0.1f), CircleShape), contentAlignment = Alignment.Center) {
                    if (etapaActiva == "COMPLETADO" && !esNoCulminadoLocal) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(24.dp))
                    else Icon(Icons.Filled.DateRange, null, tint = AzulPrincipal, modifier = Modifier.size(24.dp))
                }
                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Surface(color = visitaStatusColor.copy(alpha = 0.12f), shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = visitaStatusText,
                            color = visitaStatusColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            letterSpacing = 0.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "LUGAR: ${lugar.lugares}",
                        color = AsideFondo,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        lineHeight = 24.sp,
                        letterSpacing = (-0.5).sp
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.DateRange, null, tint = GrisTexto, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Programado: ${lugar.fecha}", color = GrisTexto, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }

                    if (!lugar.lugar_gps.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(lugar.lugar_gps, color = GrisTexto.copy(alpha = 0.8f), fontSize = 12.sp, lineHeight = 16.sp)
                    }

                    if (yaTieneObsGeneral) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Obs. General: $obsEstadoGuardada",
                            color = Color(0xFFD32F2F),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                val estadoPlanLocal = sharedPref.getString("visita_$idVisita", "")
                val esPlanFinalizadoOHistorial = estadoPlanLocal == "FINALIZADA" || estadoPlanLocal == "FINALIZADO" || estadoPlanLocal == "COMPLETADO"

                FilledTonalIconButton(
                    onClick = {
                        when {
                            esPlanFinalizadoOHistorial -> {
                                Toast.makeText(context, "Este plan se encuentra en el Historial o Finalizado. No se permiten registrar más observaciones.", Toast.LENGTH_LONG).show()
                            }
                            yaTieneObsGeneral -> {
                                Toast.makeText(context, "Ya registraste la observación para esta visita.", Toast.LENGTH_SHORT).show()
                            }
                            !tieneEvidenciaTomada -> {
                                Toast.makeText(context, "Debes registrar al menos una evidencia fotográfica antes de ingresar una observación.", Toast.LENGTH_LONG).show()
                            }
                            else -> {
                                onAbrirObsGeneral(lugar)
                            }
                        }
                    },
                    modifier = Modifier.size(40.dp),
                    shape = CircleShape,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = when {
                            esPlanFinalizadoOHistorial || yaTieneObsGeneral -> Color(0xFFE2E8F0)
                            !tieneEvidenciaTomada -> Color(0xFFFFF1F2)
                            else -> AzulPrincipal.copy(alpha = 0.1f)
                        },
                        contentColor = when {
                            esPlanFinalizadoOHistorial || yaTieneObsGeneral -> Color(0xFF64748B)
                            !tieneEvidenciaTomada -> Color(0xFFE11D48)
                            else -> AzulPrincipal
                        }
                    )
                ) {
                    Icon(
                        imageVector = when {
                            esPlanFinalizadoOHistorial || yaTieneObsGeneral -> Icons.Filled.Check
                            !tieneEvidenciaTomada -> Icons.Filled.Lock
                            else -> Icons.Filled.EditNote
                        },
                        contentDescription = "Observación General",
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))
                Icon(Icons.Filled.KeyboardArrowDown, null, tint = GrisTexto, modifier = Modifier.rotate(iconRotation).size(28.dp))
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(modifier = Modifier.fillMaxWidth().background(Color(0xFFFAFAFA)).padding(20.dp)) {

                    if (etapaActiva == "COMPLETADO") {
                        Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Star, contentDescription = null, tint = Color(0xFFF57C00), modifier = Modifier.size(22.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Evidencias Finalizadas", color = Color(0xFF2E7D32), fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                            }
                            Spacer(modifier = Modifier.height(20.dp))
                            CapturedPhotoItem("ENTRADA", horaEntrada, idVisita, lugar.id, context, refreshTrigger, llegoEntrada)
                            CapturedPhotoItem("INTERMEDIO", horaIntermedio, idVisita, lugar.id, context, refreshTrigger, llegoIntermedio)
                            CapturedPhotoItem("SALIDA", horaSalida, idVisita, lugar.id, context, refreshTrigger, llegoSalida)
                        }
                    } else {
                        TimelineNode("1. ENTRADA", entradaGuardada, etapaActiva == "ENTRADA", isSystemReady, isDateValid, fechaStatus, estadoBackend, isUploading, isGpsCargando, latitudCaptura, longitudCaptura, if (previewEtapa == "ENTRADA") bitmapPreview else null, fechaCaptura, horaCaptura, horaEntrada, lugar.latitud, lugar.longitud, llegoEntrada, onTomarFoto = { onTomarFoto("ENTRADA") }, onGuardar = { obs -> onGuardar("ENTRADA", obs) }, false)
                        TimelineNode("2. INTERMEDIO", intermedioGuardado, etapaActiva == "INTERMEDIO", isSystemReady, isDateValid, fechaStatus, estadoBackend, isUploading, isGpsCargando, latitudCaptura, longitudCaptura, if (previewEtapa == "INTERMEDIO") bitmapPreview else null, fechaCaptura, horaCaptura, horaIntermedio, lugar.latitud, lugar.longitud, llegoIntermedio, onTomarFoto = { onTomarFoto("INTERMEDIO") }, onGuardar = { obs -> onGuardar("INTERMEDIO", obs) }, false)
                        TimelineNode("3. SALIDA", salidaGuardada, etapaActiva == "SALIDA", isSystemReady, isDateValid, fechaStatus, estadoBackend, isUploading, isGpsCargando, latitudCaptura, longitudCaptura, if (previewEtapa == "SALIDA") bitmapPreview else null, fechaCaptura, horaCaptura, horaSalida, lugar.latitud, lugar.longitud, llegoSalida, onTomarFoto = { onTomarFoto("SALIDA") }, onGuardar = { obs -> onGuardar("SALIDA", obs) }, true)
                    }
                }
            }
        }
    }
}

@Composable
fun CapturedPhotoItem(etapa: String, hora: String, idVisita: String, idLugar: Int, context: Context, refreshTrigger: Int, llegoStatus: String) {
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(idVisita, idLugar, etapa, refreshTrigger) {
        bitmap = withContext(Dispatchers.IO) {
            getSavedBitmap(context, idVisita, idLugar, etapa)
        }
    }

    val tieneEvidencia = bitmap != null || hora.isNotEmpty()

    ElevatedCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = if (tieneEvidencia) Color.White else Color(0xFFFAFAFA)),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (tieneEvidencia) 2.dp else 0.dp)
    ) {
        Row(modifier = Modifier.padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
                    contentScale = ContentScale.Crop
                )
            } else if (tieneEvidencia) {
                Box(modifier = Modifier.size(64.dp).background(Color(0xFFE8F5E9), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.CloudDone, contentDescription = "Sincronizado", tint = Color(0xFF4CAF50), modifier = Modifier.size(28.dp))
                }
            } else {
                Box(modifier = Modifier.size(64.dp).background(Color(0xFFFFEBEE), RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.ImageNotSupported, contentDescription = "Sin Evidencia", tint = Color(0xFFD32F2F), modifier = Modifier.size(28.dp))
                }
            }

            Spacer(modifier = Modifier.width(16.dp))
            Column {
                Text(
                    text = "Registro $etapa",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = if (tieneEvidencia) AzulPrincipal else Color(0xFFD32F2F)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        if (tieneEvidencia) Icons.Filled.AccessTime else Icons.Filled.Cancel,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (tieneEvidencia) GrisTexto else Color(0xFFD32F2F)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (tieneEvidencia) hora.ifEmpty { "Sincronizado" } else "No se envió evidencia",
                        fontSize = 13.sp,
                        color = if (tieneEvidencia) GrisTexto else Color(0xFFD32F2F),
                        fontWeight = FontWeight.Medium
                    )

                    if (tieneEvidencia && llegoStatus.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(10.dp))
                        val colorLlego = if (llegoStatus == "SI LLEGO AL LUGAR" || llegoStatus == "SÍ" || llegoStatus == "SI") Color(0xFF2E7D32) else Color(0xFFD32F2F)
                        val textLlego = if (llegoStatus == "SI LLEGO AL LUGAR" || llegoStatus == "SÍ" || llegoStatus == "SI") "SÍ LLEGÓ" else "NO LLEGÓ"
                        Surface(color = colorLlego.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp)) {
                            Text(text = textLlego, color = colorLlego, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TimelineNode(titulo: String, isGuardado: Boolean, isActive: Boolean, isSystemReady: Boolean, isDateValid: Boolean, fechaStatus: String, estadoBackend: String, isUploading: Boolean, isGpsCargando: Boolean, latitudCaptura: String, longitudCaptura: String, bitmapActual: Bitmap?, fechaCaptura: String, horaCaptura: String, horaGuardada: String, latDestino: String?, lonDestino: String?, llegoStatus: String, onTomarFoto: () -> Unit, onGuardar: (String) -> Unit, isLast: Boolean) {
    val isCaducado = fechaStatus == "PASADA" || estadoBackend == "NO CULMINADO"
    val tieneEvidencia = isGuardado

    var observacionTexto by remember { mutableStateOf("") }
    var mostrarInput by remember { mutableStateOf(false) }

    LaunchedEffect(bitmapActual) {
        if (bitmapActual == null) {
            observacionTexto = ""
            mostrarInput = false
        }
    }

    Row(modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(36.dp)) {
            val colorCirculo = when {
                tieneEvidencia -> Color(0xFF4CAF50)
                isActive && !isCaducado -> AzulPrincipal
                else -> Color(0xFFD32F2F).copy(alpha = 0.2f)
            }

            Box(modifier = Modifier.size(24.dp).background(colorCirculo, CircleShape).border(3.dp, Color.White, CircleShape)) {
                if (tieneEvidencia) {
                    Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp).align(Alignment.Center))
                } else if (!isActive || isCaducado) {
                    Icon(Icons.Filled.Close, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(14.dp).align(Alignment.Center))
                }
            }
            if (!isLast) {
                val colorLinea = when {
                    tieneEvidencia -> Color(0xFF4CAF50).copy(alpha = 0.5f)
                    !isActive || isCaducado -> Color(0xFFD32F2F).copy(alpha = 0.2f)
                    else -> Color.LightGray.copy(alpha = 0.5f)
                }
                Box(modifier = Modifier.weight(1f).width(2.5.dp).background(colorLinea))
            }
        }

        val cardAlpha = if (tieneEvidencia || (isActive && !isCaducado)) 1f else 0.5f

        ElevatedCard(
            modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp, start = 12.dp),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.elevatedCardColors(containerColor = if (isActive && !isCaducado) Color.White else if (tieneEvidencia) Color(0xFFFAFAFA) else Color.Transparent),
            elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isActive && !isCaducado) 6.dp else 0.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp).alpha(cardAlpha)) {
                Text(
                    text = titulo,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp,
                    color = if (tieneEvidencia) Color(0xFF2E7D32) else if (!isActive || isCaducado) Color(0xFFD32F2F) else AsideFondo
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (isActive && !isCaducado) {
                    if (!isDateValid) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Block, null, tint = Color.Red, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Aún no es la fecha programada.", color = Color.Red, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    } else if (isUploading) {
                        Box(modifier = Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = AzulPrincipal, strokeWidth = 3.dp, modifier = Modifier.size(32.dp))
                        }
                    } else if (bitmapActual != null) {
                        Image(bitmap = bitmapActual.asImageBitmap(), contentDescription = null, modifier = Modifier.fillMaxWidth().height(160.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Crop)

                        Column(modifier = Modifier.padding(vertical = 12.dp).fillMaxWidth().background(Color(0xFFEEEEEE), RoundedCornerShape(8.dp)).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.AccessTime, null, tint = GrisTexto, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Capturado: $horaCaptura", color = GrisTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.LocationOn, null, tint = if (isGpsCargando) Color(0xFFE65100) else Color(0xFF2E7D32), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isGpsCargando) "Obteniendo coordenadas satelitales..." else "GPS: $latitudCaptura, $longitudCaptura", color = if (isGpsCargando) Color(0xFFE65100) else Color(0xFF2E7D32), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }

                            if (!isGpsCargando && latitudCaptura != "0.0" && latitudCaptura.isNotEmpty()) {
                                val latD = latDestino?.toDoubleOrNull()
                                val lonD = lonDestino?.toDoubleOrNull()
                                val latU = latitudCaptura.toDoubleOrNull()
                                val lonU = longitudCaptura.toDoubleOrNull()

                                if (latD != null && lonD != null && latU != null && lonU != null) {
                                    val results = FloatArray(1)
                                    Location.distanceBetween(latD, lonD, latU, lonU, results)
                                    val distancia = results[0]

                                    val mensajeLugar = if (distancia <= 300) "SÍ ES EL LUGAR" else "NO ESTÁ EN EL LUGAR"
                                    val colorLugar = if (distancia <= 300) Color(0xFF2E7D32) else Color(0xFFD32F2F)

                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(color = colorLugar.copy(alpha = 0.15f), shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            text = mensajeLugar,
                                            color = colorLugar,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(visible = mostrarInput) {
                            OutlinedTextField(
                                value = observacionTexto,
                                onValueChange = { observacionTexto = it },
                                label = { Text("Escribe una observación (Opcional)", color = GrisTexto, fontSize = 13.sp) },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = AzulPrincipal,
                                    unfocusedBorderColor = GrisTexto.copy(alpha = 0.3f),
                                ),
                                shape = RoundedCornerShape(12.dp),
                                minLines = 2,
                                maxLines = 4
                            )
                        }

                        if (!mostrarInput) {
                            TextButton(
                                onClick = { mostrarInput = true },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
                            ) {
                                Icon(Icons.Filled.EditNote, contentDescription = null, tint = AzulPrincipal)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("AÑADIR OBSERVACIÓN", color = AzulPrincipal, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = {
                                observacionTexto = ""
                                mostrarInput = false
                                onTomarFoto()
                            }) { Text("REPETIR", color = AzulPrincipal, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold) }

                            if (isGpsCargando) {
                                Button(onClick = {}, enabled = false, colors = ButtonDefaults.buttonColors(containerColor = Color.Gray), shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)) {
                                    Text("UBICANDO...", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (latitudCaptura != "0.0" && latitudCaptura.isNotEmpty()) {
                                            onGuardar(observacionTexto)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = if (latitudCaptura == "0.0" || latitudCaptura.isEmpty()) Color.Gray else Color(0xFF4CAF50)),
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
                                ) {
                                    Text(if (latitudCaptura == "0.0" || latitudCaptura.isEmpty()) "SIN GPS" else "GUARDAR", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp, letterSpacing = 0.5.sp)
                                }
                            }
                        }
                    } else {
                        OutlinedButton(
                            onClick = onTomarFoto, modifier = Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = AzulPrincipal),
                            border = BorderStroke(1.5.dp, AzulPrincipal.copy(alpha = 0.5f))
                        ) {
                            Icon(Icons.Filled.PhotoCamera, null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("TOMAR FOTO", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.5.sp)
                        }
                    }
                } else if (!tieneEvidencia) {
                    if (isCaducado) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Cancel, null, tint = Color(0xFFD32F2F), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Sin evidencia enviada", color = Color(0xFFD32F2F), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Lock, null, tint = Color.LightGray, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Bloqueado", color = Color.Gray, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                } else {
                    Column {
                        if (llegoStatus.isNotEmpty()) {
                            val colorLlego = if (llegoStatus == "SI LLEGO AL LUGAR" || llegoStatus == "SÍ" || llegoStatus == "SI") Color(0xFF2E7D32) else Color(0xFFD32F2F)
                            val textLlego = if (llegoStatus == "SI LLEGO AL LUGAR" || llegoStatus == "SÍ" || llegoStatus == "SI") "SÍ LLEGÓ" else "NO LLEGÓ"
                            Surface(color = colorLlego.copy(alpha = 0.15f), shape = RoundedCornerShape(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                                Text(text = textLlego, color = colorLlego, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Check, null, tint = Color(0xFF2E7D32), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (horaGuardada.isNotEmpty()) "Guardado a las $horaGuardada" else "Completado en servidor", color = Color(0xFF2E7D32), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }
    }
}

fun normalizarFechaApi(fecha: String): String {
    return try {
        val limpia = fecha.trim()
        if (limpia.contains("/")) {
            val entrada = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault())
            val salida = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val parsed = entrada.parse(limpia)
            if (parsed != null) salida.format(parsed) else limpia
        } else {
            limpia
        }
    } catch (e: Exception) {
        fecha.trim()
    }
}

fun extraerMensajeErrorLaravel(errorBody: String?, code: Int): String {
    if (errorBody.isNullOrBlank()) return "Error del servidor (HTTP $code)"
    return try {
        val json = JSONObject(errorBody)
        if (json.has("errors")) {
            val errorsObj = json.getJSONObject("errors")
            val firstKey = errorsObj.keys().next()
            val firstArray = errorsObj.getJSONArray(firstKey)
            if (firstArray.length() > 0) return firstArray.getString(0)
        }
        json.optString("message", "Error del servidor (HTTP $code)")
    } catch (e: Exception) {
        "Error del servidor (HTTP $code)"
    }
}

fun abrirGoogleMaps(context: Context, latitud: String?, longitud: String?, titulo: String) {
    if (latitud.isNullOrBlank() || longitud.isNullOrBlank() || latitud == "0.0" || latitud == "null") {
        Toast.makeText(context, "Este lugar aún no tiene coordenadas GPS registradas.", Toast.LENGTH_LONG).show()
        return
    }

    try {
        val gmmIntentUri = Uri.parse("geo:$latitud,$longitud?q=$latitud,$longitud(${Uri.encode(titulo)})")
        val mapIntent = Intent(Intent.ACTION_VIEW, gmmIntentUri)
        mapIntent.setPackage("com.google.android.apps.maps")
        context.startActivity(mapIntent)
    } catch (e: Exception) {
        val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitud,$longitud")
        val webIntent = Intent(Intent.ACTION_VIEW, webUri)
        context.startActivity(webIntent)
    }
}

fun getSavedBitmap(context: Context, idVisita: String, idLugar: Int, etapa: String): Bitmap? {
    val fileName = "visita_${idVisita}_dia_${idLugar}_${etapa.lowercase()}.jpg"
    val file = File(context.filesDir, fileName)
    if (!file.exists()) return null
    val options = BitmapFactory.Options().apply { inSampleSize = 8 }
    return BitmapFactory.decodeFile(file.absolutePath, options)
}

fun bitmapToFile(context: Context, bitmap: Bitmap, fileName: String): File {
    val file = File(context.filesDir, fileName)
    file.createNewFile()
    val bos = FileOutputStream(file)
    bitmap.compress(Bitmap.CompressFormat.JPEG, 80, bos)
    bos.flush()
    bos.close()
    return file
}

fun getFechaStatus(fechaLugar: String): String {
    try {
        val formatDB = if (fechaLugar.contains("/")) SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()) else SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dateLugar = formatDB.parse(fechaLugar) ?: return "HOY"
        val sdfHoy = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val dateHoy = sdfHoy.parse(sdfHoy.format(Date())) ?: return "HOY"
        return when {
            dateLugar.before(dateHoy) -> "PASADA"
            dateLugar.after(dateHoy) -> "FUTURA"
            else -> "HOY"
        }
    } catch (e: Exception) {
        return "HOY"
    }
}

fun checkGpsStatusLocal(context: Context): Boolean {
    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
    return if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
        locationManager.isLocationEnabled
    } else {
        locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }
}

fun checkAutoTimeEnabledLocal(context: Context): Boolean = try { Settings.Global.getInt(context.contentResolver, Settings.Global.AUTO_TIME) == 1 } catch (e: Exception) { false }
fun checkAirplaneModeLocal(context: Context): Boolean = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0