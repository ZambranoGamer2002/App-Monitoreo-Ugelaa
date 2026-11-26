package com.ugelaa.monitoreo

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.navigation.NavController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ugelaa.monitoreo.data.RetrofitClient
import com.ugelaa.monitoreo.ui.theme.AsideFondo
import com.ugelaa.monitoreo.ui.theme.AzulPrincipal
import com.ugelaa.monitoreo.ui.theme.GrisTexto
import com.ugelaa.monitoreo.ui.theme.MonitoreoUGELAATheme
import com.ugelaa.monitoreo.ui.theme.home.CapturaScreen
import com.ugelaa.monitoreo.ui.theme.home.HomeScreen
import com.ugelaa.monitoreo.ui.theme.login.LoginScreen
import com.ugelaa.monitoreo.ui.theme.splash.SplashScreen
import com.ugelaa.monitoreo.utils.SessionManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MonitoreoUGELAATheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavigation()
                }
            }
        }
    }
}

@Composable
fun AppNavigation() {
    val navController = rememberNavController()
    val context = LocalContext.current
    val sessionManager = remember { SessionManager(context) }

    val isLoggedIn by sessionManager.isLoggedIn.collectAsState(initial = null)
    val nombreGuardado by sessionManager.getNombre.collectAsState(initial = "")
    val nicknameGuardado by sessionManager.getNickname.collectAsState(initial = "")

    var startRoute by remember { mutableStateOf<String?>(null) }

    GuardianActualizaciones(navController = navController, sessionManager = sessionManager)

    LaunchedEffect(isLoggedIn) {
        if (startRoute == null && isLoggedIn != null) {
            startRoute = if (isLoggedIn == true) "home_monitoreo_directo" else "login_screen"
        }
    }

    if (startRoute == null) {
        SplashScreen(navController = navController)
        return
    }

    NavHost(navController = navController, startDestination = startRoute!!) {

        composable("splash_screen") { SplashScreen(navController = navController) }
        composable("login_screen") { LoginScreen(navController = navController) }

        composable(
            route = "home_monitoreo/{nombre}/{nickname}",
            arguments = listOf(
                navArgument("nombre") { type = NavType.StringType },
                navArgument("nickname") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val nombre = backStackEntry.arguments?.getString("nombre") ?: "Docente"
            val nickname = backStackEntry.arguments?.getString("nickname") ?: ""
            HomeScreen(navController = navController, nombreUser = nombre, nicknameUser = nickname)
        }

        composable("home_monitoreo_directo") {
            HomeScreen(navController = navController, nombreUser = nombreGuardado, nicknameUser = nicknameGuardado)
        }

        composable(
            route = "captura_visita/{idVisita}/{nombrePlan}",
            arguments = listOf(
                navArgument("idVisita") { type = NavType.StringType },
                navArgument("nombrePlan") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val idVisita = backStackEntry.arguments?.getString("idVisita") ?: "0"
            val nombrePlan = backStackEntry.arguments?.getString("nombrePlan") ?: "Visita"
            CapturaScreen(navController = navController, idVisita = idVisita, nombrePlan = nombrePlan)
        }
    }
}

// -------------------------------------------------------------------------
// COMPONENTE: GUARDIÁN DE ACTUALIZACIONES (DESCARGA DIRECTA)
// -------------------------------------------------------------------------
@Composable
fun GuardianActualizaciones(navController: NavController, sessionManager: SessionManager) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var mostrarDialogoBloqueo by remember { mutableStateOf(false) }
    var versionServidorStr by remember { mutableStateOf("") }
    var urlDescargaStr by remember { mutableStateOf("") }

    val versionInstaladaStr = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0"
    } catch (e: PackageManager.NameNotFoundException) {
        "1.0"
    }

    LaunchedEffect(Unit) {
        try {
            val response = RetrofitClient.apiService.verificarActualizacion()
            if (response.isSuccessful && response.body() != null) {
                val listaActualizaciones = response.body()!!

                val actualizacionActiva = listaActualizaciones.lastOrNull {
                    it.estado.equals("Activo", ignoreCase = true) ||
                            it.estado == "1" ||
                            it.estado == "1.0"
                } ?: listaActualizaciones.lastOrNull()

                if (actualizacionActiva != null) {
                    val versionServidor = actualizacionActiva.version_actual.trim()
                    versionServidorStr = versionServidor

                    // Prioriza url_descarga enviada por Laravel asset('storage/...')
                    urlDescargaStr = actualizacionActiva.url_descarga?.takeIf { it.isNotBlank() }
                        ?: actualizacionActiva.url?.takeIf { it.isNotBlank() }
                                ?: ""

                    if (versionServidor != versionInstaladaStr.trim()) {
                        coroutineScope.launch {
                            sessionManager.limpiarSesion()
                        }

                        try {
                            navController.navigate("login_screen") {
                                popUpTo(navController.graph.id) { inclusive = true }
                            }
                        } catch (e: Exception) {
                            // NavHost aún inicializando
                        }

                        mostrarDialogoBloqueo = true
                    }
                }
            }
        } catch (e: Exception) {
            // Modo Sin Conexión: no bloqueamos la app
        }
    }

    if (mostrarDialogoBloqueo) {
        AlertDialog(
            onDismissRequest = { /* Bloqueado intencionalmente */ },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.SystemUpdate,
                        contentDescription = null,
                        tint = AzulPrincipal,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Actualización Requerida",
                        fontWeight = FontWeight.ExtraBold,
                        color = AsideFondo,
                        fontSize = 20.sp
                    )
                }
            },
            text = {
                Text(
                    text = "Existe una nueva versión de SIMOPLAN (${versionServidorStr.ifEmpty { "disponible" }}) disponible. Debes actualizar la aplicación para continuar trabajando sin errores.",
                    color = GrisTexto,
                    fontSize = 15.sp,
                    lineHeight = 22.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (urlDescargaStr.isBlank()) {
                            Toast.makeText(
                                context,
                                "Error: El servidor no envió el enlace de descarga.",
                                Toast.LENGTH_LONG
                            ).show()
                        } else {
                            val urlCompleta = when {
                                urlDescargaStr.startsWith("http") -> urlDescargaStr
                                urlDescargaStr.startsWith("storage/") -> "https://simoplan.ugelaa.gob.pe/$urlDescargaStr"
                                else -> "https://simoplan.ugelaa.gob.pe/storage/$urlDescargaStr"
                            }

                            try {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(urlCompleta))
                                context.startActivity(intent)
                            } catch (e: Exception) {
                                Toast.makeText(
                                    context,
                                    "No se pudo abrir el enlace de descarga.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AzulPrincipal),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "DESCARGAR AHORA",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            containerColor = Color.White,
            shape = RoundedCornerShape(20.dp),
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            )
        )
    }
}